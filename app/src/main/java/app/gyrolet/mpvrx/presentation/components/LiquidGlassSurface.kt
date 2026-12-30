/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.liquidglass.connectedGlassRim
import app.gyrolet.mpvrx.ui.liquidglass.drawShapeTint
import app.gyrolet.mpvrx.ui.liquidglass.liquidGlassEffects
import app.gyrolet.mpvrx.ui.liquidglass.outsideShadow
import app.gyrolet.mpvrx.ui.liquidglass.rememberLiquidGlassSettings
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalAppBackgroundBackdrop
import app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import com.kyant.shapes.RoundedRectangle

typealias LiquidGlassBackdrop = LayerBackdrop

internal val LocalLiquidGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

@Composable
fun rememberLiquidGlassBackdrop(): LiquidGlassBackdrop = rememberLayerBackdrop()

fun Modifier.captureLiquidGlassBackdrop(
  backdrop: LiquidGlassBackdrop?,
  enabled: Boolean = true,
): Modifier = if (enabled && backdrop != null) layerBackdrop(backdrop) else this

/**
 * Shared backdrop for floating bars: combines the top-level app background with the screen layer.
 */
@Composable
fun rememberSceneGlassBackdrop(content: Backdrop?): Backdrop? {
  val background = LocalAppBackgroundBackdrop.current
  return when {
    content == null -> null
    background == null -> content
    else -> rememberCombinedBackdrop(background, content)
  }
}

@Composable
fun ProvideLiquidGlassBackdrop(
  backdrop: Backdrop,
  enabled: Boolean = true,
  content: @Composable () -> Unit,
) {
  CompositionLocalProvider(
    LocalLiquidGlassBackdrop provides backdrop.takeIf { enabled },
    content = content,
  )
}

enum class LiquidGlassStyle {
  MiniPlayer,
  Navigation,
}

/**
 * Soft Optical Liquid Glass surface for mini players and floating bars.
 *
 * When Soft Glass is OFF (or Solid preset), renders a genuinely opaque solid Material surface
 * with a crisp neutral hairline border and zero blur/refraction/sheen overhead.
 */
@Composable
fun LiquidGlassSurface(
  shape: Shape,
  modifier: Modifier = Modifier,
  style: LiquidGlassStyle = LiquidGlassStyle.Navigation,
  glassColor: Color,
  fallbackColor: Color,
  contentColor: Color = MaterialTheme.colorScheme.onSurface,
  backdrop: Backdrop? = LocalLiquidGlassBackdrop.current,
  glowStrength: Float = 1f,
  cornerRadius: Dp? = null,
  connectionProgress: Float = 0f,
  content: @Composable BoxScope.() -> Unit,
) {
  val glassSettings = rememberLiquidGlassSettings()
  val glassActive = LocalSoftGlassActive.current
  val lowEnd = rememberLowEndDevice()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val sceneBackdrop = if (!glassActive || lowEnd || reducedMotion) null else rememberSceneGlassBackdrop(backdrop)
  val renderGlass = glassActive && sceneBackdrop != null
  val connection = connectionProgress.coerceIn(0f, 1f)
  val surfaceTint =
    lerp(
      glassColor,
      (if (isLight) Color(0xCCFFFFFF) else Color(0xAA172631)),
      connection * 0.6f,
    )
  val blurRadius =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 14.dp * (1f - connection) + 8.dp * connection
      LiquidGlassStyle.Navigation -> 12.dp
    }
  val refractionHeight =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 10.dp
      LiquidGlassStyle.Navigation -> 9.dp
    }
  val refractionAmount =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 14.dp
      LiquidGlassStyle.Navigation -> 12.dp
    }
  val shadowElevation: Dp = if (style == LiquidGlassStyle.MiniPlayer) 8.dp else 6.dp
  val glassShape =
    when {
      cornerRadius != null -> RoundedRectangle(cornerRadius)
      style == LiquidGlassStyle.MiniPlayer -> shape
      else -> Capsule()
    }
  val neutralOpticalRim =
    Brush.verticalGradient(
      listOf(
        Color.White.copy(alpha = (if (isLight) 0.72f else 0.24f) * glowStrength),
        Color.White.copy(alpha = (if (isLight) 0.24f else 0.06f) * glowStrength),
      ),
    )

  val surfaceModifier =
    if (renderGlass) {
      modifier
        .drawBackdrop(
          backdrop = checkNotNull(sceneBackdrop),
          shape = { glassShape },
          effects = {
            liquidGlassEffects(
              glassSettings,
              blurRadius.toPx(),
              refractionHeight.toPx(),
              refractionAmount.toPx(),
              vibrant = true,
              refractionEnabled = glassSettings.allowRefraction,
            )
          },
          highlight = {
            glassSettings.highlight(
              Highlight.Ambient.copy(
                alpha = (if (reducedMotion) 0.20f else 0.42f) * glowStrength * (1f - connection),
              ),
            )
          },
          shadow = {
            Shadow(
              radius = shadowElevation,
              color = Color.Black.copy(alpha = (if (isLight) 0.12f else 0.22f) * glowStrength * (1f - connection)),
            )
          },
          innerShadow = {
            InnerShadow(
              radius = 1.5.dp,
              color = Color.White.copy(alpha = (if (isLight) 0.40f else 0.14f) * glowStrength * (1f - connection)),
            )
          },
          onDrawSurface = {
            drawShapeTint(glassShape, glassSettings.surfaceColor(surfaceTint))
          },
        ).then(
          if (connection > 0f) {
            Modifier.connectedGlassRim(
              glassShape,
              joinedAtTop = false,
              strength = connection * glowStrength * glassSettings.highlightStrength.coerceAtMost(0.9f),
              connectionProgress = connection,
            )
          } else {
            Modifier.border(width = 0.85.dp, brush = neutralOpticalRim, shape = shape)
          },
        )
    } else if (glassActive) {
      // Low-cost Soft Optical Glass fallback (low-end / reduced motion / Android 12).
      val softFill =
        if (isLight) {
          Color(0xC2FFFFFF)
        } else {
          fallbackColor.copy(alpha = 0.78f)
        }
      modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else shadowElevation, color = Color.Black.copy(alpha = if (isLight) 0.10f else 0.18f))
        .clip(shape)
        .background(softFill)
        .border(width = 0.85.dp, brush = neutralOpticalRim, shape = shape)
    } else {
      // Normal mode: genuinely opaque solid Material surface with crisp subtle hairline.
      modifier
        .outsideShadow(
          shape,
          radius = if (lowEnd) 0.dp else 4.dp,
          color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.20f),
        )
        .clip(shape)
        .background(fallbackColor.copy(alpha = 1f))
        .border(
          BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
          shape = shape,
        )
    }

  CompositionLocalProvider(LocalContentColor provides contentColor) {
    Box(modifier = surfaceModifier, content = content)
  }
}
