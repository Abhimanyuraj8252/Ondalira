// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.test.platform.app.InstrumentationRegistry
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.database.entities.DownloadItemEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackBookmarkEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistItemEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.RecentlyPlayedEntity
import io.github.abhimanyuraj8252.ondalira.database.repository.PlaybackStateRepositoryImpl
import io.github.abhimanyuraj8252.ondalira.database.repository.RecentlyPlayedRepositoryImpl
import io.github.abhimanyuraj8252.ondalira.di.MIGRATION_35_36
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AuditDeviceRemediationTest {
  @Test
  fun t01_kidsAllowListAndMarkersOnDevice() {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val root = Files.createTempDirectory(ctx.cacheDir.toPath(), "kids_iso").toFile()
    try {
      val allowedDir = File(root, "Cartoons").apply { mkdirs() }
      val okFile = File(allowedDir, "ep1.mp4").apply { createNewFile() }
      val dotFile = File(allowedDir, ".secret.mp4").apply { createNewFile() }
      val nomediaDir = File(allowedDir, "hidden").apply { mkdirs() }
      File(nomediaDir, ".nomedia").createNewFile()
      val nomediaClip = File(nomediaDir, "clip.mp4").apply { createNewFile() }
      val markerDir = File(allowedDir, "private_mark").apply { mkdirs() }
      File(markerDir, ".ondhide").createNewFile()
      val customMarkedClip = File(markerDir, "clip2.mp4").apply { createNewFile() }

      assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, okFile.path, emptySet()))
      assertFalse(ProfileIntentGuard.isExternalPathAllowed(AppUserProfile.KIDS, okFile.path, emptySet()))
      assertTrue(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, okFile.path, setOf(allowedDir.path)))
      assertFalse(UserProfileStore.isPathAllowedForProfile(AppUserProfile.KIDS, dotFile.path, setOf(allowedDir.path)))
      assertTrue(io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory.privateItem(nomediaClip.path, nomediaClip.name))
      assertTrue(
        io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory.privateItem(
          path = customMarkedClip.path,
          fileName = customMarkedClip.name,
          extraMarkers = setOf(".ondhide"),
        ),
      )
    } finally {
      root.deleteRecursively()
    }
  }

  @Test
  fun t02_t03_roomMigrationAndLiveProfileIsolationWithoutRestart() = runBlocking {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val dbName = "ond_mig35_36_${System.currentTimeMillis()}.db"
    val dbFile = ctx.getDatabasePath(dbName)
    dbFile.parentFile?.mkdirs()
    val raw = SQLiteDatabase.openOrCreateDatabase(dbFile, null)
    try {
      raw.execSQL(
        "CREATE TABLE IF NOT EXISTS `PlaybackStateEntity` (`mediaTitle` TEXT NOT NULL, `lastPosition` INTEGER NOT NULL, `playbackSpeed` REAL NOT NULL, `videoZoom` REAL NOT NULL, `sid` INTEGER NOT NULL, `secondarySid` INTEGER NOT NULL, `subDelay` INTEGER NOT NULL, `subSpeed` REAL NOT NULL, `aid` INTEGER NOT NULL, `audioDelay` INTEGER NOT NULL, `timeRemaining` INTEGER NOT NULL, `externalSubtitles` TEXT NOT NULL, `hasBeenWatched` INTEGER NOT NULL, `newLabelOverride` INTEGER, `hasManualAudioSelection` INTEGER NOT NULL, `manualAudioId` INTEGER NOT NULL, `externalAudio` TEXT NOT NULL, `hasManualSubtitleSelection` INTEGER NOT NULL, `manualSid` INTEGER NOT NULL, `manualSecondarySid` INTEGER NOT NULL, PRIMARY KEY(`mediaTitle`))",
      )
      raw.execSQL(
        "INSERT INTO `PlaybackStateEntity` VALUES ('pre_ep1', 120, 1.0, 0.0, -1, -1, 0, 1.0, -1, 0, 600, '', 0, NULL, 0, -1, '', 0, -1, -1)",
      )
      raw.execSQL(
        "CREATE TABLE IF NOT EXISTS `RecentlyPlayedEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `filePath` TEXT NOT NULL, `fileName` TEXT NOT NULL, `videoTitle` TEXT, `duration` INTEGER NOT NULL, `fileSize` INTEGER NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, `launchSource` TEXT, `playlistId` INTEGER, `artworkUrl` TEXT)",
      )
      raw.execSQL(
        "INSERT INTO `RecentlyPlayedEntity` (`filePath`, `fileName`, `duration`, `fileSize`, `width`, `height`, `timestamp`) VALUES ('/storage/a.mp4', 'a.mp4', 1000, 100, 1280, 720, 500)",
      )
      raw.execSQL(
        "CREATE TABLE IF NOT EXISTS `PlaylistEntity` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `m3uSourceUrl` TEXT, `isM3uPlaylist` INTEGER NOT NULL, `userAgent` TEXT, `isAudio` INTEGER NOT NULL, `isXtreamPlaylist` INTEGER NOT NULL, `xtreamAccountKey` TEXT, `xtreamServerUrl` TEXT, `xtreamUsername` TEXT, `xtreamEncryptedPassword` TEXT)",
      )
      raw.execSQL(
        "CREATE TABLE IF NOT EXISTS `playback_bookmarks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `mediaId` TEXT NOT NULL, `positionMs` INTEGER NOT NULL, `title` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `bookTrackId` INTEGER)",
      )
      raw.execSQL(
        "CREATE TABLE IF NOT EXISTS `download_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `systemDownloadId` INTEGER NOT NULL, `url` TEXT NOT NULL, `dirPath` TEXT NOT NULL, `fileName` TEXT NOT NULL, `stagingPath` TEXT, `status` TEXT NOT NULL, `progress` INTEGER NOT NULL, `totalBytes` INTEGER NOT NULL, `failureReason` TEXT, `timeQueued` INTEGER NOT NULL, `source` TEXT NOT NULL, `title` TEXT NOT NULL, `posterUrl` TEXT, `sourceUrl` TEXT, `jellyfinServerId` TEXT, `jellyfinItemId` TEXT, `jellyfinSeriesName` TEXT, `seasonNumber` INTEGER, `episodeNumber` INTEGER, `isAudio` INTEGER NOT NULL)",
      )
      raw.version = 35
    } finally {
      raw.close()
    }

    // Run MIGRATION_35_36 directly via SupportSQLiteOpenHelper and verify pre-profile rows default cleanly.
    val helper = FrameworkSQLiteOpenHelperFactory().create(
      SupportSQLiteOpenHelper.Configuration.builder(ctx)
        .name(dbName)
        .callback(object : SupportSQLiteOpenHelper.Callback(36) {
          override fun onCreate(db: SupportSQLiteDatabase) = Unit
          override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion == 35 && newVersion == 36) MIGRATION_35_36.migrate(db)
          }
        }).build(),
    )
    try {
      val sdb = helper.writableDatabase
      sdb.query("SELECT mediaTitle, lastPosition, profileId FROM PlaybackStateEntity").use { c ->
        assertTrue(c.moveToFirst())
        assertEquals("pre_ep1", c.getString(0))
        assertEquals(120, c.getInt(1))
        assertEquals("default", c.getString(2))
      }
      sdb.query("SELECT filePath, profileId FROM RecentlyPlayedEntity").use { c ->
        assertTrue(c.moveToFirst())
        assertEquals("/storage/a.mp4", c.getString(0))
        assertEquals("default", c.getString(1))
      }
    } finally {
      helper.close()
      dbFile.delete()
    }

    // Test live cache invalidation & isolation across profile switches without restart.
    val memDb = Room.inMemoryDatabaseBuilder(ctx, OndaliraDatabase::class.java).build()
    val prevProfile = UserProfileStore.getActive(ctx)
    try {
      var activePid = "default"
      val stateRepo = PlaybackStateRepositoryImpl(memDb, guest = { false }, activeProfileId = { activePid })
      val recentRepo = RecentlyPlayedRepositoryImpl(memDb.recentlyPlayedDao(), guest = { false }, activeProfileId = { activePid })

      stateRepo.upsert(PlaybackStateEntity("shared_ep", 45, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0))
      recentRepo.addRecentlyPlayed("/movies/shared_ep.mp4", "shared_ep.mp4", null, 0, 0, 0, 0, "normal", null, null)
      assertEquals(45, stateRepo.getVideoDataByTitle("shared_ep")?.lastPosition)

      // Switch to anime profile — must NOT see default's cached row!
      activePid = "anime"
      stateRepo.invalidateCache()
      assertNull(stateRepo.getVideoDataByTitle("shared_ep"))
      stateRepo.upsert(PlaybackStateEntity("shared_ep", 900, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0))
      assertEquals(900, stateRepo.getVideoDataByTitle("shared_ep")?.lastPosition)

      // Switch back to default — original row untouched!
      activePid = "default"
      stateRepo.invalidateCache()
      assertEquals(45, stateRepo.getVideoDataByTitle("shared_ep")?.lastPosition)
      assertEquals(1, recentRepo.getRecentlyPlayed(10).size)

      // Verify flow rebinds reactively when UserProfileStore profile changes.
      UserProfileStore.setActive(ctx, AppUserProfile.ANIME)
      assertTrue(recentRepo.observeRecentlyPlayed(10).first().isEmpty())
    } finally {
      UserProfileStore.setActive(ctx, prevProfile)
      memDb.close()
    }
  }

  @Test
  fun t04_pluginBrokerPersistsAcrossSimulatedRestart() {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val prefs = ctx.getSharedPreferences("ondalira_plugin_broker", Context.MODE_PRIVATE)
    val backup = prefs.getString("broker_state_v1", null)
    try {
      prefs.edit().clear().commit()
      PluginInvocationBroker.resetForTests()
      PluginInvocationBroker.attach(ctx)
      assertTrue(PluginInvocationBroker.consumeInvocationId("dev_inv_999"))
      assertFalse(PluginInvocationBroker.recordFailure("dev.test.p"))
      assertFalse(PluginInvocationBroker.recordFailure("dev.test.p"))
      assertTrue(PluginInvocationBroker.recordFailure("dev.test.p"))
      assertTrue(PluginInvocationBroker.isQuarantined("dev.test.p"))

      // Simulate process restart: wipe in-memory state and re-attach from SharedPreferences.
      PluginInvocationBroker.resetForTests()
      PluginInvocationBroker.attach(ctx)
      assertFalse(PluginInvocationBroker.consumeInvocationId("dev_inv_999"))
      assertTrue(PluginInvocationBroker.isQuarantined("dev.test.p"))
      PluginInvocationBroker.clearQuarantine("dev.test.p")
      assertFalse(PluginInvocationBroker.isQuarantined("dev.test.p"))
    } finally {
      PluginInvocationBroker.resetForTests()
      prefs.edit().putString("broker_state_v1", backup).commit()
    }
  }

  @Test
  fun t06_transactionalBackupRestoreAndRollbackMatchPreRestoreRoomState() = runBlocking {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val db = Room.inMemoryDatabaseBuilder(ctx, OndaliraDatabase::class.java).build()
    try {
      val pid = "default"
      val preBm = PlaybackBookmarkEntity(mediaId = "m1", positionMs = 1000L, title = "OrigMark", createdAt = 10L, profileId = pid)
      db.playbackBookmarkDao().add(preBm)
      db.playlistDao().insertPlaylistWithItems(
        PlaylistEntity(name = "OrigList", createdAt = 1L, updatedAt = 2L, profileId = pid),
        listOf(PlaylistItemEntity(playlistId = 0, filePath = "/orig.mp4", fileName = "orig.mp4", position = 0, addedAt = 1L)),
      )
      db.videoDataDao().upsert(
        PlaybackStateEntity("orig_ep", 55, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, profileId = pid),
      )

      // Snapshot pre-restore state
      val snapshot = BackupRollbackSnapshot(
        schemaVersion = 2,
        profileId = pid,
        bookmarks = db.playbackBookmarkDao().getAllForSync(pid).map { BackupBookmarkRecord(it.mediaId, it.positionMs, it.title, it.createdAt) },
        playlists = db.playlistDao().getAllPlaylists(pid).map { pl ->
          BackupFullPlaylistSnapshot(
            pl.name, pl.isAudio, pl.createdAt, pl.updatedAt,
            db.playlistDao().getPlaylistItems(pl.id).map { BackupPlaylistItemRecord(it.filePath, it.fileName, it.position, it.addedAt, it.isFavorite) },
          )
        },
        watchStates = db.videoDataDao().getAllPlaybackStates(pid).map { BackupWatchStateRecord(it.mediaTitle, it.lastPosition, it.timeRemaining, it.hasBeenWatched, it.newLabelOverride) },
        restoreBookmarks = true,
        restorePlaylists = true,
        restoreWatchStates = true,
      )

      // Simulate destructive REPLACE restore
      db.withTransaction {
        db.playbackBookmarkDao().deleteAllPlainForProfile(pid)
        db.playbackBookmarkDao().add(PlaybackBookmarkEntity(mediaId = "m2", positionMs = 9999L, title = "NewMark", createdAt = 99L, profileId = pid))
        db.playlistDao().deleteLocalPlaylistsForProfile(pid)
        db.videoDataDao().clearAllPlaybackStates(pid)
        db.videoDataDao().upsert(PlaybackStateEntity("new_ep", 777, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, profileId = pid))
      }
      assertEquals(listOf("NewMark"), db.playbackBookmarkDao().getAllForSync(pid).map { it.title })

      // Apply rollback transactionally
      db.withTransaction {
        db.playbackBookmarkDao().deleteAllPlainForProfile(pid)
        snapshot.bookmarks.forEach { db.playbackBookmarkDao().add(PlaybackBookmarkEntity(mediaId = it.mediaId, positionMs = it.positionMs, title = it.title, createdAt = it.createdAt, profileId = pid)) }
        db.playlistDao().deleteLocalPlaylistsForProfile(pid)
        snapshot.playlists.forEach { pl ->
          db.playlistDao().insertPlaylistWithItems(
            PlaylistEntity(name = pl.name, createdAt = pl.createdAt, updatedAt = pl.updatedAt, isAudio = pl.isAudio, profileId = pid),
            pl.items.map { PlaylistItemEntity(playlistId = 0, filePath = it.filePath, fileName = it.fileName, position = it.position, addedAt = it.addedAt, isFavorite = it.isFavorite) },
          )
        }
        db.videoDataDao().clearAllPlaybackStates(pid)
        snapshot.watchStates.forEach {
          db.videoDataDao().upsert(PlaybackStateEntity(it.mediaTitle, it.lastPosition, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, timeRemaining = it.timeRemaining, hasBeenWatched = it.hasBeenWatched, newLabelOverride = it.newLabelOverride, profileId = pid))
        }
      }

      assertEquals(listOf("OrigMark"), db.playbackBookmarkDao().getAllForSync(pid).map { it.title })
      assertEquals(listOf("OrigList"), db.playlistDao().getAllPlaylists(pid).map { it.name })
      assertNotNull(db.videoDataDao().getVideoDataByTitle("orig_ep", pid))
      assertEquals(55, db.videoDataDao().getVideoDataByTitle("orig_ep", pid)?.lastPosition)
      assertNull(db.videoDataDao().getVideoDataByTitle("new_ep", pid))
    } finally {
      db.close()
    }
  }

  @Test
  fun watchInboxClearHistoryAndSingleRemoveEraseRoomAndPrefs() = runBlocking {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val db = Room.inMemoryDatabaseBuilder(ctx, OndaliraDatabase::class.java).build()
    val prefs = ctx.getSharedPreferences(WatchInboxStore.PREFS_NAME, Context.MODE_PRIVATE)
    val backupDefault = prefs.getString(WatchInboxStore.keyForProfile("default"), null)
    val backupAnime = prefs.getString(WatchInboxStore.keyForProfile("anime"), null)
    try {
      val stateRepo = PlaybackStateRepositoryImpl(db, guest = { false }, activeProfileId = { "default" })
      // Seed default profile rows
      db.recentlyPlayedDao().insert(
        RecentlyPlayedEntity(filePath = "/movies/secret1.mp4", fileName = "secret1.mp4", duration = 1000, fileSize = 10, width = 1280, height = 720, timestamp = 100L, profileId = "default"),
      )
      db.recentlyPlayedDao().insert(
        RecentlyPlayedEntity(filePath = "/movies/secret2.mp4", fileName = "secret2.mp4", duration = 1000, fileSize = 10, width = 1280, height = 720, timestamp = 200L, profileId = "default"),
      )
      stateRepo.upsert(PlaybackStateEntity("media:s1", 30, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, profileId = "default"))
      stateRepo.upsert(PlaybackStateEntity("media:s2", 60, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, profileId = "default"))
      db.downloadItemDao().insert(DownloadItemEntity(url = "https://a/f.mp4", dirPath = "/dl", fileName = "f.mp4", status = "FAILED", profileId = "default"))
      db.downloadItemDao().insert(DownloadItemEntity(url = "https://a/c.mp4", dirPath = "/dl", fileName = "c.mp4", status = "COMPLETED", profileId = "default"))
      WatchInboxStore.save(
        ctx, "default",
        WatchInboxState(pinnedKeys = setOf("media:s1", "media:s2"), snoozedUntil = mapOf("/movies/secret1.mp4" to Long.MAX_VALUE), mutedSources = setOf("movies")),
      )

      // Seed anime profile row (must stay untouched!)
      db.recentlyPlayedDao().insert(
        RecentlyPlayedEntity(filePath = "/anime/keep.mp4", fileName = "keep.mp4", duration = 1000, fileSize = 10, width = 1280, height = 720, timestamp = 300L, profileId = "anime"),
      )
      WatchInboxStore.save(ctx, "anime", WatchInboxState(pinnedKeys = setOf("anime_keep")))

      // Single-item permanent removal leaves zero snooze/pin trace for secret1 while keeping secret2.
      WatchInboxClearHelper.removeSingleHistoryItem(ctx, db, stateRepo, "default", "media:s1", "/movies/secret1.mp4")
      assertNull(db.recentlyPlayedDao().getByFilePath("/movies/secret1.mp4", "default"))
      assertNull(stateRepo.getVideoDataByTitle("media:s1"))
      val afterSingle = WatchInboxStore.load(ctx, "default")
      assertFalse("media:s1" in afterSingle.pinnedKeys)
      assertFalse("/movies/secret1.mp4" in afterSingle.snoozedUntil)
      assertNotNull(db.recentlyPlayedDao().getByFilePath("/movies/secret2.mp4", "default"))

      // Full Watch Inbox clear wipes default history, resume, unfinished downloads, and inbox prefs.
      val res = WatchInboxClearHelper.clear(
        context = ctx,
        db = db,
        playbackStateRepository = stateRepo,
        watchStatsRepository = null,
        profileId = "default",
        options = WatchInboxClearOptions(clearHistory = true, clearInboxPrefs = true, clearUnfinishedDownloads = true, clearWatchStats = false),
      )
      assertTrue(res.clearedHistory)
      assertTrue(res.clearedInboxPrefs)
      assertEquals(1, res.removedDownloads)
      assertTrue(db.recentlyPlayedDao().getRecentlyPlayed(10, "default").isEmpty())
      assertTrue(db.videoDataDao().getAllPlaybackStates("default").isEmpty())
      assertNull(stateRepo.getVideoDataByTitle("media:s2"))
      assertEquals(listOf("COMPLETED"), db.downloadItemDao().getAll("default").map { it.status })
      assertEquals(WatchInboxState(), WatchInboxStore.load(ctx, "default"))

      // Anime profile untouched!
      assertEquals(1, db.recentlyPlayedDao().getRecentlyPlayed(10, "anime").size)
      assertEquals(setOf("anime_keep"), WatchInboxStore.load(ctx, "anime").pinnedKeys)
    } finally {
      prefs.edit()
        .putString(WatchInboxStore.keyForProfile("default"), backupDefault)
        .putString(WatchInboxStore.keyForProfile("anime"), backupAnime)
        .commit()
      db.close()
    }
  }

  @Test
  fun t10_newLabelStatePersistsAcrossDbReopen() = runBlocking {
    val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    val dbName = "ond_new_durability_${System.currentTimeMillis()}.db"
    val dbFile = ctx.getDatabasePath(dbName)
    try {
      val db1 = Room.databaseBuilder(ctx, OndaliraDatabase::class.java, dbName).build()
      try {
        val repo1 = PlaybackStateRepositoryImpl(db1, guest = { false }, activeProfileId = { "default" })
        repo1.upsert(
          PlaybackStateEntity("media:firstframe", 0, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, newLabelOverride = false, profileId = "default"),
        )
        assertEquals(false, repo1.getVideoDataByTitle("media:firstframe")?.newLabelOverride)
      } finally {
        db1.close()
      }

      // Simulate restart: brand-new Room instance + fresh repository cache reading from disk.
      val db2 = Room.databaseBuilder(ctx, OndaliraDatabase::class.java, dbName).build()
      try {
        val repo2 = PlaybackStateRepositoryImpl(db2, guest = { false }, activeProfileId = { "default" })
        val restored = repo2.getVideoDataByTitle("media:firstframe")
        assertNotNull(restored)
        assertEquals(false, restored?.newLabelOverride)
      } finally {
        db2.close()
      }
    } finally {
      dbFile.delete()
      File("${dbFile.path}-wal").delete()
      File("${dbFile.path}-shm").delete()
    }
  }
}
