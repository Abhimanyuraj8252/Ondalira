# Distribution gates

Development APKs are debug-signed and install separately using io.github.abhimanyuraj8252.ondalira.debug. Stable ID proposed as io.github.abhimanyuraj8252.ondalira. Minimum Android 8.0 (26), target 36, compile 37.2. Do not use debug certificates for updates.

Before signing, create the protected release environment with owner review and restricted tags. Use an owner-backed keystore with offline recovery. GitHub denied this integration access to create environments and to read the repository secret public key. No stable key was generated or uploaded. Never commit a keystore or token.

Require a green exact-SHA check, device QA, dependency notices, SBOM, matching source archive, reproducible checksums and release notes. Verify signed universal and ABI builds with apksigner and aapt2, re-download published artifacts, compare package, version, signer and digest, then clean-install and upgrade on test devices. No stable release authorized by these checks yet.

## One-time signing configuration

On a trusted owner computer with authenticated GitHub CLI, JDK 17 and Python 3, use an existing owner Android PKCS12 keystore. For an entirely new app with no prior signer only, create a new key in a private directory outside this checkout with `keytool -genkeypair -keystore Ondalira.p12 -storetype PKCS12 -alias ondalira -keyalg RSA -keysize 4096 -validity 15000`. Keep two secure offline backups of the keystore and its password. Verify the fingerprint before provisioning.

Run `python3 scripts/release/provision.py /absolute/path/Ondalira.p12 ondalira` with owner administration and environment-secret access. It refuses to overwrite any existing release environment. Recovery from partial setup is manual. Confirm required owner review and the v* tag restriction in GitHub before any tag. The protected candidate workflow can be dispatched after review and merge to the default branch. It accepts an exact tag and the corresponding successful push check run ID. It creates signed artifacts for review only. Artifact access follows the repository visibility. Do not dispatch until all public distribution requirements have been met. SBOM, verified notices, device checks and publication remain outstanding.

## Verified debug artifact

The [9863e28d CI artifacts](https://github.com/Abhimanyuraj8252/Ondalira/actions/runs/52173232502#artifacts) include direct ARM64 and Universal downloads. Android 8.0 and later. The ARM64 file was downloaded and independently verified as version 3.5.0-2714, version code 30999992, signed with the CI debug certificate. This artifact expires according to Actions retention. Emulator installation was blocked on that run by AVD setup. Release credentials and full acceptance remain pending.

The signed candidate job also emits the resolved Android runtime dependency tree and an APK inventory with a SHA-256 digest for each payload entry. These support dependency and binary review. The license review and complete component SBOM still need to account for bundled native dependencies and their provenance.

## Dependency inventory

Android checks and the candidate pipeline resolve standardReleaseRuntimeClasspath using scripts/release/sbom.init.gradle. The CycloneDX 1.5 file runtime.cdx.json identifies the source commit and selected Gradle components. The candidate pipeline includes it in the signed artifact directory and checksums. It describes the release dependency graph even during debug checks. Inspect apk-inventory.json separately for embedded native libraries and assets. Vendored code, licenses, notices and build tooling still need separate review.
