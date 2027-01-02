// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.serialization.Serializable

/**
 * Extension-point registry: the single source of truth for every stable ID a
 * plugin can target. The in-app catalog page, the developer-mode inspector,
 * the Plugin Studio point picker and the docs/PLUGIN_SYSTEM.md table all read/mirror
 * this list; an ID exists here only when a real host surface renders or
 * dispatches it (no catalog-only IDs).
 *
 * How a plugin uses an ID:
 *  - UI_POINT: manifest `contributions: [{point, type, title, ...}]` renders
 *    a dynamic UI element at that point (see [PluginContributionTypes]:
 *    button/text/toggle/slider/card/list/dialog/input/progress/divider and
 *    the row/column/grid layout containers plus `page`, a full-screen
 *    custom page/tool surface the plugin designs from nested children).
 *  - ACTION_SLOT: manifest `actions: [{id, slot, title}]` renders a button
 *    in that player sheet.
 *  - EVENT: manifest action with the event id + `events.subscribe`; the host
 *    dispatches `onEvent(ctx, event)` automatically.
 *  - COMMAND: returned in the JS result `commands` array, broker-checked.
 *  - CAPABILITY: permission-gated ctx snapshot / mediated surface.
 */
internal enum class ExtensionPointKind { UI_POINT, ACTION_SLOT, EVENT, COMMAND, CAPABILITY }

internal data class ExtensionPoint(
  val id: String,
  val title: String,
  val kind: ExtensionPointKind,
  /** Where in the app this point lives. */
  val location: String,
  /** What a plugin can do here. */
  val capability: String,
  /** How to target it from a manifest / JS result. */
  val usage: String,
  val requiredPermissions: List<String> = emptyList(),
)

internal object ExtensionPointRegistry {
  val points: List<ExtensionPoint> =
    listOf(
      // ── Dynamic UI contribution points (rendered by PluginContributionHost) ──
      ExtensionPoint(
        "home.top", "Home top", ExtensionPointKind.UI_POINT,
        "Home / folder list, below the top bar",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of Home; colors are yours.",
        "manifest contributions[] with point=\"home.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.top", "Settings top", ExtensionPointKind.UI_POINT,
        "Settings screen, below the Plugins banner",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of Settings.",
        "manifest contributions[] with point=\"settings.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "profile.top", "Profile top", ExtensionPointKind.UI_POINT,
        "Profile screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) on the Profile screen.",
        "manifest contributions[] with point=\"profile.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "tools.top", "Tools top", ExtensionPointKind.UI_POINT,
        "Tools hub screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) in the Tools hub.",
        "manifest contributions[] with point=\"tools.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "plugins.top", "Plugins top", ExtensionPointKind.UI_POINT,
        "Plugins screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) on the Plugins screen.",
        "manifest contributions[] with point=\"plugins.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "downloads.top", "Downloads top", ExtensionPointKind.UI_POINT,
        "Downloads screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) on the Downloads screen.",
        "manifest contributions[] with point=\"downloads.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "playlists.top", "Playlists top", ExtensionPointKind.UI_POINT,
        "Playlists screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) on the Playlists screen.",
        "manifest contributions[] with point=\"playlists.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "recents.top", "Recents top", ExtensionPointKind.UI_POINT,
        "Recently played screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) on Recently Played.",
        "manifest contributions[] with point=\"recents.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "music.top", "Music top", ExtensionPointKind.UI_POINT,
        "Music library, above the song/album/artist tabs content",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of the Music library.",
        "manifest contributions[] with point=\"music.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "library.top", "Library top", ExtensionPointKind.UI_POINT,
        "Media library (all videos/audio), below the mode bar",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of the media library.",
        "manifest contributions[] with point=\"library.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "network.top", "Network top", ExtensionPointKind.UI_POINT,
        "Network streaming screen, top section",
        "Render your own designed UI (button/text/toggle/slider/card/list/dialog/input/progress/divider, row/column/grid layouts, or a full-screen page/tool) at the top of Network streaming.",
        "manifest contributions[] with point=\"network.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "about.top", "About top", ExtensionPointKind.UI_POINT,
        "About screen, top section",
        "Render your own designed UI at the top of About.",
        "manifest contributions[] with point=\"about.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "developer.top", "Developer Mode top", ExtensionPointKind.UI_POINT,
        "Developer Mode screen, top section",
        "Render your own designed UI at the top of Developer Mode.",
        "manifest contributions[] with point=\"developer.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "appearance.top", "Appearance top", ExtensionPointKind.UI_POINT,
        "Appearance settings, top section",
        "Render your own designed UI at the top of Appearance.",
        "manifest contributions[] with point=\"appearance.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "player.top", "Player top", ExtensionPointKind.UI_POINT,
        "Video/audio player, top overlay section",
        "Render your own designed UI over the top of the player.",
        "manifest contributions[] with point=\"player.top\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "search.top", "Search top", ExtensionPointKind.UI_POINT,
        "Settings search, top section",
        "Render your own designed UI at the top of search.",
        "manifest contributions[] with point=\"search.top\"",
        listOf("ui.action"),
      ),
      // ── Inside-options points: within the sort sheet's own sections ──
      // The shared SortDialog renders these, so they appear in every sort
      // sheet (folder/library/music/playlist/recents/network/filesystem/
      // Jellyfin/audiobook). Section points render only while that section
      // is present in the sheet and expanded by the user.
      ExtensionPoint(
        "library.sort", "Sort sheet", ExtensionPointKind.UI_POINT,
        "Sort sheet (A-Z sheet), below the sort/view/layout options, above Done",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside every sort sheet.",
        "manifest contributions[] with point=\"library.sort\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "library.sort.fields", "Sort sheet Fields", ExtensionPointKind.UI_POINT,
        "Sort sheet → Fields section, below the field chips (when Fields is present and expanded)",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Fields section of the sort sheet.",
        "manifest contributions[] with point=\"library.sort.fields\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "library.sort.mediaTypes", "Sort sheet Media types", ExtensionPointKind.UI_POINT,
        "Sort sheet → Media types section, below the media-type chips (when present and expanded)",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Media types section of the sort sheet.",
        "manifest contributions[] with point=\"library.sort.mediaTypes\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "library.sort.filters", "Sort sheet Library filters", ExtensionPointKind.UI_POINT,
        "Sort sheet → Library filters section, below the filter switches (when present and expanded)",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Library filters section of the sort sheet.",
        "manifest contributions[] with point=\"library.sort.filters\"",
        listOf("ui.action"),
      ),
      // ── Inside-options points: within each Settings root category ──
      // Rendered below that category's grouped card on the Settings root
      // list (not inside the category's own screen; appearance.top etc.
      // cover screen tops). IDs are stable semantic names, never derived
      // from the translated section title.
      ExtensionPoint(
        "settings.section.plugins", "Settings Plugins & Developer section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Plugins & Developer category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Plugins & Developer category of Settings.",
        "manifest contributions[] with point=\"settings.section.plugins\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.appearance", "Settings Appearance section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Appearance category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Appearance category of Settings.",
        "manifest contributions[] with point=\"settings.section.appearance\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.playback", "Settings Playback section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Playback category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Playback category of Settings.",
        "manifest contributions[] with point=\"settings.section.playback\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.controls", "Settings Controls section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Gestures & controls (Display & controls on TV) category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the controls category of Settings.",
        "manifest contributions[] with point=\"settings.section.controls\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.storage", "Settings Storage section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Storage category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Storage category of Settings.",
        "manifest contributions[] with point=\"settings.section.storage\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.network", "Settings Network section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Network category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Network category of Settings.",
        "manifest contributions[] with point=\"settings.section.network\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.ai", "Settings AI section",
        ExtensionPointKind.UI_POINT,
        "Settings root → AI category, below its card (category absent in Play Store builds)",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the AI category of Settings.",
        "manifest contributions[] with point=\"settings.section.ai\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.advanced", "Settings Advanced section",
        ExtensionPointKind.UI_POINT,
        "Settings root → Advanced category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the Advanced category of Settings.",
        "manifest contributions[] with point=\"settings.section.advanced\"",
        listOf("ui.action"),
      ),
      ExtensionPoint(
        "settings.section.about", "Settings About section",
        ExtensionPointKind.UI_POINT,
        "Settings root → About category, below its card",
        "Render your own designed UI (all component types incl. row/column/grid layouts and full-screen page/tool) inside the About category of Settings.",
        "manifest contributions[] with point=\"settings.section.about\"",
        listOf("ui.action"),
      ),
      // ── Player action slots ──
      ExtensionPoint(
        "player.more", "Player More sheet", ExtensionPointKind.ACTION_SLOT,
        "Player → More sheet",
        "Action button in the player's More sheet; tap runs your onAction with live playback ctx.",
        "manifest actions[] with slot=\"player.more\" (also contributions point)",
        listOf("player.read", "ui.action"),
      ),
      ExtensionPoint(
        "player.chapters", "Player Chapters sheet", ExtensionPointKind.ACTION_SLOT,
        "Player → Chapters sheet",
        "Action button in Chapters; can write scene bookmarks (markers.write).",
        "manifest actions[] with slot=\"player.chapters\" (also contributions point)",
        listOf("player.read", "ui.action"),
      ),
      ExtensionPoint(
        "player.panel", "Player panel", ExtensionPointKind.ACTION_SLOT,
        "Player → More sheet panel surface",
        "Action button whose result can publish a multi-line panel (ui.panel).",
        "manifest actions[] with slot=\"player.panel\" + ui.panel permission",
        listOf("player.read", "ui.action", "ui.panel"),
      ),
      // ── Playback events ──
      ExtensionPoint(
        "playback_started", "Playback started", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs automatically when playback first starts for a loaded item.",
        "manifest action id=\"playback_started\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      ExtensionPoint(
        "playback_paused", "Playback paused", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs when the user pauses after playback started.",
        "manifest action id=\"playback_paused\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      ExtensionPoint(
        "playback_resumed", "Playback resumed", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs when playback resumes after a pause.",
        "manifest action id=\"playback_resumed\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      ExtensionPoint(
        "playback_completed", "Playback completed", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs on natural end of file (not on user stop/error).",
        "manifest action id=\"playback_completed\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      ExtensionPoint(
        "chapter_changed", "Chapter changed", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs when the mpv chapter index changes during playback/seek.",
        "manifest action id=\"chapter_changed\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      ExtensionPoint(
        "track_changed", "Track changed", ExtensionPointKind.EVENT,
        "Player session",
        "onEvent runs when the selected audio/subtitle track changes.",
        "manifest action id=\"track_changed\" + events.subscribe + onEvent entry",
        listOf("events.subscribe"),
      ),
      // ── Host commands (JS result commands[]) ──
      ExtensionPoint(
        "command.play", "Play", ExtensionPointKind.COMMAND, "Player",
        "Resume playback.", "commands: [{op:\"play\"}]", listOf("player.control"),
      ),
      ExtensionPoint(
        "command.pause", "Pause", ExtensionPointKind.COMMAND, "Player",
        "Pause playback.", "commands: [{op:\"pause\"}]", listOf("player.control"),
      ),
      ExtensionPoint(
        "command.togglePause", "Toggle pause", ExtensionPointKind.COMMAND, "Player",
        "Toggle play/pause.", "commands: [{op:\"togglePause\"}]", listOf("player.control"),
      ),
      ExtensionPoint(
        "command.seekTo", "Seek to", ExtensionPointKind.COMMAND, "Player",
        "Seek to positionMs.", "commands: [{op:\"seekTo\", positionMs}]", listOf("player.control"),
      ),
      ExtensionPoint(
        "command.seekBy", "Seek by", ExtensionPointKind.COMMAND, "Player",
        "Seek by offsetMs (forward/back).", "commands: [{op:\"seekBy\", offsetMs}]",
        listOf("player.control"),
      ),
      ExtensionPoint(
        "command.setSpeed", "Set speed", ExtensionPointKind.COMMAND, "Player",
        "Set playback speed 0.1–8.0.", "commands: [{op:\"setSpeed\", speed}]",
        listOf("player.control"),
      ),
      ExtensionPoint(
        "command.queueAdd", "Queue add", ExtensionPointKind.COMMAND, "Player queue",
        "Add a file/content/http(s) URI to the queue (next=true plays next).",
        "commands: [{op:\"queueAdd\", uri, title, next}]", listOf("queue.write"),
      ),
      ExtensionPoint(
        "command.queueRemove", "Queue remove", ExtensionPointKind.COMMAND, "Player queue",
        "Remove queue item by index.", "commands: [{op:\"queueRemove\", index}]",
        listOf("queue.write"),
      ),
      ExtensionPoint(
        "command.queueMove", "Queue move", ExtensionPointKind.COMMAND, "Player queue",
        "Move queue item fromIndex → toIndex.",
        "commands: [{op:\"queueMove\", fromIndex, toIndex}]", listOf("queue.write"),
      ),
      ExtensionPoint(
        "command.downloadEnqueue", "Download enqueue", ExtensionPointKind.COMMAND, "Downloads",
        "Enqueue an http/https URL into the in-app download engine.",
        "commands: [{op:\"downloadEnqueue\", url, title}]", listOf("downloads.enqueue"),
      ),
      ExtensionPoint(
        "command.subtitleAdd", "Subtitle add", ExtensionPointKind.COMMAND, "Player subtitles",
        "Add a subtitle from a file/content URI or inline content.",
        "commands: [{op:\"subtitleAdd\", uri|content, fileName, title}]",
        listOf("subtitles.write"),
      ),
      ExtensionPoint(
        "command.subtitleSelect", "Subtitle select", ExtensionPointKind.COMMAND,
        "Player subtitles",
        "Select subtitle track by id (0 = off).",
        "commands: [{op:\"subtitleSelect\", trackId}]", listOf("subtitles.write"),
      ),
      ExtensionPoint(
        "command.filePick", "File pick", ExtensionPointKind.COMMAND, "System picker",
        "Ask the user to pick a file (SAF); result arrives as ctx.pickedFile next run.",
        "commands: [{op:\"filePick\", mimeType}]", listOf("files.pick"),
      ),
      ExtensionPoint(
        "command.fileExport", "File export", ExtensionPointKind.COMMAND, "System picker",
        "Export inline content or a library item to a user-chosen location.",
        "commands: [{op:\"fileExport\", content|uri, fileName, mimeType}]",
        listOf("files.export"),
      ),
      ExtensionPoint(
        "command.libraryRename", "Library rename", ExtensionPointKind.COMMAND, "Library",
        "Rename a library item after user confirmation.",
        "commands: [{op:\"libraryRename\", uri, newName}]", listOf("library.edit"),
      ),
      ExtensionPoint(
        "command.libraryDelete", "Library delete", ExtensionPointKind.COMMAND, "Library",
        "Delete a library item after user confirmation.",
        "commands: [{op:\"libraryDelete\", uri}]", listOf("library.edit"),
      ),
      ExtensionPoint(
        "command.libraryMove", "Library move", ExtensionPointKind.COMMAND, "Library",
        "Move a library item to a library folder after user confirmation.",
        "commands: [{op:\"libraryMove\", uri, destinationPath}]", listOf("library.edit"),
      ),
      ExtensionPoint(
        "command.themeSet", "Theme set", ExtensionPointKind.COMMAND, "App theme",
        "Apply your accent/surface hex colors (contrast-safe, reverted on disable).",
        "commands: [{op:\"themeSet\", accent, surface}]", listOf("ui.theme"),
      ),
      ExtensionPoint(
        "command.themeClear", "Theme clear", ExtensionPointKind.COMMAND, "App theme",
        "Remove your theme tokens.", "commands: [{op:\"themeClear\"}]", listOf("ui.theme"),
      ),
      ExtensionPoint(
        "command.toolRun", "Tool run", ExtensionPointKind.COMMAND, "Tools hub",
        "Open a whitelisted in-app tool after user confirmation.",
        "commands: [{op:\"toolRun\", toolId}]", listOf("tools.run"),
      ),
      ExtensionPoint(
        "command.network.request", "Network request", ExtensionPointKind.COMMAND, "Network",
        "Host-executed https GET/POST to your manifest allowedDomains; result as ctx.networkResult next run.",
        "commands: [{op:\"network.request\", url, method, headers, body}] + allowedDomains",
        listOf("network.request"),
      ),
      // ── Capabilities / surfaces ──
      ExtensionPoint(
        "ctx.player", "Player snapshot", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Live player state snapshot in ctx.player.",
        "declare player.control (or queue.write)", listOf("player.control"),
      ),
      ExtensionPoint(
        "ctx.queue", "Queue snapshot", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Playback queue snapshot in ctx.queue.", "declare queue.write", listOf("queue.write"),
      ),
      ExtensionPoint(
        "ctx.library", "Library snapshot", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Read-only media library snapshot in ctx.library.",
        "declare library.read", listOf("library.read"),
      ),
      ExtensionPoint(
        "ctx.subtitles", "Subtitles snapshot", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Subtitle tracks + active line in ctx.subtitles.",
        "declare subtitles.read", listOf("subtitles.read"),
      ),
      ExtensionPoint(
        "ctx.downloads", "Downloads snapshot", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Downloads snapshot in ctx.downloads (no URLs/headers).",
        "declare downloads.read", listOf("downloads.read"),
      ),
      ExtensionPoint(
        "ctx.storage", "Private storage", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Per-plugin key/value storage: read ctx.storage, write via result storage mutations.",
        "declare storage.private", listOf("storage.private"),
      ),
      ExtensionPoint(
        "ctx.settings", "Own settings", ExtensionPointKind.CAPABILITY, "JS ctx + Plugins UI",
        "Declare settings in the manifest; host renders them and passes ctx.settings.",
        "manifest settings[] + settings.own", listOf("settings.own"),
      ),
      ExtensionPoint(
        "ctx.networkResult", "Network result", ExtensionPointKind.CAPABILITY, "JS ctx",
        "Outcome of your last network.request (status, headers, body, truncated).",
        "declare network.request + allowedDomains", listOf("network.request"),
      ),
      ExtensionPoint(
        "ctx.pickedFile", "Picked file", ExtensionPointKind.CAPABILITY, "JS ctx",
        "File the user picked for you (uri/name/mime/size).",
        "declare files.pick", listOf("files.pick"),
      ),
      ExtensionPoint(
        "result.bookmark", "Bookmark result", ExtensionPointKind.CAPABILITY, "Player",
        "Return type=bookmark to save a scene bookmark at the current position.",
        "return JSON.stringify({type:\"bookmark\", text})", listOf("markers.write"),
      ),
      ExtensionPoint(
        "result.panel", "Panel result", ExtensionPointKind.CAPABILITY, "Player More sheet",
        "Return panel lines rendered in the player panel surface.",
        "return JSON.stringify({type:\"panel\", text, panelLines:[...]})", listOf("ui.panel"),
      ),
      ExtensionPoint(
        "result.toast", "Toast result", ExtensionPointKind.CAPABILITY, "App",
        "Return a short string or type=toast to show a message.",
        "return \"text\" or JSON.stringify({type:\"toast\", text})", listOf("ui.action"),
      ),
    )

  fun byId(id: String): ExtensionPoint? = points.firstOrNull { it.id == id }

  /** Points a dynamic UI contribution may target. */
  val uiPoints: List<ExtensionPoint> =
    points.filter { it.kind == ExtensionPointKind.UI_POINT || it.kind == ExtensionPointKind.ACTION_SLOT }

  fun isUiPoint(id: String): Boolean = uiPoints.any { it.id == id }
}

/**
 * One dynamic UI element a bundle contributes to an extension point.
 * Rendered by the host (PluginContributionHost) with the plugin's own
 * colors; button/toggle/slider interactions run [actionId] through the same
 * broker-checked BundleActions.execute path as player slot buttons.
 */
/**
 * Declarative component types the host renders natively (Compose) from a
 * manifest contribution. No plugin code runs during rendering; interactions
 * dispatch [PluginContribution.actionId] through the broker-checked
 * BundleActions.execute path.
 */
internal object PluginContributionTypes {
  val ALL =
    setOf(
      "button", "text", "toggle", "slider", "card", "list", "dialog",
      "input", "progress", "divider", "row", "column", "grid", "page",
    )
  /** Types that must name a declared manifest action. */
  val INTERACTIVE = setOf("button", "toggle", "slider", "list", "dialog", "input")
  /**
   * Types whose [PluginContribution.children] form a designed layout.
   * `page` renders as an entry button at its point and opens a full-screen
   * surface holding its children — the plugin's own page/tool UI. It is a
   * host-rendered surface, not a navigation route/tab (see docs).
   */
  val CONTAINERS = setOf("card", "dialog", "row", "column", "grid", "page")
  /** Types allowed only at the top level (never nested inside a container). */
  val TOP_LEVEL_ONLY = setOf("dialog", "page")
  /**
   * Live data bindings for text/progress elements, evaluated host-side
   * against the real playback session (no plugin code runs): the bound
   * value replaces the element's static text (text) or drives the bar
   * fraction (progress, playback.position only).
   */
  val BINDINGS =
    setOf("", "media.title", "playback.state", "playback.position", "playback.percent")
  /** Visibility rules evaluated host-side against live playback state. */
  val VISIBILITY = setOf("always", "playing", "paused", "hasMedia", "noMedia")
  /** Text alignment values for [PluginContribution.align]. */
  val ALIGN = setOf("start", "center", "end")
  const val MAX_DEPTH = 5
  const val MAX_CHILDREN = 24
  const val MAX_ITEMS = 50
  const val MAX_COLUMNS = 4

  /** One-line catalog description per type; keys must cover [ALL] exactly. */
  val DESCRIPTIONS: Map<String, String> =
    linkedMapOf(
      "button" to "Tappable button; tap runs actionId.",
      "text" to "Title + body text block in your colors.",
      "toggle" to "On/off switch; value persists and is passed to actionId.",
      "slider" to "Numeric slider (minValue..maxValue); value passed to actionId.",
      "card" to "Surface with title, text, bullet items and nested children.",
      "list" to "Tappable rows from items; tapped row text passed to actionId.",
      "dialog" to "Button opening a confirmation dialog (top level only).",
      "input" to "Text field + submit button; typed text passed to actionId and persisted.",
      "progress" to "Progress bar showing initialValue within minValue..maxValue.",
      "divider" to "Horizontal separator line (title may be empty text).",
      "row" to "Horizontal layout container for children (spacingDp gap).",
      "column" to "Vertical layout container for children (spacingDp gap).",
      "grid" to "Grid layout container for children (columns 1..4).",
      "page" to "Entry button opening your own full-screen page/tool built from children (top level only).",
    )
}

@Serializable
data class PluginContribution(
  /** Extension point ID from ExtensionPointRegistry.uiPoints. */
  val point: String,
  /** One of PluginContributionTypes.ALL. */
  val type: String = "button",
  val title: String,
  val text: String = "",
  /**
   * Manifest action to run on tap/toggle/slider/list-row/dialog-confirm.
   * Required for interactive types; optional for text/card (card shows an
   * action button only when set).
   */
  val actionId: String = "",
  /** #RRGGBB or #AARRGGBB text/accent color; empty = theme default. */
  val colorHex: String = "",
  /** #RRGGBB or #AARRGGBB background color; empty = theme default. */
  val backgroundHex: String = "",
  /** Slider range / toggle+slider initial value. */
  val minValue: Double = 0.0,
  val maxValue: Double = 100.0,
  val initialValue: Double = 0.0,
  /**
   * Stable per-plugin ID used for user placement/pinning/reorder overrides.
   * Empty = host derives one from actionId+type+title (older manifests).
   */
  val id: String = "",
  /** Rows for list, bullet lines for card/dialog. Tapping a list row runs
   * [actionId] with the row text stored as the ui value. */
  val items: List<String> = emptyList(),
  /** Nested components rendered inside a container/page (bounded depth/count). */
  val children: List<PluginContribution> = emptyList(),
  /** always | playing | paused | hasMedia | noMedia */
  val visibility: String = "always",
  /** Confirm-button label for dialog; empty = "OK". */
  val confirmLabel: String = "",
  /** Placeholder hint for input; empty = none. */
  val placeholder: String = "",
  /** Corner radius in dp for surfaces/buttons; 0 = host default. */
  val cornerRadiusDp: Int = 0,
  /** Inner padding in dp for surfaces/containers; 0 = host default. */
  val paddingDp: Int = 0,
  /** Gap between children in dp for row/column/grid/page; 0 = host default. */
  val spacingDp: Int = 0,
  /** Column count for grid (1..4); ignored by other types. */
  val columns: Int = 2,
  /** start | center | end — text/content alignment where applicable. */
  val align: String = "start",
  /**
   * Live data binding (PluginContributionTypes.BINDINGS), text/progress
   * only: media.title | playback.state | playback.position |
   * playback.percent. Empty = static title/text/initialValue.
   */
  val bind: String = "",
)
