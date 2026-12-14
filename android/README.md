# TubeReap for Android

The APK is a **native Android app** — Java views built in code, no WebView.
It mirrors the current web UI at `localhost:8080`: Overview / Download /
Log / Settings, the Audio / Video / Other format tabs with MP4 and MP3
choices, legal dialogs, cookie banner, EN/VI switch, boot screen and the
`0.0.1A (ALPHA)` version label.

- The UI is native. It calls the TubeReap Rust server's JSON API
  (`/api/health`, `/api/info`, `/api/download`) from Java, then hands the
  chosen format to Android's DownloadManager.
- Server selection: `http://127.0.0.1:8080` when the Termux server runs on
  this phone, otherwise <https://tubereap.serveousercontent.com/>.
- Extraction and remuxing (yt-dlp/ffmpeg, e.g. YouTube) still happen on the
  server, so the app needs network access to that server. Files are saved
  in the public **Downloads** folder with the system notification.
- Android 9+ (minSdk 28, targetSdk 37).
- Package: `com.tubereap.app`, versionCode 7,
  versionName `0.0.1A (ALPHA)`.
- No bundled native library: the APK is DEX + resources + font/string
  assets (about 504 KB).

`localhost:8080` remains the full web interface. This APK does not replace
it; both are clients of the same server.

## Build

From the repository root:

```sh
bash android/build-apk.sh
```

The script uses only Termux packages (`openjdk`, `aapt2`, `d8`, `apksigner`,
`zip`, `curl`). It downloads the Android 37 platform jar on first use into
`android/android.jar` (ignored by git).

Output: `android/TubeReap-0.0.1A.apk`. The APK is gitignored and is served
by the web app at `/apk`. The buttons in the web UI use `/apk?v=7` so
browsers do not reuse a cached older APK.

The project release key is `android/tubereap-release.keystore` (self-signed
sideload key, alias/password `tubereap`). The current build is signed with
certificate SHA-256:

```
4394e801d95b9833cc3b279c8c7db9a8811ce8510ee589d39a3c4a6d30729e0d
```

If the installed copy was signed with an older key, uninstall it before
installing this APK.

## Layout

- `src/com/tubereap/app/` — `MainActivity` (shell, DownloadManager,
  navigation), plus single-responsibility helpers extracted from it:
  `FileNamer` (file naming), `LegalDialogs`, `CookieBanner`,
  `HealthMonitor`. Screens depend on small segregated host interfaces
  (`OverviewHost`, `DownloadHost`, `LogHost`, `SettingsHost`) and on the
  `Api` abstraction implemented by `Server` — see `ARCHITECTURE.md`.
  `OverviewScreen`, `DownloadScreen`, `LogScreen`, `SettingsScreen`, plus
  the `Ui`/`Theme` toolkit ported to the current web CSS tokens. UI scale
  is 1 CSS px = 1 dp (text in DIP), with the web's 900/640/510/400px
  breakpoints — there is no width-based shrink factor.
- `assets/strings.json` — EN/VI copy generated from the web app's STR
  table, so the APK and the browser use identical wording.
- `assets/fonts/` — Be Vietnam Pro + IBM Plex Mono, same as the web app.

## Scope

The native APK exposes everything the web app supports, including YouTube
through the server's `yt-dlp`/`ffmpeg` bridge. It requires network access
to the TubeReap server; it cannot download media by itself.
