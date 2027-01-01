// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files

internal object DownloadPublication {
  /** Copy across directories into a hidden sibling before exposing the final name. */
  fun publish(source: File, destination: File, checkActive: () -> Unit = {}): File {
    val sourceFile = source.canonicalFile
    val targetDirectory = requireNotNull(destination.absoluteFile.parentFile).canonicalFile
    val target = File(targetDirectory, destination.name)
    check(sourceFile.isFile && sourceFile.length() > 0L) { "Download produced no output" }
    check(targetDirectory.isDirectory && sourceFile != target) { "Invalid download destination" }
    if (sourceFile.parentFile == targetDirectory) {
      checkActive()
      Files.move(sourceFile.toPath(), target.toPath())
      return target
    }

    val expectedBytes = sourceFile.length()
    val usableSpace = targetDirectory.usableSpace
    check(usableSpace == 0L || expectedBytes <= usableSpace) {
      "The download needs more free space for the final copy"
    }
    val pending = File.createTempFile(".ondalira-pending-", ".part", targetDirectory)
    try {
      val copied = sourceFile.inputStream().use { input ->
        FileOutputStream(pending).use { output ->
          val buffer = ByteArray(128 * 1024)
          var count = 0L
          while (true) {
            checkActive()
            val read = input.read(buffer)
            if (read < 0) break
            check(read <= expectedBytes - count) { "Download changed while publishing" }
            output.write(buffer, 0, read)
            count += read
          }
          output.fd.sync()
          count
        }
      }
      check(copied == expectedBytes && sourceFile.length() == expectedBytes) { "Incomplete staged copy" }
      checkActive()
      // The final move stays in one directory. An occupied name is an error.
      Files.move(pending.toPath(), target.toPath())
    } finally {
      pending.delete()
    }
    // Once a complete target is published, a cleanup error must not trigger a duplicate retry.
    try {
      Files.deleteIfExists(sourceFile.toPath())
    } catch (_: Exception) {
    }
    return target
  }
}
