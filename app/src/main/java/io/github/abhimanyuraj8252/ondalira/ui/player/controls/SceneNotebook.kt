// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls

import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.Writer
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class SceneNote(val positionMs: Long, val title: String)

internal fun writeNotebook(notes: List<SceneNote>, json: Boolean, output: Writer) {
  output.write(if (json) "[\n" else "# Scene notebook\n\n")
  notes.sortedBy { it.positionMs }.forEachIndexed { i, note ->
    if (json) {
      if (i > 0) output.write(",\n")
      output.write(Json.encodeToString(note))
    } else {
      val ms = note.positionMs.coerceAtLeast(0)
      val time = String.format(Locale.ROOT, "%02d:%02d:%02d.%03d", ms / 3600000, ms / 60000 % 60, ms / 1000 % 60, ms % 1000)
      val title = buildString {
        note.title.forEach { c ->
          if (c in "\\`*_[]<>!&|~") append('\\')
          append(if (c.isISOControl()) ' ' else c)
        }
      }
      output.write("- **$time** $title\n")
    }
  }
  if (json) output.write("\n]\n")
}

@Composable
internal fun SceneNotebook(snapshot: () -> List<SceneNote>) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var pending by remember { mutableStateOf<Pair<Boolean, List<SceneNote>>?>(null) }
  var busy by remember { mutableStateOf(false) }
  val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
    val request = pending
    pending = null
    if (uri != null && request == null) {
      Toast.makeText(context, "Export interrupted. Open Chapters and try again.", Toast.LENGTH_LONG).show()
    }
    if (uri != null && request != null) {
      busy = true
      scope.launch {
        try {
          withContext(Dispatchers.IO) {
            checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use {
              writeNotebook(request.second, request.first, it)
            }
          }
          Toast.makeText(context, "Scene notebook exported", Toast.LENGTH_SHORT).show()
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          Toast.makeText(context, "Could not save notebook. Check the selected location.", Toast.LENGTH_LONG).show()
        } finally {
          busy = false
        }
      }
    }
  }
  Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
      Text("Scene notebook", style = MaterialTheme.typography.titleMedium)
      Text("Export titles and timestamps", style = MaterialTheme.typography.bodyMedium)
      Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false, true).forEach { json ->
          OutlinedButton(shape = AppShapeScale.large, modifier = Modifier.weight(1f), contentPadding = PaddingValues(8.dp),
            enabled = pending == null && !busy, onClick = {
              pending = json to snapshot()
              picker.launch(if (json) "scenes.json" else "scenes.md")
            }) { Text(if (json) "JSON" else "Markdown") }
        }
      }
    }
  }
}
