/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.domain.lyrics

/**
 * Core lyrics vocabulary for the sync/offset engine.
 *
 * These are aliases and thin wrappers over the models the app already
 * stores and renders ([SyncedLine], [SyncedWord], [Lyrics],
 * [LyricsTiming]) — not a second lyrics system. New core code (parser,
 * offset matcher, alignment hooks) speaks in these names; existing UI,
 * providers and persistence keep using the originals, and the two are
 * the same types at compile time.
 */

/** One timed lyric line; see [SyncedLine] for the stored shape. */
typealias LyricLine = SyncedLine

/** One timed word/syllable inside a [LyricLine]; see [SyncedWord]. */
typealias WordToken = SyncedWord

/** How closely a [LyricsRecord] follows the singing. Mirrors [LyricsTiming]. */
enum class SyncType {
  NONE,
  LINE,
  PARTIAL_WORD,
  WORD,
}

fun LyricsTiming.toSyncType(): SyncType =
  when (this) {
    LyricsTiming.PLAIN -> SyncType.NONE
    LyricsTiming.LINE -> SyncType.LINE
    LyricsTiming.PARTIAL_WORD -> SyncType.PARTIAL_WORD
    LyricsTiming.WORD -> SyncType.WORD
  }

/**
 * The timing correction applied on top of a lyrics record.
 *
 * Sign convention (the core engine's, used by the offset matcher and by
 * [effectivePositionMs]): a **positive** [appliedOffsetMs] means the
 * singing is heard that much *later* than the lyric stamps say, so the
 * highlight is delayed:
 *
 * ```
 * effectivePositionMs = player.currentPosition - appliedOffsetMs
 * ```
 *
 * Note this is the opposite sign of the legacy per-track UI offset
 * (`LyricsSyncOffsetStore`, where positive lights lines earlier and the
 * shift is *added* to the position). Convert at the boundary with
 * [toLegacySyncOffsetMs] / [fromLegacySyncOffsetMs]; never pass one
 * convention where the other is expected. The legacy store also clamps
 * to ±10s, so an auto-matched offset beyond that cannot round-trip
 * through it unchanged — [OffsetConfig] itself holds the full ±30s.
 */
data class OffsetConfig(
  val appliedOffsetMs: Int = 0,
) {
  /** [appliedOffsetMs] bounded to ±[MAX_OFFSET_MS]; safe for any input. */
  val clampedOffsetMs: Int get() = clamp(appliedOffsetMs)

  /** Media position mapped onto the lyrics timeline. */
  fun effectivePositionMs(playerPositionMs: Long): Long = playerPositionMs - clampedOffsetMs.toLong()

  /** Inverse of [effectivePositionMs]: where to seek so [lyricsMs] is heard on its stamp. */
  fun mediaPositionForLyricsMs(lyricsMs: Long): Long = lyricsMs + clampedOffsetMs.toLong()

  /** The same correction in the legacy UI/store sign convention (positive = earlier). */
  fun toLegacySyncOffsetMs(): Int = -clampedOffsetMs

  companion object {
    /** Hard bound either way; beyond this the "offset" is a different edit, not drift. */
    const val MAX_OFFSET_MS = 30_000

    fun clamp(offsetMs: Int): Int = offsetMs.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)

    fun clamp(offsetMs: Long): Int = offsetMs.coerceIn(-MAX_OFFSET_MS.toLong(), MAX_OFFSET_MS.toLong()).toInt()

    /** A config with [offsetMs] already clamped; prefer this over the raw constructor. */
    fun of(offsetMs: Int): OffsetConfig = OffsetConfig(clamp(offsetMs))

    fun of(offsetMs: Long): OffsetConfig = OffsetConfig(clamp(offsetMs))

    fun fromLegacySyncOffsetMs(legacySyncOffsetMs: Int): OffsetConfig =
      of(-legacySyncOffsetMs.toLong())
  }
}

/**
 * One track's lyrics plus the correction that aligns them, as the core
 * engine hands it around. [rawText] is the untouched source text when
 * known: offset matching and parsing never mutate it, so a record can
 * always be re-derived or re-matched from the original.
 */
data class LyricsRecord(
  /** Stable identity of the track these lyrics belong to (never a raw path in logs). */
  val trackKey: String,
  val lyrics: Lyrics,
  val offset: OffsetConfig = OffsetConfig(),
  val rawText: String? = null,
  /** Provider that supplied the lyrics, when known (e.g. for per-source offsets). */
  val providerName: String? = null,
) {
  val syncType: SyncType get() = lyrics.timing().toSyncType()

  val lines: List<LyricLine> get() = lyrics.synced.orEmpty()

  /** `player.currentPosition - appliedOffsetMs`, the position lines are matched against. */
  fun effectivePositionMs(playerPositionMs: Long): Long = offset.effectivePositionMs(playerPositionMs)

  /** Index of the line active at [playerPositionMs] under this record's offset, or -1. */
  fun activeLineIndex(playerPositionMs: Long): Int =
    lines.activeIndexAt(effectivePositionMs(playerPositionMs))

  fun withOffset(newOffset: OffsetConfig): LyricsRecord = copy(offset = newOffset)
}

/**
 * Last index whose stamp is at or before [effectivePositionMs], or -1.
 * Binary search (callers run this per frame); stamps must be
 * non-decreasing, which every producer guarantees by sorting, and
 * duplicate stamps resolve to the last duplicate.
 */
fun List<LyricLine>.activeIndexAt(effectivePositionMs: Long): Int {
  var low = 0
  var high = lastIndex
  var active = -1
  while (low <= high) {
    val middle = (low + high) ushr 1
    if (this[middle].time.toLong() <= effectivePositionMs) {
      active = middle
      low = middle + 1
    } else {
      high = middle - 1
    }
  }
  return active
}

/** Word-level twin of [activeIndexAt] for one line's tokens. */
fun List<WordToken>.activeWordIndexAt(effectivePositionMs: Long): Int {
  var low = 0
  var high = lastIndex
  var active = -1
  while (low <= high) {
    val middle = (low + high) ushr 1
    if (this[middle].time.toLong() <= effectivePositionMs) {
      active = middle
      low = middle + 1
    } else {
      high = middle - 1
    }
  }
  return active
}

/**
 * One recognised speech segment from an alignment/transcription engine
 * (e.g. a Whisper plugin), on the media timeline. This is the input the
 * offset matcher anchors lyric lines against; it is deliberately not a
 * lyric line, because recognised text is evidence, not display text.
 */
data class TranscriptSegment(
  val text: String,
  val startMs: Long,
  val endMs: Long = startMs,
)
