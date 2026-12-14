# MusicWiz

[![Release](https://img.shields.io/github/v/release/ex0skeleton/musicplayer?style=for-the-badge&color=6E5494)](https://github.com/ex0skeleton/musicplayer/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/ex0skeleton/musicplayer/ci.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/ex0skeleton/musicplayer/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-3E2E5C?style=for-the-badge)](LICENSE)

**MusicWiz** is a free, **open-source (GNU GPL v3.0)** Android music player designed for listeners who want complete control over both offline audio files and online YouTube playlists in one fast, distraction-free app.

### What It Does & Its Utilities
- **Unified Local & Online Playback:** Scan, browse, and play local audio files by Songs, Folders, Artists, Albums, or custom playlists, and stream public YouTube / YouTube Music playlists over Wi-Fi or mobile data.
- **Full Notification & Lockscreen Controls:** Control playback directly from the notification shade or lockscreen with **Previous**, **Play/Pause**, **Next**, **Shuffle**, **Loop Mode** (Off / All / Single), and **two-step OK/Cancel permanent song deletion** right inside the notification card.
- **Smart Library & Utilities:** Automatic resume of your last played track on startup, smart **Quick Picks** ranked by listen duration, non-skips, and favourites, animated Material 3 dark charcoal-plum UI, and local JSON backup & restore — with zero ads, trackers, or telemetry.

---

## Download

Get the latest signed Android APK (`MusicWiz-vX.Y.Z.apk`) directly from the **[GitHub Releases page](https://github.com/ex0skeleton/musicplayer/releases/latest)**:

1. Open **[Releases](https://github.com/ex0skeleton/musicplayer/releases/latest)** on your Android phone (Android 8.0 / API 26+).
2. Download **`MusicWiz-v<version>.apk`** from the release assets.
3. Tap the downloaded APK to install (allow **Install unknown apps** if prompted).

---

## Features

- **Dark Charcoal & Muted Plum Theme (Material 3)**
  - Deep charcoal-obsidian surfaces (`#100F14` / `#15131B`) paired with muted amethyst-plum accents (zero harsh neon), plus optional **Pure Black (OLED)**, **High Contrast**, **Dynamic Material You**, and **Light** modes.
- **Lockscreen & Notification Controls with Two-Step Permanent Delete**
  - Notification & lockscreen card controls in order: **Previous (left)**, **Play / Pause toggle**, **Next (right)**, **Shuffle**, **Loop mode** (Off / All / Single), and **Delete**.
  - Clicking **Delete** prompts **OK / Cancel** inside the **same notification card** (never interrupting inside the app). If permanent storage permission is needed on first use, the card prompts directly in-place and opens Android's permission screen (prompting to unlock first if locked).
- **YouTube & YouTube Music Playlist Streaming**
  - Paste any public YouTube or YouTube Music playlist URL or ID (`PL...`, `OLAK5uy_...`) on the Home screen, Playlists tab, Search, or via Android's **Share** sheet.
  - Streams audio tracks on demand over **Wi-Fi or Mobile Data** using `NewPipeExtractor` + Media3 `ResolvingDataSource`.
- **OuterTune-Style Navigation & Full Settings Architecture**
  - Adaptive bottom navigation bar / navigation rail (`NavigationSuiteScaffold`) with customizable & reorderable tabs: **Home**, **Songs**, **Folders**, **Artists**, **Albums**, **Playlists**, and **Library**.
  - Unified local + online YouTube **Search**, **Listening History**, **Queue management**, and persistent **Mini-Player** + expandable **Full Player Sheet**.
  - Complete Settings hierarchy:
    - **Library & Content** (mobile data streaming, read-only sync, listen & search history controls)
    - **Local Player Settings** (MediaStore rescan, scanner sensitivity, strict extensions, excluded folders, lockscreen delete permission)
    - **Appearance** (dark mode, pure black, high contrast, slim navbar, player backdrop style)
    - **Interface** (navigation tab toggle & ordering, default screen, swipe gestures, lyrics alignment/size)
    - **Player & Audio** (audio quality, seek steps, skip silence, error auto-skip, task-clear behavior)
    - **Backup & Restore** (local JSON export & import via Android Storage Access Framework)
    - **Storage** (cache limits & cleanup), **Experimental**, and **About**

---

## Tech Stack

- **Language:** Kotlin 2.3 (JVM 17)
- **UI:** Jetpack Compose, Material 3, Material 3 Adaptive (`NavigationSuiteScaffold`), Jetpack Navigation 3
- **Media & Background Service:** AndroidX Media3 (`ExoPlayer`, `MediaSessionService`, `DefaultMediaNotificationProvider`, `OkHttpDataSource`, `ResolvingDataSource`)
- **YouTube Extraction:** `NewPipeExtractor` + `OkHttp`
- **Persistence & Images:** Jetpack DataStore Preferences, `kotlinx.serialization`, Coil 3

---

## Permissions & Privacy

MusicWiz stores all settings, playlists, and history strictly on-device with no analytics, tracking, or external servers:

| Permission | Purpose |
|---|---|
| `INTERNET`, `ACCESS_NETWORK_STATE` | Stream YouTube playlists and search over Wi-Fi / mobile data |
| `READ_MEDIA_AUDIO` / `READ_EXTERNAL_STORAGE` | Scan and play local audio files on your device |
| `POST_NOTIFICATIONS`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Display persistent playback & lockscreen controls |
| `MANAGE_EXTERNAL_STORAGE` *(optional)* | Enable silent permanent file deletion from the lockscreen notification on Android 11+ |

---

## Building from Source

### Prerequisites
- Android Studio / JDK 17
- Android SDK Platform 36 (`compileSdk = 36`, `minSdk = 26`)

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug

# Build versioned release APK
./gradlew assembleRelease -PversionName=1.0.0 -PversionCode=10000
```

---

## Publishing a New GitHub Release

Pushing a version tag automatically runs [`.github/workflows/release.yml`](.github/workflows/release.yml), runs unit tests, builds `MusicWiz-v<version>.apk` + its `.sha256` checksum, and publishes them to GitHub Releases:

```bash
git tag v1.0.1
git push origin v1.0.1
```

### Optional: Permanent Release Signing Key
To keep the same signing certificate across app upgrades, add these encrypted **Repository Secrets** under **Settings → Secrets and variables → Actions**:
- `SIGNING_KEYSTORE_BASE64`: base64-encoded `.jks` keystore
- `SIGNING_STORE_PASSWORD`: keystore password
- `SIGNING_KEY_ALIAS`: key alias
- `SIGNING_KEY_PASSWORD`: key password

Never commit `.jks` / `.keystore` files or `keystore.properties` to version control (excluded via `.gitignore`).

---

## Credits & License

- UI structure and navigation inspired by [OuterTune](https://github.com/OuterTune/OuterTune).
- YouTube extraction powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
- Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
