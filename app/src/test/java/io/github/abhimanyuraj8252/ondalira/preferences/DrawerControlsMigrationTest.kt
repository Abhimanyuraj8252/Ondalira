// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The controls drawer used to keep separate portrait/landscape lists. The
 * unification must carry the user's own list over — never replace it with
 * the default — whichever side they edited.
 */
class DrawerControlsMigrationTest {
  private val default = AppearancePreferences.LEGACY_DEFAULT_DRAWER_CONTROLS

  @Test fun neitherSideStoredKeepsDefaultUnset() {
    assertNull(AppearancePreferences.mergeLegacyDrawerControls(null, null))
  }

  @Test fun onlyOneSideStoredWinsAsIs() {
    assertEquals(
      "CAST,CLIP",
      AppearancePreferences.mergeLegacyDrawerControls("CAST,CLIP", null),
    )
    assertEquals(
      "CLIP,CAST",
      AppearancePreferences.mergeLegacyDrawerControls(null, "CLIP,CAST"),
    )
  }

  @Test fun deliberatelyEmptiedDrawerStaysEmpty() {
    assertEquals("", AppearancePreferences.mergeLegacyDrawerControls("", null))
    assertEquals("", AppearancePreferences.mergeLegacyDrawerControls(null, ""))
    // Emptied on one side, untouched default on the other: still empty.
    assertEquals("", AppearancePreferences.mergeLegacyDrawerControls("", default))
    assertEquals("", AppearancePreferences.mergeLegacyDrawerControls(default, ""))
  }

  @Test fun untouchedDefaultSideNeverOverridesEditedSide() {
    // The edited side removed controls; they must stay removed.
    assertEquals(
      "CAST",
      AppearancePreferences.mergeLegacyDrawerControls(default, "CAST"),
    )
    assertEquals(
      "CAST",
      AppearancePreferences.mergeLegacyDrawerControls("CAST", default),
    )
  }

  @Test fun identicalSidesPassThrough() {
    assertEquals(
      "CAST,CLIP",
      AppearancePreferences.mergeLegacyDrawerControls("CAST,CLIP", "CAST,CLIP"),
    )
  }

  @Test fun bothEditedMergesKeepingMoreCompleteOrder() {
    // Portrait is more complete: its order wins, landscape-only items append
    // in landscape order, nothing placed by the user is lost.
    assertEquals(
      "CLIP,CAST,PLAYLIST,SHUFFLE",
      AppearancePreferences.mergeLegacyDrawerControls(
        landscape = "SHUFFLE,CAST",
        portrait = "CLIP,CAST,PLAYLIST",
      ),
    )
    // Tie: landscape order wins.
    assertEquals(
      "CAST,CLIP,PLAYLIST",
      AppearancePreferences.mergeLegacyDrawerControls(
        landscape = "CAST,CLIP",
        portrait = "PLAYLIST,CAST",
      ),
    )
  }

  @Test fun storedNamesAreNormalisedAndDeduped() {
    assertEquals(
      "CAST,CLIP",
      AppearancePreferences.mergeLegacyDrawerControls(" cast , CLIP,cast ", null),
    )
  }
}
