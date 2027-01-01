// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser.videolist

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import java.security.MessageDigest
import java.util.Base64
import kotlinx.coroutines.*

internal fun inboxUntil(now: Long, mute: Boolean) = if (mute) Long.MAX_VALUE else now + 86400000L

@Composable
internal fun WatchInbox(
  entries: List<VideoWithPlaybackInfo>,
  pinned: Set<String>,
  pin: (Video) -> Unit,
  play: (Video) -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("ondalira_inbox", 0) }
  var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
  var revision by remember { mutableIntStateOf(0) }
  var later by remember { mutableStateOf(false) }
  var undo by remember { mutableStateOf<Pair<String, Long>?>(null) }
  LaunchedEffect(Unit) {
    while (true) {
      delay(60000)
      now = System.currentTimeMillis()
    }
  }
  val candidates = remember(entries) { entries.filter {
    !it.video.isAudio && !it.isWatched && (it.isOldAndUnplayed || (it.progressPercentage ?: 0f) > 0f)
  } }
  var keys by remember(candidates) { mutableStateOf<List<String>?>(null) }
  LaunchedEffect(candidates) {
    keys = withContext(Dispatchers.Default) {
      val digest = MessageDigest.getInstance("SHA-256")
      candidates.map {
        ensureActive()
        val identity = it.video.path.ifBlank { it.video.uri.toString() }
        Base64.getEncoder().encodeToString(digest.digest(identity.encodeToByteArray()))
      }
    }
  }
  val ids = keys
  if (ids == null) {
    LinearProgressIndicator()
    return
  }
  val times = remember(ids, revision) { ids.map { prefs.getLong(it, 0L) } }
  val visible = remember(times, now, later) { times.indices.filter { (times[it] > now) == later } }
  fun set(key: String, until: Long, previous: Long?) {
    val edit = prefs.edit()
    if (until == 0L) edit.remove(key) else edit.putLong(key, until)
    edit.apply()
    undo = previous?.let { key to it }
    revision++
  }
  Row {
    TextButton(onClick = { later = !later }) { Text(if (later) "Back to inbox" else "Later · " + times.count { it > now }) }
    undo?.let { (key, time) -> TextButton(onClick = { set(key, time, null) }) { Text("Undo") } }
  }
  LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    item {
      Text(if (later) "Muted and snoozed in this folder" else
        "New · " + visible.count { candidates[it].isOldAndUnplayed } + "    Continue · " +
          visible.count { (candidates[it].progressPercentage ?: 0f) > 0f })
      if (visible.isEmpty()) Text("No items here", style = MaterialTheme.typography.bodyMedium)
    }
    items(visible) { i ->
      val video = candidates[i].video
      OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(8.dp)) {
          ReviewItem(video, { play(video) }, if (video.path in pinned) "Unpin" else "Pin", candidates[i].progressPercentage) { pin(video) }
          if (later) {
            Text(if (times[i] == Long.MAX_VALUE) "Muted" else "Until " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(times[i])))
            TextButton(onClick = { set(ids[i], 0L, times[i]) }) { Text("Restore") }
          } else {
            Row {
              TextButton(onClick = { set(ids[i], inboxUntil(System.currentTimeMillis(), false), times[i]) }) { Text("Snooze 24h") }
              TextButton(onClick = { set(ids[i], inboxUntil(System.currentTimeMillis(), true), times[i]) }) { Text("Mute") }
            }
          }
        }
      }
    }
  }
}
