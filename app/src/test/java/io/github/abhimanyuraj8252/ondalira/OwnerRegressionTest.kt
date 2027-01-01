// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackStatePersistence
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackStateSnapshot
import io.github.abhimanyuraj8252.ondalira.utils.media.WatchEdit
import io.github.abhimanyuraj8252.ondalira.utils.media.WatchUndo
import io.github.abhimanyuraj8252.ondalira.utils.storage.MediaScanOptions
import org.junit.Test
import kotlin.io.path.createTempDirectory

class OwnerRegressionTest {
  @Test fun independentFilters() {
    val root = createTempDirectory().toFile()
    try {
      val files = listOf("Movies/a.mp4", "Movies/.b.mp4", ".hello/c.mp4", "Offline/.nomedia",
        "Offline/d.mp4", "Offline/.e.mp4").map { name ->
        root.resolve(name).apply { checkNotNull(parentFile).mkdirs(); createNewFile() }
      }
      repeat(2) {
        val counts = (0..3).map { mask ->
          val options = MediaScanOptions(includeNoMediaFolders = mask and 2 != 0, includeDotFolders = mask and 1 != 0)
          files.count { !options.pathFilter.shouldExcludeFile(it) }
        }
        check(counts == listOf(1, 3, 2, 5)) { counts }
      }
    } finally {
      root.deleteRecursively()
    }
  }

  @Test fun previewAndResume() {
    val start = WatchEdit.CLEAR.applyTo("sd:one", 1200, null)
    val snapshot = PlaybackStateSnapshot("sd:one", "one", 2, 1200, 1.0, 0f, -1, -1, 0, 1.0, -1, 0, "")
    val saved = PlaybackStatePersistence.buildEntity(start, snapshot, true, 95)
    check(saved.lastPosition == 2 && !saved.hasBeenWatched && saved.newLabelOverride == false)
    val manual = WatchEdit.RESTORE.applyTo("sd:one", 1200, saved)
    check(PlaybackStatePersistence.buildEntity(manual, snapshot, true, 95, 2).newLabelOverride == true)
    check(PlaybackStatePersistence.buildEntity(manual, snapshot.copy(reachedEnd = true), true, 95, 1).newLabelOverride == false)
  }

  @Test fun clearFiftyAndUndo() {
    val undo = WatchUndo()
    val original = (1..50).associate { i ->
      val key = "volume-$i/clip.mp4"
      key to WatchEdit.RESTORE.applyTo(key, 1200, null).copy(lastPosition = i, timeRemaining = 1200 - i)
    }
    val changed = original.mapValues { (key, value) ->
      WatchEdit.CLEAR.applyTo(key, 1200, value).also {
        check(it == value.copy(newLabelOverride = false))
        undo.record(key, value, it)
      }
    }
    check(undo.keys.size == 50)
    check(changed.mapValues { (k, v) -> undo.restore(k, v) } == original)
    val entry = changed.entries.first()
    check(runCatching { undo.restore(entry.key, entry.value.copy(lastPosition = 456)) }.isFailure)
  }
}
