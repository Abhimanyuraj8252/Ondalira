/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.TtmlLyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.utils.media.LrcParser
import java.util.Locale

/** Timestamped-lyrics formats the import flow recognises. */
enum class LyricsImportFormat {
  /** `[mm:ss.xx] line` — the standard .lrc shape. */
  LRC,

  /** LRC plus `<mm:ss.xx>` word tags (.elrc / enhanced LRC). */
  ELRC,

  /**
   * Timestamps without LRC brackets, as AI tools and plain-text exports
   * commonly produce: `0:12 line`, `(00:12.34) line`, `00:12 - line`,
   * and SRT/WebVTT cues.
   */
  PLAIN_TIMESTAMPED,

  /** TTML document with timed lines. */
  TTML,
}

/** Why an import was rejected. The UI maps each reason to a clear English message. */
enum class LyricsImportFailure {
  /** Nothing (or only whitespace/metadata) was supplied. */
  EMPTY,

  /** Larger than [LyricsImporter.MAX_IMPORT_BYTES]; rejected before parsing. */
  TOO_LARGE,

  /** Binary/garbled content that is not readable lyric text. */
  UNREADABLE,

  /** Readable lyrics, but no line carries a timestamp. */
  NO_TIMESTAMPS,

  /** Fewer than [LyricsImporter.MIN_TIMED_LINES] timestamped lines. */
  TOO_FEW_TIMED_LINES,

  /** Timestamps exist but do not move (e.g. every line stamped 00:00). */
  TIMESTAMPS_NOT_MOVING,

  /** No track is loaded to attach the import to. */
  NO_TRACK,

  /** Valid lyrics, but saving them for this song failed. */
  SAVE_FAILED,
}

sealed interface LyricsImportOutcome {
  data class Success(
    val lyrics: Lyrics,
    val format: LyricsImportFormat,
    /** Non-blank lines that carry a usable timestamp. */
    val timedLineCount: Int,
    /** Non-blank lines without a timestamp (merged into a neighbour or dropped by the parser). */
    val untimedLineCount: Int,
    val lastTimestampMs: Int,
    /** Last stamp runs well past the track length: likely a different edit/song. Still imported. */
    val beyondDurationWarning: Boolean,
  ) : LyricsImportOutcome

  data class Failure(
    val reason: LyricsImportFailure,
  ) : LyricsImportOutcome
}

/**
 * Validation + normalisation for user-imported timestamped lyrics.
 *
 * The owner flow: embedded lyrics often have no timestamps, so the user
 * downloads the current text, asks any AI tool (e.g. Gemini) to add a
 * `[mm:ss.xx]` stamp per line, and brings the result back as a file or
 * pasted text. This object is the gate before anything is saved:
 * format detection, plain-timestamp normalisation, a 512 KiB size
 * guard, timed-line counting and clear failure reasons. It never
 * throws on malformed input and never touches storage — the caller
 * persists only a [LyricsImportOutcome.Success], so the lyrics already
 * on screen survive every rejected import untouched.
 *
 * Parsing itself stays in [LrcParser]/LyricsUtils (the one parser every
 * source flows through); this layer only prepares AI/plain shapes that
 * parser deliberately does not guess at, then grades the result.
 */
object LyricsImporter {
  /** Hard import size guard: 512 KiB of UTF-8 text. */
  const val MAX_IMPORT_BYTES = 512 * 1024

  /** One stamped line cannot follow a song; two is the smallest usable sync. */
  const val MIN_TIMED_LINES = 2

  /** Stamps this far past the track end earn a "different edit?" warning. */
  const val BEYOND_DURATION_GRACE_MS = 30_000

  // [mm:ss.xx] / [mm:ss] at line start (the LRC shape the parser accepts).
  private val LRC_LINE_STAMP = Regex("""^\s*\[\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?]""")

  // <mm:ss.xx> word tag anywhere in a line (enhanced LRC).
  private val WORD_TAG = Regex("""<\d{1,3}:[0-5]\d(?:[.:]\d{1,3})?>""")

  // SRT/WebVTT cue arrow.
  private val CUE_ARROW = Regex("""\d{1,2}:\d{2}(?::\d{2})?[.,]\d{1,3}\s*-->""")

  /**
   * Plain timestamped line: `0:12 text`, `00:12.34 text`, `(0:12) text`,
   * `[0:12] text` (single-digit seconds the LRC parser rejects),
   * `00:12 - text`. Seconds must be 00-59 so ordinary lines such as
   * "3:45 AM train" are still only normalised when a whole file uses
   * this shape (see [normalize]).
   */
  private val PLAIN_STAMP_LINE =
    Regex("""^\s*[\[(]?\s*(\d{1,3}):([0-5]\d|\d(?!\d))(?:[.:](\d{1,3}))?\s*[\])]?\s*(?:[-–—]\s*)?(\S.*)$""")

  /**
   * Validates [text] as importable timestamped lyrics for a track of
   * [durationSeconds] (0 = unknown). Pure and total: any input yields
   * an outcome, never an exception.
   */
  fun validate(
    text: String?,
    durationSeconds: Int = 0,
  ): LyricsImportOutcome {
    if (text.isNullOrBlank()) return LyricsImportOutcome.Failure(LyricsImportFailure.EMPTY)
    if (exceedsSizeCap(text)) {
      return LyricsImportOutcome.Failure(LyricsImportFailure.TOO_LARGE)
    }
    if (looksBinary(text)) return LyricsImportOutcome.Failure(LyricsImportFailure.UNREADABLE)

    val cleaned = stripCodeFences(text.removePrefix("\uFEFF"))
    if (cleaned.isBlank()) return LyricsImportOutcome.Failure(LyricsImportFailure.EMPTY)

    val format = detectFormat(cleaned)
    // SRT/WebVTT cues already parse as synced lyrics; rewriting their
    // cue lines as plain stamps would break them, so they pass through.
    val normalized =
      if (format == LyricsImportFormat.PLAIN_TIMESTAMPED && !CUE_ARROW.containsMatchIn(cleaned)) {
        normalizePlainStamps(cleaned)
      } else {
        cleaned
      }
    val parsed = LrcParser.parse(normalized, LyricsSourceType.IMPORTED)

    val timedLines = parsed.synced.orEmpty().filter { it.line.isNotBlank() }
    if (timedLines.isEmpty()) {
      val hasText = parsed.plain.orEmpty().any { it.isNotBlank() }
      return LyricsImportOutcome.Failure(
        if (hasText) LyricsImportFailure.NO_TIMESTAMPS else LyricsImportFailure.EMPTY,
      )
    }
    if (timedLines.size < MIN_TIMED_LINES) {
      return LyricsImportOutcome.Failure(LyricsImportFailure.TOO_FEW_TIMED_LINES)
    }
    // Stamps that do not move (all 00:00, or a handful of moments for a
    // whole song) grade PLAIN in Lyrics.timing() and cannot highlight.
    // The distinct-stamp check also catches the parser's translation
    // merge collapsing same-stamp lines into fewer entries.
    if (timedLines.mapTo(HashSet()) { it.time }.size < 2 ||
      parsed.timing() == LyricsTiming.PLAIN
    ) {
      return LyricsImportOutcome.Failure(LyricsImportFailure.TIMESTAMPS_NOT_MOVING)
    }

    val lastTimestampMs = timedLines.maxOf { it.time }
    val durationMs = durationSeconds.toLong() * 1000L
    return LyricsImportOutcome.Success(
      lyrics =
        parsed.copy(
          areFromRemote = false,
          sourceType = LyricsSourceType.IMPORTED,
          estimatedTiming = false,
        ),
      format = format,
      timedLineCount = timedLines.size,
      untimedLineCount = countUntimedLines(cleaned, format),
      lastTimestampMs = lastTimestampMs,
      beyondDurationWarning =
        durationMs > 0 && lastTimestampMs > durationMs + BEYOND_DURATION_GRACE_MS,
    )
  }

  /**
   * True when [text] is larger than [MAX_IMPORT_BYTES] as UTF-8.
   *
   * Pure and allocation-free: counts bytes with an early exit instead
   * of encoding the whole string, so checking an oversized paste does
   * not itself allocate a second copy of it. The paste field calls
   * this on every change to keep unbounded text out of the UI (and
   * out of saved state) in the first place; [validate] re-checks as
   * the final gate for both file and paste imports.
   */
  fun exceedsSizeCap(text: String): Boolean {
    // Every char is at least one UTF-8 byte, so length alone can
    // settle oversized ASCII without scanning.
    if (text.length > MAX_IMPORT_BYTES) return true
    var bytes = 0
    var index = 0
    while (index < text.length) {
      val char = text[index]
      bytes += when {
        char.code < 0x80 -> 1
        char.code < 0x800 -> 2
        char.isHighSurrogate() &&
          index + 1 < text.length &&
          text[index + 1].isLowSurrogate() -> {
          index++ // consume the pair: 4 bytes for both chars
          4
        }
        // Lone surrogate: the UTF-8 encoder emits one replacement byte.
        char.isSurrogate() -> 1
        else -> 3
      }
      if (bytes > MAX_IMPORT_BYTES) return true
      index++
    }
    return false
  }

  /**
   * Plain lyric text of [lyrics] for the download/copy step of the
   * import flow: one line per row, no timestamps, so an AI tool can
   * stamp it. Blank (instrumental gap) lines are dropped.
   */
  fun exportPlainText(lyrics: Lyrics): String {
    val lines =
      lyrics.plain?.takeIf { it.any { line -> line.isNotBlank() } }
        ?: lyrics.synced.orEmpty().map { it.line }
    return lines
      .map { it.replace('\n', ' ').trim() }
      .filter { it.isNotEmpty() && it != "•••" }
      .joinToString("\n")
  }

  /** Timestamped `.lrc` text of [lyrics] for the download step (plain text when untimed). */
  fun exportLrcText(lyrics: Lyrics): String = LrcParser.serialize(lyrics)

  private fun detectFormat(text: String): LyricsImportFormat {
    if (TtmlLyrics.looksLike(text)) return LyricsImportFormat.TTML
    var lrcLines = 0
    var plainStampedLines = 0
    var hasWordTags = false
    var hasCues = false
    for (rawLine in text.lineSequence()) {
      val line = rawLine.trim()
      if (line.isEmpty()) continue
      if (CUE_ARROW.containsMatchIn(line)) hasCues = true
      if (LRC_LINE_STAMP.containsMatchIn(line)) {
        lrcLines++
        if (WORD_TAG.containsMatchIn(line)) hasWordTags = true
      } else if (PLAIN_STAMP_LINE.matches(line)) {
        plainStampedLines++
      }
    }
    return when {
      lrcLines >= MIN_TIMED_LINES && hasWordTags -> LyricsImportFormat.ELRC
      lrcLines >= MIN_TIMED_LINES -> LyricsImportFormat.LRC
      hasCues || plainStampedLines >= MIN_TIMED_LINES -> LyricsImportFormat.PLAIN_TIMESTAMPED
      // A single LRC-stamped line still parses as LRC; validation then
      // reports TOO_FEW_TIMED_LINES instead of NO_TIMESTAMPS.
      lrcLines == 1 -> LyricsImportFormat.LRC
      else -> LyricsImportFormat.PLAIN_TIMESTAMPED
    }
  }

  /**
   * Rewrites plain timestamped lines to `[mm:ss.xx]text`. Only lines
   * matching the full plain-stamp shape are touched; everything else
   * (metadata, AI chatter, untimed lines) passes through for the
   * parser to grade. Callers only run this when the file as a whole
   * uses the plain shape, so a stray "3:45" lyric line inside an LRC
   * file is never rewritten.
   */
  private fun normalizePlainStamps(text: String): String =
    text.lineSequence().joinToString("\n") { rawLine ->
      val match = PLAIN_STAMP_LINE.matchEntire(rawLine.trim()) ?: return@joinToString rawLine
      // A line that is already valid LRC keeps its exact stamps/word tags.
      if (LRC_LINE_STAMP.containsMatchIn(rawLine)) return@joinToString rawLine
      val minutes = match.groupValues[1].toIntOrNull() ?: return@joinToString rawLine
      val seconds = match.groupValues[2].toIntOrNull() ?: return@joinToString rawLine
      val fraction = match.groupValues[3]
      val centiseconds =
        when (fraction.length) {
          0 -> 0
          1 -> fraction.toInt() * 10
          2 -> fraction.toInt()
          else -> fraction.take(2).toInt()
        }
      val body = match.groupValues[4].trim()
      if (body.isEmpty()) {
        rawLine
      } else {
        String.format(Locale.ROOT, "[%02d:%02d.%02d]%s", minutes, seconds, centiseconds, body)
      }
    }

  /** Non-blank lines carrying no stamp of the detected [format]'s shape. */
  private fun countUntimedLines(
    text: String,
    format: LyricsImportFormat,
  ): Int {
    if (format == LyricsImportFormat.TTML) return 0
    return text.lineSequence().count { rawLine ->
      val line = rawLine.trim()
      line.isNotEmpty() &&
        !LRC_LINE_STAMP.containsMatchIn(line) &&
        !PLAIN_STAMP_LINE.matches(line) &&
        !CUE_ARROW.containsMatchIn(line) &&
        !line.startsWith("[") // [ti:...] metadata and friends
    }
  }

  /** AI answers often arrive wrapped in a Markdown code fence; unwrap one layer. */
  private fun stripCodeFences(text: String): String {
    val lines = text.trim().lines()
    if (lines.size < 2) return text
    val first = lines.first().trim()
    val last = lines.last().trim()
    if (!first.startsWith("```")) return text
    val body = if (last == "```") lines.subList(1, lines.lastIndex) else lines.drop(1)
    return body.joinToString("\n")
  }

  /** Control-character soup (a binary file renamed .lrc) is not lyric text. */
  private fun looksBinary(text: String): Boolean {
    var control = 0
    var sampled = 0
    for (char in text) {
      if (sampled >= 8192) break
      sampled++
      if (char.code < 0x20 && char != '\n' && char != '\r' && char != '\t') control++
      if (char.code == 0xFFFD) control++
    }
    return sampled > 0 && control * 20 > sampled // >5% control characters
  }
}
