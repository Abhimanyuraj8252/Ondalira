// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private const val INBOX_PREFS = "ondalira_watch_inbox"
private const val KEY_SNOOZED = "snoozed_keys"

private fun formatInboxClock(totalSeconds: Int): String {
  val safe = totalSeconds.coerceAtLeast(0)
  val h = safe / 3600
  val m = (safe % 3600) / 60
  val s = safe % 60
  return if (h > 0) {
    "%d:%02d:%02d".format(h, m, s)
  } else {
    "%d:%02d".format(m, s)
  }
}

private fun cleanDisplayTitle(raw: String): String {
  val trimmed = raw.trim()
  if (trimmed.startsWith("media:v2:")) return "Saved playback session"
  val stripped =
    trimmed
      .replace(Regex("\\s*\\[[^\\]]{1,24}\\]\\s*"), " ")
      .replace('_', ' ')
      .replace(Regex("\\s+"), " ")
      .trim()
  return stripped.ifBlank { trimmed }
}

@Serializable
object WatchInboxScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme

    val db = koinInject<MpvRxDatabase>()
    val history = koinInject<app.gyrolet.mpvrx.domain.recentlyplayed.repository.RecentlyPlayedRepository>()
    val playbackStateDao = remember(db) { db.videoDataDao() }
    val downloadDao = remember(db) { db.downloadItemDao() }
    val recents by remember(history) { history.observeRecentlyPlayed(100) }.collectAsState(initial = emptyList())
    val downloads by remember(downloadDao) {
      downloadDao.observeAll().map { entries ->
        val markers = hashMapOf<String, Boolean>()
        if (UserProfileStore.getActive(context).kidSafeDefault) emptyList()
        else entries.filterNot { item ->
          app.gyrolet.mpvrx.utils.history.HiddenHistory.privateItem(
            File(item.dirPath, item.fileName).absolutePath, item.fileName, markers,
          )
        }
      }.flowOn(Dispatchers.IO)
    }.collectAsState(initial = emptyList())
    // Resume is a projection of public history. Never enumerate private resume keys or cached paths.
    var playbackStates by remember(recents) { mutableStateOf<List<PlaybackStateEntity>>(emptyList()) }
    var titleLookup by remember(recents) { mutableStateOf<Map<String, String>>(emptyMap()) }
    LaunchedEffect(recents) {
      if (recents.isEmpty()) return@LaunchedEffect
      val (titles, states) = withContext(Dispatchers.IO) {
        val titles = linkedMapOf<String, String>()
        val candidates = recents.map { item ->
          val path = item.filePath
          val keys = listOf(PlaybackIdentity.forLocalPath(path), PlaybackIdentity.forUri(path), path)
          keys to item.fileName.ifBlank { File(path).name }
        }
        val indexed = playbackStateDao.statesForInbox(candidates.flatMap { it.first }).associateBy { it.mediaTitle }
        val states = candidates.mapNotNull { (keys, label) ->
          val state = keys.firstNotNullOfOrNull { indexed[it] } ?: return@mapNotNull null
          if (label.isBlank() || state.mediaTitle in titles) return@mapNotNull null
          titles[state.mediaTitle] = label
          state
        }
        titles to states
      }
      titleLookup = titles
      playbackStates = states
    }

    val prefs = remember { context.getSharedPreferences(INBOX_PREFS, Context.MODE_PRIVATE) }
    var snoozed by remember { mutableStateOf(prefs.getStringSet(KEY_SNOOZED, emptySet()).orEmpty()) }
    var lastRemoved by remember { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf("All") }

    val activeRecents = recents.filterNot { it.filePath in snoozed }
    val inProgress =
      playbackStates
        .filter { it.lastPosition > 0 && !it.hasBeenWatched && it.mediaTitle !in snoozed }

    val attentionDownloads =
      downloads.filter {
        it.status.uppercase() in setOf("FAILED", "PAUSED", "QUEUED") && "dl_${it.id}" !in snoozed
      }
    val totalPending = inProgress.size + activeRecents.size + attentionDownloads.size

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
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        // Sculpted Hero Overview Card
        Surface(
          shape = RoundedCornerShape(24.dp),
          color = cs.surfaceContainer,
          border = BorderStroke(0.9.dp, cs.outlineVariant.copy(alpha = 0.28f)),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Column(
            modifier =
              Modifier
                .background(
                  Brush.linearGradient(
                    listOf(
                      cs.primary.copy(alpha = 0.14f),
                      cs.surfaceContainer,
                    ),
                  ),
                )
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(
                shape = RoundedCornerShape(16.dp),
                color = cs.primaryContainer,
                contentColor = cs.onPrimaryContainer,
                modifier = Modifier.size(46.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Icon(Icons.RoundedFilled.VideoLibrary, contentDescription = null, modifier = Modifier.size(24.dp))
                }
              }
              Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "UP NEXT QUEUE",
                  style = MaterialTheme.typography.labelSmall,
                  fontWeight = FontWeight.Bold,
                  color = cs.primary,
                  letterSpacing = 1.4.sp,
                )
                Text(
                  if (totalPending == 0) "You're all caught up" else "$totalPending ${if (totalPending == 1) "item" else "items"} waiting",
                  style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                  fontWeight = FontWeight.Bold,
                  color = cs.onSurface,
                )
              }
            }

            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              InboxMetricPill("Resume", inProgress.size, cs.primary, tab == "Resume", Modifier.weight(1f)) {
                tab = if (tab == "Resume") "All" else "Resume"
              }
              InboxMetricPill("Recent", activeRecents.size, cs.secondary, tab == "Recent", Modifier.weight(1f)) {
                tab = if (tab == "Recent") "All" else "Recent"
              }
              InboxMetricPill("Transfers", attentionDownloads.size, cs.tertiary, tab == "Downloads", Modifier.weight(1f)) {
                tab = if (tab == "Downloads") "All" else "Downloads"
              }
            }
          }
        }

        // Scrollable Filter Chips
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            "All" to totalPending,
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

        AnimatedVisibility(visible = lastRemoved != null) {
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = cs.surfaceContainerHigh,
            border = BorderStroke(0.85.dp, cs.primary.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.SpaceBetween,
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f),
              ) {
                Icon(Icons.RoundedFilled.CheckCircle, null, Modifier.size(18.dp), tint = cs.primary)
                Text("Snoozed from Watch Inbox", style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
              }
              Surface(
                shape = CircleShape,
                color = cs.primary.copy(alpha = 0.16f),
                modifier = Modifier.clip(CircleShape).clickable(onClick = ::undoSnooze),
              ) {
                Text(
                  "Undo",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = cs.primary,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                )
              }
            }
          }
        }

        if (tab == "All" || tab == "Resume") {
          InboxSection(
            title = "In Progress",
            count = inProgress.size,
            accent = cs.primary,
            emptyIcon = Icons.RoundedFilled.PlayArrow,
            emptyText = "No partially watched videos pending.",
            isEmpty = inProgress.isEmpty(),
          ) {
            inProgress.forEach { state ->
              val rawTitle = titleLookup[state.mediaTitle] ?: return@forEach
              val title = cleanDisplayTitle(rawTitle)
              val duration = (state.lastPosition + state.timeRemaining).coerceAtLeast(0)
              val progress =
                if (duration > 0) (state.lastPosition.toFloat() / duration.toFloat()).coerceIn(0.02f, 1f) else null
              val subtitle =
                if (state.timeRemaining > 0) {
                  "At ${formatInboxClock(state.lastPosition)} · ${formatInboxClock(state.timeRemaining)} left"
                } else {
                  "Resume at ${formatInboxClock(state.lastPosition)}"
                }
              InboxItemCard(
                icon = Icons.RoundedFilled.PlayArrow,
                accent = cs.primary,
                title = title,
                subtitle = subtitle,
                progress = progress,
                actionLabel = "Snooze",
                onAction = { snooze(state.mediaTitle) },
              )
            }
          }
        }

        if (tab == "All" || tab == "Recent") {
          InboxSection(
            title = "Recently Played",
            count = activeRecents.size,
            accent = cs.secondary,
            emptyIcon = Icons.RoundedFilled.History,
            emptyText = "No active continue-watching entries.",
            isEmpty = activeRecents.isEmpty(),
          ) {
            activeRecents.forEach { item ->
              val title = cleanDisplayTitle(item.fileName.ifBlank { File(item.filePath).name })
              InboxItemCard(
                icon = Icons.RoundedFilled.History,
                accent = cs.secondary,
                title = title,
                subtitle = File(item.filePath).parentFile?.name?.takeIf { it.isNotBlank() } ?: "Recent playback",
                progress = null,
                actionLabel = "Snooze",
                onAction = { snooze(item.filePath) },
              )
            }
          }
        }

        if (tab == "All" || tab == "Downloads") {
          InboxSection(
            title = "Unfinished Transfers",
            count = attentionDownloads.size,
            accent = cs.tertiary,
            emptyIcon = Icons.RoundedFilled.Download,
            emptyText = "No paused or failed downloads.",
            isEmpty = attentionDownloads.isEmpty(),
          ) {
            attentionDownloads.forEach { dl ->
              InboxItemCard(
                icon = Icons.RoundedFilled.Download,
                accent = cs.tertiary,
                title = dl.title.ifBlank { dl.fileName },
                subtitle = dl.status.lowercase().replaceFirstChar { it.uppercase() },
                progress = null,
                actionLabel = "Dismiss",
                onAction = { snooze("dl_${dl.id}") },
              )
            }
          }
        }

        if (snoozed.isNotEmpty()) {
          Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            TextButton(onClick = {
              snoozed = emptySet()
              lastRemoved = null
              prefs.edit().remove(KEY_SNOOZED).apply()
            }) {
              Icon(Icons.RoundedFilled.Refresh, null, Modifier.size(16.dp))
              Spacer(Modifier.width(6.dp))
              Text("Restore ${snoozed.size} snoozed")
            }
          }
        }
      }
    }
  }
}

@Composable
private fun InboxMetricPill(
  label: String,
  count: Int,
  accent: Color,
  selected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(16.dp)
  Surface(
    modifier = modifier.clip(shape).clickable(onClick = onClick),
    shape = shape,
    color = if (selected) accent.copy(alpha = 0.2f) else cs.surfaceContainerHigh.copy(alpha = 0.85f),
    border =
      BorderStroke(
        if (selected) 1.dp else 0.75.dp,
        if (selected) accent.copy(alpha = 0.65f) else cs.outlineVariant.copy(alpha = 0.2f),
      ),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        count.toString(),
        style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.ExtraBold,
        color = if (selected) accent else cs.onSurface,
      )
      Text(
        label,
        style = MaterialTheme.typography.labelSmall,
        color = cs.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

@Composable
private fun InboxSection(
  title: String,
  count: Int,
  accent: Color,
  emptyIcon: AppIcon,
  emptyText: String,
  isEmpty: Boolean,
  content: @Composable () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
        Text(
          title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.Bold,
          color = cs.onSurface,
        )
      }
      Surface(shape = CircleShape, color = cs.surfaceContainerHigh) {
        Text(
          count.toString(),
          style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
          fontWeight = FontWeight.Bold,
          color = accent,
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp),
        )
      }
    }

    if (isEmpty) {
      Surface(
        shape = RoundedCornerShape(18.dp),
        color = cs.surfaceContainer,
        border = BorderStroke(0.8.dp, cs.outlineVariant.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(shape = CircleShape, color = cs.surfaceContainerHigh, modifier = Modifier.size(36.dp)) {
            Box(contentAlignment = Alignment.Center) {
              Icon(emptyIcon, null, Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            }
          }
          Text(emptyText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        }
      }
    } else {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        content()
      }
    }
  }
}

@Composable
private fun InboxItemCard(
  icon: AppIcon,
  accent: Color,
  title: String,
  subtitle: String,
  progress: Float?,
  actionLabel: String,
  onAction: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = cs.surfaceContainer,
    border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.24f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Surface(
          shape = RoundedCornerShape(13.dp),
          color = accent.copy(alpha = 0.14f),
          contentColor = accent,
          modifier = Modifier.size(42.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(20.dp))
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        Surface(
          shape = CircleShape,
          color = cs.surfaceContainerHigh,
          border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.25f)),
          modifier = Modifier.clip(CircleShape).clickable(onClick = onAction),
        ) {
          Text(
            actionLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.primary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
          )
        }
      }
      if (progress != null) {
        LinearProgressIndicator(
          progress = { progress },
          modifier = Modifier.fillMaxWidth().height(3.dp).clip(CircleShape),
          color = accent,
          trackColor = cs.surfaceContainerHighest,
        )
      }
    }
  }
}
