// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.download.CompletedDownload
import kotlin.io.path.createTempDirectory
import org.junit.Test

class CompletedDownloadTest {
  @Test fun recoveredOutputMustMatchStagedBytes() {
    val directory = createTempDirectory("ondalira-checkpoint").toFile()
    try {
      val staged = directory.resolve("video.part").apply { writeText("verified") }
      val snapshot = CompletedDownload.capture(staged) {}
      val checkpoint = checkNotNull(CompletedDownload.decode(snapshot.encode()))
      val final = directory.resolve("video.mp4")
      check(staged.renameTo(final))
      check(checkpoint.matches(final) {})
      final.writeText("different")
      check(!checkpoint.matches(final) {})
      final.writeText("modified")
      check(final.length() == snapshot.size && !checkpoint.matches(final) {})
    } finally {
      directory.deleteRecursively()
    }
  }

  @Test fun rejectMalformedCheckpointsAndEmptyFiles() {
    check(CompletedDownload.decode("9999999999999999999:" + "0".repeat(64)) == null)
    check(CompletedDownload.decode("0:" + "0".repeat(64)) == null)
    check(CompletedDownload.decode("1:invalid") == null)
  }
}
