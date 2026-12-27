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
