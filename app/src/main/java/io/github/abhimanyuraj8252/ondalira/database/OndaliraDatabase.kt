/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import io.github.abhimanyuraj8252.ondalira.database.converters.NetworkProtocolConverter
import io.github.abhimanyuraj8252.ondalira.database.converters.NetworkStreamEntryTypeConverter
import io.github.abhimanyuraj8252.ondalira.database.dao.AudiobookDao
import io.github.abhimanyuraj8252.ondalira.database.dao.AudiobookshelfServerDao
import io.github.abhimanyuraj8252.ondalira.database.dao.DirectoryScanDao
import io.github.abhimanyuraj8252.ondalira.database.dao.DownloadItemDao
import io.github.abhimanyuraj8252.ondalira.database.dao.FrameCaptureDao
import io.github.abhimanyuraj8252.ondalira.database.dao.JellyfinServerDao
import io.github.abhimanyuraj8252.ondalira.database.dao.NavidromeServerDao
import io.github.abhimanyuraj8252.ondalira.database.dao.NetworkConnectionDao
import io.github.abhimanyuraj8252.ondalira.database.dao.NetworkStreamEntryDao
import io.github.abhimanyuraj8252.ondalira.database.dao.PlaybackBookmarkDao
import io.github.abhimanyuraj8252.ondalira.database.dao.PlaybackStateDao
import io.github.abhimanyuraj8252.ondalira.database.dao.PlaylistDao
import io.github.abhimanyuraj8252.ondalira.database.dao.RecentlyPlayedDao
import io.github.abhimanyuraj8252.ondalira.database.dao.SecureMediaDao
import io.github.abhimanyuraj8252.ondalira.database.dao.SnapshotFolderDao
import io.github.abhimanyuraj8252.ondalira.database.dao.VideoMetadataDao
import io.github.abhimanyuraj8252.ondalira.database.entities.AudiobookChapterEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.AudiobookEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.AudiobookTrackEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.AudiobookshelfServerEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.DirectoryScanEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.DownloadItemEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.FrameCaptureEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.JellyfinServerEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.NavidromeServerEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.NetworkStreamEntryEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackBookmarkEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistItemEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.RecentlyPlayedEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.SecureMediaEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.SnapshotFolderEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.VideoMetadataEntity
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkConnection

@Database(
  entities = [
    PlaybackStateEntity::class,
    RecentlyPlayedEntity::class,
    VideoMetadataEntity::class,
    NetworkConnection::class,
    PlaylistEntity::class,
    PlaylistItemEntity::class,
    DirectoryScanEntity::class,
    SecureMediaEntity::class,
    NetworkStreamEntryEntity::class,
    JellyfinServerEntity::class,
    DownloadItemEntity::class,
    NavidromeServerEntity::class,
    AudiobookEntity::class,
    AudiobookTrackEntity::class,
    AudiobookChapterEntity::class,
    PlaybackBookmarkEntity::class,
    AudiobookshelfServerEntity::class,
    FrameCaptureEntity::class,
    SnapshotFolderEntity::class,
  ],
  version = 36,
  exportSchema = true,
)
@TypeConverters(NetworkProtocolConverter::class, NetworkStreamEntryTypeConverter::class)
abstract class OndaliraDatabase : RoomDatabase() {
  abstract fun videoDataDao(): PlaybackStateDao

  abstract fun recentlyPlayedDao(): RecentlyPlayedDao

  abstract fun videoMetadataDao(): VideoMetadataDao

  abstract fun networkConnectionDao(): NetworkConnectionDao

  abstract fun networkStreamEntryDao(): NetworkStreamEntryDao

  abstract fun playlistDao(): PlaylistDao

  abstract fun directoryScanDao(): DirectoryScanDao

  abstract fun secureMediaDao(): SecureMediaDao

  abstract fun jellyfinServerDao(): JellyfinServerDao

  abstract fun downloadItemDao(): DownloadItemDao

  abstract fun navidromeServerDao(): NavidromeServerDao

  abstract fun audiobookDao(): AudiobookDao

  abstract fun playbackBookmarkDao(): PlaybackBookmarkDao

  abstract fun audiobookshelfServerDao(): AudiobookshelfServerDao

  abstract fun frameCaptureDao(): FrameCaptureDao

  abstract fun snapshotFolderDao(): SnapshotFolderDao
}
