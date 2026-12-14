# TubeReap v0.0.1A (ALPHA) — Android

The Android app is a **native** app (Java UI, no WebView) that mirrors the
current TubeReap web interface. The old WebView shell is removed.

## What's new

- Native Overview / Download / Log / Settings screens with the same theme
  tokens, fonts and EN/VI copy as `localhost:8080`.
- UIScale follows the web: CSS px map 1:1 to dp (no width-based shrink),
  text is sized in DIP like web px, page padding is
  `clamp(16px, 4vw, 32px)`, and layout switches at the same 900/640/510/400
  breakpoints as `styles.css` (hero tile, metric notes/gaps, meta card,
  format table columns and type sizes, step/advantage grids).
- No Download APK button inside the app anymore (removed from the
  Overview hero, the Settings panel and the footer); the web UI still
  offers the APK download. The launcher icon is now the web `icon.png`
  file itself (`@drawable/icon`, copied byte for byte at build time;
  the old generated `ic_launcher` mipmaps were removed).
- Code restructured along SOLID principles in both front ends (see
  `ARCHITECTURE.md` at the repo root): single-responsibility modules,
  data-driven format tabs, a shared segmented control, per-screen
  interfaces, and dependencies on abstractions (`Api`, host slices)
  instead of concrete classes. No behaviour or UI change.
- Audio / Video / Other format tabs, MP4 and MP3 choices (including
  generated MP3 bitrates), legal dialogs, cookie banner, boot screen and
  the `0.0.1A (ALPHA)` label.
- Talks to the TubeReap server API directly: `127.0.0.1:8080` when the
  Termux server runs on the phone, otherwise the public Serveo URL.
- Downloads use Android's DownloadManager, so files go to the public
  Downloads folder and continue in the background with a system
  notification.
- Edge-to-edge system bar handling on Android 15+.
- Package: `com.tubereap.app`, versionCode 8, versionName
  `0.0.1A (ALPHA)`, Android 9+ (minSdk 28, targetSdk 37).
- Extraction/remuxing (yt-dlp/ffmpeg) still runs on the server; the APK is
  a native client, not an offline downloader.

## APK

- File: `TubeReap-0.0.1A.apk` (630,271 bytes)
- SHA-256:
  `8c3946f5a08a81317574cbbe41ad0af487e0db9942d1b161d6463b8a37c297d2`
- Download: <https://tubereap.serveousercontent.com/apk?v=8>
- Local: <http://localhost:8080/apk?v=8>
- Signed with the project self-signed release key (certificate SHA-256
  `4394e801d95b9833cc3b279c8c7db9a8811ce8510ee589d39a3c4a6d30729e0d`).
- If the installed copy was signed with an older key, uninstall it first.
- Not distributed through Google Play; allow installation from unknown
  sources before opening the APK.

## Build

```sh
bash android/build-apk.sh
```

## Source

<https://github.com/itsthazg/TubeReap>
