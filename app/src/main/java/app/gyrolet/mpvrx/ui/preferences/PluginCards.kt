// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.ui.window.DialogProperties
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.icons.AppIcon
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.gyrolet.mpvrx.R

@Composable
internal fun PluginBanner(count: Int, enabled: Int, paused: Boolean, toggle: (Boolean) -> Unit) {
  val colors = MaterialTheme.colorScheme
  val glass = app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive.current
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = !paused, glass = glass),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Row(
      Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        Icons.RoundedFilled.AutoAwesome,
        null,
        Modifier.size(20.dp),
        tint = if (paused) colors.onSurfaceVariant else colors.primary,
      )
      Column(Modifier.weight(1f)) {
        Text(
          if (paused) "Plugins paused" else "Plugins active",
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.SemiBold,
          color = colors.onSurface,
        )
        Text(
          "$count installed · ${if (paused) 0 else enabled} active",
          style = MaterialTheme.typography.labelSmall,
          color = colors.onSurfaceVariant,
        )
      }
      app.gyrolet.mpvrx.ui.components.IconSwitch(
        checked = !paused,
        onCheckedChange = { toggle(!it) },
        modifier = Modifier.semantics { contentDescription = "Enable all plugins with permission" },
      )
    }
  }
}

@Composable
internal fun PluginCard(
  title: String,
  kind: String,
  status: String,
  active: Boolean,
  open: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val glass = app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive.current
  val accent = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.folderColorFor(title)
  val isEnabled = active || status.contains("Enabled", ignoreCase = true) || status.contains("Active", ignoreCase = true)
  val statusBg =
    if (isEnabled) {
      androidx.compose.ui.graphics.Color(0xFF1E9E63).copy(alpha = 0.16f)
    } else {
      colors.surfaceContainerHigh
    }
  val statusFg =
    if (isEnabled) {
      androidx.compose.ui.graphics.Color(0xFF28B874)
    } else {
      colors.onSurfaceVariant
    }
  Surface(
    onClick = open,
    modifier = Modifier.fillMaxWidth(),
    border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = isEnabled, glass = glass),
    shape = RoundedCornerShape(18.dp),
    color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(glass = glass),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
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
              Image(painterResource(R.drawable.ondalira_dragon), null, Modifier.size(30.dp))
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
          )
          Text(
            kind,
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Surface(
          shape = RoundedCornerShape(8.dp),
          color = statusBg,
        ) {
          Text(
            text = status,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = statusFg,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            maxLines = 1,
          )
        }
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.RoundedFilled.Info, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
            Text("Details", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
          }
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Icon(Icons.RoundedFilled.Settings, null, Modifier.size(14.dp), tint = colors.onSurfaceVariant)
            Text("Manage", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
          }
        }
      }
    }
  }
}

@Composable
internal fun PluginDetails(title: String, subtitle: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val colors = MaterialTheme.colorScheme
    Surface(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 760.dp),
      shape = MaterialTheme.shapes.extraLarge, color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.dialogColor(),
      border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(),
    ) {
      Column {
        Row(
          Modifier.fillMaxWidth().background(colors.primaryContainer)
            .padding(start = 18.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
          Image(painterResource(R.drawable.ondalira_dragon), null, Modifier.size(40.dp))
          Text("Plugin settings", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
            color = colors.onPrimaryContainer, maxLines = 1, overflow = TextOverflow.Ellipsis)
          FilledTonalIconButton(onClick = dismiss) {
            Icon(Icons.RoundedFilled.Close, contentDescription = "Close plugin settings")
          }
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)) {
          Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
          Text(subtitle, style = MaterialTheme.typography.labelLarge, color = colors.primary)
          content()
        }
      }
    }
  }
}

@Composable
internal fun PluginGroup(label: String, content: @Composable ColumnScope.() -> Unit) {
  Text(label, Modifier.padding(start = 4.dp, top = 6.dp), style = MaterialTheme.typography.labelLarge,
    color = MaterialTheme.colorScheme.onSurfaceVariant)
  Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.fillMaxWidth(), content = content)
  }
}

@Composable
internal fun PluginRow(label: String, icon: AppIcon, enabled: Boolean = true, destructive: Boolean = false, click: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val tint = if (!enabled) colors.onSurface.copy(alpha = .4f) else if (destructive) colors.error else colors.primary
  Surface(onClick = click, enabled = enabled, color = if (destructive) colors.errorContainer.copy(alpha = .32f) else colors.surfaceContainer,
    shape = if (destructive) RoundedCornerShape(16.dp) else RoundedCornerShape(0.dp)) {
    Row(Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 16.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Icon(icon, null, Modifier.size(22.dp), tint = tint)
      Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
        color = if (destructive || !enabled) tint else colors.onSurface)
      Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
    }
  }
}

@Composable
internal fun PluginAccess(enabled: Boolean, paused: Boolean, change: () -> Unit) {
  PluginGroup("Access") {
    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Column(Modifier.weight(1f)) {
        Text(if (enabled) "Permission granted" else "Allow plugin", style = MaterialTheme.typography.titleMedium)
        Text(if (paused) "All plugins are paused" else if (enabled) "Turn off to revoke access" else "Disabled",
          style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
      }
      app.gyrolet.mpvrx.ui.components.IconSwitch(checked = enabled, onCheckedChange = { change() },
        modifier = Modifier.semantics { contentDescription = "Allow plugin" })
    }
  }
}
