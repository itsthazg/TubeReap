# TubeReap for Android

A minimal Android front end that wraps the `tubereap` command-line binary.

- Enter or paste a media URL, or share a link to TubeReap from another app.
- **List formats** runs `tubereap -F URL`.
- **Download** runs `tubereap -f FORMAT -o ... URL`.
- Files are saved in the app-specific external directory shown at the top
  of the log (usually
  `/sdcard/Android/data/com.tubereap.app/files/`).
- The screen stays awake while a command is running.

The Rust binary is packaged as the app's native library
(`lib/arm64-v8a/libtubereap.so`). The installer extracts it into the
read-only native library directory, which is the only place Android 10+
still allows apps to `exec()`, so the app can target SDK 37 without
extracting the binary itself.

## Distribution

- APK: `android/TubeReap-0.0.1A.apk` (~2.2 MB)
- Also attached to the `v0.0.1A` GitHub release (alpha).
- Package: `com.tubereap.app`
- Android 9+ (minSdk 28, targetSdk 37)
- ABI: arm64-v8a only
- Signed with `android/tubereap-release.keystore` (self-signed project
  key, alias `tubereap`, password `tubereap`). Certificate SHA-256:
  `ac6148ce4f492da1d6d60e28230ffc0e2377ab60d95c70b4721d995b467ea246`.

The keystore is committed so future releases can update the installed app
in place. This is a self-signed sideload key, not a Play Store key.

## Build

From the repository root:

```sh
bash android/build-apk.sh
```

The script uses only Termux packages (`aapt2`, `d8`, `apksigner`, `zip`,
`openjdk`, `rust`). It downloads the Android 37 platform jar from the
`Sable/android-platforms` mirror on first use and stores it as
`android/android.jar` (not committed). The launcher icon and brand images
are committed as PNGs in `android/res/`.

Output: `android/TubeReap-0.0.1A.apk`.

## Scope

Only the MVP features of the CLI are available: direct media links,
HTML5/OG pages, Vimeo pages that still expose a page config, and
`http(s)` progressive formats. ffmpeg merging, HLS/DASH, DRM, playlists
and the other youtube-dl extractors are out of scope.

Vimeo's live site no longer exposes the legacy page config, so the
Android app is most useful with direct media URLs.
