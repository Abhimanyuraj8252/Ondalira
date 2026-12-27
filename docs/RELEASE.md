# Distribution gates

Development APKs are debug-signed and install separately using io.github.abhimanyuraj8252.ondalira.debug. Stable ID proposed as io.github.abhimanyuraj8252.ondalira. Minimum Android 8.0 (26), target 36, compile 37.2. Do not use debug certificates for updates.

Before signing, create the protected release environment with owner review and restricted tags. Use an owner-backed keystore with offline recovery. GitHub denied this integration access to create environments and to read the repository secret public key. No stable key was generated or uploaded. Never commit a keystore or token.

Require a green exact-SHA check, device QA, dependency notices, SBOM, matching source archive, reproducible checksums and release notes. Verify signed universal and ABI builds with apksigner and aapt2, re-download published artifacts, compare package, version, signer and digest, then clean-install and upgrade on test devices. No stable release authorized by these checks yet.
