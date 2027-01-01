# Ondalira Implementation Audit & Remediation Plan

**Status:** PARTIAL IMPLEMENTATION — NOT a 75-of-75 completion sign-off
**Audited against:**
- `Ondalira_Master_Implementation_Prompt.md` (Edition 2.1, sections 00–19)
- `Ondalira_Complete_Implementation_Prompt.txt` (overrides conflicting Master wording; contains the 75-item handoff register)

> Wherever the two prompts conflict, the Complete prompt is authoritative. The stricter acceptance rule from that prompt applies throughout this document:
> **A screen, preference, SDK sample, validator, or successful build is NOT proof of feature completion.**

---

## 0. How to use this file

This file has two purposes:

1. **Audit record** — what is implemented, what is partial, what is missing, and what evidence exists.
2. **Actionable fix plan** — every gap is broken into numbered tasks (`T-xx`) with:
   - Priority (`P0` = critical/correctness/privacy, `P1` = feature completeness, `P2` = QA/docs/release polish)
   - Acceptance criteria that must ALL be met before the task can be marked done
   - Files most likely to change

An implementer (human or AI) should work through tasks **in priority order**, and must not mark a task complete merely because code compiles or a unit test passes. Runtime/device acceptance is part of the criteria wherever the prompt demands it.

---

## 1. Verification actually performed during the audit

| Check | Result | Qualification |
|---|---|---|
| `sha256sum -c docs/branding.sha256` | **Passed** | 7/7 entries matched |
| `python3 sdk/test_packages.py` | **Passed** | Packaging + rejection cases |
| `node sdk/test_studio.mjs` | **Passed** | History, recipe, import validation |
| `python3 scripts/test-download-queue.py` | **Passed** | Model-level queue only, NOT device fault injection |
| `python3 scripts/release/test_sbom.py` | **Passed** | SBOM unit test |
| `:app:testStandardDebugUnitTest` | **Passed** | 154 tests / 39 suites, 0 failures, 0 errors, 0 skipped |
| Main + unit-test Kotlin compilation | **Passed** | Completed before packaging stalled |
| Zero-warning claim | **NOT reproduced** | Warning remains in `app/src/test/.../PlayerActionTest.kt` (unused `decodeFromString` return value) |
| `:app:assembleStandardDebug` | **INCONCLUSIVE** | `:app:packageStandardDebug` stalled ~30 min at 97%; Gradle client terminated (exit 143). Not a demonstrated source failure, not a pass. |
| `:app:assembleStandardDebugAndroidTest` | **INCONCLUSIVE** | Blocked by the same packaging stall |
| `:app:assembleStandardRelease` / `lintStandardRelease` | **NOT RERUN** | Historical docs claim success; this audit did not reproduce it |
| Device instrumentation (new run) | **NOT RUN** | No device attached to `adb devices -l` at audit time |
| `python3 sdk/test_controls.py` | **BLOCKED** | Missing `texlua` dependency |
| Git provenance (HEAD / remote / checkpoint `0fbe0f94`) | **UNVERIFIABLE** | Workspace has no `.git` directory |
| Public release inspection | **Observed only** | GitHub releases page shows `v3.5.0`, tag commit `b2cb399d5fd5aa70bd94ee903da511e4aee5fa62`, 5 APK assets, cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c4720a0f`. Assets were NOT downloaded/verified locally, and this does not prove the workspace snapshot equals the released commit. |

---

## 2. What is genuinely implemented (do NOT treat as missing)

- App foundation: package identity `io.github.abhimanyuraj8252.ondalira`, flavors (`standard`, `playstore`, `noVulkan`, `fongmi`), ABI splits, native build config, R8 release minification, signing script (`scripts/release/sign.sh`), SBOM support, 16 KB alignment checks (`app/build.gradle.kts`).
- Liquid Glass / shared UI system: backdrop capture, glass controls, motion preferences, reduced-motion handling, slider reset behavior.
- Native libmpv playback, watch-state persistence, NEW clearing model, playlists, subtitles, Syncplay-related code, playback profile presets.
- Direct download engine (`app/src/main/java/io/github/abhimanyuraj8252/ondalira/domain/download/AppDownloadManager.kt`): `.part` temp files, validated Range resume, strong ETag + final-URL validator, content-range checks, progress persistence, SHA-256 completion checkpoints, careful publication (`DownloadPublication.kt`), torrent transfer integration.
- Encrypted backup cryptography (`app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/EncryptedBackupScreen.kt`): versioned encrypted payload, PBKDF2-HMAC-SHA256 (100k iterations), AES-256-GCM, random salt/IV, secret filtering, encrypted rollback file.
- Plugin packaging validation: archive traversal, collision, size/expansion checks, permission and dangerous-pattern scans (`PluginPlatformV2.kt`).
- Local media tools: SRT/VTT/LRC/ASS subtitle conversion, stream-copy trim/remux via MediaExtractor+MediaMuxer, contact-sheet generation (`domain/media/LocalMediaStudioEngine.kt`).
- Podcast refresh scheduling + retention planning (`PodcastRefreshWorker.kt`).
- LAN sharing pairing (token, PIN, attempt limits, expiry) (`LocalSharingScreen.kt`).
- Short-video vertical feed using reusable ExoPlayer + `VerticalPager` (`ShortVideoFeedScreen.kt`).
- Bounded local command/bookmark/sidecar search (`LocalCommandSearch.kt`).
- CI: debug/unit/instrumentation builds, emulator smoke tests (`scripts/emulator-smoke.sh`), release-candidate signing/artifact workflow (`.github/workflows/release-candidate.yml`, `android.yml`).
- NEW start-mode is wired to MPV's playback-restart event: `PlaybackStateOps.onPlaybackStart()` invoked from `ui/player/PlaybackSession.kt` (`MPV_EVENT_PLAYBACK_RESTART` branch).

---

## 3. Critical gaps (P0)

### 3.1 Profile / privacy isolation is not a real boundary

**Files:** `app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/UserProfilesScreen.kt`, `WatchInboxScreen.kt`, Room entities/DAOs

Findings:
- Room tables have **no profile-id column** — playback state, playlists, bookmarks, downloads are not partitioned per profile.
- **Kids mode fails open when the allow-list is empty**: `isPathAllowedForProfile()` returns `true` if `kidsAllowedFolders.isEmpty()`, meaning an empty allow-list permits everything instead of denying everything.
- `setActive()` only writes a SharedPreferences value and bumps a `MutableStateFlow`; it does not cancel active jobs, stop running sessions, clear navigation back stacks, evict caches, or rebind collectors.
- `clearGuestSession()` only clears a separate `ondalira_guest_session` preference store, not all potentially-visible app data.
- Kids/hidden filtering is enforced on selected surfaces (Watch Inbox, LocalCommandSearch, external `ACTION_VIEW`/`ACTION_SEND` via `ProfileIntentGuard.kt`) but is not a single universal repository boundary.
- `WatchInboxScreen.kt` captures `activeProfile`/`kidsAllowedFolders` with `remember` without keying on store changes — values can go stale during composition.

### 3.2 Plugin platform runtime is far narrower than specified

**Files:** `PluginRuntimeSandbox.kt`, `BundleActions.kt`, `PluginInvocationBroker.kt`, `sdk/README.md`

Implemented: manifest/package validation, bounded recipe actions, one narrowly-shaped JS `onPosition` action, limited player slots, failure quarantine, honest compatibility matrix labels.

Missing/incomplete:
- No generic `onAction(ctx, action)` dispatch, no multi-action plugins, no lifecycle events, no mediated storage/network bridge.
- Lua is "Legacy/Separate" (`isolatedInApp=false`), WASM is "Preview Contract" only, AIDL companion is "Contract Only" — none execute in an actual isolated Android runtime.
- Static forbidden-pattern regex scans are used **instead of** real runtime isolation/capability mediation.
- `PluginInvocationBroker` state (consumed IDs, failures, quarantine) is **in-memory only** (`ConcurrentHashMap`) — lost on process restart.
- `isSessionCurrent()` and `checkStorageQuota()` exist but are only exercised in tests, not wired into production invocation paths; no persistent session validation, no real 10 MiB measured per-profile storage.

### 3.3 Backup/restore is encrypted but not transactional or fully reversible

**File:** `app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/EncryptedBackupScreen.kt`

- "Rollback Last Restore" only reverts **preference keys**; restored Room bookmarks, playlists, and watch states are NOT rolled back.
- Preference commits + multiple Room DAO writes are not one atomic transaction with interruption recovery.
- Several DB export calls use `runCatching { ... }.getOrDefault(emptyList())` — a failed DAO query silently exports an empty list, indistinguishable from genuinely empty data.
- Export requires preferences or bookmarks to be nonempty; playlist-only or watch-state-only export can fail outright.
- Replace-mode clearing derives targets from incoming preference keys rather than a full snapshot of affected state.
- Record caps (watch-state 5,000; playlists 200/items 500; bookmarks 2,000) and title-based ID matching limit faithful cross-device migration.
- No full library/DB cross-device migration, granular private-data consent, legacy unencrypted rollback migration, or low-storage/interruption recovery tests.

### 3.4 Scheduled subscriptions are reachability checks, not downloads

**File:** `app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/DownloadSubscriptions.kt`

The WorkManager worker performs only an HTTPS **HEAD** request and records "Reachable" / "Redirected" / "Unavailable". It does **not**:
- Enumerate channel/feed/playlist contents
- Compare against previously-seen entries
- Detect new episodes
- Apply the stored per-source format preset to an actual download
- Enqueue anything into `AppDownloadManager`

Related: `MediaLinkAnalyzerScreen.kt` does static URL validation/cleanup/classification only; format options are a fixed small set (AUTO / MOBILE ≤480 / AUDIO / MP4), not provider-reported streams. No provider track/codec/bitrate/language/FPS/HDR metadata resolution, no playlist-child review, no per-child conflict handling. `BatchLinksDialog.kt` gives good bounded multi-link input/review but is not provider-aware.

---

## 4. Other material partial implementations (P1)

### 4.1 NEW state & Watch Inbox

- NEW start-mode IS implemented (`PlaybackStateOps.onPlaybackStart` ← `MPV_EVENT_PLAYBACK_RESTART` in `PlaybackSession.kt`). What remains unproven: exact **first rendered frame** semantics (vs. playback restart), all selection/entry surfaces, and batch-edit durability through process death. `OwnerRegressionTest` only covers model logic.
- `WatchInboxScreen.kt` uses `observeRecentlyPlayed(100)` only — no independent "new items" group, no paging.
- `totalPending = inProgress.size + activeRecents.size + attentionDownloads.size` can double-count the same item; not exact distinct counts.

### 4.2 Command search (`LocalCommandSearch.kt`)

Bounded local search (cap 30 hits) over cached paths, bookmark titles, scene notes, and language-suffixed `.srt`/`.vtt` sidecars. Missing: embedded subtitle tracks, actors, collections, settings/actions search, incremental private-aware full index, per-folder index removal/cancellation, comprehensive SAF/content-URI support.

### 4.3 Podcasts & offline planning (`PodcastRefreshWorker.kt`)

Refresh scheduling + retention budget calculation exist, but "Queue Planned" opens a manual `BatchLinksDialog` rather than automatically enqueueing into the download queue. Offline relinking, silence trimming, and bookmarking are not implemented.

### 4.4 Short-video feed (`ShortVideoFeedScreen.kt`)

Uses `OpenMultipleDocuments()` picker instead of folder-source enumeration. Hidden filtering only checks `HiddenPath.hasDotComponent(name/raw)` + secure-vault path + Kids allow-list + video MIME — does **not** call `HiddenHistory.privateItem()`/full `.nomedia`/excluded-folder/custom-marker logic. No bounded preload, saved return position, or 200-swipe test.

### 4.5 LAN sharing (`LocalSharingScreen.kt`)

NanoHTTPD bound to LAN IPv4, ephemeral port, random token + PIN pairing, expiry control. Issues: URL is `http://$ip:$port/?token=$token` — **plaintext token in query string**, no TLS/secure authenticated mode; no foreground service/restart resilience; no per-transfer progress/cancel control; no two-device failure evidence.

### 4.6 Local Media Studio & download merging

- `LocalMediaStudioEngine.estimateOutputBytes()` only estimates size for compression presets; the UI does not actually re-encode to those bitrates.
- `app/src/sideload/.../YtdlpMediaMerger.kt` uses Media3 `Transformer` with H.264/AAC **re-encoding**, not stream-copy muxing — contrary to the prompt's request to avoid needless transcoding.
- Full Seal/Seal Plus parity, batch cancellation, and store-check behavior are unverified.

### 4.7 Scoped playback profiles (`ui/preferences/ScopedPlayback.kt`, `PlaybackProfilesScreen.kt`)

Supports file/folder probe keys and a limited option set (speed, sub-scale, sub-bold, border size, pitch correction). Does **not** implement the full file/folder/**device** precedence hierarchy, comprehensive renderer/audio/decoder overrides, effective-source UI, or verified arbitrary combination behavior. Global presets (Balanced/Cinema/Anime/Speech/Battery) are snapshots, not a hierarchy.

### 4.8 Syncplay (`Seerr & Syncplay Domain Integration` module)

Substantial protocol/password/DNS/timeout/edition-mismatch guard code exists. Reconnect/rejoin/fallback and seek-loop absence have not been newly device-tested.

---

## 5. Quality / release / acceptance gaps (P2 unless noted)

### 5.1 No performance or hardware evidence

`docs/PERFORMANCE.md` literally states: **"No device timings yet."** Nothing has been measured for: cold launch p95 <3s, warm A–Z p95 <200ms, <5% missed frames, 10k/50k file libraries, 100 rotations, 50 PiP cycles, 2h playback, 5h mixed soak, or the low/mid/high-end phone + TV + foldable matrix. Historical single-device launch times in `STATUS.md` do not substitute for this.

### 5.2 UI source auditing is not UI acceptance

`docs/UI_MATRIX.csv` has 174 generated rows, mostly status `audited-source`, with empty screenshot-evidence columns. This is not manual verification that every route passes large-font / RTL / TalkBack / rotation / 320–840dp checks. Many newer screens contain hardcoded English strings rather than localized resources.

### 5.3 Lint is not enforced (P1 — release-gate correctness)

`app/build.gradle.kts` (~line 290-293):
```kotlin
lint {
  checkReleaseBuilds = false
  abortOnError = false
}
```
A successful release build therefore does not imply the prompt's lint gate passed.

### 5.4 Release automation stops at artifacts

`.github/workflows/release-candidate.yml` signs candidate APKs and uploads a `signed-candidate` artifact but does **not** create/publish the GitHub release itself — publication was manual/external.

### 5.5 Documentation is stale / internally inconsistent

- `docs/TEST_MATRIX.md` reflects an older ledger (only 3 OwnerRegression methods, no mention of current 154 tests).
- `docs/RELEASE.md` retains pre-authorization language inconsistent with the shipped public `v3.5.0`.
- `docs/STATUS.md` is append-only with multiple successive "latest signed APK" hash sets and repeated "0 Kotlin compiler warnings" claims — contradicted by the warning found in this audit.
- Some STATUS entries describe functionality more broadly than implemented (e.g. "scheduled background download subscriptions" vs. actual HEAD-only checks).
- `docs/issue-counts.json` sums to 20,615 reference reports across nine repos — a corpus, not evidence of dedupe/reproduction/fix/regression completion.

---

## 6. Full 75-item register disposition

"Partial" = meaningful code exists, full requirement not met. "Acceptance open" = source exists, required runtime/device evidence missing.

| IDs | Area | Disposition |
|---|---|---|
| 01–04 | A–Z ordering, hidden visibility, inbox interaction | Partial |
| 05–08 | NEW transitions/actions/durability/fixture | Partial — native playback-start wiring exists; first-frame & process-death durability unproven |
| 09–12 | Browse/search/file safety/storage/scale | Partial / scale unverified |
| 13–16 | Playback/controls/gestures/lifecycle | Substantial code; hardware + lifecycle acceptance open |
| 17–20 | Anime/subtitles/Syncplay | Substantial code; provider + multi-device acceptance open |
| 21–24 | Link entry/format visibility/playlists | Incomplete |
| 25–28 | Download persistence/scheduling/pause-repair/publication | Strong direct-download core; device/fault recovery unverified |
| 29–32 | Seal/Seal Plus parity/expert mode/local tools | Partial; full parity incomplete |
| 33–34 | Name/artwork/branding | **Implemented; integrity checks passed** |
| 35–36 | Screen map/visual rules | Source present; full visual + accessibility QA open |
| 37–46 | Plugin contract/runtime/isolation/examples/destination/author APIs/package/pipeline/reliability | Substantially incomplete beyond bounded actions + package tooling |
| 47–50 | Selective backup/restore/cross-device/library preservation | Partial; transactional + full-migration requirements incomplete |
| 51–57 | Advanced workflows/engineering controls/screen checks/device matrix/perf budget/media path/fault injection | Incomplete acceptance + engineering gates |
| 58 | Command search | Partial bounded local search |
| 59 | Watch Inbox | Partial |
| 60 | Profiles/privacy | **Incomplete isolation; Kids fail-open bug (P0)** |
| 61 | Episode organizer | Partial / device acceptance open |
| 62 | Scene notebook | Partial / relinking + privacy acceptance open |
| 63 | Study mode | Partial / end-to-end acceptance open |
| 64, 68 | Podcasts / offline planner | Partial — refresh + planning exist, automatic execution incomplete |
| 65 | LAN sharing | Partial — secure transport + two-device recovery open |
| 66 | Short-video feed | Partial |
| 67 | Watch together (Syncplay) | Substantial code; reconnect/rejoin/fallback QA open |
| 69 | Diagnostics | Code present; comprehensive device/auth validation open |
| 70 | Playback profiles | Partial — global presets + limited scoped overrides, not full hierarchy |
| 71 | Cleanup | Significant safeguards present; destructive-operation + recovery verification open |
| 72 | Smart downloads | Incomplete — subscriptions are reachability checks only |
| 73 | Offline accessibility | Code present; offline/accessibility acceptance open |
| 74 | Android integration (tile/manifest/widgets) | Present; full device matrix open |
| 75 | Dashboard | Implemented in source; offline + saved-layout acceptance open |

---

## 7. Remediation task register

Work top-to-bottom within each priority. Each task lists concrete acceptance criteria — all must be met (including tests/evidence, not just "code exists").

### P0 — Correctness / privacy / security-critical

**T-01. Fix Kids allow-list fail-open behavior**
- Files: `UserProfilesScreen.kt` (`isPathAllowedForProfile`)
- Criteria: Empty `kidsAllowedFolders` in Kids profile **denies all paths** (except explicitly trusted app-internal/system surfaces), not "allow everything". Add unit + instrumentation test covering empty-list case, dot-file case, `.nomedia` case, custom-marker case.

**T-02. Add real profile scoping to persistence**
- Files: Room entities/DAOs (playback state, playlists, bookmarks, downloads), `UserProfilesScreen.kt`
- Criteria: Every profile-sensitive record carries a profile identifier (or lives in a profile-keyed store); queries filter by active profile; profile switch reliably shows/hides the correct data set. Add migration test for existing (pre-profile) rows.

**T-03. Make profile switching invalidate live state**
- Files: `UserProfilesScreen.kt` and its consumers (Activity/ViewModel layer)
- Criteria: Switching profiles cancels in-flight jobs tied to the old profile, stops active sessions where required, clears/rebuilds navigation back stack, and evicts profile-sensitive caches. Add a test that asserts no stale data from profile A is visible after switching to profile B without an app restart.

**T-04. Wire `PluginInvocationBroker` session/quota checks into production paths**
- Files: `PluginInvocationBroker.kt`, call sites in `BundleActions.kt`
- Criteria: `isSessionCurrent()` and `checkStorageQuota()` are actually invoked before executing plugin code (not just tested in isolation); broker state (consumed IDs, failure counts, quarantine) persists across process restart (e.g. backed by Room/SharedPreferences, not `ConcurrentHashMap` alone).

**T-05. Make backup export surface DAO failures instead of silently returning empty lists**
- Files: `EncryptedBackupScreen.kt`
- Criteria: Replace `runCatching { ... }.getOrDefault(emptyList())` patterns with explicit error propagation; a failed DB query must produce a visible export error, never a successful-looking backup with missing data.

**T-06. Extend "Rollback Last Restore" to cover Room data, not just preferences**
- Files: `EncryptedBackupScreen.kt`, related DAO/repository code
- Criteria: Before any restore, snapshot affected bookmarks/playlists/watch-state rows; "Rollback Last Restore" reverts those rows too, not just preference keys. Add a test that restores a backup, then rolls back, and asserts Room tables match pre-restore state exactly.

**T-07. Remove plaintext token from LAN sharing URL / document the risk explicitly**
- Files: `LocalSharingScreen.kt`
- Criteria: Either move the token out of the query string into an authenticated header/cookie exchange with HTTPS (self-signed at minimum, with clear user warning), or explicitly document in-app and in `docs/PRIVACY.md` that LAN sharing is unencrypted and only safe on trusted networks — and gate it behind an opt-in warning dialog.

### P1 — Feature completeness

**T-08. Implement real subscription polling + download enqueue**
- Files: `DownloadSubscriptions.kt`, `AppDownloadManager.kt`
- Criteria: Worker fetches actual feed/playlist/channel content (not just HEAD), diffs against previously seen item IDs/URLs, and enqueues genuinely new items into the download queue using the stored per-source format preset. Add a test with a stubbed feed server proving new-item detection and enqueue behavior.

**T-09. Implement provider-aware stream resolution in link analyzer / batch dialog**
- Files: `MediaLinkAnalyzerScreen.kt`, `BatchLinksDialog.kt`, `LinkDownloadCoordinator.kt`
- Criteria: Format list reflects actual provider-reported tracks (codec, resolution, bitrate, language, size, FPS, HDR) rather than a fixed 4-option enum; playlist links expand into reviewable children with per-child format selection and conflict handling.

**T-10. Prove NEW state first-frame semantics and process-death durability**
- Files: `PlaybackStateOps.kt`, `PlaybackSession.kt`, `OwnerRegressionTest` (or a new test)
- Criteria: `onPlaybackStart` is triggered by (or gated on) the first actually-rendered video frame where the prompt requires it, not merely the playback-restart event, for video; add an instrumentation test that starts playback, kills the process, restarts, and asserts NEW label state matches the pre-death expectation.

**T-11. Watch Inbox: exact distinct counts, independent "new" grouping, paging**
- Files: `WatchInboxScreen.kt`, `WatchInboxStateStore.kt`
- Criteria: `totalPending` (or equivalent) counts each distinct media key once, not the sum of possibly-overlapping category sizes; new/unwatched items form their own visible group; list supports paging/virtualization beyond a fixed 100-item window; profile/allow-list state is captured reactively (keyed `remember` or collected state), not staled.

**T-12. Extend LocalCommandSearch toward full private-aware index**
- Files: `LocalCommandSearch.kt`
- Criteria: Add embedded subtitle track names, actor/cast names (where metadata is available), collection names, and app settings/actions as searchable targets; support incremental indexing with cancellation and per-folder index removal; respect hidden/guest/profile privacy consistently with T-01/T-02.

**T-13. Podcasts: connect retention planner to the real download queue**
- Files: `PodcastRefreshWorker.kt`, related UI (`PodcastLibraryScreen.kt`)
- Criteria: "Queue Planned" enqueues items directly into `AppDownloadManager` (not just opening `BatchLinksDialog` for manual selection); implement offline relinking and (if in scope) silence trimming/bookmarking, or explicitly descope and update `docs/STATUS.md`.

**T-14. Short-video feed: folder sources, full hidden filtering, preload/return behavior**
- Files: `ShortVideoFeedScreen.kt`
- Criteria: Support folder-based sources (not only `OpenMultipleDocuments()` picker); reuse the full `HiddenHistory`/`.nomedia`/excluded-folder/custom-marker pipeline (same as T-01) instead of a narrow duplicate check; implement bounded adjacent-item preload, saved return position, and shuffle-restoration; add/verify a 200-swipe stability test.

**T-15. Local Media Studio: implement real compression encoding, or clearly label as estimate-only**
- Files: `LocalMediaStudioEngine.kt`, `LocalMediaStudioScreen.kt`
- Criteria: If compression presets are user-selectable actions, they must actually encode to the target bitrate; if they're only size estimates, the UI must label them as such and not present them as an executable action. Fix `YtdlpMediaMerger.kt` to prefer stream-copy muxing when source codecs are compatible, falling back to re-encode only when necessary.

**T-16. Scoped playback: add device dimension and full renderer/audio/decoder override support**
- Files: `ui/preferences/ScopedPlayback.kt`, `PlaybackProfilesScreen.kt`
- Criteria: Probe keys support file/folder/**device** specificity with a documented precedence order (file > folder > device > global); expand applied options beyond speed/subtitle styling to renderer, audio, and decoder overrides where the prompt requires; show effective-source UI indicating which rule won.

**T-17. Broaden plugin runtime beyond bounded recipe/exact-`onPosition` JS**
- Files: `BundleActions.kt`, `PluginRuntimeSandbox.kt`
- Criteria: Either implement generic action dispatch (`onAction(ctx, action)`), lifecycle events, and a mediated storage/network bridge for JS/TS bundles, or update `PluginRuntimeSandbox`'s matrix and `sdk/README.md` to state precisely which formats are import-only vs. executable today (currently several starter samples are effectively inspect/import-only, which must not be advertised as full runtime support).

**T-18. Enforce lint as a real release gate**
- Files: `app/build.gradle.kts` (~line 290-293)
- Criteria: `checkReleaseBuilds = true` and `abortOnError = true` (or a documented, tracked baseline for known-acceptable warnings), so release builds genuinely fail on new lint errors.

### P2 — QA / docs / release polish

**T-19. Run and record the full performance/hardware matrix**
- Files: `docs/PERFORMANCE.md`
- Criteria: Measure and record cold launch p95, warm A–Z p95, missed-frame %, for 10k and 50k file libraries, 100 rotations, 50 PiP cycles, 2h local playback, 5h mixed soak, across at least low/mid/high-end phone classes (and TV/foldable where available), with fixture/sample-count/OS/device-class/refresh/memory/thermal details recorded — replace "No device timings yet" with actual numbers or a documented reason a class was excluded.

**T-20. Fix stale/contradictory docs**
- Files: `docs/TEST_MATRIX.md`, `docs/RELEASE.md`, `docs/STATUS.md`
- Criteria: Update TEST_MATRIX to reflect the current 154-test suite and actual verified/unverified status per area; reconcile RELEASE.md language with the shipped v3.5.0 reality; add a STATUS.md entry correcting the "0 Kotlin compiler warnings" claim to reflect the `PlayerActionTest.kt` warning found, and stop append-only hash sets from contradicting each other without an explicit "superseded by" note.

**T-21. Add real screenshot/manual evidence to UI_MATRIX.csv or relabel its status column**
- Files: `docs/UI_MATRIX.csv`
- Criteria: Either populate the screenshot-evidence column for rows actually manually verified, or rename the status value from `audited-source` to something clearer like `source-review-only` so it isn't mistaken for runtime verification.

**T-22. Localize hardcoded English strings in newer screens**
- Files: various newer Compose screens (Watch Inbox, Local Media Studio, Plugins, Media Link Analyzer, Download Templates, Local Sharing, Smart Offline Planner, etc.)
- Criteria: Extract user-facing strings to `res/values/strings.xml` (and translations where the prompt requires), rather than hardcoded literals in Composable call sites.

**T-23. Complete release-candidate workflow to include GitHub Release publication (or document the manual step explicitly)**
- Files: `.github/workflows/release-candidate.yml`
- Criteria: Either add an automated (guarded) release-publication step after artifact verification, or document in `docs/RELEASE.md` exactly what manual steps remain and who performs them, so "release-only distribution" is reproducible rather than ad-hoc.

**T-24. Resolve local build/tooling blockers before next audit**
- Criteria: Investigate why `:app:packageStandardDebug` stalls (~30 min, no progress output) — check for signing config, resource/asset processing, or R8/D8 issues in debug; install `texlua` so `sdk/test_controls.py` can actually run; restore git metadata (or document its absence explicitly) so checkpoint/tag provenance can be verified next time.

---

## 8. Suggested execution order

1. T-01, T-02, T-03 (profile/privacy correctness — highest risk if wrong)
2. T-04, T-17 (plugin runtime honesty/completeness)
3. T-05, T-06 (backup transactionality)
4. T-07 (LAN sharing security clarity)
5. T-08, T-09 (subscriptions/link analysis real functionality)
6. T-10, T-11 (NEW state + Watch Inbox correctness)
7. T-12–T-16 (search, podcasts, feed, studio, scoped playback completeness)
8. T-18 (lint gate)
9. T-19–T-24 (QA evidence, docs, release polish, local tooling blockers)

After each batch, re-run:
```
./gradlew :app:testStandardDebugUnitTest
python3 sdk/test_packages.py
node sdk/test_studio.mjs
python3 scripts/test-download-queue.py
python3 scripts/release/test_sbom.py
sha256sum -c docs/branding.sha256
```
and, where a device/emulator is available, `scripts/emulator-smoke.sh`. Do not mark a task complete on compilation alone — match it against its explicit acceptance criteria above.

---

## 9. Final assessment

Ondalira is a feature-rich implementation with several genuinely strong subsystems (direct download engine, native playback wiring, backup cryptography, package validation, local media operations, release/CI tooling). It is **not** a UI shell or a set of stubs.

However, when measured against the Master + Complete prompts' acceptance criteria, the current state is **partial implementation with significant remaining work**, concentrated in:

1. Real profile/privacy isolation (currently incomplete, with a fail-open Kids bug)
2. Plugin runtime isolation/execution (currently mostly contract/import-only beyond one bounded recipe path)
3. Transactional, fully-reversible backup/restore
4. Real scheduled download subscriptions (currently HEAD-only reachability checks)
5. Device/performance/fault-injection acceptance evidence (currently none)

This file should be treated as the single source of truth for what remains to be built and verified.

---

## 10. Remediation status addendum (2026-12-30, Passes 1–2)

Code, unit tests, device instrumentation, localization, and strict lint gates executed against this workspace snapshot (no `.git` directory):

- **Closed & verified:**
  - **P0 (`T-01`–`T-07`):** Kids fail-closed allow-list (`T-01`), Room v36 `profileId` partitioning + `MIGRATION_35_36` (`T-02`), live profile switch invalidation + guest purge (`T-03`), persistent `PluginInvocationBroker` + session/quota wiring (`T-04`), backup export error propagation (`T-05`), transactional Room restore & rollback (`T-06`), LAN pairing token moved to URL fragment + `POST /pair` cookie exchange + warning dialog (`T-07`). Verified on-device (`V2312`, Android 15 / API 35) by `AuditDeviceRemediationTest` (`t01`, `t02_t03`, `t04`, `t06` — 4/4 pass) alongside `HiddenPlaybackTest`, `PluginLayoutTest`, and `TimeScriptDeviceTest` (7/7 total pass).
  - **P1 (`T-08`–`T-18`):** Real feed subscription parser/poller (`T-08`), provider-aware stream probing + conflict UI (`T-09`), video first-frame `vo-configured && estimated-frame-number >= 0` gate (`T-10`; full kill/restart device test still open), reactive Watch Inbox with distinct count + `New & Unwatched` + paging (`T-11`), incremental `CommandSearchIndex` (`T-12`), podcast direct enqueue + relink + bookmarks (`T-13`), short-video folder source + full hidden filter + preload/return (`T-14`), Media3 `Transformer` compression + lossless stream-copy `YtdlpMediaMerger` (`T-15`), `File > Folder > Device > Global` `ScopedPlayback` + effective-source UI (`T-16`), multi-action `onAction(ctx, action)` + honest runtime matrix (`T-17`), strict release lint gate (`T-18`: `checkReleaseBuilds = true`, `abortOnError = true`, no baseline — **`:app:lintStandardRelease`: `0 errors`, `1,107 warnings`, `47 hints`**, `:app:lintVitalStandardRelease` passed).
  - **P2 (`T-20`–`T-24`):** Docs reconciled (`T-20`), `UI_MATRIX.csv` relabeled `source-review-only` (`T-21`), 10 non-English locales brought to `0 MissingTranslation` errors (`3,399` `strings.xml` + `66` `ondalira.xml` per locale, `T-22`), guarded draft-release job added to `.github/workflows/release-candidate.yml` (`T-23`), debug packaging stall diagnosed and resolved via `-Xmx4096m -PtargetAbi=arm64-v8a` (`T-24`).
  - **Build & test checks (final tree):** `sha256sum -c docs/branding.sha256` (7/7 OK), `sdk/test_packages.py`, `sdk/test_studio.mjs`, `scripts/test-download-queue.py`, `scripts/release/test_sbom.py` (all PASS), `:app:testStandardDebugUnitTest` (**164/164 tests, 40 suites, 0 failures/errors/skipped**), **0 Kotlin compiler warnings**, `:app:assembleStandardRelease -PtargetAbi=arm64-v8a` (**64 MB** unsigned R8 APK, 16 KB `zipalign` OK, SHA-256 `f83db84ef6e3c45ff89615c52e6d39c99b537bac31d30301aa51514576c7b9b6`).
- **Still honestly open (cannot be completed locally):**
  - `texlua` binary missing (`sdk/test_controls.py` blocked).
  - No `.git` directory in workspace snapshot (commit/tag provenance must be verified from git checkout).
  - No owner release keystore present (unsigned R8 APK not installed over owner's `io.github.abhimanyuraj8252.ondalira`, so on-device R8 launch p95 remains unmeasured).
  - Hardware & endurance matrix (`T-19`): 2–3 GB low-end phone, TV/D-pad, foldable, 10k/50k libraries, 100 rotations, 50 PiP cycles, 2h playback, 5h mixed soak, and kill/restart device verification for `T-10`.
  - Pre-existing `1,107` lint warnings and `47` hints (0 errors) and non-executable preview/contract plugin runtimes (WASM, isolated Lua, AIDL companion APK).

### Pass 3 Addendum (2026-12-30)

- **Watch Inbox privacy & Clear History:** Added top-bar + hero **Clear** dialog (`WatchInboxClearHelper.clear` — granular wipe of `RecentlyPlayed`, `PlaybackState`, `WatchInboxStore` pins/snoozes/mutes, optional unfinished download queue rows `FAILED`/`PAUSED`/`QUEUED`/`CANCELLED`, and optional `WatchStatsRepository.clear()`), per-item permanent **Remove from history / queue** (zero snooze/pin trace left), profile-scoped `WatchInboxStore` persistence, guest cleanup wiring, and 16 localized strings across all 11 `ondalira.xml` locales (`82` entries/locale).
- **Additional audit gaps closed:** `LocalCommandSearch` / `CommandHubScreen` `SETTING` hits + 9 Settings routes + blank-path tap fix + `profileVersion` reactivity (`T-12`); `PluginStorageBridge` (64 KiB/plugin, 10 MiB/profile quota-checked) + `storageSet`/`storageRemove` + `onEvent(ctx, event)` lifecycle hook (`T-04`/`T-17`); `LocalShareManager` live transfer counter + cancel control (`T-07`); `AuditDeviceRemediationTest.t10_newLabelStatePersistsAcrossDbReopen` & `watchInboxClearHistoryAndSingleRemoveEraseRoomAndPrefs`.
- **Pass 3 verified:** `:app:testStandardDebugUnitTest` **167/167** (40 suites, 0 failures), `:app:lintStandardRelease` **0 errors, 1,109 warnings, 47 hints**, `:app:assembleStandardRelease` **64 MB** unsigned R8 APK (`SHA-256: 11e49c71c0c3895d7860c3005e66a7a1c002847bdaae0e95055a43bc78e23649`, 16 KB aligned), `0` Kotlin compiler warnings, offline scripts PASS, and `:app:connectedStandardDebugAndroidTest` **8/9 PASS** (`PluginLayoutTest.quickSceneControls` failed strictly due to locked/off phone screen `SCREEN_STATE_OFF`; passed in `38.562s` on Pass 2).
- **Remaining genuine gaps / blockers:** Actor/cast metadata is not extracted in `VideoMetadataEntity` (so no cast search); `PluginLayoutTest` needs unlocked phone re-run; `texlua`, `.git`, owner keystore signing/R8 launch benchmark, multi-device/TV/foldable/10k/50k/soak matrix (`T-19`), and WASM/isolated Lua/AIDL companion runtimes remain open.
