# Changelog

## Unreleased

- Rebranded to TubeReap (unique name, checked against existing projects).
  Android package is `com.tubereap.app`; storage keys use the `tubereap-` prefix.
- YouTube media now streams through `yt-dlp` instead of proxying the
  throttled `googlevideo` URL directly. Merged video is remuxed to MP4
  (or MKV) on the fly, and MP3 tiers are encoded server-side.
- Large downloads redirect to a Cloudflare quick tunnel while the UI keeps
  the stable Serveo URL; Serveo free cuts responses after roughly 10
  seconds, which truncated long media downloads. Local and LAN clients
  stream directly from the local server.
- Unavailable YouTube formats fall back to the closest MP4/audio source
  instead of failing after the response has started.
- The signed Android APK is also served by the web app itself at `/apk`
  (or `/<name>.apk`), with download buttons on the overview, Settings and
  footer, so `localhost:8080` no longer depends on the separate APK tunnel.
- The Android APK is now a **native** Java app (no WebView) that mirrors
  the current web UI: Overview/Download/Log/Settings, Audio/Video/Other
  format tabs, legal dialogs, cookie banner, EN/VI switch and boot screen.
  It calls the server JSON API (localhost first, then the public Serveo
  URL) and saves through Android's DownloadManager into the public
  Downloads folder. Extraction/remuxing still runs on the Rust server.
- Native UIScale follows the web model instead of shrinking the whole UI
  to a 420dp design width: CSS px map 1:1 to dp, text uses DIP like web px,
  page padding is `clamp(16px, 4vw, 32px)`, and layout switches at the
  same 900/640/510/400 breakpoints as `styles.css`.
- Removed the Download APK buttons from inside the native app (Overview
  hero, Settings panel and footer link); the web UI keeps its APK download
  buttons. The APK icon is now the web `icon.png` itself, copied byte
  for byte at build time (`@drawable/icon` launcher icon, in-app mark
  and an exact `assets/icon.png`).
- Refactored web and APK along SOLID principles (see `ARCHITECTURE.md`):
  web `App.tsx` (2103 lines) split into `lib/` pure logic, `api.ts`,
  `hooks/`, `components/` and per-screen components with segregated
  props; the APK's fat `Host` interface split per screen, `MainActivity`
  slimmed via `Api`/`FileNamer`/`LegalDialogs`/`CookieBanner`/
  `HealthMonitor`. Behaviour and UI unchanged.
- APK downloads are sent with `Cache-Control: no-store`, and the web UI links
  use `/apk?v=8`, so a rebuilt APK is never replaced by a browser-cached old
  build. Build with `android/build-apk.sh` (versionCode 8); the previous
  WebView shell was removed.

## 0.0.1A (ALPHA) — 2026-12-09

First stable release: the Rust `tubereap` core, the Android app and the
full web app described in `webapp/README.md`.

### Web app (`webapp/`)

- React 19 + Animate UI frontend (tabs, accordion, switches, motion) with
  the four DESIGN.md screens: Tổng quan, Tải xuống, Nhật ký, Cài đặt.
- Y2Mate-style converter flow: paste link → **Bắt đầu** (converting) →
  result header → **Audio / Video / Other** tabs with
  *File type | Format | Action* tables and green Download buttons.
- Real downloads for YouTube and other pages via an optional `yt-dlp`
  bridge (`YTDLP_PATH`, installed by the Dockerfile): split
  video-only/audio-only formats are merged on the fly with ffmpeg and
  streamed to the browser; progressive and audio formats stream
  directly. Direct media links keep using the pure-Rust core.
- Theme handling hardened for mobile browsers that force-darken pages
  (Samsung Internet, Cốc Cốc): `color-scheme` meta/CSS, cookie
  fallback, server-baked meta for those user agents, and an in-page
  banner explaining how to disable the browser's forced dark mode.
- Dark theme palette sampled from the agreed reference (canvas
  `#1D1D1D`); light canvas `#F2F2F4`.

### Core (`rust/tubereap`)

- Version 0.0.1A. MVP scope unchanged from `PLAN.md`: generic + Vimeo
  extractors, format selection, resume-capable HTTP downloader,
  a stable `--dump-json` format. YouTube extraction, HLS/DASH
  and ffmpeg post-processing remain out of scope for the core itself;
  the web server covers YouTube through `yt-dlp` when present.

### Android

- `versionName` 0.0.1A (versionCode 2), built with the native front-end script
  (`android/build-native-apk.sh`).
- APK and signing key are no longer tracked in git (`*.apk`, `*.keystore`
  are ignored); keep a private backup of the keystore to ship updates.

### Notes

- Playlists are not expanded (`--no-playlist`).
- Merging video-only + audio-only requires `ffmpeg` on the server;
  the Dockerfile installs both `yt-dlp` and `ffmpeg`.
