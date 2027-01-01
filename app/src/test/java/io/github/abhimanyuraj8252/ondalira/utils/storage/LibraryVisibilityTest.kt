// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.storage

import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import java.nio.file.Files
import org.junit.Test

class LibraryVisibilityTest {
  @Test fun dotAndMarkerScopesStayIndependent() {
    val root = Files.createTempDirectory("ondalira-visibility").toFile()
    try {
      val marked = root.resolve("Movies").apply { mkdirs() }
      val marker = marked.resolve(".nomedia").apply { createNewFile() }
      val movie = marked.resolve("Season/intro.mp4").apply { parentFile!!.mkdirs(); createNewFile() }
      val dot = root.resolve(".private.mp4").apply { createNewFile() }
      val both = marked.resolve(".draft.mp4").apply { createNewFile() }
      for (markers in listOf(false, true)) for (dots in listOf(false, true)) {
        val filter = NoMediaPathFilter(MediaScanOptions(includeNoMediaFolders = markers, includeDotFolders = dots))
        check(filter.shouldExcludeFile(marker))
        check(filter.shouldExcludeFile(movie) == !markers)
        check(filter.shouldExcludeFile(dot) == !dots)
        check(filter.shouldExcludeFile(both) == !(markers && dots))
        check(HiddenHistory.privateItem(movie.path, movie.name))
        check(HiddenHistory.privateItem(dot.path, dot.name))
      }
    } finally {
      root.deleteRecursively()
    }
  }

  @Test fun optingOutOfNoMediaPreservesOtherMarkersAndInvalidatesCache() {
    val enabled = MediaScanOptions(includeNoMediaFolders = true, hiddenFolderMarkerNames = setOf(".nomedia", ".private"))
    val disabled = enabled.copy(ignoredHiddenMarkerNames = setOf("nomedia"))
    check(disabled.activeHiddenMarkerNames == setOf(".private"))
    check(enabled.cacheKey != disabled.cacheKey)
  }
}
