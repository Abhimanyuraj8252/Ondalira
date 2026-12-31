/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.player.visualizer

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AudioVisualizerStyle
import app.gyrolet.mpvrx.presentation.components.PlayerSheet
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalAccentGradient
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Premium Canvas visualizer styles.
 *
 * Blob/Galaxy/Cuboid were replaced (same stored enum names) by Liquid Orb, Starfield
 * and Prism; Aurora Waves, Neon Ring and Spectrum Bars are new. Particles stays the
 * GL feedback renderer and Orbital keeps its own Canvas renderer — both are the
 * owner's favourites and are only refined, never replaced.
 *
 * Low-end guardrails: one shared tick capped at ~30 fps (~20 fps on low-end),
 * paused when playback pauses, a sheet covers the player, the screen is hidden/off
 * or reduced motion is on; band/peak/star arrays and paths are preallocated, so
 * the draw loop allocates nothing per element; no blur anywhere (layered alpha
 * strokes/fills fake the glow). Colours arrive through [VisualizerPalette], which
 * the viewport already derives from the accent gradient when one is picked, else
 * artwork/theme — so solid and glass, light and dark, all stay harmonious.
 */
private const val BAND_COUNT = 64
private const val TAU = (PI * 2.0).toFloat()

/** Display order in the style sheet: the favourite first, then the new premium set. */
internal val PremiumStyleOrder: List<AudioVisualizerStyle> =
  listOf(
    AudioVisualizerStyle.Particle,
    AudioVisualizerStyle.Aurora,
    AudioVisualizerStyle.NeonRing,
    AudioVisualizerStyle.Spectrum,
    AudioVisualizerStyle.Orbital,
    AudioVisualizerStyle.Blob,
    AudioVisualizerStyle.Galaxy,
    AudioVisualizerStyle.Cuboid,
  )

// TODO(strings): move these literals to strings.xml (see AudioVisualizerStyle) —
// pref_audio_visualizer_style_aurora/_neon_ring/_spectrum, rename _blob to
// "Liquid Orb", _galaxy to "Starfield", _cuboid to "Prism", plus
// audio_visualizer_immersive_title/_subtitle for the sheet row below.
internal fun premiumStyleDisplayName(style: AudioVisualizerStyle): String =
  when (style) {
    AudioVisualizerStyle.Particle -> "Particles"
    AudioVisualizerStyle.Aurora -> "Aurora Waves"
    AudioVisualizerStyle.NeonRing -> "Neon Ring"
    AudioVisualizerStyle.Spectrum -> "Spectrum Bars"
    AudioVisualizerStyle.Orbital -> "Orbital"
    AudioVisualizerStyle.Blob -> "Liquid Orb"
    AudioVisualizerStyle.Galaxy -> "Starfield"
    AudioVisualizerStyle.Cuboid -> "Prism"
  }

@Composable
internal fun PremiumCanvasVisualizer(
  style: AudioVisualizerStyle,
  palette: VisualizerPalette,
  features: AudioFeatures,
  isPlaying: Boolean,
  isSheetOpen: Boolean,
  modifier: Modifier = Modifier,
) {
  val lowEnd = rememberLowEndDevice()
  val reducedMotion = AppMotion.playerReducedMotion()
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val shouldAnimate =
    isPlaying && !isSheetOpen && !reducedMotion && lifecycle.isAtLeast(Lifecycle.State.RESUMED)

  val colors =
    remember(palette) {
      arrayOf(Color(palette.primary), Color(palette.secondary), Color(palette.tertiary))
    }
  val isLight = remember(palette) { Color(palette.background).luminance() >= 0.5f }

  // Preallocated audio state: smoothed bands + falling peak caps, mutated on the
  // tick and read by the draw loop; [phase] is the only invalidation signal.
  val bands =
    remember {
      FloatArray(BAND_COUNT) { i -> 0.22f + 0.18f * sin(i * 0.35f) }
    }
  val peaks = remember { FloatArray(BAND_COUNT) { 0.3f } }
  val starCount = if (lowEnd) 200 else 380
  val stars = remember(starCount) { StarField(starCount) }
  val ribbonPath = remember { Path() }
  val facetPath = remember { Path() }

  var phase by remember { mutableFloatStateOf(0f) }
  var level by remember { mutableFloatStateOf(0.25f) }
  var beat by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(shouldAnimate, features, lowEnd) {
    if (!shouldAnimate) return@LaunchedEffect
    var localPhase = phase
    var localLevel = level
    var localBeat = beat
    while (true) {
      val live = features.active && features.hasRecentCapture(600_000_000L)
      val spectrum = if (live) features.logSpectrum else null
      val targetLevel =
        if (live) {
          (features.scaledBass() * 0.55f + features.scaledEnergy() * 0.45f).coerceIn(0f, 1f)
        } else {
          0.30f + 0.12f * sin(localPhase * 1.3f)
        }
      localLevel += (targetLevel - localLevel) * if (targetLevel > localLevel) 0.5f else 0.16f
      val targetBeat = if (live) features.scaledBeat().coerceIn(0f, 1f) else 0f
      localBeat += (targetBeat - localBeat) * if (targetBeat > localBeat) 0.7f else 0.14f

      val attack = if (lowEnd) 0.72f else 0.58f
      val release = if (lowEnd) 0.34f else 0.22f
      for (i in 0 until BAND_COUNT) {
        val target =
          if (spectrum != null && spectrum.isNotEmpty()) {
            val band = (i * (spectrum.size - 1) / (BAND_COUNT - 1)).coerceIn(0, spectrum.size - 1)
            (0.08f + 0.92f * spectrum[band]).coerceIn(0f, 1f)
          } else {
            // No capture (permission off / analysis unavailable): gentle synthetic
            // breathing so the style still feels alive, never a frozen frame.
            val wave =
              0.5f +
                0.30f * sin(i * 0.32f + localPhase * 2.1f) +
                0.20f * cos(i * 0.13f - localPhase * 1.4f)
            (0.14f + 0.62f * wave.coerceIn(0f, 1f) * (0.7f + 0.3f * localLevel))
              .coerceIn(0f, 1f)
          }
        val current = bands[i]
        val next = current + (target - current) * if (target > current) attack else release
        bands[i] = next
        peaks[i] = maxOf(next, peaks[i] - if (lowEnd) 0.012f else 0.008f)
      }

      localPhase = (localPhase + if (lowEnd) 0.045f else 0.030f) % TAU
      level = localLevel
      beat = localBeat
      phase = localPhase
      delay(if (lowEnd) 50L else 33L)
    }
  }

  // One reused frame object: the draw loop allocates nothing per frame.
  val frame = remember { PremiumFrame() }
  Canvas(modifier = modifier.fillMaxSize()) {
    if (size.minDimension <= 0f) return@Canvas
    frame.phase = phase
    frame.level = level
    frame.beat = beat
    frame.bands = bands
    frame.peaks = peaks
    frame.colors = colors
    frame.isLight = isLight
    frame.lowEnd = lowEnd
    frame.stars = stars
    frame.ribbonPath = ribbonPath
    frame.facetPath = facetPath
    when (style) {
      AudioVisualizerStyle.Blob -> drawLiquidOrb(frame)
      AudioVisualizerStyle.Galaxy -> drawStarfield(frame)
      AudioVisualizerStyle.Cuboid -> drawPrism(frame)
      AudioVisualizerStyle.Aurora -> drawAurora(frame)
      AudioVisualizerStyle.NeonRing -> drawNeonRing(frame)
      AudioVisualizerStyle.Spectrum -> drawSpectrum(frame)
      // Particle/Orbital never reach here; the viewport dispatches them elsewhere.
      AudioVisualizerStyle.Particle, AudioVisualizerStyle.Orbital -> drawAurora(frame)
    }
  }
}

private class PremiumFrame {
  var phase: Float = 0f
  var level: Float = 0f
  var beat: Float = 0f
  var bands: FloatArray = FloatArray(0)
  var peaks: FloatArray = FloatArray(0)
  var colors: Array<Color> = emptyArray()
  var isLight: Boolean = false
  var lowEnd: Boolean = false
  lateinit var stars: StarField
  lateinit var ribbonPath: Path
  lateinit var facetPath: Path

  fun color(index: Int): Color = colors[index % colors.size]

  /** Band value at a 0..1 position across the spectrum. */
  fun bandAt(fraction: Float): Float {
    val index = (fraction.coerceIn(0f, 1f) * (bands.size - 1)).toInt()
    return bands[index]
  }
}

private class StarField(count: Int) {
  val angle = FloatArray(count)
  val radius = FloatArray(count)
  val size = FloatArray(count)
  val speed = FloatArray(count)
  val twinkle = FloatArray(count)
  val tone = IntArray(count)

  init {
    val random = Random(0x4F4E4441)
    for (i in 0 until count) {
      angle[i] = random.nextFloat() * TAU
      // sqrt keeps density even instead of clumping at the centre.
      radius[i] = kotlin.math.sqrt(random.nextFloat())
      size[i] = 0.6f + random.nextFloat() * 1.9f
      speed[i] = 0.25f + random.nextFloat() * 0.9f
      twinkle[i] = random.nextFloat() * TAU
      tone[i] = random.nextInt(3)
    }
  }
}

private fun DrawScope.drawAmbientGlow(frame: PremiumFrame, center: Offset, radius: Float) {
  for (layer in 0..2) {
    drawCircle(
      color = frame.color(layer),
      radius = radius * (1.25f - 0.22f * layer),
      center = center,
      alpha = (if (frame.isLight) 0.05f else 0.07f) * (1f + frame.level) * (layer + 1) / 3f,
    )
  }
}

/** Liquid Orb (replaces Blob): a breathing gradient orb, orbiting satellites, spectrum halo. */
private fun DrawScope.drawLiquidOrb(frame: PremiumFrame) {
  val center = Offset(size.width / 2f, size.height / 2f)
  val minDim = size.minDimension
  val orbRadius = minDim * (0.20f + 0.035f * frame.level + 0.020f * frame.beat)
  drawAmbientGlow(frame, center, orbRadius * 1.9f)

  // Spectrum halo ticks around the orb.
  val tickCount = if (frame.lowEnd) 48 else 72
  val haloBase = orbRadius * 1.45f
  for (i in 0 until tickCount) {
    val fraction = i.toFloat() / tickCount
    val angle = fraction * TAU - PI.toFloat() / 2f + frame.phase * 0.05f
    val amp = frame.bandAt(if (fraction <= 0.5f) fraction * 2f else (1f - fraction) * 2f)
    val inner = haloBase
    val outer = haloBase + minDim * 0.055f * amp
    drawLine(
      color = lerp(frame.color(0), frame.color(2), fraction),
      start = Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
      end = Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
      strokeWidth = (minDim * 0.006f).coerceAtLeast(1.6f),
      cap = StrokeCap.Round,
      alpha = 0.35f + 0.55f * amp,
    )
  }

  // Layered orb body: offset translucent discs read as liquid depth, no blur.
  val wobbleX = cos(frame.phase * 0.9f) * orbRadius * 0.10f
  val wobbleY = sin(frame.phase * 1.15f) * orbRadius * 0.08f
  for (layer in 0..3) {
    val shrink = 1f - layer * 0.16f
    drawCircle(
      color = frame.color(layer),
      radius = orbRadius * shrink,
      center =
        Offset(
          center.x + wobbleX * (layer - 1.5f) * 0.7f,
          center.y + wobbleY * (layer - 1.5f) * 0.7f,
        ),
      alpha = 0.16f + 0.13f * layer,
    )
  }
  // Specular highlight.
  drawCircle(
    color = Color.White,
    radius = orbRadius * 0.20f,
    center = Offset(center.x - orbRadius * 0.34f, center.y - orbRadius * 0.38f),
    alpha = if (frame.isLight) 0.35f else 0.55f,
  )
  drawCircle(
    color = frame.color(0),
    radius = orbRadius,
    center = center,
    alpha = 0.55f,
    style = Stroke(width = (minDim * 0.005f).coerceAtLeast(1.4f)),
  )

  // Satellites ride tilted orbits, sized by bass/mid/treble bands.
  val satellites = if (frame.lowEnd) 2 else 3
  for (s in 0 until satellites) {
    val orbitRadius = orbRadius * (1.75f + 0.28f * s)
    val angle = frame.phase * (0.55f - 0.11f * s) + s * 2.2f
    val amp = frame.bandAt(0.12f + 0.34f * s)
    val pos =
      Offset(
        center.x + cos(angle) * orbitRadius,
        center.y + sin(angle) * orbitRadius * 0.62f,
      )
    drawCircle(
      color = frame.color(s + 1),
      radius = minDim * (0.016f + 0.020f * amp),
      center = pos,
      alpha = 0.85f,
    )
    drawCircle(
      color = frame.color(s + 1),
      radius = minDim * (0.030f + 0.026f * amp),
      center = pos,
      alpha = 0.16f,
    )
  }
}

/** Starfield (replaces Galaxy): drifting twinkling stars over nebula washes. */
private fun DrawScope.drawStarfield(frame: PremiumFrame) {
  val center = Offset(size.width / 2f, size.height / 2f)
  val minDim = size.minDimension
  val maxRadius = size.maxDimension * 0.72f

  // Nebula washes drifting slowly behind the stars.
  for (layer in 0..2) {
    val drift = frame.phase * (0.10f + 0.05f * layer) + layer * 2.1f
    drawCircle(
      color = frame.color(layer),
      radius = minDim * (0.42f - 0.07f * layer) * (1f + 0.10f * frame.level),
      center =
        Offset(
          center.x + cos(drift) * minDim * 0.16f,
          center.y + sin(drift * 1.3f) * minDim * 0.13f,
        ),
      alpha = if (frame.isLight) 0.07f else 0.10f,
    )
  }

  val stars = frame.stars
  val driftSpeed = 0.012f + 0.030f * frame.level
  for (i in stars.angle.indices) {
    // Radius wraps as stars drift outward; angle slowly rotates as one field.
    val r = (stars.radius[i] + frame.phase * driftSpeed * stars.speed[i]) % 1f
    val angle = stars.angle[i] + frame.phase * 0.03f
    val distance = r * maxRadius
    val twinkle = 0.55f + 0.45f * sin(frame.phase * 2.4f + stars.twinkle[i])
    val alpha = (0.25f + 0.75f * r) * twinkle * (0.65f + 0.35f * frame.level)
    val pos = Offset(center.x + cos(angle) * distance, center.y + sin(angle) * distance)
    val starRadius = stars.size[i] * (0.5f + r) * (minDim / 420f).coerceIn(0.7f, 1.6f)
    drawCircle(
      color = if (stars.tone[i] == 0) Color.White else frame.color(stars.tone[i]),
      radius = starRadius,
      center = pos,
      alpha = alpha.coerceIn(0f, 1f) * if (frame.isLight) 0.75f else 1f,
    )
    if (!frame.lowEnd && stars.size[i] > 2.1f) {
      // Cross sparkle on the brightest stars only.
      val arm = starRadius * 3.2f
      drawLine(
        color = Color.White,
        start = Offset(pos.x - arm, pos.y),
        end = Offset(pos.x + arm, pos.y),
        strokeWidth = 1f,
        alpha = alpha * 0.35f,
      )
      drawLine(
        color = Color.White,
        start = Offset(pos.x, pos.y - arm),
        end = Offset(pos.x, pos.y + arm),
        strokeWidth = 1f,
        alpha = alpha * 0.35f,
      )
    }
  }

  // Gentle spectrum arc + core glow keep it audio-reactive, not just decorative.
  val arcRadius = minDim * 0.30f
  val arcCount = if (frame.lowEnd) 40 else 64
  for (i in 0 until arcCount) {
    val fraction = i.toFloat() / arcCount
    val angle = fraction * TAU - PI.toFloat() / 2f
    val amp = frame.bandAt(fraction)
    drawLine(
      color = lerp(frame.color(0), frame.color(2), fraction),
      start = Offset(center.x + cos(angle) * arcRadius, center.y + sin(angle) * arcRadius),
      end =
        Offset(
          center.x + cos(angle) * (arcRadius + minDim * 0.045f * amp),
          center.y + sin(angle) * (arcRadius + minDim * 0.045f * amp),
        ),
      strokeWidth = (minDim * 0.005f).coerceAtLeast(1.4f),
      cap = StrokeCap.Round,
      alpha = 0.30f + 0.50f * amp,
    )
  }
  drawAmbientGlow(frame, center, minDim * 0.16f)
}

/** Prism (replaces Cuboid): isometric crystal columns rising with the spectrum. */
private fun DrawScope.drawPrism(frame: PremiumFrame) {
  val columns = if (frame.lowEnd) 22 else 34
  val floorY = size.height * 0.78f
  val maxBarHeight = size.height * 0.52f
  val slot = size.width / columns
  val barWidth = slot * 0.58f
  val depth = barWidth * 0.42f
  val corner = CornerRadius(barWidth * 0.22f, barWidth * 0.22f)

  drawAmbientGlow(
    frame,
    Offset(size.width / 2f, floorY - maxBarHeight * 0.35f),
    size.minDimension * 0.34f,
  )
  // Floor hairline the prisms stand on.
  drawLine(
    color = frame.color(0),
    start = Offset(size.width * 0.04f, floorY),
    end = Offset(size.width * 0.96f, floorY),
    strokeWidth = 1.4f,
    alpha = 0.35f,
  )

  for (i in 0 until columns) {
    val fraction = i.toFloat() / (columns - 1).coerceAtLeast(1)
    val amp = frame.bandAt(fraction)
    val barHeight = (0.06f + 0.94f * amp) * maxBarHeight
    val left = slot * i + (slot - barWidth - depth) / 2f
    val top = floorY - barHeight
    val baseColor = lerp(frame.color(0), frame.color(2), fraction)
    val front = lerp(baseColor, frame.color(1), amp * 0.35f)

    // Reflection under the floor, fading with height.
    drawRoundRect(
      color = front,
      topLeft = Offset(left, floorY + 4f),
      size = Size(barWidth, barHeight * 0.30f),
      cornerRadius = corner,
      alpha = 0.10f + 0.08f * amp,
    )
    // Side facet (darker) then top facet (lighter) then the front face.
    val path = frame.facetPath
    path.reset()
    path.moveTo(left + barWidth, top + barWidth * 0.18f)
    path.lineTo(left + barWidth + depth, top - depth * 0.55f)
    path.lineTo(left + barWidth + depth, floorY - depth * 0.55f)
    path.lineTo(left + barWidth, floorY)
    path.close()
    drawPath(path, color = lerp(front, Color.Black, 0.32f), alpha = 0.92f)

    path.reset()
    path.moveTo(left, top + barWidth * 0.18f)
    path.lineTo(left + depth, top - depth * 0.55f)
    path.lineTo(left + barWidth + depth, top - depth * 0.55f)
    path.lineTo(left + barWidth, top + barWidth * 0.18f)
    path.close()
    drawPath(path, color = lerp(front, Color.White, 0.38f), alpha = 0.95f)

    drawRoundRect(
      color = front,
      topLeft = Offset(left, top),
      size = Size(barWidth, barHeight),
      cornerRadius = corner,
      alpha = 0.88f,
    )
    // Bright cap dot at the peak.
    drawCircle(
      color = Color.White,
      radius = (barWidth * 0.10f).coerceAtLeast(1.2f),
      center = Offset(left + barWidth / 2f, top + barWidth * 0.16f),
      alpha = 0.35f + 0.55f * amp,
    )
  }
}

/** Aurora Waves: layered spectrum-modulated ribbons with bright crests. */
private fun DrawScope.drawAurora(frame: PremiumFrame) {
  val ribbons = if (frame.lowEnd) 3 else 4
  val segments = if (frame.lowEnd) 26 else 42
  val centerY = size.height * 0.52f
  drawAmbientGlow(frame, Offset(size.width / 2f, centerY), size.minDimension * 0.40f)

  for (ribbon in 0 until ribbons) {
    val ribbonFraction = ribbon.toFloat() / ribbons
    val baseColor = lerp(frame.color(0), frame.color(2), ribbonFraction)
    val amplitude = size.height * (0.10f + 0.10f * frame.level) * (1f - ribbonFraction * 0.35f)
    val thickness = size.height * (0.16f - ribbonFraction * 0.025f)
    val yOffset = (ribbon - (ribbons - 1) / 2f) * size.height * 0.055f
    val speed = 1.1f - ribbonFraction * 0.35f

    // Filled ribbon body: top edge follows the wave, bottom edge mirrors it lower.
    val path = frame.ribbonPath
    path.reset()
    for (s in 0..segments) {
      val fraction = s.toFloat() / segments
      val x = fraction * size.width
      val wave =
        sin(fraction * TAU * 1.6f + frame.phase * speed + ribbon * 1.7f) * 0.62f +
          sin(fraction * TAU * 3.1f - frame.phase * speed * 0.7f) * 0.38f
      val spectrumLift = (frame.bandAt(fraction) - 0.35f) * size.height * 0.10f
      val y = centerY + yOffset + wave * amplitude - spectrumLift
      if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    for (s in segments downTo 0) {
      val fraction = s.toFloat() / segments
      val x = fraction * size.width
      val wave =
        sin(fraction * TAU * 1.6f + frame.phase * speed + ribbon * 1.7f) * 0.62f +
          sin(fraction * TAU * 3.1f - frame.phase * speed * 0.7f) * 0.38f
      val spectrumLift = (frame.bandAt(fraction) - 0.35f) * size.height * 0.10f
      val y = centerY + yOffset + wave * amplitude - spectrumLift + thickness
      path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = baseColor, alpha = if (frame.isLight) 0.16f else 0.20f)

    // Bright crest line along the top edge.
    path.reset()
    for (s in 0..segments) {
      val fraction = s.toFloat() / segments
      val x = fraction * size.width
      val wave =
        sin(fraction * TAU * 1.6f + frame.phase * speed + ribbon * 1.7f) * 0.62f +
          sin(fraction * TAU * 3.1f - frame.phase * speed * 0.7f) * 0.38f
      val spectrumLift = (frame.bandAt(fraction) - 0.35f) * size.height * 0.10f
      val y = centerY + yOffset + wave * amplitude - spectrumLift
      if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    drawPath(
      path,
      color = lerp(baseColor, Color.White, 0.25f),
      alpha = 0.55f + 0.35f * frame.level,
      style = Stroke(width = (size.minDimension * 0.006f).coerceAtLeast(1.6f), cap = StrokeCap.Round),
    )
  }

  // Sparse sparkles riding the crest band.
  val sparkles = if (frame.lowEnd) 14 else 26
  for (i in 0 until sparkles) {
    val fraction = (i * 0.618f + frame.phase * 0.01f) % 1f
    val y =
      centerY +
        sin(fraction * TAU * 1.6f + frame.phase) * size.height * 0.10f -
        frame.bandAt(fraction) * size.height * 0.06f
    drawCircle(
      color = Color.White,
      radius = 1.4f + 1.6f * frame.bandAt(fraction),
      center = Offset(fraction * size.width, y),
      alpha = 0.35f + 0.45f * frame.bandAt(fraction),
    )
  }
}

/** Neon Ring: glowing ring, radial bars and an inner waveform circle. */
private fun DrawScope.drawNeonRing(frame: PremiumFrame) {
  val center = Offset(size.width / 2f, size.height / 2f)
  val minDim = size.minDimension
  val ringRadius = minDim * (0.315f + 0.012f * frame.beat)
  drawAmbientGlow(frame, center, ringRadius * 1.25f)

  // Layered neon glow (alpha strokes, no blur).
  for (layer in 0..2) {
    drawCircle(
      color = frame.color(layer),
      radius = ringRadius,
      center = center,
      alpha = (0.10f + 0.10f * frame.level) * (3 - layer) / 3f,
      style = Stroke(width = minDim * (0.045f - 0.013f * layer)),
    )
  }
  drawCircle(
    color = lerp(frame.color(0), Color.White, 0.35f),
    radius = ringRadius,
    center = center,
    alpha = 0.95f,
    style = Stroke(width = (minDim * 0.008f).coerceAtLeast(2f)),
  )

  // Radial bars outside the ring, mirrored spectrum.
  val barCount = if (frame.lowEnd) 48 else 80
  val barBase = ringRadius + minDim * 0.035f
  val barSpan = minDim * 0.115f
  for (i in 0 until barCount) {
    val fraction = i.toFloat() / barCount
    val angle = fraction * TAU - PI.toFloat() / 2f + frame.phase * 0.04f
    val amp = frame.bandAt(if (fraction <= 0.5f) fraction * 2f else (1f - fraction) * 2f)
    drawLine(
      color = lerp(frame.color(0), frame.color(2), fraction),
      start = Offset(center.x + cos(angle) * barBase, center.y + sin(angle) * barBase),
      end =
        Offset(
          center.x + cos(angle) * (barBase + barSpan * amp),
          center.y + sin(angle) * (barBase + barSpan * amp),
        ),
      strokeWidth = (minDim * 0.0075f).coerceAtLeast(1.8f),
      cap = StrokeCap.Round,
      alpha = 0.40f + 0.60f * amp,
    )
  }

  // Inner waveform circle: radius breathes with each band.
  val waveBase = ringRadius * 0.72f
  val waveSegments = if (frame.lowEnd) 48 else 80
  val path = frame.ribbonPath
  path.reset()
  for (s in 0..waveSegments) {
    val fraction = (s % waveSegments).toFloat() / waveSegments
    val angle = fraction * TAU - PI.toFloat() / 2f
    val amp = frame.bandAt(fraction)
    val radius = waveBase * (0.82f + 0.30f * amp)
    val point = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius)
    if (s == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
  }
  path.close()
  drawPath(
    path,
    color = frame.color(1),
    alpha = 0.75f,
    style = Stroke(width = (minDim * 0.006f).coerceAtLeast(1.6f), cap = StrokeCap.Round),
  )
  drawCircle(
    color = frame.color(1),
    radius = waveBase * 0.52f,
    center = center,
    alpha = 0.14f + 0.10f * frame.level,
  )
  drawCircle(
    color = lerp(frame.color(1), Color.White, 0.4f),
    radius = minDim * (0.020f + 0.014f * frame.beat),
    center = center,
    alpha = 0.95f,
  )
}

/** Spectrum Bars: premium rounded bars, peak caps and a soft reflection. */
private fun DrawScope.drawSpectrum(frame: PremiumFrame) {
  val bars = if (frame.lowEnd) 34 else 54
  val baselineY = size.height * 0.74f
  val maxBarHeight = size.height * 0.52f
  val slot = size.width / bars
  val barWidth = slot * 0.62f
  val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

  drawAmbientGlow(
    frame,
    Offset(size.width / 2f, baselineY - maxBarHeight * 0.4f),
    size.minDimension * 0.36f,
  )
  drawLine(
    color = frame.color(0),
    start = Offset(size.width * 0.03f, baselineY),
    end = Offset(size.width * 0.97f, baselineY),
    strokeWidth = 1.4f,
    alpha = 0.30f,
  )

  for (i in 0 until bars) {
    val fraction = i.toFloat() / (bars - 1).coerceAtLeast(1)
    val bandIndex = (fraction * (BAND_COUNT - 1)).toInt()
    val amp = frame.bands[bandIndex]
    val peak = frame.peaks[bandIndex]
    val barHeight = (0.05f + 0.95f * amp) * maxBarHeight
    val left = slot * i + (slot - barWidth) / 2f
    val top = baselineY - barHeight
    val barColor = lerp(frame.color(0), frame.color(2), fraction)

    // Reflection below the baseline.
    drawRoundRect(
      color = barColor,
      topLeft = Offset(left, baselineY + 5f),
      size = Size(barWidth, barHeight * 0.34f),
      cornerRadius = corner,
      alpha = 0.10f + 0.07f * amp,
    )
    // Glow pass then the bar itself, brighter toward the tip.
    drawRoundRect(
      color = barColor,
      topLeft = Offset(left - barWidth * 0.18f, top),
      size = Size(barWidth * 1.36f, barHeight),
      cornerRadius = corner,
      alpha = 0.14f + 0.12f * amp,
    )
    drawRoundRect(
      color = lerp(barColor, frame.color(1), amp * 0.30f),
      topLeft = Offset(left, top),
      size = Size(barWidth, barHeight),
      cornerRadius = corner,
      alpha = 0.92f,
    )
    drawCircle(
      color = Color.White,
      radius = (barWidth * 0.16f).coerceAtLeast(1.2f),
      center = Offset(left + barWidth / 2f, top + barWidth * 0.30f),
      alpha = 0.30f + 0.55f * amp,
    )
    // Falling peak cap.
    val peakY = baselineY - (0.05f + 0.95f * peak) * maxBarHeight
    if (peakY < top - 3f) {
      drawLine(
        color = lerp(barColor, Color.White, 0.45f),
        start = Offset(left, peakY),
        end = Offset(left + barWidth, peakY),
        strokeWidth = (barWidth * 0.22f).coerceAtLeast(1.6f),
        cap = StrokeCap.Round,
        alpha = 0.85f,
      )
    }
  }
}

/**
 * Compact premium style sheet: preview grid (2 columns on phones, more on wider
 * windows), never cut — the grid scrolls inside a capped height and every cell
 * keeps a fixed compact size on small and large screens alike.
 */
@Composable
internal fun PremiumVisualizerStyleSheet(
  selectedStyle: AudioVisualizerStyle,
  palette: VisualizerPalette,
  immersiveActive: Boolean,
  onSelectStyle: (AudioVisualizerStyle) -> Unit,
  onToggleImmersive: () -> Unit,
  onDismissRequest: () -> Unit,
) {
  val accentGradient = LocalAccentGradient.current
  val previewColors =
    remember(palette, accentGradient) {
      accentGradient?.stops?.takeIf { it.size >= 2 }
        ?: listOf(Color(palette.primary), Color(palette.secondary), Color(palette.tertiary))
    }
  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.pref_audio_visualizer_style_title),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
      // Immersive entry point: full-bleed visualizer, title/artwork hidden.
      Surface(
        onClick = onToggleImmersive,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.72f),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Fullscreen,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "Immersive visualizer",
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = "Full-screen visualizer, tap to show controls",
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (immersiveActive) {
            Icon(
              imageVector = Icons.RoundedFilled.Check,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
      Spacer(modifier = Modifier.height(12.dp))

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns =
          when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
          }
        // Cap the grid so the sheet stays compact; extra rows scroll, never clip.
        val gridMaxHeight = min(460f, (maxHeight.value * 0.72f).coerceAtLeast(220f)).dp
        LazyVerticalGrid(
          columns = GridCells.Fixed(columns),
          modifier = Modifier.fillMaxWidth().heightIn(max = gridMaxHeight),
          contentPadding = PaddingValues(bottom = 8.dp),
          horizontalArrangement = Arrangement.spacedBy(10.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          items(PremiumStyleOrder, key = { it.name }) { style ->
            PremiumStyleCell(
              style = style,
              colors = previewColors,
              selected = style == selectedStyle,
              onClick = { onSelectStyle(style) },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PremiumStyleCell(
  style: AudioVisualizerStyle,
  colors: List<Color>,
  selected: Boolean,
  onClick: () -> Unit,
) {
  val shape = RoundedCornerShape(18.dp)
  val borderColor =
    if (selected) MaterialTheme.colorScheme.primary
    else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
  Column(
    modifier =
      Modifier
        .clip(shape)
        .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
        .border(width = if (selected) 2.dp else 1.dp, color = borderColor, shape = shape)
        .clickable(onClick = onClick)
        .semantics {
          role = Role.RadioButton
          this.selected = selected
          contentDescription = premiumStyleDisplayName(style)
        }
        .padding(horizontal = 10.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(contentAlignment = Alignment.TopEnd) {
      Canvas(modifier = Modifier.fillMaxWidth().height(46.dp)) {
        drawStylePreview(style, colors)
      }
      if (selected) {
        Box(
          modifier =
            Modifier
              .size(20.dp)
              .clip(CircleShape)
              .background(MaterialTheme.colorScheme.primary),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(13.dp),
          )
        }
      }
    }
    Text(
      text = premiumStyleDisplayName(style),
      style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
      fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
      color =
        if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/** Static mini motif per style for the sheet preview; drawn once, never animated. */
private fun DrawScope.drawStylePreview(style: AudioVisualizerStyle, colors: List<Color>) {
  fun tone(index: Int): Color = colors[index % colors.size]
  val center = Offset(size.width / 2f, size.height / 2f)
  val minDim = size.minDimension
  when (style) {
    AudioVisualizerStyle.Particle -> {
      val random = Random(7)
      repeat(42) {
        val angle = random.nextFloat() * TAU
        val radius = kotlin.math.sqrt(random.nextFloat()) * minDim * 0.46f
        drawCircle(
          color = tone(random.nextInt(3)),
          radius = 1.2f + random.nextFloat() * 2.2f,
          center = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius),
          alpha = 0.45f + random.nextFloat() * 0.55f,
        )
      }
    }
    AudioVisualizerStyle.Aurora -> {
      for (ribbon in 0..2) {
        val path = Path()
        for (s in 0..24) {
          val fraction = s / 24f
          val x = fraction * size.width
          val y =
            center.y +
              sin(fraction * TAU * 1.6f + ribbon * 1.7f) * size.height * 0.22f +
              (ribbon - 1) * size.height * 0.14f
          if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(
          path,
          color = tone(ribbon),
          alpha = 0.85f,
          style = Stroke(width = 2.6f, cap = StrokeCap.Round),
        )
      }
    }
    AudioVisualizerStyle.NeonRing, AudioVisualizerStyle.Orbital -> {
      drawCircle(
        color = tone(0),
        radius = minDim * 0.36f,
        center = center,
        alpha = 0.30f,
        style = Stroke(width = minDim * 0.16f),
      )
      drawCircle(
        color = lerp(tone(0), Color.White, 0.3f),
        radius = minDim * 0.36f,
        center = center,
        style = Stroke(width = 2.4f),
      )
      repeat(24) { i ->
        val angle = i / 24f * TAU
        val amp = 0.4f + 0.6f * kotlin.math.abs(sin(i * 1.7f))
        drawLine(
          color = tone(i % 3),
          start =
            Offset(
              center.x + cos(angle) * minDim * 0.42f,
              center.y + sin(angle) * minDim * 0.42f,
            ),
          end =
            Offset(
              center.x + cos(angle) * minDim * (0.42f + 0.10f * amp),
              center.y + sin(angle) * minDim * (0.42f + 0.10f * amp),
            ),
          strokeWidth = 2f,
          cap = StrokeCap.Round,
          alpha = 0.85f,
        )
      }
    }
    AudioVisualizerStyle.Spectrum, AudioVisualizerStyle.Cuboid -> {
      val bars = 14
      val slot = size.width / bars
      for (i in 0 until bars) {
        val amp = 0.25f + 0.75f * kotlin.math.abs(sin(i * 0.9f + 0.4f))
        val barHeight = amp * size.height * 0.82f
        drawRoundRect(
          color = lerp(tone(0), tone(2), i.toFloat() / bars),
          topLeft = Offset(slot * i + slot * 0.2f, size.height - barHeight),
          size = Size(slot * 0.6f, barHeight),
          cornerRadius = CornerRadius(slot * 0.3f, slot * 0.3f),
          alpha = 0.92f,
        )
      }
    }
    AudioVisualizerStyle.Blob -> {
      for (layer in 0..3) {
        drawCircle(
          color = tone(layer),
          radius = minDim * (0.38f - layer * 0.07f),
          center = Offset(center.x + (layer - 1.5f) * 3f, center.y - (layer - 1.5f) * 2f),
          alpha = 0.20f + 0.16f * layer,
        )
      }
      drawCircle(
        color = Color.White,
        radius = minDim * 0.08f,
        center = Offset(center.x - minDim * 0.13f, center.y - minDim * 0.15f),
        alpha = 0.6f,
      )
    }
    AudioVisualizerStyle.Galaxy -> {
      val random = Random(11)
      repeat(46) {
        drawCircle(
          color = if (random.nextInt(3) == 0) Color.White else tone(random.nextInt(3)),
          radius = 0.8f + random.nextFloat() * 1.8f,
          center =
            Offset(
              random.nextFloat() * size.width,
              random.nextFloat() * size.height,
            ),
          alpha = 0.4f + random.nextFloat() * 0.6f,
        )
      }
      drawCircle(color = tone(1), radius = minDim * 0.20f, center = center, alpha = 0.18f)
    }
  }
}
