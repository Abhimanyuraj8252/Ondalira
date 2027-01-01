// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.preferences

import java.io.File
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Detect accidental corruption of manual exports. This is not authentication. */
internal object BackupIntegrity {
  private const val PREFIX = "\n<!-- Ondalira SHA256 "
  private const val SUFFIX = " -->\n"
  private const val LENGTH = PREFIX.length + 64 + SUFFIX.length

  private fun footer(file: File, length: Long): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { input ->
      val buffer = ByteArray(32768)
      var left = length
      while (left > 0) {
        val count = input.read(buffer, 0, minOf(buffer.size.toLong(), left).toInt())
        require(count > 0) { "Truncated backup" }
        digest.update(buffer, 0, count)
        left -= count
      }
    }
    val hash = digest.digest().joinToString("") { "%02x".format(it) }
    return (PREFIX + hash + SUFFIX).encodeToByteArray()
  }

  fun seal(file: File, limit: Long) {
    require(file.length() in 1..(limit - LENGTH)) { "Backup exceeds the restore size limit" }
    file.appendBytes(footer(file, file.length()))
  }

  fun verified(file: File): Boolean {
    val length = file.length() - LENGTH
    if (length <= 0) return false
    val actual = ByteArray(LENGTH)
    RandomAccessFile(file, "r").use {
      it.seek(length)
      it.readFully(actual)
    }
    if (!actual.decodeToString().startsWith(PREFIX)) return false
    require(actual.contentEquals(footer(file, length))) { "Backup checksum mismatch" }
    return true
  }
}
