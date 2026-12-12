#!/usr/bin/env bash
# Keep the free Serveo tunnels (and the local servers they expose) alive.
#
# Usage: ./deploy/serveo-tunnels.sh
# Logs:  ~/.tubereap-tunnels/{web,apk,web-server,apk-server}.log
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
mkdir -p "$LOG_DIR"

if command -v termux-wake-lock >/dev/null 2>&1; then
    termux-wake-lock || true
fi

ensure_web() {
    if ! curl -fsS "http://127.0.0.1:$WEB_PORT/api/health" >/dev/null 2>&1; then
        if [ -x "$WEB_BIN" ]; then
            ( cd "$ROOT/webapp" && PORT="$WEB_PORT" \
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

ensure_web
ensure_apk
tunnel tubereap "$WEB_PORT" &
tunnel tubereap-apk "$APK_PORT" &
wait
