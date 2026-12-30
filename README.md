<div align="center">

<img src="docs/images/logo.svg" width="96" alt="StreamShelf logo" />

# StreamShelf

**An open-source Stremio addon client, unified media shelf & BitTorrent/HTTP downloader for Android and Android TV.**

[![License: GPL-3.0](https://img.shields.io/badge/License-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android 8.0+](https://img.shields.io/badge/Android-8.0%2B%20%7C%20TV-3DDC84.svg)](#installation--permissions)
[![Stack: Rust + Compose](https://img.shields.io/badge/Engine-Rust%20%2B%20Compose-7CC4FA.svg)](#building-from-source)

[Getting Started](#getting-started) · [Features](#features) · [Backup & Restore](#backup--restore) · [Android TV](#android-tv) · [Privacy](#privacy--incognito-mode) · [Credits](#credits--third-party-libraries) · [Building](#building-from-source)

</div>

---

**StreamShelf** pairs a Jetpack Compose interface with a native Rust core (`stremio-core`, `fastdl`, and a streaming-tuned `librqbit`) and an AndroidX Media3 + FFmpeg (`nextlib`) player. It works with **any** Stremio addon setup—debrid, P2P torrents, direct HTTP, or custom catalog/metadata addons—with zero telemetry, zero ads, and no hardcoded server URLs.

> **First independent release (`v1.0.0`, package ID `io.github.sudiptasn.streamshelf`):** Moving from `VeloDL v0.7.8.0-plus`? Export a backup in `v0.7.8.0-plus` (**Settings → Backup & Restore**), then tap **Restore from backup JSON** during StreamShelf's **Getting Started** intro (or in **Settings**). Both `velodl-backup` and `streamshelf-backup` JSON files are supported, and existing `Download/VeloDL` and `Download/StreamDL` media folders remain discoverable automatically.

---

## Getting Started

New to StreamShelf? Pick whichever setup flow suits you—every step is optional.

### 1. Install the APK
Download the latest `arm64-v8a` APK from **Releases** and install it on Android 8.0+ (phones, tablets, or Android TV). Uses the independent `io.github.sudiptasn.streamshelf` package ID (`.tv` suffix for dedicated TV builds).

### 2. Getting Started Intro (Sign In or **Skip**)
On first launch, a swipeable **Getting Started** intro walks through StreamShelf's core features (with a **Skip** button always visible at the top right and a **Restore from backup JSON** shortcut on the Offline slide):
- **Sign in with Stremio** (email/password, browser login, or **QR code on Android TV**) to sync your installed addons, library, and watch progress.
- **Or tap _Skip_ / _Continue as guest_** to jump straight into the app without an account—perfect for local media playback, manual `.torrent` / `magnet:` downloads, or adding addons locally.

### 3. Add Addons *(skip if you already signed in or only use local files)*
- **Bring your own addons:** Open **Settings → Addons** to browse the directory, paste any `manifest.json` URL, or open a `stremio://` link. Drag rows to set priority across Home, search, and streams.
- **Optional AIOStreams Auto Preset:** Open **Settings → AIOStreams Auto Preset** to generate a clean 1080p unified addon config (with optional HTTP fallback and Hindi/Bengali Family variant). Choose your own password, then save the generated UUID for later edits in AIOStreams.

### 4. Configure Downloads & Local Folders *(optional)*
- Downloads default to `Download/StreamShelf` (pre-existing `Download/VeloDL` and `Download/StreamDL` files stay discoverable automatically).
- Open **Settings → Local Library** to point StreamShelf at existing movie/show folders, or pick any custom phone/SD-card folder directly without extra nested subfolders.

### 5. Back Up Before Updating Package IDs
Open **Settings → Backup & Restore → Back up settings & data** to export a portable `streamshelf-backup-*.json` file. On a fresh installation, tap **Restore from backup** to bring back your themes, feed layout, player/subtitle settings, tracker lists, uploader order, and (if opted in) addon URLs.

---

## Features

### Browse, Discovery & Library
- **Addon-Agnostic Addon Support:** Works with any Stremio addon setup—no locked-in server URLs or mandatory presets.
- **More Like This & Movie Collections:** Dynamically discovers recommendations and movie collections from installed metadata/catalog addons, falling back to public Cinemeta when needed.
- **Customizable Home & Discover Feeds:** Toggle the auto-rotating Featured hero carousel and Continue Watching row, reorder or hide individual Home rows and Discover catalogs, and blur unwatched episode thumbnails to avoid spoilers.
- **Library Filtering & Batch Watched Sync:** Filter by media type, `In progress`, `Watched`, or `Not watched`, sort by recent/title/most watched, and batch-mark whole seasons or shows watched/unwatched.

### Downloads & Unified Local Library
- **BitTorrent (`librqbit`) & Segmented HTTP (`fastdl`):** Speed profiles (`Ultra Fast`, `Fast`, `Balanced`, `Custom`), adaptive HTTP auto-tuning, pause/resume/cancel/retry, and persistent background queue notifications.
- **Play While Downloading:** Jump into active downloads directly from **Downloads** or title details *(note: active torrent playback requires online connectivity in this release; HTTP streaming currently pulls from the remote stream URL rather than partial `.staging` chunks)*.
- **Grouped Show Downloads:** Active episodes from the same series collapse into one expandable card with combined progress, speed, ETA, and group controls, displaying release filename and source details.
- **Smart, Season & Collection Downloads:** Use `↓ SXX` on seasons or **Download collection** on movie collections with configurable size limits, resolution caps (`720p` / `1080p` / `4K`), minimum seeders, torrent/HTTP priority, and an editable **Uploader priority order**.
- **`magnet:` & `.torrent` File Handling:** Open `magnet:` links or `.torrent` files via the system chooser or the `+` button in **Downloads** to pick individual files, preview organized paths, and **Download** or **Stream** directly.
- **Tracker Management:** Optional curated tracker injection (automatically skipped for private torrents) with 6 built-in lists, custom `.txt` list URLs, individual trackers, daily auto-sync, and live latency checks.
- **Local Library & Smart Categorize:** Read-only scanning of existing folders with filename parsing (`S01E01`, `1x02`, `YYYY`), Cinemeta matching, deduplicated unified downloads view, and dry-run **Smart categorize** into `Shows/<Show (Year)>/Season XX/`, `Movies/<Collection Name>/`, and `Movies/<Movie (Year)>/`.

### Cinema Player & Subtitles
- **Media3 ExoPlayer + `nextlib` FFmpeg:** Hardware decoding first with live-toggleable **Software (FFmpeg)** decoding for AC-3, E-AC-3, DTS, TrueHD, 10-bit HEVC, and ASS/SSA subtitles.
- **Stremio-Style Controls & Gestures:** Configurable seek step (`1–120s`), double-tap & horizontal seek swipes, brightness/volume swipes, hold-for-`2×` speed, crop modes (`Fit`, `Fill`, `Stretch`), swipe-to-unlock, PiP, and external player handoff.
- **In-Player Drawers & Quick Settings:** Switch audio/subtitle tracks, pick another stream mid-playback, browse Season Overview & episodes, tweak **±0.25s subtitle sync delay**, or adjust **Autoplay**, **Subtitles off by default**, and **Software decoder** live in a cinema-dark panel.
- **Numeric Subtitle Styling:** `1 sp`–`40 sp` font sizing, colors (`White`, `Yellow`, `Cyan`, `Green`), backdrop (`Outline`, `Box`, `Solid`), bold toggle, and vertical position.
- **Skip Intro & Next Episode:** Detects intro/outro markers via embedded chapters and online lookup (cached offline), with a countdown **Next Episode** card and local-first `#1 → #2 → #3` stream fallback.
- **Live TV & Background Audio:** Supports live TV channels (DVR seek-back / "Go live" + auto-reconnect) and background foreground audio playback.

### Themes & Customization
- **8 Curated Palettes (Dark, Light & System):** *Starry Night* (default), *Rosey AMOLED*, *Noctalia Classic*, *Tokyo Night Storm*, *Catppuccin Lavender*, *Rosé Pine Moon*, *Lilac AMOLED*, and *Aura*.
- **True Black (AMOLED) Toggle:** Snaps near-black dark-mode surfaces to pure `#000000` with crisp borders and glass navigation bars.

---

## Backup & Restore

Available in **Settings → Backup & Restore**:
- Exports a portable, typed JSON file (`streamshelf-backup-*.json`) covering app preferences, themes, Home/Discover feed layout, player/subtitle settings, download & torrent options, tracker lists, uploader priority, offline intro segment cache, privacy toggle, and plain filesystem folder paths. Also imports legacy `velodl-backup-*.json` files seamlessly.
- **Optional addon URLs:** Off by default because addon URLs may contain private debrid/API tokens. When included and restored, missing addons are installed and reordered to match.
- **Never exported:** Stremio passwords, session tokens, Android Keystore keys, and WorkManager job IDs. Package-scoped SAF `content://` folder permissions are safely skipped on restore so moving to a new package name never breaks storage—just re-pick those folders afterward.

---

## Android TV

Dedicated Leanback / D-pad interface (`TvHome`, `TvTitle`, `TvPlayer`, `TvDownloads`, `TvSettings`) with:
- **QR code Stremio sign-in** (no remote typing required)
- **Live TV & TV Settings** side panel (smart download limits, storage folder, autoplay, licenses)
- **32-bit & 64-bit box support** (`arm64-v8a` or `armeabi-v7a`, optional `-PtvBuild` suffix)

---

## Privacy & Incognito Mode

- **Zero backend servers, analytics, ads, or telemetry.** See [PRIVACY.md](PRIVACY.md) for full details.
- **On-device encryption:** Stremio session tokens, addon URLs, and queued stream links are encrypted with an Android Keystore key (excluded from cloud backup and device transfer).
- **Incognito mode (`Settings → Privacy`):** Keeps addons, search, and playback working while pausing progress reporting, watch history, watched marks, and recent searches.

---

## Installation & Permissions

- **Minimum OS:** Android 8.0 (API 26) or newer (phones, tablets, and Android TV).
- **Optional permissions:**
  - *Notifications (Android 13+):* Background download progress and media playback controls.
  - *All Files Access:* Only if you want direct scanning of folders such as `Download/Movies` without SAF overhead.

---

## Building from Source

Prerequisites: **JDK 25**, **Android SDK 37.2**, **Android NDK 29.0.14206865**, **Rust** (`aarch64-linux-android` / `x86_64-linux-android`), and **`cargo-ndk`**. Full setup details live in [docs/BUILD.md](docs/BUILD.md).

```bash
# Release APK with full Rust core (arm64-v8a)
cd android
./gradlew :app:assembleRelease -PdebugSigned -PrustAbis=arm64-v8a
```

```bash
# Kotlin/Compose host unit tests (no Rust toolchain required)
cd android
./gradlew :shared:testAndroidHostTest :app:testDebugUnitTest -PskipRust --no-daemon
```

Output APK: `android/app/build/outputs/apk/release/app-release.apk`.

---

## Credits & Third-Party Libraries

This project stands on the shoulders of many open-source authors and projects. Every upstream base, adapted file, library, font, and sample asset is credited below:

### Upstream Base & Adapted Code
| Project / Author | License | Usage in this repo |
|---|---|---|
| **[StreamDL](https://github.com/AdamCelermajer/streamdl)** by Adam Celermajer | GPL-3.0 | Upstream fork base (core Rust/Kotlin architecture, UI, `fastdl`, offline queue, and download engine foundation) |
| **[Noam Celermajer](https://github.com/Noamcelermajer/iptv-android)** | MIT | Android TV UI, Live page, 32-bit TV builds, and adapted QR encoder (`Qr.kt` — Copyright (c) 2026 Noamcelermajer) |
| **[librqbit](https://github.com/ikatson/rqbit)** & `librqbit-tracker-comms` (`9.1.0`) by Igor Katson | Apache-2.0 | Modified streaming BitTorrent crates vendored in `rust/librqbit`, `rust/librqbit-sha1`, and `rust/librqbit-trackers` (see [`CHANGES.md`](rust/librqbit/CHANGES.md)) |
| **[AOSP Material Icons Extended](https://developer.android.com/jetpack/compose/designsystems/material)** | Apache-2.0 | Copied vector icon definitions in `LiveIcons.kt` and `MaterialIcons.kt` (Copyright 2025 The Android Open Source Project) |

### Core Libraries & Frameworks (Dependencies)
| Library | License | Role |
|---|---|---|
| **[stremio-core](https://github.com/Stremio/stremio-core)** (`stremio-core-web-v0.70.1`) | MIT | Stremio account, addons, catalogs, meta, streams, and library models |
| **[nextlib](https://github.com/anilbeesetti/nextlib)** (`nextlib-media3ext`, FFmpeg & libass) | GPL-3.0 | Software audio/video decoding and ASS/SSA subtitle rendering |
| **[AndroidX Media3](https://github.com/androidx/media)** (ExoPlayer, HLS, DASH, OkHttp, UI, Session) | Apache-2.0 | Media playback engine, Picture-in-Picture, and foreground media sessions |
| **[Jetpack Compose](https://developer.android.com/compose)** & **[Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)** | Apache-2.0 | Shared UI, Material 3, Navigation, Lifecycle, and adaptive layouts |
| **[Coil 3](https://github.com/coil-kt/coil)** | Apache-2.0 | Poster/backdrop image loading with memory and disk caching |
| **[UniFFI](https://github.com/mozilla/uniffi-rs)** | MPL-2.0 | Rust ↔ Kotlin binding generator |
| **[JNA](https://github.com/java-native-access/jna)** | Apache-2.0 / LGPL-2.1 | Native bridge loading on Android |
| **Rust ecosystem** (`tokio`, `reqwest`, `rustls`, `ring`, `rusqlite`, `serde`, `serde_json`, `chrono`, `percent-encoding`, `sha2`, `bitvec`, `thiserror`, `anyhow`, `url`, `hex`, `base64`, `itertools`) | MIT / Apache-2.0 / ISC | Async runtime, HTTP/TLS networking, SQLite persistence, serialization, and cryptography |
| **Kotlinx** (`coroutines`, `atomicfu`), **AndroidX** (`core-ktx`, `activity-compose`, `datastore-preferences`, `navigation-compose`), **Ktor** (iOS target), **JUnit 4** | Apache-2.0 / EPL-1.0 | Concurrency, preferences, networking, and host unit testing |

### Fonts, Services & Test Media
- **Typefaces (Android TV):** **Albert Sans** and **Alumni Sans** — licensed under **SIL Open Font License 1.1** (bundled in `android/app/src/main/assets/licences/`).
- **Public Metadata & Segment APIs:** Cinemeta (fallback metadata/posters/catalogs), IntroDB & IntroHater (online intro/outro segment lookup when available), and user-configurable public tracker lists (inspired by Motrix).
- **Debug Test Clip & Sample Media:** *Big Buck Bunny* and *Sintel* (© Blender Foundation, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/)); *Cosmos Laundromat*, *Elephants Dream*, and *Spring* (© Blender Foundation, [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)).

---

## License

StreamShelf is free software distributed under the [GNU General Public License v3.0](LICENSE). Vendored and linked third-party libraries remain under their respective licenses listed above.
