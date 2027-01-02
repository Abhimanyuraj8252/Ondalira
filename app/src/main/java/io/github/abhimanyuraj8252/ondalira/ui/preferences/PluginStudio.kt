// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppCodeBlock
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppFieldLabel
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppStepHeader
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalShowSettingsBackArrow
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Plugin Studio: no-code / low-code / code creation of real V2 bundles.
 *
 * No-code: pick an extension point, a declarative element type
 * (PluginContributionTypes.ALL — incl. row/column/grid layouts, input,
 * progress, divider and a full-screen page/tool built from child elements
 * added in the child builder), colors, visibility rule and
 * a trigger/condition/action workflow of one or more steps — the generator
 * writes a real manifest + js-module entry. Low-code edits the generated JS
 * and the manifest JSON directly (parsed + host-validated before packing).
 * Code mode writes the entry from scratch with templates, diagnostics
 * (Validate), a real sandbox dry-run test (commands/storage are reported,
 * never applied), undo/redo and draft save/restore. Build packs a .vqp and
 * installs it through the same PluginBundleV2Store path as imported bundles
 * (disabled, Deny grant; the user enables it explicitly), or exports the
 * .vqp to a user-chosen file. Everything generated passes
 * BundleActions.supported() by construction (asserted in tests).
 */
internal enum class StudioFunction(val label: String) {
  TOAST("Show message"),
  BOOKMARK("Save bookmark"),
  PLAY_PAUSE("Play / pause"),
  SEEK_FORWARD("Seek +10s"),
  SEEK_BACK("Seek -10s"),
  SPEED_CYCLE("Cycle speed"),
  PANEL("Show panel"),
  THEME("Apply my colors as theme"),
  NETWORK("Fetch URL (network)"),
}

internal enum class StudioCondition(val label: String) {
  NONE("Always"),
  POSITION_AFTER("Position after (seconds)"),
  POSITION_BEFORE("Position before (seconds)"),
  TITLE_CONTAINS("Title contains"),
  TOGGLE_ON("Only when toggle/slider value is on/high"),
}

/** One child element inside a Studio container/page/card/dialog design. */
@Serializable
internal data class StudioChild(
  val type: String = "button",
  val title: String = "Element",
  val text: String = "",
)

/** One trigger/condition/action workflow step. */
@Serializable
internal data class StudioStep(
  val function: StudioFunction = StudioFunction.TOAST,
  val message: String = "",
  val networkUrl: String = "",
  val condition: StudioCondition = StudioCondition.NONE,
  val conditionValue: String = "",
)

internal data class StudioSpec(
  val pluginId: String,
  val name: String,
  val point: String = "home.top",
  val elementType: String = "button",
  val title: String,
  val text: String = "",
  val colorHex: String = "",
  val backgroundHex: String = "",
  val function: StudioFunction = StudioFunction.TOAST,
  val message: String = "",
  val networkUrl: String = "",
  val condition: StudioCondition = StudioCondition.NONE,
  val conditionValue: String = "",
  /** Event id for an onEvent plugin instead of a UI element; empty = UI. */
  val eventId: String = "",
  /** Low-code/code override of the generated entry; empty = generated. */
  val customSource: String = "",
  /** Rows for list / bullet lines for card & dialog. */
  val items: List<String> = emptyList(),
  /** always | playing | paused | hasMedia | noMedia */
  val visibility: String = "always",
  val confirmLabel: String = "",
  /** Multi-step workflow; empty = the single function/condition above. */
  val steps: List<StudioStep> = emptyList(),
  /** Low-code manifest JSON override; empty = generated manifest. */
  val customManifestJson: String = "",
  /** Child elements for container/page/card/dialog element types. */
  val children: List<StudioChild> = emptyList(),
  /** Live data binding for text/progress elements; empty = static. */
  val bind: String = "",
)

/** Persisted Studio draft (all three modes), restored on next open. */
@Serializable
internal data class StudioDraft(
  val mode: String = "No-code",
  val name: String = "My Plugin",
  val pluginId: String = "dev.you.my-plugin",
  val point: String = "home.top",
  val elementType: String = "button",
  val title: String = "My Button",
  val text: String = "",
  val colorHex: String = "",
  val backgroundHex: String = "",
  val functionLabel: String = StudioFunction.TOAST.label,
  val message: String = "",
  val networkUrl: String = "",
  val conditionLabel: String = StudioCondition.NONE.label,
  val conditionValue: String = "",
  val eventId: String = "",
  val customSource: String = "",
  val itemsText: String = "",
  val visibility: String = "always",
  val confirmLabel: String = "",
  val steps: List<StudioStep> = emptyList(),
  val manifestJson: String = "",
  val children: List<StudioChild> = emptyList(),
  val bind: String = "",
)

internal object PluginStudioGenerator {
  private val json = Json { encodeDefaults = true; prettyPrint = true }
  private val lenientJson = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val idRegex = Regex("""^[a-z][a-z0-9._-]{2,79}$""")
  const val MAX_STEPS = 8
  const val MAX_CHILDREN = 12

  /** Leaf element types the no-code child builder can place in a design. */
  val CHILD_TYPES =
    listOf("button", "text", "toggle", "slider", "input", "progress", "divider")

  /** Workflow steps actually generated: [StudioSpec.steps] or the single step. */
  fun effectiveSteps(spec: StudioSpec): List<StudioStep> =
    spec.steps.ifEmpty {
      listOf(
        StudioStep(
          function = spec.function,
          message = spec.message,
          networkUrl = spec.networkUrl,
          condition = spec.condition,
          conditionValue = spec.conditionValue,
        ),
      )
    }

  private fun stepProblem(step: StudioStep, index: Int): String? {
    val where = if (index >= 0) "Step ${index + 1}: " else ""
    if (step.function == StudioFunction.NETWORK) {
      val host = networkHost(step.networkUrl)
        ?: return "${where}Network URL must be https://host/..."
      if (PluginNetworkPolicy.usableAllowedDomains(listOf(host)).isEmpty()) {
        return "${where}Network host is not usable: $host"
      }
    }
    if (step.condition == StudioCondition.POSITION_AFTER ||
      step.condition == StudioCondition.POSITION_BEFORE
    ) {
      if (step.conditionValue.toLongOrNull() == null) {
        return "${where}Condition needs seconds (number)"
      }
    }
    return null
  }

  fun validate(spec: StudioSpec): String? {
    if (!idRegex.matches(spec.pluginId)) {
      return "Plugin ID must be lowercase letters/digits/dots, e.g. dev.you.my-plugin"
    }
    if (spec.name.isBlank()) return "Give the plugin a name"
    if (spec.title.isBlank()) return "Give the element a title"
    if (spec.eventId.isEmpty() && !ExtensionPointRegistry.isUiPoint(spec.point)) {
      return "Pick a real extension point from the catalog"
    }
    if (spec.eventId.isNotEmpty() && spec.eventId !in BundleActions.EVENT_ACTION_IDS) {
      return "Unknown event: ${spec.eventId}"
    }
    if (spec.elementType !in PluginContributionTypes.ALL) {
      return "Unknown element type"
    }
    if (spec.elementType in setOf("row", "column", "grid", "page") &&
      spec.children.isEmpty()
    ) {
      return "A ${spec.elementType} design needs at least one child element — add elements below"
    }
    if (spec.children.size > MAX_CHILDREN) {
      return "Too many child elements (max $MAX_CHILDREN)"
    }
    spec.children.forEachIndexed { index, child ->
      if (child.type !in CHILD_TYPES) {
        return "Child ${index + 1}: unknown element type ${child.type}"
      }
      if (child.title.isBlank() && child.type != "divider") {
        return "Child ${index + 1}: give the element a title"
      }
    }
    if (spec.elementType == "list" && spec.items.none { it.isNotBlank() }) {
      return "A list element needs at least one item (one per line)"
    }
    if (spec.items.size > PluginContributionTypes.MAX_ITEMS) {
      return "Too many items (max ${PluginContributionTypes.MAX_ITEMS})"
    }
    if (spec.bind !in PluginContributionTypes.BINDINGS) {
      return "Unknown live binding: ${spec.bind}"
    }
    if (spec.bind.isNotEmpty() && spec.elementType !in setOf("text", "progress")) {
      return "Live binding works on text/progress elements only"
    }
    if (spec.elementType == "progress" && spec.bind.isNotEmpty() &&
      spec.bind != "playback.position"
    ) {
      return "A progress element binds to playback.position"
    }
    if (spec.visibility !in PluginContributionTypes.VISIBILITY) {
      return "Unknown visibility rule: ${spec.visibility}"
    }
    val hex = Regex("^#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    if (spec.colorHex.isNotBlank() && !hex.matches(spec.colorHex.trim())) {
      return "Text color must be #RRGGBB"
    }
    if (spec.backgroundHex.isNotBlank() && !hex.matches(spec.backgroundHex.trim())) {
      return "Background color must be #RRGGBB"
    }
    if (spec.steps.size > MAX_STEPS) return "Too many workflow steps (max $MAX_STEPS)"
    effectiveSteps(spec).forEachIndexed { index, step ->
      stepProblem(step, if (spec.steps.isEmpty()) -1 else index)?.let { return it }
    }
    if (spec.customManifestJson.isNotBlank()) {
      parseManifestJson(spec.customManifestJson).exceptionOrNull()?.let {
        return "Manifest JSON: ${it.message}"
      }
    }
    if (spec.customSource.isNotBlank()) {
      runCatching { BundleActions.wrapJsEntry(spec.customSource) }
        .exceptionOrNull()
        ?.let { return "Code: ${it.message}" }
    }
    return null
  }

  fun networkHost(url: String): String? {
    val trimmed = url.trim()
    if (!trimmed.startsWith("https://")) return null
    return trimmed.removePrefix("https://").substringBefore('/').substringBefore(':')
      .takeIf { it.isNotBlank() }
  }

  fun permissions(spec: StudioSpec): List<String> {
    val perms = linkedSetOf("player.read", "ui.action")
    for (step in effectiveSteps(spec)) {
      when (step.function) {
        StudioFunction.BOOKMARK -> perms += "markers.write"
        StudioFunction.PLAY_PAUSE, StudioFunction.SEEK_FORWARD,
        StudioFunction.SEEK_BACK, StudioFunction.SPEED_CYCLE -> perms += "player.control"
        StudioFunction.PANEL -> perms += "ui.panel"
        StudioFunction.THEME -> perms += "ui.theme"
        StudioFunction.NETWORK -> perms += "network.request"
        StudioFunction.TOAST -> Unit
      }
      if (step.condition == StudioCondition.TOGGLE_ON ||
        step.function == StudioFunction.SPEED_CYCLE
      ) {
        perms += "storage.private"
      }
    }
    if (spec.elementType in setOf("toggle", "slider", "list", "input")) {
      perms += "storage.private"
    }
    if (spec.children.any { it.type in setOf("toggle", "slider", "input") }) {
      perms += "storage.private"
    }
    if (spec.eventId.isNotEmpty()) perms += "events.subscribe"
    if (spec.point == "player.panel") perms += "ui.panel"
    return perms.toList()
  }

  private fun generatedManifest(spec: StudioSpec): PluginManifestV2 {
    val isEvent = spec.eventId.isNotEmpty()
    val slot =
      when {
        isEvent -> "player.more"
        spec.point in setOf("player.more", "player.chapters", "player.panel") -> spec.point
        else -> "player.more"
      }
    return PluginManifestV2(
      id = spec.pluginId,
      name = spec.name,
      version = "1.0.0",
      description = "Created in Ondalira Plugin Studio",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = permissions(spec),
      allowedDomains =
        effectiveSteps(spec)
          .filter { it.function == StudioFunction.NETWORK }
          .mapNotNull { networkHost(it.networkUrl) }
          .distinct(),
      actions =
        listOf(
          PluginActionSpec(
            id = if (isEvent) spec.eventId else "studio-action",
            slot = slot,
            title = spec.title.take(40),
          ),
        ),
      contributions =
        if (isEvent) {
          emptyList()
        } else {
          listOf(
            PluginContribution(
              point = spec.point,
              type = spec.elementType,
              title = spec.title.take(60),
              text = spec.text.take(500),
              actionId =
                if (spec.elementType in
                  setOf("text", "progress", "divider", "row", "column", "grid", "page")
                ) {
                  ""
                } else {
                  "studio-action"
                },
              colorHex = spec.colorHex.trim(),
              backgroundHex = spec.backgroundHex.trim(),
              minValue = 0.0,
              maxValue = 100.0,
              initialValue =
                if (spec.elementType in setOf("slider", "progress")) 50.0 else 0.0,
              id = "studio-element",
              items = spec.items.map { it.trim() }.filter { it.isNotEmpty() }
                .map { it.take(120) },
              visibility = spec.visibility,
              confirmLabel = spec.confirmLabel.trim().take(24),
              bind = spec.bind,
              children =
                if (spec.elementType in PluginContributionTypes.CONTAINERS) {
                  spec.children.take(MAX_CHILDREN).map { child ->
                    PluginContribution(
                      point = spec.point,
                      type = child.type,
                      title = child.title.trim().take(60),
                      text = child.text.trim().take(500),
                      actionId =
                        if (child.type in setOf("text", "progress", "divider")) {
                          ""
                        } else {
                          "studio-action"
                        },
                      initialValue =
                        if (child.type in setOf("slider", "progress")) 50.0 else 0.0,
                    )
                  }
                } else {
                  emptyList()
                },
            ),
          )
        },
    )
  }

  /**
   * Low-code manifest JSON: parsed and checked against the same host rules
   * an imported bundle faces. Studio packs only js-module/index.mjs, so a
   * manifest naming another runtime/entry is refused here, not at install.
   */
  fun parseManifestJson(text: String): Result<PluginManifestV2> =
    runCatching {
      val manifest = lenientJson.decodeFromString(PluginManifestV2.serializer(), text)
      require(manifest.runtime == "js-module") {
        "Studio packs js-module only (manifest runtime is '${manifest.runtime}')"
      }
      require(manifest.entry == "index.mjs") {
        "Studio entry file is index.mjs (manifest entry is '${manifest.entry}')"
      }
      require(BundleActions.supported(manifest)) {
        "Manifest is not executable by the host (check actions, permissions, " +
          "contributions and allowedDomains)"
      }
      manifest
    }

  fun manifest(spec: StudioSpec): PluginManifestV2 =
    if (spec.customManifestJson.isBlank()) {
      generatedManifest(spec)
    } else {
      parseManifestJson(spec.customManifestJson).getOrThrow()
    }

  fun manifestJson(spec: StudioSpec): String =
    json.encodeToString(PluginManifestV2.serializer(), generatedManifest(spec))

  private fun jsString(value: String): String =
    Json.encodeToString(value)

  private fun conditionExpression(spec: StudioSpec, step: StudioStep): String =
    when (step.condition) {
      StudioCondition.NONE -> "true"
      StudioCondition.POSITION_AFTER ->
        "(ctx.positionMs || 0) >= ${(step.conditionValue.toLongOrNull() ?: 0L) * 1000L}"
      StudioCondition.POSITION_BEFORE ->
        "(ctx.positionMs || 0) <= ${(step.conditionValue.toLongOrNull() ?: 0L) * 1000L}"
      StudioCondition.TITLE_CONTAINS ->
        "String(ctx.title || '').toLowerCase().includes(${jsString(step.conditionValue.lowercase())})"
      StudioCondition.TOGGLE_ON -> {
        val key = "ui_${spec.point}_studio-action"
        "((ctx.storage || {})[${jsString(key)}] === 'true' || " +
          "Number((ctx.storage || {})[${jsString(key)}]) >= 50)"
      }
    }

  private fun stepBody(spec: StudioSpec, step: StudioStep, index: Int): String {
    val message = step.message.ifBlank { spec.title }
    return when (step.function) {
      StudioFunction.TOAST -> "__texts.push(${jsString(message)});"
      StudioFunction.BOOKMARK -> "__bookmark = ${jsString(message)};"
      StudioFunction.PLAY_PAUSE ->
        "__commands.push({op:'togglePause'}); __texts.push('Play/Pause');"
      StudioFunction.SEEK_FORWARD ->
        "__commands.push({op:'seekBy', offsetMs:10000}); __texts.push('+10s');"
      StudioFunction.SEEK_BACK ->
        "__commands.push({op:'seekBy', offsetMs:-10000}); __texts.push('-10s');"
      StudioFunction.SPEED_CYCLE ->
        "var __speeds$index=[1,1.25,1.5,2]; " +
          "var __cur$index=Number((ctx.storage||{}).speedIndex||0); " +
          "var __next$index=(__cur$index+1)%__speeds$index.length; " +
          "__storage.speedIndex=String(__next$index); " +
          "__commands.push({op:'setSpeed', speed:__speeds$index[__next$index]}); " +
          "__texts.push('Speed '+__speeds$index[__next$index]+'x');"
      StudioFunction.PANEL ->
        "__panel.push(${jsString(message)}, " +
          "'Position: '+Math.floor((ctx.positionMs||0)/1000)+'s', " +
          "'Title: '+String(ctx.title||'—')); __texts.push(${jsString(spec.title)});"
      StudioFunction.THEME -> {
        val accent = spec.colorHex.trim().ifBlank { "#FF6B35" }
        val surface = spec.backgroundHex.trim()
        if (surface.isBlank()) {
          "__commands.push({op:'themeSet', accent:${jsString(accent)}}); " +
            "__texts.push('Theme applied');"
        } else {
          "__commands.push({op:'themeSet', accent:${jsString(accent)}, " +
            "surface:${jsString(surface)}}); __texts.push('Theme applied');"
        }
      }
      StudioFunction.NETWORK ->
        "if (ctx.networkResult) { __texts.push(ctx.networkResult.ok ? " +
          "'HTTP '+ctx.networkResult.status+' · '+String(ctx.networkResult.body||'').slice(0,40) : " +
          "'Network failed: '+(ctx.networkResult.error||'unknown')); } else { " +
          "__commands.push({op:'network.request', url:${jsString(step.networkUrl.trim())}, " +
          "method:'GET'}); __texts.push('Fetching…'); }"
    }
  }

  fun source(spec: StudioSpec): String {
    if (spec.customSource.isNotBlank()) return spec.customSource
    val steps = effectiveSteps(spec)
    val body = buildString {
      append("  var __commands=[]; var __texts=[]; var __panel=[];\n")
      append("  var __storage={}; var __bookmark=null; var __ran=0;\n")
      steps.forEachIndexed { index, step ->
        append("  // Step ${index + 1}: ${step.function.label}\n")
        append("  if (${conditionExpression(spec, step)}) { __ran++;\n")
        append("    ${stepBody(spec, step, index)}\n  }\n")
      }
      append("  if (__ran === 0) return 'Condition not met';\n")
      append(
        "  var __type = __bookmark !== null ? 'bookmark' : " +
          "(__panel.length ? 'panel' : 'toast');\n",
      )
      append(
        "  var __text = __bookmark !== null ? __bookmark : " +
          "(__texts.length ? __texts.join(' · ') : 'Done');\n",
      )
      append(
        "  return JSON.stringify({type:__type, text:String(__text).slice(0,80), " +
          "commands:__commands, storageSet:__storage, panelLines:__panel});\n",
      )
    }
    return if (spec.eventId.isNotEmpty()) {
      "// Created in Ondalira Plugin Studio (event plugin)\n" +
        "export function onEvent(ctx, event) {\n$body}\n"
    } else {
      "// Created in Ondalira Plugin Studio\n" +
        "export function onAction(ctx, action) {\n$body}\n"
    }
  }

  /**
   * Code-mode diagnostics: entry-shape errors from the real host wrapper
   * plus bracket balance outside strings/comments. Empty = no problems
   * found (the sandbox test run is the execution check).
   */
  fun diagnostics(source: String): List<String> {
    val problems = mutableListOf<String>()
    if (source.isBlank()) return listOf("Code is empty")
    runCatching { BundleActions.wrapJsEntry(source) }
      .exceptionOrNull()
      ?.let { problems += it.message ?: "Invalid entry" }
    bracketProblem(source)?.let { problems += it }
    return problems
  }

  internal fun bracketProblem(source: String): String? {
    val stack = ArrayDeque<Pair<Char, Int>>()
    var line = 1
    var i = 0
    var quote: Char? = null
    var lineComment = false
    var blockComment = false
    val matching = mapOf(')' to '(', ']' to '[', '}' to '{')
    while (i < source.length) {
      val c = source[i]
      val next = source.getOrNull(i + 1)
      if (c == '\n') {
        line++
        lineComment = false
        i++
        continue
      }
      when {
        lineComment -> i++
        blockComment -> {
          if (c == '*' && next == '/') {
            blockComment = false
            i += 2
          } else {
            i++
          }
        }
        quote != null -> {
          when {
            c == '\\' -> i += 2
            c == quote -> {
              quote = null
              i++
            }
            else -> i++
          }
        }
        c == '/' && next == '/' -> {
          lineComment = true
          i += 2
        }
        c == '/' && next == '*' -> {
          blockComment = true
          i += 2
        }
        c == '\'' || c == '"' || c == '`' -> {
          quote = c
          i++
        }
        c == '(' || c == '[' || c == '{' -> {
          stack.addLast(c to line)
          i++
        }
        c in matching -> {
          val open = stack.removeLastOrNull()
            ?: return "Unmatched '$c' on line $line"
          if (open.first != matching[c]) {
            return "'$c' on line $line closes '${open.first}' from line ${open.second}"
          }
          i++
        }
        else -> i++
      }
    }
    if (quote != null) return "Unterminated string starting with $quote"
    if (blockComment) return "Unterminated block comment"
    stack.lastOrNull()?.let { return "Unclosed '${it.first}' from line ${it.second}" }
    return null
  }

  /** Code-mode starter templates; each is a valid host entry as-is. */
  val templates: Map<String, String> =
    linkedMapOf(
      "Toast + seek" to
        "// Skip ahead and say so\nexport function onAction(ctx, action) {\n" +
          "  return JSON.stringify({type:'toast', text:'+45s',\n" +
          "    commands:[{op:'seekBy', offsetMs:45000}]});\n}\n",
      "Remember a counter" to
        "// Needs storage.private in the manifest\nexport function onAction(ctx, action) {\n" +
          "  var count = Number((ctx.storage || {}).count || 0) + 1;\n" +
          "  return JSON.stringify({type:'toast', text:'Tapped ' + count + ' times',\n" +
          "    storageSet:{count:String(count)}});\n}\n",
      "Panel with position" to
        "// Needs ui.panel in the manifest\nexport function onAction(ctx, action) {\n" +
          "  return JSON.stringify({type:'panel', text:'Now playing', panelLines:[\n" +
          "    'Title: ' + String(ctx.title || '—'),\n" +
          "    'Position: ' + Math.floor((ctx.positionMs || 0) / 1000) + 's']});\n}\n",
      "On playback completed" to
        "// Event plugin: manifest action id playback_completed + events.subscribe\n" +
          "export function onEvent(ctx, event) {\n" +
          "  return 'Finished: ' + String(ctx.title || 'media');\n}\n",
    )

  fun encodeDraft(draft: StudioDraft): String =
    lenientJson.encodeToString(StudioDraft.serializer(), draft)

  fun decodeDraft(text: String): StudioDraft? =
    runCatching { lenientJson.decodeFromString(StudioDraft.serializer(), text) }.getOrNull()

  /** Packed .vqp bytes (manifest.json + index.mjs, stored entries). */
  fun pack(spec: StudioSpec): ByteArray {
    validate(spec)?.let { error(it) }
    val manifestJson = json.encodeToString(PluginManifestV2.serializer(), manifest(spec))
    val out = ByteArrayOutputStream()
    ZipOutputStream(out).use { zip ->
      zip.putNextEntry(ZipEntry("manifest.json"))
      zip.write(manifestJson.toByteArray(Charsets.UTF_8))
      zip.closeEntry()
      zip.putNextEntry(ZipEntry("index.mjs"))
      zip.write(source(spec).toByteArray(Charsets.UTF_8))
      zip.closeEntry()
    }
    return out.toByteArray()
  }

  /** InstalledBundleV2 record for [pack] output, disabled + Deny (review first). */
  fun installedRecord(spec: StudioSpec, bytes: ByteArray): InstalledBundleV2 =
    InstalledBundleV2(
      manifest = manifest(spec),
      sha256 = PluginPlatformV2.sha256Hex(bytes),
      sizeBytes = bytes.size.toLong(),
      files = listOf("manifest.json", "index.mjs"),
      entryPreview = source(spec).take(2000),
      sourceLabel = "Created in Plugin Studio",
      enabled = false,
      grantScope = "Deny",
    )
}

@Serializable
internal data class PluginStudioScreen(val initialPoint: String = "") :
  ScrollableSettingsScreen {
  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    var mode by rememberSaveable { mutableStateOf("No-code") }
    var name by rememberSaveable { mutableStateOf("My Plugin") }
    var pluginId by rememberSaveable { mutableStateOf("dev.you.my-plugin") }
    var point by rememberSaveable {
      mutableStateOf(initialPoint.ifBlank { "home.top" })
    }
    var elementType by rememberSaveable { mutableStateOf("button") }
    var title by rememberSaveable { mutableStateOf("My Button") }
    var text by rememberSaveable { mutableStateOf("") }
    var colorHex by rememberSaveable { mutableStateOf("") }
    var backgroundHex by rememberSaveable { mutableStateOf("") }
    var functionLabel by rememberSaveable { mutableStateOf(StudioFunction.TOAST.label) }
    var message by rememberSaveable { mutableStateOf("") }
    var networkUrl by rememberSaveable { mutableStateOf("") }
    var conditionLabel by rememberSaveable { mutableStateOf(StudioCondition.NONE.label) }
    var conditionValue by rememberSaveable { mutableStateOf("") }
    var eventId by rememberSaveable { mutableStateOf("") }
    var customSource by rememberSaveable { mutableStateOf("") }
    var itemsText by rememberSaveable { mutableStateOf("") }
    var visibility by rememberSaveable { mutableStateOf("always") }
    var confirmLabel by rememberSaveable { mutableStateOf("") }
    var manifestJson by rememberSaveable { mutableStateOf("") }
    var steps by remember { mutableStateOf<List<StudioStep>>(emptyList()) }
    var children by remember { mutableStateOf<List<StudioChild>>(emptyList()) }
    var bind by rememberSaveable { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var testPositionSec by rememberSaveable { mutableStateOf("65") }
    var testTitle by rememberSaveable { mutableStateOf("Sample Movie") }
    var testing by remember { mutableStateOf(false) }
    var pendingExport by remember { mutableStateOf<ByteArray?>(null) }
    // Code-editor undo/redo snapshots (debounced while typing).
    var undoStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var redoStack by remember { mutableStateOf<List<String>>(emptyList()) }
    var suppressHistory by remember { mutableStateOf(false) }
    LaunchedEffect(customSource) {
      if (suppressHistory) {
        suppressHistory = false
        return@LaunchedEffect
      }
      delay(900)
      if (customSource.isNotBlank() && undoStack.lastOrNull() != customSource) {
        undoStack = (undoStack + customSource).takeLast(50)
        redoStack = emptyList()
      }
    }

    fun draft() =
      StudioDraft(
        mode = mode, name = name, pluginId = pluginId, point = point,
        elementType = elementType, title = title, text = text,
        colorHex = colorHex, backgroundHex = backgroundHex,
        functionLabel = functionLabel, message = message, networkUrl = networkUrl,
        conditionLabel = conditionLabel, conditionValue = conditionValue,
        eventId = eventId, customSource = customSource, itemsText = itemsText,
        visibility = visibility, confirmLabel = confirmLabel, steps = steps,
        manifestJson = manifestJson, children = children, bind = bind,
      )

    fun applyDraft(d: StudioDraft) {
      mode = d.mode; name = d.name; pluginId = d.pluginId; point = d.point
      elementType = d.elementType; title = d.title; text = d.text
      colorHex = d.colorHex; backgroundHex = d.backgroundHex
      functionLabel = d.functionLabel; message = d.message; networkUrl = d.networkUrl
      conditionLabel = d.conditionLabel; conditionValue = d.conditionValue
      eventId = d.eventId; customSource = d.customSource; itemsText = d.itemsText
      visibility = d.visibility; confirmLabel = d.confirmLabel; steps = d.steps
      manifestJson = d.manifestJson; children = d.children; bind = d.bind
    }

    // Restore a saved draft once when the Studio opens.
    LaunchedEffect(Unit) {
      val raw =
        context.getSharedPreferences("ondalira_plugin_studio", android.content.Context.MODE_PRIVATE)
          .getString("draft_v1", null)
      val restored = raw?.let { PluginStudioGenerator.decodeDraft(it) }
      if (restored != null) {
        applyDraft(restored)
        status = "Draft restored. Clear it below to start fresh."
      }
    }

    fun spec() =
      StudioSpec(
        pluginId = pluginId.trim(),
        name = name.trim(),
        point = point,
        elementType = elementType,
        title = title.trim(),
        text = text.trim(),
        colorHex = colorHex.trim(),
        backgroundHex = backgroundHex.trim(),
        function = StudioFunction.entries.first { it.label == functionLabel },
        message = message.trim(),
        networkUrl = networkUrl.trim(),
        condition = StudioCondition.entries.first { it.label == conditionLabel },
        conditionValue = conditionValue.trim(),
        eventId = eventId,
        customSource = if (mode == "No-code") "" else customSource,
        items = itemsText.lines().map { it.trim() }.filter { it.isNotEmpty() },
        visibility = visibility,
        confirmLabel = confirmLabel.trim(),
        steps = steps,
        customManifestJson = if (mode == "Low-code") manifestJson else "",
        children = children,
        bind = bind,
      )

    val exportLauncher =
      rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
      ) { uri ->
        val bytes = pendingExport
        pendingExport = null
        if (uri != null && bytes != null) {
          runCatching {
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
              ?: error("Could not open the chosen file")
          }.onSuccess { status = "Exported .vqp (${bytes.size} bytes). Import it from Plugins." }
            .onFailure { status = "Export failed: ${it.message}" }
        }
      }

    fun validateNow() {
      val current = spec()
      val problems = mutableListOf<String>()
      PluginStudioGenerator.validate(current)?.let { problems += it }
      if (mode != "No-code") {
        problems += PluginStudioGenerator.diagnostics(customSource)
      }
      if (problems.isEmpty()) {
        runCatching {
          val bytes = PluginStudioGenerator.pack(current)
          val inspected = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
          require(inspected.manifest == PluginStudioGenerator.manifest(current)) {
            "Generated manifest did not round-trip"
          }
          require(BundleActions.supported(inspected.manifest)) {
            "Generated bundle is not executable by the host"
          }
          BundleActions.wrapJsEntry(PluginStudioGenerator.source(current))
          bytes.size
        }.onSuccess { size ->
          status =
            "Valid: manifest + code pass host checks, packed .vqp is $size bytes. " +
              "Permissions: ${PluginStudioGenerator.manifest(current).permissions.joinToString(", ")}"
        }.onFailure { problems += it.message ?: "Validation failed" }
      }
      if (problems.isNotEmpty()) {
        status = "Problems:\n" + problems.distinct().joinToString("\n") { "• $it" }
      }
    }

    fun testRun() {
      val current = spec()
      PluginStudioGenerator.validate(current)?.let {
        status = it
        return
      }
      testing = true
      status = "Running sandbox test (dry run — commands and storage are reported, not applied)…"
      scope.launch {
        try {
          val entry = BundleActions.wrapJsEntry(PluginStudioGenerator.source(current))
          val ctx =
            ActionScriptContext(
              positionMs = (testPositionSec.toLongOrNull() ?: 0L).coerceAtLeast(0L) * 1000L,
              durationMs = 3_600_000L,
              title = testTitle,
              storage = mapOf("ui_${current.point}_studio-action" to "true"),
            )
          val parsed =
            if (entry.kind == BundleActions.JsEntryKind.ON_EVENT) {
              TimeScript.runEvent(
                context, entry.body, ctx,
                current.eventId.ifBlank { "playback_started" },
              )
            } else {
              TimeScript.runActionFull(
                context, entry.body, ctx,
                ActionScriptSpec("studio-action", "player.more", current.title),
                canWriteBookmark = "markers.write" in
                  PluginStudioGenerator.manifest(current).permissions,
              )
            }
          status =
            "Test result: ${parsed.text}" +
              (if (parsed.writesBookmark) "\nBookmark would be saved." else "") +
              (if (parsed.commands.isNotEmpty()) {
                "\nCommands (not executed): " +
                  parsed.commands.joinToString(", ") { it.op }
              } else {
                ""
              }) +
              (if (parsed.storageSet.isNotEmpty()) {
                "\nStorage writes (not applied): " +
                  parsed.storageSet.entries.joinToString(", ") { "${it.key}=${it.value}" }
              } else {
                ""
              }) +
              (parsed.panelLines?.let { "\nPanel:\n" + it.joinToString("\n") } ?: "")
        } catch (e: kotlinx.coroutines.CancellationException) {
          throw e
        } catch (e: Exception) {
          status = "Test run failed: ${TimeScript.reason(e)} (${e.message ?: "error"})"
        } finally {
          testing = false
        }
      }
    }

    Column(
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(start = SettingsLayout.horizontalMargin, end = SettingsLayout.horizontalMargin, top = 14.dp, bottom = 24.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (LocalShowSettingsBackArrow.current) {
          IconButton(onClick = { stack.popSafely() }) {
            Icon(
              imageVector = Icons.RoundedFilled.ArrowBack,
              contentDescription = "Back",
              modifier = Modifier.size(24.dp),
            )
          }
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            "STEPS 2–5 · CHOOSE, BUILD, TEST, INSTALL",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            "Plugin Studio",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
      PluginJourneyCard(
        currentStep = 3,
        title = "Build your plugin here",
        subtitle =
          "Work down this page in order: choose the place (Step 2), design " +
            "it (Step 3), test it safely (Step 4), then install it turned " +
            "OFF and enable it in My Plugins (Step 5). No code needed.",
      )
      AppStepHeader(
        step = 2,
        total = 5,
        title = "Choose a Place & Name It",
        description =
          "First pick how you want to build, give your plugin a name, then " +
            "choose where it will appear.",
      )
      AppFieldLabel(
        "How do you want to build?",
        description = "No-code is a simple form — best for your first plugin.",
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("No-code", "Low-code", "Code").forEach { option ->
          FilterChip(
            selected = mode == option,
            onClick = {
              if (option != "No-code" && customSource.isBlank()) {
                customSource = PluginStudioGenerator.source(spec().copy(customSource = ""))
              }
              if (option == "Low-code" && manifestJson.isBlank()) {
                manifestJson =
                  runCatching { PluginStudioGenerator.manifestJson(spec()) }
                    .getOrDefault("")
              }
              mode = option
            },
            label = {
              Text(
                when (option) {
                  "No-code" -> "No-code (form)"
                  "Low-code" -> "Low-code"
                  else -> "Code"
                },
                fontWeight = FontWeight.Bold,
                maxLines = 1,
              )
            },
          )
        }
      }
      OutlinedTextField(name, { name = it }, label = { Text("Plugin name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(
        pluginId, { pluginId = it }, label = { Text("Plugin ID (dev.you.name)") },
        modifier = Modifier.fillMaxWidth(),
      )
      AppFieldLabel(
        "Where should it appear?",
        description =
          "Tap one place below. \"UI element\" shows a button/card on a " +
            "screen; \"On event\" runs by itself, with no button.",
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = eventId.isEmpty(), onClick = { eventId = "" }, label = { Text("UI element") })
        FilterChip(
          selected = eventId.isNotEmpty(),
          onClick = { eventId = "playback_started" },
          label = { Text("On event") },
        )
        OutlinedButton(onClick = { stack.navigateTo(ExtensionCatalogScreen) }) {
          Text("See all places", maxLines = 1)
        }
      }
      if (eventId.isEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          ExtensionPointRegistry.uiPoints.forEach { p ->
            FilterChip(
              selected = point == p.id,
              onClick = { point = p.id },
              label = { Text("${p.title} · ${p.id}", maxLines = 1) },
            )
          }
        }
        AppStepHeader(
          step = 3,
          total = 5,
          title = "Build It — Design Your Element",
          description = "Choose the type, look and behaviour. Preview updates as you go.",
        )
        AppFieldLabel("Element type")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PluginContributionTypes.ALL.sorted().forEach { type ->
            FilterChip(
              selected = elementType == type,
              onClick = { elementType = type },
              label = { Text(type, maxLines = 1) },
            )
          }
        }
        AppFieldLabel(
          "Visibility",
          description = "When the element is shown.",
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          PluginContributionTypes.VISIBILITY.sorted().forEach { rule ->
            FilterChip(
              selected = visibility == rule,
              onClick = { visibility = rule },
              label = { Text(rule, maxLines = 1) },
            )
          }
        }
        if (elementType in setOf("text", "progress")) {
          AppFieldLabel(
            "Live data",
            description =
              "Show real playback data, updated by the app itself. " +
                "Progress follows the playback position.",
          )
          FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            val bindOptions =
              if (elementType == "progress") {
                listOf("" to "Static value", "playback.position" to "Playback position")
              } else {
                listOf(
                  "" to "Static text",
                  "media.title" to "Now playing title",
                  "playback.state" to "Playing / paused",
                  "playback.position" to "Position / duration",
                  "playback.percent" to "Percent played",
                )
              }
            bindOptions.forEach { (value, label) ->
              FilterChip(
                selected = bind == value,
                onClick = { bind = value },
                label = { Text(label, maxLines = 1) },
              )
            }
          }
        }
      } else {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          BundleActions.EVENT_ACTION_IDS.sorted().forEach { event ->
            FilterChip(
              selected = eventId == event,
              onClick = { eventId = event },
              label = { Text(event, maxLines = 1) },
            )
          }
        }
        AppStepHeader(
          step = 3,
          total = 5,
          title = "Build It — Design What It Does",
          description = "What happens when the event fires.",
        )
      }
      OutlinedTextField(title, { title = it }, label = { Text("Element title") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(
        text, { text = it }, label = { Text("Element text (optional)") },
        modifier = Modifier.fillMaxWidth(),
      )
      if (elementType in setOf("list", "card", "dialog")) {
        OutlinedTextField(
          itemsText, { itemsText = it },
          label = {
            Text(
              if (elementType == "list") {
                "List items (one per line; tap runs the action with that item)"
              } else {
                "Lines (one per line)"
              },
            )
          },
          modifier = Modifier.fillMaxWidth(), minLines = 3, maxLines = 8,
        )
      }
      if (elementType in setOf("dialog", "card")) {
        OutlinedTextField(
          confirmLabel, { confirmLabel = it },
          label = { Text("Confirm / action button label (optional)") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      if (elementType in PluginContributionTypes.CONTAINERS) {
        AppFieldLabel(
          "Design your $elementType — add child elements",
          description =
            if (elementType == "page") {
              "This becomes your own full-screen page/tool. Buttons, toggles, " +
                "sliders and inputs inside run your function below."
            } else {
              "Child elements render inside this $elementType in order. " +
                "Interactive children run your function below."
            },
        )
        children.forEachIndexed { index, child ->
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  "Element ${index + 1}",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(
                  onClick = {
                    children = children.filterIndexed { i, _ -> i != index }
                  },
                ) { Text("Remove") }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                PluginStudioGenerator.CHILD_TYPES.forEach { type ->
                  FilterChip(
                    selected = child.type == type,
                    onClick = {
                      children = children.mapIndexed { i, c ->
                        if (i == index) c.copy(type = type) else c
                      }
                    },
                    label = { Text(type, maxLines = 1) },
                  )
                }
              }
              OutlinedTextField(
                child.title,
                { value ->
                  children = children.mapIndexed { i, c ->
                    if (i == index) c.copy(title = value) else c
                  }
                },
                label = { Text("Element title") },
                modifier = Modifier.fillMaxWidth(),
              )
              OutlinedTextField(
                child.text,
                { value ->
                  children = children.mapIndexed { i, c ->
                    if (i == index) c.copy(text = value) else c
                  }
                },
                label = { Text("Element text (optional)") },
                modifier = Modifier.fillMaxWidth(),
              )
            }
          }
        }
        if (children.size < PluginStudioGenerator.MAX_CHILDREN) {
          OutlinedButton(
            onClick = { children = children + StudioChild() },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Add element ${children.size + 1}") }
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          colorHex, { colorHex = it }, label = { Text("Text color #RRGGBB") },
          modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          backgroundHex, { backgroundHex = it }, label = { Text("Background #RRGGBB") },
          modifier = Modifier.weight(1f),
        )
      }

      // Trigger/condition/action workflow: one step by default, add steps
      // to chain actions (each step's condition gates only that step).
      AppFieldLabel(
        "What should it do when tapped?",
        description = "Pick one action, or chain workflow steps below.",
      )
      if (steps.isEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StudioFunction.entries.forEach { fn ->
            FilterChip(
              selected = functionLabel == fn.label,
              onClick = { functionLabel = fn.label },
              label = { Text(fn.label, maxLines = 1) },
            )
          }
        }
        OutlinedTextField(
          message, { message = it }, label = { Text("Message / bookmark label") },
          modifier = Modifier.fillMaxWidth(),
        )
        if (functionLabel == StudioFunction.NETWORK.label) {
          OutlinedTextField(
            networkUrl, { networkUrl = it }, label = { Text("https URL to fetch") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        AppFieldLabel("Condition", description = "Only run when this is true.")
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          StudioCondition.entries.forEach { condition ->
            FilterChip(
              selected = conditionLabel == condition.label,
              onClick = { conditionLabel = condition.label },
              label = { Text(condition.label, maxLines = 1) },
            )
          }
        }
        if (conditionLabel != StudioCondition.NONE.label &&
          conditionLabel != StudioCondition.TOGGLE_ON.label
        ) {
          OutlinedTextField(
            conditionValue, { conditionValue = it }, label = { Text("Condition value") },
            modifier = Modifier.fillMaxWidth(),
          )
        }
        OutlinedButton(
          onClick = {
            val first =
              StudioStep(
                function = StudioFunction.entries.first { it.label == functionLabel },
                message = message, networkUrl = networkUrl,
                condition = StudioCondition.entries.first { it.label == conditionLabel },
                conditionValue = conditionValue,
              )
            steps = listOf(first, StudioStep())
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("Add workflow steps (chain actions)") }
      } else {
        steps.forEachIndexed { index, step ->
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(
              Modifier.padding(14.dp),
              verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
              ) {
                Text(
                  "Workflow step ${index + 1}",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedButton(
                  onClick = {
                    steps = steps.filterIndexed { i, _ -> i != index }
                      .takeIf { it.size > 1 } ?: emptyList()
                  },
                ) { Text("Remove") }
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StudioFunction.entries.forEach { fn ->
                  FilterChip(
                    selected = step.function == fn,
                    onClick = {
                      steps = steps.mapIndexed { i, s ->
                        if (i == index) s.copy(function = fn) else s
                      }
                    },
                    label = { Text(fn.label, maxLines = 1) },
                  )
                }
              }
              OutlinedTextField(
                step.message,
                { value ->
                  steps = steps.mapIndexed { i, s ->
                    if (i == index) s.copy(message = value) else s
                  }
                },
                label = { Text("Message / bookmark label") },
                modifier = Modifier.fillMaxWidth(),
              )
              if (step.function == StudioFunction.NETWORK) {
                OutlinedTextField(
                  step.networkUrl,
                  { value ->
                    steps = steps.mapIndexed { i, s ->
                      if (i == index) s.copy(networkUrl = value) else s
                    }
                  },
                  label = { Text("https URL to fetch") },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
              FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                StudioCondition.entries.forEach { condition ->
                  FilterChip(
                    selected = step.condition == condition,
                    onClick = {
                      steps = steps.mapIndexed { i, s ->
                        if (i == index) s.copy(condition = condition) else s
                      }
                    },
                    label = { Text(condition.label, maxLines = 1) },
                  )
                }
              }
              if (step.condition != StudioCondition.NONE &&
                step.condition != StudioCondition.TOGGLE_ON
              ) {
                OutlinedTextField(
                  step.conditionValue,
                  { value ->
                    steps = steps.mapIndexed { i, s ->
                      if (i == index) s.copy(conditionValue = value) else s
                    }
                  },
                  label = { Text("Condition value") },
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }
        }
        if (steps.size < PluginStudioGenerator.MAX_STEPS) {
          OutlinedButton(
            onClick = { steps = steps + StudioStep() },
            modifier = Modifier.fillMaxWidth(),
          ) { Text("Add step ${steps.size + 1}") }
        }
        OutlinedButton(
          onClick = { steps = emptyList() },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("Back to single action") }
      }

      // Live preview: the real host renderer, preview-only interactions.
      if (eventId.isEmpty()) {
        AppFieldLabel(
          "Live preview",
          description = "Exactly how it will look at $point.",
        )
        StudioElementPreview(spec())
      }
      if (mode == "Low-code") {
        AppFieldLabel(
          "Manifest JSON (low-code)",
          description = "Parsed and host-validated before packing.",
        )
        OutlinedTextField(
          manifestJson, { manifestJson = it },
          modifier = Modifier.fillMaxWidth(), minLines = 8, maxLines = 18,
        )
        OutlinedButton(
          onClick = {
            manifestJson =
              runCatching {
                PluginStudioGenerator.manifestJson(spec().copy(customManifestJson = ""))
              }.getOrElse { status = "Could not generate manifest: ${it.message}"; manifestJson }
          },
          modifier = Modifier.fillMaxWidth(),
        ) { Text("Regenerate manifest from form") }
      }
      if (mode != "No-code") {
        AppFieldLabel(
          if (mode == "Low-code") "Generated code" else "Your entry code",
          description =
            if (mode == "Low-code") {
              "Edit freely — it is validated before packing."
            } else {
              "index.mjs, written by you."
            },
        )
        AppFieldLabel(
          "Templates",
          description = "Loading one replaces the editor content.",
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          PluginStudioGenerator.templates.keys.forEach { templateName ->
            FilterChip(
              selected = false,
              onClick = {
                customSource = PluginStudioGenerator.templates.getValue(templateName)
                status = "Template '$templateName' loaded. Validate or test-run it below."
              },
              label = { Text(templateName) },
            )
          }
        }
        OutlinedTextField(
          customSource, { customSource = it },
          modifier = Modifier.fillMaxWidth(),
          minLines = 6, maxLines = 16,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedButton(
            onClick = {
              val previous = undoStack.dropLast(1).lastOrNull()
              if (previous != null) {
                redoStack = redoStack + customSource
                undoStack = undoStack.dropLast(1)
                suppressHistory = true
                customSource = previous
              }
            },
            enabled = undoStack.size > 1,
            modifier = Modifier.weight(1f),
          ) { Text("Undo") }
          OutlinedButton(
            onClick = {
              val next = redoStack.lastOrNull()
              if (next != null) {
                redoStack = redoStack.dropLast(1)
                undoStack = undoStack + next
                suppressHistory = true
                customSource = next
              }
            },
            enabled = redoStack.isNotEmpty(),
            modifier = Modifier.weight(1f),
          ) { Text("Redo") }
        }
      } else {
        AppCodeBlock(
          title = "Generated code preview",
          code = PluginStudioGenerator.source(spec()),
          language = "JavaScript",
        )
      }

      AppStepHeader(
        step = 4,
        total = 5,
        title = "Test It Safely",
        description =
          "Validate checks the plugin. Test run tries it with sample data " +
          "and changes nothing. Only install (Step 5) when both look good.",
      )
      // Validate + real sandbox dry-run test with fixture ctx.
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
          testPositionSec, { testPositionSec = it },
          label = { Text("Test position (sec)") }, modifier = Modifier.weight(1f),
        )
        OutlinedTextField(
          testTitle, { testTitle = it },
          label = { Text("Test media title") }, modifier = Modifier.weight(1f),
        )
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = { validateNow() },
          modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
          Text("1 · Validate", fontWeight = FontWeight.Bold, maxLines = 1)
        }
        OutlinedButton(
          onClick = { testRun() },
          enabled = !testing,
          modifier = Modifier.weight(1f).heightIn(min = 52.dp),
        ) {
          Text(
            if (testing) "Testing…" else "2 · Test run (dry)",
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
      }
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            context.getSharedPreferences(
              "ondalira_plugin_studio", android.content.Context.MODE_PRIVATE,
            ).edit().putString("draft_v1", PluginStudioGenerator.encodeDraft(draft())).apply()
            status = "Draft saved. It will be restored next time you open Plugin Studio."
          },
          modifier = Modifier.weight(1f),
        ) { Text("Save draft") }
        OutlinedButton(
          onClick = {
            context.getSharedPreferences(
              "ondalira_plugin_studio", android.content.Context.MODE_PRIVATE,
            ).edit().remove("draft_v1").apply()
            applyDraft(StudioDraft())
            status = "Draft cleared."
          },
          modifier = Modifier.weight(1f),
        ) { Text("Clear draft") }
        OutlinedButton(
          onClick = {
            val current = spec()
            val problem = PluginStudioGenerator.validate(current)
            if (problem != null) {
              status = problem
            } else {
              runCatching { PluginStudioGenerator.pack(current) }
                .onSuccess { bytes ->
                  pendingExport = bytes
                  exportLauncher.launch("${current.pluginId}.vqp")
                }
                .onFailure { status = "Could not pack: ${it.message}" }
            }
          },
          modifier = Modifier.weight(1f),
        ) { Text("Export .vqp") }
      }
      AppStepHeader(
        step = 5,
        total = 5,
        title = "Install & Enable",
        description =
          "Install adds your plugin turned OFF. Then open My Plugins, " +
          "review its permissions, and turn it on.",
      )
      if (status.isNotBlank()) {
        AppNotice(
          status,
          error =
            status.contains("failed", ignoreCase = true) ||
              status.contains("could not", ignoreCase = true) ||
              status.startsWith("Problems:"),
        )
      }
      Button(
        onClick = {
          val current = spec()
          val problem = PluginStudioGenerator.validate(current)
          if (problem != null) {
            status = problem
          } else {
            runCatching {
              val bytes = PluginStudioGenerator.pack(current)
              // Same inspection the import path runs; a generated bundle
              // that fails it is never installed.
              val inspected = PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow()
              require(inspected.manifest == PluginStudioGenerator.manifest(current)) {
                "Generated manifest did not round-trip"
              }
              require(BundleActions.supported(inspected.manifest)) {
                "Generated bundle is not executable by the host"
              }
              // Language check: the entry must parse as a valid host entry
              // (one sync onAction/onPosition/onEvent, no async/import).
              BundleActions.wrapJsEntry(PluginStudioGenerator.source(current))
              val record = PluginStudioGenerator.installedRecord(current, bytes)
              val existing =
                PluginBundleV2Store.all(context).firstOrNull { it.manifest.id == record.manifest.id }
              val plan = PluginUpdatePolicy.plan(existing, record)
              PluginBundleV2Store.install(context, record, bytes)
              plan
            }.onSuccess { plan ->
              status =
                when {
                  !plan.isUpdate ->
                    "Installed '${current.name}' disabled. Open Plugins to review permissions and enable it — " +
                      "then it appears at ${if (current.eventId.isEmpty()) current.point else current.eventId}."
                  plan.samePackage ->
                    "'${current.name}' is already installed with identical code; nothing changed."
                  plan.pendingConsent.isNotEmpty() ->
                    "Updated '${current.name}', but it now asks for ${plan.pendingConsent.joinToString()}. " +
                      "It stays disabled until you consent in Plugins."
                  plan.enabled ->
                    "Updated '${current.name}'; no new permissions, so it stays enabled. " +
                      "The previous version is kept for rollback in Plugins."
                  else ->
                    "Updated '${current.name}'; no new permissions, previous version kept for rollback in Plugins."
                }
              Toast.makeText(
                context,
                if (plan.isUpdate) "Plugin updated" else "Plugin installed (disabled)",
                Toast.LENGTH_LONG,
              ).show()
            }.onFailure { status = "Could not install: ${it.message}" }
          }
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
      ) {
        Text(
          "Install plugin (turned OFF)",
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
      OutlinedButton(
        onClick = { stack.navigateTo(PluginsScreen) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text(
          "Then open My Plugins & turn it ON",
          fontWeight = FontWeight.Bold,
          maxLines = 1,
        )
      }
    }
  }
}

/**
 * Live preview through the real host renderer ([PluginContributionElement])
 * with preview-only interactions, so card/list/dialog/toggle/slider look
 * exactly as they will at the chosen point.
 */
@Composable
private fun StudioElementPreview(spec: StudioSpec) {
  val manifest =
    runCatching { PluginStudioGenerator.manifest(spec.copy(customManifestJson = "")) }
      .getOrNull()
  val contribution = manifest?.contributions?.firstOrNull()
  if (manifest == null || contribution == null) {
    AppNotice("Preview unavailable until the form is valid.")
    return
  }
  PluginContributionElement(
    bundle =
      InstalledBundleV2(
        manifest = manifest,
        sha256 = "",
        sizeBytes = 0L,
        files = listOf("manifest.json", "index.mjs"),
        entryPreview = "",
        sourceLabel = "Plugin Studio preview",
      ),
    c = contribution,
    previewOnly = true,
  )
}
