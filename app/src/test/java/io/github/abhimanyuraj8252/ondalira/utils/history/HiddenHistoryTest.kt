// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.history

import java.nio.file.Files
import org.junit.Test

class HiddenHistoryTest {
  @Test fun dotFilesAndDescendantsStayPrivate() {
    check(HiddenPath.hasDotComponent("/Videos/.episode.mp4"))
    check(HiddenPath.hasDotComponent("/.hidden/Season 1/episode.mp4"))
    check(HiddenPath.hasDotComponent(".lesson"))
    check(HiddenPath.hasDotComponent("content://com.android.externalstorage.documents/document/primary%3A%2Ehidden%2Fclip.mp4"))
    check(HiddenPath.hasDotComponent("file:///storage/emulated/0/.secret/movie%231.mp4"))
    check(!HiddenPath.hasDotComponent("/Videos/./../Part.2.mp4"))
    check(!HiddenHistory.privateItem("https://example.org/.well-known/video", "video"))
  }

  @Test fun fileUriWithHashAndSecureVaultStayPrivate() {
    check(HiddenPath.fileUriToPath("file:///storage/emulated/0/.secret/video#1.mp4") == "/storage/emulated/0/.secret/video#1.mp4")
    check(HiddenPath.isSecureVaultPath("/data/user/0/io.github.abhimanyuraj8252.ondalira/files/secure_media/clip.mp4"))
    check(HiddenHistory.privateItem("file:///storage/emulated/0/.secret/video#1.mp4", "video#1.mp4"))
    check(HiddenHistory.privateItem("/data/user/0/io.github.abhimanyuraj8252.ondalira/files/secure_media/clip.mp4", "clip.mp4"))
    check(!HiddenPath.isSecureVaultPath("/storage/emulated/0/Movies/sample.mp4"))
  }

  @Test fun markerAndExcludedFoldersHideOnlyTheirSubtrees() {
    val root = Files.createTempDirectory("history-test").toFile()
    try {
      val folder = root.resolve("private").apply { mkdirs() }
      folder.resolve(".nomedia").createNewFile()
      val customMarked = root.resolve("vault_custom").apply { mkdirs() }
      customMarked.resolve(".myhide").createNewFile()
      val excluded = root.resolve("excluded_dir").apply { mkdirs() }
      val markers = hashMapOf<String, Boolean>()
      check(HiddenHistory.privateItem(folder.resolve("series/movie.mp4").path, "movie.mp4", markers))
      check(HiddenHistory.privateItem(customMarked.resolve("clip.mp4").path, "clip.mp4", hashMapOf(), extraMarkers = setOf(".myhide")))
      check(HiddenHistory.privateItem(excluded.resolve("sub/clip.mp4").path, "clip.mp4", hashMapOf(), excludedFolders = setOf(excluded.path)))
      check(!HiddenHistory.privateItem(root.resolve("ordinary/movie.mp4").path, "movie.mp4", markers))
    } finally {
      root.deleteRecursively()
    }
  }
}
