/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedWord
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong

/**
 * Lightweight on-device alignment for plain (untimed) embedded lyrics.
 *
 * No model, no network: a line's sung length is roughly proportional to how
 * much text it carries, so line starts are first spread over the vocal span
 * by text weight. When a vocal-band onset envelope is available (see
 * [LyricsAudioEnvelope]) a small dynamic program then pulls each start onto
 * a nearby energy rise — the moment a voice actually comes in — while
 * staying near its proportional position and strictly in order. That is the
 * honest ceiling without a speech model: line starts land on real vocal
 * onsets when the mix lets them show, and degrade to even proportional
 * timing when it does not. The result is marked estimated by the caller, so
 * it never outranks timings the file or a provider actually supplied.
 *
 * Pure logic, no Android types, so unit tests drive it directly. Cost is
 * trivial on low-end phones: the DP grid is 100 ms steps over one song.
 */
object LyricsAligner {
  /**
   * Bump when the timing algorithm changes enough that saved estimates
   * (see EstimatedLyricsStore) should be recomputed instead of served.
   */
  const val ALIGNER_VERSION = 1

  private const val GRID_MS = 100L
  private const val MIN_LINE_GAP_MS = 600L
  private const val MIN_DURATION_MS = 15_000L
  private const val MAX_LINES = 250

  // Crash/OOM guards for pathological inputs (multi-hour files, megabyte
  // tags): the DP grid and per-line word lists stay bounded no matter
  // what the file claims, degrading to coarser/proportional timing.
  private const val MAX_GRID_CELLS = 12_000
  private const val MAX_NOVELTY_FRAMES = 40_000
  private const val MAX_WEIGHT_LETTERS = 400
  private const val MAX_TIMED_WORDS_PER_LINE = 60

  // How hard an onset peak may pull a line away from its proportional spot.
  // A perfect peak one sigma away roughly breaks even with staying put.
  private const val ONSET_WEIGHT = 1.0
  private const val DISTANCE_WEIGHT = 1.0

  /**
   * Estimated line timings for [plainLines] over [durationMs], or empty when
   * there is too little to align (under two real lines, unknown duration).
   * [novelty] is an onset-strength envelope, one value per [noveltyFrameMs],
   * starting at time zero; pass null for proportional-only timing.
   */
  fun align(
    plainLines: List<String>,
    durationMs: Long,
    novelty: FloatArray? = null,
    noveltyFrameMs: Long = 50L,
  ): List<SyncedLine> {
    if (durationMs < MIN_DURATION_MS) return emptyList()
    // An absurd envelope (wrong units, multi-hour file) is ignored
    // rather than sorted/copied into memory; proportional timing stands.
    val usableNovelty = novelty?.takeIf { it.size in 8..MAX_NOVELTY_FRAMES && noveltyFrameMs > 0 }

    // Section headers ("[Chorus]") and blanks are pacing, not sung lines:
    // blanks still earn a pause in the spread, headers are dropped.
    data class Entry(val text: String, val weight: Double)
    val entries = mutableListOf<Entry>()
    var pendingPause = 0.0
    for (raw in plainLines) {
      val line = raw.trim().trim('\uFEFF', '\u200B').trim()
      when {
        line.isEmpty() -> pendingPause += PAUSE_WEIGHT
        SECTION_HEADER.matches(line) -> Unit
        else -> {
          entries += Entry(line, sungWeight(line) + pendingPause)
          pendingPause = 0.0
        }
      }
      if (entries.size >= MAX_LINES) break
    }
    if (entries.size < 2) return emptyList()

    val (spanStartMs, spanEndMs) = vocalSpan(durationMs, usableNovelty, noveltyFrameMs)
    if (spanEndMs - spanStartMs < entries.size * MIN_LINE_GAP_MS) return emptyList()

    val totalWeight = entries.sumOf { it.weight }.coerceAtLeast(1.0)
    val spanMs = (spanEndMs - spanStartMs).toDouble()
    var cumulative = 0.0
    val idealMs =
      entries.map { entry ->
        val start = spanStartMs + spanMs * cumulative / totalWeight
        cumulative += entry.weight
        start
      }

    val startsMs =
      if (usableNovelty != null) {
        snapToOnsets(idealMs, spanStartMs, spanEndMs, usableNovelty, noveltyFrameMs)
      } else {
        idealMs.map { it.roundToLong() }
      }

    // Enforce order and a minimum gap whatever the snap produced.
    val ordered = LongArray(startsMs.size)
    var floor = 0L
    for (i in startsMs.indices) {
      ordered[i] = startsMs[i].coerceIn(floor, max(floor, durationMs - MIN_LINE_GAP_MS))
      floor = ordered[i] + MIN_LINE_GAP_MS
    }

    return entries.mapIndexed { index, entry ->
      val startMs = ordered[index]
      val nextStartMs = ordered.getOrNull(index + 1) ?: spanEndMs
      val (words, endMs) = estimatedWords(entry.text, startMs, nextStartMs)
      SyncedLine(
        time = startMs.toInt(),
        line = entry.text,
        words = words,
        endTime = endMs.toInt(),
      )
    }
  }

  /** Rough sung length of a line: letters take time, so do word gaps. */
  private fun sungWeight(line: String): Double {
    val letters = line.count { it.isLetterOrDigit() }.coerceIn(1, MAX_WEIGHT_LETTERS)
    val words = line.split(WHITESPACE).count { it.isNotBlank() }.coerceIn(1, MAX_TIMED_WORDS_PER_LINE)
    return letters + words * 2.0
  }

  private const val PAUSE_WEIGHT = 14.0
  private val SECTION_HEADER = Regex("""^[\[(].{0,40}[\])]$""")
  private val WHITESPACE = Regex("""\s+""")

  /**
   * Where singing plausibly happens. With an envelope, the span between the
   * points holding 1.5% and 98.5% of its total onset mass (intros and outros
   * carry little vocal onset); without one, a conservative inner slice.
   */
  private fun vocalSpan(
    durationMs: Long,
    novelty: FloatArray?,
    noveltyFrameMs: Long,
  ): Pair<Long, Long> {
    if (novelty != null && novelty.size >= 8 && noveltyFrameMs > 0) {
      val total = novelty.sumOf { max(0f, it).toDouble() }
      if (total > 0.0) {
        var mass = 0.0
        var startFrame = 0
        var endFrame = novelty.lastIndex
        var startFound = false
        for (i in novelty.indices) {
          mass += max(0f, novelty[i]).toDouble()
          if (!startFound && mass >= total * 0.015) {
            startFrame = i
            startFound = true
          }
          if (mass >= total * 0.985) {
            endFrame = i
            break
          }
        }
        val start = (startFrame * noveltyFrameMs).coerceIn(0L, durationMs)
        val end = ((endFrame + 1) * noveltyFrameMs).coerceIn(start, durationMs)
        // A degenerate envelope (one spike) must not crush the whole song.
        if (end - start >= durationMs / 3) return start to end
      }
    }
    return (durationMs * 0.04).roundToLong() to (durationMs * 0.96).roundToLong()
  }

  /**
   * DP over a 100 ms grid: each line picks a start maximising onset strength
   * minus squared distance from its proportional position, starts strictly
   * increasing by at least [MIN_LINE_GAP_MS]. Prefix maxima keep it linear
   * in lines × grid cells.
   */
  private fun snapToOnsets(
    idealMs: List<Double>,
    spanStartMs: Long,
    spanEndMs: Long,
    novelty: FloatArray,
    noveltyFrameMs: Long,
  ): List<Long> {
    // Coarsen the grid on very long spans so lines x cells (the backs
    // table) stays bounded on low-end phones instead of OOMing.
    val spanMs = (spanEndMs - spanStartMs).coerceAtLeast(1L)
    val gridMs = max(GRID_MS, spanMs / MAX_GRID_CELLS)
    val cells = (spanMs / gridMs).toInt().coerceIn(1, MAX_GRID_CELLS)
    val onset = onsetRewardPerCell(cells, spanStartMs, gridMs, novelty, noveltyFrameMs)
    val sigmaMs = max(2_500.0, spanMs.toDouble() / idealMs.size)
    val minGapCells = (MIN_LINE_GAP_MS / gridMs).toInt().coerceAtLeast(1)
    val unreachable = Double.NEGATIVE_INFINITY

    // score[line][cell], back[line][cell] = best previous cell.
    var previous = DoubleArray(cells) { unreachable }
    val backs = Array(idealMs.size) { IntArray(cells) { -1 } }
    for (line in idealMs.indices) {
      // Prefix maxima of the previous line's scores, lagged by the min gap.
      val prefixBest = DoubleArray(cells) { unreachable }
      val prefixArg = IntArray(cells) { -1 }
      if (line > 0) {
        var best = unreachable
        var bestCell = -1
        for (cell in 0 until cells) {
          val eligible = cell - minGapCells
          if (eligible >= 0 && previous[eligible] > best) {
            best = previous[eligible]
            bestCell = eligible
          }
          prefixBest[cell] = best
          prefixArg[cell] = bestCell
        }
      }
      val current = DoubleArray(cells) { unreachable }
      for (cell in 0 until cells) {
        val cellMs = spanStartMs + cell * gridMs
        val distance = (cellMs - idealMs[line]) / sigmaMs
        // Beyond ~2.5 sigma a peak is some other line's onset; do not chase it.
        if (abs(distance) > 2.5) continue
        val own = ONSET_WEIGHT * onset[cell] - DISTANCE_WEIGHT * distance * distance
        if (line == 0) {
          current[cell] = own
        } else if (prefixBest[cell] != unreachable) {
          current[cell] = prefixBest[cell] + own
          backs[line][cell] = prefixArg[cell]
        }
      }
      previous = current
    }

    var cell = previous.indices.maxByOrNull { previous[it] } ?: return idealMs.map { it.roundToLong() }
    if (previous[cell] == unreachable) return idealMs.map { it.roundToLong() }
    val chosen = LongArray(idealMs.size)
    for (line in idealMs.indices.reversed()) {
      chosen[line] = spanStartMs + cell * gridMs
      cell = backs[line][cell].takeIf { it >= 0 } ?: cell
    }
    return chosen.toList()
  }

  /** Normalised (0..1) strongest onset within ±150 ms of each grid cell. */
  private fun onsetRewardPerCell(
    cells: Int,
    spanStartMs: Long,
    gridMs: Long,
    novelty: FloatArray,
    noveltyFrameMs: Long,
  ): DoubleArray {
    val sorted = novelty.filter { it > 0f }.sorted()
    if (sorted.isEmpty()) return DoubleArray(cells)
    // Robust scale: the 95th percentile of positive frames, so one huge
    // drum hit does not flatten every vocal onset to zero.
    val scale = sorted[min(sorted.lastIndex, (sorted.size * 0.95).toInt())].toDouble()
      .coerceAtLeast(1e-6)
    val windowFrames = max(1, (150L / noveltyFrameMs).toInt())
    return DoubleArray(cells) { cell ->
      val centreFrame = ((spanStartMs + cell * gridMs) / noveltyFrameMs).toInt()
      var peak = 0f
      for (frame in max(0, centreFrame - windowFrames)..min(novelty.lastIndex, centreFrame + windowFrames)) {
        if (novelty[frame] > peak) peak = novelty[frame]
      }
      // Saturating curve: a clear onset counts almost fully, extra loudness
      // beyond it barely matters.
      1.0 - exp(-peak / scale)
    }
  }

  /** Estimated word timings inside one aligned line (same pacing guess as the LRC reader). */
  private fun estimatedWords(
    line: String,
    startMs: Long,
    nextStartMs: Long,
  ): Pair<List<SyncedWord>, Long> {
    val words = WHITESPACE.split(line).filter { it.isNotBlank() }.take(MAX_TIMED_WORDS_PER_LINE)
    if (words.isEmpty()) return emptyList<SyncedWord>() to startMs
    val weights = words.map { word -> word.count { it.isLetterOrDigit() }.coerceAtLeast(1) }
    val totalWeight = weights.sum().coerceAtLeast(1)
    val naturalMs = (totalWeight * 90L + words.size * 120L).coerceIn(1_200L, 6_000L)
    val gapMs = (nextStartMs - startMs).coerceAtLeast(MIN_LINE_GAP_MS)
    val durationMs = min(gapMs, naturalMs)
    var elapsedWeight = 0
    val timed =
      words.mapIndexed { index, word ->
        val wordStart = startMs + durationMs * elapsedWeight / totalWeight
        elapsedWeight += weights[index]
        SyncedWord(time = wordStart.toInt(), word = word, estimated = true)
      }
    return timed to (startMs + durationMs)
  }

  /**
   * Moves every stamp (line, words, end) by [shiftMs] — the constant
   * correction [io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsOffsetEstimator]
   * measured against the audio — clamped inside the song and kept
   * non-decreasing, so a shift can never break highlight order.
   * Positive [shiftMs] delays the highlight (singing heard later than
   * the stamps said).
   */
  fun shiftLines(
    lines: List<SyncedLine>,
    shiftMs: Int,
    durationMs: Long,
  ): List<SyncedLine> {
    if (shiftMs == 0 || lines.isEmpty() || durationMs <= 0) return lines
    val cap = durationMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    var floor = 0
    return lines.map { line ->
      val time = (line.time + shiftMs).coerceIn(floor, cap)
      floor = time
      line.copy(
        time = time,
        endTime = line.endTime?.let { (it + shiftMs).coerceIn(time, cap) },
        words =
          line.words?.map { word ->
            word.copy(
              time = (word.time + shiftMs).coerceIn(0, cap),
              endTime = word.endTime?.let { (it + shiftMs).coerceIn(0, cap) },
            )
          },
      )
    }
  }
}
