/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.visualizer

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
import androidx.compose.ui.graphics.Brush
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
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AudioVisualizerStyle
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAccentGradient
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import kotlinx.coroutines.delay

/**
 * Premium Canvas visualizer styles — third redesign (owner verdict 1 Jan,
 * v7): the previous set shared one flow engine, one glowing-trail dot look
 * and one gather-and-swirl touch, so five of the nine styles read as the
 * same circle going round in different colours, and the last style in the
 * sheet (Crystal Metropolis) read as flat leaf-like shards.
 *
 * Particles and Orbital are the owner's favourites and are NOT here — they
 * keep their own renderers. Every style below now has its own shape
 * language, its own movement pattern and its own touch reaction; only the
 * capped tick, the smoothed spectrum bands and the preallocated particle
 * arrays are shared. Stored enum names never change (preference
 * compatibility); the mapping to what is actually drawn is:
 *
 *  - NeonRing  -> Neon Horizon: a synthwave grid rushing toward the viewer
 *    under a sliced sun. Drag steers the vanishing point, tap sends a pulse
 *    wave down the grid. Movement: linear perspective, nothing orbits.
 *  - Blob      -> Molten Metaballs: glossy lava blobs that rise, sink,
 *    merge through liquid bridges and split apart. Drag pulls the nearest
 *    blobs with the finger, tap splashes them apart.
 *  - Galaxy    -> Spiral Galaxy: the one deliberately circular style —
 *    stars stream inward along three spiral arms (differential rotation),
 *    the finger is a gravity well that bends their paths.
 *  - Aurora    -> Aurora Curtains: light curtains hanging from the top,
 *    waves travelling sideways along their hem, rays falling inside them.
 *    Drag sweeps the curtain aside, tap ripples along it.
 *  - Spectrum  -> Prism Spectrum: spectrum bars with falling peak caps and
 *    a floor reflection. Dragging across plucks the bars like strings.
 *  - Sakura    -> Silk Waveform: layered silk ribbons shaped by the actual
 *    waveform, glowing along their crest. Drag pulls the silk toward the
 *    finger, tap sends a wave travelling along it, the beat swells it.
 *  - InkLines  -> Ember Rise: embers rising off a glowing bed, flickering
 *    with the treble; the beat stokes a burst upward. Drag is wind that
 *    swirls them, tap bursts them outward.
 *  - Halftone  -> Prism Lattice: a field of diamond tiles that flip and
 *    flare column by column with the spectrum; beat/tap/drag launch flip
 *    waves across the lattice. (Ink Calligraphy / Monsoon Rain / Halftone
 *    Ripple were retired 1 Jan: flat and weak next to the rest.)
 *  - Cuboid    -> Sakura Drift (the last style, fully replaced): premium
 *    cherry-blossom petals — notched, veined, fluttering as they fall past
 *    a blossom branch. Drag is a gust of wind, tap bursts petals outward,
 *    the beat lifts a swirl of them.
 *
 * v10 additions (fresh enum names, fifteen styles in all):
 *  - MandalaBloom   -> Mandala Bloom: three counter-rotating rings of
 *    band-sized petals around a glowing gem; the beat blooms it open,
 *    dragging around the centre spins it, tap sends a ring wave out.
 *  - JellyfishDrift -> Abyssal Jellyfish: translucent bells pulsing under
 *    light shafts, tentacles trailing; the beat contracts the bells and
 *    propels them, drag is a current, tap startles them apart.
 *  - PrismTunnel    -> Prism Tunnel: spectrum polygons rushing past the
 *    viewer down a tunnel; the beat surges the flight, drag steers the
 *    vanishing point, tap sends a shock ring down the tunnel.
 *  - CircuitPulse   -> Circuit Pulse: glowing pulses racing along circuit
 *    traces between chips; the beat fires a surge from the centre chip,
 *    the finger charges nearby traces, tap overcharges a burst.
 *
 * Beat reaction is real, not decorative: the analyzer delivers a graded
 * beat envelope (bass onset + low-weighted flux, dynamics preserved by a
 * fixed capture gain and a slow AGC), and every style's size, brightness
 * and speed ride level+beat — quiet parts move slowly and dimly, drops
 * surge. With no live capture the scene is near-still instead of faking a
 * performance on a sine wave. Motion time itself is audio-driven
 * ([PremiumFrame.time] advances by `drive`), so nothing keeps its own tempo.
 *
 * Touch stays observe-only (shared [VisualizerTouch]), so swipe
 * artwork<->visualizer, click/hold-do-nothing and style selection only
 * from the three-dot menu are all untouched. Inside the scene the finger
 * plays with every style (drag/tap reactions per style, Particles-style).
 * Touch also wakes the tick while playback is paused.
 *
 * Low-end guardrails: one tick at ~60 fps (~30 fps low-end), dt-matched smoothing,
 * paused when covered/hidden/reduced-motion; particle and shape counts
 * drop on low-end; all arrays/paths preallocated; no blur anywhere
 * (layered alpha + gradients).
 */
private const val BAND_COUNT = 64
private const val WAVE_COUNT = 96
private const val TAU = (PI * 2.0).toFloat()

/** Display order in the style sheet: the favourite first, then the premium set. */
internal val PremiumStyleOrder: List<AudioVisualizerStyle> =
  listOf(
    AudioVisualizerStyle.Particle,
    AudioVisualizerStyle.NeonRing,
    AudioVisualizerStyle.Orbital,
    AudioVisualizerStyle.Blob,
    AudioVisualizerStyle.Galaxy,
    AudioVisualizerStyle.Aurora,
    AudioVisualizerStyle.Spectrum,
    AudioVisualizerStyle.Sakura,
    AudioVisualizerStyle.InkLines,
    AudioVisualizerStyle.Halftone,
    AudioVisualizerStyle.Cuboid,
    AudioVisualizerStyle.MandalaBloom,
    AudioVisualizerStyle.JellyfishDrift,
    AudioVisualizerStyle.PrismTunnel,
    AudioVisualizerStyle.CircuitPulse,
    AudioVisualizerStyle.HackerCodeRain,
    AudioVisualizerStyle.HackerGlitchCore,
    AudioVisualizerStyle.HackerFirewall,
    AudioVisualizerStyle.HackerBinaryStorm,
    AudioVisualizerStyle.HackerNeuralNet,
    AudioVisualizerStyle.AnimeSpiritFlame,
    AudioVisualizerStyle.AnimeStarlightIdol,
    AudioVisualizerStyle.AnimeMechaCore,
    AudioVisualizerStyle.AnimeKawaiiBubbles,
    AudioVisualizerStyle.AnimeDragonAura,
    AudioVisualizerStyle.MangaInkBurst,
    AudioVisualizerStyle.MangaSpeedLines,
    AudioVisualizerStyle.MangaPanelPop,
    AudioVisualizerStyle.MangaScreentoneWave,
    AudioVisualizerStyle.MangaActionFrame,
  )

@Composable
internal fun premiumStyleDisplayName(style: AudioVisualizerStyle): String =
  stringResource(style.title)

@Composable
internal fun PremiumCanvasVisualizer(
  style: AudioVisualizerStyle,
  palette: VisualizerPalette,
  features: AudioFeatures,
  isPlaying: Boolean,
  // True only when this copy is fully covered by another visualizer copy
  // (immersive overlay). A bottom sheet over the player must NOT pause it:
  // the style sheet is a live preview and the animation shows behind it.
  isCovered: Boolean = false,
  // Shared touch state from the viewport; each style reacts to it in its
  // own way, and it wakes the tick even while playback is paused.
  touch: VisualizerTouch? = null,
  modifier: Modifier = Modifier,
) {
  val lowEnd = rememberLowEndDevice()
  val reducedMotion = AppMotion.playerReducedMotion()
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val canAnimate =
    !isCovered && !reducedMotion && lifecycle.isAtLeast(Lifecycle.State.RESUMED)

  val colors =
    remember(palette) {
      arrayOf(Color(palette.primary), Color(palette.secondary), Color(palette.tertiary))
    }
  val isLight = remember(palette) { Color(palette.background).luminance() >= 0.5f }

  // Preallocated audio state: smoothed bands + falling peak caps, mutated on
  // the tick and read by the draw loop; [phase] is the invalidation signal.
  val bands = remember { FloatArray(BAND_COUNT) { i -> 0.10f + 0.08f * sin(i * 0.35f) } }
  val peaks = remember { FloatArray(BAND_COUNT) { 0.15f } }
  // Smoothed waveform (96 buckets) for Silk Waveform / Prism Spectrum crest.
  val wave = remember { FloatArray(WAVE_COUNT) }
  val particleCount = if (lowEnd) 240 else 420
  val pool = remember(particleCount) { FlowPool(particleCount) }
  val ribbonPath = remember { Path() }
  val facetPath = remember { Path() }

  var phase by remember { mutableFloatStateOf(0f) }
  var timeSeconds by remember { mutableFloatStateOf(0f) }
  var level by remember { mutableFloatStateOf(0.10f) }
  var beat by remember { mutableFloatStateOf(0f) }
  var bassLevel by remember { mutableFloatStateOf(0f) }
  var trebleLevel by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(canAnimate, isPlaying, features, lowEnd, touch, style, pool) {
    if (!canAnimate) return@LaunchedEffect
    if (pool.style != style) pool.reset(style)
    var localPhase = phase
    var localTime = timeSeconds
    var localLevel = level
    var localBeat = beat
    var localBass = bassLevel
    var localTreble = trebleLevel
    val dt = if (lowEnd) 0.033f else 0.016f
    while (true) {
      // Paused playback freezes the scene, but a hand on it wakes the tick
      // until the reaction settles; idle polling is cheap (no redraw).
      if (!isPlaying && touch?.isActiveOrRecent != true) {
        delay(120L)
        continue
      }
      touch?.advance()
      val live = features.active && features.hasRecentCapture(600_000_000L)
      val spectrum = if (live) features.logSpectrum else null
      val targetLevel =
        if (live) {
          (features.scaledSubBass() * 0.28f + features.scaledBass() * 0.34f +
            features.scaledEnergy() * 0.22f + features.scaledLoudness() * 0.16f)
            .coerceIn(0f, 1f)
        } else {
          0.08f // no capture: near-still, never a fake sine performance
        }
      localLevel += (targetLevel - localLevel) * if (targetLevel > localLevel) 0.55f else 0.15f
      val targetBass = if (live) features.scaledBass().coerceIn(0f, 1f) else 0f
      val targetTreble = if (live) features.scaledTreble().coerceIn(0f, 1f) else 0f
      localBass += (targetBass - localBass) * if (targetBass > localBass) 0.6f else 0.18f
      localTreble += (targetTreble - localTreble) * if (targetTreble > localTreble) 0.6f else 0.20f
      val targetBeat = if (live) features.scaledBeat().coerceIn(0f, 1f) else 0f
      // Fast attack onto the hit, ~160 ms release: pulse, then settle.
      localBeat =
        if (targetBeat > localBeat) {
          localBeat + (targetBeat - localBeat) * 0.85f
        } else {
          localBeat * exp(-dt / 0.16f)
        }

      val attack = if (lowEnd) 0.72f else 0.58f
      val release = if (lowEnd) 0.34f else 0.22f
      for (i in 0 until BAND_COUNT) {
        val target =
          if (spectrum != null && spectrum.isNotEmpty()) {
            val band = (i * (spectrum.size - 1) / (BAND_COUNT - 1)).coerceIn(0, spectrum.size - 1)
            val spec = spectrum[band].coerceIn(0f, 1f)
            // Gamma, low floor: quiet bands actually sit low.
            (0.03f + 0.97f * spec * (0.35f + 0.65f * spec)).coerceIn(0f, 1f)
          } else {
            0.06f + 0.03f * sin(i * 0.32f + localPhase)
          }
        val current = bands[i]
        val next = current + (target - current) * if (target > current) attack else release
        bands[i] = next
        peaks[i] = maxOf(next, peaks[i] - if (lowEnd) 0.012f else 0.008f)
      }
      // Waveform buckets for silk/crest: signed bucket average (the capture
      // is ~10 ms, so it carries the bass wave's shape), temporally and
      // spatially smoothed so the ribbon flows instead of jittering.
      val rawWave = if (live) features.waveform else null
      for (i in 0 until WAVE_COUNT) {
        var target = 0f
        if (rawWave != null && rawWave.isNotEmpty()) {
          val start = i * rawWave.size / WAVE_COUNT
          val end = ((i + 1) * rawWave.size / WAVE_COUNT).coerceAtMost(rawWave.size)
          var sum = 0f
          for (j in start until end) sum += rawWave[j]
          val mean = if (end > start) sum / (end - start) else 0f
          target = (mean * 1.9f * features.volumeScale).coerceIn(-1f, 1f)
        }
        wave[i] += (target - wave[i]) * if (abs(target) > abs(wave[i])) 0.55f else 0.28f
      }
      for (i in 1 until WAVE_COUNT - 1) {
        wave[i] = wave[i] * 0.55f + (wave[i - 1] + wave[i + 1]) * 0.225f
      }

      // Motion time rides the music: quiet = slow drift, loud/beat = surge,
      // no capture = near-still. Touch adds a little life of its own.
      val drive =
        (if (live) 0.22f + 1.15f * localLevel + 0.9f * localBeat else 0.16f) +
          (touch?.strength ?: 0f) * 0.45f
      localPhase = (localPhase + dt * 0.9f * drive) % TAU
      localTime += dt * drive
      pool.step(
        style = style,
        dt = dt,
        time = localTime,
        level = (localLevel + (touch?.strength ?: 0f) * 0.15f).coerceAtMost(1.1f),
        beat = localBeat,
        bands = bands,
        touch = touch,
        drive = drive,
      )
      level = localLevel
      beat = localBeat
      bassLevel = localBass
      trebleLevel = localTreble
      phase = localPhase
      timeSeconds = localTime
      delay(if (lowEnd) 33L else 16L)
    }
  }

  // One reused frame object: the draw loop allocates nothing per frame.
  val frame = remember { PremiumFrame() }
  Canvas(modifier = modifier.fillMaxSize()) {
    if (size.minDimension <= 0f) return@Canvas
    // The pool simulates in min-dimension units centred on 0,0; tell it the
    // current aspect so shapes stay true on any viewport.
    pool.wRatio = size.width / size.minDimension
    pool.hRatio = size.height / size.minDimension
    frame.phase = phase
    frame.time = timeSeconds
    frame.level = (level + (touch?.strength ?: 0f) * 0.15f).coerceAtMost(1.1f)
    frame.beat = beat
    frame.bass = bassLevel
    frame.treble = trebleLevel
    frame.bands = bands
    frame.wave = wave
    frame.peaks = peaks
    frame.colors = colors
    frame.isLight = isLight
    frame.lowEnd = lowEnd
    frame.touch = touch
    frame.pool = pool
    frame.ribbonPath = ribbonPath
    frame.facetPath = facetPath
    when (style) {
      AudioVisualizerStyle.NeonRing -> drawNeonHorizon(frame)
      AudioVisualizerStyle.Blob -> drawMoltenMetaballs(frame)
      AudioVisualizerStyle.Galaxy -> drawSpiralGalaxy(frame)
      AudioVisualizerStyle.Aurora -> drawAuroraCurtains(frame)
      AudioVisualizerStyle.Spectrum -> drawPrismSpectrum(frame)
      AudioVisualizerStyle.Sakura -> drawSilkWaveform(frame)
      AudioVisualizerStyle.InkLines -> drawEmberRise(frame)
      AudioVisualizerStyle.Halftone -> drawPrismLattice(frame)
      AudioVisualizerStyle.Cuboid -> drawSakuraDrift(frame)
      AudioVisualizerStyle.MandalaBloom -> drawMandalaBloom(frame)
      AudioVisualizerStyle.JellyfishDrift -> drawJellyfishDrift(frame)
      AudioVisualizerStyle.PrismTunnel -> drawPrismTunnel(frame)
      AudioVisualizerStyle.CircuitPulse -> drawCircuitPulse(frame)
      AudioVisualizerStyle.HackerCodeRain -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.HackerGlitchCore -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.HackerFirewall -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.HackerBinaryStorm -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.HackerNeuralNet -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.AnimeSpiritFlame -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.AnimeStarlightIdol -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.AnimeMechaCore -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.AnimeKawaiiBubbles -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.AnimeDragonAura -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.MangaInkBurst -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.MangaSpeedLines -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.MangaPanelPop -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.MangaScreentoneWave -> drawThemedVisualizer(style, frame)
      AudioVisualizerStyle.MangaActionFrame -> drawThemedVisualizer(style, frame)
      // Particle/Orbital never reach here; the viewport dispatches them elsewhere.
      AudioVisualizerStyle.Particle, AudioVisualizerStyle.Orbital -> drawAuroraCurtains(frame)
    }
  }
}

private class PremiumFrame {
  var phase: Float = 0f
  var time: Float = 0f
  var level: Float = 0f
  var beat: Float = 0f
  var bass: Float = 0f
  var treble: Float = 0f
  var bands: FloatArray = FloatArray(0)
  var wave: FloatArray = FloatArray(0)
  var peaks: FloatArray = FloatArray(0)
  var colors: Array<Color> = emptyArray()
  var isLight: Boolean = false
  var lowEnd: Boolean = false
  var touch: VisualizerTouch? = null
  lateinit var pool: FlowPool
  lateinit var ribbonPath: Path
  lateinit var facetPath: Path

  // Scratch point buffers for smooth-curve paths (curtains, ink strokes).
  val scratchX = FloatArray(160)
  val scratchY = FloatArray(160)

  fun color(index: Int): Color = colors[index % colors.size]

  /** Three-stop palette gradient at a 0..1 position (primary -> secondary -> tertiary). */
  fun colorAt(fraction: Float): Color {
    val f = fraction.coerceIn(0f, 1f)
    return if (f <= 0.5f) {
      lerp(color(0), color(1), f * 2f)
    } else {
      lerp(color(1), color(2), (f - 0.5f) * 2f)
    }
  }

  /** Band value at a 0..1 position across the spectrum. */
  fun bandAt(fraction: Float): Float {
    if (bands.isEmpty()) return 0.3f
    val index = (fraction.coerceIn(0f, 1f) * (bands.size - 1)).toInt()
    return bands[index]
  }

  /** Smoothed waveform sample (-1..1) at a 0..1 position. */
  fun waveAt(fraction: Float): Float {
    if (wave.isEmpty()) return 0f
    val index = (fraction.coerceIn(0f, 1f) * (wave.size - 1)).toInt()
    return wave[index]
  }

  /** Peak-cap value at a 0..1 position across the spectrum. */
  fun peakAt(fraction: Float): Float {
    if (peaks.isEmpty()) return 0.3f
    val index = (fraction.coerceIn(0f, 1f) * (peaks.size - 1)).toInt()
    return peaks[index]
  }

  /** Gaussian falloff around the finger's x (0..1), for columns under the hand. */
  fun touchColumnBoost(fractionX: Float, width: Float = 0.16f): Float {
    val t = touch ?: return 0f
    if (t.strength <= 0.001f) return 0f
    val d = (fractionX - t.x) / width
    return exp(-d * d) * t.strength
  }
}

/**
 * Preallocated particle state shared by the nine styles. Coordinates are
 * min-dimension units centred on 0,0 (x right, y down). What a particle
 * *is* depends on the style — a rain drop, a petal, a metaball, a star —
 * and each style gives it completely different forces in [step]; there is
 * deliberately no shared swirl/gather touch any more.
 */
private class FlowPool(val count: Int) {
  val x = FloatArray(count)
  val y = FloatArray(count)
  val vx = FloatArray(count)
  val vy = FloatArray(count)
  val homeX = FloatArray(count)
  val homeY = FloatArray(count)
  val life = FloatArray(count)
  val maxLife = FloatArray(count)
  val sizeSeed = FloatArray(count)
  val seed = FloatArray(count)
  val bandPos = FloatArray(count)
  /** Petal/ink rotation and its speed; unused by the other styles. */
  val angle = FloatArray(count)
  val spin = FloatArray(count)

  var style: AudioVisualizerStyle? = null
  var wRatio = 1f
  var hRatio = 1f

  // Neon Horizon: grid scroll phase and the steered vanishing-point offset.
  var gridScroll = 0f
  var steerX = 0f

  // Prism Tunnel: flight phase (0..1 ring spacing) rushing toward the viewer.
  var tunnelScroll = 0f

  // Rain/petals: wind the finger's drag leaves behind, decaying after.
  var windX = 0f
  // Beat gust (petals lift, rain thickens), 1 at the hit, decaying.
  var gust = 0f

  // One expanding pulse (neon grid wave / aurora hem ripple / rain splash).
  var shockAge = 10f
  var shockX = 0f
  var shockPower = 0f

  // Prism Spectrum bar springs: plucking adds velocity, they ring down.
  val barSpring = FloatArray(BAND_COUNT)
  val barVel = FloatArray(BAND_COUNT)

  // Halftone ripple sources (x, y in pool units, age, power), ring of 4.
  val ripples = FloatArray(16) { if (it % 4 == 2) 10f else 0f }
  private var nextRipple = 0
  private var lastRippleTime = -1f
  private var lastRippleX = 0f
  private var lastRippleY = 0f

  // Silk Waveform finger trail (pool units + age), ring of 56.
  val inkX = FloatArray(56)
  val inkY = FloatArray(56)
  val inkAge = FloatArray(56) { 10f }
  private var inkHead = 0
  private var lastInkX = 0f
  private var lastInkY = 0f

  private var prevBeat = 0f
  private var lastBurstSerial = 0
  private val random = Random(0x4F4E4441)

  fun bandOf(i: Int, bands: FloatArray): Float {
    if (bands.isEmpty()) return 0.3f
    return bands[(bandPos[i].coerceIn(0f, 1f) * (bands.size - 1)).toInt()]
  }

  /** Hero metaballs are the first [HERO_BLOBS] particles of the Blob style. */
  fun isHero(i: Int): Boolean = i < HERO_BLOBS

  fun reset(newStyle: AudioVisualizerStyle) {
    style = newStyle
    shockAge = 10f
    prevBeat = 0f
    windX = 0f
    gust = 0f
    steerX = 0f
    tunnelScroll = 0f
    barSpring.fill(0f)
    barVel.fill(0f)
    for (r in 0 until 4) ripples[r * 4 + 2] = 10f
    inkAge.fill(10f)
    for (i in 0 until count) {
      seed[i] = random.nextFloat()
      sizeSeed[i] = 0.45f + random.nextFloat() * 1.25f
      bandPos[i] = random.nextFloat()
      angle[i] = random.nextFloat() * TAU
      spin[i] = (random.nextFloat() - 0.5f) * 2.4f
      respawn(i, newStyle, bands = null, initial = true)
      life[i] = maxLife[i] * (0.25f + 0.75f * random.nextFloat())
    }
  }

  private fun respawn(
    i: Int,
    forStyle: AudioVisualizerStyle,
    bands: FloatArray?,
    initial: Boolean,
  ) {
    val band = if (bands != null) bandOf(i, bands) else 0.35f + 0.4f * random.nextFloat()
    val spreadX = wRatio.coerceAtMost(1.5f)
    when (forStyle) {
      AudioVisualizerStyle.NeonRing -> {
        // Light streak on a perspective lane: born at the horizon, races
        // down and outward as it approaches the viewer.
        homeX[i] = (random.nextFloat() - 0.5f) * 2f // lane -1..1
        val horizon = -hRatio * 0.06f
        y[i] = if (initial) {
          horizon + random.nextFloat() * hRatio * 0.56f
        } else {
          horizon
        }
        x[i] = homeX[i] * (0.04f + (y[i] - horizon) * 0.85f) * spreadX
        vx[i] = 0f
        vy[i] = 0.10f + 0.25f * random.nextFloat()
        maxLife[i] = 4f + random.nextFloat() * 3f
      }
      AudioVisualizerStyle.Blob -> {
        if (isHero(i)) {
          homeX[i] = (random.nextFloat() - 0.5f) * 0.62f * spreadX
          homeY[i] = (random.nextFloat() - 0.5f) * 0.62f * hRatio.coerceAtMost(1.3f)
          x[i] = homeX[i]
          y[i] = homeY[i]
          vx[i] = 0f
          vy[i] = 0f
          maxLife[i] = 3600f // heroes persist; they wander, merge and split
        } else {
          // Small droplets bubbling up between the heroes.
          x[i] = (random.nextFloat() - 0.5f) * 0.85f * spreadX
          y[i] = if (initial) {
            (random.nextFloat() - 0.5f) * hRatio
          } else {
            hRatio * 0.52f
          }
          vx[i] = (random.nextFloat() - 0.5f) * 0.05f
          vy[i] = -(0.05f + 0.13f * random.nextFloat() + 0.08f * band)
          maxLife[i] = 4f + random.nextFloat() * 4f
        }
      }
      AudioVisualizerStyle.Galaxy -> {
        // Star on one of three spiral arms; it will stream inward along it.
        val arm = i % 3
        val r = if (initial) {
          0.05f + 0.46f * sqrt(random.nextFloat())
        } else {
          0.42f + 0.14f * random.nextFloat()
        }
        val a = arm * TAU / 3f + r * 4.6f + (random.nextFloat() - 0.5f) * 0.5f * (1f - r)
        x[i] = cos(a) * r
        y[i] = sin(a) * r * 0.84f
        val speed = orbitSpeed(r)
        vx[i] = -sin(a) * speed
        vy[i] = cos(a) * speed * 0.84f
        maxLife[i] = 10f + random.nextFloat() * 8f
      }
      AudioVisualizerStyle.Aurora -> {
        // Snow-like mote drifting down through the curtains.
        x[i] = (random.nextFloat() - 0.5f) * spreadX
        y[i] = if (initial) {
          (random.nextFloat() - 0.5f) * hRatio
        } else {
          -hRatio * 0.52f
        }
        vx[i] = 0f
        vy[i] = 0.03f + 0.06f * random.nextFloat()
        maxLife[i] = 7f + random.nextFloat() * 6f
      }
      AudioVisualizerStyle.Spectrum -> {
        // Spark thrown off a bar top.
        x[i] = (bandPos[i] - 0.5f) * 0.92f * spreadX
        y[i] = hRatio * (0.30f - 0.45f * band) +
          if (initial) random.nextFloat() * hRatio * 0.3f else 0f
        vx[i] = (random.nextFloat() - 0.5f) * 0.08f
        vy[i] = -(0.12f + 0.30f * band + 0.12f * random.nextFloat())
        maxLife[i] = 1.4f + random.nextFloat() * 1.4f
      }
      AudioVisualizerStyle.Sakura -> {
        // Silk mote: a spark of light drifting along the ribbons.
        x[i] = if (initial) {
          (random.nextFloat() - 0.5f) * spreadX
        } else {
          -spreadX * 0.54f
        }
        y[i] = (random.nextFloat() - 0.5f) * hRatio * 0.72f
        vx[i] = 0.06f + 0.16f * random.nextFloat() * (0.4f + band)
        vy[i] = (random.nextFloat() - 0.5f) * 0.05f
        maxLife[i] = 5f + random.nextFloat() * 5f
      }
      AudioVisualizerStyle.InkLines -> {
        // Ember: born in the glowing bed at the bottom, rises and cools.
        x[i] = (random.nextFloat() - 0.5f) * 1.02f * spreadX
        y[i] = if (initial) {
          (random.nextFloat() - 0.5f) * hRatio
        } else {
          hRatio * 0.50f
        }
        vx[i] = windX * 0.4f + (random.nextFloat() - 0.5f) * 0.04f
        vy[i] = -(0.10f + 0.22f * band + 0.14f * random.nextFloat())
        maxLife[i] = 3.5f + random.nextFloat() * 3.5f
      }
      AudioVisualizerStyle.Halftone -> {
        // Faint dust drifting sideways behind the dot matrix.
        x[i] = (random.nextFloat() - 0.5f) * spreadX
        y[i] = (random.nextFloat() - 0.5f) * hRatio
        vx[i] = 0.015f + 0.03f * random.nextFloat()
        vy[i] = (random.nextFloat() - 0.5f) * 0.012f
        maxLife[i] = 9f + random.nextFloat() * 7f
      }
      AudioVisualizerStyle.Cuboid -> {
        // Sakura petal: born at the branch (top), flutters down in layers.
        x[i] = (random.nextFloat() - 0.35f) * 1.05f * spreadX
        y[i] = if (initial) {
          (random.nextFloat() - 0.5f) * hRatio
        } else {
          -hRatio * 0.54f
        }
        vx[i] = (random.nextFloat() - 0.5f) * 0.05f
        vy[i] = 0.05f + 0.09f * seed[i] // deeper layers (seed) fall faster
        angle[i] = random.nextFloat() * TAU
        spin[i] = (random.nextFloat() - 0.5f) * 2.8f
        maxLife[i] = 9f + random.nextFloat() * 7f
      }

      AudioVisualizerStyle.MandalaBloom -> {
        // Pollen mote orbiting the mandala: homeY is its ring radius, homeX
        // the live radius (tap/beat push it out, a spring pulls it back).
        homeY[i] = 0.10f + 0.40f * sqrt(random.nextFloat())
        homeX[i] = homeY[i]
        angle[i] = random.nextFloat() * TAU
        spin[i] = (if (i % 2 == 0) 1f else -1f) * (0.25f + 0.55f * random.nextFloat())
        x[i] = cos(angle[i]) * homeX[i]
        y[i] = sin(angle[i]) * homeX[i]
        vx[i] = 0f
        vy[i] = 0f
        maxLife[i] = 3600f // pollen persists, orbiting its ring
      }
      AudioVisualizerStyle.JellyfishDrift -> {
        if (i < HERO_JELLIES) {
          // A jellyfish with a home patch of water it wanders around.
          homeX[i] = (random.nextFloat() - 0.5f) * 0.78f * spreadX
          homeY[i] = (random.nextFloat() - 0.5f) * 0.62f * hRatio.coerceAtMost(1.3f)
          x[i] = homeX[i]
          y[i] = homeY[i]
          vx[i] = 0f
          vy[i] = 0f
          maxLife[i] = 3600f // jellies persist; they pulse and drift
        } else {
          // Plankton mote sinking/rising slowly through the light shafts.
          x[i] = (random.nextFloat() - 0.5f) * spreadX
          y[i] = if (initial) {
            (random.nextFloat() - 0.5f) * hRatio
          } else {
            hRatio * 0.54f
          }
          vx[i] = (random.nextFloat() - 0.5f) * 0.02f
          vy[i] = -(0.015f + 0.045f * random.nextFloat())
          maxLife[i] = 8f + random.nextFloat() * 7f
        }
      }
      AudioVisualizerStyle.PrismTunnel -> {
        // Crystal shard flying down the tunnel: homeX is its depth (0 far,
        // 1 at the viewer), angle its lane around the vanishing point.
        homeX[i] = if (initial) random.nextFloat() else 0f
        angle[i] = random.nextFloat() * TAU
        spin[i] = (random.nextFloat() - 0.5f) * 3f
        val radius = 0.03f + 0.78f * homeX[i] * homeX[i]
        x[i] = cos(angle[i]) * radius
        y[i] = sin(angle[i]) * radius
        vx[i] = 0f
        vy[i] = 0f
        maxLife[i] = 3600f // depth wraps instead of dying
      }
      AudioVisualizerStyle.CircuitPulse -> {
        // Charge pulse racing along one trace lane: horizontal lanes run at
        // fixed rows, vertical lanes at fixed columns (homeX/homeY = lane).
        val horizontal = seed[i] < 0.55f
        val lane = ((random.nextInt(7) - 3) * 0.13f)
        val direction = if (random.nextBoolean()) 1f else -1f
        if (horizontal) {
          homeY[i] = lane * hRatio.coerceAtMost(1.25f)
          homeX[i] = 0f
          x[i] = (random.nextFloat() - 0.5f) * spreadX
          y[i] = homeY[i]
          vx[i] = direction * (0.10f + 0.22f * random.nextFloat())
          vy[i] = 0f
        } else {
          homeX[i] = lane * spreadX
          homeY[i] = 0f
          x[i] = homeX[i]
          y[i] = (random.nextFloat() - 0.5f) * hRatio
          vx[i] = 0f
          vy[i] = direction * (0.10f + 0.22f * random.nextFloat())
        }
        maxLife[i] = 3600f // pulses wrap around the board
      }
      else -> {
        x[i] = 0f
        y[i] = 0f
        vx[i] = 0f
        vy[i] = 0f
        maxLife[i] = 6f
      }
    }
    life[i] = maxLife[i]
  }

  private fun orbitSpeed(r: Float): Float = 0.20f / sqrt(r + 0.10f)

  private fun spawnRipple(px: Float, py: Float, power: Float) {
    val slot = nextRipple * 4
    ripples[slot] = px
    ripples[slot + 1] = py
    ripples[slot + 2] = 0f
    ripples[slot + 3] = power
    nextRipple = (nextRipple + 1) % 4
  }

  fun step(
    style: AudioVisualizerStyle,
    dt: Float,
    time: Float,
    level: Float,
    beat: Float,
    bands: FloatArray,
    touch: VisualizerTouch?,
    drive: Float = 1f,
  ) {
    if (this.style != style) reset(style)
    shockAge += dt
    gust *= exp(-dt * 1.6f)
    for (r in 0 until 4) {
      if (ripples[r * 4 + 2] < 10f) ripples[r * 4 + 2] += dt
    }
    for (s in inkAge.indices) {
      if (inkAge[s] < 10f) inkAge[s] += dt
    }

    val strength = touch?.strength ?: 0f
    val fingerX = ((touch?.x ?: 0.5f) - 0.5f) * wRatio
    val fingerY = ((touch?.y ?: 0.5f) - 0.5f) * hRatio
    val fingerVX = (touch?.velocityX ?: 0f) * wRatio
    val fingerVY = (touch?.velocityY ?: 0f) * hRatio

    // Wind: the drag leaves moving air behind for rain and petals.
    if (strength > 0.05f) {
      windX += (fingerVX * 0.55f - windX) * (1f - exp(-dt * 6f))
    } else {
      windX *= exp(-dt * 1.1f)
    }
    // Neon steering eases toward the finger's x and back to centre.
    val steerTarget = fingerX * 0.55f * strength
    steerX += (steerTarget - steerX) * (1f - exp(-dt * 4f))
    // The grid rushes faster with the music and a downward drag.
    if (style == AudioVisualizerStyle.NeonRing) {
      val rush = 0.08f + 0.85f * level + 0.65f * beat +
        (fingerVY * 0.35f * strength).coerceIn(-0.2f, 0.8f)
      gridScroll = (gridScroll + rush * dt) % 1f
    }
    // The tunnel flight surges with the music and a downward drag.
    if (style == AudioVisualizerStyle.PrismTunnel) {
      val flight = 0.035f + 0.16f * level + 0.30f * beat +
        (fingerVY * 0.10f * strength).coerceIn(-0.05f, 0.25f)
      tunnelScroll = (tunnelScroll + flight * dt) % 1f
    }

    // Prism Spectrum bar springs ring whether or not they are being plucked.
    for (b in 0 until BAND_COUNT) {
      barVel[b] += (-barSpring[b] * 90f - barVel[b] * 7f) * dt
      barSpring[b] = (barSpring[b] + barVel[b] * dt).coerceIn(-0.45f, 0.65f)
    }
    if (style == AudioVisualizerStyle.Spectrum && strength > 0.05f) {
      // Pluck: bars under the moving finger get kicked by its vertical speed.
      val fingerFrac = (touch?.x ?: 0.5f).coerceIn(0f, 1f)
      for (b in 0 until BAND_COUNT) {
        val d = (b.toFloat() / (BAND_COUNT - 1) - fingerFrac) / 0.07f
        val falloff = exp(-d * d) * strength
        if (falloff > 0.01f) barVel[b] += -fingerVY * falloff * dt * 9f
      }
    }

    // Prism Lattice: dragging leaves a trail of flip-wave sources.
    if (style == AudioVisualizerStyle.Halftone && strength > 0.4f) {
      val moved = abs(fingerX - lastRippleX) + abs(fingerY - lastRippleY)
      if (time - lastRippleTime > 0.16f && moved > 0.05f) {
        spawnRipple(fingerX, fingerY, 0.75f)
        lastRippleTime = time
        lastRippleX = fingerX
        lastRippleY = fingerY
      }
    }
    // Silk: the finger leaves a glowing trail through the ribbons.
    if (style == AudioVisualizerStyle.Sakura && strength > 0.4f) {
      val moved = abs(fingerX - lastInkX) + abs(fingerY - lastInkY)
      if (moved > 0.018f) {
        inkX[inkHead] = fingerX
        inkY[inkHead] = fingerY
        inkAge[inkHead] = 0f
        inkHead = (inkHead + 1) % inkX.size
        lastInkX = fingerX
        lastInkY = fingerY
      }
    }

    val beatHit = beat > 0.45f && prevBeat <= 0.38f
    prevBeat = beat
    var burstHit = false
    var burstX = 0f
    var burstY = 0f
    if (touch != null && touch.burstSerial != lastBurstSerial) {
      lastBurstSerial = touch.burstSerial
      burstHit = true
      burstX = (touch.burstX - 0.5f) * wRatio
      burstY = (touch.burstY - 0.5f) * hRatio
    }
    if (beatHit) {
      gust = (0.45f + 0.55f * beat).coerceAtMost(1f)
      when (style) {
        AudioVisualizerStyle.NeonRing, AudioVisualizerStyle.Aurora,
        AudioVisualizerStyle.Sakura, AudioVisualizerStyle.InkLines,
        AudioVisualizerStyle.Spectrum, AudioVisualizerStyle.MandalaBloom,
        AudioVisualizerStyle.PrismTunnel, AudioVisualizerStyle.CircuitPulse -> {
          // Pulse wave: down the neon grid / along the aurora hem / along
          // the silk / through the ember bed / across the spectrum floor /
          // out of the mandala / down the tunnel / from the centre chip.
          shockAge = 0f
          shockX = if (style == AudioVisualizerStyle.Sakura) -wRatio * 0.5f else 0f
          shockPower = 0.55f + 0.45f * beat
          if (style == AudioVisualizerStyle.Spectrum) {
            for (b in 0 until BAND_COUNT) {
              val frac = b.toFloat() / (BAND_COUNT - 1)
              // Bass slam: low bars jump hardest.
              barVel[b] += (1.9f - 1.3f * frac) * beat
            }
          }
        }
        AudioVisualizerStyle.Halftone -> spawnRipple(0f, 0f, 0.65f + 0.35f * beat)
        // Blob heroes pop, Galaxy stars surge, Sakura petals lift: handled
        // per-particle below via beatHit/gust.
        else -> Unit
      }
    }
    if (burstHit) {
      when (style) {
        AudioVisualizerStyle.NeonRing, AudioVisualizerStyle.Aurora,
        AudioVisualizerStyle.InkLines, AudioVisualizerStyle.Sakura,
        AudioVisualizerStyle.MandalaBloom, AudioVisualizerStyle.PrismTunnel,
        AudioVisualizerStyle.CircuitPulse -> {
          shockAge = 0f
          shockX = burstX
          shockPower = 1f
        }
        AudioVisualizerStyle.Halftone -> spawnRipple(burstX, burstY, 1f)
        AudioVisualizerStyle.Spectrum -> {
          val tapFrac = ((burstX / wRatio.coerceAtLeast(0.2f)) + 0.5f).coerceIn(0f, 1f)
          for (b in 0 until BAND_COUNT) {
            val d = (b.toFloat() / (BAND_COUNT - 1) - tapFrac) / 0.10f
            barVel[b] += exp(-d * d) * 2.4f
          }
        }
        else -> Unit
      }
    }

    val damping =
      when (style) {
        AudioVisualizerStyle.Blob -> 1.9f
        AudioVisualizerStyle.Sakura -> 1.1f // silk motes drift, light drag
        AudioVisualizerStyle.InkLines -> 0.9f // embers keep their heat
        AudioVisualizerStyle.Cuboid -> 1.15f // petals float, lots of air drag
        AudioVisualizerStyle.Galaxy -> 0.25f
        AudioVisualizerStyle.JellyfishDrift -> 1.35f // water drag, slow and floaty
        AudioVisualizerStyle.CircuitPulse -> 0.05f // pulses keep their speed
        else -> 0.7f
      }
    val dampFactor = exp(-damping * dt)

    for (i in 0 until count) {
      life[i] -= dt
      if (life[i] <= 0f) {
        respawn(i, style, bands, initial = false)
        continue
      }
      val band = bandOf(i, bands)
      var ax = 0f
      var ay = 0f

      when (style) {
        AudioVisualizerStyle.NeonRing -> {
          // Perspective rush: accelerate downward, lanes spread outward.
          ay += (0.18f + 1.25f * level + 0.8f * band + 0.7f * gust) * (0.4f + vy[i])
          vx[i] = homeX[i] * vy[i] * 0.85f * wRatio.coerceAtMost(1.5f)
          if (y[i] > hRatio * 0.56f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.Blob -> {
          if (isHero(i)) {
            // Wander around a home point; buoyancy fights gravity so blobs
            // rise and sink like a lava lamp, merging as they pass.
            val wanderX = homeX[i] + sin(time * 0.35f + seed[i] * TAU) * 0.10f
            val wanderY = homeY[i] + cos(time * 0.27f + seed[i] * TAU * 1.7f) * 0.12f *
              (0.7f + 0.6f * band)
            ax += (wanderX - x[i]) * 2.4f
            ay += (wanderY - y[i]) * 2.4f - 0.05f * sin(time * 0.5f + seed[i] * TAU)
            if (strength > 0.05f) {
              // The finger pulls nearby blobs with it (stretchy liquid).
              val dxF = fingerX - x[i]
              val dyF = fingerY - y[i]
              val distSq = dxF * dxF + dyF * dyF
              val pull = exp(-distSq / 0.10f) * strength
              ax += dxF * pull * 14f + fingerVX * pull * 3f
              ay += dyF * pull * 14f + fingerVY * pull * 3f
            }
            if (burstHit) {
              val dxB = x[i] - burstX
              val dyB = y[i] - burstY
              val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.03f)
              val push = exp(-distB * 2.2f) * 1.5f
              vx[i] += dxB / distB * push
              vy[i] += dyB / distB * push
            }
            if (beatHit) vy[i] -= 0.22f * beat * (0.4f + band)
          } else {
            ay -= (0.04f + 0.22f * band + 0.14f * level) * drive // droplets bubble up
            ax += sin(time * 1.6f + seed[i] * TAU + y[i] * 5f) * 0.08f
            if (y[i] < -hRatio * 0.56f) {
              respawn(i, style, bands, initial = false)
              continue
            }
          }
        }
        AudioVisualizerStyle.Galaxy -> {
          val dist = sqrt(x[i] * x[i] + (y[i] / 0.84f) * (y[i] / 0.84f))
            .coerceAtLeast(0.02f)
          val ux = x[i] / dist
          val uy = (y[i] / 0.84f) / dist
          val target = orbitSpeed(dist) *
            (0.38f + 0.95f * level + 0.45f * band + 0.55f * gust)
          // Steer toward arm-streaming velocity: tangential plus a steady
          // inward drift, so stars visibly flow down the arms to the core.
          ax += (-uy * target - ux * 0.045f * drive - vx[i]) * 1.6f
          ay += ((ux * target - uy * 0.045f * drive) * 0.84f - vy[i]) * 1.6f
          if (beatHit) {
            // Core flare throws a tangential surge down the arms.
            vx[i] += -uy * 0.16f * beat
            vy[i] += ux * 0.16f * beat * 0.84f
          }
          if (strength > 0.05f) {
            // Gravity well: the finger bends orbits toward itself.
            val dxF = fingerX - x[i]
            val dyF = fingerY - y[i]
            val distSq = dxF * dxF + dyF * dyF + 0.012f
            val pull = strength * 0.16f / distSq
            ax += dxF * pull
            ay += dyF * pull
          }
          if (burstHit) {
            // Slingshot: tangential kick around the tap point.
            val dxB = x[i] - burstX
            val dyB = y[i] - burstY
            val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.03f)
            val kick = exp(-distB * 2.4f) * 0.9f
            vx[i] += -dyB / distB * kick
            vy[i] += dxB / distB * kick
          }
          if (dist < 0.045f || dist > 0.66f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.Aurora -> {
          // Motes sink slowly, sway sideways, and part around the finger.
          ay += ((0.012f + 0.05f * seed[i]) * drive + 0.02f * gust - vy[i]) * 1.2f
          ax += sin(time * 0.9f + seed[i] * TAU + y[i] * 3f) * 0.03f +
            windX * 0.25f
          if (strength > 0.05f) {
            val dxF = x[i] - fingerX
            val dyF = y[i] - fingerY
            val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.03f) * strength
            ax += (if (dxF >= 0f) 1f else -1f) * falloff * 1.4f
          }
          if (y[i] > hRatio * 0.56f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.Spectrum -> {
          ay += 0.55f // sparks arc and fall back to the bars
          if (beatHit) vy[i] -= 0.34f * band * beat
          if (y[i] > hRatio * 0.42f && vy[i] > 0f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.Sakura -> {
          // Silk mote: streams right with the music, sways, and is drawn
          // toward the finger like light caught in the fabric.
          val streamSpeed = (0.05f + 0.30f * band + 0.22f * level + 0.25f * gust) * drive
          ax += (streamSpeed - vx[i]) * 1.8f
          ay += (sin(time * 1.7f + seed[i] * TAU + x[i] * 4f) * 0.05f * drive - vy[i]) * 1.5f
          if (strength > 0.05f) {
            val dxF = fingerX - x[i]
            val dyF = fingerY - y[i]
            val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.05f) * strength
            ax += dxF * falloff * 6f + fingerVX * falloff * 2.5f
            ay += dyF * falloff * 6f + fingerVY * falloff * 2.5f
          }
          if (burstHit) {
            val dxB = x[i] - burstX
            val dyB = y[i] - burstY
            val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.02f)
            val push = exp(-distB * 3f) * 1.1f
            vx[i] += dxB / distB * push
            vy[i] += dyB / distB * push
          }
          if (x[i] > wRatio * 0.58f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.InkLines -> {
          // Ember: rises faster the louder its band, flickers sideways,
          // beat stokes it upward; drag wind swirls it, finger stirs it.
          val riseSpeed = -(0.07f + 0.34f * band + 0.26f * level + 0.38f * gust) *
            (0.45f + 0.55f * drive)
          ay += (riseSpeed - vy[i]) * 2.2f
          ax += (sin(time * (2.2f + seed[i] * 2f) + seed[i] * TAU + y[i] * 6f) *
            0.06f * drive + windX * 0.7f - vx[i]) * 1.8f
          if (beatHit) vy[i] -= 0.20f * beat * (0.35f + band)
          if (strength > 0.05f) {
            val dxF = x[i] - fingerX
            val dyF = y[i] - fingerY
            val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.045f) * strength
            // Stirred air: embers swirl around the hand and follow it.
            ax += (-dyF * 3.2f + fingerVX * 3.5f) * falloff
            ay += (dxF * 3.2f + fingerVY * 3.5f) * falloff
          }
          if (burstHit) {
            val dxB = x[i] - burstX
            val dyB = y[i] - burstY
            val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.02f)
            val push = exp(-distB * 2.6f) * 1.2f
            vx[i] += dxB / distB * push
            vy[i] += dyB / distB * push - push * 0.45f
          }
          if (y[i] < -hRatio * 0.56f) {
            respawn(i, style, bands, initial = false)
            continue
          }
        }
        AudioVisualizerStyle.Halftone -> {
          ax += (0.03f - vx[i]) * 0.8f
          if (x[i] > wRatio * 0.56f) x[i] = -wRatio * 0.56f
        }
        AudioVisualizerStyle.Cuboid -> {
          // Petal flutter: terminal fall speed by depth layer, side-to-side
          // sway, rotation; wind and beat gusts lift and carry them.
          val fallSpeed = (0.055f + 0.10f * seed[i]) * (0.45f + 0.75f * level)
          ay += (fallSpeed - vy[i]) * 2.2f - gust * 0.30f * (0.4f + band)
          ax += (sin(time * (1.1f + seed[i]) + seed[i] * TAU + y[i] * 4f) * 0.10f +
            windX * (0.5f + 0.5f * seed[i]) - vx[i]) * 1.8f
          angle[i] += spin[i] * dt * (1f + gust * 1.6f + abs(windX) * 1.2f)
          if (strength > 0.05f) {
            // The hand stirs the air: nearby petals get carried by it.
            val dxF = x[i] - fingerX
            val dyF = y[i] - fingerY
            val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.06f) * strength
            ax += fingerVX * falloff * 5f - dyF * falloff * 2.2f
            ay += fingerVY * falloff * 5f + dxF * falloff * 2.2f
          }
          if (burstHit) {
            val dxB = x[i] - burstX
            val dyB = y[i] - burstY
            val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.02f)
            val push = exp(-distB * 2.6f) * 1.1f
            vx[i] += dxB / distB * push
            vy[i] += dyB / distB * push - push * 0.35f
            spin[i] += (random.nextFloat() - 0.5f) * push * 3f
          }
          if (y[i] > hRatio * 0.56f) {
            respawn(i, style, bands, initial = false)
            continue
          }
          if (x[i] < -wRatio * 0.60f) x[i] = wRatio * 0.60f
          if (x[i] > wRatio * 0.60f) x[i] = -wRatio * 0.60f
        }

        AudioVisualizerStyle.MandalaBloom -> {
          // Pollen orbits its ring (alternating directions per ring), the
          // ring breathing with its band and blooming out on the beat.
          angle[i] += spin[i] * dt * (0.35f + 1.15f * level + 0.8f * band + gust)
          // Radial spring: tap/beat shove the ring out, it settles back.
          if (burstHit) vx[i] += 0.55f * (0.4f + band)
          if (beatHit) vx[i] += 0.20f * beat * (0.4f + band)
          ax += -(homeX[i] - homeY[i]) * 9f - vx[i] * 2.4f
          homeX[i] = (homeX[i] + vx[i] * dt).coerceIn(0.04f, 0.62f)
          val breathe = 1f + 0.05f * sin(time * 1.8f + seed[i] * TAU) +
            0.10f * band + 0.08f * gust
          var px = cos(angle[i]) * homeX[i] * breathe
          var py = sin(angle[i]) * homeX[i] * breathe
          if (strength > 0.05f) {
            // The finger parts the pollen like a hand through petals.
            val dxF = px - fingerX
            val dyF = py - fingerY
            val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.035f) * strength
            px += dxF * falloff * 0.55f + fingerVX * falloff * 0.10f
            py += dyF * falloff * 0.55f + fingerVY * falloff * 0.10f
          }
          x[i] = px
          y[i] = py
          vy[i] = 0f
        }
        AudioVisualizerStyle.JellyfishDrift -> {
          if (isJelly(i)) {
            // Wander its home patch; each bell contraction (beat) propels
            // it upward, then it sinks back slowly — real jellyfish motion.
            val wanderX = homeX[i] + sin(time * 0.22f + seed[i] * TAU) * 0.09f
            val wanderY = homeY[i] + cos(time * 0.17f + seed[i] * TAU * 1.6f) * 0.08f
            ax += (wanderX - x[i]) * 1.5f
            ay += (wanderY - y[i]) * 1.5f + 0.018f // gentle sink between pulses
            if (beatHit) vy[i] -= (0.10f + 0.20f * beat) * (0.45f + band)
            if (strength > 0.05f) {
              // Drag is a current: nearby jellies are carried with the hand.
              val dxF = x[i] - fingerX
              val dyF = y[i] - fingerY
              val falloff = exp(-(dxF * dxF + dyF * dyF) / 0.09f) * strength
              ax += fingerVX * falloff * 3.2f
              ay += fingerVY * falloff * 3.2f
            }
            if (burstHit) {
              // Startled: scatter away from the tap with a hard pulse.
              val dxB = x[i] - burstX
              val dyB = y[i] - burstY
              val distB = sqrt(dxB * dxB + dyB * dyB).coerceAtLeast(0.03f)
              val push = exp(-distB * 2.0f) * 0.85f
              vx[i] += dxB / distB * push
              vy[i] += dyB / distB * push - push * 0.55f
            }
          } else {
            // Plankton rises through the shafts, swaying, stirred by drag.
            ay += (-(0.02f + 0.07f * band + 0.05f * level) * drive - vy[i]) * 1.4f
            ax += (sin(time * 0.8f + seed[i] * TAU + y[i] * 4f) * 0.025f +
              windX * 0.35f - vx[i]) * 1.2f
            if (y[i] < -hRatio * 0.56f) {
              respawn(i, style, bands, initial = false)
              continue
            }
          }
        }
        AudioVisualizerStyle.PrismTunnel -> {
          // Shards stream from the vanishing point toward the viewer,
          // faster on the beat; depth wraps back to the far end.
          homeX[i] += dt * (0.055f + 0.20f * level + 0.34f * gust + 0.16f * band) *
            (0.5f + 0.5f * drive)
          if (homeX[i] > 1f) {
            homeX[i] -= 1f
            angle[i] = random.nextFloat() * TAU
          }
          angle[i] += spin[i] * dt * 0.22f
          val radius = 0.03f + 0.80f * homeX[i] * homeX[i]
          x[i] = cos(angle[i]) * radius
          y[i] = sin(angle[i]) * radius
          vx[i] = 0f
          vy[i] = 0f
        }
        AudioVisualizerStyle.CircuitPulse -> {
          // Pulses race along their lane, surging on the beat; the finger
          // charges nearby pulses faster, a tap overcharges them outward.
          val surge = 1f + 1.5f * gust + 0.7f * level
          if (seed[i] < 0.55f) {
            vx[i] = (if (vx[i] >= 0f) 1f else -1f) *
              (0.10f + 0.20f * sizeSeed[i] * 0.5f + 0.16f * band) * surge
            vy[i] = 0f
            y[i] = homeY[i]
            if (x[i] > wRatio * 0.58f) x[i] = -wRatio * 0.58f
            if (x[i] < -wRatio * 0.58f) x[i] = wRatio * 0.58f
          } else {
            vy[i] = (if (vy[i] >= 0f) 1f else -1f) *
              (0.10f + 0.20f * sizeSeed[i] * 0.5f + 0.16f * band) * surge
            vx[i] = 0f
            x[i] = homeX[i]
            if (y[i] > hRatio * 0.58f) y[i] = -hRatio * 0.58f
            if (y[i] < -hRatio * 0.58f) y[i] = hRatio * 0.58f
          }
          if (strength > 0.05f) {
            val dxF = x[i] - fingerX
            val dyF = y[i] - fingerY
            val charge = exp(-(dxF * dxF + dyF * dyF) / 0.05f) * strength
            vx[i] *= 1f + charge * 1.6f
            vy[i] *= 1f + charge * 1.6f
          }
          if (burstHit) {
            val dxB = x[i] - burstX
            val dyB = y[i] - burstY
            val boost = exp(-(dxB * dxB + dyB * dyB) / 0.06f)
            vx[i] *= 1f + boost * 2.2f
            vy[i] *= 1f + boost * 2.2f
          }
        }
        else -> Unit
      }

      vx[i] = (vx[i] + ax * dt) * dampFactor
      vy[i] = (vy[i] + ay * dt) * dampFactor
      val speedSq = vx[i] * vx[i] + vy[i] * vy[i]
      if (speedSq > 7.3f) {
        val scale = 2.7f / sqrt(speedSq)
        vx[i] *= scale
        vy[i] *= scale
      }
      x[i] += vx[i] * dt
      y[i] += vy[i] * dt
      // Soft walls only where the scene is a container (metaballs, galaxy).
      if (style == AudioVisualizerStyle.Blob || style == AudioVisualizerStyle.Galaxy) {
        val wallX = wRatio * 0.56f
        val wallY = hRatio * 0.56f
        if (x[i] < -wallX) { x[i] = -wallX; vx[i] = abs(vx[i]) * 0.6f }
        if (x[i] > wallX) { x[i] = wallX; vx[i] = -abs(vx[i]) * 0.6f }
        if (y[i] < -wallY) { y[i] = -wallY; vy[i] = abs(vy[i]) * 0.6f }
        if (y[i] > wallY) { y[i] = wallY; vy[i] = -abs(vy[i]) * 0.6f }
      }
    }
  }

  companion object {
    const val HERO_BLOBS = 14
    const val HERO_JELLIES = 7
  }

  /** Hero jellyfish are the first [HERO_JELLIES] particles of JellyfishDrift. */
  fun isJelly(i: Int): Boolean = i < HERO_JELLIES
}

/** Soft radial glow (gradient brush, no blur) centred on [center]. */
private fun DrawScope.drawGradientGlow(
  frame: PremiumFrame,
  center: Offset,
  radius: Float,
  strength: Float = 1f,
) {
  if (radius <= 0f) return
  drawCircle(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            frame.color(1).copy(alpha = (if (frame.isLight) 0.20f else 0.30f) * strength),
            frame.color(0).copy(alpha = (if (frame.isLight) 0.10f else 0.16f) * strength),
            Color.Transparent,
          ),
        center = center,
        radius = radius,
      ),
    radius = radius,
    center = center,
  )
}

/** Gentle edge vignette so the scene sits in depth instead of flat on the backdrop. */
private fun DrawScope.drawVignette(frame: PremiumFrame) {
  val center = Offset(size.width / 2f, size.height / 2f)
  val radius = size.maxDimension * 0.72f
  drawRect(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            Color.Transparent,
            Color.Transparent,
            (if (frame.isLight) Color.White else Color.Black).copy(alpha = 0.20f),
          ),
        center = center,
        radius = radius,
      ),
  )
}

/** Catmull-Rom smooth curve through the first [count] scratch points. */
private fun smoothPath(
  path: Path,
  xs: FloatArray,
  ys: FloatArray,
  count: Int,
  closed: Boolean,
) {
  path.reset()
  if (count < 2) return
  path.moveTo(xs[0], ys[0])
  val segments = if (closed) count else count - 1
  for (i in 0 until segments) {
    val i0 = if (closed) (i - 1 + count) % count else maxOf(i - 1, 0)
    val i1 = i % count
    val i2 = (i + 1) % count
    val i3 = if (closed) (i + 2) % count else minOf(i + 2, count - 1)
    val c1x = xs[i1] + (xs[i2] - xs[i0]) / 6f
    val c1y = ys[i1] + (ys[i2] - ys[i0]) / 6f
    val c2x = xs[i2] - (xs[i3] - xs[i1]) / 6f
    val c2y = ys[i2] - (ys[i3] - ys[i1]) / 6f
    path.cubicTo(c1x, c1y, c2x, c2y, xs[i2], ys[i2])
  }
  if (closed) path.close()
}

/** Pool-units point -> pixels. */
private fun DrawScope.poolPoint(px: Float, py: Float): Offset =
  Offset(size.width / 2f + px * size.minDimension, size.height / 2f + py * size.minDimension)

/**
 * Neon Horizon: synthwave drive. A sliced sun over a spectrum mountain
 * silhouette, a perspective grid rushing toward the viewer, light streaks
 * flying past. Drag steers the vanishing point; a downward drag speeds
 * the rush; beat/tap sends a bright pulse wave down the grid.
 */
private fun DrawScope.drawNeonHorizon(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val horizonY = size.height * 0.44f
  val vanishX = size.width / 2f + pool.steerX * minDim

  drawGradientGlow(
    frame,
    Offset(vanishX, horizonY),
    minDim * 0.62f,
    strength = 0.55f + 0.85f * frame.level + 0.55f * frame.beat,
  )

  // Sliced sun: horizontal bars, gaps widening toward the bottom.
  val sunCenter = Offset(vanishX, horizonY - minDim * 0.10f)
  val sunRadius = minDim * (0.225f + 0.030f * frame.level + 0.055f * frame.beat)
  val slices = if (frame.lowEnd) 9 else 13
  for (s in 0 until slices) {
    val t = s.toFloat() / (slices - 1) // 0 top .. 1 bottom
    val sliceY = sunCenter.y - sunRadius + t * sunRadius * 2f
    val dy = (sliceY - sunCenter.y) / sunRadius
    val chord = sunRadius * sqrt((1f - dy * dy).coerceAtLeast(0f))
    if (chord < 2f) continue
    val barH = (sunRadius * 2f / slices) * (1f - t * 0.55f)
    drawRoundRect(
      brush =
        Brush.horizontalGradient(
          colors = listOf(frame.color(2), frame.color(1), frame.color(0)),
          startX = sunCenter.x - chord,
          endX = sunCenter.x + chord,
        ),
      topLeft = Offset(sunCenter.x - chord, sliceY - barH / 2f),
      size = Size(chord * 2f, barH),
      cornerRadius = CornerRadius(barH / 2f, barH / 2f),
      alpha = 0.92f,
    )
  }

  // Spectrum mountains on the horizon.
  val peaks = if (frame.lowEnd) 24 else 36
  val mountain = frame.facetPath
  mountain.reset()
  mountain.moveTo(-4f, horizonY)
  for (p in 0..peaks) {
    val fraction = p.toFloat() / peaks
    val amp = frame.bandAt(fraction)
    val ridge = abs(sin(p * 2.39f)) * 0.55f + amp * 0.75f
    mountain.lineTo(
      fraction * size.width,
      horizonY - ridge * minDim * 0.15f * (0.35f + 0.85f * frame.level + 0.35f * frame.beat),
    )
  }
  mountain.lineTo(size.width + 4f, horizonY)
  mountain.close()
  drawPath(
    mountain,
    color = lerp(frame.color(2), Color.Black, if (frame.isLight) 0.15f else 0.45f),
    alpha = 0.85f,
  )
  drawLine(
    color = lerp(frame.color(1), Color.White, 0.5f),
    start = Offset(0f, horizonY),
    end = Offset(size.width, horizonY),
    strokeWidth = (minDim * 0.006f).coerceAtLeast(1.6f),
    alpha = 0.9f,
  )

  // Grid floor: verticals converge on the vanishing point, horizontals
  // rush toward the viewer with perspective spacing.
  val floorH = size.height - horizonY
  val verticals = if (frame.lowEnd) 13 else 19
  for (v in 0 until verticals) {
    val t = v.toFloat() / (verticals - 1) - 0.5f
    drawLine(
      color = frame.colorAt(abs(t) * 2f),
      start = Offset(vanishX + t * minDim * 0.10f, horizonY),
      end = Offset(vanishX + t * size.width * 2.1f, size.height),
      strokeWidth = (minDim * 0.004f).coerceAtLeast(1.1f),
      alpha = (0.30f + 0.45f * frame.level + 0.25f * frame.beat).coerceAtMost(1f),
    )
  }
  val rows = if (frame.lowEnd) 10 else 14
  val pulseProgress =
    if (pool.shockAge < 0.9f) (pool.shockAge / 0.9f).coerceIn(0f, 1f) else -1f
  for (r in 0 until rows) {
    val progress = ((r.toFloat() / rows) + pool.gridScroll) % 1f
    val y = horizonY + progress * progress * floorH
    val nearPulse =
      if (pulseProgress >= 0f) {
        exp(-abs(progress - pulseProgress) * 9f) * pool.shockPower
      } else {
        0f
      }
    drawLine(
      color = lerp(frame.colorAt(progress), Color.White, nearPulse * 0.7f),
      start = Offset(0f, y),
      end = Offset(size.width, y),
      strokeWidth = (minDim * (0.002f + 0.008f * progress) * (1f + nearPulse)).coerceAtLeast(1f),
      alpha = (0.18f + 0.72f * progress + nearPulse * 0.4f).coerceAtMost(1f),
    )
  }

  // Light streaks flying past the viewer.
  val cx = size.width / 2f
  val cy = size.height / 2f
  for (i in 0 until pool.count) {
    val headX = cx + pool.x[i] * minDim
    val headY = cy + pool.y[i] * minDim
    val tailX = headX - pool.vx[i] * 0.10f * minDim
    val tailY = headY - pool.vy[i] * 0.10f * minDim
    val depth = ((headY - horizonY) / floorH).coerceIn(0f, 1f)
    drawLine(
      color = frame.colorAt(pool.bandPos[i]),
      start = Offset(tailX, tailY),
      end = Offset(headX, headY),
      strokeWidth = (minDim * 0.0035f * pool.sizeSeed[i] * (0.3f + depth)).coerceAtLeast(1f),
      cap = StrokeCap.Round,
      alpha = ((0.08f + 0.82f * depth) * (0.45f + 0.55f * frame.level + 0.35f * frame.beat))
        .coerceAtMost(1f),
    )
    if (depth > 0.55f) {
      drawCircle(
        color = Color.White,
        radius = (minDim * 0.004f * pool.sizeSeed[i]).coerceAtLeast(1f),
        center = Offset(headX, headY),
        alpha = depth * 0.9f,
      )
    }
  }
  drawVignette(frame)
}

/**
 * Molten Metaballs: glossy lava blobs wandering, rising and sinking,
 * liquid bridges stretching between them as they merge and split.
 * Drag pulls the nearest blobs along; tap splashes them apart.
 */
private fun DrawScope.drawMoltenMetaballs(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val heroes = FlowPool.HERO_BLOBS

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, size.height / 2f),
    minDim * 0.60f,
    strength = 0.5f + 0.8f * frame.level + 0.5f * frame.beat,
  )

  fun heroRadius(i: Int): Float =
    minDim * (0.055f + 0.045f * pool.seed[i]) *
      (0.82f + 0.38f * frame.bandAt(pool.bandPos[i]) + 0.22f * frame.beat)

  // Liquid bridges first: thick round strokes between near heroes are what
  // sells the merge/split metaball illusion without any blur.
  for (a in 0 until heroes) {
    val pa = poolPoint(pool.x[a], pool.y[a])
    for (b in a + 1 until heroes) {
      val dx = pool.x[b] - pool.x[a]
      val dy = pool.y[b] - pool.y[a]
      val dist = sqrt(dx * dx + dy * dy)
      val reach = 0.30f
      if (dist >= reach || dist < 0.001f) continue
      val closeness = 1f - dist / reach
      val pb = poolPoint(pool.x[b], pool.y[b])
      drawLine(
        color = lerp(frame.colorAt(pool.bandPos[a]), frame.colorAt(pool.bandPos[b]), 0.5f),
        start = pa,
        end = pb,
        strokeWidth = min(heroRadius(a), heroRadius(b)) * 1.5f * closeness,
        cap = StrokeCap.Round,
        alpha = ((0.55f * closeness + 0.15f) * (0.6f + 0.5f * frame.level + 0.3f * frame.beat))
          .coerceAtMost(1f),
      )
    }
  }

  // Hero blobs: glossy gradient body + specular highlight.
  for (i in 0 until heroes) {
    val center = poolPoint(pool.x[i], pool.y[i])
    val radius = heroRadius(i)
    val base = frame.colorAt(pool.bandPos[i])
    drawCircle(
      brush =
        Brush.radialGradient(
          colors =
            listOf(
              lerp(base, Color.White, 0.65f),
              base,
              lerp(base, Color.Black, if (frame.isLight) 0.05f else 0.32f),
            ),
          center = Offset(center.x - radius * 0.38f, center.y - radius * 0.42f),
          radius = radius * 1.55f,
        ),
      radius = radius,
      center = center,
      alpha = 0.96f,
    )
    drawOval(
      color = Color.White,
      topLeft = Offset(center.x - radius * 0.52f, center.y - radius * 0.62f),
      size = Size(radius * 0.42f, radius * 0.26f),
      alpha = if (frame.isLight) 0.45f else 0.62f,
    )
  }

  // Droplets bubbling up between the heroes.
  for (i in heroes until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val center = poolPoint(pool.x[i], pool.y[i])
    val radius = (minDim * 0.006f * pool.sizeSeed[i] * (0.6f + 0.7f * band))
      .coerceAtLeast(1.1f)
    drawCircle(
      color = frame.colorAt(pool.bandPos[i]),
      radius = radius,
      center = center,
      alpha = 0.18f + 0.72f * band,
    )
    if (pool.sizeSeed[i] > 1.15f) {
      drawCircle(
        color = Color.White,
        radius = radius * 0.4f,
        center = Offset(center.x - radius * 0.3f, center.y - radius * 0.3f),
        alpha = 0.7f,
      )
    }
  }
  drawVignette(frame)
}

/**
 * Spiral Galaxy: stars stream inward along three arms with differential
 * rotation, drawn as short streaks along their motion. The finger is a
 * gravity well; tap slingshots nearby stars tangentially.
 */
private fun DrawScope.drawSpiralGalaxy(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val center = Offset(size.width / 2f, size.height / 2f)

  // Nebula washes behind the arms.
  for (layer in 0..2) {
    val drift = frame.phase * (0.08f + 0.04f * layer) + layer * 2.1f
    val nebulaCenter =
      Offset(
        center.x + cos(drift) * minDim * 0.16f,
        center.y + sin(drift * 1.3f) * minDim * 0.12f,
      )
    val nebulaRadius = minDim * (0.52f - 0.08f * layer) * (1f + 0.12f * frame.level)
    drawCircle(
      brush =
        Brush.radialGradient(
          colors =
            listOf(
              frame.color(layer).copy(alpha = (if (frame.isLight) 0.10f else 0.18f) + 0.16f * frame.level + 0.08f * frame.beat),
              frame.color(layer).copy(alpha = 0.04f),
              Color.Transparent,
            ),
          center = nebulaCenter,
          radius = nebulaRadius,
        ),
      radius = nebulaRadius,
      center = nebulaCenter,
    )
  }

  // Glowing arm ribbons under the stars: three spiral strokes whose
  // brightness rides the level, so the arms themselves breathe.
  for (arm in 0..2) {
    val points = if (frame.lowEnd) 26 else 40
    for (pt in 0 until points) {
      val r = 0.04f + 0.48f * pt / (points - 1)
      val a = arm * TAU / 3f + r * 4.6f + frame.phase * 0.35f
      frame.scratchX[pt] = center.x + cos(a) * r * minDim
      frame.scratchY[pt] = center.y + sin(a) * r * 0.84f * minDim
    }
    smoothPath(frame.ribbonPath, frame.scratchX, frame.scratchY, points, closed = false)
    drawPath(
      frame.ribbonPath,
      color = frame.color(arm),
      alpha = 0.05f + 0.16f * frame.level + 0.10f * frame.beat,
      style = Stroke(width = minDim * 0.055f, cap = StrokeCap.Round),
    )
    drawPath(
      frame.ribbonPath,
      color = lerp(frame.color(arm), Color.White, 0.45f),
      alpha = 0.04f + 0.13f * frame.level + 0.12f * frame.beat,
      style = Stroke(width = minDim * 0.016f, cap = StrokeCap.Round),
    )
  }

  // Stars as motion streaks (tail opposite velocity), white-hot heads.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val headX = center.x + pool.x[i] * minDim
    val headY = center.y + pool.y[i] * minDim
    val tailX = headX - pool.vx[i] * 0.11f * minDim
    val tailY = headY - pool.vy[i] * 0.11f * minDim
    val radius = (minDim * 0.0055f * pool.sizeSeed[i] *
      (0.45f + 0.85f * band + 0.35f * frame.beat)).coerceAtLeast(0.9f)
    val starColor = frame.colorAt(pool.bandPos[i])
    drawLine(
      color = starColor,
      start = Offset(tailX, tailY),
      end = Offset(headX, headY),
      strokeWidth = radius * 1.5f,
      cap = StrokeCap.Round,
      alpha = 0.14f + 0.68f * band,
    )
    drawCircle(
      color = if (pool.sizeSeed[i] > 1.05f) Color.White else starColor,
      radius = radius,
      center = Offset(headX, headY),
      alpha = 0.35f + 0.65f * band,
    )
  }

  // Blazing core the arms feed into.
  drawGradientGlow(frame, center, minDim * (0.26f + 0.10f * frame.beat), strength = 0.55f + 0.7f * frame.level + 1.0f * frame.beat)
  drawCircle(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            Color.White,
            lerp(frame.color(1), Color.White, 0.45f),
            frame.color(0).copy(alpha = 0f),
          ),
        center = center,
        radius = minDim * (0.085f + 0.025f * frame.level + 0.065f * frame.beat),
      ),
    radius = minDim * (0.085f + 0.025f * frame.level + 0.065f * frame.beat),
    center = center,
  )
  drawVignette(frame)
}

/**
 * Aurora Curtains: translucent light curtains hanging from the top of the
 * frame, waves travelling sideways along the hem, vertical rays inside,
 * motes sinking through. Drag sweeps a dip along the curtain; beat/tap
 * sends a ripple travelling along the hem.
 */
private fun DrawScope.drawAuroraCurtains(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val touch = frame.touch
  val rippleProgress =
    if (pool.shockAge < 1.1f) (pool.shockAge / 1.1f).coerceIn(0f, 1f) else -1f

  // Stars above/behind the curtains.
  val stars = if (frame.lowEnd) 18 else 34
  for (i in 0 until stars) {
    val seed = i * 0.618f
    val twinkle = 0.5f + 0.5f * sin(frame.phase * 2f + i * 2.7f)
    drawCircle(
      color = Color.White,
      radius = 0.9f + (i % 3) * 0.6f,
      center =
        Offset(
          ((seed * 9.17f) % 1f) * size.width,
          ((seed * 5.43f) % 1f) * size.height * 0.55f,
        ),
      alpha = (if (frame.isLight) 0.22f else 0.45f) * twinkle,
    )
  }
  drawGradientGlow(
    frame,
    Offset(size.width / 2f, size.height * 0.16f),
    minDim * 0.58f,
    strength = 0.45f + 0.85f * frame.level + 0.5f * frame.beat,
  )

  // Hem height (pixels) at a 0..1 x for a curtain layer: travelling wave +
  // spectrum lift + the finger's dip + the travelling beat/tap ripple.
  fun hemY(fraction: Float, layer: Int): Float {
    val base = size.height * (0.40f + 0.13f * layer)
    val waveAmp = 0.45f + 0.85f * frame.level + 0.45f * frame.beat
    val wave =
      sin(fraction * TAU * (1.3f + 0.35f * layer) - frame.time * (0.9f - 0.18f * layer) +
        layer * 1.9f) * size.height * 0.055f * waveAmp +
        sin(fraction * TAU * 3.1f + frame.time * 1.4f + layer) * size.height * 0.022f * waveAmp
    val spectrum = (frame.bandAt(fraction) - 0.30f) * size.height * 0.26f *
      (0.55f + 0.3f * layer)
    val fingerDip = frame.touchColumnBoost(fraction, width = 0.14f) * size.height * 0.13f
    var ripple = 0f
    if (rippleProgress >= 0f) {
      val sourceFrac = (pool.shockX / pool.wRatio.coerceAtLeast(0.2f)) + 0.5f
      val travelled = abs(fraction - sourceFrac)
      ripple = sin(travelled * 26f - rippleProgress * 12f) *
        exp(-travelled * 3.2f) * (1f - rippleProgress) *
        size.height * 0.05f * pool.shockPower
    }
    val sway = pool.windX * size.width * 0.03f * (fraction - 0.5f)
    return base + wave + spectrum + fingerDip + ripple + sway
  }

  val segments = if (frame.lowEnd) 36 else 54
  for (layer in 2 downTo 0) {
    val layerColor = frame.color(layer)
    for (s in 0..segments) {
      val fraction = s.toFloat() / segments
      frame.scratchX[s] = fraction * size.width
      frame.scratchY[s] = hemY(fraction, layer)
    }
    // Filled curtain from above the top edge down to the hem.
    val curtain = frame.ribbonPath
    curtain.reset()
    curtain.moveTo(-4f, -4f)
    curtain.lineTo(size.width + 4f, -4f)
    curtain.lineTo(size.width + 4f, frame.scratchY[segments])
    for (s in segments downTo 0) {
      curtain.lineTo(frame.scratchX[s], frame.scratchY[s])
    }
    curtain.close()
    drawPath(
      curtain,
      brush =
        Brush.verticalGradient(
          colors =
            listOf(
              layerColor.copy(alpha = 0.04f),
              lerp(layerColor, Color.White, 0.25f).copy(
                alpha = 0.16f + 0.38f * frame.level + 0.16f * frame.beat,
              ),
              layerColor.copy(alpha = 0.24f + 0.42f * frame.level + 0.18f * frame.beat),
              Color.Transparent,
            ),
          startY = 0f,
          endY = size.height * (0.62f + 0.13f * layer),
        ),
    )
    // Bright hem line.
    smoothPath(frame.ribbonPath, frame.scratchX, frame.scratchY, segments + 1, closed = false)
    drawPath(
      frame.ribbonPath,
      color = lerp(layerColor, Color.White, 0.55f),
      alpha = (0.35f + 0.50f * frame.level + 0.25f * frame.beat).coerceAtMost(1f),
      style = Stroke(
        width = (minDim * 0.005f).coerceAtLeast(1.4f),
        cap = StrokeCap.Round,
      ),
    )
    // Vertical rays inside the front curtain only (cost + clarity).
    if (layer == 0) {
      val rays = if (frame.lowEnd) 36 else 60
      for (r in 0 until rays) {
        val fraction = r.toFloat() / (rays - 1)
        val amp = frame.bandAt(fraction)
        val x = fraction * size.width +
          sin(frame.time * 0.8f + r * 1.7f) * minDim * 0.006f
        val bottom = hemY(fraction, layer)
        drawLine(
          color = lerp(layerColor, Color.White, 0.35f),
          start = Offset(x, size.height * 0.04f),
          end = Offset(x, bottom),
          strokeWidth = (minDim * 0.0035f).coerceAtLeast(1f),
          cap = StrokeCap.Round,
          alpha = (0.02f + 0.48f * amp) * (0.45f + 0.75f * frame.level + 0.3f * frame.beat),
        )
      }
    }
  }

  // Motes sinking through the light.
  for (i in 0 until pool.count) {
    val center = poolPoint(pool.x[i], pool.y[i])
    val radius = (minDim * 0.004f * pool.sizeSeed[i]).coerceAtLeast(0.9f)
    drawCircle(
      color = lerp(frame.colorAt(pool.bandPos[i]), Color.White, 0.5f),
      radius = radius,
      center = center,
      alpha = 0.12f + 0.68f * frame.bandAt(pool.bandPos[i]),
    )
  }
  if (touch != null && touch.strength > 0.05f) {
    drawGradientGlow(
      frame,
      Offset(touch.x * size.width, touch.y * size.height),
      minDim * 0.22f,
      strength = touch.strength,
    )
  }
  drawVignette(frame)
}

/**
 * Prism Spectrum: glossy spectrum bars with falling peak caps, a floor
 * reflection and sparks off the bar tops. Dragging across plucks the bars
 * like strings (they ring on springs); the beat is a bass slam.
 */
private fun DrawScope.drawPrismSpectrum(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val bars = if (frame.lowEnd) 26 else 40
  val baseY = size.height * 0.80f
  val maxBarH = size.height * 0.60f
  val slot = size.width / bars
  val barW = slot * 0.62f

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, baseY - maxBarH * 0.35f),
    minDim * 0.58f,
    strength = 0.45f + 0.8f * frame.level + 0.6f * frame.beat,
  )

  for (b in 0 until bars) {
    val fraction = if (bars == 1) 0.5f else b.toFloat() / (bars - 1)
    val bandIndex = (fraction * (BAND_COUNT - 1)).toInt()
    val amp = (0.03f + 0.95f * frame.bandAt(fraction) + pool.barSpring[bandIndex])
      .coerceIn(0.03f, 1.15f)
    val barH = amp * maxBarH
    val left = slot * b + (slot - barW) / 2f
    val top = baseY - barH
    val base = frame.colorAt(fraction)
    val corner = CornerRadius(barW * 0.32f, barW * 0.32f)
    // Reflection below the floor line, fading out.
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors = listOf(base.copy(alpha = 0.34f), Color.Transparent),
          startY = baseY,
          endY = baseY + barH * 0.38f,
        ),
      topLeft = Offset(left, baseY + 3f),
      size = Size(barW, barH * 0.38f),
      cornerRadius = corner,
    )
    // Bar body: bright head fading to a deeper foot.
    drawRoundRect(
      brush =
        Brush.verticalGradient(
          colors =
            listOf(
              lerp(base, Color.White, 0.55f),
              base,
              lerp(base, Color.Black, if (frame.isLight) 0.04f else 0.30f),
            ),
          startY = top,
          endY = baseY,
        ),
      topLeft = Offset(left, top),
      size = Size(barW, barH),
      cornerRadius = corner,
      alpha = 0.96f,
    )
    // Gloss stripe down the left of the bar.
    drawRoundRect(
      color = Color.White,
      topLeft = Offset(left + barW * 0.14f, top + barH * 0.04f),
      size = Size(barW * 0.20f, barH * 0.88f),
      cornerRadius = CornerRadius(barW * 0.10f, barW * 0.10f),
      alpha = if (frame.isLight) 0.18f else 0.26f,
    )
    // Falling peak cap.
    val peakH = (0.07f + 0.88f * frame.peakAt(fraction)).coerceAtMost(1.1f) * maxBarH
    drawRoundRect(
      color = lerp(base, Color.White, 0.7f),
      topLeft = Offset(left, baseY - peakH - minDim * 0.012f),
      size = Size(barW, (minDim * 0.008f).coerceAtLeast(2f)),
      cornerRadius = CornerRadius(2f, 2f),
      alpha = 0.95f,
    )
  }

  // Floor line.
  drawLine(
    brush =
      Brush.horizontalGradient(
        colors =
          listOf(
            Color.Transparent,
            frame.color(0).copy(alpha = 0.8f),
            frame.color(2).copy(alpha = 0.8f),
            Color.Transparent,
          ),
      ),
    start = Offset(size.width * 0.02f, baseY),
    end = Offset(size.width * 0.98f, baseY),
    strokeWidth = (minDim * 0.005f).coerceAtLeast(1.4f),
  )

  // Waveform crest riding over the bars: the actual audio shape, glowing.
  val crestPoints = if (frame.lowEnd) 48 else 72
  for (pt in 0 until crestPoints) {
    val fraction = pt.toFloat() / (crestPoints - 1)
    frame.scratchX[pt] = size.width * (0.02f + 0.96f * fraction)
    frame.scratchY[pt] = baseY - maxBarH * 0.52f +
      frame.waveAt(fraction) * maxBarH * (0.16f + 0.30f * frame.level + 0.14f * frame.beat)
  }
  smoothPath(frame.ribbonPath, frame.scratchX, frame.scratchY, crestPoints, closed = false)
  drawPath(
    frame.ribbonPath,
    color = frame.color(1),
    alpha = 0.18f + 0.30f * frame.level,
    style = Stroke(width = minDim * 0.020f, cap = StrokeCap.Round),
  )
  drawPath(
    frame.ribbonPath,
    color = lerp(frame.color(1), Color.White, 0.65f),
    alpha = (0.35f + 0.55f * frame.level + 0.25f * frame.beat).coerceAtMost(1f),
    style = Stroke(width = (minDim * 0.005f).coerceAtLeast(1.4f), cap = StrokeCap.Round),
  )
  // Beat shockwave sweeping the floor.
  if (pool.shockAge < 0.8f) {
    val progress = (pool.shockAge / 0.8f).coerceIn(0f, 1f)
    val rx = size.width * 0.52f * progress * pool.shockPower
    drawOval(
      color = lerp(frame.color(0), Color.White, 0.55f),
      topLeft = Offset(size.width / 2f - rx, baseY - rx * 0.10f),
      size = Size(rx * 2f, rx * 0.20f),
      alpha = (1f - progress) * 0.75f,
      style = Stroke(width = (minDim * 0.006f).coerceAtLeast(1.6f)),
    )
  }

  // Sparks arcing off the bar tops.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val center = poolPoint(pool.x[i], pool.y[i])
    val radius = (minDim * 0.005f * pool.sizeSeed[i] * (0.6f + 0.7f * band))
      .coerceAtLeast(0.9f)
    drawLine(
      color = frame.colorAt(pool.bandPos[i]),
      start =
        Offset(center.x - pool.vx[i] * 0.06f * minDim, center.y - pool.vy[i] * 0.06f * minDim),
      end = center,
      strokeWidth = radius * 1.4f,
      cap = StrokeCap.Round,
      alpha = 0.15f + 0.75f * band,
    )
    drawCircle(color = Color.White, radius = radius * 0.55f, center = center, alpha = 0.35f + 0.6f * band)
  }
  drawVignette(frame)
}

/**
 * Silk Waveform (replaces Ink Calligraphy): three layered silk ribbons whose
 * shape IS the live waveform — bass swells the whole cloth, the beat sends a
 * bright wave travelling along it, treble shimmers on the crest. Drag pulls
 * the silk toward the finger, tap launches a travelling wave from the tap
 * point, motes of light stream along the fabric.
 */
private fun DrawScope.drawSilkWaveform(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val touch = frame.touch

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, size.height / 2f),
    minDim * 0.62f,
    strength = 0.45f + 0.85f * frame.level + 0.55f * frame.beat,
  )

  // Travelling wave from beat (enters left) or tap (from the tap point).
  val waveAge = pool.shockAge
  val waveX = if (waveAge < 1.2f) {
    (pool.shockX / pool.wRatio.coerceAtLeast(0.2f) + 0.5f) + waveAge * 0.85f
  } else {
    -1f
  }
  val wavePower = if (waveAge < 1.2f) (1f - waveAge / 1.2f) * pool.shockPower else 0f

  val segments = if (frame.lowEnd) 44 else 64
  // Back ribbon first: wider, dimmer, phase-shifted; front ribbon sharp.
  for (layer in 2 downTo 0) {
    val layerT = layer / 2f
    val centreY = size.height * (0.50f + (layer - 1) * 0.055f)
    val ampScale = size.height * (0.30f - 0.055f * layer) *
      (0.35f + 0.85f * frame.level + 0.40f * frame.beat)
    val thickness = minDim * (0.030f + 0.055f * layerT) *
      (0.7f + 0.6f * frame.bass + 0.35f * frame.beat)
    // Top edge out, bottom edge back: a filled ribbon with soft ends.
    val ribbon = frame.ribbonPath
    ribbon.reset()
    for (seg in 0..segments) {
      val fraction = seg.toFloat() / segments
      val x = size.width * fraction
      val waveSample = frame.waveAt((fraction + layer * 0.045f).coerceIn(0f, 1f))
      val sway = sin(fraction * TAU * 1.15f - frame.time * 1.6f + layer * 1.4f) *
        size.height * 0.028f * (0.4f + frame.level)
      var y = centreY + waveSample * ampScale + sway
      // Finger pulls the cloth toward itself.
      if (touch != null && touch.strength > 0.03f) {
        val pull = frame.touchColumnBoost(fraction, width = 0.15f)
        y += (touch.y * size.height - y) * pull * 0.55f
      }
      // Travelling beat/tap wave lifts the cloth as it passes.
      if (waveX >= 0f) {
        val d = (fraction - waveX) / 0.10f
        y -= exp(-d * d) * wavePower * size.height * 0.075f
      }
      val taper = sin(fraction * PI.toFloat()).coerceAtLeast(0f)
      val half = thickness * (0.25f + 0.75f * taper)
      if (seg == 0) ribbon.moveTo(x, y - half) else ribbon.lineTo(x, y - half)
      frame.scratchX[seg] = x
      frame.scratchY[seg] = y + half
      // Remember the crest for the front layer's bright edge.
      if (layer == 0) frame.scratchX[80 + seg] = y - half
    }
    for (seg in segments downTo 0) {
      ribbon.lineTo(frame.scratchX[seg], frame.scratchY[seg])
    }
    ribbon.close()
    val base = frame.color(layer)
    drawPath(
      ribbon,
      brush =
        Brush.verticalGradient(
          colors =
            listOf(
              lerp(base, Color.White, 0.55f).copy(alpha = 0.92f - 0.22f * layerT),
              base.copy(alpha = 0.88f - 0.20f * layerT),
              lerp(base, Color.Black, if (frame.isLight) 0.04f else 0.30f)
                .copy(alpha = 0.82f - 0.18f * layerT),
            ),
          startY = centreY - ampScale - thickness,
          endY = centreY + ampScale + thickness,
        ),
    )
    if (layer == 0) {
      // Bright crest line + treble shimmer ticks along it.
      for (seg in 0..segments) {
        frame.scratchY[seg] = frame.scratchX[80 + seg]
        frame.scratchX[seg] = size.width * seg / segments
      }
      smoothPath(frame.facetPath, frame.scratchX, frame.scratchY, segments + 1, closed = false)
      drawPath(
        frame.facetPath,
        color = Color.White,
        alpha = (0.30f + 0.45f * frame.level + 0.35f * frame.beat).coerceAtMost(1f),
        style = Stroke(width = (minDim * 0.006f).coerceAtLeast(1.5f), cap = StrokeCap.Round),
      )
      val ticks = if (frame.lowEnd) 18 else 30
      for (t in 0 until ticks) {
        val fraction = t.toFloat() / (ticks - 1)
        val band = frame.bandAt(0.55f + 0.45f * fraction)
        val x = size.width * fraction
        val y = frame.scratchY[(fraction * segments).toInt().coerceIn(0, segments)]
        drawLine(
          color = lerp(frame.color(2), Color.White, 0.6f),
          start = Offset(x, y),
          end = Offset(x, y - minDim * (0.012f + 0.05f * band * frame.treble.coerceAtLeast(0.15f))),
          strokeWidth = (minDim * 0.0035f).coerceAtLeast(1f),
          cap = StrokeCap.Round,
          alpha = 0.25f + 0.65f * band,
        )
      }
    }
  }

  // Finger trail through the silk.
  val trailColor = lerp(frame.color(1), Color.White, 0.45f)
  for (slot in pool.inkAge.indices) {
    val age = pool.inkAge[slot]
    if (age > 1.4f) continue
    val life = 1f - age / 1.4f
    val point = poolPoint(pool.inkX[slot], pool.inkY[slot])
    drawCircle(
      color = trailColor,
      radius = minDim * 0.022f * life + 1f,
      center = point,
      alpha = 0.55f * life,
    )
    drawCircle(
      color = Color.White,
      radius = minDim * 0.007f * life + 0.5f,
      center = point,
      alpha = 0.7f * life,
    )
  }

  // Motes streaming along the cloth.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val center = poolPoint(pool.x[i], pool.y[i])
    val radius = (minDim * 0.005f * pool.sizeSeed[i] * (0.5f + 0.9f * band + 0.4f * frame.beat))
      .coerceAtLeast(0.9f)
    drawLine(
      color = frame.colorAt(pool.bandPos[i]),
      start = Offset(center.x - pool.vx[i] * 0.09f * minDim, center.y - pool.vy[i] * 0.09f * minDim),
      end = center,
      strokeWidth = radius * 1.3f,
      cap = StrokeCap.Round,
      alpha = 0.20f + 0.65f * band,
    )
    drawCircle(color = Color.White, radius = radius * 0.55f, center = center, alpha = 0.4f + 0.55f * band)
  }
  drawVignette(frame)
}

/**
 * Ember Rise (replaces Monsoon Rain): embers rising off a glowing bed at the
 * bottom, each flickering with its band and the treble, cooling from white
 * to deep red as it climbs. The beat stokes a burst upward and flares the
 * bed; drag is wind that swirls the embers around the hand, tap bursts
 * them outward. Quiet music = a low, dim smoulder.
 */
private fun DrawScope.drawEmberRise(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val bedY = size.height * 0.94f
  val emberHot = Color(0xFFFFE9B8)
  val emberMid = Color(0xFFFF9A3C)
  val emberDeep = Color(0xFFD64533)

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, bedY),
    minDim * 0.66f,
    strength = 0.4f + 0.9f * frame.level + 0.8f * frame.beat,
  )

  // Glowing bed: layered coals whose brightness rides bass + beat.
  val bedGlow = (0.25f + 0.55f * frame.bass + 0.45f * frame.beat).coerceAtMost(1f)
  drawOval(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            lerp(emberMid, emberHot, bedGlow).copy(alpha = 0.55f * bedGlow + 0.12f),
            emberDeep.copy(alpha = 0.30f * bedGlow),
            Color.Transparent,
          ),
        center = Offset(size.width / 2f, bedY),
        radius = size.width * 0.58f,
      ),
    topLeft = Offset(-size.width * 0.08f, bedY - size.height * 0.16f),
    size = Size(size.width * 1.16f, size.height * 0.30f),
  )
  val coals = if (frame.lowEnd) 26 else 44
  for (c in 0 until coals) {
    val fraction = c.toFloat() / (coals - 1)
    val flicker = 0.5f + 0.5f * sin(frame.time * (2.4f + (c % 5) * 0.7f) + c * 2.39f)
    val band = frame.bandAt(fraction * 0.7f)
    val heat = (0.25f + 0.55f * band + 0.45f * frame.beat) * (0.65f + 0.35f * flicker)
    val coalX = size.width * (0.03f + 0.94f * fraction) + sin(c * 12.9f) * minDim * 0.012f
    val coalY = bedY - minDim * 0.012f * abs(sin(c * 7.3f))
    val coalR = minDim * (0.010f + 0.014f * abs(sin(c * 3.7f))) * (0.8f + 0.5f * heat)
    drawCircle(
      brush =
        Brush.radialGradient(
          colors =
            listOf(
              lerp(emberMid, emberHot, heat.coerceIn(0f, 1f)),
              emberDeep.copy(alpha = 0.85f),
              Color.Transparent,
            ),
          center = Offset(coalX, coalY),
          radius = coalR * 1.8f,
        ),
      radius = coalR * 1.8f,
      center = Offset(coalX, coalY),
      alpha = 0.35f + 0.6f * heat.coerceIn(0f, 1f),
    )
  }
  // Beat/tap flare ring sweeping the bed.
  if (pool.shockAge < 0.9f) {
    val progress = (pool.shockAge / 0.9f).coerceIn(0f, 1f)
    val flareX = size.width / 2f + pool.shockX * minDim
    val rx = size.width * 0.5f * progress * pool.shockPower
    drawOval(
      color = lerp(emberMid, Color.White, 0.5f),
      topLeft = Offset(flareX - rx, bedY - rx * 0.14f),
      size = Size(rx * 2f, rx * 0.28f),
      alpha = (1f - progress) * 0.8f,
      style = Stroke(width = (minDim * 0.006f).coerceAtLeast(1.6f)),
    )
  }

  // Rising embers: white-hot at birth, cooling as they climb; size and
  // brightness flicker with the treble so hats/cymbals sparkle through.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val lifeFrac = (pool.life[i] / pool.maxLife[i]).coerceIn(0f, 1f)
    val center = poolPoint(pool.x[i], pool.y[i])
    val heightFrac = ((bedY - center.y) / size.height).coerceIn(0f, 1f)
    val flicker = 0.72f + 0.28f * sin(frame.time * (6f + pool.seed[i] * 7f) + pool.seed[i] * TAU)
    val heat = ((1f - heightFrac * 0.85f) * (0.45f + 0.55f * band) +
      0.35f * frame.beat) * flicker
    val radius = (minDim * 0.0062f * pool.sizeSeed[i] *
      (0.55f + 0.75f * heat + 0.35f * frame.treble * band)).coerceAtLeast(0.9f)
    val emberColor = when {
      heat > 0.75f -> lerp(emberMid, emberHot, ((heat - 0.75f) * 2.4f).coerceIn(0f, 1f))
      heat > 0.38f -> lerp(emberDeep, emberMid, ((heat - 0.38f) * 2.2f).coerceIn(0f, 1f))
      else -> lerp(frame.colorAt(pool.bandPos[i]), emberDeep, 0.65f)
    }
    // Motion streak + hot core.
    drawLine(
      color = emberColor,
      start = Offset(center.x - pool.vx[i] * 0.07f * minDim, center.y - pool.vy[i] * 0.07f * minDim),
      end = center,
      strokeWidth = radius * 1.5f,
      cap = StrokeCap.Round,
      alpha = ((0.18f + 0.62f * heat) * lifeFrac.coerceAtLeast(0.25f)).coerceAtMost(1f),
    )
    drawCircle(
      color = emberColor,
      radius = radius,
      center = center,
      alpha = (0.35f + 0.65f * heat).coerceAtMost(1f) * lifeFrac.coerceAtLeast(0.25f),
    )
    if (heat > 0.62f) {
      drawCircle(
        color = Color.White,
        radius = radius * 0.45f,
        center = center,
        alpha = 0.85f * lifeFrac,
      )
    }
  }
  drawVignette(frame)
}

/**
 * Prism Lattice (replaces Halftone Ripple): a field of diamond tiles, each
 * column carrying one spectrum band. Tiles flip (squash through edge-on and
 * back, swapping face colour) and flare with their band; the beat, a tap or
 * a drag launches a flip wave that propagates across the lattice, and the
 * finger bulges tiles around itself. Quiet music = a calm, dim lattice.
 */
private fun DrawScope.drawPrismLattice(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val cols = if (frame.lowEnd) 14 else 19
  val rows = (cols * size.height / size.width).toInt().coerceIn(9, 26)
  val spacingX = size.width / cols
  val spacingY = size.height / rows
  val touch = frame.touch

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, size.height / 2f),
    minDim * 0.60f,
    strength = 0.4f + 0.8f * frame.level + 0.6f * frame.beat,
  )

  // Faint dust behind the lattice.
  for (i in 0 until pool.count step 3) {
    val center = poolPoint(pool.x[i], pool.y[i])
    drawCircle(
      color = frame.colorAt(pool.bandPos[i]),
      radius = (minDim * 0.003f * pool.sizeSeed[i]).coerceAtLeast(0.8f),
      center = center,
      alpha = 0.10f + 0.18f * frame.level,
    )
  }

  val tile = frame.facetPath
  for (row in 0 until rows) {
    val rowFrac = if (rows == 1) 0.5f else row.toFloat() / (rows - 1)
    val cy = spacingY * (row + 0.5f)
    // Stagger alternate rows half a tile: a true lattice, not a grid.
    val rowOffset = if (row % 2 == 0) 0f else spacingX * 0.5f
    for (col in 0 until cols) {
      val colFrac = if (cols == 1) 0.5f else col.toFloat() / (cols - 1)
      val cx = spacingX * (col + 0.5f) + rowOffset - spacingX * 0.25f
      val px = (cx - size.width / 2f) / minDim
      val py = (cy - size.height / 2f) / minDim
      val band = frame.bandAt(colFrac)
      // Column energy shaped by a vertical bell so the middle rows lead.
      var energy = band * (0.45f + 0.55f * sin(rowFrac * PI.toFloat())) *
        (0.55f + 0.65f * frame.level)
      // Flip waves from beat/tap/drag sources.
      var flip = 0f
      for (r in 0 until 4) {
        val age = pool.ripples[r * 4 + 2]
        if (age > 1.6f) continue
        val dx = px - pool.ripples[r * 4]
        val dy = py - pool.ripples[r * 4 + 1]
        val dist = sqrt(dx * dx + dy * dy)
        val wave = sin(dist * 20f - age * 12f) * exp(-age * 1.6f) *
          exp(-dist * 1.3f) * pool.ripples[r * 4 + 3]
        energy += wave * 0.55f
        flip += wave
      }
      // Finger bulge + flip.
      if (touch != null && touch.strength > 0.03f) {
        val dx = px - (touch.x - 0.5f) * pool.wRatio
        val dy = py - (touch.y - 0.5f) * pool.hRatio
        val bulge = exp(-(dx * dx + dy * dy) / 0.016f) * touch.strength
        energy += bulge * 0.85f
        flip += bulge * 1.2f
      }
      energy = energy.coerceIn(0f, 1.35f)
      // Idle breathing flip is audio-paced (frame.time is drive-scaled) and
      // small; waves/finger flip tiles hard through edge-on.
      val flipAngle = flip * 1.9f + sin(frame.time * 1.3f + col * 0.55f + row * 0.8f) *
        (0.10f + 0.35f * energy)
      val squash = cos(flipAngle)
      val halfW = spacingX * 0.46f * (0.45f + 0.55f * energy.coerceAtMost(1f))
      val halfH = spacingY * 0.46f * (0.45f + 0.55f * energy.coerceAtMost(1f))
      val drawnHalfW = halfW * abs(squash).coerceAtLeast(0.06f)
      if (drawnHalfW < 0.6f) continue
      // Face colour swaps as the tile flips past edge-on; edge-on catches
      // a white flash like a turning prism.
      val face = if (squash >= 0f) {
        frame.colorAt((colFrac + rowFrac) / 2f)
      } else {
        frame.colorAt(1f - (colFrac + rowFrac) / 2f)
      }
      val flash = (1f - abs(squash)).coerceIn(0f, 1f)
      val tileColor = lerp(face, Color.White, flash * 0.65f + energy * 0.18f)
      tile.reset()
      tile.moveTo(cx, cy - halfH)
      tile.lineTo(cx + drawnHalfW, cy)
      tile.lineTo(cx, cy + halfH)
      tile.lineTo(cx - drawnHalfW, cy)
      tile.close()
      drawPath(
        tile,
        brush =
          Brush.verticalGradient(
            colors =
              listOf(
                lerp(tileColor, Color.White, 0.45f),
                tileColor,
                lerp(tileColor, Color.Black, if (frame.isLight) 0.05f else 0.32f),
              ),
            startY = cy - halfH,
            endY = cy + halfH,
          ),
        alpha = (0.30f + 0.70f * energy).coerceAtMost(1f),
      )
      if (energy > 0.72f) {
        drawCircle(
          color = Color.White,
          radius = (minDim * 0.004f).coerceAtLeast(1f),
          center = Offset(cx, cy),
          alpha = 0.8f,
        )
      }
    }
  }
  drawVignette(frame)
}

/**
 * Sakura Drift — the last style, fully replacing the old leaf-like
 * shards: premium cherry-blossom petals (notched tip, vein, pink-white
 * gradient by depth layer) fluttering down past a blossom branch, over a
 * soft petal carpet. Drag is wind, tap bursts petals, the beat lifts a
 * swirl of them.
 */
private fun DrawScope.drawSakuraDrift(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val petalPink = Color(0xFFF7A8C4)
  val petalDeep = Color(0xFFE56B9C)
  val petalPale = Color(0xFFFFE3EE)

  // Moon glow behind the branch.
  val moon = Offset(size.width * 0.78f, size.height * 0.17f)
  drawGradientGlow(frame, moon, minDim * 0.46f, strength = 0.55f + 0.6f * frame.level + 0.45f * frame.beat)
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(Color.White, lerp(petalPale, frame.color(1), 0.35f)),
        center = Offset(moon.x - minDim * 0.02f, moon.y - minDim * 0.02f),
        radius = minDim * 0.14f,
      ),
    radius = minDim * (0.082f + 0.014f * frame.level + 0.030f * frame.beat),
    center = moon,
    alpha = 0.95f,
  )

  // Blossom branch sweeping in from the top-right corner.
  val branch = frame.ribbonPath
  branch.reset()
  branch.moveTo(size.width * 1.02f, -size.height * 0.02f)
  branch.quadraticTo(
    size.width * 0.82f,
    size.height * 0.10f,
    size.width * 0.58f,
    size.height * 0.13f,
  )
  branch.quadraticTo(
    size.width * 0.44f,
    size.height * 0.15f,
    size.width * 0.34f,
    size.height * 0.10f,
  )
  drawPath(
    branch,
    color = lerp(Color(0xFF4A2C3A), frame.color(2), 0.25f),
    alpha = 0.92f,
    style = Stroke(width = (minDim * 0.016f).coerceAtLeast(3f), cap = StrokeCap.Round),
  )
  branch.reset()
  branch.moveTo(size.width * 0.80f, size.height * 0.09f)
  branch.quadraticTo(
    size.width * 0.70f,
    size.height * 0.20f,
    size.width * 0.58f,
    size.height * 0.24f,
  )
  drawPath(
    branch,
    color = lerp(Color(0xFF4A2C3A), frame.color(2), 0.25f),
    alpha = 0.85f,
    style = Stroke(width = (minDim * 0.009f).coerceAtLeast(2f), cap = StrokeCap.Round),
  )
  // Blossom clusters along the branch: five pale petals, golden heart.
  val clusters = if (frame.lowEnd) 8 else 12
  for (c in 0 until clusters) {
    val t = c.toFloat() / (clusters - 1)
    val clusterX = size.width * (0.96f - 0.58f * t) +
      sin(c * 12.9f) * minDim * 0.02f
    val clusterY = size.height * (0.03f + 0.11f * sin(t * PI.toFloat())) +
      cos(c * 7.7f) * minDim * 0.018f
    val blossomR = minDim * (0.016f + 0.010f * abs(sin(c * 3.1f))) *
      (0.92f + 0.16f * frame.level + 0.28f * frame.beat)
    for (p in 0 until 5) {
      val petalAngle = p * TAU / 5f + c * 0.7f
      drawCircle(
        color = lerp(petalPale, petalPink, 0.45f + 0.3f * abs(sin(c + p.toFloat()))),
        radius = blossomR * 0.62f,
        center =
          Offset(
            clusterX + cos(petalAngle) * blossomR * 0.62f,
            clusterY + sin(petalAngle) * blossomR * 0.62f,
          ),
        alpha = 0.95f,
      )
    }
    drawCircle(
      color = Color(0xFFFFD166),
      radius = blossomR * 0.30f,
      center = Offset(clusterX, clusterY),
      alpha = 0.95f,
    )
  }

  // Petal carpet glow along the bottom.
  drawOval(
    brush =
      Brush.radialGradient(
        colors =
          listOf(
            petalPink.copy(alpha = 0.16f + 0.30f * frame.level + 0.18f * frame.beat),
            Color.Transparent,
          ),
        center = Offset(size.width / 2f, size.height * 1.02f),
        radius = size.width * 0.62f,
      ),
    topLeft = Offset(-size.width * 0.12f, size.height * 0.82f),
    size = Size(size.width * 1.24f, size.height * 0.36f),
  )

  // Falling petals, depth-layered: far ones small/pale, near ones large.
  // Shape count is capped well below the pool size for low-end smoothness.
  val maxPetals = if (frame.lowEnd) 80 else 130
  val stride = (pool.count / maxPetals).coerceAtLeast(1)
  var i = 0
  while (i < pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val depth = pool.seed[i] // 0 far .. 1 near
    val center = poolPoint(pool.x[i], pool.y[i])
    val length = minDim * (0.020f + 0.030f * depth) * pool.sizeSeed[i] *
      (0.72f + 0.45f * band + 0.22f * frame.beat)
    // Flutter: the petal flips as it falls, width breathing with rotation.
    val flip = abs(cos(pool.angle[i] * 1.7f + frame.time * (1.2f + depth)))
    val width = length * (0.34f + 0.30f * flip)
    val rot = pool.angle[i] + sin(frame.time * 1.4f + pool.seed[i] * TAU) * 0.45f
    val cosR = cos(rot)
    val sinR = sin(rot)
    fun px(lx: Float, ly: Float): Float = center.x + lx * cosR - ly * sinR
    fun py(lx: Float, ly: Float): Float = center.y + lx * sinR + ly * cosR
    val petal = frame.facetPath
    petal.reset()
    // Base at (0, +length/2); notched tip at the top — the sakura tell.
    petal.moveTo(px(0f, length * 0.5f), py(0f, length * 0.5f))
    petal.quadraticTo(
      px(-width, length * 0.05f),
      py(-width, length * 0.05f),
      px(-width * 0.38f, -length * 0.5f),
      py(-width * 0.38f, -length * 0.5f),
    )
    petal.lineTo(px(0f, -length * 0.34f), py(0f, -length * 0.34f))
    petal.lineTo(px(width * 0.38f, -length * 0.5f), py(width * 0.38f, -length * 0.5f))
    petal.quadraticTo(
      px(width, length * 0.05f),
      py(width, length * 0.05f),
      px(0f, length * 0.5f),
      py(0f, length * 0.5f),
    )
    petal.close()
    val fill = lerp(petalPale, lerp(petalPink, frame.colorAt(pool.bandPos[i]), 0.30f), depth)
    val alpha = ((0.45f + 0.55f * depth) * (0.55f + 0.45f * band + 0.15f * frame.beat))
      .coerceAtMost(1f)
    drawPath(petal, color = fill, alpha = alpha)
    drawPath(
      petal,
      color = lerp(petalDeep, frame.color(0), 0.25f),
      alpha = alpha * 0.55f,
      style = Stroke(width = (minDim * 0.0018f).coerceAtLeast(0.8f)),
    )
    // Centre vein from base to notch.
    drawLine(
      color = lerp(petalDeep, Color.White, 0.25f),
      start = Offset(px(0f, length * 0.42f), py(0f, length * 0.42f)),
      end = Offset(px(0f, -length * 0.30f), py(0f, -length * 0.30f)),
      strokeWidth = (minDim * 0.0022f).coerceAtLeast(0.9f),
      cap = StrokeCap.Round,
      alpha = alpha * 0.8f,
    )
    i += stride
  }
  drawVignette(frame)
}
/**
 * Mandala Bloom: three counter-rotating rings of petals, each petal sized
 * by its own spectrum band, around a glowing gem. The beat blooms the whole
 * flower open and fires a ring wave; dragging around the centre spins it
 * (shared touch spin, gliding after release); tap shoves the pollen out.
 */
private fun DrawScope.drawMandalaBloom(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val touch = frame.touch
  val center =
    Offset(
      size.width / 2f + ((touch?.x ?: 0.5f) - 0.5f) * (touch?.strength ?: 0f) * minDim * 0.16f,
      size.height / 2f + ((touch?.y ?: 0.5f) - 0.5f) * (touch?.strength ?: 0f) * minDim * 0.16f,
    )
  val bloom = 1f + 0.10f * frame.level + 0.20f * frame.beat

  drawGradientGlow(
    frame,
    center,
    minDim * 0.58f,
    strength = 0.5f + 0.8f * frame.level + 0.7f * frame.beat,
  )

  // Petal rings, outermost first so inner rings layer over them.
  val rings = 3
  for (ring in rings - 1 downTo 0) {
    val petals = when (ring) {
      0 -> if (frame.lowEnd) 10 else 12
      1 -> if (frame.lowEnd) 14 else 18
      else -> if (frame.lowEnd) 18 else 24
    }
    val direction = if (ring % 2 == 0) 1f else -1f
    val rotation = frame.phase * (0.16f + 0.10f * ring) * direction +
      (touch?.spinAngle ?: 0f) * (0.55f + 0.22f * ring)
    val baseRadius = minDim * (0.085f + 0.105f * ring) * bloom
    val maxPetal = minDim * (0.150f - 0.018f * ring)
    for (petal in 0 until petals) {
      val fraction = petal.toFloat() / petals
      val band = frame.bandAt((fraction + ring * 0.23f) % 1f)
      val angle = rotation + fraction * TAU
      val petalLength = maxPetal * (0.42f + 0.75f * band) * bloom
      val petalWidth = petalLength * 0.34f
      val dirX = cos(angle)
      val dirY = sin(angle)
      val perpX = -dirY
      val perpY = dirX
      val baseX = center.x + dirX * baseRadius
      val baseY = center.y + dirY * baseRadius
      val tipX = center.x + dirX * (baseRadius + petalLength)
      val tipY = center.y + dirY * (baseRadius + petalLength)
      val midX = center.x + dirX * (baseRadius + petalLength * 0.52f)
      val midY = center.y + dirY * (baseRadius + petalLength * 0.52f)
      val color = frame.colorAt((fraction + ring * 0.31f) % 1f)
      val path = frame.facetPath
      path.reset()
      path.moveTo(baseX, baseY)
      path.quadraticTo(midX + perpX * petalWidth, midY + perpY * petalWidth, tipX, tipY)
      path.quadraticTo(midX - perpX * petalWidth, midY - perpY * petalWidth, baseX, baseY)
      path.close()
      drawPath(
        path,
        brush =
          Brush.linearGradient(
            colors = listOf(
              lerp(color, Color.White, 0.18f + 0.30f * band),
              color.copy(alpha = 0.55f),
            ),
            start = Offset(baseX, baseY),
            end = Offset(tipX, tipY),
          ),
        alpha = 0.55f + 0.45f * band,
      )
      // Vein down the petal centre, brightening with its band.
      drawLine(
        color = lerp(color, Color.White, 0.65f),
        start = Offset(baseX, baseY),
        end = Offset(tipX, tipY),
        strokeWidth = (minDim * 0.0035f).coerceAtLeast(1f),
        cap = StrokeCap.Round,
        alpha = 0.25f + 0.65f * band,
      )
    }
    // Dotted halo ring between petal layers.
    val haloRadius = baseRadius + maxPetal * 0.98f * bloom
    val dots = petals * 2
    for (dot in 0 until dots) {
      val angle = -rotation * 0.7f + dot.toFloat() / dots * TAU
      drawCircle(
        color = frame.colorAt(dot.toFloat() / dots),
        radius = (minDim * 0.004f).coerceAtLeast(1f),
        center = Offset(center.x + cos(angle) * haloRadius, center.y + sin(angle) * haloRadius),
        alpha = (0.30f + 0.55f * frame.level + 0.30f * frame.beat).coerceAtMost(1f),
      )
    }
  }

  // Pollen orbiting through the petals.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    drawCircle(
      color = frame.colorAt(pool.bandPos[i]),
      radius = (minDim * 0.0045f * pool.sizeSeed[i] * (0.5f + 0.8f * band)).coerceAtLeast(0.9f),
      center = Offset(center.x + pool.x[i] * minDim, center.y + pool.y[i] * minDim),
      alpha = 0.20f + 0.70f * band,
    )
  }

  // Beat/tap ring wave expanding out of the flower.
  if (pool.shockAge < 0.9f) {
    val progress = (pool.shockAge / 0.9f).coerceIn(0f, 1f)
    drawCircle(
      color = lerp(frame.color(1), Color.White, 0.45f),
      radius = minDim * (0.08f + 0.48f * progress),
      center = center,
      alpha = (1f - progress) * 0.65f * pool.shockPower,
      style = Stroke(width = (minDim * 0.008f * (1f - progress * 0.6f)).coerceAtLeast(1.2f)),
    )
  }

  // Centre gem.
  val gemRadius = minDim * (0.055f + 0.016f * frame.level + 0.030f * frame.beat)
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(
          Color.White,
          lerp(frame.color(1), Color.White, 0.40f),
          frame.color(0),
        ),
        center = Offset(center.x - gemRadius * 0.3f, center.y - gemRadius * 0.35f),
        radius = gemRadius * 1.5f,
      ),
    radius = gemRadius,
    center = center,
  )
  drawCircle(
    color = Color.White.copy(alpha = 0.75f),
    radius = gemRadius * 1.28f,
    center = center,
    style = Stroke(width = (minDim * 0.004f).coerceAtLeast(1.1f)),
  )
  drawVignette(frame)
}

/**
 * Abyssal Jellyfish: translucent bells pulsing under slanted light shafts,
 * tentacles trailing and swaying, plankton rising through. The beat
 * contracts every bell (and the pool propels them upward); drag is a
 * current that carries them, tap startles them apart.
 */
private fun DrawScope.drawJellyfishDrift(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension

  drawGradientGlow(
    frame,
    Offset(size.width / 2f, size.height * 0.30f),
    minDim * 0.66f,
    strength = 0.45f + 0.75f * frame.level + 0.45f * frame.beat,
  )

  // Light shafts slanting down from the surface, brighter with the music.
  val shafts = if (frame.lowEnd) 3 else 5
  for (shaft in 0 until shafts) {
    val fraction = (shaft + 0.5f) / shafts
    val topX = fraction * size.width + sin(frame.phase * 0.6f + shaft * 1.7f) * minDim * 0.03f
    val shaftWidth = minDim * (0.05f + 0.035f * abs(sin(shaft * 2.3f)))
    val slant = minDim * 0.16f
    val path = frame.facetPath
    path.reset()
    path.moveTo(topX - shaftWidth, -4f)
    path.lineTo(topX + shaftWidth, -4f)
    path.lineTo(topX + shaftWidth + slant, size.height + 4f)
    path.lineTo(topX - shaftWidth + slant, size.height + 4f)
    path.close()
    drawPath(
      path,
      brush =
        Brush.verticalGradient(
          colors = listOf(
            lerp(frame.color(shaft), Color.White, 0.55f)
              .copy(alpha = 0.05f + 0.13f * frame.level + 0.06f * frame.beat),
            Color.Transparent,
          ),
          startY = 0f,
          endY = size.height,
        ),
    )
  }

  // Plankton rising through the shafts.
  for (i in FlowPool.HERO_JELLIES until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    drawCircle(
      color = lerp(frame.colorAt(pool.bandPos[i]), Color.White, 0.45f),
      radius = (minDim * 0.0038f * pool.sizeSeed[i] * (0.5f + 0.8f * band)).coerceAtLeast(0.8f),
      center = poolPoint(pool.x[i], pool.y[i]),
      alpha = 0.14f + 0.62f * band,
    )
  }

  // Jellies, far (small seed) first so near ones layer over them.
  for (pass in 0..1) {
    for (i in 0 until FlowPool.HERO_JELLIES) {
      if ((pool.seed[i] < 0.5f) != (pass == 0)) continue
      val band = frame.bandAt(pool.bandPos[i])
      val depthScale = 0.62f + 0.75f * pool.seed[i]
      val center = poolPoint(pool.x[i], pool.y[i])
      // Bell contraction: idle pulse + hard squeeze on the beat.
      val idlePulse = sin(frame.time * 2.1f + pool.seed[i] * TAU)
      val squeeze = frame.beat * 0.85f + idlePulse * 0.10f
      val bellW = minDim * 0.085f * depthScale * (1f - 0.17f * squeeze) *
        (0.88f + 0.28f * band)
      val bellH = minDim * 0.075f * depthScale * (1f + 0.20f * squeeze)
      val color = frame.colorAt(pool.bandPos[i])
      val rimY = center.y + bellH * 0.42f

      // Tentacles first (behind the bell): thin strands swaying in the water.
      val tentacles = if (frame.lowEnd) 5 else 7
      for (t in 0 until tentacles) {
        val offset = (t.toFloat() / (tentacles - 1) - 0.5f) * bellW * 1.55f
        val length = bellH * (1.7f + 0.9f * abs(sin(t * 1.9f + pool.seed[i] * 5f)))
        val sway = sin(frame.time * 1.6f + t * 1.3f + pool.seed[i] * TAU) * bellW * 0.16f +
          pool.vx[i] * minDim * -0.22f
        val strand = frame.ribbonPath
        strand.reset()
        strand.moveTo(center.x + offset, rimY)
        strand.quadraticTo(
          center.x + offset + sway,
          rimY + length * 0.5f,
          center.x + offset * 0.82f + sway * 1.7f,
          rimY + length,
        )
        drawPath(
          strand,
          color = lerp(color, Color.White, 0.30f),
          alpha = 0.30f + 0.45f * band,
          style = Stroke(
            width = (minDim * 0.0032f * depthScale).coerceAtLeast(0.9f),
            cap = StrokeCap.Round,
          ),
        )
      }
      // Oral arms: two thicker frilled strands in the middle.
      for (arm in 0..1) {
        val offset = (arm - 0.5f) * bellW * 0.42f
        val length = bellH * 1.45f
        val sway = sin(frame.time * 2.0f + arm * 2.4f + pool.seed[i] * TAU) * bellW * 0.12f
        val strand = frame.ribbonPath
        strand.reset()
        strand.moveTo(center.x + offset, rimY)
        strand.quadraticTo(
          center.x + offset + sway + bellW * 0.10f,
          rimY + length * 0.38f,
          center.x + offset + sway * 0.6f,
          rimY + length * 0.72f,
        )
        strand.quadraticTo(
          center.x + offset + sway - bellW * 0.08f,
          rimY + length * 0.9f,
          center.x + offset + sway * 1.3f,
          rimY + length,
        )
        drawPath(
          strand,
          color = lerp(color, Color.White, 0.45f),
          alpha = 0.42f + 0.40f * band,
          style = Stroke(
            width = (minDim * 0.0075f * depthScale).coerceAtLeast(1.4f),
            cap = StrokeCap.Round,
          ),
        )
      }

      // Bell dome with a scalloped rim.
      val bell = frame.facetPath
      bell.reset()
      bell.moveTo(center.x - bellW, rimY)
      bell.quadraticTo(
        center.x - bellW * 0.92f,
        center.y - bellH * 0.95f,
        center.x,
        center.y - bellH,
      )
      bell.quadraticTo(
        center.x + bellW * 0.92f,
        center.y - bellH * 0.95f,
        center.x + bellW,
        rimY,
      )
      val scallops = 4
      for (scallop in 0 until scallops) {
        val fromX = center.x + bellW - (scallop * 2f * bellW) / scallops
        val toX = center.x + bellW - ((scallop + 1) * 2f * bellW) / scallops
        bell.quadraticTo(
          (fromX + toX) / 2f,
          rimY + bellH * 0.20f,
          toX,
          rimY,
        )
      }
      bell.close()
      drawPath(
        bell,
        brush =
          Brush.verticalGradient(
            colors = listOf(
              lerp(color, Color.White, 0.62f).copy(alpha = 0.78f),
              color.copy(alpha = 0.42f),
              color.copy(alpha = 0.20f),
            ),
            startY = center.y - bellH,
            endY = rimY + bellH * 0.2f,
          ),
      )
      drawPath(
        bell,
        color = lerp(color, Color.White, 0.55f),
        alpha = 0.55f + 0.40f * band,
        style = Stroke(width = (minDim * 0.0035f * depthScale).coerceAtLeast(1f)),
      )
      // Glowing organs inside the bell, flaring with its band and the beat.
      for (organ in 0..2) {
        val organAngle = organ * TAU / 3f + pool.seed[i] * TAU
        drawCircle(
          color = lerp(color, Color.White, 0.70f),
          radius = bellW * (0.13f + 0.10f * band + 0.10f * frame.beat),
          center = Offset(
            center.x + cos(organAngle) * bellW * 0.34f,
            center.y - bellH * 0.34f + sin(organAngle) * bellH * 0.16f,
          ),
          alpha = 0.35f + 0.55f * band,
        )
      }
      // Specular sheen on the dome.
      drawOval(
        color = Color.White,
        topLeft = Offset(center.x - bellW * 0.58f, center.y - bellH * 0.86f),
        size = Size(bellW * 0.52f, bellH * 0.30f),
        alpha = if (frame.isLight) 0.30f else 0.42f,
      )
    }
  }
  drawVignette(frame)
}

/**
 * Prism Tunnel: spectrum hexagons rushing past the viewer, crystal shards
 * streaming along the walls. The beat surges the flight forward; dragging
 * steers the vanishing point, a downward drag speeds up; tap sends a shock
 * ring racing down the tunnel.
 */
private fun DrawScope.drawPrismTunnel(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val touch = frame.touch
  val center =
    Offset(
      size.width / 2f + pool.steerX * minDim * 0.55f,
      size.height / 2f + ((touch?.y ?: 0.5f) - 0.5f) * (touch?.strength ?: 0f) * minDim * 0.22f,
    )
  val sides = 6

  drawGradientGlow(
    frame,
    center,
    minDim * 0.52f,
    strength = 0.5f + 0.8f * frame.level + 0.8f * frame.beat,
  )

  // Longitudinal rails tying the rings together.
  val railRotation = frame.phase * 0.22f + (touch?.spinAngle ?: 0f) * 0.5f
  for (rail in 0 until sides) {
    val angle = railRotation + rail.toFloat() / sides * TAU
    drawLine(
      color = frame.colorAt(rail.toFloat() / sides),
      start = Offset(
        center.x + cos(angle) * minDim * 0.045f,
        center.y + sin(angle) * minDim * 0.045f,
      ),
      end = Offset(
        center.x + cos(angle) * minDim * 0.95f,
        center.y + sin(angle) * minDim * 0.95f,
      ),
      strokeWidth = (minDim * 0.0035f).coerceAtLeast(1f),
      alpha = 0.16f + 0.34f * frame.level + 0.20f * frame.beat,
    )
  }

  // Rings rushing toward the viewer: far rings small and faint, near rings
  // huge, bright and thick as they pass the camera.
  val rings = if (frame.lowEnd) 10 else 14
  for (ring in 0 until rings) {
    val depth = ((ring.toFloat() / rings) + pool.tunnelScroll) % 1f
    val radius = minDim * (0.035f + 0.95f * depth * depth * depth)
    val rotation = railRotation + depth * 0.85f * (if (ring % 2 == 0) 1f else -1f)
    val path = frame.facetPath
    path.reset()
    for (vertex in 0..sides) {
      val fraction = (vertex % sides).toFloat() / sides
      val wobble = 1f + 0.10f * (frame.bandAt(fraction) - 0.45f) +
        0.05f * frame.beat
      val angle = rotation + fraction * TAU
      val px = center.x + cos(angle) * radius * wobble
      val py = center.y + sin(angle) * radius * wobble
      if (vertex == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    val color = frame.colorAt(depth)
    drawPath(
      path,
      color = lerp(color, Color.White, depth * 0.35f + frame.beat * 0.25f),
      alpha = ((0.10f + 0.85f * depth) *
        (0.55f + 0.45f * frame.level + 0.35f * frame.beat)).coerceAtMost(1f),
      style = Stroke(
        width = (minDim * (0.002f + 0.010f * depth) * (1f + 0.5f * frame.beat))
          .coerceAtLeast(1f),
        cap = StrokeCap.Round,
      ),
    )
    // Bright nodes on the near rings' vertices.
    if (depth > 0.45f) {
      for (vertex in 0 until sides) {
        val fraction = vertex.toFloat() / sides
        val angle = rotation + fraction * TAU
        drawCircle(
          color = Color.White,
          radius = (minDim * 0.006f * depth).coerceAtLeast(1f),
          center = Offset(
            center.x + cos(angle) * radius,
            center.y + sin(angle) * radius,
          ),
          alpha = depth * (0.45f + 0.55f * frame.bandAt(fraction)),
        )
      }
    }
  }

  // Crystal shards streaming along the walls.
  for (i in 0 until pool.count) {
    val depth = pool.homeX[i]
    val band = frame.bandAt(pool.bandPos[i])
    val shardCenter =
      Offset(center.x + pool.x[i] * minDim, center.y + pool.y[i] * minDim)
    val shardSize = minDim * (0.004f + 0.020f * depth * depth) * pool.sizeSeed[i]
    val rot = pool.angle[i] + frame.phase * pool.spin[i] * 0.4f
    val path = frame.facetPath
    path.reset()
    for (vertex in 0..3) {
      val angle = rot + vertex * TAU / 4f
      val reach = if (vertex % 2 == 0) shardSize else shardSize * 0.42f
      val px = shardCenter.x + cos(angle) * reach
      val py = shardCenter.y + sin(angle) * reach
      if (vertex == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(
      path,
      color = lerp(frame.colorAt(pool.bandPos[i]), Color.White, depth * 0.4f),
      alpha = (0.12f + 0.80f * depth) * (0.45f + 0.55f * band),
    )
  }

  // Tap/beat shock ring racing down the tunnel.
  if (pool.shockAge < 0.8f) {
    val progress = (pool.shockAge / 0.8f).coerceIn(0f, 1f)
    val radius = minDim * (0.04f + 0.85f * progress * progress)
    val path = frame.facetPath
    path.reset()
    for (vertex in 0..sides) {
      val angle = railRotation + (vertex % sides).toFloat() / sides * TAU
      val px = center.x + cos(angle) * radius
      val py = center.y + sin(angle) * radius
      if (vertex == 0) path.moveTo(px, py) else path.lineTo(px, py)
    }
    path.close()
    drawPath(
      path,
      color = Color.White,
      alpha = (1f - progress) * 0.75f * pool.shockPower,
      style = Stroke(width = (minDim * 0.009f).coerceAtLeast(1.4f), cap = StrokeCap.Round),
    )
  }

  // Light at the end of the tunnel.
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(
          Color.White,
          lerp(frame.color(1), Color.White, 0.45f),
          frame.color(0).copy(alpha = 0f),
        ),
        center = center,
        radius = minDim * (0.075f + 0.030f * frame.level + 0.055f * frame.beat),
      ),
    radius = minDim * (0.075f + 0.030f * frame.level + 0.055f * frame.beat),
    center = center,
  )
  drawVignette(frame)
}

/**
 * Circuit Pulse: charge pulses racing along glowing circuit traces between
 * chips. The beat fires a surge wave out of the centre chip; the finger
 * charges the traces near it (they brighten and their pulses speed up);
 * tap overcharges a burst that races outward.
 */
private fun DrawScope.drawCircuitPulse(frame: PremiumFrame) {
  val pool = frame.pool
  val minDim = size.minDimension
  val touch = frame.touch
  val center = Offset(size.width / 2f, size.height / 2f)
  val rows = 7
  val cols = 7
  val rowSpacing = minDim * 0.13f * pool.hRatio.coerceAtMost(1.25f)
  val colSpacing = minDim * 0.13f * pool.wRatio.coerceAtMost(1.5f)
  fun rowY(row: Int): Float = center.y + (row - 3) * rowSpacing
  fun colX(col: Int): Float = center.x + (col - 3) * colSpacing

  drawGradientGlow(
    frame,
    center,
    minDim * 0.60f,
    strength = 0.4f + 0.7f * frame.level + 0.6f * frame.beat,
  )

  // Surge wavefront distance from the centre (beat/tap), in min-dim units.
  val surgeRadius =
    if (pool.shockAge < 1.0f) pool.shockAge * 0.85f else -1f

  fun traceAlpha(fraction: Float, distanceFromCenter: Float, touchDistance: Float): Float {
    var alpha = 0.14f + 0.42f * frame.bandAt(fraction) + 0.18f * frame.level
    if (surgeRadius >= 0f) {
      alpha += exp(-abs(distanceFromCenter - surgeRadius) * 7f) * 0.55f * pool.shockPower
    }
    if (touch != null && touch.strength > 0.01f) {
      alpha += exp(-touchDistance * touchDistance / 0.045f) * touch.strength * 0.55f
    }
    return alpha.coerceAtMost(1f)
  }

  // Horizontal traces with right-angle jogs, like real PCB routing.
  for (row in 0 until rows) {
    val fraction = row.toFloat() / (rows - 1)
    val y = rowY(row)
    val touchDistance =
      if (touch != null) abs(y / size.height - touch.y) * pool.hRatio else 9f
    val alpha = traceAlpha(fraction, abs(row - 3) * 0.13f, touchDistance)
    val color = frame.colorAt(fraction)
    // Dim underlay, then the lit trace.
    drawLine(
      color = color,
      start = Offset(0f, y),
      end = Offset(size.width, y),
      strokeWidth = (minDim * 0.007f).coerceAtLeast(1.6f),
      alpha = alpha * 0.35f,
    )
    drawLine(
      color = lerp(color, Color.White, 0.30f),
      start = Offset(0f, y),
      end = Offset(size.width, y),
      strokeWidth = (minDim * 0.0032f).coerceAtLeast(1f),
      alpha = alpha,
    )
    // Jog stubs dropping to the row below at deterministic columns.
    for (col in 0 until cols) {
      if ((row * 7 + col * 3) % 4 != 0 || row == rows - 1) continue
      drawLine(
        color = color,
        start = Offset(colX(col), y),
        end = Offset(colX(col), rowY(row + 1)),
        strokeWidth = (minDim * 0.0032f).coerceAtLeast(1f),
        alpha = alpha * 0.8f,
      )
    }
  }
  // Vertical traces.
  for (col in 0 until cols) {
    val fraction = col.toFloat() / (cols - 1)
    val x = colX(col)
    val touchDistance =
      if (touch != null) abs(x / size.width - touch.x) * pool.wRatio else 9f
    val alpha = traceAlpha(fraction, abs(col - 3) * 0.13f, touchDistance) * 0.85f
    drawLine(
      color = lerp(frame.colorAt(fraction), Color.White, 0.22f),
      start = Offset(x, 0f),
      end = Offset(x, size.height),
      strokeWidth = (minDim * 0.0032f).coerceAtLeast(1f),
      alpha = alpha,
    )
  }
  // Solder nodes at a deterministic subset of crossings.
  for (row in 0 until rows) {
    for (col in 0 until cols) {
      if ((row * 5 + col * 7) % 3 != 0) continue
      val nodeDistance = sqrt(
        ((col - 3) * 0.13f) * ((col - 3) * 0.13f) +
          ((row - 3) * 0.13f) * ((row - 3) * 0.13f),
      )
      val band = frame.bandAt((row + col).toFloat() / (rows + cols - 2))
      drawCircle(
        color = lerp(frame.colorAt(col.toFloat() / (cols - 1)), Color.White, 0.45f),
        radius = (minDim * 0.006f * (0.7f + 0.7f * band)).coerceAtLeast(1.2f),
        center = Offset(colX(col), rowY(row)),
        alpha = traceAlpha(band, nodeDistance, 9f),
      )
    }
  }

  // Chips at fixed crossings: dark body, pins, glowing core.
  val chipSpots = listOf(1 to 1, 5 to 1, 1 to 5, 5 to 5, 3 to 0, 0 to 3, 6 to 3, 3 to 6)
  for ((col, row) in chipSpots) {
    val chipCenter = Offset(colX(col), rowY(row))
    val chipSize = minDim * 0.075f
    val band = frame.bandAt((col + row).toFloat() / 12f)
    drawRoundRect(
      color = if (frame.isLight) Color(0xFF2A2D38) else Color(0xFF14161F),
      topLeft = Offset(chipCenter.x - chipSize / 2f, chipCenter.y - chipSize / 2f),
      size = Size(chipSize, chipSize),
      cornerRadius = CornerRadius(chipSize * 0.18f, chipSize * 0.18f),
      alpha = 0.92f,
    )
    drawRoundRect(
      color = frame.colorAt(col.toFloat() / (cols - 1)),
      topLeft = Offset(chipCenter.x - chipSize / 2f, chipCenter.y - chipSize / 2f),
      size = Size(chipSize, chipSize),
      cornerRadius = CornerRadius(chipSize * 0.18f, chipSize * 0.18f),
      alpha = 0.35f + 0.55f * band,
      style = Stroke(width = (minDim * 0.003f).coerceAtLeast(1f)),
    )
    drawCircle(
      color = lerp(frame.colorAt(row.toFloat() / (rows - 1)), Color.White, 0.55f),
      radius = chipSize * (0.14f + 0.12f * band + 0.10f * frame.beat),
      center = chipCenter,
      alpha = 0.55f + 0.45f * band,
    )
  }

  // Charge pulses racing along the lanes, with a fading trail.
  for (i in 0 until pool.count) {
    val band = frame.bandAt(pool.bandPos[i])
    val head = poolPoint(pool.x[i], pool.y[i])
    val speed = sqrt(pool.vx[i] * pool.vx[i] + pool.vy[i] * pool.vy[i])
    val trailLength = (0.05f + speed * 0.16f) * minDim
    val dirX = if (speed > 0.001f) pool.vx[i] / speed else 0f
    val dirY = if (speed > 0.001f) pool.vy[i] / speed else 0f
    val color = frame.colorAt(pool.bandPos[i])
    drawLine(
      color = color,
      start = Offset(head.x - dirX * trailLength, head.y - dirY * trailLength),
      end = head,
      strokeWidth = (minDim * 0.006f * pool.sizeSeed[i]).coerceAtLeast(1.2f),
      cap = StrokeCap.Round,
      alpha = 0.22f + 0.55f * band,
    )
    drawCircle(
      color = color.copy(alpha = 0.30f),
      radius = (minDim * 0.011f * pool.sizeSeed[i]).coerceAtLeast(2f),
      center = head,
      alpha = 0.35f + 0.55f * band,
    )
    drawCircle(
      color = Color.White,
      radius = (minDim * 0.0048f * pool.sizeSeed[i] * (0.7f + 0.6f * band)).coerceAtLeast(1.1f),
      center = head,
      alpha = 0.55f + 0.45f * band,
    )
  }

  // Centre processor: the heart every surge fires from.
  val coreSize = minDim * (0.150f + 0.020f * frame.level + 0.035f * frame.beat)
  drawRoundRect(
    color = if (frame.isLight) Color(0xFF232633) else Color(0xFF10121B),
    topLeft = Offset(center.x - coreSize / 2f, center.y - coreSize / 2f),
    size = Size(coreSize, coreSize),
    cornerRadius = CornerRadius(coreSize * 0.20f, coreSize * 0.20f),
    alpha = 0.96f,
  )
  drawRoundRect(
    brush =
      Brush.linearGradient(
        colors = listOf(frame.color(0), frame.color(1), frame.color(2)),
        start = Offset(center.x - coreSize / 2f, center.y - coreSize / 2f),
        end = Offset(center.x + coreSize / 2f, center.y + coreSize / 2f),
      ),
    topLeft = Offset(center.x - coreSize / 2f, center.y - coreSize / 2f),
    size = Size(coreSize, coreSize),
    cornerRadius = CornerRadius(coreSize * 0.20f, coreSize * 0.20f),
    alpha = 0.65f + 0.35f * frame.beat,
    style = Stroke(width = (minDim * 0.005f).coerceAtLeast(1.4f)),
  )
  // Pins around the core.
  val pins = 6
  for (pin in 0 until pins) {
    val offset = (pin.toFloat() / (pins - 1) - 0.5f) * coreSize * 0.78f
    val pinLength = coreSize * 0.16f
    drawLine(
      color = lerp(frame.color(1), Color.White, 0.4f),
      start = Offset(center.x + offset, center.y - coreSize / 2f),
      end = Offset(center.x + offset, center.y - coreSize / 2f - pinLength),
      strokeWidth = (minDim * 0.004f).coerceAtLeast(1f),
      alpha = (0.5f + 0.5f * frame.level).coerceAtMost(1f),
    )
    drawLine(
      color = lerp(frame.color(1), Color.White, 0.4f),
      start = Offset(center.x + offset, center.y + coreSize / 2f),
      end = Offset(center.x + offset, center.y + coreSize / 2f + pinLength),
      strokeWidth = (minDim * 0.004f).coerceAtLeast(1f),
      alpha = (0.5f + 0.5f * frame.level).coerceAtMost(1f),
    )
    drawLine(
      color = lerp(frame.color(1), Color.White, 0.4f),
      start = Offset(center.x - coreSize / 2f, center.y + offset),
      end = Offset(center.x - coreSize / 2f - pinLength, center.y + offset),
      strokeWidth = (minDim * 0.004f).coerceAtLeast(1f),
      alpha = (0.5f + 0.5f * frame.level).coerceAtMost(1f),
    )
    drawLine(
      color = lerp(frame.color(1), Color.White, 0.4f),
      start = Offset(center.x + coreSize / 2f, center.y + offset),
      end = Offset(center.x + coreSize / 2f + pinLength, center.y + offset),
      strokeWidth = (minDim * 0.004f).coerceAtLeast(1f),
      alpha = (0.5f + 0.5f * frame.level).coerceAtMost(1f),
    )
  }
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(
          Color.White,
          lerp(frame.color(1), Color.White, 0.35f),
          frame.color(0).copy(alpha = 0f),
        ),
        center = center,
        radius = coreSize * (0.34f + 0.16f * frame.beat),
      ),
    radius = coreSize * (0.34f + 0.16f * frame.beat),
    center = center,
  )
  drawVignette(frame)
}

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
    // Light scrim: the running visualizer behind the sheet is the real preview.
    scrimAlpha = 0.22f,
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
              text = stringResource(R.string.audio_visualizer_immersive_title),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.audio_visualizer_immersive_subtitle),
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
      Spacer(modifier = Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.audio_visualizer_touch_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      Spacer(modifier = Modifier.height(10.dp))

      BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val columns =
          when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 560.dp -> 3
            else -> 2
          }
        // Cap the grid so the sheet stays compact; extra rows scroll, never clip.
        val gridMaxHeight = min(372f, (maxHeight.value * 0.58f).coerceAtLeast(200f)).dp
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
  val displayName = premiumStyleDisplayName(style)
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
          contentDescription = displayName
        }
        .padding(horizontal = 10.dp, vertical = 10.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(contentAlignment = Alignment.TopEnd) {
      Canvas(modifier = Modifier.fillMaxWidth().height(56.dp)) {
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
        val radius = sqrt(random.nextFloat()) * minDim * 0.46f
        drawCircle(
          color = tone(random.nextInt(3)),
          radius = 1.2f + random.nextFloat() * 2.2f,
          center = Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius),
          alpha = 0.45f + random.nextFloat() * 0.55f,
        )
      }
    }
    AudioVisualizerStyle.NeonRing -> {
      // Neon Horizon: sliced sun over a perspective grid.
      val horizonY = size.height * 0.46f
      val sunR = minDim * 0.30f
      repeat(6) { s ->
        val t = s / 5f
        val sliceY = horizonY - sunR * 0.55f - sunR + t * sunR * 2f
        val dy = (sliceY - (horizonY - sunR * 0.55f)) / sunR
        val chord = sunR * sqrt((1f - dy * dy).coerceAtLeast(0f))
        if (chord > 2f) {
          drawRoundRect(
            color = tone(s % 3),
            topLeft = Offset(center.x - chord, sliceY - 2f),
            size = Size(chord * 2f, 3.4f - t * 1.4f),
            cornerRadius = CornerRadius(2f, 2f),
            alpha = 0.95f,
          )
        }
      }
      repeat(7) { v ->
        val t = v / 6f - 0.5f
        drawLine(
          color = tone(v % 3),
          start = Offset(center.x + t * minDim * 0.08f, horizonY),
          end = Offset(center.x + t * size.width * 2f, size.height),
          strokeWidth = 1.4f,
          alpha = 0.7f,
        )
      }
      repeat(4) { r ->
        val progress = (r + 1) / 5f
        val y = horizonY + progress * progress * (size.height - horizonY)
        drawLine(
          color = tone(r % 3),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1f + progress * 1.6f,
          alpha = 0.35f + 0.6f * progress,
        )
      }
    }
    AudioVisualizerStyle.Orbital -> {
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
        val amp = 0.4f + 0.6f * abs(sin(i * 1.7f))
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
    AudioVisualizerStyle.Blob -> {
      // Molten Metaballs: glossy blobs joined by liquid bridges.
      val blobs =
        listOf(
          Triple(0.30f, 0.62f, 0.20f),
          Triple(0.52f, 0.40f, 0.26f),
          Triple(0.74f, 0.66f, 0.17f),
          Triple(0.66f, 0.24f, 0.12f),
        )
      for (a in blobs.indices) {
        for (b in a + 1 until blobs.size) {
          drawLine(
            color = tone((a + b) % 3),
            start = Offset(size.width * blobs[a].first, size.height * blobs[a].second),
            end = Offset(size.width * blobs[b].first, size.height * blobs[b].second),
            strokeWidth = minDim * 0.10f,
            cap = StrokeCap.Round,
            alpha = 0.45f,
          )
        }
      }
      blobs.forEachIndexed { index, blob ->
        val blobCenter = Offset(size.width * blob.first, size.height * blob.second)
        val radius = minDim * blob.third
        drawCircle(
          brush =
            Brush.radialGradient(
              colors =
                listOf(
                  lerp(tone(index), Color.White, 0.6f),
                  tone(index),
                  lerp(tone(index), Color.Black, 0.25f),
                ),
              center = Offset(blobCenter.x - radius * 0.35f, blobCenter.y - radius * 0.4f),
              radius = radius * 1.5f,
            ),
          radius = radius,
          center = blobCenter,
        )
        drawCircle(
          color = Color.White,
          radius = radius * 0.22f,
          center = Offset(blobCenter.x - radius * 0.38f, blobCenter.y - radius * 0.42f),
          alpha = 0.7f,
        )
      }
    }
    AudioVisualizerStyle.Galaxy -> {
      // Spiral Galaxy: three arms of stars around a bright core.
      val random = Random(11)
      repeat(64) { i ->
        val arm = i % 3
        val r = random.nextFloat()
        val angle = arm * TAU / 3f + r * 3.6f + (random.nextFloat() - 0.5f) * 0.35f
        val distance = (0.08f + 0.92f * r) * minDim * 0.48f
        drawCircle(
          color = if (random.nextInt(3) == 0) Color.White else tone(arm),
          radius = 0.9f + random.nextFloat() * 1.9f * (1f - r * 0.5f),
          center =
            Offset(
              center.x + cos(angle) * distance,
              center.y + sin(angle) * distance * 0.82f,
            ),
          alpha = 0.45f + random.nextFloat() * 0.55f,
        )
      }
      drawCircle(
        brush =
          Brush.radialGradient(
            colors = listOf(Color.White, tone(1), Color.Transparent),
            center = center,
            radius = minDim * 0.20f,
          ),
        radius = minDim * 0.20f,
        center = center,
      )
    }
    AudioVisualizerStyle.Aurora -> {
      // Aurora Curtains: wavy translucent bands hanging from the top.
      for (layer in 2 downTo 0) {
        val baseY = size.height * (0.42f + 0.16f * layer)
        val curtain = Path()
        curtain.moveTo(0f, 0f)
        curtain.lineTo(size.width, 0f)
        repeat(25) { s ->
          val fraction = 1f - s / 24f
          curtain.lineTo(
            fraction * size.width,
            baseY + sin(fraction * TAU * 1.4f + layer * 1.9f) * size.height * 0.10f,
          )
        }
        curtain.close()
        drawPath(
          curtain,
          brush =
            Brush.verticalGradient(
              colors =
                listOf(
                  tone(layer).copy(alpha = 0.08f),
                  tone(layer).copy(alpha = 0.55f),
                  Color.Transparent,
                ),
              startY = 0f,
              endY = baseY + size.height * 0.22f,
            ),
        )
      }
      repeat(16) { r ->
        val fraction = r / 15f
        drawLine(
          color = lerp(tone(0), Color.White, 0.4f),
          start = Offset(fraction * size.width, size.height * 0.06f),
          end =
            Offset(
              fraction * size.width,
              size.height * 0.42f +
                sin(fraction * TAU * 1.4f) * size.height * 0.10f,
            ),
          strokeWidth = 1.2f,
          alpha = 0.18f + 0.3f * abs(sin(r * 1.7f)),
        )
      }
    }
    AudioVisualizerStyle.Spectrum -> {
      // Prism Spectrum: glossy bars, peak caps, floor reflection.
      val bars = 11
      val baseY = size.height * 0.78f
      val slot = size.width / bars
      for (b in 0 until bars) {
        val amp = 0.25f + 0.75f * abs(sin(b * 1.35f + 0.4f))
        val barH = amp * size.height * 0.62f
        val barW = slot * 0.60f
        val left = slot * b + (slot - barW) / 2f
        drawRoundRect(
          color = tone(b % 3),
          topLeft = Offset(left, baseY + 2f),
          size = Size(barW, barH * 0.32f),
          cornerRadius = CornerRadius(2f, 2f),
          alpha = 0.28f,
        )
        drawRoundRect(
          brush =
            Brush.verticalGradient(
              colors = listOf(lerp(tone(b % 3), Color.White, 0.5f), tone(b % 3)),
              startY = baseY - barH,
              endY = baseY,
            ),
          topLeft = Offset(left, baseY - barH),
          size = Size(barW, barH),
          cornerRadius = CornerRadius(barW * 0.3f, barW * 0.3f),
        )
        drawRoundRect(
          color = Color.White,
          topLeft = Offset(left, baseY - barH - 4f),
          size = Size(barW, 2f),
          cornerRadius = CornerRadius(1f, 1f),
          alpha = 0.9f,
        )
      }
    }
    AudioVisualizerStyle.Sakura -> {
      // Silk Waveform: layered ribbons following a wave shape.
      for (layer in 2 downTo 0) {
        val ribbon = Path()
        val segments = 28
        val centreY = size.height * (0.50f + (layer - 1) * 0.07f)
        for (seg in 0..segments) {
          val t = seg.toFloat() / segments
          val x = size.width * t
          val y = centreY + sin(t * TAU * 1.6f + layer * 1.2f) * size.height * 0.20f *
            sin(t * PI.toFloat())
          val half = minDim * (0.035f + 0.03f * layer) * sin(t * PI.toFloat()).coerceAtLeast(0.15f)
          if (seg == 0) ribbon.moveTo(x, y - half) else ribbon.lineTo(x, y - half)
        }
        for (seg in segments downTo 0) {
          val t = seg.toFloat() / segments
          val x = size.width * t
          val y = centreY + sin(t * TAU * 1.6f + layer * 1.2f) * size.height * 0.20f *
            sin(t * PI.toFloat())
          val half = minDim * (0.035f + 0.03f * layer) * sin(t * PI.toFloat()).coerceAtLeast(0.15f)
          ribbon.lineTo(x, y + half)
        }
        ribbon.close()
        drawPath(
          ribbon,
          brush =
            Brush.verticalGradient(
              colors = listOf(lerp(tone(layer), Color.White, 0.5f), tone(layer)),
              startY = centreY - size.height * 0.25f,
              endY = centreY + size.height * 0.25f,
            ),
          alpha = 0.95f - 0.18f * layer,
        )
      }
    }
    AudioVisualizerStyle.InkLines -> {
      // Ember Rise: glowing bed, embers climbing and cooling.
      val bedY = size.height * 0.92f
      drawOval(
        brush =
          Brush.radialGradient(
            colors = listOf(Color(0xFFFF9A3C).copy(alpha = 0.75f), Color.Transparent),
            center = Offset(center.x, bedY),
            radius = size.width * 0.55f,
          ),
        topLeft = Offset(-size.width * 0.05f, bedY - size.height * 0.22f),
        size = Size(size.width * 1.1f, size.height * 0.36f),
      )
      val random = Random(41)
      repeat(36) {
        val x = random.nextFloat() * size.width
        val heightFrac = random.nextFloat()
        val y = bedY - heightFrac * size.height * 0.85f
        val heat = 1f - heightFrac
        drawLine(
          color = lerp(Color(0xFFD64533), Color(0xFFFFE9B8), heat),
          start = Offset(x, y + minDim * 0.05f),
          end = Offset(x, y),
          strokeWidth = 1.6f,
          cap = StrokeCap.Round,
          alpha = 0.35f + 0.65f * heat,
        )
        drawCircle(
          color = lerp(Color(0xFFFF9A3C), Color.White, heat * 0.7f),
          radius = 1f + random.nextFloat() * 2f * heat,
          center = Offset(x, y),
          alpha = 0.45f + 0.55f * heat,
        )
      }
    }
    AudioVisualizerStyle.Halftone -> {
      // Prism Lattice: staggered diamond tiles, sizes/flips by column.
      val cols = 9
      val rows = 5
      val spacingX = size.width / cols
      val spacingY = size.height / rows
      for (row in 0 until rows) {
        for (col in 0 until cols) {
          val cx = spacingX * (col + 0.5f) + if (row % 2 == 0) 0f else spacingX * 0.5f
          val cy = spacingY * (row + 0.5f)
          val energy = 0.35f + 0.65f * abs(sin(col * 0.95f + row * 0.6f))
          val flip = abs(cos(col * 0.8f + row * 1.1f)).coerceAtLeast(0.18f)
          val halfW = spacingX * 0.46f * energy * flip
          val halfH = spacingY * 0.46f * energy
          val tile = Path()
          tile.moveTo(cx, cy - halfH)
          tile.lineTo(cx + halfW, cy)
          tile.lineTo(cx, cy + halfH)
          tile.lineTo(cx - halfW, cy)
          tile.close()
          drawPath(
            tile,
            brush =
              Brush.verticalGradient(
                colors = listOf(lerp(tone((col + row) % 3), Color.White, 0.45f), tone((col + row) % 3)),
                startY = cy - halfH,
                endY = cy + halfH,
              ),
            alpha = 0.45f + 0.55f * energy,
          )
        }
      }
    }
    AudioVisualizerStyle.Cuboid -> {
      // Sakura Drift: branch, blossoms and falling notched petals.
      val branch = Path()
      branch.moveTo(size.width * 1.02f, 0f)
      branch.quadraticTo(
        size.width * 0.78f,
        size.height * 0.16f,
        size.width * 0.52f,
        size.height * 0.20f,
      )
      drawPath(
        branch,
        color = Color(0xFF4A2C3A),
        alpha = 0.9f,
        style = Stroke(width = 3f, cap = StrokeCap.Round),
      )
      repeat(6) { c ->
        val t = c / 5f
        val cluster = Offset(
          size.width * (0.94f - 0.40f * t),
          size.height * (0.05f + 0.14f * sin(t * PI.toFloat())),
        )
        repeat(5) { p ->
          val petalAngle = p * TAU / 5f + c * 0.7f
          drawCircle(
            color = lerp(Color(0xFFFFE3EE), Color(0xFFF7A8C4), 0.55f),
            radius = minDim * 0.045f,
            center =
              Offset(
                cluster.x + cos(petalAngle) * minDim * 0.045f,
                cluster.y + sin(petalAngle) * minDim * 0.045f,
              ),
            alpha = 0.95f,
          )
        }
        drawCircle(color = Color(0xFFFFD166), radius = minDim * 0.022f, center = cluster)
      }
      val random = Random(53)
      repeat(14) {
        val petalCenter = Offset(
          random.nextFloat() * size.width,
          size.height * (0.30f + 0.65f * random.nextFloat()),
        )
        val length = minDim * (0.09f + 0.07f * random.nextFloat())
        val width = length * 0.42f
        val rot = random.nextFloat() * TAU
        val cosR = cos(rot)
        val sinR = sin(rot)
        fun px(lx: Float, ly: Float): Float = petalCenter.x + lx * cosR - ly * sinR
        fun py(lx: Float, ly: Float): Float = petalCenter.y + lx * sinR + ly * cosR
        val petal = Path()
        petal.moveTo(px(0f, length * 0.5f), py(0f, length * 0.5f))
        petal.quadraticTo(
          px(-width, 0f),
          py(-width, 0f),
          px(-width * 0.38f, -length * 0.5f),
          py(-width * 0.38f, -length * 0.5f),
        )
        petal.lineTo(px(0f, -length * 0.34f), py(0f, -length * 0.34f))
        petal.lineTo(px(width * 0.38f, -length * 0.5f), py(width * 0.38f, -length * 0.5f))
        petal.quadraticTo(
          px(width, 0f),
          py(width, 0f),
          px(0f, length * 0.5f),
          py(0f, length * 0.5f),
        )
        petal.close()
        drawPath(
          petal,
          color = lerp(Color(0xFFFFE3EE), Color(0xFFF7A8C4), random.nextFloat()),
          alpha = 0.95f,
        )
      }
    }
    AudioVisualizerStyle.MandalaBloom -> {
      // Mandala Bloom: two rings of petals around a bright gem.
      for (ring in 1 downTo 0) {
        val petals = if (ring == 0) 10 else 16
        val baseRadius = minDim * (0.10f + 0.13f * ring)
        for (petal in 0 until petals) {
          val fraction = petal.toFloat() / petals
          val angle = fraction * TAU + ring * 0.4f
          val length = minDim * (0.20f - 0.04f * ring) * (0.65f + 0.5f * abs(sin(petal * 1.7f)))
          val dirX = cos(angle)
          val dirY = sin(angle)
          val baseX = center.x + dirX * baseRadius
          val baseY = center.y + dirY * baseRadius
          val tipX = center.x + dirX * (baseRadius + length)
          val tipY = center.y + dirY * (baseRadius + length)
          val midX = center.x + dirX * (baseRadius + length * 0.5f)
          val midY = center.y + dirY * (baseRadius + length * 0.5f)
          val width = length * 0.34f
          val path = Path()
          path.moveTo(baseX, baseY)
          path.quadraticTo(midX - dirY * width, midY + dirX * width, tipX, tipY)
          path.quadraticTo(midX + dirY * width, midY - dirX * width, baseX, baseY)
          path.close()
          drawPath(path, color = tone((petal + ring) % 3), alpha = 0.85f)
        }
      }
      drawCircle(color = Color.White, radius = minDim * 0.09f, center = center)
      drawCircle(color = tone(1), radius = minDim * 0.055f, center = center)
    }
    AudioVisualizerStyle.JellyfishDrift -> {
      // Abyssal Jellyfish: two translucent bells with trailing tentacles.
      val jellies = listOf(Triple(0.36f, 0.34f, 0.20f), Triple(0.68f, 0.52f, 0.14f))
      jellies.forEachIndexed { index, jelly ->
        val bellCenter = Offset(size.width * jelly.first, size.height * jelly.second)
        val bellW = minDim * jelly.third
        val bellH = bellW * 0.85f
        val rimY = bellCenter.y + bellH * 0.4f
        repeat(6) { t ->
          val offset = (t / 5f - 0.5f) * bellW * 1.5f
          val strand = Path()
          strand.moveTo(bellCenter.x + offset, rimY)
          strand.quadraticTo(
            bellCenter.x + offset + sin(t * 1.6f) * bellW * 0.22f,
            rimY + bellH * 1.1f,
            bellCenter.x + offset * 0.8f,
            rimY + bellH * 2.0f,
          )
          drawPath(
            strand,
            color = lerp(tone(index), Color.White, 0.3f),
            alpha = 0.65f,
            style = Stroke(width = 1.6f, cap = StrokeCap.Round),
          )
        }
        val bell = Path()
        bell.moveTo(bellCenter.x - bellW, rimY)
        bell.quadraticTo(
          bellCenter.x - bellW * 0.9f,
          bellCenter.y - bellH,
          bellCenter.x,
          bellCenter.y - bellH,
        )
        bell.quadraticTo(
          bellCenter.x + bellW * 0.9f,
          bellCenter.y - bellH,
          bellCenter.x + bellW,
          rimY,
        )
        bell.quadraticTo(bellCenter.x, rimY + bellH * 0.28f, bellCenter.x - bellW, rimY)
        bell.close()
        drawPath(
          bell,
          brush =
            Brush.verticalGradient(
              colors = listOf(
                lerp(tone(index), Color.White, 0.6f).copy(alpha = 0.85f),
                tone(index).copy(alpha = 0.35f),
              ),
              startY = bellCenter.y - bellH,
              endY = rimY,
            ),
        )
        drawCircle(
          color = Color.White,
          radius = bellW * 0.20f,
          center = Offset(bellCenter.x, bellCenter.y - bellH * 0.35f),
          alpha = 0.75f,
        )
      }
    }
    AudioVisualizerStyle.PrismTunnel -> {
      // Prism Tunnel: hexagons shrinking to a bright vanishing point.
      repeat(6) { ring ->
        val depth = ring / 5f
        val radius = minDim * (0.06f + 0.44f * depth * depth)
        val rotation = depth * 0.7f
        val path = Path()
        repeat(7) { vertex ->
          val angle = rotation + (vertex % 6) / 6f * TAU
          val px = center.x + cos(angle) * radius
          val py = center.y + sin(angle) * radius
          if (vertex == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        drawPath(
          path,
          color = tone(ring % 3),
          alpha = 0.35f + 0.65f * depth,
          style = Stroke(width = 1f + 2.4f * depth, cap = StrokeCap.Round),
        )
      }
      drawCircle(color = Color.White, radius = minDim * 0.055f, center = center)
    }
    AudioVisualizerStyle.CircuitPulse -> {
      // Circuit Pulse: traces, nodes and a centre chip with a glowing core.
      repeat(5) { row ->
        val y = size.height * (0.14f + row * 0.18f)
        drawLine(
          color = tone(row % 3),
          start = Offset(0f, y),
          end = Offset(size.width, y),
          strokeWidth = 1.6f,
          alpha = 0.75f,
        )
      }
      repeat(5) { col ->
        val x = size.width * (0.12f + col * 0.19f)
        drawLine(
          color = tone(col % 3),
          start = Offset(x, 0f),
          end = Offset(x, size.height),
          strokeWidth = 1.6f,
          alpha = 0.6f,
        )
      }
      val random = Random(67)
      repeat(10) {
        drawCircle(
          color = Color.White,
          radius = 1.8f,
          center = Offset(random.nextFloat() * size.width, random.nextFloat() * size.height),
          alpha = 0.9f,
        )
      }
      val chip = minDim * 0.34f
      drawRoundRect(
        color = Color(0xFF14161F),
        topLeft = Offset(center.x - chip / 2f, center.y - chip / 2f),
        size = Size(chip, chip),
        cornerRadius = CornerRadius(chip * 0.2f, chip * 0.2f),
      )
      drawRoundRect(
        color = tone(1),
        topLeft = Offset(center.x - chip / 2f, center.y - chip / 2f),
        size = Size(chip, chip),
        cornerRadius = CornerRadius(chip * 0.2f, chip * 0.2f),
        style = Stroke(width = 2f),
      )
      drawCircle(color = Color.White, radius = chip * 0.16f, center = center)
      drawCircle(color = tone(1), radius = chip * 0.10f, center = center)
    }
    // v14: every themed style gets its OWN mini motif (the old shared
    // sunburst made all fifteen look identical in the sheet).
    AudioVisualizerStyle.HackerCodeRain -> {
      val random = Random(101)
      repeat(9) { col ->
        val x = size.width * (0.08f + col * 0.105f)
        val headY = size.height * (0.25f + random.nextFloat() * 0.65f)
        repeat(5) { r ->
          val y = headY - r * minDim * 0.13f
          if (y > 0f) drawRoundRect(
            if (r == 0) Color.White else tone(col % 3),
            Offset(x - minDim * 0.035f, y), Size(minDim * 0.07f, minDim * 0.09f),
            CornerRadius(minDim * 0.03f), alpha = 1f - r * 0.18f,
          )
        }
      }
    }
    AudioVisualizerStyle.HackerGlitchCore -> {
      repeat(3) { layer ->
        drawCircle(
          listOf(Color(0xFFFF2E63), tone(1), Color(0xFF00E5FF))[layer],
          minDim * 0.30f,
          Offset(center.x + (layer - 1) * minDim * 0.07f, center.y - (layer - 1) * minDim * 0.04f),
          alpha = 0.8f, style = Stroke(minDim * 0.06f),
        )
      }
      drawCircle(Color.White, minDim * 0.11f, center)
      repeat(5) { i ->
        val y = size.height * (0.15f + i * 0.18f)
        val len = size.width * (0.3f + 0.12f * abs(sin(i * 2.7f)))
        drawLine(tone(i % 3), Offset(center.x - len / 2 + (i % 2) * minDim * 0.08f, y),
          Offset(center.x + len / 2, y), minDim * 0.045f, StrokeCap.Round, alpha = 0.85f)
      }
    }
    AudioVisualizerStyle.HackerFirewall -> {
      // Shield outline over a lit hex-ish grid.
      repeat(4) { row -> repeat(6) { col ->
        val x = size.width * (0.1f + col * 0.16f); val y = size.height * (0.18f + row * 0.22f)
        drawRoundRect(tone((row + col) % 3), Offset(x, y), Size(minDim * 0.13f, minDim * 0.13f),
          CornerRadius(minDim * 0.04f), alpha = if ((row + col) % 3 == 0) 0.95f else 0.35f,
          style = Stroke(minDim * 0.035f))
      } }
      val shield = Path().apply {
        moveTo(center.x, size.height * 0.08f)
        quadraticTo(size.width * 0.78f, size.height * 0.18f, size.width * 0.74f, size.height * 0.52f)
        quadraticTo(size.width * 0.70f, size.height * 0.84f, center.x, size.height * 0.96f)
        quadraticTo(size.width * 0.30f, size.height * 0.84f, size.width * 0.26f, size.height * 0.52f)
        quadraticTo(size.width * 0.22f, size.height * 0.18f, center.x, size.height * 0.08f)
        close()
      }
      drawPath(shield, Color.White, alpha = 0.95f, style = Stroke(minDim * 0.055f, cap = StrokeCap.Round))
      drawCircle(tone(1), minDim * 0.09f, center)
    }
    AudioVisualizerStyle.HackerBinaryStorm -> {
      val random = Random(103)
      repeat(26) { i ->
        val x = random.nextFloat() * size.width; val y = random.nextFloat() * size.height
        val r = minDim * (0.05f + random.nextFloat() * 0.06f)
        if (i % 2 == 0) {
          drawLine(tone(i % 3), Offset(x, y - r), Offset(x, y + r), r * 0.45f, StrokeCap.Round)
          drawLine(tone(i % 3), Offset(x - r * 0.6f, y - r * 0.5f), Offset(x, y - r), r * 0.4f, StrokeCap.Round)
        } else drawCircle(tone(i % 3), r * 0.8f, Offset(x, y), style = Stroke(r * 0.45f))
      }
    }
    AudioVisualizerStyle.HackerNeuralNet -> {
      val nodes = listOf(
        0.18f to 0.30f, 0.38f to 0.62f, 0.50f to 0.24f, 0.62f to 0.70f,
        0.82f to 0.34f, 0.30f to 0.85f, 0.72f to 0.88f, 0.50f to 0.50f,
      )
      for (a in nodes.indices) for (b in a + 1 until nodes.size) {
        val dx = nodes[a].first - nodes[b].first; val dy = nodes[a].second - nodes[b].second
        if (dx * dx + dy * dy < 0.16f) drawLine(tone(a % 3),
          Offset(size.width * nodes[a].first, size.height * nodes[a].second),
          Offset(size.width * nodes[b].first, size.height * nodes[b].second),
          minDim * 0.03f, alpha = 0.7f)
      }
      nodes.forEachIndexed { i, n ->
        drawCircle(tone(i % 3), minDim * if (i == 7) 0.11f else 0.065f,
          Offset(size.width * n.first, size.height * n.second))
        drawCircle(Color.White, minDim * 0.028f,
          Offset(size.width * n.first - minDim * 0.02f, size.height * n.second - minDim * 0.02f))
      }
    }
    AudioVisualizerStyle.AnimeSpiritFlame -> {
      repeat(5) { i ->
        val fx = 0.14f + i * 0.18f
        val s2 = minDim * (0.16f + 0.13f * abs(sin(i * 1.9f)))
        val cx = size.width * fx; val cy = size.height * 0.62f
        val flame = Path().apply {
          moveTo(cx, cy - s2 * 1.9f)
          cubicTo(cx + s2, cy - s2 * 0.4f, cx + s2 * 0.85f, cy + s2 * 0.8f, cx, cy + s2)
          cubicTo(cx - s2 * 0.85f, cy + s2 * 0.8f, cx - s2 * 0.8f, cy - s2 * 0.4f, cx, cy - s2 * 1.9f)
          close()
        }
        drawPath(flame, tone(i % 3), alpha = 0.92f)
        drawCircle(Color.White, s2 * 0.30f, Offset(cx, cy + s2 * 0.35f), alpha = 0.95f)
      }
    }
    AudioVisualizerStyle.AnimeStarlightIdol -> {
      for (side in listOf(0f, 1f)) {
        val beam = Path().apply {
          moveTo(size.width * side, 0f)
          lineTo(center.x - minDim * 0.28f, size.height)
          lineTo(center.x + minDim * 0.28f, size.height)
          close()
        }
        drawPath(beam, tone(if (side == 0f) 0 else 2), alpha = 0.30f)
      }
      val random = Random(107)
      repeat(14) { i ->
        val cx = random.nextFloat() * size.width; val cy = random.nextFloat() * size.height
        val r = minDim * (0.05f + random.nextFloat() * 0.07f)
        val star = Path()
        for (k in 0 until 10) {
          val angle = -PI / 2 + k * PI / 5
          val radius = if (k % 2 == 0) r else r * 0.45f
          val x = cx + (cos(angle) * radius).toFloat(); val y = cy + (sin(angle) * radius).toFloat()
          if (k == 0) star.moveTo(x, y) else star.lineTo(x, y)
        }
        star.close(); drawPath(star, if (i % 3 == 0) Color.White else tone(i % 3), alpha = 0.95f)
      }
    }
    AudioVisualizerStyle.AnimeMechaCore -> {
      repeat(3) { ring ->
        val radius = minDim * (0.20f + ring * 0.13f)
        repeat(10 + ring * 4) { seg ->
          val a0 = seg.toFloat() / (10 + ring * 4) * TAU + ring * 0.5f
          val a1 = a0 + TAU / (10 + ring * 4) * 0.62f
          drawLine(tone((seg + ring) % 3),
            Offset(center.x + cos(a0) * radius, center.y + sin(a0) * radius),
            Offset(center.x + cos(a1) * radius, center.y + sin(a1) * radius),
            minDim * 0.05f, StrokeCap.Round, alpha = 0.95f)
        }
      }
      val hex = Path()
      repeat(6) { i ->
        val angle = i * TAU / 6
        val x = center.x + cos(angle) * minDim * 0.17f; val y = center.y + sin(angle) * minDim * 0.17f
        if (i == 0) hex.moveTo(x, y) else hex.lineTo(x, y)
      }
      hex.close(); drawPath(hex, tone(0)); drawCircle(Color.White, minDim * 0.07f, center)
    }
    AudioVisualizerStyle.AnimeKawaiiBubbles -> {
      val random = Random(109)
      repeat(12) { i ->
        val cx = size.width * (0.1f + random.nextFloat() * 0.8f)
        val cy = size.height * (0.15f + random.nextFloat() * 0.7f)
        val r = minDim * (0.09f + random.nextFloat() * 0.12f)
        drawCircle(tone(i % 3), r, Offset(cx, cy), alpha = 0.25f)
        drawCircle(tone(i % 3), r, Offset(cx, cy), alpha = 0.9f, style = Stroke(minDim * 0.035f))
        drawCircle(Color.White, r * 0.24f, Offset(cx - r * 0.35f, cy - r * 0.35f))
      }
      val heart = Path().apply {
        val s2 = minDim * 0.16f
        moveTo(center.x, center.y + s2 * 0.9f)
        cubicTo(center.x - s2 * 1.6f, center.y - s2 * 0.1f, center.x - s2 * 0.8f, center.y - s2 * 1.35f, center.x, center.y - s2 * 0.5f)
        cubicTo(center.x + s2 * 0.8f, center.y - s2 * 1.35f, center.x + s2 * 1.6f, center.y - s2 * 0.1f, center.x, center.y + s2 * 0.9f)
        close()
      }
      drawPath(heart, tone(1))
    }
    AudioVisualizerStyle.AnimeDragonAura -> {
      repeat(3) { ribbon ->
        val path = Path()
        repeat(49) { i ->
          val t = i / 48f
          val angle = t * TAU * 1.6f + ribbon * TAU / 3
          val radius = minDim * (0.10f + 0.34f * t)
          val x = center.x + cos(angle) * radius * 1.25f
          val y = center.y + sin(angle) * radius
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, tone(ribbon), alpha = 0.35f, style = Stroke(minDim * 0.10f, cap = StrokeCap.Round))
        drawPath(path, tone(ribbon), alpha = 0.95f, style = Stroke(minDim * 0.04f, cap = StrokeCap.Round))
      }
      drawCircle(Color.White, minDim * 0.08f, center)
    }
    AudioVisualizerStyle.MangaInkBurst -> {
      val random = Random(113)
      repeat(22) { i ->
        val angle = i / 22f * TAU
        val outer = minDim * (0.24f + 0.24f * abs(sin(i * 2.9f)))
        drawLine(tone(i % 3),
          Offset(center.x + cos(angle) * minDim * 0.12f, center.y + sin(angle) * minDim * 0.12f),
          Offset(center.x + cos(angle) * outer, center.y + sin(angle) * outer),
          minDim * 0.05f, StrokeCap.Round, alpha = 0.95f)
        val dropR = minDim * (0.30f + random.nextFloat() * 0.18f)
        drawCircle(tone(i % 3), minDim * (0.03f + random.nextFloat() * 0.04f),
          Offset(center.x + cos(angle + 0.2f) * dropR, center.y + sin(angle + 0.2f) * dropR))
      }
      drawCircle(tone(1), minDim * 0.13f, center); drawCircle(Color.White, minDim * 0.06f, center)
    }
    AudioVisualizerStyle.MangaSpeedLines -> {
      repeat(36) { i ->
        val angle = i / 36f * TAU
        val inner = minDim * (0.16f + 0.08f * abs(sin(i * 7.3f)))
        drawLine(tone(i % 3),
          Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
          Offset(center.x + cos(angle) * minDim * 0.52f * 1.4f, center.y + sin(angle) * minDim * 0.52f),
          minDim * 0.032f, StrokeCap.Round, alpha = 0.95f)
      }
      drawCircle(Color.White, minDim * 0.075f, center)
    }
    AudioVisualizerStyle.MangaPanelPop -> {
      repeat(3) { row -> repeat(3) { col ->
        val w = size.width * 0.30f; val h = size.height * 0.28f
        val x = size.width * 0.035f + col * (w + size.width * 0.02f)
        val y = size.height * 0.04f + row * (h + size.height * 0.04f)
        drawRoundRect(Color(0xFF0B0F16), Offset(x, y), Size(w, h), CornerRadius(minDim * 0.05f), alpha = 0.9f)
        repeat(4) { b ->
          val barH = h * (0.25f + 0.6f * abs(sin((row * 3 + col) * 1.7f + b * 1.3f)))
          drawRoundRect(tone((row + col + b) % 3),
            Offset(x + w * (0.1f + b * 0.22f), y + h - barH - h * 0.1f),
            Size(w * 0.14f, barH), CornerRadius(minDim * 0.03f))
        }
        drawRoundRect(Color.White, Offset(x, y), Size(w, h), CornerRadius(minDim * 0.05f),
          alpha = 0.95f, style = Stroke(minDim * 0.04f))
      } }
    }
    AudioVisualizerStyle.MangaScreentoneWave -> {
      repeat(9) { row -> repeat(14) { col ->
        val fx = col / 13f; val fy = row / 8f
        val waveY = 0.5f + sin(fx * 9f) * 0.22f
        val density = exp(-(fy - waveY) * (fy - waveY) / 0.03f)
        val r = minDim * (0.02f + 0.075f * density)
        drawCircle(tone(col % 3), r,
          Offset(size.width * fx + if (row % 2 == 0) 0f else size.width / 28f, size.height * fy),
          alpha = 0.35f + 0.65f * density)
      } }
    }
    AudioVisualizerStyle.MangaActionFrame -> {
      drawRoundRect(tone(1), Offset(minDim * 0.06f, minDim * 0.06f),
        Size(size.width - minDim * 0.12f, size.height - minDim * 0.12f),
        CornerRadius(minDim * 0.08f), style = Stroke(minDim * 0.06f))
      val slash = Path()
      repeat(25) { i ->
        val fx = i / 24f
        val x = size.width * (0.08f + 0.84f * fx)
        val y = center.y + sin(fx * TAU * 1.6f) * minDim * 0.20f
        if (i == 0) slash.moveTo(x, y) else slash.lineTo(x, y)
      }
      drawPath(slash, tone(0), alpha = 0.4f, style = Stroke(minDim * 0.11f, cap = StrokeCap.Round))
      drawPath(slash, tone(1), style = Stroke(minDim * 0.05f, cap = StrokeCap.Round))
      drawCircle(Color.White, minDim * 0.06f, center)
    }
    else -> {
      drawCircle(color = tone(1), radius = minDim * 0.16f, center = center)
      drawCircle(color = Color.White, radius = minDim * 0.07f, center = center)
    }
  }
}

/**
 * Hacker / anime / manga visualizer set (owner order 2 Jan 2027): five of
 * each theme, additive to the existing fifteen. Beat drives size, light
 * and speed in every motif (quiet = slow/dim, drop = surge); the finger
 * bends, charges or bursts each scene in its own way. Stateless drawing
 * from the shared frame (bands/wave/time/touch) — no extra simulation, no
 * blur, counts drop on low-end.
 */
private fun DrawScope.drawThemedVisualizer(style: AudioVisualizerStyle, frame: PremiumFrame) {
  val minDim = size.minDimension
  val center = Offset(size.width / 2f, size.height / 2f)
  val touch = frame.touch
  val touchX = (touch?.x ?: 0.5f) * size.width
  val touchY = (touch?.y ?: 0.5f) * size.height
  val touchStrength = touch?.strength ?: 0f
  val energy = (0.35f + frame.level + frame.beat * 0.9f).coerceIn(0.2f, 2.2f)
  drawGradientGlow(frame, center, minDim * 0.62f, strength = 0.35f + 0.65f * frame.level + 0.7f * frame.beat)
  fun band(fraction: Float) = frame.bandAt(fraction)
  fun glowDot(x: Float, y: Float, r: Float, color: Color, alpha: Float = 1f) {
    drawCircle(color.copy(alpha = alpha * 0.28f), r * 2.3f, Offset(x, y))
    drawCircle(color.copy(alpha = alpha), r, Offset(x, y))
    drawCircle(Color.White.copy(alpha = alpha * 0.9f), r * 0.36f, Offset(x - r * 0.25f, y - r * 0.25f))
  }
  fun starShape(cx: Float, cy: Float, r: Float, color: Color, alpha: Float = 1f) {
    val path = Path()
    for (i in 0 until 10) {
      val angle = -PI / 2 + i * PI / 5 + frame.time * 0.15f
      val radius = if (i % 2 == 0) r else r * 0.45f
      val x = cx + (cos(angle) * radius).toFloat()
      val y = cy + (sin(angle) * radius).toFloat()
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color.copy(alpha = alpha))
  }
  fun flameShape(cx: Float, cy: Float, s: Float, color: Color, lean: Float) {
    val path = Path().apply {
      moveTo(cx, cy - s * 1.8f)
      cubicTo(cx + s * (0.95f + lean), cy - s * 0.5f, cx + s * 0.85f, cy + s * 0.8f, cx, cy + s)
      cubicTo(cx - s * 0.85f, cy + s * 0.8f, cx - s * 0.75f, cy - s * 0.4f, cx, cy - s * 1.8f)
      close()
    }
    drawPath(path, color.copy(alpha = 0.88f))
    drawCircle(Color.White.copy(alpha = 0.9f), s * 0.30f, Offset(cx, cy + s * 0.35f))
  }
  fun heartShape(cx: Float, cy: Float, s: Float, color: Color, alpha: Float = 1f) {
    val path = Path().apply {
      moveTo(cx, cy + s * 0.9f)
      cubicTo(cx - s * 1.6f, cy - s * 0.1f, cx - s * 0.8f, cy - s * 1.35f, cx, cy - s * 0.5f)
      cubicTo(cx + s * 0.8f, cy - s * 1.35f, cx + s * 1.6f, cy - s * 0.1f, cx, cy + s * 0.9f)
      close()
    }
    drawPath(path, color.copy(alpha = alpha))
  }

  // v14 hand reaction, shared finish over every themed scene: the finger
  // leaves a glowing comet trail whose width rides drag velocity, tap
  // ripples expand as double rings with spark ticks, and holding charges
  // a rotating dashed ring around the fingertip (spin follows circular
  // dragging). Drawn last so the hand always reads on top.
  fun drawHandAura() {
    val t = touch ?: return
    // Comet trail (oldest -> newest), tapering and fading.
    var prevX = -1f; var prevY = -1f
    for (i in 0 until VisualizerTouch.TRAIL_COUNT) {
      val age = t.trail[i * 3 + 2]
      if (age >= VisualizerTouch.TRAIL_LIFE) { prevX = -1f; continue }
      val px = t.trail[i * 3] * size.width
      val py = t.trail[i * 3 + 1] * size.height
      val fade = 1f - age / VisualizerTouch.TRAIL_LIFE
      val segDx = px - prevX; val segDy = py - prevY
      if (prevX >= 0f && segDx * segDx + segDy * segDy < size.width * size.width * 0.04f) {
        val speed = sqrt(t.velocityX * t.velocityX + t.velocityY * t.velocityY)
        drawLine(
          frame.colorAt(t.trail[i * 3]).copy(alpha = 0.55f * fade),
          Offset(prevX, prevY), Offset(px, py),
          minDim * (0.010f + 0.030f * fade) * (1f + speed * 0.35f), StrokeCap.Round,
        )
        drawLine(
          Color.White.copy(alpha = 0.75f * fade),
          Offset(prevX, prevY), Offset(px, py),
          minDim * 0.006f * fade + 1f, StrokeCap.Round,
        )
      }
      prevX = px; prevY = py
    }
    // Tap ripples: expanding double ring + 8 spark ticks.
    for (i in 0 until VisualizerTouch.RIPPLE_COUNT) {
      val age = t.ripples[i * 4 + 2]
      if (age >= VisualizerTouch.RIPPLE_LIFE) continue
      val progress = age / VisualizerTouch.RIPPLE_LIFE
      val cx = t.ripples[i * 4] * size.width
      val cy = t.ripples[i * 4 + 1] * size.height
      val power = t.ripples[i * 4 + 3]
      val radius = minDim * (0.04f + 0.42f * progress) * (0.6f + 0.6f * power)
      val alpha = (1f - progress) * 0.9f
      drawCircle(frame.color(1).copy(alpha = alpha), radius, Offset(cx, cy),
        style = Stroke(minDim * 0.010f * (1f - progress) + 1f))
      drawCircle(Color.White.copy(alpha = alpha * 0.8f), radius * 0.72f, Offset(cx, cy),
        style = Stroke(minDim * 0.005f + 1f))
      repeat(8) { k ->
        val angle = k * TAU / 8 + t.spinAngle
        drawLine(
          frame.colorAt(k / 8f).copy(alpha = alpha),
          Offset(cx + cos(angle) * radius * 1.02f, cy + sin(angle) * radius * 1.02f),
          Offset(cx + cos(angle) * radius * (1.14f + 0.10f * power), cy + sin(angle) * radius * (1.14f + 0.10f * power)),
          minDim * 0.008f, StrokeCap.Round,
        )
      }
    }
    if (touchStrength > 0.02f) {
      // Fingertip core + charge ring: dashed arcs rotating with spin,
      // swelling with beat so hand and music visibly meet.
      val chargeR = minDim * (0.055f + 0.045f * touchStrength + 0.030f * frame.beat)
      glowDot(touchX, touchY, minDim * 0.020f * touchStrength + minDim * 0.008f, Color.White)
      repeat(12) { k ->
        val a0 = t.spinAngle + frame.time * 1.8f + k * TAU / 12
        val a1 = a0 + TAU / 12 * 0.55f
        drawLine(
          frame.colorAt(k / 12f).copy(alpha = 0.9f * touchStrength),
          Offset(touchX + cos(a0) * chargeR, touchY + sin(a0) * chargeR),
          Offset(touchX + cos(a1) * chargeR, touchY + sin(a1) * chargeR),
          minDim * 0.009f, StrokeCap.Round,
        )
      }
      drawCircle(frame.color(1).copy(alpha = 0.35f * touchStrength), chargeR * 1.7f,
        Offset(touchX, touchY), style = Stroke(minDim * 0.005f))
    }
  }

  when (style) {
    // ── Hacker ────────────────────────────────────────────────────────
    AudioVisualizerStyle.HackerCodeRain -> {
      val cols = if (frame.lowEnd) 18 else 28
      for (c in 0 until cols) {
        val fraction = c.toFloat() / (cols - 1)
        val x = size.width * fraction
        val speed = 0.10f + 0.30f * band(fraction) * energy
        val head = ((frame.time * speed + abs(sin(c * 12.9898f))) % 1.25f) * size.height
        val rows = 13
        for (r in 0 until rows) {
          val y = head - r * minDim * 0.038f
          if (y < -minDim * 0.05f || y > size.height) continue
          val fade = 1f - r.toFloat() / rows
          val nearTouch = touchStrength * exp(-abs(x - touchX) / (minDim * 0.22f))
          val w = minDim * (0.012f + 0.010f * fade) * (1f + nearTouch)
          drawRoundRect(
            if (r == 0) Color.White else frame.colorAt(fraction),
            Offset(x - w / 2, y), Size(w, minDim * 0.030f),
            CornerRadius(w * 0.4f), alpha = (0.15f + 0.85f * fade) * (0.45f + 0.55f * energy.coerceAtMost(1.4f) / 1.4f),
          )
        }
      }
    }
    AudioVisualizerStyle.HackerGlitchCore -> {
      val coreR = minDim * (0.16f + 0.10f * frame.bass + 0.10f * frame.beat)
      for (layer in 0..2) {
        val offset = (layer - 1) * minDim * (0.008f + 0.030f * frame.beat + 0.02f * touchStrength)
        val color = listOf(Color(0xFFFF2E63), frame.color(1), Color(0xFF00E5FF))[layer]
        drawCircle(color.copy(alpha = 0.55f), coreR, Offset(center.x + offset, center.y - offset * 0.6f), style = Stroke(minDim * 0.018f))
      }
      glowDot(center.x, center.y, coreR * 0.42f, frame.color(0))
      val slices = 14
      for (i in 0 until slices) {
        val fraction = i.toFloat() / slices
        val y = size.height * fraction
        val jitter = sin(i * 12.9898f + frame.time * (2f + 6f * frame.beat)) * minDim * (0.01f + 0.05f * band(fraction) * energy)
        val len = size.width * (0.18f + 0.55f * band(fraction))
        drawLine(frame.colorAt(fraction).copy(alpha = 0.75f), Offset(center.x - len / 2 + jitter, y), Offset(center.x + len / 2 + jitter, y), minDim * 0.010f, StrokeCap.Round)
      }
      if (touchStrength > 0.02f) glowDot(touchX, touchY, minDim * 0.03f * touchStrength, Color.White)
    }
    AudioVisualizerStyle.HackerFirewall -> {
      val cols = if (frame.lowEnd) 8 else 12
      val rows = 9
      val cellW = size.width / cols
      val cellH = size.height / rows
      for (row in 0 until rows) {
        for (col in 0 until cols) {
          val fraction = col.toFloat() / (cols - 1)
          val waveFront = ((frame.time * 0.16f * energy + row * 0.07f) % 1.3f)
          val lit = fraction < waveFront && band(fraction) > 0.18f
          val nearTouch = touchStrength * exp(-((col * cellW - touchX) * (col * cellW - touchX) + (row * cellH - touchY) * (row * cellH - touchY)) / (minDim * minDim * 0.08f))
          val alpha = if (lit) 0.35f + 0.6f * band(fraction) else 0.10f
          drawRoundRect(
            frame.colorAt(fraction),
            Offset(col * cellW + cellW * 0.08f, row * cellH + cellH * 0.14f),
            Size(cellW * 0.84f, cellH * 0.72f),
            CornerRadius(minDim * 0.012f),
            alpha = (alpha + nearTouch).coerceAtMost(1f),
            style = if (lit || nearTouch > 0.25f) Stroke(minDim * 0.006f) else Stroke(minDim * 0.003f),
          )
          if (lit && (row + col) % 3 == 0) {
            glowDot(col * cellW + cellW / 2, row * cellH + cellH / 2, minDim * 0.012f * energy, frame.colorAt(fraction), 0.9f)
          }
        }
      }
    }
    AudioVisualizerStyle.HackerBinaryStorm -> {
      val count = if (frame.lowEnd) 60 else 110
      for (i in 0 until count) {
        val seedA = abs(sin(i * 12.9898f)); val seedB = abs(sin(i * 78.233f))
        val fall = (seedB + frame.time * (0.05f + 0.16f * band(seedA) * energy)) % 1.15f
        val x = size.width * seedA + sin(frame.time * 1.4f + i) * minDim * 0.02f +
          touchStrength * (touchX - size.width * seedA) * 0.12f
        val y = fall * size.height
        val s = minDim * (0.020f + 0.028f * seedB) * (0.7f + 0.5f * frame.beat)
        val color = frame.colorAt(seedA).copy(alpha = 0.35f + 0.65f * band(seedA))
        if (i % 2 == 0) {
          drawLine(color, Offset(x, y - s), Offset(x, y + s), s * 0.42f, StrokeCap.Round)
          drawLine(color, Offset(x - s * 0.55f, y - s * 0.45f), Offset(x, y - s), s * 0.36f, StrokeCap.Round)
        } else {
          drawCircle(color, s * 0.78f, Offset(x, y), style = Stroke(s * 0.40f))
        }
      }
    }
    AudioVisualizerStyle.HackerNeuralNet -> {
      val nodes = if (frame.lowEnd) 22 else 34
      val px = FloatArray(nodes); val py = FloatArray(nodes)
      for (i in 0 until nodes) {
        val angle = i * 2.39996f + frame.time * 0.05f * energy
        val radius = minDim * (0.10f + 0.36f * abs(sin(i * 3.7f))) * (0.85f + 0.30f * band(i.toFloat() / nodes))
        px[i] = center.x + cos(angle) * radius * (size.width / minDim).coerceAtMost(1.4f)
        py[i] = center.y + sin(angle) * radius
        if (touchStrength > 0.02f) {
          px[i] += (touchX - px[i]) * 0.10f * touchStrength
          py[i] += (touchY - py[i]) * 0.10f * touchStrength
        }
      }
      for (a in 0 until nodes) {
        for (b in a + 1 until nodes) {
          val dx = px[a] - px[b]; val dy = py[a] - py[b]
          val dist = sqrt(dx * dx + dy * dy)
          if (dist < minDim * 0.30f) {
            val pulse = 0.5f + 0.5f * sin(frame.time * (2f + 5f * frame.beat) - dist / minDim * 9f)
            drawLine(
              frame.colorAt(a.toFloat() / nodes).copy(alpha = (1f - dist / (minDim * 0.30f)) * (0.25f + 0.65f * pulse * energy.coerceAtMost(1.5f) / 1.5f)),
              Offset(px[a], py[a]), Offset(px[b], py[b]), minDim * 0.004f,
            )
          }
        }
      }
      for (i in 0 until nodes) {
        glowDot(px[i], py[i], minDim * (0.010f + 0.016f * band(i.toFloat() / nodes)) * (1f + frame.beat * 0.6f), frame.colorAt(i.toFloat() / nodes))
      }
      glowDot(center.x, center.y, minDim * (0.035f + 0.03f * frame.beat), frame.color(1))
    }
    // ── Anime ─────────────────────────────────────────────────────────
    AudioVisualizerStyle.AnimeSpiritFlame -> {
      val count = if (frame.lowEnd) 12 else 18
      for (i in 0 until count) {
        val fraction = i.toFloat() / (count - 1)
        val x = size.width * (0.06f + 0.88f * fraction)
        val baseY = size.height * 0.82f - band(fraction) * size.height * 0.34f * energy
        val sway = sin(frame.time * (1.6f + 2.4f * frame.beat) + i * 1.7f) * minDim * 0.03f +
          touchStrength * (touchX - x) * 0.08f
        flameShape(
          x + sway, baseY,
          minDim * (0.050f + 0.105f * band(fraction)) * (0.8f + 0.45f * frame.beat),
          frame.colorAt(fraction), sin(frame.time * 2.2f + i) * 0.4f,
        )
      }
      flameShape(center.x, center.y, minDim * (0.14f + 0.11f * frame.bass + 0.07f * frame.beat), frame.color(1), sin(frame.time * 2.6f) * 0.3f)
    }
    AudioVisualizerStyle.AnimeStarlightIdol -> {
      // Stage light beams sweeping from the top corners.
      for (side in listOf(0f, 1f)) {
        val originX = size.width * side
        val sweep = sin(frame.time * (0.7f + 1.3f * frame.beat) + side * 2.4f) * 0.35f
        val targetX = size.width * (0.5f + sweep) + touchStrength * (touchX - size.width / 2f) * 0.5f
        val beam = Path().apply {
          moveTo(originX, 0f)
          lineTo(targetX - minDim * 0.16f, size.height)
          lineTo(targetX + minDim * 0.16f, size.height)
          close()
        }
        drawPath(beam, frame.color(if (side == 0f) 0 else 2).copy(alpha = 0.13f + 0.16f * frame.level + 0.14f * frame.beat))
      }
      val stars = if (frame.lowEnd) 26 else 44
      for (i in 0 until stars) {
        val seedA = abs(sin(i * 12.9898f)); val seedB = abs(sin(i * 78.233f))
        val twinkle = 0.45f + 0.55f * abs(sin(frame.time * (2f + 4f * frame.beat) + i * 1.9f))
        starShape(
          size.width * seedA, size.height * seedB,
          minDim * (0.012f + 0.030f * band(seedA)) * twinkle * (1f + frame.beat * 0.7f),
          frame.colorAt(seedA), 0.35f + 0.65f * twinkle,
        )
      }
      starShape(center.x, center.y, minDim * (0.09f + 0.07f * frame.beat), frame.color(1))
      starShape(center.x, center.y, minDim * (0.045f + 0.035f * frame.beat), Color.White)
    }
    AudioVisualizerStyle.AnimeMechaCore -> {
      val coreR = minDim * (0.15f + 0.08f * frame.bass + 0.08f * frame.beat)
      for (ring in 0..2) {
        val radius = coreR * (1.35f + ring * 0.55f)
        val segments = 8 + ring * 4
        val rotation = frame.time * (0.25f + 0.7f * frame.beat) * if (ring % 2 == 0) 1f else -1f
        for (sIdx in 0 until segments) {
          val fraction = sIdx.toFloat() / segments
          val a0 = rotation + fraction * TAU
          val a1 = a0 + TAU / segments * (0.35f + 0.55f * band(fraction))
          drawLine(
            frame.colorAt(fraction).copy(alpha = 0.45f + 0.55f * band(fraction)),
            Offset(center.x + cos(a0) * radius, center.y + sin(a0) * radius),
            Offset(center.x + cos(a1) * radius, center.y + sin(a1) * radius),
            minDim * (0.014f - ring * 0.003f), StrokeCap.Round,
          )
        }
      }
      val core = Path().apply {
        for (i in 0 until 6) {
          val angle = frame.time * 0.4f + i * TAU / 6
          val x = center.x + cos(angle) * coreR; val y = center.y + sin(angle) * coreR
          if (i == 0) moveTo(x, y) else lineTo(x, y)
        }
        close()
      }
      drawPath(core, frame.color(0).copy(alpha = 0.85f))
      drawPath(core, Color.White.copy(alpha = 0.85f), style = Stroke(minDim * 0.008f))
      glowDot(center.x, center.y, coreR * 0.38f, frame.color(1))
      if (touchStrength > 0.02f) {
        drawCircle(frame.color(2).copy(alpha = touchStrength * 0.8f), minDim * 0.16f * touchStrength, Offset(touchX, touchY), style = Stroke(minDim * 0.008f))
      }
    }
    AudioVisualizerStyle.AnimeKawaiiBubbles -> {
      val count = if (frame.lowEnd) 24 else 40
      for (i in 0 until count) {
        val seedA = abs(sin(i * 12.9898f)); val seedB = abs(sin(i * 78.233f))
        val rise = (seedB + frame.time * (0.04f + 0.13f * band(seedA) * energy)) % 1.15f
        val x = size.width * seedA + sin(frame.time * 1.8f + i * 2.1f) * minDim * 0.025f +
          touchStrength * (touchX - size.width * seedA) * 0.10f
        val y = size.height * (1.05f - rise)
        val r = minDim * (0.028f + 0.060f * seedB) * (0.8f + 0.45f * frame.beat)
        val color = frame.colorAt(seedA)
        drawCircle(color.copy(alpha = 0.16f + 0.20f * band(seedA)), r, Offset(x, y))
        drawCircle(color.copy(alpha = 0.75f), r, Offset(x, y), style = Stroke(minDim * 0.005f))
        drawCircle(Color.White.copy(alpha = 0.9f), r * 0.22f, Offset(x - r * 0.35f, y - r * 0.35f))
        if (i % 5 == 0) heartShape(x, y, r * 0.55f, color, 0.95f)
      }
      heartShape(center.x, center.y, minDim * (0.07f + 0.05f * frame.beat), frame.color(1))
    }
    AudioVisualizerStyle.AnimeDragonAura -> {
      for (ribbon in 0..2) {
        val path = Path()
        val steps = 72
        for (i in 0..steps) {
          val t = i.toFloat() / steps
          val angle = t * TAU * 1.6f + frame.time * (0.8f + 1.8f * frame.beat) + ribbon * TAU / 3
          val radius = minDim * (0.12f + 0.30f * t) * (0.85f + 0.35f * band(t) + 0.20f * frame.beat)
          val x = center.x + cos(angle) * radius * (size.width / minDim).coerceAtMost(1.35f) +
            touchStrength * (touchX - center.x) * t * 0.25f
          val y = center.y + sin(angle) * radius
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, frame.color(ribbon).copy(alpha = 0.30f), style = Stroke(minDim * 0.048f, cap = StrokeCap.Round))
        drawPath(path, frame.color(ribbon).copy(alpha = 0.90f), style = Stroke(minDim * 0.016f, cap = StrokeCap.Round))
      }
      flameShape(center.x, center.y, minDim * (0.09f + 0.08f * frame.bass + 0.05f * frame.beat), frame.color(1), sin(frame.time * 3f) * 0.35f)
      val sparks = if (frame.lowEnd) 20 else 36
      for (i in 0 until sparks) {
        val seedA = abs(sin(i * 12.9898f))
        val angle = seedA * TAU + frame.time * (0.6f + 1.6f * frame.beat)
        val radius = minDim * (0.20f + 0.34f * abs(sin(i * 5.3f + frame.time * 0.7f)))
        glowDot(
          center.x + cos(angle) * radius, center.y + sin(angle) * radius,
          minDim * 0.010f * energy, frame.colorAt(seedA), 0.85f,
        )
      }
    }
    // ── Manga / webtoon ───────────────────────────────────────────────
    AudioVisualizerStyle.MangaInkBurst -> {
      val rays = 36
      for (i in 0 until rays) {
        val fraction = i.toFloat() / rays
        val angle = fraction * TAU + sin(frame.time * 0.6f) * 0.08f
        val inner = minDim * (0.10f + 0.05f * frame.beat)
        val outer = minDim * (0.22f + 0.42f * band(fraction) * energy.coerceAtMost(1.6f) / 1.6f)
        val bend = touchStrength * 0.35f
        drawLine(
          frame.colorAt(fraction).copy(alpha = 0.35f + 0.65f * band(fraction)),
          Offset(center.x + cos(angle) * inner, center.y + sin(angle) * inner),
          Offset(
            center.x + cos(angle + bend) * outer + touchStrength * (touchX - center.x) * 0.15f,
            center.y + sin(angle + bend) * outer,
          ),
          minDim * (0.009f + 0.018f * band(fraction)), StrokeCap.Round,
        )
      }
      drawCircle(frame.color(1), minDim * (0.075f + 0.055f * frame.beat), center)
      drawCircle(Color.White, minDim * 0.035f, center)
      val drops = if (frame.lowEnd) 18 else 30
      for (i in 0 until drops) {
        val seedA = abs(sin(i * 12.9898f)); val seedB = abs(sin(i * 78.233f))
        val angle = seedA * TAU
        val radius = minDim * (0.30f + 0.25f * seedB) * (0.9f + 0.25f * frame.beat)
        drawCircle(
          frame.colorAt(seedA).copy(alpha = 0.8f),
          minDim * (0.006f + 0.014f * seedB),
          Offset(center.x + cos(angle) * radius, center.y + sin(angle) * radius),
        )
      }
    }
    AudioVisualizerStyle.MangaSpeedLines -> {
      val focusX = center.x + touchStrength * (touchX - center.x) * 0.55f
      val focusY = center.y + touchStrength * (touchY - center.y) * 0.55f
      val lines = if (frame.lowEnd) 44 else 72
      for (i in 0 until lines) {
        val fraction = i.toFloat() / lines
        val angle = fraction * TAU
        val inner = minDim * (0.14f + 0.10f * frame.beat + 0.12f * abs(sin(i * 7.3f + frame.time * (3f + 6f * frame.beat))))
        val outer = minDim * (0.55f + 0.45f * band(fraction) * energy.coerceAtMost(1.5f) / 1.5f)
        drawLine(
          frame.colorAt(fraction).copy(alpha = 0.30f + 0.70f * band(fraction)),
          Offset(focusX + cos(angle) * inner, focusY + sin(angle) * inner),
          Offset(focusX + cos(angle) * outer * (size.width / minDim).coerceAtMost(1.5f), focusY + sin(angle) * outer),
          minDim * (0.004f + 0.008f * band(fraction)), StrokeCap.Round,
        )
      }
      glowDot(focusX, focusY, minDim * (0.045f + 0.04f * frame.beat), frame.color(1))
    }
    AudioVisualizerStyle.MangaPanelPop -> {
      val cols = 3; val rows = 3
      val pad = minDim * 0.035f
      val panelW = (size.width - pad * (cols + 1)) / cols
      val panelH = (size.height - pad * (rows + 1)) / rows
      for (row in 0 until rows) {
        for (col in 0 until cols) {
          val index = row * cols + col
          val fraction = index.toFloat() / (cols * rows - 1)
          val pop = 1f + frame.beat * 0.05f * band(fraction) +
            touchStrength * 0.06f * exp(-abs(col * panelW - touchX) / minDim)
          val w = panelW * pop; val h = panelH * pop
          val x = pad + col * (panelW + pad) + (panelW - w) / 2
          val y = pad + row * (panelH + pad) + (panelH - h) / 2
          drawRoundRect(Color(0xFF0B0F16).copy(alpha = 0.82f), Offset(x, y), Size(w, h), CornerRadius(minDim * 0.02f))
          // Spectrum bars inside the panel.
          val bars = 7
          for (b in 0 until bars) {
            val bf = (index * bars + b).toFloat() / (cols * rows * bars)
            val barH = h * (0.15f + 0.70f * band(bf) * energy.coerceAtMost(1.5f) / 1.5f)
            drawRoundRect(
              frame.colorAt(bf).copy(alpha = 0.92f),
              Offset(x + w * (0.08f + b * 0.125f), y + h - barH - h * 0.08f),
              Size(w * 0.085f, barH), CornerRadius(minDim * 0.008f),
            )
          }
          drawRoundRect(Color.White.copy(alpha = 0.92f), Offset(x, y), Size(w, h), CornerRadius(minDim * 0.02f), style = Stroke(minDim * 0.007f))
        }
      }
    }
    AudioVisualizerStyle.MangaScreentoneWave -> {
      // Glowing wave ribbon under the tone dots so the scene has a hero.
      val ribbon = Path()
      val steps = 64
      for (i in 0..steps) {
        val fx = i.toFloat() / steps
        val y = size.height * (0.5f + sin(fx * 9f - frame.time * (2f + 4f * frame.beat)) * 0.16f * energy.coerceAtMost(1.5f) / 1.5f) +
          touchStrength * (touchY - center.y) * exp(-abs(fx - (touch?.x ?: 0.5f)) * 5f)
        val x = size.width * fx
        if (i == 0) ribbon.moveTo(x, y) else ribbon.lineTo(x, y)
      }
      drawPath(ribbon, frame.color(0).copy(alpha = 0.30f), style = Stroke(minDim * 0.075f, cap = StrokeCap.Round))
      drawPath(ribbon, frame.color(1).copy(alpha = 0.95f), style = Stroke(minDim * 0.020f, cap = StrokeCap.Round))
      drawPath(ribbon, Color.White.copy(alpha = 0.9f), style = Stroke(minDim * 0.007f, cap = StrokeCap.Round))
      val cols = if (frame.lowEnd) 20 else 30
      val rows = 14
      for (row in 0 until rows) {
        for (col in 0 until cols) {
          val fx = col.toFloat() / (cols - 1)
          val fy = row.toFloat() / (rows - 1)
          val waveY = 0.5f + sin(fx * 9f - frame.time * (2f + 4f * frame.beat)) * 0.16f * energy.coerceAtMost(1.5f) / 1.5f
          val dist = abs(fy - waveY)
          val density = exp(-dist * dist / 0.018f) * (0.35f + 0.65f * band(fx))
          val nearTouch = touchStrength * exp(-((fx * size.width - touchX) * (fx * size.width - touchX) + (fy * size.height - touchY) * (fy * size.height - touchY)) / (minDim * minDim * 0.06f))
          val r = minDim * (0.006f + 0.026f * density) * (1f + nearTouch)
          if (r < minDim * 0.0045f && nearTouch < 0.05f) continue
          drawCircle(
            frame.colorAt(fx).copy(alpha = (0.18f + 0.82f * density + nearTouch).coerceAtMost(1f)),
            r,
            Offset(size.width * fx + if (row % 2 == 0) 0f else size.width / cols / 2, size.height * fy),
          )
        }
      }
    }
    AudioVisualizerStyle.MangaActionFrame -> {
      // Bold action frame + corner bursts + waveform slash through centre.
      val inset = minDim * (0.05f - 0.015f * frame.beat)
      drawRoundRect(
        frame.color(1).copy(alpha = 0.9f),
        Offset(inset, inset), Size(size.width - inset * 2, size.height - inset * 2),
        CornerRadius(minDim * 0.03f), style = Stroke(minDim * (0.010f + 0.008f * frame.beat)),
      )
      drawRoundRect(
        Color.White.copy(alpha = 0.55f),
        Offset(inset * 1.7f, inset * 1.7f), Size(size.width - inset * 3.4f, size.height - inset * 3.4f),
        CornerRadius(minDim * 0.025f), style = Stroke(minDim * 0.004f),
      )
      val path = Path()
      val steps = 72
      for (i in 0..steps) {
        val fraction = i.toFloat() / steps
        val x = size.width * (0.06f + 0.88f * fraction)
        val y = center.y + frame.waveAt(fraction) * minDim * 0.20f * energy +
          touchStrength * (touchY - center.y) * exp(-abs(fraction - (touch?.x ?: 0.5f)) * 6f) * 0.6f
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
      }
      drawPath(path, frame.color(0).copy(alpha = 0.35f), style = Stroke(minDim * 0.035f, cap = StrokeCap.Round))
      drawPath(path, frame.color(1), style = Stroke(minDim * 0.012f, cap = StrokeCap.Round))
      for (corner in 0 until 4) {
        val cx = if (corner % 2 == 0) inset * 2.2f else size.width - inset * 2.2f
        val cy = if (corner < 2) inset * 2.2f else size.height - inset * 2.2f
        starShape(cx, cy, minDim * (0.030f + 0.025f * frame.beat), frame.color(corner % 3))
      }
      glowDot(center.x, center.y, minDim * (0.035f + 0.03f * frame.beat), frame.color(2))
    }
    else -> drawAuroraCurtains(frame)
  }
  drawHandAura()
}
