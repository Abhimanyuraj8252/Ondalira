// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncManagerTest {
  private fun syncedLyrics() =
    Lyrics(
      synced =
        listOf(
          SyncedLine(time = 1_000, line = "first"),
          SyncedLine(time = 5_000, line = "second"),
          SyncedLine(time = 9_000, line = "third"),
        ),
    )

  private val track =
    LyricsTrackRef(
      mediaUri = "/music/song.mp3",
      title = "Song",
      artist = "Artist",
      durationSeconds = 200,
    )

  // ---- Duration gate (L2) ----

  @Test
  fun durationWithinToleranceAutoAccepts() {
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(200, 200.0))
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(200, 202.5))
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(200, 197.5))
  }

  @Test
  fun durationBeyondToleranceIsMismatch() {
    assertEquals(DurationVerdict.DURATION_MISMATCH, LyricsSyncMath.durationVerdict(200, 202.6))
    assertEquals(DurationVerdict.DURATION_MISMATCH, LyricsSyncMath.durationVerdict(200, 180.0))
    assertEquals(DurationVerdict.DURATION_MISMATCH, LyricsSyncMath.durationVerdict(200, 260.0))
  }

  @Test
  fun unknownDurationNeverBlocks() {
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(0, 999.0))
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(200, null))
    assertEquals(DurationVerdict.AUTO_ACCEPT, LyricsSyncMath.durationVerdict(200, 0.0))
  }

  @Test
  fun mismatchCandidateCarriesBadge() {
    val candidate =
      LyricsCandidate(
        source = LyricsSyncSource.LRCLIB,
        lyrics = syncedLyrics(),
        candidateDurationSeconds = 240.0,
      )
    val badges = candidate.badges(trackDurationSeconds = 200)
    assertTrue(LyricsSyncBadge.DURATION_MISMATCH in badges)
    assertTrue(LyricsSyncBadge.LINE_SYNCED in badges)
    assertFalse(LyricsSyncBadge.DURATION_MATCH in badges)
  }

  // ---- Offset math (L4) ----

  @Test
  fun syncFromHereShiftIsPositionMinusOriginalStamp() {
    assertEquals(2_000L, LyricsSyncMath.syncFromHereShiftMs(12_000, 10_000))
    assertEquals(-3_000L, LyricsSyncMath.syncFromHereShiftMs(7_000, 10_000))
    assertEquals(0L, LyricsSyncMath.syncFromHereShiftMs(10_000, 10_000))
  }

  @Test
  fun storedOffsetNegatesTheShift() {
    // Line stamped 10s is sung at 12s: stamps shift +2s later, so the
    // stored highlight offset (position + offset) is -2s.
    assertEquals(-2_000, LyricsSyncMath.syncFromHereStoredOffsetMs(12_000, 10_000))
    // Line stamped 10s is sung at 7s: lyrics run ahead, offset +3s lights them earlier.
    assertEquals(3_000, LyricsSyncMath.syncFromHereStoredOffsetMs(7_000, 10_000))
  }

  @Test
  fun storedOffsetClampsToTenSeconds() {
    assertEquals(-10_000, LyricsSyncMath.syncFromHereStoredOffsetMs(60_000, 10_000))
    assertEquals(10_000, LyricsSyncMath.syncFromHereStoredOffsetMs(0, 60_000))
  }

  @Test
  fun tapStampIsExactUnlessLatencyCompensationIsOn() {
    assertEquals(12_345L, LyricsSyncMath.tapStampMs(12_345, latencyCompensation = false))
    assertEquals(12_145L, LyricsSyncMath.tapStampMs(12_345, latencyCompensation = true))
    assertEquals(0L, LyricsSyncMath.tapStampMs(100, latencyCompensation = true))
  }

  @Test
  fun sliderRoundTripsInTenMillisecondSteps() {
    assertEquals(0, LyricsSyncMath.offsetMsForSliderValue(0f))
    assertEquals(500, LyricsSyncMath.offsetMsForSliderValue(504f))
    assertEquals(-1_230, LyricsSyncMath.offsetMsForSliderValue(-1_234f))
    assertEquals(2_000f, LyricsSyncMath.sliderValueForOffsetMs(9_999))
    assertEquals(-2_000f, LyricsSyncMath.sliderValueForOffsetMs(-9_999))
  }

  // ---- Monotonic position ----

  @Test
  fun positionNeverJittersBackwardsWhilePlaying() {
    val tracker = MonotonicPositionTracker()
    assertEquals(10_000L, tracker.onSample(10_000))
    assertEquals(10_000L, tracker.onSample(9_980))
    assertEquals(10_400L, tracker.onSample(10_400))
  }

  @Test
  fun seekAndSpeedChangeRebaseline() {
    val tracker = MonotonicPositionTracker()
    tracker.onSample(60_000)
    // A large backward jump is a seek, not jitter.
    assertEquals(5_000L, tracker.onSample(5_000))
    tracker.onSample(6_000)
    // Speed change re-baselines so the active line recomputes at once.
    assertEquals(5_900L, tracker.onSample(5_900, speed = 1.5f))
    // Explicit seeking flag too.
    assertEquals(1_000L, tracker.onSample(1_000, speed = 1.5f, seeking = true))
  }

  // ---- Resolve layers ----

  @Test
  fun plainEmbeddedIsKeptNotDiscarded() =
    runBlocking {
      val plain =
        LyricsCandidate(
          source = LyricsSyncSource.UNSYNCED_EMBEDDED,
          lyrics = Lyrics(plain = listOf("one", "two")),
        )
      val resolution = LyricsSyncManager().resolve(track, local = listOf(plain), online = emptyList())
      assertEquals(plain, resolution.autoApplied)
    }

  @Test
  fun durationMismatchOnlineIsNeverAutoApplied() =
    runBlocking {
      val mismatch =
        LyricsCandidate(
          source = LyricsSyncSource.LRCLIB,
          lyrics = syncedLyrics(),
          candidateDurationSeconds = 240.0,
        )
      val resolution = LyricsSyncManager().resolve(track, local = emptyList(), online = listOf(mismatch))
      assertNull(resolution.autoApplied)
      // Still offered for the comparison sheet, badged.
      assertEquals(listOf(mismatch), resolution.candidates)
    }

  @Test
  fun durationMatchedOnlineAutoAppliesOverPlainEmbedded() =
    runBlocking {
      val plain =
        LyricsCandidate(
          source = LyricsSyncSource.UNSYNCED_EMBEDDED,
          lyrics = Lyrics(plain = listOf("one", "two")),
        )
      val matched =
        LyricsCandidate(
          source = LyricsSyncSource.LRCLIB,
          lyrics = syncedLyrics(),
          candidateDurationSeconds = 201.0,
        )
      val resolution = LyricsSyncManager().resolve(track, local = listOf(plain), online = listOf(matched))
      assertEquals(matched, resolution.autoApplied)
    }

  @Test
  fun syncedLocalBeatsOnline() =
    runBlocking {
      val local =
        LyricsCandidate(source = LyricsSyncSource.EMBEDDED_SYNCED, lyrics = syncedLyrics())
      val online =
        LyricsCandidate(
          source = LyricsSyncSource.LRCLIB,
          lyrics = syncedLyrics(),
          candidateDurationSeconds = 200.0,
        )
      val resolution = LyricsSyncManager().resolve(track, local = listOf(local), online = listOf(online))
      assertEquals(local, resolution.autoApplied)
    }

  // ---- Cache key ----

  @Test
  fun cacheKeyIsStableAndDurationAware() {
    assertEquals(LyricsCacheKey.of(track), LyricsCacheKey.of(track.copy()))
    assertNotEquals(
      LyricsCacheKey.of(track),
      LyricsCacheKey.of(track.copy(durationSeconds = 240)),
    )
    assertFalse(LyricsCacheKey.of(track).contains("song.mp3"))
  }

  @Test
  fun estimatedLocalNeverBeatsSyncedOnline() =
    runBlocking {
      val estimated =
        LyricsCandidate(
          source = LyricsSyncSource.ESTIMATED,
          lyrics = syncedLyrics().copy(estimatedTiming = true),
        )
      val online =
        LyricsCandidate(
          source = LyricsSyncSource.ONLINE,
          lyrics = syncedLyrics(),
          candidateDurationSeconds = 200.0,
        )
      val resolution =
        LyricsSyncManager().resolve(track, local = listOf(estimated), online = listOf(online))
      assertEquals(online, resolution.autoApplied)
    }

  @Test
  fun rememberedEstimatedSourceNeverBeatsSyncedCandidate() =
    runBlocking {
      val estimated =
        LyricsCandidate(
          source = LyricsSyncSource.ESTIMATED,
          lyrics = syncedLyrics().copy(estimatedTiming = true),
        )
      val online =
        LyricsCandidate(
          source = LyricsSyncSource.ONLINE,
          lyrics = syncedLyrics(),
          candidateDurationSeconds = 200.0,
        )
      val cache =
        object : LyricsSyncCache {
          override suspend fun read(track: LyricsTrackRef): LyricsCandidate? = null

          override suspend fun rememberedChoice(
            track: LyricsTrackRef,
          ): Pair<LyricsSyncSource, Int> = LyricsSyncSource.ESTIMATED to 0

          override suspend fun write(
            track: LyricsTrackRef,
            candidate: LyricsCandidate,
            offsetMs: Int,
          ) = Unit
        }
      val resolution =
        LyricsSyncManager(cache = cache)
          .resolve(track, local = listOf(estimated), online = listOf(online))
      assertEquals(online, resolution.autoApplied)
    }

  @Test
  fun estimatedStandsOnlyWhenNothingSyncedExists() =
    runBlocking {
      val estimated =
        LyricsCandidate(
          source = LyricsSyncSource.ESTIMATED,
          lyrics = syncedLyrics().copy(estimatedTiming = true),
        )
      val resolution =
        LyricsSyncManager().resolve(track, local = listOf(estimated), online = emptyList())
      assertEquals(estimated, resolution.autoApplied)
    }
}
