<div align="center">

<img src="branding/ondalira/ondalira-dragon-512.png" alt="Ondalira" width="148" />

# Ondalira

**A high-performance, offline-first Android media player engineered for privacy, visual craft, and extensibility.**

Built in Kotlin and Jetpack Compose over a native `libmpv` core — flagship local playback for video and music, synced lyrics, a private media library, network streaming, resumable downloads, and a sandboxed plugin platform with its own SDK, all inside one cohesive app.

<p>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/releases/latest">
    <img src="https://img.shields.io/github/v/release/Abhimanyuraj8252/Ondalira?label=Release&color=0891B2&style=for-the-badge" alt="Latest Release" />
  </a>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/actions/workflows/android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/Abhimanyuraj8252/Ondalira/android.yml?branch=main&label=CI&color=7C3AED&style=for-the-badge" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-10B981?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0 and above" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose%20M3-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-AGPL--3.0-E5C787?style=for-the-badge" alt="AGPL-3.0 License" />
  </a>
</p>

<p>
  <a href="#screenshots">Screenshots</a> ·
  <a href="#features">Features</a> ·
  <a href="#plugin-platform">Plugin Platform</a> ·
  <a href="#architecture">Architecture</a> ·
  <a href="#engineering-notes">Engineering Notes</a> ·
  <a href="#build--verify">Build &amp; Verify</a> ·
  <a href="#license--attribution">License &amp; Attribution</a>
</p>

</div>

---

## About

Ondalira is an Android media player created by **[Abhimanyu Raj](https://github.com/Abhimanyuraj8252)**, developed as a deeply re-engineered fork of the open-source [mpvRx](https://github.com/Riteshp2001/mpvRx) player (see [License & Attribution](#license--attribution)). It is not a reskin: Ondalira adds its own design system and dragon identity, a full music experience with synced lyrics, a privacy-hardened library, a resilient download engine, and — its defining feature — a versioned, sandboxed **plugin platform** that lets anyone extend the player without forking it.

Everything runs on-device and offline-first. Your library, history, and statistics stay on your phone; network features only connect to servers you add yourself.

**Requirements:** Android 8.0 (API 26) or newer. Per-ABI and universal APKs are published on the [Releases](https://github.com/Abhimanyuraj8252/Ondalira/releases/latest) page, and the app can check for and install updates itself.

---

## ⭐ The Core: A Real Plugin Platform

> **Ondalira is not just a player — it is a platform.** A versioned, sandboxed **plugin system** (`.vqp` packages) lets anyone extend the player without forking it: render custom UI at stable extension points across the app, react to playback events, and drive the player through host commands — with per-plugin permissions, an isolated JavaScript sandbox, and zero ambient access to files, network, or credentials.
>
> Build one three ways: **no-code** in the in-app Plugin Studio with live preview, **low-code** by editing the generated JavaScript, or **full code** with the zero-dependency SDK CLI. Turn on Developer Mode and tap any element — the Inspector shows its extension-point ID on the spot.
>
> 👉 Full details: [Plugin Platform](#plugin-platform) · [`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md)

---

## Screenshots

<p align="center">
  <img src="docs/screenshots/ondalira-home-list.jpg" alt="Home" width="48%" />
  <img src="docs/screenshots/ondalira-now-playing.jpg" alt="Now Playing" width="48%" />
</p>

<p align="center"><sub><b>Home</b> — folders with counts, sizes, and NEW badges &nbsp;·&nbsp; <b>Now Playing</b> — artwork, live lyric line, queue, speed, equalizer</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-music-songs.jpg" alt="Music · Songs" width="48%" />
  <img src="docs/screenshots/ondalira-lyrics-synced.jpg" alt="Synced Lyrics" width="48%" />
</p>

<p align="center"><sub><b>Music · Songs</b> — list or grid, durations, per-track actions &nbsp;·&nbsp; <b>Synced Lyrics</b> — embedded or online, line-by-line highlight tracking</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-tools-hub.jpg" alt="Tools" width="48%" />
  <img src="docs/screenshots/ondalira-network.jpg" alt="Network" width="48%" />
</p>

<p align="center"><sub><b>Tools</b> — 19 on-device tools, plugins first &nbsp;·&nbsp; <b>Network</b> — play a link, saved servers, SMB/FTP/SFTP/WebDAV/DLNA</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-profile.jpg" alt="Profile" width="48%" />
  <img src="docs/screenshots/ondalira-preferences.jpg" alt="Preferences" width="48%" />
</p>

<p align="center"><sub><b>Profile</b> — recently played, recently added, playlists &nbsp;·&nbsp; <b>Preferences</b> — searchable and category-wise; Plugins & Developer first</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-home-grid.jpg" alt="Home · Grid" width="48%" />
  <img src="docs/screenshots/ondalira-music-folders.jpg" alt="Music · Folders" width="48%" />
</p>

<p align="center"><sub><b>Home · Grid</b> — the same library as a folder grid &nbsp;·&nbsp; <b>Music · Folders</b> — browse audio by folder, album, artist, or playlist</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-appearance-themes.jpg" alt="Appearance" width="48%" />
  <img src="docs/screenshots/ondalira-supported-codecs.jpg" alt="Supported Codecs" width="48%" />
</p>

<p align="center"><sub><b>Appearance</b> — Dark/Light/System/Gray, app themes, wallpaper, Liquid Glass &nbsp;·&nbsp; <b>Supported Codecs</b> — hardware vs. software decoders on your device</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-advanced-backup.jpg" alt="Advanced" width="48%" />
  <img src="docs/screenshots/ondalira-export-settings.jpg" alt="Export Settings" width="48%" />
</p>

<p align="center"><sub><b>Advanced</b> — backup & restore, storage root, mpv.conf / input.conf, Lua/JS scripts &nbsp;·&nbsp; <b>Export Settings</b> — selective XML export; credentials never included</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-video-player.jpg" alt="Video Player" width="100%" />
</p>
<p align="center"><sub><b>Video Player</b> — codec badges, chapter-aware seek bar, luminous controls-drawer handle</sub></p>

<p align="center">
  <img src="docs/screenshots/ondalira-controls-drawer.jpg" alt="Controls Drawer" width="100%" />
</p>
<p align="center"><sub><b>Controls Drawer</b> — chapters, speed, decoder, HDR, PiP, popup play, Cast, clips, and more</sub></p>


More screens — plugin studio, downloads, Liquid Glass tuning, gestures — are covered in the [user guide](docs/GUIDE.md).

---

## Features

### Playback engine
- Native **`libmpv`** core with hardware and software decoding, HDR tone mapping, and Anime4K GLSL shaders.
- A single-owner playback session that survives rotation, picture-in-picture, popup play, and background handoff without restarting the stream.
- Frame stepping, A–B repeat, chapters and bookmarks, customizable gestures, fully adjustable playback speed, aspect-ratio and zoom controls, and a compact controls drawer that stays visible on pure-black and bright-white frames alike — with zero live-blur cost during playback.
- **Anime-friendly:** intro/outro auto-skip with an always-visible Skip chip and 6-second Undo, dual subtitles with ASS styling, and dialogue seek.
- Direct access for power users: editable `mpv.conf` / `input.conf`, Lua/JS scripts, and a Supported Codecs screen that reports exactly which hardware and software decoders your device exposes.

### Music and lyrics
- A complete music library — Songs, Albums, Artists, Playlists, and Folders — in list or grid form.
- **Synced lyrics** from embedded tags or online sources, with line-by-line highlight tracking, per-track sync offset correction, and a live lyric line inside Now Playing.
- Now Playing with artwork, queue, playback speed, equalizer, and touch-reactive visualizers; swipe between artwork and visualizer.
- Multiple seek-bar styles, selectable from the player menu.

### Library and privacy
- Folder, folder-tree, and library views with search, A–Z sorting, and independent visibility switches for hidden (dot-prefixed) folders and `.nomedia` subtrees.
- **Secure Folder** vault protected by PIN/biometrics.
- Hidden, vault, marker, and blacklisted media are excluded — on both read and write — from Recents, Most Played, Watch Statistics, and playlist history, so private files never leak into rankings.
- Private, on-device watch statistics and profile (recently played, recently added, playlists). No account, no tracking, no ads.

### Network and streaming
- Browse and stream from your own servers over **SMB, FTP, SFTP, WebDAV, and DLNA**; play any stream URL directly (HLS/DASH included).
- Dedicated **Jellyfin** client, Subsonic support, IPTV M3U/EPG, **Syncplay** watch-together rooms, and Cast.
- LAN sharing to play or hand off media across devices on your local network.

### Tools and downloads
- A searchable **Tools hub** (19 tools) that works entirely on-device: Local Media Studio (clip trim, remux, audio extraction, subtitles, contact sheets), Watch Inbox, Safe Link Analyzer (strips tracking parameters, batch-inspects links), download templates, and more.
- A resilient **download engine** for direct HTTP, Jellyfin, and extractor workflows, with strong-ETag byte-range resume, atomic checkpointed staging, an offline storage planner, and batch link review — interrupted downloads resume instead of restarting.
- **Selective backup/restore** as plain XML with integrity checks; server credentials are never written into an export.

### Appearance
- A bespoke design system derived from the original dragon artwork — Obsidian surfaces, Glacial Cyan, Amethyst Violet, and Champagne Gold — with Dark, Light, System, and Gray modes, true AMOLED black, Material You dynamic color, and high-contrast options.
- **Liquid Glass** optical surfaces (opt-in): realistic glass with refraction-style highlights that automatically falls back to a frosted, zero-lag surface on low-end hardware or reduced motion. The solid UI is fully designed in its own right — glass is an enhancement, never a requirement.
- Wallpapers (including anime and manga sets, plus your own images), multi-color gradient accents with contrast protection, custom themes, text-color choice, and a font-family selector using fonts already on the device.
- Adaptive layouts for phones, tablets, and TV D-pad navigation; smooth on low-end hardware is a design requirement, not an afterthought.

### Updates
- Built-in **GitHub auto-updater**: checks on launch and on demand (Settings → About), selects the exact ABI/variant APK for your device, shows the Markdown changelog, and downloads and installs with progress and verification.

---

## Plugin Platform

Ondalira's defining feature is a **versioned, sandboxed plugin platform** (`.vqp` packages) designed to bring VS Code-level extensibility to a media player. Plugins can render their own UI inside the app, react to playback events, and drive the player through host commands — without forking the app, and without ever getting ambient access to your files, network, or credentials.

### What a plugin can do

| Surface | Count | Examples |
| --- | ---: | --- |
| UI extension points | 11 | Render buttons, text, toggles, and sliders — with your own colors — at stable points across Home, Music, Tools, Network, Profile, Settings, and the player |
| Player action slots | 3 | Add your own actions directly into the player |
| Playback events | 6 | React automatically to play, pause, seek, position, and track changes |
| Host commands | 21 | Seek, bookmark, queue, notify, and more, returned from your plugin code |
| Capability snapshots | 12 | Read scoped `ctx` data (queue, library, position…) only with the matching permission |
| Permissions | 20 | Every capability is permission-gated and enforced by the host |

### Three ways to build one

1. **No-code — Plugin Studio (in the app).** Settings → Plugins → Plugin Studio: pick an extension point, compose the UI with a live preview, set conditions and colors, and install — no code at all.
2. **Low-code — edit the generated JavaScript.** Start from a Studio plugin and refine its logic by hand.
3. **Code — the SDK.** Write a manifest plus a single-file JavaScript entry (`onAction`, `onPosition`, or `onEvent`) and package it with the zero-dependency Python CLI in [`sdk/`](sdk/README.md):

```sh
python3 sdk/vqp init my-action.json --template action \
  --id my-action --title "Mark for later" --label "Review" --operation bookmark
python3 sdk/vqp validate my-action.json
python3 sdk/vqp test my-action.json --position-ms 72345
python3 sdk/vqp pack my-action.json
python3 sdk/vqp inspect my-action.vqp
```

Sample bundles covering actions, player buttons, chapter actions, bookmark presets, Lua chapters, and more live in [`sdk/samples/`](sdk/samples/). An offline visual editor (`sdk/studio.html`) and optional Ed25519-signed catalogs are included.

### Developer Mode and the Inspector

Turn on **Developer Mode** in Settings and tap any element in the app: the Inspector shows that element's extension-point ID on the spot, so you never guess where a plugin can attach. The complete catalog — every ID, where it lives, and how to build against it — is documented in [`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md) and browsable in-app (Settings → Plugins → All Extension IDs).

### Security model

- Plugins run in an **isolated AndroidX JavaScriptSandbox**: 32 MiB isolate heap, 750 ms evaluation budget, capped return size, single-file entry (`async`/`import` rejected), and **no ambient filesystem, network, or DOM access**.
- Capabilities are granted per plugin — *Allow once*, enable/disable, and quarantine for misbehaving packages — with JSON/`.vqp` package inspection before anything is enabled.
- Catalogs can be verified with **Ed25519 signatures**, so a signed catalog's plugins are exactly the ones its publisher shipped.

---

## Architecture

UI, state, native rendering, storage scanning, background transfers, and extensions are separated behind clean, testable boundaries, so expensive work never blocks the main or decoder thread.

```mermaid
%%{init: {"theme": "dark", "themeVariables": {"primaryColor": "#0B2A3C", "primaryTextColor": "#E6F6FF", "primaryBorderColor": "#22D3EE", "lineColor": "#7DD3FC", "fontSize": "15px"}}}%%
flowchart TB
    subgraph UI["🎨 Presentation · Jetpack Compose + Material 3"]
        Shell["Adaptive Navigation<br/>Phone bar · Tablet rail · TV D-Pad"]
        Library["Browser · Search · A–Z Filters"]
        PlayerUI["Player Controls<br/>Drawer · Sheets · Gestures"]
        Hubs["Music · Tools · Network<br/>Jellyfin · Profile · Plugins"]
    end
    subgraph Core["🧠 Session & Domain"]
        Session["PlaybackSession — single owner<br/>Queue · PiP · Audio focus"]
        Privacy["Privacy Guard<br/>Hidden · Vault · .nomedia"]
        Plugin["⭐ Plugin Host<br/>Capability broker · Quarantine"]
        Transfers["Downloads<br/>ETag resume · Verification"]
    end
    subgraph Data["💾 Data & Native"]
        MPV["libmpv + Media3 + FFmpeg<br/>HW/SW decode · HDR · Anime4K"]
        DB["Room Database<br/>History · Stats · Playlists"]
        Storage["MediaStore + SAF Scanners"]
        Net["Network Clients<br/>SMB · SFTP · WebDAV · Jellyfin"]
    end
    Shell --> Library & Hubs
    PlayerUI --> Session --> MPV
    Library --> Storage & DB
    Hubs --> Plugin & Transfers
    Plugin --> Session
    Transfers --> Net
    Privacy -. "enforced on read & write" .-> DB
    classDef ui fill:#083344,stroke:#22D3EE,color:#ECFEFF,stroke-width:2px
    classDef core fill:#2E1065,stroke:#A78BFA,color:#F5F3FF,stroke-width:2px
    classDef data fill:#451A03,stroke:#FBBF24,color:#FFFBEB,stroke-width:2px
    class Shell,Library,PlayerUI,Hubs ui
    class Session,Privacy,Plugin,Transfers core
    class MPV,DB,Storage,Net data
    style UI fill:#082F49,stroke:#0EA5E9,color:#E0F2FE
    style Core fill:#3B0764,stroke:#8B5CF6,color:#EDE9FE
    style Data fill:#451A03,stroke:#D97706,color:#FEF3C7
```

---

## Engineering Notes

Real problems solved in this codebase — useful context for reviewers and technical interviews.

### 1. Eliminating hidden-media leaks across statistics and rankings
Files inside dot-prefixed folders, `.nomedia` subtrees, custom hidden markers, blacklisted folders, or the PIN-protected Secure Folder could still surface in **Most Played** rankings even when excluded from Recently Played. Root causes: `WatchStatsRepository` tracked sessions independently of vault-path awareness; `HiddenHistory` missed custom markers, percent-encoded dots (`%2E`), and `#` fragments in `file://` URIs; and on Android 10–15 scoped storage, a null `MediaStore` `DATA` column silently disabled marker-ancestry checks. The fix hardened `HiddenPath` (safe percent-decoding, `#`-safe URI conversion, vault detection), expanded `HiddenHistory` with normalized ancestry walks, added retroactive purging on read, and reconstructed paths from `RELATIVE_PATH` + `DISPLAY_NAME`. Verified with JVM unit tests (`HiddenHistoryTest`) and Room instrumentation tests (`HiddenPlaybackTest`).

### 2. An always-visible controls handle at zero blur cost
The player's bare edge chevron vanished against pure-black frames. It was replaced with a docked obsidian-glass pill — dual-tone gradient rim, luminous grip strip, tactile pull expansion, haptic threshold tick, full 52 dp touch target — drawn without any runtime blur, so 60/120 fps playback stays smooth on constrained hardware.

### 3. Orthogonal visibility filters and a predictable NEW state
Dot-prefixed media and `.nomedia` subtrees are controlled by independent switches inside the A–Z sheet. `NEW` status, resume position, and watched completion are stored separately: previewing a file clears `NEW` without erasing progress or marking it watched, and bulk edits run transactionally with Undo.

### 4. Design system and zero-lag Liquid Glass
Centralized tokens (`Color.kt`, `AppTheme.kt`, `Theme.kt`, `Type.kt`, and shared header/card components) keep every screen — Home, Music, Network, Jellyfin, Profile, Settings, dialogs, player sheets — in one visual language. Preference cards draw their rims inside `drawWithCache` (zero extra layout nodes), and Liquid Glass surfaces automatically degrade to frosted translucent panels with luminous rims on low-end devices, preserving the look with no offscreen-blur lag.

### 5. Reliable intro/outro skip and device-matched updates
Auto-suppressed segments are tracked separately from skipped ones, so pressing Undo stops auto-skip loops without hiding the manual Skip button; 0.25 s boundary tolerance and fallback position reading cover `time-pos` lag at transitions, and markers arriving mid-intro re-evaluate immediately (`SkipMarkerResolverTest`). The in-app updater matches the exact installed ABI/variant (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `universal`) before offering an APK.

### 6. Supply-chain and release hygiene
CI validates branding-asset SHA-256 integrity (`docs/branding.sha256`), SDK package-security rejection checks, download-queue recovery simulations, unit tests, multi-ABI APK verification (`apksigner`, `aapt2`, `zipalign`), and emulator smoke tests. Each release generates a **CycloneDX 1.5 runtime SBOM** (`scripts/release/sbom.py`) from the resolved Gradle release classpath, with SHA-256 checksums for every APK.

---

## Tech Stack

| Layer | Technologies |
| --- | --- |
| Language & runtime | Kotlin, Java 17, Coroutines, Flow, C++ / JNI (CMake) |
| UI & design | Jetpack Compose, Material 3, Navigation 3, adaptive layouts, Haze / Backdrop |
| Media engine | `libmpv` (standard / noVulkan / FongMi variants), AndroidX Media3, TagLib, MediaInfo, Anime4K GLSL |
| Persistence & DI | Room (KSP), `AtomicFile`, Koin, Kotlinx Serialization |
| Networking | OkHttp, SMBJ / DCERPC, JSch (SFTP), Commons Net (FTP), Sardine (WebDAV), NanoHTTPD, Cast, `libtorrent4j` |
| Plugins | `.vqp` packages, AndroidX JavaScriptSandbox, Ed25519 catalog signing, Python SDK CLI |
| Build & QA | Gradle Kotlin DSL, ABI splits, R8 / ProGuard, JUnit, AndroidX Test, CycloneDX SBOM, GitHub Actions |

---

## Build & Verify

### Prerequisites
- **JDK 17+** (tested with OpenJDK 17 and 21)
- **Android SDK** Platform `37.2` and Build-Tools `37.0.0`

### Commands
```sh
# 1. Verify official branding integrity
sha256sum -c docs/branding.sha256

# 2. Run SDK, download-queue, SBOM, and studio tests
python3 sdk/test_packages.py
python3 scripts/test-download-queue.py
python3 scripts/release/test_sbom.py
node sdk/test_studio.mjs

# 3. Run Android unit tests and build a debug APK
./gradlew :app:testStandardDebugUnitTest :app:assembleStandardDebug

# 4. Build minified release APKs (per-ABI + universal)
./gradlew :app:assembleStandardRelease
```

### APK variants
- `Ondalira-arm64-v8a` — recommended for modern 64-bit Android phones and tablets.
- `Ondalira-armeabi-v7a` — older 32-bit ARM devices.
- `Ondalira-x86_64` / `Ondalira-x86` — emulators and x86 hardware.
- `Ondalira-universal` — a single APK containing all ABIs.

---

## Documentation

- [`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md) — the complete plugin platform: model, runtimes, manifest format, extension-point catalog, security
- [`sdk/README.md`](sdk/README.md) — `.vqp` SDK and CLI reference
- [`docs/GUIDE.md`](docs/GUIDE.md) — user and testing walkthrough
- [`docs/PRIVACY.md`](docs/PRIVACY.md) — offline-first privacy guarantees
- [`docs/PERFORMANCE.md`](docs/PERFORMANCE.md) — performance engineering notes
- [`docs/RELEASE.md`](docs/RELEASE.md) — release gates, signing, and CycloneDX SBOM
- [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) — coverage and device QA matrix
- [`docs/STATUS.md`](docs/STATUS.md) — verified engineering milestones
- [`docs/features.csv`](docs/features.csv) — feature parity tracker

---

## License & Attribution

- **Source code:** licensed under the **[GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)](LICENSE)**.
- **Upstream:** Ondalira is a modified work based on **[mpvRx](https://github.com/Riteshp2001/mpvRx)** by Ritesh Pandit and contributors, used and redistributed under the AGPL-3.0. Modification notice: modified by Abhimanyu Raj, 2026. Ondalira also builds on open-source components including **mpv**, **libplacebo**, **FFmpeg**, **AndroidX Media3**, and **yt-dlp**; each retains its own license.
- **Bundled font:** Google Sans Flex, licensed under the SIL Open Font License 1.1 — see [`app/src/main/assets/fonts/LICENSE-OFL.txt`](app/src/main/assets/fonts/LICENSE-OFL.txt).
- **Brand policy:** the **Ondalira** name and the original dragon artwork under `branding/ondalira/` are governed separately by **[`TRADEMARK.md`](TRADEMARK.md)** and preserved byte-for-byte. Forks distributing modified builds should substitute their own branding and package identity.

<div align="center">
  <sub>Created by <strong>Abhimanyu Raj</strong> · Built for people who care how their media player feels, performs, and protects their privacy.</sub>
</div>
