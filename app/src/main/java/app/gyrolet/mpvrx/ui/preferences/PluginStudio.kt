// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.components.AppTextField as OutlinedTextField
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Plugin Studio: no-code / low-code / code creation of real V2 bundles.
 *
 * No-code: pick an extension point, an element type (button/text/toggle/
 * slider), colors, a function (toast/bookmark/play-pause/seek/speed/panel/
 * theme/network) and an optional condition — the generator writes a real
 * manifest + js-module entry, packs a .vqp and installs it through the same
 * PluginBundleV2Store path as imported bundles (disabled, Deny grant; the
 * user enables it explicitly). Low-code edits the generated JS; code mode
 * writes the entry from scratch. Everything generated passes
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
)

internal object PluginStudioGenerator {
  private val json = Json { encodeDefaults = true; prettyPrint = true }
  private val idRegex = Regex("""^[a-z][a-z0-9._-]{2,79}$""")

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
    if (spec.elementType !in setOf("button", "text", "toggle", "slider")) {
      return "Unknown element type"
    }
    val hex = Regex("^#(?:[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$")
    if (spec.colorHex.isNotBlank() && !hex.matches(spec.colorHex.trim())) {
      return "Text color must be #RRGGBB"
    }
    if (spec.backgroundHex.isNotBlank() && !hex.matches(spec.backgroundHex.trim())) {
      return "Background color must be #RRGGBB"
    }
    if (spec.function == StudioFunction.NETWORK) {
      val host = networkHost(spec.networkUrl) ?: return "Network URL must be https://host/..."
      if (PluginNetworkPolicy.usableAllowedDomains(listOf(host)).isEmpty()) {
        return "Network host is not usable: $host"
      }
    }
    if (spec.condition == StudioCondition.POSITION_AFTER ||
      spec.condition == StudioCondition.POSITION_BEFORE
    ) {
      if (spec.conditionValue.toLongOrNull() == null) return "Condition needs seconds (number)"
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
    when (spec.function) {
      StudioFunction.BOOKMARK -> perms += "markers.write"
      StudioFunction.PLAY_PAUSE, StudioFunction.SEEK_FORWARD,
      StudioFunction.SEEK_BACK, StudioFunction.SPEED_CYCLE -> perms += "player.control"
      StudioFunction.PANEL -> perms += "ui.panel"
      StudioFunction.THEME -> perms += "ui.theme"
      StudioFunction.NETWORK -> perms += "network.request"
      StudioFunction.TOAST -> Unit
    }
    if (spec.elementType in setOf("toggle", "slider") ||
      spec.condition == StudioCondition.TOGGLE_ON ||
      spec.function == StudioFunction.SPEED_CYCLE
    ) {
      perms += "storage.private"
    }
    if (spec.eventId.isNotEmpty()) perms += "events.subscribe"
    if (spec.point == "player.panel") perms += "ui.panel"
    return perms.toList()
  }

  fun manifest(spec: StudioSpec): PluginManifestV2 {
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
        if (spec.function == StudioFunction.NETWORK) {
          listOfNotNull(networkHost(spec.networkUrl))
        } else {
          emptyList()
        },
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
              text = spec.text.take(200),
              actionId = if (spec.elementType == "text") "" else "studio-action",
              colorHex = spec.colorHex.trim(),
              backgroundHex = spec.backgroundHex.trim(),
              minValue = 0.0,
              maxValue = 100.0,
              initialValue = if (spec.elementType == "slider") 50.0 else 0.0,
            ),
          )
        },
    )
  }

  private fun jsString(value: String): String =
    Json.encodeToString(value)

  fun source(spec: StudioSpec): String {
    if (spec.customSource.isNotBlank()) return spec.customSource
    val message = spec.message.ifBlank { spec.title }
    val conditionJs =
      when (spec.condition) {
        StudioCondition.NONE -> ""
        StudioCondition.POSITION_AFTER ->
          "if ((ctx.positionMs || 0) < ${(spec.conditionValue.toLongOrNull() ?: 0L) * 1000L}) return 'Not yet';\n  "
        StudioCondition.POSITION_BEFORE ->
          "if ((ctx.positionMs || 0) > ${(spec.conditionValue.toLongOrNull() ?: 0L) * 1000L}) return 'Too late';\n  "
        StudioCondition.TITLE_CONTAINS ->
          "if (!String(ctx.title || '').toLowerCase().includes(${jsString(spec.conditionValue.lowercase())})) return 'Title does not match';\n  "
        StudioCondition.TOGGLE_ON ->
          "var uiValue = (ctx.storage || {})[${jsString("ui_${spec.point}_studio-action")}];\n" +
            "  if (!(uiValue === 'true' || Number(uiValue) >= 50)) return 'Turn it on first';\n  "
      }
    val body =
      when (spec.function) {
        StudioFunction.TOAST -> "return ${jsString(message)};"
        StudioFunction.BOOKMARK ->
          "return JSON.stringify({type:'bookmark', text:${jsString(message)}});"
        StudioFunction.PLAY_PAUSE ->
          "return JSON.stringify({type:'toast', text:'Play/Pause', commands:[{op:'togglePause'}]});"
        StudioFunction.SEEK_FORWARD ->
          "return JSON.stringify({type:'toast', text:'+10s', commands:[{op:'seekBy', offsetMs:10000}]});"
        StudioFunction.SEEK_BACK ->
          "return JSON.stringify({type:'toast', text:'-10s', commands:[{op:'seekBy', offsetMs:-10000}]});"
        StudioFunction.SPEED_CYCLE ->
          "var speeds=[1,1.25,1.5,2]; var cur=Number((ctx.storage||{}).speedIndex||0); " +
            "var next=(cur+1)%speeds.length; " +
            "return JSON.stringify({type:'toast', text:'Speed '+speeds[next]+'x', " +
            "storageSet:{speedIndex:String(next)}, commands:[{op:'setSpeed', speed:speeds[next]}]});"
        StudioFunction.PANEL ->
          "return JSON.stringify({type:'panel', text:${jsString(spec.title)}, " +
            "panelLines:[${jsString(message)}, 'Position: '+Math.floor((ctx.positionMs||0)/1000)+'s', " +
            "'Title: '+String(ctx.title||'—')]});"
        StudioFunction.THEME -> {
          val accent = spec.colorHex.trim().ifBlank { "#FF6B35" }
          val surface = spec.backgroundHex.trim()
          if (surface.isBlank()) {
            "return JSON.stringify({type:'toast', text:'Theme applied', commands:[{op:'themeSet', accent:${jsString(accent)}}]});"
          } else {
            "return JSON.stringify({type:'toast', text:'Theme applied', commands:[{op:'themeSet', accent:${jsString(accent)}, surface:${jsString(surface)}}]});"
          }
        }
        StudioFunction.NETWORK ->
          "if (ctx.networkResult) { return ctx.networkResult.ok ? " +
            "'HTTP '+ctx.networkResult.status+' · '+String(ctx.networkResult.body||'').slice(0,40) : " +
            "'Network failed: '+(ctx.networkResult.error||'unknown'); }\n  " +
            "return JSON.stringify({type:'toast', text:'Fetching…', commands:[{op:'network.request', " +
            "url:${jsString(spec.networkUrl.trim())}, method:'GET'}]});"
      }
    return if (spec.eventId.isNotEmpty()) {
      "// Created in Ondalira Plugin Studio (event plugin)\n" +
        "export function onEvent(ctx, event) {\n  $conditionJs$body\n}\n"
    } else {
      "// Created in Ondalira Plugin Studio\n" +
        "export function onAction(ctx, action) {\n  $conditionJs$body\n}\n"
    }
  }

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
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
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
    var status by remember { mutableStateOf("") }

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
      )

    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text("Plugin Studio", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
      Text(
        "Build a real plugin without code, tweak the generated code, or write it yourself. " +
          "It installs disabled — you review and enable it in Plugins.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("No-code", "Low-code", "Code").forEach { option ->
          FilterChip(
            selected = mode == option,
            onClick = {
              if (option != "No-code" && customSource.isBlank()) {
                customSource = PluginStudioGenerator.source(spec().copy(customSource = ""))
              }
              mode = option
            },
            label = { Text(option) },
          )
        }
      }
      OutlinedTextField(name, { name = it }, label = { Text("Plugin name") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(
        pluginId, { pluginId = it }, label = { Text("Plugin ID (dev.you.name)") },
        modifier = Modifier.fillMaxWidth(),
      )
      Text("Where should it appear?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = eventId.isEmpty(), onClick = { eventId = "" }, label = { Text("UI element") })
        FilterChip(
          selected = eventId.isNotEmpty(),
          onClick = { eventId = "playback_started" },
          label = { Text("On event") },
        )
        OutlinedButton(onClick = { stack.navigateTo(ExtensionCatalogScreen) }) {
          Text("Browse all IDs")
        }
      }
      if (eventId.isEmpty()) {
        ExtensionPointRegistry.uiPoints.forEach { p ->
          FilterChip(
            selected = point == p.id,
            onClick = { point = p.id },
            label = { Text("${p.id} — ${p.location}") },
          )
        }
        Text("Element type", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("button", "text", "toggle", "slider").forEach { type ->
            FilterChip(selected = elementType == type, onClick = { elementType = type }, label = { Text(type) })
          }
        }
      } else {
        BundleActions.EVENT_ACTION_IDS.sorted().forEach { event ->
          FilterChip(selected = eventId == event, onClick = { eventId = event }, label = { Text(event) })
        }
      }
      OutlinedTextField(title, { title = it }, label = { Text("Element title") }, modifier = Modifier.fillMaxWidth())
      OutlinedTextField(text, { text = it }, label = { Text("Element text (optional)") }, modifier = Modifier.fillMaxWidth())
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
      Text("What should it do?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      StudioFunction.entries.forEach { fn ->
        FilterChip(
          selected = functionLabel == fn.label,
          onClick = { functionLabel = fn.label },
          label = { Text(fn.label) },
        )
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
      Text("Condition", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      StudioCondition.entries.forEach { condition ->
        FilterChip(
          selected = conditionLabel == condition.label,
          onClick = { conditionLabel = condition.label },
          label = { Text(condition.label) },
        )
      }
      if (conditionLabel != StudioCondition.NONE.label &&
        conditionLabel != StudioCondition.TOGGLE_ON.label
      ) {
        OutlinedTextField(
          conditionValue, { conditionValue = it }, label = { Text("Condition value") },
          modifier = Modifier.fillMaxWidth(),
        )
      }
      // Live preview: exactly how the element will render at its point,
      // with the chosen colors (updates as you type).
      if (eventId.isEmpty()) {
        Text("Live preview · $point", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        StudioElementPreview(spec())
      }
      if (mode != "No-code") {
        Text(
          if (mode == "Low-code") "Generated code — edit freely" else "Your entry code (index.mjs)",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
        )
        OutlinedTextField(
          customSource, { customSource = it },
          modifier = Modifier.fillMaxWidth(),
          minLines = 6, maxLines = 16,
        )
      } else {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
          Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Generated code preview", style = MaterialTheme.typography.labelLarge)
            SelectionContainer {
              Text(
                PluginStudioGenerator.source(spec()),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
              )
            }
          }
        }
      }
      if (status.isNotBlank()) {
        Text(status, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium)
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
              PluginBundleV2Store.install(
                context,
                PluginStudioGenerator.installedRecord(current, bytes),
                bytes,
              )
            }.onSuccess {
              status =
                "Installed '${current.name}' disabled. Open Plugins to review permissions and enable it — " +
                  "then it appears at ${if (current.eventId.isEmpty()) current.point else current.eventId}."
              Toast.makeText(context, "Plugin installed (disabled)", Toast.LENGTH_LONG).show()
            }.onFailure { status = "Could not install: ${it.message}" }
          }
        },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Build & install plugin") }
      OutlinedButton(
        onClick = { stack.navigateTo(PluginsScreen) },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Open Plugins to enable it") }
    }
  }
}

/** Live preview of the Studio element with the user's own colors. */
@Composable
private fun StudioElementPreview(spec: StudioSpec) {
  val accent =
    spec.colorHex.trim().removePrefix("#").toLongOrNull(16)?.let {
      androidx.compose.ui.graphics.Color(if (spec.colorHex.trim().length == 7) 0xFF000000 or it else it)
    }
  val background =
    spec.backgroundHex.trim().removePrefix("#").toLongOrNull(16)?.let {
      androidx.compose.ui.graphics.Color(if (spec.backgroundHex.trim().length == 7) 0xFF000000 or it else it)
    }
  Surface(
    shape = MaterialTheme.shapes.large,
    color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(
        spec.title.ifBlank { "Element title" },
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = accent ?: MaterialTheme.colorScheme.onSurface,
      )
      if (spec.text.isNotBlank()) {
        Text(spec.text, style = MaterialTheme.typography.bodyMedium, color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant)
      }
      Text(
        "${spec.elementType} · ${spec.function.label}" +
          if (spec.condition != StudioCondition.NONE) " · ${spec.condition.label}" else "",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
