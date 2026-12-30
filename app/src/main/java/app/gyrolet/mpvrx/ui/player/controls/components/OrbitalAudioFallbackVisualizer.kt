/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Circular radial & orbital 2D Canvas visualizer shown in the exact same circular frame
 * as album artwork when a track has no embedded cover art.
 *
 * - Lightweight 2D Canvas drawing with zero per-frame object allocation.
 * - Freezes cleanly when paused, hidden or when reduced motion is enabled.
 * - Adapts seamlessly to Light, Dark, Gray and Soft Optical Liquid Glass themes.
 */
@Composable
fun OrbitalAudioFallbackVisualizer(
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  energy: () -> Float = { 0f },
) {
  val reducedMotion = AppMotion.playerReducedMotion()
  val lowEnd = rememberLowEndDevice()
  val shouldAnimate = isPlaying && !reducedMotion && !lowEnd
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f

  val phase =
    if (shouldAnimate) {
      val transition = rememberInfiniteTransition(label = "orbital_fallback")
      val p by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(durationMillis = 12_000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbital_phase",
      )
      p
    } else {
      0f
    }

  val noteTint = if (isLight) Color(0xFF142430) else MaterialTheme.colorScheme.onSurface
  val ringColor = accentColor.copy(alpha = if (isLight) 0.72f else 0.78f)
  val tickBaseColor = accentColor.copy(alpha = if (isLight) 0.85f else 0.90f)
  val tickMutedColor = secondaryColor.copy(alpha = if (isLight) 0.42f else 0.46f)

  Box(
    modifier = modifier.aspectRatio(1f),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val minDim = size.minDimension
      if (minDim <= 0f) return@Canvas
      val cx = size.width / 2f
      val cy = size.height / 2f
      val outerRadius = minDim * 0.46f
      val innerTickBase = minDim * 0.385f
      val tickCount = 60
      val liveEnergy = energy().coerceIn(0f, 1f)
      val barStroke = (minDim * 0.0115f).coerceAtLeast(1.8f)

      // Outer radial ticks matching approved Now Playing / Soft Glass Music States boards.
      for (i in 0 until tickCount) {
        val angle = (i.toFloat() / tickCount) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
        val wave =
          if (shouldAnimate) {
            0.35f +
              0.35f * sin(angle * 3f + phase * 3f) +
              0.30f * cos(angle * 5f - phase * 2f)
          } else {
            0.38f + 0.16f * sin(angle * 4f)
          }
        val amp = (0.28f + 0.72f * (wave.coerceIn(0f, 1f) * (0.55f + 0.45f * liveEnergy))).coerceIn(0.25f, 1f)
        val rEnd = innerTickBase + (outerRadius - innerTickBase) * amp
        val cosA = cos(angle)
        val sinA = sin(angle)
        val start = Offset(cx + cosA * innerTickBase, cy + sinA * innerTickBase)
        val end = Offset(cx + cosA * rEnd, cy + sinA * rEnd)
        val color = if (amp > 0.52f) tickBaseColor else tickMutedColor
        drawLine(
          color = color,
          start = start,
          end = end,
          strokeWidth = barStroke,
          cap = StrokeCap.Round,
        )
      }

      // Three tilted concentric elliptical orbital rings inside the radial ring.
      val orbitW = minDim * 0.56f
      val orbitH = minDim * 0.28f
      val orbitTopLeft = Offset(cx - orbitW / 2f, cy - orbitH / 2f)
      val orbitSize = Size(orbitW, orbitH)
      val orbitStroke = Stroke(width = (minDim * 0.0055f).coerceAtLeast(1.1f))
      val degOffset = if (shouldAnimate) (phase * 180f / PI.toFloat()) * 0.22f else 0f

      rotate(degrees = 18f + degOffset, pivot = Offset(cx, cy)) {
        drawOval(color = ringColor.copy(alpha = 0.72f), topLeft = orbitTopLeft, size = orbitSize, style = orbitStroke)
      }
      rotate(degrees = -42f - degOffset * 0.7f, pivot = Offset(cx, cy)) {
        drawOval(color = ringColor.copy(alpha = 0.56f), topLeft = orbitTopLeft, size = orbitSize, style = orbitStroke)
      }
      rotate(degrees = 78f + degOffset * 0.45f, pivot = Offset(cx, cy)) {
        drawOval(color = ringColor.copy(alpha = 0.44f), topLeft = orbitTopLeft, size = orbitSize, style = orbitStroke)
      }
    }

    Icon(
      imageVector = Icons.RoundedFilled.Audiotrack,
      contentDescription = null,
      tint = noteTint,
      modifier = Modifier.size(56.dp),
    )
  }
}
