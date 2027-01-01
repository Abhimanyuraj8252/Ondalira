// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import androidx.room.withTransaction
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.domain.playbackstate.repository.PlaybackStateRepository
import io.github.abhimanyuraj8252.ondalira.repository.WatchStatsRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class SnoozeDuration(val label: String, val durationMs: Long?) {
  ONE_HOUR("1 hour", 3_600_000L),
  ONE_DAY("24 hours", 86_400_000L),
  UNTIL_RESTORED("Until restored", null),
}

@Serializable
data class WatchInboxState(
  val pinnedKeys: Set<String> = emptySet(),
  /** Maps item key -> epochMillis when snooze expires (Long.MAX_VALUE means until restored). */
  val snoozedUntil: Map<String, Long> = emptyMap(),
  val mutedSources: Set<String> = emptySet(),
) {
  fun isSnoozed(key: String, nowMs: Long): Boolean {
    val expiry = snoozedUntil[key] ?: return false
    return expiry > nowMs
  }

  fun isSourceMuted(source: String?): Boolean {
    if (source.isNullOrBlank()) return false
    return source.trim().lowercase() in mutedSources
  }

  fun pruneExpired(nowMs: Long): WatchInboxState {
    val active = snoozedUntil.filterValues { it > nowMs }
    return if (active.size == snoozedUntil.size) this else copy(snoozedUntil = active)
  }

  fun togglePin(key: String): WatchInboxState =
    if (key in pinnedKeys) copy(pinnedKeys = pinnedKeys - key) else copy(pinnedKeys = pinnedKeys + key)

  fun snooze(key: String, duration: SnoozeDuration, nowMs: Long): WatchInboxState {
    val expiry = duration.durationMs?.let { nowMs + it } ?: Long.MAX_VALUE
    return pruneExpired(nowMs).copy(
      snoozedUntil = snoozedUntil.filterValues { it > nowMs } + (key to expiry),
      pinnedKeys = pinnedKeys - key,
    )
  }

  fun unsnooze(key: String): WatchInboxState = copy(snoozedUntil = snoozedUntil - key)

  fun muteSource(source: String): WatchInboxState {
    val normalized = source.trim().lowercase()
    if (normalized.isEmpty()) return this
    return copy(mutedSources = mutedSources + normalized)
  }

  fun unmuteSource(source: String): WatchInboxState {
    val normalized = source.trim().lowercase()
    return copy(mutedSources = mutedSources - normalized)
  }

  fun clearAllSnoozed(): WatchInboxState = copy(snoozedUntil = emptyMap())

  fun clearAllMuted(): WatchInboxState = copy(mutedSources = emptySet())

  fun removeKeys(keys: Collection<String>): WatchInboxState {
    if (keys.isEmpty()) return this
    val drop = keys.toSet()
    return copy(pinnedKeys = pinnedKeys - drop, snoozedUntil = snoozedUntil - drop)
  }

  fun activeSnoozedCount(nowMs: Long): Int = snoozedUntil.count { it.value > nowMs }
}

sealed class WatchInboxUndo {
  data class Snoozed(val key: String, val wasPinned: Boolean, val previousExpiry: Long?) : WatchInboxUndo()

  data class Muted(val source: String) : WatchInboxUndo()

  data class Snapshot(val previous: WatchInboxState) : WatchInboxUndo()
}

object WatchInboxStateCodec {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun encode(state: WatchInboxState): String = json.encodeToString(state)

  fun decode(raw: String?, legacySnoozed: Set<String> = emptySet()): WatchInboxState {
    val parsed =
      if (raw.isNullOrBlank()) {
        WatchInboxState()
      } else {
        runCatching { json.decodeFromString<WatchInboxState>(raw) }.getOrDefault(WatchInboxState())
      }
    if (legacySnoozed.isEmpty()) return parsed
    val merged = parsed.snoozedUntil.toMutableMap()
    for (k in legacySnoozed) merged.putIfAbsent(k, Long.MAX_VALUE)
    return parsed.copy(snoozedUntil = merged)
  }

  fun applyUndo(state: WatchInboxState, undo: WatchInboxUndo): WatchInboxState =
    when (undo) {
      is WatchInboxUndo.Snoozed -> {
        val nextSnoozed =
          if (undo.previousExpiry == null) {
            state.snoozedUntil - undo.key
          } else {
            state.snoozedUntil + (undo.key to undo.previousExpiry)
          }
        val nextPins = if (undo.wasPinned) state.pinnedKeys + undo.key else state.pinnedKeys
        state.copy(snoozedUntil = nextSnoozed, pinnedKeys = nextPins)
      }
      is WatchInboxUndo.Muted -> state.unmuteSource(undo.source)
      is WatchInboxUndo.Snapshot -> undo.previous
    }

  fun <T> sortPinnedFirst(items: List<T>, keyOf: (T) -> String, pinnedKeys: Set<String>): List<T> =
    items.sortedByDescending { keyOf(it) in pinnedKeys }

  /** Computes exact distinct pending item count across possibly overlapping Inbox groups (T-11). */
  fun distinctPendingCount(
    inProgressKeys: Collection<String>,
    recentKeys: Collection<String>,
    newItemKeys: Collection<String>,
    downloadKeys: Collection<String>,
  ): Int = (inProgressKeys + recentKeys + newItemKeys + downloadKeys).toSet().size
}

data class WatchInboxClearOptions(
  val clearHistory: Boolean = true,
  val clearInboxPrefs: Boolean = true,
  val clearUnfinishedDownloads: Boolean = false,
  val clearWatchStats: Boolean = false,
)

data class WatchInboxClearResult(
  val clearedHistory: Boolean = false,
  val clearedInboxPrefs: Boolean = false,
  val removedDownloads: Int = 0,
  val clearedStats: Boolean = false,
)

object WatchInboxStore {
  const val PREFS_NAME = "ondalira_watch_inbox"
  const val KEY_SNOOZED_LEGACY = "snoozed_keys"
  private const val KEY_INBOX_STATE_PREFIX = "inbox_state_v2"

  fun keyForProfile(profileId: String): String =
    if (profileId == UserProfileStore.DEFAULT_PROFILE_ID || profileId.isBlank()) {
      KEY_INBOX_STATE_PREFIX
    } else {
      "${KEY_INBOX_STATE_PREFIX}_$profileId"
    }

  fun load(context: Context, profileId: String, nowMs: Long = System.currentTimeMillis()): WatchInboxState {
    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    val legacy = if (profileId == UserProfileStore.DEFAULT_PROFILE_ID) {
      prefs.getStringSet(KEY_SNOOZED_LEGACY, emptySet()).orEmpty()
    } else {
      emptySet()
    }
    return WatchInboxStateCodec.decode(prefs.getString(keyForProfile(profileId), null), legacy).pruneExpired(nowMs)
  }

  fun save(context: Context, profileId: String, state: WatchInboxState, nowMs: Long = System.currentTimeMillis()): WatchInboxState {
    val pruned = state.pruneExpired(nowMs)
    val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(keyForProfile(profileId), WatchInboxStateCodec.encode(pruned))
    if (profileId == UserProfileStore.DEFAULT_PROFILE_ID) {
      editor.remove(KEY_SNOOZED_LEGACY)
    }
    editor.apply()
    return pruned
  }

  fun clearProfile(context: Context, profileId: String) {
    val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .remove(keyForProfile(profileId))
    if (profileId == UserProfileStore.DEFAULT_PROFILE_ID) {
      editor.remove(KEY_SNOOZED_LEGACY)
      // Also clear videolist WatchInbox snooze timestamps so no hidden snooze trace remains.
      context.getSharedPreferences("ondalira_inbox", Context.MODE_PRIVATE).edit().clear().commit()
    }
    editor.commit()
  }
}

object WatchInboxClearHelper {
  suspend fun clear(
    context: Context,
    db: OndaliraDatabase,
    playbackStateRepository: PlaybackStateRepository?,
    watchStatsRepository: WatchStatsRepository?,
    profileId: String,
    options: WatchInboxClearOptions,
    clearAllInboxPrefsOnHistoryClear: Boolean = true,
  ): WatchInboxClearResult {
    var removedDownloads = 0
    if (options.clearHistory || options.clearUnfinishedDownloads) {
      db.withTransaction {
        if (options.clearHistory) {
          db.recentlyPlayedDao().clearAll(profileId)
          db.videoDataDao().clearAllPlaybackStates(profileId)
        }
        if (options.clearUnfinishedDownloads) {
          removedDownloads = db.downloadItemDao().deleteUnfinishedForProfile(profileId)
        }
      }
    }
    if (options.clearHistory) {
      // Clear cached resume entries immediately so no stale data reappears on any screen.
      if (playbackStateRepository is io.github.abhimanyuraj8252.ondalira.database.repository.PlaybackStateRepositoryImpl) {
        playbackStateRepository.invalidateCache()
      } else {
        playbackStateRepository?.clearAllPlaybackStates()
      }
    }
    var clearedInboxPrefs = false
    if (options.clearInboxPrefs) {
      WatchInboxStore.clearProfile(context, profileId)
      clearedInboxPrefs = true
    } else if (options.clearHistory && clearAllInboxPrefsOnHistoryClear) {
      val current = WatchInboxStore.load(context, profileId)
      // Drop pins & snoozes so "Restore N snoozed" never reveals cleared history; keep muted folders.
      WatchInboxStore.save(context, profileId, current.copy(pinnedKeys = emptySet(), snoozedUntil = emptyMap()))
    }
    var clearedStats = false
    if (options.clearWatchStats && watchStatsRepository != null) {
      watchStatsRepository.clear()
      clearedStats = true
    }
    return WatchInboxClearResult(
      clearedHistory = options.clearHistory,
      clearedInboxPrefs = clearedInboxPrefs,
      removedDownloads = removedDownloads,
      clearedStats = clearedStats,
    )
  }

  suspend fun removeSingleHistoryItem(
    context: Context,
    db: OndaliraDatabase,
    playbackStateRepository: PlaybackStateRepository?,
    profileId: String,
    mediaKey: String?,
    filePath: String?,
  ) {
    val keysToDrop = linkedSetOf<String>()
    if (!mediaKey.isNullOrBlank()) keysToDrop += mediaKey
    if (!filePath.isNullOrBlank()) {
      keysToDrop += filePath
      keysToDrop += io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackIdentity.forLocalPath(filePath)
      keysToDrop += io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackIdentity.forUri(filePath)
    }
    db.withTransaction {
      if (!filePath.isNullOrBlank()) {
        db.recentlyPlayedDao().deleteByFilePath(filePath, profileId)
      }
      keysToDrop.forEach { key ->
        db.videoDataDao().deleteByTitle(key, profileId)
      }
    }
    if (playbackStateRepository is io.github.abhimanyuraj8252.ondalira.database.repository.PlaybackStateRepositoryImpl) {
      playbackStateRepository.invalidateCache()
    }
    val current = WatchInboxStore.load(context, profileId)
    WatchInboxStore.save(context, profileId, current.removeKeys(keysToDrop))
  }

  suspend fun removeSingleDownloadItem(
    context: Context,
    db: OndaliraDatabase,
    profileId: String,
    downloadId: Long,
  ) {
    db.downloadItemDao().delete(downloadId)
    val current = WatchInboxStore.load(context, profileId)
    WatchInboxStore.save(context, profileId, current.removeKeys(setOf("dl_$downloadId")))
  }
}
