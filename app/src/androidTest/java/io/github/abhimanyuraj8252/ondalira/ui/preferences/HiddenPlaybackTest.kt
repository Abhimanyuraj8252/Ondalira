// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.ContextWrapper
import android.net.Uri
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.RecentlyPlayedEntity
import io.github.abhimanyuraj8252.ondalira.database.repository.RecentlyPlayedRepositoryImpl
import io.github.abhimanyuraj8252.ondalira.repository.WatchStatsRepository
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackItem
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.Test

class HiddenPlaybackTest {
  @Test fun hiddenSessionsNeverReachChartsOrRecents() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val root = Files.createTempDirectory(context.cacheDir.toPath(), "visibility").toFile()
    val isolated = object : ContextWrapper(context) {
      override fun getFilesDir(): File = root
    }
    val db = Room.inMemoryDatabaseBuilder(context, OndaliraDatabase::class.java).build()
    try {
      val stats = WatchStatsRepository(isolated)
      var guest = false
      val history = RecentlyPlayedRepositoryImpl(db.recentlyPlayedDao(), guest = { guest })
      val ordinary = File(root, "sample.mp4")
      val marked = File(root, "album").apply { mkdirs() }
      val audio = File(marked, "song.mp3")
      val hidden = File(root, ".private/clip.mp4")
      val dot = File(root, ".audio.mp3")
      suspend fun play(file: File, seconds: Long) {
        file.parentFile!!.mkdirs()
        file.createNewFile()
        val item = PlaybackItem("id-${file.name}", Uri.fromFile(file).toString(), title = "Display title",
          mimeType = if (file.extension == "mp3") "audio/mpeg" else "video/mp4")
        stats.recordSession(item)
        stats.recordPlayback(item, seconds)
        history.addRecentlyPlayed(file.path, file.name, null, 0, 0, 0, 0, "normal", null, null)
      }
      play(ordinary, 15)
      play(audio, 45)
      check(stats.snapshot().media.size == 2)
      File(marked, ".nomedia").createNewFile()
      db.videoDataDao().upsert(PlaybackStateEntity("hidden", 37, 1.0, sid = -1, subDelay = 0, subSpeed = 1.0, aid = 1, audioDelay = 0))
      db.recentlyPlayedDao().insert(RecentlyPlayedEntity(filePath = hidden.path, fileName = hidden.name, timestamp = Long.MAX_VALUE))
      check(history.getLastPlayed()?.filePath == ordinary.path)
      check(stats.snapshot().media.size == 1)
      play(hidden, 100)
      play(dot, 60)
      play(audio, 20)
      val statsAfter = WatchStatsRepository(isolated).snapshot()
      check(statsAfter.totalSeconds == 15L && statsAfter.sessions == 1L)
      check(statsAfter.days.values.sum() == 15L)
      check(statsAfter.media.keys == setOf("id-sample.mp4"))
      check(history.getRecentlyPlayed(10).map { it.filePath } == listOf(ordinary.path))
      check(db.videoDataDao().getVideoDataByTitle("hidden")?.lastPosition == 37)
      val publicKeys = history.getRecentlyPlayed(100).map { it.filePath }
      check(db.videoDataDao().statesForInbox(publicKeys).none { it.mediaTitle == "hidden" })
      guest = true
      check(history.getLastPlayed() == null && history.getRecentlyPlayedCount() == 0)
      check(history.getRecentlyPlayed(100).isEmpty())
      history.clearAll()
      history.addRecentlyPlayed("/guest.mp4", "guest.mp4", null, 0, 0, 0, 0, "normal", null, null)
      guest = false
      check(history.getRecentlyPlayed(100).map { it.filePath } == listOf(ordinary.path))
      check(!File(root, "watch_stats.json").readText().contains("song.mp3"))
    } finally {
      db.close()
      root.deleteRecursively()
    }
    Unit
  }
}
