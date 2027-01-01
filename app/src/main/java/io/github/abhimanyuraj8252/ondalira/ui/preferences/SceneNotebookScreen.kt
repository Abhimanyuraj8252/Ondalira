// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.domain.media.LocalMediaStudioEngine
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class SceneNoteEntry(
  val id: String,
  val mediaTitle: String,
  val timestampMs: Long,
  val caption: String,
  val note: String,
  val tag: String = "Scene",
)

object SceneNotebookStore {
  private const val PREFS = "ondalira_scene_notebook"
  private const val KEY_NOTES = "notes"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

  fun loadNotes(context: Context): List<SceneNoteEntry> =
    runCatching {
      val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_NOTES, null)
      if (raw.isNullOrBlank()) emptyList() else json.decodeFromString<List<SceneNoteEntry>>(raw)
    }.getOrDefault(emptyList())

  fun saveNotes(context: Context, notes: List<SceneNoteEntry>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_NOTES, json.encodeToString(notes))
      .apply()
  }

  fun exportMarkdown(notes: List<SceneNoteEntry>): String =
    buildString {
      appendLine("# Ondalira Scene Notebook")
      appendLine()
      notes.forEach { entry ->
        val ts = LocalMediaStudioEngine.formatTimestampSrt(entry.timestampMs).substringBefore(',')
        appendLine("## [${entry.tag}] ${entry.mediaTitle} · `$ts`")
        if (entry.caption.isNotBlank()) appendLine("> ${entry.caption}")
        if (entry.note.isNotBlank()) appendLine(entry.note)
        appendLine()
      }
    }

  fun exportJson(notes: List<SceneNoteEntry>): String = json.encodeToString(notes)
}

@Serializable
object SceneNotebookScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val db = koinInject<OndaliraDatabase>()
    val scope = rememberCoroutineScope()

    var notes by remember { mutableStateOf(SceneNotebookStore.loadNotes(context)) }
    var mediaTitle by rememberSaveable { mutableStateOf("") }
    var timestampSec by rememberSaveable { mutableStateOf("") }
    var caption by rememberSaveable { mutableStateOf("") }
    var noteText by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf("Scene") }
    var filterTag by rememberSaveable { mutableStateOf("All") }
    var status by rememberSaveable { mutableStateOf("") }

    val exportMd =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/markdown")) { uri: Uri? ->
        if (uri != null) {
          runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use {
              it.write(SceneNotebookStore.exportMarkdown(notes).encodeToByteArray())
            }
          }.onSuccess { status = "Exported ${notes.size} scene notes to Markdown." }
        }
      }

    val exportJsonDoc =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) {
          runCatching {
            context.contentResolver.openOutputStream(uri, "wt")?.use {
              it.write(SceneNotebookStore.exportJson(notes).encodeToByteArray())
            }
          }.onSuccess { status = "Exported ${notes.size} scene notes to JSON." }
        }
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(title = "Scene Notebook", onBack = { backstack.popSafely() })
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ToolHero(
          icon = Icons.RoundedFilled.Bookmark,
          title = "Scene Notebook",
          summary = "Capture timestamped scene notes and quotes, then export them cleanly.",
          category = "Media · Notes",
          accentKey = "scene notebook",
          stats = listOf("${notes.size} notes"),
        )
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = OndaliraSurface.cardColor(),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
              Text("Capture Scene Note", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
              TextButton(onClick = {
                val activeTitle = PlaybackSession.propString["media-title"].value ?: PlaybackSession.propString["filename"].value
                val activePos = PlaybackSession.getPropertyDouble("time-pos")?.toLong()
                val activeSub = PlaybackSession.propString["sub-text"].value.orEmpty()
                if (!activeTitle.isNullOrBlank()) mediaTitle = activeTitle
                if (activePos != null) timestampSec = activePos.toString()
                if (activeSub.isNotBlank()) caption = activeSub
                status = if (activeTitle.isNullOrBlank()) "No active playback session; enter details manually." else "Filled from active playback."
              }) {
                Text("Fill from Player", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
            AppTextField(
              value = mediaTitle,
              onValueChange = { mediaTitle = it.take(120) },
              label = { Text("Video / Episode title", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
              value = timestampSec,
              onValueChange = { timestampSec = it.filter(Char::isDigit).take(6) },
              label = { Text("Timestamp (seconds)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
              value = caption,
              onValueChange = { caption = it.take(240) },
              label = { Text("Subtitle / Quote (optional)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
            AppTextField(
              value = noteText,
              onValueChange = { noteText = it.take(500) },
              label = { Text("Your note", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              minLines = 2,
              maxLines = 4,
              modifier = Modifier.fillMaxWidth(),
            )
            Row(
              modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              listOf("Scene", "Study", "Quote", "Edit").forEach { tag ->
                FilterChip(
                  colors = OndaliraControls.filterColors(),
                  shape = CircleShape,
                  selected = selectedTag == tag,
                  onClick = { selectedTag = tag },
                  label = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
              }
              Spacer(modifier = Modifier.width(8.dp))
            }
            Button(
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              onClick = {
                val entry =
                  SceneNoteEntry(
                    id = "sn_${System.currentTimeMillis()}",
                    mediaTitle = mediaTitle.trim(),
                    timestampMs = (timestampSec.toLongOrNull() ?: 0L) * 1000L,
                    caption = caption.trim(),
                    note = noteText.trim(),
                    tag = selectedTag,
                  )
                val next = listOf(entry) + notes
                notes = next
                SceneNotebookStore.saveNotes(context, next)
                noteText = ""
                caption = ""
                status = "Saved note at ${LocalMediaStudioEngine.formatTimestampSrt(entry.timestampMs).substringBefore(',')}."
              },
              enabled = mediaTitle.isNotBlank() && (noteText.isNotBlank() || caption.isNotBlank()),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Save Scene Note", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
              OutlinedButton(shape = RoundedCornerShape(50), onClick = { exportMd.launch("ondalira_notes.md") }, enabled = notes.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text("Export .md", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
              OutlinedButton(shape = RoundedCornerShape(50), onClick = { exportJsonDoc.launch("ondalira_notes.json") }, enabled = notes.isNotEmpty(), modifier = Modifier.weight(1f)) {
                Text("Export .json", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
            OutlinedButton(
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              onClick = {
                scope.launch {
                  val (updated, count) =
                    withContext(Dispatchers.IO) {
                      val markers = hashMapOf<String, Boolean>()
                      val paths =
                        runCatching { db.videoMetadataDao().getAllCachedPaths() }
                          .getOrDefault(emptyList())
                          .filterNot { HiddenHistory.privateItem(it, File(it).name, markers) }
                      SceneNotebookRelinker.relink(notes, paths)
                    }
                  if (count > 0) {
                    notes = updated
                    SceneNotebookStore.saveNotes(context, updated)
                    status = "Relinked $count note(s) to renamed/moved files."
                  } else {
                    status = "All notes already match current public files (0 relinked)."
                  }
                }
              },
              enabled = notes.isNotEmpty(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Relink Renamed Files", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = cs.primary)
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          listOf("All", "Scene", "Study", "Quote", "Edit").forEach { tag ->
            FilterChip(
              colors = OndaliraControls.filterColors(),
              shape = CircleShape,
              selected = filterTag == tag,
              onClick = { filterTag = tag },
              label = { Text(tag, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
        }

        val visibleNotes = notes.filter { filterTag == "All" || it.tag == filterTag }
        visibleNotes.forEach { entry ->
          val ts = LocalMediaStudioEngine.formatTimestampSrt(entry.timestampMs).substringBefore(',')
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = OndaliraSurface.cardColor(),
            border = OndaliraSurface.cardBorder(),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(entry.mediaTitle, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text(
                  "${entry.tag} · $ts",
                  style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace, fontFeatureSettings = "tnum"),
                  color = cs.primary,
                )
              }
              if (entry.caption.isNotBlank()) {
                Text("“${entry.caption}”", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
              }
              if (entry.note.isNotBlank()) {
                Text(entry.note, style = MaterialTheme.typography.bodyMedium)
              }
              TextButton(onClick = {
                val next = notes.filterNot { it.id == entry.id }
                notes = next
                SceneNotebookStore.saveNotes(context, next)
              }) {
                Text("Delete", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}
