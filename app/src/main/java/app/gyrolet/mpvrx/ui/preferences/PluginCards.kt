// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.Image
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
      Switch(checked = !paused, onCheckedChange = { toggle(!it) },
        modifier = Modifier.semantics { contentDescription = "Enable all plugins with permission" })
    }
  }
}

@Composable
internal fun PluginCard(title: String, kind: String, status: String, active: Boolean, open: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  Surface(onClick = open, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = colors.surfaceContainer) {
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
      Text("›", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
    }
  }
}

@Composable
internal fun PluginDetails(title: String, subtitle: String, dismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
  Dialog(onDismissRequest = dismiss) {
    Surface(shape = RoundedCornerShape(26.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
      Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
          }
          TextButton(onClick = dismiss) { Text("Done") }
        }
        HorizontalDivider()
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
      }
    }
  }
}
