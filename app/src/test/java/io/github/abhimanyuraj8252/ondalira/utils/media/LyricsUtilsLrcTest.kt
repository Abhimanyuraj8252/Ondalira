// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsUtilsLrcTest {
  private fun sungLines(text: String) =
    LyricsUtils.parseLyrics(text, LyricsSourceType.ONLINE).synced.orEmpty().filter { it.line.isNotBlank() }

  @Test
  fun positiveOffsetTagMakesLyricsAppearSooner() {
    val lines =
      sungLines(
        """
        [ti:Song]
        [offset:+500]
        [00:10.00]first
        [00:20.00]second
        """.trimIndent(),
      )
    assertEquals(listOf(9_500, 19_500), lines.map { it.time })
    assertEquals(listOf("first", "second"), lines.map { it.line })
  }

  @Test
  fun negativeOffsetTagMakesLyricsAppearLater() {
    val lines =
      sungLines(
        """
        [offset:-250]
        [00:10.00]first
        [00:20.00]second
        """.trimIndent(),
      )
    assertEquals(listOf(10_250, 20_250), lines.map { it.time })
  }

  @Test
  fun offsetTagWithoutSignAndAfterTheLinesStillApplies() {
    val lines =
      sungLines(
        """
        [00:10.00]first
        [00:20.00]second
        [offset:1000]
        """.trimIndent(),
      )
    assertEquals(listOf(9_000, 19_000), lines.map { it.time })
  }

  @Test
  fun offsetTagShiftsWordTimingsAndClampsAtZero() {
    val lines =
      sungLines(
        """
        [offset:+1500]
        [00:01.00]<00:01.00>Hello <00:01.50>world
        [00:10.00]next
        """.trimIndent(),
      )
    assertEquals(0, lines[0].time)
    val words = lines[0].words.orEmpty().filter { !it.estimated }
    assertEquals(listOf(0, 0), words.map { it.time })
    assertEquals(8_500, lines[1].time)
  }

  @Test
  fun absurdOffsetTagIsClamped() {
    val lines =
      sungLines(
        """
        [offset:-999999]
        [00:10.00]first
        [00:20.00]second
        """.trimIndent(),
      )
    // Clamped to -60s, so each stamp moves 60s later instead of ~1000s.
    assertEquals(listOf(70_000, 80_000), lines.map { it.time })
  }

  @Test
  fun multiTimestampLineBecomesOneEntryPerStamp() {
    val lines =
      sungLines(
        """
        [00:05.00]verse
        [00:10.00][00:20.00]chorus
        [00:30.00]outro
        """.trimIndent(),
      )
    assertEquals(listOf(5_000, 10_000, 20_000, 30_000), lines.map { it.time })
    assertEquals(listOf("verse", "chorus", "chorus", "outro"), lines.map { it.line })
  }

  @Test
  fun multiTimestampRepeatShiftsWordTimings() {
    val lines =
      sungLines(
        """
        [00:10.00][00:20.00]<00:10.00>Hello <00:10.50>world
        [00:30.00]outro
        """.trimIndent(),
      )
    assertEquals(listOf(10_000, 20_000, 30_000), lines.map { it.time })
    val firstWords = lines[0].words.orEmpty().filter { !it.estimated }
    val repeatWords = lines[1].words.orEmpty().filter { !it.estimated }
    assertEquals(listOf(10_000, 10_500), firstWords.map { it.time })
    assertEquals(listOf(20_000, 20_500), repeatWords.map { it.time })
  }

  @Test
  fun multiTimestampAndOffsetTagCombine() {
    val lines =
      sungLines(
        """
        [offset:+500]
        [00:10.00][00:20.00]chorus
        [00:30.00]outro
        """.trimIndent(),
      )
    assertEquals(listOf(9_500, 19_500, 29_500), lines.map { it.time })
  }

  @Test
  fun duplicateSingleStampsStillMergeAsTranslation() {
    val lines =
      sungLines(
        """
        [00:10.00]original
        [00:10.00]translation
        [00:20.00]next
        """.trimIndent(),
      )
    assertEquals(listOf(10_000, 20_000), lines.map { it.time })
    assertEquals("translation", lines[0].translation)
  }

  @Test
  fun wholeSecondAndFractionStampsStillParse() {
    val lines =
      sungLines(
        """
        [00:54]whole
        [01:02.5]tenths
        [01:03.250]millis
        """.trimIndent(),
      )
    assertEquals(listOf(54_000, 62_500, 63_250), lines.map { it.time })
  }

  @Test
  fun plainTextIsUnchangedByOffsetHandling() {
    val parsed = LyricsUtils.parseLyrics("[offset:+500]\njust words\nmore words", LyricsSourceType.ONLINE)
    assertTrue(parsed.synced.isNullOrEmpty())
    assertEquals(listOf("just words", "more words"), parsed.plain)
  }

  @Test
  fun srtEmbeddedInLyricsTagParsesAsSynced() {
    val lines =
      sungLines(
        """
        1
        00:00:01,000 --> 00:00:04,500
        first line

        2
        00:00:05,000 --> 00:00:08,000
        second <i>line</i>
        """.trimIndent(),
      )
    assertEquals(listOf(1_000, 5_000), lines.map { it.time })
    assertEquals(listOf("first line", "second line"), lines.map { it.line })
  }

  @Test
  fun webVttEmbeddedInLyricsTagParsesAsSynced() {
    val lines =
      sungLines(
        """
        WEBVTT

        00:01.500 --> 00:04.000
        first line

        00:05.250 --> 00:08.000
        second line
        """.trimIndent(),
      )
    assertEquals(listOf(1_500, 5_250), lines.map { it.time })
  }

  @Test
  fun bomBeforeFirstTimestampStillParsesSynced() {
    val lines = sungLines("\uFEFF[00:01.00]first\n[00:05.00]second")
    assertEquals(listOf(1_000, 5_000), lines.map { it.time })
    assertEquals(listOf("first", "second"), lines.map { it.line })
  }
}
