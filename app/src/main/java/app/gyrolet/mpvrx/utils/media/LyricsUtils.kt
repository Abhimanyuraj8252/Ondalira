/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.utils.media

import app.gyrolet.mpvrx.domain.lyrics.Lyrics
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import app.gyrolet.mpvrx.domain.lyrics.SyncedLine
import app.gyrolet.mpvrx.domain.lyrics.SyncedWord
import app.gyrolet.mpvrx.data.lyrics.providers.TtmlLyrics
import app.gyrolet.mpvrx.data.lyrics.providers.withBackgroundVocals
import java.util.regex.Pattern
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToLong

object LyricsUtils {
  // The fractional component is optional in standard LRC. In particular, many embedded USLT
  // tags contain whole-second timestamps such as `[00:54]`; treating those as plain text leaks
  // the timestamp into the UI and disables the synced-line animations.
  // A line may carry several leading timestamps (`[00:10.00][00:20.00]text`, the usual way a
  // repeated chorus is written); each one becomes its own synced entry with the same text.
  private val LRC_LINE_REGEX =
    Pattern.compile("^((?:\\[\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?])+)(.*)$")
  private val LRC_TIMESTAMP_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

  // `[offset:+500]` / `[offset:-250]`: a global shift in milliseconds. By the LRC convention a
  // positive value makes lyrics appear sooner and a negative one later, so the effective time
  // of every stamp is `stamp - offset`. The magnitude is clamped: a larger value is a broken
  // tag (often seconds written where milliseconds belong), not a real correction.
  private val LRC_OFFSET_REGEX = Regex("""^\[offset:\s*([+-]?\d{1,7})\s*]$""", RegexOption.IGNORE_CASE)
  private const val MAX_LRC_OFFSET_MS = 60_000

  private val LRC_WORD_REGEX =
    Pattern.compile("<(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?>([^<]*)")
  private val LRC_WORD_TAG_REGEX = Regex("<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>")
  private val LRC_WORD_SPLIT_REGEX = Regex("(?=<\\d{1,3}:\\d{2}(?:[.:]\\d{1,3})?>)")
  private val LRC_METADATA_PATTERN = Pattern.compile("^\\[[a-zA-Z]+:.*]$")
  private val LYRIC_WORD_REGEX = Regex("\\S+")

  // A sung line is followed by at least this much silence before the next vocal
  // earns an instrumental-dots line; shorter pauses are pacing between phrases.
  private const val GAP_MIN_MS = 7_000L
  private const val LEADING_GAP_MIN_MS = 7_000

  fun parseLyrics(
    lyricsText: String?,
    sourceType: LyricsSourceType = LyricsSourceType.ONLINE,
  ): Lyrics {
    if (lyricsText.isNullOrBlank()) {
      return Lyrics(plain = emptyList(), synced = emptyList(), sourceType = sourceType)
    }

    // Keep TTML handling in the shared parser so every caller (providers, imports,
    // embedded metadata and future sources) gets the same millisecond-accurate line
    // and word timeline instead of accidentally displaying XML as plain lyrics.
    if (TtmlLyrics.looksLike(lyricsText)) {
      val timedLines = TtmlLyrics.parse(lyricsText).orEmpty()
      val songwriters = TtmlLyrics.parseSongwriters(lyricsText).takeIf { it.isNotEmpty() }
      if (timedLines.isNotEmpty()) {
        return Lyrics(
          plain = timedLines.map { it.line },
          synced = timedLines,
          areFromRemote = sourceType == LyricsSourceType.ONLINE,
          sourceType = sourceType,
          songwriters = songwriters,
        ).withBackgroundVocals()
      }
      val plainLines = TtmlLyrics.parsePlain(lyricsText).orEmpty()
      return Lyrics(
        plain = plainLines,
        synced = null,
        areFromRemote = sourceType == LyricsSourceType.ONLINE,
        sourceType = sourceType,
        songwriters = songwriters,
      )
    }

    val syncedLines = mutableListOf<SyncedLine>()
    val plainLines = mutableListOf<String>()
    var isSynced = false
    // The offset tag normally sits in the header, but nothing guarantees that; read it before
    // the lines so it applies to the whole file wherever it was written. First tag wins.
    val lrcOffsetMs =
      lyricsText
        .lineSequence()
        .mapNotNull { raw -> LRC_OFFSET_REGEX.matchEntire(raw.trim().trim('\uFEFF')) }
        .firstOrNull()
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
        ?.coerceIn(-MAX_LRC_OFFSET_MS, MAX_LRC_OFFSET_MS) ?: 0

    lyricsText.lines().forEach { rawLine ->
      // Embedded tags sometimes prefix each lyric with a vocalist channel (for example "v1:").
      // Treat that as metadata, and leave online/user-edited lyrics untouched.
      val line =
        if (sourceType == LyricsSourceType.EMBEDDED) {
          stripEmbeddedVocalistPrefix(rawLine.trim())
        } else {
          rawLine.trim()
        }
      if (line.isEmpty() || LRC_METADATA_PATTERN.matcher(line).matches()) return@forEach

      val lineMatcher = LRC_LINE_REGEX.matcher(line)
      if (lineMatcher.matches()) {
        isSynced = true
        val timestamps =
          LRC_TIMESTAMP_REGEX
            .findAll(lineMatcher.group(1).orEmpty())
            .map { stamp ->
              val minutes = stamp.groupValues[1].toLongOrNull() ?: 0
              val seconds = stamp.groupValues[2].toLongOrNull() ?: 0
              val fraction = fractionToMillis(stamp.groupValues[3].takeIf { it.isNotEmpty() })
              (minutes * 60 * 1000 + seconds * 1000 + fraction)
                .coerceAtMost(Int.MAX_VALUE.toLong())
                .toInt()
            }.distinct()
            .toList()
        val rawText =
          (lineMatcher.group(2) ?: "").let { text ->
            if (sourceType == LyricsSourceType.EMBEDDED) stripEmbeddedVocalistPrefix(text) else text.trim()
          }

        // Word tags are written against the first stamp; repeats shift from there.
        val lineTimestamp = timestamps.first()

        val displayText = LRC_WORD_TAG_REGEX.replace(rawText, "").trim()

        val words = mutableListOf<SyncedWord>()
        var explicitEndTimeMs: Int? = null
        if (rawText.contains(LRC_WORD_TAG_REGEX)) {
          val parts = rawText.split(LRC_WORD_SPLIT_REGEX)
          for (part in parts) {
            if (part.isEmpty()) continue
            val wordMatcher = LRC_WORD_REGEX.matcher(part)
            if (wordMatcher.find()) {
              val wMin = wordMatcher.group(1)?.toLong() ?: 0
              val wSec = wordMatcher.group(2)?.toLong() ?: 0
              val wMillis = fractionToMillis(wordMatcher.group(3))
              val wText = (wordMatcher.group(4) ?: "").trim()
              val wTime = (wMin * 60 * 1000 + wSec * 1000 + wMillis).toInt()

              if (wText.isNotEmpty()) {
                words.add(SyncedWord(time = wTime, word = wText, startsNewWord = words.isEmpty()))
              } else if (words.isNotEmpty() && wTime > lineTimestamp) {
                explicitEndTimeMs = wTime
              }
            } else {
              val leadingText = part.trim()
              if (leadingText.isNotEmpty() && words.isEmpty()) {
                words.add(SyncedWord(time = lineTimestamp, word = leadingText, startsNewWord = true))
              }
            }
          }
        }

        val (finalLine, inlineTranslation) =
          when {
            displayText.contains("\n") -> {
              val p = displayText.split("\n", limit = 2)
              Pair(p[0].trim(), p.getOrNull(1)?.trim())
            }
            displayText.contains(" / ") -> {
              val p = displayText.split(" / ", limit = 2)
              Pair(p[0].trim(), p.getOrNull(1)?.trim())
            }
            displayText.contains(" | ") -> {
              val p = displayText.split(" | ", limit = 2)
              Pair(p[0].trim(), p.getOrNull(1)?.trim())
            }
            else -> Pair(displayText, null)
          }

        val lineWords =
          if (words.isEmpty() || finalLine == displayText) {
            words
          } else {
            var cursor = 0
            words.filter { w ->
              val idx = finalLine.indexOf(w.word, cursor)
              if (idx >= 0) {
                cursor = idx + w.word.length
                true
              } else {
                false
              }
            }
          }

        // One entry per leading timestamp. Each repeat shifts the word tags by the same
        // distance as its line stamp, and the file's [offset:] tag shifts every entry:
        // positive offset = appear sooner, so it is subtracted (clamped at 0).
        for (timestamp in timestamps) {
          val shiftMs = timestamp.toLong() - lineTimestamp.toLong() - lrcOffsetMs.toLong()

          fun shifted(timeMs: Int): Int = (timeMs.toLong() + shiftMs).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()

          val entry =
            SyncedLine(
              time = (timestamp.toLong() - lrcOffsetMs.toLong()).coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
              line = finalLine,
              translation = inlineTranslation,
              words =
                lineWords
                  .takeIf { it.isNotEmpty() }
                  ?.map { word ->
                    word.copy(time = shifted(word.time), endTime = word.endTime?.let { shifted(it) })
                  },
              endTime = explicitEndTimeMs?.let { shifted(it) },
            )
          val lastLine = syncedLines.lastOrNull()
          // Two consecutive single-stamp lines sharing a stamp are a line and its
          // translation. A multi-stamp repeat is the same line sung again, never that.
          if (timestamps.size == 1 &&
            lastLine != null &&
            lastLine.time == entry.time &&
            lastLine.translation == null
          ) {
            syncedLines[syncedLines.lastIndex] = lastLine.copy(translation = finalLine)
          } else {
            syncedLines.add(entry)
          }
        }
      } else {
        if (!isSynced) {
          plainLines.add(line)
        } else if (syncedLines.isNotEmpty()) {
          val last = syncedLines[syncedLines.lastIndex]
          if (last.translation.isNullOrBlank()) {
            syncedLines[syncedLines.lastIndex] = last.copy(translation = line)
          } else {
            syncedLines[syncedLines.lastIndex] = last.copy(line = "${last.line}\n$line")
          }
        }
      }
    }

    return if (isSynced && syncedLines.isNotEmpty()) {
      val sorted = syncedLines.sortedBy { it.time }
      val wordSynced =
        sorted.mapIndexed { index, line ->
          if (!line.words.isNullOrEmpty() || line.line.isBlank()) {
            line
          } else {
            val estimated = estimateWordTimings(line, sorted.getOrNull(index + 1)?.time)
            if (estimated == null) {
              line
            } else {
              line.copy(words = estimated.first, endTime = estimated.second)
            }
          }
        }
      val syncedWithGaps = withInstrumentalGaps(wordSynced)
      val plainVersion = syncedWithGaps.map { it.line }
      Lyrics(
        synced = syncedWithGaps,
        plain = plainVersion,
        areFromRemote = (sourceType == LyricsSourceType.ONLINE),
        sourceType = sourceType,
      )
    } else {
      Lyrics(
        plain = plainLines,
        synced = null,
        areFromRemote = (sourceType == LyricsSourceType.ONLINE),
        sourceType = sourceType,
      )
    }
  }

  /**
   * Removes leading embedded vocal-track labels such as "v1:", "V2 :" or
   * repeated channel labels. Only a numeric v-channel token at line start is
   * accepted, so ordinary lyric text and mid-line occurrences are preserved.
   */
  private fun stripEmbeddedVocalistPrefix(text: String): String =
    text.replace(Regex("^(?:v\\d+\\s*:\\s*)+", RegexOption.IGNORE_CASE), "").trim()

  /** Converts LRC tenths, centiseconds, or milliseconds to milliseconds. */
  private fun fractionToMillis(fraction: String?): Long =
    when (fraction?.length) {
      null, 0 -> 0L
      1 -> fraction.toLong() * 100L
      2 -> fraction.toLong() * 10L
      else -> fraction.toLong()
    }

  /**
   * Guesses word timings for a line that only carries a line stamp, and the
   * moment the guessing says the singing stops.
   *
   * The guess must not stretch over the whole road to the next line: when a
   * background or instrumental stretch sits between vocals, spreading the
   * words across it makes the highlight crawl long after the words were sung.
   * So the sweep is capped at how long singing this text plausibly takes —
   * a short gap to the next line still wins, because then the lines really
   * are back to back — and the caller stamps the capped end on the line so
   * the leftover stretch can become an instrumental-dots line.
   */
  private fun estimateWordTimings(
    line: SyncedLine,
    nextLineTimeMs: Int?,
  ): Pair<List<SyncedWord>, Int>? {
    val words = LYRIC_WORD_REGEX.findAll(line.line).map { it.value }.toList()
    if (words.isEmpty()) return null

    val weights = words.map { word -> word.count(Char::isLetterOrDigit).coerceAtLeast(1) }
    val totalWeight = weights.sum().coerceAtLeast(1)
    // Letters take time to sing and so do the breaths between words.
    val naturalDurationMs = (totalWeight * 90L + words.size * 120L).coerceIn(1_200L, 6_000L)
    val gapDurationMs =
      nextLineTimeMs
        ?.takeIf { it > line.time }
        ?.let { (it - line.time).toLong() }
    val durationMs = minOf(gapDurationMs ?: naturalDurationMs, naturalDurationMs)

    var elapsedWeight = 0
    val estimated =
      words.mapIndexed { index, word ->
        val wordTimeMs = line.time.toLong() + durationMs * elapsedWeight / totalWeight
        elapsedWeight += weights[index]
        SyncedWord(
          time = wordTimeMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
          word = word,
          startsNewWord = true,
          estimated = true,
        )
      }
    val endMs = (line.time.toLong() + durationMs).coerceAtMost(Int.MAX_VALUE.toLong())
    return estimated to endMs.toInt()
  }

  /**
   * Marks the stretches after a line has stopped being sung — the intro and
   * the gaps where only the backing track plays — with blank lines at the
   * moment the singing ends, the way the providers' reader already does for
   * word-timed sources. The panel draws those as instrumental dots.
   */
  private fun withInstrumentalGaps(lines: List<SyncedLine>): List<SyncedLine> {
    if (lines.isEmpty()) return lines
    val out = ArrayList<SyncedLine>(lines.size + 4)
    if (lines.first().time >= LEADING_GAP_MIN_MS) out += SyncedLine(time = 0, line = "")
    lines.forEachIndexed { index, line ->
      out += line
      val next = lines.getOrNull(index + 1) ?: return@forEachIndexed
      if (line.line.isBlank() || next.line.isBlank()) return@forEachIndexed
      val endMs =
        line.endTime
          ?.toLong()
          ?.takeIf { it > line.time }
          ?: line.words
            ?.lastOrNull()
            ?.time
            ?.toLong()
            ?.plus(600L)
            ?.takeIf { it > line.time }
          ?: return@forEachIndexed
      if (next.time - endMs >= GAP_MIN_MS) {
        out +=
          SyncedLine(
            time = endMs.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(),
            line = "",
            endTime = next.time,
          )
      }
    }
    return out
  }

  /**
   * mpv's `audio-delay` in milliseconds. Positive delays the heard audio
   * behind the media clock, negative plays it ahead of it. A missing or
   * non-finite property (core not up yet) means no delay.
   */
  fun audioDelayMs(audioDelaySeconds: Double?): Long =
    audioDelaySeconds
      ?.takeIf { it.isFinite() }
      ?.let { (it * 1_000.0).roundToLong() } ?: 0L

  /**
   * The one shift every lyrics surface applies to the media position:
   * the user's per-track sync offset minus mpv's `audio-delay`, so the
   * lyrics follow the audio actually heard. Positive offset = lyrics
   * earlier; positive audio-delay = audio heard later, so it subtracts.
   */
  fun lyricsShiftMs(
    syncOffsetMs: Int,
    audioDelayMs: Long,
  ): Long = syncOffsetMs.toLong() - audioDelayMs

  /** [lyricsShiftMs] for callers holding the raw `audio-delay` property (seconds). */
  fun lyricsShiftMs(
    syncOffsetMs: Int,
    audioDelaySeconds: Double?,
  ): Long = lyricsShiftMs(syncOffsetMs, audioDelayMs(audioDelaySeconds))

  /** Media position mapped onto the lyrics timeline (see [lyricsShiftMs]). */
  fun lyricsPositionMs(
    positionMs: Long,
    syncOffsetMs: Int = 0,
    audioDelayMs: Long = 0L,
  ): Long = positionMs + lyricsShiftMs(syncOffsetMs, audioDelayMs)

  /**
   * Inverse of [lyricsPositionMs]: the media position to seek to so the
   * line stamped [lyricsMs] is heard at that stamp.
   */
  fun mediaPositionForLyricsMs(
    lyricsMs: Long,
    syncOffsetMs: Int = 0,
    audioDelayMs: Long = 0L,
  ): Long = lyricsMs - lyricsShiftMs(syncOffsetMs, audioDelayMs)

  /**
   * Last index whose stamp is at or before [targetMs], or -1. Binary
   * search: callers run this per frame against hundreds of lines, where
   * the old scan from the top cost O(active line) every frame. Stamps
   * must be non-decreasing — every producer sorts or preserves order —
   * and duplicate stamps resolve to the last duplicate, as the scan did.
   */
  private inline fun activeIndexByTime(
    size: Int,
    targetMs: Long,
    timeAt: (Int) -> Long,
  ): Int {
    var low = 0
    var high = size - 1
    var active = -1
    while (low <= high) {
      val middle = (low + high) ushr 1
      if (timeAt(middle) <= targetMs) {
        active = middle
        low = middle + 1
      } else {
        high = middle - 1
      }
    }
    return active
  }

  /**
   * [offsetMs] is the user's per-track sync offset, added to the playback
   * position: positive lights lines up earlier (lyrics shifted ahead, for
   * lyrics that lag behind the singing), negative lights them up later
   * (for lyrics that run ahead of the singing). [audioDelayMs] subtracts
   * (see [lyricsShiftMs]); surfaces that already shifted the position
   * pass 0 for both.
   */
  fun getActiveLineIndex(
    syncedLines: List<SyncedLine>?,
    positionMs: Long,
    offsetMs: Int = 0,
    audioDelayMs: Long = 0L,
  ): Int {
    if (syncedLines.isNullOrEmpty()) return -1
    val targetTime = lyricsPositionMs(positionMs, offsetMs, audioDelayMs)
    return activeIndexByTime(syncedLines.size, targetTime) { syncedLines[it].time.toLong() }
  }

  /**
   * Word-level twin of [getActiveLineIndex]: last word stamped at or
   * before the (shifted) position, or -1 before the first word. Word
   * stamps within a line are non-decreasing in every timed source.
   */
  fun getActiveWordIndex(
    words: List<SyncedWord>?,
    positionMs: Long,
    offsetMs: Int = 0,
    audioDelayMs: Long = 0L,
  ): Int {
    if (words.isNullOrEmpty()) return -1
    val targetTime = lyricsPositionMs(positionMs, offsetMs, audioDelayMs)
    return activeIndexByTime(words.size, targetTime) { words[it].time.toLong() }
  }
}

/** How the lyrics clock may move between position polls. */
enum class LyricsClockState {
  /** Audio is advancing: extrapolate from the last sample. */
  PLAYING,

  /** User pause (or no synced lyrics): follow the raw position exactly. */
  PAUSED,

  /**
   * mpv `paused-for-cache`: audio has stopped but `pause` stays false.
   * Extrapolation freezes and the rendered position settles back onto
   * the last sample instead of running ahead of the heard audio.
   */
  BUFFERING,

  /**
   * mpv `seeking`: extrapolation freezes; the rendered position snaps
   * to the seek target the raw position reports.
   */
  SEEKING,
}

/**
 * Testable smoothing clock behind the lyrics UI. Position polls land
 * every 500 ms (100 ms with controls visible); per-letter animation
 * needs a per-frame position, so between polls this extrapolates from
 * the last sample on a monotonic (uptime) clock:
 *
 * - Extrapolation is capped at [EXTRAPOLATION_CAP_WALL_MS] of *wall*
 *   time, scaled by playback speed. The old cap was 800 media-ms at
 *   every speed, so at 2x the lyrics stalled 200 ms of every 500 ms
 *   poll and at 0.5x they could run 1.6 s of wall time ahead.
 * - Rendered position is monotonic while playing (seeks excepted) and
 *   never creeps past the capped target while a poll is late.
 * - [LyricsClockState.BUFFERING] / [LyricsClockState.SEEKING] freeze
 *   extrapolation; neither is visible in mpv's `pause` flag.
 * - A shift change (sync offset or audio-delay) snaps the rendered
 *   position by exactly the delta. The old clock restarted on offset
 *   changes and kept `max(rendered, raw)`, so a -0.1 s step was
 *   swallowed until playback caught up and +0.1 s landed late.
 *
 * [onFrame] takes the sample explicitly: [rawPositionMs] is the latest
 * polled media position (unshifted) and [frameUptimeMs] the monotonic
 * time it is observed at, which becomes the sample timestamp when the
 * value changes. Pure logic, no Android types, so unit tests drive it
 * with synthetic frames.
 */
class LyricsPositionClock(
  initialRawPositionMs: Long,
  initialShiftMs: Long = 0L,
) {
  private var renderedMs = (initialRawPositionMs + initialShiftMs).toDouble()
  private var shiftMs = initialShiftMs

  // Last accepted sample: unshifted media position + when it was seen.
  private var anchorRawMs = initialRawPositionMs.toDouble()
  private var anchorSampleUptimeMs: Long? = null
  private var observedRawMs = initialRawPositionMs

  private var lastFrameUptimeMs: Long? = null
  private var lastState: LyricsClockState? = null
  private var lastRate: Double? = null

  // After a freeze or speed change the first fresh sample re-anchors
  // without the seek-snap check: the rendered lead built up before the
  // freeze is not a seek, and snapping back for it would jitter.
  private var snapCheckArmed = true

  /** Current smoothed lyrics position. */
  val positionMs: Long get() = renderedMs.roundToLong()

  fun onFrame(
    frameUptimeMs: Long,
    rawPositionMs: Long,
    state: LyricsClockState,
    speed: Float,
    shiftMs: Long,
  ): Long {
    val rate = sanitizeSpeed(speed)
    val frameDeltaMs =
      lastFrameUptimeMs
        ?.let { (frameUptimeMs - it).toDouble().coerceIn(0.0, MAX_FRAME_DELTA_MS) }
        ?: 0.0
    lastFrameUptimeMs = frameUptimeMs
    if (anchorSampleUptimeMs == null) anchorSampleUptimeMs = frameUptimeMs

    if (shiftMs != this.shiftMs) {
      // Offset / audio-delay step: move by exactly the delta, now.
      renderedMs += (shiftMs - this.shiftMs).toDouble()
      this.shiftMs = shiftMs
    }

    val stateChanged = lastState != null && lastState != state
    // Compare the sanitized rate: a NaN speed must not read as a change
    // on every frame (NaN != NaN), which would freeze the clock.
    val speedChanged = lastRate?.let { abs(it - rate) > SPEED_CHANGE_EPSILON } ?: false
    if (state == LyricsClockState.PLAYING && (stateChanged || speedChanged)) {
      // Re-anchor extrapolation at the rendered position so a resume or
      // speed change continues from what is on screen; the next real
      // sample re-anchors to the media clock and monotonic holding
      // absorbs any lead the freeze left behind.
      anchorRawMs = renderedMs - this.shiftMs
      anchorSampleUptimeMs = frameUptimeMs
      snapCheckArmed = false
    } else if (stateChanged) {
      // Entering a frozen state anchors to the last real sample, so
      // BUFFERING settles onto the heard position instead of holding
      // whatever lead extrapolation had built up.
      anchorRawMs = observedRawMs.toDouble()
      anchorSampleUptimeMs = frameUptimeMs
      snapCheckArmed = false
    }
    lastState = state
    lastRate = rate

    var snapped = false
    if (rawPositionMs != observedRawMs) {
      snapped =
        when (state) {
          LyricsClockState.PAUSED,
          LyricsClockState.SEEKING,
          -> true
          LyricsClockState.BUFFERING ->
            abs(rawPositionMs + this.shiftMs - renderedMs) > SNAP_THRESHOLD_MS
          LyricsClockState.PLAYING -> {
            val expectedRawMs = anchorRawMs + extrapolatedMs(frameUptimeMs, rate)
            rawPositionMs < observedRawMs ||
              (snapCheckArmed &&
                abs(rawPositionMs - expectedRawMs) > SNAP_THRESHOLD_MS * rate.coerceAtLeast(1.0))
          }
        }
      observedRawMs = rawPositionMs
      anchorRawMs = rawPositionMs.toDouble()
      anchorSampleUptimeMs = frameUptimeMs
      snapCheckArmed = true
      if (snapped) renderedMs = (rawPositionMs + this.shiftMs).toDouble()
    }

    renderedMs =
      when (state) {
        LyricsClockState.PAUSED,
        LyricsClockState.SEEKING,
        -> (rawPositionMs + this.shiftMs).toDouble()
        LyricsClockState.BUFFERING -> {
          // Settle onto the frozen sample (may ease backwards if the
          // extrapolation had run ahead when the cache stalled), but
          // never advance past it: no extrapolation while buffering.
          val targetMs = anchorRawMs + this.shiftMs
          if (snapped || frameDeltaMs <= 0.0) {
            if (snapped) targetMs else renderedMs
          } else {
            renderedMs + (targetMs - renderedMs) * correction(frameDeltaMs)
          }
        }
        LyricsClockState.PLAYING -> {
          val targetMs = anchorRawMs + this.shiftMs + extrapolatedMs(frameUptimeMs, rate)
          if (snapped) {
            targetMs
          } else {
            val predictedMs = renderedMs + frameDeltaMs * rate
            val correctedMs = predictedMs + (targetMs - predictedMs) * correction(frameDeltaMs)
            // Monotonic, and never creep past the target (or past the
            // current lead) while a poll is late.
            maxOf(renderedMs, minOf(correctedMs, maxOf(targetMs, renderedMs)))
          }
        }
      }
    return positionMs
  }

  /** Media-ms extrapolated from the anchor, capped in wall time. */
  private fun extrapolatedMs(
    frameUptimeMs: Long,
    rate: Double,
  ): Double {
    val anchorUptimeMs = anchorSampleUptimeMs ?: return 0.0
    val elapsedWallMs = (frameUptimeMs - anchorUptimeMs).toDouble().coerceAtLeast(0.0)
    return minOf(elapsedWallMs, EXTRAPOLATION_CAP_WALL_MS) * rate
  }

  private fun correction(frameDeltaMs: Double): Double =
    if (frameDeltaMs <= 0.0) 0.0 else 1.0 - exp(-frameDeltaMs / CORRECTION_TAU_MS)

  private fun sanitizeSpeed(speed: Float): Double =
    // mpv's own speed range; the old 0.1-8 clamp made lyrics lag at
    // the higher speeds the speed sheet allows.
    speed.takeIf { it.isFinite() }?.toDouble()?.coerceIn(MIN_SPEED, MAX_SPEED) ?: 1.0

  companion object {
    /** Wall-time extrapolation budget between polls, before speed scaling. */
    const val EXTRAPOLATION_CAP_WALL_MS = 800.0
    const val SNAP_THRESHOLD_MS = 400.0
    private const val CORRECTION_TAU_MS = 120.0
    private const val MAX_FRAME_DELTA_MS = 50.0
    private const val MIN_SPEED = 0.01
    private const val MAX_SPEED = 100.0
    private const val SPEED_CHANGE_EPSILON = 0.001
  }
}
