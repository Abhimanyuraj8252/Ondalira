// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import java.io.File
import java.security.MessageDigest

/** Identifies the staged bytes immediately before publishing a download. */
internal data class CompletedDownload(val size: Long, val sha256: String) {
  fun encode(): String = "$size:$sha256"

  fun matches(file: File, checkActive: () -> Unit): Boolean =
    file.isFile && file.length() == size && capture(file, checkActive) == this

  companion object {
    private val checkpoint = Regex("([0-9]{1,19}):([a-f0-9]{64})")

    fun decode(value: String?): CompletedDownload? {
      val match = value?.let(checkpoint::matchEntire) ?: return null
      val size = match.groupValues[1].toLongOrNull()?.takeIf { it > 0 } ?: return null
      return CompletedDownload(size, match.groupValues[2])
    }

    fun capture(file: File, checkActive: () -> Unit): CompletedDownload {
      val digest = MessageDigest.getInstance("SHA-256")
      val size = file.inputStream().buffered().use { stream ->
        val buffer = ByteArray(128 * 1024)
        var count = 0L
        while (true) {
          checkActive()
          val length = stream.read(buffer)
          if (length < 0) break
          digest.update(buffer, 0, length)
          count += length
        }
        count
      }
      check(size > 0L && size == file.length()) { "Download changed during verification" }
      return CompletedDownload(size, digest.digest().joinToString("") { "%02x".format(it) })
    }
  }
}
