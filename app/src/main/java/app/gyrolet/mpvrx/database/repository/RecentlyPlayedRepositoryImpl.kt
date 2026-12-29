/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.database.repository

import app.gyrolet.mpvrx.database.dao.RecentlyPlayedDao
import app.gyrolet.mpvrx.database.entities.RecentlyPlayedEntity
import app.gyrolet.mpvrx.domain.recentlyplayed.repository.RecentlyPlayedRepository
import app.gyrolet.mpvrx.utils.history.HiddenHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.combine
import app.gyrolet.mpvrx.ui.preferences.UserProfileStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class RecentlyPlayedRepositoryImpl(
  private val recentlyPlayedDao: RecentlyPlayedDao,
  private val guest: () -> Boolean = { false },
) : RecentlyPlayedRepository {
  // Serializes the check-then-insert below so concurrent calls for the same file (e.g. duplicate
  // file-loaded callbacks) can't both miss the existing row and insert two entries with the same
  // filePath/timestamp, which crashes the Recently Played LazyColumn (duplicate item key).
  private val addMutex = Mutex()

  private val cleanupMutex = Mutex()
  private var cleaned = false

  // Purge legacy entries before any history surface receives its first row. Resume points
  // live in PlaybackState, which must never be deleted by a visibility change.
  private suspend fun cleanLegacyHistory() = cleanupMutex.withLock {
    if (!cleaned) {
      withContext(Dispatchers.IO) {
        var after = Int.MIN_VALUE
        while (true) {
          val page = recentlyPlayedDao.historyIdentities(after)
          if (page.isEmpty()) break
          val markers = hashMapOf<String, Boolean>()
          val remove = page.filter { HiddenHistory.privateItem(it.filePath, it.fileName, markers) }
          if (remove.isNotEmpty()) addMutex.withLock {
            val current = recentlyPlayedDao.historyIdentities(after).toHashSet()
            val ids = remove.filter { it in current }.map { it.id }
            if (ids.isNotEmpty()) recentlyPlayedDao.removeHistoryIds(ids)
          }
          after = page.last().id
        }
      }
      cleaned = true
    }
  }

  private suspend fun isPrivate(path: String, name: String) =
    withContext(Dispatchers.IO) { HiddenHistory.privateItem(path, name) }

  override suspend fun addRecentlyPlayed(
    filePath: String,
    fileName: String,
    videoTitle: String?,
    duration: Long,
    fileSize: Long,
    width: Int,
    height: Int,
    launchSource: String?,
    playlistId: Int?,
    artworkUrl: String?,
  ) = addMutex.withLock {
    if (guest()) return@withLock
    if (isPrivate(filePath, fileName)) {
      recentlyPlayedDao.deleteByFilePath(filePath)
      return@withLock
    }
    // Check if there's an existing entry for this file
    val existingEntry = recentlyPlayedDao.getByFilePath(filePath)

    if (existingEntry != null) {
      // Update existing entry, but preserve the original launchSource
      val entity =
        RecentlyPlayedEntity(
          id = existingEntry.id,
          filePath = filePath,
          fileName = fileName,
          videoTitle = videoTitle ?: existingEntry.videoTitle,
          duration = if (duration > 0) duration else existingEntry.duration,
          fileSize = if (fileSize > 0) fileSize else existingEntry.fileSize,
          width = if (width > 0) width else existingEntry.width,
          height = if (height > 0) height else existingEntry.height,
          timestamp = System.currentTimeMillis(),
          // Preserve the original launch source when reopening the same file
          launchSource = existingEntry.launchSource,
          playlistId = playlistId ?: existingEntry.playlistId,
          artworkUrl = artworkUrl ?: existingEntry.artworkUrl,
        )
      recentlyPlayedDao.insert(entity)
    } else {
      // Create a new entry
      val entity =
        RecentlyPlayedEntity(
          filePath = filePath,
          fileName = fileName,
          videoTitle = videoTitle,
          duration = duration,
          fileSize = fileSize,
          width = width,
          height = height,
          timestamp = System.currentTimeMillis(),
          launchSource = launchSource,
          playlistId = playlistId,
          artworkUrl = artworkUrl,
        )
      recentlyPlayedDao.insert(entity)
    }
  }

  // A folder may become private while the process remains alive. Revalidate emitted rows,
  // then delete only matching identities to avoid racing a rename or an ID reuse.
  private suspend fun visible(rows: List<RecentlyPlayedEntity>): List<RecentlyPlayedEntity> =
    withContext(Dispatchers.IO) {
      if (guest()) return@withContext emptyList()
      val markers = hashMapOf<String, Boolean>()
      val hidden = rows.filter { HiddenHistory.privateItem(it.filePath, it.fileName, markers) }
      if (hidden.isEmpty()) return@withContext rows
      addMutex.withLock {
        hidden.forEach { row ->
          val current = recentlyPlayedDao.getByFilePath(row.filePath)
          if (current?.id == row.id && current.fileName == row.fileName) recentlyPlayedDao.deleteByFilePath(row.filePath)
        }
      }
      val ids = hidden.mapTo(hashSetOf()) { it.id }
      rows.filterNot { it.id in ids }
    }

  private suspend fun latest(query: suspend () -> RecentlyPlayedEntity?): RecentlyPlayedEntity? {
    if (guest()) return null
    cleanLegacyHistory()
    var previous: Int? = null
    while (true) {
      val row = query() ?: return null
      if (previous == row.id) return null
      previous = row.id
      if (visible(listOf(row)).isNotEmpty()) return row
    }
  }

  override suspend fun getLastPlayed(): RecentlyPlayedEntity? = latest { recentlyPlayedDao.getLastPlayed() }

  override suspend fun markLastPlayed(
    filePath: String,
    timestamp: Long,
  ) = addMutex.withLock {
    if (guest()) return@withLock
    if (isPrivate(filePath, "")) {
      recentlyPlayedDao.deleteByFilePath(filePath)
      return@withLock
    }
    val previousTimestamp = recentlyPlayedDao.getLastPlayed()?.timestamp ?: 0L
    recentlyPlayedDao.markLastPlayed(filePath, maxOf(timestamp, previousTimestamp + 1L))
  }

  override fun observeLastPlayed(): Flow<RecentlyPlayedEntity?> = recentlyPlayedDao.observeLastPlayed().onStart { cleanLegacyHistory() }.combine(UserProfileStore.changes) { it, _ -> visible(listOfNotNull(it)).firstOrNull() }

  override suspend fun getLastPlayedForHighlight(): RecentlyPlayedEntity? =
    latest { recentlyPlayedDao.getLastPlayedForHighlight() }

  override fun observeLastPlayedForHighlight(): Flow<RecentlyPlayedEntity?> =
    recentlyPlayedDao.observeLastPlayedForHighlight().onStart { cleanLegacyHistory() }.combine(UserProfileStore.changes) { it, _ -> visible(listOfNotNull(it)).firstOrNull() }

  override suspend fun getRecentlyPlayed(limit: Int): List<RecentlyPlayedEntity> =
    run { cleanLegacyHistory(); visible(recentlyPlayedDao.getRecentlyPlayed(limit)) }

  override suspend fun getRecentlyPlayedCount(): Int = if (guest()) 0 else run { cleanLegacyHistory(); recentlyPlayedDao.getRecentlyPlayedCount() }

  override fun observeRecentlyPlayed(limit: Int): Flow<List<RecentlyPlayedEntity>> =
    recentlyPlayedDao.observeRecentlyPlayed(limit).onStart { cleanLegacyHistory() }.combine(UserProfileStore.changes) { it, _ -> visible(it) }

  override suspend fun getRecentlyPlayedBySource(
    launchSource: String,
    limit: Int,
  ): List<RecentlyPlayedEntity> = run { cleanLegacyHistory(); visible(recentlyPlayedDao.getRecentlyPlayedBySource(launchSource, limit)) }

  override suspend fun clearAll() {
    if (guest()) return
    recentlyPlayedDao.clearAll()
  }

  override suspend fun deleteByFilePath(filePath: String) {
    if (guest()) return
    recentlyPlayedDao.deleteByFilePath(filePath)
  }

  override suspend fun deleteByPlaylistId(playlistId: Int) {
    if (guest()) return
    recentlyPlayedDao.deleteByPlaylistId(playlistId)
  }

  override suspend fun updateFilePath(
    oldPath: String,
    newPath: String,
    newFileName: String,
  ) {
    addMutex.withLock {
      if (isPrivate(newPath, newFileName)) recentlyPlayedDao.deleteByFilePath(oldPath)
      else recentlyPlayedDao.updateFilePath(oldPath, newPath, newFileName)
    }
  }

  override suspend fun updateVideoTitle(
    filePath: String,
    videoTitle: String,
  ) {
    recentlyPlayedDao.updateVideoTitle(filePath, videoTitle)
  }

  override suspend fun updateVideoMetadata(
    filePath: String,
    videoTitle: String?,
    duration: Long,
    fileSize: Long,
    width: Int,
    height: Int,
  ) {
    recentlyPlayedDao.updateVideoMetadata(filePath, videoTitle, duration, fileSize, width, height)
  }
}
