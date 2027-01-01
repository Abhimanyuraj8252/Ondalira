// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser.videolist

import java.io.File
import java.util.concurrent.CancellationException
import kotlin.io.path.createTempDirectory
import org.junit.Test

class FolderReviewTest {
  @Test fun snoozeAndMuteDurations() {
    check(inboxUntil(1000L, false) == 86401000L)
    check(inboxUntil(1000L, true) == Long.MAX_VALUE)
  }
  @Test fun rangesAndVariants() {
    val rows = organizeEpisodes(listOf(
      EpisodeSlot(0, "Show", 1, 7, 7),
      EpisodeSlot(1, "Show", 0, 1, 1),
      EpisodeSlot(2, "SHOW ", 1, 1, 4),
      EpisodeSlot(3, "Show", 1, 1, 1),
      EpisodeSlot(4, "Show", 2, 10, 10),
      EpisodeSlot(5, "Show", null, 9, 9),
    ))
    check(rows.map { it.slot.index } == listOf(5, 1, 2, 3, 0, 4))
    check(rows.filter { it.alternate }.map { it.slot.index } == listOf(2, 3))
    check(rows.mapNotNull { it.missing } == listOf(5..6))
  }

  @Test fun contentAndCancellation() {
    val dir = createTempDirectory().toFile()
    try {
      val files = listOf("one", "one", "two", "four").mapIndexed { i, s -> File(dir, "$i").apply { writeText(s) } }
      val progress = mutableListOf<Pair<Int, Int>>()
      val report = inspectCopies(files + files.first() + File(dir, "missing"), {}) { i, n -> progress.add(i to n) }
      check(report == DuplicateReport(listOf(files.take(2)), 1, 3L))
      check(progress == listOf(1 to 3, 2 to 3, 3 to 3))
      var cancel = false
      val error = runCatching {
        inspectCopies(files, { if (cancel) throw CancellationException() }) { _, _ -> cancel = true }
      }.exceptionOrNull()
      check(error is CancellationException)
      check(files.map { it.readText() } == listOf("one", "one", "two", "four"))
    } finally {
      dir.deleteRecursively()
    }
  }
}
