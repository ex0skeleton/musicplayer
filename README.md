# MusicWiz

An open-source, dark charcoal-purple Android music player built with **Kotlin**, **Jetpack Compose**, and **Jetpack Media3** — featuring **OuterTune-inspired navigation and settings**, **YouTube playlist streaming** over Wi-Fi or mobile data, and **two-step permanent song deletion directly inside the lockscreen notification card**.

---

## Features

- **Dark Charcoal & Muted Plum Theme (Material 3)**
  - Deep charcoal-obsidian surfaces (`#100F14` / `#15131B`) paired with muted amethyst-plum accents (zero harsh neon), plus optional **Pure Black (OLED)**, **High Contrast**, **Dynamic Material You**, and **Light** modes.
- **Lockscreen & Notification Controls with Two-Step Permanent Delete**
  - Standard playback controls inside the media card: **Previous (left)**, **Play / Pause toggle (center)**, **Next (right)**, and **Delete**.
  - Clicking **Delete** updates the **same notification card** in-place to show `"Delete permanently?"` with **OK** and **Cancel** buttons — usable directly on the **lockscreen** without opening dialogs.
  - Supports silent permanent file removal on Android 11+ when **All files access** is granted in **Settings → Local Player Settings**.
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

### Commands

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

For release builds, configure your own local `keystore.properties` (excluded by `.gitignore`) — never commit signing keys or secrets to version control.

---

## Credits & License

- UI structure and navigation inspired by [OuterTune](https://github.com/OuterTune/OuterTune).
- YouTube extraction powered by [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor).
- Licensed under the **GNU General Public License v3.0** — see [LICENSE](LICENSE).
