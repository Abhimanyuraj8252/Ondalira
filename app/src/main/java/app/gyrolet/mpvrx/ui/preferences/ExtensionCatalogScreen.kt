// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.components.AppTextField as OutlinedTextField
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * Extension-point catalog: every stable ID a plugin can target, from
 * [ExtensionPointRegistry] (single source of truth — the
 * docs/PLUGIN_SYSTEM.md table mirrors this list). Tap Copy to copy an ID, or Create to open the
 * Studio prefilled with that point.
 */
@Serializable
internal object ExtensionCatalogScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    var query by rememberSaveable { mutableStateOf("") }
    var kindFilter by rememberSaveable { mutableStateOf("All") }
    val kinds = listOf("All") + ExtensionPointKind.entries.map { it.name }
    val points =
      ExtensionPointRegistry.points.filter { point ->
        (kindFilter == "All" || point.kind.name == kindFilter) &&
          (query.isBlank() ||
            listOf(point.id, point.title, point.location, point.capability)
              .any { it.contains(query.trim(), ignoreCase = true) })
      }
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        "Extension Points",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
      )
      Text(
        "${ExtensionPointRegistry.points.size} stable IDs. Put a plugin at any UI point, " +
          "react to playback events, or call host commands. Turn on Developer Mode and tap " +
          "any highlighted element in the app to get its ID.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
          onClick = {
            val send =
              Intent(Intent.ACTION_SEND).apply {
                type = "application/json"
                putExtra(Intent.EXTRA_SUBJECT, "Ondalira extension-point catalog")
                putExtra(Intent.EXTRA_TEXT, extensionCatalogJson())
              }
            context.startActivity(Intent.createChooser(send, "Export catalog JSON"))
          },
        ) { Text("Export catalog JSON") }
        OutlinedButton(
          onClick = {
            val clipboard =
              context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
              ClipData.newPlainText("extension-catalog", extensionCatalogJson()),
            )
            Toast.makeText(context, "Catalog JSON copied", Toast.LENGTH_SHORT).show()
          },
        ) { Text("Copy catalog JSON") }
      }
      OutlinedTextField(
        query, { query = it },
        label = { Text("Search IDs…") },
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
      )
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        kinds.forEach { kind ->
          FilterChip(
            selected = kindFilter == kind,
            onClick = { kindFilter = kind },
            label = { Text(kind) },
          )
        }
      }
      ExtensionPointKind.entries.forEach { kind ->
        val group = points.filter { it.kind == kind }
        if (group.isEmpty()) return@forEach
        Text(
          when (kind) {
            ExtensionPointKind.UI_POINT -> "UI points — your element renders here"
            ExtensionPointKind.ACTION_SLOT -> "Player action slots"
            ExtensionPointKind.EVENT -> "Playback events — onEvent runs automatically"
            ExtensionPointKind.COMMAND -> "Host commands — return in commands[]"
            ExtensionPointKind.CAPABILITY -> "Capabilities — ctx snapshots & results"
          },
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
        group.forEach { point ->
          Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              SelectionContainer {
                Text(
                  point.id,
                  style = MaterialTheme.typography.titleSmall,
                  fontFamily = FontFamily.Monospace,
                  fontWeight = FontWeight.Bold,
                  color = MaterialTheme.colorScheme.primary,
                )
              }
              Text(
                "${point.title} · ${point.location}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
              )
              Text(point.capability, style = MaterialTheme.typography.bodyMedium)
              SelectionContainer {
                Text(
                  point.usage,
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = FontFamily.Monospace,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (point.requiredPermissions.isNotEmpty()) {
                Text(
                  "Permissions: ${point.requiredPermissions.joinToString(", ")}",
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                  onClick = {
                    val clipboard =
                      context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("extension-point", point.id))
                    Toast.makeText(context, "Copied ${point.id}", Toast.LENGTH_SHORT).show()
                  },
                ) { Text("Copy ID") }
                if (ExtensionPointRegistry.isUiPoint(point.id)) {
                  Button(onClick = { stack.navigateTo(PluginStudioScreen(point.id)) }) {
                    Text("Create plugin here")
                  }
                }
              }
            }
          }
        }
      }
      if (points.isEmpty()) {
        Text("No extension points match \"$query\".", style = MaterialTheme.typography.bodyMedium)
      }
    }
  }
}

/**
 * Plugin developer info page: how the platform works end to end — formats,
 * permissions, events, network, Developer Mode inspector and the Studio.
 * The full ID list lives in [ExtensionCatalogScreen] and docs/PLUGIN_SYSTEM.md.
 */
@Serializable
internal object ExtensionInfoScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    var developerMode by rememberSaveable { mutableStateOf(DeveloperMode.isEnabled(context)) }
    Column(
      Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        "Plugin Developer Guide",
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
      )
      InfoSection(
        "Build without code",
        "Plugin Studio (no-code / low-code / code): pick an extension point, element type " +
          "(button, text, toggle, slider), your colors, a function and a condition. The Studio " +
          "generates a real V2 bundle and installs it disabled for your review.",
      )
      Button(
        onClick = { stack.navigateTo(PluginStudioScreen()) },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Open Plugin Studio") }
      InfoSection(
        "Every ID, one catalog",
        "All ${ExtensionPointRegistry.points.size} extension-point IDs — UI points, player " +
          "slots, events, host commands and capabilities — with where each lives and how to " +
          "target it. The same list is in docs/PLUGIN_SYSTEM.md in the repo.",
      )
      OutlinedButton(
        onClick = { stack.navigateTo(ExtensionCatalogScreen) },
        modifier = Modifier.fillMaxWidth(),
      ) { Text("Browse extension-point catalog") }
      Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          Modifier.padding(14.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              "Developer Mode",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
            )
            Text(
              "Shows a side inspector tool. Tap it, then tap any highlighted element " +
                "anywhere in the app to get its extension-point ID — copy it or create " +
                "a plugin right there with your own colors and function.",
              style = MaterialTheme.typography.bodyMedium,
            )
          }
          Switch(
            checked = developerMode,
            onCheckedChange = { next ->
              developerMode = next
              DeveloperMode.setEnabled(context, next)
            },
          )
        }
      }
      InfoSection(
        "Formats that execute",
        "js-module (sandboxed JavaScript: onAction / onPosition / onEvent, helpers allowed, " +
          "no async/import) and recipe-json execute. lua-restricted, theme-json and wasm are " +
          "import/validation only and are badged \"Import only — will not run\". Legacy mpv " +
          "Lua/JS scripts run only in the separate Developer trust zone.",
      )
      InfoSection(
        "Permissions (20, all enforced)",
        PluginPlatformV2.knownPermissions.sorted().joinToString(", ") +
          ". Deny-by-default: a bundle runs only with the permissions it declared and you granted.",
      )
      InfoSection(
        "Events",
        "Declare an action with an event ID (playback_started, playback_paused, " +
          "playback_resumed, playback_completed, chapter_changed, track_changed) plus " +
          "events.subscribe, and export onEvent(ctx, event). The host dispatches it " +
          "automatically; event actions never render as buttons.",
      )
      InfoSection(
        "Network",
        "network.request is host-executed https to your manifest allowedDomains only " +
          "(exact host or *.example.com; private/local targets always refused). The result " +
          "arrives as ctx.networkResult on the next run.",
      )
      InfoSection(
        "Dynamic UI",
        "Manifest contributions render your button/text/toggle/slider/card/list/dialog " +
          "at any UI point (home.top, settings.top, profile.top, tools.top, plugins.top, " +
          "player slots) with your colors, nested card children, items and a visibility " +
          "rule (always/playing/paused/hasMedia/noMedia). Toggle/slider/list values reach " +
          "your JS via ctx.storage. Users can pin, move, reorder or hide your element " +
          "from Plugin UI placement on the Plugins screen; reset restores your layout.",
      )
      InfoSection(
        "Desktop SDK",
        "sdk/vqp validates and packs Quick Scene and general V2 bundles " +
          "(--template bundle) against the same rules the app enforces. See sdk/README.md.",
      )
    }
  }
}

@Composable
private fun InfoSection(title: String, body: String) {
  Surface(
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerHigh,
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
      Text(body, style = MaterialTheme.typography.bodyMedium)
    }
  }
}

/**
 * Machine-readable export of the whole extension-point catalog, generated
 * from [ExtensionPointRegistry] (never a hand-maintained copy), so external
 * tools and docs can consume the same IDs the app actually dispatches.
 * Format: docs/PLUGIN_SYSTEM.md, "Catalog export (JSON)".
 */
private val CatalogJson = Json { prettyPrint = true }

fun extensionCatalogJson(): String {
  val root =
    buildJsonObject {
      put("schema", "ondalira-extension-catalog")
      put("schemaVersion", 1)
      put("hostApi", PluginPlatformV2.SUPPORTED_HOST_API)
      put("count", ExtensionPointRegistry.points.size)
      put(
        "points",
        buildJsonArray {
          ExtensionPointRegistry.points.forEach { point ->
            add(
              buildJsonObject {
                put("id", point.id)
                put("title", point.title)
                put("kind", point.kind.name)
                put("location", point.location)
                put("capability", point.capability)
                put("usage", point.usage)
                put(
                  "requiredPermissions",
                  buildJsonArray { point.requiredPermissions.forEach { add(it) } },
                )
              },
            )
          }
        },
      )
    }
  return CatalogJson.encodeToString(JsonObject.serializer(), root)
}
