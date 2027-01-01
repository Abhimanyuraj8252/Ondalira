// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsPositionClockTest {
  /** Drives [clock] in 16 ms frames; returns every rendered position. */
  private fun drive(
    clock: LyricsPositionClock,
    fromUptimeMs: Long,
    toUptimeMs: Long,
    rawAt: (Long) -> Long,
    state: LyricsClockState = LyricsClockState.PLAYING,
    speed: Float = 1f,
    shiftMs: Long = 0L,
  ): List<Long> {
    val positions = mutableListOf<Long>()
    var t = fromUptimeMs
    while (t <= toUptimeMs) {
      positions += clock.onFrame(t, rawAt(t), state, speed, shiftMs)
      t += 16L
    }
    return positions
  }

  @Test
  fun extrapolatesBetweenPollsFromSampleTimestamp() {
    val clock = LyricsPositionClock(initialRawPositionMs = 20_000L)
    assertEquals(20_000L, clock.onFrame(1_000L, 20_000L, LyricsClockState.PLAYING, 1f, 0L))
    // No new sample for 500 ms of wall time: rendered follows the anchor.
    val positions = drive(clock, 1_016L, 1_500L, rawAt = { 20_000L })
    assertTrue(positions.zipWithNext().all { (a, b) -> b >= a })
    assertTrue("rendered ${positions.last()}", positions.last() in 20_350L..20_500L)
  }

  @Test
  fun extrapolationCapIsWallTimeScaledBySpeed() {
    // 2x: 800 ms wall budget = 1600 media-ms. The old unscaled cap
    // stopped at 800 media-ms and stalled half of every 500 ms poll.
    val fast = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val fastPositions = drive(fast, 0L, 3_000L, rawAt = { 10_000L }, speed = 2f)
    assertTrue("fast ${fastPositions.last()}", fastPositions.last() in 11_400L..11_600L)

    // 0.5x: the same wall budget is only 400 media-ms, so a stalled
    // poll cannot run seconds ahead of the heard audio.
    val slow = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val slowPositions = drive(slow, 0L, 3_000L, rawAt = { 10_000L }, speed = 0.5f)
    assertTrue("slow ${slowPositions.last()}", slowPositions.last() in 10_300L..10_400L)
  }

  @Test
  fun latePollNeverCreepsPastCapAndStaysMonotonic() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val positions = drive(clock, 0L, 3_000L, rawAt = { 10_000L })
    assertTrue(positions.zipWithNext().all { (a, b) -> b >= a })
    assertTrue("rendered ${positions.last()}", positions.last() in 10_700L..10_800L)
  }

  @Test
  fun bufferingFreezesExtrapolationAndSettlesOntoSample() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    // Extrapolate ahead of the last sample, then the cache stalls:
    // `pause` stays false, but the heard audio has stopped at 10_000.
    val playing = drive(clock, 0L, 496L, rawAt = { 10_000L })
    assertTrue(playing.last() > 10_300L)
    val buffering =
      drive(clock, 512L, 2_500L, rawAt = { 10_000L }, state = LyricsClockState.BUFFERING)
    assertTrue(
      "buffering ran ahead: ${buffering.max()}",
      buffering.max() <= playing.last() + 1L,
    )
    assertTrue("settled ${buffering.last()}", buffering.last() in 9_990L..10_010L)
  }

  @Test
  fun resumeAfterBufferingDoesNotSnapBack() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    drive(clock, 0L, 496L, rawAt = { 10_000L })
    drive(clock, 512L, 1_500L, rawAt = { 10_000L }, state = LyricsClockState.BUFFERING)
    // Audio resumes from the frozen sample; polls report it advancing.
    val resumed =
      drive(clock, 1_516L, 3_000L, rawAt = { t -> 10_000L + (t - 1_500L) / 500L * 500L })
    assertTrue(resumed.zipWithNext().all { (a, b) -> b >= a })
    assertTrue("resumed ${resumed.last()}", resumed.last() > 11_000L)
  }

  @Test
  fun seekingSnapsToTargetAndFreezesThere() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    drive(clock, 0L, 496L, rawAt = { 10_000L })
    val seeking =
      drive(clock, 512L, 1_500L, rawAt = { 30_000L }, state = LyricsClockState.SEEKING)
    assertTrue(seeking.all { it == 30_000L })
    val resumed = drive(clock, 1_516L, 2_000L, rawAt = { 30_000L })
    assertTrue(resumed.last() > 30_200L)
  }

  @Test
  fun pausedFollowsRawExactlyIncludingBackwardScrub() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    assertEquals(
      12_000L,
      clock.onFrame(0L, 12_000L, LyricsClockState.PAUSED, 1f, 0L),
    )
    assertEquals(
      5_000L,
      clock.onFrame(16L, 5_000L, LyricsClockState.PAUSED, 1f, 0L),
    )
  }

  @Test
  fun smallOffsetStepSnapsByExactlyTheDelta() {
    // Parallel clocks: the only difference is a +100 ms shift step
    // (lyrics earlier). The old clock swallowed small steps until
    // playback caught up, especially negative ones.
    val plain = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val shifted = LyricsPositionClock(initialRawPositionMs = 10_000L)
    drive(plain, 0L, 496L, rawAt = { 10_000L })
    drive(shifted, 0L, 496L, rawAt = { 10_000L })
    val plainAfter = drive(plain, 512L, 1_000L, rawAt = { 10_500L })
    val shiftedAfter = drive(shifted, 512L, 1_000L, rawAt = { 10_500L }, shiftMs = 100L)
    assertEquals(
      plainAfter.map { it + 100L },
      shiftedAfter,
    )

    val later = LyricsPositionClock(initialRawPositionMs = 10_000L, initialShiftMs = 100L)
    val reference = LyricsPositionClock(initialRawPositionMs = 10_000L, initialShiftMs = 100L)
    drive(later, 0L, 496L, rawAt = { 10_000L }, shiftMs = 100L)
    drive(reference, 0L, 496L, rawAt = { 10_000L }, shiftMs = 100L)
    val laterAfter = drive(later, 512L, 1_000L, rawAt = { 10_500L }, shiftMs = 0L)
    val referenceAfter = drive(reference, 512L, 1_000L, rawAt = { 10_500L }, shiftMs = 100L)
    assertEquals(
      referenceAfter.map { it - 100L },
      laterAfter,
    )
  }

  @Test
  fun backwardAndForwardSeeksSnapWhilePlaying() {
    val clock = LyricsPositionClock(initialRawPositionMs = 20_000L)
    drive(clock, 0L, 496L, rawAt = { 20_000L })
    val back = clock.onFrame(512L, 5_000L, LyricsClockState.PLAYING, 1f, 0L)
    assertTrue("back $back", back in 5_000L..5_100L)
    val forward = clock.onFrame(528L, 40_000L, LyricsClockState.PLAYING, 1f, 0L)
    assertTrue("forward $forward", forward in 40_000L..40_100L)
  }

  @Test
  fun speedChangeContinuesFromRenderedPosition() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val before = drive(clock, 0L, 496L, rawAt = { 10_000L })
    // Speed doubles; the next poll (500 ms later) reports the media
    // position the faster playback actually reached.
    val after = drive(clock, 512L, 1_500L, rawAt = { t -> if (t < 1_000L) 10_000L else 11_500L }, speed = 2f)
    assertTrue("jumped back at speed change", after.first() >= before.last())
    assertTrue(after.zipWithNext().all { (a, b) -> b >= a })
    assertTrue("after ${after.last()}", after.last() > 11_800L)
  }

  @Test
  fun speedsAboveOldClampStillAdvance() {
    val clock = LyricsPositionClock(initialRawPositionMs = 0L)
    val positions = drive(clock, 0L, 496L, rawAt = { 0L }, speed = 16f)
    assertTrue("rendered ${positions.last()}", positions.last() > 4_000L)
  }

  @Test
  fun invalidSpeedFallsBackToNormalRate() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val positions = drive(clock, 0L, 496L, rawAt = { 10_000L }, speed = Float.NaN)
    assertTrue("rendered ${positions.last()}", positions.last() in 10_300L..10_500L)
  }

  @Test
  fun frameTimeGoingBackwardsNeverMovesRenderedBackwards() {
    val clock = LyricsPositionClock(initialRawPositionMs = 10_000L)
    val positions = drive(clock, 1_000L, 1_496L, rawAt = { 10_000L })
    val rewound = clock.onFrame(500L, 10_000L, LyricsClockState.PLAYING, 1f, 0L)
    assertTrue(rewound >= positions.last())
  }
}
