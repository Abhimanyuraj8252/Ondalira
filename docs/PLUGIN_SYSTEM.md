# Ondalira Plugin System — complete developer guide & extension-point catalog

## Vision: a true extension platform for a media player

Ondalira extensions turn the player into anything the community
imagines: reshape the UI at
stable extension points across the app (Home, Settings, Profile, Tools,
Downloads, Playlists, Recents, Plugins, player sheets), add new functions,
features and tools, react to playback events, call host commands, fetch
network data, apply your own theme colors, and keep private state — with
full control over your element's type, text and colors. Build it three
ways: **no-code** in the Plugin Studio (live preview, conditions, colors),
**low-code** by editing the generated JavaScript, or **code** from scratch
with the desktop SDK. Developer Mode's tap-to-identify inspector shows the
extension-point ID of any tagged element in the app, so you always know
exactly where your feature will land. Power is real but brokered: every
capability is a declared permission the user grants, the JS sandbox has no
ambient filesystem/network, and a broken plugin is quarantined instead of
crashing the player.

This guide describes what the app **actually executes today**. Where a
format is import/validation-only, it says so plainly (see
[Limitations](#limitations--read-before-you-build)).

## The model in one page

A plugin is a **V2 bundle** (`.vqp`, a ZIP): a root `manifest.json` plus an
entry module, and optionally extra asset files. The manifest declares who
you are, which runtime you use, which permissions you need, and where you
appear. The host renders your UI, dispatches events to you, and applies the
commands you return — your code never gets raw Android/mpv internals.

Every stable ID you can target lives in one registry in code
(`ExtensionPointRegistry`,
`app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/ExtensionPoints.kt`).
The in-app catalog (Settings → Plugins → All Extension IDs), the Developer
Mode inspector, the Plugin Studio point picker and the
[catalog tables below](#extension-point-catalog-complete) all mirror that
registry. An ID exists only when a real host surface renders or dispatches
it — there are no catalog-only IDs.

There are five kinds of ID:

| Kind | Count | How you use it |
| --- | --- | --- |
| `UI_POINT` | 29 | Manifest `contributions[]` renders your designed UI (14 component types, layouts, full-screen page/tool) at that screen location, in your colors. |
| `ACTION_SLOT` | 3 | Manifest `actions[]` renders a button in a player sheet; also accepts `contributions[]`. |
| `EVENT` | 6 | Manifest action whose `id` is the event name + `events.subscribe`; the host calls your `onEvent(ctx, event)` automatically. Event actions never render as buttons. |
| `COMMAND` | 21 | Returned in your JS result `commands[]` array; the host validates, broker-checks and applies each one. |
| `CAPABILITY` | 12 | Permission-gated `ctx` snapshots/results, or a result `type` you return (`toast` / `bookmark` / `panel`). |

## Runtimes: what executes, what does not

| Runtime | Executes? | Notes |
| --- | --- | --- |
| `js-module` | **Yes** | Isolated AndroidX JavaScriptSandbox. Entry exports one sync function: `onAction(ctx, action)`, `onPosition(positionMs)` or `onEvent(ctx, event)`. Helpers/constants in the same file are fine; `async` and `import` are rejected (single-file entry). 32 MiB isolate heap, 750 ms evaluation budget, 1 MiB return budget, no ambient filesystem/network/DOM. |
| `recipe-json` | **Yes** | Declarative chapter/bookmark recipe (1–4 actions) rendered in Chapters. Permissions must be exactly `player.read` + `ui.action` + `markers.write`. |
| `lua-restricted` | **No — import/static-check only** | Badged **"Import only — will not run"** in the app. Host mpv Lua runs only in the separate trusted Developer zone (legacy scripts, below). |
| `theme-json` | **No code — theme applies live** | Declarative full-theme tokens (colors, corner radius, font, icon pack). Executes no code, renders no UI, receives no events. An eligible bundle (below) applies its colors across the app while enabled with a granting scope; disable/deny/uninstall/Safe Mode restores the stock theme. |
| `wasm` | **No — import/validation only** | Manifest validated only; there is **no in-app WASM execution runtime** today. |
| `aidl-companion` | **Contract only** | External signed companion-APK contract; not accepted as a bundle `runtime`, and DEX/JAR is never loaded into the player. |

Executable bundles (`js-module`, `recipe-json`) must declare at least one
action, and `player.read` + `ui.action` are required to run. A bundle that
fails these rules imports but is not offered/executed.

### Theme bundles (`theme-json`) — colors that apply live

A theme bundle is declarative only. To be activatable it must declare
**exactly** the `ui.theme` permission and no actions, contributions,
settings or `allowedDomains` (dependencies are allowed). Its entry is a
strict token document (≤ 64 KiB), validated for real at import — unknown
keys and malformed hex refuse the import instead of half-applying:

```json
{ "accent": "#FF6B35", "surface": "#1A120B", "background": "#120B06",
  "onSurface": "#FFF3E8", "primary": "#FF8A50", "secondary": "#FFC46B",
  "error": "#FF6B6B", "cornerRadiusDp": 20,
  "fontAsset": "fonts/main.ttf",
  "iconPack": { "home": "icons/home.png", "music": "icons/music.png" } }
```

Every token is optional individually (at least one must be set); colors are
`#RRGGBB` or `#AARRGGBB` (`accentHex`/`surfaceHex` etc. are accepted
aliases, one spelling per token). `cornerRadiusDp` is 0–48. `fontAsset` is a
package-relative `.ttf`/`.otf` (≤ 8 MiB, magic-validated, applied as the app
font while the theme is live). `iconPack` maps known icon names (`home`,
`music`, `tools`, `network`, `profile`, `library`, `lyrics`, `play`,
`pause`, `next`, `previous`, `search`, `settings`, `download`, `playlist`,
`heart`, `more`) to package-relative `.png`/`.webp`/`.svg` assets; stock
navigation-tab icons and plugin-tab icons use the pack when present (SVG
assets are validated but not rendered yet — raster icons render, SVG falls
back to the stock icon). Font/icon assets must exist in the package and are
magic-validated when the theme applies; a bad asset fails the whole theme
instead of half-applying. Colors are derived contrast-safely by the host
theme, and the manager warns when `onSurface` text would be unreadable. Enable the bundle with a granting scope (**While enabled** /
**Always** — **Allow once** is not offered, a theme has no single run) and
the colors apply live everywhere. Disable it, choose **Deny**, revoke `ui.theme`, uninstall
it, roll it back, disable one of its dependencies, or turn on Safe Mode and
the stock theme returns immediately. Only **one** plugin theme can be live
at a time: enabling another theme (or a js-module `themeSet`) replaces the
current one, and disabling the live theme restores stock colors — a
previous plugin theme is not brought back automatically. The manager flags
multiple enabled themes as a conflict and names the one actually applied.
A working sample lives in `sdk/samples/theme-sunset/`; `sdk/vqp validate`
enforces the same rules. A theme bundle that breaks the eligibility rules
still imports (if its entry parses) but is badged import-only with the exact
reason shown in its details.

Legacy formats keep working in their own lanes: API 1 JSON actions, Quick
Scene bundles, bookmark presets, and legacy mpv `.lua`/`.js`/`.mjs` scripts
in the trusted Developer zone. They are documented in
[`../sdk/README.md`](../sdk/README.md); this guide covers the V2 platform.

## Build a plugin

### 1. No-code (Plugin Studio, on the phone)

Settings → Plugins → **Plugin Studio**:

1. Pick **No-code** mode.
2. Give the plugin a name and an ID (`dev.you.my-plugin` style: lowercase
   letters/digits/dots).
3. Choose **where it appears**: a UI element at any UI point / player slot
   (or tap **Browse all IDs** for the full catalog), or **On event** and
   pick a playback event instead.
4. Pick the element type — **button, text, toggle, slider, card, list, dialog,
   input, progress, divider, row, column, grid or page** — its title,
   optional text, and your text/background colors (`#RRGGBB`). For
   card/dialog/row/column/grid/**page**, use the child-element builder to
   design your own layout or full-screen page/tool from child elements
   (button/text/toggle/slider/input/progress/divider) without code.
5. Pick **what it does**: Show message, Save bookmark, Play / pause,
   Seek +10s, Seek −10s, Cycle speed, Show panel, Apply my colors as
   theme, or Fetch URL (network).
6. Optionally add a **condition**: Always, Position after/before (seconds),
   Title contains, or Only when toggle/slider value is on/high.
7. Check the **live preview**, then **Build & install plugin**. The Studio
   generates a real manifest + `js-module` entry, packs a `.vqp` and
   installs it through the same path as imported bundles — **disabled,
   grant scope Deny**. Nothing runs until you review and enable it.

### 2. Low-code (edit the generated JavaScript)

Same Studio, **Low-code** mode: start from the no-code choices, then edit
the generated entry source directly (the Studio shows a generated-code
preview). You keep the manifest, contributions and permissions the
generator derived, and take over the logic. The entry must stay one sync
`export function onAction(ctx, action)` (or `onEvent`) — see
[Entry points](#entry-points-ctx-and-results).

### 3. Code (from scratch, desktop SDK or by hand)

**Code** mode in the Studio writes the entry from scratch on-device. On a
desktop, the zero-dependency CLI in `sdk/` validates and packs general V2
bundles against the same rules the app enforces:

```sh
sdk/vqp init my-plugin --template bundle     # scaffold manifest + entry
sdk/vqp validate my-plugin                   # same checks as the host
sdk/vqp pack my-plugin --template bundle     # writes the .vqp
sdk/vqp inspect my-plugin/<id>.vqp
```

(Windows: `py sdk/vqp …`.) Working samples live in `sdk/samples/` —
`samples/quick-scene/` is a complete executable `js-module` bundle in the
exact host format. Full CLI contract: [`../sdk/README.md`](../sdk/README.md).

By hand, a bundle is just a ZIP (`.vqp` or `.zip`) with `manifest.json` at
the root, the entry file named in the manifest, and any asset files.
Executable binary payloads (`.so`, `.dex`, `.apk`, `.jar`, `.exe`, `.sh`)
are rejected, as are unsafe/duplicate/case-colliding paths. There is **no
fixed package or script size cap**; the only size guard is an adaptive
decompression-abuse budget (unpacked size may not exceed
max(64 MiB, 100× compressed size)).

### Install, review, enable

Settings → Plugins (Installed / Discover / Developer / Recovery tabs):

- **Import** a `.vqp`/`.zip` file, a JSON action, or a legacy script; or
  import from a clean HTTPS `raw.githubusercontent.com` URL
  (`.vqp`/`.json`/`.lua`/`.js`/`.mjs`, no query/fragment/redirects).
- Every import is inspected first (manifest validated, entry
  sandbox-scanned; nothing executes during inspection) and shown for
  review. It installs **disabled** with grant scope **Deny**.
- Review the declared permissions, then **enable** it and choose a grant
  scope: **Allow once** (runs once, then back to disabled/Deny),
  **While enabled**, or **Always**. Deny never authorizes execution.
- A plugin whose dependency is missing, disabled or below its declared
  `minVersion` is not offered or run. Enabling is refused when the catalog
  is inconsistent (duplicate IDs, bad versions, dependency cycles, …).
  The manager surfaces this instead of leaving you to guess: installed cards
  badge blocked/failing/quarantined plugins, each plugin's details list its
  dependencies with ready/missing/disabled/too-old state plus the plugins
  that depend on it, and Recovery shows a health summary (active / blocked
  / quarantined / import-only), every dependency problem with failure counts
  before quarantine, the safe enable order, and any dependency cycle.
- **Disable** removes its UI contributions and stops its events/commands;
  a theme it applied reverts immediately. **Uninstall** removes the
  package, optionally with its private data.
- **Safe Mode** (Recovery tab) pauses all V2 bundles at once, independent
  of any plugin UI; exiting resumes the exact previous enabled/grant state.
  **Restore Stock UI** (same tab, confirmation required) goes further: every
  bundle is disabled, grants reset to Deny, live plugin theme colors are
  deleted and Safe Mode engages. Packages, settings and private data are
  kept; each plugin must be re-allowed explicitly afterwards.
- A plugin that throws repeatedly is quarantined: after 3 failures it is
  disabled and its grant reset to Deny, with the last error shown on its
  card. Permission denies are clear error results, never crashes, and do
  not count as failures.

## Manifest format

`manifest.json` at the bundle root. Unknown keys are ignored; everything
below is validated on import.

| Field | Type | Required | Rules |
| --- | --- | --- | --- |
| `schemaVersion` | int | no (default `1`) | Must be `1`. |
| `id` | string | **yes** | `^[a-z][a-z0-9._-]{2,79}$` — namespaced, e.g. `dev.you.my-plugin`. Unique per installed catalog. |
| `name` | string | **yes** | 1–120 characters. |
| `version` | string | no (default `1.0.0`) | Semantic `major.minor.patch` (suffix allowed). |
| `author` | string | no | Free text. |
| `description` | string | no | Free text. |
| `hostApi` | `{min, max}` | no (default `1..1`) | Range must include the host API level (currently **1**), or import is refused. |
| `runtime` | string | no (default `js-module`) | One of `js-module`, `recipe-json`, `lua-restricted`, `theme-json`, `wasm` (see runtimes table — only the first two execute code; `theme-json` applies colors live). |
| `entry` | string | **yes** | Safe relative path of the entry file inside the bundle; must exist in the archive. |
| `permissions` | string[] | no | Only the [22 known permissions](#permissions-22-all-enforced); unknown names refuse import. Declare only what you use. |
| `allowedDomains` | string[] | for network | Required (and must be usable) when `network.request` is declared; declaring domains without the permission also makes the bundle non-executable. Exact host or `*.example.com`. |
| `actions` | object[] | for execution | `{id, slot, title}`. `slot` ∈ `player.more`, `player.chapters`, `player.panel`; `title` non-blank, ≤ 40 chars; IDs unique in the bundle. An action whose `id` is an event name is an event subscription, not a button. |
| `dependencies` | object[] | no | `[{id, minVersion}]` — other plugins that must be installed (and enabled) first. No self-dependency, no duplicates, `minVersion` semver or blank. |
| `settings` | object[] | no | `[{key, title, type, defaultValue}]`, `type` ∈ `boolean`/`string`/`number`, key `^[A-Za-z0-9_.-]{1,64}$`, unique keys. Requires the `settings.own` permission. The host renders these in Plugins UI and passes values as `ctx.settings`. |
| `contributions` | object[] | no | Dynamic UI elements; see below. |
| `screenReplacements` | object[] | no | `[{screen, pageId, priority}]` — replace a stock screen with a top-level `page` contribution. Requires `ui.screen` + `ui.action`; see below. |
| `navTabs` | object[] | no | `[{id, label, iconAsset, order, pageId}]` — bottom-navigation tab showing a top-level `page` contribution. Requires `ui.navTab` + `ui.action`; see below. |

### `contributions[]` — your UI element at an extension point

```json
{
  "point": "home.top",
  "type": "button",
  "title": "My button",
  "text": "Optional supporting text",
  "actionId": "my-action",
  "colorHex": "#22D3EE",
  "backgroundHex": "#101828",
  "minValue": 0,
  "maxValue": 100,
  "initialValue": 0
}
```

- `point` must be a `UI_POINT` or `ACTION_SLOT` ID from the catalog.
- `type` ∈ `button`, `text`, `toggle`, `slider`, `card`, `list`, `dialog`,
  `input`, `progress`, `divider`, `row`, `column`, `grid`, `page`.
  Interactive types (`button`, `toggle`, `slider`, `list`, `dialog`,
  `input`) must name a declared manifest action in `actionId`;
  tapping/toggling/sliding/submitting runs that action through the same
  broker-checked path as player buttons. No plugin code runs during
  rendering — the host renders every element natively.
- **Design your own UI**: `card`, `dialog`, `row`, `column`, `grid` and
  `page` are containers holding nested `children` (same shape, same
  `point`, depth ≤ 5, ≤ 24 children each). `row` lays children out
  horizontally, `grid` in `columns` (1–4) columns, `column` vertically.
  **`page` is your own full-screen page/tool**: it renders an entry button
  at its point and opens a full-screen surface with your title, `items`
  lines and designed children; a host **Close** button always returns to
  the app. `page`/`dialog` are top-level only (never nested).
- `input` is a text field + submit button (`confirmLabel` = button label,
  `placeholder` = hint, `text` = initial value). `progress` shows
  `initialValue` within `minValue`..`maxValue`. `divider` is a separator
  line. Pure-layout types (`row`/`column`/`grid`/`divider`) may omit
  `title`; a non-blank container title renders as a section heading.
- `title` ≤ 60 chars; `text` ≤ 500 chars; `items` ≤ 50 rows of ≤ 120
  chars (`list` needs at least one; `card`/`dialog`/`page` show them as
  bullet lines).
- Style fields (all optional, bounded): `colorHex` / `backgroundHex`
  (`#RRGGBB` or `#AARRGGBB`; empty = theme default), `cornerRadiusDp`
  (0–48), `paddingDp` (0–48), `spacingDp` (0–48, gap between children),
  `columns` (grid, 1–4), `align` (`start`/`center`/`end`), `visibility`
  (`always`/`playing`/`paused`/`hasMedia`/`noMedia`, evaluated host-side
  against live playback state), `id` (stable per-plugin ID for user
  pin/move/reorder/hide overrides).
- Sliders and progress need `minValue < maxValue` (finite numbers).
- Toggle/slider/list/input values persist host-side and are written to
  your private storage before the run under key `ui_<point>_<actionId>`
  (needs `storage.private`), so your JS reads the current value from
  `ctx.storage`.

- **Live binding (`bind`, text/progress only).** Instead of static text, a
  `text` element can show real playback data the host updates itself:
  `media.title` (now-playing title), `playback.state`
  (Playing/Paused/No media), `playback.position` (`12:34 / 45:00`) or
  `playback.percent` (`42%`). A `progress` element with
  `bind: "playback.position"` follows the real playback position as its
  bar fraction. No plugin code runs for binding; position-bound elements
  refresh once a second while visible. In Plugin Studio this is the
  **Live data** picker on text/progress elements.


A bundle with an invalid contribution (unknown point, bad color, dangling
`actionId`, …) imports but is not executable.

### Example manifest

```json
{
  "schemaVersion": 1,
  "id": "dev.you.skip-intro",
  "name": "Skip Intro",
  "version": "1.0.0",
  "author": "You",
  "description": "One-tap +85s skip from Home and the player.",
  "hostApi": { "min": 1, "max": 1 },
  "runtime": "js-module",
  "entry": "main.mjs",
  "permissions": ["player.read", "ui.action", "player.control", "storage.private"],
  "actions": [
    { "id": "skip", "slot": "player.more", "title": "Skip intro" }
  ],
  "contributions": [
    {
      "point": "home.top",
      "type": "button",
      "title": "Skip intro",
      "actionId": "skip",
      "colorHex": "#22D3EE"
    }
  ]
}
```

### Screen replacements & navigation tabs (`ui.screen` / `ui.navTab`)

A plugin may take over a whole stock screen or add a bottom-navigation tab,
rendering one of its top-level declarative `page` contributions (the same
component tree as everywhere else — no plugin code runs during rendering;
interactive children run manifest actions through the broker). Declare
`ui.screen` and/or `ui.navTab` plus `ui.action`, then:

```json
"screenReplacements": [
  { "screen": "HOME", "pageId": "my-home", "priority": 5 }
],
"navTabs": [
  { "id": "mine", "label": "Mine", "iconAsset": "icons/mine.png",
    "order": 1, "pageId": "my-home" }
]
```

`screen` is one of `HOME`, `LIBRARY`, `AUDIO`, `LYRICS`, `TOOLS`,
`SETTINGS`, `VIDEO_CONTROLS`; home, audio, tools and settings are hosted
today (library/lyrics/video-controls declarations import but the approval
UI does not offer approval for them yet). `pageId` must name a top-level
`page` contribution in the same manifest; `priority` is −100..100 (highest
approved contender wins). Tab `id` must not shadow a stock tab, `label` is
1–24 characters, `iconAsset` is a package-relative png/webp/svg that must
exist in the package (raster renders; SVG falls back to a stock icon), and
`order` sorts plugin tabs among themselves. `pluginId` may be omitted — the
host forces it to the manifest id and rejects any other value.

Like every executable bundle, a screen/tab plugin must declare
`player.read` + `ui.action` and at least one action to be activatable;
interactive page children run those actions.

**Nothing changes on install or enable alone.** The user approves each
replacement/tab individually in Plugins → Installed → Screen & Tab
Approvals; approval is bound to the exact `pageId`, so an update that swaps
the page needs fresh approval. Revoking approval, disabling/denying the
plugin, quarantine, unsatisfied dependencies, Safe Mode or Restore Stock UI
all return the stock screen/bar immediately. A host-drawn escape bar above
every replacement (including Settings) flips back to stock for that visit.

## Entry points, `ctx` and results

The `js-module` entry is a single file exporting **one** sync function.
Helpers and top-level constants in the same file are allowed; `async`
functions and `import` statements are rejected with a clear error. There
is no async host API (no `ctx.player.snapshot()`, no `fetch`, no DOM) —
reads are snapshots in `ctx`, writes are commands in your return value.

```js
export function onAction(ctx, action) {
  // ctx: {positionMs, durationMs, title, profile, storage, ...snapshots}
  // action: {id, slot, title}
  return JSON.stringify({
    type: "toast",
    text: "Skipping intro",
    commands: [{ op: "seekBy", offsetMs: 85000 }]
  });
}
```

- `onAction(ctx, action)` — a button/contribution tap.
- `onPosition(positionMs)` — legacy position formatter; return a short
  string. (Prefer `onAction` for anything new.)
- `onEvent(ctx, event)` — a subscribed playback event fired; `event` is
  the event ID. Needs `events.subscribe`.

### `ctx` fields

Always present: `positionMs`, `durationMs`, `title` (≤ 80 chars),
`profile`, `storage` (your private key/value map; empty without
`storage.private`).

Permission-gated snapshots — present only when the permission is declared
**and** granted, otherwise `null` (never fake data):

| Field | Permission | Shape |
| --- | --- | --- |
| `ctx.player` | `player.control` (or `queue.write`) | `{paused, speed, queueIndex, queueSize}` |
| `ctx.queue` | `queue.write` | `[{index, title, uri, durationSeconds, current}]` (≤ 500 items) |
| `ctx.library` | `library.read` | `{totalCount, truncated, items: [{title, uri, durationMs, sizeBytes, mimeType, isAudio}]}` (≤ 500 items) |
| `ctx.subtitles` | `subtitles.read` | `{currentText, tracks: [{id, title, language, codec, selected, external}]}` |
| `ctx.downloads` | `downloads.read` | `{totalCount, truncated, items: [{title, fileName, status, progress, totalBytes, source, isAudio}]}` (≤ 200 items, no URLs/headers) |
| `ctx.settings` | `settings.own` | Map of your declared settings' current values. |
| `ctx.pickedFile` | `files.pick` | Last user-picked file `{uri, name, mime, size}` or `null`. |
| `ctx.networkResult` | `network.request` | Outcome of your last network request (below) or `null`. |

Snapshots are built by the host at invocation time; they are not live
objects and do not update during your run.

### Return value

Return either a short plain string (shown as a toast/label), or
`JSON.stringify({...})` — a raw returned object is **not** parsed:

```json
{
  "type": "toast | bookmark | panel | text | label",
  "text": "Short message (required, ≤ 80 chars, no control characters)",
  "commands": [ { "op": "seekBy", "offsetMs": 10000 } ],
  "storageSet": { "key": "value" },
  "storageRemove": ["oldKey"],
  "settingsSet": { "mySetting": "true" },
  "panelLines": ["Line 1", "Line 2"]
}
```

- `type: "bookmark"` saves a scene bookmark at the current position;
  requires `markers.write`.
- `type: "panel"` publishes `panelLines` (≤ 50) to the player panel
  surface; requires `ui.panel`.
- `commands` — at most 64 per invocation, at most one `network.request`;
  each op is broker-checked against its permission (catalog below).
  Unknown ops are refused.
- `storageSet`/`storageRemove` — private KV mutations (keys
  `^[A-Za-z0-9_.-]{1,64}$`); requires `storage.private`. No artificial
  storage quota; a genuinely full disk refuses the write with a clear
  error.
- `settingsSet` — only manifest-declared setting keys; requires
  `settings.own`.
- Whole return value ≤ 1 MiB; evaluation budget 750 ms, heap 32 MiB.

Async capabilities don't block your run: `filePick`, `fileExport`,
`libraryRename`/`libraryDelete`/`libraryMove` and `toolRun` enqueue a host
request the **user confirms** (SAF picker / confirmation surface) before
anything happens. Results (picked file, network outcome) arrive in `ctx`
on your **next** invocation.

### Network

Return `{op: "network.request", url, method, headers, body}` and the host
executes it: **https only, port 443**, host must match your manifest
`allowedDomains` (exact host or `*.example.com` subdomains),
private/loopback targets always refused, redirects re-validated per hop
(max 5), 10 s total budget, request body ≤ 256 KiB, response streamed up
to 2 MiB with a `truncated` flag, no app cookies, hop-by-hop headers
refused. The outcome arrives as
`ctx.networkResult = {ok, status, headers, body, truncated, url, finalUrl, method, redirectCount, error}`
on the next run. The manifest `allowedDomains` plus the user's grant are
the consent — there is no per-request prompt.

## Permissions (22, all enforced)

Deny-by-default. A capability runs only when **all** hold: the
manifest declares the permission, the bundle is enabled, the user's
grant scope authorizes execution (Allow once / While enabled / Always),
and the user has not individually revoked that permission.
All 22 known permissions have a real host capability; there are no
declarative-only permissions. A deny is a clear error result, never a
crash.

On top of the grant scope, the user can revoke **individual permissions**
(Plugins → plugin → Individual Permissions): a revoked permission is
broker-denied even under a granting scope, the revoke survives updates
that still declare it, and revoking `player.read` or `ui.action` hides
the plugin's UI and stops it running until re-allowed. New permissions
added by an update are never auto-granted (pending consent, above).


| Permission | What it unlocks |
| --- | --- |
| `player.read` | Playback position/duration/title context in `ctx`. Required to run. |
| `ui.action` | Contribute/run action buttons and UI elements. Required to run. |
| `player.control` | `play`, `pause`, `togglePause`, `seekTo`, `seekBy`, `setSpeed` commands; `ctx.player` snapshot. |
| `markers.write` | Save a scene bookmark via `type: "bookmark"` result. |
| `queue.write` | `queueAdd` / `queueRemove` / `queueMove` commands; `ctx.queue` (+ `ctx.player`) snapshot. |
| `library.read` | Read-only library snapshot in `ctx.library`. |
| `library.edit` | `libraryRename` / `libraryDelete` / `libraryMove` — library items only, after explicit user confirmation. |
| `files.pick` | `filePick` command → host SAF picker; result in `ctx.pickedFile` next run. |
| `files.export` | `fileExport` command → host SAF create-document picker; writes your text or copies a library item to the user-chosen location. No arbitrary path writes. |
| `ui.panel` | `type: "panel"` results and `player.panel` slot actions. |
| `ui.theme` | `themeSet` / `themeClear` accent+surface tokens, plus full theme-json tokens (background/onSurface/primary/secondary/error, corner radius, font, icon pack), applied only while enabled+granted; disabling reverts. |
| `ui.screen` | Replace a hosted stock screen (home/audio/tools/settings) with your approved `page` contribution. Per-screen user approval in Plugins; Safe Mode/revoke restores stock; Settings keeps a host-drawn stock escape bar. |
| `ui.navTab` | Add an approved bottom-navigation tab (label + package icon) rendering your `page` contribution inline. Capped at 3 per plugin / 4 total; Safe Mode hides plugin tabs. |
| `subtitles.read` | Subtitle tracks + active line in `ctx.subtitles`. |
| `subtitles.write` | `subtitleAdd` (file/content URI or inline content) / `subtitleSelect` (trackId, 0 = off). |
| `downloads.read` | Downloads snapshot in `ctx.downloads` (no URLs/headers). |
| `downloads.enqueue` | `downloadEnqueue` into the in-app download engine (http/https URL validated). |
| `network.request` | Mediated https bridge to manifest `allowedDomains`; result in `ctx.networkResult`. Declaring it without usable domains is a deny. |
| `tools.run` | `toolRun` — open a whitelisted in-app tool after user confirmation. |
| `events.subscribe` | `onEvent` entry point for subscribed playback events. |
| `storage.private` | Read `ctx.storage`, apply `storageSet`/`storageRemove`, receive toggle/slider/list/input values. |
| `settings.own` | Manifest-declared settings: host storage + Plugins UI + `ctx.settings` + `settingsSet`. |

## Extension-point catalog (complete)

71 stable IDs, generated from `ExtensionPointRegistry` in code — the same
list as the in-app catalog (Settings → Plugins → All Extension IDs, with
search across ID/title/location/capability/usage/permissions, kind and
required-permission filters with a clear-filters action, Copy ID, and
**Create plugin here** for UI points).
IDs are stable semantic names: they never depend on array index,
translated label, screen coordinate or view identity.

The Inspector additionally identifies **every** button, row and section on
every screen (main UI and the video/audio player) with a readable element
ID such as `ui.button.check-for-updates-now`. Element IDs are for
identification and copying; to render your own UI, target the screen's
plugin point above. Inspector stays on across screens until turned off;
tapping empty space says clearly that there is no ID at that spot.


### UI points — your element renders here (29)

Beyond screen tops, plugins can render **inside existing options**: the sort sheet itself (`library.sort`) and its Fields / Media types / Library filters sections, and below each Settings root category card (`settings.section.*`). The same full component set applies there — your UI is designed by you, in your colors. Sort-section points render only while that section is present in the sheet and expanded; Settings section points render on the Settings root list under that category (not inside the category's own screen). When no enabled plugin contributes to an inside-options point, it takes no space at all.

| ID | Where it applies | What it can do | How to target it | Permissions |
| --- | --- | --- | --- | --- |
| `home.top` | Home / folder list, below the top bar | **Home top.** Render your own button, text, toggle, slider, card, list or dialog at the top of Home; colors are yours. | `manifest contributions[] with point="home.top"` | `ui.action` |
| `settings.top` | Settings screen, below the Plugins banner | **Settings top.** Render your own button, text, toggle, slider, card, list or dialog at the top of Settings. | `manifest contributions[] with point="settings.top"` | `ui.action` |
| `profile.top` | Profile screen, top section | **Profile top.** Render your own button, text, toggle, slider, card, list or dialog on the Profile screen. | `manifest contributions[] with point="profile.top"` | `ui.action` |
| `tools.top` | Tools hub screen, top section | **Tools top.** Render your own button, text, toggle, slider, card, list or dialog in the Tools hub. | `manifest contributions[] with point="tools.top"` | `ui.action` |
| `plugins.top` | Plugins screen, top section | **Plugins top.** Render your own button, text, toggle, slider, card, list or dialog on the Plugins screen. | `manifest contributions[] with point="plugins.top"` | `ui.action` |
| `downloads.top` | Downloads screen, top section | **Downloads top.** Render your own button, text, toggle, slider, card, list or dialog on the Downloads screen. | `manifest contributions[] with point="downloads.top"` | `ui.action` |
| `playlists.top` | Playlists screen, top section | **Playlists top.** Render your own button, text, toggle, slider, card, list or dialog on the Playlists screen. | `manifest contributions[] with point="playlists.top"` | `ui.action` |
| `recents.top` | Recently played screen, top section | **Recents top.** Render your own button, text, toggle, slider, card, list or dialog on Recently Played. | `manifest contributions[] with point="recents.top"` | `ui.action` |
| `music.top` | Music library, above the tabs content | **Music top.** Render your own designed UI at the top of the Music library. | `manifest contributions[] with point="music.top"` | `ui.action` |
| `library.top` | Media library, below the mode bar | **Library top.** Render your own designed UI at the top of the media library. | `manifest contributions[] with point="library.top"` | `ui.action` |
| `network.top` | Network streaming screen, top section | **Network top.** Render your own designed UI at the top of Network streaming. | `manifest contributions[] with point="network.top"` | `ui.action` |
| `about.top` | About screen, top section | **About top.** Render your own designed UI at the top of About. | `manifest contributions[] with point="about.top"` | `ui.action` |
| `developer.top` | Developer Mode screen, top section | **Developer Mode top.** Render your own designed UI at the top of Developer Mode. | `manifest contributions[] with point="developer.top"` | `ui.action` |
| `appearance.top` | Appearance settings, top section | **Appearance top.** Render your own designed UI at the top of Appearance. | `manifest contributions[] with point="appearance.top"` | `ui.action` |
| `player.top` | Video/audio player, top overlay section | **Player top.** Render your own designed UI over the top of the player. | `manifest contributions[] with point="player.top"` | `ui.action` |
| `search.top` | Settings search, top section | **Search top.** Render your own designed UI at the top of search. | `manifest contributions[] with point="search.top"` | `ui.action` |
| `library.sort` | Sort sheet (A-Z sheet), below the sort/view/layout options, above Done | **Sort sheet.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside every sort sheet. | `manifest contributions[] with point="library.sort"` | `ui.action` |
| `library.sort.fields` | Sort sheet → Fields section, below the field chips (when Fields is present and expanded) | **Sort sheet Fields.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Fields section of the sort sheet. | `manifest contributions[] with point="library.sort.fields"` | `ui.action` |
| `library.sort.mediaTypes` | Sort sheet → Media types section, below the media-type chips (when present and expanded) | **Sort sheet Media types.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Media types section of the sort sheet. | `manifest contributions[] with point="library.sort.mediaTypes"` | `ui.action` |
| `library.sort.filters` | Sort sheet → Library filters section, below the filter switches (when present and expanded) | **Sort sheet Library filters.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Library filters section of the sort sheet. | `manifest contributions[] with point="library.sort.filters"` | `ui.action` |
| `settings.section.plugins` | Settings root → Plugins & Developer category, below its card | **Settings Plugins & Developer section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Plugins & Developer category of Settings. | `manifest contributions[] with point="settings.section.plugins"` | `ui.action` |
| `settings.section.appearance` | Settings root → Appearance category, below its card | **Settings Appearance section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Appearance category of Settings. | `manifest contributions[] with point="settings.section.appearance"` | `ui.action` |
| `settings.section.playback` | Settings root → Playback category, below its card | **Settings Playback section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Playback category of Settings. | `manifest contributions[] with point="settings.section.playback"` | `ui.action` |
| `settings.section.controls` | Settings root → Gestures & controls (Display & controls on TV) category, below its card | **Settings Controls section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the controls category of Settings. | `manifest contributions[] with point="settings.section.controls"` | `ui.action` |
| `settings.section.storage` | Settings root → Storage category, below its card | **Settings Storage section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Storage category of Settings. | `manifest contributions[] with point="settings.section.storage"` | `ui.action` |
| `settings.section.network` | Settings root → Network category, below its card | **Settings Network section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Network category of Settings. | `manifest contributions[] with point="settings.section.network"` | `ui.action` |
| `settings.section.ai` | Settings root → AI category, below its card (category absent in Play Store builds) | **Settings AI section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the AI category of Settings. | `manifest contributions[] with point="settings.section.ai"` | `ui.action` |
| `settings.section.advanced` | Settings root → Advanced category, below its card | **Settings Advanced section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Advanced category of Settings. | `manifest contributions[] with point="settings.section.advanced"` | `ui.action` |
| `settings.section.about` | Settings root → About category, below its card | **Settings About section.** Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the About category of Settings. | `manifest contributions[] with point="settings.section.about"` | `ui.action` |

### Player action slots (3)

| ID | Where it applies | What it can do | How to target it | Permissions |
| --- | --- | --- | --- | --- |
| `player.more` | Player → More sheet | **Player More sheet.** Action button in the player's More sheet; tap runs your onAction with live playback ctx. | `manifest actions[] with slot="player.more" (also contributions point)` | `player.read`, `ui.action` |
| `player.chapters` | Player → Chapters sheet | **Player Chapters sheet.** Action button in Chapters; can write scene bookmarks (markers.write). | `manifest actions[] with slot="player.chapters" (also contributions point)` | `player.read`, `ui.action` |
| `player.panel` | Player → More sheet panel surface | **Player panel.** Action button whose result can publish a multi-line panel (ui.panel). | `manifest actions[] with slot="player.panel" + ui.panel permission` | `player.read`, `ui.action`, `ui.panel` |

### Playback events — `onEvent` runs automatically (6)

| ID | Where it applies | What it can do | How to target it | Permissions |
| --- | --- | --- | --- | --- |
| `playback_started` | Player session | **Playback started.** onEvent runs automatically when playback first starts for a loaded item. | `manifest action id="playback_started" + events.subscribe + onEvent entry` | `events.subscribe` |
| `playback_paused` | Player session | **Playback paused.** onEvent runs when the user pauses after playback started. | `manifest action id="playback_paused" + events.subscribe + onEvent entry` | `events.subscribe` |
| `playback_resumed` | Player session | **Playback resumed.** onEvent runs when playback resumes after a pause. | `manifest action id="playback_resumed" + events.subscribe + onEvent entry` | `events.subscribe` |
| `playback_completed` | Player session | **Playback completed.** onEvent runs on natural end of file (not on user stop/error). | `manifest action id="playback_completed" + events.subscribe + onEvent entry` | `events.subscribe` |
| `chapter_changed` | Player session | **Chapter changed.** onEvent runs when the mpv chapter index changes during playback/seek. | `manifest action id="chapter_changed" + events.subscribe + onEvent entry` | `events.subscribe` |
| `track_changed` | Player session | **Track changed.** onEvent runs when the selected audio/subtitle track changes. | `manifest action id="track_changed" + events.subscribe + onEvent entry` | `events.subscribe` |

### Host commands — return in the JS result `commands[]` (21)

| ID | Where it applies | What it can do | How to target it | Permissions |
| --- | --- | --- | --- | --- |
| `command.play` | Player | **Play.** Resume playback. | `commands: [{op:"play"}]` | `player.control` |
| `command.pause` | Player | **Pause.** Pause playback. | `commands: [{op:"pause"}]` | `player.control` |
| `command.togglePause` | Player | **Toggle pause.** Toggle play/pause. | `commands: [{op:"togglePause"}]` | `player.control` |
| `command.seekTo` | Player | **Seek to.** Seek to positionMs. | `commands: [{op:"seekTo", positionMs}]` | `player.control` |
| `command.seekBy` | Player | **Seek by.** Seek by offsetMs (forward/back). | `commands: [{op:"seekBy", offsetMs}]` | `player.control` |
| `command.setSpeed` | Player | **Set speed.** Set playback speed 0.1–8.0. | `commands: [{op:"setSpeed", speed}]` | `player.control` |
| `command.queueAdd` | Player queue | **Queue add.** Add a file/content/http(s) URI to the queue (next=true plays next). | `commands: [{op:"queueAdd", uri, title, next}]` | `queue.write` |
| `command.queueRemove` | Player queue | **Queue remove.** Remove queue item by index. | `commands: [{op:"queueRemove", index}]` | `queue.write` |
| `command.queueMove` | Player queue | **Queue move.** Move queue item fromIndex → toIndex. | `commands: [{op:"queueMove", fromIndex, toIndex}]` | `queue.write` |
| `command.downloadEnqueue` | Downloads | **Download enqueue.** Enqueue an http/https URL into the in-app download engine. | `commands: [{op:"downloadEnqueue", url, title}]` | `downloads.enqueue` |
| `command.subtitleAdd` | Player subtitles | **Subtitle add.** Add a subtitle from a file/content URI or inline content. | `commands: [{op:"subtitleAdd", uri\|content, fileName, title}]` | `subtitles.write` |
| `command.subtitleSelect` | Player subtitles | **Subtitle select.** Select subtitle track by id (0 = off). | `commands: [{op:"subtitleSelect", trackId}]` | `subtitles.write` |
| `command.filePick` | System picker | **File pick.** Ask the user to pick a file (SAF); result arrives as ctx.pickedFile next run. | `commands: [{op:"filePick", mimeType}]` | `files.pick` |
| `command.fileExport` | System picker | **File export.** Export inline content or a library item to a user-chosen location. | `commands: [{op:"fileExport", content\|uri, fileName, mimeType}]` | `files.export` |
| `command.libraryRename` | Library | **Library rename.** Rename a library item after user confirmation. | `commands: [{op:"libraryRename", uri, newName}]` | `library.edit` |
| `command.libraryDelete` | Library | **Library delete.** Delete a library item after user confirmation. | `commands: [{op:"libraryDelete", uri}]` | `library.edit` |
| `command.libraryMove` | Library | **Library move.** Move a library item to a library folder after user confirmation. | `commands: [{op:"libraryMove", uri, destinationPath}]` | `library.edit` |
| `command.themeSet` | App theme | **Theme set.** Apply your accent/surface hex colors (contrast-safe, reverted on disable). | `commands: [{op:"themeSet", accent, surface}]` | `ui.theme` |
| `command.themeClear` | App theme | **Theme clear.** Remove your theme tokens. | `commands: [{op:"themeClear"}]` | `ui.theme` |
| `command.toolRun` | Tools hub | **Tool run.** Open a whitelisted in-app tool after user confirmation. | `commands: [{op:"toolRun", toolId}]` | `tools.run` |
| `command.network.request` | Network | **Network request.** Host-executed https GET/POST to your manifest allowedDomains; result as ctx.networkResult next run. | `commands: [{op:"network.request", url, method, headers, body}] + allowedDomains` | `network.request` |

### Capabilities — `ctx` snapshots & result types (12)

| ID | Where it applies | What it can do | How to target it | Permissions |
| --- | --- | --- | --- | --- |
| `ctx.player` | JS ctx | **Player snapshot.** Live player state snapshot in ctx.player. | `declare player.control (or queue.write)` | `player.control` |
| `ctx.queue` | JS ctx | **Queue snapshot.** Playback queue snapshot in ctx.queue. | `declare queue.write` | `queue.write` |
| `ctx.library` | JS ctx | **Library snapshot.** Read-only media library snapshot in ctx.library. | `declare library.read` | `library.read` |
| `ctx.subtitles` | JS ctx | **Subtitles snapshot.** Subtitle tracks + active line in ctx.subtitles. | `declare subtitles.read` | `subtitles.read` |
| `ctx.downloads` | JS ctx | **Downloads snapshot.** Downloads snapshot in ctx.downloads (no URLs/headers). | `declare downloads.read` | `downloads.read` |
| `ctx.storage` | JS ctx | **Private storage.** Per-plugin key/value storage: read ctx.storage, write via result storage mutations. | `declare storage.private` | `storage.private` |
| `ctx.settings` | JS ctx + Plugins UI | **Own settings.** Declare settings in the manifest; host renders them and passes ctx.settings. | `manifest settings[] + settings.own` | `settings.own` |
| `ctx.networkResult` | JS ctx | **Network result.** Outcome of your last network.request (status, headers, body, truncated). | `declare network.request + allowedDomains` | `network.request` |
| `ctx.pickedFile` | JS ctx | **Picked file.** File the user picked for you (uri/name/mime/size). | `declare files.pick` | `files.pick` |
| `result.bookmark` | Player | **Bookmark result.** Return type=bookmark to save a scene bookmark at the current position. | `return JSON.stringify({type:"bookmark", text})` | `markers.write` |
| `result.panel` | Player More sheet | **Panel result.** Return panel lines rendered in the player panel surface. | `return JSON.stringify({type:"panel", text, panelLines:[...]})` | `ui.panel` |
| `result.toast` | App | **Toast result.** Return a short string or type=toast to show a message. | `return "text" or JSON.stringify({type:"toast", text})` | `ui.action` |

## Developer Mode inspector

Find the ID of a place in the app by tapping it:

1. Turn on **Developer Mode** (Settings → Developer Mode, or Settings →
   Plugins → Developer tab / Plugin Developer Guide page). A floating
   inspector tool (code icon) appears at the side of the screen.
2. Tap the tool to **arm** inspect mode. Every tagged element on the
   current screen is highlighted and labelled with its ID.
3. Tap a highlighted element. The tap is captured by the inspector — it
   does **not** activate whatever is underneath, so inspecting never
   triggers playback or controls by accident. The smallest tagged element
   under your tap is identified.
4. The dialog shows the ID, where it lives, what a plugin can do there and
   its required permissions. **Copy ID** to paste into your manifest, or
   **Create plugin here** to open the Plugin Studio prefilled with that
   point (UI points / player slots).
5. Tap the tool again to disarm; turn Developer Mode off to remove the
   tool entirely.

Notes: only tagged surfaces can be identified — every dynamic-UI
contribution host and the key app surfaces are tagged; tapping elsewhere
says "No extension point here" (check the catalog for the full list).
Protected system/permission surfaces are not inspectable. With Developer
Mode off, no overlay is shown.

## Catalog export (JSON)

The catalog screen (Settings → Plugins → All Extension IDs) has
**Export catalog JSON** (share sheet) and **Copy catalog JSON** buttons.
The export is generated from the registry at tap time — never a
hand-maintained copy — so tools and docs can consume exactly the IDs the
app dispatches:

```json
{
  "schema": "ondalira-extension-catalog",
  "schemaVersion": 1,
  "hostApi": 1,
  "count": 50,
  "componentTypes": [
    { "type": "page", "description": "Entry button opening your own full-screen page/tool built from children (top level only).", "interactive": false, "container": true, "topLevelOnly": true }
  ],
  "points": [
    {
      "id": "home.top",
      "title": "Home top",
      "kind": "UI_POINT",
      "location": "Home / folder list, below the top bar",
      "capability": "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of Home; colors are yours.",
      "usage": "manifest contributions[] with point=\"home.top\"",
      "requiredPermissions": ["ui.action"]
    }
  ]
}
```

`kind` is one of `UI_POINT`, `ACTION_SLOT`, `EVENT`, `COMMAND`,
`CAPABILITY`. Treat `id` + `kind` as the stable contract; titles,
locations and capability text may be reworded between releases.

## Security & trust zones

- **Sandboxed V2 plugins** (`js-module`, `recipe-json`): no ambient
  filesystem, network, DOM or Android APIs. Every read is a host-built
  snapshot; every write is a mediated, broker-checked command. Static
  scan on import rejects host-escape patterns (`eval`, `new Function`,
  Node `require` of `fs`/`net`/…, `process.env`, Java reflection, …).
- **Import-only formats** (`lua-restricted`, `wasm`, and theme-json bundles
  that break the eligibility rules): validated/static-checked and badged
  "Import only — will not run". They never execute. An eligible theme-json
  bundle runs no code either; it only contributes accent/surface tokens
  while enabled.
- **Legacy trusted zone**: mpv `.lua`/`.js` scripts and `mpv.conf` /
  `input.conf` run with mpv's own scripting scope, separate from V2
  permissions. Only install legacy scripts you trust.
- Archives are inspected streamed: zip-slip, symlink-style and
  case-colliding paths, executable payloads and decompression abuse are
  rejected; inspection never executes code. Installs are atomic — a
  failed copy leaves the previous version intact.
- Destructive/external actions (library edit/delete/move, file export,
  tool navigation, file picking) always go through a user confirmation
  surface. Network consent is the manifest `allowedDomains` + grant.
- Signatures (desktop SDK, Ed25519) verify integrity/origin, not safety.
  A signed catalog identifies a key, not a real-world publisher.
- Safe Mode disables all V2 bundles independent of plugin UI; repeated
  failures quarantine a plugin automatically (3 failures → disabled,
  grant reset).

## Limitations — read before you build

Honest boundaries of the current platform (host API 1):

- **Only `js-module` and `recipe-json` execute code.** `lua-restricted`
  and `wasm` are import/validation only — there is no in-app Lua or WASM
  runtime for V2 bundles, and no DEX/JAR/native-code loading. `theme-json`
  executes nothing; it contributes exactly two color tokens (accent +
  optional surface) while enabled, one live plugin theme at a time. TypeScript must be compiled to a single sync JS entry before
  packaging (`sdk/samples/typescript-panel/` is a source-only reference;
  its async fake-host API does not run as-is).
- **Synchronous, single-file JS.** No `async`/`await`, no `import`, no
  timers/promises host API. One fresh sandbox per invocation: 750 ms
  evaluation budget, 32 MiB heap, 1 MiB return budget, result `text`
  ≤ 80 characters. Long work belongs in host commands (downloads, network
  bridge), not in your entry function.
- **Snapshots, not live APIs.** `ctx` is built at invocation time; there
  are no callbacks, streams or subscriptions beyond the 6 playback
  events, and async results (network, picked file) arrive on the next
  invocation. Snapshot sizes are bounded (library/queue ≤ 500 items,
  downloads ≤ 200, with `totalCount`/`truncated` reported).
- **UI surface is contributions, not screen replacement.** You can render
  designed UI (14 component types incl. row/column/grid layouts and a
  full-screen `page` tool surface, your text, hex colors and bounded style
  fields) at the 11 UI points and 3 player slots, plus panel lines and
  theme tokens. A `page` is a host-rendered full-screen surface opened
  from its entry button — it is **not** a navigation route/tab, and you
  cannot replace built-in screens, inject custom icons/fonts/images, run
  arbitrary layout code, or move/reorder built-in controls. The video
  surface itself is not extensible.
- **Commands are the write API.** At most 64 commands per invocation, one
  `network.request` among them. Speed is limited to 0.1–8.0; queue URIs
  to `file`/`content`/`http`/`https`; subtitle files to the player's
  supported extensions. Anything not in the command catalog cannot be
  done from a plugin.
- **Network is narrow by design.** Https:443 only, manifest
  `allowedDomains` only, no cookies, no private/local targets, 10 s /
  2 MiB budgets. No websockets, no raw sockets, no background polling —
  plugins run on tap or on subscribed playback events, not on a schedule.
- **No ambient access.** No arbitrary filesystem paths, credentials,
  shell, root, Android permissions, or other plugins' data. Files move
  only through user-driven SAF pickers; library edits only on library
  items, only after user confirmation.
- **Compatibility is versioned, not promised forever.** Manifest
  `schemaVersion` must be 1 and `hostApi` range must include 1. IDs are
  stable, but capability text and snapshot shapes may gain fields;
  code defensively (`ctx.player?.paused`).
- **Quarantine is real.** Three thrown failures disable the plugin and
  reset its grant. Return clear toasts instead of throwing for expected
  conditions; permission denies don't count as failures.

## Publishing & sharing

- Share the `.vqp` file directly, or host it on GitHub and share the
  `raw.githubusercontent.com` URL for in-app URL import.
- For a discoverable catalog, sign a catalog of action packages with the
  desktop SDK (`sdk/catalog.py`, Ed25519) and share the catalog URL +
  public-key fingerprint — see
  [`../sdk/README.md`](../sdk/README.md) ("Signed action catalogs").
- Bump `version` (semver) for updates; users review and re-enable.
  Declare the minimum permissions you need — every extra permission is
  visible at review time and is a reason to say no.
- Test on a low-end device: your 750 ms budget includes snapshot
  building, and contributions render on screens users scroll.

## Troubleshooting

| Symptom | Likely cause |
| --- | --- |
| Bundle imports but never appears/runs | Runtime is import-only (`lua-restricted`/`wasm`), a theme-json bundle breaks eligibility (details show why), or `supported()` rules failed: no actions, missing `player.read`/`ui.action`, bad contribution, `network.request` without usable `allowedDomains`, panel slot without `ui.panel`, settings without `settings.own`. |
| "Permission denied: … did not declare …" | Add the permission to the manifest; declaration alone is not enough — the user must also enable + grant. |
| Plugin disabled itself | Quarantine after 3 failures; check the error on its card, fix, re-enable. |
| Event never fires | Action `id` must be the exact event name, `events.subscribe` declared+granted, entry must export `onEvent`, plugin enabled with a granting scope, dependency satisfied. |
| `ctx.library` / `ctx.player` is `null` | Snapshot permission not declared or not granted. |
| Network result never arrives | Result lands in `ctx.networkResult` on the **next** invocation; also check `allowedDomains` covers the final (post-redirect) host. |
| Contribution doesn't render | Point must be a `UI_POINT`/`ACTION_SLOT` ID; plugin enabled+granted; interactive elements need a declared `actionId`. |
| Inspector finds nothing | That surface isn't tagged; use the catalog (All Extension IDs) instead. |

## See also

- [`../sdk/README.md`](../sdk/README.md) — desktop CLI, legacy formats,
  signed catalogs, samples.
- In-app: Settings → Plugins → **Plugin Developer Guide**,
  **All Extension IDs** (catalog + JSON export), **Plugin Studio**.
- Source of truth: `ExtensionPoints.kt` (registry),
  `PluginPlatformV2.kt` (manifest/import), `PluginKernel.kt` (permission
  broker), `BundleActions.kt` (execution), `PluginHostCapabilities.kt`
  (commands/snapshots), `DeveloperInspector.kt` (inspector) — all under
  `app/src/main/java/io/github/abhimanyuraj8252/ondalira/ui/preferences/`.
