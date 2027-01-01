// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Any accent a user picks (built-in theme or custom color) must stay readable:
 * accents clear 3:1 against the surfaces they sit on, text on accents/containers
 * clears 4.5:1, in light, dark, gray and AMOLED.
 */
class ContrastDerivationTest {
  @Test
  fun everyBuiltInThemeClearsContrastFloors() {
    for (theme in AppTheme.entries) {
      val schemes =
        listOf(
          "light" to theme.getLightColorScheme(),
          "dark" to theme.getDarkColorScheme(),
          "gray" to theme.getGrayColorScheme(),
          "amoled" to theme.getAmoledColorScheme(),
        )
      for ((mode, scheme) in schemes) {
        val surfaces =
          listOf(
            scheme.background,
            scheme.surface,
            scheme.surfaceContainerLow,
            scheme.surfaceContainer,
            scheme.surfaceContainerHigh,
            scheme.surfaceContainerHighest,
          )
        for ((role, accent) in
          listOf("primary" to scheme.primary, "secondary" to scheme.secondary, "tertiary" to scheme.tertiary)) {
          val worst = surfaces.minOf { accent.contrastRatio(it) }
          assertTrue("${theme.name} $mode $role accent contrast $worst < 3", worst >= 3f)
        }
        for ((role, on, fill) in
          listOf(
            Triple("onPrimary", scheme.onPrimary, scheme.primary),
            Triple("onSecondary", scheme.onSecondary, scheme.secondary),
            Triple("onTertiary", scheme.onTertiary, scheme.tertiary),
            Triple("onPrimaryContainer", scheme.onPrimaryContainer, scheme.primaryContainer),
            Triple("onSecondaryContainer", scheme.onSecondaryContainer, scheme.secondaryContainer),
            Triple("onTertiaryContainer", scheme.onTertiaryContainer, scheme.tertiaryContainer),
            Triple("onBackground", scheme.onBackground, scheme.background),
            Triple("onSurface", scheme.onSurface, scheme.surface),
            Triple("onSurfaceVariant", scheme.onSurfaceVariant, scheme.background),
          )) {
          val ratio = on.contrastRatio(fill)
          assertTrue("${theme.name} $mode $role contrast $ratio < 4.5", ratio >= 4.5f)
        }
      }
    }
  }

  @Test
  fun worstCaseCustomColorsStayReadable() {
    val nasty =
      listOf(
        Color(0xFFE993C1), // pastel pink
        Color(0xFFFFFF00), // pure yellow
        Color(0xFF00FF00), // neon green
        Color(0xFFFFFFFF), // white accent
        Color(0xFF000000), // black accent
        Color(0xFF808080), // mid gray
      )
    for (accent in nasty) {
      val definition =
        CustomThemeDefinition(
          name = "test",
          primaryLight = accent,
          primaryDark = accent,
          secondaryLight = accent,
          secondaryDark = accent,
          tertiaryLight = accent,
          tertiaryDark = accent,
          backgroundLight = Color(0xFFF6EFE3),
          backgroundDark = Color(0xFF07141D),
        )
      for (scheme in listOf(definition.lightColorScheme(), definition.darkColorScheme())) {
        assertTrue(scheme.primary.contrastRatio(scheme.surfaceContainer) >= 3f)
        assertTrue(scheme.onPrimary.contrastRatio(scheme.primary) >= 4.5f)
        assertTrue(scheme.onSurface.contrastRatio(scheme.surface) >= 4.5f)
      }
    }
  }

  @Test
  fun darkCustomBackgroundKeepsInkReadable() {
    val definition =
      CustomThemeDefinition(
        name = "dark-bg",
        primaryLight = Color(0xFF1565C0),
        primaryDark = Color(0xFF4FD3E8),
        secondaryLight = Color(0xFF4F6B7D),
        secondaryDark = Color(0xFF9AB4C5),
        tertiaryLight = Color(0xFFE26A52),
        tertiaryDark = Color(0xFFF08A72),
        backgroundLight = Color(0xFF10202E), // user picked a dark "light" background
        backgroundDark = Color(0xFFF6EFE3), // and a light "dark" background
      )
    assertTrue(definition.lightColorScheme().onSurface.contrastRatio(Color(0xFF10202E)) >= 4.5f)
    assertTrue(definition.darkColorScheme().onSurface.contrastRatio(Color(0xFFF6EFE3)) >= 4.5f)
    // Muted ink is derived against the background alone too: against both the
    // fixed surfaceVariant and an inverted background no color can clear
    // 4.5:1, so the background (what it mostly sits on) must win.
    assertTrue(definition.lightColorScheme().onSurfaceVariant.contrastRatio(Color(0xFF10202E)) >= 4.5f)
    assertTrue(definition.darkColorScheme().onSurfaceVariant.contrastRatio(Color(0xFFF6EFE3)) >= 4.5f)
  }

  @Test
  fun anyPickedTextColorIsAutoCorrectedToReadable() {
    // White text on the cream canvas, black text on the navy canvas, yellow
    // on white: whatever the user picks for text, it must end up readable.
    val nastyText =
      listOf(Color.White, Color.Black, Color(0xFFFFFF00), Color(0xFF00FF00), Color(0xFFF6EFE3), Color(0xFF07141D))
    for (text in nastyText) {
      val overrides =
        mapOf(
          ThemeColorRole.OnSurface to text,
          ThemeColorRole.OnBackground to text,
          ThemeColorRole.OnSurfaceVariant to text,
          ThemeColorRole.OnPrimary to text,
        )
      val definition =
        CustomThemeDefinition(
          name = "text-$text",
          primaryLight = Color(0xFF1565C0),
          primaryDark = Color(0xFF4FD3E8),
          secondaryLight = Color(0xFF4F6B7D),
          secondaryDark = Color(0xFF9AB4C5),
          tertiaryLight = Color(0xFFE26A52),
          tertiaryDark = Color(0xFFF08A72),
          backgroundLight = Color(0xFFF6EFE3),
          backgroundDark = Color(0xFF07141D),
          lightOverrides = overrides,
          darkOverrides = overrides,
        )
      for (scheme in
        listOf(
          definition.lightColorScheme(),
          definition.darkColorScheme(),
          definition.darkColorScheme(amoledMode = true),
        )) {
        assertTrue("onSurface $text", scheme.onSurface.contrastRatio(scheme.background) >= 4.5f)
        assertTrue("onBackground $text", scheme.onBackground.contrastRatio(scheme.background) >= 4.5f)
        assertTrue("onSurfaceVariant $text", scheme.onSurfaceVariant.contrastRatio(scheme.background) >= 4.5f)
        assertTrue("onPrimary $text", scheme.onPrimary.contrastRatio(scheme.primary) >= 4.5f)
      }
    }
  }

  @Test
  fun wallpaperScrimKeepsInkReadableOnEveryWallpaperBrightness() {
    // The owner bug: text unreadable on almost every wallpaper. For every
    // theme background and every wallpaper brightness/spread, even the worst
    // single pixel behind a glyph must keep the theme ink at 4.5:1.
    val themes =
      listOf(
        ondaliraLightCanvas to ondaliraLightInk,
        ondaliraDarkCanvas to ondaliraDarkInk,
        ondaliraGrayCanvas to ondaliraGrayInk,
        Color.Black to ondaliraDarkInk, // AMOLED
      )
    val worstPixels = listOf(Color.Black, Color.White, Color.Red, Color(0xFFFFFF00), Color(0xFF00FF00))
    for ((background, ink) in themes) {
      for (lum in listOf(0f, 0.15f, 0.35f, 0.55f, 0.75f, 1f)) {
        for (spread in listOf(0f, 0.15f, 0.35f)) {
          val scrim = wallpaperScrimColor(background, lum, spread)
          for (pixel in worstPixels) {
            val effective =
              Color(
                red = scrim.red * scrim.alpha + pixel.red * (1f - scrim.alpha),
                green = scrim.green * scrim.alpha + pixel.green * (1f - scrim.alpha),
                blue = scrim.blue * scrim.alpha + pixel.blue * (1f - scrim.alpha),
              )
            val ratio = ink.contrastRatio(effective)
            assertTrue(
              "bg=$background lum=$lum spread=$spread pixel=$pixel ratio=$ratio",
              ratio >= 4.5f,
            )
          }
        }
      }
    }
  }
}
