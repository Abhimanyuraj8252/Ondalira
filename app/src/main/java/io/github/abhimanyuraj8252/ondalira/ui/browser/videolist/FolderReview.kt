// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.browser.videolist

import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal data class EpisodeSlot(val index: Int, val series: String, val season: Int?, val start: Int, val end: Int)
internal data class EpisodeRow(val slot: EpisodeSlot, val missing: IntRange?, val alternate: Boolean)

internal fun organizeEpisodes(slots: List<EpisodeSlot>): List<EpisodeRow> =
  slots.groupBy { it.series.trim().lowercase() to it.season }
    .toSortedMap(compareBy<Pair<String, Int?>> { it.first }.thenBy { it.second })
    .values.flatMap { group ->
      var covered: Int? = null
      val counts = group.groupingBy { it.start }.eachCount()
      group.sortedBy { it.start }.map { slot ->
        val prior = covered
        val gap = if (prior != null && slot.start.toLong() - prior > 1L) (prior + 1) until slot.start else null
        covered = maxOf(prior ?: slot.start, slot.start, slot.end)
        EpisodeRow(slot, gap, counts.getValue(slot.start) > 1)
      }
    }

internal data class DuplicateReport(val groups: List<List<File>>, val skipped: Int, val bytes: Long)

/** Hash only size collisions. Exclude aliases and files that changed during the read. */
internal fun inspectCopies(input: List<File>, checkActive: () -> Unit, report: (Int, Int) -> Unit): DuplicateReport {
  var skipped = 0
  val files = linkedMapOf<File, Long>()
  for (path in input) {
    checkActive()
    try {
      val file = path.canonicalFile
      if (file.isFile && file.canRead() && file.length() > 0) files[file] = file.length() else skipped++
    } catch (_: IOException) { skipped++ } catch (_: SecurityException) { skipped++ }
  }
  val sets = files.keys.groupBy { files.getValue(it) }.filterValues { it.size > 1 }
  val count = sets.values.sumOf { it.size }
  var done = 0
  val groups = mutableListOf<List<File>>()
  var bytes = 0L
  val buffer = ByteArray(128 * 1024)
  val digest = MessageDigest.getInstance("SHA-256")
  for ((size, candidates) in sets) {
    val matches = mutableMapOf<List<Byte>, MutableList<File>>()
    for (file in candidates) {
      checkActive()
      try {
        val modified = file.lastModified()
        digest.reset()
        var read = 0L
        file.inputStream().use { stream ->
          while (true) {
            checkActive()
            val n = stream.read(buffer)
            if (n < 0) break
            read += n
            if (read > size) throw IOException("File changed")
            digest.update(buffer, 0, n)
          }
        }
        if (read == size && file.length() == size && file.lastModified() == modified) {
          matches.getOrPut(digest.digest().toList()) { mutableListOf() }.add(file)
        } else skipped++
      } catch (_: IOException) { skipped++ } catch (_: SecurityException) { skipped++ }
      report(++done, count)
    }
    for (group in matches.values) {
      if (group.size < 2) continue
      groups.add(group)
      bytes += size * (group.size - 1)
    }
  }
  return DuplicateReport(groups, skipped, bytes)
}
