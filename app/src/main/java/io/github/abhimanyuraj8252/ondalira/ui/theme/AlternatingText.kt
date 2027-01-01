/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle

/**
 * Alternating multi-color text (owner option, off by default).
 *
 * Design, deliberately tasteful rather than rainbow: headings/titles cycle
 * the palette word by word, bullet/numbered list lines cycle it line by
 * line (lead-in + marker), and body copy always stays in the normal ink so
 * long text remains calm and readable. It applies where headings are
 * rendered through shared text components (section/info/step headers,
 * settings page titles, preference section headers, structured lists);
 * plain call-site [Text] elsewhere keeps the normal/highlighted/gradient
 * ink, because Compose has no global per-word text hook and forcing spans
 * into every call site would be fragile.
 *
 * The provided colors are already contrast-corrected to the 4.5:1 text
 * floor against the current surfaces (light/dark/gray/glass alike), hue
 * preserved — see [alternatingTextColorsOrNull]. Null = mode off, and every
 * consumer must render exactly as before.
 */
val LocalAlternatingTextColors = staticCompositionLocalOf<List<Color>?> { null }

/** Tasteful palettes that harmonize with the app accents; all corrected live. */
val AlternatingTextPresets: List<Pair<String, List<Color>>> =
  listOf(
    "Ocean" to listOf(Color(0xFF1565C0), Color(0xFF7C4DFF), Color(0xFF0E9594)),
    "Sunset" to listOf(Color(0xFFE26A52), Color(0xFF9D4EDD), Color(0xFFD97706)),
    "Forest" to listOf(Color(0xFF2E7D32), Color(0xFF0E9594), Color(0xFF7C4DFF)),
    "Rose" to listOf(Color(0xFFC2185B), Color(0xFF7C4DFF), Color(0xFF1565C0)),
    "Mono Pop" to listOf(Color(0xFF1565C0), Color(0xFFE26A52)),
  )

const val MAX_ALTERNATING_COLORS = 3

/**
 * Corrects raw alternating picks to the text floor, or null when the mode
 * cannot run (fewer than two usable colors).
 */
fun alternatingTextColorsOrNull(
  rawColors: List<Color>,
  surfaces: List<Color>,
): List<Color>? {
  val usable = rawColors.filter { it.alpha > 0.05f }.take(MAX_ALTERNATING_COLORS)
  if (usable.size < 2) return null
  return usable.map { it.copy(alpha = 1f).withMinimumContrastAgainst(surfaces) }
}

/** Palette color for the [index]-th word/line, cycling. */
fun alternatingColorFor(
  index: Int,
  colors: List<Color>,
): Color = colors[((index % colors.size) + colors.size) % colors.size]

private val WordSeparator = Regex("(\\s+)")

/**
 * [text] with each word painted the next palette color; whitespace and
 * punctuation stay attached to their word, so spacing is byte-identical to
 * the plain string. Pure — unit-tested.
 */
fun alternatingWordText(
  text: String,
  colors: List<Color>,
): AnnotatedString {
  if (colors.isEmpty() || text.isBlank()) return AnnotatedString(text)
  return buildAnnotatedString {
    var wordIndex = 0
    var cursor = 0
    for (match in WordSeparator.findAll(text)) {
      if (match.range.first > cursor) {
        withStyle(SpanStyle(color = alternatingColorFor(wordIndex++, colors))) {
          append(text.substring(cursor, match.range.first))
        }
      }
      append(match.value)
      cursor = match.range.last + 1
    }
    if (cursor < text.length) {
      withStyle(SpanStyle(color = alternatingColorFor(wordIndex, colors))) {
        append(text.substring(cursor))
      }
    }
  }
}

/**
 * Heading text that honours the alternating palette when it is on and is a
 * plain [Text] otherwise (zero visual difference by default). The style's
 * gradient brush is stripped in alternating mode — the word colors win on
 * headings, exactly as the Appearance preview shows.
 */
@Composable
fun AlternatingHeadingText(
  text: String,
  style: TextStyle,
  color: Color,
  modifier: Modifier = Modifier,
  maxLines: Int = Int.MAX_VALUE,
  overflow: TextOverflow = TextOverflow.Clip,
) {
  val colors = LocalAlternatingTextColors.current
  if (colors == null) {
    Text(
      text = text,
      modifier = modifier,
      style = style,
      color = color,
      maxLines = maxLines,
      overflow = overflow,
    )
  } else {
    Text(
      text = alternatingWordText(text, colors),
      modifier = modifier,
      style = style.copy(brush = null),
      color = color,
      maxLines = maxLines,
      overflow = overflow,
    )
  }
}
