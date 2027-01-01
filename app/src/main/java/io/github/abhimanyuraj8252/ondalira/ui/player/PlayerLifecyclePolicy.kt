/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write

internal object PlaybackActivityOwner {
  private val sequence = AtomicLong()
  private val ownershipLock = ReentrantReadWriteLock(true)

  @Volatile private var activeToken = 0L
  private val _hasOwner = MutableStateFlow(false)
  val hasOwner = _hasOwner.asStateFlow()

  fun claim(): Long =
    ownershipLock.write {
      sequence.incrementAndGet().also { token ->
        activeToken = token
        _hasOwner.value = true
      }
    }

  fun release(token: Long) {
    ownershipLock.write {
      if (token > 0L && activeToken == token) {
        activeToken = 0L
        _hasOwner.value = false
      }
    }
  }

  fun owns(token: Long): Boolean = token > 0L && activeToken == token

  fun beginRequest(
    token: Long,
    action: () -> Unit,
  ): Boolean =
    ownershipLock.write {
      if (token <= 0L || activeToken != token) return@write false
      action()
      true
    }

  fun <T> runIfOwner(
    token: Long,
    staleValue: T,
    action: () -> T,
  ): T =
    ownershipLock.read {
      if (token <= 0L || activeToken != token) staleValue else action()
    }
}

internal enum class PlaybackLaunchPreparation {
  INITIALIZE_CORE,
  REUSE_CORE,
  ATTACH_CURRENT_MEDIA,
  REPLACE_CURRENT_MEDIA,
  WAIT_FOR_STOP,
}

internal object PlayerLifecyclePolicy {
  fun isShutdownInProgress(message: String?): Boolean =
    message?.contains("shutdown", ignoreCase = true) == true && message.contains("progress", ignoreCase = true)

  fun shutdownInProgressMessage(error: Throwable?): String? =
    generateSequence(error) { it.cause }.take(8).mapNotNull { it.message }.firstOrNull(::isShutdownInProgress)

  fun launchPreparation(
    coreInitialized: Boolean,
    phase: PlaybackPhase,
    attachCurrentMedia: Boolean,
  ): PlaybackLaunchPreparation {
    if (!coreInitialized || phase == PlaybackPhase.UNINITIALIZED) {
      return PlaybackLaunchPreparation.INITIALIZE_CORE
    }
    if (attachCurrentMedia && phase in setOf(PlaybackPhase.LOADING, PlaybackPhase.READY, PlaybackPhase.BACKGROUND)) {
      return PlaybackLaunchPreparation.ATTACH_CURRENT_MEDIA
    }
    return when (phase) {
      PlaybackPhase.LOADING,
      PlaybackPhase.READY,
      PlaybackPhase.BACKGROUND,
      -> PlaybackLaunchPreparation.REPLACE_CURRENT_MEDIA
      PlaybackPhase.STOPPING -> PlaybackLaunchPreparation.WAIT_FOR_STOP
      PlaybackPhase.INITIALIZING,
      PlaybackPhase.IDLE,
      PlaybackPhase.ERROR,
      -> PlaybackLaunchPreparation.REUSE_CORE
      PlaybackPhase.UNINITIALIZED -> PlaybackLaunchPreparation.INITIALIZE_CORE
    }
  }

  /**
   * Whether playback counts as playing for the PiP rule. Buffering is not a user pause: mpv
   * keeps `pause` off while it waits for cache, and [buffering] is only ever reported while
   * unpaused, so a stalled-but-playing video still enters PiP instead of closing on Back.
   */
  fun isPlayingForPip(
    paused: Boolean,
    buffering: Boolean,
  ): Boolean = !paused || buffering

  /**
   * Auto-PiP owns Home/Back navigation only while the video is actually playing. A paused
   * video never shrinks into a floating window the user then has to dismiss by hand: Back
   * closes the player outright and Home simply backgrounds the app. The explicit PiP button
   * is not navigation and stays available while paused.
   */
  fun shouldEnterPipOnNavigation(
    autoPipEnabled: Boolean,
    mediaReady: Boolean,
    isAudioMedia: Boolean,
    isActivityUnavailable: Boolean,
    isAlreadyInPip: Boolean,
    isPlaying: Boolean,
  ): Boolean =
    autoPipEnabled &&
      mediaReady &&
      !isAudioMedia &&
      !isActivityUnavailable &&
      !isAlreadyInPip &&
      isPlaying

  /**
   * The PiP window aspect for a video's display aspect, clamped into the range Android
   * accepts (about 1/2.39 to 2.39, kept a hair inside so the Rational never lands outside
   * it). Clamping instead of dropping the ratio matters: params without an aspect ratio
   * make Android fall back to a default window shape, which letterboxes the video between
   * large black bars. Null only when the aspect itself is unknown or invalid.
   */
  fun pipWindowAspect(displayAspect: Double?): Double? =
    displayAspect
      ?.takeIf { it.isFinite() && it > 0.0 }
      ?.coerceIn(PIP_MIN_ASPECT, PIP_MAX_ASPECT)

  private const val PIP_MIN_ASPECT = 0.42
  private const val PIP_MAX_ASPECT = 2.38

  fun shouldKeepBackgroundPlaybackAliveOnDestroy(
    backgroundPlaybackEnabled: Boolean,
    backgroundPlaybackSessionActive: Boolean,
    isChangingConfigurations: Boolean = false,
  ): Boolean = isChangingConfigurations || (backgroundPlaybackEnabled && backgroundPlaybackSessionActive)

  fun shouldTreatStopAsPipDismissal(
    wasInPictureInPictureMode: Boolean,
    isInPictureInPictureMode: Boolean,
    isActivityFinishing: Boolean,
    isChangingConfigurations: Boolean,
    isScreenOffOrLocked: Boolean,
    alreadyHandled: Boolean,
  ): Boolean =
    wasInPictureInPictureMode &&
      (isInPictureInPictureMode || isActivityFinishing) &&
      !isChangingConfigurations &&
      !isScreenOffOrLocked &&
      !alreadyHandled
}
