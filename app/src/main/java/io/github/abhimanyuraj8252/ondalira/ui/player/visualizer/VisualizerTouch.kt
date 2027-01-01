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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

/**
 * One shared touch state for every visualizer style.
 *
 * The viewport owns a single instance and hands it to whichever renderer is on
 * screen (premium Canvas styles, Orbital, the GL Particles view) plus the
 * ripple overlay, so drag/tap feel identical everywhere:
 *  - drag: smoothed pointer position + velocity + tangential spin (flicking
 *    around the centre spins the scene, and the spin keeps gliding after the
 *    finger lifts, decaying like a real turntable);
 *  - tap: a ripple + burst (serial-numbered so the GL renderer can consume
 *    each burst exactly once);
 *  - hover (mouse/stylus): a gentler version of the same pull.
 *
 * Coordinates are normalised 0..1 with the origin at the top-left, matching
 * Compose. Events may arrive twice for Particles (Compose overlay + the GL
 * view's own touch handler); the state machine dedupes that naturally —
 * a second down while already down, a zero-delta move and a second up are
 * all no-ops. [advance] is timestamp-driven and idempotent within a frame,
 * so several renderers ticking at once never double-step the physics.
 * Everything is preallocated (fixed ripple/trail rings); no per-frame or
 * per-event allocation beyond the pointer events themselves.
 */
class VisualizerTouch {
  @Volatile var down: Boolean = false
    private set
  @Volatile var hovering: Boolean = false
    private set

  /** Smoothed pointer position, normalised 0..1 (top-left origin). */
  @Volatile var x: Float = 0.5f
    private set
  @Volatile var y: Float = 0.5f
    private set

  /** 0..1 pull strength: 1 while pressed, ~0.55 on hover, easing to 0 after. */
  @Volatile var strength: Float = 0f
    private set

  /** Drag velocity in viewport-fractions per second (x right, y down). */
  @Volatile var velocityX: Float = 0f
    private set
  @Volatile var velocityY: Float = 0f
    private set

  /** Accumulated scene spin from tangential dragging, radians. */
  @Volatile var spinAngle: Float = 0f
    private set
  @Volatile var spinVelocity: Float = 0f
    private set

  /** Latest tap burst; [burstSerial] increments per tap for GL consumption. */
  @Volatile var burstX: Float = 0.5f
    private set
  @Volatile var burstY: Float = 0.5f
    private set
  @Volatile var burstSerial: Int = 0
    private set

  private var targetX = 0.5f
  private var targetY = 0.5f
  private var downX = 0.5f
  private var downY = 0.5f
  private var downNanos = 0L
  private var lastMoveNanos = 0L
  private var lastAdvanceNanos = 0L
  @Volatile private var lastEventNanos = 0L

  // Fixed rings: ripples (x, y, age, power) and the finger trail (x, y, age).
  internal val ripples = FloatArray(RIPPLE_COUNT * 4) { if (it % 4 == 2) RIPPLE_LIFE else 0f }
  private var nextRipple = 0
  internal val trail = FloatArray(TRAIL_COUNT * 3) { if (it % 3 == 2) TRAIL_LIFE else 0f }
  private var nextTrail = 0
  private var lastTrailX = -1f
  private var lastTrailY = -1f

  /** True while a finger is down, a ripple is alive, spin is gliding or just after. */
  val isActiveOrRecent: Boolean
    get() {
      if (down || hovering) return true
      if (abs(spinVelocity) > 0.04f) return true
      if (System.nanoTime() - lastEventNanos < RECENT_NANOS) return true
      for (i in 0 until RIPPLE_COUNT) {
        if (ripples[i * 4 + 2] < RIPPLE_LIFE) return true
      }
      return false
    }

  fun onDown(nx: Float, ny: Float) {
    val now = System.nanoTime()
    lastEventNanos = now
    if (down) return // duplicate delivery (Compose + GL view) or a second finger
    down = true
    hovering = false
    downX = nx.coerceIn(0f, 1f)
    downY = ny.coerceIn(0f, 1f)
    targetX = downX
    targetY = downY
    x = downX
    y = downY
    downNanos = now
    lastMoveNanos = now
    velocityX = 0f
    velocityY = 0f
    pushTrail(downX, downY)
    spawnRipple(downX, downY, power = 0.45f) // instant press feedback
  }

  fun onMove(nx: Float, ny: Float) {
    val now = System.nanoTime()
    lastEventNanos = now
    val px = nx.coerceIn(0f, 1f)
    val py = ny.coerceIn(0f, 1f)
    if (!down) {
      // Hover move (mouse/stylus): gentle pull, no spin or trail.
      hovering = true
      targetX = px
      targetY = py
      return
    }
    val dx = px - targetX
    val dy = py - targetY
    if (dx == 0f && dy == 0f) return // duplicate delivery
    val dt = ((now - lastMoveNanos) / 1_000_000_000f).coerceIn(0.004f, 0.10f)
    lastMoveNanos = now
    // Smoothed velocity, clamped so a wild flick stays musical, not violent.
    velocityX = (velocityX * 0.55f + (dx / dt) * 0.45f).coerceIn(-3.2f, 3.2f)
    velocityY = (velocityY * 0.55f + (dy / dt) * 0.45f).coerceIn(-3.2f, 3.2f)
    // Tangential drag around the centre becomes scene spin (turntable feel).
    val rx = px - 0.5f
    val ry = py - 0.5f
    val radiusSq = (rx * rx + ry * ry).coerceAtLeast(0.02f)
    val angular = (rx * dy - ry * dx) / radiusSq / dt
    spinVelocity = (spinVelocity * 0.6f + angular * 0.4f).coerceIn(-7f, 7f)
    targetX = px
    targetY = py
    if (abs(px - lastTrailX) + abs(py - lastTrailY) > 0.014f) pushTrail(px, py)
  }

  fun onHoverEnd() {
    hovering = false
    lastEventNanos = System.nanoTime()
  }

  fun onUp(cancelled: Boolean) {
    val now = System.nanoTime()
    lastEventNanos = now
    if (!down) return // duplicate delivery
    down = false
    val heldMs = (now - downNanos) / 1_000_000L
    val travelled = abs(targetX - downX) + abs(targetY - downY)
    if (!cancelled && heldMs < 380L && travelled < 0.07f) {
      // A clean tap: burst + full-power ripple at the tap point.
      burstX = downX
      burstY = downY
      burstSerial++
      spawnRipple(downX, downY, power = 1f)
    }
    // Velocity/spin keep their values and glide out in advance().
  }

  private fun spawnRipple(nx: Float, ny: Float, power: Float) {
    val slot = nextRipple * 4
    ripples[slot] = nx
    ripples[slot + 1] = ny
    ripples[slot + 2] = 0f
    ripples[slot + 3] = power
    nextRipple = (nextRipple + 1) % RIPPLE_COUNT
  }

  private fun pushTrail(nx: Float, ny: Float) {
    val slot = nextTrail * 3
    trail[slot] = nx
    trail[slot + 1] = ny
    trail[slot + 2] = 0f
    nextTrail = (nextTrail + 1) % TRAIL_COUNT
    lastTrailX = nx
    lastTrailY = ny
  }

  /**
   * Steps smoothing/decay by real elapsed time. Safe to call from every
   * renderer's tick (UI or GL thread): calls inside the same frame see a
   * near-zero dt and change nothing.
   */
  fun advance() {
    val now = System.nanoTime()
    if (lastAdvanceNanos == 0L) {
      lastAdvanceNanos = now
      return
    }
    val dt = ((now - lastAdvanceNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
    if (dt < 0.001f) return
    lastAdvanceNanos = now

    val follow = 1f - exp(-dt * if (down) 20f else 8f)
    x += (targetX - x) * follow
    y += (targetY - y) * follow
    val targetStrength = if (down) 1f else if (hovering) 0.55f else 0f
    strength += (targetStrength - strength) * (1f - exp(-dt * 11f))
    if (strength < 0.001f && !down && !hovering) strength = 0f

    // While dragging, velocity is refreshed by moves; between moves (and
    // after release) it glides out. Spin glides longer — the turntable feel.
    val velocityDecay = exp(-dt * if (down) 5f else 2.4f)
    velocityX *= velocityDecay
    velocityY *= velocityDecay
    spinAngle = (spinAngle + spinVelocity * dt) % TAU
    spinVelocity *= exp(-dt * if (down) 3.2f else 1.35f)
    if (abs(spinVelocity) < 0.002f) spinVelocity = 0f

    for (i in 0 until RIPPLE_COUNT) {
      val ageIndex = i * 4 + 2
      if (ripples[ageIndex] < RIPPLE_LIFE) ripples[ageIndex] += dt
    }
    for (i in 0 until TRAIL_COUNT) {
      val ageIndex = i * 3 + 2
      if (trail[ageIndex] < TRAIL_LIFE) trail[ageIndex] += dt
    }
  }

  companion object {
    internal const val RIPPLE_COUNT = 6
    internal const val RIPPLE_LIFE = 0.95f
    internal const val TRAIL_COUNT = 16
    internal const val TRAIL_LIFE = 0.55f
    private const val RECENT_NANOS = 1_400_000_000L
    private const val TAU = (PI * 2.0).toFloat()
  }
}

/**
 * Observe-only touch feed: sees every pointer event in the Initial pass and
 * consumes nothing, so the artwork/visualizer flick and the GL Particles
 * view keep working exactly as before while the visualizer still reacts to
 * the same finger. Tap/hold carry no actions in any style (Particles
 * behaviour); this feed is what makes the touch itself the interaction.
 */
internal fun Modifier.visualizerTouchInput(touch: VisualizerTouch): Modifier =
  pointerInput(touch) {
    awaitPointerEventScope {
      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull() ?: continue
        val nx = if (size.width > 0) change.position.x / size.width else 0.5f
        val ny = if (size.height > 0) change.position.y / size.height else 0.5f
        when (event.type) {
          PointerEventType.Press -> touch.onDown(nx, ny)
          PointerEventType.Move -> touch.onMove(nx, ny)
          PointerEventType.Release -> touch.onUp(cancelled = false)
          PointerEventType.Exit -> {
            if (touch.down) touch.onUp(cancelled = true) else touch.onHoverEnd()
          }
          else -> Unit
        }
      }
    }
  }

/**
 * The shared touch finish drawn over every style: a soft glow under the
 * finger, a fading comet trail while dragging, and expanding ripple rings
 * with a spark burst on tap. Ticks only while touch is active/recent
 * (~30 fps, ~20 fps low-end), pauses when hidden or under reduced motion,
 * and draws nothing at all the rest of the time.
 */
@Composable
internal fun VisualizerTouchOverlay(
  touch: VisualizerTouch,
  palette: VisualizerPalette,
  modifier: Modifier = Modifier,
) {
  val lowEnd = rememberLowEndDevice()
  val reducedMotion = AppMotion.playerReducedMotion()
  val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
  val colors =
    remember(palette) {
      arrayOf(Color(palette.primary), Color(palette.secondary), Color(palette.tertiary))
    }
  var tick by remember { mutableFloatStateOf(0f) }

  LaunchedEffect(touch, lowEnd, reducedMotion, lifecycle) {
    if (reducedMotion || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
    var local = tick
    while (true) {
      if (touch.isActiveOrRecent) {
        touch.advance()
        local = (local + 0.033f) % 1000f
        tick = local
        delay(if (lowEnd) 50L else 33L)
      } else {
        // Idle: poll cheaply for the next touch instead of redrawing.
        delay(120L)
      }
    }
  }

  Canvas(modifier = modifier.fillMaxSize()) {
    // Reading tick subscribes this canvas to the capped touch tick.
    val currentTick = tick
    if (currentTick < 0f || size.minDimension <= 0f) return@Canvas
    val minDim = size.minDimension

    // Finger trail: fading comet of soft dots along the drag path.
    for (i in 0 until VisualizerTouch.TRAIL_COUNT) {
      val slot = i * 3
      val age = touch.trail[slot + 2]
      if (age >= VisualizerTouch.TRAIL_LIFE) continue
      val life = 1f - age / VisualizerTouch.TRAIL_LIFE
      val pos = Offset(touch.trail[slot] * size.width, touch.trail[slot + 1] * size.height)
      drawCircle(
        color = colors[i % colors.size],
        radius = minDim * 0.030f * life + 1f,
        center = pos,
        alpha = 0.16f * life * life,
      )
      drawCircle(
        color = Color.White,
        radius = minDim * 0.007f * life + 0.5f,
        center = pos,
        alpha = 0.30f * life,
      )
    }

    // Glow pooled under the finger while it is down (or hovering).
    if (touch.strength > 0.01f) {
      val finger = Offset(touch.x * size.width, touch.y * size.height)
      val glowRadius = minDim * (0.16f + 0.05f * touch.strength)
      drawCircle(
        brush =
          Brush.radialGradient(
            colors =
              listOf(
                lerp(colors[1], Color.White, 0.35f)
                  .copy(alpha = 0.30f * touch.strength),
                colors[0].copy(alpha = 0.14f * touch.strength),
                Color.Transparent,
              ),
            center = finger,
            radius = glowRadius,
          ),
        radius = glowRadius,
        center = finger,
      )
      drawCircle(
        color = Color.White,
        radius = (minDim * 0.010f).coerceAtLeast(1.6f),
        center = finger,
        alpha = 0.55f * touch.strength,
      )
    }

    // Ripples: two expanding rings + a deterministic spark burst per tap.
    for (i in 0 until VisualizerTouch.RIPPLE_COUNT) {
      val slot = i * 4
      val age = touch.ripples[slot + 2]
      if (age >= VisualizerTouch.RIPPLE_LIFE) continue
      val power = touch.ripples[slot + 3]
      val progress = (age / VisualizerTouch.RIPPLE_LIFE).coerceIn(0f, 1f)
      val eased = 1f - (1f - progress) * (1f - progress)
      val centre =
        Offset(touch.ripples[slot] * size.width, touch.ripples[slot + 1] * size.height)
      val maxRadius = minDim * (0.16f + 0.30f * power)
      for (ring in 0..1) {
        val ringProgress = (eased - ring * 0.16f).coerceIn(0f, 1f)
        if (ringProgress <= 0f) continue
        drawCircle(
          color = if (ring == 0) lerp(colors[1], Color.White, 0.4f) else colors[0],
          radius = maxRadius * ringProgress,
          center = centre,
          alpha = (1f - progress) * (0.55f - ring * 0.22f) * (0.4f + 0.6f * power),
          style =
            Stroke(
              width = (minDim * 0.007f * (1f - progress * 0.7f)).coerceAtLeast(1.2f),
              cap = StrokeCap.Round,
            ),
        )
      }
      if (power > 0.8f) {
        val sparks = if (lowEnd) 10 else 16
        for (s in 0 until sparks) {
          // Deterministic per-ripple spark directions; no allocation, no RNG state.
          val seed = (i * 31 + s * 17) * 0.618f
          val angle = seed % 1f * (PI * 2.0).toFloat()
          val reach = maxRadius * (0.55f + 0.65f * ((seed * 7.31f) % 1f)) * eased
          val head =
            Offset(centre.x + cos(angle) * reach, centre.y + sin(angle) * reach)
          val tailReach = reach * (1f - 0.30f * (1f - progress))
          drawLine(
            color = lerp(colors[s % colors.size], Color.White, 0.45f),
            start = Offset(centre.x + cos(angle) * tailReach, centre.y + sin(angle) * tailReach),
            end = head,
            strokeWidth = (minDim * 0.0045f).coerceAtLeast(1.1f),
            cap = StrokeCap.Round,
            alpha = (1f - progress) * 0.85f,
          )
          drawCircle(
            color = Color.White,
            radius = (minDim * 0.005f).coerceAtLeast(1f) * (1f - progress * 0.6f),
            center = head,
            alpha = (1f - progress) * 0.9f,
          )
        }
      }
    }
  }
}
