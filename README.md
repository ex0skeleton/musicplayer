# MusicWiz

[![Release](https://img.shields.io/github/v/release/ex0skeleton/musicplayer?style=for-the-badge&color=6E5494)](https://github.com/ex0skeleton/musicplayer/releases/latest)
[![Android CI](https://img.shields.io/github/actions/workflow/status/ex0skeleton/musicplayer/ci.yml?branch=main&style=for-the-badge&label=CI)](https://github.com/ex0skeleton/musicplayer/actions/workflows/ci.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-3E2E5C?style=for-the-badge)](LICENSE)

**MusicWiz** is a free, **open-source (GNU GPL v3.0)** Android music player built for effortless offline and online listening with high-contrast glassmorphism styling.

### What It Does & Its Utilities
- **Unified Local & Online Playback:** Scan, organize, and play local audio files by Songs, Folders, Artists, Albums, and custom playlists, and stream public YouTube / YouTube Music playlists over Wi-Fi or mobile data.
- **System Media Notification & Lockscreen Controls:** Placed in Android's native media controls carousel on Quick Settings and Lockscreen with **Previous**, **Play/Pause**, **Next**, **Loop Mode** (Off / All / Single), and **two-step OK/Cancel permanent song deletion** right inside the card.
- **Smart Library & Utilities:** Automatic resume of your last played song on startup, smart **Quick Picks** ranked by listen duration, non-skips, and favourites, swipeable mini-player gestures (push up to expand, pull down to stop), frosted glass Material 3 UI, and local JSON backup & restore — with zero ads, trackers, or telemetry.

---

## Download

Get the latest signed Android APK (`MusicWiz-vX.Y.Z.apk`) directly from the **[GitHub Releases page](https://github.com/ex0skeleton/musicplayer/releases/latest)**:

1. Open **[Releases](https://github.com/ex0skeleton/musicplayer/releases/latest)** on your Android phone (Android 8.0 / API 26+).
2. Download **`MusicWiz-v<version>.apk`** from the release assets.
3. Tap the downloaded APK to install (allow **Install unknown apps** if prompted).

---

## Features

- **Glassmorphism Material 3 Interface**
  - Translucent frosted cards with crisp contrast, smooth slide/spring transitions, plus **Pure Black (OLED)**, **High Contrast**, **Dynamic Material You**, and **Light** modes.
- **Lockscreen & Notification Controls with Two-Step Permanent Delete**
  - Uses Android's native `MediaStyle` carousel (`Play/Pause`, `Previous`, `Next`, `Loop: Off / All / Single`, and `Delete`).
  - Clicking **Delete** updates the **same card** in-place to **OK / Cancel** (never interrupting inside the app). On first use without storage permission, the card prompts directly in-place and opens Android's permission screen (asking to unlock first if locked).
- **YouTube & YouTube Music Playlist Streaming**
  - Collapsible **YouTube Playlist Player** dropdown on Home with **Paste Link**, **Load Playlist**, and **Play Playlist** actions, plus Search & Android Share integration over **Wi-Fi or Mobile Data**.
- **Customizable Navigation & Settings**
  - Adaptive bottom navigation bar / rail with reorderable tabs (**Home**, **Songs**, **Folders**, **Artists**, **Albums**, **Playlists**, **Library**).
  - Full Settings suite: **Library & Content**, **Local Player Settings**, **Appearance**, **Interface**, **Player & Audio**, **Backup & Restore**, **Storage**, **Experimental**, and **About**.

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
./gradlew assembleRelease -PversionName=1.0.2 -PversionCode=10002
```

---

## Publishing Releases & In-Place Updates

Pushing a version tag automatically runs [`.github/workflows/release.yml`](.github/workflows/release.yml), runs unit tests, builds `MusicWiz-v<version>.apk` + its `.sha256` checksum, and publishes them to GitHub Releases:

```bash
git tag v1.0.2
git push origin v1.0.2
```

### Important: Consistent Signing for In-Place Updates
Android only allows updating an installed APK without uninstalling first if the new APK is signed with the **same release certificate**.
If signing secrets are not configured, CI generates a temporary keystore per run (which causes Android to require uninstalling before installing a newer version).

To enable seamless in-place updates across all future releases, add these 4 encrypted **Repository Secrets** in **GitHub → Settings → Secrets and variables → Actions**:
- `SIGNING_KEYSTORE_BASE64`: base64-encoded `.jks` keystore
- `SIGNING_STORE_PASSWORD`: keystore password
- `SIGNING_KEY_ALIAS`: key alias
- `SIGNING_KEY_PASSWORD`: key password

Never commit `.jks` / `.keystore` files or `keystore.properties` to version control (excluded via `.gitignore`).

---

## Credits & License

- YouTube extraction powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
- Built with [AndroidX Media3](https://developer.android.com/media/media3).
- Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
