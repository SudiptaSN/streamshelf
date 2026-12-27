# VeloDL

A fast, power-user Android Stremio-addon client & BitTorrent/HTTP downloader built with Rust (`librqbit` + `fastdl` + `stremio-core`) and Jetpack Compose.

> **Attribution:** **VeloDL** is based on [StreamDL](https://github.com/AdamCelermajer/streamdl) (`v0.7.5`) by **Adam Celermajer**. All credit for the original architecture, UI foundation, player, and core download engines goes to the upstream StreamDL project and its contributors. Licensed under [GPL-3.0](LICENSE).

## Key Features

- **Pre-downloaded Local Media Library (read-only)**
  - Recursively scans existing plain video folders you pick via the system folder picker (or optional **All files access** for direct scanning of folders such as `Download/Movies`) without requiring `.streamdl.json` or writing anything into your folders.
  - Parses movie and episode filenames (`S01E01`, `1x02`, `Season X`, `YYYY`), matches IMDb IDs/posters via Cinemeta (cached in app-private storage), shows items under **Downloads → Local Library**, and plays matching local files directly from title detail pages.
- **Starry Night & Noctalia Themes (Dark, Light & True Black AMOLED)**
  - Switch live in **Settings → Appearance** between **8 curated high-contrast palettes** inspired by **Spicetify StarryNight** and **Noctalia** official/community palettes: *Starry Night* (default), *Rosey AMOLED*, *Noctalia Classic*, *Tokyo Night Storm*, *Catppuccin Lavender*, *Rosé Pine Moon*, *Lilac AMOLED*, and *Aura*.
  - Every palette ships WCAG-verified **Dark** and **Light** variants (plus **System** mode), a **True black (AMOLED)** toggle that snaps near-black surfaces to pure `#000000`, floating frosted glass navigation, and a matching Starry Night platinum-blue adaptive icon.
- **Grouped Show Downloads & Active Release Metadata**
  - Multiple downloading episodes from the same series automatically collapse into one show group card with combined size, progress, speed, ETA, and group Pause / Resume / Cancel controls (single movie downloads remain ungrouped).
  - Active download rows show the picked release filename and source label (`Torrent` / `HTTP` + addon) while downloading, keeping finished library items clean.
- **Stremio-Style ExoPlayer (`Media3` + `nextlib` FFmpeg)**
  - Custom Compose player controls matching **Stremio Android**: minimal top bar, centered `−10s` / `Play` / `+10s` transport cluster, buffered timeline scrubber with toggleable remaining/total clock, and bottom action bar (**Lock · Fit/Fill/Stretch · Speed · Subtitles · Audio · External Player · Settings**).
  - Double-tap seek feedback pills, hold-for-**2×** speed gesture, brightness/volume/horizontal seek swipes, frosted dark right-edge menu (even in Light mode), subtitle styling & **±0.25s sync delay**, and live **HW / Software (FFmpeg)** decoder toggle (all mirrored in **Settings → Player & Subtitles**).
- **Motrix-style BitTorrent Tracker Management**
  - Master **`Inject curated trackers`** toggle (skipped automatically for private torrents).
  - Multi-select chip + dropdown source picker with **6 built-in curated lists** (`ngosang/trackerslist`, `XIU2/TrackersListCollection`, `DeSireFire/animeTrackerList` — Direct & CDN; 3 Direct lists ON by default) plus custom remote `.txt` list URLs and individual custom trackers.
  - **`Effective`** and **`Blacklist`** tabs with search, live TCP/UDP reachability/latency (`ms`) checks, health indicators, source labels, daily auto-sync, and manual **Sync Now**.
- **Default `magnet:` & `.torrent` File Handler**
  - Handles `magnet:` URIs and `.torrent` files (`content://` / `file://`) via an **Add Torrent** sheet showing parsed metadata, file checkboxes, tracker boost count, auto-categorized save folder, and **Download** or **Stream** actions.
  - Quick paste-magnet button in **Downloads** and a system defaults shortcut in **Settings**.
- **Maxed-Out Ultra Fast Defaults (configurable in Settings)**
  - **Torrents (`librqbit`):** TCP + uTP listening with UPnP enabled for public torrents, `concurrent_init_limit = 8`, `max_request_window = 256` (4 MB/peer), `peer_limit = 250` (configurable up to `500`), `max_parallel = 6` (up to `12`), `max_trackers = 100` (up to `200`), `connect_timeout = 3s`, unlimited upload/download by default, DHT enabled, optional **Seed after finish**.
  - **HTTP (`fastdl`):** Adaptive auto-tuning enabled by default, with `Ultra Fast` / `Fast` / `Balanced` / `Custom` speed profiles.
- **Whole-Season Downloads & Smart Uploader Priority**
  - **`↓ SXX`** button beside the season selector queues episodes into categorized folders (`Shows/<Show (Year)>/Season XX/` and `Movies/<Title (Year)>/`).
  - Prefers torrents over HTTP (with optional HTTP fallback), checks for **season packs** first, then selects the highest-priority consistent uploader across the season with per-episode fallback (`EZTVx` → `QxR` → `NeoNoir` → `KONTRAST` → `ELiTE` → `TGx` → `YTS` → `DHT`, editable order + configurable min seeders).
- **More Like This**
  - Balanced Netflix-style 2:3 poster grid below title details; automatically uses an installed AIO Metadata addon (`aiom.similar`) if present, otherwise falls back to public Cinemeta genre/rating similarity (no hardcoded private URLs or API keys).
- **Side-by-Side Install**
  - Uses application ID suffix `.plus` (app label **VeloDL**) so it installs cleanly alongside official StreamDL.

## Building (Android `arm64-v8a`)

Prerequisites: JDK 25, Android SDK `37.2`, NDK `29.0.14206865`, Rust with `aarch64-linux-android`, and `cargo-ndk` (see [docs/BUILD.md](docs/BUILD.md)).

```bash
cd android
./gradlew :app:assembleRelease -PdebugSigned -PrustAbis=arm64-v8a
```

The APK is output to `android/app/build/outputs/apk/release/app-release.apk`.

## Credits & License

- **Based on:** [AdamCelermajer/streamdl](https://github.com/AdamCelermajer/streamdl)
- **Stremio Engine:** [stremio-core](https://github.com/Stremio/stremio-core) (MIT)
- **Torrent Engine:** [rqbit](https://github.com/ikatson/rqbit) by Igor Katson (Apache-2.0)
- **Media Decoders:** [nextlib](https://github.com/anilbeesetti/nextlib) by Anil Beesetti (GPL-3.0)

Released under the [GNU General Public License v3.0](LICENSE).
