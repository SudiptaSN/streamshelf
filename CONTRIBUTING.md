# Contributing to StreamShelf

Thanks for your interest in contributing! StreamShelf is a GPL-3.0 open-source Android/Android TV app backed by a native Rust core.

## Before You Start

- **Run the tests locally** (no Rust toolchain is needed for Kotlin/Compose host tests):
  ```bash
  # Rust core & downloader tests
  cd rust
  cargo test -p fastdl --lib
  cargo test -p bridge --lib

  # Android/KMP host unit tests
  cd ../android
  ./gradlew :shared:testAndroidHostTest :app:testDebugUnitTest -PskipRust --no-daemon
  ```
- **Regenerating UniFFI bindings:** If you modify exported types or methods in `rust/bridge/src/lib.rs` or `rust/bridge/src/types.rs`, regenerate the committed Kotlin bindings and C header before opening a PR (see [docs/BUILD.md](docs/BUILD.md)).
- **Security & privacy:** Never commit secrets, personal addon URLs, `signing.properties`, keystores, or local paths. Read [SECURITY.md](SECURITY.md) before reporting vulnerabilities.
- **No silent regressions on `SEAL_MAGIC`:** Stored stream/session blobs are authenticated with `SEAL_MAGIC = b"SSF1"` in `rust/bridge/src/ctx.rs`. Changing it breaks existing encrypted device data.

## Code Layout

- `rust/bridge/` — UniFFI bridge (`stremio-core`, profiles, SQLite v6 offline library, torrent engine wrapper, HTTP staging server)
- `rust/fastdl/` — Segmented HTTP downloader (`engine.rs`, `hosts.rs`, `order.rs`, `tuner.rs`)
- `rust/librqbit*/` — Streaming-tuned fork of `librqbit` 9.1.0 (see `rust/librqbit/CHANGES.md`)
- `android/shared/` — Compose Multiplatform UI, ViewModels, themes, backup/restore, updater, and shared logic
- `android/app/` — Android entrypoint, Media3 + `nextlib` player, WorkManager download service, notifications
- `android/bridgeapi/` — Committed UniFFI Kotlin bindings

## Pull Requests

1. Fork and branch from `main`.
2. Keep changes focused and add unit tests for behavior changes (`rust/bridge/src/**/tests.rs`, `android/shared/src/commonTest/`).
3. Verify CI checks pass (both Rust and Kotlin host test suites).
4. Include a short summary of **what changed**, **why**, and **how you verified it**.

## Versioning

StreamShelf follows SemVer:
- **Patch (`1.3.x`)** for bug fixes, tweaks, and incremental improvements.
- **Minor (`1.x.0`)** strictly for major milestones or substantial new subsystems.
- **Major (`x.0.0`)** for breaking storage/package/architecture transitions.
