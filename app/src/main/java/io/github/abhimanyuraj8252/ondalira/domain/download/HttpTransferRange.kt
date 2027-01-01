// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import java.security.MessageDigest

internal object HttpTransferRange {
  private val range = Regex("""bytes ([0-9]+)-([0-9]+)/([0-9]+)""")
  private val strongEtag = Regex(""""[!#-~]{0,254}"""")

  fun validator(url: String, etag: String?): String? {
    if (etag == null || !strongEtag.matches(etag)) return null
    val resource = MessageDigest.getInstance("SHA-256").digest(url.toByteArray(Charsets.UTF_8))
    return resource.joinToString("") { "%02x".format(it) } + ":" + etag
  }

  fun completeSize(header: String?, offset: Long, bodyLength: Long): Long? {
    val parts = header?.let(range::matchEntire)?.groupValues ?: return null
    val start = parts[1].toLongOrNull() ?: return null
    val end = parts[2].toLongOrNull() ?: return null
    val total = parts[3].toLongOrNull() ?: return null
    if (start != offset || start > end || end != total - 1) return null
    if (bodyLength >= 0 && bodyLength != total - start) return null
    return total
  }
}
