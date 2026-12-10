# TubeReap v0.0.1A (ALPHA)

Alpha build with the redesigned Android interface, on top of the working
Rust download engine.

## What's new

- New app shell and four screens (Tổng quan, Tải xuống, Nhật ký, Cài đặt)
  built from the design tokens: light, dark and system themes, bundled Be
  Vietnam Pro and IBM Plex Mono fonts, vector icons.
- Boot loading screen with the brand mark, wordmark and a sliding progress
  bar. It can be disabled in Cài đặt and is skipped when animations are off.
- New launcher icon, brand mark and wordmark derived from the project
  artwork.
- The interface now scales to the screen width, so text and controls no
  longer overflow on narrow phones.
- Android 9+ (minSdk 28, targetSdk 37). The Rust binary is packaged as a
  native library (`lib/arm64-v8a/libtubereap.so`) so Android 10+ still
  allows executing it.
- Edge-to-edge system bar handling on Android 15+.

## Features

- Download progressive `http(s)` media: direct links, HTML5/OG pages,
  and Vimeo pages that still expose `clip_page_config`.
- List available formats and choose one (`best`, `worst`, `mp4`, format
  id, ...).
- HTTP resume through `.part` + `Range`, retries and 416 handling.
- Paste from the clipboard, share a link to TubeReap from another app,
  clear the log, and keep the screen awake while running.
- Files are saved under
  `/sdcard/Android/data/com.tubereap.app/files/`.

## APK

- File: `TubeReap-0.0.1A.apk` (2.2 MB)
- SHA-256:
  `b6e886931218845e995ab92b67da28e5b6fcb78df8d7f7eda4dbcd71410b4399`
- Package: `com.tubereap.app`, versionCode 2, versionName `0.0.1A`
- Android 9+ (minSdk 28, targetSdk 37), **arm64-v8a only**
- Signed with the project self-signed release key
  (certificate SHA-256:
  `ac6148ce4f492da1d6d60e28230ffc0e2377ab60d95c70b4721d995b467ea246`)
- Not distributed through Google Play; allow installation from unknown
  sources before opening the APK.

## Scope

No ffmpeg merging, HLS/DASH/f4m, DRM, playlists, YouTube or the other
youtube-dl extractors. Vimeo's live site no longer serves the legacy page
config, so direct media URLs work best.

## Source

<https://github.com/itsthazg/TubeReap>
