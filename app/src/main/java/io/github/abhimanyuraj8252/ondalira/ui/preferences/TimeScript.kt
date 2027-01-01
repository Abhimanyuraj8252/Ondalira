// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import androidx.javascriptengine.IsolateStartupParameters
import androidx.javascriptengine.JavaScriptSandbox
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class ActionScriptContext(
  val positionMs: Long,
  val durationMs: Long = 0L,
  val title: String = "",
  val profile: String = "default",
  val storage: Map<String, String> = emptyMap(),
  // Host-capability snapshots; present only when the matching permission is
  // declared and granted (player.control/queue.write, library.read,
  // subtitles.read, downloads.read, settings.own). Null means not granted.
  val player: PluginPlayerSnapshot? = null,
  val queue: List<PluginQueueItemSnapshot>? = null,
  val library: PluginLibrarySnapshot? = null,
  val subtitles: PluginSubtitlesSnapshot? = null,
  val downloads: PluginDownloadsSnapshot? = null,
  val settings: Map<String, String>? = null,
  /** Last user-picked file for this plugin (files.pick); null if none/not granted. */
  val pickedFile: PluginPickedFile? = null,
  /** Last network.request result for this plugin; null if none/not granted. */
  val networkResult: PluginNetworkResult? = null,
)

@Serializable
internal data class ActionScriptSpec(
  val id: String,
  val slot: String,
  val title: String,
)

@Serializable
internal data class ActionScriptResult(
  val type: String = "toast",
  val text: String,
  val storageSet: Map<String, String> = emptyMap(),
  val storageRemove: List<String> = emptyList(),
  /** Mediated host commands (see PluginHostCommand ops), broker-checked by the host. */
  val commands: List<PluginHostCommand> = emptyList(),
  /** settings.own mutations; only manifest-declared keys are accepted. */
  val settingsSet: Map<String, String> = emptyMap(),
  /** ui.panel lines when type == "panel". */
  val panelLines: List<String> = emptyList(),
)

internal data class ParsedActionReturn(
  val writesBookmark: Boolean,
  val text: String,
  val storageSet: Map<String, String> = emptyMap(),
  val storageRemove: List<String> = emptyList(),
  val commands: List<PluginHostCommand> = emptyList(),
  val settingsSet: Map<String, String> = emptyMap(),
  val panelLines: List<String>? = null,
)

/** One fresh AndroidX sandbox per tap. No ambient network or file handles; storage/settings mutations and host commands are mediated and broker-checked by the host. */
internal object TimeScript {
  // Resource budget for one sandbox evaluation result (not a package/script
  // size cap): large enough for real storage-mutation JSON, bounded so a
  // runaway script cannot return an unbounded string into the host.
  const val MAX_RETURN_BYTES = 1024 * 1024
  const val SAMPLE = "return Math.floor(positionMs / 60000) + ' min ' + Math.floor(positionMs / 1000 % 60) + ' sec'"
  private val gate = Mutex()
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun validateResult(text: String): String {
    require(text.isNotBlank() && text.length <= 80 && text.none {
      it.isISOControl() || it.category == CharCategory.FORMAT || it == '\u2028' || it == '\u2029'
    })
    return text
  }

  internal fun parseActionReturn(raw: String, fallbackLabel: String, canWriteBookmark: Boolean): Pair<Boolean, String> =
    parseActionReturnFull(raw, fallbackLabel, canWriteBookmark).let { it.writesBookmark to it.text }

  internal fun parseActionReturnFull(raw: String, fallbackLabel: String, canWriteBookmark: Boolean): ParsedActionReturn {
    val trimmed = raw.trim()
    if (trimmed.startsWith("{")) {
      val parsed = json.decodeFromString<ActionScriptResult>(trimmed)
      val cleanText = validateResult(parsed.text)
      val writes = when (parsed.type.lowercase()) {
        "bookmark" -> {
          require(canWriteBookmark) { "Bookmark permission not granted" }
          true
        }
        "toast", "text", "label", "panel" -> false
        else -> error("Unsupported action result type")
      }
      return ParsedActionReturn(
        writesBookmark = writes,
        text = cleanText,
        storageSet = parsed.storageSet,
        storageRemove = parsed.storageRemove,
        commands = parsed.commands,
        settingsSet = parsed.settingsSet,
        panelLines = if (parsed.type.lowercase() == "panel") parsed.panelLines else null,
      )
    }
    return ParsedActionReturn(writesBookmark = false, text = "$fallbackLabel · ${validateResult(trimmed)}")
  }

  suspend fun run(context: Context, action: PlayerAction, ms: Long): String = withContext(Dispatchers.IO) {
    require(action.script && ms >= 0)
    val value = evalInSandbox(context, "(function(positionMs){'use strict';\n" + action.source + "\n})(" + ms + ")")
    action.label + " · " + validateResult(value)
  }

  suspend fun runAction(
    context: Context,
    body: String,
    ctx: ActionScriptContext,
    spec: ActionScriptSpec,
    canWriteBookmark: Boolean,
  ): Pair<Boolean, String> = runActionFull(context, body, ctx, spec, canWriteBookmark).let { it.writesBookmark to it.text }

  suspend fun runActionFull(
    context: Context,
    body: String,
    ctx: ActionScriptContext,
    spec: ActionScriptSpec,
    canWriteBookmark: Boolean,
  ): ParsedActionReturn = withContext(Dispatchers.IO) {
    require(ctx.positionMs >= 0)
    val ctxLiteral = json.encodeToString(ctx)
    val actionLiteral = json.encodeToString(spec)
    val script =
      "(function(ctx,action){'use strict';\n" +
        body +
        "\n})($ctxLiteral,$actionLiteral)"
    val value = evalInSandbox(context, script)
    parseActionReturnFull(value, spec.title, canWriteBookmark)
  }

  suspend fun runEvent(
    context: Context,
    body: String,
    ctx: ActionScriptContext,
    eventName: String,
  ): ParsedActionReturn = withContext(Dispatchers.IO) {
    require(eventName.matches(Regex("[A-Za-z][A-Za-z0-9_]{0,31}")))
    val ctxLiteral = json.encodeToString(ctx)
    val evLiteral = json.encodeToString(eventName)
    val script =
      "(function(ctx,event){'use strict';\n" +
        body +
        "\n})($ctxLiteral,$evLiteral)"
    val value = evalInSandbox(context, script)
    parseActionReturnFull(value, eventName, canWriteBookmark = false)
  }

  private suspend fun evalInSandbox(context: Context, code: String): String {
    check(gate.tryLock()) { "Busy" }
    try {
      check(JavaScriptSandbox.isSupported()) { "Unsupported" }
      val connection = JavaScriptSandbox.createConnectedInstanceAsync(context.applicationContext)
      val sandbox = try {
        connection.get(4, TimeUnit.SECONDS)
      } catch (timeout: TimeoutException) {
        if (!connection.cancel(true)) {
          try {
            connection.get().close()
          } catch (_: Exception) {
          }
        }
        throw timeout
      }
      return sandbox.use { engine ->
        check(engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_TERMINATION) &&
          engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_ISOLATE_MAX_HEAP_SIZE) &&
          engine.isFeatureSupported(JavaScriptSandbox.JS_FEATURE_EVALUATE_WITHOUT_TRANSACTION_LIMIT)) { "Unsupported" }
        val limits = IsolateStartupParameters().apply {
          setMaxHeapSizeBytes(32L * 1024 * 1024)
          setMaxEvaluationReturnSizeBytes(MAX_RETURN_BYTES)
        }
        engine.createIsolate(limits).use { isolate ->
          isolate.evaluateJavaScriptAsync(code).get(750, TimeUnit.MILLISECONDS)
        }
      }
    } finally {
      gate.unlock()
    }
  }

  fun reason(e: Exception): String = when {
    e is TimeoutException -> "Time limit exceeded"
    e is IllegalStateException && e.message == "Unsupported" -> "Required isolation unavailable. Update Android System WebView."
    e is IllegalStateException && e.message == "Busy" -> "Another script is running"
    else -> "Execution failed. Check the script and return a short line of text."
  }
}
