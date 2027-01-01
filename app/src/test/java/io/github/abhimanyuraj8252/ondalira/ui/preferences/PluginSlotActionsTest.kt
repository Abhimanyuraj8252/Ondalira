// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Slot rendering contract: a bundle action button appears only in its
 * declared player slot (player.more / player.panel in the More sheet,
 * player.chapters in the Chapters sheet), and event subscriptions never
 * render as tappable buttons in any slot.
 */
class PluginSlotActionsTest {
  private fun manifest(actions: List<PluginActionSpec>) =
    PluginManifestV2(
      id = "dev.ondalira.slots",
      name = "Slots",
      runtime = "js-module",
      entry = "index.mjs",
      permissions = listOf("player.read", "ui.action", "ui.panel", "events.subscribe"),
      actions = actions,
    )

  @Test
  fun actionsRenderOnlyInTheirDeclaredSlot() {
    val m =
      manifest(
        listOf(
          PluginActionSpec("more-act", "player.more", "More"),
          PluginActionSpec("chapter-act", "player.chapters", "Chapter"),
          PluginActionSpec("panel-act", "player.panel", "Panel"),
          PluginActionSpec("more-act-2", "player.more", "More 2"),
        ),
      )
    assertEquals(
      listOf("more-act", "more-act-2"),
      BundleActions.actionsForSlot(m, BundleActions.SLOT_PLAYER_MORE).map { it.id },
    )
    assertEquals(
      listOf("chapter-act"),
      BundleActions.actionsForSlot(m, BundleActions.SLOT_PLAYER_CHAPTERS).map { it.id },
    )
    assertEquals(
      listOf("panel-act"),
      BundleActions.actionsForSlot(m, BundleActions.SLOT_PLAYER_PANEL).map { it.id },
    )
    assertTrue(BundleActions.actionsForSlot(m, "player.unknown").isEmpty())
  }

  @Test
  fun eventSubscriptionsNeverRenderAsButtons() {
    val m =
      manifest(
        PluginPlaybackEvent.entries.map { PluginActionSpec(it.actionId, "player.more", "Event") } +
          PluginActionSpec("real-act", "player.more", "Real"),
      )
    assertEquals(
      listOf("real-act"),
      BundleActions.actionsForSlot(m, BundleActions.SLOT_PLAYER_MORE).map { it.id },
    )
    assertTrue(BundleActions.actionsForSlot(m, BundleActions.SLOT_PLAYER_CHAPTERS).isEmpty())
  }

  @Test
  fun eventActionIdsStayInSyncWithPlaybackEvents() {
    assertEquals(
      PluginPlaybackEvent.entries.map { it.actionId }.toSet(),
      BundleActions.EVENT_ACTION_IDS,
    )
  }
}
