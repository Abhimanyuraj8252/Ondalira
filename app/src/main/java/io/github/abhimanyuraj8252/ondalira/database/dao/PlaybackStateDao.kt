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
import androidx.room.Query
import androidx.room.Upsert
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity

@Dao
interface PlaybackStateDao {
  @Query("SELECT * FROM PlaybackStateEntity WHERE mediaTitle IN (:keys) AND profileId = :profileId")
  suspend fun statesForInbox(keys: List<String>, profileId: String = "default"): List<PlaybackStateEntity>

  @Upsert
  suspend fun upsert(playbackStateEntity: PlaybackStateEntity)

  @Query("SELECT * FROM PlaybackStateEntity WHERE mediaTitle = :mediaTitle AND profileId = :profileId LIMIT 1")
  suspend fun getVideoDataByTitle(mediaTitle: String, profileId: String = "default"): PlaybackStateEntity?

  @Query("DELETE FROM PlaybackStateEntity WHERE profileId = :profileId")
  suspend fun clearAllPlaybackStates(profileId: String = "default")

  @Query("DELETE FROM PlaybackStateEntity WHERE mediaTitle = :mediaTitle AND profileId = :profileId")
  suspend fun deleteByTitle(mediaTitle: String, profileId: String = "default")

  @Query(
    """
    UPDATE PlaybackStateEntity 
    SET mediaTitle = :newTitle 
    WHERE mediaTitle = :oldTitle AND profileId = :profileId
  """,
  )
  suspend fun updateMediaTitle(
    oldTitle: String,
    newTitle: String,
    profileId: String = "default",
  )

  @Query("SELECT * FROM PlaybackStateEntity WHERE profileId = :profileId")
  suspend fun getAllPlaybackStates(profileId: String = "default"): List<PlaybackStateEntity>

  @Upsert
  suspend fun upsertAll(playbackStates: List<PlaybackStateEntity>)
}
