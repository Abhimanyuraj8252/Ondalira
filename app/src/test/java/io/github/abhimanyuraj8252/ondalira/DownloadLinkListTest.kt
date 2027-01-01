// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLinkList
import org.junit.Test

class DownloadLinkListTest {
  @Test fun importsOrderedUniqueLinksAndReportsLineNumbers() {
    val draft = DownloadLinkList.parse(
      "\uFEFF https://example.org/one.mp4\r\n\r\n" +
        "https://example.org/two.mp4\nhttps://example.org/one.mp4\nfile:///movies/c.mp4\n" +
        "https://user:password@example.org/video\nhttps://example.org:99999/clip\n",
    )
    check(draft.links == listOf("https://example.org/one.mp4", "https://example.org/two.mp4"))
    check(draft.duplicates == 1)
    check(draft.invalidLines == listOf(5, 6, 7))
    check(!draft.tooMany)
  }

  @Test fun rejectsOversizedListsAndMalformedHosts() {
    val links = (1..101).joinToString("\n") { "https://example.org/$it" }
    check(DownloadLinkList.parse(links).tooMany)
    check(DownloadLinkList.parse("a".repeat(65537)).links.isEmpty())
    check(DownloadLinkList.parse("é".repeat(32769)).tooMany)
    check(DownloadLinkList.parse("https:///movie.mp4\nhttp://\nhttps://one two.org/clip").invalidLines == listOf(1, 2, 3))
  }
}
