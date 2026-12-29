<p align="center">
  <img src="assets/logo.png" alt="YTM logo" width="240" />
</p>

<h1 align="center">YTM — YouTube Music, offline &amp; in the background</h1>

<p align="center">
  A tiny, open-source Android client for YouTube Music with background playback, a fully offline library and
  quality-selectable downloads. Built with Java, <a href="https://github.com/TeamNewPipe/NewPipeExtractor">NewPipeExtractor</a>
  and <a href="https://developer.android.com/media/media3">AndroidX Media3</a>.
</p>

---

## ✨ Features

| | |
|---|---|
| 🎵 **YouTube Music player** | The real `music.youtube.com` player inside a tuned WebView: browse, search and play any song or video from your account or without signing in. |
| 🔐 **Sign in with your YouTube account** | Sign in inside the app, or import a `cookies.txt` exported from a desktop browser if Google blocks WebView sign-in. |
| 🔓 **Permissions from the app** | Onboarding and Settings request notifications (download progress + playback controls) and battery-optimisation exemption. |
| ⬇️ **Download any YouTube video at any quality** | Paste a link (or tap **Download** while a song is open) to pick: audio-only at 48 / 128 / 160 kbps, progressive video (360p / 720p with audio), or high quality 1080p / 1440p / 2160p MP4 **merged with AAC audio on the device**. |
| 🎧 **Fully offline playback** | Everything you download lives in the app's private storage and plays from disk with **no internet connection** at all. |
| 🌙 **Background playback** | Music keeps playing with the screen off, the app minimised or swiped away, and even while another video/app is playing (see [below](#-background-playback)). |
| 💾 **Minimal storage** | Audio-only M4A (from ~48 kbps, roughly 1 MB per 3-minute song) is the default; storage-saver preference picks the smallest stream. |
| 🪶 **Tiny app** | Pure Java, no native libraries, no ffmpeg, no tracking, no ads, no server. R8 shrinks and obfuscates the release build. |

## 📱 Install

1. Download **`YTM-v1.0.0.apk`** from the [Releases](../../releases/latest) page (or from the artifacts of the latest green
   [Build Release APK](../../actions/workflows/build.yml) run).
2. On your phone allow *Install unknown apps* for your browser/file manager and open the APK.
3. Launch **YTM**, follow the three onboarding steps and tap **Start using YTM**.

> **Requirements:** Android 7.0 (API 24) or newer. Android 10+ is recommended.

## 🚀 Quick start

1. **Sign in (optional).** Tap **Sign in to YouTube Music** and log in with Google inside the app.
   Google sometimes refuses sign-in from embedded browsers; if that happens, export your `youtube.com` cookies on a
   desktop browser as a `cookies.txt` file, copy it to your phone and use **Import cookies.txt**.
   Searching, playing and downloading work without an account too.
2. **Allow notifications & disable battery optimisation.** Notifications show download progress and playback controls;
   the battery exemption keeps audio alive when the screen is off.
3. **Play music.** The **Music** tab is the real YouTube Music web player. When a song or video page is open,
   a **Download** bar appears above it.
4. **Download anything.** Tap **Download** on a song, or open **Downloads** and paste *any* YouTube link or video id.
   Pick a quality — the ★ row is your default quality (configurable in **Settings → Downloads & storage**).
5. **Go offline.** Everything you downloaded appears in **Library** and plays from local storage, with or without
   internet, in the background, with lockscreen/notification controls and a mini-player above the bottom bar.

## 🌙 Background playback

YTM makes background playback work in three different situations:

- **Screen off / locked / app minimised.** Downloads and offline playback use a Media3 `MediaSessionService`
  (`PlaybackService`) with a local wake lock and a media notification. The Music tab WebView is never paused and a
  document-start script reports the page as *visible* to the YouTube Music player, so it keeps playing when the
  screen goes off.
- **App swiped away.** `PlaybackService` deliberately stays alive in `onTaskRemoved` while something is playing.
- **Another video or app starts playing.** By default audio focus is not requested (`Play alongside other apps` in
  Settings), so YTM does not pause when another app plays sound — both keep playing together.

> **Phone switched off:** nothing can play while the phone is completely powered off — that is a physical limit of
> every app. Playback resumes as soon as the phone is turned back on. With the screen off, locked, the app swiped
> away, or another video playing, YTM keeps going.

## 🎚️ Download qualities

Quality options are resolved on the device by NewPipeExtractor; no third-party server ever sees your links or account.

| Group | What you get | Notes |
|---|---|---|
| **Audio only** | M4A 48 kbps (itag 139), M4A 128 kbps (itag 140), Opus 160 kbps (itag 251) | Smallest option, ideal for music. Storage-saver default is 48 kbps. |
| **Video with audio** | Progressive 360p / 720p MP4 (or WebM when MP4 is unavailable) | Single file, plays everywhere. |
| **High quality video** | 1080p, 1440p, 2160p MP4 video-only + best M4A audio track | **Merged on the device** into one MP4 by `Mp4Muxer` (mp4parser). If merging fails the video is kept (video-only). |
| **High quality video (WebM)** | 1080p+ WebM video-only | Kept as video-only (no audio) because WebM/Opus muxing is not supported by the built-in muxer. |

Downloads run in a foreground service with a progress notification, survive while the app is in the background, and
are indexed in `files/downloads/index.json`. Interrupted downloads are marked as failed after a restart and can be
retried.

## 🧩 How it works

```
┌──────────────────────────── MainActivity ────────────────────────────┐
│  MusicFragment      DownloadsFragment   LibraryFragment   Settings   │
│  (WebView + JS      (paste any link,    (offline files,   (account,  │
│   background spoof)  queue & progress)   Media3 playback)  perms,    │
│         │                  │                  │           storage)   │
│         ▼                  ▼                  ▼                      │
│  DownloadDialog ──► DownloadService ──► DownloadStore (index.json)   │
│         │                  │                                         │
│         ▼                  ▼                                         │
│  NewPipeExtractor    OkHttp + Mp4Muxer                               │
│                                                                      │
│  PlayerConnection ──► PlaybackService (Media3 MediaSessionService)   │
└──────────────────────────────────────────────────────────────────────┘
```

- **Web player**: `MusicFragment` loads `https://music.youtube.com/` with a Chrome mobile user agent, DOM storage,
  third-party cookies and autoplay enabled. `WebViewCompat.addDocumentStartJavaScript` injects a small script that
  spoofs `document.hidden` / `visibilityState` and ignores `visibilitychange`, which keeps the web player playing in
  the background.
- **Cookies**: `CookieImporter` parses Netscape `cookies.txt` (including `#HttpOnly_` lines) or a raw `Cookie:`
  header and injects cookies into the WebView `CookieManager` for `.youtube.com` / `.google.com`.
- **Extraction**: `Extractor` normalises watch / `youtu.be` / Shorts / live / `music.youtube.com` links, calls
  `StreamInfo.getInfo(...)` on a background thread and builds ranked audio / progressive / video-only options with
  size estimates.
- **Downloading**: `DownloadService` is a foreground `dataSync` service that streams over OkHttp to a `.part` file
  before renaming, reports progress into `DownloadStore`, and merges video-only MP4 + M4A with `Mp4Muxer`.
- **Playback**: `PlaybackService` is a Media3 `MediaSessionService` with an `ExoPlayer` configured with
  `C.WAKE_MODE_LOCAL`; `PlayerConnection` exposes a `MediaController` to the UI; local files play through `file://`
  URIs so no network is needed.
- **Theming**: Material 3 dark theme with YouTube-red accents; everything is vector XML except the launcher icon,
  which is generated by `tools/gen_icons.js` (pure JavaScript + `pngjs`).

## 🛠️ Building

Building happens **on GitHub Actions**, never on your phone.

Every push to `main` runs [`.github/workflows/build.yml`](.github/workflows/build.yml):

1. JDK 17 + Gradle 8.9 are installed on an Ubuntu runner.
2. A release signing key is prepared: it uses the repository secret `YTM_KEYSTORE_BASE64` (base64 of a `.jks`) if
   present, otherwise it generates a one-off key for that build.
3. `gradle :app:assembleRelease` builds the minified, resource-shrunk, signed APK.
4. The APK is uploaded as the `YTM-release-apk` artifact and copied to `dist/YTM-v1.0.0.apk` with `SHA256SUMS.txt`.
5. Pushing a `v*` tag (for example `v1.0.0`) additionally publishes a GitHub Release with the APK attached.

### Optional: stable signing key

To sign every release with the same key (so APKs update over each other), create a keystore once on a computer:

```bash
keytool -genkeypair -keystore release.jks -alias ytm -keyalg RSA -keysize 2048 -validity 10000
base64 -w0 release.jks > release.b64
```

Then add these repository secrets (**Settings → Secrets and variables → Actions**):

| Secret | Value |
|---|---|
| `YTM_KEYSTORE_BASE64` | contents of `release.b64` |
| `YTM_KEYSTORE_PASSWORD` | keystore password |
| `YTM_KEY_ALIAS` | `ytm` |
| `YTM_KEY_PASSWORD` | key password |

> Without the keystore secret, CI signs with a freshly generated key each run. Such APKs install fine, but Android
> will refuse to update an installed YTM with a differently signed build — uninstall first, or add the secrets.

### Building locally

```bash
export YTM_KEYSTORE_PATH=/path/to/release.jks
export YTM_KEYSTORE_PASSWORD=...
export YTM_KEY_ALIAS=ytm
export YTM_KEY_PASSWORD=...
gradle :app:assembleRelease      # or ./gradlew once a wrapper is generated
```

## 📂 Project layout

```
app/src/main/java/com/mrlivetv/ytm/
├── MainActivity.java          bottom-nav shell, mini player, WebView back handling
├── OnboardingActivity.java    sign-in + permissions + how-it-works
├── LoginWebActivity.java      in-app YouTube Music sign-in WebView
├── MusicFragment.java         YouTube Music web player with background-play script
├── DownloadDialog.java        quality picker bottom sheet
├── DownloadsFragment.java     paste-a-link + download queue
├── LibraryFragment.java       offline library
├── SettingsFragment.java      account, playback, downloads, permissions, about
├── DownloadAdapter.java       list adapter (downloads + library)
├── CookieImporter.java        cookies.txt / Cookie header import
├── CookieDialog.java          paste-cookies dialog
├── Perms.java                 notification + battery-optimisation helpers
├── Prefs.java / Ui.java / YtmApp.java
├── download/
│   ├── Extractor.java         link normalisation + quality ranking (NewPipeExtractor)
│   ├── ExtractorDownloader.java  OkHttp downloader for NewPipeExtractor
│   ├── DownloadService.java   foreground download queue
│   ├── DownloadStore.java     JSON index + listeners
│   ├── DownloadItem.java      persisted model
│   └── Mp4Muxer.java          MP4 video-only + M4A audio merge (mp4parser)
└── playback/
    ├── PlaybackService.java   Media3 MediaSessionService (foreground playback)
    ├── PlayerConnection.java  MediaController singleton
    └── Playback.java          play local files
tools/gen_icons.js             pure-JS logo + launcher icon generator
assets/logo.png, icon.png      generated logo artwork
.github/workflows/build.yml    release APK pipeline
```

## 🧪 Tech stack

- **Language:** Java 17 (pure Java — no Kotlin metadata version conflicts)
- **Min / target SDK:** 24 / 34, AGP 8.7.3, Gradle 8.9
- **Libraries:** AndroidX AppCompat, Material 3, Media3 ExoPlayer + Session 1.4.1, OkHttp 4.12.0,
  NewPipeExtractor v0.27.2 (JitPack), mp4parser isoparser 1.1.22, AndroidX WebKit 1.11.0
- **Release build:** R8 minify + resource shrinking, Java 17 core library desugaring (`desugar_jdk_libs_nio`)

## ⚠️ Notes & disclaimer

- YTM is an unofficial client and is **not affiliated with, endorsed by or sponsored by Google or YouTube**.
- Only download content you have the right to save. Respect YouTube's Terms of Service and your local copyright law.
- Streaming relies on the YouTube Music web player and download extraction relies on NewPipeExtractor; if YouTube
  changes something upstream, playback or extraction may need an app update.
- Nothing is uploaded anywhere: cookies, search terms, links and downloads stay on your device.

## 📄 License

[GPL-3.0](LICENSE) — because YTM builds on the GPL-licensed NewPipeExtractor.
