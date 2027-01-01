/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * Floating-lyrics design and motion based on Mochy Music (GPL-3.0):
 * https://github.com/realidkroo/Mochy-Music/tree/bde01cb4321895c406ca93679462447236c2b2c3/app/src/main/kotlin/com/mochyy/mochymusic/floating
 * Adapted to Ondalira's playback, accessibility and window lifecycle.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.floating

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.os.Build
import android.os.SystemClock
import android.text.format.DateUtils
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.platform.LocalLocaleList
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.data.artwork.MotionArtworkMatching
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import io.github.abhimanyuraj8252.ondalira.preferences.LyricsTranslationDisplayMode
import io.github.abhimanyuraj8252.ondalira.preferences.MusicProgressStyle
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.FloatingMusicProgress
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.LyricWordSpan
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.drawLyricFill
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.hasRtlDirection
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.lyricCharacterPosition
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.lyricSweepX
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.lyricWordSpans
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAppFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal enum class FloatingPillShape { COVER, PILL, OPEN }

@Immutable
internal data class FloatingPillMetrics(
  val bubbleWidth: Dp = 188.dp,
  val rowPitch: Dp = 21.dp,
  val baseHeight: Dp = 58.dp,
  val maxSlots: Int = 3,
) {
  fun bubbleHeight(slots: Float): Dp = baseHeight + rowPitch * (slots - 2f)

  fun bodyHeight(slots: Float): Dp = maxOf(Cover, BubbleTop + bubbleHeight(slots))

  /** Top of the expanded controls row, below the cover/lyrics card. */
  fun controlsY(slots: Float): Dp = Margin + bodyHeight(slots) + ControlsGap

  /** Top of the expanded progress panel, below the controls row. */
  fun progressY(slots: Float): Dp = controlsY(slots) + ControlsHeight + ProgressGap

  /** Centre of the styled progress bar inside its panel. */
  fun barY(slots: Float): Dp = progressY(slots) + BarHeight / 2

  fun width(shape: FloatingPillShape): Dp =
    Margin * 2 + Cover +
      if (shape == FloatingPillShape.COVER) {
        0.dp
      } else {
        Gap + bubbleWidth
      }

  fun height(
    shape: FloatingPillShape,
    slots: Int,
  ): Dp =
    Margin * 2 +
      if (shape == FloatingPillShape.COVER) {
        Cover
      } else {
        bodyHeight(slots.toFloat()) +
          if (shape == FloatingPillShape.OPEN) BarArea else 0.dp
      }

  companion object {
    val Margin = 20.dp
    val Cover = 62.dp
    val Gap = 10.dp
    val BubbleTop = 2.dp

    /** Artwork circle, inset inside the cover slot so it never leaves the card. */
    val Artwork = 54.dp
    // Expanded, everything lives on the one card: tight rows inside it,
    // with real padding at the card's foot instead of gaps between bars.
    val ControlsGap = 4.dp
    val ControlsHeight = 50.dp
    val ProgressGap = 2.dp
    val BarHeight = 36.dp
    val TimesHeight = 18.dp
    val BottomPad = 10.dp
    val BarArea = ControlsGap + ControlsHeight + ProgressGap + BarHeight + TimesHeight + BottomPad
    val SeekReach = 22.dp
  }
}

@Stable
internal class FloatingPillState {
  var model by mutableStateOf(FloatingLyricsModel())
  var metrics by mutableStateOf(FloatingPillMetrics())
  var expanded by mutableStateOf(false)
  var dockEnd by mutableStateOf(true)
  var tucked by mutableStateOf(false)
  var lifted by mutableStateOf(false)
  var touchTick by mutableIntStateOf(0)
}

internal interface FloatingPillHost {
  fun reserveFrame(
    shape: FloatingPillShape,
    slots: Int,
  )

  fun fitFrame(
    shape: FloatingPillShape,
    slots: Int,
  )

  fun toggleExpanded()

  fun collapse()

  fun openPlayer()

  fun togglePlay(generation: Long)

  fun previous(generation: Long)

  fun next(generation: Long)

  fun toggleShuffle(generation: Long)

  fun seekTo(
    position: Long,
    generation: Long,
  )

  fun touch()

  fun dock(right: Boolean)

  fun dismiss(permanently: Boolean)
}

/**
 * One surface, readable on any wallpaper: a deep charcoal card carrying only
 * a whisper of the artwork's colour. Painting the whole card the artwork's
 * saturated pink or blue (the old look) made buttons, progress and times
 * fight the fill; here the ink is always near-white at full contrast and
 * the artwork colour survives as the progress/active accent, lightened
 * until it reads clearly on the card.
 */
private data class PillColors(
  val bubble: Color,
  val ink: Color,
  val accent: Color,
) {
  companion object {
    fun from(artworkAccent: Int?): PillColors {
      val charcoal = 0xFF141519.toInt()
      val fill =
        if (artworkAccent == null) {
          charcoal
        } else {
          ColorUtils.blendARGB(artworkAccent, charcoal, 0.84f)
        }
      var accent = artworkAccent ?: android.graphics.Color.WHITE
      repeat(16) {
        if (ColorUtils.calculateContrast(accent, fill) < 3.4) {
          accent = ColorUtils.blendARGB(accent, android.graphics.Color.WHITE, 0.14f)
        }
      }
      return PillColors(Color(fill), Color(0xFFF8F8FA), Color(accent))
    }
  }
}

@Composable
internal fun FloatingLyricsPill(
  state: FloatingPillState,
  displayMode: LyricsTranslationDisplayMode,
  progressStyle: MusicProgressStyle,
  host: FloatingPillHost,
) {
  val reduced = AppMotion.shouldReduceMotion()
  val model by remember(state) {
    derivedStateOf {
      state.model.copy(
        positionMs = 0L,
        positionUpdatedAt = 0L,
        speed = 1f,
        seekTick = 0L,
        lineIndex = -1,
      )
    }
  }
  val metrics = state.metrics
  val script =
    remember(
      model.generation,
      model.lines,
      model.title,
      model.artist,
      model.durationMs,
      model.errorMessage,
      displayMode,
    ) {
      pillScript(model, displayMode)
    }
  val slots = script.slots.coerceAtMost(metrics.maxSlots)
  // Open, the card keeps the song's current lyric line under the title
  // (one extra row) instead of hiding lyrics until it collapses again.
  // No synced lines, no extra row and no empty space.
  val hasLyrics = model.lines.any { it.line.isNotBlank() }
  val lyricRow = state.expanded && hasLyrics && metrics.maxSlots >= 3
  val displaySlots = if (lyricRow) 3 else slots
  val shape =
    when {
      state.tucked -> FloatingPillShape.COVER
      state.expanded -> FloatingPillShape.OPEN
      else -> FloatingPillShape.PILL
    }
  val expansion = remember { Animatable(0f) }
  val tuck = remember { Animatable(1f) }
  val appearance = remember { Animatable(0f) }
  val rows = remember { Animatable(slots.toFloat()) }
  LaunchedEffect(reduced) {
    if (reduced) {
      appearance.snapTo(1f)
    } else {
      appearance.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 380f))
    }
  }
  LaunchedEffect(shape, displaySlots, metrics, reduced) {
    host.reserveFrame(shape, displaySlots)
    if (!reduced && appearance.value < 0.5f) delay(90)
    coroutineScope {
      launch {
        expansion.animateTo(
          if (shape == FloatingPillShape.OPEN) 1f else 0f,
          if (reduced) {
            snap()
          } else if (shape == FloatingPillShape.OPEN) {
            tween(640, easing = CubicBezierEasing(0.16f, 1f, 0.3f, 1f))
          } else {
            tween(460, easing = CubicBezierEasing(0.33f, 0.9f, 0.3f, 1f))
          },
        )
      }
      launch {
        tuck.animateTo(
          if (shape == FloatingPillShape.COVER) 1f else 0f,
          if (reduced) {
            snap()
          } else if (shape == FloatingPillShape.COVER) {
            spring(dampingRatio = 1f, stiffness = 900f)
          } else {
            spring(dampingRatio = 0.58f, stiffness = 420f)
          },
        )
      }
      launch {
        rows.animateTo(
          displaySlots.toFloat(),
          if (reduced) snap() else spring(dampingRatio = 0.85f, stiffness = 320f),
        )
      }
    }
    host.fitFrame(shape, displaySlots)
  }
  val scrub = remember(model.generation) { mutableFloatStateOf(-1f) }
  LaunchedEffect(model.canSeek) { if (!model.canSeek) scrub.floatValue = -1f }
  LaunchedEffect(state.expanded, state.touchTick, scrub.floatValue >= 0f) {
    if (state.expanded && scrub.floatValue < 0f) {
      delay(4_500)
      host.collapse()
    }
  }
  val target = remember(model.artworkAccent) { PillColors.from(model.artworkAccent) }
  val bubble = animateColorAsState(target.bubble, if (reduced) snap() else tween(700), label = "floatingBubbleColor")
  val ink = animateColorAsState(target.ink, if (reduced) snap() else tween(700), label = "floatingInkColor")
  val accent = animateColorAsState(target.accent, if (reduced) snap() else tween(700), label = "floatingAccentColor")
  var pressed by remember { mutableStateOf(false) }
  val press =
    animateFloatAsState(
      if (pressed) 0.93f else 1f,
      if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = 600f),
      label = "floatingCoverPress",
    )
  val lift =
    animateFloatAsState(
      if (state.lifted) 1f else 0f,
      if (reduced) snap() else spring(dampingRatio = 0.55f, stiffness = 500f),
      label = "floatingCoverLift",
    )
  val haptic = LocalHapticFeedback.current
  val coverScale = { press.value * (1f + 0.08f * lift.value) * (0.4f + 0.6f * appearance.value) }
  val coverAlpha = { (appearance.value * 2f).coerceIn(0f, 1f) }
  val end = state.dockEnd
  val expandLabel = stringResource(if (state.expanded) R.string.generic_collapse else R.string.generic_expand)
  val openLabel = stringResource(R.string.floating_lyrics_open_player)
  val leftLabel = stringResource(R.string.floating_lyrics_dock_left)
  val rightLabel = stringResource(R.string.floating_lyrics_dock_right)
  val closeLabel = stringResource(R.string.floating_lyrics_dismiss)
  val offLabel = stringResource(R.string.floating_lyrics_turn_off)
  val previousLabel = stringResource(R.string.pref_gesture_media_previous)
  val nextLabel = stringResource(R.string.pref_gesture_media_next)
  val shuffleLabel = stringResource(R.string.btn_label_shuffle)
  Box(Modifier.fillMaxSize()) {
    PillCard(metrics, bubble.value, ink.value, end, rows, tuck, expansion)
    Box(
      Modifier
        .pillPosition(end, { FloatingPillMetrics.Margin.toPx() }, { FloatingPillMetrics.Margin.toPx() })
        .size(FloatingPillMetrics.Cover)
        .graphicsLayer {
          scaleX = coverScale()
          scaleY = scaleX
          alpha = coverAlpha()
          compositingStrategy = CompositingStrategy.ModulateAlpha
        }
        .semantics {
          role = Role.Button
          contentDescription = MotionArtworkMatching.cleanTitle(model.title)
          onClick(expandLabel) {
            host.toggleExpanded()
            true
          }
          onLongClick(openLabel) {
            host.openPlayer()
            true
          }
          customActions =
            buildList {
              add(
                CustomAccessibilityAction(leftLabel) {
                  host.dock(false)
                  true
                },
              )
              add(
                CustomAccessibilityAction(rightLabel) {
                  host.dock(true)
                  true
                },
              )
              add(
                CustomAccessibilityAction(closeLabel) {
                  host.dismiss(false)
                  true
                },
              )
              add(
                CustomAccessibilityAction(offLabel) {
                  host.dismiss(true)
                  true
                },
              )
              if (model.canPrevious) {
                add(
                  CustomAccessibilityAction(previousLabel) {
                    host.previous(model.generation)
                    true
                  },
                )
              }
              if (model.canNext) {
                add(
                  CustomAccessibilityAction(nextLabel) {
                    host.next(model.generation)
                    true
                  },
                )
              }
              if (model.canShuffle) {
                add(
                  CustomAccessibilityAction(shuffleLabel) {
                    host.toggleShuffle(model.generation)
                    true
                  },
                )
              }
            }
        }.pointerInput(host) {
          detectTapGestures(
            onPress = {
              pressed = true
              try {
                tryAwaitRelease()
              } finally {
                pressed = false
              }
            },
            onTap = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              host.toggleExpanded()
            },
            onLongPress = {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              host.openPlayer()
            },
          )
        },
    ) {
      Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
          Modifier
            .size(FloatingPillMetrics.Artwork)
            .clip(CircleShape)
            .background(
              Brush.verticalGradient(listOf(accent.value.copy(alpha = 0.55f), Color(0xFF23242A))),
            ).border(1.dp, ink.value.copy(alpha = 0.28f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          val artwork = model.artwork
          if (artwork != null && !artwork.isRecycled) {
            Image(
              bitmap = remember(artwork) { artwork.asImageBitmap() },
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(Icons.RoundedFilled.Audiotrack, null, modifier = Modifier.size(26.dp), tint = Color.White)
          }
          // A soft top sheen so the artwork reads as a polished disc,
          // clipped to the circle — nothing spills past the card.
          Box(
            Modifier
              .fillMaxSize()
              .background(
                Brush.verticalGradient(
                  listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                  0f,
                  with(LocalDensity.current) { 30.dp.toPx() },
                ),
              ),
          )
        }
      }
    }
    PillProgress(state, metrics, expansion, rows, coverScale, coverAlpha, scrub, ink.value, accent.value)
    Box(
      Modifier
        .pillPosition(
          end,
          { (FloatingPillMetrics.Margin + FloatingPillMetrics.Cover + FloatingPillMetrics.Gap).toPx() },
          { (FloatingPillMetrics.Margin + FloatingPillMetrics.BubbleTop).toPx() },
        ).layout { measurable, _ ->
          val width = metrics.bubbleWidth.roundToPx()
          val height = metrics.bubbleHeight(rows.value).roundToPx().coerceAtLeast(1)
          val content = measurable.measure(Constraints.fixed(width, height))
          layout(width, height) { content.place(0, 0) }
        }.graphicsLayer {
          scaleX = (1f - 0.72f * tuck.value).coerceAtLeast(0.01f)
          scaleY = scaleX
          // Expanded, the card shows title/artist instead of the lyric rows.
          alpha = (1f - tuck.value * 1.6f).coerceIn(0f, 1f) * (1f - expansion.value)
          translationX = (if (end) 1f else -1f) * 18.dp.toPx() * tuck.value
          transformOrigin =
            TransformOrigin(if (end) 1f else 0f, (metrics.baseHeight.toPx() * 0.64f / size.height).coerceIn(0f, 1f))
          compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) {
      PillLyricRows(state, script, metrics, bubble.value, ink.value, host, reduced)
    }
    PillTitleArtist(state, metrics, ink.value, end, rows, expansion, lyricRow, host)
    PillCurrentLyric(state, metrics, ink.value, accent.value, end, rows, expansion, displayMode, reduced, host)
    PillControls(state, metrics, host, bubble.value, ink.value, accent.value, end, rows, expansion, reduced)
    PillStyledProgress(state, metrics, progressStyle, bubble.value, ink.value, accent.value, end, rows, expansion, scrub)
    PillTimes(state, metrics, expansion, rows, scrub, ink.value)
    PillSeekTouch(state, metrics, host, rows, scrub)
  }
}

private fun Modifier.pillPosition(
  end: Boolean,
  x: Density.() -> Float,
  y: Density.() -> Float,
): Modifier =
  layout { measurable, constraints ->
    val child = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    layout(child.width, child.height) {
      val side = x()
      child.place((if (end) constraints.maxWidth - side - child.width else side).roundToInt(), y().roundToInt())
    }
  }

private fun Modifier.pillShadow(
  corner: Dp,
  blur: Dp,
  drop: () -> Dp,
  strength: () -> Float,
): Modifier {
  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return shadow(3.dp, RoundedCornerShape(corner), clip = false)
  return drawWithCache {
    val paint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        maskFilter =
          BlurMaskFilter(blur.toPx(), BlurMaskFilter.Blur.NORMAL)
      }
    val radius = corner.toPx().coerceAtMost(size.minDimension / 2f)
    val inset = blur.toPx() * 0.2f
    onDrawBehind {
      paint.color = android.graphics.Color.argb((strength().coerceIn(0f, 1f) * 255).roundToInt(), 0, 0, 0)
      val dy = drop().toPx()
      drawIntoCanvas {
        it.nativeCanvas.drawRoundRect(
          inset,
          dy,
          size.width - inset,
          size.height + dy,
          radius,
          radius,
          paint,
        )
      }
    }
  }
}

/**
 * The one and only surface: cover, title/artist or lyrics, controls,
 * progress and times all sit on this card. Expanding grows the card itself
 * to take the controls and progress in — there are no separate stacked
 * bars with wallpaper showing between them. Tucking shrinks it back to
 * just the cover.
 */
@Composable
private fun PillCard(
  metrics: FloatingPillMetrics,
  bubble: Color,
  ink: Color,
  end: Boolean,
  rows: Animatable<Float, AnimationVector1D>,
  tuck: Animatable<Float, AnimationVector1D>,
  expansion: Animatable<Float, AnimationVector1D>,
) {
  Box(
    Modifier
      .pillPosition(end, { FloatingPillMetrics.Margin.toPx() }, { FloatingPillMetrics.Margin.toPx() })
      .layout { measurable, _ ->
        val full = FloatingPillMetrics.Cover + FloatingPillMetrics.Gap + metrics.bubbleWidth
        val width = FloatingPillMetrics.Cover + (full - FloatingPillMetrics.Cover) * (1f - tuck.value)
        val height = metrics.bodyHeight(rows.value) + FloatingPillMetrics.BarArea * expansion.value
        val content = measurable.measure(Constraints.fixed(width.roundToPx().coerceAtLeast(1), height.roundToPx()))
        layout(content.width, content.height) { content.place(0, 0) }
      }.pillShadow(28.dp, 16.dp, { 6.dp }, { 0.34f })
      .drawWithContent {
        val open = expansion.value.coerceIn(0f, 1f)
        val radius = (24.dp + 4.dp * open + 7.dp * tuck.value).toPx()
        drawRoundRect(bubble, cornerRadius = CornerRadius(radius))
        drawRoundRect(
          Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.09f), Color.Transparent),
            0f,
            size.height * 0.5f,
          ),
          cornerRadius = CornerRadius(radius),
        )
        drawRoundRect(
          ink.copy(alpha = 0.18f),
          topLeft = Offset(0.5.dp.toPx(), 0.5.dp.toPx()),
          size = Size(size.width - 1.dp.toPx(), size.height - 1.dp.toPx()),
          cornerRadius = CornerRadius(radius),
          style = Stroke(1.dp.toPx()),
        )
        // One hairline under the header, only while open, so the rows read
        // as one card with sections — not as separate bars.
        if (open > 0.01f) {
          val y = metrics.bodyHeight(rows.value).toPx() + 2.dp.toPx()
          drawLine(
            ink.copy(alpha = 0.10f * open),
            Offset(16.dp.toPx(), y),
            Offset(size.width - 16.dp.toPx(), y),
            strokeWidth = 1.dp.toPx(),
          )
        }
        drawContent()
      },
  )
}

/** Expanded, the card names the song clearly: one ellipsised line each, never clipped mid-word. */
@Composable
private fun PillTitleArtist(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  ink: Color,
  end: Boolean,
  rows: Animatable<Float, AnimationVector1D>,
  expansion: Animatable<Float, AnimationVector1D>,
  lyricRow: Boolean,
  host: FloatingPillHost,
) {
  val text by remember(state) {
    derivedStateOf { MotionArtworkMatching.cleanTitle(state.model.title) to state.model.artist }
  }
  val font = LocalAppFontFamily.current
  Box(
    Modifier
      .pillPosition(
        end,
        { (FloatingPillMetrics.Margin + FloatingPillMetrics.Cover + FloatingPillMetrics.Gap).toPx() },
        { (FloatingPillMetrics.Margin + FloatingPillMetrics.BubbleTop).toPx() },
      ).layout { measurable, _ ->
        val width = metrics.bubbleWidth.roundToPx()
        val height = metrics.bubbleHeight(rows.value).roundToPx().coerceAtLeast(1)
        val content = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { content.place(0, 0) }
      }.graphicsLayer {
        alpha = expansion.value.coerceIn(0f, 1f)
        translationY = (1f - alpha) * 6.dp.toPx()
      }.then(
        // Open, tapping the song's name goes straight to the player —
        // the same place long-pressing the cover goes, nothing sudden.
        // Closed, no touch handler at all, so lyric-row taps still seek.
        if (state.expanded) {
          Modifier.pointerInput(host) {
            detectTapGestures(onTap = { host.openPlayer() })
          }
        } else {
          Modifier
        },
      ),
  ) {
    Column(
      Modifier
        .fillMaxSize()
        .padding(horizontal = 14.dp)
        .padding(top = if (lyricRow) 7.dp else 0.dp),
      // With the lyric line below, the name sits at the top of the header;
      // without lyrics it stays centred beside the artwork.
      verticalArrangement = if (lyricRow) Arrangement.Top else Arrangement.Center,
    ) {
      BasicText(
        text = text.first,
        style =
          TextStyle(
            fontFamily = font,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            letterSpacing = (-0.03).em,
            color = ink,
          ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (text.second.isNotBlank()) {
        BasicText(
          text = text.second,
          style =
            TextStyle(
              fontFamily = font,
              fontWeight = FontWeight.SemiBold,
              fontSize = 13.sp,
              lineHeight = 17.sp,
              letterSpacing = (-0.03).em,
              color = ink.copy(alpha = 0.78f),
            ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
          modifier = Modifier.padding(top = 2.dp),
        )
      }
    }
  }
}

/**
 * The open card's live lyric line, under the title. It reads the existing
 * synced-lyrics state (same lines, same offset the controller already
 * applied to lineIndex) — no second engine. The derived state only
 * changes when the line itself changes, so a playing song redraws this
 * row once per line, never per frame; paused, the line simply stays.
 * Before the first line, the coming line shows dimmed instead of a gap.
 */
@Composable
private fun PillCurrentLyric(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  ink: Color,
  accent: Color,
  end: Boolean,
  rows: Animatable<Float, AnimationVector1D>,
  expansion: Animatable<Float, AnimationVector1D>,
  displayMode: LyricsTranslationDisplayMode,
  reduced: Boolean,
  host: FloatingPillHost,
) {
  if (!state.expanded && expansion.value <= 0.01f) return
  val current by remember(state, displayMode) {
    derivedStateOf {
      val model = state.model
      val lines = model.lines
      if (lines.none { it.line.isNotBlank() }) {
        null
      } else {
        val index = model.lineIndex
        val waiting = index < 0
        val line =
          when {
            waiting -> lines.first { it.line.isNotBlank() }
            else -> lines.getOrNull(index) ?: lines.last { it.line.isNotBlank() }
          }
        val text =
          if (displayMode == LyricsTranslationDisplayMode.Replace) {
            line.translation?.takeIf { it.isNotBlank() } ?: line.line
          } else {
            line.line
          }
        (text.ifBlank { "♪" }) to waiting
      }
    }
  }
  val shown = current ?: return
  val font = LocalAppFontFamily.current
  Box(
    Modifier
      .pillPosition(
        end,
        { (FloatingPillMetrics.Margin + FloatingPillMetrics.Cover + FloatingPillMetrics.Gap).toPx() },
        { (FloatingPillMetrics.Margin + metrics.bodyHeight(rows.value) - 27.dp).toPx() },
      ).layout { measurable, _ ->
        val width = metrics.bubbleWidth.roundToPx()
        val height = 24.dp.roundToPx()
        val content = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { content.place(0, 0) }
      }.graphicsLayer {
        alpha = expansion.value.coerceIn(0f, 1f)
      }.then(
        if (state.expanded) {
          Modifier.pointerInput(host) {
            detectTapGestures(onTap = { host.openPlayer() })
          }
        } else {
          Modifier
        },
      ),
  ) {
    Row(
      Modifier.fillMaxSize().padding(horizontal = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        Modifier
          .size(width = 3.dp, height = 15.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(accent.copy(alpha = if (shown.second) 0.45f else 1f)),
      )
      Crossfade(
        targetState = shown,
        animationSpec = if (reduced) snap() else tween(260),
        label = "floatingCurrentLyric",
        modifier = Modifier.padding(start = 8.dp),
      ) { (text, waiting) ->
        BasicText(
          text = text,
          style =
            TextStyle(
              fontFamily = font,
              fontWeight = FontWeight.SemiBold,
              fontSize = 14.sp,
              lineHeight = 18.sp,
              letterSpacing = (-0.02).em,
              color = ink.copy(alpha = if (waiting) 0.5f else 0.95f),
            ),
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

/**
 * Expanded transport row: shuffle toggle, previous, play/pause, next. Shuffle
 * only flips the queue's existing shuffle flag, so next follows the shuffled
 * order while previous walks back through what already played; off, both step
 * straight through the queue.
 */
@Composable
private fun PillControls(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  host: FloatingPillHost,
  bubble: Color,
  ink: Color,
  accent: Color,
  end: Boolean,
  rows: Animatable<Float, AnimationVector1D>,
  expansion: Animatable<Float, AnimationVector1D>,
  reduced: Boolean,
) {
  if (!state.expanded && expansion.value <= 0.01f) return
  val model by remember(state) {
    derivedStateOf {
      state.model.copy(
        positionMs = 0L,
        positionUpdatedAt = 0L,
        speed = 1f,
        seekTick = 0L,
        lineIndex = -1,
      )
    }
  }
  val playing =
    animateFloatAsState(
      if (model.paused) 0f else 1f,
      if (reduced) snap() else spring(dampingRatio = 0.55f, stiffness = 520f),
      label = "floatingPlayGlyph",
    )
  val shuffleLabel = stringResource(R.string.btn_label_shuffle)
  val previousLabel = stringResource(R.string.pref_gesture_media_previous)
  val nextLabel = stringResource(R.string.pref_gesture_media_next)
  val playLabel = stringResource(if (model.paused) R.string.ui_play else R.string.audiobook_pause)
  Box(
    Modifier
      .pillPosition(end, { FloatingPillMetrics.Margin.toPx() }, { metrics.controlsY(rows.value).toPx() })
      .layout { measurable, _ ->
        val width = (FloatingPillMetrics.Cover + FloatingPillMetrics.Gap + metrics.bubbleWidth).roundToPx()
        val height = FloatingPillMetrics.ControlsHeight.roundToPx()
        val content = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { content.place(0, 0) }
      }.graphicsLayer {
        val shown = ((expansion.value - 0.25f) / 0.75f).coerceIn(0f, 1f)
        alpha = shown
        translationY = (1f - shown) * 10.dp.toPx()
        scaleX = 0.96f + 0.04f * shown
        scaleY = scaleX
      },
    // No background, border or shadow of its own: the row sits directly
    // on the one card, which already grew to hold it.
  ) {
    Row(
      Modifier.fillMaxSize().padding(horizontal = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      PillControlButton(
        label = shuffleLabel,
        enabled = model.canControl && model.canShuffle,
        active = model.shuffleEnabled,
        emphasized = false,
        toggle = model.shuffleEnabled,
        expanded = state.expanded,
        ink = ink,
        bubble = bubble,
        accent = accent,
        reduced = reduced,
        onTap = { host.toggleShuffle(model.generation) },
        modifier = Modifier.weight(1f),
      ) { tint ->
        Icon(
          if (model.shuffleEnabled) Icons.RoundedFilled.ShuffleOn else Icons.RoundedFilled.Shuffle,
          null,
          tint = tint,
          modifier = Modifier.size(21.dp),
        )
      }
      PillControlButton(
        label = previousLabel,
        enabled = model.canControl && model.canPrevious,
        active = false,
        emphasized = false,
        toggle = null,
        expanded = state.expanded,
        ink = ink,
        bubble = bubble,
        accent = accent,
        reduced = reduced,
        onTap = { host.previous(model.generation) },
        modifier = Modifier.weight(1f),
      ) { tint ->
        Icon(Icons.RoundedFilled.SkipPrevious, null, tint = tint, modifier = Modifier.size(25.dp))
      }
      PillControlButton(
        label = playLabel,
        enabled = model.canControl,
        active = false,
        emphasized = true,
        toggle = null,
        expanded = state.expanded,
        ink = ink,
        bubble = bubble,
        accent = accent,
        reduced = reduced,
        onTap = { host.togglePlay(model.generation) },
        modifier = Modifier.weight(1f),
      ) { tint ->
        Box(contentAlignment = Alignment.Center) {
          Icon(
            Icons.RoundedFilled.PlayArrow,
            null,
            tint = tint,
            modifier =
              Modifier.size(26.dp).graphicsLayer {
                val shown = 1f - playing.value
                alpha = shown.coerceIn(0f, 1f)
                scaleX = 0.5f + 0.5f * shown
                scaleY = scaleX
              },
          )
          Icon(
            Icons.RoundedFilled.Pause,
            null,
            tint = tint,
            modifier =
              Modifier.size(26.dp).graphicsLayer {
                alpha = playing.value.coerceIn(0f, 1f)
                scaleX = 0.5f + 0.5f * playing.value
                scaleY = scaleX
              },
          )
        }
      }
      PillControlButton(
        label = nextLabel,
        enabled = model.canControl && model.canNext,
        active = false,
        emphasized = false,
        toggle = null,
        expanded = state.expanded,
        ink = ink,
        bubble = bubble,
        accent = accent,
        reduced = reduced,
        onTap = { host.next(model.generation) },
        modifier = Modifier.weight(1f),
      ) { tint ->
        Icon(Icons.RoundedFilled.SkipNext, null, tint = tint, modifier = Modifier.size(25.dp))
      }
    }
  }
}

@Composable
private fun PillControlButton(
  label: String,
  enabled: Boolean,
  active: Boolean,
  emphasized: Boolean,
  toggle: Boolean?,
  expanded: Boolean,
  ink: Color,
  bubble: Color,
  accent: Color,
  reduced: Boolean,
  onTap: () -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (Color) -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  var pressed by remember { mutableStateOf(false) }
  val press =
    animateFloatAsState(
      if (pressed) 0.84f else 1f,
      if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = 700f),
      label = "floatingControlPress",
    )
  val filled = emphasized || active
  Box(
    modifier
      .fillMaxHeight()
      .clearAndSetSemantics {
        if (expanded) {
          role = Role.Button
          contentDescription = label
          if (toggle != null) {
            toggleableState = if (toggle) ToggleableState.On else ToggleableState.Off
          }
          if (!enabled) disabled()
          onClick {
            if (enabled) onTap()
            enabled
          }
        }
      }.pointerInput(expanded, enabled, label) {
        if (expanded && enabled) {
          detectTapGestures(
            onPress = {
              pressed = true
              try {
                tryAwaitRelease()
              } finally {
                pressed = false
              }
            },
            onTap = {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onTap()
            },
          )
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .size(if (emphasized) 46.dp else 42.dp)
        .graphicsLayer {
          scaleX = press.value
          scaleY = scaleX
          alpha = if (enabled) 1f else 0.45f
        }.clip(CircleShape)
        .background(
          when {
            emphasized -> ink
            active -> accent
            else -> ink.copy(alpha = 0.10f)
          },
        ),
      contentAlignment = Alignment.Center,
    ) {
      content(if (filled) bubble else ink)
    }
  }
}

/**
 * The expanded progress panel draws the exact style picked in the audio
 * player (same drawing code), not a plain line; the ring-to-bar morph above
 * hands over to it as expansion completes.
 */
@Composable
private fun PillStyledProgress(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  style: MusicProgressStyle,
  bubble: Color,
  ink: Color,
  accent: Color,
  end: Boolean,
  rows: Animatable<Float, AnimationVector1D>,
  expansion: Animatable<Float, AnimationVector1D>,
  scrub: MutableFloatState,
) {
  if (!state.expanded && expansion.value <= 0.01f) return
  val model = state.model
  val progress =
    scrub.floatValue.takeIf { it >= 0f }
      ?: if (model.durationMs > 0) (model.positionMs.toFloat() / model.durationMs).coerceIn(0f, 1f) else 0f
  Box(
    Modifier
      .pillPosition(end, { FloatingPillMetrics.Margin.toPx() }, { metrics.progressY(rows.value).toPx() })
      .layout { measurable, _ ->
        val width = (FloatingPillMetrics.Cover + FloatingPillMetrics.Gap + metrics.bubbleWidth).roundToPx()
        val height = (FloatingPillMetrics.BarHeight + FloatingPillMetrics.TimesHeight).roundToPx()
        val content = measurable.measure(Constraints.fixed(width, height))
        layout(width, height) { content.place(0, 0) }
      }.graphicsLayer {
        alpha = ((expansion.value - 0.65f) / 0.35f).coerceIn(0f, 1f)
      },
    // Directly on the card, in colours checked against it: the picked
    // style stays, but its played part can never vanish into the fill.
  ) {
    FloatingMusicProgress(
      style = style,
      progress = progress,
      trackSeed = model.title.hashCode(),
      isDragging = scrub.floatValue >= 0f,
      modifier = Modifier.fillMaxWidth().height(FloatingPillMetrics.BarHeight),
      played = accent,
      unplayed = ink.copy(alpha = 0.30f),
      onPlayed = bubble,
    )
  }
}

@Composable
private fun PillProgress(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  expansion: Animatable<Float, AnimationVector1D>,
  rows: Animatable<Float, AnimationVector1D>,
  coverScale: () -> Float,
  coverAlpha: () -> Float,
  scrub: MutableFloatState,
  ink: Color,
  accent: Color,
) {
  val reduced = AppMotion.shouldReduceMotion()
  val grab =
    animateFloatAsState(
      if (scrub.floatValue >= 0f) 1f else 0f,
      if (reduced) snap() else spring(dampingRatio = 0.7f, stiffness = 600f),
      label = "floatingSeekGrab",
    )
  val track = remember { Path() }
  val played = remember { Path() }
  Spacer(
    Modifier.fillMaxSize().drawWithContent {
      val model = state.model
      val shown = coverAlpha()
      if (shown <= 0f) return@drawWithContent
      val t = expansion.value.coerceIn(0f, 1f)
      val margin = FloatingPillMetrics.Margin.toPx()
      val cover = FloatingPillMetrics.Cover.toPx()
      val center =
        Offset(if (state.dockEnd) size.width - margin - cover / 2 else margin + cover / 2, margin + cover / 2)
      val radius = (cover / 2 - 1.5.dp.toPx()) * coverScale()
      val left = margin + 12.dp.toPx()
      val right = size.width - margin - 12.dp.toPx()
      val y = metrics.barY(rows.value).toPx()
      val stroke = 2.5.dp.toPx() + 1.5.dp.toPx() * t + 1.5.dp.toPx() * grab.value
      val progress =
        scrub.floatValue.takeIf { it >= 0f }
          ?: if (model.durationMs > 0) (model.positionMs.toFloat() / model.durationMs).coerceIn(0f, 1f) else 0f
      // On the charcoal card the ring/track is pale ink and the played
      // part the artwork accent — both readable at a glance.
      val trackColor = ink.copy(alpha = 0.30f)
      val head = lerp(ink, accent, t).copy(alpha = shown)
      when {
        t <= 0.001f -> {
          drawCircle(trackColor.copy(alpha = trackColor.alpha * shown), radius, center, style = Stroke(stroke))
          if (progress > 0f) {
            drawArc(
              head,
              -90f,
              progress * 360f,
              false,
              Offset(center.x - radius, center.y - radius),
              Size(radius * 2, radius * 2),
              style = Stroke(stroke, cap = StrokeCap.Round),
            )
          }
        }
        // Fully open, PillStyledProgress draws the picked audio-player style.
        t >= 0.999f -> Unit
        else -> {
          ringPath(track, 1f, center, radius, left, right, y, t)
          ringPath(played, progress, center, radius, left, right, y, t)
          val style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
          drawPath(track, trackColor, style = style)
          if (progress > 0f) drawPath(played, head, style = style)
        }
      }
    },
  )
}

private fun ringPath(
  path: Path,
  through: Float,
  center: Offset,
  radius: Float,
  left: Float,
  right: Float,
  y: Float,
  t: Float,
) {
  fun point(s: Float): Offset {
    val raw = (t * 1.45f - s * 0.45f).coerceIn(0f, 1f)
    val mix = raw * raw * (3f - 2f * raw)
    val angle = (-90f + 360f * s) * PI.toFloat() / 180f
    return androidx.compose.ui.geometry.lerp(
      Offset(center.x + radius * cos(angle), center.y + radius * sin(angle)),
      Offset(left + (right - left) * s, y),
      mix,
    )
  }
  path.reset()
  val start = point(0f)
  path.moveTo(start.x, start.y)
  val count = (through * 64).toInt()
  for (index in 1..count) {
    val next = point(index / 64f)
    path.lineTo(next.x, next.y)
  }
  if (through * 64 > count) {
    val last = point(through)
    path.lineTo(last.x, last.y)
  }
}

@Composable
private fun PillTimes(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  expansion: Animatable<Float, AnimationVector1D>,
  rows: Animatable<Float, AnimationVector1D>,
  scrub: MutableFloatState,
  ink: Color,
) {
  if (!state.expanded && expansion.value <= 0.01f) return
  val model = state.model
  val elapsed = scrub.floatValue.takeIf { it >= 0f }?.let { (it * model.durationMs).toLong() } ?: model.positionMs
  val style =
    TextStyle(
      fontFamily = LocalAppFontFamily.current,
      fontWeight = FontWeight.Bold,
      fontSize = 12.sp,
      fontFeatureSettings = "tnum",
      color = ink.copy(alpha = 0.85f),
    )
  for (right in listOf(false, true)) {
    BasicText(
      text = DateUtils.formatElapsedTime((if (right) model.durationMs else elapsed).coerceAtLeast(0) / 1_000),
      style = style,
      modifier =
        Modifier
          .pillPosition(
            right,
            { (FloatingPillMetrics.Margin + 14.dp).toPx() },
            { (metrics.progressY(rows.value) + FloatingPillMetrics.BarHeight + 1.dp).toPx() },
          ).graphicsLayer {
            alpha = ((expansion.value - 0.65f) / 0.35f).coerceIn(0f, 1f)
            translationY = (1f - alpha) * 6.dp.toPx()
          },
    )
  }
}

@Composable
private fun PillSeekTouch(
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  host: FloatingPillHost,
  rows: Animatable<Float, AnimationVector1D>,
  scrub: MutableFloatState,
) {
  if (!state.expanded || !state.model.canSeek || state.model.durationMs <= 0) return
  val model = state.model
  val haptic = LocalHapticFeedback.current
  val label = stringResource(R.string.pref_player_seeking_title)
  Box(
    Modifier
      .layout { measurable, constraints ->
        val height = (FloatingPillMetrics.SeekReach * 2).roundToPx()
        val content = measurable.measure(Constraints.fixed(constraints.maxWidth, height))
        layout(content.width, height) {
          content.place(0, (metrics.barY(rows.value) - FloatingPillMetrics.SeekReach).roundToPx())
        }
      }.semantics {
        contentDescription = label
        progressBarRangeInfo =
          ProgressBarRangeInfo(
            (model.positionMs.toFloat() / model.durationMs).coerceIn(0f, 1f),
            0f..1f,
          )
        setProgress {
          host.seekTo((it.coerceIn(0f, 1f) * model.durationMs).toLong(), model.generation)
          true
        }
      }.pointerInput(host, model.generation, model.canSeek) {
        awaitEachGesture {
          val down = awaitFirstDown()
          val left = (FloatingPillMetrics.Margin + 12.dp).toPx()
          val span = (size.width - left * 2).coerceAtLeast(1f)

          fun at(x: Float): Float = ((x - left) / span).coerceIn(0f, 1f)
          haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
          host.touch()
          scrub.floatValue = at(down.position.x)
          down.consume()
          var released = false
          try {
            while (true) {
              val event = awaitPointerEvent()
              if (event.changes.count { it.pressed } > 1) break
              val change = event.changes.firstOrNull { it.id == down.id } ?: break
              if (change.isConsumed) break
              scrub.floatValue = at(change.position.x)
              if (!change.pressed) {
                released = true
                change.consume()
                break
              }
              change.consume()
            }
          } finally {
            if (released && scrub.floatValue >= 0f) {
              host.seekTo((scrub.floatValue * state.model.durationMs).toLong(), model.generation)
            }
            scrub.floatValue = -1f
            host.touch()
          }
        }
      },
  )
}

private data class PillRow(
  val text: String,
  val line: SyncedLine? = null,
  val small: Boolean = false,
  val startMs: Long = 0L,
  val endMs: Long = 0L,
  val dots: Boolean = false,
  val ownerMs: Long = startMs,
  val breakFrom: Long? = null,
  val breakTo: Long? = null,
)

private data class PillStop(
  val timeMs: Long,
  val top: Int,
)

private data class PillScript(
  val generation: Long,
  val rows: List<PillRow>,
  val stops: List<PillStop>,
  val slots: Int,
) {
  fun topAt(position: Long): Int {
    var low = 0
    var high = stops.lastIndex
    while (low < high) {
      val middle = (low + high + 1) ushr 1
      if (stops[middle].timeMs <= position) low = middle else high = middle - 1
    }
    return stops[low].top
  }
}

private fun pillScript(
  model: FloatingLyricsModel,
  mode: LyricsTranslationDisplayMode,
): PillScript {
  val rows = mutableListOf<PillRow>()
  val stops = mutableListOf<PillStop>()

  fun companion(line: SyncedLine): String? {
    val original = line.line.trim()
    val translated =
      line.translation?.trim()?.takeIf {
        mode == LyricsTranslationDisplayMode.DualLine && it.isNotEmpty() && !it.equals(original, ignoreCase = true)
      }
    return translated ?: line.romanization?.trim()?.takeIf {
      it.isNotEmpty() &&
        !it.equals(original, ignoreCase = true) &&
        !(mode == LyricsTranslationDisplayMode.Replace && it.equals(line.translation?.trim(), ignoreCase = true))
    }
  }
  val hasCompanion = model.lines.any { companion(it) != null }
  for ((index, line) in model.lines.withIndex()) {
    if (line.line.isBlank()) continue
    val start = line.time.toLong()
    val next =
      model.lines
        .getOrNull(index + 1)
        ?.time
        ?.toLong()
    val end =
      line.endTime?.toLong()?.takeIf { it > start }
        ?: line.words
          ?.lastOrNull()
          ?.time
          ?.toLong()
          ?.takeIf { it >= start }
          ?.let { it + 600L }
        ?: next?.takeIf { it > start }
        ?: model.durationMs.takeIf { it > start }
        ?: (
          line.words
            ?.lastOrNull()
            ?.time
            ?.toLong() ?: start
        ) + 600L
    if (stops.isEmpty() && start >= 4_000) {
      rows += PillRow("", startMs = 0, endMs = start, dots = true)
      stops += PillStop(0L, 0)
    }
    val top = rows.size
    val translated = mode == LyricsTranslationDisplayMode.Replace && !line.translation.isNullOrBlank()
    rows +=
      PillRow(
        if (translated) line.translation.orEmpty() else line.line,
        line.takeUnless {
          translated
        },
        startMs = start,
        endMs = end,
      )
    if (hasCompanion) {
      rows += PillRow(companion(line).orEmpty(), small = true, startMs = start, endMs = end)
    } else {
      line.background?.takeIf { it.line.isNotBlank() }?.let {
        rows +=
          PillRow(
            it.line,
            it,
            small = true,
            startMs = it.time.toLong(),
            endMs = it.endTime?.toLong()?.takeIf { stop -> stop > it.time } ?: end,
            ownerMs = start,
          )
      }
    }
    val time = (start - 300L).coerceAtLeast(0)
    while (stops.size > 1 && stops.last().timeMs >= time) stops.removeAt(stops.lastIndex)
    if (stops.isEmpty()) stops += PillStop(0, top)
    if (stops.last().timeMs >= time) {
      stops[stops.lastIndex] = PillStop(stops.last().timeMs, top)
    } else {
      stops += PillStop(time, top)
    }
    if (next != null && next - end >= 4_000) {
      val last = rows.lastIndex
      rows[last] = rows[last].copy(breakFrom = end, breakTo = next)
      stops += PillStop(end, last)
    }
  }
  val info = rows.size
  rows += PillRow(MotionArtworkMatching.cleanTitle(model.title))
  rows += PillRow(model.errorMessage ?: model.artist, small = true)
  if (stops.isEmpty()) {
    stops += PillStop(0, info)
  } else {
    val end = rows.take(info).maxOfOrNull { it.endMs } ?: 0L
    stops += PillStop(maxOf(end + 1_500, stops.last().timeMs + 1), info)
  }
  return PillScript(model.generation, rows, stops, 2)
}

private data class PreparedRow(
  val row: PillRow,
  val layout: TextLayoutResult,
  val spans: List<LyricWordSpan>,
)

private data class PreparedScript(
  val script: PillScript,
  val rows: List<PreparedRow>,
)

@Composable
private fun PillLyricRows(
  state: FloatingPillState,
  script: PillScript,
  metrics: FloatingPillMetrics,
  bubble: Color,
  ink: Color,
  host: FloatingPillHost,
  reduced: Boolean,
) {
  val density = LocalDensity.current
  val direction = LocalLayoutDirection.current
  val resolver = LocalFontFamilyResolver.current
  val font = LocalAppFontFamily.current
  val localeList = LocalLocaleList.current
  val prepared by produceState<PreparedScript?>(null, script, metrics.bubbleWidth, density, font, direction, localeList) {
    value =
      withContext(Dispatchers.Default) {
        val measurer = TextMeasurer(resolver, localeList, density, direction, cacheSize = 0)
        val slotWidth = with(density) { (metrics.bubbleWidth - 28.dp).toPx() }.toInt().coerceAtLeast(1)
        val rows =
          script.rows.map { row ->
            // Lyric rows slide, so they measure full width; title/artist rows
            // ellipsise cleanly inside the card instead of being cut off.
            val ellipsise = row.line == null && !row.dots
            val layout =
              measurer.measure(
                if (row.dots) "..." else row.text,
                TextStyle(
                  fontFamily = font,
                  fontWeight = if (row.small) FontWeight.SemiBold else FontWeight.Bold,
                  fontSize = if (row.small) 13.sp else 15.sp,
                  lineHeight = if (row.small) 17.sp else 19.sp,
                  letterSpacing = (-0.03).em,
                ),
                overflow = if (ellipsise) TextOverflow.Ellipsis else TextOverflow.Clip,
                softWrap = false,
                maxLines = 1,
                constraints = if (ellipsise) Constraints(maxWidth = slotWidth) else Constraints(),
              )
            val spans = lyricWordSpans(row.text, row.line?.words.orEmpty(), row.endMs)
            PreparedRow(row, layout, spans)
          }
        PreparedScript(script, rows)
      }
  }
  Crossfade(
    targetState = prepared,
    animationSpec = if (reduced) snap() else tween(320),
    modifier = Modifier.fillMaxSize(),
    label = "floatingLyricsSource",
  ) { ready ->
    if (ready !=
      null
    ) {
      PreparedPillRows(ready, state, metrics, bubble, ink, host, reduced, direction == LayoutDirection.Rtl)
    }
  }
}

@Composable
private fun PreparedPillRows(
  prepared: PreparedScript,
  state: FloatingPillState,
  metrics: FloatingPillMetrics,
  bubble: Color,
  ink: Color,
  host: FloatingPillHost,
  reduced: Boolean,
  appRtl: Boolean,
) {
  val script = prepared.script
  val slots = script.slots.coerceAtMost(metrics.maxSlots)
  val top by remember(script, state) {
    derivedStateOf {
      script.topAt(
        io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.lyricsPositionMs(
          state.model.positionMs,
          state.model.offsetMs,
          state.model.audioDelayMs,
        ),
      )
    }
  }
  val lead = remember(script) { Animatable(top.toFloat()) }
  val trail = remember(script) { Animatable(top.toFloat()) }
  LaunchedEffect(top, script, reduced) {
    val target = top.toFloat()
    if (abs(target - lead.value) > 2.5f) {
      val near = target - kotlin.math.sign(target - lead.value) * 1.5f
      lead.snapTo(near)
      trail.snapTo(near)
    }
    coroutineScope {
      launch { lead.animateTo(target, if (reduced) snap() else spring(dampingRatio = 0.82f, stiffness = 260f)) }
      launch { trail.animateTo(target, if (reduced) snap() else spring(dampingRatio = 0.86f, stiffness = 150f)) }
    }
  }
  Box(
    Modifier.fillMaxSize().clip(RoundedCornerShape(18.dp)).clipToBounds().drawWithContent {
      drawContent()
      val inset = 14.dp.toPx()
      drawRect(
        Brush.horizontalGradient(listOf(bubble, bubble.copy(alpha = 0f)), 0f, inset),
        size = Size(inset, size.height),
      )
      drawRect(
        Brush.horizontalGradient(listOf(bubble.copy(alpha = 0f), bubble), size.width - inset, size.width),
        Offset(size.width - inset, 0f),
        Size(inset, size.height),
      )
    },
  ) {
    val first = (top - 1).coerceAtLeast(0)
    val last = (top + slots).coerceAtMost(prepared.rows.lastIndex)
    for (index in first..last) {
      key(script, index) {
        val row = prepared.rows[index]
        val weight = ((index - top + 1) / 2f).coerceIn(0f, 1f)
        PillLyricRow(
          row,
          state,
          slots,
          metrics,
          ink,
          appRtl,
          live = !row.row.dots && row.row.ownerMs == script.rows[top].ownerMs,
          position = { index - lead.value - (trail.value - lead.value) * weight },
          waiting = index > top && row.row.ownerMs != script.rows[top].ownerMs,
          host = host,
          reduced = reduced,
          generation = script.generation,
        )
      }
    }
  }
}

@Composable
private fun PillLyricRow(
  prepared: PreparedRow,
  state: FloatingPillState,
  slots: Int,
  metrics: FloatingPillMetrics,
  ink: Color,
  appRtl: Boolean,
  live: Boolean,
  position: () -> Float,
  waiting: Boolean,
  host: FloatingPillHost,
  reduced: Boolean,
  generation: Long,
) {
  val row = prepared.row
  val layout = prepared.layout
  val paused by remember(state) { derivedStateOf { state.model.paused } }
  val seekTick by remember(state) { derivedStateOf { state.model.seekTick } }
  val offsetMs by remember(state) { derivedStateOf { state.model.offsetMs } }
  val audioDelayMs by remember(state) { derivedStateOf { state.model.audioDelayMs } }
  val extrapolationFrozen by remember(state) { derivedStateOf { state.model.extrapolationFrozen } }
  val pausedPosition by remember(state) { derivedStateOf { state.model.positionMs.takeIf { state.model.paused } } }
  val canSeek by remember(state) { derivedStateOf { state.model.canSeek } }
  val density = LocalDensity.current
  val slotWidth = with(density) { (metrics.bubbleWidth - 28.dp).toPx() }
  val overflow = (layout.size.width - slotWidth).coerceAtLeast(0f)
  val drawnWidth =
    if (row.dots ||
      row.breakFrom != null
    ) {
      maxOf(with(density) { 28.dp.roundToPx() }, layout.size.width)
    } else {
      layout.size.width
    }
  val rtl = row.text.hasRtlDirection()
  val endAligned = row.line?.alignEnd == true
  val slide = remember(prepared) { mutableFloatStateOf(0f) }
  val head = remember(prepared) { mutableFloatStateOf(0f) }
  val showsDots by remember(prepared, state) {
    derivedStateOf {
      row.dots ||
        row.breakFrom?.let {
          io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.lyricsPositionMs(
            state.model.positionMs,
            state.model.offsetMs,
            state.model.audioDelayMs,
          ) >= it
        } == true
    }
  }
  val swept = live && prepared.spans.isNotEmpty() && !showsDots
  val dots =
    animateFloatAsState(if (showsDots) 1f else 0f, if (reduced) snap() else tween(320), label = "floatingBreakDots")
  val scale =
    animateFloatAsState(
      if (waiting && !row.small) 0.84f else 1f,
      if (reduced) snap() else spring(dampingRatio = 0.8f, stiffness = 280f),
      label = "floatingNextLine",
    )
  val wait =
    animateFloatAsState(if (waiting) 1f else 0f, if (reduced) snap() else tween(300), label = "floatingLineInk")
  val textStart = {
    val available = slotWidth - drawnWidth
    if (overflow > 0) {
      if (rtl) available + slide.floatValue else -slide.floatValue
    } else if (endAligned != appRtl) {
      available
    } else {
      0f
    }
  }
  LaunchedEffect(
    prepared,
    paused,
    pausedPosition,
    seekTick,
    offsetMs,
    audioDelayMs,
    extrapolationFrozen,
    swept,
    reduced,
  ) {
    var previousFrame = 0L
    do {
      val moving =
        withFrameNanos { now ->
          val model = state.model
          // Buffering/seeking keep `pause` false; freeze extrapolation
          // there instead of sweeping ahead of the heard audio. The
          // 250 ms cap is wall time, already scaled by speed below.
          val elapsed =
            if (!model.paused && !model.extrapolationFrozen && model.canControl && model.positionUpdatedAt > 0) {
              ((SystemClock.uptimeMillis() - model.positionUpdatedAt).coerceIn(0L, 250L) * model.speed).toLong()
            } else {
              0L
            }
          val time =
            io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.lyricsPositionMs(
              model.positionMs + elapsed,
              model.offsetMs,
              model.audioDelayMs,
            )
          head.floatValue = if (swept) lyricCharacterPosition(row.text.length, prepared.spans, time) else 0f
          val dt = if (previousFrame == 0L) 0.016f else ((now - previousFrame) / 1_000_000_000f).coerceIn(0f, 0.064f)
          previousFrame = now
          val x = lyricSweepX(layout, head.floatValue, rtl)
          val read = if (rtl) layout.size.width - x else x
          val target = if (swept) (read - slotWidth * 0.62f).coerceIn(0f, overflow) else 0f
          slide.floatValue =
            if (reduced) target else slide.floatValue + (target - slide.floatValue) * (1f - exp(-dt / 0.28f))
          !reduced && (abs(target - slide.floatValue) > 0.5f || (swept && !model.paused && time < row.endMs))
        }
    } while (moving)
  }
  val seekLabel = stringResource(R.string.pref_player_seeking_title)
  Box(
    Modifier
      .graphicsLayer {
        val pos = position()
        translationX = 14.dp.toPx() + textStart()
        val pitch = metrics.rowPitch.toPx()
        val top = (metrics.baseHeight.toPx() - pitch * 2) / 2
        translationY = top + (pos + 0.5f) * pitch - layout.size.height / 2
        alpha =
          when {
            pos < 0f -> (1f + pos / 0.7f).coerceIn(0f, 1f)
            pos > slots - 1 -> (1f - (pos - slots + 1) / 0.7f).coerceIn(0f, 1f)
            else -> 1f
          }
        scaleX = scale.value
        scaleY = scale.value
        transformOrigin = TransformOrigin(if (rtl || (endAligned != appRtl)) 1f else 0f, 0.5f)
        compositingStrategy = CompositingStrategy.ModulateAlpha
      }.layout { measurable, constraints ->
        val child =
          measurable.measure(
            Constraints.fixed(drawnWidth.coerceAtLeast(1), layout.size.height.coerceAtLeast(1)),
          )
        layout(
          minOf(child.width, constraints.maxWidth),
          minOf(child.height, constraints.maxHeight),
        ) { child.place(0, 0) }
      }.semantics {
        contentDescription = row.text
        if (row.line != null && canSeek && !showsDots) {
          onClick(seekLabel) {
            host.seekTo(
              io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.mediaPositionForLyricsMs(
                row.line.time.toLong(),
                state.model.offsetMs,
                state.model.audioDelayMs,
              ),
              generation,
            )
            true
          }
        }
      }.drawWithContent {
        if (dots.value > 0f) {
          val time =
            io.github.abhimanyuraj8252.ondalira.utils.media.LyricsUtils.lyricsPositionMs(
              state.model.positionMs,
              state.model.offsetMs,
              state.model.audioDelayMs,
            )
          val start = row.breakFrom ?: row.startMs
          val end = row.breakTo ?: row.endMs
          val amount = (((time - start).toFloat() / (end - start).coerceAtLeast(1)) * 3 + 1).coerceIn(1f, 3f)
          val radius = 3.dp.toPx()
          val x = (if (endAligned != appRtl) slotWidth - 28.dp.toPx() else 0f) - textStart()
          for (index in 0..2) {
            drawCircle(
              lerp(ink.copy(alpha = 0.52f), ink, (amount - index).coerceIn(0f, 1f)),
              radius,
              Offset(x + radius + index * 11.dp.toPx(), size.height / 2),
              alpha = dots.value,
            )
          }
        }
        if (row.dots || dots.value >= 0.999f) return@drawWithContent
        if (swept) {
          drawLyricFill(layout, head.floatValue, rtl, ink, ink.copy(alpha = 0.52f))
        } else {
          val active = ink.copy(alpha = if (row.small) 0.74f else 1f)
          drawText(layout, color = lerp(active, ink.copy(alpha = 0.52f), wait.value), alpha = 1f - dots.value)
        }
      },
  )
}
