// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class Round3BatchesTest {
  @Before
  fun setUp() {
    PluginInvocationBroker.resetForTests()
  }

  @Test
  fun invocationBrokerEnforcesSingleUseSessionQuotaAndQuarantine() {
    assertTrue(PluginInvocationBroker.consumeInvocationId("inv_1"))
    assertFalse(PluginInvocationBroker.consumeInvocationId("inv_1")) // replay rejected

    assertTrue(PluginInvocationBroker.isSessionCurrent("sess_a", "sess_a"))
    assertFalse(PluginInvocationBroker.isSessionCurrent("sess_a", "sess_b"))

    // No artificial cap: far beyond the old 10 MiB limit fits when the
    // device volume actually has the space; only a full disk refuses.
    assertTrue(PluginInvocationBroker.checkStorageQuota(100L * 1024 * 1024, 1024L * 1024 * 1024).withinLimit)
    assertTrue(PluginInvocationBroker.checkStorageQuota(1024L, 1024L).withinLimit)
    assertFalse(PluginInvocationBroker.checkStorageQuota(1025L, 1024L).withinLimit)
    assertTrue(PluginInvocationBroker.checkStorageQuota(0L, 0L).withinLimit)

    assertFalse(PluginInvocationBroker.recordFailure("p1"))
    assertFalse(PluginInvocationBroker.recordFailure("p1"))
    assertTrue(PluginInvocationBroker.recordFailure("p1")) // 3rd consecutive failure quarantines
    assertTrue(PluginInvocationBroker.isQuarantined("p1"))
    PluginInvocationBroker.clearQuarantine("p1")
    assertFalse(PluginInvocationBroker.isQuarantined("p1"))
  }

  @Test
  fun syncplayEditionMismatchAndLocalFallbackPreventBadSeeks() {
    val ok = SyncplayGuards.checkEditionMismatch(1420L, 1423L)
    assertFalse(ok.mismatched)
    assertNull(ok.warning)

    val mismatch = SyncplayGuards.checkEditionMismatch(1420L, 1480L)
    assertTrue(mismatch.mismatched)
    assertEquals(60L, mismatch.deltaSeconds)
    assertNotNull(mismatch.warning)

    assertTrue(SyncplayGuards.shouldFallbackToLocal(connected = false, consecutiveTimeouts = 0))
    assertTrue(SyncplayGuards.shouldFallbackToLocal(connected = true, consecutiveTimeouts = 3))
    assertFalse(SyncplayGuards.shouldFallbackToLocal(connected = true, consecutiveTimeouts = 1))
  }

  @Test
  fun shortVideoPolicyBlocksHiddenExcludedAndDisallowedKidsClips() {
    val clips =
      listOf(
        "/storage/emulated/0/Cartoons/clip1.mp4",
        "/storage/emulated/0/Cartoons/.secret.mp4",
        "/storage/emulated/0/Movies/action.mp4",
        "/storage/emulated/0/Excluded/temp.mp4",
      )
    val kidsVisible =
      ShortVideoPolicy.filterAllowedClips(
        paths = clips,
        profile = AppUserProfile.KIDS,
        kidsAllowedFolders = setOf("Cartoons"),
        excludedFolders = setOf("/storage/emulated/0/Excluded"),
      )
    assertEquals(listOf("/storage/emulated/0/Cartoons/clip1.mp4"), kidsVisible)
  }
}
