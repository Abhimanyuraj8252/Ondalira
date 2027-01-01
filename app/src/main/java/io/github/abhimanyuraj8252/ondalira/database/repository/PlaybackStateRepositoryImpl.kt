/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database.repository

import androidx.room.withTransaction
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.domain.playbackstate.repository.PlaybackStateRepository
import io.github.abhimanyuraj8252.ondalira.ui.preferences.UserProfileStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class PlaybackStateRepositoryImpl(
  private val database: OndaliraDatabase,
  private val guest: () -> Boolean = { false },
  private val activeProfileId: () -> String = { UserProfileStore.currentProfileId },
) : PlaybackStateRepository {
  // Library screens can ask for the complete playback-state set several times while navigating or
  // refreshing. Keep one process-local snapshot per active profile and invalidate immediately on
  // profile switch so stale state from profile A is never visible in profile B.
  private val stateCache = ConcurrentHashMap<String, PlaybackStateEntity>()
  private val allStatesLoaded = AtomicBoolean(false)
  private val cacheMutex = Mutex()
  @Volatile
  private var cachedProfileId: String = activeProfileId()

  init {
    UserProfileStore.registerSwitchListener { _, _ ->
      invalidateCache()
    }
  }

  fun invalidateCache() {
    stateCache.clear()
    allStatesLoaded.set(false)
    cachedProfileId = activeProfileId()
  }

  private fun ensureProfileCache(): String {
    val pid = activeProfileId()
    if (cachedProfileId != pid) {
      stateCache.clear()
      allStatesLoaded.set(false)
      cachedProfileId = pid
    }
    return pid
  }

  override suspend fun editBatch(
    keys: Set<String>,
    transform: (String, PlaybackStateEntity?) -> PlaybackStateEntity?,
  ) {
    if (guest()) return
    cacheMutex.withLock {
      val pid = ensureProfileCache()
      val dao = database.videoDataDao()
      val changes = database.withTransaction {
        val result = keys.associateWith { key -> transform(key, dao.getVideoDataByTitle(key, pid)) }
        result.forEach { (key, value) ->
          require(value == null || value.mediaTitle == key)
          if (value == null) dao.deleteByTitle(key, pid)
        }
        dao.upsertAll(result.values.filterNotNull().map { it.copy(profileId = pid) })
        result.mapValues { (_, v) -> v?.copy(profileId = pid) }
      }
      changes.forEach { (key, value) ->
        if (value == null) stateCache.remove(key) else stateCache[key] = value
      }
    }
  }

  override suspend fun upsert(playbackState: PlaybackStateEntity) {
    // A library refresh must not refill the cache with a pre-EOF row after this write.
    if (guest()) return
    cacheMutex.withLock {
      val pid = ensureProfileCache()
      val scoped = playbackState.copy(profileId = pid)
      database.videoDataDao().upsert(scoped)
      stateCache[scoped.mediaTitle] = scoped
    }
  }

  override suspend fun getVideoDataByTitle(mediaTitle: String): PlaybackStateEntity? {
    if (guest()) return null
    val currentPid = activeProfileId()
    if (cachedProfileId == currentPid) {
      stateCache[mediaTitle]?.let { return it }
    }
    return cacheMutex.withLock {
      val pid = ensureProfileCache()
      stateCache[mediaTitle]?.let { return@withLock it }
      // Once the full table is cached a miss is authoritative. Recheck under the lock
      // because a concurrent initial library refresh may just have populated this key.
      if (allStatesLoaded.get()) return@withLock null
      database.videoDataDao().getVideoDataByTitle(mediaTitle, pid)?.also { state ->
        stateCache[state.mediaTitle] = state
      }
    }
  }

  override suspend fun getAllPlaybackStates(): List<PlaybackStateEntity> {
    if (guest()) return emptyList()
    val currentPid = activeProfileId()
    if (cachedProfileId == currentPid && allStatesLoaded.get()) return stateCache.values.toList()

    return cacheMutex.withLock {
      val pid = ensureProfileCache()
      if (!allStatesLoaded.get()) {
        val loaded = database.videoDataDao().getAllPlaybackStates(pid)
        stateCache.clear()
        loaded.forEach { state -> stateCache[state.mediaTitle] = state }
        allStatesLoaded.set(true)
      }
      stateCache.values.toList()
    }
  }

  override suspend fun clearAllPlaybackStates() {
    if (guest()) return
    cacheMutex.withLock {
      val pid = ensureProfileCache()
      database.videoDataDao().clearAllPlaybackStates(pid)
      stateCache.clear()
      allStatesLoaded.set(true)
    }
  }

  override suspend fun deleteByTitle(mediaTitle: String) {
    if (guest()) return
    cacheMutex.withLock {
      val pid = ensureProfileCache()
      database.videoDataDao().deleteByTitle(mediaTitle, pid)
      stateCache.remove(mediaTitle)
    }
  }

  override suspend fun updateMediaTitle(
    oldTitle: String,
    newTitle: String,
  ) {
    if (guest()) return
    cacheMutex.withLock {
      val pid = ensureProfileCache()
      database.videoDataDao().updateMediaTitle(oldTitle, newTitle, pid)
      stateCache.remove(oldTitle)?.let { state ->
        stateCache[newTitle] = state.copy(mediaTitle = newTitle, profileId = pid)
      }
    }
  }
}
