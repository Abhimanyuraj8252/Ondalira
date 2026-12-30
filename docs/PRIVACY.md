# Privacy review

Hidden media switches affect discovery. They are not a vault. Each needs Android read access. The Quick Scene preview checks a bounded local document digest and only offers a built-in bookmark action. It executes no imported code. Disabling the action retains existing personal bookmarks. The legacy mpv script path is separate and must be treated as trusted code.

Outstanding checks include stale thumbnails, shared storage grants, notifications, history across profiles, backup exclusions, provider request consent and disabled online modules. Do not share playback logs or private media with issue reports.

## Private playback

The local history repository suppresses dot files and descendants of dot directories, including names resolved from local file paths or supported document URIs. It checks readable .nomedia ancestors on an IO dispatcher. Before sending the initial list, the repository removes matching legacy history rows in batches. Showing the file again does not recreate a deleted entry. The operation does not delete media, playback positions or bookmarks.

A provider can omit the real filename or conceal marker files. Renaming files outside the app, provider-only media, cast queues, recent tasks and historical backups can expose other references. This filtering does not supply encrypted storage. Resume records may contain a media identifier and have a separate device sync path. Turn off history sync if identifiers should stay on this device.

Preview 09 adds an opt-in JavaScript formatter separate from Quick Scene. Only elapsed milliseconds are supplied to a fresh AndroidX JavaScript sandbox. The result is shown locally. The definition, previous version and latest failure category remain in plugin preferences. Uninstall the action to remove them. Only test trusted definitions while the runtime is experimental.

The folder inbox stores hashed media identities and mute or snooze deadlines in private preferences. Muting only affects Inbox. The Later list uses current folder visibility. These hashes do not encrypt paths.

Verify and cache or Refresh sends a request to raw.githubusercontent.com for the selected catalog. The server sees the device network address and requested path. There is no automatic refresh. The URL, public key fingerprint and signed payload stay on the device until Remove cache. Installed definitions and signer history are separate. Removing an installed action removes its update history.


## Local LAN sharing

Local Sharing starts a temporary NanoHTTPD server bound to the device's LAN IPv4 address using **unencrypted HTTP** (no TLS). Only use it on trusted private Wi-Fi networks, and confirm the in-app warning before starting a session. To avoid leaking the pairing token in query strings or `Referer` headers, the share URL places the one-time token in the URL fragment (`/#token=...`); the pairing page posts it together with the 6-digit one-time PIN to `POST /pair` (max 5 attempts) in exchange for an `HttpOnly; SameSite=Strict` session cookie (or `Authorization: Bearer` header). Only explicitly selected files are exposed, and stopping/expiring immediately invalidates the session.
