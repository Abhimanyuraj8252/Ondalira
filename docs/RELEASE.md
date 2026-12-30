# Distribution gates

Development APKs are debug-signed and install separately using `io.github.abhimanyuraj8252.ondalira.debug`. Stable ID is `io.github.abhimanyuraj8252.ondalira` (public `v3.5.0` shipped externally at tag commit `b2cb399d5fd5aa70bd94ee903da511e4aee5fa62` with 5 APK assets and cert SHA-256 `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c4720a0f`). Minimum Android 8.0 (26), target 36, compile 37.2. Do not use debug certificates for updates.

Before signing any new release, use the protected `release` environment with owner review and restricted `v*` tags backed by the owner PKCS12 keystore with offline recovery. Never commit a keystore or token.

Require a green exact-SHA check, enforced `:app:lintStandardRelease` (`checkReleaseBuilds = true`, `abortOnError = true`), device QA, dependency notices, SBOM, matching source archive, reproducible checksums and release notes. Verify signed universal and ABI builds with `apksigner` and `aapt2`, re-download published artifacts, compare package, version, signer and digest, then clean-install and upgrade on test devices.

## Automated vs manual release publication

`scripts/release/sign.sh` and `.github/workflows/release-candidate.yml` **hard-pin** the shipped `v3.5.0` certificate SHA-256 (`0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`) and require `versionCode > 30999994` for any release tag newer than `v3.5.0`, guaranteeing **zero key change** and seamless in-place updates for existing users.

`.github/workflows/release-candidate.yml` accepts `tested_run` and an optional guarded `publish_release` boolean input (default `false`):
- When `publish_release` is `false` (default), the workflow signs all 5 APKs, generates `source.tar.gz`, `runtime.cdx.json`, `apk-inventory.json`, and `SHA256SUMS`, and uploads them as the `signed-candidate` artifact for owner review.
- When `publish_release` is `true`, the guarded `publish` job verifies `SHA256SUMS`, re-checks every APK's signer fingerprint against the pinned `v3.5.0` key, and creates a **draft** GitHub Release (`gh release create ... --draft`) attaching the APKs, source archive, SBOM, inventory, checksums, `LICENSE`, and `TRADEMARK.md`. The repository owner must still review release notes, verify the downloaded assets, and click **Publish release** in GitHub (or run `gh release edit <tag> --draft=false`).

To cut `v3.5.1` without breaking updates:
1. Provision the **original** `ondalira-release.p12` (never a new key) into the GitHub `release` environment: `python3 scripts/release/provision.py /absolute/path/ondalira-release.p12 ondalira` (verify fingerprint equals `0c1bd6b744a168ce7da5f224d0ffbd2c37d13a1e17de25e87d7fc4c06c472a0f`).
2. Bump `releaseVersionCode = 310` and `versionName = "3.5.1"` in `app/build.gradle.kts`, push, wait for green `Ondalira Android checks`, tag `v3.5.1`, and dispatch `release-candidate.yml` with `tested_run=<run_id>` and `publish_release=true`.

## One-time signing configuration

On a trusted owner computer with authenticated GitHub CLI, JDK 17 and Python 3, use an existing owner Android PKCS12 keystore. For an entirely new app with no prior signer only, create a new key in a private directory outside this checkout with `keytool -genkeypair -keystore Ondalira.p12 -storetype PKCS12 -alias ondalira -keyalg RSA -keysize 4096 -validity 15000`. Keep two secure offline backups of the keystore and its password. Verify the fingerprint before provisioning.

Run `python3 scripts/release/provision.py /absolute/path/Ondalira.p12 ondalira` with owner administration and environment-secret access. It refuses to overwrite any existing release environment. Recovery from partial setup is manual. Confirm required owner review and the v* tag restriction in GitHub before any tag. The protected candidate workflow can be dispatched after review and merge to the default branch. It accepts an exact tag and the corresponding successful push check run ID. It creates signed artifacts for review only. Artifact access follows the repository visibility. Do not dispatch until all public distribution requirements have been met. SBOM, verified notices, device checks and publication remain outstanding.

## Verified debug artifact

The [9863e28d CI artifacts](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52173232502#artifacts) include direct ARM64 and Universal downloads. Android 8.0 and later. The ARM64 file was downloaded and independently verified as version 3.5.0-2714, version code 30999992, signed with the CI debug certificate. This artifact expires according to Actions retention. Emulator installation was blocked on that run by AVD setup. Release credentials and full acceptance remain pending.

The signed candidate job also emits the resolved Android runtime dependency tree and an APK inventory with a SHA-256 digest for each payload entry. These support dependency and binary review. The license review and complete component SBOM still need to account for bundled native dependencies and their provenance.

## Dependency inventory

Android checks and the candidate pipeline resolve standardReleaseRuntimeClasspath using scripts/release/sbom.init.gradle. The CycloneDX 1.5 file runtime.cdx.json identifies the source commit and selected Gradle components. The candidate pipeline includes it in the signed artifact directory and checksums. It describes the release dependency graph even during debug checks. Inspect apk-inventory.json separately for embedded native libraries and assets. Vendored code, licenses, notices and build tooling still need separate review.
