#!/usr/bin/env bash
# Keep the free public tunnels (and the local servers they expose) alive.
#
# Serveo provides the stable UI/APK URLs, but cuts responses after ~10s.
# A Cloudflare quick tunnel carries the media bytes; its current URL is
# written to ~/.tubereap-tunnels/download-base.txt and the server redirects
# /api/download there (the stable UI URL stays tubereap.serveousercontent.com).
#
# Usage: ./deploy/serveo-tunnels.sh
# Logs:  ~/.tubereap-tunnels/{web,apk,web-server,apk-server,cloudflared}.log
#
# Serveo drops idle/free SSH sessions, so each tunnel reconnects forever.
# Start it detached:
#   setsid nohup ./deploy/serveo-tunnels.sh >/dev/null 2>&1 &
set -u

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WEB_PORT="${WEB_PORT:-8080}"
APK_PORT="${APK_PORT:-8081}"
APK_DIR="${APK_DIR:-$HOME/apk-download}"
LOG_DIR="${LOG_DIR:-$HOME/.tubereap-tunnels}"
WEB_BIN="$ROOT/webapp/target/release/tubereap-web"
DOWNLOAD_BASE_FILE="${DOWNLOAD_BASE_FILE:-$LOG_DIR/download-base.txt}"
export DOWNLOAD_BASE_FILE
mkdir -p "$LOG_DIR"

if command -v termux-wake-lock >/dev/null 2>&1; then
    termux-wake-lock || true
fi

ensure_web() {
    if ! curl -fsS "http://127.0.0.1:$WEB_PORT/api/health" >/dev/null 2>&1; then
        if [ -x "$WEB_BIN" ]; then
            ( cd "$ROOT/webapp" && PORT="$WEB_PORT" \
                DOWNLOAD_BASE_FILE="$DOWNLOAD_BASE_FILE" \
                nohup "$WEB_BIN" >>"$LOG_DIR/web-server.log" 2>&1 & )
            sleep 1
        fi
    fi
}

ensure_apk() {
    if ! curl -fsS "http://127.0.0.1:$APK_PORT/" >/dev/null 2>&1; then
        ( cd "$APK_DIR" && nohup python3 -m http.server "$APK_PORT" \
            --bind 127.0.0.1 >>"$LOG_DIR/apk-server.log" 2>&1 & )
        sleep 1
    fi
}

tunnel() { # name local_port
    local name="$1" port="$2"
    while true; do
        ssh -T -o StrictHostKeyChecking=no \
            -o ServerAliveInterval=15 -o ServerAliveCountMax=3 \
            -o ExitOnForwardFailure=yes \
            -R "$name:80:localhost:$port" serveo.net >>"$LOG_DIR/$name.log" 2>&1
        echo "[$(date '+%F %T')] tunnel $name disconnected; retrying in 10s" \
            >>"$LOG_DIR/$name.log"
        sleep 10
    done
}

# Serveo cuts responses after about 10 seconds. A Cloudflare quick tunnel
# carries the actual media bytes; the server redirects /api/download there.
cloudflare_download_loop() {
    local log="$LOG_DIR/cloudflared.log"
    while true; do
        rm -f "$DOWNLOAD_BASE_FILE"
        if ! command -v cloudflared >/dev/null 2>&1; then
            echo "[$(date '+%F %T')] cloudflared not installed; downloads stay on Serveo" >>"$log"
            sleep 60
            continue
        fi
        : >"$log"
        cloudflared tunnel --url "http://127.0.0.1:$WEB_PORT" --no-autoupdate >>"$log" 2>&1 &
        local pid=$!
        while kill -0 "$pid" 2>/dev/null; do
            local url
            url=$(grep -oE 'https://[a-z0-9-]+\.trycloudflare\.com' "$log" \
                | grep -v '://api\.' | tail -1)
            if [ -n "$url" ] && [ "$url" != "$(cat "$DOWNLOAD_BASE_FILE" 2>/dev/null)" ]; then
                printf '%s\n' "$url" >"$DOWNLOAD_BASE_FILE"
                echo "[$(date '+%F %T')] media base $url" >>"$log"
            fi
            sleep 2
        done
        wait "$pid" 2>/dev/null
        rm -f "$DOWNLOAD_BASE_FILE"
        echo "[$(date '+%F %T')] cloudflared exited; retrying in 5s" >>"$log"
        sleep 5
    done
}

ensure_web
ensure_apk
cloudflare_download_loop &
tunnel tubereap "$WEB_PORT" &
tunnel tubereap-apk "$APK_PORT" &
wait
