// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser.videolist

import androidx.compose.ui.Alignment
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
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
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.utils.media.MediaInfoParser
import java.io.File
import kotlinx.coroutines.*
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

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
  var query by remember(mode) { mutableStateOf("") }
  var order by rememberSaveable { mutableStateOf("Folder order") }
  val publicEntries by produceState<List<VideoWithPlaybackInfo>?>(null, entries) {
    value = null
    value = withContext(Dispatchers.IO) {
      val markers = hashMapOf<String, Boolean>()
      entries.filterNot {
        ensureActive()
        io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory.privateItem(it.video.path, it.video.displayName, markers)
      }
    }
  }
  val queueMode = mode !in listOf("Inbox", "Episodes", "Copies")
  val term = query.trim()
  val queue by produceState<List<VideoWithPlaybackInfo>?>(null, entries, publicEntries, mode, pinned, term, order) {
    value = null
    if (!queueMode) return@produceState
    val source = if (mode == "Pinned") entries else publicEntries ?: return@produceState
    if (term.isNotEmpty()) delay(120)
    value = withContext(Dispatchers.Default) {
      val matches = source.filter { item ->
        ensureActive()
        val eligible = when (mode) {
          "Continue" -> !item.isWatched && (item.progressPercentage ?: 0f) > 0f
          "New" -> item.isOldAndUnplayed
          "Unwatched" -> !item.isWatched && !item.video.isAudio
          "Watched" -> item.isWatched && !item.video.isAudio
          "Pinned" -> item.video.path in pinned
          else -> false
        }
        eligible && item.video.displayName.contains(term, ignoreCase = true)
      }
      when (order) {
        "Name A–Z" -> matches.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.video.displayName })
        "Shortest first" -> matches.sortedBy { it.video.duration.takeIf { d -> d > 0 } ?: Long.MAX_VALUE }
        "Longest first" -> matches.sortedByDescending { it.video.duration }
        "Largest first" -> matches.sortedByDescending { it.video.size }
        else -> matches
      }
    }
  }
  var scan by remember(videos) { mutableStateOf(false) }
  var result by remember(videos) { mutableStateOf<DuplicateReport?>(null) }
  var status by remember { mutableStateOf("") }
  LaunchedEffect(scan, videos, mode) {
    if (!scan || mode != "Copies") return@LaunchedEffect
    status = "Checking file sizes…"
    result = withContext(Dispatchers.IO) {
      val paths = videos.map { it.path }.filter { it.startsWith("/") }.map(::File)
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
        AppTextField(series, { series = it.take(128) }, label = { Text("Series") }, singleLine = true)
        AppTextField(season, { season = it.filter(Char::isDigit).take(3) }, label = { Text("Season · blank for absolute") }, singleLine = true)
        AppTextField(number, { number = it.filter(Char::isDigit).take(5) }, label = { Text("Episode") }, singleLine = true)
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
    Surface(shape = MaterialTheme.shapes.extraLarge, color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dialogColor(), border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder()) {
      Column(
        Modifier.widthIn(max = 640.dp).fillMaxWidth().fillMaxHeight(.9f).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            "Folder tools",
            Modifier.weight(1f),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          IconButton(onClick = dismiss) { Icon(Icons.RoundedFilled.Close, "Close folder tools") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          FolderMenu(mode, listOf("Inbox", "Continue", "New", "Unwatched", "Watched", "Pinned", "Episodes", "Copies"),
            Modifier.weight(1f), false) { if (mode != it) { mode = it; scan = false } }
          if (queueMode) FolderMenu(order, listOf("Folder order", "Name A–Z", "Shortest first", "Longest first", "Largest first"),
            Modifier, true) { order = it }
        }
        if (mode == "Inbox") {
          val safe = publicEntries
          if (safe == null) LinearProgressIndicator() else WatchInbox(safe, pinned, onPin, onPlay)
        } else LazyColumn(
          Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          when (mode) {
            "Copies" -> {
              item {
                Text("Compare local files of equal size by content. Nothing is deleted. Document-only files are excluded.")
                Button(onClick = { if (!scan) result = null; scan = !scan }) { Text(if (scan) "Cancel scan" else "Scan folder") }
                if (scan) Text(status)
              }
              result?.let { report ->
                item { Text("Matching groups: " + report.groups.size + " · Extra copies: " + formatBytes(report.bytes) + " · Skipped: " + report.skipped) }
                items(
                  report.groups,
                  key = { group -> group.firstOrNull()?.path ?: group.hashCode().toString() },
                ) { group ->
                  OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                      group.forEach { file ->
                        Text(
                          file.name + if (file.path in pinned) " · Pinned" else "",
                          style = MaterialTheme.typography.bodyMedium,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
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
                items(list, key = { it.slot.index }) { row ->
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
              item(key = "search") {
                AppTextField(value = query, onValueChange = { query = it.take(128) }, singleLine = true,
                  modifier = Modifier.fillMaxWidth(), label = { Text("Search files") },
                  trailingIcon = if (query.isEmpty()) null else {
                    { IconButton(onClick = { query = "" }) { Icon(Icons.RoundedFilled.Close, "Clear search") } }
                  })
              }
              val matches = queue
              if (matches == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
              else {
                item {
                  Text(if (matches.isEmpty()) {
                    if (term.isEmpty()) "No files in this view" else "No matching files"
                  } else "${matches.size} of ${entries.size} files · $order",
                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                items(matches, key = { it.video.path }) { item ->
                  ReviewItem(item.video, { onPlay(item.video) }, if (item.video.path in pinned) "Unpin" else "Pin",
                    if (mode == "Pinned") null else item.progressPercentage) { onPin(item.video) }
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FolderMenu(value: String, choices: List<String>, modifier: Modifier, compact: Boolean, select: (String) -> Unit) {
  var open by remember { mutableStateOf(false) }
  Box(modifier) {
    if (compact) {
      FilledTonalIconButton(onClick = { open = true }) { Icon(Icons.RoundedFilled.Tune, "Sort files") }
    } else {
      Surface(onClick = { open = true }, shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp),
          verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
          Icon(Icons.RoundedFilled.FolderOpen, null)
          Text(value, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
          Icon(Icons.RoundedFilled.ExpandMore, null)
        }
      }
    }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      choices.forEach { choice ->
        DropdownMenuItem(text = { Text(choice) }, trailingIcon = {
          if (choice == value) Icon(Icons.RoundedFilled.Check, null, tint = MaterialTheme.colorScheme.primary)
        }, onClick = { open = false; select(choice) })
      }
    }
  }
}

@Composable
internal fun ReviewItem(video: Video, play: () -> Unit, label: String, progress: Float? = null, act: () -> Unit) {
  Surface(onClick = play, shape = MaterialTheme.shapes.medium, color = OndaliraSurface.cardColor(elevated = true)) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(video.displayName, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(listOf(video.durationFormatted, video.sizeFormatted).filter { it.isNotBlank() }.joinToString(" · "),
          style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (progress != null && progress > 0f) {
          LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
        }
      }
      TextButton(onClick = act) { Text(label) }
    }
  }
}
