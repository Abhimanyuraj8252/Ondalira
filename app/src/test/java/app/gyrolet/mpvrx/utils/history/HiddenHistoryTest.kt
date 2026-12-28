// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.history

import java.nio.file.Files
import org.junit.Test

class HiddenHistoryTest {
  @Test fun dotFilesAndDescendantsStayPrivate() {
    check(HiddenPath.hasDotComponent("/Videos/.episode.mp4"))
    check(HiddenPath.hasDotComponent("/.hidden/Season 1/episode.mp4"))
    check(HiddenPath.hasDotComponent(".lesson"))
    check(!HiddenPath.hasDotComponent("/Videos/./../Part.2.mp4"))
    check(!HiddenHistory.privateItem("https://example.org/.well-known/video", "video"))
  }

  @Test fun markerHidesOnlyItsSubtree() {
    val root = Files.createTempDirectory("history-test").toFile()
    try {
      val folder = root.resolve("private").apply { mkdirs() }
      folder.resolve(".nomedia").createNewFile()
      val markers = hashMapOf<String, Boolean>()
      check(HiddenHistory.privateItem(folder.resolve("series/movie.mp4").path, "movie.mp4", markers))
      check(!HiddenHistory.privateItem(root.resolve("ordinary/movie.mp4").path, "movie.mp4", markers))
    } finally {
      root.deleteRecursively()
    }
  }
}
