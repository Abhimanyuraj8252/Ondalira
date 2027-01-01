/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.domain.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Finds the [OffsetConfig] that aligns synced lyrics with the audio by
 * anchoring the first sung lines against a transcript of the track
 * (from an alignment engine; see `LyricsAlignmentEngine`).
 *
 * How it works:
 * - Anchors are the first [MAX_ANCHORS] non-empty lyric lines.
 * - The transcript is scanned from the start, so spoken intro, ads or
 *   a DJ tag before the singing are simply skipped over — an anchor
 *   only counts where it actually matches.
 * - A match needs at least [MIN_CONSECUTIVE_ANCHORS] *consecutive*
 *   anchors, each with confidence >= [MIN_CONFIDENCE], matched against
 *   consecutive transcript segments. One lucky line (a repeated chorus
 *   hook, a title drop in the intro) is never enough.
 * - Confidence blends normalised Levenshtein similarity with token
 *   overlap, so ASR spelling drift and a dropped word both degrade it
 *   gracefully instead of failing outright.
 * - The offset is the median of `segment.startMs - line.time` over the
 *   matched anchors (positive = singing heard later than the stamps,
 *   matching [OffsetConfig]), clamped to ±30s.
 *
 * Pure and bounded: anchor/segment counts and text lengths are capped
 * before any quadratic work, inputs are never mutated, and the raw
 * lyric text is not touched — only an offset comes out.
 */
object LyricsOffsetMatcher {
  const val MIN_CONFIDENCE = 0.72
  const val MIN_CONSECUTIVE_ANCHORS = 2
  const val MAX_ANCHORS = 4

  /** Anchors are the first lines, so only the head of a transcript can match them. */
  private const val MAX_SEGMENTS_SCANNED = 256
  private const val MAX_TEXT_CHARS = 500
  private const val MAX_LEVENSHTEIN_CHARS = 120

  /** Matched anchors must agree on the offset this closely to be one alignment. */
  private const val MAX_ANCHOR_SPREAD_MS = 2_500L

  data class AnchorMatch(
    /** Index into the caller's lyric line list. */
    val lineIndex: Int,
    /** Index into the caller's transcript segment list. */
    val segmentIndex: Int,
    val confidence: Double,
    /** `segment.startMs - line.time` for this anchor, before clamping. */
    val offsetMs: Long,
  )

  data class Result(
    val offset: OffsetConfig,
    /** Mean confidence of the matched anchors, 0..1. */
    val confidence: Double,
    val anchors: List<AnchorMatch>,
  )

  /**
   * Matches [lines] against [transcript], or returns null when no
   * alignment clears the bar. Never throws on malformed input: blank
   * lines, empty transcripts and absurd timestamps just yield null
   * (or a clamped offset).
   */
  fun match(
    lines: List<LyricLine>,
    transcript: List<TranscriptSegment>,
  ): Result? {
    val anchors =
      lines
        .withIndex()
        .filter { it.value.line.isNotBlank() && it.value.time >= 0 }
        .take(MAX_ANCHORS)
    if (anchors.size < MIN_CONSECUTIVE_ANCHORS || transcript.isEmpty()) return null

    val anchorTexts = anchors.map { normalize(it.value.line) }
    if (anchorTexts.count { it.isNotEmpty() } < MIN_CONSECUTIVE_ANCHORS) return null

    val segments = transcript.take(MAX_SEGMENTS_SCANNED)
    val segmentTexts = segments.map { normalize(it.text) }

    var best: Result? = null
    var bestScore = Double.NEGATIVE_INFINITY

    for (start in segments.indices) {
      // Walk consecutive anchors against consecutive segments from here.
      val matched = mutableListOf<AnchorMatch>()
      for (anchorOffset in anchors.indices) {
        val segmentIndex = start + anchorOffset
        if (segmentIndex >= segments.size) break
        val confidence = similarity(anchorTexts[anchorOffset], segmentTexts[segmentIndex])
        if (confidence < MIN_CONFIDENCE) break
        val line = anchors[anchorOffset].value
        matched +=
          AnchorMatch(
            lineIndex = anchors[anchorOffset].index,
            segmentIndex = segmentIndex,
            confidence = confidence,
            offsetMs = segments[segmentIndex].startMs - line.time.toLong(),
          )
      }
      if (matched.size < MIN_CONSECUTIVE_ANCHORS) continue

      val offsets = matched.map { it.offsetMs }.sorted()
      if (offsets.last() - offsets.first() > MAX_ANCHOR_SPREAD_MS) continue
      val median = offsets[offsets.size / 2]
      val confidence = matched.sumOf { it.confidence } / matched.size

      // Prefer more anchors, then higher confidence, then the smaller
      // correction: a repeated chorus later in the song matches the
      // same words, but the true alignment is the modest offset.
      val score =
        matched.size * 2.0 + confidence -
          min(abs(median), OffsetConfig.MAX_OFFSET_MS.toLong()).toDouble() /
          OffsetConfig.MAX_OFFSET_MS * 0.25
      if (score > bestScore) {
        bestScore = score
        best =
          Result(
            offset = OffsetConfig.of(median),
            confidence = confidence,
            anchors = matched.toList(),
          )
      }
    }
    return best
  }

  /** [match] on a background dispatcher; failures degrade to null, cancellation propagates. */
  suspend fun matchAsync(
    lines: List<LyricLine>,
    transcript: List<TranscriptSegment>,
    dispatcher: CoroutineDispatcher = Dispatchers.Default,
  ): Result? =
    withContext(dispatcher) {
      try {
        match(lines, transcript)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        null
      }
    }

  /**
   * Lowercase, accent-folded, punctuation-free form for comparison.
   * Letters and digits of every script survive (Devanagari lyrics stay
   * matchable); combining marks are folded away on both sides alike,
   * so ASR and lyric text are compared in the same reduced form.
   */
  internal fun normalize(text: String): String {
    val bounded = text.take(MAX_TEXT_CHARS)
    val folded =
      Normalizer
        .normalize(bounded, Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
        .lowercase(Locale.ROOT)
    val out = StringBuilder(folded.length)
    var lastWasSpace = true
    for (char in folded) {
      when {
        char.isLetterOrDigit() -> {
          out.append(char)
          lastWasSpace = false
        }
        !lastWasSpace -> {
          out.append(' ')
          lastWasSpace = true
        }
      }
    }
    return out.toString().trim()
  }

  /**
   * 0..1 similarity of two already-[normalize]d strings: the mean of
   * token-overlap (Dice) and normalised Levenshtein. The quadratic
   * part only runs when token overlap shows promise (or the lines are
   * too short for token overlap to mean anything), and both sides are
   * length-capped first, so worst-case cost stays trivial.
   */
  internal fun similarity(
    normalizedA: String,
    normalizedB: String,
  ): Double {
    if (normalizedA.isEmpty() || normalizedB.isEmpty()) return 0.0
    if (normalizedA == normalizedB) return 1.0

    val tokensA = normalizedA.split(' ')
    val tokensB = normalizedB.split(' ')
    val tokenScore = tokenOverlap(tokensA, tokensB)

    val worthLevenshtein = tokenScore >= 0.3 || min(tokensA.size, tokensB.size) <= 2
    if (!worthLevenshtein) return tokenScore * 0.5

    val a = normalizedA.take(MAX_LEVENSHTEIN_CHARS)
    val b = normalizedB.take(MAX_LEVENSHTEIN_CHARS)
    val levenshteinScore = 1.0 - levenshtein(a, b).toDouble() / max(a.length, b.length)
    return ((tokenScore + levenshteinScore) / 2.0).coerceIn(0.0, 1.0)
  }

  /** Dice coefficient over token multisets, so repeated words count. */
  private fun tokenOverlap(
    tokensA: List<String>,
    tokensB: List<String>,
  ): Double {
    if (tokensA.isEmpty() || tokensB.isEmpty()) return 0.0
    val remaining = HashMap<String, Int>()
    for (token in tokensA) remaining[token] = (remaining[token] ?: 0) + 1
    var shared = 0
    for (token in tokensB) {
      val count = remaining[token] ?: 0
      if (count > 0) {
        shared++
        remaining[token] = count - 1
      }
    }
    return 2.0 * shared / (tokensA.size + tokensB.size)
  }

  /** Classic two-row Levenshtein; inputs are pre-capped by the caller. */
  private fun levenshtein(
    a: String,
    b: String,
  ): Int {
    if (a.isEmpty()) return b.length
    if (b.isEmpty()) return a.length
    var previous = IntArray(b.length + 1) { it }
    var current = IntArray(b.length + 1)
    for (i in 1..a.length) {
      current[0] = i
      for (j in 1..b.length) {
        val substitution = previous[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
        current[j] = min(min(previous[j] + 1, current[j - 1] + 1), substitution)
      }
      val swap = previous
      previous = current
      current = swap
    }
    return previous[b.length]
  }
}
