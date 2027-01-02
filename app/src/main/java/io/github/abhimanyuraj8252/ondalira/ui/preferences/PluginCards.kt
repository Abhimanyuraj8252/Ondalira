// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.ui.window.DialogProperties
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSectionHeader
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText

/** Quiet selected state for plugin chips: container tint instead of a solid primary fill. */
@Composable
internal fun pluginChipColors() =
  FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    labelColor = MaterialTheme.colorScheme.onSurface,
    iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
    selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
  )

/**
 * Checksum/hash display that never overflows: the hex is grouped in 8-char blocks so it wraps at
 * clean boundaries on narrow screens, stays selectable, and copies the raw (ungrouped) value.
 */
@Composable
internal fun PluginHashText(label: String, hash: String, modifier: Modifier = Modifier) {
  val colors = MaterialTheme.colorScheme
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val copyLabel = stringResource(R.string.ui_copy)
  Surface(
    shape = RoundedCornerShape(12.dp),
    color = colors.surfaceContainerHigh,
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
      verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          label.uppercase(),
          style = OndaliraText.eyebrow,
          color = colors.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        IconButton(
          onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(label, hash))
            AppToast.makeText(context, resources.getString(R.string.plugin_checksum_copied), AppToast.LENGTH_SHORT).show()
          },
          modifier = Modifier.size(36.dp),
        ) {
          Icon(Icons.RoundedFilled.ContentCopy, contentDescription = copyLabel, Modifier.size(17.dp), tint = colors.primary)
        }
      }
      SelectionContainer {
        Text(
          hash.chunked(8).joinToString(" "),
          style = OndaliraText.codeText,
          color = colors.onSurface,
          softWrap = true,
          modifier = Modifier.padding(end = 8.dp),
        )
      }
    }
  }
}

@Composable
internal fun PluginBanner(count: Int, enabled: Int, paused: Boolean, toggle: (Boolean) -> Unit) {
  val colors = MaterialTheme.colorScheme
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = !paused, glass = glass),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        Icons.RoundedFilled.AutoAwesome,
        null,
        Modifier.size(20.dp),
        tint = if (paused) colors.onSurfaceVariant else colors.primary,
      )
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          if (paused) "Plugins paused" else "Plugins active",
          style = OndaliraText.cardTitleSmall,
          color = colors.onSurface,
        )
        Text(
          "$count installed · ${if (paused) 0 else enabled} active",
          style = OndaliraText.cardMeta,
          color = colors.onSurfaceVariant,
        )
      }
      io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(
        checked = !paused,
        onCheckedChange = { toggle(!it) },
        modifier = Modifier.semantics { contentDescription = "Enable all plugins with permission" },
      )
    }
  }
}

/**
 * Honest non-executable marker: shown when [BundleActions.supported] is false
 * (e.g. lua/wasm runtime, an ineligible theme-json bundle, or network.request without usable allowedDomains), so an
 * import-only bundle is never presented as something that will run.
 */
@Composable
internal fun PluginImportOnlyBadge() {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = colors.errorContainer.copy(alpha = 0.75f),
  ) {
    Text(
      text = "Import only — will not run",
      style = OndaliraText.chipLabel,
      color = colors.onErrorContainer,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
      maxLines = 1,
    )
  }
}

/** Declarative theme bundle: no code runs, its colors apply live when enabled. */
@Composable
internal fun PluginThemeBadge() {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = colors.tertiaryContainer.copy(alpha = 0.75f),
  ) {
    Text(
      text = "Theme · applies live",
      style = OndaliraText.chipLabel,
      color = colors.onTertiaryContainer,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
      maxLines = 1,
    )
  }
}

/** Attention badge (blocked / failures / quarantined); wraps, never overflows. */
@Composable
internal fun PluginHealthBadge(label: String) {
  val colors = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = colors.errorContainer.copy(alpha = 0.55f),
  ) {
    Text(
      text = label,
      style = OndaliraText.chipLabel,
      color = colors.onErrorContainer,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun PluginCard(
  title: String,
  kind: String,
  status: String,
  active: Boolean,
  importOnly: Boolean = false,
  isTheme: Boolean = false,
  healthLabel: String? = null,
  open: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  val accent = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.folderColorFor(title)
  val isEnabled = active || status.contains("Enabled", ignoreCase = true) || status.contains("Active", ignoreCase = true)
  val statusBg =
    if (isEnabled) colors.primaryContainer.copy(alpha = 0.55f) else colors.surfaceContainerHigh
  val statusFg =
    if (isEnabled) colors.onPrimaryContainer else colors.onSurfaceVariant
  Surface(
    onClick = open,
    modifier = Modifier.fillMaxWidth(),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = isEnabled, glass = glass),
    shape = RoundedCornerShape(18.dp),
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(12.dp),
          color = accent.copy(alpha = 0.16f),
          modifier = Modifier.size(42.dp),
        ) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (kind == "Built-in") {
              io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(size = 30.dp)
            } else {
              Text(
                title.take(1).uppercase(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accent,
              )
            }
          }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = OndaliraText.cardTitle,
            color = colors.onSurface,
          )
          Text(
            kind,
            color = colors.onSurfaceVariant,
            style = OndaliraText.cardMeta,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
      }
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = statusBg,
        ) {
          Text(
            text = status,
            style = OndaliraText.chipLabel,
            color = statusFg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (isTheme) PluginThemeBadge()
        if (importOnly) PluginImportOnlyBadge()
        if (!healthLabel.isNullOrBlank()) PluginHealthBadge(healthLabel)
      }
    }
  }
}

@Composable
internal fun PluginDetails(title: String, subtitle: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val colors = MaterialTheme.colorScheme
    val maxSheetHeight = minOf(760, LocalConfiguration.current.screenHeightDp - 36).coerceAtLeast(280).dp
    Surface(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = maxSheetHeight),
      shape = MaterialTheme.shapes.extraLarge, color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dialogColor(),
      border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(),
    ) {
      Column {
        Row(
          Modifier.fillMaxWidth().background(colors.primaryContainer.copy(alpha = 0.45f))
            .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(size = 40.dp)
          Text("Plugin settings", Modifier.weight(1f), style = OndaliraText.cardTitle,
            color = colors.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
          FilledTonalIconButton(onClick = dismiss) {
            Icon(Icons.RoundedFilled.Close, contentDescription = "Close plugin settings")
          }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, style = OndaliraText.pageTitle, color = colors.onSurface)
            Text(subtitle, style = OndaliraText.cardMeta, color = colors.onSurfaceVariant)
          }
          content()
        }
      }
    }
  }
}

/**
 * One plugin section: structured header (accent bar + extra-bold title +
 * optional subtitle) over a bordered card on the shared surface ladder, so
 * every group on every plugin screen lines up on the same grid.
 */
@Composable
internal fun PluginGroup(
  label: String,
  subtitle: String? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
    AppSectionHeader(label, subtitle = subtitle)
    Surface(
      shape = RoundedCornerShape(20.dp),
      color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(),
      border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(),
      modifier = Modifier.fillMaxWidth(),
    ) {
      Column(Modifier.fillMaxWidth(), content = content)
    }
  }
}

@Composable
internal fun PluginRow(label: String, icon: AppIcon, enabled: Boolean = true, destructive: Boolean = false, click: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val tint = if (!enabled) colors.onSurface.copy(alpha = .4f) else if (destructive) colors.error else colors.primary
  Surface(onClick = click, enabled = enabled, color = if (destructive) colors.errorContainer.copy(alpha = .32f) else Color.Transparent,
    shape = if (destructive) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 11.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Surface(
        shape = RoundedCornerShape(11.dp),
        color = tint.copy(alpha = 0.14f),
        modifier = Modifier.size(36.dp),
      ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Icon(icon, null, Modifier.size(19.dp), tint = tint)
        }
      }
      Text(label, Modifier.weight(1f), style = OndaliraText.rowTitle,
        color = if (destructive || !enabled) tint else colors.onSurface)
      Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
  }
}

@Composable
internal fun PluginAccess(enabled: Boolean, paused: Boolean, change: () -> Unit) {
  PluginGroup("Access") {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(if (enabled) "Permission granted" else "Allow plugin", style = OndaliraText.rowTitle)
        Text(if (paused) "All plugins are paused" else if (enabled) "Turn off to revoke access" else "Disabled",
          style = OndaliraText.rowSummary, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(checked = enabled, onCheckedChange = { change() },
        modifier = Modifier.semantics { contentDescription = "Allow plugin" })
    }
  }
}
