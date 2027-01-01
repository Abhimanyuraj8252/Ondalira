// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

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
          assertTrue(panels.all { if (glass) it.alpha in 0.3f..0.9f else it.alpha == 1f })
          assertEquals(base.background, scheme.background)
          val ink = scheme.onPrimary.luminance()
          val fill = scheme.primary.luminance()
          assertTrue((maxOf(ink, fill) + 0.05f) / (minOf(ink, fill) + 0.05f) >= 4.5f)
        }
      }
    }
  }

  @Test
  fun defaultThemeBrandAccentReplacesPalettePrimary() {
    // Appearance previews resolve through this same window palette, so these
    // are the accents the Lavender card must show — not its stored primary.
    val light = AppTheme.Lavender.getLightColorScheme().windowPalette(brand = true, glass = false, dark = false, gray = false)
    val dark = AppTheme.Lavender.getDarkColorScheme().windowPalette(brand = true, glass = false, dark = true, gray = false)
    val gray = AppTheme.Lavender.getGrayColorScheme().windowPalette(brand = true, glass = false, dark = true, gray = true)
    assertEquals(Color(0xFF1565C0), light.primary)
    assertEquals(Color(0xFF54E1E9), dark.primary)
    assertEquals(Color(0xFF99DEB0), gray.primary)
  }

  @Test
  fun glassKeepsSolidAccentAndTierHues() {
    // Glass is a material change only: same accent, same tier hues, alpha differs.
    for (dark in listOf(false, true)) {
      for (gray in if (dark) listOf(true, false) else listOf(false)) {
        val base =
          if (dark) AppTheme.Lavender.getDarkColorScheme() else AppTheme.Lavender.getLightColorScheme()
        val solid = base.windowPalette(brand = true, glass = false, dark = dark, gray = gray)
        val glass = base.windowPalette(brand = true, glass = true, dark = dark, gray = gray)
        assertEquals(solid.primary, glass.primary)
        assertEquals(solid.onPrimary, glass.onPrimary)
        assertEquals(solid.background, glass.background)
        val solidTiers =
          listOf(
            solid.surfaceContainerLowest,
            solid.surfaceContainerLow,
            solid.surfaceContainerHigh,
            solid.surfaceContainerHighest,
          )
        val glassTiers =
          listOf(
            glass.surfaceContainerLowest,
            glass.surfaceContainerLow,
            glass.surfaceContainerHigh,
            glass.surfaceContainerHighest,
          )
        solidTiers.zip(glassTiers).forEach { (solidTier, glassTier) ->
          assertEquals(solidTier.copy(alpha = 1f), glassTier.copy(alpha = 1f))
          assertTrue(glassTier.alpha < 1f)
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
