# Changelog

All notable changes to **StreamShelf** are documented in this file.
The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versioning follows [Semantic Versioning](https://semver.org/).

> Releases prior to `v1.0.0` were published during development under the earlier package ID (`VeloDL v0.7.x-plus`). Starting at `v1.0.0`, StreamShelf ships independently under `io.github.sudiptasn.streamshelf` with portable JSON backup migration.

## [1.3.1] — 2027-01-02

### Changed
- Removed hardcoded upper caps on custom input for **Max peers per torrent**, **Parallel torrent files**, **Peer connect timeout**, **Max trackers / torrent**, **HTTP parallel files**, and **HTTP connections / file** across Compose UI, `TorrentPrefs`, and the Rust bridge (`torrents/mod.rs`, `downloads/queue.rs`).
- Added `0 = Unlimited` preset and label support for **Max peers per torrent** (mapped safely to `tokio::sync::Semaphore::MAX_PERMITS` rather than `librqbit`'s `None -> 128` fallback), **Parallel torrent files**, and **Max trackers / torrent**.
- Preserved safe lower floors: `1s` for peer connect timeout and `1` for HTTP parallel files / connections per file.

### Tests
- Added `torrent_limit_resolvers_allow_unlimited_and_high_custom_values`, `fastdl_settings_passes_high_custom_limits_without_bridge_cap`, and `customAndUnlimitedTorrentAndEngineLimitsAreNotCapped`.

## [1.3.0] — 2027-01-02

### Added
- **Priority HTTP downloads (`rust/fastdl/src/order.rs`):** `Mode::InOrder` schedules queued downloads in list order (`[8, 3, 1]` connection share weighting with per-host learned limits), prioritizing the top episode/file while pre-warming the next.
- **Play-while-downloading HTTP range server (`rust/bridge/src/downloads/server.rs`):** Loopback HTTP server (`127.0.0.1`) serving completed `.staging` byte ranges directly from disk, proxying unbuffered ranges from remote URLs with expired-link `Refetch`, and handing off cleanly when finalized.
- **Offline buffered torrent playback:** `Downloads::open_active` now serves already-buffered torrent pieces while offline, while failing fast on unbuffered queued items.
- **Player resilience (`ReadAhead.kt`, `DecodedSound.kt`):** 64 KiB read-ahead wrapper amortizing high-bitrate MKV/TrueHD syscalls, forced-PCM fallback for incompatible TV/AVR passthrough formats, and 8K/fallback codec handling.
- **Press/download UX & contrast tests:** `DownloadPress`, `UnifiedDownloads`, `IncognitoStateTest`, `PalettesContrastTest`, `AddonCapsTest`, and `SmartPick` refinements.

### Fixed
- External single-file torrent picks inside pack subfolders now organize cleanly into `Shows/<Show (Year)>/Season XX/` instead of leaking pack root folders.
- Fixed multiple edge-case bugs uncovered by host/bridge audits across connectivity, prefetching, local organization, and AIOStreams preset handling.

## [1.2.0] — 2026-12-31

### Added
- **Native Stremio account profiles (`rust/bridge/src/stremio/profiles.rs`):** Profile list, create/edit/delete, 4-digit PIN authentication, and atomic switching (`Core::switch`) that flushes pending offline writes and loads target state before swapping.
- **Shared deduplicated downloads (SQLite schema v6):** Single `downloads` row per video paired with a `download_profiles` join table tracking per-profile ownership, playback position, duration, and watched state, plus an **Other profiles** storage readout.
- **Guest / Private mode** integrated directly inside the profile picker (`WhoPage` & `AccountSheet`).

### Changed
- Upgraded `stremio-core` dependency to **`stremio-core-web-v0.72.0`** (`e0b1862fd4b5a1f5714dba4d824ead0f580e9372`) and regenerated UniFFI bindings and C headers.

## [1.1.0] — 2026-12-31

### Added
- **Rust durability & `fastdl` tuning:** Synced writes (`write_synced`), 7s stall-swap, staggered chunk sizes (`CHUNK_STAGGER`, `CHUNK_SECS_MAX = 20s`, `0.8/0.2` EMA), and `LARGE_PARTIAL >= 32 MiB` `NoRanges` retry.
- **Diagnostics & subtitles:** 150-entry sanitized `DownloadLog` ring buffer (Copy/Clear in Settings), multi-language offline subtitle downloads, zero-wait subtitle loading, and same-language fallbacks.
- **Player upgrades:** `AudioDelaySink` (`-1000..+1000ms`), `DisplayRateMatcher`, Dolby Vision → HEVC fallback, RAM-scaled ExoPlayer buffers, and downloaded-version summaries inside `StreamsSheet`.

## [1.0.5] — 2026-12-31

### Added
- CDN pre-warming, pixel-fitted Coil image requests, and `cacheWindow` scroll-ahead tuning for smoother poster grids.

### Fixed
- Reconnect retry behavior and in-app updater cancel/retry state reset (no longer requires restarting after cancelling a download).

## [1.0.4] — 2026-12-31

### Added
- Per-season and per-episode deletion inside series views, rich metadata views for pre-existing local series (with fallback when unmatched), bulk unwatch confirmation, and single-episode Undo.

## [1.0.3] — 2026-12-31

### Added
- Season pack chooser, multi-select support for pre-existing local files, uploader priority ranking refinements, automatic deletion of watched downloads (configurable delay), image prefetching, and spinner fixes.

## [1.0.2] — 2026-12-30

### Added
- Floating glassmorphic top/bottom navigation bars, multi-select deletion in **Downloads**, file-picker dialog for `magnet:` and `.torrent` links, inline trailer preview on title pages, and improved movie collection scoping.

## [1.0.1] — 2026-12-30

### Added
- **Updates** section with GitHub release checks, in-app APK download, **SHA-256 digest verification**, and package installer handoff.

### Fixed
- Smart Organize collection grouping behavior and added About section credit.

## [1.0.0] — 2026-12-30

### Added
- First independent **StreamShelf** release (`io.github.sudiptasn.streamshelf`, `.tv` suffix for TV builds) with vector branding, swipeable **Getting Started** onboarding (with **Skip** and backup restore), portable JSON Backup & Restore (compatible with `velodl-backup-*.json`), and Critical/High audit fixes.
