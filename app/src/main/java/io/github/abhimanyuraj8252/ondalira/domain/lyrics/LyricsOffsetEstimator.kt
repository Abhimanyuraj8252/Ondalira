/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.domain.lyrics

import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * One measured constant timing error between synced lyric stamps and the
 * singing itself.
 *
 * Sign convention — read this before using [offsetMs] anywhere:
 * [offsetMs] is the core-engine convention ([OffsetConfig]): **positive
 * means the singing is heard that much later than the stamps say** (the
 * highlight runs ahead of the voice), so the correction delays the
 * highlight: `effectivePosition = position - offsetMs`. The legacy
 * per-song store (`LyricsSyncOffsetStore`, `targetTime = position +
 * offset`) uses the opposite sign; [storedOffsetMs] is that conversion,
 * already negated and clamped to the store's ±10 s. Passing [offsetMs]
 * itself to the store would double the error instead of fixing it.
 */
data class LyricsOffsetEstimate(
  /** Singing delay vs the stamps, core convention (see class doc). */
  val offsetMs: Int,
  /** 0..1; combines peak strength, sharpness, alias ratio and matched lines. */
  val confidence: Double,
  /** Lines whose shifted start lands on a real onset. */
  val matchedLineCount: Int,
  /** Timed lines that took part in the measurement. */
  val usableLineCount: Int,
  /** Weighted mean centred novelty at the peak; near zero means no real lock. */
  val peakScore: Double,
  /** Best score away from the peak, as a fraction of the peak (alias risk). */
  val secondPeakRatio: Double,
  /**
   * True when a sloped timing model (start-of-song delay vs end-of-song
   * delay) explains the audio far better than any constant: a different
   * edit or a drifting source. A constant offset must not be applied then.
   */
  val driftDetected: Boolean,
  /** Drift slope in ms per minute when [driftDetected], else 0. */
  val driftMsPerMinute: Double,
  /** Estimated singing delay near the first lines (slope model), ms. */
  val firstHalfDelayMs: Int,
  /** Estimated singing delay near the last lines (slope model), ms. */
  val secondHalfDelayMs: Int,
) {
  /** Alias for [offsetMs] that says the direction out loud. */
  val singingDelayMs: Int get() = offsetMs

  /** The same correction in the legacy store sign (positive = lines earlier), ±10 s. */
  val storedOffsetMs: Int get() = (-offsetMs).coerceIn(-MAX_STORED_OFFSET_MS, MAX_STORED_OFFSET_MS)

  /** The same correction as a core [OffsetConfig]. */
  val offsetConfig: OffsetConfig get() = OffsetConfig.of(offsetMs)

  companion object {
    const val MAX_STORED_OFFSET_MS = 10_000
  }
}

/** What Auto Sync may do with one measurement. Nothing here applies silently. */
enum class LyricsAutoSyncDecision {
  /** Confident, at least [LyricsAutoSyncGate.MIN_APPLY_MS] off: apply the offset. */
  APPLY,

  /** Confident and already within tolerance: change nothing, say so. */
  ALREADY_IN_SYNC,

  /** The audio did not give a trustworthy lock: change nothing, say so. */
  LOW_CONFIDENCE,

  /** Timing drifts across the song: a constant offset would fix one half and break the other. */
  DRIFT,

  /** The user already dialled in an offset by hand: never overwrite it automatically. */
  MANUAL_OFFSET_KEPT,

  /** Too few timed lines / no usable envelope to measure at all. */
  INSUFFICIENT_DATA,
}

/**
 * The confidence gate between measuring and applying. A perfect song
 * ("already in sync") and a song the estimator cannot read both end with
 * the previous timing untouched — Auto Sync only ever moves lyrics when
 * the measurement is strong and the error is worth moving for.
 */
object LyricsAutoSyncGate {
  /** Below this measured error the lyrics are left exactly as they are. */
  const val MIN_APPLY_MS = 300

  const val CONFIDENCE_THRESHOLD = 0.52

  /** A peak this weak is background texture, not a vocal lock, whatever the blend says. */
  const val MIN_PEAK_SCORE = 0.14

  /** An alias peak this close to the winner makes the winner a coin toss. */
  const val MAX_SECOND_PEAK_RATIO = 0.85

  const val MIN_MATCHED_LINES = 8

  fun decide(
    estimate: LyricsOffsetEstimate?,
    hasManualOffset: Boolean,
  ): LyricsAutoSyncDecision {
    if (hasManualOffset) return LyricsAutoSyncDecision.MANUAL_OFFSET_KEPT
    if (estimate == null) return LyricsAutoSyncDecision.INSUFFICIENT_DATA
    if (estimate.driftDetected) return LyricsAutoSyncDecision.DRIFT
    val trustworthy =
      estimate.confidence >= CONFIDENCE_THRESHOLD &&
        estimate.peakScore >= MIN_PEAK_SCORE &&
        estimate.secondPeakRatio <= MAX_SECOND_PEAK_RATIO &&
        estimate.matchedLineCount >= MIN_MATCHED_LINES
    if (!trustworthy) return LyricsAutoSyncDecision.LOW_CONFIDENCE
    return if (abs(estimate.offsetMs) < MIN_APPLY_MS) {
      LyricsAutoSyncDecision.ALREADY_IN_SYNC
    } else {
      LyricsAutoSyncDecision.APPLY
    }
  }
}

/**
 * Phase A Auto Sync measurement: no model, no network, pure Kotlin.
 *
 * The line-onset train (each timed line start, weighted up when it
 * follows a silence — a voice entering after a pause is the clearest
 * landmark in the mix) is cross-correlated against the vocal-band onset
 * novelty envelope from `LyricsAudioEnvelope` over ±10 s in one-frame
 * (50 ms) steps, with parabolic interpolation of the peak for sub-frame
 * resolution. Confidence blends the peak's strength, its sharpness, the
 * best alias peak away from it, a robust z-score over all lags, and how
 * many lines actually land on onsets. A second grid search fits a sloped
 * delay (first half vs second half); when the slope model wins by a wide
 * margin the song is drifting and no constant offset is offered.
 *
 * Honest ceiling: this aligns line starts to vocal energy, it does not
 * hear words. Dense mixes can fail the confidence gate — that is the
 * gate working, not a bug — and the result is a line-level correction,
 * never a word-level one.
 */
object LyricsOffsetEstimator {
  const val MAX_SEARCH_MS = 10_000
  const val MIN_LINES = 8

  private const val MAX_LINES = 400
  private const val MAX_FRAMES = 20_000
  private const val MIN_FRAMES = 200
  private const val DEDUPE_MS = 120L
  private const val MATCH_THRESHOLD = 0.35
  private const val ALIAS_EXCLUSION_MS = 600
  private const val SLOPE_STEP_MS = 250
  private const val MAX_SLOPE_MS = 3_000
  private const val MIN_DRIFT_MS = 800
  private const val MIN_SLOPE_SCORE = 0.22

  /**
   * Measures the singing delay of [lines] against [novelty] (one onset
   * value per [frameMs], starting at time zero). Null when there is too
   * little to measure: fewer than [MIN_LINES] usable timed lines, an
   * envelope under ~10 s, or a silent/flat envelope.
   */
  fun estimate(
    novelty: FloatArray,
    frameMs: Long,
    lines: List<SyncedLine>,
  ): LyricsOffsetEstimate? {
    if (frameMs !in 10L..200L) return null
    val frames = minOf(novelty.size, MAX_FRAMES)
    if (frames < MIN_FRAMES) return null

    val stamps = usableStamps(lines) ?: return null
    val weights = lineWeights(stamps)
    val totalWeight = weights.sum()

    // Robust normalisation: the 95th percentile is "a clear vocal onset"
    // for this song, whatever its absolute loudness; clipping keeps one
    // crash cymbal from owning the scale.
    val sorted = FloatArray(frames) { novelty[it].sanitised() }.apply { sort() }
    val scale = sorted[(frames * 95 / 100).coerceIn(0, frames - 1)]
    if (scale <= 0f) return null
    val norm = DoubleArray(frames) { (novelty[it].sanitised() / scale).toDouble().coerceAtMost(1.2) }
    // One frame of shoulders: an onset straddling a frame boundary still
    // scores at both neighbouring lags, which is what makes the
    // parabolic peak interpolation meaningful.
    val smooth =
      DoubleArray(frames) { i ->
        var best = norm[i]
        if (i > 0) best = maxOf(best, 0.55 * norm[i - 1])
        if (i + 1 < frames) best = maxOf(best, 0.55 * norm[i + 1])
        best
      }
    val mean = smooth.average()
    val centred = DoubleArray(frames) { smooth[it] - mean }

    fun scoreAt(
      lagMs: Long,
      slopeMs: Int = 0,
      midMs: Double = 0.0,
      spanMs: Double = 1.0,
    ): Double {
      var weighted = 0.0
      var covered = 0.0
      for (i in stamps.indices) {
        val drift = if (slopeMs == 0) 0.0 else slopeMs * (stamps[i] - midMs) / spanMs
        val index = ((stamps[i] + lagMs + drift) / frameMs.toDouble()).roundToInt()
        if (index in 0 until frames) {
          weighted += weights[i] * centred[index]
          covered += weights[i]
        }
      }
      if (covered <= 0.0) return Double.NEGATIVE_INFINITY
      // Mild coverage penalty: a lag that pushes half the song outside
      // the envelope must not win on the strength of the remaining half.
      return (weighted / covered) * (0.35 + 0.65 * covered / totalWeight)
    }

    val stepMs = frameMs.toInt()
    val lags = (-MAX_SEARCH_MS..MAX_SEARCH_MS step stepMs).toList()
    val scores = DoubleArray(lags.size) { scoreAt(lags[it].toLong()) }
    var peakIndex = 0
    for (i in scores.indices) if (scores[i] > scores[peakIndex]) peakIndex = i
    val peakScore = scores[peakIndex]
    val peakLagMs = lags[peakIndex]

    // Parabolic sub-frame refinement of the peak.
    var refinedLagMs = peakLagMs.toDouble()
    if (peakIndex in 1 until scores.lastIndex) {
      val left = scores[peakIndex - 1]
      val right = scores[peakIndex + 1]
      val denominator = left - 2.0 * peakScore + right
      if (denominator != 0.0) {
        val delta = (0.5 * (left - right) / denominator).coerceIn(-1.0, 1.0)
        refinedLagMs += delta * stepMs
      }
    }

    var secondPeak = Double.NEGATIVE_INFINITY
    for (i in lags.indices) {
      if (abs(lags[i] - peakLagMs) >= ALIAS_EXCLUSION_MS && scores[i] > secondPeak) {
        secondPeak = scores[i]
      }
    }
    val secondPeakRatio = if (peakScore > 0.0) secondPeak / peakScore else 1.0

    var matched = 0
    var matchedWeight = 0.0
    var coveredWeight = 0.0
    for (i in stamps.indices) {
      val index = ((stamps[i] + peakLagMs) / frameMs.toDouble()).roundToInt()
      if (index in 0 until frames) {
        coveredWeight += weights[i]
        if (smooth[index] >= MATCH_THRESHOLD) {
          matched++
          matchedWeight += weights[i]
        }
      }
    }
    val matchedFraction = if (coveredWeight > 0.0) matchedWeight / coveredWeight else 0.0

    val median = median(scores)
    val mad = median(DoubleArray(scores.size) { abs(scores[it] - median) })
    val zScore = (peakScore - median) / (1.4826 * mad + 1e-9)

    val sideScores =
      listOf(peakLagMs - 300, peakLagMs + 300)
        .filter { it in -MAX_SEARCH_MS..MAX_SEARCH_MS }
        .map { scoreAt(it.toLong()) }
    val sharpness =
      if (peakScore > 0.0 && sideScores.isNotEmpty()) {
        (peakScore - sideScores.average()) / peakScore
      } else {
        0.0
      }

    fun unit(value: Double): Double = value.coerceIn(0.0, 1.0)
    var confidence =
      0.32 * unit(matchedFraction) +
        0.28 * unit(peakScore / 0.32) +
        0.15 * unit(1.15 - secondPeakRatio) +
        0.15 * unit(zScore / 7.0) +
        0.10 * unit(sharpness / 0.5)
    // A peak pinned to the search edge is probably a larger error (or an
    // alias) outside the window; never trust it at face value.
    if (abs(peakLagMs) >= MAX_SEARCH_MS - stepMs * 5) confidence *= 0.3

    // Drift: fit delay(t) = a + b*u over the line span (u in -0.5..0.5,
    // so b is the total delay change from first line to last). The
    // constant model is b = 0; drift is only claimed when a sloped model
    // is both strong in absolute terms and far better than the constant.
    val midMs = (stamps.first() + stamps.last()) / 2.0
    val spanMs = maxOf(1L, stamps.last() - stamps.first()).toDouble()
    var bestSlopeMs = 0
    var bestSlopeScore = peakScore
    var bestSlopeBaseMs = peakLagMs
    var slope = -MAX_SLOPE_MS
    while (slope <= MAX_SLOPE_MS) {
      if (slope != 0) {
        for (lag in lags) {
          val score = scoreAt(lag.toLong(), slopeMs = slope, midMs = midMs, spanMs = spanMs)
          if (score > bestSlopeScore) {
            bestSlopeScore = score
            bestSlopeMs = slope
            bestSlopeBaseMs = lag
          }
        }
      }
      slope += SLOPE_STEP_MS
    }
    val driftDetected =
      abs(bestSlopeMs) >= MIN_DRIFT_MS &&
        bestSlopeScore >= MIN_SLOPE_SCORE &&
        bestSlopeScore >= peakScore * 1.35 + 0.05
    val firstHalfDelayMs: Int
    val secondHalfDelayMs: Int
    if (driftDetected) {
      firstHalfDelayMs = bestSlopeBaseMs - bestSlopeMs / 2
      secondHalfDelayMs = bestSlopeBaseMs + bestSlopeMs / 2
    } else {
      firstHalfDelayMs = refinedLagMs.roundToInt()
      secondHalfDelayMs = refinedLagMs.roundToInt()
    }

    return LyricsOffsetEstimate(
      offsetMs = refinedLagMs.roundToLong().toInt().coerceIn(-MAX_SEARCH_MS, MAX_SEARCH_MS),
      confidence = confidence.coerceIn(0.0, 1.0),
      matchedLineCount = matched,
      usableLineCount = stamps.size,
      peakScore = peakScore,
      secondPeakRatio = secondPeakRatio,
      driftDetected = driftDetected,
      driftMsPerMinute = if (driftDetected) bestSlopeMs / (spanMs / 60_000.0) else 0.0,
      firstHalfDelayMs = firstHalfDelayMs,
      secondHalfDelayMs = secondHalfDelayMs,
    )
  }

  /**
   * Timed, non-blank line stamps, sorted and de-duplicated (translation
   * rows sharing the original's stamp would double-count one onset).
   * Very long lyric sets are thinned evenly so both halves of the song
   * still speak in the drift check.
   */
  private fun usableStamps(lines: List<SyncedLine>): List<Long>? {
    val sorted =
      lines
        .filter { it.line.isNotBlank() && it.time >= 0 }
        .map { it.time.toLong() }
        .sorted()
    if (sorted.size < MIN_LINES) return null
    val deduped = ArrayList<Long>(sorted.size)
    for (stamp in sorted) {
      if (deduped.isEmpty() || stamp - deduped.last() > DEDUPE_MS) deduped += stamp
    }
    if (deduped.size < MIN_LINES) return null
    if (deduped.size <= MAX_LINES) return deduped
    val stride = deduped.size.toDouble() / MAX_LINES
    return List(MAX_LINES) { deduped[(it * stride).toInt().coerceAtMost(deduped.lastIndex)] }
      .distinct()
      .takeIf { it.size >= MIN_LINES }
  }

  /**
   * A line entering after a silence is the clearest landmark in the mix,
   * so it votes harder than a line in a dense run where every beat looks
   * like an onset. The first line follows the intro, so it votes hard too.
   */
  private fun lineWeights(stamps: List<Long>): DoubleArray =
    DoubleArray(stamps.size) { i ->
      if (i == 0) {
        2.0
      } else {
        when (val gap = stamps[i] - stamps[i - 1]) {
          in 4_000L..Long.MAX_VALUE -> 2.2
          in 2_500L until 4_000L -> 1.8
          in 1_500L until 2_500L -> 1.4
          in 800L until 1_500L -> 1.1
          else -> 0.7
        }
      }
    }

  private fun Float.sanitised(): Float = if (isFinite() && this > 0f) this else 0f

  private fun median(values: DoubleArray): Double {
    if (values.isEmpty()) return 0.0
    val sorted = values.sortedArray()
    val middle = sorted.size / 2
    return if (sorted.size % 2 == 1) {
      sorted[middle]
    } else {
      (sorted[middle - 1] + sorted[middle]) / 2.0
    }
  }
}
