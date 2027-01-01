/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.liquidglass

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/** Surface treatment is independent of whether the renderer exposes a sampleable video layer. */
internal val LocalPlayerGlassSurfaceActive = staticCompositionLocalOf { false }

/**
 * Keep the panel material enabled when native HDR prevents live video sampling, while still
 * honouring the per-player Liquid Glass toggles via [LocalLiquidGlassPlayerKind].
 */
@Composable
internal fun playerGlassSurfaceEnabled(): Boolean =
  liquidGlassMasterAndKindEnabled(LocalLiquidGlassPlayerKind.current)

@Composable
internal fun playerGlassContainerColor(
  color: Color,
  selected: Boolean = false,
  frosted: Boolean = LocalPlayerGlassSurfaceActive.current,
): Color = if (frosted) color.copy(alpha = color.alpha * (if (selected) 0.68f else 0.42f)) else color

/** Shared Soft Optical Liquid Glass material for player sheets and movable panels. */
@Composable
internal fun Modifier.playerGlassSurface(
  backdrop: Backdrop?,
  shape: Shape,
  containerColor: Color,
  enabled: Boolean = true,
): Modifier {
  if (!enabled) return this
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val lowEnd = rememberLowEndDevice()
  val tint =
    remember(containerColor, settings.opacity) {
      Brush.verticalGradient(
        0f to settings.surfaceColor(containerColor.copy(alpha = containerColor.alpha.coerceAtMost(0.84f))),
        1f to settings.surfaceColor(containerColor.copy(alpha = containerColor.alpha.coerceAtMost(0.76f))),
      )
    }
  val rimBrush =
    remember(settings.highlightStrength) {
      Brush.verticalGradient(
        listOf(
          Color.White.copy(alpha = (0.20f * settings.highlightStrength).coerceIn(0f, 0.36f)),
          Color.White.copy(alpha = (0.05f * settings.highlightStrength).coerceIn(0f, 0.14f)),
        ),
      )
    }
  if (backdrop == null || lowEnd) {
    return background(tint, shape).then(
      if (settings.highlightWidth > 0f && settings.highlightStrength > 0f) {
        Modifier.border(
          (0.85.dp * settings.highlightWidth.coerceAtMost(1.4f)),
          rimBrush,
          shape,
        )
      } else {
        Modifier
      },
    )
  }
  val rememberedHighlight =
    remember(settings, reducedMotion) {
      settings.highlight(Highlight.Ambient.copy(alpha = if (reducedMotion) 0.14f else 0.28f))
    }
  val rememberedShadow =
    remember {
      Shadow(radius = 12.dp, color = Color.Black.copy(alpha = 0.24f))
    }
  val rememberedInnerShadow =
    remember {
      InnerShadow(radius = 1.5.dp, color = Color.White.copy(alpha = 0.12f))
    }
  return drawBackdrop(
    backdrop = backdrop,
    shape = { shape },
    effects = {
      liquidGlassEffects(
        settings,
        blurRadius = 12.dp.toPx(),
        refractionHeight = 10.dp.toPx(),
        refractionAmount = 14.dp.toPx(),
        vibrant = true,
        refractionEnabled = !reducedMotion && settings.allowRefraction,
      )
    },
    highlight = { rememberedHighlight },
    shadow = { rememberedShadow },
    innerShadow = { rememberedInnerShadow },
    onDrawSurface = { drawShapeTint(shape, tint) },
  ).border(0.85.dp, rimBrush, shape)
}
