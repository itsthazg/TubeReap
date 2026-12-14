# TubeReap for Android

The current APK is a WebView shell around the TubeReap web app. It shows the
same interface as `localhost:8080` — the Audio/Video/Other format picker,
MP4/MP3 options, bilingual legal dialogs, cookie banner, light/dark theme and
the `0.0.1A (ALPHA)` version — and hands downloads to Android's
DownloadManager.

- On the phone running the Termux server it loads `http://127.0.0.1:8080/`.
- On another device, or when the local server is not running, it falls back
  to <https://tubereap.serveousercontent.com/>.
- The app needs the TubeReap server (and, for the public URL, the Serveo
  tunnel) to be running. It is a client for the Rust download engine, not an
  offline standalone downloader.
- Files are saved in the public **Downloads** folder. Android shows the
  DownloadManager notification with progress and completion.
- Android 9+ (minSdk 28, targetSdk 37) using the system WebView.
- Package: `com.tubereap.app`, versionCode 3, versionName `0.0.1A (ALPHA)`.
- ABI: none; the APK contains only Java/DEX and resources.

## Build

From the repository root:

```sh
bash android/build-apk.sh
```

The script uses only Termux packages (`openjdk`, `aapt2`, `d8`, `apksigner`,
`zip`, `curl`). It downloads the Android 37 platform jar on first use into
`android/android.jar` (ignored by git).

Output: `android/TubeReap-0.0.1A.apk` (about 72 KB). The APK is gitignored
and is served by the web app at `/apk`. The buttons in the web UI use
`/apk?v=3` so browsers do not reuse a cached older APK.

The project release key is `android/tubereap-release.keystore` (self-signed
sideload key, alias/password `tubereap`). The current build is signed with
certificate SHA-256:

```
4394e801d95b9833cc3b279c8c7db9a8811ce8510ee589d39a3c4a6d30729e0d
```

If the installed copy was signed with an older key, uninstall it before
installing this APK.

## Legacy native app

The old standalone Java front end around the `tubereap` CLI is still in
`src/`, with its own manifest and build script:

```sh
bash android/build-native-apk.sh
```

Output: `android/TubeReap-0.0.1A-native.apk` (about 2.2 MB, arm64-v8a,
versionCode 2). It predates the current web UI and legal pages and only
handles direct `http(s)` media, so the WebView APK above is the supported
build.

## Scope

The WebView APK exposes everything the web app supports, including YouTube
through the server's `yt-dlp`/`ffmpeg` bridge. It requires network access to
the TubeReap server; it cannot download media by itself.
