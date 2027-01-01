// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsImporterTest {
  private fun success(text: String, durationSeconds: Int = 0): LyricsImportOutcome.Success {
    val outcome = LyricsImporter.validate(text, durationSeconds)
    assertTrue("expected Success, was $outcome", outcome is LyricsImportOutcome.Success)
    return outcome as LyricsImportOutcome.Success
  }

  private fun failure(text: String?): LyricsImportFailure {
    val outcome = LyricsImporter.validate(text)
    assertTrue("expected Failure, was $outcome", outcome is LyricsImportOutcome.Failure)
    return (outcome as LyricsImportOutcome.Failure).reason
  }

  // ---- Formats ----

  @Test
  fun lrcImportsWithTimedLineCount() {
    val outcome =
      success(
        """
        [ti:Song]
        [00:01.00]First line
        [00:05.50]Second line
        [00:09.25]Third line
        """.trimIndent(),
      )
    assertEquals(LyricsImportFormat.LRC, outcome.format)
    assertEquals(3, outcome.timedLineCount)
    assertEquals(0, outcome.untimedLineCount)
    assertEquals(9_250, outcome.lastTimestampMs)
    assertEquals(LyricsSourceType.IMPORTED, outcome.lyrics.sourceType)
    assertFalse(outcome.lyrics.areFromRemote)
    assertFalse(outcome.lyrics.estimatedTiming)
    assertTrue(outcome.lyrics.timing() >= LyricsTiming.LINE)
  }

  @Test
  fun elrcWordTagsDetected() {
    val outcome =
      success(
        """
        [00:01.00]<00:01.00>First <00:01.50>line
        [00:05.00]<00:05.00>Second <00:05.50>line
        [00:09.00]<00:09.00>Third <00:09.50>line
        """.trimIndent(),
      )
    assertEquals(LyricsImportFormat.ELRC, outcome.format)
    assertEquals(3, outcome.timedLineCount)
  }

  @Test
  fun plainTimestampedAiOutputNormalised() {
    val outcome =
      success(
        """
        0:01 First line
        0:05.5 Second line
        (0:09) Third line
        00:13 - Fourth line
        """.trimIndent(),
      )
    assertEquals(LyricsImportFormat.PLAIN_TIMESTAMPED, outcome.format)
    assertEquals(4, outcome.timedLineCount)
    val times = outcome.lyrics.synced.orEmpty().map { it.time }
    assertEquals(listOf(1_000, 5_500, 9_000, 13_000), times)
  }

  @Test
  fun codeFencedAiAnswerUnwrapped() {
    val outcome =
      success(
        """
        ```lrc
        [00:01.00]First line
        [00:05.00]Second line
        ```
        """.trimIndent(),
      )
    assertEquals(LyricsImportFormat.LRC, outcome.format)
    assertEquals(2, outcome.timedLineCount)
  }

  @Test
  fun srtCuesImportAsTimestampedText() {
    val outcome =
      success(
        """
        1
        00:00:01,000 --> 00:00:04,000
        First line

        2
        00:00:05,000 --> 00:00:08,000
        Second line
        """.trimIndent(),
      )
    assertEquals(LyricsImportFormat.PLAIN_TIMESTAMPED, outcome.format)
    assertEquals(2, outcome.timedLineCount)
  }

  @Test
  fun mixedUntimedLinesCountedNotFatal() {
    val outcome =
      success(
        """
        Here are the timestamped lyrics:
        [00:01.00]First line
        [00:05.00]Second line
        [00:09.00]Third line
        """.trimIndent(),
      )
    assertEquals(3, outcome.timedLineCount)
    assertEquals(1, outcome.untimedLineCount)
  }

  // ---- Rejections: old lyrics must survive all of these ----

  @Test
  fun emptyRejected() {
    assertEquals(LyricsImportFailure.EMPTY, failure(null))
    assertEquals(LyricsImportFailure.EMPTY, failure("   \n  "))
    assertEquals(LyricsImportFailure.EMPTY, failure("[ti:Only metadata]"))
  }

  @Test
  fun plainLyricsWithoutTimestampsRejected() {
    assertEquals(
      LyricsImportFailure.NO_TIMESTAMPS,
      failure("First line\nSecond line\nThird line"),
    )
  }

  @Test
  fun singleTimedLineRejected() {
    assertEquals(
      LyricsImportFailure.TOO_FEW_TIMED_LINES,
      failure("[00:01.00]Only line\nUntimed rest"),
    )
  }

  @Test
  fun timestampsThatDoNotMoveRejected() {
    assertEquals(
      LyricsImportFailure.TIMESTAMPS_NOT_MOVING,
      failure(
        """
        [00:00.00]First line
        [00:00.00]Second line
        [00:00.00]Third line
        [00:00.00]Fourth line
        """.trimIndent(),
      ),
    )
  }

  @Test
  fun oversizedRejectedBeforeParsing() {
    val huge = "[00:01.00]" + "x".repeat(LyricsImporter.MAX_IMPORT_BYTES)
    assertEquals(LyricsImportFailure.TOO_LARGE, failure(huge))
  }

  @Test
  fun sizeCapBoundaryIsExactForAscii() {
    assertFalse(LyricsImporter.exceedsSizeCap("x".repeat(LyricsImporter.MAX_IMPORT_BYTES)))
    assertTrue(LyricsImporter.exceedsSizeCap("x".repeat(LyricsImporter.MAX_IMPORT_BYTES + 1)))
    assertFalse(LyricsImporter.exceedsSizeCap(""))
  }

  @Test
  fun sizeCapCountsUtf8BytesNotChars() {
    // 'é' is 2 UTF-8 bytes: half the cap in chars sits exactly on it.
    assertFalse(LyricsImporter.exceedsSizeCap("é".repeat(LyricsImporter.MAX_IMPORT_BYTES / 2)))
    assertTrue(
      LyricsImporter.exceedsSizeCap("é".repeat(LyricsImporter.MAX_IMPORT_BYTES / 2 + 1)),
    )
    // Devanagari is 3 UTF-8 bytes per char, an emoji surrogate pair 4.
    assertTrue(LyricsImporter.exceedsSizeCap("अ".repeat(LyricsImporter.MAX_IMPORT_BYTES / 3 + 1)))
    assertFalse(LyricsImporter.exceedsSizeCap("🎵".repeat(LyricsImporter.MAX_IMPORT_BYTES / 4)))
    assertTrue(
      LyricsImporter.exceedsSizeCap("🎵".repeat(LyricsImporter.MAX_IMPORT_BYTES / 4 + 1)),
    )
  }

  @Test
  fun oversizedMultibytePasteRejectedEvenUnderCharCap() {
    // Char count is under the cap but UTF-8 size is over it: the
    // paste guard and validate must both judge by bytes.
    val huge = "[00:01.00]" + "अ".repeat(LyricsImporter.MAX_IMPORT_BYTES / 2)
    assertTrue(huge.length < LyricsImporter.MAX_IMPORT_BYTES)
    assertEquals(LyricsImportFailure.TOO_LARGE, failure(huge))
  }

  @Test
  fun binaryGarbageRejected() {
    val garbage = buildString {
      repeat(200) { append('\u0001').append('\u0002').append("abc") }
    }
    assertEquals(LyricsImportFailure.UNREADABLE, failure(garbage))
  }

  @Test
  fun malformedStampsDoNotImportAsSync() {
    // [99:99.xx] is not a real stamp; the parser drops it, leaving no
    // timed lines rather than leaking the stamp into displayed text.
    val reason = failure("[99:99.99]First\n[88:88.88]Second\n[77:77.77]Third")
    assertTrue(
      reason == LyricsImportFailure.NO_TIMESTAMPS || reason == LyricsImportFailure.EMPTY,
    )
  }

  // ---- Duration warning ----

  @Test
  fun stampsFarBeyondDurationWarnButImport() {
    val outcome =
      success(
        "[00:01.00]First\n[00:05.00]Second\n[09:59.00]Last",
        durationSeconds = 180,
      )
    assertTrue(outcome.beyondDurationWarning)
  }

  @Test
  fun stampsInsideDurationDoNotWarn() {
    val outcome =
      success(
        "[00:01.00]First\n[00:05.00]Second\n[02:59.00]Last",
        durationSeconds = 180,
      )
    assertFalse(outcome.beyondDurationWarning)
  }

  // ---- Export side of the flow ----

  @Test
  fun exportPlainTextStripsTimestamps() {
    val lyrics =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = 1_000, line = "First line"),
            SyncedLine(time = 5_000, line = "Second line"),
          ),
      )
    assertEquals("First line\nSecond line", LyricsImporter.exportPlainText(lyrics))
  }

  @Test
  fun exportPlainTextPrefersPlainLines() {
    val lyrics = Lyrics(plain = listOf("First line", "", "Second line"))
    assertEquals("First line\nSecond line", LyricsImporter.exportPlainText(lyrics))
  }

  @Test
  fun exportedLrcRoundTripsThroughImport() {
    val lyrics =
      Lyrics(
        synced =
          listOf(
            SyncedLine(time = 1_000, line = "First line"),
            SyncedLine(time = 5_500, line = "Second line"),
            SyncedLine(time = 9_250, line = "Third line"),
          ),
      )
    val outcome = success(LyricsImporter.exportLrcText(lyrics))
    assertEquals(3, outcome.timedLineCount)
    assertEquals(9_250, outcome.lastTimestampMs)
  }

  // ---- Per-song persist origin ----

  @Test
  fun savedOriginRoundTripsAndDefaultsToEdited() {
    assertEquals(SavedLyricsOrigin.IMPORTED, SavedLyricsOrigin.fromName("IMPORTED"))
    assertEquals(SavedLyricsOrigin.AUTO_SYNCED, SavedLyricsOrigin.fromName("AUTO_SYNCED"))
    assertEquals(SavedLyricsOrigin.EDITED, SavedLyricsOrigin.fromName("EDITED"))
    // Saves from older builds have no origin field.
    assertEquals(SavedLyricsOrigin.EDITED, SavedLyricsOrigin.fromName(null))
    assertEquals(SavedLyricsOrigin.EDITED, SavedLyricsOrigin.fromName("nonsense"))
  }

  // ---- Banner policy ----

  @Test
  fun bannerShowsForPlainEmbedded() {
    val plain = Lyrics(plain = listOf("First", "Second"))
    assertTrue(LyricsSyncOptionsPolicy.needsSyncOptions(plain, plain, isLoading = false))
  }

  @Test
  fun bannerShowsForEstimatedTiming() {
    val estimated =
      Lyrics(
        synced = listOf(SyncedLine(1_000, "First"), SyncedLine(5_000, "Second")),
        estimatedTiming = true,
      )
    assertTrue(LyricsSyncOptionsPolicy.needsSyncOptions(estimated, estimated, isLoading = false))
  }

  @Test
  fun bannerShowsWhenOnlineSyncedButEmbeddedPlain() {
    // Online sync on screen is not saved for the song yet: the
    // offline gap is exactly what the card closes.
    val plain = Lyrics(plain = listOf("First", "Second"))
    val online =
      Lyrics(
        synced = listOf(SyncedLine(1_000, "First"), SyncedLine(5_000, "Second")),
        sourceType = LyricsSourceType.ONLINE,
      )
    assertTrue(LyricsSyncOptionsPolicy.needsSyncOptions(plain, online, isLoading = false))
  }

  @Test
  fun bannerHiddenForSavedSyncedCopy() {
    val imported =
      Lyrics(
        synced = listOf(SyncedLine(1_000, "First"), SyncedLine(5_000, "Second")),
        sourceType = LyricsSourceType.IMPORTED,
      )
    assertFalse(LyricsSyncOptionsPolicy.needsSyncOptions(imported, imported, isLoading = false))
  }

  @Test
  fun bannerHiddenWhileLoadingOrEmpty() {
    val plain = Lyrics(plain = listOf("First"))
    assertFalse(LyricsSyncOptionsPolicy.needsSyncOptions(plain, plain, isLoading = true))
    assertFalse(LyricsSyncOptionsPolicy.needsSyncOptions(null, null, isLoading = false))
  }
}
