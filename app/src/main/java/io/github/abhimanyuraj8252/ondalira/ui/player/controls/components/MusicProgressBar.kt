/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.MusicProgressStyle
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.visualizer.AudioFeatures
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAccentGradient
import `is`.xyz.mpv.Utils
import kotlin.math.abs
import kotlin.math.sin

/**
 * Premium music progress bar: eighteen selectable styles, each with its own
 * silhouette (clean line, comet, equalizer blocks, vinyl disc, filled liquid
 * wave, diamond chain, dot matrix, neon tube, twisting ribbon, flames,
 * crystal shards, heartbeat trace, braided rope, piano keys, mountain ridge,
 * constellation, film strip, metro line) — never thickness variants of one
 * line. Clean Line is the one deliberately simple style. One
 * shared seek/scrub gesture layer, zero continuous animation. A style redraws
 * only when the
 * playback position (or the scrubbing finger) moves, so it stays smooth on
 * low-end phones; glow is faked with layered alpha strokes, never blur.
 *
 * Colours follow the picked accent gradient when one is set, otherwise the
 * theme primary/secondary/tertiary — solid and glass, light and dark.
 */
private val ProgressInset = 12.dp

internal data class ProgressColors(
  val stops: List<Color>,
  val unplayed: Color,
  val onAccent: Color,
) {
  val start: Color get() = stops.first()
  val end: Color get() = stops.last()
  val mid: Color get() = stops[stops.size / 2]
}

@Composable
private fun rememberProgressColors(): ProgressColors {
  val scheme = MaterialTheme.colorScheme
  val accentGradient = LocalAccentGradient.current
  return remember(scheme, accentGradient) {
    val stops =
      accentGradient?.stops?.takeIf { it.size >= 2 }
        ?: listOf(scheme.primary, scheme.secondary, scheme.tertiary)
    ProgressColors(
      stops = stops,
      unplayed = scheme.onSurfaceVariant.copy(alpha = 0.26f),
      onAccent = accentGradient?.onColor ?: scheme.onPrimary,
    )
  }
}

@Composable
fun MusicProgressBar(
  style: MusicProgressStyle,
  positionSeconds: Float,
  durationSeconds: Float,
  remainingSeconds: Float,
  trackSeed: Int,
  isPlaying: Boolean,
  invertDuration: Boolean,
  onToggleInvertDuration: () -> Unit,
  onScrub: (Float) -> Unit,
  onSeekFinished: (Float) -> Unit,
  modifier: Modifier = Modifier,
  waveFeatures: AudioFeatures? = null,
  timeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val safeDuration = durationSeconds.coerceAtLeast(1f)
  var isDragging by remember { mutableStateOf(false) }
  var dragSeconds by remember { mutableFloatStateOf(positionSeconds) }
  val haptics = LocalHapticFeedback.current
  val colors = rememberProgressColors()

  val shownPosition = (if (isDragging) dragSeconds else positionSeconds).coerceIn(0f, safeDuration)
  val shownRemaining =
    if (isDragging) {
      (safeDuration - shownPosition).coerceAtLeast(0f)
    } else {
      remainingSeconds.coerceAtLeast(0f)
    }
  val progress = (shownPosition / safeDuration).coerceIn(0f, 1f)

  // Only Equalizer Blocks needs a silhouette; it is computed once per track.
  val barAmplitudes =
    remember(trackSeed, style) {
      if (style != MusicProgressStyle.NeonPulse) {
        FloatArray(0)
      } else {
        val count = 44
        FloatArray(count) { i ->
          val x = i.toFloat() / count
          val macro = 0.38f + 0.32f * abs(sin(x * 9.5f + (trackSeed % 17) * 0.31f))
          val detail = 0.22f * abs(sin(i * 1.43f + (trackSeed % 31) * 0.19f))
          (macro + detail).coerceIn(0.2f, 1f)
        }
      }
    }
  val liveEnergy =
    if (isPlaying && waveFeatures != null && style == MusicProgressStyle.NeonPulse) {
      (0.8f + 0.3f * waveFeatures.bass).coerceIn(0.7f, 1.1f)
    } else {
      1f
    }
  val styleName = stringResource(style.title)

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Canvas(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(42.dp)
          .semantics {
            contentDescription = styleName
            progressBarRangeInfo = ProgressBarRangeInfo(progress, 0f..1f)
          }
          .pointerInput(safeDuration) {
            val insetPx = ProgressInset.toPx()
            fun secondsAt(x: Float): Float {
              val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
              return ((x - insetPx) / usable).coerceIn(0f, 1f) * safeDuration
            }
            detectTapGestures { offset ->
              val target = secondsAt(offset.x)
              dragSeconds = target
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              onSeekFinished(target)
            }
          }
          .pointerInput(safeDuration) {
            val insetPx = ProgressInset.toPx()
            fun secondsAt(x: Float): Float {
              val usable = (size.width - insetPx * 2f).coerceAtLeast(1f)
              return ((x - insetPx) / usable).coerceIn(0f, 1f) * safeDuration
            }
            detectHorizontalDragGestures(
              onDragStart = { offset ->
                isDragging = true
                dragSeconds = secondsAt(offset.x)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onScrub(dragSeconds)
              },
              onDragEnd = {
                isDragging = false
                onSeekFinished(dragSeconds)
              },
              onDragCancel = { isDragging = false },
              onHorizontalDrag = { change, _ ->
                change.consume()
                dragSeconds = secondsAt(change.position.x)
                onScrub(dragSeconds)
              },
            )
          },
    ) {
      drawMusicProgress(
        style = style,
        progress = progress,
        colors = colors,
        barAmplitudes = barAmplitudes,
        liveEnergy = liveEnergy,
        isDragging = isDragging,
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = Utils.prettyTime(shownPosition.toInt()),
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Medium,
        color = timeColor,
        maxLines = 1,
      )
      Text(
        text =
          if (invertDuration) {
            "-${Utils.prettyTime(shownRemaining.toInt())}"
          } else {
            Utils.prettyTime(safeDuration.toInt())
          },
        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
        fontWeight = FontWeight.Medium,
        color = timeColor,
        maxLines = 1,
        modifier = Modifier.clickable(onClick = onToggleInvertDuration),
      )
    }
  }
}

/**
 * Style picker opened from the music player's three-dot menu. Every row shows
 * a real preview drawn by the same code as the player bar, and the sheet
 * stays open on selection so styles can be compared tap by tap — the bar
 * behind it updates live. Dismiss by drag, scrim tap or Back.
 */
@Composable
fun MusicProgressStyleSheet(
  selectedStyle: MusicProgressStyle,
  onSelectStyle: (MusicProgressStyle) -> Unit,
  onDismissRequest: () -> Unit,
) {
  val colors = rememberProgressColors()
  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.music_progress_style_title),
    subtitle = stringResource(R.string.music_progress_style_subtitle),
    scrimAlpha = 0.35f,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 16.dp, vertical = 4.dp)
          .heightIn(max = 560.dp)
          .verticalScroll(rememberScrollState()),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      MusicProgressStyle.entries.forEach { style ->
        val selected = style == selectedStyle
        val shape = RoundedCornerShape(18.dp)
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(shape)
              .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
              .border(
                width = if (selected) 2.dp else 1.dp,
                color =
                  if (selected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                  },
                shape = shape,
              )
              .clickable { onSelectStyle(style) }
              .semantics { this.selected = selected }
              .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(style.title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = stringResource(style.summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (selected) {
              Spacer(Modifier.width(8.dp))
              Icon(
                imageVector = Icons.RoundedFilled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
          Canvas(
            modifier =
              Modifier
                .fillMaxWidth()
                .height(36.dp),
          ) {
            drawMusicProgress(
              style = style,
              progress = 0.62f,
              colors = colors,
              barAmplitudes = PreviewAmplitudes,
              liveEnergy = 1f,
              isDragging = false,
            )
          }
        }
      }
      Spacer(Modifier.height(6.dp))
    }
  }
}

private val PreviewAmplitudes =
  FloatArray(44) { i ->
    val x = i.toFloat() / 44f
    (0.42f + 0.34f * abs(sin(x * 9.5f + 0.6f)) + 0.2f * abs(sin(i * 1.43f))).coerceIn(0.2f, 1f)
  }

private fun DrawScope.drawMusicProgress(
  style: MusicProgressStyle,
  progress: Float,
  colors: ProgressColors,
  barAmplitudes: FloatArray,
  liveEnergy: Float,
  isDragging: Boolean,
) {
  val inset = ProgressInset.toPx()
  val left = inset
  val right = (size.width - inset).coerceAtLeast(left + 1f)
  val width = right - left
  val centerY = size.height / 2f
  val headX = left + width * progress
  val headScale = if (isDragging) 1.35f else 1f
  val gradient = Brush.horizontalGradient(colors.stops, startX = left, endX = right)

  fun line(fromX: Float, toX: Float, heightDp: Float, color: Color, y: Float = centerY) {
    if (toX <= fromX) return
    drawLine(
      color = color,
      start = Offset(fromX, y),
      end = Offset(toX, y),
      strokeWidth = heightDp.dp.toPx(),
      cap = StrokeCap.Round,
    )
  }

  fun glowOrb(x: Float, y: Float, radiusDp: Float, color: Color = colors.end) {
    val r = radiusDp.dp.toPx() * headScale
    drawCircle(color = color.copy(alpha = 0.20f), radius = r * 2.2f, center = Offset(x, y))
    drawCircle(color = color.copy(alpha = 0.35f), radius = r * 1.5f, center = Offset(x, y))
    drawCircle(color = color, radius = r, center = Offset(x, y))
    drawCircle(color = Color.White.copy(alpha = 0.9f), radius = r * 0.36f, center = Offset(x - r * 0.25f, y - r * 0.25f))
  }

  fun diamond(cx: Float, cy: Float, halfW: Float, halfH: Float): Path =
    Path().apply {
      moveTo(cx, cy - halfH)
      lineTo(cx + halfW, cy)
      lineTo(cx, cy + halfH)
      lineTo(cx - halfW, cy)
      close()
    }

  // Enum slot names are the stored preference keys; the 2027 set below replaces
  // every old look outright (see MusicProgressStyle): each style has its own
  // silhouette, not a thickness variant of a line.
  when (style) {
    // Comet Trail: dotted star-field ahead, tapered blazing tail behind a sparkle head.
    MusicProgressStyle.AuroraRibbon -> {
      val dots = 30
      for (i in 0 until dots) {
        val fraction = i.toFloat() / (dots - 1)
        val x = left + width * fraction
        if (x <= headX) continue
        val twinkle = 0.5f + 0.5f * abs(sin(i * 2.39f))
        drawCircle(
          color = colors.unplayed,
          radius = (1.1f + 1.3f * twinkle).dp.toPx(),
          center = Offset(x, centerY + sin(i * 1.71f) * 5.dp.toPx()),
        )
      }
      val tailSteps = 30
      val tailLength = width * 0.46f
      for (i in 0 until tailSteps) {
        val from = headX - tailLength * (i + 1) / tailSteps
        val to = headX - tailLength * i / tailSteps
        if (to <= left) break
        val strength = 1f - i.toFloat() / tailSteps
        val wobble = sin(strength * 9f) * 2.2.dp.toPx() * (1f - strength)
        line(
          from.coerceAtLeast(left),
          to,
          1.2f + 8f * strength * strength,
          lerp(colors.start, colors.end, strength).copy(alpha = 0.10f + 0.90f * strength),
          y = centerY + wobble,
        )
        if (i % 4 == 0 && from > left) {
          drawCircle(
            color = Color.White.copy(alpha = 0.55f * strength),
            radius = 1.3.dp.toPx(),
            center = Offset(from, centerY - (4f + 7f * (1f - strength)).dp.toPx() * sin(i * 1.3f)),
          )
        }
      }
      if (headX - tailLength > left) {
        line(left, headX - tailLength, 2f, colors.start.copy(alpha = 0.5f))
      }
      val s = 10.dp.toPx() * headScale
      val sparkle =
        Path().apply {
          moveTo(headX, centerY - s)
          quadraticTo(headX, centerY, headX + s, centerY)
          quadraticTo(headX, centerY, headX, centerY + s)
          quadraticTo(headX, centerY, headX - s, centerY)
          quadraticTo(headX, centerY, headX, centerY - s)
          close()
        }
      drawCircle(color = colors.end.copy(alpha = 0.30f), radius = s * 1.3f, center = Offset(headX, centerY))
      drawPath(sparkle, color = colors.end)
      drawCircle(color = Color.White, radius = 2.6.dp.toPx(), center = Offset(headX, centerY))
    }

    // Equalizer Blocks: chunky studio-EQ columns of song-shaped heights, lit behind
    // the head, dark ahead, with a bright cap on the column under the finger.
    MusicProgressStyle.NeonPulse -> {
      val amplitudes = if (barAmplitudes.isEmpty()) PreviewAmplitudes else barAmplitudes
      val count = amplitudes.size
      val slotW = width / count
      val barW = (slotW * 0.72f).coerceIn(3.dp.toPx(), 7.dp.toPx())
      val maxH = size.height * 0.92f
      val minH = 6.dp.toPx()
      val playedCols = progress * count
      for (i in 0 until count) {
        val x = left + i * slotW + (slotW - barW) / 2f
        val distToHead = abs(i - playedCols)
        val headBoost = if (distToHead < 2.2f) (1f - distToHead / 2.2f) * 0.22f else 0f
        val amp = (amplitudes[i] * liveEnergy + headBoost).coerceIn(0.16f, 1f)
        val h = (minH + (maxH - minH) * amp).coerceAtMost(size.height)
        val lit = i <= playedCols.toInt()
        val base = if (lit) lerp(colors.start, colors.end, i.toFloat() / (count - 1)) else colors.unplayed
        // Stacked block segments with dark seams, like a real LED equalizer.
        val blocks = 5
        val blockH = h / blocks
        for (b in 0 until blocks) {
          val by = centerY + h / 2f - (b + 1) * blockH
          val shade =
            if (lit) {
              lerp(base, Color.White, b.toFloat() / blocks * 0.35f)
            } else {
              base.copy(alpha = 0.55f + 0.09f * b)
            }
          drawRoundRect(
            color = shade,
            topLeft = Offset(x, by + 0.7.dp.toPx()),
            size = Size(barW, (blockH - 1.4.dp.toPx()).coerceAtLeast(1f)),
            cornerRadius = CornerRadius(1.2.dp.toPx(), 1.2.dp.toPx()),
          )
        }
        if (lit && distToHead < 1f) {
          drawCircle(
            color = Color.White.copy(alpha = 0.85f),
            radius = 2.dp.toPx() * headScale,
            center = Offset(x + barW / 2f, centerY - h / 2f - 2.dp.toPx()),
          )
        }
      }
    }

    // Vinyl Groove: parallel groove lines, played stretch bright, a real disc
    // (rings + label + spindle hole) rolling as the thumb.
    MusicProgressStyle.LiquidGlass -> {
      for (g in -2..2) {
        val y = centerY + g * 4.5.dp.toPx()
        line(left, right, 1.3f, colors.unplayed.copy(alpha = 0.75f), y = y)
        if (g == 0) {
          line(left, headX, 2.6f, colors.mid, y = y)
        } else {
          line(left, headX, 1.3f, colors.start.copy(alpha = 0.55f), y = y)
        }
      }
      val discR = 13.dp.toPx() * headScale
      val disc = Offset(headX, centerY)
      drawCircle(color = Color(0xFF141318), radius = discR, center = disc)
      for (ring in 1..3) {
        drawCircle(
          color = Color.White.copy(alpha = 0.16f),
          radius = discR * (0.55f + 0.14f * ring),
          center = disc,
          style = Stroke(width = 1.dp.toPx()),
        )
      }
      // Light catching one groove arc, rotating with progress like a spinning record.
      drawArc(
        color = colors.end.copy(alpha = 0.8f),
        startAngle = progress * 720f,
        sweepAngle = 70f,
        useCenter = false,
        topLeft = Offset(headX - discR * 0.82f, centerY - discR * 0.82f),
        size = Size(discR * 1.64f, discR * 1.64f),
        style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round),
      )
      drawCircle(brush = gradient, radius = discR * 0.42f, center = disc)
      drawCircle(color = Color.White, radius = discR * 0.13f, center = disc)
      drawCircle(
        color = colors.end.copy(alpha = 0.35f),
        radius = discR,
        center = disc,
        style = Stroke(width = 1.4.dp.toPx()),
      )
    }

    // Liquid Wave: a filled body of liquid under a bright surface line, bubbles
    // rising inside the played stretch, foam crest at the head.
    MusicProgressStyle.VelvetWave -> {
      val bottom = centerY + 13.dp.toPx()
      fun surfaceY(x: Float): Float {
        val fraction = ((x - left) / width).coerceIn(0f, 1f)
        val taper = sin(fraction * Math.PI.toFloat()).coerceIn(0f, 1f)
        return centerY - 4.dp.toPx() +
          sin((x - left) / 34.dp.toPx() * 2f * Math.PI.toFloat()) * 5.5.dp.toPx() * (0.35f + 0.65f * taper)
      }
      // Empty vessel outline ahead.
      val vessel = Path()
      vessel.moveTo(left, surfaceY(left))
      var vx = left
      while (vx < right) {
        vx = (vx + 4.dp.toPx()).coerceAtMost(right)
        vessel.lineTo(vx, surfaceY(vx))
      }
      vessel.lineTo(right, bottom)
      vessel.lineTo(left, bottom)
      vessel.close()
      drawPath(vessel, color = colors.unplayed.copy(alpha = 0.30f))
      // Filled liquid behind the head.
      if (headX > left) {
        val liquid = Path()
        liquid.moveTo(left, surfaceY(left))
        var x = left
        while (x < headX) {
          x = (x + 3.dp.toPx()).coerceAtMost(headX)
          liquid.lineTo(x, surfaceY(x))
        }
        liquid.lineTo(headX, bottom)
        liquid.lineTo(left, bottom)
        liquid.close()
        drawPath(
          liquid,
          brush =
            Brush.verticalGradient(
              colors = listOf(lerp(colors.mid, Color.White, 0.30f), colors.start),
              startY = centerY - 10.dp.toPx(),
              endY = bottom,
            ),
        )
        // Bubbles inside the liquid, seeded by position so they never jump.
        val bubbles = 16
        for (i in 0 until bubbles) {
          val fraction = (i * 0.618f) % 1f
          val bx = left + width * fraction
          if (bx > headX - 4.dp.toPx()) continue
          val by = bottom - ((i * 37) % 10) / 10f * 12.dp.toPx() - 2.dp.toPx()
          drawCircle(
            color = Color.White.copy(alpha = 0.35f),
            radius = (1f + (i % 3) * 0.7f).dp.toPx(),
            center = Offset(bx, by),
          )
        }
        // Bright surface line + foam crest at the head.
        val surface = Path()
        surface.moveTo(left, surfaceY(left))
        var sx = left
        while (sx < headX) {
          sx = (sx + 3.dp.toPx()).coerceAtMost(headX)
          surface.lineTo(sx, surfaceY(sx))
        }
        drawPath(surface, color = lerp(colors.end, Color.White, 0.45f), style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round))
      }
      val headY = surfaceY(headX)
      for (foam in 0..2) {
        drawCircle(
          color = Color.White.copy(alpha = 0.85f - foam * 0.22f),
          radius = (3.4f - foam * 0.8f).dp.toPx() * headScale,
          center = Offset(headX - foam * 5.dp.toPx(), headY - foam * 1.5.dp.toPx()),
        )
      }
    }

    // Diamond Chain: linked faceted diamonds, each flaring as progress reaches it.
    MusicProgressStyle.CrystalSegments -> {
      val count = 16
      val slotW = width / count
      line(left, right, 1.6f, colors.unplayed)
      line(left, headX, 1.6f, colors.mid.copy(alpha = 0.7f))
      for (i in 0 until count) {
        val fraction = (i + 0.5f) / count
        val cx = left + width * fraction
        val lit = fraction <= progress
        val nearHead = (1f - abs(fraction - progress) * 7f).coerceIn(0f, 1f)
        val halfW = slotW * 0.40f * (1f + 0.25f * nearHead * headScale)
        val halfH = (9f + 4f * nearHead).dp.toPx()
        val gem = diamond(cx, centerY, halfW, halfH)
        if (lit) {
          drawPath(gem, brush = Brush.verticalGradient(listOf(lerp(colors.end, Color.White, 0.45f), colors.start), centerY - halfH, centerY + halfH))
          // Facet split: bright top triangle, deep bottom triangle.
          val topFacet =
            Path().apply {
              moveTo(cx, centerY - halfH)
              lineTo(cx + halfW, centerY)
              lineTo(cx - halfW, centerY)
              close()
            }
          drawPath(topFacet, color = Color.White.copy(alpha = 0.30f + 0.35f * nearHead))
          drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 1.6.dp.toPx(), center = Offset(cx, centerY - halfH * 0.35f))
        } else {
          drawPath(gem, color = colors.unplayed.copy(alpha = 0.65f))
          drawPath(gem, color = colors.unplayed, style = Stroke(1.1.dp.toPx()))
        }
      }
    }

    // Dot Matrix: three LED rows; each column lights bottom-to-top as it fills.
    MusicProgressStyle.PearlDots -> {
      val cols = 36
      val rows = 3
      val rowGap = 9.dp.toPx()
      for (i in 0 until cols) {
        val fraction = i.toFloat() / (cols - 1)
        val x = left + width * fraction
        val columnFill = ((progress - fraction) * cols).coerceIn(0f, 1f)
        val waveHeight = 0.45f + 0.55f * abs(sin(i * 0.85f))
        for (row in 0 until rows) {
          val y = centerY + (row - 1) * rowGap
          val rowLevel = 1f - row / rows.toFloat() // bottom row lights first
          val lit = columnFill > 0f && waveHeight >= rowLevel - 0.34f
          val nearHead = (1f - abs(fraction - progress) * 10f).coerceIn(0f, 1f)
          val r = (2.5f + 1.6f * nearHead * headScale).dp.toPx()
          if (lit) {
            val color = lerp(colors.start, colors.end, fraction)
            drawCircle(color = color.copy(alpha = 0.25f), radius = r * 1.8f, center = Offset(x, y))
            drawCircle(color = color, radius = r, center = Offset(x, y))
            drawCircle(color = Color.White.copy(alpha = 0.55f), radius = r * 0.32f, center = Offset(x - r * 0.3f, y - r * 0.3f))
          } else {
            drawCircle(color = colors.unplayed.copy(alpha = 0.8f), radius = 2.2.dp.toPx(), center = Offset(x, y))
          }
        }
      }
    }

    // Neon Tube: a glass tube with end caps; inside, a neon filament glows
    // behind the head and sits dark ahead of it.
    MusicProgressStyle.GoldenThread -> {
      val tubeH = 17.dp.toPx()
      val tubeTop = centerY - tubeH / 2f
      drawRoundRect(
        color = colors.unplayed.copy(alpha = 0.35f),
        topLeft = Offset(left, tubeTop),
        size = Size(width, tubeH),
        cornerRadius = CornerRadius(tubeH / 2f, tubeH / 2f),
      )
      // Dark filament ahead.
      line(headX, right - 6.dp.toPx(), 2.4f, colors.unplayed)
      // Glowing filament behind: bloom layers + white-hot core.
      line(left + 6.dp.toPx(), headX, 9f, colors.mid.copy(alpha = 0.22f))
      line(left + 6.dp.toPx(), headX, 5f, colors.end.copy(alpha = 0.55f))
      line(left + 6.dp.toPx(), headX, 2.4f, lerp(colors.end, Color.White, 0.55f))
      // Glass reflection along the top of the tube.
      line(left + 10.dp.toPx(), right - 10.dp.toPx(), 1.8f, Color.White.copy(alpha = 0.40f), y = tubeTop + 3.2.dp.toPx())
      drawRoundRect(
        color = Color.White.copy(alpha = 0.30f),
        topLeft = Offset(left, tubeTop),
        size = Size(width, tubeH),
        cornerRadius = CornerRadius(tubeH / 2f, tubeH / 2f),
        style = Stroke(width = 1.1.dp.toPx()),
      )
      // Metal end caps.
      for (capX in listOf(left, right)) {
        drawRoundRect(
          brush = Brush.verticalGradient(listOf(Color(0xFFB9BDC7), Color(0xFF5A5E68)), tubeTop - 2.dp.toPx(), tubeTop + tubeH + 2.dp.toPx()),
          topLeft = Offset(capX - 3.5.dp.toPx(), tubeTop - 2.dp.toPx()),
          size = Size(7.dp.toPx(), tubeH + 4.dp.toPx()),
          cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
        )
      }
      glowOrb(headX, centerY, 4.2f)
    }

    // Ribbon Gradient: a twisting ribbon — two sine edges, filled, with fold
    // shading where the ribbon turns; flat grey ahead of the head.
    MusicProgressStyle.MirrorBars -> {
      fun ribbonPath(fromX: Float, toX: Float): Path {
        val path = Path()
        val steps = 48
        for (s in 0..steps) {
          val x = fromX + (toX - fromX) * s / steps
          val twist = sin((x - left) / width * Math.PI.toFloat() * 5f)
          val half = (2.5f + 7.5f * abs(twist)).dp.toPx()
          val y = centerY - half + twist * 2.dp.toPx()
          if (s == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        for (s in steps downTo 0) {
          val x = fromX + (toX - fromX) * s / steps
          val twist = sin((x - left) / width * Math.PI.toFloat() * 5f)
          val half = (2.5f + 7.5f * abs(twist)).dp.toPx()
          path.lineTo(x, centerY + half + twist * 2.dp.toPx())
        }
        path.close()
        return path
      }
      drawPath(ribbonPath(left, right), color = colors.unplayed.copy(alpha = 0.55f))
      if (headX > left) {
        drawPath(ribbonPath(left, headX), brush = gradient)
        // Fold shading: darker bands where the twist crosses zero.
        for (fold in 0..4) {
          val fx = left + width * fold / 5f
          if (fx > headX) break
          line(fx, fx + 3.dp.toPx(), 13f, Color.Black.copy(alpha = 0.18f))
        }
        // Silk highlight down the middle of the played ribbon.
        val highlight = Path()
        val steps = 40
        for (s in 0..steps) {
          val x = left + (headX - left) * s / steps
          val twist = sin((x - left) / width * Math.PI.toFloat() * 5f)
          val y = centerY + twist * 2.dp.toPx() - 2.dp.toPx()
          if (s == 0) highlight.moveTo(x, y) else highlight.lineTo(x, y)
        }
        drawPath(highlight, color = Color.White.copy(alpha = 0.45f), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
      }
      glowOrb(headX, centerY, 5.5f)
    }

    // Flame Ember: fire tongues licking up from the played stretch, embers
    // drifting ahead of the blaze, ash-grey track beyond.
    MusicProgressStyle.CometTrail -> {
      val flameOrange = lerp(colors.end, Color(0xFFFF7A1A), 0.55f)
      val flameGold = lerp(colors.mid, Color(0xFFFFC53D), 0.6f)
      line(left, right, 3f, colors.unplayed)
      if (headX > left) {
        line(left, headX, 5f, flameOrange.copy(alpha = 0.35f))
        val tongues = 26
        for (i in 0 until tongues) {
          val fraction = i.toFloat() / tongues
          val x = left + width * fraction
          if (x > headX) break
          val heat = (fraction / progress.coerceAtLeast(0.01f)).coerceIn(0f, 1f)
          val tongueH = (7f + 11f * heat * abs(sin(i * 1.93f))).dp.toPx()
          val tongueW = width / tongues * 0.62f
          val lean = 3.dp.toPx() * heat
          val flame =
            Path().apply {
              moveTo(x - tongueW / 2f, centerY + 2.dp.toPx())
              quadraticTo(x - tongueW * 0.2f, centerY - tongueH * 0.55f, x + lean, centerY - tongueH)
              quadraticTo(x + tongueW * 0.35f, centerY - tongueH * 0.5f, x + tongueW / 2f, centerY + 2.dp.toPx())
              close()
            }
          drawPath(flame, brush = Brush.verticalGradient(listOf(flameGold, flameOrange), centerY - tongueH, centerY))
          val inner =
            Path().apply {
              moveTo(x - tongueW * 0.22f, centerY + 2.dp.toPx())
              quadraticTo(x, centerY - tongueH * 0.4f, x + lean * 0.7f, centerY - tongueH * 0.62f)
              quadraticTo(x + tongueW * 0.2f, centerY - tongueH * 0.35f, x + tongueW * 0.22f, centerY + 2.dp.toPx())
              close()
            }
          drawPath(inner, color = Color(0xFFFFF3C4).copy(alpha = 0.85f))
        }
        // Embers thrown ahead of the fire front.
        for (i in 0 until 12) {
          val ex = headX + ((i * 53) % 40) / 40f * width * 0.16f
          if (ex > right) continue
          val ey = centerY - ((i * 29) % 14).dp.toPx()
          drawCircle(color = flameGold.copy(alpha = 0.75f), radius = (1f + (i % 3) * 0.6f).dp.toPx(), center = Offset(ex, ey))
        }
      }
      glowOrb(headX, centerY, 5f, color = flameOrange)
    }

    // Crystal Shards: jagged angular shards of uneven height rising from a
    // baseline, faceted light/dark halves, lit behind the head.
    MusicProgressStyle.OrbitRings -> {
      val baseY = centerY + 12.dp.toPx()
      line(left, right, 2f, colors.unplayed, y = baseY)
      val shards = 22
      val slotW = width / shards
      for (i in 0 until shards) {
        val fraction = (i + 0.5f) / shards
        val cx = left + width * fraction
        val shardH = (10f + 20f * abs(sin(i * 2.17f + 0.6f))).dp.toPx()
        val halfW = slotW * 0.46f
        val lean = (sin(i * 1.31f) * 3).dp.toPx()
        val lit = fraction <= progress
        val base = if (lit) lerp(colors.start, colors.end, fraction) else colors.unplayed
        val leftFacet =
          Path().apply {
            moveTo(cx - halfW, baseY)
            lineTo(cx + lean, baseY - shardH)
            lineTo(cx, baseY)
            close()
          }
        val rightFacet =
          Path().apply {
            moveTo(cx, baseY)
            lineTo(cx + lean, baseY - shardH)
            lineTo(cx + halfW, baseY)
            close()
          }
        drawPath(leftFacet, color = if (lit) lerp(base, Color.White, 0.38f) else base.copy(alpha = 0.55f))
        drawPath(rightFacet, color = if (lit) lerp(base, Color.Black, 0.28f) else base.copy(alpha = 0.8f))
        if (lit && abs(fraction - progress) < 1f / shards) {
          drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 2.dp.toPx() * headScale, center = Offset(cx + lean, baseY - shardH))
        }
      }
      line(left, headX, 2.6f, colors.end, y = baseY)
    }

    // Heartbeat Pulse: a flat ECG trace that spikes at regular beats, glowing
    // behind the head, faint ahead, with a pulse ring on the head.
    MusicProgressStyle.SilkGradient -> {
      fun ecgY(x: Float): Float {
        val beatWidth = width / 6f
        val phaseInBeat = ((x - left) % beatWidth) / beatWidth
        val spike =
          when {
            phaseInBeat < 0.42f -> 0f
            phaseInBeat < 0.50f -> (phaseInBeat - 0.42f) / 0.08f * 0.35f
            phaseInBeat < 0.56f -> 0.35f - (phaseInBeat - 0.50f) / 0.06f * 1.35f
            phaseInBeat < 0.62f -> -1f + (phaseInBeat - 0.56f) / 0.06f * 1.45f
            phaseInBeat < 0.70f -> 0.45f - (phaseInBeat - 0.62f) / 0.08f * 0.45f
            else -> 0f
          }
        return centerY - spike * 13.dp.toPx()
      }
      fun ecgPath(fromX: Float, toX: Float): Path {
        val path = Path()
        val steps = 120
        for (s in 0..steps) {
          val x = fromX + (toX - fromX) * s / steps
          if (s == 0) path.moveTo(x, ecgY(x)) else path.lineTo(x, ecgY(x))
        }
        return path
      }
      drawPath(ecgPath(left, right), color = colors.unplayed, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
      if (headX > left) {
        drawPath(ecgPath(left, headX), color = colors.mid.copy(alpha = 0.28f), style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
        drawPath(ecgPath(left, headX), brush = gradient, style = Stroke(2.8.dp.toPx(), cap = StrokeCap.Round))
      }
      val headY = ecgY(headX)
      drawCircle(
        color = colors.end.copy(alpha = 0.45f),
        radius = 9.dp.toPx() * headScale,
        center = Offset(headX, headY),
        style = Stroke(1.6.dp.toPx()),
      )
      glowOrb(headX, headY, 4f)
    }

    // Braided Rope: two strands weaving over/under each other, crossing knots
    // shaded, a wrapped knot thumb at the head.
    MusicProgressStyle.MinimalLine -> {
      val amplitude = 7.dp.toPx()
      val wavelength = 30.dp.toPx()
      fun strandY(x: Float, phaseShift: Float): Float =
        centerY + sin((x - left) / wavelength * 2f * Math.PI.toFloat() + phaseShift) * amplitude
      fun strandPath(fromX: Float, toX: Float, phaseShift: Float): Path {
        val path = Path()
        val steps = 72
        for (s in 0..steps) {
          val x = fromX + (toX - fromX) * s / steps
          if (s == 0) path.moveTo(x, strandY(x, phaseShift)) else path.lineTo(x, strandY(x, phaseShift))
        }
        return path
      }
      // Unplayed braid in grey, both strands.
      drawPath(strandPath(left, right, 0f), color = colors.unplayed, style = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round))
      drawPath(strandPath(left, right, Math.PI.toFloat()), color = colors.unplayed.copy(alpha = 0.65f), style = Stroke(3.4.dp.toPx(), cap = StrokeCap.Round))
      if (headX > left) {
        drawPath(strandPath(left, headX, 0f), brush = gradient, style = Stroke(4.2.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
          strandPath(left, headX, Math.PI.toFloat()),
          brush = Brush.horizontalGradient(colors.stops.reversed(), left, right),
          style = Stroke(4.2.dp.toPx(), cap = StrokeCap.Round),
        )
        // Over-strand highlights at each crossing sell the weave.
        var crossX = left + wavelength / 4f
        while (crossX < headX) {
          drawCircle(color = Color.White.copy(alpha = 0.35f), radius = 2.dp.toPx(), center = Offset(crossX, centerY))
          crossX += wavelength / 2f
        }
      }
      // Knot thumb: two stacked loops.
      val knotR = 7.dp.toPx() * headScale
      drawCircle(color = colors.end, radius = knotR, center = Offset(headX, centerY), style = Stroke(3.4.dp.toPx()))
      drawCircle(color = colors.start, radius = knotR * 0.58f, center = Offset(headX, centerY), style = Stroke(3.dp.toPx()))
      drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(headX, centerY))
    }

    // Clean Line: the one simple style — a slim rounded track, gradient
    // played stretch, soft ringed thumb. Nothing else, on purpose.
    MusicProgressStyle.CleanLine -> {
      line(left, right, 4f, colors.unplayed)
      line(left, headX, 4f, colors.mid)
      if (headX > left) {
        drawLine(
          brush = gradient,
          start = Offset(left, centerY),
          end = Offset(headX, centerY),
          strokeWidth = 4.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
      val thumbR = 7.dp.toPx() * headScale
      if (isDragging) {
        drawCircle(color = colors.end.copy(alpha = 0.22f), radius = thumbR * 1.9f, center = Offset(headX, centerY))
      }
      drawCircle(color = Color.White, radius = thumbR, center = Offset(headX, centerY))
      drawCircle(brush = gradient, radius = thumbR * 0.68f, center = Offset(headX, centerY))
      drawCircle(
        color = colors.end.copy(alpha = 0.45f),
        radius = thumbR,
        center = Offset(headX, centerY),
        style = Stroke(width = 1.2.dp.toPx()),
      )
    }

    // Piano Keys: a grand-piano keyboard — white keys tinted by the gradient
    // as they are played, black keys in their real 2-3 grouping, the red felt
    // strip along the top filling with colour, the key under the head pressed.
    MusicProgressStyle.PianoKeys -> {
      val keys = 18
      val keyW = width / keys
      val top = centerY - 12.dp.toPx()
      val bottom = centerY + 14.dp.toPx()
      val feltH = 3.5.dp.toPx()
      // Felt strip + key bed shadow.
      drawRoundRect(
        color = colors.unplayed.copy(alpha = 0.8f),
        topLeft = Offset(left - 2.dp.toPx(), top - 1.dp.toPx()),
        size = Size(width + 4.dp.toPx(), bottom - top + 2.dp.toPx()),
        cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx()),
      )
      for (i in 0 until keys) {
        val fraction = (i + 0.5f) / keys
        val kx = left + i * keyW
        val played = fraction <= progress
        val pressed = abs(fraction - progress) < 0.5f / keys
        val keyTop = top + feltH + if (pressed) 1.6.dp.toPx() * headScale else 0f
        val tint = lerp(colors.start, colors.end, fraction)
        drawRoundRect(
          brush =
            Brush.verticalGradient(
              colors =
                if (played) {
                  listOf(lerp(tint, Color.White, 0.55f), lerp(tint, Color.White, 0.12f))
                } else {
                  listOf(Color.White.copy(alpha = 0.96f), Color.White.copy(alpha = 0.78f))
                },
              startY = keyTop,
              endY = bottom,
            ),
          topLeft = Offset(kx + 0.6.dp.toPx(), keyTop),
          size = Size(keyW - 1.2.dp.toPx(), bottom - keyTop),
          cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
        )
        if (pressed) {
          drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(kx + 0.6.dp.toPx(), keyTop),
            size = Size(keyW - 1.2.dp.toPx(), bottom - keyTop),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
            style = Stroke(width = 1.8.dp.toPx()),
          )
        }
      }
      // Black keys: groups of two and three, like a real octave.
      val blackH = (bottom - top - feltH) * 0.58f
      val blackW = keyW * 0.58f
      for (i in 0 until keys - 1) {
        if (i % 7 !in listOf(0, 1, 3, 4, 5)) continue
        val fraction = (i + 1f) / keys
        val played = fraction <= progress
        val tint = lerp(colors.start, colors.end, fraction)
        drawRoundRect(
          brush =
            Brush.verticalGradient(
              colors =
                if (played) {
                  listOf(lerp(tint, Color.Black, 0.25f), lerp(tint, Color.Black, 0.62f))
                } else {
                  listOf(Color(0xFF2A2A32), Color(0xFF101014))
                },
              startY = top + feltH,
              endY = top + feltH + blackH,
            ),
          topLeft = Offset(left + (i + 1) * keyW - blackW / 2f, top + feltH),
          size = Size(blackW, blackH),
          cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx()),
        )
      }
      // Felt strip over the key tops, coloured behind the head.
      drawRoundRect(
        color = colors.unplayed,
        topLeft = Offset(left, top),
        size = Size(width, feltH),
        cornerRadius = CornerRadius(feltH / 2f, feltH / 2f),
      )
      if (headX > left) {
        drawRoundRect(
          brush = gradient,
          topLeft = Offset(left, top),
          size = Size(headX - left, feltH),
          cornerRadius = CornerRadius(feltH / 2f, feltH / 2f),
        )
      }
      glowOrb(headX, top + feltH / 2f, 3.4f)
    }

    // Mountain Trail: a snow-capped ridge silhouette, filled with the
    // gradient behind the head and faint ahead; a little flag climbs it.
    MusicProgressStyle.MountainTrail -> {
      val baseY = centerY + 14.dp.toPx()
      val peaks = 9
      fun ridgeY(x: Float): Float {
        val fraction = ((x - left) / width).coerceIn(0f, 1f)
        val segment = fraction * peaks
        val index = segment.toInt().coerceAtMost(peaks - 1)
        val local = segment - index
        fun peakHeight(i: Int): Float =
          (7f + 15f * abs(sin(i * 2.05f + 0.7f)) + if (i % 3 == 1) 5f else 0f).dp.toPx()
        val from = if (index % 2 == 0) peakHeight(index / 2) else 5.dp.toPx()
        val to = if ((index + 1) % 2 == 0) peakHeight((index + 1) / 2) else 5.dp.toPx()
        return baseY - (from + (to - from) * local)
      }
      fun ridgePath(toX: Float): Path {
        val path = Path()
        path.moveTo(left, baseY)
        var x = left
        while (x < toX) {
          x = (x + 3.dp.toPx()).coerceAtMost(toX)
          path.lineTo(x, ridgeY(x))
        }
        path.lineTo(toX, baseY)
        path.close()
        return path
      }
      drawPath(ridgePath(right), color = colors.unplayed.copy(alpha = 0.55f))
      if (headX > left) {
        drawPath(
          ridgePath(headX),
          brush =
            Brush.verticalGradient(
              colors = listOf(lerp(colors.end, Color.White, 0.28f), colors.start),
              startY = centerY - 16.dp.toPx(),
              endY = baseY,
            ),
        )
      }
      // Snow caps on the tall peaks, bright where the trail has passed.
      for (peak in 0..peaks / 2) {
        val fraction = (peak * 2f) / peaks
        val px = left + width * fraction
        val py = ridgeY(px)
        if (baseY - py < 15.dp.toPx()) continue
        val cap =
          Path().apply {
            moveTo(px, py)
            lineTo(px + 5.dp.toPx(), py + 6.dp.toPx())
            lineTo(px + 1.8.dp.toPx(), py + 4.4.dp.toPx())
            lineTo(px - 1.8.dp.toPx(), py + 6.4.dp.toPx())
            lineTo(px - 5.dp.toPx(), py + 6.dp.toPx())
            close()
          }
        drawPath(
          cap,
          color = Color.White.copy(alpha = if (fraction <= progress) 0.95f else 0.45f),
        )
      }
      line(left, right, 2f, colors.unplayed, y = baseY)
      line(left, headX, 2.4f, colors.end, y = baseY)
      // Flag at the head: pole planted on the ridge, pennant flying right.
      val headY = ridgeY(headX)
      val poleTop = (headY - 15.dp.toPx() * headScale).coerceAtLeast(2.dp.toPx())
      drawLine(
        color = Color.White.copy(alpha = 0.92f),
        start = Offset(headX, headY),
        end = Offset(headX, poleTop),
        strokeWidth = 1.8.dp.toPx(),
        cap = StrokeCap.Round,
      )
      val flag =
        Path().apply {
          moveTo(headX, poleTop)
          quadraticTo(
            headX + 8.dp.toPx(),
            poleTop + 1.5.dp.toPx(),
            headX + 13.dp.toPx() * headScale,
            poleTop + 4.5.dp.toPx(),
          )
          quadraticTo(headX + 7.dp.toPx(), poleTop + 6.dp.toPx(), headX, poleTop + 8.dp.toPx())
          close()
        }
      drawPath(flag, brush = gradient)
      drawCircle(color = Color.White, radius = 2.dp.toPx(), center = Offset(headX, poleTop))
    }

    // Constellation: stars at uneven heights joined by a thread of light;
    // the figure draws itself as the song plays, a bright star at the head.
    MusicProgressStyle.Constellation -> {
      val stars = 14
      fun starX(i: Int): Float = left + width * i / (stars - 1)
      fun starY(i: Int): Float =
        centerY + sin(i * 1.93f + 0.8f) * 10.dp.toPx() + sin(i * 0.71f) * 3.5.dp.toPx()
      // Faint background dust.
      for (i in 0 until 22) {
        val dx = left + width * ((i * 0.618f) % 1f)
        val dy = centerY + sin(i * 2.63f) * 15.dp.toPx()
        drawCircle(
          color = colors.unplayed.copy(alpha = 0.7f),
          radius = 1.dp.toPx(),
          center = Offset(dx, dy),
        )
      }
      for (i in 0 until stars - 1) {
        val fromFraction = i.toFloat() / (stars - 1)
        val toFraction = (i + 1f) / (stars - 1)
        val played = toFraction <= progress
        val crossing = fromFraction < progress && progress < toFraction
        drawLine(
          color =
            if (played || crossing) {
              lerp(colors.start, colors.end, fromFraction)
            } else {
              colors.unplayed.copy(alpha = 0.8f)
            },
          start = Offset(starX(i), starY(i)),
          end = if (crossing) {
            val local = (progress - fromFraction) / (toFraction - fromFraction)
            Offset(
              starX(i) + (starX(i + 1) - starX(i)) * local,
              starY(i) + (starY(i + 1) - starY(i)) * local,
            )
          } else {
            Offset(starX(i + 1), starY(i + 1))
          },
          strokeWidth = if (played || crossing) 2.2.dp.toPx() else 1.3.dp.toPx(),
          cap = StrokeCap.Round,
          alpha = if (played || crossing) 0.95f else 0.75f,
        )
        if (crossing) {
          drawLine(
            color = colors.unplayed.copy(alpha = 0.8f),
            start = Offset(headX, starY(i) + (starY(i + 1) - starY(i)) *
              ((progress - fromFraction) / (toFraction - fromFraction))),
            end = Offset(starX(i + 1), starY(i + 1)),
            strokeWidth = 1.3.dp.toPx(),
            cap = StrokeCap.Round,
          )
        }
      }
      for (i in 0 until stars) {
        val fraction = i.toFloat() / (stars - 1)
        val lit = fraction <= progress
        val nearHead = (1f - abs(fraction - progress) * 8f).coerceIn(0f, 1f)
        val r = (2.2f + 1.8f * nearHead).dp.toPx()
        if (lit) {
          val color = lerp(colors.start, colors.end, fraction)
          drawCircle(color = color.copy(alpha = 0.28f), radius = r * 2.1f, center = Offset(starX(i), starY(i)))
          drawCircle(color = color, radius = r, center = Offset(starX(i), starY(i)))
          drawCircle(color = Color.White, radius = r * 0.42f, center = Offset(starX(i), starY(i)))
        } else {
          drawCircle(color = colors.unplayed, radius = r * 0.8f, center = Offset(starX(i), starY(i)))
        }
      }
      // Head star rides the thread between its neighbours.
      val headSegment = (progress * (stars - 1)).toInt().coerceAtMost(stars - 2)
      val headLocal = progress * (stars - 1) - headSegment
      val headY = starY(headSegment) + (starY(headSegment + 1) - starY(headSegment)) * headLocal
      val s = 8.5.dp.toPx() * headScale
      val sparkle =
        Path().apply {
          moveTo(headX, headY - s)
          quadraticTo(headX, headY, headX + s, headY)
          quadraticTo(headX, headY, headX, headY + s)
          quadraticTo(headX, headY, headX - s, headY)
          quadraticTo(headX, headY, headX, headY - s)
          close()
        }
      drawCircle(color = colors.end.copy(alpha = 0.30f), radius = s * 1.25f, center = Offset(headX, headY))
      drawPath(sparkle, color = colors.end)
      drawCircle(color = Color.White, radius = 2.2.dp.toPx(), center = Offset(headX, headY))
    }

    // Film Strip: a cinema strip — sprocket holes top and bottom, frames
    // filling with gradient scenes, the current frame outlined in white.
    MusicProgressStyle.FilmStrip -> {
      val stripH = 27.dp.toPx()
      val stripTop = centerY - stripH / 2f
      drawRoundRect(
        color = Color(0xFF121218).copy(alpha = 0.94f),
        topLeft = Offset(left - 3.dp.toPx(), stripTop),
        size = Size(width + 6.dp.toPx(), stripH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
      )
      drawRoundRect(
        color = colors.unplayed,
        topLeft = Offset(left - 3.dp.toPx(), stripTop),
        size = Size(width + 6.dp.toPx(), stripH),
        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
        style = Stroke(width = 1.dp.toPx()),
      )
      // Sprocket holes.
      val holes = 20
      for (i in 0 until holes) {
        val fraction = (i + 0.5f) / holes
        val hx = left + width * fraction
        val holeColor =
          if (fraction <= progress) Color.White.copy(alpha = 0.92f)
          else Color.White.copy(alpha = 0.32f)
        for (row in 0..1) {
          drawRoundRect(
            color = holeColor,
            topLeft = Offset(
              hx - 2.2.dp.toPx(),
              stripTop + if (row == 0) 2.4.dp.toPx() else stripH - 5.6.dp.toPx(),
            ),
            size = Size(4.4.dp.toPx(), 3.2.dp.toPx()),
            cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
          )
        }
      }
      // Frames.
      val frames = 8
      val frameW = width / frames
      val frameTop = stripTop + 7.5.dp.toPx()
      val frameH = stripH - 15.dp.toPx()
      for (i in 0 until frames) {
        val fraction = (i + 0.5f) / frames
        val fx = left + i * frameW + 2.dp.toPx()
        val fw = frameW - 4.dp.toPx()
        val played = fraction <= progress
        val current = abs(fraction - progress) < 0.5f / frames
        if (played) {
          drawRoundRect(
            brush =
              Brush.verticalGradient(
                colors = listOf(
                  lerp(lerp(colors.start, colors.end, fraction), Color.White, 0.35f),
                  lerp(colors.start, colors.end, fraction),
                ),
                startY = frameTop,
                endY = frameTop + frameH,
              ),
            topLeft = Offset(fx, frameTop),
            size = Size(fw, frameH),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
          )
          // Tiny play triangle inside played frames.
          val tri =
            Path().apply {
              moveTo(fx + fw / 2f - 2.6.dp.toPx(), frameTop + frameH / 2f - 3.4.dp.toPx())
              lineTo(fx + fw / 2f + 3.6.dp.toPx(), frameTop + frameH / 2f)
              lineTo(fx + fw / 2f - 2.6.dp.toPx(), frameTop + frameH / 2f + 3.4.dp.toPx())
              close()
            }
          drawPath(tri, color = Color.White.copy(alpha = 0.88f))
        } else {
          drawRoundRect(
            color = Color.White.copy(alpha = 0.14f),
            topLeft = Offset(fx, frameTop),
            size = Size(fw, frameH),
            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx()),
          )
        }
        if (current) {
          drawRoundRect(
            color = Color.White,
            topLeft = Offset(fx - 1.dp.toPx(), frameTop - 1.dp.toPx()),
            size = Size(fw + 2.dp.toPx(), frameH + 2.dp.toPx()),
            cornerRadius = CornerRadius(2.5.dp.toPx(), 2.5.dp.toPx()),
            style = Stroke(width = 1.8.dp.toPx() * headScale),
          )
        }
      }
      glowOrb(headX, stripTop + 3.8.dp.toPx(), 2.6f)
    }

    // Metro Line: a transit route — station rings (double at interchanges)
    // lighting as they are passed, a little train with lit windows at the head.
    MusicProgressStyle.MetroLine -> {
      line(left, right, 5f, colors.unplayed)
      if (headX > left) {
        drawLine(
          brush = gradient,
          start = Offset(left, centerY),
          end = Offset(headX, centerY),
          strokeWidth = 5.dp.toPx(),
          cap = StrokeCap.Round,
        )
      }
      val stations = 9
      for (i in 0 until stations) {
        val fraction = i.toFloat() / (stations - 1)
        val sx = left + width * fraction
        val passed = fraction <= progress
        val interchange = i == 2 || i == 6
        val ringColor = if (passed) lerp(colors.start, colors.end, fraction) else colors.unplayed
        val r = (if (interchange) 6.5f else 5f).dp.toPx()
        drawCircle(color = Color.White.copy(alpha = 0.92f), radius = r, center = Offset(sx, centerY))
        drawCircle(
          color = ringColor,
          radius = r,
          center = Offset(sx, centerY),
          style = Stroke(width = 2.6.dp.toPx()),
        )
        if (interchange) {
          drawCircle(
            color = ringColor.copy(alpha = 0.65f),
            radius = r * 0.55f,
            center = Offset(sx, centerY),
            style = Stroke(width = 1.8.dp.toPx()),
          )
        } else if (passed) {
          drawCircle(color = ringColor, radius = 2.dp.toPx(), center = Offset(sx, centerY))
        }
      }
      // The train: rounded capsule body, lit windows, wheels on the line.
      val trainW = 30.dp.toPx() * headScale
      val trainH = 15.dp.toPx() * headScale
      val trainLeft = (headX - trainW / 2f).coerceIn(left - 4.dp.toPx(), right - trainW + 4.dp.toPx())
      val trainTop = (centerY - trainH - 1.dp.toPx()).coerceAtLeast(1.dp.toPx())
      drawRoundRect(
        brush =
          Brush.verticalGradient(
            colors = listOf(lerp(colors.end, Color.White, 0.42f), colors.end, colors.start),
            startY = trainTop,
            endY = trainTop + trainH,
          ),
        topLeft = Offset(trainLeft, trainTop),
        size = Size(trainW, trainH),
        cornerRadius = CornerRadius(trainH * 0.42f, trainH * 0.42f),
      )
      for (window in 0 until 4) {
        val wx = trainLeft + trainW * (0.16f + window * 0.21f)
        drawRoundRect(
          color = Color.White.copy(alpha = 0.92f),
          topLeft = Offset(wx, trainTop + trainH * 0.24f),
          size = Size(trainW * 0.13f, trainH * 0.34f),
          cornerRadius = CornerRadius(1.6.dp.toPx(), 1.6.dp.toPx()),
        )
      }
      // Headlight beam + wheels.
      drawCircle(
        color = Color(0xFFFFE9B8).copy(alpha = 0.85f),
        radius = 2.4.dp.toPx(),
        center = Offset(trainLeft + trainW - 2.5.dp.toPx(), trainTop + trainH * 0.62f),
      )
      for (wheel in 0..1) {
        drawCircle(
          color = Color(0xFF1B1B21),
          radius = 2.8.dp.toPx(),
          center = Offset(
            trainLeft + trainW * if (wheel == 0) 0.24f else 0.76f,
            centerY + 1.dp.toPx(),
          ),
        )
        drawCircle(
          color = Color.White.copy(alpha = 0.85f),
          radius = 1.1.dp.toPx(),
          center = Offset(
            trainLeft + trainW * if (wheel == 0) 0.24f else 0.76f,
            centerY + 1.dp.toPx(),
          ),
        )
      }
    }
    else ->
      drawThemedProgress(
        styleName = style.name,
        left = left,
        right = right,
        centerY = centerY,
        progress = progress,
        stops = colors.stops,
        unplayed = colors.unplayed,
        headScale = headScale,
      )
  }
}

/**
 * The same picked style, drawn for the floating player: identical drawing
 * code and colours as the audio player bar, without its own gestures or time
 * labels (the floating window owns seeking and shows the times itself).
 */
@Composable
internal fun FloatingMusicProgress(
  style: MusicProgressStyle,
  progress: Float,
  trackSeed: Int,
  isDragging: Boolean,
  modifier: Modifier = Modifier,
  // The floating card sits on any wallpaper, so it hands in colours already
  // checked against its own surface; null keeps the player's theme colours.
  played: Color? = null,
  unplayed: Color? = null,
  onPlayed: Color? = null,
) {
  val themeColors = rememberProgressColors()
  val colors =
    if (played == null) {
      themeColors
    } else {
      ProgressColors(
        stops = listOf(played, played),
        unplayed = unplayed ?: themeColors.unplayed,
        onAccent = onPlayed ?: themeColors.onAccent,
      )
    }
  val barAmplitudes =
    remember(trackSeed, style) {
      if (style != MusicProgressStyle.NeonPulse) {
        FloatArray(0)
      } else {
        val count = 44
        FloatArray(count) { i ->
          val x = i.toFloat() / count
          val macro = 0.38f + 0.32f * abs(sin(x * 9.5f + (trackSeed % 17) * 0.31f))
          val detail = 0.22f * abs(sin(i * 1.43f + (trackSeed % 31) * 0.19f))
          (macro + detail).coerceIn(0.2f, 1f)
        }
      }
    }
  Canvas(modifier = modifier) {
    drawMusicProgress(
      style = style,
      progress = progress.coerceIn(0f, 1f),
      colors = colors,
      barAmplitudes = barAmplitudes,
      liveEnergy = 1f,
      isDragging = isDragging,
    )
  }
}
