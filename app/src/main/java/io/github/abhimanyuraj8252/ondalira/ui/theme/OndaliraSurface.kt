/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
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
private fun glassCardBorder(light: Boolean): BorderStroke {
  val rimTop = if (light) ondaliraSoftGlassLightRim else ondaliraSoftGlassDarkRim
  val rimSide = rimTop.copy(alpha = rimTop.alpha * 0.52f)
  val rimBottom = if (light) Color(0x595A6B7A) else rimTop.copy(alpha = rimTop.alpha * 0.72f)
  // Same 0.85dp hairline as solid mode: glass changes the rim's light, not its weight.
  return BorderStroke(
    width = 0.85.dp,
    brush =
      Brush.verticalGradient(
        0f to rimTop,
        0.35f to rimSide,
        0.78f to rimSide.copy(alpha = rimSide.alpha * 0.55f),
        1f to rimBottom,
      ),
  )
}

private val LightGlassCardBorder = glassCardBorder(light = true)
private val DarkGlassCardBorder = glassCardBorder(light = false)

/**
 * Over a real wallpaper/animated backdrop, glass fills firm up: the wallpaper
 * scrim already brings the page background to the theme tone, and this extra
 * fill keeps card/bar text clear over whatever art detail remains. Without a
 * wallpaper the designed translucency is pixel-identical.
 */
@Composable
@ReadOnlyComposable
private fun Color.firmedOverWallpaper(): Color =
  if (LocalRealWallpaperActive.current) {
    copy(alpha = (alpha + 0.20f).coerceAtMost(0.82f))
  } else {
    this
  }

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
    // One tonal ladder for both materials: in glass the scheme tiers already carry
    // the solid tones at translucent alpha (see windowPalette), so the card keeps
    // its exact solid hue and only the material changes. The fixed glass fills are
    // only a fallback for explicit glass=true previews over a solid scheme.
    val base =
      when {
        glass && cs.surfaceContainer.alpha >= 0.99f ->
          when {
            cs.background.luminance() >= 0.5f -> ondaliraSoftGlassLightFill
            LocalIsGrayTheme.current -> ondaliraSoftGlassGrayFill
            else -> ondaliraSoftGlassDarkFill
          }
        elevated -> cs.surfaceContainerHigh
        else -> cs.surfaceContainer
      }
    val filled =
      if (selected) {
        androidx.compose.ui.graphics
          .lerp(base, cs.primary, 0.12f)
      } else {
        base
      }
    return if (glass) filled.firmedOverWallpaper() else filled
  }

  @Composable
  @ReadOnlyComposable
  fun cardBorder(
    selected: Boolean = false,
    glass: Boolean = LocalSoftGlassActive.current,
  ): BorderStroke {
    val cs = MaterialTheme.colorScheme
    // Selected state is carried by the fill (cardColor) alone: no extra primary
    // border, so selection never reads as a second, heavier outline.
    if (glass) {
      // Optical rim: bright specular top edge, quieter sides, a second refraction
      // glint along the bottom edge (light mode gets a slate bottom so the edge
      // still reads over the pale backdrop folds). The rim colors are fixed, so the
      // strokes are cached: allocating a fresh gradient brush for every card on every
      // recomposition made each card's border an unstable parameter and redrew it.
      return if (cs.background.luminance() >= 0.5f) LightGlassCardBorder else DarkGlassCardBorder
    }
    // Solid reference cards carry a clearly readable hairline; at 0.40 alpha the
    // cream/slate outline vanished into the canvas and cards looked borderless.
    return BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.62f))
  }

  /**
   * Divider hairline: deliberately lighter than the card border (0.62 alpha) so
   * in-card separators recede instead of competing with the card edge. Central
   * token for shared dividers/headers; one-off call sites keep their own alpha.
   */
  @Composable
  @ReadOnlyComposable
  fun dividerColor(@Suppress("UNUSED_PARAMETER") glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    // Identical in both materials; a brighter glass divider redrew every row seam.
    return cs.outlineVariant.copy(alpha = 0.22f)
  }

  /** Inset well inside a card: solid surfaceContainerLow, translucent in glass. */
  @Composable
  @ReadOnlyComposable
  fun insetColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    // Solid tier tone; in glass the tier already carries translucent alpha.
    return if (glass) cs.surfaceContainerLow.firmedOverWallpaper() else cs.surfaceContainerLow
  }

  /** Stronger well/track fill: solid surfaceContainerHighest, translucent in glass. */
  @Composable
  @ReadOnlyComposable
  fun wellColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    return if (glass) cs.surfaceContainerHighest.firmedOverWallpaper() else cs.surfaceContainerHighest
  }

  @Composable
  @ReadOnlyComposable
  fun pillColor(
    selected: Boolean,
    glass: Boolean = LocalSoftGlassActive.current,
  ): Color {
    val cs = MaterialTheme.colorScheme
    return when {
      // Selected pill stays the solid filled accent in both materials (reference boards).
      selected -> cs.primary
      glass -> cs.surfaceContainerHigh.firmedOverWallpaper()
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
    // Same tint recipe in both materials; the tier alpha carries the glass.
    val tinted =
      androidx.compose.ui.graphics
        .lerp(cs.surfaceContainerHigh, accent, if (light) 0.15f else 0.20f)
    return if (glass) tinted.firmedOverWallpaper() else tinted
  }

  @Composable
  @ReadOnlyComposable
  fun actionChipColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    return if (glass) cs.surfaceContainerHigh.firmedOverWallpaper() else cs.surfaceContainerHigh
  }

  @Composable
  @ReadOnlyComposable
  fun dialogColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (glass) {
      // Near-opaque even in glass: a translucent dialog let the list text
      // behind it show through and overlap the dialog copy. Same solid tone.
      return cs.surfaceContainer.copy(alpha = 0.95f)
    }
    return cs.surfaceContainer.copy(alpha = 1f)
  }

  @Composable
  @ReadOnlyComposable
  fun barColor(glass: Boolean = LocalSoftGlassActive.current): Color {
    val cs = MaterialTheme.colorScheme
    if (glass) {
      // Floating bars sit one tier above cards, firmer than card glass so labels
      // stay clear over scrolling content — same hue family as the solid bar.
      return cs.surfaceContainerHigh.copy(alpha = 0.74f).firmedOverWallpaper()
    }
    return if (cs.background == Color.Black) Color(0xFF07141D) else cs.surfaceContainer
  }

  /** Semantic muted folder/icon tint colors matching the approved File Browser & Tools boards. */
  val folderPalette: List<Color> =
    listOf(
      Color(0xFF4FB3BF), // Teal
      Color(0xFF3E7CB1), // Deep Blue
      Color(0xFF569CD6), // Sky Blue
      Color(0xFFD7B64C), // Warm Amber
      Color(0xFF69C186), // Emerald Green
      Color(0xFF8B7EC8), // Soft Slate Violet
      Color(0xFF7FB3D5), // Light Sky
      Color(0xFF64A6BD), // Steel Cyan
    )

  fun folderColorFor(key: String): Color {
    val lower = key.lowercase()
    return when {
      "download" in lower -> Color(0xFF4FB3BF)
      "movie" in lower || "film" in lower -> Color(0xFF3E7CB1)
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

/**
 * Soft optical sheen for glass surfaces: a bright top-edge highlight that fades
 * down the face, a soft diagonal specular sweep (the reference boards' light
 * falling across the panel) plus a faint bottom refraction glow — the cues that
 * make a translucent fill read as glass instead of a flat tint. Painted UNDER
 * the content, on the glass face itself: drawing it over the content washed
 * text and icons white at the top of every panel. Pure cached gradient drawing
 * (no blur, no backdrop capture), so it is safe on list rows and low-end
 * devices. No-op outside glass mode, keeping solid mode pixel-identical.
 */
@Composable
fun Modifier.ondaliraGlassSheen(
  shape: Shape,
  glass: Boolean = LocalSoftGlassActive.current,
): Modifier = this.then(ondaliraGlassSheenModifier(shape, glass))

/** [ondaliraGlassSheen] as a standalone modifier for `.then(...)` call sites. */
@Composable
fun ondaliraGlassSheenModifier(
  shape: Shape,
  glass: Boolean = LocalSoftGlassActive.current,
): Modifier {
  if (!glass) return Modifier
  val light = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val topAlpha = if (light) 0.30f else 0.22f
  return Modifier.drawWithCache {
    val sheen =
      Brush.verticalGradient(
        0f to Color.White.copy(alpha = topAlpha),
        0.14f to Color.White.copy(alpha = topAlpha * 0.45f),
        0.42f to Color.Transparent,
        0.82f to Color.Transparent,
        1f to Color.White.copy(alpha = topAlpha * 0.55f),
      )
    // Diagonal specular sweep: light enters from the top-start corner and dies
    // out mid-panel, like the satin folds behind the reference glass.
    val sweep =
      Brush.linearGradient(
        0f to Color.White.copy(alpha = topAlpha * 0.60f),
        0.38f to Color.White.copy(alpha = topAlpha * 0.18f),
        0.72f to Color.Transparent,
        start = Offset.Zero,
        end = Offset(size.width, size.height),
      )
    val outline = shape.createOutline(size, layoutDirection, this)
    // Inset optical edge: a bright specular line just inside the rim plus a
    // soft inner glow under it — the double-edge that makes a panel read as
    // thick glass. Cached gradients only; no blur, no backdrop capture, so
    // list rows and low-end devices pay two cheap strokes.
    val edge =
      Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (light) 0.65f else 0.48f),
        0.35f to Color.White.copy(alpha = if (light) 0.22f else 0.16f),
        1f to Color.White.copy(alpha = if (light) 0.38f else 0.30f),
      )
    val innerGlow =
      Brush.verticalGradient(
        0f to Color.White.copy(alpha = topAlpha * 0.50f),
        0.5f to Color.Transparent,
        1f to Color.White.copy(alpha = topAlpha * 0.28f),
      )
    onDrawWithContent {
      drawOutline(outline, brush = sheen)
      drawOutline(outline, brush = sweep)
      drawOutline(
        outline,
        brush = innerGlow,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3.dp.toPx()),
      )
      drawOutline(
        outline,
        brush = edge,
        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx()),
      )
      drawContent()
    }
  }
}
