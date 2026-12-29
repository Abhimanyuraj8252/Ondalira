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
  Surface(shape = RoundedCornerShape(24.dp), color = colors.surfaceContainer) {
    Row(
      Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(colors.primary.copy(alpha = .15f), colors.tertiary.copy(alpha = .04f)))).padding(18.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
      Image(painterResource(R.drawable.ondalira_dragon), null, Modifier.size(48.dp))
      Column(Modifier.weight(1f)) {
        Text(if (paused) "Plugins paused" else "Plugins enabled", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("$count installed  ·  " + (if (paused) 0 else enabled) + " active", style = MaterialTheme.typography.bodySmall)
      }
      app.gyrolet.mpvrx.ui.components.IconSwitch(checked = !paused, onCheckedChange = { toggle(!it) },
        modifier = Modifier.semantics { contentDescription = "Enable all plugins with permission" })
    }
  }
}

@Composable
internal fun PluginCard(title: String, kind: String, status: String, active: Boolean, open: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Surface(onClick = open, modifier = Modifier.fillMaxWidth(), border = BorderStroke(1.dp, if (active) colors.primary.copy(alpha = .42f) else colors.outlineVariant), shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
      Surface(shape = RoundedCornerShape(15.dp), color = if (active) colors.primaryContainer else colors.surfaceContainerHigh) {
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
          if (kind == "Built-in") Image(painterResource(R.drawable.ondalira_dragon), null, Modifier.size(36.dp))
          else Text(title.take(1).uppercase(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("$kind  ·  $status", color = if (active) colors.primary else colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
      }
      Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(20.dp), tint = colors.onSurfaceVariant)
    }
  }
}

@Composable
internal fun PluginDetails(title: String, subtitle: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    val colors = MaterialTheme.colorScheme
    Surface(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 18.dp).widthIn(max = 560.dp).fillMaxWidth().heightIn(max = 760.dp),
      shape = RoundedCornerShape(26.dp), color = colors.surface,
      border = BorderStroke(1.dp, colors.outlineVariant),
    ) {
      Column {
        Row(
          Modifier.fillMaxWidth().background(Brush.horizontalGradient(listOf(colors.primaryContainer, colors.surfaceContainer)))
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
