# TubeReap

TubeReap is an experimental Rust port of
[youtube-dl](https://github.com/ytdl-org/youtube-dl), aiming to bring its
video and audio downloading capabilities to a lightweight, modern Rust
implementation.

Designed with Android and resource-constrained environments in mind,
TubeReap prioritizes efficient resource usage, compatibility with Termux,
and a development workflow that favors incremental validation over
resource-intensive builds.

The project aims to provide a maintainable, portable, and efficient
alternative while progressively implementing the functionality of the
original project.

## Origin and license

- Original source: youtube-dl, <https://github.com/ytdl-org/youtube-dl>,
  commit `41b8560994f9c9a6d1591cd48e0b5d768634b100`.
- youtube-dl is released under the **Unlicense** (public domain).
- This port is also released under the Unlicense; see `LICENSE`.
- Ported functions keep the original names and behavior and cite the
  Python source path in their doc comments.

See `PLAN.md` for the module breakdown, port order and testing strategy.

## Android app

A ready-to-install APK is attached to the
[v0.0.1A release](https://github.com/itsthazg/TubeReap/releases/tag/v0.0.1A)
and kept at `android/TubeReap-0.0.1A.apk`. Build and install notes are in
`android/README.md`.

## Website

The project landing page lives at <https://itsthazg.github.io/TubeReap/>,
published with GitHub Pages from the `docs/` directory. It is a static page
built with plain HTML, CSS and JavaScript; see `docs/README.md` to preview it
locally. The APK itself is distributed only through GitHub Releases.

A full web version of the Android app lives in `webapp/`: an Axum server
reusing the `tubereap` core, where the browser pastes a media URL, lists
formats and downloads through the server. It needs a running Rust server,
so it cannot be hosted on GitHub Pages; see `webapp/README.md` to run it
locally or deploy it for free (Cloudflare Tunnel, Render, VPS). Version
1.0.0 (see `CHANGELOG.md`) adds an optional `yt-dlp` bridge so YouTube
links download for real when `yt-dlp`/`ffmpeg` are installed server-side.
