// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.preferences

import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream

/** Enforces the limit even when a document provider cannot report its length. */
internal class BackupInputStream(stream: InputStream, private var remaining: Long) : FilterInputStream(stream) {
  override fun read(): Int {
    val value = super.read()
    if (value >= 0) {
      if (remaining == 0L) throw IOException("Settings backup is too large")
      remaining--
    }
    return value
  }

  override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
    if (offset < 0 || length < 0 || offset > bytes.size - length) throw IndexOutOfBoundsException()
    if (length == 0) return 0
    val count = super.read(bytes, offset, minOf(length.toLong(), remaining + 1).toInt())
    if (count > remaining) throw IOException("Settings backup is too large")
    if (count > 0) remaining -= count
    return count
  }

  override fun skip(count: Long): Long {
    val skipped = super.skip(minOf(count.coerceAtLeast(0), remaining))
    remaining -= skipped
    return skipped
  }

  override fun markSupported(): Boolean = false
  override fun reset() { throw IOException("Mark and reset are unsupported") }
}
