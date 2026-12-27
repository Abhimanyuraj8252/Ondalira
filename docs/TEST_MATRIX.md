# Verification ledger

| Check | Observed |
| --- | --- |
| Wrapper | Gradle 9.9.3 wrapper JAR SHA-256 matched the published checksum. Distribution SHA-256 pinned. |
| Linux JVM, JDK 21.0.13 | Three OwnerRegressionTest methods passed with the Gradle Kotlin compiler. Isolated run used annotation, Android model and logging shims. No Room or native engine exercised. |
| Visibility | 1, 3, 2, 5 on the six-path temporary directory, twice with fresh options. |
| Playback | Simulated 2/1200 s save retains position, clears label via start edit, remains unwatched. Manual and completion transitions checked. |
| Batch | 50 distinct keys with preserved progress and successful undo. Stale undo rejected. No process restart tested. |
| Resources | AAPT2 37.0.0 compiled main resources. All seven original hashes match. |
| SDK | Node fake host, deterministic package, nine rejection cases and disposable Ed25519 sign/verify passed. |
| Device | adb devices returned no devices. No UI, APK installation, upgrade, media providers, decoding, vault, TV, casting or recovery verified. |

Run `./gradlew :app:testStandardDebugUnitTest :app:assembleStandardDebug` and `python3 sdk/test_packages.py`. Unit reports go to app/build/reports/tests. Before release repeat the fixture across Folder, Tree, Library and search after restart, test revoked grants, denied access, no stale thumbnails, seek and resume, subtitles, downloads, backup, plugin revocation and 50-item undo. Exercise 320/360/411/600/840 dp, landscape and portrait, 100/130/200% text, Hindi, RTL, D-pad and TalkBack. Record screenshots and traces under QA evidence for the tested SHA.

BackupPolicyTest covers restricted keys, category selection, legacy schemas, unsupported versions and malformed version attributes. Both methods passed in the isolated JVM run.
