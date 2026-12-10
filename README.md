# TubeReap

TubeReap is a lightweight media downloader written in Rust: paste a
direct media link (or a page URL) and save the video or audio file to
your device — no account, no installed extras, no tracking.

It ships as three pieces sharing one Rust core (`rust/tubereap`):

- a CLI for Termux and constrained environments,
- an Android app (`android/`),
- a web app (`webapp/`): an Axum server with a React frontend styled
  like Y2Mate, for downloading in the browser.

Designed for Android and resource-constrained environments first:
efficient resource usage, Termux compatibility, and validation over
resource-intensive builds.

## License

TubeReap is released under the **Unlicense** (public domain); see
`LICENSE`.

See `PLAN.md` for the architecture, module breakdown and roadmap.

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
1.0.0 (see `CHANGELOG.md`) can also fetch YouTube and other pages
server-side when external extraction tools are installed; see
`webapp/README.md`.
