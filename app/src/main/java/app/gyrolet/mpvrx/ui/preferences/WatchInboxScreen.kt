// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private const val INBOX_PREFS = "ondalira_watch_inbox"
private const val KEY_SNOOZED = "snoozed_keys"

@Serializable
object WatchInboxScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val db = koinInject<MpvRxDatabase>()
    val recentlyPlayedDao = remember(db) { db.recentlyPlayedDao() }
    val playbackStateDao = remember(db) { db.videoDataDao() }
    val downloadDao = remember(db) { db.downloadItemDao() }

    val recents by recentlyPlayedDao.observeRecentlyPlayed(50).collectAsState(initial = emptyList())
    val downloads by downloadDao.observeAll().collectAsState(initial = emptyList())
    var playbackStates by remember { mutableStateOf<List<PlaybackStateEntity>>(emptyList()) }

    LaunchedEffect(Unit) {
      playbackStates = withContext(Dispatchers.IO) { playbackStateDao.getAllPlaybackStates() }
    }

    val prefs = remember { context.getSharedPreferences(INBOX_PREFS, Context.MODE_PRIVATE) }
    var snoozed by remember { mutableStateOf(prefs.getStringSet(KEY_SNOOZED, emptySet()).orEmpty()) }
    var lastRemoved by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf("All") }

    val activeRecents = recents.filterNot { it.filePath in snoozed }.take(20)
    val inProgress =
      playbackStates
        .filter { it.lastPosition > 0 && !it.hasBeenWatched && it.mediaTitle !in snoozed }
        .take(20)
    val attentionDownloads =
      downloads.filter {
        it.status.uppercase() in setOf("FAILED", "PAUSED", "QUEUED") && "dl_${it.id}" !in snoozed
      }

    fun snooze(key: String) {
      val next = snoozed + key
      snoozed = next
      lastRemoved = key
      prefs.edit().putStringSet(KEY_SNOOZED, next).apply()
    }

    fun undoSnooze() {
      val key = lastRemoved ?: return
      val next = snoozed - key
      snoozed = next
      lastRemoved = null
      prefs.edit().putStringSet(KEY_SNOOZED, next).apply()
    }

    Scaffold(
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(title = "Watch Inbox", onBack = { backstack.popSafely() })
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            "All" to (inProgress.size + activeRecents.size + attentionDownloads.size),
            "Resume" to inProgress.size,
            "Recent" to activeRecents.size,
            "Downloads" to attentionDownloads.size,
          ).forEach { (label, count) ->
            FilterChip(
              selected = tab == label,
              onClick = { tab = label },
              label = { Text("$label ($count)", maxLines = 1, softWrap = false) },
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
        }

        if (lastRemoved != null) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = cs.surfaceContainerHigh,
            border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Text("Snoozed from Watch Inbox", style = MaterialTheme.typography.bodySmall)
              TextButton(onClick = ::undoSnooze) { Text("Undo") }
            }
          }
        }

        if (tab == "All" || tab == "Resume") {
          InboxSection("In Progress (${inProgress.size})") {
            if (inProgress.isEmpty()) {
              Text("No partially watched videos pending.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else {
              inProgress.forEach { state ->
                InboxItemRow(
                  title = state.mediaTitle,
                  subtitle = "Resume at ${state.lastPosition}s",
                  actionLabel = "Snooze",
                  onAction = { snooze(state.mediaTitle) },
                )
              }
            }
          }
        }

        if (tab == "All" || tab == "Recent") {
          InboxSection("Recently Played (${activeRecents.size})") {
            if (activeRecents.isEmpty()) {
              Text("No active continue-watching entries.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else {
              activeRecents.forEach { item ->
                InboxItemRow(
                  title = item.fileName,
                  subtitle = "Recent history item",
                  actionLabel = "Snooze",
                  onAction = { snooze(item.filePath) },
                )
              }
            }
          }
        }

        if (tab == "All" || tab == "Downloads") {
          InboxSection("Unfinished Transfers (${attentionDownloads.size})") {
            if (attentionDownloads.isEmpty()) {
              Text("No paused or failed downloads.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            } else {
              attentionDownloads.forEach { dl ->
                InboxItemRow(
                  title = dl.title.ifBlank { dl.url },
                  subtitle = dl.status,
                  actionLabel = "Dismiss",
                  onAction = { snooze("dl_${dl.id}") },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun InboxSection(title: String, content: @Composable () -> Unit) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = cs.surfaceContainer,
    border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.28f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
      content()
    }
  }
}

@Composable
private fun InboxItemRow(
  title: String,
  subtitle: String,
  actionLabel: String,
  onAction: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.SpaceBetween,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(subtitle, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
    }
    TextButton(onClick = onAction) { Text(actionLabel) }
  }
}
