// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import java.io.File

data class ParsedEpisode(
  val rawName: String,
  val season: Int?,
  val episode: Int?,
  val isSpecial: Boolean,
  val editionTag: String?,
)

object EpisodeOrganizer {
  private val sxe = Regex("""(?i)\bS(\d{1,2})\s*[.\-_ ]?\s*E(\d{1,3})\b""")
  private val epNum = Regex("""(?i)(?:\bEP(?:ISODE)?\s*\.?\s*(\d{1,3})\b|\s-\s*(\d{1,3})(?:\s|\[|\(|$))""")
  private val specialTag = Regex("""(?i)\b(OVA|OAD|SP|SPECIAL|MOVIE|EXTRA|NCOP|NCED)\b""")
  private val editionRegex = Regex("""(?i)\b(Director'?s\s*Cut|Extended|Remux|BluRay|BD|HDR10\+|DV|Unrated|10bit)\b""")

  fun parse(filename: String): ParsedEpisode {
    val clean = filename.substringBeforeLast('.')
    val isSpecial = specialTag.containsMatchIn(clean)
    val edition = editionRegex.find(clean)?.value
    val seMatch = sxe.find(clean)
    if (seMatch != null && !isSpecial) {
      return ParsedEpisode(
        rawName = filename,
        season = seMatch.groupValues[1].toIntOrNull(),
        episode = seMatch.groupValues[2].toIntOrNull(),
        isSpecial = false,
        editionTag = edition,
      )
    }
    val epMatch = epNum.find(clean)
    val num = epMatch?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }?.toIntOrNull()
    return ParsedEpisode(
      rawName = filename,
      season = null,
      episode = if (isSpecial) null else num,
      isSpecial = isSpecial,
      editionTag = edition,
    )
  }

  /** Sorts numbered episodes naturally (Ep 2 before Ep 10) while keeping specials grouped separately at the end. */
  fun sortNaturally(filenames: List<String>): List<String> =
    filenames.sortedWith(
      compareBy<String> { parse(it).isSpecial }
        .thenBy { parse(it).season ?: Int.MAX_VALUE }
        .thenBy { parse(it).episode ?: Int.MAX_VALUE }
        .thenBy { it.lowercase() },
    )

  /** Flags missing episode numbers in a numbered sequence (specials never fill numbered gaps). */
  fun findMissingEpisodes(filenames: List<String>): List<Int> {
    val numbers = filenames.map(::parse).filter { !it.isSpecial && it.episode != null }.map { it.episode!! }.toSortedSet()
    if (numbers.size < 2) return emptyList()
    val min = numbers.first()
    val max = numbers.last()
    return (min..max).filterNot { it in numbers }
  }
}

object SceneNotebookRelinker {
  private fun normalizeKey(title: String): String =
    title
      .substringBeforeLast('.')
      .lowercase()
      .replace(Regex("""\[[^\]]*\]|\([^)]*\)"""), " ")
      .replace(Regex("""[^a-z0-9]+"""), " ")
      .trim()

  /**
   * Relinks notes whose stored `mediaTitle` no longer matches an exact filename
   * using normalized base name + episode number matching. Never overwrites distinct editions.
   */
  fun relink(notes: List<SceneNoteEntry>, availablePaths: List<String>): Pair<List<SceneNoteEntry>, Int> {
    val byExactName = availablePaths.associateBy { File(it).name }
    val byNormalized = availablePaths.groupBy { normalizeKey(File(it).name) }
    var relinkedCount = 0
    val updated =
      notes.map { entry ->
        if (entry.mediaTitle in byExactName) return@map entry
        val key = normalizeKey(entry.mediaTitle)
        val candidates = byNormalized[key].orEmpty()
        if (candidates.size == 1) {
          relinkedCount++
          entry.copy(mediaTitle = File(candidates.first()).name)
        } else {
          val targetEp = EpisodeOrganizer.parse(entry.mediaTitle)
          val epMatches =
            candidates.filter { path ->
              val cand = EpisodeOrganizer.parse(File(path).name)
              !cand.isSpecial && cand.season == targetEp.season && cand.episode == targetEp.episode && cand.episode != null
            }
          if (epMatches.size == 1) {
            relinkedCount++
            entry.copy(mediaTitle = File(epMatches.first()).name)
          } else {
            entry
          }
        }
      }
    return updated to relinkedCount
  }
}
