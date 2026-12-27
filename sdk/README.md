# Quick Scene developer preview

The desktop CLI targets the v1 Quick Scene contract. Use Python 3.11+, Node 22+ and cryptography 46+ for optional detached Ed25519 signatures. From the repository root on Linux run the commands below. On Windows use `py sdk/vqp` instead of `sdk/vqp`.

```sh
sdk/vqp init quick-scene --template js
sdk/vqp validate quick-scene
sdk/vqp test quick-scene
sdk/vqp pack quick-scene
sdk/vqp inspect quick-scene/dev.ondalira.samples.quickscene.vqp
sdk/vqp sign quick-scene/dev.ondalira.samples.quickscene.vqp --key private.pem
sdk/vqp verify quick-scene/dev.ondalira.samples.quickscene.vqp --key public.pem
```

Only run test on your own trusted projects. It runs local Node code with your account privileges. Validation and inspection never execute the module. Pack writes the two root files in fixed order without compression. Signatures cover the sorted JSON dictionary of file SHA-256 values and are stored beside the bundle. Keep private signing material outside the repository.

The Android preview recognizes one exact reference bundle by SHA-256 and maps it to a native Bookmarks action. Select Settings → Plugins, install the sample and grant access. Disable to revoke, or uninstall to retain only your own bookmarks. Arbitrary JS, catalogs and third-party packages remain unavailable pending isolated runtime tests. The Node fake host tests model retries and session revocation. They do not certify Android execution.
