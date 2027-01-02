// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import java.io.File
import java.io.IOException
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Mediated per-profile, per-plugin KV storage bridge (T-04/T-17).
 * Enforces key hygiene only: there is no artificial per-profile, per-plugin,
 * key or value size cap. The single space gate is the device volume's actual
 * free space (via [PluginInvocationBroker]); a genuinely full disk fails the
 * write with a clear "storage is full" error instead of a quota message.
 */
internal object PluginStorageBridge {
  const val DISK_FULL_MESSAGE =
    "Device storage is full: not enough free space to save plugin data. Free up space and try again."

  private val keyRegex = Regex("^[A-Za-z0-9_.-]{1,64}$")
  private val json = Json { ignoreUnknownKeys = true }

  private fun sanitize(segment: String): String =
    segment.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80).ifBlank { "default" }

  private fun fileFor(baseDir: File, profileId: String, pluginId: String): File =
    File(File(baseDir, "ondalira_plugin_storage/${sanitize(profileId)}"), "${sanitize(pluginId)}.json")

  fun readMap(baseDir: File, profileId: String, pluginId: String): Map<String, String> {
    val file = fileFor(baseDir, profileId, pluginId)
    if (!file.isFile) return emptyMap()
    return runCatching {
      json.decodeFromString<Map<String, String>>(file.readText(Charsets.UTF_8))
    }.getOrDefault(emptyMap())
  }

  fun applyMutationsInDir(
    baseDir: File,
    profileId: String,
    pluginId: String,
    setEntries: Map<String, String>,
    removeKeys: List<String>,
    quotaCheck: (deltaBytes: Long) -> Boolean = { true },
  ): Result<Map<String, String>> =
    runCatching {
      val current = readMap(baseDir, profileId, pluginId).toMutableMap()
      val prevBytes = json.encodeToString(current as Map<String, String>).toByteArray(Charsets.UTF_8).size
      for (k in removeKeys) {
        current.remove(k)
      }
      for ((k, v) in setEntries) {
        require(keyRegex.matches(k)) { "Invalid storage key" }
        current[k] = v
      }
      val encoded = json.encodeToString(current as Map<String, String>).toByteArray(Charsets.UTF_8)
      val delta = (encoded.size - prevBytes).coerceAtLeast(0).toLong()
      check(quotaCheck(delta)) { DISK_FULL_MESSAGE }
      val target = fileFor(baseDir, profileId, pluginId)
      if (current.isEmpty()) {
        val _ = target.delete()
      } else {
        target.parentFile?.mkdirs()
        try {
          target.writeBytes(encoded)
        } catch (e: IOException) {
          // A write that still fails because the volume filled up between the
          // space check and the write gets the same clear error, not a raw
          // "No space left on device" leaking to the player.
          if ((baseDir.exists() && baseDir.usableSpace < encoded.size.toLong()) ||
            e.message?.contains("No space", ignoreCase = true) == true
          ) {
            error(DISK_FULL_MESSAGE)
          }
          throw e
        }
      }
      current.toMap()
    }

  fun applyMutations(
    context: Context,
    profileId: String,
    pluginId: String,
    setEntries: Map<String, String>,
    removeKeys: List<String>,
  ): Result<Map<String, String>> =
    applyMutationsInDir(
      baseDir = context.filesDir,
      profileId = profileId,
      pluginId = pluginId,
      setEntries = setEntries,
      removeKeys = removeKeys,
      quotaCheck = { delta -> PluginInvocationBroker.checkProfileStorageQuota(context, delta).withinLimit },
    )
}

/**
 * Identity of an on-disk bundle file for the execute-path cache: a cached
 * entry source is reused only while path, size and modification time are
 * unchanged AND the installed-bundle record still expects the same archive
 * hash, manifest and entry file. Any change is a cache miss and the archive
 * is fully re-hashed and re-inspected before anything runs.
 */
internal data class BundleFileFingerprint(
  val path: String,
  val sizeBytes: Long,
  val modifiedMs: Long,
  val sha256: String,
  val manifest: PluginManifestV2,
)

internal fun bundleFileFingerprint(bundle: InstalledBundleV2, file: File): BundleFileFingerprint =
  BundleFileFingerprint(
    path = file.canonicalPath,
    sizeBytes = file.length(),
    modifiedMs = file.lastModified(),
    sha256 = bundle.sha256,
    manifest = bundle.manifest,
  )

/**
 * Small thread-safe LRU of verified bundle entry sources, so repeated taps
 * on an unchanged bundle skip the full-archive hash + zip inspection + entry
 * scan. Verification itself happens outside the lock (a concurrent duplicate
 * verification is harmless); only the map access is synchronized.
 */
internal class BundleEntryCache(private val maxEntries: Int = 8) {
  private val entries = LinkedHashMap<BundleFileFingerprint, String>(16, 0.75f, true)

  @Synchronized
  fun get(fingerprint: BundleFileFingerprint): String? = entries[fingerprint]

  @Synchronized
  fun put(fingerprint: BundleFileFingerprint, entrySource: String) {
    entries[fingerprint] = entrySource
    while (entries.size > maxEntries) {
      // Access-order LinkedHashMap: the first key is the eldest entry.
      entries.remove(entries.keys.first())
    }
  }

  @Synchronized
  fun clear() = entries.clear()

  @Synchronized
  fun size(): Int = entries.size
}

/**
 * Supports chapter/more/panel-slot actions (no actions-per-bundle count limit).
 * Runtimes:
 * - `recipe-json`: declarative bookmark recipe
 * - `js-module`: isolated AndroidX JavaScriptSandbox supporting `onPosition(positionMs)`,
 *   generic `onAction(ctx, action)` with mediated KV storage, and optional `onEvent(ctx, event)` lifecycle hook
 *   (no ambient filesystem/network; network only via the mediated,
 *   allowedDomains-gated `network.request` host command). The entry file may contain
 *   helpers and multiple top-level functions/constants alongside the one
 *   entry function; imports and async functions are rejected with a clear
 *   error (see wrapJsEntry).
 */
internal object BundleActions {

  enum class JsEntryKind { ON_POSITION, ON_ACTION, ON_EVENT }

  data class DecodedBundleAction(
    val spec: PluginActionSpec,
    val playerAction: PlayerAction,
    val jsEntryKind: JsEntryKind = JsEntryKind.ON_POSITION,
    val allowsBookmarkWrite: Boolean = false,
  )

  /** One decoded JS entry: which entry point it is and the sandbox body. */
  internal data class JsEntry(val kind: JsEntryKind, val body: String)

  private val entryCache = BundleEntryCache()

  internal fun clearEntryCacheForTests() = entryCache.clear()

  /** Player UI slots a bundle action button can render in. */
  const val SLOT_PLAYER_MORE = "player.more"
  const val SLOT_PLAYER_CHAPTERS = "player.chapters"
  const val SLOT_PLAYER_PANEL = "player.panel"

  /**
   * Manifest action ids that are event subscriptions, not buttons: the host
   * dispatches them automatically (PluginPlaybackEventBridge) when the
   * bundle also declares `events.subscribe`. They must never render as
   * tappable player buttons. Keep in sync with PluginPlaybackEvent.actionId.
   */
  val EVENT_ACTION_IDS =
    setOf(
      "playback_started",
      "playback_paused",
      "playback_resumed",
      "playback_completed",
      "chapter_changed",
      "track_changed",
    )

  /**
   * Button actions for one player slot, in manifest order. Event
   * subscriptions are excluded from every slot; an action renders only in
   * the slot its manifest declares (`player.more` in the More sheet,
   * `player.chapters` in the Chapters sheet, `player.panel` in the More
   * sheet where its panel surface lives).
   */
  fun actionsForSlot(m: PluginManifestV2, slot: String): List<PluginActionSpec> =
    m.actions.filter { it.slot == slot && it.id !in EVENT_ACTION_IDS }

  /**
   * Whether the user may activate this bundle at all: executable
   * ([supported]) or a declarative theme-json bundle whose tokens apply
   * live ([PluginThemeBundle]). Activation is not execution — a theme
   * bundle still never runs code, renders contributions or receives events;
   * every execution path keeps gating on [supported].
   */
  fun activatable(m: PluginManifestV2): Boolean =
    supported(m) || PluginThemeBundle.isEligible(m)

  fun supported(m: PluginManifestV2): Boolean {
    if (m.actions.isEmpty()) return false
    if (m.actions.map { it.id }.distinct().size != m.actions.size) return false
    val validActions = m.actions.all { button ->
      button.id.isNotBlank() &&
        button.slot in setOf("player.more", "player.chapters", "player.panel") &&
        button.title.isNotBlank() && button.title.length <= 40
    }
    if (!validActions) return false
    if (m.allowedDomains.isNotEmpty() && "network.request" !in m.permissions) return false
    if ("network.request" in m.permissions &&
      PluginNetworkPolicy.usableAllowedDomains(m.allowedDomains).isEmpty()
    ) {
      return false
    }
    val perms = m.permissions.toSet()
    // A panel-slot action needs the ui.panel capability; declared settings
    // need settings.own. Both are real host capabilities (increment 2).
    if (m.actions.any { it.slot == "player.panel" } && "ui.panel" !in perms) return false
    if (m.settings.isNotEmpty() && "settings.own" !in perms) return false
    // Dynamic UI contributions: real extension point, known declarative
    // component type (PluginContributionTypes.ALL, incl. row/column/grid
    // layouts, input/progress/divider and full-screen page), valid colors
    // and style ranges, interactive elements must name a declared action,
    // nested children bounded (depth/count) so a manifest cannot declare an
    // unbounded layout tree, and explicit contribution ids unique per plugin
    // (user placement overrides key on them).
    val hexColor = Regex("^#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    val contributionId = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")
    val actionIds = m.actions.map { it.id }.toSet()
    fun contributionValid(c: PluginContribution, depth: Int): Boolean {
      if (depth > PluginContributionTypes.MAX_DEPTH) return false
      if (!ExtensionPointRegistry.isUiPoint(c.point)) return false
      if (c.type !in PluginContributionTypes.ALL) return false
      // Pure-layout types may omit the heading; everything else needs one.
      if (c.title.isBlank() && c.type !in setOf("row", "column", "grid", "divider")) return false
      if (c.title.length > 60 || c.text.length > 500) return false
      if (c.colorHex.isNotEmpty() && !hexColor.matches(c.colorHex)) return false
      if (c.backgroundHex.isNotEmpty() && !hexColor.matches(c.backgroundHex)) return false
      if (c.type in PluginContributionTypes.INTERACTIVE && c.actionId !in actionIds) return false
      if (c.actionId.isNotEmpty() && c.actionId !in actionIds) return false
      if ((c.type == "slider" || c.type == "progress") && !(c.minValue < c.maxValue)) {
        return false
      }
      // Containers/page must actually contain their designed layout. (Stray
      // children on leaf types stay tolerated for old manifests; the host
      // renderer ignores them there.)
      if (c.type in setOf("row", "column", "grid", "page") && c.children.isEmpty()) return false
      if (c.placeholder.length > 60) return false
      if (c.cornerRadiusDp !in 0..48 || c.paddingDp !in 0..48 || c.spacingDp !in 0..48) {
        return false
      }
      if (c.columns !in 1..PluginContributionTypes.MAX_COLUMNS) return false
      if (c.align !in PluginContributionTypes.ALIGN) return false
      if (!c.minValue.isFinite() || !c.maxValue.isFinite() || !c.initialValue.isFinite()) {
        return false
      }
      if (c.id.isNotEmpty() && !contributionId.matches(c.id)) return false
      if (c.visibility !in PluginContributionTypes.VISIBILITY) return false
      // Live binding: known key, text/progress only (progress drives its
      // fraction from playback.position; other keys are text values).
      if (c.bind !in PluginContributionTypes.BINDINGS) return false
      if (c.bind.isNotEmpty() && c.type !in setOf("text", "progress")) return false
      if (c.type == "progress" && c.bind.isNotEmpty() && c.bind != "playback.position") {
        return false
      }
      if (c.confirmLabel.length > 24) return false
      if (c.items.size > PluginContributionTypes.MAX_ITEMS) return false
      if (c.items.any { it.isBlank() || it.length > 120 }) return false
      if (c.type == "list" && c.items.isEmpty()) return false
      if (c.children.size > PluginContributionTypes.MAX_CHILDREN) return false
      // Children render inside their parent at the parent's point; a dialog
      // or page inside a container would trap focus / stack surfaces, so
      // both stay top-level only.
      if (c.children.any { it.type in PluginContributionTypes.TOP_LEVEL_ONLY || it.point != c.point }) {
        return false
      }
      return c.children.all { contributionValid(it, depth + 1) }
    }
    if (m.contributions.any { !contributionValid(it, 1) }) return false
    val explicitIds = m.contributions.map { it.id }.filter { it.isNotEmpty() }
    if (explicitIds.distinct().size != explicitIds.size) return false
    val required = setOf("player.read", "ui.action")
    // Only permissions with a real host capability may be declared by an
    // executable bundle. network.request has a real mediated bridge
    // (PluginNetworkBridge, allowedDomains-gated); every known permission
    // has a real capability (see PluginPermissionBroker).
    val optional = setOf(
      "markers.write", "storage.private", "events.subscribe",
      "player.control", "queue.write", "library.read", "library.edit",
      "files.pick", "files.export", "ui.panel", "ui.theme",
      "subtitles.read", "subtitles.write", "downloads.read",
      "downloads.enqueue", "tools.run", "settings.own", "network.request",
    )
    return when (m.runtime) {
      "recipe-json" -> perms == required + "markers.write"
      "js-module", "lua-restricted", "wasm" -> perms.containsAll(required) && (perms - required).all { it in optional }
      else -> false
    }
  }

  fun decode(bundle: InstalledBundleV2, bytes: ByteArray): PlayerAction =
    decodeAction(bundle, bytes, bundle.manifest.actions.first().id).playerAction

  fun decodeAction(bundle: InstalledBundleV2, bytes: ByteArray, actionId: String? = null): DecodedBundleAction {
    val m = bundle.manifest
    require(supported(m) && PluginPlatformV2.sha256Hex(bytes) == bundle.sha256)
    require(PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow().manifest == m)
    val source = ZipInputStream(bytes.inputStream()).use { zip ->
      while (checkNotNull(zip.nextEntry).name != m.entry) zip.closeEntry()
      zip.readBytes().let { if (m.runtime == "wasm") java.util.Base64.getEncoder().encodeToString(it) else it.decodeToString(throwOnInvalidSequence = true) }
    }
    return decodeFromSource(bundle, source, actionId)
  }

  /**
   * File-based decode for large bundles: streamed hash + streamed inspect +
   * streamed entry read; asset bytes are never loaded into memory. An
   * unchanged file (same path/size/mtime, same expected hash and manifest)
   * reuses the previously verified entry source from [entryCache] instead of
   * re-hashing and re-inspecting the whole archive on every tap; any change
   * to the file or the bundle record re-verifies from scratch.
   */
  fun decodeActionFromFile(bundle: InstalledBundleV2, file: File, actionId: String? = null): DecodedBundleAction {
    val m = bundle.manifest
    require(supported(m))
    val fingerprint = bundleFileFingerprint(bundle, file)
    val cachedSource = entryCache.get(fingerprint)
    val source =
      if (cachedSource != null) {
        cachedSource
      } else {
        require(PluginPlatformV2.sha256Hex(file) == bundle.sha256)
        require(PluginPlatformV2.inspectBundleArchiveFile(file).getOrThrow().manifest == m)
        val entryBytes = checkNotNull(PluginPlatformV2.readEntryBytes(file, m.entry)) {
          "Manifest entry file not found in archive: ${m.entry}"
        }
        val verifiedSource = if (m.runtime == "wasm") java.util.Base64.getEncoder().encodeToString(entryBytes) else entryBytes.decodeToString(throwOnInvalidSequence = true)
        // Cache only if the file did not change while it was being verified.
        if (file.length() == fingerprint.sizeBytes && file.lastModified() == fingerprint.modifiedMs) {
          entryCache.put(fingerprint, verifiedSource)
        }
        verifiedSource
      }
    return decodeFromSource(bundle, source, actionId)
  }

  private fun decodeFromSource(bundle: InstalledBundleV2, source: String, actionId: String?): DecodedBundleAction {
    val m = bundle.manifest
    val spec =
      if (actionId == null) m.actions.first()
      else requireNotNull(m.actions.firstOrNull { it.id == actionId }) { "Action not declared in manifest" }
    val allowsWrite = "markers.write" in m.permissions
    return if (m.runtime == "lua-restricted" || m.runtime == "wasm") {
      DecodedBundleAction(
        spec = spec,
        playerAction = PlayerAction(1, "action", spec.title, spec.title, m.runtime, source),
        jsEntryKind = JsEntryKind.ON_ACTION,
        allowsBookmarkWrite = allowsWrite,
      )
    } else if (m.runtime == "recipe-json") {
      val recipe = Json.decodeFromString(SceneRecipe.serializer(), source)
      DecodedBundleAction(
        spec = spec,
        playerAction = PlayerAction(1, "recipe", spec.title, recipe.label, "bookmark"),
        allowsBookmarkWrite = true,
      )
    } else {
      val entry = wrapJsEntry(source)
      val operation =
        when (entry.kind) {
          JsEntryKind.ON_POSITION -> "position"
          JsEntryKind.ON_ACTION -> "action"
          JsEntryKind.ON_EVENT -> "event"
        }
      DecodedBundleAction(
        spec = spec,
        playerAction = PlayerAction(1, operation, spec.title, spec.title, "javascript", entry.body),
        jsEntryKind = entry.kind,
        allowsBookmarkWrite = entry.kind == JsEntryKind.ON_ACTION && allowsWrite,
      )
    }
  }

  // ── JS entry wrapping ─────────────────────────────────────────────────────
  // The sandbox evaluates a plain function body: TimeScript wraps it as
  // (function(ctx, action){ 'use strict'; <body> })(ctx, action) (or the
  // positionMs / event equivalents). A plugin entry file is therefore turned
  // into such a body by stripping `export` markers, keeping every helper /
  // top-level declaration in the same file, and appending a return call to
  // the one entry function. The old exact single-function format is just the
  // smallest case of this and keeps working unchanged.

  private val jsImportRegex =
    Regex("""(?m)(?:^[ \t]*import(?=[\s{*'"]))|(?:\bimport\s*(?:\(|\.))|(?:\bexport\s*(?:\{[^}]*\}|\*(?:\s+as\s+[A-Za-z_$][\w$]*)?)\s+from\b)""")
  private val jsAsyncRegex =
    Regex("""(?<![\w$.])async\s+function\b|(?<![\w$.])async\s*\((?:[^()]|\([^()]*\))*\)\s*=>|(?<![\w$.])async\s+[A-Za-z_$][\w$]*\s*=>|(?<![\w$.])async\s+[A-Za-z_$][\w$]*\s*\(""")
  private val jsEntryFunctionRegex =
    Regex("""(?<![\w$.])(?:export\s+(?:default\s+)?)?function\s*(\*)?\s*(onAction|onPosition|onEvent)\s*\(""")
  private val jsEntryVariableRegex =
    Regex("""(?<![\w$.])(?:export\s+)?(?:const|let|var)\s+(onAction|onPosition|onEvent)\s*=\s*(?:function\s*(\*)?|\((?:[^()]|\([^()]*\))*\)\s*=>|[A-Za-z_$][\w$]*\s*=>)""")
  private val jsExportListRegex = Regex("""(?<![\w$.])export\s*\{[^}]*\}\s*;?""")
  private val jsExportDefaultNameRegex =
    Regex("""(?m)(?<![\w$.])export\s+default\s+[A-Za-z_$][\w$]*(?:\s*;|\s*$)""")
  private val jsExportDefaultDeclRegex =
    Regex("""(?<![\w$.])export\s+default\s+(?=(?:async\s+)?(?:function|class)\b)""")
  private val jsExportKeywordRegex =
    Regex("""(?<![\w$.])export\s+(?=(?:async\s+)?(?:function|class|const|let|var)\b)""")
  private val jsAnyExportRegex = Regex("""(?<![\w$.])export\b""")

  /**
   * Turns a js-module entry file into a sandbox body. Helpers and multiple
   * top-level functions/constants in the same file are allowed; exactly one
   * entry (`onAction`, `onPosition` or `onEvent`, as a function declaration
   * or a const/let/var function/arrow) must be defined. Imports cannot work
   * in the sandbox and async functions cannot be awaited by it, so both are
   * rejected here with a clear message instead of an obscure sandbox error.
   */
  internal fun wrapJsEntry(source: String): JsEntry {
    val code = if (source.startsWith("#!")) source.substringAfter('\n', "") else source
    val masked = maskJsStringsAndComments(code)
    if (jsImportRegex.containsMatchIn(masked)) {
      error(
        "Plugin imports are not supported: the plugin sandbox cannot load modules. " +
          "Remove import statements and put all code, including helpers, in the entry file.",
      )
    }
    if (jsAsyncRegex.containsMatchIn(masked)) {
      error(
        "Async plugin functions are not supported: the plugin sandbox runs synchronously " +
          "and cannot await a Promise. Make the entry function and its helpers synchronous.",
      )
    }
    val declarations =
      jsEntryFunctionRegex.findAll(masked).map { it.groupValues[2] to (it.groupValues[1] == "*") } +
        jsEntryVariableRegex.findAll(masked).map { it.groupValues[1] to (it.groupValues[2] == "*") }
    val entries = declarations.toList()
    if (entries.isEmpty()) {
      error(
        "Unsupported JS bundle entry; define exactly one entry function: " +
          "onAction(ctx, action), onPosition(positionMs), or onEvent(ctx, event) " +
          "(helpers in the same file are fine).",
      )
    }
    if (entries.size > 1) {
      error(
        "Unsupported JS bundle entry; define exactly one entry function, " +
          "found ${entries.joinToString(", ") { it.first }}.",
      )
    }
    val (entryName, isGenerator) = entries.single()
    if (isGenerator) {
      error(
        "Generator plugin entry '$entryName' is not supported: the plugin sandbox " +
          "needs the entry's return value directly. Return the value instead of yielding it.",
      )
    }
    val kind =
      when (entryName) {
        "onAction" -> JsEntryKind.ON_ACTION
        "onPosition" -> JsEntryKind.ON_POSITION
        else -> JsEntryKind.ON_EVENT
      }
    // Strip export markers at the exact offsets found in the masked copy
    // (same length as the source, so offsets line up; exports inside
    // strings/comments/regexes are masked out and never touched).
    val removals =
      (jsExportListRegex.findAll(masked) + jsExportDefaultNameRegex.findAll(masked) +
        jsExportDefaultDeclRegex.findAll(masked) + jsExportKeywordRegex.findAll(masked))
        .map { it.range }
        .sortedByDescending { it.first }
    var transformed = code
    var maskedTransformed = masked
    for (range in removals) {
      transformed = transformed.removeRange(range)
      maskedTransformed = maskedTransformed.removeRange(range)
    }
    if (jsAnyExportRegex.containsMatchIn(maskedTransformed)) {
      error(
        "Unsupported export in JS bundle entry; export the named entry function " +
          "(onAction, onPosition, or onEvent) instead of a default or re-exported value.",
      )
    }
    // Capture the wrapper arguments first so a top-level helper that happens
    // to share a name with them cannot shadow what the entry receives.
    val captureAndCall =
      when (kind) {
        JsEntryKind.ON_POSITION ->
          "const __ondalira_positionMs = positionMs;" to "return onPosition(__ondalira_positionMs);"
        JsEntryKind.ON_ACTION ->
          "const __ondalira_ctx = ctx; const __ondalira_action = action;" to
            "return onAction(__ondalira_ctx, __ondalira_action);"
        JsEntryKind.ON_EVENT ->
          "const __ondalira_ctx = ctx; const __ondalira_event = event;" to
            "return onEvent(__ondalira_ctx, __ondalira_event);"
      }
    val body = captureAndCall.first + "\n" + transformed.trim() + "\n" + captureAndCall.second
    return JsEntry(kind, body)
  }

  /**
   * Same-length copy of [code] with string, template-literal text, comment
   * and regex-literal contents blanked to spaces (newlines kept), so entry /
   * import / async / export detection only ever sees real code. Template
   * `${...}` interpolations are code and stay visible.
   */
  private enum class JsMaskFrameKind { CODE, TEMPLATE, STRING, LINE_COMMENT, BLOCK_COMMENT, REGEX }

  private fun maskJsStringsAndComments(code: String): String {
    class Frame(
      val kind: JsMaskFrameKind,
      val interpolation: Boolean = false,
      val quote: Char = '"',
    ) {
      var braceDepth = 0
      var inClass = false
    }

    val out = code.toCharArray()
    fun blank(index: Int) {
      if (out[index] != '\n') out[index] = ' '
    }
    val stack = ArrayDeque<Frame>()
    stack.addLast(Frame(JsMaskFrameKind.CODE))
    var prevSignificant: Char? = null
    var prevWord = ""
    val currentWord = StringBuilder()
    fun noteCodeChar(c: Char) {
      if (c.isLetterOrDigit() || c == '_' || c == '$') {
        currentWord.append(c)
      } else {
        if (currentWord.isNotEmpty()) {
          prevWord = currentWord.toString()
          currentWord.clear()
        }
      }
      if (!c.isWhitespace()) prevSignificant = c
    }
    fun regexAllowedHere(): Boolean {
      val prev = prevSignificant ?: return true
      if (prev.isLetterOrDigit() || prev == '_' || prev == '$') {
        val word = if (currentWord.isNotEmpty()) currentWord.toString() else prevWord
        return word in setOf(
          "return", "typeof", "case", "delete", "void", "in", "of", "new",
          "do", "else", "yield", "await",
        )
      }
      return prev in "(,=:[!&|?{};+-*%^~<>"
    }

    var i = 0
    while (i < code.length) {
      val c = code[i]
      val next = code.getOrNull(i + 1)
      val frame = stack.last()
      when (frame.kind) {
        JsMaskFrameKind.CODE -> when {
          c == '/' && next == '/' -> {
            blank(i); blank(i + 1); stack.addLast(Frame(JsMaskFrameKind.LINE_COMMENT)); i += 2
          }
          c == '/' && next == '*' -> {
            blank(i); blank(i + 1); stack.addLast(Frame(JsMaskFrameKind.BLOCK_COMMENT)); i += 2
          }
          c == '\'' || c == '"' -> {
            blank(i); stack.addLast(Frame(JsMaskFrameKind.STRING, quote = c)); i++
          }
          c == '`' -> {
            blank(i); stack.addLast(Frame(JsMaskFrameKind.TEMPLATE)); i++
          }
          c == '/' && regexAllowedHere() -> {
            blank(i); stack.addLast(Frame(JsMaskFrameKind.REGEX)); i++
          }
          c == '{' -> {
            frame.braceDepth++; noteCodeChar(c); i++
          }
          c == '}' && frame.interpolation && frame.braceDepth == 0 -> {
            blank(i); stack.removeLast(); i++
          }
          c == '}' -> {
            if (frame.braceDepth > 0) frame.braceDepth--
            noteCodeChar(c); i++
          }
          else -> {
            noteCodeChar(c); i++
          }
        }
        JsMaskFrameKind.TEMPLATE -> when {
          c == '\\' && next != null -> {
            blank(i); blank(i + 1); i += 2
          }
          c == '`' -> {
            blank(i); stack.removeLast(); noteCodeChar('"'); i++
          }
          c == '$' && next == '{' -> {
            blank(i); blank(i + 1); stack.addLast(Frame(JsMaskFrameKind.CODE, interpolation = true)); i += 2
          }
          else -> {
            blank(i); i++
          }
        }
        JsMaskFrameKind.STRING -> when {
          c == '\\' && next != null -> {
            blank(i); blank(i + 1); i += 2
          }
          c == frame.quote -> {
            blank(i); stack.removeLast(); noteCodeChar('"'); i++
          }
          c == '\n' -> {
            stack.removeLast(); i++
          }
          else -> {
            blank(i); i++
          }
        }
        JsMaskFrameKind.LINE_COMMENT -> {
          if (c == '\n') {
            stack.removeLast(); i++
          } else {
            blank(i); i++
          }
        }
        JsMaskFrameKind.BLOCK_COMMENT -> {
          if (c == '*' && next == '/') {
            blank(i); blank(i + 1); stack.removeLast(); i += 2
          } else {
            blank(i); i++
          }
        }
        JsMaskFrameKind.REGEX -> when {
          c == '\\' && next != null -> {
            blank(i); blank(i + 1); i += 2
          }
          c == '[' -> {
            frame.inClass = true; blank(i); i++
          }
          c == ']' -> {
            frame.inClass = false; blank(i); i++
          }
          c == '/' && !frame.inClass -> {
            blank(i); i++
            while (i < code.length && code[i].isLetter()) {
              blank(i); i++
            }
            stack.removeLast(); noteCodeChar('"')
          }
          c == '\n' -> {
            stack.removeLast(); i++
          }
          else -> {
            blank(i); i++
          }
        }
      }
    }
    return String(out)
  }

  fun available(context: Context): List<InstalledBundleV2> {
    PluginInvocationBroker.attach(context)
    if (QuickScene.prefs(context).getBoolean("paused", false)) return emptyList()
    val catalog = PluginBundleV2Store.all(context)
    return catalog.filter {
      it.enabled && it.grantScope in PluginPermissionBroker.grantingScopes &&
        // Revoking a required permission hides the plugin's UI entirely;
        // execution would be broker-denied anyway.
        "player.read" !in it.deniedPermissions && "ui.action" !in it.deniedPermissions &&
        !PluginWatchdog.isQuarantined(it) && !PluginInvocationBroker.isQuarantined(it.manifest.id) &&
        supported(it.manifest) && PluginRegistry.dependenciesSatisfied(it, catalog)
    }
  }

  // Grant decisions and all store mutations are serialized on the UI thread.
  // Permission denies and plugin failures are clear error results
  // (false to message), never thrown into the player: a broken or
  // under-permissioned plugin cannot crash the host.
  suspend fun execute(
    context: Context,
    bundle: InstalledBundleV2,
    position: Long,
    invocationId: String? = null,
    actionId: String? = null,
    snapshotSessionId: String? = null,
    activeSessionId: String? = null,
    durationMs: Long = 0L,
    mediaTitle: String = "",
  ): Pair<Boolean, String> {
    PluginInvocationBroker.attach(context)
    val id = bundle.manifest.id
    fun denied(reason: String): Pair<Boolean, String> {
      PluginActivityLog.record(context, id, "denied", reason)
      return false to reason
    }
    if (bundle !in available(context)) {
      return denied("Plugin unavailable: $id is disabled, denied, quarantined, paused or missing a dependency.")
    }
    // Permission broker gate, checked before any grant is consumed so a deny
    // never burns an "Allow once" grant.
    val gate = PluginPermissionBroker.checkAll(bundle, listOf("player.read", "ui.action"))
    if (gate is PluginPermissionBroker.Decision.Denied) return denied(gate.reason)
    val profileId = UserProfileStore.getActiveId(context)
    if ((snapshotSessionId != null || activeSessionId != null) &&
      !PluginInvocationBroker.isSessionCurrent(snapshotSessionId, activeSessionId)
    ) {
      return denied("Stale playback session rejected.")
    }
    if (invocationId != null && !PluginInvocationBroker.consumeInvocationId(invocationId)) {
      return denied("Duplicate action invocation rejected.")
    }
    // No storage quota gate here: plugin storage has no artificial cap, and
    // a full disk only refuses the actual storage write (clear error from
    // PluginStorageBridge), never the whole invocation.
    val canUseStorage = PluginPermissionBroker.isAllowed(bundle, "storage.private")
    val canWriteMarkers = PluginPermissionBroker.isAllowed(bundle, "markers.write")
    val once = bundle.grantScope == "Allow once"
    val claimed = if (once) bundle.copy(enabled = false, grantScope = "Deny") else bundle
    fun replace(old: InstalledBundleV2, next: InstalledBundleV2) {
      val entries = PluginBundleV2Store.all(context)
      check(old in entries)
      PluginBundleV2Store.saveAll(context, entries.map { if (it == old) next else it })
    }
    if (once) replace(bundle, claimed)
    val generation = PluginBundleV2Store.generation
    // Storage snapshot is only exposed with storage.private; mutations
    // without it are a permission deny, not a plugin failure.
    suspend fun applyStorage(set: Map<String, String>, remove: List<String>) {
      if (set.isEmpty() && remove.isEmpty()) return
      if (!canUseStorage) {
        throw PluginPermissionDenied(
          "Permission denied: $id tried to write plugin storage without declaring 'storage.private'.",
        )
      }
      withContext(Dispatchers.IO) {
        PluginStorageBridge.applyMutations(context, profileId, id, set, remove).getOrThrow()
      }
    }
    suspend fun storageSnapshot(): Map<String, String> =
      if (!canUseStorage) emptyMap()
      else withContext(Dispatchers.IO) { PluginStorageBridge.readMap(context.filesDir, profileId, id) }
    // Host-capability snapshots: each present in ctx only when its permission
    // is declared and granted; otherwise null (never fake data).
    suspend fun buildCtx(): ActionScriptContext {
      val canControl = PluginPermissionBroker.isAllowed(bundle, "player.control")
      val canQueue = PluginPermissionBroker.isAllowed(bundle, "queue.write")
      return ActionScriptContext(
        positionMs = position,
        durationMs = durationMs,
        title = mediaTitle.take(80),
        profile = profileId,
        storage = storageSnapshot(),
        player = if (canControl || canQueue) {
          withContext(Dispatchers.IO) { PluginHostCapabilities.playerSnapshot() }
        } else {
          null
        },
        queue = if (canQueue) PluginHostCapabilities.queueSnapshot() else null,
        library = if (PluginPermissionBroker.isAllowed(bundle, "library.read")) {
          withContext(Dispatchers.IO) { PluginHostCapabilities.librarySnapshot(context) }
        } else {
          null
        },
        subtitles = if (PluginPermissionBroker.isAllowed(bundle, "subtitles.read")) {
          withContext(Dispatchers.IO) { PluginHostCapabilities.subtitlesSnapshot() }
        } else {
          null
        },
        downloads = if (PluginPermissionBroker.isAllowed(bundle, "downloads.read")) {
          withContext(Dispatchers.IO) { PluginHostCapabilities.downloadsSnapshot(profileId) }
        } else {
          null
        },
        settings = if (PluginPermissionBroker.isAllowed(bundle, "settings.own")) {
          withContext(Dispatchers.IO) { PluginSettingsStore.read(context.filesDir, bundle.manifest) }
        } else {
          null
        },
        networkResult = if (PluginPermissionBroker.isAllowed(bundle, "network.request")) {
          PluginNetworkResultStore.latest(id)
        } else {
          null
        },
        pickedFile = if (PluginPermissionBroker.isAllowed(bundle, "files.pick")) {
          withContext(Dispatchers.IO) { PluginPickResultStore.read(context.filesDir, id) }
        } else {
          null
        },
      )
    }
    // Mediated write side: host commands, settings mutations and panel
    // publishing are broker-checked again here; a deny is a clear error
    // result, not a plugin failure/quarantine.
    suspend fun applyParsedExtras(parsed: ParsedActionReturn, panelTitle: String) {
      applyStorage(parsed.storageSet, parsed.storageRemove)
      if (parsed.settingsSet.isNotEmpty()) {
        val decision = PluginPermissionBroker.check(bundle, "settings.own")
        if (decision is PluginPermissionBroker.Decision.Denied) {
          throw PluginPermissionDenied(decision.reason)
        }
        withContext(Dispatchers.IO) {
          PluginSettingsStore.applyMutations(context.filesDir, bundle.manifest, parsed.settingsSet)
            .getOrElse { throw PluginPermissionDenied(it.message ?: "Settings update refused.") }
        }
      }
      if (parsed.commands.isNotEmpty()) {
        withContext(Dispatchers.IO) {
          PluginHostCapabilities.applyCommands(context, bundle, parsed.commands)
        }.getOrElse { throw PluginPermissionDenied(it.message ?: "Host command refused.") }
      }
      parsed.panelLines?.let { lines ->
        PluginPanelState.publish(bundle, panelTitle, lines)
          .getOrElse { throw PluginPermissionDenied(it.message ?: "Panel refused.") }
      }
    }
    try {
      val decoded = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "ondalira_plugins_v2/$id/package.vqp")
        require(file.isFile && file.length() > 0L) { "Plugin package missing on disk" }
        decodeActionFromFile(bundle, file, actionId)
      }
      check(generation == PluginBundleV2Store.generation)
      if (decoded.jsEntryKind == JsEntryKind.ON_EVENT) {
        val eventGate = PluginPermissionBroker.check(bundle, "events.subscribe")
        if (eventGate is PluginPermissionBroker.Decision.Denied) return denied(eventGate.reason)
      }
      if (!decoded.playerAction.script && decoded.playerAction.writes && !canWriteMarkers) {
        return denied("Permission denied: $id did not declare 'markers.write' in its manifest.")
      }
      val result: Pair<Boolean, String> =
        when {
          !decoded.playerAction.script -> decoded.playerAction.writes to decoded.playerAction.render(position)
          decoded.playerAction.operation == "lua-restricted" || decoded.playerAction.operation == "wasm" -> {
            val parsed = PluginRuntimeExec.run(decoded, buildCtx())
            check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
            applyParsedExtras(parsed, decoded.spec.title)
            parsed.writesBookmark to parsed.text
          }
          decoded.jsEntryKind == JsEntryKind.ON_ACTION -> {
            val parsed = TimeScript.runActionFull(
              context = context,
              body = decoded.playerAction.source.orEmpty(),
              ctx = buildCtx(),
              spec = ActionScriptSpec(decoded.spec.id, decoded.spec.slot, decoded.spec.title),
              canWriteBookmark = decoded.allowsBookmarkWrite && canWriteMarkers,
            )
            check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
            applyParsedExtras(parsed, decoded.spec.title)
            parsed.writesBookmark to parsed.text
          }
          decoded.jsEntryKind == JsEntryKind.ON_EVENT -> {
            val parsed = TimeScript.runEvent(
              context = context,
              body = decoded.playerAction.source.orEmpty(),
              ctx = buildCtx(),
              eventName = decoded.spec.id,
            )
            check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
            applyParsedExtras(parsed, decoded.spec.title)
            false to parsed.text
          }
          else -> false to TimeScript.run(context, decoded.playerAction, position)
        }
      check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
      if (claimed.failureCount != 0) replace(claimed, PluginWatchdog.onSuccess(claimed))
      PluginInvocationBroker.recordSuccess(id)
      PluginActivityLog.record(context, id, "chapter", "Action completed (${decoded.spec.id})")
      return result
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (e: PluginPermissionDenied) {
      return denied(e.message ?: "Permission denied.")
    } catch (e: Exception) {
      if (e.message == "Bookmark permission not granted") {
        return denied("Permission denied: $id tried to write a bookmark without 'markers.write'.")
      }
      // Error isolation: record/quarantine the failure, then hand the player
      // a clear error result instead of propagating the plugin's exception.
      if (generation == PluginBundleV2Store.generation) {
        PluginInvocationBroker.recordFailure(id)
        try {
          // Watchdog: repeated failures auto-disable + deny (quarantine).
          replace(claimed, PluginWatchdog.onFailure(claimed, TimeScript.reason(e)))
        } catch (_: Throwable) {
          // Best-effort quarantine bookkeeping; the error result below stands.
        }
        PluginActivityLog.record(context, id, "failed", TimeScript.reason(e))
      }
      return false to "Plugin error: ${TimeScript.reason(e)}"
    }
  }

  private class PluginPermissionDenied(message: String) : Exception(message)
}
