// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import kotlinx.serialization.Serializable

/** A preset describes one host-owned action. It has no executable instructions. */
@Serializable
internal data class SceneRecipe(
  val version: Int = 1,
  val action: String = "save-playback-bookmark",
  val label: String = "Scene",
) {
  init {
    require(version == 1 && action == "save-playback-bookmark")
    require(label.isNotBlank() && label.length <= MAX_LABEL_LENGTH && label.none(Char::isISOControl))
  }

  fun bookmarkTitle(positionMs: Long): String = "${label.trim()} ${positionMs.coerceAtLeast(0) / 1000}s"

  companion object {
    const val MAX_LABEL_LENGTH = 48
    const val MAX_BYTES = 2048
  }
}
