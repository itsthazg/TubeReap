# TubeReap v0.0.1A (ALPHA) — Android

The Android app is now the TubeReap web app itself, packaged as a WebView
client. It is no longer the old native Java screens.

## What's new

- The APK opens the current web UI from `localhost:8080`: the
  Audio/Video/Other format picker, MP4 and MP3 choices, bilingual legal
  dialogs, cookie banner, light/dark theme and the `0.0.1A (ALPHA)` label.
- Local first: it uses `http://127.0.0.1:8080/` when the Termux server is
  running on the phone, and falls back to
  <https://tubereap.serveousercontent.com/> otherwise.
- Downloads use Android's DownloadManager, so files go to the public
  Downloads folder and continue in the background with a system
  notification.
- Edge-to-edge system bar handling on Android 15+.
- Package: `com.tubereap.app`, versionCode 3, versionName
  `0.0.1A (ALPHA)`, Android 9+ (minSdk 28, targetSdk 37).
- WebView must reach the TubeReap server (local Termux server or the public
  Serveo tunnel); the APK is a client, not an offline downloader.

## APK

- File: `TubeReap-0.0.1A.apk` (72,055 bytes)
- SHA-256:
  `dc7dac4554ccbeea65c8d467aff829192c794d15fdad9a779b00973bba3a8047`
- Download: <https://tubereap.serveousercontent.com/apk?v=3>
- Local: <http://localhost:8080/apk?v=3>
- Signed with the project self-signed release key (certificate SHA-256
  `4394e801d95b9833cc3b279c8c7db9a8811ce8510ee589d39a3c4a6d30729e0d`).
- If the installed copy was signed with an older key, uninstall it first.
- Not distributed through Google Play; allow installation from unknown
  sources before opening the APK.

## Legacy native build

The previous standalone native front end is still available from source:

```sh
bash android/build-native-apk.sh
```

Output: `android/TubeReap-0.0.1A-native.apk` (about 2.2 MB, versionCode 2,
arm64-v8a). It wraps the `tubereap` CLI and predates the new web UI, legal
pages and YouTube bridge.

## Source

<https://github.com/itsthazg/TubeReap>
