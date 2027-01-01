// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedWord
import org.junit.Assert.assertEquals
import org.junit.Test

class LyricsActiveIndexTest {
  private val lines =
    listOf(
      SyncedLine(time = 10_000, line = "first"),
      SyncedLine(time = 20_000, line = "second"),
      SyncedLine(time = 30_000, line = "third"),
    )

  @Test
  fun activeLineBoundaries() {
    assertEquals(-1, LyricsUtils.getActiveLineIndex(null, 15_000L))
    assertEquals(-1, LyricsUtils.getActiveLineIndex(emptyList(), 15_000L))
    assertEquals(-1, LyricsUtils.getActiveLineIndex(lines, 9_999L))
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 10_000L))
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 19_999L))
    assertEquals(1, LyricsUtils.getActiveLineIndex(lines, 20_000L))
    assertEquals(2, LyricsUtils.getActiveLineIndex(lines, 999_000L))
  }

  @Test
  fun activeLineDuplicateStampsResolveToLast() {
    val duplicates =
      listOf(
        SyncedLine(time = 10_000, line = "lead"),
        SyncedLine(time = 10_000, line = "backing"),
        SyncedLine(time = 20_000, line = "next"),
      )
    assertEquals(1, LyricsUtils.getActiveLineIndex(duplicates, 10_000L))
    assertEquals(1, LyricsUtils.getActiveLineIndex(duplicates, 19_999L))
  }

  @Test
  fun activeLineInLongSong() {
    val many = (0 until 1_000).map { SyncedLine(time = it * 3_000, line = "line $it") }
    assertEquals(0, LyricsUtils.getActiveLineIndex(many, 0L))
    assertEquals(500, LyricsUtils.getActiveLineIndex(many, 500L * 3_000L + 1_500L))
    assertEquals(999, LyricsUtils.getActiveLineIndex(many, Long.MAX_VALUE / 2))
  }

  @Test
  fun positiveOffsetLightsLineEarlierNegativeLater() {
    // +500 ms: the 10 s line is already active at 9.5 s of media time.
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 9_500L, offsetMs = 500))
    assertEquals(-1, LyricsUtils.getActiveLineIndex(lines, 9_499L, offsetMs = 500))
    // -500 ms: it only lights at 10.5 s.
    assertEquals(-1, LyricsUtils.getActiveLineIndex(lines, 10_499L, offsetMs = -500))
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 10_500L, offsetMs = -500))
  }

  @Test
  fun audioDelaySubtractsFromLyricsPosition() {
    // Audio heard 500 ms behind the media clock: at media 10.5 s the
    // listener hears the 10 s line, and not a moment before.
    assertEquals(-1, LyricsUtils.getActiveLineIndex(lines, 10_499L, audioDelayMs = 500L))
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 10_500L, audioDelayMs = 500L))
    // Negative delay (audio ahead) shifts the other way.
    assertEquals(0, LyricsUtils.getActiveLineIndex(lines, 9_500L, audioDelayMs = -500L))
    // Offset and delay cancel when equal.
    assertEquals(
      LyricsUtils.getActiveLineIndex(lines, 10_000L),
      LyricsUtils.getActiveLineIndex(lines, 10_000L, offsetMs = 500, audioDelayMs = 500L),
    )
  }

  @Test
  fun activeWordBoundariesAndDuplicates() {
    val words =
      listOf(
        SyncedWord(time = 10_000, word = "hello"),
        SyncedWord(time = 10_400, word = "brave"),
        SyncedWord(time = 10_400, word = "new"),
        SyncedWord(time = 11_000, word = "world"),
      )
    assertEquals(-1, LyricsUtils.getActiveWordIndex(null, 10_500L))
    assertEquals(-1, LyricsUtils.getActiveWordIndex(words, 9_999L))
    assertEquals(0, LyricsUtils.getActiveWordIndex(words, 10_000L))
    assertEquals(2, LyricsUtils.getActiveWordIndex(words, 10_400L))
    assertEquals(3, LyricsUtils.getActiveWordIndex(words, 60_000L))
  }

  @Test
  fun activeWordFollowsOffsetAndAudioDelay() {
    val words =
      listOf(
        SyncedWord(time = 10_000, word = "hello"),
        SyncedWord(time = 10_400, word = "world"),
      )
    assertEquals(1, LyricsUtils.getActiveWordIndex(words, 10_300L, offsetMs = 100))
    assertEquals(0, LyricsUtils.getActiveWordIndex(words, 10_899L, audioDelayMs = 500L))
    assertEquals(1, LyricsUtils.getActiveWordIndex(words, 10_900L, audioDelayMs = 500L))
  }

  @Test
  fun audioDelayConversion() {
    assertEquals(0L, LyricsUtils.audioDelayMs(null))
    assertEquals(0L, LyricsUtils.audioDelayMs(Double.NaN))
    assertEquals(0L, LyricsUtils.audioDelayMs(Double.POSITIVE_INFINITY))
    assertEquals(250L, LyricsUtils.audioDelayMs(0.25))
    assertEquals(-500L, LyricsUtils.audioDelayMs(-0.5))
    assertEquals(123L, LyricsUtils.audioDelayMs(0.1234))
  }

  @Test
  fun lyricsPositionAndSeekTargetAreInverses() {
    assertEquals(10_000L, LyricsUtils.lyricsPositionMs(10_500L, syncOffsetMs = 0, audioDelayMs = 500L))
    assertEquals(10_500L, LyricsUtils.lyricsPositionMs(10_000L, syncOffsetMs = 500, audioDelayMs = 0L))
    assertEquals(0L, LyricsUtils.lyricsShiftMs(500, 0.5))
    val media = LyricsUtils.mediaPositionForLyricsMs(30_000L, syncOffsetMs = 200, audioDelayMs = 500L)
    assertEquals(30_300L, media)
    assertEquals(30_000L, LyricsUtils.lyricsPositionMs(media, syncOffsetMs = 200, audioDelayMs = 500L))
  }
}
