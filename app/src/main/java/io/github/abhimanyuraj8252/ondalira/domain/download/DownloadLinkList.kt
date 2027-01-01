// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.download

import java.net.URI

internal object DownloadLinkList {
  const val MAX_BYTES = 65536
  const val MAX_LINKS = 100
  const val MAX_LINK_LENGTH = 4096

  data class Draft(val links: List<String>, val invalidLines: List<Int>, val duplicates: Int, val tooMany: Boolean)

  fun parse(text: String): Draft {
    if (text.length > MAX_BYTES || text.encodeToByteArray().size > MAX_BYTES) return Draft(emptyList(), emptyList(), 0, tooMany = true)
    val accepted = linkedSetOf<String>()
    val invalid = mutableListOf<Int>()
    var duplicates = 0
    var tooMany = false
    text.lineSequence().forEachIndexed { index, raw ->
      val line = raw.trim().removePrefix("\uFEFF").trimStart()
      if (line.isBlank()) return@forEachIndexed
      val uri = if (line.length <= MAX_LINK_LENGTH) runCatching { URI(line) }.getOrNull() else null
      when {
        uri == null ||
          !(uri.scheme.equals("https", true) || uri.scheme.equals("http", true)) ||
          uri.host.isNullOrEmpty() || uri.userInfo != null || uri.port > 65535 -> invalid.add(index + 1)
        line in accepted -> duplicates++
        accepted.size == MAX_LINKS -> tooMany = true
        else -> accepted.add(line)
      }
    }
    return Draft(accepted.toList(), invalid, duplicates, tooMany)
  }
}
