# Ondalira Plugin System — complete guide & extension-point catalog

## Vision: VS Code-level extensibility for a media player

Like VS Code extensions turn an editor into anything, Ondalira extensions
turn the player into anything the community imagines: reshape the UI at
stable extension points across the app (Home, Settings, Profile, Tools,
Downloads, Playlists, Recents, Plugins, player sheets), add new functions,
features and tools, react to playback events, call host commands, fetch
network data, apply your own theme colors, and keep private state — with
full control over your element's type, text and colors. Build it three
ways: **no-code** in the Plugin Studio (live preview, conditions, colors),
**low-code** by editing the generated JavaScript, or **code** from scratch
with the desktop SDK. Developer Mode's tap-to-identify inspector shows the
extension-point ID of any element in the app, so you always know exactly
where your feature will land. Power is real but brokered: every capability
is a declared permission the user grants, the JS sandbox has no ambient
filesystem/network, and a broken plugin is quarantined instead of crashing
the player.

Ondalira plugins are V2 bundles (`.vqp`): a `manifest.json` plus an entry
module. `js-module` (sandboxed JavaScript) and `recipe-json` execute;
`lua-restricted`, `theme-json` and `wasm` are import/validation only and are
badged **"Import only — will not run"** in the app. Legacy mpv Lua/JS scripts
run only in the separate Developer trust zone.

## Build a plugin

1. **No-code / low-code / code (in app):** Settings → Plugins → **Plugin
   Studio**. Pick an extension point, element type (button, text, toggle,
   slider), your colors, a function (toast, bookmark, play/pause, seek,
   speed, panel, theme, network fetch) and an optional condition. The Studio
   generates a real bundle and installs it disabled; review its permissions
   in Plugins and enable it.
2. **Developer Mode inspector:** turn on **Developer Mode** in Settings. A
   side tool appears; tap it, then tap any highlighted element anywhere in
   the app to get its extension-point ID — copy it, or create a plugin right
   there in the Studio.
3. **Desktop SDK:** `sdk/vqp` validates/packs Quick Scene and general V2
   bundles (`--template bundle`) against the same rules the app enforces.
   See [`../sdk/README.md`](../sdk/README.md).

## Manifest essentials

- `actions[]`: `{id, slot, title}` — button in a player slot
  (`player.more`, `player.chapters`, `player.panel`), or an event
  subscription when `id` is an event name (below).
- `contributions[]`: `{point, type, title, text, actionId, colorHex,
  backgroundHex}` — your dynamic UI element at any UI point, rendered with
  your colors. Toggle/slider values reach your JS via `ctx.storage`
  (key `ui_<point>_<actionId>`, needs `storage.private`).
- `permissions[]`: deny-by-default; declare only what you use. All 20 are
  enforced with real host capabilities.
- `allowedDomains[]`: required for `network.request` (https only, exact
  host or `*.example.com`; result arrives as `ctx.networkResult`).
- Entry: one sync `export function onAction(ctx, action)`,
  `onPosition(positionMs)`, or `onEvent(ctx, event)`. Helpers in the same
  file are allowed; `async`/`import` are not. Return a short string or
  `JSON.stringify({type, text, commands, storageSet, panelLines})`.

## Extension-point catalog (complete)

This is the same list as the in-app catalog (Settings → Plugins → All
Extension IDs), generated from the single source of truth in code
(`ExtensionPointRegistry`). UI points render your element; player slots
render action buttons; events dispatch `onEvent` automatically; commands
are returned in the JS result `commands` array; capabilities are
permission-gated `ctx` snapshots/results.

| ID | Kind | Where | What |
| --- | --- | --- | --- |
| `home.top` | UI_POINT | Home / folder list, below the top bar | Home top |
| `settings.top` | UI_POINT | Settings screen, below the Plugins banner | Settings top |
| `profile.top` | UI_POINT | Profile screen, top section | Profile top |
| `tools.top` | UI_POINT | Tools hub screen, top section | Tools top |
| `plugins.top` | UI_POINT | Plugins screen, top section | Plugins top |
| `downloads.top` | UI_POINT | Downloads screen, top section | Downloads top |
| `playlists.top` | UI_POINT | Playlists screen, top section | Playlists top |
| `recents.top` | UI_POINT | Recently played screen, top section | Recents top |
| `player.more` | ACTION_SLOT | Player → More sheet | Player More sheet |
| `player.chapters` | ACTION_SLOT | Player → Chapters sheet | Player Chapters sheet |
| `player.panel` | ACTION_SLOT | Player → More sheet panel surface | Player panel |
| `playback_started` | EVENT | Player session | Playback started |
| `playback_paused` | EVENT | Player session | Playback paused |
| `playback_resumed` | EVENT | Player session | Playback resumed |
| `playback_completed` | EVENT | Player session | Playback completed |
| `chapter_changed` | EVENT | Player session | Chapter changed |
| `track_changed` | EVENT | Player session | Track changed |
| `command.play` | COMMAND | Player | Play |
| `command.pause` | COMMAND | Player | Pause |
| `command.togglePause` | COMMAND | Player | Toggle pause |
| `command.seekTo` | COMMAND | Player | Seek to |
| `command.seekBy` | COMMAND | Player | Seek by |
| `command.setSpeed` | COMMAND | Player | Set speed |
| `command.queueAdd` | COMMAND | Player queue | Queue add |
| `command.queueRemove` | COMMAND | Player queue | Queue remove |
| `command.queueMove` | COMMAND | Player queue | Queue move |
| `command.downloadEnqueue` | COMMAND | Downloads | Download enqueue |
| `command.subtitleAdd` | COMMAND | Player subtitles | Subtitle add |
| `command.subtitleSelect` | COMMAND | Player subtitles | Subtitle select |
| `command.filePick` | COMMAND | System picker | File pick |
| `command.fileExport` | COMMAND | System picker | File export |
| `command.libraryRename` | COMMAND | Library | Library rename |
| `command.libraryDelete` | COMMAND | Library | Library delete |
| `command.libraryMove` | COMMAND | Library | Library move |
| `command.themeSet` | COMMAND | App theme | Theme set |
| `command.themeClear` | COMMAND | App theme | Theme clear |
| `command.toolRun` | COMMAND | Tools hub | Tool run |
| `command.network.request` | COMMAND | Network | Network request |
| `ctx.player` | CAPABILITY | JS ctx | Player snapshot |
| `ctx.queue` | CAPABILITY | JS ctx | Queue snapshot |
| `ctx.library` | CAPABILITY | JS ctx | Library snapshot |
| `ctx.subtitles` | CAPABILITY | JS ctx | Subtitles snapshot |
| `ctx.downloads` | CAPABILITY | JS ctx | Downloads snapshot |
| `ctx.storage` | CAPABILITY | JS ctx | Private storage |
| `ctx.settings` | CAPABILITY | JS ctx + Plugins UI | Own settings |
| `ctx.networkResult` | CAPABILITY | JS ctx | Network result |
| `ctx.pickedFile` | CAPABILITY | JS ctx | Picked file |
| `result.bookmark` | CAPABILITY | Player | Bookmark result |
| `result.panel` | CAPABILITY | Player More sheet | Panel result |
| `result.toast` | CAPABILITY | App | Toast result |
