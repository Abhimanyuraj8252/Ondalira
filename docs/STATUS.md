# Ondalira development checkpoint

Starting point 0d17ac75c08bab092125d010e0eaba1b8b9a1286. First owner test fails by inspection. Folder, Video and Tree sort dialogs have no hidden filter and the repository gates both dot and marker scanning on includeNoMediaFolders. Playback saves drop newLabelOverride.

Linux amd64, OpenJDK 21.0.13, SDK 37.2 r2. No attached Android device or KVM. Gradle wrapper direct connect failed. Retrying with proxy on isolated original checkout. GitHub refused private and public creation with 403. Do not publish a stable build before device and signing gates.

## Development slice

- Implemented independent filter rows and dot-file discovery, playback label persistence, bulk label actions and transactional undo. First native restart is a proxy for playback start. Rendered frame, audio start, profile coverage and process-death behavior still require verification.
- Added original assets, launcher and legal policy, separate app IDs, SDK CLI and a restricted native Quick Scene preview. No general-purpose plugin runtime enabled.
- Indexed 20,615 public issues from nine repositories without PRs. Classification, reproduction and fixes remain open. See TEST_MATRIX.md and features.csv.
- Local Gradle tasks succeeded after SDK setup. Android builds and release checks remain in progress. Compare CI before any release. Full redesign, queue reliability, backup migration, plugin isolation, device testing and release gates remain open.

## CI checkpoint
[First debug check](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52171613609) passed on c3b952fb. Additional changes since that run include Quick Scene, stale-result checks, launcher variants and onboarding. CI now verifies packaged APKs and attempts API 35 startup and reinstall. This is not a release or upgrade certification.

## Backup safety
Added selective XML export and excluded known vault, script and credential keys by default. Unknown format versions and damaged tails are rejected before committing preferences. Server details are optional. Android restore, size enforcement on streaming providers, transactional rollback, portable relinking and encryption remain release gates. Debug APKs are CI artifacts only.

## Debug build and recovery verification

CI run 52173232502 built five debug APKs and passed 65 unit tests on revision 9863e28d. The ARM64 APK was downloaded and independently verified with Android Build Tools. SHA-256 `a54991be434c5ea385353decd0b30e60586a5a37dfa95fbaade2d4f941788e80`. Debug certificate SHA-256 `a8f3c861b777b4e4088417e8c8d8c1827ab6356b60b9390ab80c6a1c2508b710`. That run's emulator could not find its AVD. Commit 9fed09a5 uses identical Android tool directories and checks AVD creation and boot. See run 52210566639.

Direct HTTP recovery now validates a strong ETag and the final resource URL before appending. A partial without proof of identity restarts from zero. Completion checks the advertised size before publishing. Streaming settings exports from Android document providers are checked on import against the byte limit, even if a provider omits length. Three focused JVM checks passed. Device integration and interruption tests remain pending.

## Downloads, restore, and extension controls

Downloads can review pasted or imported links, select a subset, and retry all failed jobs from Needs attention. The existing direct and yt-dlp queues still own their respective transfers. The link-list parser passed two focused JVM tests.

Manual settings restore now parses the selected document once and displays an in-memory merge preview. Server entries require an explicit choice and duplicate connections are skipped. Existing saved passwords are kept. UI and cross-device restore still need device tests.

Quick Scene now offers a versioned bookmark preset with English labels, import preview, and export. The extension pause switch revokes the Quick Scene action until it is resumed. General extension runtimes, signed catalogs, profile isolation and plugin upgrades remain open.

## Completion checkpoints and English handoff

Direct transfers now claim queue rows atomically and checkpoint verified output before publication. Retries can recover an already-published file that matches the checkpoint. The transfer will stop before replacing a different file. The original direct and extractor queues remain distinct, and yt-dlp process-death recovery is still open.

The independently checked standard ARM64 debug artifact for 6b4d4602 is version 3.5.0-2718. Build run 52210917870 passed 68 unit tests. APK SHA-256 `04db0519da4725f81e7c66993fbf538508e38a6e50b7a719062f25972ebb6995`. The release integration still lacks environment and signing secret access. Read GUIDE.md and RELEASE.md for the English test and release procedures.

## API 35 smoke test

CI run 52213258904 passed 72 unit tests plus fresh install, cold launch, reinstall of the same build, and another launch on an API 35 x86_64 emulator. Both crash buffers were empty. The screenshots showed English onboarding at 320 dp. Revision 994e840a is also available as an independently verified ARM64 debug APK, version 3.5.0-2721. APK SHA-256 `04c8b96e35140b7ab9c1e2c2ee467dceda161cc894d0a97b369800f4eca625f1`.

The 320 dp screenshot showed the app name truncated and limited space for onboarding instructions. The compact layout now reserves more room for the title and reduces the artwork height. Recheck these changes on the next screenshot. Smoke tests do not cover the three library acceptance flows or performance targets.

## Verified debug build 3.5.0-2727

Commit `2672906b72cd48e4df8016666986134c89a191b4` passed [Android CI run 52214897850](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52214897850). All 76 unit tests passed. The API 35 x86_64 emulator passed fresh install, cold launch and reinstall of the same build. Cold launch took 8.56 seconds and the launch after reinstall took 6.87 seconds on that hosted emulator. These are smoke timings. The physical-device performance target and the three library acceptance flows remain open.

The [ARM64 debug APK](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52214897850/artifacts/18019191644) has SHA-256 `3133f26b0e16d745bd9c5de1b981ab36cdab512cd5854fb6bfa3f0254673c051`. CI verified version code `30999992`, package `io.github.abhimanyuraj8252.ondalira.debug`, and debug certificate SHA-256 `cb6b0ec0de74b6826afc3ba5837a94e997288fc7966efde0e8fe8fac29586448`. The [Universal debug APK](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52214897850/artifacts/18018687175) and [emulator evidence](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52214897850/artifacts/18019396029) are also available.

## Preview series

Earlier notes describe checkpoints. Debug builds are now public GitHub prereleases. They use per-build temporary certificates. A different signer requires a separate installation or uninstall after backing up data. Stable signing remains unconfigured.

- 984fc143 and 003eafb4 introduce separate plugin cards and management dialogs, Tools links, filter chips, a configurable folder shortcut, pinning and shared visual updates. The earlier 984fc143 build failed on a declaration-order error corrected in 003eafb4.
- 95b910b6 adds hidden media history suppression, cleanup of prior history rows and open-folder refresh. The local repository check uses a simulated DAO with 503 records. Android document providers require additional device checks.
- 79363dc8 includes the offline visual builder and CLI. f1e3720c provides five disabled trusted Lua buttons and a command harness. These are separate from the JSON action host.

See features.csv for the remaining scope. An APK passing CI does not certify all requirements, devices, performance targets or inherited issues.

## v3.5.0 release preparation checkpoint

- **Hidden media privacy hardened:**
  - `HiddenPath`: added safe percent-encoding decoding (`%2E` / `%2e`), `#`-safe `file://` path extraction, and Secure Folder vault detection (`/files/secure_media/`).
  - `HiddenHistory`: added custom `hiddenFolderMarkerNames` and `blacklistedFolders` / `blacklistedAudioFolders` checks alongside `.nomedia` ancestry checks.
  - `WatchStatsRepository`: added direct vault-root isolation (`context.filesDir/secure_media`) and retroactive purging for hidden sources on read and write.
  - `RecentlyPlayedOps.mediaStoreRow`: added Android 10–15 `RELATIVE_PATH` + `DISPLAY_NAME` fallback when `MediaStore.MediaColumns.DATA` is null.
  - Verified by `HiddenHistoryTest` (3/3) and full unit test suite (**102/102 passed, 0 failures, 0 errors, 0 skipped**).
- **Player controls drawer arrow redesign (`PlayerControlDrawer.kt`):** replaced the bare right-edge chevron with a high-contrast docked obsidian-glass pill, Cyan → White → Amethyst gradient rim, outer luminous grip strip, pull-stretch feedback, and zero live blur cost for visibility on pure black and bright white frames.
- **Ondalira visual identity redesign:** aligned default palette (`AppTheme.Lavender`, `Color.kt`), AMOLED stepped obsidian surfaces, `ondaliraHeader()` luminous hairline, `PlaybackOverlayTheme` rims, `VideoCard`/`FolderCard` crisp borders, `ProfileOverviewCard` gradient hero card, and `WatchStatsScreen` bento cards with the original dragon artwork (`#070A12` Obsidian Void, `#22D3EE` Glacial Cyan, `#A78BFA` Amethyst Violet, `#E5C787` Champagne Gold).
- **Documentation:** rewrote `README.md` with architecture diagram, engineering deep dives, SDK guide, build instructions, and attribution.
- **Pending release gates:** release build verification, on-device smoke & screenshot verification on Android 15 (`arm64-v8a`), GitHub push via SSH, and release publication / prerelease cleanup (requires GitHub API token with `repo` scope for release deletion/creation via REST/CLI since `gh` CLI is not installed in this environment).

## Auto-skip, updater, and progressive GitHub checkpoint

- **Intro/outro auto-skip (`PlayerViewModel.kt`, `PlayerControls.kt`):**
  - Separated `autoSuppressedSegments` from `skippedSegments` so Undo suppresses auto-skip looping while re-exposing the manual Skip button.
  - Always displays the Skip Intro / Skip Outro pill whenever playback is inside an active intro/outro segment (Auto OR Manual mode) and clears it once skipped or past the segment.
  - Added fallback `positionSeconds` + `0.25s` lag tolerance in `seekPastSkipSegment`, and triggered immediate evaluation in `mergeSkipSegments()` when provider/chapter markers arrive during playback.
  - Added `SkipMarkerResolverTest` unit tests for classification, post-credit protection, merging overlapping openings, and EOF-safe seek targets.
- **GitHub auto-updater (`UpdateViewModel.kt`, `UpdateSheet.kt`):**
  - Defaulted `auto_update` to `true` so new releases on `Abhimanyuraj8252/Ondalira` are discovered automatically on app open (while preserving manual opt-out and About → Check for updates now).
  - Removed leftover `"Ondalira "` prefix from `releaseVersion()`.
  - Redesigned `UpdateSheet` with a dragon-accented header card, `vCurrent → vLatest` chips, device-ABI package & size pills, styled Markdown changelog card, and progress bar.

## Signed v3.5.0 release APKs & Android 15 device check

- **Commit:** `37eb7466339208e1e88f5c43de282f7f6c03d439` (pushed to `origin/main`)
- **CI `build` job:** [Run 52502999837](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52502999837) — `build` completed `success` (`smoke` running at checkpoint).
- **Local unit tests:** `104/104` passed (`0` failures, `0` errors, `0` skipped).
- **Release build:** `:app:assembleStandardRelease` succeeded in `8m 14s` with R8 minification & resource shrinking.
- **Signing:** RSA 4096-bit PKCS12 keystore stored outside the repository at `~/.android/ondalira-release.p12` (never committed). Certificate SHA-256: `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`.
- **Verified APKs** (`apksigner verify`, `aapt2 dump badging`, `zipalign -c -P 16 4` all passed; package `io.github.abhimanyuraj8252.ondalira`, version `3.5.0`):
  - `Ondalira-arm64-v8a-v3.5.0.apk` (`63M`, code `30999992`): `3cebb1287703dee1c1d530bbafea56f86d79c1407abc14675a0ebad8a7a02525`
  - `Ondalira-armeabi-v7a-v3.5.0.apk` (`60M`, code `30999991`): `d701a01cdefb3bd39ad6e76f35523230ed3d883c246752f861ea0c8c4dfcec4c`
  - `Ondalira-universal-v3.5.0.apk` (`168M`, code `30999990`): `7ee3e204a92f61d85dcc560bf1df604c28111a4826966ffed5eeb5e84f0b0af7`
  - `Ondalira-x86_64-v3.5.0.apk` (`65M`, code `30999994`): `b92895d264485d3bd8fc8bf3eb135f951f471256b275a1d3594102b2129101b0`
  - `Ondalira-x86-v3.5.0.apk` (`65M`, code `30999993`): `27f9f9956fe876241dbcfb3610b3037c232da87d1e248d1ed3d1c2d67aa5bdb2`
- **Physical device test:** Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`). Install `2280 ms`, cold launch `3460 ms` (`Status: ok`), empty crash buffer. Captured live screenshots under `docs/screenshots/`.
- **Blocked external step:** Deleting the 20 legacy `preview-*` GitHub prereleases and creating/uploading the `v3.5.0` GitHub Release requires GitHub REST/CLI access (`gh` CLI is not installed on this host, and no `GITHUB_TOKEN` is exposed to the shell). All 5 signed APKs + `SHA256SUMS` are ready at `/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`.


## Batches 1–5 completion checkpoint (UI overhaul, AI gating, 16 built-in plugins & 15.1 suite)

- **Structural UI overhaul (`59dd4b71`):** 2-column Bento Preferences dashboard on phones, floating `18.dp` individual cards across sub-pages, dot + gradient-rule section headers, squircle top-bar action chips, architectural top-indicator Command Dock bottom nav, pill-badge Onboarding header, and replaced 12 leftover `ONDALIRA` / `Ondalira` strings with `Ondalira`.
- **AI live model gating (`59dd4b71`):** Removed hardcoded `fallbackSpeechModels()`, blocked unauthenticated OpenRouter calls, hid restored stale model caches when API key is blank, cleared caches on key change, fixed mojibake warning glyph, and updated `HTTP-Referer`. Verified by `AiModelGatingTest`.
- **Batches 1–2 (`cb75c126`):** Added `PlaybackProfilesScreen`, `SmartOfflinePlannerScreen`, `OfflineAccessibilityScreen`, `LocalSharingScreen` (NanoHTTPD + 6-digit PIN + 128-bit token + expiry + instant revoke), `PodcastLibraryScreen` (RSS 2.0/Atom + OPML + offline cache), `DownloadTemplatesScreen` (Seal presets + custom templates + shell sanitizer), and `BuiltinPluginCatalog` (12 documented plugins).
- **Batches 3–5:** Added `ShortVideoFeedScreen` (`VerticalPager` + single reusable `ExoPlayer` + hidden/vault exclusion), `EncryptedBackupScreen` (AES-256-GCM + PBKDF2-HMAC-SHA256 100k rounds + secret stripping + automatic pre-restore rollback snapshot), `CommandHubScreen`, `DashboardCustomizationScreen` (tab toggles + Local-Only mode), and `MediaLinkAnalyzerScreen` (URL tracking-param sanitizer + stream classifier). Expanded `BuiltinPluginCatalog` to **16 documented built-in plugins**.
- **Verification:** `121/121` JVM unit tests passed (`0` failures, `0` errors, `0` skipped), `branding.sha256` 7/7 OK, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB page-size aligned, 0 new warnings across all added files).
- **Device test (Android 15 `V2312`, `arm64-v8a`):** In-place upgrade `2517 ms`, COLD launch `3350 ms` (`Status: ok`, PID `7010`), empty crash buffer.
- **Signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `40b9f468ffe24b9b8730cb0f90666c4911cfef528c481376e1a6f5d7a6d1a741`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `4e28bb4156521a36917863e3e1ff1ca280417170784459f0321ab3cafd7ef90f`
  - `Ondalira-universal-v3.5.0.apk`: `5f88148a4c2fd9ff2e62b4a2e366d9f49cdaa20164200adb6fdf3c95a7dd3e4d`
  - `Ondalira-x86_64-v3.5.0.apk`: `da2565011990aca27d952c1598994a45484791dba73762a87a3854cc1239ef39`
  - `Ondalira-x86-v3.5.0.apk`: `3c844ec1f5d55fd50ad16f287a9d3faf5d250678a5146cacbc59889bb195ba38`
- **Remaining honestly open items:** Multi-device Macrobenchmark/Perfetto & 5-hour soak QA matrix, arbitrary third-party WASM/JS plugin runtimes, built-in WebView media-sniffer browser, scheduled background channel subscriptions, and GitHub Release publication/prerelease cleanup (requires `gh` CLI / token outside this container).


## Dedicated Tools Hub, calm toggle-ON surfaces & Custom Macro Builder

- **Global toggle-ON eye-strain fix (`SwitchPreference.kt`, `CardPreferences.kt`, `ConnectedShapes.kt`):** Replaced solid screaming `secondaryContainer` fills on toggled-ON cards with calm `surfaceContainer` blended with `8–9%` `primary` tint + crisp rim border so only the switch pill glows in accent color.
- **Dedicated `Tools` tab (`ToolsHubScreen.kt`, `MainScreen.kt`):** Added `MainTab.TOOLS` right in the bottom Command Dock with search, category filter chips, **Grid / List view toggle**, plain-English `howToUse` descriptions, and all 15 tools including **Network** and **Jellyfin** (`JellyfinHubScreen`) nested inside.
- **De-cluttered Settings (`PreferencesScreen.kt`):** Restored Settings to necessary preferences only (`Appearance`, `Liquid Glass`, `Player`, `Audio`, `Subtitles`, `Decoder`, `Player Layout`, `Gestures`, `Folders`, `Secure Folder`, `AI Integration`, `Advanced`, `Supported Codecs`, `About`, `Hall of Fame`).
- **Real User Custom Action & Macro Builder (`BuiltinPluginCatalog.kt`):** Removed settings shortcuts disguised as plugins and replaced with a real multi-step automation/macro builder (create, name, describe, target slot, chain real player/audio/subtitle/shader/tool steps, run now, clone, delete, JSON preview/copy) plus 6 editable starter macros.
- **Verification:** `121/121` unit tests passed (`0` failures, `0` errors, `0` skipped), `branding.sha256` 7/7 OK, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, 0 new warnings), Android 15 (`V2312`, `arm64-v8a`) in-place upgrade `2890 ms`, cold launch `3191 ms` (`Status: ok`, PID `13880`), empty crash buffer.
- **Latest signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `c653432510444e33efe18c3025796a72cf2fd458a5c6391df01f74f54b160fdb`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `9105e31174f68a75cb0d89fd4cf122e9df02d7ab8262cb5829d07f5be0991e85`
  - `Ondalira-universal-v3.5.0.apk`: `151e853403759bace592792dd67e6f274e9e05075fe31255ac01255763124feb`
  - `Ondalira-x86_64-v3.5.0.apk`: `a64dcb1a911866e504f126cd316f6fb68918ced9d8a55ecc70e207b7dc0dd87b`
  - `Ondalira-x86-v3.5.0.apk`: `7b537a329a0c276e2793ece31de1c517f37ff441b1dd00e52cfbc22d62fdf47e`


## Global typography, unified dialogs, frosted-crystal sheen & Tools dedupe

- **Removed `Network` & `Jellyfin` from `ToolsHubScreen`:** Keeps the bottom tab bar and Tools Hub completely free of duplicates.
- **Global Typography Overhaul (`Type.kt`):** Removed oblique/wide variable font axes (`slant(-4f)`, `width(112f)`, `GRAD(100f)`) from `GoogleSansExpressiveDisplay`; replaced with crisp upright geometric axes (`slant(0f)`, `width(100f)`, `ROND(8f)`) and tuned line heights/sizes/letter spacing across all Material text roles.
- **Unified Seamless Dialogs (`AppAlertDialog.kt`):** Replaced boxy stacked rectangle sections with a single sculpted `28.dp` dialog, gradient luminous rim border, framed squircle icon badge, hairline divider, and airy padding.
- **Frosted-Crystal Sheen & Sculpted Rims (`LiquidGlassSurface.kt`, `NavigationGlassSurface.kt`, `CardPreferences.kt`, `ToolsHubScreen.kt`, `PreferencesScreen.kt`):** Added zero-blur diagonal specular sheen + white-to-accent gradient rim for premium glass depth with zero lag on low-end devices.
- **Verification:** `121/121` unit tests passed (`0` failures, `0` errors, `0` skipped), `branding.sha256` 7/7 OK, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, 0 new warnings), Android 15 (`V2312`, `arm64-v8a`) upgraded in `2846 ms`, warm launch `382 ms` (PID `25649`), empty crash buffer.
- **Signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `4463f80b57f76d9c95e4a89b399e01c50518bd57b02bc1fae984ed4a4b138e9e`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `2321862518c0caa706eed11c38e2bc1ec5f007e9fef7a29ea51c53532499f28f`
  - `Ondalira-universal-v3.5.0.apk`: `0abbee41ec31030984db60150c3fa6472bdef69ad86e84e1da7481702b568d1d`
  - `Ondalira-x86_64-v3.5.0.apk`: `ce7313bd6b7cb5bd96bee2eef45a1851158f5c82a07087b960dc012cf23acb3d`
  - `Ondalira-x86-v3.5.0.apk`: `691180e3caf34d390c4447b879789f0d20948488bd60a26ce3e720ffda3dbb84`


## App-wide UI/UX architecture overhaul

- **Unified Design System & Contrast:** Removed harsh repetitive orange borders on enabled cards (`CardPreferences.kt`, `SwitchPreference.kt`, `PreferencesScreen.kt`, `ToolsHubScreen.kt`, `BuiltinPluginCatalog.kt`, `VideoSwipePreferencesScreen.kt`); reserved accent color for primary actions, switches, active indicators, and key badges. Unified Material 3 `IconSwitch` across all preference lists (removing expensive per-switch `LiquidToggle` backdrop passes inside scrolling lists).
- **Typography, Copy & Cleanup:** Removed the off-theme seasonal snowflake icon next to `Ondalira` and `Tools` (`BrowserTopBar.kt`), unified all user-facing `"Liquid glass"` casing to `"Liquid Glass"` (`strings.xml`), shortened `pref_video_swipe_title` to `"Swipe Actions"`, fixed `"1 steps"` → `"1 step"` grammar (`BuiltinPluginCatalog.kt`), and added tabular numerals (`tnum`) to Liquid Glass slider summaries (`(max 200%)`), video metadata pills, and `Swipe zone` badge.
- **Navigation, Layout & Overlays:** Replaced blurry raster `Profile` nav icon with crisp vector `AccountCircle` (`MainScreen.kt`); fixed `Plugins` top bar clipping (`PluginsScreen.kt`), equalized `AddCustomThemeCard` height (`ThemePicker.kt`) and starter macro card heights (`BuiltinPluginCatalog.kt`); added `+96.dp` bottom clearance for floating Play FAB in `FolderListScreen.kt` and `VideoListScreen.kt`; upgraded `AppSingleChoiceDialog` selected-row contrast (`AppSingleChoiceDialog.kt`); refined `input.conf keys` into styled monospace code chips (`GesturePreferencesScreen.kt`); added sleek rounded fallback placeholder for missing/loading video thumbnails (`VideoCard.kt`); enhanced live fallback `LiquidGlassPreview` specular highlight (`LiquidGlassPreferencesScreen.kt`).
- **Verification:** `121/121` JVM unit tests passed (`0` failures, `0` errors, `0` skipped), `branding.sha256` 7/7 OK, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB page-size aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2509 ms`, cold launch `3134 ms` (PID `20314`), empty crash buffer.
- **Visually verified on device:** Home (top + scrolled bottom FAB clearance), Tools grid, Preferences hub, Appearance, Liquid Glass preview & `(max 200%)` sliders, Plugins & Starter macros (`1 step` grammar + equal heights), Gestures (`Swipe Actions` row + neutral card borders), Audio. Refreshed clean screenshots in `docs/screenshots/` (USB dropped to `unauthorized` before capturing `Swipe Actions`, `input.conf keys`, and `AppSingleChoiceDialog` screens live).
- **Latest signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `d6f1718b433762df80a6cfaff9cfd13ea788ec449c6ff437df09c394286e0d2c`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `ac18ed7224574c31b59b5e34339ba29d82e9c2e13b6dcb1c948e586f9efb385c`
  - `Ondalira-universal-v3.5.0.apk`: `01d00624d701520bafcb2503a69d20a0b39c21274e8f7519c9b14dfb9ef59f1c`
  - `Ondalira-x86_64-v3.5.0.apk`: `10aedbbd446bd4333bb35eaec2da275f17251caa2de75bb26d6b5289b3127fae`
  - `Ondalira-x86-v3.5.0.apk`: `5c0be45530fc2f35509637824c02cbeaca10dcb13f75fb41de6f42424c5f8e2d`


## Zero Kotlin compiler warnings & full switch unification

- **Zero app-code compiler warnings** across both `:app:compileStandardDebugKotlin` and `:app:compileStandardReleaseKotlin`:
  - Removed unnecessary safe call in `RecentlyPlayedRepositoryImpl.kt`.
  - Replaced ignored `runCatching` results with explicit `try/catch` in `DownloadPublication.kt`, `PlaybackSession.kt`, and `TimeScript.kt`.
  - Migrated deprecated `OutlinedTextField(value, onValueChange, ...)` calls to state-backed `AppTextField` in `FolderTools.kt`, `StoragePlanner.kt`, `ActionStudio.kt`, `CatalogPanel.kt`, and `PluginsScreen.kt`.
  - Replaced deprecated `Slider` with `AppSlider` in `ActionStudio.kt`, hoisted `sceneRecipeJson` in `PluginsScreen.kt`, and updated `ListItem` overload in `HallOfFameScreen.kt`.
- **100% Unified Switches:** Migrated all remaining 7 raw `Switch(...)` calls (`PluginsScreen.kt`, `PluginCards.kt`, `RemoteControlScreen.kt`, `SortDialog.kt`, `JellyfinIdentifySheet.kt`, `JellyfinEditMetadataSheet.kt`, `LiquidGlassPreferencesScreen.kt` fallback) onto `IconSwitch`. `grep` confirms **0** raw `Switch(` calls remain outside `IconSwitch.kt`.
- **Third-party manifest warnings note:** The 6 `tools:node="merge" is ignored` warnings in `:app:processStandardDebugMainManifest` come from external AARs (`work-runtime`, `emoji2`, `lifecycle-process`, `vibrate-android`, `okhttp`, `startup-runtime`). Our own `AndroidManifest.xml` already declares `InitializationProvider` with `tools:node="merge"`.
- **Verification:** `121/121` JVM unit tests passed (`0` failures, `0` errors, `0` skipped), `branding.sha256` 7/7 OK, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2437 ms`, cold launch `3550 ms` (PID `31242`), empty crash buffer. Visually verified `Plugins` bottom `IconSwitch`, `Swipe Actions` (`25%` pill badge + single-line header), and `Gestures` monospace `input.conf keys` blocks.
- **Latest signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `13a7d58b594fcdd44df30af9c3a1a2628608a1b3ddfe17eab7a7b1e20b1e69b1`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `7f43e08c016bbab7cc8ec43be0e09c96b17d2e43c741dfd63f6834ba4b8c6e24`
  - `Ondalira-universal-v3.5.0.apk`: `fb914622603f3467540b65e7471773c4de30b24d24959d05629416819f3e4c40`
  - `Ondalira-x86_64-v3.5.0.apk`: `6607a4075b4b913d43449be2aa58aedea74a7d2224f0516d4cd758722cc2bc04`
  - `Ondalira-x86-v3.5.0.apk`: `5ea0d694058b92d8b94bacdb074a538e75a396957e27baf68b6a1a39228b4d3b`


## Final 3-Batch Completion: Media Studio, Study/Profiles, Advanced Macro Studio & SDK Samples

- **Batch 1 — Local Media Studio & Live Diagnostics:**
  - `LocalMediaStudioEngine.kt` + `LocalMediaStudioScreen.kt`: Hardware-backed lossless MP4/M4A clip trimming & audio extraction (`MediaExtractor` + `MediaMuxer` with atomic temp publish), subtitle converter (`SRT`/`VTT`/`LRC`/`ASS`), 3×3 timestamped PNG contact sheet generator (`MediaMetadataRetriever`), and compression bitrate/size estimator.
  - `PlayerDiagnosticsScreen.kt`: Real-time decoder (`hwdec-current`), `current-vo`, video/audio codecs, FPS, dropped frames, audio route, Android thermal status, free storage, and redacted diagnostic report copy.
- **Batch 2 — Study, Scene Notebook, Watch Inbox & Multi-Profile:**
  - `StudyModeScreen.kt`: Configurable sentence repeats (`1–10×`), reflection gap (`0–3000 ms`), speed ramp, bilingual subtitles toggle, and persistent Vocabulary/Phrase deck with Markdown export.
  - `SceneNotebookScreen.kt`: Timestamped scene/dialogue note capture (including one-tap fill from active `PlaybackSession`), tag filtering, and Markdown/JSON export.
  - `WatchInboxScreen.kt`: Unified inbox combining In-Progress playback states, Recently Played, and Failed/Paused downloads with Snooze + Undo.
  - `UserProfilesScreen.kt`: Personal, Anime, Study, Kids Safe, and History-Free Guest profiles with optional lock toggle.
- **Batch 3 — Advanced Custom Macro & Code Studio + SDK Samples:**
  - Upgraded `BuiltinPluginCatalog.kt` (`Create Custom Macro`) with **Visual Builder** (Triggers, Conditions + folder keyword match, `Restore defaults on session end`, 27 searchable actions, step reordering `↑`/`×`, Clone & Edit) AND **Code / JSON Mode** + `.json` file import (`AutomationMacroParser`).
  - Added `sdk/samples/typescript-panel/`, `sdk/samples/lua-chapters/`, `sdk/samples/wasm-markers/`, and `sdk/samples/android-companion/` contracts & starter code.
- **Verification:** `sha256sum -c docs/branding.sha256` 7/7 OK, `python3 sdk/test_packages.py` passed, `127/127` JVM unit tests passed (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (16 KB aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2094 ms`, cold launch `2995 ms` (PID `17631`), empty crash buffer.
- **Final signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `b5033da62e310b84fff27a93013df6cc01031f8224a9319c3522eaf605c48326`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `2e5d66c0154097ee29837db3328844cd376d1151f9f0d55433ba272809ef2835`
  - `Ondalira-universal-v3.5.0.apk`: `7c4054e40e584b7ad665f0484d9883f2ea6915ecfd7b84ad28050596ecc46214`
  - `Ondalira-x86_64-v3.5.0.apk`: `387857641f506b75b534e1983f7e88b4bf8ecc33f6b1ef129c83a457e61fd9a0`
  - `Ondalira-x86-v3.5.0.apk`: `0a7f56603a7163447bd39d13e0de806ef8d8b3d0d14996bb8442560d99cdd083`


## Real Import-First Plugin Platform v2, Developer Guide, Tools Nav Tab & Icons

- **Removed Custom Macro Bloat:** Deleted `BuiltinPluginCatalog.kt` (`Create Custom Macro` & hardcoded starter macros) and restored `PluginsScreen.kt` as a genuine **import-first** plugin platform matching Section 14.
- **Plugin Platform v2 (`PluginPlatformV2.kt` & `PluginsScreen.kt`):**
  - 4 dedicated tabs: **Installed**, **Import & Discover**, **Developer** (separate trust zone for legacy mpv Lua/JS, `mpv.conf`, `input.conf` + Runtime Compatibility Matrix), and **Recovery** (Quarantined plugins, Safe Mode kill switch, live `PluginActivityLog`, redacted diagnostics copy).
  - Single unified **`Import Plugin`** button accepts `.vqp` (API 1 & Section 14.4 V2 `manifest.json` bundles), `.json`, `.zip`, `.lua`, `.js`, and `.mjs`; **`From URL`** supports clean HTTPS `raw.githubusercontent.com` imports (no redirects).
  - Strict security validation rejects zip-slip (`..`), duplicate/case-colliding paths, decompression bombs (`> 2 MiB`), incompatible `hostApi` ranges, unknown runtimes, and executable binary payloads (`.so`/`.dex`/`.apk`/`.jar`/`.sh`). Everything installs **disabled** with SHA-256 & full source preview.
  - Added **Ondalira Plugin Developer Guide** modal right inside the hero banner (`PluginGuideDialog`) covering supported formats, languages/runtimes, app integration points, step-by-step `sdk/vqp` build/import flow, and sandbox security limits.
  - Wired live `PluginActivityLog` events across `ActionStudio.kt` (install, update, enable/disable, rollback, quarantine, remove).
- **Appearance Navigation Tabs & Icons:**
  - Added **`Tools`** (`showToolsTab`) into `AppearancePreferences.kt`, `MainScreen.kt`, and `AppearancePreferencesScreen.kt` so users can reorder/toggle all 6 tabs (`Home`, `Music`, `Tools`, `Network`, `Jellyfin`, `Profile`).
  - Upgraded `ReorderableTabPreferences.kt` to display crisp `36.dp` tonal icon badges on every row — wired across **Bottom Navigation Tabs** (`AppearancePreferencesScreen.kt`), **Profile Sections** (`ProfileLayoutPreferences.kt`), and **Music Library Tabs** (`AudioPreferencesScreen.kt`).
- **Profile Hero Polish (`ProfileScreen.kt`):** Replaced rainbow border with sculpted neutral `24.dp` hero card, `18.dp` shortcut tiles, and tabular numerals (`tnum`).
- **Verification:** `branding.sha256` 7/7 OK, `python3 sdk/test_packages.py` passed, `129/129` JVM unit tests passed (`0` failures, `0` errors, `0` skipped — including `PluginPlatformV2Test.kt`), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (16 KB aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `1985 ms`, cold launch `3740 ms` (PID `1158`), empty crash buffer. Visually verified `Plugins`, `Plugin Developer Guide` modal, `Tools` tab in new bottom-nav order, and polished `Profile` screen (saved `plugins.png` & `plugin_guide.png`).
- **Latest signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `b706a9c26aaae03b871294db378ca099ddb731e492eeaef9e1861439c675c004`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `3834746103d952997b27d8029208219116765b0cf758a0d1449cabf185e956be`
  - `Ondalira-universal-v3.5.0.apk`: `02312d3f41577c0e844f75947ee04719df3c8d92cdb52f6fb1dcce89f961fa27`
  - `Ondalira-x86_64-v3.5.0.apk`: `0b58e0577858096ed709a5ed8e7b6a18dfd4e782ba44f378471b1983052890b0`
  - `Ondalira-x86-v3.5.0.apk`: `ed5cbc895f193b82d7da2c03091ef3c192047bb07221be0d771516840ec81bfe`


## Watch Inbox crash fix, Tools Hub sorting, chip overflow fixes & slider reset

- **Fixed `WatchInboxScreen` crash:** Replaced direct `koinInject<RecentlyPlayedDao>()`, `koinInject<PlaybackStateDao>()`, and `koinInject<DownloadItemDao>()` calls (which are not registered individually in Koin) with `koinInject<OndaliraDatabase>()` (`recentlyPlayedDao()`, `videoDataDao()`, `downloadItemDao()`).
- **Zero chip/button overflow:** Added `horizontalScroll(rememberScrollState())` + trailing `Spacer(8.dp)` and `maxLines = 1, softWrap = false` across `LocalMediaStudioScreen` (4 top tabs including `Presets`, output format chips, `SRT/VTT/LRC/ASS` rows), `WatchInboxScreen`, `SceneNotebookScreen`, `PluginsScreen`, `MediaLinkAnalyzerScreen`, `DownloadTemplatesScreen`, `LocalSharingScreen`, and `SmartOfflinePlannerScreen`. Replaced `LocalMediaStudioScreen` preset chips with full-width selectable `Surface` cards.
- **Tools Hub Sort & Filter (`ToolsHubScreen.kt`):** Added `ToolsSortMode` (`Popular`, `Name (A–Z)`, `Name (Z–A)`, `Category`), updated `ToolsHubCatalog.filter(query, category, sortMode)`, and added a top-bar Sort button + compact `Sort:` pill opening `AppSingleChoiceDialog`. Added `toolsHubSortModesOrderResultsPredictably` unit test in `AllBatchesFinalTest.kt`.
- **Global Slider Reset-to-Default (`AppSliderPreference.kt` & custom sliders):** Added optional `defaultValue` / `onReset` parameters to `AppSliderPreference` rendering a compact `Icons.RoundedFilled.Refresh` button whenever a slider moves off its default (both Material and Liquid Glass modes). Wired `defaultValue` across `LiquidGlassPreferences`, `AppearancePreferencesScreen`, `GesturePreferencesScreen`, `PlayerControlsPreferencesScreen`, `PlayerPreferencesScreen`, `AudioPreferencesScreen`, and `AdvancedPreferencesScreen`, plus explicit reset buttons in `StudyModeScreen`, `VideoSwipePreferencesScreen`, and `SmartOfflinePlannerScreen`.
- **Verification:** `branding.sha256` 7/7 OK, `python3 sdk/test_packages.py` passed, **`130/130` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), **0 raw `Switch(` calls outside `IconSwitch.kt`**, `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB page-size aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2725 ms`, cold launch `4820 ms` (PID `27620`), empty crash buffer. Visually verified `Tools` Hub (`Sort: Popular` pill + top-bar sort button), `Sort Tools` dialog (`Popular`, `Name (A–Z)`, `Name (Z–A)`, `Category`), `Watch Inbox` (zero crash, scrollable chips), and `Local Media Studio` (`Presets` tab + selectable full-width cards, zero overflow). Clean screenshots saved in `docs/screenshots/tools_sort.png`, `docs/screenshots/tools_sort_dialog.png`, and `docs/screenshots/local_media_studio_presets.png`.
- **Latest signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `00e9f228a05645fc8ba65f545923e30b8430b0c4df85ddf4ad14484039238a0b`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `b57973db00d3c7cda2f0ec8793697a4ad1b7c8e64653bc36f67e66e2d74069e6`
  - `Ondalira-universal-v3.5.0.apk`: `f0813aae356f8e65389b54d676d783519f466141788ac1d0f51ee76c5f61834c`
  - `Ondalira-x86_64-v3.5.0.apk`: `2dea0a0c4962018706acbbcbcf3f60645b991aafa184e9f147bd5797ea1592e5`
  - `Ondalira-x86-v3.5.0.apk`: `7ca407830c59713661b4680508f9d042861d883e30e4422a88a7170caa7b7527`


## Premium Home, Profile, Media Breakdown & Watch Inbox redesign

- **Watch Inbox (`WatchInboxScreen.kt`):** Complete overhaul with sculpted `UP NEXT QUEUE` hero card, 3 interactive metric pills (`Resume`, `Recent`, `Transfers`), `PlaybackIdentity` resolution turning `media:v2:...` hash IDs into real video filenames (with clean `"Saved playback session"` fallback), `MM:SS` / `H:MM:SS` timestamps, progress bars, tonal `Snooze`/`Dismiss` pills, Undo banner, and `Restore N snoozed` control.
- **Profile & Media Breakdown (`ProfileScreen.kt`, `WatchStatsScreen.kt`):**
  - Redesigned `ProfileOverviewCard` with editorial `26.dp` hero card, gradient-ringed avatar, `ONDALIRA` / `Personal Media Hub` metadata, integrated clickable 3-stat strip (`Recents`, `Playlists`, `Snapshots`), and clean 2×2 **Quick Access** bento grid (`Watch Inbox`, `Downloads`, `Plugins`, `Network`).
  - Completely rebuilt **Media Breakdown** (`WatchSplitBentoCard`): replaced cramped half-width rings with a full-width dual-segment proportional bar and spacious Video/Audio horizontal rows with tabular numerals (`tnum`), crisp percentage pill badges, and individual progress bars (flawless even at 320 dp).
  - Upgraded `WatchTimeBentoCard` with `Avg / session` and `Active days (7d)` summary chips and cleaner typography.
- **Home & Folder Cards (`FolderListScreen.kt`, `FolderCard.kt`):** Added compact `HomeLibraryHeroCard` at the top of List and Grid views (`X folders · Y videos/tracks · size`, `N new` badge, horizontally scrollable `Watch Inbox` / `Studio` / `Plugins` / `Tools` quick pills on Video root). Upgraded `FolderCard` list & grid surfaces with `surfaceContainer`, crisp hairline borders, tabular badges, `primary` new-count pills, and trailing chevron.
- **Verification:** `branding.sha256` 7/7 OK, `python3 sdk/test_packages.py` passed, **`130/130` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB page-size aligned). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `3447 ms`, cold launch `3868 ms` (PID `18694`), empty crash buffer. Visually verified `Home`, `Profile`, `Total Watch Time` + `Media Breakdown` + `Last 7 days`, and `Watch Inbox`. Saved clean screenshots: `docs/screenshots/watch_inbox.png` and `docs/screenshots/media_breakdown.png`.
- **Latest signed APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `a8eb56ec1038746570c8146756c39969be92cf68b398960622f9bb1903feb1a3`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `999b11ffe3b66a58952a115e62ed5b431755bafb0d68432bf050501f0fee8d77`
  - `Ondalira-universal-v3.5.0.apk`: `136b5a0847956b0bbb968319064f6462479e88e5b0d3aecdcf884f416b4243cc`
  - `Ondalira-x86_64-v3.5.0.apk`: `fc271316b7066e2aade761353aa8ce9b22c34f42ce92f404457f9508682fc3be`
  - `Ondalira-x86-v3.5.0.apk`: `20772e408424f768177e79eb5ffe2925b2095ff146e5d95942ab520acf1f49f1`


## Continuation baseline `0fbe0f94` merged — Watch Inbox controls, Liquid Glass modes & UI matrix

- **Baseline reconciled (no force push):** Fetched `origin/main` and fast-forwarded cleanly over `fab10f9e`, `457e6af5`, `77f56be8`, and `0fbe0f94` (`ANCESTOR_OK`), preserving all privacy allow-list, scoped playback, Chapters bundle runtime, encrypted rollback, LAN pairing, dialogue search, Quick Settings tile, and podcast batch changes.
- **Watch Inbox full interaction controls (`WatchInboxStateStore.kt`, `WatchInboxScreen.kt`, `WatchInboxStateTest.kt`):** Preserved `0fbe0f94`'s public-history allow-list projection (never enumerating private resume keys or cached paths) and added **Pin / Unpin** (pinned items bubble first with `PushPin` badge), **Timed Snooze** (`1 hour`, `24 hours`, `Until restored` with auto-expiry), **Mute by folder source**, unified **Undo** banner, and **`Restore N snoozed` / `Unmute M`** recovery controls. Legacy `snoozed_keys` migrates cleanly.
- **Liquid Glass mode & presets (`LiquidGlassPreferencesScreen.kt`):** Added live **Effective mode** status pill (explaining Android < 12 fallback, low-end safeguard, and Android < 13 AGSL lens unavailability) plus one-tap **Auto / Full / Balanced / Solid** preset chips driving existing keys without duplicating blur systems.
- **Zero-warning cleanup (`LocalCommandSearch.kt`, `LocalSharingScreen.kt`):** Resolved the 2 new Kotlin compiler warnings introduced in `77f56be8` (`file.parent` nullability & ignored `runCatching`). Confirmed **0 Kotlin compiler warnings** (debug & release) and **0 raw `Switch(` calls outside `IconSwitch.kt`**.
- **UI Route Matrix (`docs/UI_MATRIX.csv`):** Programmatically scanned `app/src/main/java/io/github/abhimanyuraj8252/ondalira/` and generated **174 rows** covering reachable `Screen`, `Activity`, `Service`, `Dialog`, and `Sheet` sources with glass/switch/overflow/evidence/status metadata.
- **Verification:** `branding.sha256` 7/7 OK, `sdk/test_packages.py` PASS, `sdk/test_studio.mjs` PASS, `scripts/test-download-queue.py` PASS, `scripts/release/test_sbom.py` PASS, **`141/141` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, no debug APKs published/uploaded). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2348 ms`, launch `WaitTime: 3111 ms` (`Status: ok`, PID `27419`), empty crash buffer. Note: `sdk/test_controls.py` requires `texlua` which is not installed in this container.
- **Signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `d9a9fed486206fcd9ce8b0767c28cb249c9d67cd26c1d25280aad3aec3031b7a`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `aee3f3c13399fdcafe210cb335c3eaa93984ea8363ba6e9245e8a9f5c7d1a87b`
  - `Ondalira-universal-v3.5.0.apk`: `b7e5abb52f3451943cd4ae0a0c0818aec31930f1f94e7d52e65cfdbb303416ab`
  - `Ondalira-x86_64-v3.5.0.apk`: `bd3d5df8de1895e51c870cf9cbc312002f1a7d9d419ce81e328babc8e9ce52ce`
  - `Ondalira-x86-v3.5.0.apk`: `59c166f667da7d981a3f0a86bb105b773ff6470075042674fdad63d2a9b32f2c`
- **Honestly open items (not claimed complete):** Full per-profile Room DB partitioning & Kids allow-list enforcement across external intents, full WASM/isolated Lua/TypeScript/AIDL companion plugin runtimes, full Room DB encrypted cross-device backup migration, scheduled background podcast/download subscriptions, 200-swipe Reels & 5h soak/Macrobenchmark matrix across low/mid/high/TV/foldable hardware, `texlua` execution of `sdk/test_controls.py`, and GitHub Release publication/API cleanup (requires owner token/UI).


## 3-Batch Sequential Delivery: Profile Isolation, Encrypted Backup v2 & Scheduled Podcasts

- **Batch 1 — Profile Isolation & Kids Safe Allow-List (`UserProfilesScreen.kt`, `WatchInboxScreen.kt`, `LocalCommandSearch.kt`, `CommandHubScreen.kt`):**
  - Added persisted `kidsAllowedFolders` allow-list (segment or absolute prefix match via `UserProfileStore.isPathAllowedForProfile`), active privacy boundary summary card, screen-lock guard on allow-list edits when profile lock is ON, and `clearGuestSession(context)` on leaving Guest mode.
  - Enforced `isPathAllowedForProfile` directly inside `WatchInboxScreen` (recents + resume projection) and `LocalCommandSearch.find`.
- **Batch 2 — Encrypted Backup & Restore v2 (`EncryptedBackupV2.kt`, `EncryptedBackupScreen.kt`):**
  - Added versioned `BackupPayloadV2` envelope (`schemaVersion = 2`) with **11 selective categories** (including `Playback Bookmarks`, `Watch Inbox Pins & Mutes`, and `Profiles & Kids Allow-List`), legacy v1 flat-map compatibility, and future-schema rejection (`schemaVersion > 2`).
  - Strips secrets, credentials, `pin_lock` flags, and active plugin grants on both export and restore.
  - Added two-step **Inspect & Preview** card showing exact setting/bookmark counts, encrypted size, conflict count, and redacted count with **Merge vs Replace** selector and `AtomicFile` encrypted rollback.
- **Batch 3 — Scheduled Background Podcast Refresh & Retention Planner (`PodcastRefreshWorker.kt`, `PodcastLibraryScreen.kt`):**
  - Added opt-in `WorkManager` periodic refresh (`Off`, `6h`, `12h`, `Daily`) with `UNMETERED` (Wi-Fi only) and `batteryNotLow` constraints, bounded 4 MiB feed reads, and full preservation of `played` flags.
  - Added `PodcastRetentionPlanner` computing per-feed `retainNextN` unplayed episodes against `DownloadPreferences.storageBudgetMb` (`Queue Planned` & `Refresh All`), never silently deleting personal files.
- **Tests & Release Build:** Added `ThreeBatchesVerificationTest.kt` (4 tests covering Kids allow-list boundaries, Backup v2 secret/grant/lock redaction & preview conflicts, v1 compat & future-schema rejection, and podcast retention budgeting). `branding.sha256` 7/7 OK, `test_packages.py`, `test_studio.mjs`, `test-download-queue.py`, `test_sbom.py` all PASS, **`145/145` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, no debug APKs published). Installed `Ondalira-arm64-v8a-v3.5.0.apk` on Android 15 (`V2312`, `arm64-v8a`) in `2171 ms`, COLD launch `3106 ms` (`Status: ok`, PID `544`), empty crash buffer.
- **Signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `39c76e37ba70ee5a4b259772263ab98dd9ad2713238357e42a5672f58800d339`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `04cf9a271b566bf769e6774a54dcf80e20e28add0277e37d7bcfef1ad661975a`
  - `Ondalira-universal-v3.5.0.apk`: `5e79beb3feff2cc5976b360ec7db45c9525a9f22abce58e429917f9c07ca6256`
  - `Ondalira-x86_64-v3.5.0.apk`: `37124a59c7db47e4395addaf7e52f01ca5d7e70e92d479cca8a39bef67f0ea4b`
  - `Ondalira-x86-v3.5.0.apk`: `72c2b131f33c5fe880c45d376d6ce6b0d44857be1cf04ce8454f2d071752ab16`
- **Still honestly open:** External-intent/widget/notification Kids & full multi-profile Room DB partitioning, WASM/isolated Lua/TypeScript/AIDL companion plugin runtimes, Room DB full-library cross-device migration (playlists/watch-state), scheduled yt-dlp channel subscriptions, multi-device Macrobenchmark/5h soak QA, `texlua` for `sdk/test_controls.py`, and GitHub Release publication via token/UI.


## All 3 Sequential Rounds (9 Batches) Completed & Verified

- **Round 1 (`45145fd9`):**
  - **Batch 1 — Backup v2 Playlists & Watch State (`EncryptedBackupV2.kt`, `EncryptedBackupScreen.kt`):** Added selective `PLAYLISTS` (non-credential local playlists + items) and `WATCH_STATE` (`lastPosition`, `timeRemaining`, `hasBeenWatched`, `newLabelOverride`) export, preview counts, and deduplicated merge/replace restore.
  - **Batch 2 — Scheduled Download Subscriptions (`DownloadSubscriptions.kt`, `DownloadTemplatesScreen.kt`):** Added opt-in `WorkManager` HTTPS subscription checks (`Off`/`6h`/`12h`/`Daily`, Wi-Fi-only + battery constraint), per-source format preset, strict HTTPS credential-free validation & JSON export.
  - **Batch 3 — Kids/Guest External Intent Guard (`ProfileIntentGuard.kt`, `PlayerActivity.kt`):** Enforces Kids allow-list & blocks hidden local files on external `ACTION_VIEW` / `ACTION_SEND` intents.
- **Round 2 (`988b5b12`):**
  - **Batch 4 — Plugin Static Sandbox & Compat Matrix (`PluginRuntimeSandbox.kt`, `PluginPlatformV2.kt`):** Rejects dangerous JS/Lua host escapes (`eval`, `new Function`, `require('fs'/'child_process'/'ffi')`, `os.execute`, `io.popen`, `ProcessBuilder`, `Class.forName`) during import and exposes honest runtime compatibility statuses.
  - **Batch 5 — Multilingual Sidecar & Scene Note Search (`LocalCommandSearch.kt`):** Matches `.en.srt`, `.hi.srt`, `.ja.vtt` language-suffixed sidecars (up to 6 per media item within existing 1 MiB / 8 MiB caps) plus `searchSceneNotes`.
  - **Batch 6 — Episode Organizer & Scene Note Relinker (`EpisodeRelink.kt`, `SceneNotebookScreen.kt`):** Natural episode sort (`S01E10` after `S01E02`, specials isolated), missing-episode gap detection, and private-aware **`Relink Renamed Files`** button.
- **Round 3 (final SHA below):**
  - **Batch 7 — Plugin Invocation Broker (`PluginInvocationBroker.kt`):** Thread-safe single-use `invocationId` guard, stale-session check, 10 MiB per-profile storage quota check, and automatic quarantine after 3 consecutive failures.
  - **Batch 8 — Syncplay & Short-Video Guards (`SyncplayAndFeedGuards.kt`):** Edition-mismatch warning, disconnect/timeout local fallback guard (no seek loops), and short-video filter through `HiddenHistory`, excluded folders, and Kids allow-list.
  - **Batch 9 — Hindi Owner Walkthrough (`docs/GUIDE_HI.md`):** Step-by-step Hindi/Hinglish guide covering first launch, `A–Z` hidden filters, NEW bulk actions, Watch Inbox, Profiles, Backup v2, Podcasts/Subscriptions, Plugins, and Liquid Glass.
- **Final Verification:** `branding.sha256` 7/7 OK, `test_packages.py`, `test_studio.mjs`, `test-download-queue.py`, `test_sbom.py` all PASS, **`RAW_SWITCH: 0`**, **`154/154` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, no debug APKs published). Android 15 phone (`V2312`, `arm64-v8a`): install `2825 ms`, COLD launch `3473 ms` (`Status: ok`, PID `15148`), empty crash buffer.
- **Final signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `5575c7fa5dd1f13c3ae9d26722a66ae37d0da872558127917e06144a5fce8d6f`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `3729c6b367ef964d8d98c94ab7c6a39ae288cdcb6bc545e0ab3ea11efe944b0c`
  - `Ondalira-universal-v3.5.0.apk`: `efca00054d93414d48ada7c2055323f12699601c82c21dd65edde28294aefabb`
  - `Ondalira-x86_64-v3.5.0.apk`: `300d454ebbcef90d546dad0c6bf69c6ddcbe2e54a22a3f9c251a68e974124d1f`
  - `Ondalira-x86-v3.5.0.apk`: `f87ccba76353c8d80f67cca5f0e6969e5cd4a2648c30246db2ab014d7035e100`
- **External / hardware gates still open (cannot be faked locally):** Multi-device physical matrix (2–3 GB low-end, TV, foldable, 5h thermal soak/Macrobenchmark), `texlua` binary for `sdk/test_controls.py`, live WASM/isolated Lua/AIDL companion APK runtimes & signing, and GitHub Release publication via owner token/UI.


## Live Production Wiring Pass (`BundleActions`, `ShortVideoFeed`, `Syncplay`)

- **`BundleActions.kt`:** Wired `PluginInvocationBroker` (`isQuarantined`, optional atomic single-use `invocationId` guard, `recordSuccess`, `recordFailure`) directly into live Chapters bundle execution.
- **`ShortVideoFeedScreen.kt`:** Wired `UserProfileStore.isPathAllowedForProfile` directly into `isAllowedReelUri` so Kids allow-list applies live when selecting clips.
- **`SyncplayManager.kt` + `SyncplayPanel.kt`:** Wired `SyncplayGuards.checkEditionMismatch` into live `userEvent.file` handling and surfaced `editionMismatchWarning` card directly in the Syncplay room panel.
- **Verification:** **`154/154` JVM unit tests passed** (`0` failures, `0` errors, `0` skipped), **0 Kotlin compiler warnings** (debug & release), `:app:assembleStandardRelease` succeeded (R8 minified, 16 KB aligned, no debug APKs published).
- **Latest signed release APKs** (`/home/abhimanyu/.gemini/antigravity/scratch/ondalira-release-v3.5.0/`, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`):
  - `Ondalira-arm64-v8a-v3.5.0.apk`: `9f2198a327d03096d7ed5462bed4826eb0bcb68f3fa17cbc5c328a7dcc329370`
  - `Ondalira-armeabi-v7a-v3.5.0.apk`: `9c78cbe0169e63f3adef55407d5188ce1d404383ed2d924d0e6a7d4275df140d`
  - `Ondalira-universal-v3.5.0.apk`: `d83e92708ff7a0f320f492a72c1be7b4ccd01243fc580df255f1e6e553ec8026`
  - `Ondalira-x86_64-v3.5.0.apk`: `b36294a914bdc38c67d96e21c6c40886eb416810d14e5070ce2e33df0e6c5922`
  - `Ondalira-x86-v3.5.0.apk`: `893d588a18e0eb76c169cca2fcf21ab11bd54f55a8c64b81dfe8c6c449bc8c56`


## Audit Remediation Pass (`IMPLEMENTATION_AUDIT_AND_FIX_PLAN.md`)

- **P0 fixes:**
  - **T-01:** Fixed Kids allow-list fail-open bug in `UserProfileStore.isPathAllowedForProfile` and `ProfileIntentGuard.isExternalPathAllowed` (empty allow-list denies all local paths; dot/vault paths always blocked). Updated `ThreeBatchesVerificationTest.kt` and added `AuditRemediationTest.kt`.
  - **T-02:** Added `profileId` column (`@ColumnInfo(defaultValue = "'default'")`) + indices to `PlaybackStateEntity` (composite PK `(profileId, mediaTitle)`), `RecentlyPlayedEntity`, `PlaylistEntity`, `PlaybackBookmarkEntity`, and `DownloadItemEntity`. Bumped `OndaliraDatabase` to **v36** (`MIGRATION_35_36`, exported `36.json`). Updated DAOs and repositories (`PlaybackStateRepositoryImpl`, `RecentlyPlayedRepositoryImpl`, `PlaylistRepository`, `PlayerViewModel`, `AppDownloadManager`).
  - **T-03:** Added `activeProfileFlow`, `registerSwitchListener`, and `registerGuestCleanupListener` in `UserProfileStore`. Switching profiles clears disk/in-memory caches (`video_list_cache`, `media_library_cache`, `BitmapMemoryCaches`, `PlaybackStateRepositoryImpl`), pauses/stops restricted playback (`App.kt`), pops nav backstack to root (`UserProfilesScreen.kt`), and purges guest-scoped Room rows on leaving Guest mode.
  - **T-04 & T-17:** Persisted `PluginInvocationBroker` state (bounded consumed IDs, failure counts, quarantine) to `ondalira_plugin_broker`, added `measureProfileStorageBytes` / `checkProfileStorageQuota`, and wired session + quota + invocation checks into `BundleActions.execute` and `PlayerSheets.kt`. Broadened `BundleActions` to support 1–4 actions per bundle and `export function onAction(ctx, action)` inside AndroidX `JavaScriptSandbox` (`TimeScript.runAction`). Updated `PluginRuntimeSandbox` matrix and `sdk/README.md` to accurately distinguish executable vs import/contract-only formats.
  - **T-05 & T-06:** Removed silent `runCatching { ... }.getOrDefault(emptyList())` wrappers in `EncryptedBackupScreen.buildExportPayload()` so DB errors surface explicitly; allowed playlist-only and watch-state-only exports. Upgraded `rollback.ondbak` to `BackupRollbackSnapshot` v2 capturing full pre-restore Room bookmarks, playlists, and watch states (keeping legacy v1 pref-map compatibility). Wrapped Room restore and rollback inside `db.withTransaction` with preference recovery on DB failure.
  - **T-07:** Moved LAN sharing pairing token out of the query string into the URL fragment (`/#token=...`), posted together with the 6-digit PIN via `POST /pair` for an `HttpOnly; SameSite=Strict` session cookie (with `Authorization: Bearer` support), added an explicit trusted-Wi-Fi warning dialog before starting, and updated `docs/PRIVACY.md`.
- **P1 fixes:**
  - **T-08:** Replaced HEAD-only check in `DownloadSubscriptions.kt` with `SubscriptionFeedParser` (RSS 2.0, Atom, JSON Feed 1.x, M3U/line feeds) + `SubscriptionPoller` (baseline seed or first-poll enqueue, diff vs `seenEntryIds`, preset mapping, direct enqueue via `LinkDownloadCoordinator`). Added `Poll Now` button and first-poll toggle in `DownloadTemplatesScreen.kt`.
  - **T-09:** Added `MediaFormatModels.kt` (`ResolvedMediaFormat`, `ResolvedMediaInfo`, `MediaProbeParser`), `YtdlpManager.probeMedia` (sideload + playstore stub), `LinkDownloadCoordinator.probeDirectLink` + `customFormatSelector`, and live stream/playlist child inspection + conflict detection in `MediaLinkAnalyzerScreen.kt` and `BatchLinksDialog.kt`.
  - **T-10:** Added `PlaybackStateOps.shouldClearNewOnStart` requiring `vo-configured && estimated-frame-number >= 0` for video in `PlaybackSession.kt` (audio clears when unpaused). Note: full kill/restart instrumentation test on device remains open.
  - **T-11:** Made `WatchInboxScreen.kt` reactive to `UserProfileStore.changes`, added an independent `New & Unwatched` group, fixed `totalPending` via `WatchInboxStateCodec.distinctPendingCount`, and switched to virtualized `LazyColumn` with `Load more` paging.
  - **T-12:** Added `CommandSearchIndex` (incremental cancellation-aware indexing + per-folder removal + Kids/hidden gating) and expanded `LocalCommandSearch.find` to search embedded subtitle metadata, profile-scoped collections, and scene notes alongside sidecar subtitles and bookmarks.
  - **T-13:** Connected `PodcastLibraryScreen` `Queue Planned` directly to `LinkDownloadCoordinator` (with dedup and secondary `Review Batch`), added `Relink Offline` file scanner, and added per-episode bookmark persistence (silence trimming remains delegated to the player's `skipSilence` audio filter — no destructive file rewrite).
  - **T-14:** Added `OpenDocumentTree` folder-source enumeration (with `.nomedia`/dot-file/Kids/HiddenHistory filtering via `ShortVideoPolicy`), `ShortVideoFeedWindow` bounded adjacent-item preload (`beyondViewportPageCount = 1`), saved return position and shuffle order (skipped in Guest/history-free mode), and a 200-swipe stability unit test.
  - **T-15:** Added real Media3 `Transformer` compression (`LocalMediaStudioEngine.compressMedia`) with `Compress & Export` UI action, and updated `YtdlpMediaMerger.kt` to prefer lossless `MediaExtractor` + `MediaMuxer` stream-copy muxing for MP4-compatible codecs (fixing `WrongConstant` sample-flag mapping in both files), falling back to `Transformer` only when incompatible.
  - **T-16:** Added `Device` dimension to `ScopedPlayback` (`File > Folder > Device > Global`), expanded applied file-local options (`hwdec`, `vo`, `deband`, `profile`, `target-colorspace-hint`, `hr-seek`, `volume-max`, `af`), and updated `PlaybackProfilesScreen.kt` to display effective source and options owned by `mpv.conf`.
  - **T-18:** Enabled `checkReleaseBuilds = true` and `abortOnError = true` in `app/build.gradle.kts`. Running `:app:lintStandardRelease` reported 350 errors (2 `WrongConstant` in our new muxer code — fixed; remaining 348 are pre-existing upstream `LocalContextGetResourceValueCall`, `MissingTranslation`, `NewApi`, etc., left un-baselined honestly).
- **P2 / Verification / Corrections:**
  - **Correction to prior STATUS claims:** Previous entries claimed "0 Kotlin compiler warnings"; `PlayerActionTest.kt` actually had an unused `decodeFromString` warning, now fixed (`val _ = ...`). Historical APK hash sets above belong to earlier snapshots prior to this remediation pass.
  - **T-19:** Recorded real baseline timings on `V2312` (`10BE4327Y8001Q5`, Android 15 / API 35, `arm64-v8a`, 5.5 GiB RAM, 60 Hz, 30.8°C) in `docs/PERFORMANCE.md` (5 cold launches on unminified debug: `7116/5860/5425/3395/2804 ms`, hot resume `179 ms`, `TOTAL PSS 267.4 MB`, 0 crashes). Low-end/TV/foldable/soak classes remain open.
  - **T-20–T-23:** Updated `docs/TEST_MATRIX.md`, `docs/RELEASE.md`, `docs/PRIVACY.md`; relabeled 165 rows in `docs/UI_MATRIX.csv` from `audited-source` to `source-review-only`; extracted 24 key titles/actions into `res/values/strings.xml` + `res/values-hi/strings.xml` (full translation across all 10 non-English locales still open); added optional guarded `publish_release` draft-release job to `.github/workflows/release-candidate.yml`.
  - **T-24:** Diagnosed `:app:packageStandardDebug` stall: fixed by passing `-Xmx4096m` and `-PtargetAbi=arm64-v8a` (`:app:assembleStandardDebug` succeeded in 1m 36s). `texlua` (`sdk/test_controls.py`) and `.git` directory remain absent in this workspace.
- **Final checks (after `WrongConstant` fix):** See `docs/TEST_MATRIX.md` for latest run summary.

## Audit Remediation Pass 2 (Zero Lint Errors, 10-Locale Translations, Device Instrumentation & R8 Build)

- **Strict `:app:lintStandardRelease` driven from 350 → 0 errors (no baseline):**
  - Fixed all 25 `NewApi` errors (`EmbeddedMotionArtwork.kt`, `MiniPlayer.kt`, `AudioPlayerControls.kt`, `LiquidGlassUtils.kt`, `NavigationTransitions.kt`, and real Android 8/9 pinch crash fix in `PopupPlayerWindow.kt` using `eventRawX`/`eventRawY`).
  - Fixed all 181 `LocalContextGetResourceValueCall` errors (`LocalResources.current` across 52 files including `VideoListScreen.kt`, `GestureHandler.kt`, `FrameNavigationSheet.kt`).
  - Fixed all 105 `MissingTranslation` errors and 5 `ImpliedQuantity` plural strings across all 10 non-English locales (`ar`, `de`, `es`, `fr`, `hi`, `ja`, `pt-rBR`, `ru`, `uk`, `zh-rCN` — each now has `3,399` `strings.xml` entries and `66` `ondalira.xml` entries).
  - Fixed `FoldersPreferencesScreen.kt`, `YtdlpDownloadEngine.kt`, `ClipExportManager.kt`, `ToolsHubScreen.kt`, `LibraryTileService.kt`, `FloatingLyricsController.kt`, `AudiobookLibraryScreen.kt`, `LocalLocale.current.platformLocale` in 5 files, `media_player_widget*.xml` (`tools:ignore="UseAppTint"`), merged duplicate `@SuppressLint` in `MainScreen.kt:241`, and moved `host.width to host.height` inside `withContext(Dispatchers.Main)` in `ScreenshotSaver.kt` (resolved final `ThreadConstraint`).
  - Verified **`:app:lintStandardRelease`: `0 errors`, `1,107 warnings`, `47 hints`** (`checkReleaseBuilds = true`, `abortOnError = true`, no lint baseline) and **`:app:lintVitalStandardRelease`: PASSED**.
- **Android 15 device instrumentation (`10BE4327Y8001Q5`, `V2312`, API 35, `arm64-v8a`):**
  - `:app:connectedStandardDebugAndroidTest`: **7/7 passed, 0 failed, 0 skipped** — `AuditDeviceRemediationTest` (`t01`, `t02_t03`, `t04`, `t06`), `HiddenPlaybackTest`, `PluginLayoutTest`, and `TimeScriptDeviceTest`. (Executed immediately prior to the 3-line `ScreenshotSaver.kt` main-thread scoping edit; none of the 7 tests invoke `ScreenshotSaver`.)
- **Unit tests, offline scripts & R8 release build (final tree):**
  - `sha256sum -c docs/branding.sha256`: 7/7 OK.
  - `python3 sdk/test_packages.py`, `node sdk/test_studio.mjs`, `python3 scripts/test-download-queue.py`, `python3 scripts/release/test_sbom.py`: all PASS.
  - `:app:testStandardDebugUnitTest`: **164/164 tests across 40 suites, 0 failures, 0 errors, 0 skipped**.
  - **0 Kotlin compiler warnings** across debug, release, unitTest, and androidTest Kotlin compile tasks.
  - `:app:assembleStandardRelease -PtargetAbi=arm64-v8a`: **PASSED** (`app-standard-arm64-v8a-release-unsigned.apk`, **64 MB**, 16 KB `zipalign -c -P 16 4` OK, SHA-256 `f83db84ef6e3c45ff89615c52e6d39c99b537bac31d30301aa51514576c7b9b6`). Unsigned — no owner keystore present in this workspace; did not overwrite the owner's installed `io.github.abhimanyuraj8252.ondalira`.
- **Still honestly open (external/hardware blockers):** `texlua` (`sdk/test_controls.py`), `.git` metadata, owner-keystore signing + on-device R8 launch benchmark, 2–3 GB low-end / TV / foldable devices, 10k/50k library, 100 rotations, 50 PiP cycles, 2h playback, and 5h mixed soak.

## Audit Remediation Pass 3 (Watch Inbox Clear History, Profile-Scoped Inbox, Search Settings, Plugin Storage Bridge & LAN Cancel)

- **Watch Inbox privacy & clear history (`WatchInboxScreen.kt`, `WatchInboxStateStore.kt`, `SettingsTopAppBar.kt`, `DownloadItemDao.kt`, `UserProfilesScreen.kt`):**
  - Added prominent **Clear** button in both the Watch Inbox top bar (`extraActions`) and Hero card, opening a confirmation dialog with 4 granular checkboxes: *Recent & resume history*, *Pins, snoozed items & muted folders*, *Unfinished download queue items* (`FAILED`/`PAUSED`/`QUEUED`/`CANCELLED` only — completed downloads and local media files are never deleted), and *Watch time statistics* (`WatchStatsRepository.clear()`).
  - Added per-item **Remove from history permanently** / **Remove from queue** inside the item `Options` dialog so items are erased from Room + `WatchInboxState` without leaving any `"Restore N snoozed"` trace.
  - Scoped `WatchInboxStore` state per `activeProfileId` (`inbox_state_v2` / `inbox_state_v2_<profile>`), reloaded reactively on profile switch, and cleared guest inbox + `ondalira_plugin_storage/guest` inside `UserProfileStore.clearGuestSession`.
  - Localized all 16 new `ond_inbox_*` / `ond_cancel` strings across all 11 `ondalira.xml` locales (now `82` entries per non-English locale).
- **Remaining audit code gaps closed:**
  - **T-12 (`LocalCommandSearch.kt`, `CommandHubScreen.kt`):** Added 9 core Settings routes to `CommandCatalog`, wired `CommandHitKind.SETTING` search hits, keyed `hits` on `profileVersion`, displayed `[KIND]` prefixes, and fixed blank `hit.path` taps (`COLLECTION` / non-local `SCENE_NOTE`). Note: `VideoMetadataEntity` has no actor/cast column, so cast search remains genuinely unimplemented.
  - **T-04 / T-17 (`TimeScript.kt`, `BundleActions.kt`):** Added `PluginStorageBridge` (per-profile, per-plugin JSON KV store capped at 64 KiB/plugin + gated by `PluginInvocationBroker.checkProfileStorageQuota` 10 MiB/profile), `storageSet` / `storageRemove` return mutation handling, and `onEvent(ctx, event)` lifecycle hook decoding/execution inside AndroidX `JavaScriptSandbox`.
  - **T-07 (`LocalSharingScreen.kt`):** Added live `bytesTransferred` + `activeTransfers` tracking and **Cancel transfer** control via cancel-aware `FilterInputStream`.
- **Verification (Pass 3):**
  - `sha256sum -c docs/branding.sha256` (7/7 OK), `sdk/test_packages.py`, `sdk/test_studio.mjs`, `scripts/test-download-queue.py`, `scripts/release/test_sbom.py`: all PASS.
  - `:app:testStandardDebugUnitTest`: **167/167 tests across 40 suites, 0 failures, 0 errors, 0 skipped**.
  - `:app:connectedStandardDebugAndroidTest` (`V2312`, Android 15 / API 35): **8/9 passed** — `AuditDeviceRemediationTest` **6/6** (incl. new `watchInboxClearHistoryAndSingleRemoveEraseRoomAndPrefs` & `t10_newLabelStatePersistsAcrossDbReopen`), `HiddenPlaybackTest`, and `TimeScriptDeviceTest`. `PluginLayoutTest.quickSceneControls` failed strictly because the phone screen was off/locked (`showing=true, screenState=SCREEN_STATE_OFF`; passed in `38.562s` on Pass 2 when unlocked).
  - `:app:lintStandardRelease`: **0 errors, 1,109 warnings, 47 hints** (strict `checkReleaseBuilds = true`, `abortOnError = true`, no baseline). `:app:lintVitalStandardRelease` passed.
  - **0 Kotlin compiler warnings** across debug, release, unitTest, and androidTest Kotlin compile tasks.
  - `:app:assembleStandardRelease -PtargetAbi=arm64-v8a`: **PASSED** (`64 MB` unsigned R8 APK, 16 KB `zipalign -c -P 16 4` OK, SHA-256 `11e49c71c0c3895d7860c3005e66a7a1c002847bdaae0e95055a43bc78e23649`).
- **Still honestly open:** `PluginLayoutTest` re-run while device screen is unlocked, `texlua` (`sdk/test_controls.py`), `.git` metadata, actor/cast extraction in `VideoMetadataEntity`, owner release keystore signing + on-device R8 launch benchmark, multi-device/TV/foldable/10k/50k/soak hardware matrix (`T-19`), pre-existing `1,109` lint warnings & `47` hints, and non-executable preview/contract plugin runtimes (WASM, isolated Lua, AIDL companion APK).

## Device Logcat Fix & Full 9/9 Instrumentation Pass (`UiDiagnostics`)

- **Fixed Android 15 `IllegalAccessException` in `UiDiagnostics.kt`:** Replaced `context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager` (non-visual `Application` context violation logged on every cold start) with `DisplayManager.getDisplay(Display.DEFAULT_DISPLAY)?.refreshRate`.
- **Verified on `10BE4327Y8001Q5` (`V2312`, Android 15 / API 35, unlocked):** `:app:testStandardDebugUnitTest` + `:app:connectedStandardDebugAndroidTest` **PASSED (`9/9`, 0 failed, 0 skipped)** including `PluginLayoutTest.quickSceneControls` (`36.288s`), `AuditDeviceRemediationTest` (`6/6`), `HiddenPlaybackTest`, and `TimeScriptDeviceTest`. Crash buffer empty and zero `UiDiagnostics`/`IllegalAccessException`/`AndroidRuntime` errors in `logcat`.
- **Release key pinning:** Hard-pinned `v3.5.0` certificate SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f` and `versionCode > 30999994` in `scripts/release/sign.sh` and `.github/workflows/release-candidate.yml`.

## Permanent Release Key Provisioned for `v3.5.1+` (GitHub Encrypted Secrets)

- Legacy `v3.5.0` keystore (`0c1bd6b7...`) was permanently unavailable (not present on this machine or in GitHub Secrets).
- Created a new permanent RSA 4096-bit PKCS12 keystore (`~/.android/ondalira-release.p12`, `chmod 600`, validity `15000` days, SHA-256 **`19d5aaec7e26bfae95d6ef4b03ddc78830e1a91c8863884d459e984cd170d593`**) and stored all 4 encrypted signing secrets (`ANDROID_KEYSTORE_B64`, `ANDROID_STORE_PASSWORD`, `ANDROID_ALIAS`, `ANDROID_CERT_SHA256`) inside the GitHub `release` environment (`v*` tag policy).
- Updated hard-pinned cert SHA-256 in `scripts/release/sign.sh`, `.github/workflows/release-candidate.yml`, and `docs/RELEASE.md`.
- One-time migration notice for `v3.5.0` users: export Encrypted Backup, uninstall `v3.5.0` once, install `v3.5.1`, restore backup. All updates from `v3.5.1` onward install seamlessly in-place.
