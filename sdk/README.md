# Quick Scene developer preview

The desktop CLI targets the v1 Quick Scene contract, and also validates/packs general V2 bundles (`--template bundle`). Use Python 3.11+, Node 22+ and cryptography 46+ for optional detached Ed25519 signatures. From the repository root on Linux run the commands below. On Windows use `py sdk/vqp` instead of `sdk/vqp`.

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

The Android preview recognizes:
- One exact legacy Quick Scene reference bundle by SHA-256 (maps to the built-in Bookmarks action).
- V2 packages (`.vqp`) using `recipe-json` (declarative chapter/bookmark actions; there is no fixed actions-per-bundle cap).
- V2 packages (`.vqp`) using `js-module` executed inside an isolated AndroidX `JavaScriptSandbox` (32 MiB heap, 750 ms timeout, zero ambient filesystem/network/DOM bridge; no fixed package/script size cap). Both `export function onPosition(positionMs) { ... }` and generic `export function onAction(ctx, action) { ... }` are supported across the declared actions (no fixed actions-per-bundle cap), plus `export function onEvent(ctx, event) { ... }` for event subscriptions (below). The entry file may contain helpers and multiple top-level functions/constants alongside the one entry function; `async` functions and `import` statements are rejected with a clear error (single-file entry, everything synchronous). `ctx` is a plain snapshot object (`positionMs`, `durationMs`, `title`, `profile`, `storage`, plus permission-gated snapshots below) and `action` is `{id, slot, title}`; there is no async host API such as `ctx.player.snapshot()` or `ctx.markers.create()`. Return either a short plain string or `JSON.stringify({"type":"toast"|"bookmark","text":"...","commands":[...]})` (a raw returned object is not parsed), with `bookmark` requiring the `markers.write` permission. [samples/quick-scene/main.mjs](samples/quick-scene/main.mjs) is a working example in this exact format. Permissions are enforced deny-by-default in this path (all 22 known permissions; a deny is a clear error result, not a crash): `player.read` + `ui.action` are required to run. Read snapshots appear in `ctx` only when granted (`library.read`, `subtitles.read`, `downloads.read`, `settings.own`, `storage.private`, `files.pick` as `ctx.pickedFile`). Mediated write commands in the result `commands` array are broker-checked and applied by the host: `player.control` (play/pause/seek/speed), `queue.write` (queueAdd/Remove/Move), `markers.write` (bookmark result), `ui.panel` (panel result), `downloads.enqueue` (`downloadEnqueue` with http/https URL validation into the in-app download engine), `subtitles.write` (`subtitleAdd` file/content URI or inline content, `subtitleSelect`), and `ui.theme` (`themeSet` accent/surface hex tokens, contrast-safe, reverted on disable; `themeClear`). Async capabilities enqueue a host confirmation request the user must approve before anything happens: `files.pick` (`filePick`, SAF picker), `files.export` (`fileExport` inline content or a library item to a user-chosen location), `library.edit` (`libraryRename`/`libraryDelete`/`libraryMove`, library items only), and `tools.run` (`toolRun` with a whitelisted in-app tool ID). `events.subscribe` gates `onEvent` entry points: declare a manifest action whose id is the event name (`playback_started`, `playback_paused`, `playback_resumed`, `playback_completed`, `chapter_changed`, `track_changed`) and the host dispatches it automatically — event actions never render as buttons. Action slots render where declared: `player.more` and `player.panel` in the player's More sheet, `player.chapters` in the Chapters sheet. `network.request` is a real mediated bridge: return a `{"op":"network.request","url":...,"method":"GET"|"POST","headers":{...},"body":...}` command and the host executes it (https only, port 443, host must match the manifest `allowedDomains` — exact host or `*.example.com` subdomains, private/loopback targets always refused, redirects re-validated, 10 s total budget, 2 MiB response budget with a `truncated` flag, no app cookies). Declaring `network.request` without a usable `allowedDomains` list makes the bundle non-executable. The outcome arrives as `ctx.networkResult` (`{ok,status,headers,body,truncated,url,finalUrl,method,redirectCount,error}`) on the next invocation. Pack general V2 bundles (any permissions/slots/events/network) with `sdk/vqp pack <dir> --template bundle`; `validate`/`inspect` check them against the same rules the Android host enforces. Manifests may declare `dependencies: [{id, minVersion}]`; a bundle whose dependency is missing, disabled or below `minVersion` is not offered or run.

`theme-json` bundles execute no code, but an eligible one (exactly the
`ui.theme` permission; no actions, contributions, settings or domains; entry
`{"accent": "#RRGGBB", "surface": "#RRGGBB"}` with `surface` optional) applies
its accent/surface colors live in Ondalira while enabled — disabling it,
denying it or Safe Mode restores the stock theme. `sdk/vqp validate` enforces
the same rules as the host; see `samples/theme-sunset/`.

The following formats are **import/validation-only** today (NOT executed in an in-app runtime):
- `lua-restricted` (static safety scan only in Plugins V2; host mpv Lua lives separately in the trusted Developer zone).
- `wasm` (preview contract / manifest validation only; no in-app WASM execution runtime).
- `aidl-companion` (contract only for external signed companion APKs; no DEX loading into the player).

The Node fake host tests model retries and session revocation. They do not certify Android execution.

`samples/typescript-panel/` is a source-only TypeScript reference: its manifest declares a real `metadata-bookmark` action (so the manifest shape is executable), but the shipped `main.ts` uses an async fake-host API (`ctx.player.snapshot()`, `ctx.markers.create()`) that Ondalira does not execute. Before packaging, port the compiled entry to the sync `export function onAction(ctx, action) { ... }` host format described above, as in `samples/quick-scene/main.mjs`.

## Bookmark preset

Quick Scene supports a small declarative JSON format for its bookmark label. Start with [the sample](samples/bookmark-preset/scene.json) and validate against [the schema](samples/bookmark-preset/schema.json). The Android host also requires a non-blank label without control characters Open Settings → Plugins → Quick Scene → Import bookmark preset and review the example before saving. The preset does not enable Quick Scene or add any permission. Export it from the same screen. The pause switch covers Ondalira extensions. Legacy mpv scripts have their own settings.

## Player actions for Android previews

Use Python 3.11+ to create an unsigned local JSON action. No Node installation is necessary for this format.

```sh
python3 sdk/vqp init pause-note.json --template action --id pause-note --title "Mark for later" --label "Review" --operation bookmark
python3 sdk/vqp validate pause-note.json
python3 sdk/vqp inspect pause-note.json
python3 sdk/vqp test pause-note.json --position-ms 72345
```

The test prints “Review 72s”. Transfer the file to your phone and choose Settings → Plugins → Import JSON. Review the action and enable it. Open Chapters during playback. To show elapsed seconds without saving a bookmark use the timestamp operation.

The API 1 object contains exactly api, id, title, label and operation. IDs start with a lowercase ASCII letter followed by lowercase letters, digits or hyphens. All text fields have a 40 UTF-16 unit limit. There is no fixed file size cap. Grants and revisions are local to the installation. Preview 02 supports editing and rolling back one revision. The CLI refuses to overwrite existing files.

## Offline visual editor

Open studio.html in a browser from the extracted project. Edit the ID, button title and timestamp label. Drag the sample time slider and click the preview button. Download JSON saves a local definition. Open JSON reloads an existing definition. No account, web service or JavaScript plugin execution is involved.

Choose Study note, Elapsed time or Scene notebook to start from a recipe. Undo and Redo cover the last 100 changes, including opening another definition. Save checkpoint keeps up to 20 versions in the open page. Select a checkpoint to compare the fields and bookmark permission before restoring. Download each definition you want to keep. Reloading clears this history. Run `node sdk/test_studio.mjs` to check the editor logic.

## Android time formatter · Preview 09

Import [clock.json](samples/actions/clock.json) through Plugins and inspect the complete source. Install disabled and select Run with 42s. Expect “Elapsed · 0 min 42 sec”. Allow once and try it in Chapters. The standalone HTML editor edits all three operations and never executes scripts.

For operation javascript, include a sixth field source containing a function body (no fixed size cap). It receives positionMs and must return one nonblank string of up to 80 UTF-16 units without control or formatting characters. The Android host requires sandbox termination, a 32 MiB isolate heap setting. Evaluation waits up to 750 ms after setup. A playback failure disables the definition and records a reason under Quarantined. Try the sample again after correcting it. The CLI validates the definition without evaluating third-party code.

## Local action packages · Preview 10

Run `python3 sdk/vqp pack sdk/samples/actions/clock.json` to write clock.vqp next to the JSON file. Use `python3 sdk/vqp inspect sdk/samples/actions/clock.vqp --template action` to inspect it. The app exports this same format from an installed card. Use Plugins → Install file. The original Quick Scene bundle has a different entry contract and uses its own card.

An unsigned action package is a ZIP with exactly two uncompressed entries in order and no fixed size cap. The UTF-8 manifest.json contains api 1, id matching the action, entry action.json and sha256 of the exact action.json bytes. No executable host code, grants or history are exported. The digest detects content changes but does not authenticate the publisher. Verify the file hash with the author before installation.

## Signed action catalogs · Preview 11

Use Python 3.11+ and cryptography 46+. Prepare an encrypted RSA publisher key in a private directory outside the checkout. Keep it separate from the Android signing key. For example, on a trusted publisher computer run the following commands from the repository root.

```sh
openssl genpkey -algorithm RSA -aes-256-cbc -pkeyopt rsa_keygen_bits:3072 -out "$HOME/ondalira-publisher.pem"
python3 sdk/vqp pack sdk/samples/actions/clock.json
python3 sdk/catalog.py "$HOME/ondalira-publisher.pem" 1 clock.catalog sdk/samples/actions/clock.vqp
```

Generate the key once and protect a backup. Publish only the resulting catalog on a public GitHub repository without altering bytes or line endings. Share the printed SHA-256 of the DER public key via a separate trusted channel. Plugins → Discover accepts one raw.githubusercontent.com URL and a 64-digit hex fingerprint. No query parameters or redirects are accepted. The app accepts catalogs with any positive number of actions — there is no fixed action-count or catalog size cap in the Android host.Catalogs have no fixed action-count cap. The fingerprint identifies a key and cannot establish the real identity of an unknown publisher.

To update, sign the complete catalog with the same key and a higher positive integer revision. Refresh, tap the changed card, review and re-enable. One previous installed version can be restored. Lower revisions and unsigned replacements are blocked while the signed action remains installed. Fork or export creates an unsigned local copy without the publisher claim. Removing the cache preserves installed actions. Uninstalling an action removes its signer and revision history.
