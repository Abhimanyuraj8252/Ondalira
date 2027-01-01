/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.domain.lyrics

import java.security.MessageDigest
import kotlin.math.abs

/**
 * Which lyrics source may stand on screen by default.
 *
 * The rule that must never regress: a real synced source (line timing or
 * better, supplied by the file or a provider) always beats estimated or
 * untimed text, whichever slot either sits in and whatever was remembered
 * for the song before. Estimated stamps are the app's own guess; letting
 * them outrank supplied timestamps is how a song that was in sync starts
 * showing one line while another is sung.
 *
 * Between two synced sources the remembered per-song choice wins (the
 * user, or a previous automatic measurement, already settled it), then
 * the better timing grade, then the embedded/local copy — it works
 * offline and needs no network. A tie is not proof the embedded copy is
 * right, only that nothing better is known yet: the automatic
 * measurement ([LyricsAutoSyncPolicy]) verifies it against the audio and
 * may switch to the other synced candidate when only that one locks.
 */
object LyricsSourcePriority {
  fun choose(
    embedded: Lyrics?,
    online: Lyrics?,
    remembered: LyricsSourceType?,
    forceOnline: Boolean = false,
    embeddedIsSavedCopy: Boolean = false,
  ): LyricsSourceType {
    val embeddedValid = embedded?.takeIf { it.isValid() }
    val onlineValid = online?.takeIf { it.isValid() }
    if (forceOnline && onlineValid != null) return LyricsSourceType.ONLINE
    if (embeddedValid == null) {
      return if (onlineValid != null) LyricsSourceType.ONLINE else LyricsSourceType.EMBEDDED
    }
    if (onlineValid == null) return embeddedValid.sourceType

    val embeddedTiming = embeddedValid.timing()
    val onlineTiming = onlineValid.timing()
    val embeddedSynced = embeddedTiming >= LyricsTiming.LINE
    val onlineSynced = onlineTiming >= LyricsTiming.LINE

    // Synced always beats estimated/untimed, remembered choice or not.
    if (onlineSynced && !embeddedSynced) return LyricsSourceType.ONLINE
    if (embeddedSynced && !onlineSynced) return embeddedValid.sourceType

    // Both synced (or both plain): the per-song remembered choice is
    // honoured so a settled song never flips source — and with it the
    // per-source offset slot — between plays.
    when (remembered) {
      LyricsSourceType.ONLINE -> return LyricsSourceType.ONLINE
      LyricsSourceType.EMBEDDED,
      LyricsSourceType.LOCAL,
      LyricsSourceType.IMPORTED,
      -> return embeddedValid.sourceType
      null -> Unit
    }

    // A synced saved copy (the user's edits/import, or a measured
    // auto-synced copy) is this song's settled truth: a merely
    // better-graded online answer does not displace it. Only an
    // explicit online choice (remembered above, or forceOnline) does.
    if (embeddedIsSavedCopy && embeddedSynced) return embeddedValid.sourceType

    return if (onlineTiming > embeddedTiming) {
      LyricsSourceType.ONLINE
    } else {
      embeddedValid.sourceType
    }
  }

  /** True when [candidate] is real supplied timing that may replace estimated/plain [current]. */
  fun syncedBeatsEstimated(
    candidate: Lyrics?,
    current: Lyrics?,
  ): Boolean {
    val candidateValid = candidate?.takeIf { it.isValid() } ?: return false
    if (candidateValid.estimatedTiming || candidateValid.timing() < LyricsTiming.LINE) return false
    val currentValid = current?.takeIf { it.isValid() } ?: return true
    return currentValid.estimatedTiming || currentValid.timing() < LyricsTiming.LINE
  }
}

/** Why an automatic measurement will or will not run for one song+source. */
enum class LyricsAutoSyncTrigger {
  MEASURE,
  NOT_LOCAL_FILE,
  NOT_SYNCED,
  ESTIMATED_TIMING,
  MANUAL_OFFSET_KEPT,
  ALREADY_ATTEMPTED_THIS_SESSION,
  ALREADY_VERIFIED_FOR_SONG,
}

/** What an automatic measurement may do with the offset slot. */
enum class LyricsAutoSyncApplication {
  /** Confident remaining error worth fixing: apply [LyricsAutoSyncPolicy.Decision.newOffsetMs]. */
  APPLY,

  /** Measured clean with the current offset in place: change nothing at all. */
  ALREADY_IN_SYNC,

  /** No trustworthy lock: keep the previous timing and offset exactly. */
  LOW_CONFIDENCE,

  /** Timing drifts: one constant offset cannot fix it; keep the previous offset. */
  DRIFT,

  /** The user dialled this offset in by hand: never overwrite it automatically. */
  MANUAL_OFFSET_KEPT,

  /** Too few lines / no envelope: nothing to decide from. */
  INSUFFICIENT_DATA,
}

/**
 * Automatic Auto Sync policy: when to measure without being asked, and
 * what a measurement may change.
 *
 * Measuring decodes the whole local file into an onset envelope, so on a
 * low-end phone it runs at most once per song+source per session, and
 * not at all once a song+source+fingerprint has been verified and
 * remembered — the saved offset already carries the correction on every
 * later play, with no click and no decode. A different lyrics copy
 * (different fingerprint) is a different timing claim and is measured
 * again. Track switches cancel the running job in the player; this
 * policy only decides.
 */
object LyricsAutoSyncPolicy {
  data class Decision(
    val application: LyricsAutoSyncApplication,
    /** Stored-sign offset to save when [application] is APPLY; the current offset otherwise. */
    val newOffsetMs: Int,
    /** Remaining singing delay after the current offset, core sign; null when unmeasured. */
    val remainingDelayMs: Int? = null,
  )

  fun trigger(
    isLocalFile: Boolean,
    lyrics: Lyrics?,
    hasManualOffset: Boolean,
    attemptedThisSession: Boolean,
    verifiedFingerprint: String?,
  ): LyricsAutoSyncTrigger {
    val valid = lyrics?.takeIf { it.isValid() } ?: return LyricsAutoSyncTrigger.NOT_SYNCED
    if (valid.estimatedTiming) return LyricsAutoSyncTrigger.ESTIMATED_TIMING
    if (valid.timing() < LyricsTiming.LINE) return LyricsAutoSyncTrigger.NOT_SYNCED
    if (!isLocalFile) return LyricsAutoSyncTrigger.NOT_LOCAL_FILE
    // A hand-dialled offset is the user's own sync decision. Measuring
    // could only tempt the app to overwrite it, so it does not even run.
    if (hasManualOffset) return LyricsAutoSyncTrigger.MANUAL_OFFSET_KEPT
    if (verifiedFingerprint != null && verifiedFingerprint == fingerprint(valid)) {
      return LyricsAutoSyncTrigger.ALREADY_VERIFIED_FOR_SONG
    }
    if (attemptedThisSession) return LyricsAutoSyncTrigger.ALREADY_ATTEMPTED_THIS_SESSION
    return LyricsAutoSyncTrigger.MEASURE
  }

  /**
   * Decides from one measurement, accounting for the offset already in
   * place. The estimator reads the raw stamps, so a song an earlier Auto
   * Sync already corrected still *measures* as delayed; the remaining
   * error is what matters:
   *
   * `remainingDelay = measuredDelay + currentStoredOffset`
   *
   * (stored offset is the negated correction). A perfect song — raw
   * stamps clean, no offset — and an already-corrected song both land
   * within tolerance and are left completely untouched, offset included:
   * automatic sync must never break a song that is already right, and
   * must never strip a correction that is doing its job. Only a
   * confident remaining error of at least
   * [LyricsAutoSyncGate.MIN_APPLY_MS] moves the offset, to the full
   * measured correction, with the previous offset kept by the caller
   * for Undo.
   */
  fun decide(
    estimate: LyricsOffsetEstimate?,
    currentOffsetMs: Int,
    hasManualOffset: Boolean,
  ): Decision {
    if (hasManualOffset) {
      return Decision(LyricsAutoSyncApplication.MANUAL_OFFSET_KEPT, currentOffsetMs)
    }
    if (estimate == null) {
      return Decision(LyricsAutoSyncApplication.INSUFFICIENT_DATA, currentOffsetMs)
    }
    val remainingDelayMs = estimate.offsetMs + currentOffsetMs
    // The gate judges the remaining error; drift/confidence fields still
    // describe the raw measurement, which is what they must judge.
    return when (
      LyricsAutoSyncGate.decide(estimate.copy(offsetMs = remainingDelayMs), hasManualOffset = false)
    ) {
      LyricsAutoSyncDecision.APPLY ->
        Decision(
          application = LyricsAutoSyncApplication.APPLY,
          newOffsetMs = estimate.storedOffsetMs,
          remainingDelayMs = remainingDelayMs,
        )
      LyricsAutoSyncDecision.ALREADY_IN_SYNC ->
        Decision(
          application = LyricsAutoSyncApplication.ALREADY_IN_SYNC,
          newOffsetMs = currentOffsetMs,
          remainingDelayMs = remainingDelayMs,
        )
      LyricsAutoSyncDecision.DRIFT ->
        Decision(LyricsAutoSyncApplication.DRIFT, currentOffsetMs, remainingDelayMs)
      LyricsAutoSyncDecision.LOW_CONFIDENCE ->
        Decision(LyricsAutoSyncApplication.LOW_CONFIDENCE, currentOffsetMs, remainingDelayMs)
      LyricsAutoSyncDecision.INSUFFICIENT_DATA ->
        Decision(LyricsAutoSyncApplication.INSUFFICIENT_DATA, currentOffsetMs, remainingDelayMs)
      LyricsAutoSyncDecision.MANUAL_OFFSET_KEPT ->
        Decision(LyricsAutoSyncApplication.MANUAL_OFFSET_KEPT, currentOffsetMs, remainingDelayMs)
    }
  }

  /**
   * Whether a second synced candidate may replace the current source
   * automatically: only when the current source could not lock onto the
   * audio at all (low confidence / drift / no data) and the candidate
   * measured clean or confidently correctable — and never against a
   * source the user chose by hand for this song.
   */
  fun shouldSwitchToCandidate(
    current: LyricsAutoSyncApplication,
    candidate: LyricsAutoSyncApplication,
    currentSourceChosenByUser: Boolean,
  ): Boolean {
    if (currentSourceChosenByUser) return false
    val currentFailed =
      current == LyricsAutoSyncApplication.LOW_CONFIDENCE ||
        current == LyricsAutoSyncApplication.DRIFT ||
        current == LyricsAutoSyncApplication.INSUFFICIENT_DATA
    val candidateLocks =
      candidate == LyricsAutoSyncApplication.APPLY ||
        candidate == LyricsAutoSyncApplication.ALREADY_IN_SYNC
    return currentFailed && candidateLocks
  }

  /**
   * Stable identity of one lyrics copy's timing claim: bounded hash of
   * the synced stamps (plain text when untimed). Line text is excluded
   * on purpose — a translation of the same copy carries the same
   * timing claim and must not invalidate verification or force a
   * re-decode. Edited stamps or a different provider copy do not
   * fingerprint the same, so verification never carries over to timing
   * that was not measured.
   */
  fun fingerprint(lyrics: Lyrics): String {
    val digest = MessageDigest.getInstance("SHA-256")
    var chars = 0
    val synced = lyrics.synced.orEmpty()
    if (synced.isNotEmpty()) {
      for ((index, line) in synced.withIndex()) {
        if (index >= MAX_FINGERPRINT_LINES) break
        digest.update(line.time.toString().toByteArray(Charsets.UTF_8))
        digest.update(0)
      }
    } else {
      for ((index, line) in lyrics.plain.orEmpty().withIndex()) {
        if (index >= MAX_FINGERPRINT_LINES || chars >= MAX_FINGERPRINT_CHARS) break
        chars += line.length
        digest.update(line.trim().toByteArray(Charsets.UTF_8))
        digest.update(0)
      }
    }
    if (lyrics.estimatedTiming) digest.update(1)
    return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
  }

  /** True when [remainingDelayMs] is inside the no-touch tolerance. */
  fun withinTolerance(remainingDelayMs: Int): Boolean =
    abs(remainingDelayMs) < LyricsAutoSyncGate.MIN_APPLY_MS

  private const val MAX_FINGERPRINT_LINES = 400
  private const val MAX_FINGERPRINT_CHARS = 100_000
}
