# Android AIDL Companion Sample

Separate companion APK contract for deep Android integrations without loading external DEX or native `.so` code into the Ondalira media process.

1. Expose a bound `Service` returning `IMediaCompanion.Stub`.
2. Host verifies caller package name and signing certificate SHA-256 before pairing.
3. All bookmark/playback requests flow through typed AIDL methods and can be revoked anytime from Settings -> Plugins.
