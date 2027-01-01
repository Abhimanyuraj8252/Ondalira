/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database.repository

import io.github.abhimanyuraj8252.ondalira.database.dao.RecentlyPlayedDao
import io.github.abhimanyuraj8252.ondalira.database.entities.RecentlyPlayedEntity
import io.github.abhimanyuraj8252.ondalira.domain.recentlyplayed.repository.RecentlyPlayedRepository
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

@OptIn(ExperimentalCoroutinesApi::class)
class RecentlyPlayedRepositoryImpl(
  private val recentlyPlayedDao: RecentlyPlayedDao,
  private val guest: () -> Boolean = { false },
  private val activeProfileId: () -> String = { UserProfileStore.currentProfileId },
) : RecentlyPlayedRepository {
  // Serializes the check-then-insert below so concurrent calls for the same file (e.g. duplicate
  // file-loaded callbacks) can't both miss the existing row and insert two entries with the same
  // filePath/timestamp, which crashes the Recently Played LazyColumn (duplicate item key).
  private val addMutex = Mutex()

  private val cleanupMutex = Mutex()
  private val cleanedProfiles = mutableSetOf<String>()

  init {
    UserProfileStore.registerSwitchListener { _, _ ->
      cleanedProfiles.clear()
    }
  }

  // Purge legacy entries before any history surface receives its first row. Resume points
  // live in PlaybackState, which must never be deleted by a visibility change.
  private suspend fun cleanLegacyHistory(profileId: String = activeProfileId()) = cleanupMutex.withLock {
    if (profileId !in cleanedProfiles) {
      withContext(Dispatchers.IO) {
        var after = Int.MIN_VALUE
        while (true) {
          val page = recentlyPlayedDao.historyIdentities(after, profileId)
          if (page.isEmpty()) break
          val markers = hashMapOf<String, Boolean>()
          val remove = page.filter { HiddenHistory.privateItem(it.filePath, it.fileName, markers) }
          if (remove.isNotEmpty()) addMutex.withLock {
            val current = recentlyPlayedDao.historyIdentities(after, profileId).toHashSet()
            val ids = remove.filter { it in current }.map { it.id }
            if (ids.isNotEmpty()) recentlyPlayedDao.removeHistoryIds(ids)
          }
          after = page.last().id
        }
      }
      cleanedProfiles.add(profileId)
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
    val pid = activeProfileId()
    if (isPrivate(filePath, fileName)) {
      recentlyPlayedDao.deleteByFilePath(filePath, pid)
      return@withLock
    }
    // Check if there's an existing entry for this file in the active profile
    val existingEntry = recentlyPlayedDao.getByFilePath(filePath, pid)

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
          profileId = pid,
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
          profileId = pid,
        )
      recentlyPlayedDao.insert(entity)
    }
  }

  // A folder may become private while the process remains alive. Revalidate emitted rows,
  // then delete only matching identities to avoid racing a rename or an ID reuse.
  private suspend fun visible(
    rows: List<RecentlyPlayedEntity>,
    profileId: String = activeProfileId(),
  ): List<RecentlyPlayedEntity> =
    withContext(Dispatchers.IO) {
      if (guest()) return@withContext emptyList()
      val markers = hashMapOf<String, Boolean>()
      val hidden = rows.filter { HiddenHistory.privateItem(it.filePath, it.fileName, markers) }
      if (hidden.isEmpty()) return@withContext rows
      addMutex.withLock {
        hidden.forEach { row ->
          val current = recentlyPlayedDao.getByFilePath(row.filePath, profileId)
          if (current?.id == row.id && current.fileName == row.fileName) {
            recentlyPlayedDao.deleteByFilePath(row.filePath, profileId)
          }
        }
      }
      val ids = hidden.mapTo(hashSetOf()) { it.id }
      rows.filterNot { it.id in ids }
    }

  private suspend fun latest(query: suspend (String) -> RecentlyPlayedEntity?): RecentlyPlayedEntity? {
    if (guest()) return null
    val pid = activeProfileId()
    cleanLegacyHistory(pid)
    var previous: Int? = null
    while (true) {
      val row = query(pid) ?: return null
      if (previous == row.id) return null
      previous = row.id
      if (visible(listOf(row), pid).isNotEmpty()) return row
    }
  }

  override suspend fun getLastPlayed(): RecentlyPlayedEntity? = latest { pid -> recentlyPlayedDao.getLastPlayed(pid) }

  override suspend fun markLastPlayed(
    filePath: String,
    timestamp: Long,
  ) = addMutex.withLock {
    if (guest()) return@withLock
    val pid = activeProfileId()
    if (isPrivate(filePath, "")) {
      recentlyPlayedDao.deleteByFilePath(filePath, pid)
      return@withLock
    }
    val previousTimestamp = recentlyPlayedDao.getLastPlayed(pid)?.timestamp ?: 0L
    recentlyPlayedDao.markLastPlayed(filePath, maxOf(timestamp, previousTimestamp + 1L), pid)
  }

  override fun observeLastPlayed(): Flow<RecentlyPlayedEntity?> =
    UserProfileStore.activeProfileFlow.flatMapLatest { profile ->
      val pid = profile.id
      recentlyPlayedDao.observeLastPlayed(pid)
        .onStart { cleanLegacyHistory(pid) }
        .combine(UserProfileStore.changes) { it, _ -> visible(listOfNotNull(it), pid).firstOrNull() }
    }

  override suspend fun getLastPlayedForHighlight(): RecentlyPlayedEntity? =
    latest { pid -> recentlyPlayedDao.getLastPlayedForHighlight(pid) }

  override fun observeLastPlayedForHighlight(): Flow<RecentlyPlayedEntity?> =
    UserProfileStore.activeProfileFlow.flatMapLatest { profile ->
      val pid = profile.id
      recentlyPlayedDao.observeLastPlayedForHighlight(pid)
        .onStart { cleanLegacyHistory(pid) }
        .combine(UserProfileStore.changes) { it, _ -> visible(listOfNotNull(it), pid).firstOrNull() }
    }

  override suspend fun getRecentlyPlayed(limit: Int): List<RecentlyPlayedEntity> =
    run {
      val pid = activeProfileId()
      cleanLegacyHistory(pid)
      visible(recentlyPlayedDao.getRecentlyPlayed(limit, pid), pid)
    }

  override suspend fun getRecentlyPlayedCount(): Int =
    if (guest()) 0 else run {
      val pid = activeProfileId()
      cleanLegacyHistory(pid)
      recentlyPlayedDao.getRecentlyPlayedCount(pid)
    }

  override fun observeRecentlyPlayed(limit: Int): Flow<List<RecentlyPlayedEntity>> =
    UserProfileStore.activeProfileFlow.flatMapLatest { profile ->
      val pid = profile.id
      recentlyPlayedDao.observeRecentlyPlayed(limit, pid)
        .onStart { cleanLegacyHistory(pid) }
        .combine(UserProfileStore.changes) { it, _ -> visible(it, pid) }
    }

  override suspend fun getRecentlyPlayedBySource(
    launchSource: String,
    limit: Int,
  ): List<RecentlyPlayedEntity> =
    run {
      val pid = activeProfileId()
      cleanLegacyHistory(pid)
      visible(recentlyPlayedDao.getRecentlyPlayedBySource(launchSource, limit, pid), pid)
    }

  override suspend fun clearAll() {
    if (guest()) return
    recentlyPlayedDao.clearAll(activeProfileId())
  }

  override suspend fun deleteByFilePath(filePath: String) {
    if (guest()) return
    recentlyPlayedDao.deleteByFilePath(filePath, activeProfileId())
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
      if (isPrivate(newPath, newFileName)) recentlyPlayedDao.deleteByFilePath(oldPath, activeProfileId())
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
