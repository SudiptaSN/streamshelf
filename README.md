<div align="center">

<img src="docs/images/logo.svg" width="96" alt="StreamShelf logo" />

# StreamShelf

**An open-source Stremio addon client, unified media shelf & BitTorrent/HTTP downloader for Android and Android TV — powered by a native Rust core.**

[![Latest Release](https://img.shields.io/github/v/release/SudiptaSN/streamshelf?label=release&color=FF8CB3)](https://github.com/SudiptaSN/streamshelf/releases/latest)
[![CI](https://github.com/SudiptaSN/streamshelf/actions/workflows/ci.yml/badge.svg)](https://github.com/SudiptaSN/streamshelf/actions/workflows/ci.yml)
[![Tests](https://img.shields.io/badge/tests-549%20passing-3DDC84.svg)](docs/ARCHITECTURE.md#verification-matrix)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
[![Platform: Android 8.0+ | TV](https://img.shields.io/badge/Android-8.0%2B%20%7C%20TV-3DDC84.svg)](#installation--permissions)
[![Stack: Rust + Compose](https://img.shields.io/badge/stack-Rust%20%2B%20Compose-7CC4FA.svg)](docs/ARCHITECTURE.md)

[**Download Latest APK**](https://github.com/SudiptaSN/streamshelf/releases/latest) · [Architecture](docs/ARCHITECTURE.md) · [Screenshots](#screenshots) · [Features](#features) · [Getting Started](#getting-started) · [Building](#building-and-testing) · [Changelog](CHANGELOG.md) · [Credits](#credits--upstream-attribution)

</div>

---

**StreamShelf** (`io.github.sudiptasn.streamshelf`) pairs a **Jetpack Compose / Compose Multiplatform** UI with a **native Rust core** (`stremio-core 0.72.0`, adaptive segmented HTTP `fastdl`, and a streaming-tuned `librqbit 9.1.0`) and an **AndroidX Media3 + FFmpeg (`nextlib`)** player. It works with **any** Stremio addon setup—debrid, P2P torrents, direct HTTP, or custom catalog addons—with zero backend servers, zero ads, and zero telemetry.

---

## What Makes It Non-Trivial

StreamShelf tackles several systems-engineering problems that ordinary media wrappers avoid:

- **Streaming-tuned BitTorrent (`rust/librqbit`):** Replaces whole-piece pipelining with **16 KB block-level piece sharing**, hedged requests for stalled blocks, RTT/throughput-paced queues, and container-aware lookahead (4% of file, 48–160 MB + early tail fetch for MKV/MP4 indexes) — plus offline playback of buffered torrent pieces.
- **Priority & adaptive HTTP downloading (`rust/fastdl` + `downloads/server.rs`):** Implements `Mode::InOrder` weighted scheduling (`[8, 3, 1]` shares), per-host concurrency learning with exponential backoff, `7 s` stall-swap, synced partial durability, and a **loopback HTTP byte-range server** that streams completed `.staging` ranges directly from disk while proxying missing chunks and refreshing expired URLs mid-playback.
- **Atomic multi-profile state & deduplicated storage (`profiles.rs` + `offline/db.rs`):** Native Stremio account profiles with 4-digit PIN auth swap atomically (flush offline writes → load target → commit in one step, never stranding the user on failure). SQLite WAL **schema v6** stores one physical file row per video with a `download_profiles` join table tracking per-profile ownership, resume position, and watched state.
- **Zero-trust local storage & verified self-updates (`ctx.rs` + `UpdateChecker.kt`):** Encrypts session tokens, addon URLs, and queued stream links with `ring` AEAD + Android Keystore (`SEAL_MAGIC = b"SSF1"` AAD). In-app updates verify the release **SHA-256** digest before handing off to the installer.
- **Hardened cinema playback (`android/app/.../player/`):** Hardware-first Media3 + `nextlib` (FFmpeg/`libass`) with a `64 KiB` `ReadAhead` wrapper for high-bitrate MKV/TrueHD files, forced-PCM `DecodedSound` sink fallback, `DisplayRateMatcher`, Dolby Vision → HEVC fallback, audio delay (`−1000..+1000 ms`), and RAM-scaled buffers.

Read the full deep dive — including design tradeoffs, module LOC breakdown, and an honest **upstream vs. original engineering** table — in [**docs/ARCHITECTURE.md**](docs/ARCHITECTURE.md).

---

## Architecture

```mermaid
flowchart TB
    subgraph UI["Kotlin / Compose Multiplatform"]
        Shared["android/shared<br/>UI (Phone + TV), ViewModels, 8 Themes,<br/>Profiles, Backup, SHA-256 Updater"]
        App["android/app<br/>Media3 + nextlib (FFmpeg/libass),<br/>ReadAhead, DecodedSound, WorkManager"]
    end

    Bridge["UniFFI 0.33.0 Bridge<br/>android/bridgeapi (panic=unwind boundary)"]

    subgraph Core["Native Rust Core (rust/)"]
        Stremio["stremio-core 0.72.0<br/>Atomic Profiles, PIN Auth, Addons"]
        Downloads["downloads/<br/>Queue Supervisor + Loopback Range Server"]
        Fastdl["fastdl<br/>Segmented HTTP, Mode::InOrder, Host Learner"]
        Torrents["torrents/ + librqbit 9.1.0 (mod)<br/>Block Sharing, Pacing, Streaming Server"]
        Offline["offline/ + ctx.rs<br/>SQLite WAL v6 + SSF1 Keystore AEAD"]
    end

    Shared --> Bridge
    App --> Shared
    App --> Bridge
    Bridge --> Stremio
    Bridge --> Downloads
    Bridge --> Torrents
    Bridge --> Offline
    Downloads --> Fastdl
    Downloads --> Torrents
    Downloads --> Offline
    Torrents --> Offline
```

---

## Screenshots

> **Screenshots coming soon** — real phone captures will be placed in [`docs/images/screenshots/`](docs/images/screenshots/README.md).

| Home & Hero | Title Details & Collections | Downloads & Queue | Cinema Player | Settings & Themes |
| :---: | :---: | :---: | :---: | :---: |
| *`home.png`*<br/>Featured hero, rows & glass nav | *`detail.png`*<br/>Inline trailer, seasons & More Like This | *`downloads.png`*<br/>Grouped series, speeds & local shelf | *`player.png`*<br/>Controls, drawers & subtitle styling | *`settings.png`*<br/>8 palettes, AMOLED & uncapped engine |

<!--
Once phone screenshots are added to docs/images/screenshots/, replace the table above with:

| Home | Detail | Downloads | Player | Settings |
| :---: | :---: | :---: | :---: | :---: |
| ![Home](docs/images/screenshots/home.png) | ![Detail](docs/images/screenshots/detail.png) | ![Downloads](docs/images/screenshots/downloads.png) | ![Player](docs/images/screenshots/player.png) | ![Settings](docs/images/screenshots/settings.png) |
-->

---

## Features

### Discovery, Profiles & Library
- **Addon-agnostic Stremio client:** Works with any Stremio addon setup—no locked-in server URLs or mandatory presets. Optional **AIOStreams Auto Preset** wizard creates a clean 1080p config using your own password.
- **Native Stremio profiles & Guest mode:** List, create, edit, and delete profiles, lock with a **4-digit PIN**, switch atomically, or browse privately in **Guest / Incognito** mode without tracking progress or watch history.
- **Customizable Home & Discover:** Auto-rotating Featured hero carousel, toggleable Continue Watching, reorderable/hideable rows and catalogs, spoiler-blur for unwatched episode thumbnails, and **More Like This** + movie collections.
- **Library filtering & batch sync:** Filter by media type, `In progress`, `Watched`, or `Not watched`; sort by recent, title, or most watched; batch-mark whole seasons or shows with confirmation and Undo.

### Downloads, Torrents & Local Shelf
- **Unified BitTorrent & HTTP engine:** Speed profiles (`Ultra Fast`, `Fast`, `Balanced`, `Custom`), adaptive HTTP auto-tuning, **priority `Mode::InOrder` downloads**, persistent notifications, and a sanitized 150-entry **Download Log**.
- **Uncapped custom engine settings (`v1.3.1`):** No arbitrary upper limits on **Max peers per torrent**, **Parallel torrent files**, **Peer connect timeout**, **Max trackers / torrent**, **HTTP parallel files**, or **HTTP connections / file** — plus `0 = Unlimited` for peers, parallel torrents, and trackers. *(Note: `fastdl` retains internal HTTP safety ceilings of 32/file and 64/host.)*
- **Play while downloading:** Loopback HTTP range server plays buffered `.staging` bytes immediately and proxies unbuffered chunks; already-buffered torrent pieces also play while offline.
- **Smart, season & collection downloads:** `↓ SXX` season packs and **Download collection** with size/resolution/seeder rules, editable **Uploader priority order**, multi-language offline subtitles, and configurable auto-delete after watching.
- **`magnet:` & `.torrent` picker:** Open links or files via the system chooser or `+` in **Downloads** to pick individual files, preview organized paths, and **Download** or **Stream** directly.
- **Tracker management & Smart Categorize:** Curated tracker sync (skipped automatically for private torrents) with blacklists and latency checks, read-only local folder scanning with Cinemeta matching, deduplicated multi-profile storage, and dry-run **Smart categorize** into `Shows/<Show (Year)>/Season XX/`, `Movies/<Collection>/`, and `Movies/<Movie (Year)>/`.

### Cinema Player, TV & Customization
- **Media3 ExoPlayer + `nextlib` (FFmpeg/`libass`):** Hardware-first with live-toggleable software decoding (AC-3, E-AC-3, DTS, TrueHD, 10-bit HEVC, ASS/SSA), `ReadAhead`, `DecodedSound` PCM fallback, `DisplayRateMatcher`, and DV → HEVC fallback.
- **Stremio-style controls & drawers:** Configurable seek step (`1–120 s`), double-tap & swipe seeking, brightness/volume swipes, hold-for-`2×`, crop modes, swipe-to-unlock, PiP, external player handoff, in-player source/episode drawers, **±0.25 s subtitle sync**, **−1000..+1000 ms audio delay**, and `1–40 sp` numeric subtitle styling.
- **Skip Intro & Next Episode:** Embedded chapter + online segment lookup (cached offline) with local-first `#1 → #2 → #3` stream fallback.
- **Live TV & dedicated Android TV UI:** Leanback/D-pad interface with QR-code Stremio sign-in, DVR live seek-back, background audio playback, and 32-bit/64-bit TV builds (`-PtvBuild`).
- **8 curated themes + True Black AMOLED:** *Starry Night* (default), *Rosey AMOLED*, *Noctalia Classic*, *Tokyo Night Storm*, *Catppuccin Lavender*, *Rosé Pine Moon*, *Lilac AMOLED*, and *Aura* — all supporting Dark, Light, System, and pure `#000000` AMOLED mode with floating glass navigation bars.

---

## Getting Started

1. **Install:** Download the latest `arm64-v8a` APK from [**Releases**](https://github.com/SudiptaSN/streamshelf/releases/latest) (Android 8.0+, phone/tablet/TV).
2. **Onboarding (or Skip):** Sign in with Stremio (email/password, browser login, or TV QR code) or tap **Skip** to use local playback, torrents, and local addons immediately.
3. **Addons:** Already synced if signed in, or add any `manifest.json` / `stremio://` URL under **Settings → Addons** (drag to reorder priority).
4. **Downloads & folders:** Defaults to `Download/StreamShelf` (existing `Download/VeloDL` and `Download/StreamDL` folders stay discoverable). Point **Settings → Local Library** at pre-existing folders.
5. **Backup & Restore:** Export/import portable `streamshelf-backup-*.json` files (also imports legacy `velodl-backup-*.json`) under **Settings → Backup & Restore**. Passwords, session tokens, and Keystore keys are never exported; addon URLs are opt-in.
6. **In-app updates:** **Settings → Updates** checks GitHub Releases, downloads the APK, verifies **SHA-256**, and launches the installer.

---

## Privacy & Security

- **Zero backend servers, analytics, ads, or telemetry** — see [PRIVACY.md](PRIVACY.md) and [SECURITY.md](SECURITY.md).
- **Encrypted at rest:** Session tokens, addon URLs, and queued stream metadata are encrypted with `ring` AEAD + Android Keystore (`SSF1`), excluded from Android cloud backup and device transfer.

## Installation & Permissions

- **Minimum OS:** Android 8.0 (API 26), phones, tablets, and Android TV.
- **Optional permissions:** Notifications (Android 13+, background download & playback controls) and All Files Access (direct scanning of folders like `Download/Movies` without SAF overhead).

---

## Building and Testing

Prerequisites: **JDK 25**, **Android SDK 37.2**, **Android NDK 29.0.14206865**, **Rust** (`aarch64-linux-android`, `x86_64-linux-android`), and **`cargo-ndk`**. Full details live in [docs/BUILD.md](docs/BUILD.md).

```bash
# Rust core & downloader unit tests (fastdl: 60, bridge: 214)
cd rust
cargo test -p fastdl --lib
cargo test -p bridge --lib

# Kotlin / Compose host unit tests (shared: 257, app: 18 — no Rust toolchain needed)
cd ../android
./gradlew :shared:testAndroidHostTest :app:testDebugUnitTest -PskipRust --no-daemon

# Full release APK with native Rust core (arm64-v8a)
./gradlew :app:assembleRelease -PdebugSigned -PrustAbis=arm64-v8a
```

Contributions are welcome — see [CONTRIBUTING.md](CONTRIBUTING.md) and [CHANGELOG.md](CHANGELOG.md).

---

## Credits & Upstream Attribution

StreamShelf builds openly on great open-source software. See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md#upstream-foundation-vs-original-engineering) for the breakdown of upstream foundations versus StreamShelf engineering.

### Upstream Base & Adapted Code
| Project / Author | License | Usage |
|---|---|---|
| **[StreamDL](https://github.com/AdamCelermajer/streamdl)** by Adam Celermajer | GPL-3.0 | Upstream fork base (initial Rust/Kotlin architecture, `fastdl`, offline queue foundation) |
| **[Noam Celermajer](https://github.com/Noamcelermajer/iptv-android)** | MIT | Android TV UI base, Live page, 32-bit TV builds, and adapted QR encoder (`Qr.kt`) |
| **[librqbit](https://github.com/ikatson/rqbit)** (`9.1.0`) by Igor Katson | Apache-2.0 | Streaming-tuned BitTorrent crates vendored in `rust/librqbit*` ([changes](rust/librqbit/CHANGES.md)) |
| **[AOSP Material Icons Extended](https://developer.android.com/jetpack/compose/designsystems/material)** | Apache-2.0 | Copied vector icons (`LiveIcons.kt`, `MaterialIcons.kt`) |

### Core Libraries & Frameworks
| Library | License | Role |
|---|---|---|
| **[stremio-core](https://github.com/Stremio/stremio-core)** (`stremio-core-web-v0.72.0`) | MIT | Stremio account, profiles, addons, catalogs, meta, streams, and library models |
| **[nextlib](https://github.com/anilbeesetti/nextlib)** (`1.11.1-0.19.0`, FFmpeg & `libass`) | GPL-3.0 | Software audio/video decoding and ASS/SSA subtitle rendering |
| **[AndroidX Media3](https://github.com/androidx/media)** (`1.11.1`) | Apache-2.0 | ExoPlayer, HLS/DASH, OkHttp datasource, PiP, and media sessions |
| **[Jetpack Compose](https://developer.android.com/compose)** & **[Compose Multiplatform](https://github.com/JetBrains/compose-multiplatform)** | Apache-2.0 | Shared phone/TV UI, Material 3, Navigation, and adaptive layouts |
| **[Coil 3](https://github.com/coil-kt/coil)** (`3.7.0`) | Apache-2.0 | Pixel-fitted image loading with memory/disk caching |
| **[UniFFI](https://github.com/mozilla/uniffi-rs)** (`0.33.0`) & **[JNA](https://github.com/java-native-access/jna)** (`5.19.1`) | MPL-2.0 / Apache-2.0 | Rust ↔ Kotlin bindings and native bridge loading |
| **Rust ecosystem** (`tokio`, `reqwest`, `rustls`, `ring`, `rusqlite`, `serde`, `chrono`, `sha2`, `bitvec`, `url`) | MIT / Apache-2.0 / ISC | Async runtime, TLS networking, SQLite persistence, serialization, and AEAD crypto |

### Fonts, APIs & Test Media
- **Typefaces (Android TV):** *Albert Sans* and *Alumni Sans* (SIL Open Font License 1.1, in `android/app/src/main/assets/licences/`).
- **Public APIs:** Cinemeta (fallback metadata/posters), IntroDB & IntroHater (online intro/outro markers), and optional public tracker lists.
- **Sample test media:** Blender Foundation open movies (*Big Buck Bunny*, *Sintel*, CC BY 3.0; *Cosmos Laundromat*, *Elephants Dream*, *Spring*, CC BY 4.0).

---

## License

StreamShelf is free software distributed under the [GNU General Public License v3.0](LICENSE). Vendored and linked third-party libraries remain under their respective licenses listed above.
