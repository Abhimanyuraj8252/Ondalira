// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletTextList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecondaryText
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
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
internal fun PluginContributionHost(
  pointId: String,
  modifier: Modifier = Modifier,
  /**
   * Inside-options hosts (sort-sheet sections, Settings categories) pass
   * true so an empty point takes no space at all — the caller's padding in
   * [modifier] applies only when a contribution actually renders, leaving
   * the host section pixel-identical when no plugin contributes there.
   */
  collapseWhenEmpty: Boolean = false,
) {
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
    androidx.compose.foundation.layout.Box(
      if (collapseWhenEmpty) Modifier.extensionPoint(pointId)
      else modifier.extensionPoint(pointId),
    )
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

/**
 * Live data binding values for text/progress contributions, computed
 * host-side from the real playback session. Pure formatting so it is
 * unit-testable; no plugin code runs to produce these.
 */
internal object PluginBindLogic {
  fun formatClock(totalSeconds: Long): String {
    val s = totalSeconds.coerceAtLeast(0L)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) {
      "%d:%02d:%02d".format(h, m, sec)
    } else {
      "%d:%02d".format(m, sec)
    }
  }

  fun percent(positionSeconds: Double, durationSeconds: Double): Int =
    if (durationSeconds > 0.0 && positionSeconds.isFinite()) {
      ((positionSeconds / durationSeconds) * 100.0).toInt().coerceIn(0, 100)
    } else {
      0
    }

  fun fraction(positionSeconds: Double, durationSeconds: Double): Float =
    if (durationSeconds > 0.0 && positionSeconds.isFinite()) {
      (positionSeconds / durationSeconds).toFloat().coerceIn(0f, 1f)
    } else {
      0f
    }

  /** Bound display text; null when [bind] is empty/unknown (static text). */
  fun text(
    bind: String,
    mediaTitle: String?,
    paused: Boolean,
    positionSeconds: Double,
    durationSeconds: Double,
  ): String? =
    when (bind) {
      "media.title" -> mediaTitle?.takeIf { it.isNotBlank() } ?: "Nothing playing"
      "playback.state" ->
        when {
          mediaTitle.isNullOrBlank() -> "No media"
          paused -> "Paused"
          else -> "Playing"
        }
      "playback.position" ->
        if (durationSeconds > 0.0) {
          "${formatClock(positionSeconds.toLong())} / " +
            formatClock(durationSeconds.toLong())
        } else {
          formatClock(positionSeconds.toLong())
        }
      "playback.percent" -> "${percent(positionSeconds, durationSeconds)}%"
      else -> null
    }
}

/**
 * Current bound value for a text/progress contribution, or null when the
 * element is not bound. Position-bound elements tick once a second while
 * composed (and only then); title/state follow the session flow.
 */
@Composable
private fun boundText(c: PluginContribution): String? {
  if (c.bind.isEmpty()) return null
  val session by PlaybackSession.state.collectAsState()
  var positionSeconds by remember(c.bind) { mutableDoubleStateOf(0.0) }
  if (c.bind == "playback.position" || c.bind == "playback.percent") {
    androidx.compose.runtime.LaunchedEffect(c.bind, session.currentItem) {
      while (true) {
        positionSeconds =
          PlaybackSession.getCachedPropertyDouble("time-pos")
            ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        kotlinx.coroutines.delay(1000L)
      }
    }
  }
  return PluginBindLogic.text(
    bind = c.bind,
    mediaTitle = session.currentItem?.title,
    paused = session.paused,
    positionSeconds = positionSeconds,
    durationSeconds = (session.currentItem?.durationSeconds ?: 0).toDouble(),
  )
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
        Column(
          Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            c.title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          val bound = boundText(c)
          val body = bound ?: c.text
          if (body.isNotBlank()) {
            Text(
              body,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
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
          Modifier.padding(horizontal = 16.dp, vertical = 11.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(Modifier.weight(1f)) {
            Text(
              c.title,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
              color = accent ?: MaterialTheme.colorScheme.onSurface,
            )
            if (c.text.isNotBlank()) {
              Text(
                c.text,
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          IconSwitch(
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
        Column(Modifier.padding(horizontal = 16.dp, vertical = 11.dp)) {
          Text(
            "${c.title}: ${formatUiValue(value)}",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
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
          Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            c.title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (c.items.isNotEmpty()) {
            AppBulletTextList(
              c.items,
              dotColor = accent,
              bodyColor = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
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
          Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Text(
            c.title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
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
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              if (c.text.isNotBlank()) AppSecondaryText(c.text)
              if (c.items.isNotEmpty()) AppBulletTextList(c.items)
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
    "divider" ->
      HorizontalDivider(color = accent ?: MaterialTheme.colorScheme.outlineVariant)
    "progress" -> {
      val bound = boundText(c)
      val session by PlaybackSession.state.collectAsState()
      var livePosition by remember(c.bind) { mutableDoubleStateOf(0.0) }
      if (c.bind == "playback.position") {
        androidx.compose.runtime.LaunchedEffect(c.bind, session.currentItem) {
          while (true) {
            livePosition =
              PlaybackSession.getCachedPropertyDouble("time-pos")
                ?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            kotlinx.coroutines.delay(1000L)
          }
        }
      }
      val fraction =
        if (c.bind == "playback.position") {
          PluginBindLogic.fraction(
            livePosition,
            (session.currentItem?.durationSeconds ?: 0).toDouble(),
          )
        } else {
          ((c.initialValue - c.minValue) / (c.maxValue - c.minValue)).toFloat()
            .coerceIn(0f, 1f)
        }
      Surface(
        shape = contributionShape(c),
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          Modifier.padding((if (c.paddingDp > 0) c.paddingDp else 14).dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            if (bound != null) {
              "${c.title}: $bound"
            } else {
              "${c.title}: ${formatUiValue(c.initialValue)} / ${formatUiValue(c.maxValue)}"
            },
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
            textAlign = contributionAlign(c),
            modifier = Modifier.fillMaxWidth(),
          )
          LinearProgressIndicator(
            progress = { fraction },
            modifier = Modifier.fillMaxWidth(),
            color = accent ?: MaterialTheme.colorScheme.primary,
          )
          if (c.text.isNotBlank()) {
            Text(
              c.text,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
              color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }
    "input" -> {
      var value by
        remember(bundle.manifest.id, c.point, c.actionId) {
          mutableStateOf(pluginUiValue(context, bundle, c) ?: c.text)
        }
      Surface(
        shape = contributionShape(c),
        color = background ?: MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          Modifier.padding((if (c.paddingDp > 0) c.paddingDp else 14).dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            c.title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
          )
          AppTextField(
            value = value,
            onValueChange = { value = it.take(500) },
            placeholder = { if (c.placeholder.isNotBlank()) Text(c.placeholder) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = false,
            maxLines = 4,
          )
          Button(
            onClick = {
              savePluginUiValue(context, bundle, c, value)
              run(value)
            },
            enabled = !running,
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(c.confirmLabel.ifBlank { "Submit" })
          }
        }
      }
    }
    "row", "column", "grid" -> {
      val spacing = (if (c.spacingDp > 0) c.spacingDp else 8).dp
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (c.title.isNotBlank()) {
          Text(
            c.title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
            color = accent ?: MaterialTheme.colorScheme.onSurface,
            textAlign = contributionAlign(c),
            modifier = Modifier.fillMaxWidth(),
          )
        }
        if (c.text.isNotBlank()) {
          Text(
            c.text,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
            color = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        when (c.type) {
          "row" ->
            Row(
              Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(spacing),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              c.children.forEach { child ->
                Box(Modifier.weight(1f)) {
                  PluginContributionElement(bundle, child, previewOnly)
                }
              }
            }
          "grid" ->
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
              c.children.chunked(c.columns.coerceIn(1, PluginContributionTypes.MAX_COLUMNS))
                .forEach { rowChildren ->
                  Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing),
                  ) {
                    rowChildren.forEach { child ->
                      Box(Modifier.weight(1f)) {
                        PluginContributionElement(bundle, child, previewOnly)
                      }
                    }
                    repeat(c.columns - rowChildren.size) { Spacer(Modifier.weight(1f)) }
                  }
                }
            }
          else ->
            Column(verticalArrangement = Arrangement.spacedBy(spacing)) {
              c.children.forEach { child ->
                PluginContributionElement(bundle, child, previewOnly)
              }
            }
        }
      }
    }
    "page" -> {
      var pageOpen by
        remember(bundle.manifest.id, c.point, c.title) { mutableStateOf(false) }
      Button(
        onClick = { pageOpen = true },
        modifier = Modifier.fillMaxWidth(),
        shape = contributionShape(c),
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
      if (pageOpen) {
        // The plugin's own full-screen page/tool: host-rendered from its
        // declared children; Close always returns to the host UI.
        Dialog(
          onDismissRequest = { pageOpen = false },
          properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
          Surface(
            color = background ?: MaterialTheme.colorScheme.background,
            modifier = Modifier.fillMaxSize(),
          ) {
            Column(Modifier.fillMaxSize()) {
              Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  c.title,
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
                  color = accent ?: MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { pageOpen = false }) { Text("Close") }
              }
              Column(
                Modifier.fillMaxSize()
                  .verticalScroll(rememberScrollState())
                  .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement =
                  Arrangement.spacedBy((if (c.spacingDp > 0) c.spacingDp else 10).dp),
              ) {
                if (c.items.isNotEmpty()) {
                  AppBulletTextList(
                    c.items,
                    dotColor = accent,
                    bodyColor = accent ?: MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                c.children.forEach { child ->
                  PluginContributionElement(bundle, child, previewOnly)
                }
                Spacer(Modifier.height(24.dp))
              }
            }
          }
        }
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

private fun contributionShape(c: PluginContribution) =
  if (c.cornerRadiusDp > 0) RoundedCornerShape(c.cornerRadiusDp.dp)
  else RoundedCornerShape(16.dp)

private fun contributionAlign(c: PluginContribution): TextAlign =
  when (c.align) {
    "center" -> TextAlign.Center
    "end" -> TextAlign.End
    else -> TextAlign.Start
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

