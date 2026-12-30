// SPDX-License-Identifier: AGPL-3.0-or-later

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WindowPaletteTest {
  @Test
  fun opaqueAndOpticalPanelsHaveDistinctMaterials() {
    for (dark in listOf(false, true)) {
      val base = if (dark) darkColorScheme() else lightColorScheme()
      for (gray in if (dark) listOf(true, false) else listOf(false)) {
        for (glass in listOf(true, false)) {
          val scheme = base.windowPalette(brand = true, glass = glass, dark = dark, gray = gray)
          val panels = listOf(scheme.surfaceContainerLow, scheme.surfaceContainer, scheme.surfaceContainerHigh)
          assertTrue(panels.all { if (glass) it.alpha in 0.6f..0.9f else it.alpha == 1f })
          assertEquals(base.background, scheme.background)
          val ink = scheme.onPrimary.luminance()
          val fill = scheme.primary.luminance()
          assertTrue((maxOf(ink, fill) + 0.05f) / (minOf(ink, fill) + 0.05f) >= 4.5f)
        }
      }
    }
  }

  @Test
  fun customAccentAndAmoledCanvasSurviveGlassToggle() {
    val base = darkColorScheme(primary = Color(0xFFDE9CE7), background = Color.Black)
    for (glass in listOf(false, true)) {
      val result = base.windowPalette(brand = false, glass = glass, dark = true, gray = false)
      assertEquals(base.primary, result.primary)
      assertEquals(Color.Black, result.background)
    }
  }
}
