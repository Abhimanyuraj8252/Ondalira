// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.domain.playbackstate.repository.PlaybackStateRepository
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSingleChoiceDialog
import io.github.abhimanyuraj8252.ondalira.repository.WatchStatsRepository
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackIdentity
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

private sealed class InboxItemTarget {
  abstract val key: String

  data class History(override val key: String, val filePath: String?) : InboxItemTarget()

  data class NewItem(override val key: String) : InboxItemTarget()

  data class Download(override val key: String, val downloadId: Long) : InboxItemTarget()
}

private fun formatInboxClock(totalSeconds: Int): String {
  val safe = totalSeconds.coerceAtLeast(0)
  val h = safe / 3600
  val m = (safe % 3600) / 60
  val s = safe % 60
  return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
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

    val db = koinInject<OndaliraDatabase>()
    val history = koinInject<io.github.abhimanyuraj8252.ondalira.domain.recentlyplayed.repository.RecentlyPlayedRepository>()
    val playbackStateRepository = koinInject<PlaybackStateRepository>()
    val watchStatsRepository = koinInject<WatchStatsRepository>()
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val playbackStateDao = remember(db) { db.videoDataDao() }
    val downloadDao = remember(db) { db.downloadItemDao() }
    val metadataDao = remember(db) { db.videoMetadataDao() }
    // Reactively re-read profile and Kids allow-list whenever UserProfileStore emits (T-03, T-11).
    val profileVersion by UserProfileStore.changes.collectAsState()
    val activeProfile = remember(profileVersion) { UserProfileStore.getActive(context) }
    val activeProfileId = activeProfile.id
    val kidsAllowedFolders = remember(profileVersion) { UserProfileStore.getKidsAllowedFolders(context) }

    var recentsLimit by rememberSaveable { mutableIntStateOf(50) }
    val recents by remember(history, recentsLimit) { history.observeRecentlyPlayed(recentsLimit) }.collectAsState(initial = emptyList())
    val downloads by remember(downloadDao, activeProfile, kidsAllowedFolders) {
      downloadDao.observeAll(activeProfileId).map { entries ->
        val markers = hashMapOf<String, Boolean>()
        if (activeProfile.kidSafeDefault) emptyList()
        else entries.filterNot { item ->
          io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory.privateItem(
            File(item.dirPath, item.fileName).absolutePath, item.fileName, markers,
          )
        }
      }.flowOn(Dispatchers.IO)
    }.collectAsState(initial = emptyList())

    val profileAllowedRecents =
      remember(recents, activeProfile, kidsAllowedFolders) {
        recents.filter { UserProfileStore.isPathAllowedForProfile(activeProfile, it.filePath, kidsAllowedFolders) }
      }
    // Resume & New/Unwatched projections respect active profile and HiddenHistory.
    var playbackStates by remember(profileAllowedRecents, activeProfileId) { mutableStateOf<List<PlaybackStateEntity>>(emptyList()) }
    var titleLookup by remember(profileAllowedRecents, activeProfileId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var sourceLookup by remember(profileAllowedRecents, activeProfileId) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var newItems by remember(activeProfile, kidsAllowedFolders, recentsLimit) { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    LaunchedEffect(profileAllowedRecents, activeProfileId) {
      if (profileAllowedRecents.isEmpty()) {
        titleLookup = emptyMap()
        sourceLookup = emptyMap()
        playbackStates = emptyList()
        return@LaunchedEffect
      }
      val (titles, sources, states) = withContext(Dispatchers.IO) {
        val titles = linkedMapOf<String, String>()
        val sources = linkedMapOf<String, String>()
        val candidates = profileAllowedRecents.map { item ->
          val path = item.filePath
          val keys = listOf(PlaybackIdentity.forLocalPath(path), PlaybackIdentity.forUri(path), path)
          val sourceName = File(path).parentFile?.name?.takeIf { it.isNotBlank() }.orEmpty()
          Triple(keys, item.fileName.ifBlank { File(path).name }, sourceName)
        }
        val indexed = playbackStateDao.statesForInbox(candidates.flatMap { it.first }, activeProfileId).associateBy { it.mediaTitle }
        val states = candidates.mapNotNull { (keys, label, sourceName) ->
          val state = keys.firstNotNullOfOrNull { indexed[it] } ?: return@mapNotNull null
          if (label.isBlank() || state.mediaTitle in titles) return@mapNotNull null
          titles[state.mediaTitle] = label
          if (sourceName.isNotBlank()) sources[state.mediaTitle] = sourceName
          state
        }
        Triple(titles, sources, states)
      }
      titleLookup = titles
      sourceLookup = sources
      playbackStates = states
    }
    var inboxStateVersion by remember { mutableIntStateOf(0) }
    LaunchedEffect(activeProfile, kidsAllowedFolders, recentsLimit, inboxStateVersion) {
      newItems = withContext(Dispatchers.IO) {
        val markers = hashMapOf<String, Boolean>()
        val allStates = playbackStateDao.getAllPlaybackStates(activeProfileId).associateBy { it.mediaTitle }
        val results = mutableListOf<Pair<String, String>>()
        var offset = 0
        while (results.size < recentsLimit) {
          val page = metadataDao.searchPage(offset)
          if (page.isEmpty()) break
          offset += page.size
          for (path in page) {
            if (!UserProfileStore.isPathAllowedForProfile(activeProfile, path, kidsAllowedFolders)) continue
            val file = File(path)
            if (io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory.privateItem(path, file.name, markers)) continue
            val key = PlaybackIdentity.forLocalPath(path)
            val st = allStates[key]
            val isNew = st == null || (!st.hasBeenWatched && st.lastPosition == 0 && st.newLabelOverride != false)
            if (isNew) {
              results += key to path
              if (results.size >= recentsLimit) break
            }
          }
        }
        results
      }
    }

    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var inboxState by remember(activeProfileId) {
      mutableStateOf(WatchInboxStore.load(context, activeProfileId, System.currentTimeMillis()))
    }
    var lastUndo by remember(activeProfileId) { mutableStateOf<Pair<String, WatchInboxUndo>?>(null) }
    var actionTarget by remember { mutableStateOf<InboxItemTarget?>(null) }
    var showClearDialog by remember { mutableStateOf(false) }
    var clearHistoryOpt by remember { mutableStateOf(true) }
    var clearInboxPrefsOpt by remember { mutableStateOf(true) }
    var clearDownloadsOpt by remember { mutableStateOf(false) }
    var clearStatsOpt by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf("All") }

    fun persist(next: WatchInboxState) {
      nowMs = System.currentTimeMillis()
      inboxState = WatchInboxStore.save(context, activeProfileId, next, nowMs)
    }

    fun applySnooze(key: String, duration: SnoozeDuration) {
      val t = System.currentTimeMillis()
      val wasPinned = key in inboxState.pinnedKeys
      val prevExpiry = inboxState.snoozedUntil[key]
      persist(inboxState.snooze(key, duration, t))
      lastUndo = "Snoozed (${duration.label})" to WatchInboxUndo.Snoozed(key, wasPinned, prevExpiry)
    }

    fun muteFolder(source: String) {
      if (source.isBlank()) return
      persist(inboxState.muteSource(source))
      lastUndo = "Muted source: $source" to WatchInboxUndo.Muted(source)
    }

    fun runUndo() {
      val entry = lastUndo ?: return
      persist(WatchInboxStateCodec.applyUndo(inboxState, entry.second))
      lastUndo = null
    }

    val activeRecents =
      remember(profileAllowedRecents, inboxState, nowMs) {
        val visible = profileAllowedRecents.filterNot { item ->
          val src = File(item.filePath).parentFile?.name
          inboxState.isSnoozed(item.filePath, nowMs) || inboxState.isSourceMuted(src)
        }
        WatchInboxStateCodec.sortPinnedFirst(visible, { it.filePath }, inboxState.pinnedKeys)
      }
    val inProgress =
      remember(playbackStates, sourceLookup, inboxState, nowMs) {
        val visible = playbackStates.filter { state ->
          state.lastPosition > 0 &&
            !state.hasBeenWatched &&
            !inboxState.isSnoozed(state.mediaTitle, nowMs) &&
            !inboxState.isSourceMuted(sourceLookup[state.mediaTitle])
        }
        WatchInboxStateCodec.sortPinnedFirst(visible, { it.mediaTitle }, inboxState.pinnedKeys)
      }
    val attentionDownloads =
      remember(downloads, inboxState, nowMs) {
        val visible = downloads.filter { dl ->
          val key = "dl_${dl.id}"
          dl.status.uppercase() in setOf("FAILED", "PAUSED", "QUEUED") &&
            !inboxState.isSnoozed(key, nowMs) &&
            !inboxState.isSourceMuted(File(dl.dirPath).name)
        }
        WatchInboxStateCodec.sortPinnedFirst(visible, { "dl_${it.id}" }, inboxState.pinnedKeys)
      }

    val visibleNewItems =
      remember(newItems, inboxState, nowMs) {
        val visible = newItems.filterNot { (key, path) ->
          val src = File(path).parentFile?.name
          inboxState.isSnoozed(key, nowMs) || inboxState.isSourceMuted(src)
        }
        WatchInboxStateCodec.sortPinnedFirst(visible, { it.first }, inboxState.pinnedKeys)
      }
    val totalPending =
      WatchInboxStateCodec.distinctPendingCount(
        inProgressKeys = inProgress.map { it.mediaTitle },
        recentKeys = activeRecents.map { PlaybackIdentity.forLocalPath(it.filePath) },
        newItemKeys = visibleNewItems.map { it.first },
        downloadKeys = attentionDownloads.map { "dl_${it.id}" },
      )
    val pinnedCount =
      (
        inProgress.filter { it.mediaTitle in inboxState.pinnedKeys }.map { it.mediaTitle } +
          activeRecents.filter { it.filePath in inboxState.pinnedKeys }.map { PlaybackIdentity.forLocalPath(it.filePath) } +
          visibleNewItems.filter { it.first in inboxState.pinnedKeys }.map { it.first } +
          attentionDownloads.filter { "dl_${it.id}" in inboxState.pinnedKeys }.map { "dl_${it.id}" }
      ).toSet().size
    val activeSnoozedCount = inboxState.activeSnoozedCount(nowMs)
    val canClearAnything =
      inProgress.isNotEmpty() ||
        activeRecents.isNotEmpty() ||
        attentionDownloads.isNotEmpty() ||
        activeSnoozedCount > 0 ||
        inboxState.mutedSources.isNotEmpty() ||
        inboxState.pinnedKeys.isNotEmpty()

    if (showClearDialog) {
      AppAlertDialog(
        scrollableBody = true,
        onDismissRequest = { showClearDialog = false },
        title = { Text(stringResource(R.string.ond_inbox_clear_title)) },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              stringResource(R.string.ond_inbox_clear_desc),
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
            ClearOptionRow(
              checked = clearHistoryOpt,
              label = stringResource(R.string.ond_inbox_clear_history),
              onToggle = { clearHistoryOpt = it },
            )
            ClearOptionRow(
              checked = clearInboxPrefsOpt,
              label = stringResource(R.string.ond_inbox_clear_prefs),
              onToggle = { clearInboxPrefsOpt = it },
            )
            ClearOptionRow(
              checked = clearDownloadsOpt,
              label = stringResource(R.string.ond_inbox_clear_downloads),
              onToggle = { clearDownloadsOpt = it },
            )
            if (!activeProfile.historyFree) {
              ClearOptionRow(
                checked = clearStatsOpt,
                label = stringResource(R.string.ond_inbox_clear_stats),
                onToggle = { clearStatsOpt = it },
              )
            }
          }
        },
        confirmButton = {
          AppDialogTextButton(
            onClick = {
              val options =
                WatchInboxClearOptions(
                  clearHistory = clearHistoryOpt,
                  clearInboxPrefs = clearInboxPrefsOpt,
                  clearUnfinishedDownloads = clearDownloadsOpt,
                  clearWatchStats = clearStatsOpt && !activeProfile.historyFree,
                )
              if (!options.clearHistory && !options.clearInboxPrefs && !options.clearUnfinishedDownloads && !options.clearWatchStats) {
                AppToast.makeText(context, resources.getString(R.string.ond_inbox_clear_select_one), AppToast.LENGTH_SHORT).show()
                return@AppDialogTextButton
              }
              showClearDialog = false
              scope.launch {
                WatchInboxClearHelper.clear(
                  context = context,
                  db = db,
                  playbackStateRepository = playbackStateRepository,
                  watchStatsRepository = watchStatsRepository,
                  profileId = activeProfileId,
                  options = options,
                )
                nowMs = System.currentTimeMillis()
                inboxState = WatchInboxStore.load(context, activeProfileId, nowMs)
                lastUndo = null
                inboxStateVersion++
                AppToast.makeText(context, resources.getString(R.string.ond_inbox_cleared_toast), AppToast.LENGTH_SHORT).show()
              }
            },
          ) {
            Text(stringResource(R.string.ond_inbox_clear_confirm), color = cs.error, fontWeight = FontWeight.Bold)
          }
        },
        dismissButton = {
          AppDialogTextButton(onClick = { showClearDialog = false }) {
            Text(stringResource(R.string.ond_cancel))
          }
        },
      )
    }

    actionTarget?.let { target ->
      val removeLabel =
        when (target) {
          is InboxItemTarget.History -> stringResource(R.string.ond_inbox_remove_history)
          is InboxItemTarget.Download -> stringResource(R.string.ond_inbox_remove_queue)
          is InboxItemTarget.NewItem -> null
        }
      val choices =
        buildList {
          addAll(SnoozeDuration.entries.map { it.label })
          if (removeLabel != null) add(removeLabel)
        }
      AppSingleChoiceDialog(
        value = choices.first(),
        values = choices,
        onValueChange = { choice ->
          actionTarget = null
          val duration = SnoozeDuration.entries.firstOrNull { it.label == choice }
          if (duration != null) {
            applySnooze(target.key, duration)
          } else {
            scope.launch {
              when (target) {
                is InboxItemTarget.History ->
                  WatchInboxClearHelper.removeSingleHistoryItem(
                    context = context,
                    db = db,
                    playbackStateRepository = playbackStateRepository,
                    profileId = activeProfileId,
                    mediaKey = target.key,
                    filePath = target.filePath,
                  )
                is InboxItemTarget.Download ->
                  WatchInboxClearHelper.removeSingleDownloadItem(
                    context = context,
                    db = db,
                    profileId = activeProfileId,
                    downloadId = target.downloadId,
                  )
                is InboxItemTarget.NewItem -> Unit
              }
              nowMs = System.currentTimeMillis()
              inboxState = WatchInboxStore.load(context, activeProfileId, nowMs)
              lastUndo = null
              inboxStateVersion++
              AppToast.makeText(context, resources.getString(R.string.ond_inbox_removed_toast), AppToast.LENGTH_SHORT).show()
            }
          }
        },
        onDismissRequest = { actionTarget = null },
        title = { Text(stringResource(R.string.ond_inbox_item_actions)) },
        valueToText = { AnnotatedString(it) },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.ond_title_watch_inbox),
          onBack = { backstack.popSafely() },
          extraActions = {
            IconButton(
              onClick = { showClearDialog = true },
            ) {
              Icon(
                Icons.RoundedFilled.Delete,
                contentDescription = stringResource(R.string.ond_inbox_clear_title),
                tint = if (canClearAnything) cs.error else cs.onSurfaceVariant,
              )
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
      ) {
        item(key = "hero") {
        val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          ToolHero(
            icon = Icons.RoundedFilled.VideoLibrary,
            title = "Watch Inbox",
            summary = "Resume unfinished videos, catch new arrivals and clear transfers from one inbox.",
            category = "Media · Queue",
            accentKey = "watch inbox video",
            stats =
              listOf(
                "$totalPending pending",
                "${inProgress.size} to resume",
                "${attentionDownloads.size} transfers",
              ),
          )
          // Ref #4 clean action bar: Inbox | Templates | Clear
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = CircleShape,
              color = cs.primary,
              contentColor = cs.onPrimary,
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.VideoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                Text(
                  text = if (totalPending == 0) "Inbox" else "Inbox ($totalPending)",
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
            }
            Surface(
              onClick = { backstack.navigateTo(DownloadTemplatesScreen) },
              shape = CircleShape,
              color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
              border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.Tune, contentDescription = null, modifier = Modifier.size(16.dp), tint = cs.primary)
                Text("Templates", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
            }
            Surface(
              onClick = { showClearDialog = true },
              shape = CircleShape,
              color = cs.errorContainer.copy(alpha = 0.65f),
              border = BorderStroke(0.75.dp, cs.error.copy(alpha = 0.35f)),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.RoundedFilled.Delete, contentDescription = null, modifier = Modifier.size(15.dp), tint = cs.error)
                Text(
                  stringResource(R.string.ond_inbox_clear_action),
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.SemiBold,
                  color = cs.error,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  softWrap = false,
                )
              }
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
            InboxMetricPill("New", visibleNewItems.size, cs.tertiary, tab == "New", Modifier.weight(1f)) {
              tab = if (tab == "New") "All" else "New"
            }
            InboxMetricPill("Transfers", attentionDownloads.size, cs.tertiary, tab == "Downloads", Modifier.weight(1f)) {
              tab = if (tab == "Downloads") "All" else "Downloads"
            }
          }
        }
        }

        // Scrollable Filter Chips
        item(key = "chips") {
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          listOf(
            "All" to totalPending,
            "Resume" to inProgress.size,
            "New" to visibleNewItems.size,
            "Recent" to activeRecents.size,
            "Downloads" to attentionDownloads.size,
          ).forEach { (label, count) ->
            FilterChip(
              colors = OndaliraControls.filterColors(),
              shape = CircleShape,
              selected = tab == label,
              onClick = { tab = label },
              label = { Text("$label ($count)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            )
          }
          Spacer(modifier = Modifier.width(8.dp))
        }
        }

        item(key = "undo") {
        AnimatedVisibility(visible = lastUndo != null) {
          val message = lastUndo?.first.orEmpty()
          Surface(
            shape = RoundedCornerShape(16.dp),
            color = OndaliraSurface.cardColor(elevated = true),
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
                Text(message, style = MaterialTheme.typography.bodySmall, color = cs.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
              }
              Surface(
                shape = CircleShape,
                color = cs.primary.copy(alpha = 0.16f),
                modifier = Modifier.clip(CircleShape).clickable(onClick = ::runUndo),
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
        }

        if (tab == "All" || tab == "Resume") {
          item(key = "sec_resume") {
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
              val sourceName = sourceLookup[state.mediaTitle]
              val subtitle =
                buildString {
                  if (state.timeRemaining > 0) {
                    append("At ${formatInboxClock(state.lastPosition)} · ${formatInboxClock(state.timeRemaining)} left")
                  } else {
                    append("Resume at ${formatInboxClock(state.lastPosition)}")
                  }
                  if (!sourceName.isNullOrBlank()) append(" · $sourceName")
                }
              val matchedPath =
                profileAllowedRecents.firstOrNull { item ->
                  PlaybackIdentity.forLocalPath(item.filePath) == state.mediaTitle ||
                    PlaybackIdentity.forUri(item.filePath) == state.mediaTitle ||
                    item.filePath == state.mediaTitle
                }?.filePath
              InboxItemCard(
                icon = Icons.RoundedFilled.PlayArrow,
                accent = cs.primary,
                title = title,
                subtitle = subtitle,
                progress = progress,
                pinned = state.mediaTitle in inboxState.pinnedKeys,
                onTogglePin = { persist(inboxState.togglePin(state.mediaTitle)) },
                onMuteSource = sourceName?.takeIf { it.isNotBlank() }?.let { src -> { muteFolder(src) } },
                actionLabel = "Options",
                onAction = { actionTarget = InboxItemTarget.History(state.mediaTitle, matchedPath) },
              )
            }
          }
          }
        }

        if (tab == "All" || tab == "New") {
          item(key = "sec_new") {
            InboxSection(
              title = "New & Unwatched",
              count = visibleNewItems.size,
              accent = cs.primary,
              emptyIcon = Icons.RoundedFilled.AutoAwesome,
              emptyText = "No unwatched items indexed yet.",
              isEmpty = visibleNewItems.isEmpty(),
            ) {
              Text(
                stringResource(R.string.ond_inbox_new_note),
                style = MaterialTheme.typography.labelSmall,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
              visibleNewItems.forEach { (key, path) ->
                val file = File(path)
                val sourceName = file.parentFile?.name?.takeIf { it.isNotBlank() }
                InboxItemCard(
                  icon = Icons.RoundedFilled.AutoAwesome,
                  accent = cs.primary,
                  title = cleanDisplayTitle(file.name),
                  subtitle = sourceName ?: "New item",
                  progress = null,
                  pinned = key in inboxState.pinnedKeys,
                  onTogglePin = { persist(inboxState.togglePin(key)) },
                  onMuteSource = sourceName?.let { src -> { muteFolder(src) } },
                  actionLabel = "Snooze",
                  onAction = { actionTarget = InboxItemTarget.NewItem(key) },
                )
              }
            }
          }
        }

        if (tab == "All" || tab == "Recent") {
          item(key = "sec_recent") {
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
              val sourceName = File(item.filePath).parentFile?.name?.takeIf { it.isNotBlank() }
              InboxItemCard(
                icon = Icons.RoundedFilled.History,
                accent = cs.secondary,
                title = title,
                subtitle = sourceName ?: "Recent playback",
                progress = null,
                pinned = item.filePath in inboxState.pinnedKeys,
                onTogglePin = { persist(inboxState.togglePin(item.filePath)) },
                onMuteSource = sourceName?.let { src -> { muteFolder(src) } },
                actionLabel = "Options",
                onAction = { actionTarget = InboxItemTarget.History(item.filePath, item.filePath) },
              )
            }
          }
          }
        }

        if (tab == "All" || tab == "Downloads") {
          item(key = "sec_downloads") {
          InboxSection(
            title = "Unfinished Transfers",
            count = attentionDownloads.size,
            accent = cs.tertiary,
            emptyIcon = Icons.RoundedFilled.Download,
            emptyText = "No paused or failed downloads.",
            isEmpty = attentionDownloads.isEmpty(),
          ) {
            attentionDownloads.forEach { dl ->
              val key = "dl_${dl.id}"
              val sourceName = File(dl.dirPath).name.takeIf { it.isNotBlank() }
              InboxItemCard(
                icon = Icons.RoundedFilled.Download,
                accent = cs.tertiary,
                title = dl.title.ifBlank { dl.fileName },
                subtitle = dl.status.lowercase().replaceFirstChar { it.uppercase() },
                progress = null,
                pinned = key in inboxState.pinnedKeys,
                onTogglePin = { persist(inboxState.togglePin(key)) },
                onMuteSource = sourceName?.let { src -> { muteFolder(src) } },
                actionLabel = "Options",
                onAction = { actionTarget = InboxItemTarget.Download(key, dl.id) },
              )
            }
          }
          }
        }

        if (recents.size >= recentsLimit || newItems.size >= recentsLimit) {
          item(key = "load_more") {
            OutlinedButton(
              onClick = { recentsLimit += 50 },
              shape = RoundedCornerShape(50),
              contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text("Load more items (showing up to $recentsLimit)", maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
          }
        }

        if (activeSnoozedCount > 0 || inboxState.mutedSources.isNotEmpty()) {
          item(key = "restore_footer") {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = OndaliraSurface.cardColor(),
            border = OndaliraSurface.cardBorder(),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (activeSnoozedCount > 0) {
                TextButton(onClick = {
                  val previous = inboxState
                  persist(inboxState.clearAllSnoozed())
                  lastUndo = "Restored $activeSnoozedCount snoozed" to WatchInboxUndo.Snapshot(previous)
                }) {
                  Icon(Icons.RoundedFilled.Refresh, null, Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Restore $activeSnoozedCount snoozed", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
              if (inboxState.mutedSources.isNotEmpty()) {
                TextButton(onClick = {
                  val previous = inboxState
                  persist(inboxState.clearAllMuted())
                  lastUndo = "Unmuted ${previous.mutedSources.size} sources" to WatchInboxUndo.Snapshot(previous)
                }) {
                  Icon(Icons.RoundedFilled.Visibility, null, Modifier.size(16.dp))
                  Spacer(Modifier.width(6.dp))
                  Text("Unmute ${inboxState.mutedSources.size}", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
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
      Surface(shape = CircleShape, color = OndaliraSurface.cardColor(elevated = true)) {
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
        color = OndaliraSurface.cardColor(),
        border = OndaliraSurface.cardBorder(),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Surface(shape = CircleShape, color = OndaliraSurface.cardColor(elevated = true), modifier = Modifier.size(36.dp)) {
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
  pinned: Boolean,
  onTogglePin: () -> Unit,
  onMuteSource: (() -> Unit)?,
  actionLabel: String,
  onAction: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = OndaliraSurface.cardColor(),
    border =
      BorderStroke(
        if (pinned) 1.dp else 0.85.dp,
        if (pinned) accent.copy(alpha = 0.5f) else cs.outlineVariant.copy(alpha = 0.24f),
      ),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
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
            if (pinned) "Pinned · $subtitle" else subtitle,
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = if (pinned) accent else cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        IconButton(onClick = onTogglePin, modifier = Modifier.size(32.dp)) {
          Icon(
            Icons.RoundedFilled.PushPin,
            contentDescription = if (pinned) "Unpin item" else "Pin item",
            modifier = Modifier.size(16.dp),
            tint = if (pinned) accent else cs.onSurfaceVariant.copy(alpha = 0.65f),
          )
        }
        if (onMuteSource != null) {
          IconButton(onClick = onMuteSource, modifier = Modifier.size(32.dp)) {
            Icon(
              Icons.RoundedFilled.VisibilityOff,
              contentDescription = "Mute folder source",
              modifier = Modifier.size(16.dp),
              tint = cs.onSurfaceVariant.copy(alpha = 0.65f),
            )
          }
        }
        Surface(
          shape = CircleShape,
          color = OndaliraSurface.cardColor(elevated = true),
          border = OndaliraSurface.cardBorder(),
          modifier = Modifier.clip(CircleShape).clickable(onClick = onAction),
        ) {
          Text(
            actionLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = cs.primary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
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

@Composable
private fun ClearOptionRow(
  checked: Boolean,
  label: String,
  onToggle: (Boolean) -> Unit,
) {
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .clickable { onToggle(!checked) }
        .padding(vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Checkbox(checked = checked, onCheckedChange = onToggle)
    Text(
      label,
      style = MaterialTheme.typography.bodySmall,
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f),
    )
  }
}
