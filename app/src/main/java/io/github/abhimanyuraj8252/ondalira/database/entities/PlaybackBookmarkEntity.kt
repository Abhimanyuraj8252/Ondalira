/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(
  tableName = "playback_bookmarks",
  foreignKeys = [
    ForeignKey(
      entity = AudiobookTrackEntity::class,
      parentColumns = ["id"],
      childColumns = ["bookTrackId"],
      onDelete = ForeignKey.CASCADE,
    ),
  ],
  indices = [Index(value = ["mediaId"]), Index(value = ["bookTrackId"]), Index(value = ["profileId"])],
)
data class PlaybackBookmarkEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0,
  val mediaId: String,
  val positionMs: Long,
  val title: String,
  val createdAt: Long = System.currentTimeMillis(),
  val bookTrackId: Long? = null,
  @ColumnInfo(defaultValue = "'default'")
  val profileId: String = "default",
) {
  companion object {
    fun audiobookMediaId(bookId: Long): String = "audiobook:$bookId"
  }
}
