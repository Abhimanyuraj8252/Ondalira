/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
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
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.connectedGlassRim
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.drawShapeTint
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.liquidGlassEffects
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.outsideShadow
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.rememberLiquidGlassSettings
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAppBackgroundBackdrop
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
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

/**
 * Per-backdrop consumer demand. A layerBackdrop re-records its whole subtree into an
 * offscreen layer on every invalidation, so capturing a full-screen scrolling list for a
 * floating bar that is not on screen (mini player hidden, selection bar closed) taxes
 * every scroll frame for nothing. Capture sites therefore only record while at least
 * one glass surface actually samples that backdrop; surfaces register via
 * [GlassBackdropDemand]. The first frame after a surface appears samples the previous
 * (or empty) layer under its tint, then capture switches on.
 */
private val glassBackdropDemand =
  java.util.Collections.synchronizedMap(java.util.WeakHashMap<Backdrop, MutableIntState>())

private fun glassBackdropDemandState(backdrop: Backdrop): MutableIntState =
  synchronized(glassBackdropDemand) {
    glassBackdropDemand.getOrPut(backdrop) { mutableIntStateOf(0) }
  }

/** Registers [backdrop] as sampled by a visible glass surface while [active]. */
@Composable
fun GlassBackdropDemand(
  backdrop: Backdrop?,
  active: Boolean,
) {
  if (backdrop == null || !active) return
  DisposableEffect(backdrop) {
    val demand = glassBackdropDemandState(backdrop)
    demand.intValue++
    onDispose { demand.intValue-- }
  }
}

@Composable
fun Modifier.captureLiquidGlassBackdrop(
  backdrop: LiquidGlassBackdrop?,
  enabled: Boolean = true,
): Modifier {
  if (!enabled || backdrop == null) return this
  // Read in composition so capture switches with demand; demand changes are rare
  // (a floating bar appearing/disappearing), never per scroll frame.
  return if (glassBackdropDemandState(backdrop).intValue > 0) layerBackdrop(backdrop) else this
}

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
  GlassBackdropDemand(backdrop, active = renderGlass)
  val connection = connectionProgress.coerceIn(0f, 1f)
  val surfaceTint =
    lerp(
      glassColor,
      OndaliraSurface.barColor(glass = true),
      connection * 0.6f,
    )
  // Capped radii: past ~10dp the frosted look barely changes, but the blur/lens
  // passes keep sampling a full-resolution backdrop every scroll frame.
  val blurRadius =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 15.dp * (1f - connection) + 9.dp * connection
      LiquidGlassStyle.Navigation -> 14.dp
    }
  val refractionHeight =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 12.dp
      LiquidGlassStyle.Navigation -> 12.dp
    }
  val refractionAmount =
    when (style) {
      LiquidGlassStyle.MiniPlayer -> 16.dp
      LiquidGlassStyle.Navigation -> 16.dp
    }
  // Same elevation in solid and glass: material changes, geometry/shadow do not.
  val shadowElevation: Dp = if (style == LiquidGlassStyle.MiniPlayer) 6.dp else 4.dp
  val glassShape =
    when {
      cornerRadius != null -> RoundedRectangle(cornerRadius)
      style == LiquidGlassStyle.MiniPlayer -> shape
      else -> Capsule()
    }
  val neutralOpticalRim =
    remember(isLight, glowStrength) {
      Brush.verticalGradient(
        listOf(
          Color.White.copy(alpha = (if (isLight) 0.88f else 0.68f) * glowStrength),
          Color.White.copy(alpha = (if (isLight) 0.34f else 0.22f) * glowStrength),
          Color.White.copy(alpha = (if (isLight) 0.52f else 0.40f) * glowStrength),
        ),
      )
    }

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
                alpha = (if (reducedMotion) 0.28f else 0.58f) * glowStrength * (1f - connection),
              ),
            )
          },
          shadow = {
            Shadow(
              radius = shadowElevation,
              color = Color.Black.copy(alpha = (if (isLight) 0.08f else 0.20f) * glowStrength * (1f - connection)),
            )
          },
          innerShadow = {
            InnerShadow(
              radius = 1.5.dp,
              color = Color.White.copy(alpha = (if (isLight) 0.45f else 0.26f) * glowStrength * (1f - connection)),
            )
          },
          onDrawSurface = {
            // Firmer than card glass for label contrast, still clearly translucent:
            // the blurred backdrop must read through the bar (reference boards).
            drawShapeTint(
              glassShape,
              glassSettings.surfaceColor(surfaceTint).let { it.copy(alpha = (it.alpha * 0.88f).coerceAtMost(0.80f)) },
            )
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
            Modifier.border(width = 1.dp, brush = neutralOpticalRim, shape = shape)
          },
        )
    } else if (glassActive) {
      // Low-cost Soft Optical Glass fallback (low-end / reduced motion / Android 12).
      // Fixed glass tokens, not fallbackColor at reduced alpha: in glass mode the
      // fallback is already translucent, so halving it again turned the bar muddy
      // and near-invisible over busy lists.
      val softFill = OndaliraSurface.barColor(glass = true)
      modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else shadowElevation, color = Color.Black.copy(alpha = if (isLight) 0.10f else 0.18f))
        .clip(shape)
        .background(softFill)
        .ondaliraGlassSheen(shape)
        .border(width = 1.dp, brush = neutralOpticalRim, shape = shape)
    } else {
      // Normal mode: genuinely opaque solid Material surface with crisp subtle hairline.
      modifier
        .outsideShadow(
          shape,
          radius = if (lowEnd) 0.dp else shadowElevation,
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
