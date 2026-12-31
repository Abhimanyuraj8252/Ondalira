// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import java.util.UUID
import kotlinx.coroutines.launch

/**
 * Dynamic UI contributions: renders every enabled bundle's manifest
 * `contributions` for one extension [pointId] with the plugin's own colors.
 * Button/toggle/slider interactions run the contribution's action through
 * the same broker-checked [BundleActions.execute] path as player buttons;
 * toggle/slider values persist host-side and are written into the plugin's
 * private storage (key `ui_<point>_<actionId>`) before the run when the
 * bundle declares storage.private, so its JS reads the new value in
 * ctx.storage. Renders nothing when no enabled bundle contributes here.
 */
@Composable
internal fun PluginContributionHost(pointId: String, modifier: Modifier = Modifier) {
  val context = LocalContext.current
  val bundles =
    remember(context, PluginBundleV2Store.generation) { BundleActions.available(context) }
  val overrides =
    remember(context, PluginUiPlacementStore.generation) {
      PluginUiPlacementStore.load(context)
    }
  val session by PlaybackSession.state.collectAsState()
  // User placement wins over the manifest: pinned/reordered/moved/hidden
  // contributions resolve here; visibility rules evaluate against live
  // playback state. No plugin code runs during rendering.
  val contributions =
    PluginUiPlacementLogic.resolve(bundles, overrides, pointId).filter { placed ->
      PluginUiPlacementLogic.isVisible(
        placed.contribution.visibility,
        hasMedia = session.currentItem != null,
        paused = session.paused,
      )
    }
  if (contributions.isEmpty()) {
    // Still tag the point so Developer Mode tap-to-identify finds it here
    // even before any plugin contributes to it.
    androidx.compose.foundation.layout.Box(modifier.extensionPoint(pointId))
    return
  }
  Column(
    modifier = modifier.fillMaxWidth().extensionPoint(pointId),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    contributions.forEach { placed ->
      PluginContributionElement(placed.bundle, placed.contribution)
    }
  }
}

private fun parseHexColor(hex: String): Color? {
  if (hex.isBlank()) return null
  val value = hex.removePrefix("#").toLongOrNull(16) ?: return null
  return if (hex.length == 7) Color(0xFF000000 or value) else Color(value)
}

@Composable
internal fun PluginContributionElement(
  bundle: InstalledBundleV2,
  c: PluginContribution,
  previewOnly: Boolean = false,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var running by remember(bundle.manifest.id, c.point, c.actionId) { mutableStateOf(false) }
  val accent = parseHexColor(c.colorHex)
  val background = parseHexColor(c.backgroundHex)

  fun run(value: String? = null) {
    if (previewOnly) {
      Toast.makeText(context, "Preview only — install & enable to run", Toast.LENGTH_SHORT)
        .show()
      return
    }
    if (running || c.actionId.isBlank()) return
    running = true
    scope.launch {
      try {
        if (value != null && "storage.private" in bundle.manifest.permissions) {
          PluginStorageBridge.applyMutations(
            context,
            UserProfileStore.getActiveId(context),
            bundle.manifest.id,
            mapOf("ui_${c.point}_${c.actionId}".take(64) to value),
            emptyList(),
          )
        }
        val session = PlaybackSession.state.value
        val positionMs =
          ((PlaybackSession.getCachedPropertyDouble("time-pos") ?: 0.0) * 1000.0)
            .toLong()
            .coerceAtLeast(0L)
        val (_, text) =
          BundleActions.execute(
            context = context,
            bundle = bundle,
            position = positionMs,
            invocationId = UUID.randomUUID().toString(),
            actionId = c.actionId,
            durationMs = (session.currentItem?.durationSeconds ?: 0).toLong() * 1000L,
            mediaTitle = session.currentItem?.title.orEmpty(),
          )
        Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
      } catch (_: Exception) {
        Toast.makeText(context, "Action unavailable. Check Plugins.", Toast.LENGTH_SHORT).show()
      } finally {
        running = false
      }
    }
  }

  when (c.type) {
    "text" ->
      Surface(
        shape = MaterialTheme.shapes.large,
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
          Text(
            c.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = MaterialTheme.typography.bodyMedium,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    "toggle" -> {
      var checked by
        remember(bundle.manifest.id, c.point, c.actionId) {
          mutableStateOf(
            pluginUiValue(context, bundle, c)?.toBooleanStrictOrNull()
              ?: (c.initialValue != 0.0),
          )
        }
      Surface(
        shape = MaterialTheme.shapes.large,
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              c.title,
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = accent ?: MaterialTheme.colorScheme.onSurface,
            )
            if (c.text.isNotBlank()) {
              Text(
                c.text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          Switch(
            checked = checked,
            enabled = !running,
            onCheckedChange = { next ->
              checked = next
              savePluginUiValue(context, bundle, c, next.toString())
              run(next.toString())
            },
          )
        }
      }
    }
    "slider" -> {
      var value by
        remember(bundle.manifest.id, c.point, c.actionId) {
          mutableDoubleStateOf(
            pluginUiValue(context, bundle, c)?.toDoubleOrNull()
              ?: c.initialValue.coerceIn(c.minValue, c.maxValue),
          )
        }
      Surface(
        shape = MaterialTheme.shapes.large,
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
          Text(
            "${c.title}: ${formatUiValue(value)}",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          val sliderRange = c.minValue.toFloat()..c.maxValue.toFloat()
          val sliderState =
            remember(bundle.manifest.id, c.point, c.actionId, sliderRange) {
              SliderState(value.toFloat(), 0, sliderRange)
            }
          sliderState.value = value.toFloat()
          Slider(
            state = sliderState,
            onValueChange = { value = it.toDouble() },
            onValueChangeFinished = {
              savePluginUiValue(context, bundle, c, formatUiValue(value))
              run(formatUiValue(value))
            },
            enabled = !running,
          )
        }
      }
    }
    "card" ->
      Surface(
        shape = MaterialTheme.shapes.large,
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            c.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = MaterialTheme.typography.bodyMedium,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          c.items.forEach { item ->
            Text(
              "• $item",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          c.children.forEach { child ->
            PluginContributionElement(bundle, child, previewOnly)
          }
          if (c.actionId.isNotBlank()) {
            Button(onClick = { run() }, enabled = !running, modifier = Modifier.fillMaxWidth()) {
              Text(c.confirmLabel.ifBlank { c.title })
            }
          }
        }
      }
    "list" ->
      Surface(
        shape = MaterialTheme.shapes.large,
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            c.title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          c.items.forEach { item ->
            TextButton(
              onClick = {
                savePluginUiValue(context, bundle, c, item)
                run(item)
              },
              enabled = !running,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(item, modifier = Modifier.fillMaxWidth())
            }
          }
        }
      }
    "dialog" -> {
      var dialogOpen by
        remember(bundle.manifest.id, c.point, c.actionId, c.title) { mutableStateOf(false) }
      Button(
        onClick = { dialogOpen = true },
        enabled = !running,
        modifier = Modifier.fillMaxWidth(),
        colors =
          if (background != null || accent != null) {
            ButtonDefaults.buttonColors(
              containerColor = background ?: MaterialTheme.colorScheme.primaryContainer,
              contentColor = accent ?: MaterialTheme.colorScheme.onPrimaryContainer,
            )
          } else {
            ButtonDefaults.buttonColors()
          },
      ) {
        Text(if (c.text.isBlank()) c.title else "${c.title} — ${c.text}")
      }
      if (dialogOpen) {
        AlertDialog(
          onDismissRequest = { dialogOpen = false },
          title = { Text(c.title) },
          text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
              if (c.text.isNotBlank()) Text(c.text)
              c.items.forEach { item -> Text("• $item") }
              c.children.forEach { child ->
                PluginContributionElement(bundle, child, previewOnly)
              }
            }
          },
          confirmButton = {
            TextButton(
              onClick = {
                dialogOpen = false
                run()
              },
            ) { Text(c.confirmLabel.ifBlank { "OK" }) }
          },
          dismissButton = {
            TextButton(onClick = { dialogOpen = false }) { Text("Cancel") }
          },
        )
      }
    }
    else ->
      Button(
        onClick = { run() },
        enabled = !running,
        modifier = Modifier.fillMaxWidth(),
        colors =
          if (background != null || accent != null) {
            ButtonDefaults.buttonColors(
              containerColor = background ?: MaterialTheme.colorScheme.primaryContainer,
              contentColor = accent ?: MaterialTheme.colorScheme.onPrimaryContainer,
            )
          } else {
            ButtonDefaults.buttonColors()
          },
      ) {
        Text(if (c.text.isBlank()) c.title else "${c.title} — ${c.text}")
      }
  }
}

private fun formatUiValue(value: Double): String =
  if (value == value.toLong().toDouble()) value.toLong().toString() else "%.2f".format(value)

private fun pluginUiPrefs(context: Context) =
  context.getSharedPreferences("ondalira_plugin_ui", Context.MODE_PRIVATE)

private fun pluginUiKey(bundle: InstalledBundleV2, c: PluginContribution) =
  "${bundle.manifest.id}|${c.point}|${c.actionId}"

private fun pluginUiValue(context: Context, bundle: InstalledBundleV2, c: PluginContribution) =
  pluginUiPrefs(context).getString(pluginUiKey(bundle, c), null)

private fun savePluginUiValue(
  context: Context,
  bundle: InstalledBundleV2,
  c: PluginContribution,
  value: String,
) {
  pluginUiPrefs(context).edit().putString(pluginUiKey(bundle, c), value).apply()
}

