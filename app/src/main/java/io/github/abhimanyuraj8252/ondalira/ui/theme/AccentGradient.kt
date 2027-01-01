/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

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

const val MIN_GRADIENT_STOPS = 2
const val MAX_GRADIENT_STOPS = 5
const val MAX_SAVED_GRADIENTS = 24

/** Parses "AARRGGBB,AARRGGBB[,...]" stop colors (2-5); invalid entries are dropped. */
fun parseAccentGradientColors(value: String): List<Color> =
  value
    .split(',')
    .mapNotNull { token ->
      token.trim().takeIf { it.isNotEmpty() }?.let {
        runCatching { Color(it.toLong(16).toInt()) }.getOrNull()
      }
    }
    .take(MAX_GRADIENT_STOPS)

fun serializeAccentGradientColors(colors: List<Color>): String =
  colors.take(MAX_GRADIENT_STOPS).joinToString(",") { color ->
    val argb =
      (0xFF shl 24) or
        ((color.red * 255).toInt() shl 16) or
        ((color.green * 255).toInt() shl 8) or
        (color.blue * 255).toInt()
    "%08X".format(argb)
  }

/**
 * Gradient for TEXT (headings/titles): stricter than the accent gradient —
 * every stop is corrected to the 4.5:1 text floor against [surfaces], hue
 * preserved, so no part of a title can fade into the background or a
 * wallpaper scrim. [AccentGradient.solid] is the midpoint body text uses.
 */
fun textGradientOrNull(
  rawStops: List<Color>,
  surfaces: List<Color>,
): AccentGradient? {
  val usable = rawStops.filter { it.alpha > 0.05f }.take(MAX_GRADIENT_STOPS)
  if (usable.size < 2) return null
  val stops =
    usable.map { it.copy(alpha = 1f).withMinimumContrastAgainst(surfaces) }
  val solid =
    stops
      .reduce { acc, color -> lerp(acc, color, 0.5f) }
      .withMinimumContrastAgainst(surfaces)
  return AccentGradient(stops = stops, onColor = solid.accessibleContentColor(), solid = solid)
}

/**
 * Builds a readable gradient from raw user stops, or null when fewer than two
 * usable stops remain. [surfaces] are the backgrounds the gradient sits on.
 */
fun accentGradientOrNull(
  rawStops: List<Color>,
  surfaces: List<Color>,
): AccentGradient? {
  val usable = rawStops.filter { it.alpha > 0.05f }.take(MAX_GRADIENT_STOPS)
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

// Custom gradient builder logic (pure; unit-tested)

/** A gradient is usable only with 2-5 opaque-enough stops. */
fun isValidGradientStops(stops: List<Color>): Boolean =
  stops.size in MIN_GRADIENT_STOPS..MAX_GRADIENT_STOPS && stops.all { it.alpha > 0.05f }

/**
 * Adds a stop after [afterIndex] (clamped), coloured as the midpoint toward
 * the next stop so the gradient does not jump; at the end it repeats the
 * last colour for the user to recolour. No-op at [MAX_GRADIENT_STOPS].
 */
fun gradientStopsWithAdded(
  stops: List<Color>,
  afterIndex: Int = stops.lastIndex,
): List<Color> {
  if (stops.size >= MAX_GRADIENT_STOPS || stops.isEmpty()) return stops
  val index = afterIndex.coerceIn(0, stops.lastIndex)
  val next = stops.getOrNull(index + 1)
  val inserted = if (next == null) stops[index] else lerp(stops[index], next, 0.5f)
  return stops.toMutableList().also { it.add(index + 1, inserted.copy(alpha = 1f)) }
}

/** Removes the stop at [index]; never drops below [MIN_GRADIENT_STOPS]. */
fun gradientStopsWithRemoved(
  stops: List<Color>,
  index: Int,
): List<Color> {
  if (stops.size <= MIN_GRADIENT_STOPS || index !in stops.indices) return stops
  return stops.toMutableList().also { it.removeAt(index) }
}

/** Moves a stop one step ([direction] -1/+1) or to an absolute [to] index. */
fun gradientStopsMoved(
  stops: List<Color>,
  from: Int,
  to: Int,
): List<Color> {
  if (from !in stops.indices) return stops
  val target = to.coerceIn(0, stops.lastIndex)
  if (target == from) return stops
  return stops.toMutableList().also { it.add(target, it.removeAt(from)) }
}

/** Recolours one stop, forcing it opaque (gradient stops are always opaque). */
fun gradientStopsWithColor(
  stops: List<Color>,
  index: Int,
  color: Color,
): List<Color> {
  if (index !in stops.indices) return stops
  return stops.toMutableList().also { it[index] = color.copy(alpha = 1f) }
}

/**
 * How the raw picked stops fare before auto-adjustment. [worstRawContrast] is
 * the weakest stop against the weakest surface; [needsAdjustment] is true
 * when any stop sits under [minimum] (4.5:1 for text gradients, 3:1 for the
 * accent gradient), i.e. the applied gradient's lightness will be corrected.
 * The builder shows this as a plain warning next to the safe preview.
 */
data class GradientReadability(
  val worstRawContrast: Float,
  val minimum: Float,
) {
  val needsAdjustment: Boolean get() = worstRawContrast < minimum
}

fun gradientReadability(
  stops: List<Color>,
  surfaces: List<Color>,
  minimum: Float,
): GradientReadability {
  if (stops.isEmpty() || surfaces.isEmpty()) return GradientReadability(1f, minimum)
  val worst =
    stops.minOf { stop ->
      surfaces.minOf { surface -> stop.copy(alpha = 1f).contrastRatio(surface) }
    }
  return GradientReadability(worst, minimum)
}

/** One user-saved custom gradient, reusable for the accent and text alike. */
data class SavedGradient(
  val name: String,
  val stops: List<Color>,
)

/** Names are stored inline, so separators/control characters are stripped. */
fun sanitizeSavedGradientName(name: String): String =
  name
    .replace(Regex("[|;\\r\\n\\t]"), " ")
    .replace(Regex("\\s+"), " ")
    .trim()
    .take(40)
    .trim()

/**
 * Saved-gradient storage: `Name|AARRGGBB,AARRGGBB;Name2|...` in one string
 * preference, separate from theme serialization so backups/downgrades never
 * break on it. Entries with a blank name or fewer than two valid stops are
 * dropped on parse; the list is capped at [MAX_SAVED_GRADIENTS].
 */
fun serializeSavedGradients(gradients: List<SavedGradient>): String =
  gradients
    .filter { isValidGradientStops(it.stops) }
    .take(MAX_SAVED_GRADIENTS)
    .joinToString(";") { gradient ->
      val name = sanitizeSavedGradientName(gradient.name).ifBlank { "Custom gradient" }
      "$name|${serializeAccentGradientColors(gradient.stops)}"
    }

fun parseSavedGradients(value: String): List<SavedGradient> =
  value
    .split(';')
    .mapNotNull { entry ->
      val separator = entry.indexOf('|')
      if (separator <= 0) return@mapNotNull null
      val name = sanitizeSavedGradientName(entry.substring(0, separator))
      val stops = parseAccentGradientColors(entry.substring(separator + 1))
      if (name.isBlank() || !isValidGradientStops(stops)) {
        null
      } else {
        SavedGradient(name, stops)
      }
    }
    .take(MAX_SAVED_GRADIENTS)

/**
 * Inserts [gradient] at the front (most recent first). Saving the same stop
 * set again replaces the older entry instead of duplicating it, and saving
 * under an existing name replaces that entry's colours.
 */
fun savedGradientsWithAdded(
  existing: List<SavedGradient>,
  gradient: SavedGradient,
): List<SavedGradient> {
  if (!isValidGradientStops(gradient.stops)) return existing
  val name = sanitizeSavedGradientName(gradient.name).ifBlank { "Custom gradient" }
  val stopsKey = serializeAccentGradientColors(gradient.stops)
  val kept =
    existing.filterNot {
      it.name.equals(name, ignoreCase = true) ||
        serializeAccentGradientColors(it.stops) == stopsKey
    }
  return (listOf(SavedGradient(name, gradient.stops)) + kept).take(MAX_SAVED_GRADIENTS)
}

fun savedGradientsWithRemoved(
  existing: List<SavedGradient>,
  gradient: SavedGradient,
): List<SavedGradient> =
  existing.filterNot {
    it.name.equals(gradient.name, ignoreCase = true) &&
      serializeAccentGradientColors(it.stops) == serializeAccentGradientColors(gradient.stops)
  }
