// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {
  private fun sungLines(text: String) =
    LrcParser.parse(text).synced.orEmpty().filter { it.line.isNotBlank() }

  @Test
  fun malformedStampsAreSkippedNotMisread() {
    val lines =
      sungLines(
        """
        [99:99.00]ninety nine seconds is not a time
        [-00:05.00]negative is not a time
        [00:60.00]sixty seconds is not a time
        [00:10.1234]over-long fraction is not a time
        [00:12.00]the real first line
        [00:20.00]the real second line
        """.trimIndent(),
      )
    assertEquals(listOf(12_000, 20_000), lines.map { it.time })
    assertEquals(listOf("the real first line", "the real second line"), lines.map { it.line })
  }

  @Test
  fun malformedStampBesideAValidOneKeepsTheValidOne() {
    val lines = sungLines("[00:10.00][99:99.00]chorus\n[00:30.00]outro")
    assertEquals(listOf(10_000, 30_000), lines.map { it.time })
    assertEquals(listOf("chorus", "outro"), lines.map { it.line })
  }

  @Test
  fun unsortedLinesComeBackSorted() {
    val lines =
      sungLines(
        """
        [00:30.00]third
        [00:10.00]first
        [00:20.00]second
        """.trimIndent(),
      )
    assertEquals(listOf(10_000, 20_000, 30_000), lines.map { it.time })
    assertEquals(listOf("first", "second", "third"), lines.map { it.line })
  }

  @Test
  fun oversizedInputIsTruncatedNotParsedWhole() {
    val filler =
      (0 until 40_000).joinToString("\n") { index ->
        "[%02d:%02d.00]filler line number %d with some text".format(index / 60, index % 60, index)
      }
    assertTrue(filler.length > LrcParser.MAX_TEXT_CHARS)
    val parsed = LrcParser.parse(filler)
    val lines = parsed.synced.orEmpty().filter { it.line.isNotBlank() }
    // 512 KiB cap + 5,000 line cap: bounded whatever the input claims.
    assertTrue(lines.isNotEmpty())
    assertTrue(lines.size <= 5_000)
    assertTrue(lines.all { it.line.startsWith("filler") })
  }

  @Test
  fun enhancedLrcWordTagsParseWithWordBoundaries() {
    val lines = sungLines("[00:10.00]<00:10.00>Hello <00:10.50>brave <00:11.00>world\n[00:20.00]next")
    val words = lines[0].words.orEmpty().filter { !it.estimated }
    assertEquals(listOf("Hello", "brave", "world"), words.map { it.word })
    assertEquals(listOf(10_000, 10_500, 11_000), words.map { it.time })
    assertEquals(listOf(true, true, true), words.map { it.startsNewWord })
  }

  @Test
  fun syllableTagsStayGlued() {
    val lines = sungLines("[00:10.00]<00:10.00>Hel<00:10.30>lo <00:10.60>world\n[00:20.00]next")
    val words = lines[0].words.orEmpty().filter { !it.estimated }
    assertEquals(listOf("Hel", "lo", "world"), words.map { it.word })
    assertEquals(listOf(true, false, true), words.map { it.startsNewWord })
  }

  @Test
  fun malformedWordTagFallsBackToLineSync() {
    val lines =
      sungLines(
        "[00:10.00]<00:10.00>Hello <99:99.00>world\n[00:20.00]next line here",
      )
    assertEquals("Hello world", lines[0].line)
    // No trusted word timeline survives; only estimated display words may remain.
    assertTrue(lines[0].words.orEmpty().none { !it.estimated })
  }

  @Test
  fun backwardsWordStampsFallBackToLineSync() {
    val lines =
      sungLines(
        "[00:10.00]<00:12.00>Hello <00:11.00>world\n[00:20.00]next line here",
      )
    assertEquals("Hello world", lines[0].line)
    assertTrue(lines[0].words.orEmpty().none { !it.estimated })
  }

  @Test
  fun serializeRoundTripsLineAndWordSync() {
    val original =
      LrcParser.parse(
        "[00:10.00]<00:10.00>Hello <00:10.50>world\n[00:20.00]plain line here",
      )
    val serialized = LrcParser.serialize(original)
    assertTrue(serialized.contains("<00:10.00>Hello <00:10.50>world"))
    val reparsed = sungLines(serialized)
    assertEquals(listOf(10_000, 20_000), reparsed.map { it.time })
    assertEquals(listOf("Hello world", "plain line here"), reparsed.map { it.line })
    val words = reparsed[0].words.orEmpty().filter { !it.estimated }
    assertEquals(listOf("Hello", "world"), words.map { it.word })
    assertEquals(listOf(10_000, 10_500), words.map { it.time })
  }

  @Test
  fun serializeDoesNotExportEstimatedWords() {
    val parsed = LrcParser.parse("[00:10.00]only line sync here\n[00:20.00]second line here")
    val serialized = LrcParser.serialize(parsed)
    assertTrue(!serialized.contains("<00:"))
    assertEquals(
      listOf("[00:10.00]only line sync here", "[00:20.00]second line here"),
      serialized.lines(),
    )
  }

  @Test
  fun activeLineIndexUsesEffectivePosition() {
    val lines = sungLines("[00:10.00]first\n[00:20.00]second\n[00:30.00]third")
    assertEquals(-1, LrcParser.activeLineIndex(lines, 9_999))
    assertEquals(0, LrcParser.activeLineIndex(lines, 10_000))
    assertEquals(1, LrcParser.activeLineIndex(lines, 25_000))
    assertEquals(2, LrcParser.activeLineIndex(lines, 999_000))
    // Positive applied offset = singing heard later, highlight delayed:
    // at 24s with +5s offset the effective position is 19s, still line 0.
    val offset = io.github.abhimanyuraj8252.ondalira.domain.lyrics.OffsetConfig.of(5_000)
    assertEquals(0, LrcParser.activeLineIndex(lines, 24_000, offset))
    assertEquals(1, LrcParser.activeLineIndex(lines, 25_000, offset))
  }
}
