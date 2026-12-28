// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.browser.videolist

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import app.gyrolet.mpvrx.domain.download.formatBytes
import app.gyrolet.mpvrx.domain.media.model.Video
import app.gyrolet.mpvrx.utils.media.MediaInfoParser
import java.io.File
import kotlinx.coroutines.*

@Composable
internal fun FolderTools(
  entries: List<VideoWithPlaybackInfo>,
  pinned: Set<String>,
  onPin: (Video) -> Unit,
  onPlay: (Video) -> Unit,
  dismiss: () -> Unit,
) {
  var mode by rememberSaveable { mutableStateOf("Continue") }
  val videos = remember(entries) { entries.map { it.video } }
  val corrections = remember(videos) { mutableStateMapOf<Int, EpisodeSlot>() }
  var editing by remember(videos) { mutableStateOf<EpisodeSlot?>(null) }
  val edits = corrections.toMap()
  var episodes by remember(videos, edits, mode) { mutableStateOf<List<EpisodeRow>?>(null) }
  LaunchedEffect(videos, edits, mode) {

    if (mode == "Episodes") episodes = withContext(Dispatchers.Default) {
      organizeEpisodes(videos.mapIndexedNotNull { index, video ->
        ensureActive()
        edits[index] ?: run {
          if (video.isAudio) return@mapIndexedNotNull null
          val parsed = runCatching { MediaInfoParser.parse(video.displayName) }.getOrNull() ?: return@mapIndexedNotNull null
          val number = parsed.episode ?: return@mapIndexedNotNull null
          if (parsed.isEpisodeAmbiguous) return@mapIndexedNotNull null
          EpisodeSlot(index, parsed.title.ifBlank { video.bucketDisplayName }, parsed.season, number, parsed.episodeEnd ?: number)
        }
      })
    }
  }
  val queue = remember(entries, mode, pinned) {
    entries.filter { item ->
      when (mode) {
        "Continue" -> !item.isWatched && (item.progressPercentage ?: 0f) > 0f
        "New" -> item.isOldAndUnplayed
        "Unwatched" -> !item.isWatched && !item.video.isAudio
        "Pinned" -> item.video.path in pinned
        else -> false
      }
    }
  }
  var scan by remember(videos) { mutableStateOf(false) }
  var result by remember(videos) { mutableStateOf<DuplicateReport?>(null) }
  var status by remember { mutableStateOf("") }
  LaunchedEffect(scan, videos, mode) {
    if (!scan || mode != "Copies") return@LaunchedEffect
    status = "Checking file sizes…"
    val paths = videos.map { it.path }.filter { it.startsWith("/") }.map(::File)
    result = withContext(Dispatchers.IO) {
      val job = currentCoroutineContext()
      inspectCopies(paths, { job.ensureActive() }) { done, total -> status = "Comparing $done of $total" }
    }
    scan = false
  }
  val edit = editing
  if (edit != null) {
    var series by remember(edit) { mutableStateOf(edit.series) }
    var season by remember(edit) { mutableStateOf(edit.season?.toString().orEmpty()) }
    var number by remember(edit) { mutableStateOf(edit.start.toString()) }
    AlertDialog(onDismissRequest = { editing = null }, title = { Text("Edit grouping") }, text = {
      Column(Modifier.verticalScroll(rememberScrollState())) {
        OutlinedTextField(series, { series = it.take(128) }, label = { Text("Series") }, singleLine = true)
        OutlinedTextField(season, { season = it.filter(Char::isDigit).take(3) }, label = { Text("Season · blank for absolute") }, singleLine = true)
        OutlinedTextField(number, { number = it.filter(Char::isDigit).take(5) }, label = { Text("Episode") }, singleLine = true)
        Text("Changes apply to this preview only. Files stay in place.")
      }
    }, confirmButton = {
      TextButton(enabled = series.isNotBlank() && number.toIntOrNull() != null, onClick = {
        val start = number.toInt()
        corrections[edit.index] = edit.copy(series = series.trim(), season = season.toIntOrNull(), start = start,
          end = if (start == edit.start) edit.end else start)
        editing = null
      }) { Text("Preview") }
    }, dismissButton = { TextButton(onClick = { corrections.remove(edit.index); editing = null }) { Text("Reset") } })
    return
  }
  Dialog(onDismissRequest = dismiss) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
      Column(Modifier.fillMaxWidth().fillMaxHeight(.84f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row {
          Text("Folder tools", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
          TextButton(onClick = dismiss) { Text("Done") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          listOf("Inbox", "Continue", "New", "Unwatched", "Pinned", "Episodes", "Copies").forEach { tab ->
            FilterChip(selected = mode == tab, onClick = { if (mode != tab) { mode = tab; scan = false } }, label = { Text(tab) })
          }
        }
        if (mode == "Inbox") WatchInbox(entries, pinned, onPin, onPlay) else LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          when (mode) {
            "Copies" -> {
              item {
                Text("Compare local files of equal size by content. Nothing is deleted. Document-only files are excluded.")
                Button(onClick = { if (!scan) result = null; scan = !scan }) { Text(if (scan) "Cancel scan" else "Scan folder") }
                if (scan) Text(status)
              }
              result?.let { report ->
                item { Text("Matching groups: " + report.groups.size + " · Extra copies: " + formatBytes(report.bytes) + " · Skipped: " + report.skipped) }
                items(report.groups) { group ->
                  OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                      group.forEach { file -> Text(file.name + if (file.path in pinned) " · Pinned" else "") }
                    }
                  }
                }
              }
            }
            "Episodes" -> {
              val list = episodes
              if (list == null) item { LinearProgressIndicator() }
              else {
                item { Text("Recognized episodes: " + list.size + ". Edit a series name to regroup. Gaps are inferred between known numbers.") }
                items(list) { row ->
                  val slot = row.slot
                  val video = videos.getOrNull(slot.index) ?: return@items
                  row.missing?.let { gap ->
                    Text("Missing " + gap.first + if (gap.last == gap.first) "" else "–" + gap.last, color = MaterialTheme.colorScheme.error)
                  }
                  Text(slot.series + " · " + when (slot.season) { null -> "Absolute"; 0 -> "Special"; else -> "S" + slot.season } +
                    " E" + slot.start + (if (slot.end > slot.start) "–" + slot.end else "") + if (row.alternate) " · Multiple versions" else "",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                  ReviewItem(video, { onPlay(video) }, "Edit") { editing = slot }
                }
              }
            }
            else -> {
              item { Text(queue.size.toString() + " items in this folder") }
              items(queue) { item ->
                ReviewItem(item.video, { onPlay(item.video) }, if (item.video.path in pinned) "Unpin" else "Pin") { onPin(item.video) }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
internal fun ReviewItem(video: Video, play: () -> Unit, label: String, act: () -> Unit) {
  Surface(onClick = play, shape = MaterialTheme.shapes.medium) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
      Text(video.displayName, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
      TextButton(onClick = act) { Text(label) }
    }
  }
}
