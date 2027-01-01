/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PipNavigationPolicyTest {
  private fun entersPip(
    autoPipEnabled: Boolean = true,
    mediaReady: Boolean = true,
    isAudioMedia: Boolean = false,
    isActivityUnavailable: Boolean = false,
    isAlreadyInPip: Boolean = false,
    isPlaying: Boolean = true,
  ): Boolean =
    PlayerLifecyclePolicy.shouldEnterPipOnNavigation(
      autoPipEnabled = autoPipEnabled,
      mediaReady = mediaReady,
      isAudioMedia = isAudioMedia,
      isActivityUnavailable = isActivityUnavailable,
      isAlreadyInPip = isAlreadyInPip,
      isPlaying = isPlaying,
    )

  @Test
  fun playingVideoEntersPipOnNavigation() {
    assertTrue(entersPip())
  }

  @Test
  fun pausedVideoNeverEntersPipOnNavigation() {
    assertFalse(entersPip(isPlaying = false))
  }

  @Test
  fun pipSettingOffBlocksEvenWhilePlaying() {
    assertFalse(entersPip(autoPipEnabled = false))
  }

  @Test
  fun audioAndUnreadyMediaNeverEnterPip() {
    assertFalse(entersPip(isAudioMedia = true))
    assertFalse(entersPip(mediaReady = false))
    assertFalse(entersPip(isActivityUnavailable = true))
    assertFalse(entersPip(isAlreadyInPip = true))
  }

  @Test
  fun bufferingCountsAsPlayingButUserPauseDoesNot() {
    assertTrue(PlayerLifecyclePolicy.isPlayingForPip(paused = false, buffering = false))
    assertTrue(PlayerLifecyclePolicy.isPlayingForPip(paused = false, buffering = true))
    assertFalse(PlayerLifecyclePolicy.isPlayingForPip(paused = true, buffering = false))
  }

  @Test
  fun pipWindowAspectKeepsOrdinaryRatios() {
    assertEquals(16.0 / 9.0, PlayerLifecyclePolicy.pipWindowAspect(16.0 / 9.0)!!, 1e-9)
    assertEquals(9.0 / 16.0, PlayerLifecyclePolicy.pipWindowAspect(9.0 / 16.0)!!, 1e-9)
    assertEquals(1.0, PlayerLifecyclePolicy.pipWindowAspect(1.0)!!, 1e-9)
  }

  @Test
  fun pipWindowAspectClampsInsteadOfDroppingExtremeRatios() {
    // A 9:19.5 portrait video sat below the old 0.5 floor and lost its ratio entirely,
    // leaving Android to pick a default window shape with large black bars.
    assertEquals(9.0 / 19.5, PlayerLifecyclePolicy.pipWindowAspect(9.0 / 19.5)!!, 1e-9)
    assertEquals(9.0 / 21.0, PlayerLifecyclePolicy.pipWindowAspect(9.0 / 21.0)!!, 1e-9)
    assertEquals(0.42, PlayerLifecyclePolicy.pipWindowAspect(0.25)!!, 1e-9)
    assertEquals(2.38, PlayerLifecyclePolicy.pipWindowAspect(32.0 / 9.0)!!, 1e-9)
  }

  @Test
  fun pipWindowAspectRejectsUnknownRatios() {
    assertNull(PlayerLifecyclePolicy.pipWindowAspect(null))
    assertNull(PlayerLifecyclePolicy.pipWindowAspect(0.0))
    assertNull(PlayerLifecyclePolicy.pipWindowAspect(-1.78))
    assertNull(PlayerLifecyclePolicy.pipWindowAspect(Double.NaN))
    assertNull(PlayerLifecyclePolicy.pipWindowAspect(Double.POSITIVE_INFINITY))
  }
}
