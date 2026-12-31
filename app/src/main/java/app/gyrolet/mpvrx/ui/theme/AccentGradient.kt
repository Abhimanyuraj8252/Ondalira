/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp

/**
 * Multi-color accent gradient the user can pick in Appearance.
 *
 * Whatever stops the user chooses, the derived gradient must still look good and
 * stay readable: every stop is contrast-normalized against the surfaces it sits
 * on (3:1 UI floor, hue preserved), then all stops are blended together toward
 * black or white only as far as needed for the on-color to clear 4.5:1 against
 * EVERY stop. [solid] is the contrast-safe midpoint used wherever a single
 * Color is required (Material primary, chips, progress).
 */
data class AccentGradient(
  val stops: List<Color>,
  val onColor: Color,
  val solid: Color,
) {
  fun brush(): Brush = Brush.horizontalGradient(stops)

  fun softBrush(alpha: Float = 0.22f): Brush =
    Brush.horizontalGradient(stops.map { it.copy(alpha = alpha) })
}

/** Null when the gradient accent is off; surfaces then use the solid primary. */
val LocalAccentGradient = staticCompositionLocalOf<AccentGradient?> { null }

/** Built-in gradient presets offered in Appearance; custom stops are also allowed. */
val AccentGradientPresets: List<Pair<String, List<Color>>> =
  listOf(
    "Cyan Coral" to listOf(Color(0xFF54E1E9), Color(0xFFF08A72)),
    "Ocean Violet" to listOf(Color(0xFF1565C0), Color(0xFF7C4DFF)),
    "Mint Teal" to listOf(Color(0xFF8CD9A0), Color(0xFF0E9594)),
    "Sunset" to listOf(Color(0xFFF6BD60), Color(0xFFE26A52), Color(0xFF9D4EDD)),
    "Rose Gold" to listOf(Color(0xFFE993C1), Color(0xFFF2C48D)),
    "Deep Ocean" to listOf(Color(0xFF0E9594), Color(0xFF1565C0), Color(0xFF54E1E9)),
    "Ember" to listOf(Color(0xFFF08A72), Color(0xFFBC392C)),
    "Aurora" to listOf(Color(0xFF8CD9A0), Color(0xFF54E1E9), Color(0xFF7C4DFF)),
  )

/** Parses "AARRGGBB,AARRGGBB[,AARRGGBB]" stop colors; invalid entries are dropped. */
fun parseAccentGradientColors(value: String): List<Color> =
  value
    .split(',')
    .mapNotNull { token ->
      token.trim().takeIf { it.isNotEmpty() }?.let {
        runCatching { Color(it.toLong(16).toInt()) }.getOrNull()
      }
    }
    .take(3)

fun serializeAccentGradientColors(colors: List<Color>): String =
  colors.take(3).joinToString(",") { color ->
    val argb =
      (0xFF shl 24) or
        ((color.red * 255).toInt() shl 16) or
        ((color.green * 255).toInt() shl 8) or
        (color.blue * 255).toInt()
    "%08X".format(argb)
  }

/**
 * Builds a readable gradient from raw user stops, or null when fewer than two
 * usable stops remain. [surfaces] are the backgrounds the gradient sits on.
 */
fun accentGradientOrNull(
  rawStops: List<Color>,
  surfaces: List<Color>,
): AccentGradient? {
  val usable = rawStops.filter { it.alpha > 0.05f }.take(3)
  if (usable.size < 2) return null

  // 1. Each stop clears the 3:1 UI floor against every surface.
  var stops = usable.map { it.copy(alpha = 1f).withMinimumContrastAgainst(surfaces, MINIMUM_UI_CONTRAST) }

  // 2. Pick the on-color with the best worst-case contrast, then blend all stops
  //    away from it until that worst case clears 4.5:1. Blending together keeps
  //    the gradient harmonious instead of crushing one stop.
  fun worstOnContrast(on: Color, candidates: List<Color>): Float =
    candidates.minOf { on.contrastRatio(it) }

  val blackWorst = worstOnContrast(Color.Black, stops)
  val whiteWorst = worstOnContrast(Color.White, stops)
  val onColor = if (blackWorst >= whiteWorst) Color.Black else Color.White
  if (maxOf(blackWorst, whiteWorst) < 4.5f) {
    val target = if (onColor == Color.Black) Color.White else Color.Black
    var insufficient = 0f
    var sufficient = 1f
    repeat(14) {
      val fraction = (insufficient + sufficient) / 2f
      val candidate = stops.map { lerp(it, target, fraction) }
      if (worstOnContrast(onColor, candidate) >= 4.5f) {
        sufficient = fraction
      } else {
        insufficient = fraction
      }
    }
    stops = stops.map { lerp(it, target, sufficient) }
  }

  val solid =
    stops
      .reduce { acc, color -> lerp(acc, color, 0.5f) }
      .withMinimumContrastAgainst(surfaces, MINIMUM_UI_CONTRAST)
  return AccentGradient(stops = stops, onColor = onColor, solid = solid)
}
