// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Increment 3 async host capabilities. The JS sandbox has no synchronous host
 * callback and SAF pickers / destructive confirmations are inherently async,
 * so these capabilities use a pending-request pattern:
 *
 * 1. The plugin returns a mediated command; the host broker-checks it
 *    (manifest + grant + enabled) and enqueues a [PluginPendingRequest].
 * 2. A host surface ([PluginRequestSurface], in the main navigator and in the
 *    player chapters drawer) shows the request with the plugin's identity.
 * 3. Only the user's explicit tap launches the SAF picker / executes the
 *    library edit / opens the tool. Dismissing drops the request.
 *
 * Pending requests are memory-only: process death drops them rather than
 * persisting plugin-supplied content (e.g. export text) at rest. Results that
 * must survive (picked file, theme tokens) have their own host stores below.
 */

internal enum class PluginPendingKind(val permission: String) {
  FILE_PICK("files.pick"),
  FILE_EXPORT("files.export"),
  LIBRARY_RENAME("library.edit"),
  LIBRARY_DELETE("library.edit"),
  LIBRARY_MOVE("library.edit"),
  TOOL_RUN("tools.run"),
}

internal data class PluginPendingRequest(
  val kind: PluginPendingKind,
  val pluginId: String,
  val pluginName: String,
  val createdAtMs: Long = System.currentTimeMillis(),
  /** Library item URI (library.edit) or export source URI (files.export). */
  val uri: String? = null,
  /** Display title of the target item / tool. */
  val title: String = "",
  /** libraryRename target file name. */
  val newName: String? = null,
  /** libraryMove destination folder (an existing library folder). */
  val destinationPath: String? = null,
  /** fileExport suggested file name; filePick unused. */
  val fileName: String? = null,
  /** filePick accepted type / fileExport document type. */
  val mimeType: String? = null,
  /** fileExport inline text content (mutually exclusive with [uri]). */
  val content: String? = null,
  /** toolRun whitelisted tool ID. */
  val toolId: String? = null,
) {
  /** One-line, user-facing description of exactly what will happen. */
  fun describe(): String =
    when (kind) {
      PluginPendingKind.FILE_PICK -> "Pick a file to share with this plugin"
      PluginPendingKind.FILE_EXPORT ->
        if (content != null) {
          "Export \"${fileName.orEmpty()}\" (${content.length} characters) to a location you choose"
        } else {
          "Export \"$title\" to a location you choose"
        }
      PluginPendingKind.LIBRARY_RENAME -> "Rename \"$title\" to \"${newName.orEmpty()}\""
      PluginPendingKind.LIBRARY_DELETE -> "Delete \"$title\" from your library"
      PluginPendingKind.LIBRARY_MOVE -> "Move \"$title\" to ${destinationPath.orEmpty()}"
      PluginPendingKind.TOOL_RUN -> "Open the \"$title\" tool"
    }
}

internal object PluginPendingRequests {
  // Bounded queue: a plugin cannot stack unbounded confirmation dialogs.
  const val MAX_PENDING = 8

  private val _pending = MutableStateFlow<List<PluginPendingRequest>>(emptyList())
  val pending: StateFlow<List<PluginPendingRequest>> = _pending.asStateFlow()

  /**
   * Broker-gated enqueue. The permission is derived from the request kind, so
   * a caller cannot enqueue a request under a permission it does not hold.
   */
  fun enqueue(bundle: InstalledBundleV2, request: PluginPendingRequest): Result<Unit> =
    runCatching {
      require(request.pluginId == bundle.manifest.id) { "Pending request plugin mismatch." }
      val decision = PluginPermissionBroker.check(bundle, request.kind.permission)
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      check(_pending.value.size < MAX_PENDING) {
        "Too many pending plugin requests; confirm or dismiss one first."
      }
      _pending.value = _pending.value + request
    }

  fun consume(request: PluginPendingRequest) {
    _pending.value = _pending.value - request
  }

  fun clear() {
    _pending.value = emptyList()
  }
}

// ── files.pick result delivery ──────────────────────────────────────────────

/** A file the user picked for a plugin; delivered as ctx.pickedFile next run. */
@Serializable
internal data class PluginPickedFile(
  val uri: String,
  val name: String,
  val mimeType: String,
  val sizeBytes: Long,
  val pickedAtMs: Long,
)

internal object PluginPickResultStore {
  private val json = Json { ignoreUnknownKeys = true }

  private fun sanitize(segment: String): String =
    segment.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80).ifBlank { "default" }

  private fun fileFor(baseDir: File, pluginId: String): File =
    File(File(baseDir, "ondalira_plugin_picks"), "${sanitize(pluginId)}.json")

  fun read(baseDir: File, pluginId: String): PluginPickedFile? {
    val file = fileFor(baseDir, pluginId)
    if (!file.isFile) return null
    return runCatching {
      json.decodeFromString(PluginPickedFile.serializer(), file.readText(Charsets.UTF_8))
    }.getOrNull()
  }

  fun write(baseDir: File, pluginId: String, picked: PluginPickedFile) {
    val target = fileFor(baseDir, pluginId)
    target.parentFile?.mkdirs()
    target.writeText(json.encodeToString(picked), Charsets.UTF_8)
  }
}

// ── ui.theme: plugin theme tokens ───────────────────────────────────────────

/**
 * Accent/surface tokens contributed by one plugin. Hex is `#RRGGBB` or
 * `#AARRGGBB`; the host theme derives contrast-safe colors from them (see
 * OndaliraTheme). Applied only while that plugin is enabled and granted, so
 * disabling/revoking/uninstalling reverts without touching stored tokens.
 */
@Serializable
internal data class PluginThemeTokens(
  val pluginId: String,
  val accentHex: String,
  val surfaceHex: String? = null,
)

internal object PluginThemeStore {
  private val json = Json { ignoreUnknownKeys = true }
  private val hexRegex = Regex("^#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")

  private val _tokens = MutableStateFlow<PluginThemeTokens?>(null)
  val tokens: StateFlow<PluginThemeTokens?> = _tokens.asStateFlow()
  @Volatile private var loaded = false

  fun isValidHexColor(value: String): Boolean = hexRegex.matches(value.trim())

  /** Parses `#RRGGBB`/`#AARRGGBB` to an ARGB long; null when malformed. */
  fun parseHexColor(value: String): Long? {
    val hex = value.trim()
    if (!isValidHexColor(hex)) return null
    val digits = hex.drop(1)
    val argb = if (digits.length == 6) "FF$digits" else digits
    return argb.toLongOrNull(16)
  }

  private fun fileFor(baseDir: File): File = File(baseDir, "ondalira_plugin_theme.json")

  /** Loads persisted tokens once per process; safe to call from composition. */
  fun ensureLoaded(context: Context) {
    if (loaded) return
    loaded = true
    val file = fileFor(context.filesDir)
    if (file.isFile) {
      _tokens.value =
        runCatching {
          json.decodeFromString(PluginThemeTokens.serializer(), file.readText(Charsets.UTF_8))
        }.getOrNull()
    }
  }

  /** Broker-gated apply; replaces any previous plugin's tokens. */
  fun apply(context: Context, bundle: InstalledBundleV2, tokens: PluginThemeTokens): Result<Unit> =
    runCatching {
      val decision = PluginPermissionBroker.check(bundle, "ui.theme")
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      require(tokens.pluginId == bundle.manifest.id) { "Theme tokens plugin mismatch." }
      require(isValidHexColor(tokens.accentHex)) { "themeSet accent must be #RRGGBB or #AARRGGBB." }
      require(tokens.surfaceHex == null || isValidHexColor(tokens.surfaceHex)) {
        "themeSet surface must be #RRGGBB or #AARRGGBB."
      }
      ensureLoaded(context)
      fileFor(context.filesDir).writeText(json.encodeToString(tokens), Charsets.UTF_8)
      _tokens.value = tokens
    }

  /** Broker-gated clear; only the owning plugin can clear its own tokens. */
  fun clear(context: Context, bundle: InstalledBundleV2): Result<Unit> =
    runCatching {
      val decision = PluginPermissionBroker.check(bundle, "ui.theme")
      if (decision is PluginPermissionBroker.Decision.Denied) error(decision.reason)
      ensureLoaded(context)
      if (_tokens.value?.pluginId == bundle.manifest.id) {
        fileFor(context.filesDir).delete()
        _tokens.value = null
      }
    }

  /**
   * Host-side clear for user actions (disable, deny, uninstall, rollback,
   * Restore Stock UI). Unlike [clear] this is not broker-gated: the user
   * revoking a plugin must always be able to take its colors away, even
   * after the bundle is already disabled. Only clears when [pluginId] owns
   * the stored tokens, so disabling one plugin never removes another's.
   */
  fun clearOwnedByHost(context: Context, pluginId: String) {
    ensureLoaded(context)
    if (_tokens.value?.pluginId == pluginId) {
      fileFor(context.filesDir).delete()
      _tokens.value = null
    }
  }

  /** Host-side clear of whoever owns the tokens (Restore Stock UI). */
  fun clearAllByHost(context: Context) {
    ensureLoaded(context)
    if (_tokens.value != null) {
      fileFor(context.filesDir).delete()
      _tokens.value = null
    }
  }

  /** Plugin that owns the stored tokens, whether or not they are live now. */
  fun ownerId(context: Context): String? {
    ensureLoaded(context)
    return _tokens.value?.pluginId
  }

  /**
   * Tokens that may actually be applied right now: the owning bundle must
   * still be installed, declare ui.theme, be enabled and hold a granting
   * scope, its dependencies must be satisfied, and Safe Mode must be off.
   * This is what makes disable/revoke/uninstall/Safe Mode — and disabling a
   * dependency — revert to the stock theme.
   */
  fun activeTokens(context: Context): PluginThemeTokens? {
    if (PluginSafeMode.isActive(context)) return null
    ensureLoaded(context)
    val tokens = _tokens.value ?: return null
    val catalog = PluginBundleV2Store.all(context)
    val bundle = catalog.firstOrNull { it.manifest.id == tokens.pluginId } ?: return null
    return tokens.takeIf {
      PluginPermissionBroker.isAllowed(bundle, "ui.theme") &&
        PluginRegistry.dependenciesSatisfied(bundle, catalog)
    }
  }
}

// ── network.request result delivery ─────────────────────────────────────────

/**
 * Latest mediated network result per plugin, delivered as ctx.networkResult
 * on the plugin's next invocation (same async pattern as files.pick).
 * Unlike the confirmation queue above there is no user tap: the manifest
 * `allowedDomains` plus the grant scope are the consent, and
 * [PluginNetworkBridge] broker-gates and domain-checks before executing.
 *
 * Memory-only by design: a response body (up to the bridge's 2 MiB budget)
 * is never persisted at rest, and process death simply drops it — the
 * plugin can re-issue the request. Only the latest result per plugin is
 * kept, and the map is bounded so results cannot accumulate without limit.
 */
internal object PluginNetworkResultStore {
  const val MAX_RESULTS = 32

  // Insertion-ordered; eldest entry evicted past MAX_RESULTS.
  private val results = LinkedHashMap<String, PluginNetworkResult>()

  fun put(pluginId: String, result: PluginNetworkResult) {
    synchronized(results) {
      results.remove(pluginId)
      results[pluginId] = result
      while (results.size > MAX_RESULTS) {
        results.remove(results.keys.first())
      }
    }
  }

  /** Latest result for [pluginId], or null when none has completed. */
  fun latest(pluginId: String): PluginNetworkResult? =
    synchronized(results) { results[pluginId] }

  fun clear(pluginId: String) {
    synchronized(results) { results.remove(pluginId) }
  }

  fun clearAll() {
    synchronized(results) { results.clear() }
  }
}
