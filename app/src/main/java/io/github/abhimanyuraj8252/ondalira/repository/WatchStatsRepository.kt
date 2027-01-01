/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.repository

import android.content.Context
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenPath
import android.util.AtomicFile
import io.github.abhimanyuraj8252.ondalira.ui.player.DeclaredPlaybackMediaKind
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackItem
import io.github.abhimanyuraj8252.ondalira.ui.player.declaredMediaKind
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.time.Instant
import java.time.ZoneId

@Serializable
data class WatchStatsSnapshot(
  val totalSeconds: Long = 0,
  val audioSeconds: Long = 0,
  val videoSeconds: Long = 0,
  val sessions: Long = 0,
  val days: Map<String, Long> = emptyMap(),
  val media: Map<String, WatchMediaStats> = emptyMap(),
)

@Serializable
data class WatchMediaStats(
  val title: String,
  val artworkUri: String? = null,
  /** Original playable identity used to regenerate local/video thumbnails. */
  val sourceUri: String? = null,
  val seconds: Long = 0,
  val sessions: Long = 0,
  val isAudio: Boolean = false,
  val lastWatchedAt: Long = 0,
  // Per-item buckets allow a later .nomedia change to remove only this item's time.
  val days: Map<String, Long> = emptyMap(),
)

class WatchStatsRepository(
  context: Context,
) {
  private val guest = { io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore.getActive(context).historyFree }
  private val secureMediaRoot = File(context.filesDir, "secure_media").absolutePath.replace('\\', '/').trimEnd('/') + "/"
  private val file = AtomicFile(File(context.filesDir, "watch_stats.json"))
  private val json = Json { ignoreUnknownKeys = true }
  private val mutex = Mutex()
  private val _resetVersion = MutableStateFlow(0L)
  val resetVersion = _resetVersion.asStateFlow()
  private val _revision = MutableStateFlow(0L)
  val revision = _revision.asStateFlow()

  // Only this repository writes the file, so the decoded copy stays current. Playback records every
  // 15 s; re-reading and decoding the whole file each time was steady garbage during playback.
  private var cached: WatchStatsSnapshot? = null

  suspend fun recordSession(item: PlaybackItem) =
    update(item) { current ->
      val key = item.stableId.ifBlank { item.originalUri }
      val existing = current.media[key]
      current.copy(
        sessions = current.sessions + 1,
        media =
          current.media + (
            key to
              existingStats(item, existing).copy(
                sessions = (existing?.sessions ?: 0) + 1,
                lastWatchedAt = System.currentTimeMillis(),
              )
          ),
      )
    }

  suspend fun recordPlayback(
    item: PlaybackItem,
    seconds: Long,
  ) {
    if (seconds <= 0) return
    update(item) { current ->
      val isAudio = item.declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO
      val key = item.stableId.ifBlank { item.originalUri }
      val existing = current.media[key]
      val day =
        Instant
          .now()
          .atZone(ZoneId.systemDefault())
          .toLocalDate()
          .toString()
      current.copy(
        totalSeconds = current.totalSeconds + seconds,
        audioSeconds = current.audioSeconds + seconds.takeIf { isAudio }.orZero(),
        videoSeconds = current.videoSeconds + seconds.takeUnless { isAudio }.orZero(),
        days = (current.days + (day to ((current.days[day] ?: 0) + seconds))).trimDays(),
        media =
          (
            current.media + (
              key to
                existingStats(item, existing).copy(
                  seconds = (existing?.seconds ?: 0) + seconds,
                  days = (existing?.days.orEmpty() + (day to ((existing?.days?.get(day) ?: 0L) + seconds))).trimDays(),
                  lastWatchedAt = System.currentTimeMillis(),
                )
            )
          ).trimMedia(),
      )
    }
  }

  // Recheck on every chart read: an ancestor may have acquired a marker since playback.
  suspend fun snapshot(): WatchStatsSnapshot = mutex.withLock {
    if (guest()) return@withLock WatchStatsSnapshot()
    withContext(Dispatchers.IO) { sanitized(cached ?: read()).also { cached = it } }
  }

  private fun isPrivateSource(
    path: String,
    title: String,
    markers: MutableMap<String, Boolean>,
  ): Boolean {
    if (path.isBlank()) return false
    if (HiddenPath.isSecureVaultPath(path)) return true
    val local = if (path.startsWith("file:", true)) HiddenPath.fileUriToPath(path) else path
    if (local.replace('\\', '/').startsWith(secureMediaRoot, ignoreCase = true)) return true
    return HiddenHistory.privateItem(path, title, markers)
  }

  private fun sanitized(current: WatchStatsSnapshot): WatchStatsSnapshot {
    val markers = hashMapOf<String, Boolean>()
    val privateKeys = current.media.filter { (key, row) ->
      val source = row.sourceUri?.takeIf { it.isNotBlank() } ?: key
      isPrivateSource(source, row.title, markers) ||
        (key != source && isPrivateSource(key, "", markers))
    }.keys
    if (privateKeys.isEmpty()) return current
    return current.withoutMedia(privateKeys).also { persist(it) }
  }

  suspend fun clear() =
    mutex.withLock {
      if (guest()) return@withLock
      withContext(Dispatchers.IO) { file.delete() }
      cached = WatchStatsSnapshot()
      _resetVersion.value++
      _revision.value++
    }

  private suspend fun update(item: PlaybackItem, transform: (WatchStatsSnapshot) -> WatchStatsSnapshot) =
    mutex.withLock {
      if (guest()) return@withLock
      withContext(Dispatchers.IO) {
        val current = readCached()
        val key = item.stableId.ifBlank { item.originalUri }
        val markers = hashMapOf<String, Boolean>()
        if (isPrivateSource(item.originalUri, item.title.orEmpty(), markers) ||
          (item.playableUri != item.originalUri && isPrivateSource(item.playableUri, "", markers)) ||
          isPrivateSource(key, "", markers) ||
          item.networkSource?.let { isPrivateSource(it.relativePath, "", markers) } == true
        ) {
          if (key in current.media) persist(current.withoutMedia(setOf(key)))
          return@withContext
        }
        persist(transform(current))
      }
    }

  private fun persist(updated: WatchStatsSnapshot) {
    cached = updated
    _revision.value++
    val output = try { file.startWrite() } catch (error: java.io.IOException) {
      Log.e(TAG, "Unable to open watch statistics", error)
      return
    }
    try {
      output.write(json.encodeToString(updated).toByteArray(Charsets.UTF_8))
      file.finishWrite(output)
    } catch (error: Exception) {
      file.failWrite(output)
      if (error is CancellationException) throw error
      Log.e(TAG, "Unable to save watch statistics", error)
    }
  }

  private fun readCached(): WatchStatsSnapshot = cached ?: sanitized(read()).also { cached = it }

  private fun read(): WatchStatsSnapshot =
    if (!file.baseFile.exists() && !File("${file.baseFile.path}.bak").exists()) {
      WatchStatsSnapshot()
    } else {
      runCatching {
        file.openRead().bufferedReader().use { json.decodeFromString<WatchStatsSnapshot>(it.readText()) }
      }.onFailure { error -> Log.e(TAG, "Unable to read watch statistics", error) }
        .getOrDefault(WatchStatsSnapshot())
    }

  private fun existingStats(
    item: PlaybackItem,
    existing: WatchMediaStats?,
  ): WatchMediaStats =
    WatchMediaStats(
      title = item.title?.takeIf(String::isNotBlank) ?: existing?.title ?: item.originalUri.substringAfterLast('/'),
      artworkUri = item.artworkUri ?: existing?.artworkUri,
      sourceUri = item.originalUri.takeIf(String::isNotBlank) ?: existing?.sourceUri,
      seconds = existing?.seconds ?: 0,
      sessions = existing?.sessions ?: 0,
      isAudio = item.declaredMediaKind() == DeclaredPlaybackMediaKind.AUDIO,
      lastWatchedAt = existing?.lastWatchedAt ?: 0,
      days = existing?.days.orEmpty(),
    )

  private fun Long?.orZero(): Long = this ?: 0

  private fun Map<String, Long>.trimDays(): Map<String, Long> =
    entries
      .sortedByDescending {
        it.key
      }.take(90)
      .associate { it.toPair() }

  private fun Map<String, WatchMediaStats>.trimMedia(): Map<String, WatchMediaStats> =
    entries.sortedByDescending { it.value.lastWatchedAt }.take(250).associate { it.toPair() }

  private companion object {
    const val TAG = "WatchStatsRepository"
  }
}


// Legacy daily totals were anonymous. Never guess a date or charge a different file for it.
internal fun WatchStatsSnapshot.withoutMedia(keys: Set<String>): WatchStatsSnapshot {
  val removed = keys.mapNotNull(media::get)
  val remaining = (totalSeconds - removed.sumOf { it.seconds }).coerceAtLeast(0L)
  val activity = days.toMutableMap()
  for (row in removed) for ((day, seconds) in row.days) {
    val left = (activity[day] ?: continue) - seconds
    if (left > 0) activity[day] = left else activity.remove(day)
  }
  return copy(
    totalSeconds = remaining,
    audioSeconds = (audioSeconds - removed.filter { it.isAudio }.sumOf { it.seconds }).coerceAtLeast(0L),
    videoSeconds = (videoSeconds - removed.filterNot { it.isAudio }.sumOf { it.seconds }).coerceAtLeast(0L),
    sessions = (sessions - removed.sumOf { it.sessions }).coerceAtLeast(0L),
    days = if (remaining == 0L) emptyMap() else activity,
    media = media - keys,
  )
}
