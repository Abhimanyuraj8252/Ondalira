// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Custom gradient builder, highlighted/alternating text colors and text
 * styling: validation, ordering, saved-list storage and the contrast
 * guarantees every mode promises in light and dark.
 */
class AppearanceCustomizationTest {
  private val lightSurfaces = listOf(Color(0xFFF6EFE3), Color(0xFFFFFFFF), Color(0xFFF1E6D4))
  private val darkSurfaces = listOf(Color(0xFF07141D), Color(0xFF0E2231), Color(0xFF16303F))
  private val red = Color(0xFFFF0000)
  private val green = Color(0xFF00FF00)
  private val blue = Color(0xFF0000FF)
  private val yellow = Color(0xFFFFFF00)
  private val magenta = Color(0xFFFF00FF)

  @Test
  fun gradientStopsValidateTwoToFive() {
    assertFalse(isValidGradientStops(emptyList()))
    assertFalse(isValidGradientStops(listOf(red)))
    assertTrue(isValidGradientStops(listOf(red, blue)))
    assertTrue(isValidGradientStops(listOf(red, green, blue, yellow, magenta)))
    assertFalse(
      isValidGradientStops(listOf(red, green, blue, yellow, magenta, red)),
    )
    assertFalse(isValidGradientStops(listOf(red, Color.Transparent)))
  }

  @Test
  fun gradientStopsAddRemoveMoveRecolor() {
    val two = listOf(red, blue)
    val three = gradientStopsWithAdded(two, afterIndex = 0)
    assertEquals(3, three.size)
    assertEquals(red, three[0])
    assertEquals(blue, three[2])
    // Added stop is the midpoint, not a jump.
    assertTrue(three[1].red in 0.3f..0.85f && three[1].blue in 0.3f..0.85f && three[1].green < 0.35f)

    val five = listOf(red, green, blue, yellow, magenta)
    assertEquals(five, gradientStopsWithAdded(five, afterIndex = 2))
    assertEquals(two, gradientStopsWithRemoved(two, 0))
    assertEquals(listOf(red, blue), gradientStopsWithRemoved(three, 1))
    assertEquals(three, gradientStopsWithRemoved(three, 9))

    assertEquals(listOf(blue, red), gradientStopsMoved(two, from = 0, to = 1))
    assertEquals(listOf(green, blue, red), gradientStopsMoved(listOf(red, green, blue), 0, 2))
    assertEquals(two, gradientStopsMoved(two, from = 5, to = 0))
    assertEquals(two, gradientStopsMoved(two, from = 1, to = 99))

    val recolored = gradientStopsWithColor(two, 1, green.copy(alpha = 0.2f))
    assertEquals(1f, recolored[1].alpha)
    assertEquals(green.red, recolored[1].red)
    assertEquals(two, gradientStopsWithColor(two, 7, green))
  }

  @Test
  fun fiveStopGradientsStayReadable() {
    val stops = listOf(red, yellow, green, blue, magenta)
    for (surfaces in listOf(lightSurfaces, darkSurfaces)) {
      val accent = accentGradientOrNull(stops, surfaces)!!
      assertEquals(5, accent.stops.size)
      for (stop in accent.stops) {
        assertTrue(accent.onColor.contrastRatio(stop) >= 4.5f)
      }
      val text = textGradientOrNull(stops, surfaces)!!
      assertEquals(5, text.stops.size)
      for (stop in text.stops) {
        for (surface in surfaces) {
          assertTrue(stop.contrastRatio(surface) >= 4.5f)
        }
      }
    }
    // Parse/serialize keep all five stops now.
    val parsed = parseAccentGradientColors(serializeAccentGradientColors(stops))
    assertEquals(5, parsed.size)
  }

  @Test
  fun gradientReadabilityWarnsOnlyWhenAdjustmentNeeded() {
    val pale = listOf(Color(0xFFFFFF00), Color(0xFFFFFFFF))
    assertTrue(gradientReadability(pale, lightSurfaces, 4.5f).needsAdjustment)
    assertTrue(gradientReadability(pale, lightSurfaces, 3f).needsAdjustment)
    val strong = listOf(Color(0xFF1565C0), Color(0xFF7C4DFF))
    assertFalse(gradientReadability(strong, lightSurfaces, 3f).needsAdjustment)
    assertTrue(gradientReadability(emptyList(), lightSurfaces, 4.5f).needsAdjustment)
  }

  @Test
  fun savedGradientsRoundTripDedupeAndDelete() {
    val sunset = SavedGradient("My sunset", listOf(red, yellow, magenta))
    val ocean = SavedGradient("Ocean", listOf(blue, green))
    val stored = serializeSavedGradients(listOf(sunset, ocean))
    assertEquals(listOf(sunset, ocean), parseSavedGradients(stored))

    // Garbage entries are dropped, never crash the picker.
    assertEquals(
      listOf(ocean),
      parseSavedGradients("broken;;NoStops|;Ocean|${serializeAccentGradientColors(ocean.stops)}"),
    )
    assertTrue(parseSavedGradients("").isEmpty())

    // Re-saving same stops or same name replaces instead of duplicating.
    val renamed = SavedGradient("Renamed", sunset.stops)
    assertEquals(listOf(renamed, ocean), savedGradientsWithAdded(listOf(sunset, ocean), renamed))
    val recolored = SavedGradient("Ocean", listOf(red, blue))
    assertEquals(
      listOf(recolored, sunset),
      savedGradientsWithAdded(listOf(sunset, ocean), recolored),
    )
    // Invalid gradients are refused.
    assertEquals(
      listOf(ocean),
      savedGradientsWithAdded(listOf(ocean), SavedGradient("Bad", listOf(red))),
    )
    assertEquals(listOf(ocean), savedGradientsWithRemoved(listOf(sunset, ocean), sunset))
    // Names cannot break the storage format.
    assertEquals("a b c", sanitizeSavedGradientName("a|b;c\n"))
  }

  @Test
  fun highlightedResolutionDefaultsAndSameAsNormal() {
    val custom = 0xFFFFD54F.toInt()
    val normal = 0xFF101418.toInt()
    val themeInk = 0xFF1C2833.toInt()
    assertEquals(0, resolveHighlightedTextArgb(0, false, normal, themeInk))
    assertEquals(custom, resolveHighlightedTextArgb(custom, false, normal, themeInk))
    assertEquals(custom, resolveHighlightedTextArgb(custom, true, normal, themeInk))
    assertEquals(normal, resolveHighlightedTextArgb(0, true, normal, themeInk))
    assertEquals(themeInk, resolveHighlightedTextArgb(0, true, 0, themeInk))
  }

  @Test
  fun highlightedColorReachesAccentTokensReadably() {
    for (theme in AppTheme.entries) {
      for (scheme in listOf(theme.getLightColorScheme(), theme.getDarkColorScheme())) {
        // Worst case pick: pale yellow.
        val highlighted =
          scheme
            .withHighlightedTextColor(0xFFFFFF00.toInt())
            .withReadableTextColors()
        assertTrue(
          highlighted.primary.contrastRatio(highlighted.background) >= 4.5f,
        )
        assertTrue(
          highlighted.onPrimaryContainer.contrastRatio(highlighted.primaryContainer) >= 4.5f,
        )
        assertTrue(
          highlighted.onSecondaryContainer.contrastRatio(highlighted.secondaryContainer) >= 4.5f,
        )
        assertTrue(highlighted.onPrimary.contrastRatio(highlighted.primary) >= 4.5f)
        // Normal ink is untouched by the highlighted pick.
        assertEquals(scheme.onSurface, highlighted.onSurface)
        // Unset highlighted color changes nothing at all.
        assertEquals(scheme, scheme.withHighlightedTextColor(0))
      }
    }
  }

  @Test
  fun alternatingWordsCycleAndPreserveSpacing() {
    val colors = listOf(red, green, blue)
    val text = alternatingWordText("Your  library\nnow open", colors)
    assertEquals("Your  library\nnow open", text.text)
    val spans = text.spanStyles
    assertEquals(4, spans.size)
    assertEquals(red, spans[0].item.color)
    assertEquals(green, spans[1].item.color)
    assertEquals(blue, spans[2].item.color)
    assertEquals(red, spans[3].item.color)
    assertEquals("Your", text.text.substring(spans[0].start, spans[0].end))
    assertEquals("library", text.text.substring(spans[1].start, spans[1].end))
    assertTrue(alternatingWordText("", colors).spanStyles.isEmpty())
    assertEquals(blue, alternatingColorFor(-1, colors))
  }

  @Test
  fun alternatingColorsAreCorrectedToTextFloor() {
    val raw = listOf(Color(0xFFFFFF00), Color(0xFF81D4FA), Color(0xFFF48FB1), red)
    for (surfaces in listOf(lightSurfaces, darkSurfaces)) {
      val corrected = alternatingTextColorsOrNull(raw, surfaces)!!
      assertEquals(MAX_ALTERNATING_COLORS, corrected.size)
      for (color in corrected) {
        for (surface in surfaces) {
          assertTrue(color.contrastRatio(surface) >= 4.5f)
        }
      }
    }
    assertNull(alternatingTextColorsOrNull(listOf(red), lightSurfaces))
    assertNull(alternatingTextColorsOrNull(emptyList(), lightSurfaces))
  }

  @Test
  fun textStylingShiftsEveryStyleAndDefaultIsIdentity() {
    val base = typographyWithFontFamily(androidx.compose.ui.text.font.FontFamily.SansSerif)
    assertEquals(base, base.withTextStyling(TextStyleAdjustment()))

    val boldSpacious =
      base.withTextStyling(
        TextStyleAdjustment(
          AppTextWeight.Bold.weightDelta,
          AppLetterSpacing.Spacious.deltaSp,
        ),
      )
    assertEquals(FontWeight.SemiBold, boldSpacious.bodyMedium.fontWeight)
    assertEquals(FontWeight.Black, boldSpacious.titleLarge.fontWeight)
    assertEquals(
      base.bodyMedium.letterSpacing.value + AppLetterSpacing.Spacious.deltaSp,
      boldSpacious.bodyMedium.letterSpacing.value,
      0.001f,
    )
    assertNotEquals(base.labelSmall.fontWeight, boldSpacious.labelSmall.fontWeight)
    assertEquals(
      base.displayLargeEmphasized.letterSpacing.value + AppLetterSpacing.Spacious.deltaSp,
      boldSpacious.displayLargeEmphasized.letterSpacing.value,
      0.001f,
    )

    val regularCompact =
      base.withTextStyling(
        TextStyleAdjustment(
          AppTextWeight.Regular.weightDelta,
          AppLetterSpacing.Compact.deltaSp,
        ),
      )
    assertEquals(FontWeight.Normal, regularCompact.bodyMedium.fontWeight)
    assertEquals(FontWeight.Bold, regularCompact.titleLarge.fontWeight)
    // Hierarchy survives: titles stay heavier than body in every option.
    assertTrue(
      (regularCompact.titleLarge.fontWeight?.weight ?: 0) >
        (regularCompact.bodyMedium.fontWeight?.weight ?: 0),
    )
  }

  @Test
  fun gradientWallpaperUriRoundTrips() {
    val stops = listOf(red, green, blue)
    val uri = gradientWallpaperUri(stops)
    assertTrue(isGradientWallpaperUri(uri))
    assertEquals(
      stops.map { it.toArgb() },
      parseGradientWallpaperUri(uri)?.map { it.toArgb() },
    )
    assertNull(parseGradientWallpaperUri("preset:aurora"))
    assertNull(parseGradientWallpaperUri("gradient:FFFF0000"))
    assertFalse(isGradientWallpaperUri("content://media/1"))
  }
}
