# Verification ledger

Updated after the remediation pass for `docs/IMPLEMENTATION_AUDIT_AND_FIX_PLAN.md`.

| Check | Observed |
| --- | --- |
| Wrapper | Gradle 9.9.3 wrapper JAR SHA-256 matched the published checksum. Distribution SHA-256 pinned. |
| Branding integrity | `sha256sum -c docs/branding.sha256` passed (7/7 entries OK). |
| JVM unit tests (`:app:testStandardDebugUnitTest`) | **167 tests / 40 suites, 0 failures, 0 errors, 0 skipped** (includes Pass 3 tests for `WatchInboxStore`/`removeKeys`, `PluginStorageBridge` quota/isolation/`onEvent`, and `CommandCatalog` settings entries). |
| Lint release gate (`:app:lintStandardRelease`) | **Passed — 0 errors, 1,109 warnings, 47 hints** (`checkReleaseBuilds = true`, `abortOnError = true`, no lint baseline). `:app:lintVitalStandardRelease` also passed. |
| Release R8 build (`:app:assembleStandardRelease -PtargetAbi=arm64-v8a`) | **Passed** (`app-standard-arm64-v8a-release-unsigned.apk`, **64 MB**, 16 KB `zipalign -c -P 16 4` OK, SHA-256 `11e49c71c0c3895d7860c3005e66a7a1c002847bdaae0e95055a43bc78e23649`). Unsigned — no owner keystore present in this workspace. |
| Kotlin compilation warnings | **0 warnings** on `:app:compileStandardDebugKotlin`, `:app:compileStandardReleaseKotlin`, `:app:compileStandardDebugAndroidTestKotlin`, and `:app:compileStandardDebugUnitTestKotlin`. |
| Localization parity (10 non-English locales: `ar`, `de`, `es`, `fr`, `hi`, `ja`, `pt-rBR`, `ru`, `uk`, `zh-rCN`) | **0 `MissingTranslation` lint errors**; every locale has `3,399` `strings.xml` entries and `82` `ondalira.xml` entries (+16 Watch Inbox Clear strings). |
| Device instrumentation (`:app:connectedStandardDebugAndroidTest` on `10BE4327Y8001Q5`, `V2312`, Android 15 / API 35) | **9/9 passed, 0 failed, 0 skipped** (post-`UiDiagnostics` `DisplayManager` fix): `AuditDeviceRemediationTest` 6/6 (`t01` `0.023s`, `t02_t03` `0.184s`, `t04` `0.037s`, `t06` `1.207s`, `t10_newLabelStatePersistsAcrossDbReopen` `0.118s`, `watchInboxClearHistoryAndSingleRemoveEraseRoomAndPrefs` `0.175s`), `HiddenPlaybackTest` (`0.409s`), `PluginLayoutTest.quickSceneControls` (`36.288s`), `TimeScriptDeviceTest` (`1.351s`). Crash buffer empty and `logcat` free of `UiDiagnostics`/`IllegalAccessException`/`AndroidRuntime` errors. |
| Debug APK packaging (`:app:assembleStandardDebug -PtargetAbi=arm64-v8a`) | **Passed** in 1m 36s with `-Xmx4096m` Gradle heap (`app-standard-arm64-v8a-debug.apk`, 109 MB). Previous stall in audit was caused by default 2 GB heap + building all 4 ABIs simultaneously. |
| SDK & release helper checks | `python3 sdk/test_packages.py` PASS, `node sdk/test_studio.mjs` PASS, `python3 scripts/test-download-queue.py` PASS, `python3 scripts/release/test_sbom.py` PASS. |
| `python3 sdk/test_controls.py` | **Blocked** — `texlua` binary not installed in this environment. |
| Room schema migration | Bumped `OndaliraDatabase` to **v36** (`MIGRATION_35_36`, exported `36.json`) adding `profileId` partitioning to `PlaybackStateEntity`, `RecentlyPlayedEntity`, `PlaylistEntity`, `playback_bookmarks`, and `download_items`. |
| Device smoke (`10BE4327Y8001Q5`, `V2312`, Android 15 / API 35, `arm64-v8a`, 5.5 GiB RAM, 60 Hz) | Installed `io.github.abhimanyuraj8252.ondalira.debug` cleanly (`Success`), 5/5 cold launches `Status: ok`, warm/hot resume `179 ms`, `TOTAL PSS 267.4 MB`, empty crash buffer (`logcat -b crash -d`). |
| Lint release gate | Enforced (`checkReleaseBuilds = true`, `abortOnError = true`, no baseline); see row above. |
| Multi-device / R8 launch / soak / fault injection | **Open** — no owner-signed R8 release APK benchmark (avoiding overwriting installed `io.github.abhimanyuraj8252.ondalira`), no 2–3 GB low-end phone, TV, or foldable attached; 10k/50k library, 100 rotations, 50 PiP cycles, 2h playback, 5h mixed soak, and Android device fault-injection runs remain open. |
| Git provenance | Workspace snapshot contains no `.git` directory; tag/commit provenance must be verified from the git checkout. |

Run `ANDROID_HOME=/home/abhimanyu/Android/Sdk ./gradlew '-Dorg.gradle.jvmargs=-Xmx4096m -Xms512m -XX:ReservedCodeCacheSize=256m -Dfile.encoding=UTF-8' :app:testStandardDebugUnitTest :app:assembleStandardDebug -PtargetAbi=arm64-v8a --max-workers=2` and `python3 sdk/test_packages.py`. Unit reports go to `app/build/reports/tests`. Before release repeat the fixture across Folder, Tree, Library and search after restart, test revoked grants, denied access, no stale thumbnails, seek and resume, subtitles, downloads, backup, plugin revocation and 50-item undo. Exercise 320/360/411/600/840 dp, landscape and portrait, 100/130/200% text, Hindi, RTL, D-pad and TalkBack. Record screenshots and traces under QA evidence for the tested SHA.

Recreate the silent 55-clip media fixture with `python3 scripts/qa/media-fixture.py QA-Fixture.zip`. It requires FFmpeg with libx264. Extract dot-prefixed paths intact. Use an otherwise empty library when checking the 1/3/2/5 counts. Test BatchFixture separately.
