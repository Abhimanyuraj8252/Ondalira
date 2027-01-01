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
import androidx.room.Update
import io.github.abhimanyuraj8252.ondalira.database.entities.DownloadItemEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DownloadItemDao {
  @Query("SELECT * FROM download_items WHERE profileId = :profileId ORDER BY timeQueued DESC")
  fun observeAll(profileId: String = "default"): Flow<List<DownloadItemEntity>>

  @Query("SELECT * FROM download_items WHERE profileId = :profileId")
  suspend fun getAll(profileId: String = "default"): List<DownloadItemEntity>

  @Query("DELETE FROM download_items WHERE profileId = :profileId")
  suspend fun deleteAllForProfile(profileId: String)

  @Query("DELETE FROM download_items WHERE profileId = :profileId AND status IN ('FAILED', 'PAUSED', 'QUEUED', 'CANCELLED')")
  suspend fun deleteUnfinishedForProfile(profileId: String): Int

  @Query("SELECT * FROM download_items WHERE id = :id LIMIT 1")
  suspend fun findById(id: Long): DownloadItemEntity?

  @Query("UPDATE download_items SET status = CASE WHEN status = 'PAUSING' THEN 'PAUSED' ELSE 'QUEUED' END WHERE status IN ('RUNNING','PAUSING')")
  suspend fun requeueInterrupted(): Int

  @Query("SELECT * FROM download_items WHERE status = 'QUEUED' ORDER BY timeQueued, id LIMIT 1")
  suspend fun nextQueued(): DownloadItemEntity?

  @Query("""
    UPDATE download_items SET status = CASE WHEN status = 'QUEUED' THEN 'PAUSED' ELSE 'PAUSING' END
    WHERE id = :id AND source != 'torrent' AND status IN ('QUEUED', 'RUNNING')
  """)
  suspend fun requestPause(id: Long): Int

  @Query("UPDATE download_items SET status = 'QUEUED' WHERE id = :id AND status = 'PAUSED'")
  suspend fun resumePaused(id: Long): Int

  @Query("UPDATE download_items SET progress = :progress, totalBytes = :total WHERE id = :id AND status = 'RUNNING'")
  suspend fun updateRunningProgress(id: Long, progress: Int, total: Long)

  @Query("UPDATE download_items SET status = 'CANCELLED' WHERE id = :id AND status = 'QUEUED'")
  suspend fun cancelQueued(id: Long): Int

  @Query("UPDATE download_items SET status = 'RUNNING' WHERE id = :id AND status = 'QUEUED'")
  suspend fun claimQueued(id: Long): Int

  @Query("UPDATE download_items SET status = 'QUEUED', failureReason = NULL WHERE id = :id AND status IN ('FAILED', 'CANCELLED')")
  suspend fun retry(id: Long): Int

  @Query("UPDATE download_items SET status = 'QUEUED', failureReason = NULL WHERE status = 'FAILED'")
  suspend fun retryFailed(): Int

  @Query("UPDATE download_items SET status = 'QUEUED', failureReason = NULL WHERE status = 'FAILED' AND id IN (:ids)")
  suspend fun retryVisibleFailures(ids: List<Long>): Int

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insert(entity: DownloadItemEntity): Long

  @Update
  suspend fun update(entity: DownloadItemEntity)

  @Query("DELETE FROM download_items WHERE id = :id")
  suspend fun delete(id: Long)
}
