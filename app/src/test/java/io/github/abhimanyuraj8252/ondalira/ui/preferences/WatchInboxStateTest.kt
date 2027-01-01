// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchInboxStateTest {
  @Test
  fun timedSnoozeExpiresAndRestoresAutomatically() {
    val start = 1_000_000L
    val state = WatchInboxState().snooze("k1", SnoozeDuration.ONE_HOUR, start)
    assertTrue(state.isSnoozed("k1", start + 1_000L))
    assertFalse(state.isSnoozed("k1", start + 3_600_000L))
    assertEquals(0, state.pruneExpired(start + 3_600_000L).activeSnoozedCount(start + 3_600_000L))
  }

  @Test
  fun untilRestoredSnoozeNeverExpires() {
    val start = 1_000_000L
    val state = WatchInboxState().snooze("k2", SnoozeDuration.UNTIL_RESTORED, start)
    assertTrue(state.isSnoozed("k2", start + 365L * 86_400_000L * 10L))
  }

  @Test
  fun pinBubblesItemToTopAndUndoRestoresSnoozeAndPin() {
    val base = WatchInboxState().togglePin("b")
    assertEquals(listOf("b", "a", "c"), WatchInboxStateCodec.sortPinnedFirst(listOf("a", "b", "c"), { it }, base.pinnedKeys))

    val snoozed = base.snooze("b", SnoozeDuration.ONE_DAY, 100L)
    assertFalse("b" in snoozed.pinnedKeys)
    assertTrue(snoozed.isSnoozed("b", 200L))

    val undone = WatchInboxStateCodec.applyUndo(snoozed, WatchInboxUndo.Snoozed("b", wasPinned = true, previousExpiry = null))
    assertTrue("b" in undone.pinnedKeys)
    assertFalse(undone.isSnoozed("b", 200L))
  }

  @Test
  fun muteSourceIsCaseInsensitiveAndUndoable() {
    val muted = WatchInboxState().muteSource("WhatsApp Video")
    assertTrue(muted.isSourceMuted("whatsapp video"))
    assertFalse(muted.isSourceMuted("Movies"))

    val undone = WatchInboxStateCodec.applyUndo(muted, WatchInboxUndo.Muted("WhatsApp Video"))
    assertFalse(undone.isSourceMuted("WhatsApp Video"))
  }

  @Test
  fun codecMergesLegacySnoozeSetAndSurvivesCorruptJson() {
    val decoded = WatchInboxStateCodec.decode("{corrupt", legacySnoozed = setOf("old_key"))
    assertTrue(decoded.isSnoozed("old_key", 5_000L))

    val encoded = WatchInboxStateCodec.encode(decoded.togglePin("p1").muteSource("Temp"))
    val roundTrip = WatchInboxStateCodec.decode(encoded)
    assertTrue("p1" in roundTrip.pinnedKeys)
    assertTrue(roundTrip.isSourceMuted("temp"))
    assertTrue(roundTrip.isSnoozed("old_key", 5_000L))
  }
}
