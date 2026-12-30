/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.player.controls.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.lifecycle.compose.currentStateAsState
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.visualizer.AudioFeatures
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Circular radial & orbital 2D Canvas visualizer shown in the exact same circular frame
 * as album artwork when a track has no embedded cover art.
 *
 * - Lightweight 2D Canvas drawing with a bounded update rate.
 * - Freezes cleanly when paused, hidden or when reduced motion is enabled.
 * - Adapts seamlessly to Light, Dark, Gray and Soft Optical Liquid Glass themes.
 */
@Composable
fun OrbitalAudioFallbackVisualizer(
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  features: AudioFeatures? = null,
) {
  val reducedMotion = AppMotion.playerReducedMotion()
  val lowEnd = rememberLowEndDevice()
  val lifecycle by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    .currentStateAsState()
  val shouldAnimate =
    isPlaying && !reducedMotion && !lowEnd &&
      lifecycle.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  var rotation by remember { mutableFloatStateOf(0f) }
  var level by remember { mutableFloatStateOf(0f) }
  // AudioFeatures is written off the UI thread. Read at most 30 samples/s and
  // invalidate only the Canvas. Keep the last frame when playback is paused.
  androidx.compose.runtime.LaunchedEffect(shouldAnimate, features) {
    if (shouldAnimate && features != null) {
      while (true) {
        if (features.active && features.hasRecentCapture(500_000_000L)) {
          val target = (features.bass * 0.55f + features.energy * 0.45f).coerceIn(0f, 1f)
          level += (target - level) * if (target > level) 0.5f else 0.18f
          rotation = (rotation + 0.017f) % (2f * PI.toFloat())
          kotlinx.coroutines.delay(34L)
        } else {
          kotlinx.coroutines.delay(250L)
        }
      }
    }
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
      val tickCount = if (lowEnd) 40 else 72
      val phase = rotation
      val liveEnergy = level
      val barStroke = (minDim * 0.0085f).coerceAtLeast(1.8f)

      // Outer radial ticks matching approved Now Playing / Soft Glass Music States boards.
      for (i in 0 until tickCount) {
        val angle = (i.toFloat() / tickCount) * (2.0 * PI).toFloat() - (PI / 2.0).toFloat()
        val wave =
          if (phase != 0f) {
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
      val degOffset = 24f * sin(phase)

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
