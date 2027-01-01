// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class LyricsAlignerTest {
  private val lines =
    listOf(
      "first line of the song",
      "second line follows on",
      "third line keeps going",
      "fourth and final line",
    )

  @Test
  fun proportionalAlignmentIsOrderedAndInsideTheSong() {
    val aligned = LyricsAligner.align(lines, durationMs = 120_000)
    assertEquals(lines, aligned.map { it.line })
    assertTrue(aligned.zipWithNext().all { (a, b) -> b.time > a.time })
    assertTrue(aligned.first().time in 1_000..20_000)
    assertTrue(aligned.last().time < 120_000)
    assertTrue(aligned.all { line -> line.words.orEmpty().all { it.estimated } })
  }

  @Test
  fun onsetPeaksPullLineStartsOntoVocalEntries() {
    // 50 ms frames over 120 s; strong onsets exactly where lines 2..4 start
    // singing, away from their proportional spots.
    val novelty = FloatArray(2_400) { 0.01f }
    val sungStartsMs = listOf(8_000L, 38_000L, 66_000L, 94_000L)
    for (startMs in sungStartsMs) {
      novelty[(startMs / 50).toInt()] = 10f
    }
    val aligned =
      LyricsAligner.align(lines, durationMs = 120_000, novelty = novelty, noveltyFrameMs = 50)
    assertEquals(lines.size, aligned.size)
    aligned.forEachIndexed { index, line ->
      assertTrue(
        "line $index at ${line.time}, expected near ${sungStartsMs[index]}",
        abs(line.time - sungStartsMs[index]) <= 600,
      )
    }
  }

  @Test
  fun tooLittleToAlignReturnsEmpty() {
    assertTrue(LyricsAligner.align(listOf("only one"), 120_000).isEmpty())
    assertTrue(LyricsAligner.align(lines, durationMs = 5_000).isEmpty())
    assertTrue(LyricsAligner.align(emptyList(), 120_000).isEmpty())
  }

  @Test
  fun sectionHeadersAreNotSungLines() {
    val aligned =
      LyricsAligner.align(
        listOf("[Verse]", "line one here", "", "[Chorus]", "line two here"),
        durationMs = 90_000,
      )
    assertEquals(listOf("line one here", "line two here"), aligned.map { it.line })
  }

  @Test
  fun estimatedTimingStillGradesPlainSoRealSyncWins() {
    val aligned = LyricsAligner.align(lines, durationMs = 120_000)
    val lyrics = Lyrics(plain = lines, synced = aligned, estimatedTiming = true)
    assertEquals(LyricsTiming.PLAIN, lyrics.timing())
    assertTrue(lyrics.isValid())
  }

  @Test
  fun blankAndShortLinesDoNotBreakAlignment() {
    val aligned =
      LyricsAligner.align(
        listOf("", "  ", "hi", "", "a much longer line that carries the verse along", "yo", ""),
        durationMs = 60_000,
      )
    assertEquals(listOf("hi", "a much longer line that carries the verse along", "yo"), aligned.map { it.line })
    assertTrue(aligned.zipWithNext().all { (a, b) -> b.time > a.time })
    assertTrue(aligned.all { it.time in 0..60_000 })
    // All-blank and single-short-line inputs stay plain text.
    assertTrue(LyricsAligner.align(listOf("", " ", ""), 60_000).isEmpty())
    assertTrue(LyricsAligner.align(listOf("hi"), 60_000).isEmpty())
  }

  @Test
  fun longerLinesEarnMoreTimeThanShortOnes() {
    val aligned =
      LyricsAligner.align(
        listOf(
          "short",
          "this is a considerably longer lyric line with many more words to sing",
          "short again",
        ),
        durationMs = 90_000,
      )
    assertEquals(3, aligned.size)
    val firstGap = aligned[1].time - aligned[0].time
    val secondGap = aligned[2].time - aligned[1].time
    assertTrue("long line gap $secondGap should exceed short gap $firstGap", secondGap > firstGap)
  }

  @Test
  fun noisyEnvelopeStillProducesMonotonicInDurationStamps() {
    // Deterministic pseudo-noise: onsets everywhere must not reorder lines.
    val novelty = FloatArray(4_800) { index -> ((index * 37) % 11).toFloat() }
    val manyLines = (1..60).map { "line number $it of the song" }
    val aligned = LyricsAligner.align(manyLines, durationMs = 240_000, novelty = novelty, noveltyFrameMs = 50)
    assertEquals(manyLines.size, aligned.size)
    assertTrue(aligned.zipWithNext().all { (a, b) -> b.time > a.time })
    assertTrue(aligned.all { it.time in 0..240_000 })
    assertTrue(aligned.all { line -> (line.endTime ?: line.time) >= line.time })
  }

  @Test
  fun pathologicalInputsAreBoundedNotCrashing() {
    // Thousands of lines: capped, still ordered.
    val huge = (1..5_000).map { "line $it" }
    val aligned = LyricsAligner.align(huge, durationMs = 300_000)
    assertTrue(aligned.size in 2..250)
    assertTrue(aligned.zipWithNext().all { (a, b) -> b.time > a.time })
    // One enormous line: word timings capped.
    val giant = LyricsAligner.align(listOf("word ".repeat(5_000), "second line here"), durationMs = 120_000)
    assertEquals(2, giant.size)
    assertTrue(giant.first().words.orEmpty().size <= 60)
    // Absurd envelope size: ignored, proportional timing stands.
    val absurd =
      LyricsAligner.align(lines, durationMs = 120_000, novelty = FloatArray(500_000) { 1f }, noveltyFrameMs = 50)
    assertEquals(lines.size, absurd.size)
    assertTrue(absurd.zipWithNext().all { (a, b) -> b.time > a.time })
    // Multi-hour duration with a real envelope: grid coarsens, no OOM.
    val longNovelty = FloatArray(28_800) { if (it % 200 == 0) 5f else 0.01f }
    val longSong = LyricsAligner.align(lines, durationMs = 3_600_000, novelty = longNovelty, noveltyFrameMs = 50)
    assertEquals(lines.size, longSong.size)
    assertTrue(longSong.all { it.time in 0..3_600_000 })
  }

  @Test
  fun shiftLinesMovesEveryStampAndStaysMonotonic() {
    val aligned = LyricsAligner.align(lines, durationMs = 120_000)
    val shifted = LyricsAligner.shiftLines(aligned, shiftMs = 2_000, durationMs = 120_000)
    shifted.forEachIndexed { index, line ->
      assertEquals(aligned[index].time + 2_000, line.time)
      assertTrue(line.words.orEmpty().all { it.time >= line.time - 2_000 })
    }
    // A huge negative shift clamps at zero without reordering.
    val clamped = LyricsAligner.shiftLines(aligned, shiftMs = -600_000, durationMs = 120_000)
    assertTrue(clamped.all { it.time >= 0 })
    assertTrue(clamped.zipWithNext().all { (a, b) -> b.time >= a.time })
    // Zero shift is identity.
    assertEquals(aligned, LyricsAligner.shiftLines(aligned, shiftMs = 0, durationMs = 120_000))
  }
}
