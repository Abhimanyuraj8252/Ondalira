<div align="center">

<img src="branding/ondalira/ondalira-dragon-512.png" alt="Ondalira dragon logo" width="160" />

# Ondalira

### The media player that is also a platform.

**Flagship video and music playback on Android — powered by a native `libmpv` core, wrapped in a design system built from scratch, and extended by a sandboxed plugin platform with its own SDK.**

Offline-first. Private by design. Fast on low-end hardware, beautiful on flagship hardware.

<p>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/releases/latest"><img src="https://img.shields.io/github/v/release/Abhimanyuraj8252/Ondalira?label=Latest%20Release&color=0891B2&style=for-the-badge" alt="Latest Release" /></a>
  <a href="https://github.com/Abhimanyuraj8252/Ondalira/actions/workflows/android.yml"><img src="https://img.shields.io/github/actions/workflow/status/Abhimanyuraj8252/Ondalira/android.yml?branch=main&label=CI&color=7C3AED&style=for-the-badge" alt="CI Status" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9336)-10B981?style=for-the-badge&logo=android&logoColor=white" alt="Android 8.0 and above" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF?style=for-the-badge&logo=kotlin&logoColor=white" alt="Kotlin and Jetpack Compose" />
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-AGPL--3.0-E5C787?style=for-the-badge" alt="AGPL-3.0 License" /></a>
</p>

**[⬇ Download](#download--install) · [⭐ Plugin Platform](#-the-core--a-real-plugin-platform) · [📱 Screenshots](#-screenshots) · [✨ Features](#-features) · [🏗 Architecture](#-architecture) · [🛠 Build](#-build-from-source) · [⚖ License](#-license--attribution)**

</div>

---

## Why Ondalira?

Most media players stop at playing files. Ondalira goes further:

| | |
| --- | --- |
| 🎬 **Cinema-grade playback** | Native `libmpv` engine — nearly every codec and container, HDR, Anime4K shaders, dual subtitles |
| 🎵 **A real music player** | Full library, playlists, synced lyrics that highlight line by line, visualizers, equalizer |
| ⭐ **A plugin platform** | Extend the player with sandboxed plugins — no-code, low-code, or full code with an SDK |
| 🔒 **Privacy that holds** | Hidden and vault media never leak into recents, rankings, or statistics |
| 🌐 **Your servers, your network** | SMB, FTP, SFTP, WebDAV, DLNA, Jellyfin, Syncplay, Cast |
| 🎨 **Designed, not skinned** | Its own design system, dragon identity, Liquid Glass, wallpapers, gradients, fonts |
| ⚡ **Butter-smooth on low-end** | Performance is a design requirement, not an afterthought |

Everything runs on-device and offline-first. Your library, history, and statistics stay on your phone. Network features only connect to servers **you** add.

---

## ⭐ The Core — A Real Plugin Platform

> **This is what makes Ondalira different from every other player.**
>
> Ondalira ships a **versioned, sandboxed plugin system** (`.vqp` packages) that brings VS Code-style extensibility to a media player. Plugins render their own UI inside the app, react to playback events, and drive the player through host commands — **without forking the app, and without ever getting ambient access to your files, network, or credentials.**

### 🧩 What a plugin can do

| Surface | Count | What it means |
| --- | ---: | --- |
| **UI extension points** | 11 | Render buttons, text, toggles, and sliders — in your own colors — across Home, Music, Tools, Network, Profile, Settings, and the player |
| **Player action slots** | 3 | Add your own actions directly into the player |
| **Playback events** | 6 | React automatically to play, pause, seek, position, and track changes |
| **Host commands** | 21 | Seek, bookmark, queue, notify, and more — returned from your plugin code |
| **Capability snapshots** | 12 | Read scoped data (queue, library, position…) only with the matching permission |
| **Permissions** | 20 | Every capability is permission-gated and enforced by the host |

### 🛠 Three ways to build a plugin

**1. No-code — Plugin Studio, inside the app.**
Settings → Plugins → Plugin Studio. Pick an extension point, compose the UI with a live preview, set conditions and colors, and install. No code at all.

**2. Low-code — edit the generated JavaScript.**
Start from a Studio plugin and refine its logic by hand.

**3. Full code — the SDK.**
Write a manifest plus a single-file JavaScript entry (`onAction`, `onPosition`, or `onEvent`) and package it with the zero-dependency Python CLI in [`sdk/`](sdk/README.md):

```sh
python3 sdk/vqp init my-action.json --template action \
  --id my-action --title "Mark for later" --label "Review" --operation bookmark
python3 sdk/vqp validate my-action.json
python3 sdk/vqp test my-action.json --position-ms 72345
python3 sdk/vqp pack my-action.json
python3 sdk/vqp inspect my-action.vqp
```

Sample bundles — actions, player buttons, chapter actions, bookmark presets, Lua chapters, and more — live in [`sdk/samples/`](sdk/samples/). An offline visual editor (`sdk/studio.html`) and optional Ed25519-signed catalogs are included.

### 🔍 Developer Mode & the Inspector

Turn on **Developer Mode** in Settings and tap any element in the app: the **Inspector** shows that element's extension-point ID on the spot, so you never guess where a plugin can attach. The complete catalog — every ID, where it lives, and how to build against it — is documented in [`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md) and browsable in-app (Settings → Plugins → All Extension IDs).

### 🛡 Security model

- Plugins run in an **isolated AndroidX JavaScriptSandbox**: 32 MiB isolate heap, 750 ms evaluation budget, capped return size, single-file entry (`async`/`import` rejected), and **no ambient filesystem, network, or DOM access**.
- Capabilities are granted per plugin — *Allow once*, enable/disable, and quarantine for misbehaving packages — with package inspection before anything is enabled.
- Catalogs can be verified with **Ed25519 signatures**, so a signed catalog's plugins are exactly the ones its publisher shipped.

---

## 📱 Screenshots

### 🏠 Home — Your Library at a Glance
**Folders with counts, sizes, and NEW badges — list or grid, your choice.**

<p align="center">
  <img src="docs/screenshots/ondalira-home-list.jpg" alt="Home list view" width="46%" />
  <img src="docs/screenshots/ondalira-home-grid.jpg" alt="Home grid view" width="46%" />
</p>

### 🎵 Now Playing — Music, Alive
**Artwork, live lyric line, queue, speed, and equalizer in one premium screen.**

<p align="center">
  <img src="docs/screenshots/ondalira-now-playing.jpg" alt="Now Playing" width="62%" />
</p>

### 🎤 Synced Lyrics — Every Line on Time
**Embedded or online lyrics with line-by-line highlight tracking and automatic sync correction.**

<p align="center">
  <img src="docs/screenshots/ondalira-lyrics-synced.jpg" alt="Synced lyrics" width="62%" />
</p>

### 🎧 Music Library — Songs, Albums, Artists, Playlists
**Browse by song, folder, album, artist, or playlist — with durations and per-track actions.**

<p align="center">
  <img src="docs/screenshots/ondalira-music-songs.jpg" alt="Music songs" width="46%" />
  <img src="docs/screenshots/ondalira-music-folders.jpg" alt="Music folders" width="46%" />
</p>

### 🎬 Video Player — Cinema in Your Pocket
**Codec badges, chapter-aware seek bar, and luminous controls that stay visible on any frame.**

<p align="center">
  <img src="docs/screenshots/ondalira-video-player.jpg" alt="Video player" width="100%" />
</p>

### 🎛 Controls Drawer — Everything Within Reach
**Chapters, speed, decoder, HDR, PiP, popup play, Cast, clips, media info — one compact drawer.**

<p align="center">
  <img src="docs/screenshots/ondalira-controls-drawer.jpg" alt="Controls drawer" width="100%" />
</p>

### 🧰 Tools Hub — 19 On-Device Tools
**Local Media Studio, Watch Inbox, Safe Link Analyzer, download templates — plugins first.**

<p align="center">
  <img src="docs/screenshots/ondalira-tools-hub.jpg" alt="Tools hub" width="62%" />
</p>

### 🌐 Network — Your Servers, Your Rules
**Play a link, saved servers, and SMB / FTP / SFTP / WebDAV / DLNA browsing.**

<p align="center">
  <img src="docs/screenshots/ondalira-network.jpg" alt="Network" width="62%" />
</p>

### 👤 Profile — Your Viewing, Organized
**Recently played, recently added, and your playlists — private and on-device.**

<p align="center">
  <img src="docs/screenshots/ondalira-profile.jpg" alt="Profile" width="62%" />
</p>

### ⚙ Preferences — Searchable & Category-Wise
**Plugins & Developer first, then Appearance, Liquid Glass, Playback, and more.**

<p align="center">
  <img src="docs/screenshots/ondalira-preferences.jpg" alt="Preferences" width="62%" />
</p>

### 🎨 Appearance — Make It Yours
**Dark / Light / System / Gray, app themes, wallpapers, gradients, and Liquid Glass.**

<p align="center">
  <img src="docs/screenshots/ondalira-appearance-themes.jpg" alt="Appearance" width="62%" />
</p>

### 🔧 Advanced — Power-User Control
**Backup & restore, storage root, `mpv.conf` / `input.conf`, and Lua/JS scripts.**

<p align="center">
  <img src="docs/screenshots/ondalira-advanced-backup.jpg" alt="Advanced settings" width="46%" />
  <img src="docs/screenshots/ondalira-export-settings.jpg" alt="Export settings" width="46%" />
</p>

**📤 Export Settings (right) — selective XML export; credentials are never included.**

### 🧪 Supported Codecs — Know Your Device
**Exactly which hardware and software decoders your device exposes.**

<p align="center">
  <img src="docs/screenshots/ondalira-supported-codecs.jpg" alt="Supported codecs" width="62%" />
</p>

---

## ✨ Features

### 🎬 Playback Engine
- Native **`libmpv`** core with hardware and software decoding, HDR tone mapping, and Anime4K GLSL shaders.
- A single-owner playback session that survives rotation, picture-in-picture, popup play, and background handoff without restarting the stream.
- Frame stepping, A–B repeat, chapters and bookmarks, customizable gestures, precise playback speed, aspect-ratio and zoom controls, and a compact controls drawer visible on pure-black and bright-white frames alike — with zero live-blur cost during playback.
- **Anime-friendly:** intro/outro auto-skip with an always-visible Skip chip and 6-second Undo, dual subtitles with ASS styling, and dialogue seek.
- Power-user access: editable `mpv.conf` / `input.conf`, Lua/JS scripts, and a Supported Codecs screen reporting exactly which decoders your device exposes.

### 🎵 Music & Lyrics
- A complete music library — Songs, Albums, Artists, Playlists, and Folders — in list or grid form.
- **Synced lyrics** from embedded tags or online sources, with line-by-line highlight tracking, automatic sync correction, per-track offset control, and a live lyric line inside Now Playing.
- Now Playing with artwork, queue, playback speed, equalizer, and beat-reactive, touch-interactive visualizers.
- 18 audio and 18 video seek-bar styles, selectable right from the player menu.

### 🔒 Library & Privacy
- Folder, folder-tree, and library views with search, A–Z sorting, and independent visibility switches for hidden (dot-prefixed) folders and `.nomedia` subtrees.
- **Secure Folder** vault protected by PIN/biometrics.
- Hidden, vault, marker, and blacklisted media are excluded — on both read and write — from Recents, Most Played, Watch Statistics, and playlist history, so private files never leak into rankings.
- Private, on-device watch statistics and profile. **No account, no tracking, no ads.**

### 🌐 Network & Streaming
- Browse and stream from your own servers over **SMB, FTP, SFTP, WebDAV, and DLNA**; play any stream URL directly (HLS/DASH included).
- Dedicated **Jellyfin** client, Subsonic support, IPTV M3U/EPG, **Syncplay** watch-together rooms, and Cast.
- LAN sharing to play or hand off media across devices on your local network.

### 🧰 Tools & Downloads
- A searchable **Tools hub** (19 tools) that works entirely on-device: Local Media Studio (clip trim, remux, audio extraction, subtitles, contact sheets), Watch Inbox, Safe Link Analyzer, download templates, and more.
- A resilient **download engine** with strong-ETag byte-range resume, atomic checkpointed staging, an offline storage planner, and batch link review — interrupted downloads resume instead of restarting.
- **Selective backup/restore** as plain XML with integrity checks; server credentials are never written into an export.

### 🎨 Appearance
- A bespoke design system derived from the original dragon artwork — Obsidian surfaces, Glacial Cyan, Amethyst Violet, and Champagne Gold — with Dark, Light, System, and Gray modes, true AMOLED black, Material You dynamic color, and high-contrast options.
- **Liquid Glass** optical surfaces (opt-in): realistic glass that automatically falls back to a frosted, zero-lag surface on low-end hardware. The solid UI is fully designed in its own right — glass is an enhancement, never a requirement.
- Wallpapers (including anime and manga sets, plus your own images), multi-color gradient accents with contrast protection, custom themes, text-color choice, and a font-family selector using fonts already on the device.
- Adaptive layouts for phones, tablets, and TV D-pad navigation.

### 🔄 Updates
- Built-in **GitHub auto-updater**: checks on launch and on demand, selects the exact ABI/variant APK for your device, shows the Markdown changelog, and downloads and installs with progress and verification.

---

## 🏗 Architecture

Ondalira is built in clean, testable layers. Expensive work — storage scanning, background transfers, extension code — never blocks the main or decoder thread.

| Layer | What lives there | Key ideas |
| --- | --- | --- |
| **🎨 Presentation** | Jetpack Compose + Material 3 UI: adaptive navigation (phone bar, tablet rail, TV D-pad), browser/search/filters, player controls, Music, Tools, Network, Jellyfin, Profile, Plugins | One design system, centralized tokens, zero live-blur during playback |
| **🧠 Session & Domain** | `PlaybackSession` (single owner: queue, PiP, audio focus), Privacy Guard (hidden, vault, `.nomedia`), Plugin Host (capability broker, quarantine), Downloads (ETag resume, verification) | Single source of truth for playback; privacy enforced on read **and** write |
| **💾 Data & Native** | `libmpv` + Media3 + FFmpeg (HW/SW decode, HDR, Anime4K), Room database (history, stats, playlists), MediaStore + SAF scanners, network clients (SMB, SFTP, WebDAV, Jellyfin) | Native power with a clean Kotlin boundary |

**How a tap becomes playback:** the UI sends intent to the single-owner `PlaybackSession`, which drives the native `libmpv` core; the Privacy Guard filters every library read and history write; plugins observe events and return host commands through the capability broker — never touching files or network directly.

### Tech stack

| Area | Technologies |
| --- | --- |
| Language & runtime | Kotlin, Java 17, Coroutines, Flow, C++ / JNI (CMake) |
| UI & design | Jetpack Compose, Material 3, Navigation 3, adaptive layouts |
| Media engine | `libmpv`, AndroidX Media3, TagLib, MediaInfo, Anime4K GLSL |
| Persistence & DI | Room (KSP), `AtomicFile`, Koin, Kotlinx Serialization |
| Networking | OkHttp, SMBJ, JSch (SFTP), Commons Net (FTP), Sardine (WebDAV), NanoHTTPD, Cast |
| Plugins | `.vqp` packages, AndroidX JavaScriptSandbox, Ed25519 catalog signing, Python SDK CLI |
| Build & QA | Gradle Kotlin DSL, ABI splits, R8, JUnit, AndroidX Test, CycloneDX SBOM, GitHub Actions |

---

## 🔬 Engineering Notes

Real problems solved in this codebase — useful context for reviewers and technical interviews.

**1. Eliminating hidden-media leaks.** Files in dot-prefixed folders, `.nomedia` subtrees, custom hidden markers, blacklisted folders, or the Secure Folder could still surface in Most Played rankings. Root causes included vault-unaware session tracking, percent-encoded dots (`%2E`) and `#` fragments in `file://` URIs, and a null `MediaStore` `DATA` column on scoped storage silently disabling marker checks. The fix hardened path handling, added normalized ancestry walks and retroactive purging on read, and reconstructed paths from `RELATIVE_PATH` + `DISPLAY_NAME` — verified by unit and instrumentation tests.

**2. An always-visible controls handle at zero blur cost.** The player's bare edge chevron vanished against pure-black frames. It became a docked obsidian-glass pill — dual-tone gradient rim, luminous grip strip, haptic threshold tick, full 52 dp touch target — drawn without runtime blur, keeping 60/120 fps playback smooth on constrained hardware.

**3. Zero-lag Liquid Glass.** Preference cards draw rims inside `drawWithCache` (zero extra layout nodes), and glass surfaces degrade to frosted panels with luminous rims on low-end devices — same look, no offscreen-blur lag.

**4. Reliable intro/outro skip.** Auto-suppressed segments are tracked separately from skipped ones, so Undo stops auto-skip loops without hiding the manual Skip button; boundary tolerance and fallback position reading cover `time-pos` lag at transitions.

**5. Supply-chain and release hygiene.** CI validates branding-asset SHA-256 integrity, SDK package-security checks, download-queue recovery, unit tests, multi-ABI APK verification (`apksigner`, `aapt2`, `zipalign`), and emulator smoke tests. Each release generates a **CycloneDX 1.5 SBOM** with SHA-256 checksums for every APK.

---

## ⬇ Download & Install

**Requirements:** Android 8.0 (API 26) or newer.

1. Open the [**Releases**](https://github.com/Abhimanyuraj8252/Ondalira/releases/latest) page.
2. Download the APK for your device:
   - **`Ondalira-arm64-v8a`** — recommended for modern 64-bit phones and tablets
   - **`Ondalira-armeabi-v7a`** — older 32-bit ARM devices
   - **`Ondalira-x86_64` / `Ondalira-x86`** — emulators and x86 hardware
   - **`Ondalira-universal`** — one APK containing all ABIs
3. Install it. Updates afterwards are handled by the built-in updater, which picks the exact variant for your device.

---

## 🛠 Build from Source

**Prerequisites:** JDK 17+ and the Android SDK (Platform 37.2, Build-Tools 37.0.0).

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

---

## 📚 Documentation

| Document | What it covers |
| --- | --- |
| [`docs/PLUGIN_SYSTEM.md`](docs/PLUGIN_SYSTEM.md) | The complete plugin platform: model, runtimes, manifest format, extension-point catalog, security |
| [`sdk/README.md`](sdk/README.md) | `.vqp` SDK and CLI reference |
| [`docs/GUIDE.md`](docs/GUIDE.md) | User and testing walkthrough |
| [`docs/PRIVACY.md`](docs/PRIVACY.md) | Offline-first privacy guarantees |
| [`docs/PERFORMANCE.md`](docs/PERFORMANCE.md) | Performance engineering notes |
| [`docs/RELEASE.md`](docs/RELEASE.md) | Release gates, signing, and CycloneDX SBOM |
| [`docs/TEST_MATRIX.md`](docs/TEST_MATRIX.md) | Coverage and device QA matrix |
| [`docs/STATUS.md`](docs/STATUS.md) | Verified engineering milestones |
| [`CHANGELOG.md`](CHANGELOG.md) | What changed in every release |

---

## ⚖ License & Attribution

- **Source code:** licensed under the **[GNU Affero General Public License v3.0 or later (AGPL-3.0-or-later)](LICENSE)**.
- **Upstream:** Ondalira is a modified work based on **[mpvRx](https://github.com/Riteshp2001/mpvRx)** by Ritesh Pandit and contributors, used and redistributed under the AGPL-3.0. Modification notice: modified by Abhimanyu Raj, 2026. Ondalira also builds on open-source components including **mpv**, **libplacebo**, **FFmpeg**, **AndroidX Media3**, and **yt-dlp**; each retains its own license.
- **Bundled font:** Google Sans Flex, licensed under the SIL Open Font License 1.1 — see [`app/src/main/assets/fonts/LICENSE-OFL.txt`](app/src/main/assets/fonts/LICENSE-OFL.txt).
- **Brand policy:** the **Ondalira** name and the original dragon artwork under `branding/ondalira/` are governed separately by **[`TRADEMARK.md`](TRADEMARK.md)** and preserved byte-for-byte. Forks distributing modified builds should substitute their own branding and package identity.

<div align="center">

### Ondalira — built for people who care how their media player feels, performs, and protects their privacy.

**Created by [Abhimanyu Raj](https://github.com/Abhimanyuraj8252)**

⭐ If Ondalira earns a place on your home screen, a star helps other people find it.

</div>
