# TubeReap v0.0.1A (ALPHA) — Android

The Android app is a **native** app (Java UI, no WebView) that mirrors the
current TubeReap web interface. The old WebView shell is removed.

## What's new

- Native Overview / Download / Log / Settings screens with the same theme
  tokens, fonts and EN/VI copy as `localhost:8080`.
- Audio / Video / Other format tabs, MP4 and MP3 choices (including
  generated MP3 bitrates), legal dialogs, cookie banner, boot screen and
  the `0.0.1A (ALPHA)` label.
- Talks to the TubeReap server API directly: `127.0.0.1:8080` when the
  Termux server runs on the phone, otherwise the public Serveo URL.
- Downloads use Android's DownloadManager, so files go to the public
  Downloads folder and continue in the background with a system
  notification.
- Edge-to-edge system bar handling on Android 15+.
- Package: `com.tubereap.app`, versionCode 4, versionName
  `0.0.1A (ALPHA)`, Android 9+ (minSdk 28, targetSdk 37).
- Extraction/remuxing (yt-dlp/ffmpeg) still runs on the server; the APK is
  a native client, not an offline downloader.

## APK

- File: `TubeReap-0.0.1A.apk` (532,236 bytes)
- SHA-256:
  `c341b7eae0d84c952559d7afdea4e2610b679b5ff902463d20e9bbfc6acee787`
- Download: <https://tubereap.serveousercontent.com/apk?v=4>
- Local: <http://localhost:8080/apk?v=4>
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
