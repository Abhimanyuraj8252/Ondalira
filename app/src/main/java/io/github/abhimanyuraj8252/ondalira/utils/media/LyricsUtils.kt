/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedWord
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.TtmlLyrics
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.withBackgroundVocals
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

  // Defensive bounds for untrusted lyric text (sidecars, tags, provider
  // payloads): past this a "lyrics" file is not a song, it is a memory
  // problem. TTML is exempt from the text cap — word-timed TTML for a
  // long song legitimately exceeds it, and its parser is structural.
  internal const val MAX_LRC_TEXT_CHARS = 512 * 1024
  private const val MAX_LRC_LINES = 5_000

  // Timestamp-shaped brackets, valid or not: `[99:99.00]`, `[-00:05]`,
  // `[00:10.1234]`. The strict regexes above would either misread these
  // (99 seconds) or leak them into the displayed text; the sanitiser
  // below drops the bad stamps before the real parse sees the line.
  private val LRC_STAMP_LIKE_REGEX = Regex("""\[(-?\d{1,4}):(-?\d{1,3})(?:[.:](-?\d{1,4}))?]""")
  private val LRC_WORD_TAG_LIKE_REGEX = Regex("""<(-?\d{1,4}):(-?\d{1,3})(?:[.:](-?\d{1,4}))?>""")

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

    // Bound untrusted LRC/plain/cue text before any line work. Truncate
    // at a line boundary so the tail is dropped whole, never half a stamp.
    val boundedText = truncateLyricsText(lyricsText)

    // Some taggers embed SRT/WebVTT cues in the lyrics tag instead of LRC;
    // read those as the synced lyrics they are instead of plain text.
    parseCueLyrics(boundedText, sourceType)?.let { return it }

    val syncedLines = mutableListOf<SyncedLine>()
    val plainLines = mutableListOf<String>()
    var isSynced = false
    // The offset tag normally sits in the header, but nothing guarantees that; read it before
    // the lines so it applies to the whole file wherever it was written. First tag wins.
    val lrcOffsetMs =
      boundedText
        .lineSequence()
        .take(MAX_LRC_LINES)
        .mapNotNull { raw -> LRC_OFFSET_REGEX.matchEntire(raw.trim().trim('\uFEFF')) }
        .firstOrNull()
        ?.groupValues
        ?.get(1)
        ?.toIntOrNull()
        ?.coerceIn(-MAX_LRC_OFFSET_MS, MAX_LRC_OFFSET_MS) ?: 0

    boundedText.lineSequence().take(MAX_LRC_LINES).forEach { rawLine ->
      // Embedded tags sometimes prefix each lyric with a vocalist channel (for example "v1:").
      // Treat that as metadata, and leave online/user-edited lyrics untouched.
      val cleaned = rawLine.trim().trim('\uFEFF', '\u200B').trim()
      val unsanitised =
        if (sourceType == LyricsSourceType.EMBEDDED) {
          stripEmbeddedVocalistPrefix(cleaned)
        } else {
          cleaned
        }
      // Malformed leading stamps (`[99:99.xx]`, negative, over-long
      // fractions) are dropped; a line left with no valid stamp is
      // skipped instead of leaking the stamp into the UI as text.
      val line = sanitizeLrcLine(unsanitised) ?: return@forEach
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
          // A token starts a new word when the previous token's raw
          // text ended in whitespace (`<t>Hel<t>lo <t>world`): syllable
          // tags stay glued, word tags keep their space. The old code
          // marked only the first token, gluing every later word to
          // its neighbour on export/render.
          var previousEndedWithSpace = true
          for (part in parts) {
            if (part.isEmpty()) continue
            val wordMatcher = LRC_WORD_REGEX.matcher(part)
            if (wordMatcher.find()) {
              val wMin = wordMatcher.group(1)?.toLong() ?: 0
              val wSec = wordMatcher.group(2)?.toLong() ?: 0
              val wMillis = fractionToMillis(wordMatcher.group(3))
              val rawWordText = wordMatcher.group(4) ?: ""
              val wText = rawWordText.trim()
              val wTime = (wMin * 60 * 1000 + wSec * 1000 + wMillis).toInt()

              if (wText.isNotEmpty()) {
                words.add(
                  SyncedWord(
                    time = wTime,
                    word = wText,
                    startsNewWord = words.isEmpty() || previousEndedWithSpace,
                  ),
                )
                previousEndedWithSpace = rawWordText.lastOrNull()?.isWhitespace() == true
              } else if (words.isNotEmpty() && wTime > lineTimestamp) {
                explicitEndTimeMs = wTime
              }
            } else {
              val leadingText = part.trim()
              if (leadingText.isNotEmpty() && words.isEmpty()) {
                words.add(SyncedWord(time = lineTimestamp, word = leadingText, startsNewWord = true))
                previousEndedWithSpace = part.lastOrNull()?.isWhitespace() == true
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
        sorted.mapIndexed { index, rawLine ->
          // Broken word stamps (running backwards, minutes away from
          // their line) fall back to plain line sync for that line
          // instead of dragging the highlight around wrongly.
          val line = withValidWordTimings(rawLine)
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

  private val CUE_TIME_REGEX =
    Regex("""(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[.,](\d{1,3})\s*-->\s*(?:(\d{1,2}):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
  private val CUE_TAG_REGEX = Regex("<[^>]+>")

  /**
   * SRT/WebVTT cues embedded as lyrics text, or null when the text is not
   * cue-shaped. At least two cues with real text are required, so a plain
   * lyric that merely contains an arrow is never mistaken for subtitles.
   */
  private fun parseCueLyrics(
    lyricsText: String,
    sourceType: LyricsSourceType,
  ): Lyrics? {
    if (!lyricsText.contains("-->")) return null
    fun cueMs(hours: String, minutes: String, seconds: String, fraction: String): Long =
      ((hours.toLongOrNull() ?: 0) * 3600 +
        (minutes.toLongOrNull() ?: 0) * 60 +
        (seconds.toLongOrNull() ?: 0)) * 1000 +
        fractionToMillis(fraction.takeIf { it.isNotEmpty() })

    val cues = mutableListOf<SyncedLine>()
    var pendingStartMs: Long? = null
    var pendingEndMs: Long? = null
    val pendingText = mutableListOf<String>()
    fun flush() {
      val start = pendingStartMs
      val text =
        pendingText
          .map { CUE_TAG_REGEX.replace(it, "").trim() }
          .filter { it.isNotBlank() }
          .joinToString(" ")
      if (start != null && text.isNotBlank()) {
        cues +=
          SyncedLine(
            time = start.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt(),
            line = text,
            endTime =
              pendingEndMs
                ?.takeIf { it > start }
                ?.coerceIn(0L, Int.MAX_VALUE.toLong())
                ?.toInt(),
          )
      }
      pendingStartMs = null
      pendingEndMs = null
      pendingText.clear()
    }
    for (rawLine in lyricsText.lineSequence().take(MAX_LRC_LINES)) {
      val line = rawLine.trim().trim('\uFEFF', '\u200B').trim()
      val cue = CUE_TIME_REGEX.find(line)
      when {
        cue != null -> {
          flush()
          val g = cue.groupValues
          // `[99:99]`-style cue stamps are malformed, not 99 seconds in.
          if ((g[3].toIntOrNull() ?: 99) <= 59 && (g[7].toIntOrNull() ?: 99) <= 59) {
            pendingStartMs = cueMs(g[1], g[2], g[3], g[4])
            pendingEndMs = cueMs(g[5], g[6], g[7], g[8])
          }
        }
        line.isEmpty() -> flush()
        pendingStartMs != null -> pendingText += line
        // Cue numbers, WEBVTT header and NOTE blocks before the first cue
        // (or between cues) carry no lyric text.
        else -> Unit
      }
    }
    flush()
    if (cues.size < 2) return null
    val sorted = cues.sortedBy { it.time }
    val wordSynced =
      sorted.mapIndexed { index, line ->
        val estimated = estimateWordTimings(line, sorted.getOrNull(index + 1)?.time)
        if (estimated == null) {
          line
        } else {
          line.copy(
            words = estimated.first,
            endTime = line.endTime ?: estimated.second,
          )
        }
      }
    val withGaps = withInstrumentalGaps(wordSynced)
    return Lyrics(
      synced = withGaps,
      plain = withGaps.map { it.line },
      areFromRemote = sourceType == LyricsSourceType.ONLINE,
      sourceType = sourceType,
    )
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

  /** Caps lyric text at [MAX_LRC_TEXT_CHARS], cutting at a line boundary. */
  internal fun truncateLyricsText(text: String): String {
    if (text.length <= MAX_LRC_TEXT_CHARS) return text
    val cut = text.substring(0, MAX_LRC_TEXT_CHARS)
    val lastNewline = cut.lastIndexOf('\n')
    return if (lastNewline > 0) cut.substring(0, lastNewline) else cut
  }

  private fun isValidStampParts(
    minutes: String,
    seconds: String,
    fraction: String,
  ): Boolean {
    val minuteValue = minutes.toIntOrNull() ?: return false
    val secondValue = seconds.toIntOrNull() ?: return false
    if (minuteValue !in 0..999 || secondValue !in 0..59) return false
    if (fraction.isEmpty()) return true
    return fraction.length <= 3 && (fraction.toIntOrNull() ?: -1) >= 0
  }

  /**
   * Drops malformed leading timestamps from one LRC line, keeping any
   * valid ones (`[00:10][99:99]chorus` keeps the chorus at 0:10).
   * Returns null when the line carried only malformed stamps, so the
   * caller skips it. Lines without leading stamps (plain text,
   * metadata, section headers) pass through untouched. Inside a timed
   * line, one malformed enhanced-LRC word tag strips every word tag:
   * the line falls back to line sync rather than trusting half a
   * word timeline.
   */
  internal fun sanitizeLrcLine(line: String): String? {
    var rest = line
    val validStamps = StringBuilder()
    var sawStamp = false
    while (rest.startsWith("[")) {
      val match = LRC_STAMP_LIKE_REGEX.matchAt(rest, 0) ?: break
      sawStamp = true
      if (isValidStampParts(match.groupValues[1], match.groupValues[2], match.groupValues[3])) {
        validStamps.append(match.value)
      }
      rest = rest.substring(match.value.length)
    }
    if (!sawStamp) return line
    if (validStamps.isEmpty()) return null
    val hasMalformedWordTag =
      LRC_WORD_TAG_LIKE_REGEX.findAll(rest).any { tag ->
        !isValidStampParts(tag.groupValues[1], tag.groupValues[2], tag.groupValues[3])
      }
    val body = if (hasMalformedWordTag) LRC_WORD_TAG_LIKE_REGEX.replace(rest, "") else rest
    return validStamps.toString() + body
  }

  /**
   * [line] with its word timings kept only when they are believable:
   * non-negative, non-decreasing, and within a generous window of the
   * line stamp. Otherwise the words are dropped (line-sync fallback);
   * the caller may re-estimate display timings from the line stamp.
   */
  internal fun withValidWordTimings(line: SyncedLine): SyncedLine {
    val words = line.words ?: return line
    val real = words.filter { !it.estimated && it.word.isNotBlank() }
    if (real.isEmpty()) return line
    val believable =
      real.all { it.time >= 0 } &&
        real.zipWithNext().all { (previous, next) -> next.time >= previous.time } &&
        real.first().time >= line.time - WORD_EARLY_TOLERANCE_MS &&
        real.last().time <= line.time.toLong() + WORD_LATE_TOLERANCE_MS
    return if (believable) line else line.copy(words = null)
  }

  private const val WORD_EARLY_TOLERANCE_MS = 2_000
  private const val WORD_LATE_TOLERANCE_MS = 120_000L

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
    // 60 ms: with the 100 ms poll while lyrics are visible, a 120 ms tau
    // left the rendered position visibly trailing each sample; 60 ms
    // settles inside one poll interval while still smoothing jitter.
    private const val CORRECTION_TAU_MS = 60.0
    private const val MAX_FRAME_DELTA_MS = 50.0
    private const val MIN_SPEED = 0.01
    private const val MAX_SPEED = 100.0
    private const val SPEED_CHANGE_EPSILON = 0.001
  }
}
