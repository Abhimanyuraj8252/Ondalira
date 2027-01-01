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
import androidx.room.Query
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackBookmarkEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaybackBookmarkDao {
  @Query("SELECT * FROM playback_bookmarks WHERE profileId = :profileId AND instr(lower(title), lower(:term)) > 0 ORDER BY createdAt DESC LIMIT 100")
  suspend fun searchTitles(term: String, profileId: String = "default"): List<PlaybackBookmarkEntity>

  @Query("SELECT * FROM playback_bookmarks WHERE mediaId = :mediaId AND profileId = :profileId ORDER BY positionMs, createdAt")
  fun observe(mediaId: String, profileId: String = "default"): Flow<List<PlaybackBookmarkEntity>>

  @Insert
  suspend fun add(bookmark: PlaybackBookmarkEntity): Long

  @Query("UPDATE playback_bookmarks SET title = :title WHERE id = :id")
  suspend fun rename(
    id: Long,
    title: String,
  )

  @Query("DELETE FROM playback_bookmarks WHERE id = :id")
  suspend fun delete(id: Long)

  @Query("DELETE FROM playback_bookmarks WHERE bookTrackId IS NULL AND profileId = :profileId")
  suspend fun deleteAllPlainForProfile(profileId: String)

  /** Bookmarks of plain media; audiobook-track bookmarks reference rows that exist only on this device. */
  @Query("SELECT * FROM playback_bookmarks WHERE bookTrackId IS NULL AND profileId = :profileId")
  suspend fun getAllForSync(profileId: String = "default"): List<PlaybackBookmarkEntity>

  @Query("SELECT COUNT(*) FROM playback_bookmarks WHERE mediaId = :mediaId AND positionMs = :positionMs AND title = :title AND profileId = :profileId")
  suspend fun countMatching(
    mediaId: String,
    positionMs: Long,
    title: String,
    profileId: String = "default",
  ): Int
}
