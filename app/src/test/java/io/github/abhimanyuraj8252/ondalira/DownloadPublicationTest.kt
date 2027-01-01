// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadPublication
import java.util.concurrent.CancellationException
import kotlin.io.path.createTempDirectory
import org.junit.Test

class DownloadPublicationTest {
  @Test fun occupiedNameKeepsOriginalAndStagedFiles() {
    val dir = createTempDirectory("ondalira-publish").toFile()
    try {
      val source = dir.resolve("input.mp4").apply { writeText("new media") }
      val outputDirectory = dir.resolve("output").apply { mkdir() }
      val destination = outputDirectory.resolve("movie.mp4").apply { writeText("original media") }
      check(runCatching { DownloadPublication.publish(source, destination) }.isFailure)
      check(source.readText() == "new media")
      check(destination.readText() == "original media")
      check(outputDirectory.listFiles()?.toList() == listOf(destination))
    } finally {
      dir.deleteRecursively()
    }
  }

  @Test fun cancelledCopyNeverAppearsUnderTheFinalName() {
    val dir = createTempDirectory("ondalira-publish-cancel").toFile()
    try {
      val source = dir.resolve("input.mp4").apply { writeText("new media") }
      val outputDirectory = dir.resolve("output").apply { mkdir() }
      val destination = outputDirectory.resolve("movie.mp4")
      val cancelled = runCatching {
        DownloadPublication.publish(source, destination) { throw CancellationException() }
      }
      check(cancelled.exceptionOrNull() is CancellationException)
      check(source.readText() == "new media" && outputDirectory.listFiles()?.isEmpty() == true)
      check(DownloadPublication.publish(source, destination) == destination.canonicalFile)
      check(!source.exists() && destination.readText() == "new media")
    } finally {
      dir.deleteRecursively()
    }
  }
}
