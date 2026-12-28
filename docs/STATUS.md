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
