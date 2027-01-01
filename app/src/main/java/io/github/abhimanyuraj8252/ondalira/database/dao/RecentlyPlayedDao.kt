/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import io.github.abhimanyuraj8252.ondalira.database.entities.RecentlyPlayedEntity
import kotlinx.coroutines.flow.Flow

data class HistoryIdentity(val id: Int, val filePath: String, val fileName: String)

@Dao
interface RecentlyPlayedDao {
  @Query("SELECT id, filePath, fileName FROM RecentlyPlayedEntity WHERE id > :after AND profileId = :profileId ORDER BY id LIMIT 200")
  suspend fun historyIdentities(after: Int, profileId: String = "default"): List<HistoryIdentity>

  @Query("DELETE FROM RecentlyPlayedEntity WHERE id IN (:ids)")
  suspend fun removeHistoryIds(ids: List<Int>)


  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(recentlyPlayed: RecentlyPlayedEntity)

  @Query("SELECT * FROM RecentlyPlayedEntity WHERE filePath = :filePath AND profileId = :profileId LIMIT 1")
  suspend fun getByFilePath(filePath: String, profileId: String = "default"): RecentlyPlayedEntity?

  @Query("UPDATE RecentlyPlayedEntity SET timestamp = :timestamp, launchSource = 'normal' WHERE filePath = :filePath AND profileId = :profileId")
  suspend fun markLastPlayed(
    filePath: String,
    timestamp: Long,
    profileId: String = "default",
  )

  @Query("SELECT * FROM RecentlyPlayedEntity WHERE profileId = :profileId ORDER BY timestamp DESC, id DESC LIMIT 1")
  suspend fun getLastPlayed(profileId: String = "default"): RecentlyPlayedEntity?

  @Query("SELECT * FROM RecentlyPlayedEntity WHERE profileId = :profileId ORDER BY timestamp DESC, id DESC LIMIT 1")
  fun observeLastPlayed(profileId: String = "default"): Flow<RecentlyPlayedEntity?>

  @Query(
    """
    SELECT * FROM RecentlyPlayedEntity
    WHERE profileId = :profileId
    AND (launchSource IS NULL OR launchSource = '' OR launchSource = 'normal' OR launchSource = 'playlist' OR launchSource = 'video_list')
    AND (NOT (filePath LIKE '%.m3u%' OR filePath LIKE '%.m3u8%'))
    ORDER BY timestamp DESC, id DESC
    LIMIT 1
  """,
  )
  suspend fun getLastPlayedForHighlight(profileId: String = "default"): RecentlyPlayedEntity?

  @Query(
    """
    SELECT * FROM RecentlyPlayedEntity
    WHERE profileId = :profileId
    AND (launchSource IS NULL OR launchSource = '' OR launchSource = 'normal' OR launchSource = 'playlist' OR launchSource = 'video_list')
    AND (NOT (filePath LIKE '%.m3u%' OR filePath LIKE '%.m3u8%'))
    ORDER BY timestamp DESC, id DESC
    LIMIT 1
  """,
  )
  fun observeLastPlayedForHighlight(profileId: String = "default"): Flow<RecentlyPlayedEntity?>

  @Query(
    """
    SELECT * FROM RecentlyPlayedEntity
    WHERE profileId = :profileId
    AND (NOT (filePath LIKE '%.m3u%' OR filePath LIKE '%.m3u8%'))
    ORDER BY timestamp DESC, id DESC
    LIMIT :limit
  """,
  )
  suspend fun getRecentlyPlayed(limit: Int = 10, profileId: String = "default"): List<RecentlyPlayedEntity>

  @Query(
    """
    SELECT * FROM RecentlyPlayedEntity
    WHERE profileId = :profileId
    AND (NOT (filePath LIKE '%.m3u%' OR filePath LIKE '%.m3u8%'))
    ORDER BY timestamp DESC, id DESC
    LIMIT :limit
  """,
  )
  fun observeRecentlyPlayed(limit: Int = 50, profileId: String = "default"): Flow<List<RecentlyPlayedEntity>>

  @Query(
    """
    SELECT * FROM RecentlyPlayedEntity
    WHERE profileId = :profileId
    AND launchSource = :launchSource
    AND (NOT (filePath LIKE '%.m3u%' OR filePath LIKE '%.m3u8%'))
    ORDER BY timestamp DESC, id DESC
    LIMIT :limit
  """,
  )
  suspend fun getRecentlyPlayedBySource(
    launchSource: String,
    limit: Int = 10,
    profileId: String = "default",
  ): List<RecentlyPlayedEntity>

  @Query("DELETE FROM RecentlyPlayedEntity WHERE profileId = :profileId")
  suspend fun clearAll(profileId: String = "default")

  @Query("DELETE FROM RecentlyPlayedEntity WHERE filePath = :filePath AND profileId = :profileId")
  suspend fun deleteByFilePath(filePath: String, profileId: String = "default")

  @Query("DELETE FROM RecentlyPlayedEntity WHERE playlistId = :playlistId")
  suspend fun deleteByPlaylistId(playlistId: Int)

  @Query("UPDATE RecentlyPlayedEntity SET filePath = :newPath, fileName = :newFileName WHERE filePath = :oldPath")
  suspend fun updateFilePath(
    oldPath: String,
    newPath: String,
    newFileName: String,
  )

  @Query("UPDATE RecentlyPlayedEntity SET videoTitle = :videoTitle WHERE filePath = :filePath")
  suspend fun updateVideoTitle(
    filePath: String,
    videoTitle: String,
  )

  @Query(
    "UPDATE RecentlyPlayedEntity SET videoTitle = :videoTitle, duration = :duration, fileSize = :fileSize, width = :width, height = :height WHERE filePath = :filePath",
  )
  suspend fun updateVideoMetadata(
    filePath: String,
    videoTitle: String?,
    duration: Long,
    fileSize: Long,
    width: Int,
    height: Int,
  )

  @Query("SELECT COUNT(*) FROM RecentlyPlayedEntity WHERE profileId = :profileId")
  suspend fun getRecentlyPlayedCount(profileId: String = "default"): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertAll(items: List<RecentlyPlayedEntity>)

  /** Newest-first history rows for device sync, capped so a huge history cannot flood the link. */
  @Query("SELECT * FROM RecentlyPlayedEntity WHERE profileId = :profileId ORDER BY timestamp DESC, id DESC LIMIT :limit")
  suspend fun getForSync(limit: Int, profileId: String = "default"): List<RecentlyPlayedEntity>

  @Query("SELECT * FROM RecentlyPlayedEntity WHERE fileName = :fileName AND profileId = :profileId ORDER BY timestamp DESC, id DESC LIMIT 1")
  suspend fun getNewestByFileName(fileName: String, profileId: String = "default"): RecentlyPlayedEntity?
}
