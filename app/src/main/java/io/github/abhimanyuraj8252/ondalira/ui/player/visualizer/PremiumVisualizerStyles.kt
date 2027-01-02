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
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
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
import kotlin.math.floor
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
 * v15 (owner verdict 2 Jan 2027): the fifteen hacker/anime/manga styles
 * added after v10 are retired — flat shapes, no depth, no physics. The
 * same stored enum names now render cinematic realistic scenes with real
 * pool physics, depth layers and capped counts (see
 * [drawCinematicVisualizer] for the mapping). Particles/Orbital untouched.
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

/**
 * The fifteen cinematic scenes (v15). Stored enum names are the retired
 * hacker/anime/manga keys — preference compatibility — while what is
 * drawn is: HackerCodeRain=Monsoon Rain, HackerGlitchCore=Solar Corona,
 * HackerFirewall=Lightning Storm, HackerBinaryStorm=Ocean Swell,
 * HackerNeuralNet=Firefly Forest, AnimeSpiritFlame=Campfire Flames,
 * AnimeStarlightIdol=Meteor Shower, AnimeMechaCore=Black Hole,
 * AnimeKawaiiBubbles=Concert Crowd, AnimeDragonAura=Tornado Vortex,
 * MangaInkBurst=Festival Fireworks, MangaSpeedLines=Waterfall Mist,
 * MangaPanelPop=DJ Party Lasers, MangaScreentoneWave=Lava Flow,
 * MangaActionFrame=Stadium Wave.
 *
 * v16 (owner verdict 2 Jan 2027): the four quietest cinematic scenes
 * (Deep Bubbles, City Bokeh, Misty Mountains, Ink in Water) were number
 * filler — pretty, but no fun. They are now audience/party scenes the
 * viewer plays with like a timepass game: a concert crowd jumping with
 * hands and phone lights on the beat, DJ lasers that aim at the finger,
 * a stadium wave that rolls through the stands (tap launches your own),
 * and festival fireworks over a cheering crowd (tap launches a shell).
 * Black Hole keeps its scene but reacts harder: bigger beat surge,
 * stronger finger gravity and a matter stream from the fingertip.
 */
private fun isCinematicStyle(style: AudioVisualizerStyle): Boolean =
  when (style) {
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
    AudioVisualizerStyle.MangaActionFrame -> true
    else -> false
  }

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
      AudioVisualizerStyle.HackerCodeRain -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.HackerGlitchCore -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.HackerFirewall -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.HackerBinaryStorm -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.HackerNeuralNet -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.AnimeSpiritFlame -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.AnimeStarlightIdol -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.AnimeMechaCore -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.AnimeKawaiiBubbles -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.AnimeDragonAura -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.MangaInkBurst -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.MangaSpeedLines -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.MangaPanelPop -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.MangaScreentoneWave -> drawCinematicVisualizer(style, frame)
      AudioVisualizerStyle.MangaActionFrame -> drawCinematicVisualizer(style, frame)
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

  /** Cinematic depth 0 (far) .. 1 (near): size, speed and brightness. */
  val depth = FloatArray(count)

  var style: AudioVisualizerStyle? = null
  var wRatio = 1f
  var hRatio = 1f

  // Neon Horizon: grid scroll phase and the steered vanishing-point offset.
  var gridScroll = 0f
  var steerX = 0f

  // Prism Tunnel: flight phase (0..1 ring spacing) rushing toward the viewer.
  var tunnelScroll = 0f

  // Lightning Storm: strike position (pool units) and shape seed, rolled
  // fresh on every beat/tap strike so no two bolts look alike.
  var boltX = 0f
  var boltSeed = 1f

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
      depth[i] = random.nextFloat()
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
        if (isCinematicStyle(forStyle)) {
          // Cinematic scenes: depth decides size/speed/brightness (0 far,
          // 1 near). Each scene spawns its particles where the real thing
          // is born — rain at the cloud, crowd in its rows, flame at
          // the logs, spray at the crest.
          val d = depth[i]
          when (forStyle) {
            AudioVisualizerStyle.HackerCodeRain,
            AudioVisualizerStyle.HackerFirewall -> {
              x[i] = (random.nextFloat() - 0.5f) * 1.08f * spreadX
              y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio else -hRatio * 0.54f
              vx[i] = windX * 0.5f
              vy[i] = 0.30f + 0.55f * d
              maxLife[i] = 6f
            }
            AudioVisualizerStyle.MangaSpeedLines -> {
              if (i % 4 == 0) { // mist at the plunge pool
                x[i] = (random.nextFloat() - 0.5f) * 0.42f
                y[i] = hRatio * (0.34f + 0.10f * random.nextFloat())
                vx[i] = (random.nextFloat() - 0.5f) * 0.06f
                vy[i] = -(0.02f + 0.05f * random.nextFloat())
                maxLife[i] = 3f + random.nextFloat() * 3f
              } else { // falling water in the central column
                x[i] = (random.nextFloat() + random.nextFloat() - 1f) * 0.16f
                y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio else -hRatio * 0.54f
                vx[i] = 0f
                vy[i] = 0.55f + 0.65f * d
                maxLife[i] = 4f
              }
            }
            AudioVisualizerStyle.HackerGlitchCore,
            AudioVisualizerStyle.AnimeMechaCore -> {
              // Orbiting plasma / accretion disc: homeY = orbital radius,
              // vx = radial spring velocity (mandala-style), angle live.
              homeY[i] = if (forStyle == AudioVisualizerStyle.AnimeMechaCore) {
                0.16f + 0.36f * sqrt(random.nextFloat())
              } else {
                0.24f + 0.34f * sqrt(random.nextFloat())
              }
              homeX[i] = homeY[i]
              angle[i] = random.nextFloat() * TAU
              spin[i] = (0.5f + random.nextFloat()) *
                (if (forStyle == AudioVisualizerStyle.AnimeMechaCore) 1f else
                  if (i % 3 == 0) -1f else 1f)
              x[i] = cos(angle[i]) * homeX[i]
              y[i] = sin(angle[i]) * homeX[i] *
                (if (forStyle == AudioVisualizerStyle.AnimeMechaCore) 0.34f else 0.92f)
              vx[i] = 0f
              vy[i] = 0f
              maxLife[i] = 3600f
            }
            AudioVisualizerStyle.AnimeDragonAura -> {
              // Vortex debris: homeY = funnel radius fraction, y = height.
              homeY[i] = 0.25f + 0.75f * random.nextFloat()
              angle[i] = random.nextFloat() * TAU
              spin[i] = 2.2f + 2.4f * random.nextFloat()
              y[i] = (random.nextFloat() - 0.5f) * hRatio * 0.84f
              x[i] = cos(angle[i]) * homeY[i] * 0.2f
              vx[i] = 0f
              vy[i] = 0f
              maxLife[i] = 3600f
            }
            AudioVisualizerStyle.AnimeKawaiiBubbles -> {
              // Concert Crowd: even particles are audience members in five
              // depth rows (far rows small/high, near rows big/low), odd
              // ones are confetti. bandPos = the member's column, so each
              // section of the crowd jumps to its own part of the spectrum.
              if (i % 2 == 0) {
                val member = i / 2
                val row = member % 5
                val col = member / 5
                val cols = ((count * 3 / 4) / 10).coerceAtLeast(8)
                depth[i] = row / 4f
                homeX[i] = -0.52f + 1.04f * (col + 0.5f) / cols +
                  (seed[i] - 0.5f) * 0.012f
                homeY[i] = hRatio * (0.02f + row * 0.10f)
                bandPos[i] = (col + 0.5f) / cols
                x[i] = homeX[i]
                y[i] = homeY[i]
                vx[i] = 0f
                vy[i] = 0f
                maxLife[i] = 3600f // the crowd stays for the whole song
              } else {
                x[i] = (random.nextFloat() - 0.5f) * 1.04f * spreadX
                y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio
                  else -hRatio * 0.54f
                vx[i] = (random.nextFloat() - 0.5f) * 0.05f
                vy[i] = 0.04f + 0.08f * random.nextFloat()
                angle[i] = random.nextFloat() * TAU
                spin[i] = (random.nextFloat() - 0.5f) * 3.2f
                maxLife[i] = 5f + random.nextFloat() * 4f
              }
            }
            AudioVisualizerStyle.AnimeSpiritFlame -> {
              // Flame particle at the logs; embers/smoke live longer.
              x[i] = (random.nextFloat() + random.nextFloat() - 1f) * 0.13f
              y[i] = hRatio * 0.34f - random.nextFloat() * 0.03f
              if (initial) y[i] -= random.nextFloat() * hRatio * 0.38f
              vx[i] = (random.nextFloat() - 0.5f) * 0.03f
              vy[i] = -(0.16f + 0.22f * random.nextFloat() + 0.12f * band)
              maxLife[i] = when {
                i % 7 == 0 -> 2.6f + random.nextFloat() * 2f // smoke
                i % 5 == 0 -> 1.8f + random.nextFloat() * 1.6f // ember
                else -> 0.85f + random.nextFloat() * 0.75f // flame tongue
              }
            }
            AudioVisualizerStyle.AnimeStarlightIdol -> {
              if (i % 9 == 0) { // meteor: enters top-left, streaks down-right
                x[i] = -spreadX * (0.1f + 0.45f * random.nextFloat())
                y[i] = -hRatio * (0.30f + 0.30f * random.nextFloat())
                if (initial) {
                  x[i] += random.nextFloat() * spreadX * 0.9f
                  y[i] += random.nextFloat() * hRatio * 0.7f
                }
                vx[i] = 0.55f + 0.45f * d
                vy[i] = 0.38f + 0.31f * d
                maxLife[i] = 3.5f
              } else { // star anchored to its home patch
                homeX[i] = (random.nextFloat() - 0.5f) * 1.06f * spreadX
                homeY[i] = (random.nextFloat() - 0.62f) * hRatio
                x[i] = homeX[i]
                y[i] = homeY[i]
                vx[i] = 0f
                vy[i] = 0f
                maxLife[i] = 3600f
              }
            }
            AudioVisualizerStyle.HackerBinaryStorm -> {
              // Spray off the wave crest, arcing under gravity.
              x[i] = (random.nextFloat() - 0.5f) * 1.04f * spreadX
              y[i] = hRatio * (0.10f + 0.22f * random.nextFloat())
              vx[i] = (random.nextFloat() - 0.5f) * 0.10f
              vy[i] = -(0.10f + 0.30f * band + 0.16f * random.nextFloat())
              maxLife[i] = 1.6f + random.nextFloat() * 1.6f
            }
            AudioVisualizerStyle.HackerNeuralNet -> {
              // Fireflies: a home patch to wander.
              homeX[i] = (random.nextFloat() - 0.5f) * 0.96f * spreadX
              homeY[i] = (random.nextFloat() - 0.5f) * hRatio * 0.80f
              x[i] = homeX[i]
              y[i] = homeY[i]
              vx[i] = 0f
              vy[i] = 0f
              maxLife[i] = 3600f
            }
            AudioVisualizerStyle.MangaPanelPop -> {
              // DJ Party Lasers: every 4th particle is a dancer in three
              // rows in front of the booth; the rest is laser dust /
              // confetti drifting through the beams.
              if (i % 4 == 0) {
                val member = i / 4
                val row = member % 3
                val col = member / 3
                val cols = ((count * 3 / 4) / 12).coerceAtLeast(8)
                depth[i] = row / 2f
                homeX[i] = -0.52f + 1.04f * (col + 0.5f) / cols +
                  (seed[i] - 0.5f) * 0.014f
                homeY[i] = hRatio * (0.16f + row * 0.12f)
                bandPos[i] = (col + 0.5f) / cols
                x[i] = homeX[i]
                y[i] = homeY[i]
                vx[i] = 0f
                vy[i] = 0f
                maxLife[i] = 3600f
              } else {
                x[i] = (random.nextFloat() - 0.5f) * 1.04f * spreadX
                y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio
                  else -hRatio * 0.54f
                vx[i] = (random.nextFloat() - 0.5f) * 0.04f
                vy[i] = 0.03f + 0.07f * random.nextFloat()
                angle[i] = random.nextFloat() * TAU
                spin[i] = (random.nextFloat() - 0.5f) * 3.2f
                maxLife[i] = 5f + random.nextFloat() * 4f
              }
            }
            AudioVisualizerStyle.MangaActionFrame -> {
              // Stadium Wave: everybody is seated in six tiered rows;
              // the wave lifts them row by row as it rolls past. Dense
              // and small is right for a stadium — heads, not heroes.
              val row = i % 6
              val col = i / 6
              val cols = ((count * 3 / 4) / 6).coerceAtLeast(10)
              depth[i] = row / 5f
              homeX[i] = -0.52f + 1.04f * (col + 0.5f) / cols +
                (seed[i] - 0.5f) * 0.008f
              homeY[i] = hRatio * (-0.30f + row * 0.11f)
              bandPos[i] = (col + 0.5f) / cols
              x[i] = homeX[i]
              y[i] = homeY[i]
              vx[i] = 0f
              vy[i] = 0f
              maxLife[i] = 3600f
            }
            AudioVisualizerStyle.MangaInkBurst -> {
              // Festival Fireworks: every 4th particle is a spectator in
              // three rows at the bottom (phone lights up for the show);
              // the rest is falling glitter under the shells, which are
              // drawn procedurally so every burst is one clean colour.
              if (i % 4 == 0) {
                val member = i / 4
                val row = member % 3
                val col = member / 3
                val cols = ((count * 3 / 4) / 12).coerceAtLeast(8)
                depth[i] = row / 2f
                homeX[i] = -0.52f + 1.04f * (col + 0.5f) / cols +
                  (seed[i] - 0.5f) * 0.014f
                homeY[i] = hRatio * (0.24f + row * 0.10f)
                bandPos[i] = (col + 0.5f) / cols
                x[i] = homeX[i]
                y[i] = homeY[i]
                vx[i] = 0f
                vy[i] = 0f
                maxLife[i] = 3600f
              } else {
                x[i] = (random.nextFloat() - 0.5f) * 1.04f * spreadX
                y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio
                  else -hRatio * 0.54f
                vx[i] = (random.nextFloat() - 0.5f) * 0.03f
                vy[i] = 0.03f + 0.06f * random.nextFloat()
                angle[i] = random.nextFloat() * TAU
                spin[i] = (random.nextFloat() - 0.5f) * 2.6f
                maxLife[i] = 5f + random.nextFloat() * 4f
              }
            }
            AudioVisualizerStyle.MangaScreentoneWave -> {
              // Ash/embers above the lava plain.
              x[i] = (random.nextFloat() - 0.5f) * 1.04f * spreadX
              y[i] = if (initial) (random.nextFloat() - 0.5f) * hRatio else hRatio * 0.44f
              vx[i] = windX * 0.3f
              vy[i] = -(0.03f + 0.09f * d + 0.06f * band)
              maxLife[i] = 6f + random.nextFloat() * 6f
            }
            else -> {
              x[i] = 0f
              y[i] = 0f
              vx[i] = 0f
              vy[i] = 0f
              maxLife[i] = 6f
            }
          }
        } else {
          x[i] = 0f
          y[i] = 0f
          vx[i] = 0f
          vy[i] = 0f
          maxLife[i] = 6f
        }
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
      if (isCinematicStyle(style)) {
        // Every cinematic scene answers the beat with a shock wave; the
        // storm additionally rolls a fresh lightning strike.
        shockAge = 0f
        shockX = 0f
        shockPower = 0.55f + 0.45f * beat
        if (style == AudioVisualizerStyle.HackerFirewall) {
          boltX = (random.nextFloat() - 0.5f) * wRatio.coerceAtMost(1.2f)
          boltSeed += 1f + random.nextFloat() * 10f
        }
      }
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
      if (isCinematicStyle(style)) {
        shockAge = 0f
        shockX = burstX
        shockPower = 1f
        if (style == AudioVisualizerStyle.HackerFirewall) {
          boltX = burstX // tap = strike exactly where the finger landed
          boltSeed += 1f + random.nextFloat() * 10f
        }
      }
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
        // Cinematic: rain/waterfall/meteors keep falling speed, fireflies
        // are heavily damped by their medium, crowds stay springy.
        AudioVisualizerStyle.HackerCodeRain,
        AudioVisualizerStyle.HackerFirewall,
        AudioVisualizerStyle.MangaSpeedLines,
        AudioVisualizerStyle.AnimeStarlightIdol -> 0.18f
        // Party crowds: light damping so jump springs stay bouncy.
        AudioVisualizerStyle.AnimeKawaiiBubbles,
        AudioVisualizerStyle.MangaPanelPop -> 0.55f
        AudioVisualizerStyle.MangaActionFrame -> 0.85f
        AudioVisualizerStyle.HackerNeuralNet -> 1.7f
        AudioVisualizerStyle.MangaInkBurst -> 0.7f
        AudioVisualizerStyle.AnimeSpiritFlame -> 0.8f
        AudioVisualizerStyle.AnimeDragonAura,
        AudioVisualizerStyle.AnimeMechaCore,
        AudioVisualizerStyle.HackerGlitchCore -> 0.25f
        else -> 0.7f
      }
    val dampFactor = exp(-damping * dt)

    // Cinematic scenes simulate/draw a capped subset (315, or 180 on
    // low-end) — depth and glow sell the scene, not raw particle count.
    val activeCount = if (isCinematicStyle(style)) count * 3 / 4 else count
    for (i in 0 until activeCount) {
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
        else -> {
          // Cinematic scenes: real forces per scene. The finger is wind,
          // current, gravity or a stir depending on the scene; the beat
          // and tap impulses land here, not just in the drawing.
          val dxF = x[i] - fingerX
          val dyF = y[i] - fingerY
          val fall = if (strength > 0.05f) {
            exp(-(dxF * dxF + dyF * dyF) / 0.05f) * strength
          } else {
            0f
          }
          val d = depth[i]
          when (style) {
            AudioVisualizerStyle.HackerCodeRain,
            AudioVisualizerStyle.HackerFirewall -> {
              // Gravity to a depth-set terminal velocity; drag is wind.
              val terminal = (0.42f + 0.78f * d) *
                (0.65f + 0.55f * level + 0.45f * gust) *
                (if (style == AudioVisualizerStyle.HackerFirewall) 0.8f else 1f)
              ay += (terminal - vy[i]) * 3.2f
              ax += (windX * (0.4f + 0.6f * d) + fingerVX * fall * 1.6f - vx[i]) * 2.4f
              if (burstHit) {
                val distB = sqrt((x[i] - burstX) * (x[i] - burstX) +
                  (y[i] - burstY) * (y[i] - burstY)).coerceAtLeast(0.03f)
                val push = exp(-distB * 3f) * 0.9f
                vx[i] += (x[i] - burstX) / distB * push
                vy[i] -= push * 0.7f
              }
              val floorY = if (style == AudioVisualizerStyle.HackerCodeRain) {
                hRatio * 0.36f
              } else {
                hRatio * 0.44f
              }
              if (y[i] > floorY) {
                if (style == AudioVisualizerStyle.HackerCodeRain &&
                  random.nextFloat() < 0.10f
                ) {
                  spawnRipple(x[i], floorY, 0.5f + d)
                }
                respawn(i, style, bands, initial = false)
                continue
              }
            }
            AudioVisualizerStyle.MangaSpeedLines -> {
              if (i % 4 == 0) { // mist billows up and outward, then fades
                ay += (-(0.03f + 0.06f * level + 0.05f * gust) - vy[i]) * 1.6f
                ax += (x[i] * 0.55f + windX * 0.4f - vx[i]) * 1.4f
                if (y[i] < hRatio * 0.10f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              } else {
                val terminal = (0.85f + 0.85f * d) * (0.7f + 0.5f * level + 0.5f * gust)
                ay += (terminal - vy[i]) * 3.6f
                // The hand parts the falling sheet.
                ax += dxF * fall * 7f + fingerVX * fall * 2f
                if (burstHit) vy[i] -= exp(-abs(x[i] - burstX) * 4f) * 0.5f
                if (y[i] > hRatio * 0.40f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              }
            }
            AudioVisualizerStyle.HackerGlitchCore,
            AudioVisualizerStyle.AnimeMechaCore -> {
              val blackHole = style == AudioVisualizerStyle.AnimeMechaCore
              // Kepler flavour: inner orbits run faster than outer ones.
              val orbital = spin[i] * (0.16f / sqrt(homeY[i] + 0.06f)) *
                (0.35f + 1.05f * level + 0.55f * band + 0.8f * gust)
              angle[i] += orbital * dt +
                (touch?.spinVelocity ?: 0f) * dt * strength *
                (if (blackHole) 0.85f else 0.35f)
              // Black Hole answers the beat like a drop: the whole disc
              // surges outward and whips faster, then gravity reels it in.
              if (beatHit) {
                vx[i] += (if (blackHole) 0.34f else 0.16f) * beat * (0.4f + band)
                if (blackHole) angle[i] += 0.10f * beat * (0.4f + band)
              }
              if (burstHit) vx[i] += (if (blackHole) 0.68f else 0.42f) * (0.4f + band)
              ax += -(homeX[i] - homeY[i]) * 9f - vx[i] * 2.6f
              homeX[i] = (homeX[i] + vx[i] * dt).coerceIn(0.08f, 0.66f)
              val squash = if (blackHole) 0.34f else 0.92f
              var orbitX = cos(angle[i]) * homeX[i]
              var orbitY = sin(angle[i]) * homeX[i] * squash
              if (fall > 0.01f) { // finger gravity bends the orbit
                // The black hole pulls harder: drag near it and the disc
                // visibly streams toward your fingertip.
                val pull = fall * if (blackHole) 0.58f else 0.35f
                orbitX += (fingerX - orbitX) * pull
                orbitY += (fingerY - orbitY) * pull
              }
              x[i] = orbitX
              y[i] = orbitY
              vy[i] = 0f
            }
            AudioVisualizerStyle.AnimeDragonAura -> {
              // Vortex: spin faster and climb; radius widens with height.
              angle[i] += spin[i] * dt * (0.55f + 0.85f * level + 0.9f * gust + 0.4f * band) +
                (touch?.spinVelocity ?: 0f) * dt * 0.5f * strength
              y[i] -= dt * (0.05f + 0.11f * d) * (0.6f + 0.8f * level + 0.9f * gust)
              if (y[i] < -hRatio * 0.42f) y[i] = hRatio * 0.42f
              val heightFrac = ((hRatio * 0.42f - y[i]) / (hRatio * 0.84f)).coerceIn(0f, 1f)
              val radius = homeY[i] * (0.035f + 0.30f * heightFrac * heightFrac) *
                (0.85f + 0.35f * level + 0.30f * gust)
              val centreX = steerX * 0.8f + sin(time * 0.45f) * 0.04f +
                sin(time * 1.3f + (1f - heightFrac) * 4.5f) * 0.05f * heightFrac
              x[i] = centreX + cos(angle[i]) * radius
              vx[i] = 0f
              vy[i] = 0f
              if (burstHit) angle[i] += 1.2f * (0.4f + band)
            }
            AudioVisualizerStyle.AnimeKawaiiBubbles -> {
              if (i % 2 == 0) {
                // Audience member on a jump spring: the beat throws the
                // whole crowd up (each column by its own band), gravity
                // spring lands them, and they never sink through the floor.
                ax += (homeX[i] - x[i]) * 18f - vx[i] * 3f
                ay += (homeY[i] - y[i]) * 24f - vy[i] * 3.4f
                if (beatHit) {
                  vy[i] -= (0.15f + 0.24f * beat) * (0.50f + 0.75f * band) *
                    (0.75f + 0.45f * d)
                }
                // Dragging through the crowd lifts people under the finger
                // — a wave you can surf across the audience.
                if (fall > 0.01f) vy[i] -= fall * dt * 2.0f
                if (burstHit) {
                  val distB = sqrt((x[i] - burstX) * (x[i] - burstX) +
                    (y[i] - burstY) * (y[i] - burstY)).coerceAtLeast(0.03f)
                  vy[i] -= exp(-distB * 2.6f) * 0.44f // tap = crowd wave
                }
                if (y[i] > homeY[i] + 0.015f) {
                  y[i] = homeY[i] + 0.015f
                  if (vy[i] > 0f) vy[i] = 0f
                }
              } else {
                // Confetti fluttering down; the beat tosses it back up.
                ay += (0.05f + 0.05f * d - vy[i]) * 1.6f
                ax += (sin(time * (2.0f + seed[i] * 2f) + seed[i] * TAU) * 0.06f +
                  windX * 0.6f + fingerVX * fall * 2.2f - vx[i]) * 1.6f
                angle[i] += spin[i] * dt * (1f + gust)
                if (beatHit) vy[i] -= 0.16f * beat * (0.4f + band)
                if (burstHit) vy[i] -= exp(-abs(x[i] - burstX) * 3f) * 0.35f
                if (y[i] > hRatio * 0.56f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              }
            }
            AudioVisualizerStyle.AnimeSpiritFlame -> {
              // Hot gas accelerates upward, turbulence curls it, wind and
              // the hand bend the whole flame; beat stokes it taller.
              val rise = when {
                i % 7 == 0 -> -(0.10f + 0.10f * level)
                i % 5 == 0 -> -(0.30f + 0.35f * band + 0.30f * gust)
                else -> -(0.24f + 0.30f * band + 0.22f * level + 0.34f * gust)
              }
              ay += (rise * (0.55f + 0.55f * drive) - vy[i]) * 2.6f
              ax += (sin(time * (3.0f + seed[i] * 2.5f) + seed[i] * TAU + y[i] * 9f) *
                0.10f * drive + windX * (0.7f + 0.6f * d) +
                fingerVX * fall * 3.2f - vx[i]) * 2.0f
              if (beatHit) vy[i] -= 0.16f * beat * (0.4f + band)
              if (burstHit) {
                val push = exp(-abs(x[i] - burstX) * 3f) * 0.8f
                vy[i] -= push
                vx[i] += (x[i] - burstX) * push * 1.5f
              }
              if (y[i] < -hRatio * 0.52f) {
                respawn(i, style, bands, initial = false)
                continue
              }
            }
            AudioVisualizerStyle.AnimeStarlightIdol -> {
              if (i % 9 == 0) { // meteor at constant streak velocity
                val speed = (0.75f + 0.65f * level + 0.85f * gust) * (0.6f + 0.5f * drive)
                ax += ((0.55f + 0.45f * d) * speed - vx[i]) * 2.2f
                ay += ((0.38f + 0.31f * d) * speed - vy[i]) * 2.2f
                if (burstHit) {
                  vx[i] += 0.35f
                  vy[i] += 0.24f
                }
                if (x[i] > wRatio * 0.60f || y[i] > hRatio * 0.56f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              } else { // star: spring home, finger gravity nudges it
                ax += (homeX[i] - x[i]) * 2.2f + (fingerX - x[i]) * fall * 1.4f
                ay += (homeY[i] - y[i]) * 2.2f + (fingerY - y[i]) * fall * 1.4f
              }
            }
            AudioVisualizerStyle.HackerBinaryStorm -> {
              ay += 0.85f // spray arcs back to the sea
              ax += windX * 0.5f + fingerVX * fall * 2.4f
              ay += fingerVY * fall * 1.6f
              if (beatHit) vy[i] -= 0.26f * beat * (0.35f + band)
              if (burstHit) {
                val push = exp(-abs(x[i] - burstX) * 3.4f) * 0.9f
                vy[i] -= push
                vx[i] += (x[i] - burstX) * push
              }
              if (y[i] > hRatio * 0.48f && vy[i] > 0f) {
                respawn(i, style, bands, initial = false)
                continue
              }
            }
            AudioVisualizerStyle.HackerNeuralNet -> {
              // Firefly wander around home; the hand attracts the swarm.
              val wanderX = homeX[i] + sin(time * (0.5f + seed[i]) + seed[i] * TAU) * 0.07f
              val wanderY = homeY[i] + cos(time * (0.4f + seed[i] * 0.8f) + seed[i] * TAU * 1.7f) * 0.06f
              ax += (wanderX - x[i]) * 1.7f + (fingerX - x[i]) * fall * 3.4f +
                fingerVX * fall * 1.2f
              ay += (wanderY - y[i]) * 1.7f + (fingerY - y[i]) * fall * 3.4f +
                fingerVY * fall * 1.2f
              if (beatHit) vy[i] -= 0.06f * beat
              if (burstHit) {
                val distB = sqrt((x[i] - burstX) * (x[i] - burstX) +
                  (y[i] - burstY) * (y[i] - burstY)).coerceAtLeast(0.03f)
                val push = exp(-distB * 2.8f) * 0.85f
                vx[i] += (x[i] - burstX) / distB * push
                vy[i] += (y[i] - burstY) / distB * push
              }
            }
            AudioVisualizerStyle.MangaPanelPop -> {
              if (i % 4 == 0) {
                // Dancer on a jump spring, bouncier than the concert
                // crowd; the finger is the DJ's hand over the floor.
                ax += (homeX[i] - x[i]) * 18f - vx[i] * 3f
                ay += (homeY[i] - y[i]) * 26f - vy[i] * 3.2f
                if (beatHit) {
                  vy[i] -= (0.17f + 0.26f * beat) * (0.50f + 0.75f * band) *
                    (0.75f + 0.45f * d)
                }
                if (fall > 0.01f) vy[i] -= fall * dt * 2.4f
                if (burstHit) {
                  val distB = sqrt((x[i] - burstX) * (x[i] - burstX) +
                    (y[i] - burstY) * (y[i] - burstY)).coerceAtLeast(0.03f)
                  vy[i] -= exp(-distB * 2.6f) * 0.48f
                }
                if (y[i] > homeY[i] + 0.015f) {
                  y[i] = homeY[i] + 0.015f
                  if (vy[i] > 0f) vy[i] = 0f
                }
              } else {
                // Laser dust / confetti: slow fall, beat tosses it up,
                // drag swirls it through the beams.
                ay += (0.04f + 0.04f * d - vy[i]) * 1.5f
                ax += (sin(time * (1.6f + seed[i] * 2f) + seed[i] * TAU) * 0.05f +
                  windX * 0.5f + fingerVX * fall * 2.6f - vx[i]) * 1.6f
                ay += fingerVY * fall * 1.4f
                angle[i] += spin[i] * dt * (1f + gust)
                if (beatHit) vy[i] -= 0.14f * beat * (0.4f + band)
                if (y[i] > hRatio * 0.56f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              }
            }
            AudioVisualizerStyle.MangaActionFrame -> {
              // The wave: a crest of lifted people rolling left to right
              // through the stands, faster and taller with the music; a
              // second counter-wave joins on loud beats. Spring-tracking
              // the crest target is what makes arms rise and fall in turn.
              val phase = time * 0.16f * (0.65f + 0.80f * level + 0.60f * gust)
              val waveFx = phase % 1.45f - 0.22f
              val fx = bandPos[i]
              val crest = exp(-((fx - waveFx) / 0.11f).let { it * it })
              val counterFx = 1.22f - (phase * 0.83f) % 1.45f
              val counter = exp(-((fx - counterFx) / 0.11f).let { it * it }) *
                (0.25f + 0.75f * beat)
              var lift = (crest + counter * 0.7f) *
                (0.030f + 0.045f * level + 0.040f * beat)
              // Dragging lifts the section under the finger; a tap sends
              // your own wave rippling out from where you touched.
              lift += fall * 0.055f
              if (shockAge < 1.2f) {
                val ringDist = abs(x[i] - shockX)
                val ringR = shockAge * 0.85f
                lift += exp(-((ringDist - ringR) / 0.08f).let { it * it }) *
                  0.05f * shockPower
              }
              val targetY = homeY[i] - lift.coerceAtMost(0.10f)
              ax += (homeX[i] - x[i]) * 18f - vx[i] * 3f
              ay += (targetY - y[i]) * 28f - vy[i] * 4.6f
              if (beatHit) vy[i] -= 0.10f * beat * (0.50f + 0.70f * band)
              if (y[i] > homeY[i] + 0.015f) {
                y[i] = homeY[i] + 0.015f
                if (vy[i] > 0f) vy[i] = 0f
              }
            }
            AudioVisualizerStyle.MangaInkBurst -> {
              if (i % 4 == 0) {
                // Spectator: gentler bounce than the concert crowd, big
                // jump on the beat when a shell bursts overhead.
                ax += (homeX[i] - x[i]) * 18f - vx[i] * 3f
                ay += (homeY[i] - y[i]) * 24f - vy[i] * 3.4f
                if (beatHit) {
                  vy[i] -= (0.12f + 0.20f * beat) * (0.50f + 0.75f * band) *
                    (0.75f + 0.45f * d)
                }
                if (fall > 0.01f) vy[i] -= fall * dt * 1.8f
                if (burstHit) {
                  val distB = sqrt((x[i] - burstX) * (x[i] - burstX) +
                    (y[i] - burstY) * (y[i] - burstY)).coerceAtLeast(0.03f)
                  vy[i] -= exp(-distB * 2.6f) * 0.40f
                }
                if (y[i] > homeY[i] + 0.015f) {
                  y[i] = homeY[i] + 0.015f
                  if (vy[i] > 0f) vy[i] = 0f
                }
              } else {
                // Glitter drifting down from the shells, tossed back up
                // on the beat and stirred by the finger.
                ay += (0.035f + 0.045f * d - vy[i]) * 1.4f
                ax += (sin(time * (1.4f + seed[i] * 2f) + seed[i] * TAU) * 0.04f +
                  windX * 0.5f + fingerVX * fall * 2.2f - vx[i]) * 1.5f
                angle[i] += spin[i] * dt
                if (beatHit) vy[i] -= 0.12f * beat * (0.4f + band)
                if (y[i] > hRatio * 0.56f) {
                  respawn(i, style, bands, initial = false)
                  continue
                }
              }
            }
            AudioVisualizerStyle.MangaScreentoneWave -> {
              // Ash rises on thermal air; embers jump on the beat.
              val rise = -(0.035f + 0.10f * d + 0.09f * band + 0.10f * gust) *
                (0.55f + 0.55f * drive)
              ay += (rise - vy[i]) * 1.7f
              ax += (sin(time * 1.3f + seed[i] * TAU + y[i] * 5f) * 0.035f +
                windX * 0.6f + fingerVX * fall * 2f - vx[i]) * 1.5f
              if (beatHit && i % 4 == 0) vy[i] -= 0.22f * beat * (0.4f + band)
              if (burstHit) vy[i] -= exp(-abs(x[i] - burstX) * 3f) * 0.55f
              if (y[i] < -hRatio * 0.56f) {
                respawn(i, style, bands, initial = false)
                continue
              }
            }
            else -> Unit
          }
        }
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
  if (isCinematicStyle(style)) {
    // Premium mini-scene backdrop: deep gradient card, clipped corners,
    // so each cinematic icon reads like a film still in the sheet.
    val card = Path().apply {
      addRoundRect(
        RoundRect(
          left = 0f, top = 0f, right = size.width, bottom = size.height,
          cornerRadius = CornerRadius(minDim * 0.16f),
        ),
      )
    }
    clipPath(card) {
      drawRect(
        brush = Brush.verticalGradient(
          listOf(Color(0xFF0B1220), Color(0xFF16233A), Color(0xFF070B14)),
        ),
      )
      drawRect(
        brush = Brush.radialGradient(
          colors = listOf(tone(1).copy(alpha = 0.28f), Color.Transparent),
          center = center,
          radius = size.maxDimension * 0.62f,
        ),
      )
    }
    clipPath(card) { drawCinematicPreviewMotif(style, colors) }
    return
  }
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
    else -> Unit // cinematic motifs: drawCinematicPreviewMotif

  }
}

/**
 * Cinematic realistic set (v15, owner verdict 2 Jan 2027: the hacker /
 * anime / manga motifs are retired — flat shapes, no depth, no physics).
 * The same fifteen stored enum names now render fifteen real-world scenes:
 * monsoon rain, solar corona, lightning storm, ocean swell, firefly
 * forest, campfire, meteor shower, black hole, concert crowd, tornado,
 * festival fireworks, waterfall, DJ party lasers, lava flow and
 * stadium wave. The four party scenes put a real audience in the frame:
 * silhouetted people with spring physics who jump on the beat, throw
 * their hands and phone lights up, and answer the finger with a wave.
 * Stored names never change, so a saved selection simply wakes up as the
 * new scene — nothing crashes, nothing is lost.
 *
 * What makes it cinematic instead of flat: every scene is built in depth
 * layers (sky gradient -> far silhouette -> hero -> near particles ->
 * vignette + faint film grain), particles carry a real depth value (far
 * ones small, dim and slow; near ones large, bright and fast, drawn in
 * three depth passes), glow is layered alpha (never blur, never a brush
 * per particle), and the pool simulates actual forces per scene — gravity
 * and terminal velocity for rain, jump springs for the crowds, Kepler-style
 * orbital speed for the black hole, vortex spin for the tornado, wander +
 * attraction for fireflies. The finger is weather, current, wind or
 * gravity depending on the scene; a tap bursts/splashes/scatters; the
 * beat flares, swells, strikes or erupts. Counts are capped at three
 * quarters of the pool (315 / 180 on low-end) and every path is reused,
 * so the tick stays smooth on a low-end phone.
 */
private fun DrawScope.drawCinematicVisualizer(style: AudioVisualizerStyle, frame: PremiumFrame) {
  val minDim = size.minDimension
  val center = Offset(size.width / 2f, size.height / 2f)
  val pool = frame.pool
  val cap = pool.count * 3 / 4
  val touch = frame.touch
  val touchX = (touch?.x ?: 0.5f) * size.width
  val touchY = (touch?.y ?: 0.5f) * size.height
  val touchStrength = touch?.strength ?: 0f
  val energy = (0.35f + frame.level + frame.beat * 0.9f).coerceIn(0.2f, 2.2f)
  val time = frame.time

  /** Scene colour kept realistic, tinted a little toward the user palette. */
  fun mix(fixed: Color, paletteIndex: Int, amount: Float = 0.26f): Color =
    lerp(fixed, frame.color(paletteIndex), amount)

  fun sky(top: Color, bottom: Color) {
    val t = if (frame.isLight) lerp(top, Color.White, 0.40f) else top
    val b = if (frame.isLight) lerp(bottom, Color.White, 0.34f) else bottom
    drawRect(brush = Brush.verticalGradient(listOf(t, b)))
  }

  /** Layered-alpha glow: three soft discs, no blur, no brush allocation. */
  fun glow(x: Float, y: Float, radius: Float, color: Color, alpha: Float) {
    if (radius <= 0f || alpha <= 0.003f) return
    drawCircle(color.copy(alpha = alpha * 0.10f), radius, Offset(x, y))
    drawCircle(color.copy(alpha = alpha * 0.16f), radius * 0.62f, Offset(x, y))
    drawCircle(color.copy(alpha = alpha * 0.22f), radius * 0.34f, Offset(x, y))
  }

  fun hash(n: Float): Float {
    val s = sin(n * 127.1f) * 43758.5453f
    return s - floor(s)
  }

  fun px(i: Int): Float = center.x + pool.x[i] * minDim
  fun py(i: Int): Float = center.y + pool.y[i] * minDim
  fun depthOf(i: Int): Float = pool.depth[i]
  fun bucket(i: Int): Int = (pool.depth[i] * 3f).toInt().coerceAtMost(2)

  /** Rolling silhouette ridge (hills / mountains / shore) in one reused path. */
  fun ridge(baseY: Float, amp: Float, color: Color, seed: Float, alpha: Float = 1f) {
    val path = frame.facetPath
    path.reset()
    val steps = 28
    for (s in 0..steps) {
      val fx = s.toFloat() / steps
      val n = sin(fx * 5.1f + seed) * 0.45f + sin(fx * 11.7f + seed * 2.3f) * 0.30f +
        sin(fx * 23.9f + seed * 4.1f) * 0.25f
      val x = fx * size.width
      val y = baseY - (0.5f + 0.5f * n) * amp
      if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.lineTo(size.width, size.height)
    path.lineTo(0f, size.height)
    path.close()
    drawPath(path, color.copy(alpha = alpha))
  }

  /** Expanding shock ring from the last beat/tap, eased and fading. */
  fun shockRing(x: Float, y: Float, maxRadius: Float, color: Color) {
    val age = pool.shockAge
    if (age > 0.9f) return
    val progress = (age / 0.9f).coerceIn(0f, 1f)
    val eased = 1f - (1f - progress) * (1f - progress)
    drawCircle(
      color.copy(alpha = (1f - progress) * 0.55f * pool.shockPower),
      maxRadius * eased,
      Offset(x, y),
      style = Stroke(minDim * 0.006f * (1f - progress) + 1f),
    )
  }

  /**
   * One audience member, back view: head, shoulders, two arms that rise
   * with [armLift] (0 = down, 1 = hands in the air), an optional glowing
   * phone in the right hand and an optional glow stick in the left.
   * Silhouette only — four shapes, so a whole crowd stays cheap.
   */
  fun person(
    x: Float,
    baseY: Float,
    scale: Float,
    body: Color,
    armLift: Float,
    sway: Float,
    phone: Boolean,
    glowColor: Color,
  ) {
    val lift = armLift.coerceIn(0f, 1.15f)
    val shoulderY = baseY - scale * 0.46f
    val handY = baseY - scale * (0.52f + 0.78f * lift)
    val handSpread = scale * (0.48f - 0.16f * lift)
    val armWidth = (scale * 0.13f).coerceAtLeast(1.5f)
    drawLine(body, Offset(x - scale * 0.30f, shoulderY),
      Offset(x - handSpread + sway, handY), armWidth, StrokeCap.Round)
    drawLine(body, Offset(x + scale * 0.30f, shoulderY),
      Offset(x + handSpread + sway, handY), armWidth, StrokeCap.Round)
    drawOval(body, topLeft = Offset(x - scale * 0.40f, baseY - scale * 0.52f),
      size = Size(scale * 0.80f, scale * 0.58f))
    drawCircle(body, scale * 0.17f, Offset(x + sway * 0.4f, baseY - scale * 0.66f))
    if (phone) {
      val hx = x + handSpread + sway
      if (scale > minDim * 0.07f) {
        glow(hx, handY - scale * 0.08f, scale * 0.34f, Color(0xFFDCECFF), 0.75f)
      }
      drawRect(Color(0xFFF4F9FF).copy(alpha = 0.92f),
        topLeft = Offset(hx - scale * 0.065f, handY - scale * 0.20f),
        size = Size(scale * 0.13f, scale * 0.20f))
    }
    if (glowColor != Color.Transparent) {
      val hx = x - handSpread + sway
      glow(hx, handY - scale * 0.16f, scale * 0.30f, glowColor, 0.8f)
      drawLine(glowColor, Offset(hx, handY),
        Offset(hx + sway * 1.6f, handY - scale * 0.36f),
        (scale * 0.07f).coerceAtLeast(1.4f), StrokeCap.Round)
    }
  }

  /** How high member [i]'s hands are: music + beat + actual jump height. */
  fun armLiftOf(i: Int): Float =
    (0.28f + 0.42f * frame.level + 0.55f * frame.beat +
      (pool.homeY[i] - pool.y[i]) * 4.5f +
      0.16f * sin(time * 3.2f + pool.seed[i] * TAU)).coerceIn(0f, 1.15f)

  /** A tumbling confetti slip (pool particle) in its band colour. */
  fun confettiSlip(i: Int, alphaScale: Float = 1f) {
    val d = depthOf(i)
    val angle = pool.angle[i] + time * pool.spin[i] * 2f
    val len = minDim * 0.017f * (0.55f + 0.75f * d)
    val dx = cos(angle) * len
    val dy = sin(angle) * len * 0.6f
    drawLine(
      frame.colorAt(pool.bandPos[i]).copy(alpha = (0.35f + 0.60f * d) * alphaScale),
      Offset(px(i) - dx, py(i) - dy), Offset(px(i) + dx, py(i) + dy),
      (minDim * 0.006f * (0.6f + d)).coerceAtLeast(1.2f), StrokeCap.Round,
    )
  }

  when (style) {
    // ── Monsoon Rain ──────────────────────────────────────────────────
    AudioVisualizerStyle.HackerCodeRain -> {
      sky(mix(Color(0xFF16202E), 0, 0.18f), mix(Color(0xFF2C3E50), 1, 0.18f))
      ridge(size.height * 0.78f, minDim * 0.16f, Color(0xFF101A26), seed = 1.7f, alpha = 0.85f)
      val waterY = size.height * 0.86f
      drawRect(
        brush = Brush.verticalGradient(
          listOf(mix(Color(0xFF33506B), 1, 0.30f), Color(0xFF0D1622)),
          startY = waterY, endY = size.height,
        ),
        topLeft = Offset(0f, waterY),
        size = Size(size.width, size.height - waterY),
      )
      // Moon glow behind cloud, brightening with the level.
      glow(size.width * 0.78f, size.height * 0.16f, minDim * 0.34f,
        Color(0xFFBFD6E8), 0.35f + 0.45f * frame.level)
      drawCircle(Color(0xFFE8F1F8).copy(alpha = 0.85f), minDim * 0.045f,
        Offset(size.width * 0.78f, size.height * 0.16f))
      // Splash ripples where drops actually landed (pool ring buffer).
      for (r in 0 until 4) {
        val age = pool.ripples[r * 4 + 2]
        if (age > 0.8f) continue
        val progress = age / 0.8f
        val rx = center.x + pool.ripples[r * 4] * minDim
        val rr = minDim * (0.02f + 0.10f * progress) * pool.ripples[r * 4 + 3]
        drawOval(
          Color(0xFFCFE4F2).copy(alpha = (1f - progress) * 0.65f),
          topLeft = Offset(rx - rr, waterY + minDim * 0.012f - rr * 0.22f),
          size = Size(rr * 2f, rr * 0.44f),
          style = Stroke(1.4f),
        )
      }
      // Rain streaks in depth passes: far = short/faint, near = long/bright.
      val slant = pool.windX * 0.35f + touchStrength * (touch?.velocityX ?: 0f) * 0.05f
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          val len = minDim * (0.025f + 0.075f * d) * (0.7f + 0.5f * energy)
          val x = px(i)
          val y = py(i)
          drawLine(
            mix(Color(0xFFB9D2E6), 1, 0.35f).copy(alpha = 0.14f + 0.55f * d),
            Offset(x - slant * len, y - len),
            Offset(x, y),
            strokeWidth = 0.8f + 1.8f * d,
            cap = StrokeCap.Round,
          )
        }
      }
      // Mist band hugging the water.
      glow(center.x, waterY, size.width * 0.55f, Color(0xFF9FB8CC), 0.16f + 0.10f * frame.level)
    }

    // ── Solar Corona ──────────────────────────────────────────────────
    AudioVisualizerStyle.HackerGlitchCore -> {
      sky(Color(0xFF070408), mix(Color(0xFF1D0E12), 0, 0.30f))
      val sunR = minDim * (0.20f + 0.035f * frame.bass + 0.045f * frame.beat)
      val corona = mix(Color(0xFFFF9A3C), 1, 0.22f)
      glow(center.x, center.y, sunR * 3.1f, corona, 0.55f + 0.65f * frame.beat + 0.3f * frame.level)
      // Corona streamers: length rides the spectrum, slowly rotating.
      val rays = if (frame.lowEnd) 36 else 56
      for (r in 0 until rays) {
        val fraction = r.toFloat() / rays
        val angle = fraction * TAU + time * 0.03f + (touch?.spinAngle ?: 0f) * 0.25f
        val reach = sunR * (1.25f + 1.15f * frame.bandAt(fraction) * energy.coerceAtMost(1.6f) / 1.6f +
          0.35f * hash(r * 3.1f))
        drawLine(
          corona.copy(alpha = 0.10f + 0.30f * frame.bandAt(fraction)),
          Offset(center.x + cos(angle) * sunR * 0.98f, center.y + sin(angle) * sunR * 0.98f),
          Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach),
          strokeWidth = minDim * 0.010f,
          cap = StrokeCap.Round,
        )
      }
      // Prominence loops arcing off the limb, swelling on the beat.
      for (p in 0 until 5) {
        val start = hash(p * 7.7f) * TAU + time * 0.05f * if (p % 2 == 0) 1f else -1f
        val loopR = sunR * (1.08f + 0.30f * frame.bandAt(p / 5f) + 0.22f * frame.beat)
        drawArc(
          mix(Color(0xFFFF5E3A), 0, 0.25f).copy(alpha = 0.55f + 0.35f * frame.beat),
          startAngle = start * 57.2958f,
          sweepAngle = 52f + 40f * hash(p * 3.3f),
          useCenter = false,
          topLeft = Offset(center.x - loopR, center.y - loopR),
          size = Size(loopR * 2f, loopR * 2f),
          style = Stroke(minDim * 0.008f, cap = StrokeCap.Round),
        )
      }
      // The disc itself: hot core to burning limb in one radial gradient.
      drawCircle(
        brush = Brush.radialGradient(
          colors = listOf(
            Color.White,
            mix(Color(0xFFFFD98A), 1, 0.18f),
            mix(Color(0xFFFF8A2A), 0, 0.20f),
            mix(Color(0xFFE84E12), 0, 0.22f),
          ),
          center = center,
          radius = sunR,
        ),
        radius = sunR,
        center = center,
      )
      // Plasma motes orbiting in the corona (pool physics).
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          if (i % 2 == 0) {
            glow(px(i), py(i), minDim * (0.012f + 0.030f * d),
              mix(Color(0xFFFFB35C), 1, 0.30f), (0.25f + 0.55f * d) * (0.6f + 0.6f * frame.level))
          } else {
            drawCircle(mix(Color(0xFFFFB35C), 1, 0.30f).copy(alpha = 0.25f + 0.5f * d),
              minDim * (0.004f + 0.008f * d), Offset(px(i), py(i)))
          }
        }
      }
      // Anamorphic lens flare through the disc, ghosts toward the finger.
      val flareAlpha = 0.20f + 0.45f * frame.beat + 0.20f * frame.level
      drawLine(Color(0xFFFFE2B0).copy(alpha = flareAlpha * 0.5f),
        Offset(0f, center.y), Offset(size.width, center.y), minDim * 0.006f, StrokeCap.Round)
      drawLine(Color.White.copy(alpha = flareAlpha),
        Offset(center.x - sunR * 2.4f, center.y), Offset(center.x + sunR * 2.4f, center.y),
        minDim * 0.003f, StrokeCap.Round)
      if (touchStrength > 0.02f) {
        glow(touchX, touchY, minDim * 0.16f, corona, 0.7f * touchStrength)
      }
      shockRing(center.x, center.y, minDim * 0.62f, corona)
    }

    // ── Lightning Storm ───────────────────────────────────────────────
    AudioVisualizerStyle.HackerFirewall -> {
      sky(Color(0xFF0A0F18), mix(Color(0xFF1B2636), 0, 0.22f))
      // Cloud deck: soft dark masses drifting, lit from inside on a strike.
      val flash = if (pool.shockAge < 0.5f) (1f - pool.shockAge / 0.5f) * pool.shockPower else 0f
      val clouds = if (frame.lowEnd) 9 else 14
      for (c in 0 until clouds) {
        val cx = ((hash(c * 5.3f) + time * 0.008f * (0.5f + hash(c * 2.1f))) % 1.2f - 0.1f) * size.width
        val cy = size.height * (0.04f + 0.20f * hash(c * 9.1f))
        val cr = minDim * (0.16f + 0.20f * hash(c * 4.7f))
        val lit = lerp(Color(0xFF232F42), Color(0xFF8FA8C8), flash * 0.75f)
        glow(cx, cy, cr, lit, 0.85f)
        drawOval(lit.copy(alpha = 0.55f), topLeft = Offset(cx - cr * 0.8f, cy - cr * 0.34f),
          size = Size(cr * 1.6f, cr * 0.68f))
      }
      ridge(size.height * 0.88f, minDim * 0.14f, Color(0xFF0B1220), seed = 4.2f)
      // Faint rain under the storm (pool).
      for (i in 0 until cap) {
        val d = depthOf(i)
        val len = minDim * (0.02f + 0.05f * d)
        drawLine(Color(0xFFA9C2DC).copy(alpha = 0.08f + 0.30f * d),
          Offset(px(i) - len * 0.25f, py(i) - len), Offset(px(i), py(i)),
          strokeWidth = 0.8f + 1.2f * d, cap = StrokeCap.Round)
      }
      // The bolt: jagged main channel + branches, regenerated per strike
      // (pool.boltSeed), flickering as it decays. Beat and tap both strike.
      if (flash > 0.02f || frame.beat > 0.55f) {
        val boltTopX = center.x + pool.boltX * minDim
        val boltAlpha = (flash.coerceAtLeast(frame.beat * 0.7f) *
          (0.72f + 0.28f * sin(time * 80f))).coerceIn(0f, 1f)
        val segments = 13
        var prevX = boltTopX
        var prevY = size.height * 0.14f
        val boltColor = mix(Color(0xFFCFE6FF), 1, 0.20f)
        for (s in 1..segments) {
          val fy = s.toFloat() / segments
          val nx = boltTopX + (hash(pool.boltSeed * 31f + s * 7.3f) - 0.5f) * minDim * 0.20f *
            sin(fy * PI.toFloat())
          val ny = size.height * (0.14f + 0.70f * fy)
          glow(prevX, prevY, minDim * 0.10f, boltColor, boltAlpha * 0.8f)
          drawLine(boltColor.copy(alpha = boltAlpha * 0.55f), Offset(prevX, prevY), Offset(nx, ny),
            minDim * 0.016f, StrokeCap.Round)
          drawLine(Color.White.copy(alpha = boltAlpha), Offset(prevX, prevY), Offset(nx, ny),
            minDim * 0.005f, StrokeCap.Round)
          if (s % 4 == 2) { // branch fork
            val dir = if (hash(pool.boltSeed + s) > 0.5f) 1f else -1f
            var bx = nx
            var by = ny
            for (b in 1..4) {
              val nbx = bx + dir * minDim * (0.03f + 0.05f * hash(pool.boltSeed * 13f + s * 3f + b))
              val nby = by + minDim * 0.045f
              drawLine(boltColor.copy(alpha = boltAlpha * (0.75f - b * 0.16f)),
                Offset(bx, by), Offset(nbx, nby), minDim * 0.004f, StrokeCap.Round)
              bx = nbx
              by = nby
            }
          }
          prevX = nx
          prevY = ny
        }
        glow(prevX, prevY, minDim * 0.30f, boltColor, boltAlpha)
        // Whole-scene flash wash, strongest at the strike instant.
        drawRect(Color(0xFFDCECFF).copy(alpha = flash * 0.16f))
      }
    }

    // ── Ocean Swell ───────────────────────────────────────────────────
    AudioVisualizerStyle.HackerBinaryStorm -> {
      sky(mix(Color(0xFF1A2E4A), 0, 0.20f), mix(Color(0xFF7A5A7E), 2, 0.30f))
      val sunX = size.width * 0.5f + pool.steerX * minDim * 0.4f
      val sunY = size.height * 0.34f
      glow(sunX, sunY, minDim * 0.42f, mix(Color(0xFFFFB37A), 1, 0.25f),
        0.55f + 0.5f * frame.beat + 0.25f * frame.level)
      drawCircle(mix(Color(0xFFFFD9A8), 1, 0.15f), minDim * (0.055f + 0.012f * frame.beat),
        Offset(sunX, sunY))
      // Four wave layers, far to near: darker, taller, faster in front.
      val layers = 4
      for (layer in 0 until layers) {
        val depthF = layer.toFloat() / (layers - 1)
        val baseY = size.height * (0.42f + 0.15f * layer)
        val amp = minDim * (0.018f + 0.045f * depthF) *
          (0.55f + 0.75f * frame.level + 0.85f * frame.beat)
        val speed = time * (0.7f + 0.8f * depthF) * (0.6f + 0.7f * energy)
        val path = frame.ribbonPath
        path.reset()
        val steps = 40
        for (s in 0..steps) {
          val fx = s.toFloat() / steps
          val bandLift = frame.bandAt(fx) * minDim * 0.03f * depthF
          val fingerLift = frame.touchColumnBoost(fx, 0.13f) * minDim * 0.07f * depthF
          val y = baseY + sin(fx * 9f - speed + layer * 1.7f) * amp +
            sin(fx * 23f - speed * 1.7f) * amp * 0.35f - bandLift - fingerLift
          if (s == 0) path.moveTo(0f, y) else path.lineTo(fx * size.width, y)
        }
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        val waveColor = lerp(mix(Color(0xFF2E5F7A), 1, 0.30f), Color(0xFF0A2438), depthF)
        drawPath(path, waveColor.copy(alpha = 0.72f + 0.28f * depthF))
        // Foam crest: bright broken line riding the same curve.
        if (layer >= layers - 2) {
          for (s in 0..steps) {
            val fx = s.toFloat() / steps
            if (hash(s * 3.7f + layer * 19f + (time * 2f).toInt()) < 0.35f) continue
            val y = baseY + sin(fx * 9f - speed + layer * 1.7f) * amp +
              sin(fx * 23f - speed * 1.7f) * amp * 0.35f -
              frame.bandAt(fx) * minDim * 0.03f * depthF -
              frame.touchColumnBoost(fx, 0.13f) * minDim * 0.07f * depthF
            drawCircle(Color(0xFFEAF6FA).copy(alpha = 0.25f + 0.5f * depthF * frame.level + 0.3f * frame.beat),
              minDim * (0.004f + 0.007f * hash(s * 9.1f)), Offset(fx * size.width, y))
          }
        }
      }
      // Sun glitter path on the water.
      for (g in 0 until 26) {
        val gy = size.height * (0.46f + 0.50f * hash(g * 6.3f))
        val spread = minDim * (0.03f + 0.16f * (gy / size.height))
        val gx = sunX + (hash(g * 11.7f + (time * 3f).toInt() * 0.37f) - 0.5f) * 2f * spread
        drawLine(mix(Color(0xFFFFC98F), 1, 0.25f).copy(alpha = 0.20f + 0.45f * frame.level),
          Offset(gx - minDim * 0.02f, gy), Offset(gx + minDim * 0.02f, gy),
          1.6f, StrokeCap.Round)
      }
      // Spray thrown off the crests (pool arcs under gravity).
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          drawCircle(Color(0xFFEAF6FA).copy(alpha = 0.15f + 0.55f * d),
            minDim * (0.003f + 0.008f * d), Offset(px(i), py(i)))
        }
      }
      shockRing(touchX, size.height * 0.72f, minDim * 0.5f, Color(0xFFCFEAF2))
    }

    // ── Firefly Forest ────────────────────────────────────────────────
    AudioVisualizerStyle.HackerNeuralNet -> {
      sky(Color(0xFF04140F), mix(Color(0xFF0B2A20), 0, 0.30f))
      // Distant canopy + near trunks framing the clearing.
      ridge(size.height * 0.72f, minDim * 0.30f, Color(0xFF06231A), seed = 8.4f, alpha = 0.9f)
      for (side in 0..1) {
        val trunkX = if (side == 0) size.width * 0.06f else size.width * 0.94f
        drawLine(Color(0xFF03100B), Offset(trunkX, size.height),
          Offset(trunkX + (if (side == 0) 1f else -1f) * minDim * 0.05f, size.height * 0.18f),
          minDim * 0.055f, StrokeCap.Round)
        for (c in 0 until 5) {
          val cx = trunkX + (hash(side * 31f + c * 7f) - 0.5f) * minDim * 0.34f
          val cy = size.height * (0.06f + 0.16f * hash(side * 17f + c * 3f))
          glow(cx, cy, minDim * (0.14f + 0.10f * hash(c * 5f)), Color(0xFF0A3524), 0.9f)
        }
      }
      // Grass blades swaying at the bottom.
      val blades = if (frame.lowEnd) 36 else 60
      for (b in 0 until blades) {
        val fx = hash(b * 4.3f)
        val bx = fx * size.width
        val sway = sin(time * (1.1f + frame.level) + b * 1.3f) * minDim * 0.016f +
          pool.windX * minDim * 0.05f
        val bh = minDim * (0.05f + 0.09f * hash(b * 8.9f))
        drawLine(Color(0xFF0D3B28).copy(alpha = 0.9f), Offset(bx, size.height),
          Offset(bx + sway, size.height - bh), 2f, StrokeCap.Round)
      }
      // Fireflies: blink pulses that sync up and flare on the beat.
      val firefly = mix(Color(0xFFD8F78A), 1, 0.22f)
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          val blinkRaw = sin(time * (1.6f + 2.2f * frame.level) + pool.seed[i] * TAU +
            frame.beat * 2.2f)
          val blink = (blinkRaw.coerceAtLeast(0f)).let { it * it * it }
          val alpha = (0.08f + 0.92f * blink) * (0.35f + 0.65f * d) *
            (0.55f + 0.65f * energy.coerceAtMost(1.5f) / 1.5f)
          if (blink > 0.04f) {
            glow(px(i), py(i), minDim * (0.016f + 0.05f * d) * (0.7f + 0.7f * blink),
              firefly, alpha)
          }
          drawCircle(Color(0xFFF6FFD8).copy(alpha = alpha.coerceAtMost(1f)),
            minDim * (0.003f + 0.006f * d), Offset(px(i), py(i)))
        }
      }
      if (touchStrength > 0.02f) glow(touchX, touchY, minDim * 0.20f, firefly, 0.5f * touchStrength)
    }

    // ── Campfire Flames ───────────────────────────────────────────────
    AudioVisualizerStyle.AnimeSpiritFlame -> {
      sky(Color(0xFF060A18), mix(Color(0xFF141126), 2, 0.30f))
      // Faint stars.
      for (s in 0 until 40) {
        val tw = 0.25f + 0.55f * abs(sin(time * 1.4f + s * 2.7f))
        drawCircle(Color.White.copy(alpha = tw * 0.6f), 1.3f,
          Offset(hash(s * 3.9f) * size.width, hash(s * 7.1f) * size.height * 0.55f))
      }
      ridge(size.height * 0.86f, minDim * 0.18f, Color(0xFF0A0E1E), seed = 2.9f)
      val baseY = size.height * 0.84f
      val fireX = center.x + pool.windX * minDim * 0.06f
      // Heat glow pooling on the ground, breathing with bass/beat.
      glow(fireX, baseY, minDim * (0.52f + 0.16f * frame.beat),
        mix(Color(0xFFFF7A26), 0, 0.20f), 0.55f + 0.45f * frame.level + 0.5f * frame.beat)
      // Flame body: pool particles born at the logs, rising, shrinking and
      // cooling white -> yellow -> orange -> red as they age. Embers (every
      // 5th) fly higher; smoke (every 7th) drifts grey above.
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val lifeFrac = (pool.life[i] / pool.maxLife[i]).coerceIn(0f, 1f)
          val ageFrac = 1f - lifeFrac
          val d = depthOf(i)
          when {
            i % 7 == 0 -> glow(px(i), py(i), minDim * (0.05f + 0.09f * ageFrac),
              Color(0xFF8A8FA3), 0.16f * lifeFrac)
            i % 5 == 0 -> {
              glow(px(i), py(i), minDim * 0.02f, Color(0xFFFFB35C), 0.8f * lifeFrac)
              drawCircle(Color(0xFFFFE6B0).copy(alpha = lifeFrac),
                minDim * 0.004f * (0.5f + d), Offset(px(i), py(i)))
            }
            else -> {
              val w = minDim * (0.016f + 0.045f * lifeFrac) * (0.55f + 0.65f * d) *
                (0.8f + 0.45f * frame.bass + 0.35f * frame.beat)
              val h = w * (2.1f + 1.3f * lifeFrac)
              val flameColor = when {
                ageFrac < 0.22f -> lerp(Color.White, Color(0xFFFFD94A), ageFrac / 0.22f)
                ageFrac < 0.55f -> lerp(Color(0xFFFFD94A), Color(0xFFFF7A1E), (ageFrac - 0.22f) / 0.33f)
                else -> lerp(Color(0xFFFF7A1E), Color(0xFFB81E08), (ageFrac - 0.55f) / 0.45f)
              }
              drawOval(
                mix(flameColor, 1, 0.12f).copy(alpha = (0.16f + 0.50f * lifeFrac) * (0.5f + 0.5f * d)),
                topLeft = Offset(px(i) - w, py(i) - h),
                size = Size(w * 2f, h * 2f),
              )
            }
          }
        }
      }
      // Logs + stone ring in front of the flame base.
      for (log in 0 until 3) {
        val angle = -0.5f + log * 0.5f
        val lx = fireX + sin(angle) * minDim * 0.10f
        drawLine(Color(0xFF3A2415), Offset(lx - minDim * 0.13f, baseY + minDim * 0.015f),
          Offset(lx + minDim * 0.13f, baseY - minDim * 0.01f - abs(angle) * minDim * 0.02f),
          minDim * 0.030f, StrokeCap.Round)
        drawCircle(Color(0xFF6B4A2E), minDim * 0.016f,
          Offset(lx + minDim * 0.13f, baseY - minDim * 0.01f - abs(angle) * minDim * 0.02f))
      }
      for (stone in 0 until 9) {
        val fx = stone / 8f - 0.5f
        drawOval(Color(0xFF2A2E3A), topLeft = Offset(
          fireX + fx * minDim * 0.62f - minDim * 0.035f,
          baseY + minDim * (0.028f + 0.02f * abs(fx))),
          size = Size(minDim * 0.07f, minDim * 0.045f))
      }
      shockRing(fireX, baseY - minDim * 0.1f, minDim * 0.55f, Color(0xFFFF9A3C))
    }

    // ── Meteor Shower ─────────────────────────────────────────────────
    AudioVisualizerStyle.AnimeStarlightIdol -> {
      sky(Color(0xFF030712), mix(Color(0xFF0D1830), 0, 0.28f))
      // Milky-way band: soft dust clouds along a diagonal.
      for (m in 0 until 16) {
        val fx = m / 15f
        val mx = size.width * (0.08f + 0.84f * fx)
        val my = size.height * (0.78f - 0.62f * fx) + sin(fx * 9f) * minDim * 0.03f
        glow(mx, my, minDim * (0.13f + 0.10f * hash(m * 4.1f)),
          mix(Color(0xFF8FA8D8), 1, 0.35f), 0.30f + 0.20f * frame.level)
      }
      ridge(size.height * 0.92f, minDim * 0.20f, Color(0xFF050A16), seed = 6.1f)
      // Stars (pool, home-anchored, parallax with the finger) + meteors
      // (every 9th particle) streaking diagonally with fading tails.
      val parallaxX = touchStrength * (touchX - center.x) * 0.05f
      val parallaxY = touchStrength * (touchY - center.y) * 0.05f
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          if (i % 9 == 0) {
            val tail = minDim * (0.10f + 0.16f * d) * (0.7f + 0.6f * frame.beat)
            val dirX = 0.82f
            val dirY = 0.57f
            for (seg in 0 until 4) {
              val f0 = seg / 4f
              val f1 = (seg + 1) / 4f
              drawLine(
                mix(Color(0xFFCFE4FF), 1, 0.25f).copy(alpha = (1f - f0) * (0.35f + 0.6f * d)),
                Offset(px(i) - dirX * tail * f0, py(i) - dirY * tail * f0),
                Offset(px(i) - dirX * tail * f1, py(i) - dirY * tail * f1),
                strokeWidth = (1f + 2.4f * d) * (1f - f0 * 0.7f),
                cap = StrokeCap.Round,
              )
            }
            glow(px(i), py(i), minDim * 0.05f, Color(0xFFDCECFF), 0.9f)
            drawCircle(Color.White, minDim * 0.006f * (0.6f + d), Offset(px(i), py(i)))
          } else {
            val tw = 0.35f + 0.65f * abs(sin(time * (1.2f + d) + pool.seed[i] * TAU))
            val sx = px(i) + parallaxX * d
            val sy = py(i) + parallaxY * d
            drawCircle(Color.White.copy(alpha = tw * (0.25f + 0.75f * d)),
              minDim * (0.002f + 0.005f * d) * (1f + 0.5f * frame.treble), Offset(sx, sy))
            if (d > 0.82f) { // diffraction sparkle on the brightest stars
              val sp = minDim * 0.018f * tw
              drawLine(Color.White.copy(alpha = tw * 0.5f), Offset(sx - sp, sy), Offset(sx + sp, sy), 1.2f)
              drawLine(Color.White.copy(alpha = tw * 0.5f), Offset(sx, sy - sp), Offset(sx, sy + sp), 1.2f)
            }
          }
        }
      }
    }

    // ── Black Hole ────────────────────────────────────────────────────
    AudioVisualizerStyle.AnimeMechaCore -> {
      sky(Color(0xFF020208), mix(Color(0xFF0E0A1E), 2, 0.30f))
      for (s in 0 until 46) {
        drawCircle(Color.White.copy(alpha = 0.18f + 0.4f * hash(s * 6.7f)), 1.2f,
          Offset(hash(s * 2.9f) * size.width, hash(s * 8.3f) * size.height))
      }
      val discR = minDim * (0.17f + 0.025f * frame.bass + 0.050f * frame.beat)
      val hot = mix(Color(0xFFFFC46B), 1, 0.20f)
      glow(center.x, center.y, discR * (3.4f + 0.9f * frame.beat),
        mix(Color(0xFFFF7A26), 0, 0.22f),
        0.45f + 0.85f * frame.beat + 0.3f * frame.level)
      // Beat flash wash: the drop lights the whole scene for an instant.
      if (frame.beat > 0.55f) {
        drawRect(hot.copy(alpha = (frame.beat - 0.55f) * 0.16f))
      }
      // Relativistic jets along the spin axis, flaring on the beat.
      for (dir in listOf(-1f, 1f)) {
        val jetLen = minDim * (0.30f + 0.38f * frame.beat + 0.12f * frame.level) *
          (0.92f + 0.08f * sin(time * 26f + dir * 2f))
        drawLine(mix(Color(0xFF9AD4FF), 1, 0.30f).copy(alpha = 0.10f + 0.42f * frame.beat),
          Offset(center.x, center.y + dir * discR * 0.6f),
          Offset(center.x, center.y + dir * (discR + jetLen)),
          minDim * (0.020f + 0.016f * frame.beat), StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.15f + 0.45f * frame.beat),
          Offset(center.x, center.y + dir * discR * 0.6f),
          Offset(center.x, center.y + dir * (discR + jetLen * 0.8f)),
          minDim * 0.005f, StrokeCap.Round)
      }
      // Accretion disc particles: back half, then shadow, then front half.
      // Colour cools with orbital radius; streaks follow the tangent.
      fun discParticle(i: Int) {
        val radiusFrac = ((pool.homeY[i] - 0.16f) / 0.36f).coerceIn(0f, 1f)
        val color = when {
          radiusFrac < 0.3f -> lerp(Color.White, hot, radiusFrac / 0.3f)
          radiusFrac < 0.7f -> lerp(hot, Color(0xFFFF6A1E), (radiusFrac - 0.3f) / 0.4f)
          else -> lerp(Color(0xFFFF6A1E), Color(0xFF8A1E08), (radiusFrac - 0.7f) / 0.3f)
        }
        val tangentX = -sin(pool.angle[i])
        val tangentY = cos(pool.angle[i]) * 0.34f
        val streak = minDim * (0.014f + 0.030f * (1f - radiusFrac)) *
          (0.7f + 0.7f * energy + 0.8f * frame.beat)
        drawLine(
          mix(color, 1, 0.14f).copy(alpha = (0.35f + 0.65f * (1f - radiusFrac)) *
            (0.55f + 0.55f * frame.level + 0.45f * frame.beat)),
          Offset(px(i) - tangentX * streak, py(i) - tangentY * streak),
          Offset(px(i), py(i)),
          strokeWidth = 1f + 2.6f * (1f - radiusFrac),
          cap = StrokeCap.Round,
        )
      }
      for (i in 0 until cap) if (pool.y[i] < 0f) discParticle(i)
      // Lensed disc arcs bending over and under the shadow.
      for (arc in 0..1) {
        val arcR = discR * (1.18f + arc * 0.16f)
        drawArc(hot.copy(alpha = 0.35f + 0.3f * frame.beat),
          startAngle = if (arc == 0) 180f else 0f, sweepAngle = 180f, useCenter = false,
          topLeft = Offset(center.x - arcR, center.y - arcR * 1.02f),
          size = Size(arcR * 2f, arcR * 2.04f),
          style = Stroke(minDim * 0.007f, cap = StrokeCap.Round))
      }
      // Event horizon + photon ring.
      drawCircle(Color.Black, discR, center)
      drawCircle(Color.White.copy(alpha = 0.85f), discR * 1.015f, center,
        style = Stroke(minDim * 0.004f))
      drawCircle(hot.copy(alpha = (0.55f + 0.45f * frame.beat).coerceAtMost(1f)),
        discR * 1.07f, center,
        style = Stroke(minDim * (0.010f + 0.010f * frame.beat)))
      for (i in 0 until cap) if (pool.y[i] >= 0f) discParticle(i)
      // Infall streams on the beat: matter visibly spiralling in.
      if (frame.beat > 0.18f) {
        for (i in 0 until cap step 11) {
          drawLine(hot.copy(alpha = 0.30f * frame.beat),
            Offset(px(i), py(i)),
            Offset(center.x + (px(i) - center.x) * 0.45f,
              center.y + (py(i) - center.y) * 0.45f),
            1.6f, StrokeCap.Round)
        }
      }
      // Matter stream from the fingertip while dragging near the hole.
      if (touchStrength > 0.05f) {
        drawLine(hot.copy(alpha = 0.35f * touchStrength),
          Offset(touchX, touchY), center, minDim * 0.014f, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.55f * touchStrength),
          Offset(touchX, touchY), center, minDim * 0.004f, StrokeCap.Round)
        glow(touchX, touchY, minDim * 0.14f, hot, 0.8f * touchStrength)
      }
      shockRing(center.x, center.y, minDim * 0.66f, hot)
    }

    // ── Concert Crowd ─────────────────────────────────────────────────
    AudioVisualizerStyle.AnimeKawaiiBubbles -> {
      sky(mix(Color(0xFF0B0620), 2, 0.30f), mix(Color(0xFF1E0E3E), 0, 0.30f))
      val stageY = size.height * 0.36f
      // Stage backdrop screen with live spectrum bars.
      val screenW = size.width * 0.62f
      val screenH = size.height * 0.20f
      val screenX = center.x - screenW / 2f
      val screenTop = stageY - screenH
      glow(center.x, screenTop + screenH * 0.5f, minDim * 0.55f,
        frame.color(1), 0.35f + 0.45f * frame.beat + 0.25f * frame.level)
      drawRect(Color(0xFF0A0618).copy(alpha = 0.92f),
        topLeft = Offset(screenX, screenTop), size = Size(screenW, screenH))
      val bars = if (frame.lowEnd) 16 else 24
      for (b in 0 until bars) {
        val fraction = b.toFloat() / (bars - 1)
        val barH = screenH * (0.12f + 0.80f * frame.bandAt(fraction)) *
          (0.75f + 0.45f * frame.beat)
        val barW = screenW / bars
        drawRect(frame.colorAt(fraction).copy(alpha = 0.55f + 0.45f * frame.bandAt(fraction)),
          topLeft = Offset(screenX + b * barW + barW * 0.18f, stageY - barH),
          size = Size(barW * 0.64f, barH))
      }
      // Truss light dots along the top of the stage, chasing on the beat.
      val truss = if (frame.lowEnd) 9 else 13
      for (t in 0 until truss) {
        val tx = size.width * (0.06f + 0.88f * t / (truss - 1))
        val chase = 0.35f + 0.65f * abs(sin(time * (2f + 3f * frame.level) + t * 1.3f))
        glow(tx, size.height * 0.07f, minDim * 0.05f, frame.colorAt(t.toFloat() / truss),
          chase * (0.5f + 0.7f * frame.beat))
        drawCircle(Color.White.copy(alpha = chase), minDim * 0.008f,
          Offset(tx, size.height * 0.07f))
      }
      // Sweeping spot beams from the truss into the crowd; a drag pulls
      // the middle beams toward the finger like a follow-spot.
      val beams = if (frame.lowEnd) 5 else 7
      for (b in 0 until beams) {
        val fraction = b.toFloat() / (beams - 1)
        val originX = size.width * (0.08f + 0.84f * fraction)
        val sweep = sin(time * (0.55f + 0.75f * frame.level) + b * 1.9f) *
          size.width * (0.16f + 0.14f * frame.level + 0.10f * frame.beat)
        var targetX = originX + sweep
        var targetY = size.height * (0.72f + 0.20f * hash(b * 3.7f))
        if (touchStrength > 0.05f && b in 2..4) {
          targetX += (touchX - targetX) * touchStrength * 0.75f
          targetY += (touchY - targetY) * touchStrength * 0.75f
        }
        val beamColor = frame.colorAt(fraction + time * 0.03f)
        drawLine(beamColor.copy(alpha = 0.10f + 0.16f * frame.level + 0.20f * frame.beat),
          Offset(originX, size.height * 0.07f), Offset(targetX, targetY),
          minDim * (0.035f + 0.030f * frame.beat), StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.10f + 0.25f * frame.beat),
          Offset(originX, size.height * 0.07f), Offset(targetX, targetY),
          minDim * 0.006f, StrokeCap.Round)
        glow(targetX, targetY, minDim * 0.09f, beamColor, 0.35f + 0.45f * frame.beat)
      }
      // Performer silhouette centre stage, arm up on the beat.
      drawRect(Color(0xFF05030E), topLeft = Offset(0f, stageY),
        size = Size(size.width, minDim * 0.035f))
      person(center.x, stageY, minDim * 0.17f, Color(0xFF05030E),
        armLift = 0.45f + 0.55f * frame.beat,
        sway = sin(time * 2.2f) * minDim * 0.012f,
        phone = false, glowColor = Color.Transparent)
      glow(center.x, stageY - minDim * 0.10f, minDim * 0.20f, frame.color(0),
        0.30f + 0.40f * frame.beat)
      // Crowd floor haze, then confetti, then the audience far to near.
      drawRect(
        brush = Brush.verticalGradient(
          listOf(Color.Transparent, mix(Color(0xFF12082A), 0, 0.35f)),
          startY = size.height * 0.52f, endY = size.height,
        ),
        topLeft = Offset(0f, size.height * 0.52f),
        size = Size(size.width, size.height * 0.48f),
      )
      for (i in 0 until cap) if (i % 2 != 0) confettiSlip(i)
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (i % 2 != 0 || bucket(i) != pass) continue
          val d = depthOf(i)
          val scale = minDim * (0.085f + 0.080f * d)
          val body = lerp(Color(0xFF241447), Color(0xFF07030F), d)
          person(
            x = px(i), baseY = py(i) + scale * 0.52f, scale = scale, body = body,
            armLift = armLiftOf(i),
            sway = sin(time * (2.4f + frame.level * 2f) + pool.seed[i] * TAU) *
              minDim * 0.010f * (0.5f + d),
            phone = pool.seed[i] < 0.38f,
            glowColor = if (pool.seed[i] in 0.38f..0.56f) {
              frame.colorAt(pool.bandPos[i])
            } else {
              Color.Transparent
            },
          )
        }
      }
      shockRing(center.x, stageY, minDim * 0.62f, frame.color(1))
    }

    // ── Tornado Vortex ────────────────────────────────────────────────
    AudioVisualizerStyle.AnimeDragonAura -> {
      sky(Color(0xFF141A16), mix(Color(0xFF2E3A30), 0, 0.25f))
      // Storm cloud deck.
      for (c in 0 until 12) {
        val cx = ((hash(c * 4.9f) + time * 0.012f) % 1.2f - 0.1f) * size.width
        val cy = size.height * (0.02f + 0.14f * hash(c * 7.7f))
        glow(cx, cy, minDim * (0.18f + 0.16f * hash(c * 3.1f)), Color(0xFF39463C), 0.9f)
      }
      ridge(size.height * 0.94f, minDim * 0.10f, Color(0xFF10160F), seed = 5.5f)
      val groundY = size.height * 0.92f
      val funnelTopY = size.height * 0.10f
      val swayBase = center.x + pool.steerX * minDim * 0.8f + sin(time * 0.45f) * minDim * 0.04f
      // Funnel: stacked translucent ellipses, wide at the cloud, narrow at
      // the ground, centreline swaying more the higher it goes.
      val rings = if (frame.lowEnd) 16 else 24
      for (ring in 0 until rings) {
        val fy = ring.toFloat() / (rings - 1) // 0 top, 1 ground
        val y = funnelTopY + (groundY - funnelTopY) * fy
        val widthF = (1f - fy) * (1f - fy)
        val rx = minDim * (0.035f + 0.30f * widthF) * (0.85f + 0.35f * frame.level + 0.30f * frame.beat)
        val cx = swayBase + sin(time * 1.3f + fy * 4.5f) * minDim * 0.05f * (1f - fy) +
          (touchStrength * (touchX - center.x) * 0.35f * (1f - fy))
        val dust = mix(Color(0xFF9A8F7A), 2, 0.22f)
        drawOval(dust.copy(alpha = 0.10f + 0.16f * fy + 0.10f * frame.level),
          topLeft = Offset(cx - rx, y - rx * 0.16f), size = Size(rx * 2f, rx * 0.32f))
        drawOval(Color(0xFFCFC4AC).copy(alpha = 0.08f + 0.14f * fy),
          topLeft = Offset(cx - rx * 0.62f, y - rx * 0.10f), size = Size(rx * 1.24f, rx * 0.20f))
      }
      // Debris/dust particles spiralling up the vortex (pool); the far side
      // of the funnel draws dimmer, which sells the rotation.
      for (i in 0 until cap) {
        val facing = sin(pool.angle[i]) // -1 back, +1 front
        val d = depthOf(i)
        val alpha = (0.18f + 0.62f * (0.5f + 0.5f * facing)) * (0.5f + 0.5f * d)
        val streak = minDim * 0.02f * (0.6f + energy)
        drawLine(mix(Color(0xFFC9BBA0), 2, 0.25f).copy(alpha = alpha),
          Offset(px(i) - cos(pool.angle[i]) * streak, py(i)),
          Offset(px(i), py(i)),
          strokeWidth = 1f + 2f * d, cap = StrokeCap.Round)
      }
      // Dust ring boiling at the touchdown point.
      for (ring in 0 until 4) {
        val rr = minDim * (0.10f + ring * 0.07f) * (0.85f + 0.4f * frame.beat + 0.2f * frame.level)
        drawOval(Color(0xFFB8A888).copy(alpha = 0.20f - ring * 0.04f),
          topLeft = Offset(swayBase - rr, groundY - rr * 0.14f), size = Size(rr * 2f, rr * 0.28f))
      }
      shockRing(swayBase, groundY, minDim * 0.6f, Color(0xFFC9BBA0))
    }

    // ── Festival Fireworks ────────────────────────────────────────────
    AudioVisualizerStyle.MangaInkBurst -> {
      sky(Color(0xFF03061A), mix(Color(0xFF101E42), 0, 0.30f))
      for (star in 0 until 42) {
        drawCircle(Color.White.copy(alpha = 0.15f + 0.45f * hash(star * 6.1f)), 1.2f,
          Offset(hash(star * 2.7f) * size.width, hash(star * 8.9f) * size.height * 0.62f))
      }
      glow(size.width * 0.86f, size.height * 0.12f, minDim * 0.22f,
        Color(0xFFD8E4F2), 0.35f + 0.25f * frame.level)
      drawCircle(Color(0xFFF2F6FC), minDim * 0.034f,
        Offset(size.width * 0.86f, size.height * 0.12f))
      // One shell: rocket rising, then a two-ring burst with drooping
      // spark trails. [progress] 0..1 across the shell's whole life.
      fun shell(cx: Float, cy: Float, progress: Float, color: Color, power: Float) {
        if (progress < 0.22f) {
          val rise = progress / 0.22f
          val ry = size.height * 0.78f + (cy - size.height * 0.78f) * rise * rise
          drawLine(color.copy(alpha = 0.55f), Offset(cx, ry + minDim * 0.10f),
            Offset(cx, ry), 2.2f, StrokeCap.Round)
          glow(cx, ry, minDim * 0.045f, Color(0xFFFFD98A), 0.9f)
          drawCircle(Color.White, minDim * 0.007f, Offset(cx, ry))
          return
        }
        val burst = (progress - 0.22f) / 0.78f
        val eased = 1f - (1f - burst) * (1f - burst)
        val radius = minDim * 0.30f * power * eased
        val fade = (1f - burst) * (1f - burst)
        glow(cx, cy, radius * 1.15f, color, 0.55f * fade + 0.25f * frame.beat * fade)
        val sparks = if (frame.lowEnd) 20 else 30
        for (spark in 0 until sparks) {
          val angle = spark.toFloat() / sparks * TAU + hash(cx * 0.01f + spark) * 0.12f
          val ringF = if (spark % 2 == 0) 1f else 0.62f
          val sx = cx + cos(angle) * radius * ringF
          val sy = cy + sin(angle) * radius * ringF + burst * burst * minDim * 0.10f
          val trailF = 0.72f
          drawLine(color.copy(alpha = 0.75f * fade),
            Offset(cx + (sx - cx) * trailF, cy + (sy - cy) * trailF), Offset(sx, sy),
            2.0f, StrokeCap.Round)
          drawCircle(Color.White.copy(alpha = 0.85f * fade),
            minDim * 0.005f * (1f - burst * 0.5f), Offset(sx, sy))
        }
        if (burst < 0.25f) {
          drawCircle(Color.White.copy(alpha = (0.25f - burst) * 2.4f),
            minDim * 0.05f * power, Offset(cx, cy))
        }
      }
      // Ambient shells on a cycle that quickens with the music; each new
      // cycle lands somewhere new. The beat/tap shell is the big one:
      // tap anywhere and it bursts over that spot.
      val shellColors = listOf(
        Color(0xFFFF5E7A), Color(0xFFFFC46B), Color(0xFF5EE8C8),
        Color(0xFF7AA8FF), Color(0xFFC88AFF),
      )
      val shells = if (frame.lowEnd) 4 else 5
      for (sh in 0 until shells) {
        val cycleFloat = time * (0.14f + 0.10f * frame.level) + sh * 0.37f
        val cycle = floor(cycleFloat)
        val progress = cycleFloat - cycle
        val cx = size.width * (0.16f + 0.68f * hash(sh * 17.3f + cycle * 7.1f))
        val cy = size.height * (0.16f + 0.26f * hash(sh * 9.7f + cycle * 3.3f))
        shell(cx, cy, progress,
          mix(shellColors[sh % shellColors.size], sh % 3, 0.30f), 0.8f)
      }
      if (pool.shockAge < 1.5f) {
        val cx = (center.x + pool.shockX * minDim)
          .coerceIn(size.width * 0.12f, size.width * 0.88f)
        shell(cx, size.height * 0.26f, 0.22f + pool.shockAge / 1.5f * 0.78f,
          mix(Color(0xFFFFD94A), 1, 0.30f), 1.25f * pool.shockPower)
      }
      // Festival ground: distant ridge, string lights, then spectators.
      ridge(size.height * 0.82f, minDim * 0.10f, Color(0xFF060B1E), seed = 7.7f)
      for (strand in 0..1) {
        val baseY = size.height * (0.60f + strand * 0.07f)
        val bulbs = if (frame.lowEnd) 12 else 18
        for (bulb in 0 until bulbs) {
          val fx = bulb.toFloat() / (bulbs - 1)
          val bx = fx * size.width
          val by = baseY + sin(fx * PI.toFloat()) * minDim * 0.045f
          val twinkle = 0.55f + 0.45f * sin(time * 3f + bulb * 1.7f + strand * 2f)
          glow(bx, by, minDim * 0.035f, frame.colorAt(fx), 0.55f * twinkle)
          drawCircle(Color(0xFFFFE8B0).copy(alpha = twinkle), minDim * 0.006f,
            Offset(bx, by))
        }
      }
      for (i in 0 until cap) {
        if (i % 4 == 0) continue
        val d = depthOf(i)
        val twinkle = 0.35f + 0.65f * abs(sin(time * 2.6f + pool.seed[i] * TAU))
        drawCircle(frame.colorAt(pool.bandPos[i])
          .copy(alpha = (0.20f + 0.55f * d) * twinkle),
          minDim * (0.003f + 0.005f * d), Offset(px(i), py(i)))
      }
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (i % 4 != 0 || bucket(i) != pass) continue
          val d = depthOf(i)
          val scale = minDim * (0.10f + 0.055f * d)
          person(
            x = px(i), baseY = py(i) + scale * 0.52f, scale = scale,
            body = lerp(Color(0xFF16204A), Color(0xFF04060F), d),
            armLift = armLiftOf(i),
            sway = sin(time * 2.0f + pool.seed[i] * TAU) * minDim * 0.008f,
            phone = pool.seed[i] < 0.45f,
            glowColor = if (pool.seed[i] in 0.45f..0.60f) {
              frame.colorAt(pool.bandPos[i])
            } else {
              Color.Transparent
            },
          )
        }
      }
    }

    // ── Waterfall Mist ────────────────────────────────────────────────
    AudioVisualizerStyle.MangaSpeedLines -> {
      sky(mix(Color(0xFF10222E), 0, 0.22f), mix(Color(0xFF1E3A44), 1, 0.25f))
      // Cliff faces framing the fall.
      for (side in 0..1) {
        val path = frame.facetPath
        path.reset()
        val edge = if (side == 0) size.width * 0.30f else size.width * 0.70f
        val outer = if (side == 0) 0f else size.width
        path.moveTo(outer, 0f)
        for (s in 0..8) {
          val fy = s / 8f
          val jag = (hash(side * 41f + s * 6.1f) - 0.5f) * minDim * 0.07f
          path.lineTo(edge + jag + (if (side == 0) 1f else -1f) * fy * minDim * 0.05f,
            fy * size.height)
        }
        path.lineTo(outer, size.height)
        path.close()
        drawPath(path, Color(0xFF14201E).copy(alpha = 0.96f))
        // Wet rock sheen streaks.
        for (s in 0 until 6) {
          val sx = outer + (edge - outer) * (0.25f + 0.6f * hash(side * 13f + s * 4.7f))
          drawLine(Color(0xFF3E5A54).copy(alpha = 0.35f),
            Offset(sx, size.height * hash(s * 9.3f + side)),
            Offset(sx + minDim * 0.01f, size.height * (0.4f + 0.5f * hash(s * 5.1f))),
            2f, StrokeCap.Round)
        }
      }
      // The falling sheet behind the streak particles.
      val fallHalf = minDim * (0.13f + 0.03f * frame.level + 0.03f * frame.beat)
      drawRect(
        brush = Brush.horizontalGradient(
          listOf(Color.Transparent, mix(Color(0xFF9FD4E8), 1, 0.30f).copy(alpha = 0.35f),
            Color.White.copy(alpha = 0.42f),
            mix(Color(0xFF9FD4E8), 1, 0.30f).copy(alpha = 0.35f), Color.Transparent),
          startX = center.x - fallHalf * 1.6f, endX = center.x + fallHalf * 1.6f,
        ),
        topLeft = Offset(center.x - fallHalf * 1.6f, 0f),
        size = Size(fallHalf * 3.2f, size.height * 0.88f),
      )
      // Water streaks (pool, gravity) + mist billowing at the plunge pool.
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          if (i % 4 == 0) {
            glow(px(i), py(i), minDim * (0.05f + 0.08f * d), Color(0xFFDCEEF2),
              0.22f + 0.20f * frame.level + 0.18f * frame.beat)
          } else {
            val len = minDim * (0.05f + 0.11f * d) * (0.7f + 0.5f * energy)
            drawLine(mix(Color(0xFFCFEEF8), 1, 0.25f).copy(alpha = 0.20f + 0.60f * d),
              Offset(px(i), py(i) - len), Offset(px(i), py(i)),
              strokeWidth = 0.9f + 2.0f * d, cap = StrokeCap.Round)
          }
        }
      }
      // Plunge pool foam + faint rainbow in the mist on loud beats.
      val poolY = size.height * 0.90f
      drawOval(Color(0xFFEAF6FA).copy(alpha = 0.30f + 0.30f * frame.level),
        topLeft = Offset(center.x - fallHalf * 1.9f, poolY - minDim * 0.035f),
        size = Size(fallHalf * 3.8f, minDim * 0.07f))
      if (frame.beat > 0.25f || frame.level > 0.55f) {
        val rainbow = listOf(Color(0xFFFF6A5E), Color(0xFFFFB35C), Color(0xFFFFE66B),
          Color(0xFF7AE08A), Color(0xFF5EA8FF))
        for (bandIndex in rainbow.indices) {
          val rr = minDim * (0.34f + bandIndex * 0.022f)
          drawArc(rainbow[bandIndex].copy(alpha = 0.10f + 0.22f * frame.beat),
            startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(center.x - rr, poolY - rr),
            size = Size(rr * 2f, rr * 2f),
            style = Stroke(minDim * 0.016f, cap = StrokeCap.Round))
        }
      }
      shockRing(center.x, poolY, minDim * 0.52f, Color(0xFFCFEEF8))
    }

    // ── DJ Party Lasers ───────────────────────────────────────────────
    AudioVisualizerStyle.MangaPanelPop -> {
      sky(Color(0xFF05030F), mix(Color(0xFF160A30), 2, 0.32f))
      // Strobe wash on hard beats / taps — party flash, kept gentle.
      val strobe = ((frame.beat - 0.62f) * 0.35f +
        if (pool.shockAge < 0.22f) (0.22f - pool.shockAge) * 0.55f else 0f)
        .coerceIn(0f, 0.16f)
      if (strobe > 0.005f) drawRect(Color.White.copy(alpha = strobe))
      val boothY = size.height * 0.46f
      // Disco ball: faceted sphere, rotating sparkle, light spots below.
      val ballX = center.x
      val ballY = size.height * 0.13f
      val ballR = minDim * 0.075f
      glow(ballX, ballY, ballR * 2.6f, frame.color(1), 0.40f + 0.45f * frame.beat)
      drawCircle(lerp(Color(0xFFB8C4D8), frame.color(1), 0.25f), ballR, Offset(ballX, ballY))
      for (facet in 0 until 26) {
        val fa = hash(facet * 3.1f) * TAU + time * 0.7f
        val fr = ballR * sqrt(hash(facet * 7.7f)) * 0.92f
        val sparkle = 0.30f + 0.70f * abs(sin(time * 4f + facet * 2.3f))
        drawCircle(Color.White.copy(alpha = sparkle * (0.4f + 0.6f * frame.level)),
          minDim * 0.006f,
          Offset(ballX + cos(fa) * fr, ballY + sin(fa) * fr * 0.92f))
      }
      drawLine(Color(0xFF8A94A8), Offset(ballX, 0f), Offset(ballX, ballY - ballR),
        1.6f, StrokeCap.Round)
      // Laser fan from the booth + crossing beams from the top corners.
      // Drag and the fan aims at your finger; the beat widens and
      // brightens every beam, spectrum sets each beam's reach.
      val lasers = if (frame.lowEnd) 7 else 11
      for (laser in 0 until lasers) {
        val fraction = laser.toFloat() / (lasers - 1)
        val fromBooth = laser % 3 != 2
        val originX = if (fromBooth) center.x
          else if (laser % 2 == 0) size.width * 0.04f else size.width * 0.96f
        val originY = if (fromBooth) boothY - minDim * 0.05f else size.height * 0.05f
        val sweepAngle = -PI.toFloat() / 2f +
          (fraction - 0.5f) * 1.9f +
          sin(time * (0.9f + 1.3f * frame.level) + laser * 1.4f) *
          (0.28f + 0.30f * frame.level + 0.22f * frame.beat)
        val reach = minDim * (0.75f + 0.85f * frame.bandAt(fraction)) *
          (0.8f + 0.45f * frame.beat)
        var targetX = originX + cos(sweepAngle) * reach
        var targetY = originY + sin(sweepAngle) * reach
        if (touchStrength > 0.05f) {
          targetX += (touchX - targetX) * touchStrength * 0.8f
          targetY += (touchY - targetY) * touchStrength * 0.8f
        }
        val beamColor = frame.colorAt(fraction + time * 0.06f)
        drawLine(beamColor.copy(alpha = 0.16f + 0.30f * frame.level + 0.35f * frame.beat),
          Offset(originX, originY), Offset(targetX, targetY),
          minDim * (0.010f + 0.014f * frame.beat), StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.35f + 0.50f * frame.beat),
          Offset(originX, originY), Offset(targetX, targetY),
          minDim * 0.003f, StrokeCap.Round)
        glow(targetX, targetY, minDim * 0.05f, beamColor, 0.4f + 0.5f * frame.beat)
      }
      // Speaker stacks flanking the booth, woofers pumping with the bass.
      for (side in 0..1) {
        val sx = if (side == 0) size.width * 0.07f else size.width * 0.93f
        drawRect(Color(0xFF0A0616),
          topLeft = Offset(sx - minDim * 0.055f, boothY - minDim * 0.30f),
          size = Size(minDim * 0.11f, minDim * 0.34f))
        for (woofer in 0..1) {
          val wy = boothY - minDim * (0.20f - woofer * 0.15f)
          val wr = minDim * (0.038f + 0.012f * frame.bass + 0.010f * frame.beat)
          drawCircle(Color(0xFF1E1438), wr, Offset(sx, wy))
          drawCircle(frame.color(side).copy(alpha = 0.35f + 0.55f * frame.beat),
            wr, Offset(sx, wy), style = Stroke(2f))
          drawCircle(Color(0xFF0A0616), wr * 0.4f, Offset(sx, wy))
        }
      }
      // DJ silhouette behind the booth, headphones on, arm pumping.
      person(center.x, boothY - minDim * 0.02f, minDim * 0.15f, Color(0xFF05030E),
        armLift = 0.35f + 0.65f * frame.beat,
        sway = sin(time * 3.4f) * minDim * 0.010f,
        phone = false, glowColor = Color.Transparent)
      drawArc(frame.color(1).copy(alpha = 0.85f), startAngle = 180f, sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - minDim * 0.032f, boothY - minDim * 0.145f),
        size = Size(minDim * 0.064f, minDim * 0.064f),
        style = Stroke(minDim * 0.010f, cap = StrokeCap.Round))
      // Booth front: spectrum bars dancing across it.
      val boothW = size.width * 0.46f
      drawRect(Color(0xFF0A0616),
        topLeft = Offset(center.x - boothW / 2f, boothY),
        size = Size(boothW, minDim * 0.11f))
      val bars = if (frame.lowEnd) 14 else 20
      for (b in 0 until bars) {
        val fraction = b.toFloat() / (bars - 1)
        val barH = minDim * 0.095f * (0.15f + 0.85f * frame.bandAt(fraction))
        val barW = boothW / bars
        drawRect(frame.colorAt(fraction).copy(alpha = 0.65f + 0.35f * frame.beat),
          topLeft = Offset(center.x - boothW / 2f + b * barW + barW * 0.2f,
            boothY + minDim * 0.105f - barH),
          size = Size(barW * 0.6f, barH))
      }
      // Dance floor light spots sliding under the crowd.
      for (spot in 0 until 6) {
        val spotX = size.width * ((hash(spot * 5.3f) + time * 0.05f * (spot % 3 - 1)) % 1.1f)
        glow(spotX, size.height * (0.80f + 0.14f * hash(spot * 3.9f)),
          minDim * 0.13f, frame.colorAt(spot / 6f), 0.30f + 0.35f * frame.beat)
      }
      for (i in 0 until cap) if (i % 4 != 0) confettiSlip(i, 0.8f)
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (i % 4 != 0 || bucket(i) != pass) continue
          val d = depthOf(i)
          val scale = minDim * (0.095f + 0.065f * d)
          person(
            x = px(i), baseY = py(i) + scale * 0.52f, scale = scale,
            body = lerp(Color(0xFF201040), Color(0xFF05030E), d),
            armLift = armLiftOf(i),
            sway = sin(time * (3.0f + frame.level * 2.5f) + pool.seed[i] * TAU) *
              minDim * 0.012f * (0.5f + d),
            phone = pool.seed[i] < 0.30f,
            glowColor = if (pool.seed[i] in 0.30f..0.58f) {
              frame.colorAt(pool.bandPos[i])
            } else {
              Color.Transparent
            },
          )
        }
      }
      shockRing(center.x, boothY, minDim * 0.58f, frame.color(1))
    }

    // ── Lava Flow ─────────────────────────────────────────────────────
    AudioVisualizerStyle.MangaScreentoneWave -> {
      sky(Color(0xFF0D0505), mix(Color(0xFF2A0E08), 0, 0.28f))
      // Volcano cone with a glowing crater that flares on the beat.
      val cone = frame.facetPath
      cone.reset()
      cone.moveTo(size.width * 0.18f, size.height * 0.62f)
      cone.lineTo(size.width * 0.44f, size.height * 0.20f)
      cone.lineTo(size.width * 0.56f, size.height * 0.20f)
      cone.lineTo(size.width * 0.84f, size.height * 0.62f)
      cone.close()
      drawPath(cone, Color(0xFF180B08))
      glow(center.x, size.height * 0.20f, minDim * (0.16f + 0.14f * frame.beat),
        Color(0xFFFF6A1E), 0.6f + 0.7f * frame.beat)
      drawOval(mix(Color(0xFFFF8A2A), 0, 0.18f),
        topLeft = Offset(center.x - minDim * 0.055f, size.height * 0.20f - minDim * 0.014f),
        size = Size(minDim * 0.11f, minDim * 0.028f))
      // Basalt plain.
      drawRect(Color(0xFF120806), topLeft = Offset(0f, size.height * 0.62f),
        size = Size(size.width, size.height * 0.38f))
      // Winding lava river toward the viewer: layered glow, hot core.
      val river = frame.ribbonPath
      river.reset()
      val riverSteps = 26
      for (s in 0..riverSteps) {
        val fs = s.toFloat() / riverSteps
        val x = center.x + sin(fs * 5.2f + 0.6f) * minDim * 0.16f * fs +
          touchStrength * (touchX - center.x) * fs * 0.25f
        val y = size.height * (0.22f + 0.78f * fs * fs)
        if (s == 0) river.moveTo(x, y) else river.lineTo(x, y)
      }
      drawPath(river, Color(0xFFFF4A08).copy(alpha = 0.20f + 0.20f * frame.beat),
        style = Stroke(minDim * 0.11f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawPath(river, mix(Color(0xFFFF7A1E), 0, 0.15f).copy(alpha = 0.75f),
        style = Stroke(minDim * 0.045f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawPath(river, Color(0xFFFFD94A).copy(alpha = 0.55f + 0.40f * frame.level),
        style = Stroke(minDim * 0.016f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      // Glowing cracks branching across the crust, pulsing with bass.
      for (c in 0 until 14) {
        val startX = hash(c * 6.1f) * size.width
        val startY = size.height * (0.66f + 0.30f * hash(c * 3.7f))
        var cx = startX
        var cy = startY
        val crackAlpha = 0.25f + 0.55f * frame.bandAt(hash(c * 9.9f)) + 0.35f * frame.beat
        for (seg in 0 until 4) {
          val nx = cx + (hash(c * 17f + seg * 5f) - 0.5f) * minDim * 0.16f
          val ny = cy + (hash(c * 23f + seg * 7f) - 0.35f) * minDim * 0.05f
          drawLine(Color(0xFFFF6A1E).copy(alpha = crackAlpha.coerceAtMost(1f)),
            Offset(cx, cy), Offset(nx, ny), minDim * 0.006f, StrokeCap.Round)
          drawLine(Color(0xFFFFD94A).copy(alpha = crackAlpha * 0.8f),
            Offset(cx, cy), Offset(nx, ny), minDim * 0.0025f, StrokeCap.Round)
          cx = nx
          cy = ny
        }
      }
      // Crust plates drifting slowly on the flow.
      for (p in 0 until 10) {
        val fs = (hash(p * 4.3f) + time * 0.012f * (0.5f + frame.level)) % 1f
        val x = center.x + sin(fs * 5.2f + 0.6f) * minDim * 0.16f * fs
        val y = size.height * (0.24f + 0.74f * fs * fs)
        val w = minDim * (0.02f + 0.07f * fs)
        drawOval(Color(0xFF1E0D08).copy(alpha = 0.92f),
          topLeft = Offset(x - w, y - w * 0.22f), size = Size(w * 2f, w * 0.44f))
      }
      // Ash and embers rising (pool).
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          if (i % 4 == 0) {
            glow(px(i), py(i), minDim * 0.018f, Color(0xFFFF9A3C),
              (0.4f + 0.6f * frame.beat) * (0.4f + 0.6f * d))
          } else {
            drawCircle(Color(0xFFB8AFA8).copy(alpha = 0.12f + 0.30f * d),
              minDim * (0.003f + 0.006f * d), Offset(px(i), py(i)))
          }
        }
      }
      if (touchStrength > 0.02f) {
        glow(touchX, touchY, minDim * 0.20f, Color(0xFFFF7A1E), 0.65f * touchStrength)
      }
      shockRing(center.x, size.height * 0.20f, minDim * 0.6f, Color(0xFFFF8A2A))
    }

    // ── Stadium Wave ──────────────────────────────────────────────────
    AudioVisualizerStyle.MangaActionFrame -> {
      sky(mix(Color(0xFF101E42), 0, 0.28f), mix(Color(0xFF3A2A5E), 2, 0.32f))
      // Floodlight towers: lamp grids flaring on the beat, faint beams
      // raking down to the pitch.
      for (side in 0..1) {
        val towerX = if (side == 0) size.width * 0.07f else size.width * 0.93f
        val lampY = size.height * 0.09f
        drawLine(Color(0xFF0A1024), Offset(towerX, size.height * 0.42f),
          Offset(towerX, lampY), minDim * 0.016f, StrokeCap.Round)
        glow(towerX, lampY, minDim * 0.20f, Color(0xFFEAF2FF),
          0.45f + 0.55f * frame.beat + 0.25f * frame.level)
        for (lampRow in 0..1) {
          for (lampCol in 0..2) {
            drawCircle(Color.White.copy(alpha = 0.75f + 0.25f * frame.beat),
              minDim * 0.009f,
              Offset(towerX + (lampCol - 1) * minDim * 0.028f,
                lampY + (lampRow - 0.5f) * minDim * 0.028f))
          }
        }
        drawLine(Color(0xFFEAF2FF).copy(alpha = 0.05f + 0.07f * frame.beat),
          Offset(towerX, lampY),
          Offset(center.x + (if (side == 0) -1f else 1f) * size.width * 0.18f,
            size.height * 0.92f),
          minDim * 0.09f, StrokeCap.Round)
      }
      // Banner strip over the stands, segments riding the spectrum.
      val bannerY = size.height * 0.155f
      val segments = if (frame.lowEnd) 12 else 18
      for (seg in 0 until segments) {
        val fraction = seg.toFloat() / (segments - 1)
        val segW = size.width / segments
        val segH = minDim * (0.020f + 0.030f * frame.bandAt(fraction))
        drawRect(frame.colorAt(fraction).copy(alpha = 0.55f + 0.40f * frame.beat),
          topLeft = Offset(seg * segW + segW * 0.08f, bannerY - segH),
          size = Size(segW * 0.84f, segH))
      }
      // Tiered stand bands behind the crowd rows.
      val hRatio = size.height / minDim
      for (row in 0 until 6) {
        val rowY = center.y + hRatio * (-0.30f + row * 0.11f) * minDim
        drawRect(
          lerp(Color(0xFF1A2A52), Color(0xFF0A1228), row / 5f).copy(alpha = 0.92f),
          topLeft = Offset(0f, rowY - minDim * 0.035f),
          size = Size(size.width, hRatio * 0.11f * minDim),
        )
      }
      // Wave crest highlight column, same phase as the physics.
      val wavePhase = time * 0.16f * (0.65f + 0.80f * frame.level + 0.60f * pool.gust)
      val waveFx = wavePhase % 1.45f - 0.22f
      if (waveFx in -0.05f..1.05f) {
        glow(waveFx * size.width, size.height * 0.45f, minDim * 0.30f,
          frame.color(1), 0.30f + 0.45f * frame.beat + 0.25f * frame.level)
      }
      // The crowd: dense heads and shoulders; arms shoot up only where
      // the wave (or your tap, or the beat) has lifted them.
      for (pass in 0..2) {
        for (i in 0 until cap) {
          if (bucket(i) != pass) continue
          val d = depthOf(i)
          val scale = minDim * (0.048f + 0.038f * d)
          val baseY = py(i) + scale * 0.52f
          val liftFrac = ((pool.homeY[i] - pool.y[i]) / 0.07f).coerceIn(0f, 1.2f)
          val body = lerp(Color(0xFF2A3A66), Color(0xFF060B1C), d)
          if (liftFrac > 0.30f) {
            val handY = baseY - scale * (0.75f + 0.55f * liftFrac)
            val armWidth = (scale * 0.15f).coerceAtLeast(1.3f)
            drawLine(body, Offset(px(i) - scale * 0.30f, baseY - scale * 0.46f),
              Offset(px(i) - scale * 0.38f, handY), armWidth, StrokeCap.Round)
            drawLine(body, Offset(px(i) + scale * 0.30f, baseY - scale * 0.46f),
              Offset(px(i) + scale * 0.38f, handY), armWidth, StrokeCap.Round)
            if (pool.seed[i] < 0.28f) {
              drawRect(Color(0xFFF4F9FF).copy(alpha = 0.92f),
                topLeft = Offset(px(i) + scale * 0.38f - scale * 0.07f,
                  handY - scale * 0.22f),
                size = Size(scale * 0.14f, scale * 0.22f))
            }
          }
          drawOval(body, topLeft = Offset(px(i) - scale * 0.42f, baseY - scale * 0.52f),
            size = Size(scale * 0.84f, scale * 0.58f))
          // Shirt splash of colour on some fans, brighter at the crest.
          if (pool.seed[i] > 0.62f) {
            drawOval(frame.colorAt(pool.bandPos[i])
              .copy(alpha = 0.35f + 0.45f * liftFrac),
              topLeft = Offset(px(i) - scale * 0.30f, baseY - scale * 0.44f),
              size = Size(scale * 0.60f, scale * 0.40f))
          }
          drawCircle(body, scale * 0.18f, Offset(px(i), baseY - scale * 0.66f))
        }
      }
      // Pitch: striped grass, centre circle, touchline glow on the beat.
      val pitchY = size.height * 0.845f
      drawRect(
        brush = Brush.verticalGradient(
          listOf(mix(Color(0xFF1E6B34), 1, 0.18f), Color(0xFF0C3A1C)),
          startY = pitchY, endY = size.height,
        ),
        topLeft = Offset(0f, pitchY),
        size = Size(size.width, size.height - pitchY),
      )
      for (stripe in 0 until 8) {
        if (stripe % 2 == 0) continue
        drawRect(Color.White.copy(alpha = 0.05f),
          topLeft = Offset(stripe * size.width / 8f, pitchY),
          size = Size(size.width / 8f, size.height - pitchY))
      }
      drawLine(Color.White.copy(alpha = 0.55f + 0.35f * frame.beat),
        Offset(0f, pitchY), Offset(size.width, pitchY), 2f, StrokeCap.Round)
      drawOval(Color.White.copy(alpha = 0.40f),
        topLeft = Offset(center.x - minDim * 0.20f, size.height * 0.905f),
        size = Size(minDim * 0.40f, minDim * 0.075f), style = Stroke(2f))
      drawLine(Color.White.copy(alpha = 0.30f),
        Offset(center.x, pitchY), Offset(center.x, size.height), 2f, StrokeCap.Round)
      shockRing(center.x + pool.shockX * minDim, size.height * 0.45f,
        minDim * 0.55f, frame.color(1))
    }
    else -> drawAuroraCurtains(frame)
  }

  // Cinematic finish over every scene: soft fingertip glow + drag comet +
  // tap ripple (no dashed charge ring — that was the retired hacker look),
  // then vignette and a whisper of film grain.
  if (touch != null) {
    var prevX = -1f
    var prevY = -1f
    for (i in 0 until VisualizerTouch.TRAIL_COUNT) {
      val age = touch.trail[i * 3 + 2]
      if (age >= VisualizerTouch.TRAIL_LIFE) {
        prevX = -1f
        continue
      }
      val trailX = touch.trail[i * 3] * size.width
      val trailY = touch.trail[i * 3 + 1] * size.height
      val fade = 1f - age / VisualizerTouch.TRAIL_LIFE
      val segDx = trailX - prevX
      val segDy = trailY - prevY
      if (prevX >= 0f && segDx * segDx + segDy * segDy < size.width * size.width * 0.04f) {
        drawLine(frame.colorAt(touch.trail[i * 3]).copy(alpha = 0.30f * fade),
          Offset(prevX, prevY), Offset(trailX, trailY),
          minDim * 0.028f * fade, StrokeCap.Round)
        drawLine(Color.White.copy(alpha = 0.45f * fade),
          Offset(prevX, prevY), Offset(trailX, trailY),
          minDim * 0.006f * fade + 1f, StrokeCap.Round)
      }
      prevX = trailX
      prevY = trailY
    }
    for (i in 0 until VisualizerTouch.RIPPLE_COUNT) {
      val age = touch.ripples[i * 4 + 2]
      if (age >= VisualizerTouch.RIPPLE_LIFE) continue
      val progress = age / VisualizerTouch.RIPPLE_LIFE
      val eased = 1f - (1f - progress) * (1f - progress)
      drawCircle(
        Color.White.copy(alpha = (1f - progress) * 0.50f),
        minDim * 0.34f * eased * touch.ripples[i * 4 + 3],
        Offset(touch.ripples[i * 4] * size.width, touch.ripples[i * 4 + 1] * size.height),
        style = Stroke(minDim * 0.005f * (1f - progress) + 1f),
      )
    }
    if (touchStrength > 0.02f) {
      glow(touchX, touchY, minDim * 0.17f, frame.color(1), 0.55f * touchStrength)
      drawCircle(Color.White.copy(alpha = 0.75f * touchStrength),
        minDim * 0.008f, Offset(touchX, touchY))
    }
  }
  drawVignette(frame)
  // Film grain: capped, deterministic, moves with scene time.
  val grainCount = if (frame.lowEnd) 22 else 40
  val grainTick = (time * 24f).toInt()
  for (g in 0 until grainCount) {
    val gx = hash(g * 12.9f + grainTick * 0.731f) * size.width
    val gy = hash(g * 78.2f + grainTick * 1.113f) * size.height
    drawCircle(Color.White.copy(alpha = 0.045f), 1.1f, Offset(gx, gy))
  }
}

/** Cinematic style-sheet motifs: one tiny film still per scene. */
private fun DrawScope.drawCinematicPreviewMotif(
  style: AudioVisualizerStyle,
  colors: List<Color>,
) {
  fun tone(index: Int): Color = colors[index % colors.size]
  val center = Offset(size.width / 2f, size.height / 2f)
  val minDim = size.minDimension
  // Mini audience row for the party motifs: heads, shoulders, arms up,
  // a few phone lights. [lift] 0..1 raises the whole row's hands.
  fun miniCrowd(baseY: Float, scale: Float, lift: Float, body: Color, seedBase: Int) {
    val random = Random(seedBase)
    val members = 9
    for (member in 0 until members) {
      val x = size.width * (member + 0.5f) / members +
        (random.nextFloat() - 0.5f) * minDim * 0.03f
      val memberLift = (lift + (random.nextFloat() - 0.5f) * 0.5f).coerceIn(0f, 1.1f)
      val handY = baseY - scale * (0.55f + 0.75f * memberLift)
      drawLine(body, Offset(x - scale * 0.30f, baseY - scale * 0.46f),
        Offset(x - scale * 0.42f, handY), (scale * 0.14f).coerceAtLeast(1.4f),
        StrokeCap.Round)
      drawLine(body, Offset(x + scale * 0.30f, baseY - scale * 0.46f),
        Offset(x + scale * 0.42f, handY), (scale * 0.14f).coerceAtLeast(1.4f),
        StrokeCap.Round)
      drawOval(body, topLeft = Offset(x - scale * 0.42f, baseY - scale * 0.52f),
        size = Size(scale * 0.84f, scale * 0.58f))
      drawCircle(body, scale * 0.18f, Offset(x, baseY - scale * 0.66f))
      if (member % 3 == 1) {
        drawRect(Color(0xFFF4F9FF),
          topLeft = Offset(x + scale * 0.42f - scale * 0.07f, handY - scale * 0.24f),
          size = Size(scale * 0.14f, scale * 0.22f))
      }
    }
  }
  when (style) {
    // v15: cinematic mini-scenes — each icon is a tiny version of the
    // real scene (dark backdrop drawn above), never a shared motif.
    AudioVisualizerStyle.HackerCodeRain -> {
      // Monsoon Rain: moon, slanted streaks, splash ripple on water.
      drawCircle(Color(0xFFE8F1F8), minDim * 0.09f, Offset(size.width * 0.80f, size.height * 0.20f))
      val random = Random(101)
      repeat(22) {
        val x = random.nextFloat() * size.width
        val y = random.nextFloat() * size.height * 0.78f
        val len = minDim * (0.10f + random.nextFloat() * 0.16f)
        drawLine(Color(0xFFB9D2E6).copy(alpha = 0.45f + random.nextFloat() * 0.55f),
          Offset(x - len * 0.22f, y - len), Offset(x, y), 1.8f, StrokeCap.Round)
      }
      drawLine(tone(1), Offset(0f, size.height * 0.86f), Offset(size.width, size.height * 0.86f), 2f)
      drawOval(Color(0xFFCFE4F2), topLeft = Offset(center.x - minDim * 0.16f, size.height * 0.86f),
        size = Size(minDim * 0.32f, minDim * 0.09f), style = Stroke(1.6f))
    }
    AudioVisualizerStyle.HackerGlitchCore -> {
      // Solar Corona: hot disc, streamers, prominence loop.
      repeat(18) { r ->
        val angle = r / 18f * TAU
        val reach = minDim * (0.34f + 0.16f * abs(sin(r * 2.7f)))
        drawLine(Color(0xFFFF9A3C).copy(alpha = 0.75f),
          Offset(center.x + cos(angle) * minDim * 0.20f, center.y + sin(angle) * minDim * 0.20f),
          Offset(center.x + cos(angle) * reach, center.y + sin(angle) * reach),
          2.4f, StrokeCap.Round)
      }
      drawArc(Color(0xFFFF5E3A), startAngle = -140f, sweepAngle = 80f, useCenter = false,
        topLeft = Offset(center.x - minDim * 0.30f, center.y - minDim * 0.30f),
        size = Size(minDim * 0.60f, minDim * 0.60f), style = Stroke(2.6f, cap = StrokeCap.Round))
      drawCircle(brush = Brush.radialGradient(
        listOf(Color.White, Color(0xFFFFD98A), Color(0xFFFF8A2A)), center, minDim * 0.21f),
        radius = minDim * 0.21f, center = center)
    }
    AudioVisualizerStyle.HackerFirewall -> {
      // Lightning Storm: cloud deck + forked bolt.
      repeat(5) { c ->
        drawOval(Color(0xFF39465C), topLeft = Offset(size.width * (0.04f + c * 0.19f), size.height * 0.05f),
          size = Size(minDim * 0.34f, minDim * 0.20f))
      }
      val bolt = Path().apply {
        moveTo(center.x + minDim * 0.06f, size.height * 0.20f)
        lineTo(center.x - minDim * 0.05f, size.height * 0.46f)
        lineTo(center.x + minDim * 0.05f, size.height * 0.48f)
        lineTo(center.x - minDim * 0.10f, size.height * 0.92f)
      }
      drawPath(bolt, Color(0xFFCFE6FF).copy(alpha = 0.55f),
        style = Stroke(minDim * 0.07f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawPath(bolt, Color.White, style = Stroke(minDim * 0.028f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawLine(Color(0xFFCFE6FF), Offset(center.x - minDim * 0.05f, size.height * 0.46f),
        Offset(center.x - minDim * 0.24f, size.height * 0.66f), 2f, StrokeCap.Round)
    }
    AudioVisualizerStyle.HackerBinaryStorm -> {
      // Ocean Swell: low sun over layered waves with foam.
      drawCircle(Color(0xFFFFD9A8), minDim * 0.11f, Offset(center.x, size.height * 0.34f))
      repeat(3) { layer ->
        val baseY = size.height * (0.48f + layer * 0.17f)
        val path = Path()
        for (s in 0..24) {
          val fx = s / 24f
          val y = baseY + sin(fx * 9f + layer * 1.7f) * minDim * 0.045f
          if (s == 0) path.moveTo(0f, y) else path.lineTo(fx * size.width, y)
        }
        path.lineTo(size.width, size.height)
        path.lineTo(0f, size.height)
        path.close()
        drawPath(path, lerp(Color(0xFF2E5F7A), Color(0xFF0A2438), layer / 2f).copy(alpha = 0.92f))
        repeat(9) { f ->
          val fx = f / 8f
          drawCircle(Color(0xFFEAF6FA).copy(alpha = 0.8f), 1.8f,
            Offset(fx * size.width, baseY + sin(fx * 9f + layer * 1.7f) * minDim * 0.045f))
        }
      }
    }
    AudioVisualizerStyle.HackerNeuralNet -> {
      // Firefly Forest: trunks, grass, glowing blink dots.
      for (side in 0..1) {
        val tx = if (side == 0) size.width * 0.10f else size.width * 0.90f
        drawLine(Color(0xFF03100B), Offset(tx, size.height), Offset(tx, size.height * 0.16f),
          minDim * 0.07f, StrokeCap.Round)
        drawCircle(Color(0xFF0A3524), minDim * 0.20f, Offset(tx, size.height * 0.16f))
      }
      val random = Random(103)
      repeat(20) {
        val x = size.width * (0.16f + random.nextFloat() * 0.68f)
        val y = size.height * (0.22f + random.nextFloat() * 0.58f)
        drawCircle(Color(0xFFD8F78A).copy(alpha = 0.25f), minDim * 0.07f, Offset(x, y))
        drawCircle(Color(0xFFF6FFD8), minDim * 0.022f, Offset(x, y))
      }
      repeat(14) { b ->
        val bx = b / 13f * size.width
        drawLine(Color(0xFF0D3B28), Offset(bx, size.height),
          Offset(bx + minDim * 0.03f, size.height - minDim * (0.10f + 0.08f * abs(sin(b * 2.1f)))),
          2f, StrokeCap.Round)
      }
    }
    AudioVisualizerStyle.AnimeSpiritFlame -> {
      // Campfire: layered flame teardrops over crossed logs.
      val flameLayers = listOf(
        Triple(Color(0xFFB81E08), 0.30f, 0.86f),
        Triple(Color(0xFFFF7A1E), 0.22f, 0.80f),
        Triple(Color(0xFFFFD94A), 0.14f, 0.74f),
        Triple(Color.White, 0.07f, 0.68f),
      )
      for ((color, w, topFrac) in flameLayers) {
        val path = Path().apply {
          moveTo(center.x, size.height * (topFrac - 0.52f))
          cubicTo(center.x + minDim * w, size.height * (topFrac - 0.18f),
            center.x + minDim * w * 0.8f, size.height * topFrac, center.x, size.height * topFrac)
          cubicTo(center.x - minDim * w * 0.8f, size.height * topFrac,
            center.x - minDim * w, size.height * (topFrac - 0.18f),
            center.x, size.height * (topFrac - 0.52f))
          close()
        }
        drawPath(path, color.copy(alpha = 0.92f))
      }
      drawLine(Color(0xFF3A2415), Offset(center.x - minDim * 0.30f, size.height * 0.90f),
        Offset(center.x + minDim * 0.30f, size.height * 0.84f), minDim * 0.07f, StrokeCap.Round)
      drawLine(Color(0xFF54341C), Offset(center.x - minDim * 0.28f, size.height * 0.84f),
        Offset(center.x + minDim * 0.28f, size.height * 0.91f), minDim * 0.07f, StrokeCap.Round)
    }
    AudioVisualizerStyle.AnimeStarlightIdol -> {
      // Meteor Shower: milky-way dust, stars, two streaks, ridge.
      repeat(9) { m ->
        val fx = m / 8f
        drawCircle(Color(0xFF8FA8D8).copy(alpha = 0.16f), minDim * 0.14f,
          Offset(size.width * (0.10f + 0.80f * fx), size.height * (0.72f - 0.55f * fx)))
      }
      val random = Random(107)
      repeat(26) {
        drawCircle(Color.White.copy(alpha = 0.4f + random.nextFloat() * 0.6f), 1.4f,
          Offset(random.nextFloat() * size.width, random.nextFloat() * size.height * 0.8f))
      }
      for ((hx, hy) in listOf(0.66f to 0.30f, 0.40f to 0.18f)) {
        val head = Offset(size.width * hx, size.height * hy)
        drawLine(Color(0xFFCFE4FF).copy(alpha = 0.35f),
          Offset(head.x - minDim * 0.34f, head.y - minDim * 0.24f), head, 3.4f, StrokeCap.Round)
        drawLine(Color.White, Offset(head.x - minDim * 0.20f, head.y - minDim * 0.14f), head,
          1.8f, StrokeCap.Round)
        drawCircle(Color.White, minDim * 0.025f, head)
      }
      val ridgePath = Path().apply {
        moveTo(0f, size.height * 0.88f)
        lineTo(size.width * 0.30f, size.height * 0.72f)
        lineTo(size.width * 0.55f, size.height * 0.86f)
        lineTo(size.width * 0.78f, size.height * 0.76f)
        lineTo(size.width, size.height * 0.88f)
        lineTo(size.width, size.height)
        lineTo(0f, size.height)
        close()
      }
      drawPath(ridgePath, Color(0xFF050A16))
    }
    AudioVisualizerStyle.AnimeMechaCore -> {
      // Black Hole: black disc, photon ring, tilted accretion streaks.
      repeat(26) { i ->
        val angle = i / 26f * TAU
        val radius = minDim * (0.30f + 0.13f * abs(sin(i * 3.3f)))
        val x = center.x + cos(angle) * radius
        val y = center.y + sin(angle) * radius * 0.34f
        val color = if (radius < minDim * 0.36f) Color(0xFFFFC46B) else Color(0xFFFF6A1E)
        drawLine(color.copy(alpha = 0.9f),
          Offset(x + sin(angle) * minDim * 0.07f, y - cos(angle) * minDim * 0.024f),
          Offset(x, y), 2.6f, StrokeCap.Round)
      }
      drawArc(Color(0xFFFFC46B).copy(alpha = 0.8f), startAngle = 180f, sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(center.x - minDim * 0.24f, center.y - minDim * 0.25f),
        size = Size(minDim * 0.48f, minDim * 0.50f), style = Stroke(2.6f, cap = StrokeCap.Round))
      drawCircle(Color.Black, minDim * 0.20f, center)
      drawCircle(Color.White, minDim * 0.205f, center, style = Stroke(1.8f))
      drawCircle(Color(0xFFFFC46B).copy(alpha = 0.8f), minDim * 0.225f, center, style = Stroke(3f))
    }
    AudioVisualizerStyle.AnimeKawaiiBubbles -> {
      // Concert Crowd: stage screen bars, spot beams, hands + phones up.
      val stageY = size.height * 0.42f
      drawRect(Color(0xFF0A0618),
        topLeft = Offset(size.width * 0.19f, size.height * 0.14f),
        size = Size(size.width * 0.62f, stageY - size.height * 0.14f))
      repeat(9) { b ->
        val fraction = b / 8f
        val barH = (stageY - size.height * 0.14f) *
          (0.25f + 0.70f * abs(sin(b * 1.9f)))
        drawRect(tone(b % 3).copy(alpha = 0.9f),
          topLeft = Offset(size.width * (0.22f + fraction * 0.52f), stageY - barH),
          size = Size(size.width * 0.045f, barH))
      }
      for ((ox, tx) in listOf(0.10f to 0.30f, 0.50f to 0.52f, 0.90f to 0.72f)) {
        drawLine(tone(1).copy(alpha = 0.45f),
          Offset(size.width * ox, size.height * 0.06f),
          Offset(size.width * tx, size.height * 0.82f), minDim * 0.05f, StrokeCap.Round)
        drawCircle(Color.White, minDim * 0.022f,
          Offset(size.width * ox, size.height * 0.06f))
      }
      miniCrowd(size.height * 0.86f, minDim * 0.17f, 0.55f, Color(0xFF241447), 131)
      miniCrowd(size.height * 1.02f, minDim * 0.21f, 0.85f, Color(0xFF07030F), 137)
    }
    AudioVisualizerStyle.AnimeDragonAura -> {
      // Tornado: cloud deck, stacked funnel ellipses, dust ring.
      repeat(5) { c ->
        drawOval(Color(0xFF39463C), topLeft = Offset(size.width * (0.02f + c * 0.20f), size.height * 0.02f),
          size = Size(minDim * 0.36f, minDim * 0.20f))
      }
      repeat(9) { ring ->
        val fy = ring / 8f
        val y = size.height * (0.18f + 0.68f * fy)
        val rx = minDim * (0.035f + 0.30f * (1f - fy) * (1f - fy))
        val cx = center.x + sin(fy * 4.5f) * minDim * 0.04f * (1f - fy)
        drawOval(Color(0xFFCFC4AC).copy(alpha = 0.28f + 0.45f * fy),
          topLeft = Offset(cx - rx, y - rx * 0.16f), size = Size(rx * 2f, rx * 0.32f))
      }
      drawOval(Color(0xFFB8A888).copy(alpha = 0.55f),
        topLeft = Offset(center.x - minDim * 0.24f, size.height * 0.88f),
        size = Size(minDim * 0.48f, minDim * 0.09f))
    }
    AudioVisualizerStyle.MangaInkBurst -> {
      // Festival Fireworks: two bursting shells over a cheering crowd.
      for ((cx, cy, radius, colorIndex) in listOf(
        listOf(0.34f, 0.30f, 0.26f, 0f), listOf(0.72f, 0.20f, 0.18f, 1f),
      )) {
        val centerShell = Offset(size.width * cx, size.height * cy)
        val shellColor = tone(colorIndex.toInt())
        drawCircle(shellColor.copy(alpha = 0.20f), minDim * radius, centerShell)
        repeat(16) { spark ->
          val angle = spark / 16f * TAU
          val ringF = if (spark % 2 == 0) 1f else 0.62f
          val sx = centerShell.x + cos(angle) * minDim * radius * ringF
          val sy = centerShell.y + sin(angle) * minDim * radius * ringF +
            minDim * 0.03f
          drawLine(shellColor.copy(alpha = 0.9f),
            Offset(centerShell.x + (sx - centerShell.x) * 0.65f,
              centerShell.y + (sy - centerShell.y) * 0.65f),
            Offset(sx, sy), 2.2f, StrokeCap.Round)
          drawCircle(Color.White, minDim * 0.016f, Offset(sx, sy))
        }
        drawCircle(Color.White, minDim * 0.030f, centerShell)
      }
      drawLine(Color(0xFFFFD98A).copy(alpha = 0.8f),
        Offset(size.width * 0.55f, size.height * 0.78f),
        Offset(size.width * 0.55f, size.height * 0.58f), 2.2f, StrokeCap.Round)
      miniCrowd(size.height * 1.0f, minDim * 0.19f, 0.75f, Color(0xFF04060F), 139)
    }
    AudioVisualizerStyle.MangaSpeedLines -> {
      // Waterfall: cliff faces, falling sheet, mist pool.
      drawRect(Color(0xFF14201E), topLeft = Offset(0f, 0f), size = Size(size.width * 0.30f, size.height))
      drawRect(Color(0xFF14201E), topLeft = Offset(size.width * 0.70f, 0f),
        size = Size(size.width * 0.30f, size.height))
      drawRect(brush = Brush.horizontalGradient(
        listOf(Color.Transparent, Color(0xFF9FD4E8).copy(alpha = 0.55f),
          Color.White.copy(alpha = 0.75f), Color(0xFF9FD4E8).copy(alpha = 0.55f), Color.Transparent),
        startX = size.width * 0.30f, endX = size.width * 0.70f),
        topLeft = Offset(size.width * 0.30f, 0f), size = Size(size.width * 0.40f, size.height * 0.86f))
      val random = Random(113)
      repeat(18) {
        val x = size.width * (0.38f + random.nextFloat() * 0.24f)
        val y = random.nextFloat() * size.height * 0.82f
        drawLine(Color.White.copy(alpha = 0.5f + random.nextFloat() * 0.5f),
          Offset(x, y), Offset(x, y + minDim * 0.16f), 2f, StrokeCap.Round)
      }
      drawOval(Color(0xFFEAF6FA).copy(alpha = 0.75f),
        topLeft = Offset(center.x - minDim * 0.30f, size.height * 0.84f),
        size = Size(minDim * 0.60f, minDim * 0.13f))
    }
    AudioVisualizerStyle.MangaPanelPop -> {
      // DJ Party Lasers: disco ball, laser fan, booth bars, dancers.
      val boothY = size.height * 0.52f
      repeat(7) { laser ->
        val fraction = laser / 6f
        val angle = -PI.toFloat() / 2f + (fraction - 0.5f) * 1.9f
        val reach = minDim * 0.62f
        drawLine(tone(laser % 3).copy(alpha = 0.75f),
          Offset(center.x, boothY),
          Offset(center.x + cos(angle) * reach, boothY + sin(angle) * reach),
          2.6f, StrokeCap.Round)
      }
      drawCircle(Color(0xFFB8C4D8), minDim * 0.10f,
        Offset(center.x, size.height * 0.14f))
      repeat(10) { facet ->
        val fa = facet * 2.4f
        drawCircle(Color.White.copy(alpha = 0.85f), minDim * 0.014f,
          Offset(center.x + cos(fa) * minDim * 0.06f,
            size.height * 0.14f + sin(fa) * minDim * 0.06f))
      }
      drawRect(Color(0xFF0A0616),
        topLeft = Offset(size.width * 0.27f, boothY),
        size = Size(size.width * 0.46f, minDim * 0.13f))
      repeat(9) { b ->
        val fraction = b / 8f
        val barH = minDim * 0.11f * (0.30f + 0.70f * abs(sin(b * 2.2f)))
        drawRect(tone(b % 3),
          topLeft = Offset(size.width * (0.30f + fraction * 0.38f),
            boothY + minDim * 0.125f - barH),
          size = Size(size.width * 0.030f, barH))
      }
      miniCrowd(size.height * 1.0f, minDim * 0.20f, 0.9f, Color(0xFF05030E), 149)
    }
    AudioVisualizerStyle.MangaScreentoneWave -> {
      // Lava Flow: volcano cone, crater glow, winding river, cracks.
      val cone = Path().apply {
        moveTo(size.width * 0.14f, size.height * 0.64f)
        lineTo(size.width * 0.43f, size.height * 0.18f)
        lineTo(size.width * 0.57f, size.height * 0.18f)
        lineTo(size.width * 0.88f, size.height * 0.64f)
        close()
      }
      drawPath(cone, Color(0xFF180B08))
      drawCircle(Color(0xFFFF6A1E).copy(alpha = 0.30f), minDim * 0.17f,
        Offset(center.x, size.height * 0.18f))
      drawOval(Color(0xFFFF8A2A), topLeft = Offset(center.x - minDim * 0.09f, size.height * 0.155f),
        size = Size(minDim * 0.18f, minDim * 0.05f))
      drawRect(Color(0xFF120806), topLeft = Offset(0f, size.height * 0.64f),
        size = Size(size.width, size.height * 0.36f))
      val river = Path()
      for (s in 0..20) {
        val fs = s / 20f
        val x = center.x + sin(fs * 5.2f + 0.6f) * minDim * 0.16f * fs
        val y = size.height * (0.20f + 0.80f * fs * fs)
        if (s == 0) river.moveTo(x, y) else river.lineTo(x, y)
      }
      drawPath(river, Color(0xFFFF4A08).copy(alpha = 0.45f),
        style = Stroke(minDim * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round))
      drawPath(river, Color(0xFFFFD94A),
        style = Stroke(minDim * 0.035f, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    AudioVisualizerStyle.MangaActionFrame -> {
      // Stadium Wave: floodlights, tiered stands, one crest mid-roll,
      // striped pitch below.
      for (side in 0..1) {
        val towerX = if (side == 0) size.width * 0.08f else size.width * 0.92f
        drawCircle(Color.White.copy(alpha = 0.30f), minDim * 0.11f,
          Offset(towerX, size.height * 0.12f))
        drawCircle(Color.White, minDim * 0.035f, Offset(towerX, size.height * 0.12f))
        drawLine(Color(0xFF0A1024), Offset(towerX, size.height * 0.12f),
          Offset(towerX, size.height * 0.40f), 3f, StrokeCap.Round)
      }
      repeat(3) { row ->
        drawRect(lerp(Color(0xFF1A2A52), Color(0xFF0A1228), row / 2f),
          topLeft = Offset(0f, size.height * (0.30f + row * 0.16f)),
          size = Size(size.width, size.height * 0.16f))
      }
      // Crowd rows; the middle columns are lifted — the wave crest.
      val random = Random(151)
      repeat(3) { row ->
        val baseY = size.height * (0.44f + row * 0.16f)
        val scale = minDim * (0.11f + row * 0.02f)
        repeat(11) { member ->
          val x = size.width * (member + 0.5f) / 11f
          val crest = exp(-((member / 10f - 0.55f) / 0.16f).let { it * it })
          val y = baseY - crest * minDim * 0.07f +
            (random.nextFloat() - 0.5f) * minDim * 0.012f
          val body = lerp(Color(0xFF2A3A66), Color(0xFF060B1C), row / 2f)
          if (crest > 0.35f) {
            drawLine(body, Offset(x - scale * 0.30f, y - scale * 0.46f),
              Offset(x - scale * 0.40f, y - scale * 1.25f), 2.2f, StrokeCap.Round)
            drawLine(body, Offset(x + scale * 0.30f, y - scale * 0.46f),
              Offset(x + scale * 0.40f, y - scale * 1.25f), 2.2f, StrokeCap.Round)
          }
          drawOval(body, topLeft = Offset(x - scale * 0.42f, y - scale * 0.52f),
            size = Size(scale * 0.84f, scale * 0.58f))
          drawCircle(body, scale * 0.18f, Offset(x, y - scale * 0.66f))
        }
      }
      drawRect(Color(0xFF1E6B34), topLeft = Offset(0f, size.height * 0.86f),
        size = Size(size.width, size.height * 0.14f))
      drawLine(Color.White.copy(alpha = 0.8f), Offset(0f, size.height * 0.86f),
        Offset(size.width, size.height * 0.86f), 2f, StrokeCap.Round)
      drawOval(Color.White.copy(alpha = 0.6f),
        topLeft = Offset(center.x - minDim * 0.18f, size.height * 0.905f),
        size = Size(minDim * 0.36f, minDim * 0.07f), style = Stroke(2f))
    }
    else -> Unit
  }
}
