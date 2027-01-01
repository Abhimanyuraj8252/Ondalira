/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import kotlin.math.abs

/**
 * Whether timed online lyrics could belong to a file of a given length, and
 * which of several fitting answers to prefer.
 *
 * Pure logic, split out of [LyricsRepository] so the bounds and the race
 * tiebreak are unit-testable. Only online candidates are judged here:
 * embedded tags and user-edited lyrics are the file's own words and are never
 * rejected for length.
 */
internal object LyricsLengthFit {
  /** How far past the end of the file a timed line may sit before the lyrics are another edit. */
  const val LENGTH_OVERRUN_MS = 12_000L

  /**
   * The last sung line of the right recording rarely ends before this share
   * of the track. A candidate ending far earlier is a shorter edit (radio
   * cut, sped-up version) or its timestamps are in the wrong unit — seconds
   * read as milliseconds end a three-minute song inside its first second.
   * 55% stays lenient for a long instrumental outro while still catching
   * both failure shapes.
   */
  const val MIN_LAST_LINE_PERCENT = 55L

  /** Below this length an early last line is plausible (interlude, sting), so no lower bound. */
  const val MIN_DURATION_FOR_LOWER_BOUND_MS = 60_000

  /**
   * A same-grade candidate must end at least this much closer to the track
   * length to displace an earlier (higher-priority) provider's answer, so
   * provider priority still decides near-ties.
   */
  const val TIEBREAK_MARGIN_MS = 3_000L

  /** A word-timed answer ending this close to the track length ends the race immediately. */
  const val RACE_STOP_DISTANCE_MS = 25_000L
  const val RACE_STOP_DISTANCE_PERCENT = 12L

  /** The latest timestamp any sung line, word or line-end carries, or null when untimed. */
  fun lastTimestampMs(lyrics: Lyrics): Int? =
    lyrics.synced
      ?.filter { it.line.isNotBlank() }
      ?.maxOfOrNull { line ->
        maxOf(
          line.time,
          line.endTime ?: 0,
          line.words?.maxOfOrNull { maxOf(it.time, it.endTime ?: 0) } ?: 0,
          line.background?.let { background ->
            maxOf(
              background.time,
              background.endTime ?: 0,
              background.words?.maxOfOrNull { maxOf(it.time, it.endTime ?: 0) } ?: 0,
            )
          } ?: 0,
        )
      }

  private fun firstTimestampMs(lyrics: Lyrics): Int? =
    lyrics.synced
      ?.filter { it.line.isNotBlank() }
      ?.minOfOrNull { line ->
        minOf(line.time, line.words?.minOfOrNull { it.time } ?: line.time)
      }

  /**
   * Untimed lyrics, and files whose length is unknown, always fit. Degenerate
   * timestamps that [Lyrics.timing] already grades [LyricsTiming.PLAIN]
   * (a whole song stamped at a few moments) are effectively plain text, so
   * they fit too — rejecting them would only empty the panel.
   */
  fun fitsLength(
    lyrics: Lyrics,
    durationMs: Int,
  ): Boolean {
    if (durationMs <= 0) return true
    val last = lastTimestampMs(lyrics) ?: return true
    if (lyrics.timing() == LyricsTiming.PLAIN) return true
    if ((firstTimestampMs(lyrics) ?: 0) < 0) return false
    if (last.toLong() > durationMs.toLong() + LENGTH_OVERRUN_MS) return false
    if (durationMs >= MIN_DURATION_FOR_LOWER_BOUND_MS &&
      last.toLong() * 100 < durationMs.toLong() * MIN_LAST_LINE_PERCENT
    ) {
      return false
    }
    return true
  }

  /**
   * How far the candidate's last sung line sits from the end of the track.
   * Untimed lyrics and unknown durations have no measurable distance and sort
   * last, so they never win a tiebreak on length.
   */
  fun durationDistanceMs(
    lyrics: Lyrics,
    durationMs: Int,
  ): Long {
    if (durationMs <= 0) return Long.MAX_VALUE
    val last = lastTimestampMs(lyrics) ?: return Long.MAX_VALUE
    if (lyrics.timing() == LyricsTiming.PLAIN) return Long.MAX_VALUE
    return abs(durationMs.toLong() - last.toLong())
  }

  /**
   * Timing grade first, as before; inside one grade the candidate whose last
   * line lands closest to the track length wins, but only by
   * [TIEBREAK_MARGIN_MS] or more, so the declared provider priority still
   * breaks near-ties. Candidates are expected to have passed [fitsLength].
   */
  fun isBetterCandidate(
    candidate: Lyrics,
    candidateTiming: LyricsTiming,
    winner: Lyrics,
    winnerTiming: LyricsTiming,
    durationMs: Int,
  ): Boolean {
    if (candidateTiming != winnerTiming) return candidateTiming > winnerTiming
    val candidateDistance = durationDistanceMs(candidate, durationMs)
    val winnerDistance = durationDistanceMs(winner, durationMs)
    if (candidateDistance == Long.MAX_VALUE || winnerDistance == Long.MAX_VALUE) return false
    return winnerDistance - candidateDistance >= TIEBREAK_MARGIN_MS
  }

  /**
   * The best of [candidates] (given in provider priority order) that fits:
   * best timing grade, then closest last line to the track length.
   */
  fun selectBest(
    candidates: List<Pair<LyricsProvider, Lyrics>>,
    durationMs: Int,
  ): Pair<LyricsProvider, Lyrics>? {
    var winner: Pair<LyricsProvider, Lyrics>? = null
    var winnerTiming = LyricsTiming.PLAIN
    for ((provider, lyrics) in candidates) {
      if (!fitsLength(lyrics, durationMs)) continue
      val timing = lyrics.timing()
      val current = winner
      if (current == null || isBetterCandidate(lyrics, timing, current.second, winnerTiming, durationMs)) {
        winner = provider to lyrics
        winnerTiming = timing
      }
    }
    return winner
  }

  /**
   * Whether a word-timed race answer is close enough to the track length
   * that waiting for the remaining providers cannot be worth it. A word-timed
   * answer that ends far from the track length (a different edit that still
   * passed [fitsLength]) keeps the race open for a better-fitting one.
   */
  fun isCloseEnoughToStopRace(
    lyrics: Lyrics,
    durationMs: Int,
  ): Boolean {
    if (durationMs <= 0) return true
    val distance = durationDistanceMs(lyrics, durationMs)
    if (distance == Long.MAX_VALUE) return true
    val allowance = maxOf(RACE_STOP_DISTANCE_MS, durationMs.toLong() * RACE_STOP_DISTANCE_PERCENT / 100)
    return distance <= allowance
  }
}
