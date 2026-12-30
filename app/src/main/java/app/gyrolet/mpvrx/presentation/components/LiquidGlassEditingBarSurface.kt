package app.gyrolet.mpvrx.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.liquidglass.drawCapsuleTint
import app.gyrolet.mpvrx.ui.liquidglass.liquidGlassEffects
import app.gyrolet.mpvrx.ui.liquidglass.outsideShadow
import app.gyrolet.mpvrx.ui.liquidglass.rememberLiquidGlassSettings
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive
import app.gyrolet.mpvrx.ui.theme.OndaliraSurface
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

/** The selection action bar surface: solid opaque in Normal mode, Soft Optical Glass when enabled. */
@Composable
fun LiquidGlassEditingBarSurface(
  backdrop: Backdrop?,
  content: @Composable BoxScope.() -> Unit,
) {
  val glassActive = LocalSoftGlassActive.current
  val lowEnd = rememberLowEndDevice()
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val sceneBackdrop = if (glassActive && !lowEnd) rememberSceneGlassBackdrop(backdrop) else null
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val shape = CircleShape
  val barFill = OndaliraSurface.barColor(glass = glassActive)
  val neutralRim =
    Brush.verticalGradient(
      listOf(
        Color.White.copy(alpha = if (isLight) 0.76f else 0.24f),
        Color.White.copy(alpha = if (isLight) 0.24f else 0.06f),
      ),
    )

  val surfaceModifier =
    if (glassActive && sceneBackdrop != null) {
      Modifier
        .drawBackdrop(
          backdrop = sceneBackdrop,
          shape = { Capsule() },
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
          highlight = {
            settings.highlight(Highlight.Ambient.copy(alpha = if (reducedMotion) 0.18f else 0.36f))
          },
          shadow = {
            Shadow(radius = 8.dp, color = Color.Black.copy(alpha = if (isLight) 0.12f else 0.20f))
          },
          innerShadow = {
            InnerShadow(radius = 1.5.dp, color = Color.White.copy(alpha = if (isLight) 0.38f else 0.12f))
          },
          onDrawSurface = { drawCapsuleTint(settings.surfaceColor(barFill)) },
        ).border(0.85.dp, neutralRim, shape)
    } else if (glassActive) {
      Modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else 6.dp, color = Color.Black.copy(alpha = if (isLight) 0.10f else 0.18f))
        .clip(shape)
        .background(barFill.copy(alpha = 0.84f))
        .border(0.85.dp, neutralRim, shape)
    } else {
      Modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else 4.dp, color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.20f))
        .clip(shape)
        .background(barFill.copy(alpha = 1f))
        .border(BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)), shape)
    }

  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Box(modifier = surfaceModifier, content = content)
  }
}
