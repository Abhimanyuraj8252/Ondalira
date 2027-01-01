// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsLengthFitTest {
  /** Line-timed lyrics whose last sung line sits at [lastMs]. */
  private fun lineLyrics(lastMs: Int): Lyrics =
    Lyrics(
      synced =
        listOf(
          SyncedLine(time = 0, line = "first"),
          SyncedLine(time = lastMs / 2, line = "middle"),
          SyncedLine(time = lastMs, line = "last"),
        ),
    )

  /** Word-timed lyrics whose last sung line sits at [lastMs]. */
  private fun wordLyrics(lastMs: Int): Lyrics =
    Lyrics(
      synced =
        listOf(0, lastMs / 2, lastMs).map { start ->
          SyncedLine(
            time = start,
            line = "two words",
            words =
              listOf(
                SyncedWord(time = start, word = "two"),
                SyncedWord(time = start + 400, word = "words"),
              ),
          )
        },
    )

  @Test
  fun lastTimestampCoversWordsAndLineEnds() {
    val lyrics =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = 1_000, line = "a", endTime = 2_500),
            SyncedLine(
              time = 3_000,
              line = "b",
              words = listOf(SyncedWord(time = 3_400, word = "b", endTime = 3_900)),
            ),
            SyncedLine(time = 9_000, line = ""),
          ),
      )
    assertEquals(3_900, LyricsLengthFit.lastTimestampMs(lyrics))
    assertNull(LyricsLengthFit.lastTimestampMs(Lyrics(plain = listOf("untimed"))))
  }

  @Test
  fun fitsLengthAcceptsAFullLengthCandidate() {
    assertTrue(LyricsLengthFit.fitsLength(lineLyrics(170_000), 180_000))
    // A last line slightly past the file end is still this recording.
    assertTrue(LyricsLengthFit.fitsLength(lineLyrics(190_000), 180_000))
  }

  @Test
  fun fitsLengthRejectsTimestampsWildlyBeyondDuration() {
    assertFalse(LyricsLengthFit.fitsLength(lineLyrics(200_000), 180_000))
    assertFalse(LyricsLengthFit.fitsLength(lineLyrics(1_800_000), 180_000))
  }

  @Test
  fun fitsLengthLowerBoundIsFiftyFivePercent() {
    // 55% of 180s is 99s: exactly there fits, just under does not.
    assertTrue(LyricsLengthFit.fitsLength(lineLyrics(99_000), 180_000))
    assertFalse(LyricsLengthFit.fitsLength(lineLyrics(98_999), 180_000))
    // A shorter edit ending at half the track is another recording.
    assertFalse(LyricsLengthFit.fitsLength(lineLyrics(90_000), 180_000))
  }

  @Test
  fun fitsLengthRejectsSecondsReadAsMilliseconds() {
    // Timestamps in seconds (10, 90, 180) stored as if they were milliseconds.
    val secondsAsMs =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = 10, line = "first"),
            SyncedLine(time = 90, line = "middle"),
            SyncedLine(time = 180, line = "last"),
          ),
      )
    assertFalse(LyricsLengthFit.fitsLength(secondsAsMs, 180_000))
  }

  @Test
  fun fitsLengthRejectsNegativeTimestamps() {
    val negative =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = -1_000, line = "first"),
            SyncedLine(time = 90_000, line = "middle"),
            SyncedLine(time = 170_000, line = "last"),
          ),
      )
    assertFalse(LyricsLengthFit.fitsLength(negative, 180_000))
  }

  @Test
  fun fitsLengthLeavesPlainUnknownAndShortTracksAlone() {
    assertTrue(LyricsLengthFit.fitsLength(Lyrics(plain = listOf("untimed")), 180_000))
    assertTrue(LyricsLengthFit.fitsLength(lineLyrics(10_000), 0))
    // No lower bound under a minute: an interlude may end its vocals early.
    assertTrue(LyricsLengthFit.fitsLength(lineLyrics(20_000), 50_000))
    // The overrun bound still applies to short tracks.
    assertFalse(LyricsLengthFit.fitsLength(lineLyrics(70_000), 50_000))
    // Degenerate stamps graded PLAIN are effectively plain text.
    val allZero =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = 0, line = "a"),
            SyncedLine(time = 0, line = "b"),
            SyncedLine(time = 0, line = "c"),
          ),
      )
    assertEquals(LyricsTiming.PLAIN, allZero.timing())
    assertTrue(LyricsLengthFit.fitsLength(allZero, 180_000))
  }

  @Test
  fun tiebreakPrefersLastLineClosestToTrackLength() {
    val far = LyricsProvider.LRCLIB to lineLyrics(110_000)
    val close = LyricsProvider.KUGOU to lineLyrics(175_000)
    // Priority order puts LRCLIB first, but its answer ends 70s early.
    assertEquals(close, LyricsLengthFit.selectBest(listOf(far, close), 180_000))
  }

  @Test
  fun tiebreakKeepsProviderPriorityOnNearTies() {
    val first = LyricsProvider.LRCLIB to lineLyrics(170_000)
    val second = LyricsProvider.KUGOU to lineLyrics(172_000)
    // 2s closer is inside the margin, so priority decides.
    assertEquals(first, LyricsLengthFit.selectBest(listOf(first, second), 180_000))
  }

  @Test
  fun timingGradeStillBeatsLengthCloseness() {
    val wordFar = LyricsProvider.LRCLIB to wordLyrics(110_000)
    val lineClose = LyricsProvider.KUGOU to lineLyrics(175_000)
    assertEquals(wordFar, LyricsLengthFit.selectBest(listOf(lineClose, wordFar), 180_000))
  }

  @Test
  fun selectBestSkipsCandidatesThatDoNotFit() {
    val wrongEdit = LyricsProvider.LRCLIB to lineLyrics(80_000)
    val fitting = LyricsProvider.KUGOU to lineLyrics(150_000)
    assertEquals(fitting, LyricsLengthFit.selectBest(listOf(wrongEdit, fitting), 180_000))
    assertNull(LyricsLengthFit.selectBest(listOf(wrongEdit), 180_000))
  }

  @Test
  fun plainCandidatesNeverWinOnLength() {
    val plain = Lyrics(plain = listOf("untimed"))
    assertFalse(
      LyricsLengthFit.isBetterCandidate(
        plain,
        LyricsTiming.PLAIN,
        plain,
        LyricsTiming.PLAIN,
        180_000,
      ),
    )
    assertEquals(Long.MAX_VALUE, LyricsLengthFit.durationDistanceMs(plain, 180_000))
    assertEquals(Long.MAX_VALUE, LyricsLengthFit.durationDistanceMs(lineLyrics(170_000), 0))
  }

  @Test
  fun raceStopsOnlyForAWordTimedAnswerNearTheTrackLength() {
    assertTrue(LyricsLengthFit.isCloseEnoughToStopRace(wordLyrics(170_000), 180_000))
    assertFalse(LyricsLengthFit.isCloseEnoughToStopRace(wordLyrics(110_000), 180_000))
    assertTrue(LyricsLengthFit.isCloseEnoughToStopRace(wordLyrics(110_000), 0))
  }
}
