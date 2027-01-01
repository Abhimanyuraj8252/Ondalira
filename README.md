<div align="center">

<img src="branding/ondalira/ondalira-dragon-512.png" alt="Ondalira" width="148" />

# Ondalira

**A high-performance, offline-first Android media platform engineered for privacy, visual craft, and extensibility.**

Built in Kotlin & Jetpack Compose over a native `libmpv` core — combining flagship local playback, anime & subtitle workstations, resumable downloads, private analytics, and a sandboxed `.vqp` plugin platform inside one cohesive app.

<p>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/releases/latest">
    <img src="https://img.shields.io/github/v/release/Abhimanyuraj8252/Ondalira?label=Release&color=0891B2&style=for-the-badge" alt="Latest Release" />
  </a>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/actions/workflows/android.yml">
    <img src="https://img.shields.io/github/actions/workflow/status/Abhimanyuraj8252/Ondalira/android.yml?branch=main&label=CI&color=7C3AED&style=for-the-badge" alt="CI Status" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-10B981?style=for-the-badge&logo=android&logoColor=white" alt="Android 8+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose%20M3E-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin and Compose" />
  <a href="LICENSE">
    <img src="https://img.shields.io/badge/License-AGPL--3.0-E5C787?style=for-the-badge" alt="AGPL-3.0 License" />
  </a>
</p>

<p>
  <a href="#-highlights">Highlights</a> ·
  <a href="#-architecture">Architecture</a> ·
  <a href="#-engineering-deep-dives">Engineering Deep Dives</a> ·
  <a href="#-plugin-sdk-vqp">Plugin SDK</a> ·
  <a href="#-build--verify">Build &amp; Verify</a> ·
  <a href="#-license--attribution">Attribution</a>
</p>

</div>

---

## ✨ Why Ondalira Stands Out

Ondalira is an independently branded, deeply re-engineered Android media player created by **[Abhimanyu Raj](https://github.com/Abhimanyuraj8252)** on top of [mpvRx](https://github.com/Riteshp2001/mpvRx). Instead of shipping a reskinned clone, Ondalira introduces a bespoke **Obsidian · Glacial Cyan · Amethyst · Lyre Gold** design system aligned with its original dragon identity, fixes deep privacy and playback ergonomics gaps, and layers in a resilient download pipeline and versioned plugin platform.

| Pillar | What It Delivers |
| --- | --- |
| **🎬 Native Playback Engine** | Single-owner `libmpv` playback session surviving rotation, PiP, and background handoff with hardware/software decoding, HDR tone mapping, Anime4K shaders, frame stepping, A–B repeat, and customizable gestures. |
| **🔒 Privacy-First Media Library** | Orthogonal A–Z visibility filters (`Show hidden folders and files` vs `Show .nomedia Folders`), PIN/biometric Secure Folder vault, and strict exclusion of hidden/vault/marker/blacklisted media from **Recents**, **Most Played**, **Watch Statistics**, and playlist history. |
| **🎨 Bespoke Visual Identity** | Ground-up visual language derived from the original dragon artwork — Obsidian midnight surfaces (`#070A12`), Glacial Cyan (`#22D3EE`), Amethyst Violet (`#A78BFA`), and Champagne Gold (`#E5C787`) — with true AMOLED, Light, Dynamic, and high-contrast themes. |
| **🎛️ Zero-Lag Player Controls** | High-contrast luminous glass drawer edge handle designed to stay unmistakably visible on both pure `#000000` black and bright white video frames — with **zero live blur cost** during playback. |
| **📥 Resilient Download Engine** | Unified downloader supporting direct HTTP, Jellyfin, and extractor workflows with strong-ETag byte-range resume, atomic checkpointed staging, offline storage planner, and batch link review. |
| **🧩 Sandboxed Plugin Platform (`.vqp`)** | Dedicated Plugins destination with built-in offline samples, capability-scoped grants (`Allow once`, enable/disable, quarantine), JSON/VQP package inspection, optional Ed25519 catalog verification, and a desktop CLI (`sdk/vqp`). |
| **🌏 Anime, Subtitles & Streaming** | Intro/outro auto-skip with always-visible Skip chip and 6-second Undo, dual subtitles with ASS styling and dialogue seek, plus SMB, FTP, SFTP, WebDAV, HLS/DASH, IPTV M3U/EPG, Jellyfin, Subsonic, Syncplay, and Cast support. |
| **🔄 Built-in GitHub Auto-Updater** | Automatically checks GitHub releases on launch (and on demand in Settings → About), selects the exact ABI/variant APK for the user's phone, displays Markdown changelogs, and downloads/installs directly with progress and verification. |
| **📦 Portable Backup & Release Hygiene** | Selective XML backup/restore with integrity checks and credential exclusion, reproducible multi-ABI APK splits, SHA-256 verification, and CycloneDX 1.5 runtime SBOM generation. |

---

## 📸 Screenshots

Clean captures from the Android 15 release build (`tools_grid.png`, `settings.png`, `plugins.png`, `liquid_glass.png`, `liquid_glass_sliders.png`, `gestures.png`, `ai_integration.png`, `about.png`) — zero setup screens, zero personal media:

<p align="center">
  <img src="docs/screenshots/tools_grid.png" alt="Ondalira Tools Hub - Grid View" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/settings.png" alt="Ondalira Clean Bento Preferences" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/plugins.png" alt="Ondalira Custom Action & Macro Builder" width="210" />
</p>
<p align="center">
  <img src="docs/screenshots/liquid_glass.png" alt="Ondalira Liquid Glass Live Preview" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/liquid_glass_sliders.png" alt="Ondalira Liquid Glass Sliders" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/gestures.png" alt="Ondalira Gestures & Neutral Cards" width="210" />
</p>
<p align="center">
  <img src="docs/screenshots/ai_integration.png" alt="Ondalira AI Integration - Calm ON Toggles & Live API Gating" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/tools_list.png" alt="Ondalira Tools Hub - List View with Guides" width="210" />
  &nbsp;&nbsp;
  <img src="docs/screenshots/about.png" alt="Ondalira About & Built-in Auto-Updater" width="210" />
</p>

<p align="center">
  <sub><em>Top:</em> Tools Hub (Grid) · Clean Preferences · Plugins &amp; Macro Builder &nbsp;|&nbsp; <em>Middle:</em> Liquid Glass Preview · Optical Sliders · Gestures &nbsp;|&nbsp; <em>Bottom:</em> AI Integration · Tools Hub (List) · About &amp; Auto-Updater</sub>
</p>

---

## 🏛 Architecture

Ondalira keeps UI, state, native media rendering, storage scanning, background transfers, and extensions separated behind clean, testable boundaries so expensive work never blocks the main or decoder thread.

```mermaid
flowchart TB
    subgraph UI["Presentation Layer · Jetpack Compose + M3 Expressive"]
        Shell["MainScreen & Adaptive Navigation<br/>(Phone Floating Bar / Tablet Rail / TV D-Pad)"]
        Library["Browser, Search & A–Z Filters<br/>(Folder / Tree / Library)"]
        PlayerUI["PlayerActivity & High-Contrast Controls<br/>(Luminous Drawer Handle, Sheets, Gestures)"]
        Hubs["Profile, Watch Stats, Downloads,<br/>Folder Tools, Plugins & About"]
    end

    subgraph Core["Session & Domain Layer"]
        Session["PlaybackSession (Single Owner)<br/>Lifecycle · Queue · PiP · Audio Focus"]
        Privacy["HiddenHistory & HiddenPath<br/>Dot · %2E · # · .nomedia · Custom Markers · Vault"]
        Actions["ActionStudio & .vqp Capability Broker<br/>Grants · Timeouts · Quarantine"]
        Transfers["Download Coordinator & Storage Planner<br/>ETag Resume · Staging · Verification"]
    end

    subgraph Data["Data & Native Layer"]
        MPV["libmpv + Media3 + FFmpeg<br/>(HW/SW Decode · HDR · Anime4K)"]
        DB["Room Database & AtomicFile Stores<br/>(PlaybackState · History · WatchStats)"]
        Storage["MediaStore + SAF Tree Scanners<br/>(Scoped Storage + Direct FS)"]
        Net["Network & Media Clients<br/>(SMB · SFTP · WebDAV · Jellyfin · yt-dlp)"]
    end

    Shell --> Library & Hubs
    Library --> Storage & DB & Privacy
    PlayerUI --> Session
    Session --> MPV & DB & Privacy
    Hubs --> Transfers & Actions & DB
    Transfers --> Net & Storage
    Actions --> Session
    Privacy -. "enforced on read & write" .-> DB
```

---

## 🔬 Engineering Deep Dives

Real engineering challenges solved in this codebase (useful context for code reviewers & technical interviews):

### 1. Eliminating Hidden Media Leaks Across Statistics & Rankings
- **Problem:** Files inside dot-prefixed folders, `.nomedia` subtrees, custom hidden markers, blacklisted folders, or the PIN-protected Secure Folder (`/files/secure_media/`) could still leak into **Most Played** / watch rankings even when excluded from Recently Played.
- **Root Causes Uncovered:**
  - `SecureFolder` launches skipped `RecentlyPlayedOps`, but `WatchStatsRepository` tracked sessions from `PlaybackSession.state` independently without vault-path awareness.
  - `HiddenHistory` checked only literal `.nomedia` markers and missed custom `hiddenFolderMarkerNames`, `blacklistedFolders`, percent-encoded dots (`%2E`), and `file://` URIs containing `#` fragments.
  - On Android 10–15 Scoped Storage, `MediaStore.MediaColumns.DATA` can be null; without a `RELATIVE_PATH` + `DISPLAY_NAME` fallback, marker ancestry checks silently returned `false`.
- **Solution:** Hardened `HiddenPath` (safe percent decoding + `#`-safe `file://` conversion + vault path detection), expanded `HiddenHistory` (custom markers + excluded folders + normalized ancestry walk), added vault-root checks in `WatchStatsRepository` with retroactive purging on read, and added `RELATIVE_PATH` reconstruction in `RecentlyPlayedOps`. Verified with focused JVM unit tests (`HiddenHistoryTest`) and Room instrumentation tests (`HiddenPlaybackTest`).

### 2. Always-Visible Player Controls Drawer Handle (Zero Live Blur Cost)
- **Problem:** During playback, the bare right-edge chevron vanished completely against pure black frames and lacked clear drag affordance.
- **Solution:** Replaced the floating icon in `PlayerControlDrawer.kt` with a docked obsidian glass pill featuring a dual-tone Cyan→White→Amethyst gradient rim, outer luminous grip strip, tactile horizontal pull expansion, haptic threshold tick, full `52 dp` touch target, and **zero runtime blur overhead** so 60/120 fps playback stays smooth on constrained hardware.

### 3. Orthogonal A–Z Visibility Filters & Predictable `NEW` State
- Dot-prefixed files/folders and `.nomedia` subtrees are controlled by independent switches right inside the `A–Z` sheet (`Audio Files`, `Show hidden folders and files`, `Show .nomedia Folders`).
- `NEW` status, playback resume position, and watched completion are stored separately — previewing a file clears `NEW` without erasing resume progress or marking it watched, and bulk edits execute transactionally with Undo.

### 4. Dragon-Inspired Design System & Zero-Lag Liquid Glass
- Centralized tokens in `Color.kt`, `AppTheme.kt`, `Theme.kt`, `Type.kt`, `PageHeader.kt`, `CardPreferences.kt`, `PreferencesScreen.kt`, `AboutScreen.kt`, and `PlaybackOverlayTheme.kt` align every screen (Home, Music, Network, Jellyfin, Profile, Settings, dialogs, and player sheets) to Ondalira's original artwork:
  - **Dark Canvas:** Obsidian Void `#070A12` (AMOLED `#000000` with stepped `#0B0F18` → `#1C2436` cards)
  - **Accents:** Glacial Cyan `#22D3EE` · Amethyst Violet `#A78BFA` · Champagne Lyre Gold `#E5C787`
  - **Light Canvas:** Glacial Mist `#F4F7FC` with accessible Sapphire `#0369A1` and Royal Amethyst `#6D28D9`
  - **Sculpted Zero-Overhead Cards:** `PreferenceCard` and `ExpressivePreferenceTile` draw subtle `0.85 dp` rims inside `drawWithCache` (zero extra Compose layout nodes).
  - **Adaptive Liquid Glass:** `LiquidGlassSurface` and `NavigationGlassSurface` automatically switch to a frosted translucent surface + luminous rim border on low-end devices or reduced motion — preserving the glossy look with zero offscreen blur lag.

### 5. Supply-Chain & Release Engineering
- Automated CI (`android.yml`) validates branding asset SHA-256 integrity (`docs/branding.sha256`), Python SDK package security rejection checks, download queue recovery simulations, Gradle unit tests, multi-ABI APK verification (`apksigner`, `aapt2`, `zipalign`), and API 35 emulator smoke tests.
- Generates a **CycloneDX 1.5 runtime SBOM** (`scripts/release/sbom.py`) directly from the resolved Gradle release classpath.

### 6. Reliable Intro/Outro Auto-Skip & Device-Matched GitHub Updates
- **Anime & Movie Skip Reliability:** Separated `autoSuppressedSegments` from `skippedSegments` so pressing Undo stops auto-skip loops without hiding the manual **Skip Intro / Skip Outro** button. Added `0.25s` boundary tolerance + fallback position reading when `time-pos` lags on transition, and immediate re-evaluation inside `mergeSkipSegments()` when online markers arrive mid-intro. Verified with `SkipMarkerResolverTest`.
- **In-App GitHub Updater:** Enabled automatic startup update checks by default (`UpdateViewModel`), kept manual **Check for updates now** in About, matched the exact installed ABI/variant (`arm64-v8a` / `armeabi-v7a` / `x86_64` / `universal`), and redesigned `UpdateSheet` with version transition chips, device package pills, formatted Markdown changelogs, download progress, and direct installation.

---

## 🧩 Plugin SDK (`.vqp`)

Ondalira includes a versioned plugin specification, offline visual builder (`sdk/studio.html`), sample bundles (`sdk/samples/`), and a zero-dependency desktop CLI (`sdk/vqp`).

```sh
# Create, validate, test, pack, inspect, and sign a plugin bundle
python3 sdk/vqp init my-action.json --template action \
  --id my-action --title "Mark for later" --label "Review" --operation bookmark
python3 sdk/vqp validate my-action.json
python3 sdk/vqp test my-action.json --position-ms 72345
python3 sdk/vqp pack my-action.json
python3 sdk/vqp inspect my-action.vqp
```

See [`sdk/README.md`](sdk/README.md) for the full contract, JS formatter sandbox limits (32 MiB isolate heap / 750 ms timeout / 512 B return cap), bookmark presets, and Ed25519 signature verification.

### Extension points & Plugin Studio

Plugins can render their own UI (button/text/toggle/slider, own colors) at
stable extension points across the app, react to playback events, and call
host commands. Build one without code in the in-app **Plugin Studio**
(Settings → Plugins → Plugin Studio), browse every ID in the app
(Settings → Plugins → All Extension IDs), or read the complete catalog —
every ID, where it lives, and how to build a plugin — in
[`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md). Turn on **Developer Mode**
in Settings to tap any element in the app and get its extension-point ID.

---

## 🛠 Tech Stack

| Layer | Technologies |
| --- | --- |
| **Language & Runtime** | Kotlin, Java 17, Coroutines, Flow, C++ / JNI (CMake) |
| **UI & Design** | Jetpack Compose, Material 3 Expressive, Navigation 3, Adaptive Layouts, Haze / Backdrop |
| **Media Engine** | `libmpv` (standard / noVulkan / FongMi), AndroidX Media3, TagLib, MediaInfo, Anime4K GLSL |
| **Persistence & DI** | Room (KSP), `AtomicFile`, Koin, Kotlinx Serialization |
| **Networking & Protocols** | OkHttp, SMBJ / DCERPC, JSch (SFTP), Commons Net (FTP), Sardine (WebDAV), NanoHTTPD, Cast, `libtorrent4j` |
| **Build & QA** | Gradle Kotlin DSL, ABI Splits, R8 / ProGuard, JUnit, AndroidX Test, CycloneDX SBOM, GitHub Actions |

---

## 🚀 Build & Verify

### Prerequisites
- **JDK 17+** (tested with OpenJDK 17 & 21)
- **Android SDK** Platform `37.2` and Build-Tools `37.0.0`

### Local Commands
```sh
# 1. Verify official branding integrity
sha256sum -c docs/branding.sha256

# 2. Run SDK, download queue, SBOM, and studio tests
python3 sdk/test_packages.py
python3 scripts/test-download-queue.py
python3 scripts/release/test_sbom.py
node sdk/test_studio.mjs

# 3. Run Android unit tests & build debug APK
./gradlew :app:testStandardDebugUnitTest :app:assembleStandardDebug

# 4. Build minified release APKs (per-ABI + universal)
./gradlew :app:assembleStandardRelease
```

### APK Variants
- `Ondalira-arm64-v8a` — Recommended for modern 64-bit Android phones & tablets.
- `Ondalira-armeabi-v7a` — Older 32-bit ARM devices.
- `Ondalira-x86_64` / `Ondalira-x86` — Emulators and x86 hardware.
- `Ondalira-universal` — Single APK containing all ABIs.

---

## 📚 Project Documentation

- [`docs/STATUS.md`](docs/STATUS.md) — Verified engineering milestones & status
- [`docs/GUIDE.md`](docs/GUIDE.md) — User & testing walkthrough
- [`docs/PRIVACY.md`](docs/PRIVACY.md) — Offline-first privacy guarantees
- [`docs/RELEASE.md`](docs/RELEASE.md) — Release gates, signing & CycloneDX SBOM
- [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) — Coverage & device QA matrix
- [`docs/features.csv`](docs/features.csv) — Feature parity tracker
- [`sdk/README.md`](sdk/README.md) — Plugin platform & `.vqp` CLI reference

---

## ⚖ License & Attribution

- **Source Code:** Licensed under **[GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)](LICENSE)**.
- **Modification notice:** Modified by Abhimanyu Raj, 2026 — based on mpvRx.
- **Bundled font:** Google Sans Flex is licensed under the SIL Open Font License 1.1; see [`app/src/main/assets/fonts/LICENSE-OFL.txt`](app/src/main/assets/fonts/LICENSE-OFL.txt).
- **Upstream Attribution:** Ondalira is built upon **[mpvRx](https://github.com/Riteshp2001/mpvRx)** by Ritesh Pandit and contributors, and leverages open-source components including **mpv**, **libplacebo**, **FFmpeg**, **Media3**, and **yt-dlp**.
- **Brand Policy:** The **Ondalira** name and original dragon artwork files under `branding/ondalira/` are governed separately by **[`TRADEMARK.md`](TRADEMARK.md)**. They are preserved byte-for-byte; third-party forks distributing modified builds should substitute their own branding and package identity.

<div align="center">
  <sub>Crafted with care by <strong>Abhimanyu Raj</strong> · Built for people who care how their media player feels, performs, and protects their privacy.</sub>
</div>
