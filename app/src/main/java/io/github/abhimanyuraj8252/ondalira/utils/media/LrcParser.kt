/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricLine
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.OffsetConfig
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.activeIndexAt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * The defensive LRC / enhanced-LRC (`.elrc`) entry point for the core
 * engine.
 *
 * Parsing itself is [LyricsUtils.parseLyrics] — the one parser every
 * source already flows through (multi-stamp repeats, `[offset:]` tag,
 * word tags, SRT/WebVTT-in-a-tag, TTML) — hardened there with the
 * bounds this contract promises:
 * - input past 512 KiB of text is truncated at a line boundary
 *   (TTML exempt; see [LyricsUtils]),
 * - malformed stamps (`[99:99.xx]`, negative, over-long fractions)
 *   are skipped, never misread or leaked into displayed text,
 * - unsorted lines come back sorted by stamp,
 * - a malformed word tag, or word stamps that run backwards / far
 *   from their line, fall back to line sync for that line.
 *
 * This object adds the named core API around it: async parsing on a
 * background dispatcher, serialisation back to LRC/eLRC, and active
 * line lookup under an [OffsetConfig]
 * (`effectivePositionMs = player.currentPosition - appliedOffsetMs`).
 */
object LrcParser {
  /** Text cap applied to LRC/plain input; see [LyricsUtils.truncateLyricsText]. */
  const val MAX_TEXT_CHARS: Int = LyricsUtils.MAX_LRC_TEXT_CHARS

  private const val MAX_SERIALIZED_LINES = 5_000

  /** Parses LRC/eLRC (or plain) text. Never throws on malformed input. */
  fun parse(
    text: String?,
    sourceType: LyricsSourceType = LyricsSourceType.LOCAL,
  ): Lyrics =
    try {
      LyricsUtils.parseLyrics(text, sourceType)
    } catch (_: Exception) {
      Lyrics(plain = emptyList(), synced = emptyList(), sourceType = sourceType)
    }

  /** [parse] on a background dispatcher; cancellation propagates, other failures degrade. */
  suspend fun parseAsync(
    text: String?,
    sourceType: LyricsSourceType = LyricsSourceType.LOCAL,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
  ): Lyrics =
    withContext(dispatcher) {
      try {
        LyricsUtils.parseLyrics(text, sourceType)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        Lyrics(plain = emptyList(), synced = emptyList(), sourceType = sourceType)
      }
    }

  /**
   * Serialises back to LRC, or enhanced LRC with `<mm:ss.xx>` word
   * tags when a line carries real (non-estimated) word timings.
   * Estimated words are not written: they are the app's guess, and
   * exporting them would launder a guess into a source timestamp.
   * Lines are sorted, stamps clamped non-negative, output bounded.
   * Round-trips through [parse].
   */
  fun serialize(lyrics: Lyrics): String {
    val synced = lyrics.synced.orEmpty()
    if (synced.isEmpty()) {
      return lyrics.plain
        .orEmpty()
        .take(MAX_SERIALIZED_LINES)
        .joinToString("\n") { it.replace('\n', ' ').trim() }
    }
    return synced
      .filter { it.line.isNotBlank() }
      .sortedBy { it.time }
      .take(MAX_SERIALIZED_LINES)
      .joinToString("\n") { line -> serializeLine(line) }
  }

  private fun serializeLine(line: LyricLine): String {
    val stamp = "[${formatStamp(line.time)}]"
    val text = line.line.replace('\n', ' ').trim()
    if (text.isEmpty()) return stamp
    val realWords =
      LyricsUtils.withValidWordTimings(line).words
        .orEmpty()
        .filter { !it.estimated && it.word.isNotBlank() }
    if (realWords.isEmpty()) return "$stamp$text"
    val body =
      realWords
        .mapIndexed { index, word ->
          val separator = if (index > 0 && word.startsNewWord) " " else ""
          "$separator<${formatStamp(word.time)}>${word.word.trim()}"
        }.joinToString(separator = "")
        .trim()
    return "$stamp$body"
  }

  /** `mm:ss.xx`; minutes grow past 99 for very long tracks instead of wrapping. */
  private fun formatStamp(timeMs: Int): String {
    val clamped = timeMs.coerceAtLeast(0)
    return String.format(
      Locale.ROOT,
      "%02d:%02d.%02d",
      clamped / 60_000,
      clamped / 1000 % 60,
      clamped % 1000 / 10,
    )
  }

  /**
   * Index of the line active at [playerPositionMs] under [offset]
   * (binary search over the sorted stamps), or -1 before the first.
   */
  fun activeLineIndex(
    lines: List<LyricLine>,
    playerPositionMs: Long,
    offset: OffsetConfig = OffsetConfig(),
  ): Int = lines.activeIndexAt(offset.effectivePositionMs(playerPositionMs))
}
