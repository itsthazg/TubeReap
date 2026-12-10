# Plan: porting youtube-dl to Rust (MVP)

## 1. Source and license

- Reference source: `../youtube-dl-src`, cloned from
  <https://github.com/ytdl-org/youtube-dl>.
- Pinned commit: `41b8560994f9c9a6d1591cd48e0b5d768634b100`
  (2026-11-28, version `2025.04.07`).
- License: **Unlicense** (public domain). A copy is in `LICENSE`.
- The reference directory is read-only. All new code lives in this
  repository.
- Source attribution is kept in `README.md` and at the top of the main
  ported files.

## 2. MVP scope

Included:

- CLI: `-f/--format`, `-o/--output`, `-F/--list-formats`,
  `--dump-json` (`-j`), `--version`, `-h/--help`, one or more URLs.
- Format selection: `best`, `worst`, `bestvideo`, `worstvideo`,
  `bestaudio`, `worstaudio`, `all`, format id, file extension.
  Expressions such as `a+b`, filters `[...]`, `?` and `*` are not
  supported.
- Output template: youtube-dl `%(field)s` syntax, missing values replaced
  with `NA`, file names sanitized like the Python version (without
  restricted mode).
- Synchronous HTTP downloader: `Range` + `.part` resume, retries,
  `Content-Length` checks, 416 handling, temporary file followed by
  rename.
- Extractors:
  - `generic`: direct media links (based on `Content-Type`/file
    extension), `<video>/<source>`, `og:video`, iframes pointing to a
    registered extractor.
  - `vimeo`: `vimeo.com/<id>` pages, `clip_page_config`, progressive
    formats, basic metadata.
- `--dump-json` emits JSON compatible with the core fields of the Python
  implementation.
- `-F` prints a format table matching Python's `render_table`.

Explicitly not included:

- ffmpeg/ffprobe and every postprocessor (merge, embed, convert).
- DRM, YouTube signature deciphering, HLS/DASH/f4m.
- The other 809 extractors (including YouTube).
- Playlists, cookies, proxies, authentication, `~/.config` files.
- `--restrict-filenames`, `--no-continue`, rate limiting.

## 3. Rust architecture

A single crate `rust/tubereap` (lib + bin) keeps build times low on
Termux. No async runtime is used.

```
rust/
  RULES.md
  tubereap/
    Cargo.toml
    src/
      lib.rs
      main.rs
      error.rs
      model.rs
      cli.rs
      format_select.rs
      ytdl.rs
      util/{mod,text,filename,bytes,url,template}.rs
      extractor/{mod,common,generic,vimeo}.rs
      downloader/{mod,http}.rs
    tests/
      cli.rs
      download.rs
      golden_utils.rs
      golden_formats.rs
      golden_extractors.rs
      golden_downloads.rs
      support/mod.rs
      fixtures/...
tools/
  gen_entities.py
  gen_golden.py       # generates goldens from Python (not run by cargo test)
```

## 4. Modules, port order and replacement crates

| # | Rust module | Python source | Main work | Crate |
|---|---|---|---|---|
| 0 | `error`, `model` | `YoutubeDL.py` (info dict) | `VideoInfo`, `Format`, `Thumbnail`; JSON serialization | serde, serde_json |
| 1 | `util/text` | `utils.py`: `unescapeHTML`, `clean_html`, `_search_regex` | entity decoding, HTML stripping, regex helpers | regex |
| 2 | `util/filename` | `utils.py`: `sanitize_filename`, `sanitize_path` | exact port of the non-restricted branch | — |
| 3 | `util/bytes` | `utils.py`: `format_bytes`, `formatSeconds`, `determine_ext` | number/byte/time formatting | — |
| 4 | `util/url` | `utils.py`: `urljoin`, `url_basename`, `sanitize_url` | URL normalization | url |
| 5 | `util/template` | `YoutubeDL.prepare_filename` | `%(field)s` substitution, sanitizing, `NA`, `%%` | — |
| 6 | `format_select` | `YoutubeDL.build_format_selector` | parser + format selection (MVP subset) | — |
| 7 | `cli` | `options.py`, `youtube_dl/__init__.py` | argument parsing, help/version | — (hand-written) |
| 8 | `extractor/common` | `extractor/common.py` | `suitable`, `_search_regex`, og/meta, HTML5 media, format sorting | regex, url |
| 9 | `extractor/generic` | `extractor/generic.py` | direct media, HTML5, og:video, iframe | regex, url |
| 10 | `extractor/vimeo` | `extractor/vimeo.py` | config JSON, progressive formats | serde_json, regex |
| 11 | `downloader/http` | `downloader/http.py`, `downloader/common.py` | GET, Range, resume, retry, `.part` | ureq (rustls) |
| 12 | `ytdl` | `YoutubeDL.py` (`process_video_result`, `process_info`, `download`, `list_formats`) | orchestration, file naming, JSON/table output | serde_json |
| 13 | `main` | `youtube_dl/__main__.py` | entry point, exit codes | — |

Execution order: 0 → 1..4 → 5 → 6 → 7 → 8 → 9 → 10 → 11 → 12 → 13.
Each step is a separate commit after `cargo check` and `cargo test` pass.

`src/http.rs` is a shared transport (ureq + rustls) for both extractors
and the downloader; the Python version uses `urllib` in several places,
so it has no single matching module. Parity tests live in
`tests/golden_utils.rs`, `tests/golden_formats.rs`,
`tests/golden_extractors.rs` and `tests/golden_downloads.rs`; HTTP
fixtures are shared under `tests/fixtures/http/` with the server in
`tests/support/mod.rs`.

## 5. Dependencies

- `ureq` (TLS feature using **rustls**, not OpenSSL) — synchronous HTTP
  client.
- `serde` + `serde_json` — model and `--dump-json`.
- `url` — URL parsing/joining.
- `regex` — keeps the extractors' regex behavior.

Not used: `tokio`, `reqwest`, `openssl`, `native-tls`, `clap`,
`anyhow`. The CLI and error types are hand-written to keep the dependency
tree small.

## 6. Python parity testing strategy

Goldens are generated once from the original Python implementation by
`tools/gen_golden.py` (`PYTHONPATH=../youtube-dl-src`) and stored in
`rust/tubereap/tests/fixtures/golden/`. Rust tests do not need Python.

Comparison groups:

1. `sanitize_filename`, output template, `format_bytes`,
   `determine_ext`, `unescapeHTML`: input → output tables.
2. Format selection: same format list + `-f`, compare `format_id`.
3. Generic/Vimeo: static HTML/JSON fixtures, Python extractors called
   directly with `_download_webpage` monkeypatched, storing normalized
   info dicts; Rust compares the core fields.
4. `-F`: compare the table verbatim.
5. `--dump-json`: compare key-sorted JSON on the same fixtures.
6. Downloader: a small Python server records the `Range` header; compare
   the final file, `.part` size, behavior when the server ignores
   `Range`, and 416 handling.

Allowed differences (recorded in tests): JSON key order, download
progress messages, timestamps.

## 7. Risks and mitigations

- **Python missing on weak machines**: Python 3.14 is installed in
  Termux; goldens are committed, so CI/tests no longer depend on Python.
- **Slow `ring`/rustls builds on Termux**: TLS is only needed by the
  downloader module; earlier modules do not pull it in. If the build
  fails, fall back to testing the HTTP layer behind a `net` feature and
  document it.
- **Generic extractor is too large**: only the direct media/HTML5/og
  branches are ported; every other branch returns a clear `Unsupported`
  error.
- **Python 3.14 vs. old code differences**: goldens come from the pinned
  clone itself, not from memory or documentation.
- **No `unwrap` in production code**: errors flow through the `Error`
  enum; `unwrap`/`expect` are only used in tests.

## 8. MVP definition of done

- `cargo check` and `cargo test` pass on Termux.
- These commands work:
  - `tubereap -F <fixture-url>`
  - `tubereap --dump-json <fixture-url>`
  - `tubereap -f best -o '%(title)s-%(id)s.%(ext)s' <fixture-url>`
- Real resume: interrupt mid-file, run again, and the final file matches
  the full download byte for byte.
- README documents the source, license and out-of-scope items.

## 9. Implementation status (2026-12-07)

All MVP modules 0–13 are complete:

- `error`, `model`, `util/{text,filename,bytes,url,template}`,
  `format_select`, `cli`, `http`, `extractor/{common,generic,vimeo}`,
  `downloader/http`, `ytdl`, `main`.
- 78 tests (55 unit + 23 integration); `cargo check`, `cargo test`,
  `cargo clippy --all-targets` and `cargo fmt --check` are clean.
- Python goldens live in `tests/fixtures/golden/`; `cargo test` needs
  neither Python nor network access.

Live-network smoke test: `-F` against a direct HTTPS mp4 URL works
(rustls is functional). `vimeo.com` no longer serves `clip_page_config`
in its HTML, and the pinned Python build also fails on the live URL
(`HTTP 406`), so Vimeo is verified with static fixtures only — as
intended for the MVP.

The package and binary are both named `tubereap`; the Android wrapper is
described in `android/README.md`.

## 10. Android APK (2026-12-07)

- `android/TubeReap-0.1.0.apk` is a signed MVP build for
  `com.tubereap.app` (minSdk 21, targetSdk 28, arm64 binary) and is also
  attached to the `v0.1.0` GitHub release.
- The APK bundles the stripped release binary as an asset, extracts it to
  app-private storage on first launch, and runs it as a child process.
- The Java UI offers URL/format fields, paste and clear buttons,
  **List formats** and **Download** actions, a status line, a scrollable
  log, and a share-target intent filter for `text/plain`.
- The launcher icon is generated by `android/gen-icon.py` and committed
  as density-specific PNGs.
- Build with `bash android/build-apk.sh`; no Gradle or SDK manager is
  required. The script downloads the Android 28 platform jar on first use.
- Signing uses the committed `android/tubereap-release.keystore`
  (self-signed project key, password `tubereap`) so later builds can
  update the installed app in place. It is not suitable for Play Store
  release.
