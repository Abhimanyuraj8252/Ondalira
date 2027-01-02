// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InspectorElementIdTest {
  @Test
  fun everyElementGetsReadableId() {
    assertEquals(
      "ui.button.check-for-updates-now",
      inspectorElementId("Check for Updates Now", "Button", null, 1),
    )
    assertEquals(
      "ui.switch.beta-update.2",
      inspectorElementId("Beta Update", "Switch", null, 2),
    )
    assertEquals(
      "ui.player-play",
      inspectorElementId("Play", "Button", "player_play", 1),
    )
    assertEquals("ui.element.element", inspectorElementId("", "", null, 1))
  }

  @Test
  fun newScreenPointsAreCatalogued() {
    val ids = ExtensionPointRegistry.points.map { it.id }
    assertTrue(
      ids.containsAll(
        listOf("about.top", "developer.top", "appearance.top", "player.top", "search.top"),
      ),
    )
    assertEquals(ids.size, ids.distinct().size)
  }
}
