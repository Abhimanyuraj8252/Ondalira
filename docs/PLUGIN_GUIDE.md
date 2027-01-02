# Ondalira Plugin Guide — make the player yours

Ondalira is open source, and its plugin platform is built for one idea:
**you should not need to rebuild the app to change the app.** Add a button
where you want it, design your own page or tool, restyle the whole app with
your colors, automate what happens when playback starts or ends, connect an
online service — even an AI service — and share the result as one small file
anyone can install.

This guide explains, in plain language, **what you can control, how each
piece works, and where the honest limits are.** It is the friendly companion
to the technical reference in [`PLUGIN_SYSTEM.md`](PLUGIN_SYSTEM.md), which
holds the complete ID catalog, manifest schema and permission list. If the
two ever disagree, `PLUGIN_SYSTEM.md` and the in-app catalog
(Settings → Plugins → **All Extension IDs**) win — they are generated from
the same registry the app actually runs.

Nothing in this guide is a promise of a future feature. Everything described
as working, works in the current host API (version 1). Everything that does
not run yet is labelled plainly in [Honest limits](#honest-limits).

---

## Contents

- [The big picture](#the-big-picture)
- [Three ways to build](#three-ways-to-build)
- [What you can control](#what-you-can-control)
  - [1. UI — your elements on real screens](#1-ui--your-elements-on-real-screens)
  - [2. Your own full-screen page or tool](#2-your-own-full-screen-page-or-tool)
  - [3. Theme — restyle the whole app](#3-theme--restyle-the-whole-app)
  - [4. Player commands](#4-player-commands)
  - [5. Events and automation](#5-events-and-automation)
  - [6. Network providers — including AI](#6-network-providers--including-ai)
  - [7. Library, queue, subtitles, downloads, files, tools](#7-library-queue-subtitles-downloads-files-tools)
  - [8. Your own settings and private storage](#8-your-own-settings-and-private-storage)
  - [9. Dependencies — plugins building on plugins](#9-dependencies--plugins-building-on-plugins)
- [IDs: put it exactly where you want](#ids-put-it-exactly-where-you-want)
- [Permissions: power the user grants](#permissions-power-the-user-grants)
- [Packages: share one file](#packages-share-one-file)
- [Honest limits](#honest-limits)
- [Built to travel: Windows and Linux later](#built-to-travel-windows-and-linux-later)
- [For the community](#for-the-community)
- [Quick answers](#quick-answers)

---

## The big picture

A plugin is a **bundle**: one `.vqp` file (a ZIP) containing a
`manifest.json` that declares who you are, what you need and where you
appear, plus your entry file and any assets. The host app renders your UI
with its own native components, tells your code what is happening through a
context object (`ctx`), and applies the commands your code returns. Your
code never touches raw app internals — and that is exactly why a broken or
hostile plugin cannot crash the player or read your private files.

There are **71 stable extension IDs** in five kinds:

| Kind | Count | In one line |
| --- | ---: | --- |
| UI points | 29 | Screens and inside-options sections (sort sheet, its Fields/Media types/Library filters sections, each Settings category) where your designed elements render. |
| Player action slots | 3 | Buttons inside the player's More / Chapters / panel sheets. |
| Playback events | 6 | Moments your code runs automatically. |
| Host commands | 21 | Things your code can ask the app to do. |
| Capabilities | 12 | Data snapshots you can read and result types you can return. |

Every capability is a **declared permission** the user reviews and grants.
Deny-by-default, revocable one by one, and a plugin that keeps failing is
quarantined automatically instead of taking the app down with it.

---

## Three ways to build

### No-code — Plugin Studio, on the phone

Settings → Plugins → **Plugin Studio**. Pick where your element appears (or
which playback event triggers it), choose the element type, write its title
and text, pick your colors, choose what it does, optionally add a condition
("only after 60 seconds", "only when the title contains…"), watch the
**live preview**, then **Build & install**. The Studio generates a real
manifest and JavaScript entry and installs it through the same path as any
imported bundle — disabled, waiting for your review. You can design nested
layouts and even a full-screen page from child elements without writing a
line of code.

### Low-code — edit the generated JavaScript

Start from the no-code choices, then take over the logic in the Studio's
generated-code editor. The manifest, contributions and permissions stay; the
brain becomes yours.

### Code — from scratch, on device or desktop

Write the entry yourself in the Studio's Code mode, or use the
zero-dependency desktop SDK in [`../sdk/`](../sdk/README.md):

```sh
sdk/vqp init my-plugin --template bundle   # scaffold manifest + entry
sdk/vqp validate my-plugin                 # the same checks the app runs
sdk/vqp pack my-plugin --template bundle   # writes the .vqp
sdk/vqp inspect my-plugin/<id>.vqp
```

(On Windows, run it as `py sdk/vqp …`.) Working samples live in
`sdk/samples/` — start with `quick-scene/` (executable JavaScript bundle)
and `theme-sunset/` (live theme).

---

## What you can control

### 1. UI — your elements on real screens

Your elements can render at **16 UI points** across the app: Home, Settings,
Profile, Tools, Plugins, Downloads, Playlists, Recents, Music, Library,
Network, About, Developer Mode, Appearance, the player overlay, and
Settings search — plus **3 player action slots** (More sheet, Chapters
sheet, panel surface). A contribution is declared in the manifest:

```json
{
  "point": "home.top",
  "type": "button",
  "title": "Skip intro",
  "actionId": "skip",
  "colorHex": "#22D3EE",
  "backgroundHex": "#101828",
  "cornerRadiusDp": 16,
  "paddingDp": 12
}
```

**14 component types** are available: `button`, `text`, `toggle`, `slider`,
`card`, `list`, `dialog`, `input`, `progress`, `divider`, and the layout
containers `row`, `column`, `grid` — plus `page` (next section).
Containers nest (depth ≤ 5, ≤ 24 children each), so you can compose real
layouts: a card holding a row of two buttons above a slider, a grid of
actions, a dialog with an input field. Every element carries your title,
text, text/background colors (`#RRGGBB` or `#AARRGGBB`), corner radius,
padding, spacing and alignment.

Want a clean, Material-style look? The host renders every element with the
app's native components, so your UI inherits the app's typography, touch
targets and Light / Dark / Gray / Glass themes automatically — set your
accent color, radius and padding and it sits naturally beside built-in UI,
or push bold colors and make it unmistakably yours. What you cannot do is
inject a different UI toolkit, custom fonts or custom icon images; the
component set above is the canvas (see [Honest limits](#honest-limits)).

Two more UI powers worth knowing:

- **Visibility rules.** An element can show only while `playing`, only while
  `paused`, only with media loaded (`hasMedia`) or only with none
  (`noMedia`) — evaluated by the host against live playback state.
- **Live binding.** A `text` element can display real playback data the host
  keeps updated for you — `media.title`, `playback.state`,
  `playback.position` (`12:34 / 45:00`), `playback.percent` — and a
  `progress` element bound to `playback.position` follows the real position
  as its bar. No plugin code runs to keep these fresh.

Interactive elements (button, toggle, slider, list, dialog, input) name a
manifest action; interacting runs your `onAction` with live context.
Toggle/slider/list/input values persist host-side and arrive in your
private storage, so your code always reads the current value.

### 2. Your own full-screen page or tool

The `page` component is your own full-screen surface: it renders an entry
button at its point and opens a full page with your title, text lines and
designed child elements — buttons, inputs, toggles, sliders, progress,
dividers, nested rows/columns/grids. Build a sleep-timer tool, a
chapter-jump board, a personal dashboard, a mini remote for your queue.
A host **Close** button always returns to the app, so a page can never trap
the user. Honestly stated: a page is a host-rendered surface opened from its
entry button, not a new navigation tab or route, and built-in screens
themselves cannot be replaced — your page lives alongside them.

### 3. Theme — restyle the whole app

A plugin can recolor the entire app with two tokens — an **accent** and an
optional **surface** — derived contrast-safely by the host theme so text
stays readable. Two ways:

- **Theme bundle** (`theme-json` runtime): a declarative, code-free bundle
  whose entry is just the tokens. Enable it with a granting scope and the
  colors apply live everywhere; disable, deny, revoke, uninstall or Safe
  Mode restores the stock theme instantly.
- **`themeSet` / `themeClear` commands** from a JavaScript plugin, for
  themes that react — for example, a warmer accent at night, applied from a
  `playback_started` event.

```json
{ "accent": "#FF6B35", "surface": "#1A120B" }
```

Only one plugin theme is live at a time; enabling another replaces it, and
the manager names the theme actually applied when several are enabled. This
is a recolor of the app's design system, not a replacement of it — layout,
typography and the Light/Dark/Gray/Glass modes remain the app's, wearing
your colors.

### 4. Player commands

Your code does not call the player directly; it **returns commands** and the
host validates, permission-checks and applies each one (up to 64 per run):

```js
export function onAction(ctx, action) {
  return JSON.stringify({
    type: "toast",
    text: "Skipping intro",
    commands: [{ op: "seekBy", offsetMs: 85000 }]
  });
}
```

Playback commands: `play`, `pause`, `togglePause`, `seekTo`, `seekBy`,
`setSpeed` (0.1–8.0×). Results can also save a scene **bookmark** at the
current position or publish a multi-line **panel** into the player. Reads
come as snapshots in `ctx` — position, duration, title always; player state
(paused, speed, queue position) with the `player.control` permission.

### 5. Events and automation

Subscribe to playback moments and your `onEvent` runs automatically — no
tap needed:

| Event | Fires when |
| --- | --- |
| `playback_started` | Playback first starts for a loaded item. |
| `playback_paused` | The user pauses after playback started. |
| `playback_resumed` | Playback resumes after a pause. |
| `playback_completed` | The file ends naturally (not user stop/error). |
| `chapter_changed` | The chapter index changes. |
| `track_changed` | The selected audio/subtitle track changes. |

Combine events with commands, storage and conditions and you have real
automation: auto-skip an intro window on `playback_started`, drop a
bookmark on every `chapter_changed`, pause-and-toast when a long file
completes, remember per-title speed and restore it next time. The Studio's
no-code conditions (position after/before, title contains, toggle/slider
state) cover simple rules without code; JavaScript covers the rest.
Plugins run on taps and subscribed events — there is no background schedule
or polling (see [Honest limits](#honest-limits)).

### 6. Network providers — including AI

With the `network.request` permission and manifest-declared
`allowedDomains`, your plugin can call online services through a
host-executed HTTPS bridge: you return a `network.request` command, the host
performs it, and the outcome arrives as `ctx.networkResult` on your next
run. This one bridge is how whole provider categories are built:

- **Metadata / lyrics / subtitle providers** — fetch from your service,
  then apply results with `subtitleAdd` or show them in a panel.
- **AI providers** — send the current title (and only what the user granted
  you access to) to an AI API you declare in `allowedDomains`, and present
  the reply as a panel, a page, or a toast. The user's API key, if your
  design needs one, belongs in your plugin's own settings field — declared
  in the manifest, stored by the host, never hard-coded into the bundle.
- **Sync / backup / companion services** — post bookmarks or settings to a
  server the user chose.

```js
export function onAction(ctx, action) {
  if (ctx.networkResult) {
    const data = JSON.parse(ctx.networkResult.body);
    return JSON.stringify({
      type: "panel",
      text: "Summary ready",
      panelLines: data.lines.slice(0, 50)
    });
  }
  return JSON.stringify({
    type: "toast",
    text: "Asking the service…",
    commands: [{
      op: "network.request",
      url: "https://api.example.com/summarize",
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ title: ctx.title })
    }]
  });
}
```

The bridge is deliberately narrow, and the manifest is the consent: HTTPS
on port 443 only, only your declared domains (exact host or
`*.example.com`), private/loopback targets always refused, redirects
re-validated per hop, 10-second budget, request body ≤ 256 KiB, response
streamed up to 2 MiB with a `truncated` flag, no app cookies. A user can
see exactly which domains a plugin may talk to before enabling it — that
transparency is the feature.

### 7. Library, queue, subtitles, downloads, files, tools

Beyond playback, permission-gated snapshots and commands cover the rest of
the app (full table in `PLUGIN_SYSTEM.md`):

- **Queue** — read the queue; add (play-next supported), remove and reorder
  items.
- **Library** — read a snapshot of the media library; rename / delete /
  move library items, always after explicit user confirmation.
- **Subtitles** — read tracks and the active line; add a subtitle from a
  file/content URI or inline content; select a track (or off).
- **Downloads** — read download state; enqueue an http/https URL into the
  in-app download engine.
- **Files** — ask the user to pick a file (system picker; result arrives
  next run) or export your text / a library item to a location the user
  chooses. No arbitrary path access, ever.
- **Tools** — open a whitelisted in-app tool after user confirmation.
- **Recipes** — declarative chapter/bookmark recipes (`recipe-json`) that
  render in Chapters with no code at all.

### 8. Your own settings and private storage

Declare settings in the manifest (`boolean` / `string` / `number`) and the
host renders them in the Plugins UI, stores the values, and passes them as
`ctx.settings`; your code can also write them back with `settingsSet`.
Private key/value storage (`ctx.storage`, `storageSet`, `storageRemove`)
keeps per-plugin state — counters, per-title preferences, cached provider
results — with no artificial quota; a genuinely full disk refuses the write
with a clear error instead of corrupting anything. No plugin can read
another plugin's storage or settings.

### 9. Dependencies — plugins building on plugins

A manifest can declare `dependencies: [{id, minVersion}]`. A plugin whose
dependency is missing, disabled or too old is simply not offered or run,
and the manager shows exactly which dependency is in which state, the safe
enable order, and any cycle. This is how a community grows a platform: a
shared provider plugin, and three tools built on top of it.

---

## IDs: put it exactly where you want

Every place a plugin can appear or act has a **stable semantic ID**
(`home.top`, `player.more`, `playback_completed`, `command.seekBy`, …).
IDs never depend on list position, translated labels or screen coordinates,
so a plugin written today lands in the same place after app updates.

Three ways to find the right ID:

1. **ID Catalog** — Settings → Plugins → **All Extension IDs**: search by
   ID, name, screen, capability or permission; filter by kind; **Copy ID**;
   or tap **Create plugin here** to open the Studio prefilled with that
   point. The catalog also exports as JSON, generated from the live
   registry at tap time, for tools and docs.
2. **Inspector** — turn on Developer Mode and a floating inspector tool
   appears. Arm it, and every tagged element on the current screen is
   highlighted and labelled with its ID; tapping one shows what a plugin
   can do there and its permissions, without activating anything underneath.
   The Inspector also identifies ordinary buttons, rows and sections with
   readable element IDs (like `ui.button.check-for-updates-now`) for
   orientation — to render your own UI, target the screen's plugin point.
3. **This documentation** — the complete catalog tables live in
   [`PLUGIN_SYSTEM.md`](PLUGIN_SYSTEM.md#extension-point-catalog-complete).

Users stay in charge of placement: contributions carry a stable per-plugin
element ID, and the host supports user pin/move/reorder/hide overrides where
the surface allows it. A plugin's chosen point is where it starts, not a
cage — and disabling the plugin removes its UI cleanly, every time.

---

## Permissions: power the user grants

There are **22 permissions**, all enforced, none decorative — from
`player.read` and `ui.action` (required to run) through `player.control`,
`queue.write`, `library.read` / `library.edit`, `files.pick` /
`files.export`, `ui.panel`, `ui.theme`, `subtitles.read` / `subtitles.write`,
`downloads.read` / `downloads.enqueue`, `network.request`, `tools.run`,
`events.subscribe`, `storage.private`, `settings.own`, `markers.write`,
`ui.screen` (replace a stock screen with your page, after per-screen user
approval) and `ui.navTab` (add an approved bottom-navigation tab).

A capability runs only when **all** of these hold: the manifest declares the
permission, the bundle is enabled, the user's grant scope authorizes it
(**Allow once** / **While enabled** / **Always**), and the user has not
individually revoked that permission. Imports always land **disabled with
grant Deny**; nothing executes during inspection. New permissions added by
an update are never auto-granted. Destructive or external actions (library
edits, file export, tool navigation, file picking) always pass through a
user confirmation surface. **Safe Mode** pauses every bundle at once,
independent of any plugin UI, and **Restore Stock UI** returns the app to
exactly its built-in look and behaviour while keeping your packages and
data. A plugin that throws three times is quarantined — disabled, grant
reset, error shown on its card.

For developers, the practical rule is simple: declare the minimum. Every
extra permission is visible at review time and is a reason for a user to
say no.

---

## Packages: share one file

- **Format.** `.vqp` (ZIP) with `manifest.json` at the root, the entry file
  it names, and any assets. Legacy formats keep working in their own lanes:
  API 1 JSON actions, Quick Scene bundles, bookmark presets, and legacy mpv
  `.lua` / `.js` scripts in the separate trusted Developer zone.
- **No artificial size cap.** There is no fixed package or script size
  limit for new-format plugins. The only size guard is an anti-abuse
  decompression budget (unpacked size may not exceed max(64 MiB, 100×
  compressed size)), alongside streamed inspection that rejects zip-slip,
  symlink-style and case-colliding paths and executable payloads
  (`.so`, `.dex`, `.apk`, `.jar`, `.exe`, `.sh`). Installs are atomic — a
  failed install leaves the previous version intact.
- **Sharing.** Send the `.vqp` file directly, or host it and share a clean
  HTTPS `raw.githubusercontent.com` URL for in-app URL import. For a
  discoverable collection, the desktop SDK signs catalogs (Ed25519) — a
  signature verifies integrity and origin, not safety; users still review
  permissions before enabling.
- **Updates.** Bump `version` (semantic versioning); users review and
  re-enable, and newly added permissions need fresh consent.

---

## Honest limits

Full power means the power is real — which also means its edges are stated,
not hidden. As of host API 1:

- **`js-module`, `recipe-json`, `lua-restricted` and `wasm` execute code.**
  Lua runs in a bounded in-app interpreter (`onAction(ctx, action)` /
  `onPosition(positionMs)`, `ondalira.command(op, args)` bridge, fuel cap,
  no `os`/`io`/`require`). WASM runs in a metered in-app interpreter
  (`onAction`/`onPosition`/`main`/`run` exports, `ondalira.command(ptr,len)`,
  `ondalira.position_ms()` / `duration_ms()` host imports, fuel + memory
  caps; SIMD/GC/atomics unsupported). There is **no DEX/JAR/native-code
  loading** into the player. (Legacy mpv Lua/JS still runs in its separate
  trusted Developer zone — only install legacy scripts you trust.)
  `theme-json` executes nothing; it applies full theme tokens while enabled.
  TypeScript must be compiled to a single synchronous JS entry before
  packaging.
- **Synchronous, single-file JavaScript, in a sandbox.** One exported sync
  function (`onAction`, `onEvent` or legacy `onPosition`); no `async`, no
  `import`, no DOM, no ambient filesystem or network. Each run gets a fresh
  isolate: **750 ms** evaluation budget, **32 MiB** heap, **1 MiB** return
  budget, result text ≤ 80 characters, ≤ 64 commands. Long work belongs in
  host commands (network bridge, downloads), not in your entry function.
- **Snapshots, not live APIs.** `ctx` is built at invocation time; there are
  no streams or subscriptions beyond the 6 playback events, and async
  results (network, picked file) arrive on the next invocation. Snapshots
  are bounded (library/queue ≤ 500 items, downloads ≤ 200) with
  `totalCount` / `truncated` reported honestly.
- **Contributions, screen replacement and nav tabs.** You design UI from
  the component types at the UI points and player slots, plus full-screen
  `page` surfaces and panel lines. With `ui.screen` + user approval a
  `page` can replace Home/Library/Audio/Lyrics/Tools/Settings/Video-controls
  content (stock escape hatch always remains; Restore Stock UI reverts).
  With `ui.navTab` + approval you can add a bottom-navigation tab with your
  own label and package icon. Full theme tokens (accent/surface/background/
  onSurface/primary/secondary/error, corner radius, custom font asset,
  icon pack) apply live. You cannot replace the video surface itself,
  protected permission/lock/recovery surfaces, or remove core controls
  without recovery. Components are the app's native ones, rendered
  declaratively — no plugin code runs during rendering.
- **Network is narrow by design.** HTTPS:443 to manifest-declared domains
  only; no cookies, no private/local targets, no websockets or raw sockets,
  no background polling or scheduled runs. Plugins run on taps and
  subscribed playback events.
- **No ambient access.** No arbitrary filesystem paths, credentials, shell,
  root, Android permissions, or other plugins' data. Files move only
  through user-driven system pickers; library edits only on library items,
  only after user confirmation.
- **Versioned, not frozen.** Manifest `schemaVersion` must be 1 and the
  `hostApi` range must include the host level. IDs are stable; capability
  text and snapshot shapes may gain fields — code defensively
  (`ctx.player?.paused`).

These limits are the safety model working as intended: they are why any
user can install a community plugin, review its permissions, and know the
player — and their files — stay theirs.

---

## Built to travel: Windows and Linux later

Ondalira is Android-first today, with Windows and Linux ports planned. The
plugin platform is deliberately designed so today's plugins are not thrown
away when those ports arrive:

- **Platform-neutral manifest.** The bundle format — JSON manifest, entry
  file, assets, semantic version, `hostApi` range, namespaced plugin ID —
  contains nothing Android-specific. A future desktop host reads the same
  `.vqp`.
- **Declarative UI, native rendering.** Contributions describe *what* the
  UI is (component type, text, colors, layout), never *how* a platform
  draws it. Each host renders the same description with its own native
  components — which is also why plugins automatically match the app's
  themes today.
- **Semantic IDs, not coordinates.** Extension points are named by meaning
  (`home.top`, `player.more`), not by Android view identity or pixel
  position, so they map onto the equivalent surfaces of a desktop layout.
- **Commands and snapshots, not platform APIs.** Plugins ask the host to
  `seekBy`, `queueAdd` or `network.request` and read `ctx` snapshots; no
  Android classes, file paths or OS permissions leak into plugin code.
  File access already goes through user-driven pickers, the pattern every
  desktop OS also uses.
- **Portable entry code.** A single synchronous JavaScript module with no
  DOM and no platform globals is the most portable runtime choice available;
  the SDK itself is zero-dependency and already runs on Windows, macOS and
  Linux.
- **Feature negotiation over assumptions.** Permissions, `hostApi` ranges
  and the generated ID catalog let a future host advertise exactly which
  points and capabilities it supports, so a plugin can adapt instead of
  breaking.

No port is promised a date here, and a desktop host will have its own
surfaces and limits to document. The commitment is narrower and real: the
plugin contract is designed platform-neutral from day one, so community work
is built on ground that can move.

---

## For the community

Ondalira is open source, and plugins are where experiments belong: a wild
new page, a provider for a service the core team has never heard of, an
automation that scratches exactly your itch. Build it no-code on the phone,
or with the desktop SDK; share the `.vqp`; let people review its permissions
and try it. If a plugin proves itself, its ideas can inspire the core app —
and if it stays a beloved niche tool, that is a success too. Declare
minimum permissions, test on a low-end device (your 750 ms budget includes
snapshot building), and write your description like you would want to read
it before pressing Enable.

---

## Quick answers

**Can I change the whole UI?**
You can put your own designed elements on 16 screens and 3 player sheets,
open your own full-screen pages/tools, and recolor the entire app with a
theme. You cannot replace built-in screens, the video surface, or the
app's component toolkit.

**Can I add a feature the app does not have — even AI?**
Yes, within the command/capability set: combine UI, events, storage,
settings and the HTTPS network bridge. An AI assistant panel, a lyrics or
metadata provider, a sync service — all are buildable today as long as the
service is reachable over HTTPS at a domain you declare.

**Do I need to code?**
No. Plugin Studio builds real plugins no-code, with live preview,
conditions and colors, entirely on the phone.

**Where exactly will my button appear?**
Wherever its ID says. Find the ID in the catalog or by tapping the screen
with the Developer Mode Inspector, then target it in the manifest (or pick
it in the Studio).

**Is a plugin safe to install?**
Plugins run sandboxed with deny-by-default permissions you review before
enabling, per-permission revoke, automatic quarantine on repeated failure,
and Safe Mode / Restore Stock UI one tap away. Legacy mpv scripts are the
exception — they run in a trusted zone, so only install those from sources
you trust.

**Will my plugin survive app updates — and future desktop ports?**
IDs and the manifest contract are stable and versioned (`hostApi`), and the
format is platform-neutral by design. Capability details may gain fields;
code defensively and declare your supported range honestly.

---

*Technical reference, complete ID catalog and manifest schema:
[`PLUGIN_SYSTEM.md`](PLUGIN_SYSTEM.md). Desktop SDK and samples:
[`../sdk/README.md`](../sdk/README.md). In-app: Settings → Plugins →
**Plugin Studio**, **All Extension IDs**, **Plugin Developer Guide**.*
