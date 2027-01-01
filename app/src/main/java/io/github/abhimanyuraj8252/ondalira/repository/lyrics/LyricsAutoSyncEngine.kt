/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.content.Context
import android.net.Uri
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsAutoSyncDecision
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsAutoSyncGate
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsOffsetEstimate
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsOffsetEstimator
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsAligner
import io.github.abhimanyuraj8252.ondalira.utils.media.LyricsAudioEnvelope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Why one Auto Sync measurement could or could not be made. */
sealed interface LyricsAutoSyncMeasure {
  /** The audio was read and the offset measured; the gate decides what happens next. */
  data class Measured(
    val estimate: LyricsOffsetEstimate,
  ) : LyricsAutoSyncMeasure

  /** Not a local file (streaming): there is no audio on the device to measure against. */
  data object NotLocalFile : LyricsAutoSyncMeasure

  /** The local file could not be decoded into an onset envelope in time. */
  data object DecodeFailed : LyricsAutoSyncMeasure

  /** Too few timed lines to measure (plain text must be aligned/fetched first). */
  data object InsufficientLines : LyricsAutoSyncMeasure
}

/**
 * Phase A Auto Sync engine: binds the L3 hooks [LyricsSyncManager] was
 * waiting for, with no model and no APK growth.
 *
 * [measure] decodes the local file once into the vocal-band onset
 * envelope ([LyricsAudioEnvelope] — duration- and wall-time-capped, so a
 * low-end phone is never held hostage) and runs the pure-Kotlin
 * [LyricsOffsetEstimator] over it. Streaming tracks have no local audio
 * to measure and are told so honestly instead of being given a guessed
 * offset. Cancellation (track switch) propagates through both the decode
 * and the estimate; every other failure is a value, never a crash.
 *
 * As an [AutoFixOffsetHook] it returns the stored-sign offset only when
 * the confidence gate says APPLY; richer callers (the player) use
 * [measure] directly so they can explain already-in-sync, drift and
 * low-confidence outcomes instead of collapsing them to null.
 *
 * As a [SmartAlignHook] it runs the existing envelope aligner over plain
 * text, so untimed embedded lyrics get estimated timings from the audio
 * itself rather than waiting for a downloadable model.
 */
class LyricsAutoSyncEngine(
  private val context: Context,
) : AutoFixOffsetHook,
  SmartAlignHook {
  override suspend fun estimateOffsetMs(
    track: LyricsTrackRef,
    candidate: LyricsCandidate,
  ): Int? {
    val measured = measure(track.mediaUri, candidate.lyrics)
    if (measured !is LyricsAutoSyncMeasure.Measured) return null
    val decision = LyricsAutoSyncGate.decide(measured.estimate, hasManualOffset = false)
    return if (decision == LyricsAutoSyncDecision.APPLY) {
      measured.estimate.storedOffsetMs
    } else {
      null
    }
  }

  override suspend fun align(
    track: LyricsTrackRef,
    plain: Lyrics,
  ): Lyrics? {
    val lines =
      plain.plain?.takeIf { it.count { line -> line.isNotBlank() } >= 2 }
        ?: plain.synced?.map { it.line }?.takeIf { it.count { line -> line.isNotBlank() } >= 2 }
        ?: return null
    if (!isLocalMedia(track.mediaUri)) return null
    val envelope =
      try {
        LyricsAudioEnvelope.read(context, track.mediaUri)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: Exception) {
        null
      }
    val durationMs =
      when {
        track.durationSeconds > 0 -> track.durationSeconds * 1000L
        envelope != null -> envelope.durationMs
        else -> return null
      }
    val aligned =
      withContext(Dispatchers.Default) {
        LyricsAligner.align(
          plainLines = lines,
          durationMs = durationMs,
          novelty = envelope?.novelty,
          noveltyFrameMs = envelope?.frameMs ?: LyricsAudioEnvelope.FRAME_MS,
        )
      }
    if (aligned.size < 2) return null
    return plain.copy(synced = aligned, estimatedTiming = true)
  }

  /** Measures [lyrics]' timing error against the local audio at [mediaUri]. */
  suspend fun measure(
    mediaUri: String,
    lyrics: Lyrics,
  ): LyricsAutoSyncMeasure = measureAll(mediaUri, listOf(lyrics)).first()

  /**
   * Measures several lyrics copies of the same song against one decode
   * of the local audio. Automatic Auto Sync compares the standing
   * source with the other synced candidate; decoding the file twice
   * for that comparison is exactly the low-end cost to avoid. Results
   * line up with [lyricsList] by index. Cancellation (track switch)
   * propagates through the decode and every estimate.
   */
  suspend fun measureAll(
    mediaUri: String,
    lyricsList: List<Lyrics>,
  ): List<LyricsAutoSyncMeasure> {
    if (lyricsList.isEmpty()) return emptyList()
    val timedLinesList =
      lyricsList.map { lyrics -> lyrics.synced.orEmpty().filter { it.line.isNotBlank() } }
    if (timedLinesList.all { it.size < LyricsOffsetEstimator.MIN_LINES }) {
      return lyricsList.map { LyricsAutoSyncMeasure.InsufficientLines }
    }
    if (!isLocalMedia(mediaUri)) {
      return lyricsList.map { LyricsAutoSyncMeasure.NotLocalFile }
    }
    val envelope =
      try {
        LyricsAudioEnvelope.read(context, mediaUri)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        Log.d(TAG, "Auto Sync envelope failed: ${failure.message}")
        null
      } ?: return lyricsList.map { LyricsAutoSyncMeasure.DecodeFailed }
    return timedLinesList.map { timedLines ->
      if (timedLines.size < LyricsOffsetEstimator.MIN_LINES) {
        LyricsAutoSyncMeasure.InsufficientLines
      } else {
        val estimate =
          try {
            withContext(Dispatchers.Default) {
              LyricsOffsetEstimator.estimate(envelope.novelty, envelope.frameMs, timedLines)
            }
          } catch (cancelled: CancellationException) {
            throw cancelled
          } catch (failure: Exception) {
            Log.d(TAG, "Auto Sync estimate failed: ${failure.message}")
            null
          }
        if (estimate == null) {
          LyricsAutoSyncMeasure.InsufficientLines
        } else {
          Log.d(
            TAG,
            "Auto Sync measured delay=${estimate.offsetMs}ms confidence=" +
              "${"%.2f".format(estimate.confidence)} matched=${estimate.matchedLineCount}" +
              "/${estimate.usableLineCount} drift=${estimate.driftDetected}",
          )
          LyricsAutoSyncMeasure.Measured(estimate)
        }
      }
    }
  }

  companion object {
    private const val TAG = "LyricsAutoSync"

    /**
     * Only media the envelope decoder can actually open counts as local:
     * plain paths, `file://`, `content://` and bundled resources.
     * http(s)/rtsp and friends are streaming — no local audio, no
     * measurement, and the UI must say exactly that.
     */
    fun isLocalMedia(mediaUri: String): Boolean {
      if (mediaUri.isBlank()) return false
      val scheme =
        try {
          Uri.parse(mediaUri).scheme?.lowercase()
        } catch (_: Exception) {
          null
        }
      return scheme == null || scheme.isEmpty() || scheme == "file" ||
        scheme == "content" || scheme == "android.resource"
    }
  }
}
