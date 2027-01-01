/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.visualizer.AudioFeatures
import io.github.abhimanyuraj8252.ondalira.ui.player.visualizer.VisualizerTouch
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAccentGradient
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * Premium circular radial & orbital 2D Canvas visualizer shown in the exact same circular
 * frame as album artwork when a track has no embedded cover art: gradient radial bars reacting
 * to the live spectrum, tilted orbital ellipses with travelling dots, a soft layered glow ring
 * and a centre music-note emblem on a soft container disc (reference boards: large circular
 * artwork, thin ring, radial bar ring + orbital ellipses + centre note).
 *
 * Low-end guardrails: Canvas 2D only, no blur; the tick is capped at ~30 fps on capable
 * devices and ~15-20 fps on low-end ones (fewer bars/orbits there too); bar colours, trig
 * tables and amplitude arrays are preallocated, so the draw loop allocates nothing per bar.
 * Animation freezes on pause, when the screen is hidden/off, and under reduced motion.
 * Colours come from the user's accent gradient when set, else a primary/tertiary pair, over
 * theme surface discs, so it stays readable on solid and liquid-glass backdrops alike.
 *
 * Touch (when the viewport passes its shared [VisualizerTouch]): dragging spins
 * the bar ring like a turntable with a gliding release, bars surge toward the
 * finger, the whole disc parallaxes a touch and the orbits lean with the hand.
 * Touch also wakes the tick while paused. The artwork-fallback caller passes
 * no touch state and behaves exactly as before.
 */
@Composable
fun OrbitalAudioFallbackVisualizer(
  isPlaying: Boolean,
  modifier: Modifier = Modifier,
  accentColor: Color = MaterialTheme.colorScheme.primary,
  secondaryColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
  features: AudioFeatures? = null,
  touch: VisualizerTouch? = null,
) {
  val colorScheme = MaterialTheme.colorScheme
  val reducedMotion = AppMotion.playerReducedMotion()
  val lowEnd = rememberLowEndDevice()
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val canAnimate = !reducedMotion && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
  val isLight = colorScheme.background.luminance() >= 0.5f

  // User accent gradient when picked, else a harmonious primary/tertiary pair.
  val accentGradient = LocalAccentGradient.current
  val stops =
    accentGradient?.stops?.takeIf { it.size >= 2 }
      ?: listOf(accentColor, colorScheme.tertiary)
  val barCount = if (lowEnd) 44 else 72

  // Preallocated per-bar state: gradient colour, unit-circle trig and smoothed amplitude.
  val barColors =
    remember(stops, barCount) {
      Array(barCount) { i -> cyclicGradientColor(stops, i.toFloat() / barCount) }
    }
  val baseCos =
    remember(barCount) {
      FloatArray(barCount) { i -> cos(barAngle(i, barCount)) }
    }
  val baseSin =
    remember(barCount) {
      FloatArray(barCount) { i -> sin(barAngle(i, barCount)) }
    }
  val amplitudes =
    remember(barCount) {
      FloatArray(barCount) { i -> 0.42f + 0.26f * sin(barAngle(i, barCount) * 3f) }
    }

  var phase by remember { mutableFloatStateOf(0f) }
  var level by remember { mutableFloatStateOf(0f) }
  var beatPulse by remember { mutableFloatStateOf(0f) }

  // AudioFeatures is written off the UI thread; sample it on a capped tick and invalidate
  // only the Canvas (via [phase]). Without a live capture the bars still breathe gently on
  // a synthetic wave while playing, at a lower rate. Paused/hidden/reduced-motion cancels
  // the loop and the last frame stays frozen.
  LaunchedEffect(canAnimate, isPlaying, features, lowEnd, barCount, touch) {
    if (!canAnimate) return@LaunchedEffect
    var localPhase = phase
    var localLevel = level
    var localBeat = beatPulse
    while (true) {
      // Paused freezes the scene; a hand on it wakes the tick until it settles.
      if (!isPlaying && touch?.isActiveOrRecent != true) {
        delay(120L)
        continue
      }
      touch?.advance()
      val liveFeatures =
        features?.takeIf { it.active && it.hasRecentCapture(500_000_000L) }
      val live = liveFeatures != null
      val spectrum = liveFeatures?.logSpectrum
      val targetLevel =
        if (liveFeatures != null) {
          (liveFeatures.scaledSubBass() * 0.30f + liveFeatures.scaledBass() * 0.35f +
            liveFeatures.scaledEnergy() * 0.20f + liveFeatures.scaledLoudness() * 0.15f)
            .coerceIn(0f, 1f)
        } else {
          0.10f // no capture: near-still, no synthetic performance
        }
      localLevel += (targetLevel - localLevel) * if (targetLevel > localLevel) 0.55f else 0.16f
      val targetBeat = liveFeatures?.scaledBeat()?.coerceIn(0f, 1f) ?: 0f
      // Fast attack, ~160 ms release: the pulse lands on the hit, then settles.
      localBeat =
        if (targetBeat > localBeat) {
          localBeat + (targetBeat - localBeat) * 0.85f
        } else {
          localBeat * kotlin.math.exp(-(if (lowEnd) 0.066f else 0.034f) / 0.16f)
        }

      val attack = if (lowEnd) 0.70f else 0.55f
      val release = if (lowEnd) 0.32f else 0.20f
      val half = (barCount / 2).coerceAtLeast(1)
      for (i in 0 until barCount) {
        val angle = barAngle(i, barCount)
        val wave =
          (0.5f +
            0.28f * sin(angle * 3f + localPhase * 2.2f) +
            0.22f * cos(angle * 5f - localPhase * 1.6f)).coerceIn(0f, 1f)
        val target =
          if (spectrum != null && spectrum.isNotEmpty()) {
            // Mirrored log spectrum: bass at the top, treble meeting at the bottom.
            // Pure spectrum (the old 32% synthetic rotating wave made the ring
            // dance on its own regardless of the music); gamma widens the
            // quiet-vs-loud difference instead of flooring everything up.
            val pos = if (i <= half) i else barCount - i
            val band = (pos * (spectrum.size - 1) / half).coerceIn(0, spectrum.size - 1)
            val spec = spectrum[band].coerceIn(0f, 1f)
            0.05f + 0.95f * spec * (0.35f + 0.65f * spec)
          } else {
            0.10f + 0.16f * wave
          }
        val current = amplitudes[i]
        amplitudes[i] = current + (target - current) * if (target > current) attack else release
      }

      // Orbit/ring motion rides the music: slow in quiet parts, hurrying on
      // loud/beat-heavy parts, near-still with no capture. Touch still spins.
      val drive = if (live) 0.25f + 1.15f * localLevel + 0.9f * localBeat else 0.18f
      localPhase =
        (localPhase + (if (lowEnd) 0.030f else 0.017f) * drive) % (2f * PI.toFloat())
      level = localLevel
      beatPulse = localBeat
      phase = localPhase
      delay(
        when {
          lowEnd -> 66L
          live -> 34L
          else -> 50L
        },
      )
    }
  }

  val discColor = colorScheme.surfaceContainerLow.copy(alpha = if (isLight) 0.82f else 0.72f)
  val centreDiscColor =
    colorScheme.surfaceContainerHighest.copy(alpha = if (isLight) 0.94f else 0.90f)
  val hairlineColor = colorScheme.onSurface.copy(alpha = if (isLight) 0.10f else 0.14f)
  val mutedBarColor = secondaryColor
  val noteTint = colorScheme.onSurface

  BoxWithConstraints(
    modifier = modifier.aspectRatio(1f),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val minDim = size.minDimension
      if (minDim <= 0f) return@Canvas
      val parallaxX = (touch?.let { (it.x - 0.5f) * it.strength } ?: 0f) * minDim * 0.05f
      val parallaxY = (touch?.let { (it.y - 0.5f) * it.strength } ?: 0f) * minDim * 0.05f
      val cx = size.width / 2f + parallaxX
      val cy = size.height / 2f + parallaxY
      val centre = Offset(cx, cy)
      val outerRadius = minDim * 0.465f
      val barBaseRadius = minDim * 0.372f
      val currentPhase = phase
      val currentLevel = level
      val pulse = beatPulse
      val barStroke = (minDim * 0.0095f).coerceAtLeast(2f)

      // Soft container disc (layered alpha fills, no blur) so the ring reads on any backdrop.
      drawCircle(color = discColor, radius = outerRadius, center = centre)
      drawCircle(
        color = hairlineColor,
        radius = outerRadius,
        center = centre,
        style = Stroke(width = (minDim * 0.0035f).coerceAtLeast(1f)),
      )

      // Layered glow ring just inside the bar tips; widens slightly with the beat.
      val glowRadius = minDim * (0.452f + 0.014f * pulse)
      for (layer in 0..2) {
        drawCircle(
          color = stops[layer % stops.size],
          radius = glowRadius,
          center = centre,
          alpha = (0.035f + 0.075f * currentLevel + 0.06f * pulse) * (3 - layer),
          style = Stroke(width = minDim * (0.030f - 0.009f * layer)),
        )
      }

      // Faint base ring the bars grow from.
      drawCircle(
        color = hairlineColor,
        radius = barBaseRadius,
        center = centre,
        style = Stroke(width = (minDim * 0.004f).coerceAtLeast(1f)),
      )

      // Gradient radial bars, slowly travelling around the ring; quiet bars fade toward
      // the muted tone instead of switching colour abruptly.
      val ringOffset = currentPhase * 0.12f + (touch?.spinAngle ?: 0f)
      val fingerAngle =
        touch?.let { kotlin.math.atan2(it.y - 0.5f, it.x - 0.5f) } ?: 0f
      val touchStrength = touch?.strength ?: 0f
      val cosOffset = cos(ringOffset)
      val sinOffset = sin(ringOffset)
      val barSpan = outerRadius - barBaseRadius
      for (i in 0 until barCount) {
        // Bars surge toward the finger, like the ring answering the hand.
        val barAngleNow = barAngle(i, barCount) + ringOffset
        val alignment = cos(barAngleNow - fingerAngle).coerceAtLeast(0f)
        // Beat surge: every bar jumps outward on the hit, bass bars (top,
        // low index) hardest, so the ring visibly pumps with the kick.
        val bassWeight = 1f - (if (i <= barCount / 2) i else barCount - i).toFloat() /
          (barCount / 2).coerceAtLeast(1)
        val amp =
          (amplitudes[i] * (1f + 0.22f * pulse * (0.4f + 0.6f * bassWeight)) +
            alignment * alignment * alignment * 0.42f * touchStrength)
            .coerceIn(0.05f, 1.22f)
        val cosA = baseCos[i] * cosOffset - baseSin[i] * sinOffset
        val sinA = baseCos[i] * sinOffset + baseSin[i] * cosOffset
        val rEnd = barBaseRadius + barSpan * amp
        drawLine(
          color = if (amp > 0.30f) barColors[i] else mutedBarColor,
          start = Offset(cx + cosA * barBaseRadius, cy + sinA * barBaseRadius),
          end = Offset(cx + cosA * rEnd, cy + sinA * rEnd),
          strokeWidth = barStroke,
          cap = StrokeCap.Round,
          alpha = (0.30f + 0.70f * amp).coerceAtMost(1f),
        )
      }

      // Tilted orbital ellipses with a travelling dot each; fewer and stiller on low-end.
      val orbitW = minDim * 0.58f
      val orbitH = minDim * 0.29f
      val orbitTopLeft = Offset(cx - orbitW / 2f, cy - orbitH / 2f)
      val orbitSize = Size(orbitW, orbitH)
      val orbitStroke = Stroke(width = (minDim * 0.005f).coerceAtLeast(1.1f))
      val sway =
        16f * sin(currentPhase * 0.7f) +
          (touch?.let { (it.x - 0.5f) * it.strength } ?: 0f) * 26f
      val orbitCount = if (lowEnd) 2 else 3
      for (orbit in 0 until orbitCount) {
        val baseDegrees =
          when (orbit) {
            0 -> 18f + sway
            1 -> -42f - sway * 0.7f
            else -> 78f + sway * 0.45f
          }
        val orbitColor = stops[orbit % stops.size]
        rotate(degrees = baseDegrees, pivot = centre) {
          drawOval(
            color = orbitColor,
            topLeft = orbitTopLeft,
            size = orbitSize,
            alpha = 0.62f - 0.14f * orbit,
            style = orbitStroke,
          )
          // Dot travelling the ellipse, phased per orbit.
          val t = currentPhase * (0.55f + 0.22f * orbit) + orbit * 2.1f
          drawCircle(
            color = orbitColor,
            radius = minDim * (0.011f + 0.009f * pulse),
            center =
              Offset(
                cx + cos(t) * orbitW / 2f,
                cy + sin(t) * orbitH / 2f,
              ),
            alpha = 0.90f,
          )
        }
      }

      // Centre emblem disc with a gradient-feel double ring; breathes a touch with level.
      val centreRadius =
        minDim *
          (0.148f + 0.014f * currentLevel + 0.016f * pulse +
            0.010f * (touch?.strength ?: 0f))
      drawCircle(color = centreDiscColor, radius = centreRadius, center = centre)
      drawCircle(
        color = stops[0],
        radius = centreRadius,
        center = centre,
        alpha = 0.75f,
        style = Stroke(width = (minDim * 0.006f).coerceAtLeast(1.4f)),
      )
      drawCircle(
        color = stops[stops.size - 1],
        radius = centreRadius * 0.86f,
        center = centre,
        alpha = 0.35f,
        style = Stroke(width = (minDim * 0.004f).coerceAtLeast(1f)),
      )
    }

    Icon(
      imageVector = Icons.RoundedFilled.Audiotrack,
      contentDescription = null,
      tint = noteTint,
      modifier =
        Modifier
          .size(maxWidth * 0.175f)
          .graphicsLayer {
            val scale =
              1f + 0.07f * level + 0.10f * beatPulse + 0.05f * (touch?.strength ?: 0f)
            scaleX = scale
            scaleY = scale
            // Ride the same touch parallax as the disc under the note.
            translationX =
              (touch?.let { (it.x - 0.5f) * it.strength } ?: 0f) * maxWidth.toPx() * 0.05f
            translationY =
              (touch?.let { (it.y - 0.5f) * it.strength } ?: 0f) * maxWidth.toPx() * 0.05f
          },
    )
  }
}

/**
 * Slow vinyl rotation plus a subtle breathing scale for circular album artwork, so a cover
 * feels alive while playing and freezes exactly where it is on pause. Capped at ~20 fps
 * (~15 fps on low-end), layer-only invalidation, and frozen when hidden or under reduced
 * motion. Apply inside the circular clip so the progress ring itself never rotates.
 */
@Composable
fun Modifier.premiumArtworkMotion(
  isPlaying: Boolean,
  enabled: Boolean,
): Modifier {
  val reducedMotion = AppMotion.playerReducedMotion()
  val lowEnd = rememberLowEndDevice()
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val shouldAnimate =
    enabled && isPlaying && !reducedMotion && lifecycle.isAtLeast(Lifecycle.State.RESUMED)
  var rotationDegrees by remember { mutableFloatStateOf(0f) }
  var breathPhase by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(shouldAnimate, lowEnd) {
    if (!shouldAnimate) return@LaunchedEffect
    val tickMs = if (lowEnd) 66L else 50L
    while (true) {
      // One revolution per minute; one breath roughly every five seconds.
      rotationDegrees = (rotationDegrees + tickMs * 0.006f) % 360f
      breathPhase = (breathPhase + tickMs * 0.00126f) % (2f * PI.toFloat())
      delay(tickMs)
    }
  }

  return if (enabled) {
    this.graphicsLayer {
      rotationZ = rotationDegrees
      val scale = 1f + 0.012f * (0.5f + 0.5f * sin(breathPhase))
      scaleX = scale
      scaleY = scale
    }
  } else {
    this
  }
}

private fun barAngle(
  index: Int,
  count: Int,
): Float = (index.toFloat() / count) * (2f * PI.toFloat()) - (PI / 2f).toFloat()

/** Colour at [fraction] around the ring, wrapping through every stop and back to the first. */
private fun cyclicGradientColor(
  stops: List<Color>,
  fraction: Float,
): Color {
  if (stops.size == 1) return stops[0]
  val scaled = fraction.coerceIn(0f, 1f) * stops.size
  val index = scaled.toInt().coerceAtMost(stops.size - 1)
  val next = (index + 1) % stops.size
  return lerp(stops[index], stops[next], scaled - index)
}
