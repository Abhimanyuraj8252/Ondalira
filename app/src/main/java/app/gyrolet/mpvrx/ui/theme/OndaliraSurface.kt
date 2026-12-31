/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * Semantic surface & border tokens for Ondalira's unified design system.
 *
 * - Normal mode (`LocalSoftGlassActive == false`): genuinely opaque solid surfaces with subtle
 *   neutral hairline borders; zero residual blur, refraction or sheen.
 * - Soft Optical Liquid Glass (`LocalSoftGlassActive == true`): naturally translucent foreground
 *   materials with restrained neutral optical edge highlights (no neon/prism streaks).
 */
object OndaliraSurface {
  val isLight: Boolean
    @Composable @ReadOnlyComposable
    get() = MaterialTheme.colorScheme.background.luminance() >= 0.5f

  @Composable
  @ReadOnlyComposable
  fun cardColor(
    selected: Boolean = false,
    elevated: Boolean = false,
    glass: Boolean = LocalSoftGlassActive.current,
  ): Color {
    val cs = MaterialTheme.colorScheme
    if (glass) {
      val light = cs.background.luminance() >= 0.5f
      val gray = LocalIsGrayTheme.current
      val base =
        when {
          light -> ondaliraSoftGlassLightFill
          gray -> ondaliraSoftGlassGrayFill
          else -> ondaliraSoftGlassDarkFill
        }
      return when {
        selected ->
          androidx.compose.ui.graphics
            .lerp(base, cs.primary, if (light) 0.16f else 0.22f)
        elevated -> base.copy(alpha = (base.alpha + 0.10f).coerceAtMost(0.88f))
        else -> base
      }
    }
    val base = if (elevated) cs.surfaceContainerHigh else cs.surfaceContainer
    return if (selected) {
      androidx.compose.ui.graphics
        .lerp(base, cs.primary, 0.12f)
    } else {
      base
    }
  }

  @Composable
  @ReadOnlyComposable
  fun cardBorder(
    selected: Boolean = false,
    glass: Boolean = LocalSoftGlassActive.current,
  ): BorderStroke {
    val cs = MaterialTheme.colorScheme
    if (selected) {
      return BorderStroke(1.2.dp, cs.primary.copy(alpha = 0.72f))
    }
    if (glass) {
      val light = cs.background.luminance() >= 0.5f
      val rimTop = if (light) ondaliraSoftGlassLightRim else ondaliraSoftGlassDarkRim
      val rimBottom = if (light) Color(0x2E16222B) else Color(0x10FFFFFF)
      return BorderStroke(
        width = 0.85.dp,
        brush = Brush.linearGradient(listOf(rimTop, rimBottom, rimBottom, rimTop.copy(alpha = rimTop.alpha * 0.6f))),
      )
    }
    return BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.65f))
  }

  /** Inset well inside a card: solid surfaceContainerLow, translucent in glass. */
  @Composable
  @ReadOnlyComposable
  fun insetColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (!glass) return cs.surfaceContainerLow
    return if (cs.background.luminance() >= 0.5f) Color(0x66FFFFFF) else Color(0x4D0E2231)
  }

  /** Stronger well/track fill: solid surfaceContainerHighest, translucent in glass. */
  @Composable
  @ReadOnlyComposable
  fun wellColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (!glass) return cs.surfaceContainerHighest
    return if (cs.background.luminance() >= 0.5f) Color(0x99FFFFFF) else Color(0x661C2E3A)
  }

  @Composable
  @ReadOnlyComposable
  fun pillColor(
    selected: Boolean,
    glass: Boolean = LocalSoftGlassActive.current,
  ): Color {
    val cs = MaterialTheme.colorScheme
    return when {
      selected && glass -> cs.primary.copy(alpha = 0.88f)
      selected -> cs.primary
      glass -> if (cs.background.luminance() >= 0.5f) Color(0x88FFFFFF) else Color(0x661C2E3A)
      else -> cs.surfaceContainerHigh
    }
  }

  @Composable
  @ReadOnlyComposable
  fun softAccentPillColor(
    accent: Color = MaterialTheme.colorScheme.primary,
    glass: Boolean = LocalSoftGlassActive.current,
  ): Color {
    val cs = MaterialTheme.colorScheme
    val light = cs.background.luminance() >= 0.5f
    return if (glass) {
      accent.copy(alpha = if (light) 0.18f else 0.24f)
    } else {
      androidx.compose.ui.graphics
        .lerp(cs.surfaceContainerHigh, accent, if (light) 0.15f else 0.20f)
    }
  }

  @Composable
  @ReadOnlyComposable
  fun actionChipColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    return if (glass) {
      if (cs.background.luminance() >= 0.5f) Color(0x99FFFFFF) else Color(0x6E1B2D39)
    } else {
      cs.surfaceContainerHigh
    }
  }

  @Composable
  @ReadOnlyComposable
  fun dialogColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (glass) {
      val light = cs.background.luminance() >= 0.5f
      return if (light) Color(0xDCFFF9EF) else Color(0xDC0E2231)
    }
    return cs.surfaceContainer
  }

  @Composable
  @ReadOnlyComposable
  fun barColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (glass) {
      val light = cs.background.luminance() >= 0.5f
      val gray = LocalIsGrayTheme.current
      return when {
        light -> Color(0xA6FFFFFF)
        gray -> Color(0x9E2B3339)
        else -> Color(0x9C102633)
      }
    }
    return if (cs.background == Color.Black) Color(0xFF07141D) else cs.surfaceContainer
  }

  /** Semantic muted folder/icon tint colors matching the approved File Browser & Tools boards. */
  val folderPalette: List<Color> =
    listOf(
      Color(0xFF4FB3BF), // Teal
      Color(0xFFD96F62), // Coral
      Color(0xFF569CD6), // Sky Blue
      Color(0xFFD7B64C), // Warm Amber
      Color(0xFF69C186), // Emerald Green
      Color(0xFF8B7EC8), // Soft Slate Violet
      Color(0xFFE08C5F), // Peach
      Color(0xFF64A6BD), // Steel Cyan
    )

  fun folderColorFor(key: String): Color {
    val lower = key.lowercase()
    return when {
      "download" in lower -> Color(0xFF4FB3BF)
      "movie" in lower || "film" in lower -> Color(0xFFD96F62)
      "anime" in lower || "video" in lower || "series" in lower || "tv" in lower -> Color(0xFF569CD6)
      "insta" in lower || "photo" in lower || "pic" in lower || "camera" in lower || "dcim" in lower ->
        Color(
          0xFFD7B64C,
        )
      "whatsapp" in lower || "music" in lower || "audio" in lower -> Color(0xFF69C186)
      "record" in lower || "screen" in lower || "telegram" in lower -> Color(0xFF8B7EC8)
      else -> folderPalette[(key.hashCode() and 0x7FFFFFFF) % folderPalette.size]
    }
  }
}
