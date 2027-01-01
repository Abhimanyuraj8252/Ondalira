// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls

import io.github.abhimanyuraj8252.ondalira.preferences.PlayerButton

/**
 * Portrait player buttons live in two rows: an upper row under the title/format
 * badges (track, subtitle, speed and overflow — the options reached mid-video) and
 * the lower row beside the seekbar (rotation, layout switch, background play, lock).
 *
 * Migration: installs from before the upper row existed only stored
 * `portrait_bottom_controls`. While `portrait_top_controls` is unset ([topCsv] is
 * null) the upper row is derived by lifting [defaultTop] buttons out of the stored
 * bottom list, so every button the user had stays reachable and nothing is
 * duplicated. The layout editor materialises both lists explicitly on its first
 * portrait edit, after which the stored values are used exactly as written.
 */
internal object PortraitControlLayout {
  val defaultTop: List<PlayerButton> =
    listOf(
      PlayerButton.AUDIO_TRACK,
      PlayerButton.SUBTITLES,
      PlayerButton.PLAYBACK_SPEED,
      PlayerButton.MEDIA_INFO,
      PlayerButton.MORE_OPTIONS,
    )

  val defaultBottom: List<PlayerButton> =
    listOf(
      PlayerButton.SCREEN_ROTATION,
      PlayerButton.SWITCH_PLAYER_LAYOUT,
      PlayerButton.BACKGROUND_PLAYBACK,
      PlayerButton.LOCK_CONTROLS,
    )

  fun resolve(
    topCsv: String?,
    bottomCsv: String,
    parse: (String, MutableSet<PlayerButton>) -> List<PlayerButton>,
  ): Pair<List<PlayerButton>, List<PlayerButton>> =
    if (topCsv == null) {
      val stored = parse(bottomCsv, mutableSetOf())
      val top = defaultTop.filter { it in stored }
      top to stored.filterNot { it in top }
    } else {
      val used = mutableSetOf<PlayerButton>()
      val top = parse(topCsv, used)
      top to parse(bottomCsv, used)
    }
}
