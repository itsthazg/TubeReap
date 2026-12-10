# TubeReap — architecture & roadmap

## Components

```
rust/tubereap/   Core library + CLI: extractors, format selection,
                 output templates, resumable HTTP downloader.
android/         Android app wrapping the core binary
                 (package com.tubereap.app).
webapp/          Web app: Axum server (src/main.rs) + React frontend
                 (frontend/), served as one embedded binary for the
                 browser and self-hosting. Optional yt-dlp/ffmpeg
                 bridge for YouTube and other pages (see
                 webapp/README.md).
docs/            Landing page (GitHub Pages) + legal audit reports.
tools/           Golden-test generators for the core.
```

## How a download works

1. **Extract** metadata and the available formats for a URL.
   Core extractors cover direct media links, HTML5/OG pages and
   Vimeo pages that still expose a page config. The web server
   additionally delegates YouTube and unsupported pages to an
   external extractor binary when one is installed, and merges
   split audio/video with ffmpeg before streaming.
2. **Select** a format (`best`, `worst`, `bestvideo`, `bestaudio`,
   `all`, a format id, or an extension).
3. **Download** the file: the CLI/Android core resumes via
   `.part` files and `Range` requests with retries; the web
   server proxies the bytes to the browser and never stores them.

## Current scope

Supported:

- Direct `http(s)` media links, HTML5/OG pages, Vimeo page config
- Format listing and selection, output filename templates
- Resumable downloads with retries and end-of-file checks
- Web app (EN/VI, light/dark/AMOLED themes) and Android app
- YouTube/other pages through the web server's external-extractor
  bridge when `yt-dlp` and `ffmpeg` are installed server-side

Not yet:

- Playlist expansion
- Subtitles
- DRM / paid content
- Accounts and cloud sync
- In-core HLS/DASH handling and in-core ffmpeg merging
  (the web server covers many of these through external tools)

## Testing

- `cargo test` in `rust/tubereap` — unit + integration/golden tests,
  no network required.
- `cargo test --release` in `webapp`.
- `npm run build` in `webapp/frontend` (type-checks and bundles).

## Roadmap

- Playlist support in the core
- Native HLS handling in the core downloader
- More site extractors in the Rust core
- Release engineering: signed Android builds from CI

See `CHANGELOG.md` for release notes.
