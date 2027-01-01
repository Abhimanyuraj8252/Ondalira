/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadabilityFontTest {
  @Test
  fun `accent picked for appearance stays readable as text on light surfaces`() {
    // A freely picked yellow accent must darken until labels in it read on cream/white.
    val scheme =
      lightColorScheme(
        background = Color(0xFFFFF8EC),
        surface = Color(0xFFFFF8EC),
        surfaceContainer = Color(0xFFF3EAD8),
        surfaceContainerHigh = Color(0xFFEADFC8),
        primary = Color(0xFFFFEB3B),
        secondary = Color(0xFFCDDC39),
        tertiary = Color(0xFFFFC107),
        error = Color(0xFFFF9800),
        outline = Color(0xFFFFF59D),
      ).withReadableTextColors()
    listOf(scheme.primary, scheme.secondary, scheme.tertiary, scheme.error).forEach { accent ->
      assertTrue(accent.contrastRatio(scheme.background) >= 4.5f)
      assertTrue(accent.contrastRatio(scheme.surfaceContainer) >= 4.5f)
    }
    assertTrue(scheme.onPrimary.contrastRatio(scheme.primary) >= 4.5f)
    assertTrue(scheme.outline.contrastRatio(scheme.surface) >= 3f)
    assertEquals(scheme.primary, scheme.surfaceTint)
  }

  @Test
  fun `accent picked for appearance stays readable as text on dark surfaces`() {
    val scheme =
      darkColorScheme(
        background = Color(0xFF0B1220),
        surface = Color(0xFF0B1220),
        surfaceContainer = Color(0xFF16202F),
        surfaceContainerHigh = Color(0xFF1F2C3E),
        primary = Color(0xFF1A237E),
        outline = Color(0xFF263238),
      ).withReadableTextColors()
    assertTrue(scheme.primary.contrastRatio(scheme.background) >= 4.5f)
    assertTrue(scheme.primary.contrastRatio(scheme.surfaceContainer) >= 4.5f)
    assertTrue(scheme.onPrimary.contrastRatio(scheme.primary) >= 4.5f)
    assertTrue(scheme.outline.contrastRatio(scheme.surface) >= 3f)
  }

  @Test
  fun `font choices are offline selectable and keep hierarchy corrections`() {
    assertEquals(10, AppFontChoice.selectable.size)
    assertTrue(AppFontChoice.Downloaded !in AppFontChoice.selectable)
    assertTrue(AppFontChoice.Rounded.isBundled)
    assertTrue(!AppFontChoice.Serif.isBundled)
    // Mono/handwriting must not inherit negative title tracking.
    assertTrue(!AppFontChoice.Mono.tightTracking)
    assertTrue(!AppFontChoice.Handwritten.tightTracking)
    val mono = typographyWithFontFamily(
      androidx.compose.ui.text.font.FontFamily.Monospace,
      sizeScale = AppFontChoice.Mono.sizeScale,
      tightTracking = AppFontChoice.Mono.tightTracking,
    )
    assertEquals(0f, mono.titleLarge.letterSpacing.value, 0.001f)
    assertTrue(mono.titleLarge.fontSize.value < 20f)
  }
}
