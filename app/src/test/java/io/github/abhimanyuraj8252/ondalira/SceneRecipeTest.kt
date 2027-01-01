// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira

import io.github.abhimanyuraj8252.ondalira.ui.preferences.SceneRecipe
import kotlinx.serialization.json.Json
import org.junit.Test

class SceneRecipeTest {
  @Test fun decodesVersionedPresetAndFormatsTimestamp() {
    val preset = Json.decodeFromString<SceneRecipe>(
      """{"version":1,"action":"save-playback-bookmark","label":"Review"}""",
    )
    check(preset.bookmarkTitle(42999) == "Review 42s")
  }

  @Test fun rejectsUnsupportedRuntimeFieldsAndInvalidLabels() {
    for (content in listOf(
      """{"version":2}""",
      """{"action":"run-script"}""",
      """{"script":"example"}""",
      """{"label":"  "}""",
      """{"label":"bad\nlabel"}""",
      """{"label":"${"x".repeat(49)}"}""",
    )) {
      check(runCatching { Json.decodeFromString<SceneRecipe>(content) }.isFailure)
    }
  }
}
