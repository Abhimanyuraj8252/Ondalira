# Performance gates

## Measured baseline (2026-12-30, debug build — NOT release sign-off)

- **Device:** `V2312` (`10BE4327Y8001Q5`), mid-range phone class
- **OS:** Android 15 (API 35), `arm64-v8a`
- **RAM:** 5,755,224 kB (~5.5 GiB)
- **Display:** 1080×2408 @ 60.0 Hz
- **Thermal / Battery at capture:** 30.8°C, 41%
- **Build under test:** `io.github.abhimanyuraj8252.ondalira.debug` (`app-standard-arm64-v8a-debug.apk`, 109 MB, **unminified debug — no R8**)
- **Fixture:** Default fresh app library (not 10k/50k fixture)

| Metric | Samples | Measured | Gate | Status |
| --- | --- | --- | --- | --- |
| Cold launch (`am start -W`, `TotalTime`) | 5 | `7116 ms`, `5860 ms`, `5425 ms`, `3395 ms`, `2804 ms` (steady-state run 5: `2804 ms`, p95: `7116 ms`) | p95 < 3000 ms (release build) | Debug unminified; re-measure on R8 release APK |
| Hot resume (`am start -W`, `LaunchState: HOT`) | 1 | `179 ms` (`WaitTime: 183 ms`) | p95 < 200 ms warm A–Z | Single sample only; full warm A–Z fixture open |
| Initial render frame jank (`gfxinfo`, startup) | 35 frames | 10 janky (`28.57%`), p50 `36 ms`, p90 `700 ms`, p95 `2100 ms` | < 5% missed frames (release) | Unminified debug startup frames only |
| Process memory (`dumpsys meminfo`) | 1 | `TOTAL PSS: 267.4 MB`, `RSS: 406.4 MB`, `Swap PSS: 0.7 MB` | Record & track | Baseline recorded |
| Crash buffer (`logcat -b crash -d`) | 6 launches | 0 crashes | 0 crashes | Pass |

## Release R8 APK artifact size (Pass 2, 2026-12-30 — NOT installed over owner app)

- **Artifact:** `app/build/outputs/apk/standard/release/app-standard-arm64-v8a-release-unsigned.apk`
- **Size:** `64 MB` (R8 minified + resource shrinking, vs `109 MB` unminified debug APK)
- **Alignment:** `zipalign -c -P 16 4` — `OK` (16 KB page-size aligned)
- **SHA-256:** `f83db84ef6e3c45ff89615c52e6d39c99b537bac31d30301aa51514576c7b9b6`
- **On-device R8 launch timing:** Not measured — APK is unsigned and shares `applicationId` (`io.github.abhimanyuraj8252.ondalira`) with the owner's installed signed release app; no fake signing key was created and the owner's app was not overwritten.

## Open hardware / soak gates (excluded from this run — not available locally)

- **Low-end (2–3 GB RAM) phone class:** No device attached.
- **Android TV / D-pad class:** No device attached.
- **Foldable / large tablet class:** No device attached.
- **Release (R8) cold launch p95, warm A–Z p95, and scroll missed-frame % on 10k and 50k file libraries:** Not yet measured.
- **Endurance:** 100 rotations, 50 PiP cycles, 2-hour local playback, and 5-hour mixed thermal soak remain open.
