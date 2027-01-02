# StreamShelf Architecture

StreamShelf is an Android and Android TV Stremio addon client, unified media library, and BitTorrent/HTTP downloader built around a **shared Kotlin/Compose Multiplatform UI** and a **native Rust core** bridged through UniFFI (`0.33.0`).

This document focuses on the systems architecture, invariants, design tradeoffs, and module boundaries that make StreamShelf work reliably on mobile hardware.

---

## High-Level Architecture

```mermaid
flowchart TB
    subgraph UI["Presentation & Platform Layer (Kotlin / Compose)"]
        direction LR
        Shared["android/shared<br/>Compose Multiplatform UI, ViewModels,<br/>8 Themes, Profiles, Backup, Updater"]
        App["android/app<br/>Media3 + nextlib (FFmpeg/libass),<br/>ReadAhead, DecodedSound, DisplayRateMatcher,<br/>WorkManager Queue & Notifications"]
    end

    Bridge["UniFFI 0.33.0 Bridge<br/>android/bridgeapi (committed Kotlin bindings)<br/>panic=unwind boundary + C ABI"]

    subgraph Core["Native Rust Core (rust/)"]
        direction TB
        Ctx["ctx.rs<br/>AEAD Seal (SSF1 / Keystore),<br/>Runtime, Options, Connectivity"]
        Stremio["bridge/src/stremio<br/>stremio-core 0.72.0, Atomic Profile Switch,<br/>PIN Auth, Addons, Catalogs, Sync Queue"]
        Downloads["bridge/src/downloads<br/>Queue Supervisor, Loopback Range Server,<br/>Subtitle Fetch, Refetch on Expiry"]
        Offline["bridge/src/offline<br/>SQLite WAL v6 (download_profiles join table),<br/>Path Organizer, Metadata Snapshots"]
        Fastdl["fastdl<br/>Segmented HTTP Engine, Per-Host Limit Learner,<br/>Priority Mode::InOrder, Stall-Swap"]
        Torrents["bridge/src/torrents + librqbit (9.1.0 mod)<br/>Block-Level Piece Sharing, Paced Requests,<br/>Loopback HTTP Streaming Server"]
    end

    Shared --> Bridge
    App --> Shared
    App --> Bridge
    Bridge --> Ctx
    Bridge --> Stremio
    Bridge --> Downloads
    Bridge --> Offline
    Bridge --> Torrents
    Downloads --> Fastdl
    Downloads --> Offline
    Downloads --> Torrents
    Torrents --> Offline
```

---

## Repository & Module Map

| Layer | Path | Files | Lines | Responsibility |
|---|---|---:|---:|---|
| Shared UI & logic | `android/shared` | 222 | ~49.1k | Compose Multiplatform screens (phone + TV), ViewModels, 8 palettes, smart picking, backup/restore, SHA-256 updater |
| Android host | `android/app` | 45 | ~12.2k | Activity lifecycle, Media3 + `nextlib` player, `ReadAhead`, `DecodedSound`, `DisplayRateMatcher`, WorkManager & notifications |
| Native bridge | `rust/bridge` | 48 | ~25.2k | `stremio-core` wrapper, atomic profiles, SQLite v6 offline store, download coordinator, loopback servers, torrent wrapper |
| HTTP downloader | `rust/fastdl` | 16 | ~7.3k | Multi-connection segmented HTTP downloader, per-host concurrency learning, adaptive tuning, priority `Mode::InOrder` |
| Torrent fork | `rust/librqbit*` | 71 | ~18.4k | Streaming-tuned fork of `librqbit` 9.1.0 (see [`rust/librqbit/CHANGES.md`](../rust/librqbit/CHANGES.md)) |
| iOS scaffolding | `ios` | 3 | ~0.3k | Companion KMP entrypoint (HTTP-only; torrents excluded via `target_os = "ios"`) |

*(Source counts computed across `.rs`, `.kt`, and `.swift` files excluding build artifacts and vendored target outputs.)*

---

## Core Engineering Decisions & Tradeoffs

### 1. Streaming-Tuned BitTorrent (`rust/librqbit` + `bridge/src/torrents`)

**Problem:** Standard BitTorrent clients pipeline 128 whole-piece requests (≈2 MB) per peer. On mobile links, a video seek stalls behind seconds of queued data, and a single slow peer holds up the playback head.

**Design:**
- **Block-level piece sharing** (`piece_tracker.rs`): 16 KB blocks of the active playback window are spread across multiple peers simultaneously; stalled blocks are hedged to a second peer and the first valid answer wins.
- **Paced pipelining** (`live/pace.rs`): Request depth adapts to each peer's measured throughput and RTT instead of a static queue depth.
- **Container-aware lookahead** (`streaming.rs`): Scales lookahead to 4% of file size (48–160 MB) and fetches the tail early so Matroska (`MKV`) and `MP4` seek indexes load promptly.
- **Single-seeder resilience**: Peers are retained for 30 s after closing the last stream and are never dropped during initial empty selection (`only_files: Some(vec![])`).
- **Offline buffered playback**: `Downloads::open_active` serves already-buffered torrent pieces via the loopback server even when offline, failing fast on unbuffered items.
- **Uncapped configuration with safe bounds**: `resolve_max_trackers(0)` and `resolve_max_parallel(0)` map to `usize::MAX`; `resolve_peer_limit(0)` maps to `tokio::sync::Semaphore::MAX_PERMITS` (and clamps positive values to `MAX_PERMITS` so 32-bit Android never panics — necessary because `librqbit` treats `peer_limit: None` as `128`, not unlimited).

### 2. Adaptive & Priority Segmented HTTP (`rust/fastdl`)

**Problem:** Downloading a season over HTTP with naive equal-split concurrency starves Episode 1 behind Episodes 2–6 and hammers rate-limited servers into HTTP 429/503 lockouts.

**Design:**
- **Priority scheduling** (`order.rs`): `Mode::InOrder` weights active downloads by list position (`SHARES = [8, 3, 1]`), giving the first episode most connections while pre-warming the next and overflowing unused capacity down the queue.
- **Per-host concurrency learning** (`hosts.rs`): Tracks active and established connections per host; backs off on refusals and probes upward one connection at a time with exponential cooldowns (3 s / 15 s up to 5 min).
- **Stall-swap & staggered chunks** (`engine.rs`): Dynamic chunk sizing (1–256 MB, 3–20 s target window, 40× TTFB factor, staggered across workers) prevents synchronized pauses across parallel connections.
- **Durability**: `write_synced` guarantees partial state durability; `LARGE_PARTIAL >= 32 MiB` falls back safely when range behavior breaks mid-transfer.
- **Tradeoff:** `fastdl` keeps internal safety ceilings of `MAX_CONNS_PER_FILE = 32` and `MAX_CONNS_PER_HOST = 64` even when the bridge passes higher custom values.

### 3. Play-While-Downloading Loopback Range Server (`rust/bridge/src/downloads/server.rs`)

Serves `http://127.0.0.1:<port>/staging/<id>/video.<ext>` directly to Media3:
- Reads completed byte ranges from `.staging/<id>/` (guided by `<name>.part.meta`) without waiting for the download to finish.
- Proxies unbuffered ranges from the remote stream URL and transparently triggers `Refetch` on expired `401`/`403`/`404`/`410` links.
- Hands off seamlessly to the organized library path if `finalize_task` moves the file out of `.staging/` mid-playback.
- Validates paths strictly to prevent traversal and caps concurrent loopback sockets (`MAX_CONNECTIONS = 64`).

### 4. Multi-Profile Atomic Switching & Deduplicated Offline SQLite v6 (`stremio/profiles.rs`, `offline/db.rs`)

**Problem:** `stremio-core`'s default `SwitchProfile` clears addons and library before fetching the destination profile and can discard queued offline changes. Meanwhile, duplicating downloaded multi-GB episodes per profile wastes phone storage.

**Design:**
- **Atomic switching (`Core::switch`)**: Pending offline writes are flushed first and the target profile's addons and library are loaded before swapping state in one step. On any failure (wrong PIN, network drop), the user remains safely on the current profile.
- **Shared deduplicated schema (SQLite WAL v6)**:
  - `downloads` stores **one physical file row per video** (plus metadata snapshot for offline browsing).
  - `download_profiles` maps `(download_id, profile_id)` with per-profile `position_ms`, `duration_ms`, `watched`, and `added_at`.
  - Removing a download for one profile leaves it intact for other profiles; only the last profile removes the file.
  - `account_profiles` and `last_streams` track known profiles and per-profile stream picks offline.

### 5. Security & On-Device Encryption (`rust/bridge/src/ctx.rs`)

- **Authenticated encryption at rest**: Stremio session tokens, addon URLs (which may contain private debrid/API keys), and queued stream JSON blobs are encrypted with `ring` AEAD using an Android Keystore key, prefixed with `SEAL_MAGIC = b"SSF1"` as Associated Authenticated Data (AAD).
- **No silent downgrade**: Changing `SEAL_MAGIC` invalidates existing encrypted state, so it is treated as a hard compatibility invariant across releases.
- **Secret isolation**: Android cloud backup and device transfer exclude encrypted keys/tokens. Portable JSON exports (`streamshelf-backup-*.json`) exclude passwords and session tokens, and exclude addon URLs unless explicitly opted in.
- **Safe Rust ↔ Kotlin FFI**: Release profile `android-release` compiles with `opt-level = "s"`, `lto = "fat"`, `codegen-units = 1`, `strip = "debuginfo"` (preserving symbols for `uniffi-bindgen` before AGP strips the APK), and `panic = "unwind"` so `catch_unwind` translates panics into Kotlin exceptions instead of aborting the process.
- **Verified self-updates**: `UpdateChecker` checks GitHub Releases, downloads the APK, validates the **SHA-256** digest against release metadata, and discards mismatched files before invoking the installer.

### 6. Cinema Playback Pipeline (`android/app/.../player/`)

- **Hardware-first Media3 + `nextlib` (FFmpeg/libass)**: Live-toggleable software decoding for AC-3, E-AC-3, DTS, TrueHD, 10-bit HEVC, and ASS/SSA subtitles.
- **`ReadAhead` (`64 KiB` buffer)**: Amortizes thousands of tiny sequential reads/sec triggered by high-bitrate MKV/TrueHD files on local storage.
- **`DecodedSound` (`ForwardingAudioSink`)**: Refuses non-PCM passthrough when enabled so MediaCodec/FFmpeg decodes to PCM instead of glitching on incompatible TV/AVR receivers.
- **`DisplayRateMatcher`**: Matches display refresh rate to content cadence when supported.
- **Fallbacks**: Dolby Vision → HEVC fallback, RAM-scaled ExoPlayer buffers, audio delay (`-1000..+1000ms`), and subtitle sync (`±0.25s` increments).

---

## Upstream Foundation vs. Original Engineering

Transparency matters. StreamShelf builds openly on respected open-source projects and documents where upstream ends and new work begins:

| Area | Upstream Foundation | StreamShelf Engineering (`v1.0.0` → `v1.3.1` & prior `VeloDL` work) |
|---|---|---|
| Core client & bridge | Forked from [StreamDL](https://github.com/AdamCelermajer/streamdl) (GPL-3.0) | Independent package/branding (`io.github.sudiptasn.streamshelf`), upgraded `stremio-core` `0.70.1` → `0.72.0`, native Stremio profiles + PIN lock + atomic switching |
| BitTorrent engine | Vendored & streaming-tuned [librqbit](https://github.com/ikatson/rqbit) `9.1.0` (Apache-2.0) | Uncapped/unlimited peer, parallel, tracker & timeout resolvers, `magnet:`/`.torrent` file picker, Motrix-style tracker sync/blacklist, offline buffered playback, external pack path organization |
| HTTP downloader | `fastdl` base crate from StreamDL | Priority `Mode::InOrder` scheduling (`order.rs`), loopback HTTP staging range server (`downloads/server.rs`), `write_synced` durability, `7s` stall-swap & staggered chunk tuning, sanitized 150-entry `DownloadLog` |
| Storage & portability | SQLite offline queue from StreamDL | Deduplicated SQLite v6 multi-profile schema (`download_profiles`), local folder scanner & Smart Categorize, portable JSON Backup & Restore, SHA-256 in-app updater |
| UI, TV & Player | Compose shell, Android TV base ([Noamcelermajer](https://github.com/Noamcelermajer/iptv-android)), Media3 + `nextlib` | 8 curated palettes + True Black AMOLED, floating glass bars, inline trailers, onboarding intro, customizable Home/Discover feeds, `ReadAhead`, `DecodedSound`, `AudioDelaySink`, `DisplayRateMatcher`, DV/8K fallbacks, numeric subtitles, Incognito / Guest mode |

---

## Verification Matrix

Every release is checked across four independent test layers:

| Suite | Command | Last Verified (`v1.3.1`) |
|---|---|---|
| HTTP downloader (`fastdl`) | `cargo test -p fastdl --lib` | **60 passed**, 0 failed |
| Native bridge (`bridge`) | `cargo test -p bridge --lib` | **214 passed**, 0 failed, 19 ignored (network/live) |
| Shared KMP host tests | `./gradlew :shared:testAndroidHostTest -PskipRust` | **257 passed**, 0 failed |
| Android player rule tests | `./gradlew :app:testDebugUnitTest -PskipRust` | **18 passed**, 0 failed |
| Release packaging | `./gradlew :app:assembleRelease -PrustAbis=arm64-v8a` | R8 + `lintVitalRelease` clean (`34.06 MB` APK) |

---

## Known Boundaries & Honest Limitations

- **`fastdl` internal ceilings:** While the UI and bridge remove arbitrary upper caps on HTTP parallel files and connections per file, `rust/fastdl` still enforces `MAX_CONNS_PER_FILE = 32` and `MAX_CONNS_PER_HOST = 64` internally to protect remote hosts.
- **No built-in backend:** StreamShelf contains no servers, scrapers, or content indexes; discovery and playback rely on user-configured Stremio addons or local files.
- **Android-first:** The `ios/` directory is scaffolded for shared KMP UI and HTTP downloads only; BitTorrent requires Android.
- **Single-developer signing:** Public releases on GitHub use a consistent release key so updates install cleanly over previous builds.
