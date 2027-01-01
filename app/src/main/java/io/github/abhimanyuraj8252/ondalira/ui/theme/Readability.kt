/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

/**
 * Last line of defence for readable text, applied to every displayed scheme
 * (built-in preset, custom theme, dynamic color, gray, AMOLED, plugin tokens).
 *
 * Presets already derive a contrast-safe ink, so this is a no-op for them.
 * It matters when a color is chosen freely — a custom "Text and icons" /
 * "Background text" override, a plugin token, a dynamic palette — where the
 * picked color could land on a surface it disappears into (white text on the
 * cream canvas, black text on the navy canvas, yellow on white, ...).
 * Any such color is blended toward black or white, hue preserved, only as
 * far as needed to clear 4.5:1 against the surface it actually sits on.
 * The user's hue choice survives; only its lightness is corrected.
 */
internal fun ColorScheme.withReadableTextColors(): ColorScheme {
  // Cards/wells may be translucent in glass mode; judge text against what the
  // eye sees, i.e. the fill composited over the page background.
  fun opaque(fill: Color): Color = fill.compositeOverReadable(background)

  // Only surfaces on the same side of the luminance scale as the background
  // can share one ink. An inverted custom theme (dark "light" background with
  // fixed white cards) has no single ink clearing 4.5:1 on both, so the page
  // background — where most text sits, and what the wallpaper scrim matches —
  // wins instead of landing readable on neither.
  val backgroundIsLight = background.luminance() >= 0.5f
  fun inkSurfaces(fills: List<Color>): List<Color> {
    val sameSide =
      fills.map(::opaque).filter { (it.luminance() >= 0.5f) == backgroundIsLight }
    return (listOf(background) + sameSide).distinct()
  }

  fun readable(
    text: Color,
    fills: List<Color>,
  ): Color = text.copy(alpha = 1f).withMinimumContrastAgainst(inkSurfaces(fills))

  fun readableOn(
    text: Color,
    fill: Color,
  ): Color = text.copy(alpha = 1f).withMinimumContrastAgainst(listOf(opaque(fill)))

  // Accents are text too (eyebrows, section labels, links, selected rows), so
  // changing the appearance color re-derives a text-grade accent: same hue,
  // lightness corrected only until it clears 4.5:1 on the page and card
  // surfaces. Fills follow the corrected accent and their on-colors are
  // judged against the corrected fill, never the raw pick.
  val textSurfaces = listOf(surface, surfaceContainer, surfaceContainerHigh)
  val readablePrimary = readable(primary, textSurfaces)
  val readableSecondary = readable(secondary, textSurfaces)
  val readableTertiary = readable(tertiary, textSurfaces)
  val readableError = readable(error, textSurfaces)

  return copy(
    primary = readablePrimary,
    secondary = readableSecondary,
    tertiary = readableTertiary,
    error = readableError,
    surfaceTint = readablePrimary,
    // Outline doubles as muted text in places; hold it to the 3:1 non-text
    // floor so it never vanishes, without making borders shout at 4.5:1.
    outline =
      outline.copy(alpha = 1f).withMinimumContrastAgainst(
        inkSurfaces(listOf(surface, surfaceContainer)),
        MINIMUM_UI_CONTRAST,
      ),
    inversePrimary = readableOn(inversePrimary, inverseSurface),
    onBackground = readable(onBackground, listOf(background)),
    onSurface = readable(onSurface, listOf(surface, surfaceContainer, surfaceContainerHigh)),
    onSurfaceVariant = readable(onSurfaceVariant, listOf(surfaceVariant, surfaceContainer)),
    onPrimary = readableOn(onPrimary, readablePrimary),
    onPrimaryContainer = readableOn(onPrimaryContainer, primaryContainer),
    onSecondary = readableOn(onSecondary, readableSecondary),
    onSecondaryContainer = readableOn(onSecondaryContainer, secondaryContainer),
    onTertiary = readableOn(onTertiary, readableTertiary),
    onTertiaryContainer = readableOn(onTertiaryContainer, tertiaryContainer),
    onError = readableOn(onError, readableError),
    onErrorContainer = readableOn(onErrorContainer, errorContainer),
    inverseOnSurface = readableOn(inverseOnSurface, inverseSurface),
    onPrimaryFixed = readableOn(onPrimaryFixed, primaryFixed),
    onPrimaryFixedVariant = readableOn(onPrimaryFixedVariant, primaryFixedDim),
    onSecondaryFixed = readableOn(onSecondaryFixed, secondaryFixed),
    onSecondaryFixedVariant = readableOn(onSecondaryFixedVariant, secondaryFixedDim),
    onTertiaryFixed = readableOn(onTertiaryFixed, tertiaryFixed),
    onTertiaryFixedVariant = readableOn(onTertiaryFixedVariant, tertiaryFixedDim),
  )
}

private fun Color.compositeOverReadable(background: Color): Color {
  if (alpha >= 1f) return copy(alpha = 1f)
  val a = alpha + background.alpha * (1f - alpha)
  if (a == 0f) return Color.Black
  return Color(
    red = (red * alpha + background.red * background.alpha * (1f - alpha)) / a,
    green = (green * alpha + background.green * background.alpha * (1f - alpha)) / a,
    blue = (blue * alpha + background.blue * background.alpha * (1f - alpha)) / a,
    alpha = 1f,
  )
}
