/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.abs

/**
 * Four-layer lyrics sync pipeline facade (v6 round).
 *
 * This does not replace [LyricsRepository]'s provider race or
 * [io.github.abhimanyuraj8252.ondalira.utils.media.EmbeddedLyricsExtractor]'s candidate
 * ranking — it classifies what those already produce, adds the duration
 * gate LRCLIB answers must pass before they may be applied blindly, and
 * owns the user-control math (offset, sync-from-here, tap-to-sync) plus
 * export/backup. Layers, in the order [resolve] consults them:
 *
 * - L1 local: sidecar `.lrc`/`.elrc`/TTML and embedded SYLT/USLT/Vorbis
 *   tags (read by the extractor), plus the Room cache
 *   ([LyricsRoomCache]) keyed by a stable hash of URI + duration.
 *   Plain embedded text is kept as [LyricsSyncSource.UNSYNCED_EMBEDDED],
 *   never discarded — it is still the song's own words.
 * - L2 online: LRCLIB (and the other providers behind the repository),
 *   duration-aware: a candidate whose duration differs from the playing
 *   track by more than [LyricsSyncMath.AUTO_ACCEPT_DURATION_DIFF_SECONDS]
 *   is badged [LyricsSyncBadge.DURATION_MISMATCH] and is never
 *   auto-applied; the user may still apply it explicitly.
 * - L3 repair hooks: [AutoFixOffsetHook] and [SmartAlignHook], bound to
 *   the Phase A envelope estimator (`LyricsAutoSyncEngine`, no model).
 *   Both stay optional in the type so tests can run unbound; the UI
 *   shows them as unavailable instead of pretending when they are.
 * - L4 user control: per-song source + offset remember, real-time offset
 *   steps, one-tap sync-from-here and the tap-to-sync editor.
 */
enum class LyricsSyncSource(
  val label: String,
) {
  SIDECAR("Sidecar file"),
  ROOM_CACHE("Saved on this device"),
  EMBEDDED_SYNCED("Embedded in file"),
  UNSYNCED_EMBEDDED("Embedded text (untimed)"),
  EDITED("Your edits"),
  IMPORTED("Imported"),
  AUTO_SYNCED("Saved synced copy"),
  LRCLIB("LRCLIB"),
  ONLINE("Online"),
  ESTIMATED("Estimated on device"),
}

enum class LyricsSyncBadge(
  val label: String,
) {
  WORD_SYNCED("Word synced"),
  LINE_SYNCED("Line synced"),
  PLAIN_TEXT("Plain text"),
  DURATION_MATCH("Duration match"),
  DURATION_MISMATCH("Duration mismatch"),
  DURATION_UNKNOWN("Duration unknown"),
  CACHED("Cached"),
  IMPORTED("Imported"),
  USER_OFFSET("Your offset applied"),
  ESTIMATED_TIMING("Estimated timing"),
}

enum class DurationVerdict {
  /** Within tolerance (or a duration is unknown): safe to apply automatically. */
  AUTO_ACCEPT,

  /** A different edit of the song: badge it, never apply it blindly. */
  DURATION_MISMATCH,
}

/** One lyrics answer from one layer, with everything the comparison sheet shows. */
data class LyricsCandidate(
  val source: LyricsSyncSource,
  val lyrics: Lyrics,
  /** Duration the source claims for its recording, seconds; null when it does not say. */
  val candidateDurationSeconds: Double? = null,
  /** Human label for the row (provider name, file name, ...). */
  val label: String = source.label,
) {
  fun badges(
    trackDurationSeconds: Int,
    userOffsetMs: Int = 0,
  ): List<LyricsSyncBadge> =
    buildList {
      when (lyrics.timing()) {
        LyricsTiming.WORD, LyricsTiming.PARTIAL_WORD -> add(LyricsSyncBadge.WORD_SYNCED)
        LyricsTiming.LINE -> add(LyricsSyncBadge.LINE_SYNCED)
        LyricsTiming.PLAIN -> add(LyricsSyncBadge.PLAIN_TEXT)
      }
      if (lyrics.estimatedTiming) add(LyricsSyncBadge.ESTIMATED_TIMING)
      when {
        candidateDurationSeconds == null || candidateDurationSeconds <= 0 || trackDurationSeconds <= 0 ->
          add(LyricsSyncBadge.DURATION_UNKNOWN)
        LyricsSyncMath.durationVerdict(trackDurationSeconds, candidateDurationSeconds) ==
          DurationVerdict.AUTO_ACCEPT -> add(LyricsSyncBadge.DURATION_MATCH)
        else -> add(LyricsSyncBadge.DURATION_MISMATCH)
      }
      if (source == LyricsSyncSource.ROOM_CACHE) add(LyricsSyncBadge.CACHED)
      if (source == LyricsSyncSource.IMPORTED) add(LyricsSyncBadge.IMPORTED)
      if (userOffsetMs != 0) add(LyricsSyncBadge.USER_OFFSET)
    }

  fun verdict(trackDurationSeconds: Int): DurationVerdict =
    LyricsSyncMath.durationVerdict(trackDurationSeconds, candidateDurationSeconds)
}

/**
 * Result of the one-tap "Sync automatically" action: fetch synced
 * lyrics online (LRCLIB, duration-gated) and save them for this song
 * so the highlight works offline. A duration mismatch is reported,
 * never applied or saved, until the user explicitly applies it.
 */
/** Why fetched synced lyrics were applied for this session only, not saved. */
enum class LyricsAutoSyncSessionReason {
  /** The timing could not be measured confidently against the local audio. */
  LOW_CONFIDENCE,

  /** The timing drifts across the song; saving it would bake the drift in. */
  DRIFT,

  /** Streaming track: no local audio to measure against. */
  NOT_LOCAL_FILE,

  /** The local file could not be decoded for measurement. */
  DECODE_FAILED,
}

sealed interface LyricsAutoSyncOutcome {
  /**
   * Synced lyrics applied now and saved for this song. Saving only
   * happens after the timing was measured against the local audio:
   * [measuredDelayMs] is the singing delay found (core sign, positive =
   * lyrics ran ahead) and the saved copy carries the correcting offset,
   * unless [alreadyInSync] (nothing needed correcting) or
   * [manualOffsetKept] (the user's own offset was left untouched).
   */
  data class Applied(
    val timedLineCount: Int,
    val sourceLabel: String,
    val measuredDelayMs: Int? = null,
    val alreadyInSync: Boolean = false,
    val manualOffsetKept: Boolean = false,
  ) : LyricsAutoSyncOutcome

  /**
   * Synced lyrics applied for this session only. Their timing could not
   * be verified against the audio, so they are deliberately NOT saved
   * permanently — unverified timing must never become the song's truth.
   */
  data class AppliedSessionOnly(
    val timedLineCount: Int,
    val sourceLabel: String,
    val reason: LyricsAutoSyncSessionReason,
  ) : LyricsAutoSyncOutcome

  /** Found, but a different edit: badge/warn first, apply only on explicit tap. */
  data class DurationMismatch(
    val candidate: LyricsCandidate,
    val trackDurationSeconds: Int,
  ) : LyricsAutoSyncOutcome

  /** Online source has this song's words but without timestamps. */
  data object PlainOnly : LyricsAutoSyncOutcome

  /** No usable synced lyrics found online for this song. */
  data object NotFound : LyricsAutoSyncOutcome

  /** The online source could not be reached right now. */
  data object Unavailable : LyricsAutoSyncOutcome

  /** No track is loaded to sync. */
  data object NoTrack : LyricsAutoSyncOutcome

  /** Synced lyrics were found but saving them for this song failed. */
  data object SaveFailed : LyricsAutoSyncOutcome
}

/**
 * When the lyrics screen offers the sync-options card (Sync
 * automatically / Import / Tap-to-Sync): the song's own lyrics carry
 * no real timestamps — plain text or on-device estimated timing — so
 * the highlight cannot follow the singing offline. A saved synced
 * copy (edited/imported/auto-synced) sits in the embedded slot and
 * grades LINE or better, hiding the card. Online synced lyrics
 * showing right now do not hide it: they are not saved for this song
 * yet, which is exactly the offline gap the card closes.
 */
object LyricsSyncOptionsPolicy {
  fun needsSyncOptions(
    embedded: Lyrics?,
    active: Lyrics?,
    isLoading: Boolean,
  ): Boolean {
    if (isLoading) return false
    val embeddedValid = embedded?.takeIf { it.isValid() }
    val activeValid = active?.takeIf { it.isValid() }
    if (embeddedValid == null && activeValid == null) return false
    val embeddedUnsynced = embeddedValid != null && embeddedValid.timing() == LyricsTiming.PLAIN
    val activeUnsynced = activeValid != null && activeValid.timing() == LyricsTiming.PLAIN
    return embeddedUnsynced || activeUnsynced
  }
}

/** The track a resolve/contribute/export acts on. */
data class LyricsTrackRef(
  val mediaUri: String,
  val title: String,
  val artist: String,
  val album: String? = null,
  val durationSeconds: Int = 0,
)

/**
 * Offset math, in one place so every surface agrees.
 *
 * Two sign conventions meet here and must not be mixed up:
 * - A *timestamp shift* moves the lyric stamps themselves:
 *   `effectiveStamp = originalStamp + shift`. Sync-from-here computes
 *   exactly this: `shift = currentPosition - line.originalTimestamp`.
 * - The app's stored/highlight offset ([LyricsSyncOffset], read as
 *   `targetTime = position + offset`) is the negation of the shift:
 *   shifting stamps later by 2 s is the same as looking 2 s earlier in
 *   the lyrics. Positive stored offset = lines light up earlier.
 */
object LyricsSyncMath {
  /** LRCLIB answers within this many seconds of the track may auto-apply. */
  const val AUTO_ACCEPT_DURATION_DIFF_SECONDS = 2.5

  /** Tap-to-sync reaction-latency compensation, applied only when its toggle is on. */
  const val TAP_LATENCY_COMPENSATION_MS = 200L

  fun durationVerdict(
    trackDurationSeconds: Int,
    candidateDurationSeconds: Double?,
  ): DurationVerdict {
    if (trackDurationSeconds <= 0 || candidateDurationSeconds == null || candidateDurationSeconds <= 0) {
      return DurationVerdict.AUTO_ACCEPT
    }
    return if (abs(candidateDurationSeconds - trackDurationSeconds) <= AUTO_ACCEPT_DURATION_DIFF_SECONDS) {
      DurationVerdict.AUTO_ACCEPT
    } else {
      DurationVerdict.DURATION_MISMATCH
    }
  }

  /** Timestamp shift that makes [lineOriginalTimestampMs] land exactly on [currentPositionMs]. */
  fun syncFromHereShiftMs(
    currentPositionMs: Long,
    lineOriginalTimestampMs: Long,
  ): Long = currentPositionMs - lineOriginalTimestampMs

  /** Stored/highlight offset for a timestamp [shiftMs] (see the sign note above), clamped. */
  fun storedOffsetForShiftMs(shiftMs: Long): Int =
    LyricsSyncOffset.clamp((-shiftMs).coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong()).toInt())

  /** Stored/highlight offset that syncs [lineOriginalTimestampMs] to [currentPositionMs] in one tap. */
  fun syncFromHereStoredOffsetMs(
    currentPositionMs: Long,
    lineOriginalTimestampMs: Long,
  ): Int = storedOffsetForShiftMs(syncFromHereShiftMs(currentPositionMs, lineOriginalTimestampMs))

  /**
   * The stamp a tap-to-sync tap records: the exact current position,
   * minus the reaction-latency compensation only when [latencyCompensation]
   * is on. Never negative.
   */
  fun tapStampMs(
    currentPositionMs: Long,
    latencyCompensation: Boolean,
  ): Long =
    (currentPositionMs - if (latencyCompensation) TAP_LATENCY_COMPENSATION_MS else 0L)
      .coerceAtLeast(0L)

  /** Fine-slider position for [offsetMs]: the slider spans ±2 s in 10 ms steps. */
  fun sliderValueForOffsetMs(offsetMs: Int): Float = offsetMs.coerceIn(-SLIDER_RANGE_MS, SLIDER_RANGE_MS).toFloat()

  fun offsetMsForSliderValue(value: Float): Int =
    LyricsSyncOffset.clamp((value / SLIDER_STEP_MS).toInt() * SLIDER_STEP_MS)

  const val SLIDER_RANGE_MS = 2_000
  const val SLIDER_STEP_MS = 10
}

/**
 * Monotonic playback position for the lyrics surfaces.
 *
 * Polls of `player.currentPosition` can jitter backwards by a few
 * milliseconds; the rendered position must not. A backward jump larger
 * than [SEEK_JUMP_MS], an explicit seek, or a speed change re-baselines
 * the tracker, and the caller recomputes the active line by binary
 * search (LyricsUtils.getActiveLineIndex) at the new position.
 */
class MonotonicPositionTracker {
  private var lastMs: Long = Long.MIN_VALUE
  private var lastSpeed: Float = 1f

  /** Returns the position to render for this sample. */
  fun onSample(
    positionMs: Long,
    speed: Float = 1f,
    seeking: Boolean = false,
  ): Long {
    val speedChanged = speed != lastSpeed
    lastSpeed = speed
    val rebaseline =
      seeking || speedChanged || lastMs == Long.MIN_VALUE || positionMs < lastMs - SEEK_JUMP_MS
    lastMs = if (rebaseline) positionMs else maxOf(lastMs, positionMs)
    return lastMs
  }

  fun reset() {
    lastMs = Long.MIN_VALUE
    lastSpeed = 1f
  }

  companion object {
    /** Backward movement beyond this is a seek, not poll jitter. */
    const val SEEK_JUMP_MS = 1_500L
  }
}

/** L3 hook: estimates a constant offset for [candidate] from the local audio. */
fun interface AutoFixOffsetHook {
  /** Stored-offset correction in ms, or null when it cannot tell. Runs off the main thread. */
  suspend fun estimateOffsetMs(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
  ): Int?
}

/** L3 hook: beta smart alignment of untimed/plain lyrics against the audio. */
fun interface SmartAlignHook {
  /** Aligned lyrics (estimated timing), or null when unavailable. Runs off the main thread. */
  suspend fun align(
    track: LyricsTrackRef,
    plain: Lyrics,
  ): Lyrics?
}

/** What one [LyricsSyncManager.resolve] pass found, layer by layer. */
data class LyricsSyncResolution(
  val candidates: List<LyricsCandidate>,
  /** The candidate safe to show without asking: best local, else duration-matched online. */
  val autoApplied: LyricsCandidate?,
  /** Remembered per-song choice (source + offset), when the user made one before. */
  val rememberedSource: LyricsSyncSource? = null,
  val rememberedOffsetMs: Int = 0,
)

/**
 * Orchestrates the four layers over injected sources so each layer stays
 * replaceable and unit-testable. All work runs on IO/Default; cancelling
 * the calling job (track switch) cancels every layer with it.
 */
class LyricsSyncManager(
  private val cache: LyricsSyncCache? = null,
  private val autoFixOffset: AutoFixOffsetHook? = null,
  private val smartAlign: SmartAlignHook? = null,
) {
  val autoFixAvailable: Boolean get() = autoFixOffset != null
  val smartAlignAvailable: Boolean get() = smartAlign != null

  /**
   * Classifies already-fetched layer answers and picks the one that may
   * be applied without asking. [local] is L1 (sidecar/embedded/edited,
   * plain embedded included), [online] is L2. A duration-mismatched
   * online candidate is returned for the comparison sheet but is never
   * [LyricsSyncResolution.autoApplied] while any local answer exists,
   * and never auto-applied at all when it is the only answer either —
   * the sheet asks first.
   */
  suspend fun resolve(
    track: LyricsTrackRef,
    local: List<LyricsCandidate>,
    online: List<LyricsCandidate>,
  ): LyricsSyncResolution =
    withContext(Dispatchers.Default) {
      currentCoroutineContext().ensureActive()
      val cached = cache?.read(track)
      val remembered = cache?.rememberedChoice(track)
      val all =
        buildList {
          addAll(local.filter { it.lyrics.isValid() })
          if (cached != null && none { it.source == cached.source }) add(cached)
          addAll(online.filter { it.lyrics.isValid() })
        }
      // A remembered estimated/untimed source never beats a real synced
      // candidate: estimated stamps are a guess, and remembering the
      // guess must not displace supplied timing on later plays.
      val hasSyncedCandidate =
        all.any {
          !it.lyrics.estimatedTiming &&
            it.lyrics.timing() >= LyricsTiming.LINE &&
            it.verdict(track.durationSeconds) == DurationVerdict.AUTO_ACCEPT
        }
      val autoApplied =
        all.firstOrNull {
          it.source == remembered?.first &&
            it.verdict(track.durationSeconds) == DurationVerdict.AUTO_ACCEPT &&
            (
              !hasSyncedCandidate ||
                (
                  !it.lyrics.estimatedTiming &&
                    it.lyrics.timing() >= LyricsTiming.LINE &&
                    it.source != LyricsSyncSource.ESTIMATED &&
                    it.source != LyricsSyncSource.UNSYNCED_EMBEDDED
                )
            )
        }
          ?: all
            .filter {
              it.source != LyricsSyncSource.LRCLIB &&
                it.source != LyricsSyncSource.ONLINE &&
                it.source != LyricsSyncSource.ESTIMATED &&
                it.source != LyricsSyncSource.UNSYNCED_EMBEDDED &&
                !it.lyrics.estimatedTiming
            }.maxWithOrNull(compareBy<LyricsCandidate> { it.lyrics.timing() }.thenBy { -it.source.ordinal })
            ?.takeIf { it.lyrics.timing() >= LyricsTiming.LINE }
          ?: all.firstOrNull {
            (it.source == LyricsSyncSource.LRCLIB || it.source == LyricsSyncSource.ONLINE) &&
              it.verdict(track.durationSeconds) == DurationVerdict.AUTO_ACCEPT &&
              !it.lyrics.estimatedTiming &&
              it.lyrics.timing() >= LyricsTiming.LINE
          }
          // Estimated/untimed only when nothing synced exists at all.
          ?: all.firstOrNull { it.source == LyricsSyncSource.ESTIMATED }
          ?: all.firstOrNull { it.source == LyricsSyncSource.UNSYNCED_EMBEDDED }
      LyricsSyncResolution(
        candidates = all,
        autoApplied = autoApplied,
        rememberedSource = remembered?.first,
        rememberedOffsetMs = remembered?.second ?: 0,
      )
    }

  /** L3: estimated offset correction, or null when the hook is unbound/unsure. */
  suspend fun autoFixOffsetMs(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
  ): Int? =
    try {
      withContext(Dispatchers.Default) { autoFixOffset?.estimateOffsetMs(track, candidate) }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      null
    }

  /** L3 beta: smart-align plain lyrics, or null when the hook is unbound/unsure. */
  suspend fun smartAlign(
    track: LyricsTrackRef,
    plain: Lyrics,
  ): Lyrics? =
    try {
      withContext(Dispatchers.Default) { smartAlign?.align(track, plain) }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      null
    }

  /** Remembers the user's per-song source + offset (L4) and caches the lyrics (L1). */
  suspend fun rememberChoice(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
    offsetMs: Int,
  ) {
    withContext(Dispatchers.IO) {
      cache?.write(track, candidate, LyricsSyncOffset.clamp(offsetMs))
    }
  }
}

/** L1 Room-cache seam; [LyricsRoomCache] is the real implementation. */
interface LyricsSyncCache {
  suspend fun read(track: LyricsTrackRef): LyricsCandidate?

  /** Per-song remembered (source, offsetMs), or null when the user never chose. */
  suspend fun rememberedChoice(track: LyricsTrackRef): Pair<LyricsSyncSource, Int>?

  suspend fun write(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
    offsetMs: Int,
  )
}

/** Stable cache key: SHA-256 of the normalised URI plus the duration bucket. Never the raw path. */
object LyricsCacheKey {
  fun of(track: LyricsTrackRef): String {
    val normalisedUri = track.mediaUri.trim().substringBefore('#')
    val digest =
      MessageDigest
        .getInstance("SHA-256")
        .digest("$normalisedUri\n${track.durationSeconds}".toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return "lyrics_$digest"
  }
}

/** Export + backup writers (sidecar `.lrc`, backup JSON, backup ZIP). All IO-bound. */
object LyricsSyncExport {
  @Serializable
  data class BackupEntry(
    val title: String,
    val artist: String,
    val album: String? = null,
    val durationSeconds: Int = 0,
    val source: String,
    val offsetMs: Int = 0,
    val syncedLrc: String? = null,
    val plainLyrics: String? = null,
  )

  private val json = Json { prettyPrint = true }

  fun backupEntry(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
    offsetMs: Int,
  ): BackupEntry =
    BackupEntry(
      title = track.title,
      artist = track.artist,
      album = track.album,
      durationSeconds = track.durationSeconds,
      source = candidate.source.name,
      offsetMs = offsetMs,
      syncedLrc = candidate.lyrics.synced?.takeIf { it.isNotEmpty() }?.let { LyricsExporter.toLrc(candidate.lyrics) },
      plainLyrics =
        candidate.lyrics.plain?.joinToString("\n")?.takeIf { it.isNotBlank() }
          ?: candidate.lyrics.synced?.joinToString("\n") { it.line }?.takeIf { it.isNotBlank() },
    )

  fun backupJson(entries: List<BackupEntry>): String = json.encodeToString(entries)

  /** Writes `<name>.lrc` beside the audio file (always LRC, even for word-timed lyrics). */
  suspend fun exportSidecarLrc(
    mediaPath: String,
    lyrics: Lyrics,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        val audioFile = File(mediaPath.removePrefix("file://"))
        val parent = audioFile.parentFile ?: error("Song folder not accessible")
        require(parent.isDirectory) { "Song folder not accessible" }
        val target = File(parent, "${audioFile.nameWithoutExtension}.lrc")
        val temp = File(parent, ".${audioFile.nameWithoutExtension}.lrc.tmp")
        temp.writeText(LyricsExporter.toLrc(lyrics), Charsets.UTF_8)
        if (target.exists()) target.delete()
        check(temp.renameTo(target)) { "Could not save ${target.name}" }
        target
      }
    }

  /** Writes the backup JSON (and, for [zip], a ZIP holding it plus one `.lrc` per song). */
  suspend fun writeBackup(
    directory: File,
    entries: List<BackupEntry>,
    zip: Boolean,
  ): Result<File> =
    withContext(Dispatchers.IO) {
      runCatching {
        if (!directory.isDirectory && !directory.mkdirs()) error("Backup folder not accessible")
        if (!zip) {
          File(directory, "ondalira-lyrics-backup.json").apply {
            writeText(backupJson(entries), Charsets.UTF_8)
          }
        } else {
          File(directory, "ondalira-lyrics-backup.zip").apply {
            ZipOutputStream(outputStream().buffered()).use { out ->
              out.putNextEntry(ZipEntry("ondalira-lyrics-backup.json"))
              out.write(backupJson(entries).toByteArray(Charsets.UTF_8))
              out.closeEntry()
              entries.forEachIndexed { index, entry ->
                val lrc = entry.syncedLrc ?: return@forEachIndexed
                val safeName =
                  "${entry.artist} - ${entry.title}"
                    .replace(Regex("[^A-Za-z0-9 _-]"), "")
                    .trim()
                    .ifBlank { "lyrics-${index + 1}" }
                out.putNextEntry(ZipEntry("$safeName.lrc"))
                out.write(lrc.toByteArray(Charsets.UTF_8))
                out.closeEntry()
              }
            }
          }
        }
      }
    }
}
