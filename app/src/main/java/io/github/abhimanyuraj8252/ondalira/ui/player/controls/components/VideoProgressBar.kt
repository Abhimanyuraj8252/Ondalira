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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.VideoProgressStyle
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAccentGradient
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Premium video progress bar: eighteen selectable styles — one clean simple
 * line plus seventeen cinema looks (glow bar, film strip, marquee bulbs,
 * clapper stripes, editing timeline, storyboard frames, velvet curtain,
 * spotlight beam, ticket stubs, aperture ticks, caption pills, red carpet,
 * neon sign, anaglyph 3D, director's monitor, letterbox, golden laurel) —
 * none of them a copy of a music look and none a thickness variant.
 *
 * This is only the visual layer. Seek/scrub gestures, timers, chapter
 * snapping and haptics stay in the shared seekbar around it, and the track
 * spans the full width edge to edge so the drawn playhead always sits
 * exactly under the scrubbing finger. Every style draws the same functional
 * overlays on top of its silhouette — buffered range, skip segments,
 * chapter stops and the A-B loop — so no style hides information.
 *
 * Colours follow the picked accent gradient when one is set, otherwise the
 * theme primary/secondary/tertiary; the white-seekbar preference paints the
 * played range white. Unplayed/buffered are white-alpha so they read on any
 * video frame. No continuous animation: a style redraws only when the
 * position or the scrubbing finger moves.
 */
internal data class VideoProgressColors(
  val stops: List<Color>,
  val unplayed: Color,
  val buffered: Color,
) {
  val start: Color get() = stops.first()
  val end: Color get() = stops.last()

  fun at(fraction: Float): Color {
    if (stops.size == 1) return stops.first()
    val scaled = fraction.coerceIn(0f, 1f) * (stops.size - 1)
    val index = scaled.toInt().coerceIn(0, stops.size - 2)
    return lerp(stops[index], stops[index + 1], scaled - index)
  }
}

@Composable
private fun rememberVideoProgressColors(whiteSeekBar: Boolean): VideoProgressColors {
  val scheme = MaterialTheme.colorScheme
  val accentGradient = LocalAccentGradient.current
  return remember(scheme, accentGradient, whiteSeekBar) {
    val stops =
      when {
        whiteSeekBar -> listOf(Color.White, Color.White)
        else ->
          accentGradient?.stops?.takeIf { it.size >= 2 }
            ?: listOf(scheme.primary, scheme.secondary, scheme.tertiary)
      }
    VideoProgressColors(
      stops = stops,
      unplayed = Color.White.copy(alpha = 0.30f),
      buffered = Color.White.copy(alpha = 0.55f),
    )
  }
}

/**
 * The visual track inside the shared video seekbar. [positionProvider] is
 * read in the draw phase, so playback ticks redraw only this canvas.
 */
@Composable
internal fun VideoProgressTrack(
  style: VideoProgressStyle,
  positionProvider: () -> Float,
  duration: Float,
  chapterStarts: List<Float>,
  skipSpans: List<SeekbarSkipSpan>,
  bufferDuration: Float?,
  loopStart: Float?,
  loopEnd: Float?,
  isScrubbing: Boolean,
  whiteSeekBar: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = rememberVideoProgressColors(whiteSeekBar)
  val chapterFractions =
    remember(chapterStarts, duration) {
      if (duration > 0f) {
        chapterStarts.map { (it / duration).coerceIn(0f, 1f) }.filter { it > 0f && it < 1f }
      } else {
        emptyList()
      }
    }
  Canvas(modifier = modifier.fillMaxWidth().height(32.dp)) {
    val safeDuration = duration.takeIf { it.isFinite() && it > 0f } ?: 0f
    val position = positionProvider().takeIf { it.isFinite() } ?: 0f
    val progress = if (safeDuration > 0f) (position / safeDuration).coerceIn(0f, 1f) else 0f
    val bufferedFraction =
      if (safeDuration > 0f && bufferDuration != null && bufferDuration.isFinite()) {
        (bufferDuration / safeDuration).coerceIn(progress, 1f)
      } else {
        progress
      }
    drawVideoProgress(
      style = style,
      progress = progress,
      bufferedFraction = bufferedFraction,
      chapterFractions = chapterFractions,
      skipSpans = skipSpans,
      loopStartFraction =
        if (safeDuration > 0f && loopStart != null) (loopStart / safeDuration).coerceIn(0f, 1f) else null,
      loopEndFraction =
        if (safeDuration > 0f && loopEnd != null) (loopEnd / safeDuration).coerceIn(0f, 1f) else null,
      colors = colors,
      isScrubbing = isScrubbing,
    )
  }
}

/**
 * A real preview of [style], drawn by the same code as the player bar on a
 * dark stage (the bar is designed to sit on video). Used by the style sheet
 * and by Player Layout settings.
 */
@Composable
fun VideoProgressStylePreview(
  style: VideoProgressStyle,
  modifier: Modifier = Modifier,
) {
  val colors = rememberVideoProgressColors(whiteSeekBar = false)
  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(Color(0xFF10141C))
        .padding(horizontal = 14.dp, vertical = 8.dp),
  ) {
    Canvas(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(32.dp),
    ) {
      drawVideoProgress(
        style = style,
        progress = 0.62f,
        bufferedFraction = 0.82f,
        chapterFractions = listOf(0.25f, 0.5f, 0.75f),
        skipSpans =
          listOf(
            SeekbarSkipSpan(
              startFraction = 0.86f,
              endFraction = 0.94f,
              playedColor = Color(0xFFFFB020),
              bufferedColor = Color(0xFF9A6A14),
              unplayedColor = Color(0xFF9A6A14),
            ),
          ),
        loopStartFraction = null,
        loopEndFraction = null,
        colors = colors,
        isScrubbing = false,
      )
    }
  }
}

/**
 * Style picker opened from the video player's three-dot (More) menu. Every
 * row shows a real preview drawn by the same code as the player bar, and
 * the sheet stays open on selection so styles can be compared tap by tap —
 * the bar behind it updates live. Dismiss by drag, scrim tap or Back.
 */
@Composable
fun VideoProgressStyleSheet(
  selectedStyle: VideoProgressStyle,
  onSelectStyle: (VideoProgressStyle) -> Unit,
  onDismissRequest: () -> Unit,
) {
  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.video_progress_style_title),
    subtitle = stringResource(R.string.video_progress_style_subtitle),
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
      VideoProgressStyle.entries.forEach { style ->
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
              ).clickable { onSelectStyle(style) }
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
          Spacer(Modifier.height(8.dp))
          VideoProgressStylePreview(style = style)
        }
      }
      Spacer(Modifier.height(6.dp))
    }
  }
}

private val CarpetRed = Color(0xFFC81E3A)
private val CarpetDeepRed = Color(0xFF7E1022)
private val PremiereGold = Color(0xFFFFC857)
private val StageDark = Color(0xFF0B0F16)

private fun DrawScope.drawVideoProgress(
  style: VideoProgressStyle,
  progress: Float,
  bufferedFraction: Float,
  chapterFractions: List<Float>,
  skipSpans: List<SeekbarSkipSpan>,
  loopStartFraction: Float?,
  loopEndFraction: Float?,
  colors: VideoProgressColors,
  isScrubbing: Boolean,
) {
  val width = size.width
  if (width <= 0f) return
  val centerY = size.height / 2f
  val headX = width * progress.coerceIn(0f, 1f)
  val headScale = if (isScrubbing) 1.3f else 1f
  val gradient = Brush.horizontalGradient(colors.stops, startX = 0f, endX = width)

  fun dp(value: Float): Float = value.dp.toPx()

  fun bar(
    fromX: Float,
    toX: Float,
    heightDp: Float,
    color: Color,
    y: Float = centerY,
  ) {
    if (toX <= fromX) return
    val h = dp(heightDp)
    drawRoundRect(
      color = color,
      topLeft = Offset(fromX, y - h / 2f),
      size = Size(toX - fromX, h),
      cornerRadius = CornerRadius(h / 2f),
    )
  }

  fun gradientBar(
    fromX: Float,
    toX: Float,
    heightDp: Float,
    y: Float = centerY,
    alpha: Float = 1f,
  ) {
    if (toX <= fromX) return
    val h = dp(heightDp)
    drawRoundRect(
      brush = gradient,
      topLeft = Offset(fromX, y - h / 2f),
      size = Size(toX - fromX, h),
      cornerRadius = CornerRadius(h / 2f),
      alpha = alpha,
    )
  }

  fun glowOrb(
    x: Float,
    radiusDp: Float,
    color: Color,
    y: Float = centerY,
  ) {
    val r = dp(radiusDp) * headScale
    drawCircle(color = color.copy(alpha = 0.20f), radius = r * 2.1f, center = Offset(x, y))
    drawCircle(color = color.copy(alpha = 0.35f), radius = r * 1.45f, center = Offset(x, y))
    drawCircle(color = color, radius = r, center = Offset(x, y))
    drawCircle(
      color = Color.White.copy(alpha = 0.92f),
      radius = r * 0.36f,
      center = Offset(x - r * 0.25f, y - r * 0.25f),
    )
  }

  // ---- Style silhouettes -------------------------------------------------
  when (style) {
    VideoProgressStyle.CleanLine -> {
      // The simple one: a slim quiet track, the played part in colour.
      bar(0f, width, 4f, colors.unplayed)
      gradientBar(0f, headX, 4f)
    }

    VideoProgressStyle.CinematicGlow -> {
      bar(0f, width, 6f, colors.unplayed)
      gradientBar(0f, headX, 13f, alpha = 0.22f)
      gradientBar(0f, headX, 6f)
    }

    VideoProgressStyle.CinemaReel -> {
      val bandHeight = dp(20f)
      drawRoundRect(
        color = StageDark.copy(alpha = 0.85f),
        topLeft = Offset(0f, centerY - bandHeight / 2f),
        size = Size(width, bandHeight),
        cornerRadius = CornerRadius(dp(4f)),
      )
      if (headX > 0f) {
        drawRoundRect(
          brush = gradient,
          topLeft = Offset(0f, centerY - bandHeight / 2f),
          size = Size(headX, bandHeight),
          cornerRadius = CornerRadius(dp(4f)),
          alpha = 0.92f,
        )
      }
      // Frame dividers, then sprocket holes along both edges.
      var frameX = dp(28f)
      while (frameX < width) {
        drawLine(
          color = Color.White.copy(alpha = 0.20f),
          start = Offset(frameX, centerY - bandHeight / 2f),
          end = Offset(frameX, centerY + bandHeight / 2f),
          strokeWidth = dp(1.5f),
        )
        frameX += dp(28f)
      }
      var holeX = dp(7f)
      while (holeX < width - dp(4f)) {
        for (rowOffset in listOf(-7f, 7f)) {
          drawRoundRect(
            color = Color.White.copy(alpha = 0.85f),
            topLeft = Offset(holeX - dp(2.5f), centerY + dp(rowOffset) - dp(1.75f)),
            size = Size(dp(5f), dp(3.5f)),
            cornerRadius = CornerRadius(dp(1f)),
          )
        }
        holeX += dp(14f)
      }
    }

    VideoProgressStyle.MarqueeLights -> {
      bar(0f, width, 15f, StageDark.copy(alpha = 0.55f))
      val spacing = dp(16f)
      var bulbX = spacing / 2f
      while (bulbX < width) {
        val fraction = bulbX / width
        if (bulbX <= headX) {
          val bulbColor = colors.at(fraction)
          drawCircle(
            color = bulbColor.copy(alpha = 0.28f),
            radius = dp(7.5f),
            center = Offset(bulbX, centerY),
          )
          drawCircle(color = bulbColor, radius = dp(4.5f), center = Offset(bulbX, centerY))
          drawCircle(
            color = Color.White.copy(alpha = 0.9f),
            radius = dp(1.5f),
            center = Offset(bulbX - dp(1.4f), centerY - dp(1.4f)),
          )
        } else {
          drawCircle(
            color = Color.White.copy(alpha = 0.26f),
            radius = dp(4.5f),
            center = Offset(bulbX, centerY),
          )
        }
        bulbX += spacing
      }
    }

    VideoProgressStyle.ClapperStripes -> {
      bar(0f, width, 14f, StageDark.copy(alpha = 0.60f))
      fun stripes(colorFor: (Float) -> Color) {
        val stripeWidth = dp(12f)
        val slant = dp(6f)
        val halfHeight = dp(7f)
        var x = -slant
        var index = 0
        while (x < width) {
          val path =
            Path().apply {
              moveTo(x, centerY + halfHeight)
              lineTo(x + slant, centerY - halfHeight)
              lineTo(x + slant + stripeWidth * 0.55f, centerY - halfHeight)
              lineTo(x + stripeWidth * 0.55f, centerY + halfHeight)
              close()
            }
          drawPath(path, colorFor(index.toFloat()))
          x += stripeWidth
          index++
        }
      }
      clipRect(left = 0f, top = centerY - dp(7f), right = width, bottom = centerY + dp(7f)) {
        stripes { Color.White.copy(alpha = 0.14f) }
        if (headX > 0f) {
          clipRect(left = 0f, top = centerY - dp(7f), right = headX, bottom = centerY + dp(7f)) {
            stripes { index ->
              colors.at((index * 12f) / (width / density)).copy(alpha = if (index % 2f == 0f) 1f else 0.55f)
            }
          }
        }
      }
    }

    VideoProgressStyle.EditingTimeline -> {
      // Ruler ticks above the clips.
      var tickX = 0f
      var tickIndex = 0
      while (tickX <= width) {
        val tickHeight = if (tickIndex % 5 == 0) dp(5f) else dp(3f)
        drawLine(
          color = Color.White.copy(alpha = 0.45f),
          start = Offset(tickX, centerY - dp(13f)),
          end = Offset(tickX, centerY - dp(13f) + tickHeight),
          strokeWidth = dp(1.2f),
        )
        tickX += dp(12f)
        tickIndex++
      }
      val clipFractions = listOf(0.16f, 0.10f, 0.22f, 0.12f, 0.18f, 0.22f)
      var clipStart = 0f
      clipFractions.forEachIndexed { clipIndex, clipFraction ->
        val clipEnd = (clipStart + clipFraction).coerceAtMost(1f)
        val fromX = width * clipStart + if (clipIndex == 0) 0f else dp(1.5f)
        val toX = width * clipEnd - if (clipIndex == clipFractions.lastIndex) 0f else dp(1.5f)
        val clipHeight = dp(17f)
        drawRoundRect(
          color = Color.White.copy(alpha = 0.16f),
          topLeft = Offset(fromX, centerY - clipHeight / 2f + dp(2f)),
          size = Size((toX - fromX).coerceAtLeast(0f), clipHeight),
          cornerRadius = CornerRadius(dp(3f)),
        )
        val playedToX = minOf(toX, headX)
        if (playedToX > fromX) {
          drawRoundRect(
            brush = gradient,
            topLeft = Offset(fromX, centerY - clipHeight / 2f + dp(2f)),
            size = Size(playedToX - fromX, clipHeight),
            cornerRadius = CornerRadius(dp(3f)),
            alpha = 0.95f,
          )
          // Clip waveform marks inside the played part.
          var markX = fromX + dp(5f)
          var markIndex = 0
          while (markX < playedToX - dp(3f)) {
            val markHeight = dp(4f + 5f * abs(sin(markIndex * 1.37f + clipIndex * 2.1f)))
            drawLine(
              color = Color.White.copy(alpha = 0.40f),
              start = Offset(markX, centerY + dp(2f) - markHeight / 2f),
              end = Offset(markX, centerY + dp(2f) + markHeight / 2f),
              strokeWidth = dp(1.6f),
              cap = StrokeCap.Round,
            )
            markX += dp(5f)
            markIndex++
          }
        }
        // Trim handles on both clip edges.
        for (edgeX in listOf(fromX + dp(2f), toX - dp(2f))) {
          drawLine(
            color = Color.White.copy(alpha = 0.75f),
            start = Offset(edgeX, centerY - dp(4f)),
            end = Offset(edgeX, centerY + dp(8f)),
            strokeWidth = dp(2f),
            cap = StrokeCap.Round,
          )
        }
        clipStart = clipEnd
      }
    }

    VideoProgressStyle.StoryboardFrames -> {
      val frameWidth = dp(30f)
      val frameHeight = dp(21f)
      val gap = dp(5f)
      var frameX = 0f
      var frameIndex = 0
      while (frameX + frameWidth * 0.4f < width) {
        val frameEnd = minOf(frameX + frameWidth, width)
        val played = frameX + frameWidth / 2f <= headX
        drawRoundRect(
          color = if (played) colors.at((frameX + frameWidth / 2f) / width) else Color.White.copy(alpha = 0.10f),
          topLeft = Offset(frameX, centerY - frameHeight / 2f),
          size = Size(frameEnd - frameX, frameHeight),
          cornerRadius = CornerRadius(dp(3f)),
          alpha = if (played) 0.92f else 1f,
        )
        drawRoundRect(
          color = Color.White.copy(alpha = 0.40f),
          topLeft = Offset(frameX, centerY - frameHeight / 2f),
          size = Size(frameEnd - frameX, frameHeight),
          cornerRadius = CornerRadius(dp(3f)),
          style = Stroke(width = dp(1.2f)),
        )
        // A little scene inside each frame: horizon and sun/moon.
        if (frameEnd - frameX > dp(14f)) {
          drawLine(
            color = Color.White.copy(alpha = 0.55f),
            start = Offset(frameX + dp(4f), centerY + dp(4f)),
            end = Offset(frameEnd - dp(4f), centerY + dp(4f)),
            strokeWidth = dp(1.2f),
          )
          drawCircle(
            color = Color.White.copy(alpha = 0.80f),
            radius = dp(2.6f),
            center =
              Offset(
                frameX + dp(8f) + (frameIndex % 3) * dp(6f),
                centerY - dp(4f),
              ),
          )
        }
        frameX += frameWidth + gap
        frameIndex++
      }
    }

    VideoProgressStyle.VelvetCurtain -> {
      // Scalloped valance along the top.
      var scallopX = dp(9f)
      while (scallopX < width) {
        val played = scallopX <= headX
        drawCircle(
          color =
            if (played) {
              colors.at(scallopX / width)
            } else {
              Color.White.copy(alpha = 0.20f)
            },
          radius = dp(6.5f),
          center = Offset(scallopX, centerY - dp(8f)),
        )
        scallopX += dp(15f)
      }
      // Hanging folds.
      var foldX = 0f
      var foldIndex = 0
      while (foldX < width) {
        val foldEnd = minOf(foldX + dp(11f), width)
        val playedEnd = minOf(foldEnd, headX)
        bar(foldX, foldEnd, 17f, Color.White.copy(alpha = 0.14f), y = centerY + dp(3f))
        if (playedEnd > foldX) {
          val foldColor = colors.at((foldX + dp(5.5f)) / width)
          bar(
            foldX,
            playedEnd,
            17f,
            foldColor.copy(alpha = if (foldIndex % 2 == 0) 1f else 0.62f),
            y = centerY + dp(3f),
          )
        }
        foldX += dp(13f)
        foldIndex++
      }
    }

    VideoProgressStyle.SpotlightBeam -> {
      bar(0f, width, 3f, colors.unplayed)
      if (headX > dp(4f)) {
        val beam =
          Path().apply {
            moveTo(0f, centerY - dp(1.5f))
            lineTo(headX, centerY - dp(11f))
            lineTo(headX, centerY + dp(11f))
            lineTo(0f, centerY + dp(1.5f))
            close()
          }
        drawPath(beam, brush = gradient, alpha = 0.30f)
        // Dust motes drifting in the beam.
        var moteIndex = 0
        while (moteIndex < 14) {
          val fraction = (moteIndex + 1) / 15f
          val moteX = headX * fraction
          val spread = dp(2f) + dp(8f) * fraction
          val moteY = centerY + sin(moteIndex * 2.39f) * spread * 0.7f
          drawCircle(
            color = Color.White.copy(alpha = 0.55f),
            radius = dp(1.1f),
            center = Offset(moteX, moteY),
          )
          moteIndex++
        }
      }
      gradientBar(0f, headX, 4f)
    }

    VideoProgressStyle.TicketStub -> {
      val stubWidth = dp(42f)
      var stubX = 0f
      while (stubX < width) {
        val stubEnd = minOf(stubX + stubWidth, width)
        val playedEnd = minOf(stubEnd, headX)
        bar(stubX, stubEnd, 18f, Color.White.copy(alpha = 0.16f))
        if (playedEnd > stubX) {
          gradientBar(stubX, playedEnd, 18f, alpha = 0.95f)
        }
        if (stubEnd < width) {
          // Perforation: punched dots with notches top and bottom.
          var dotY = centerY - dp(6f)
          while (dotY <= centerY + dp(6f)) {
            drawCircle(
              color = StageDark.copy(alpha = 0.85f),
              radius = dp(1.4f),
              center = Offset(stubEnd, dotY),
            )
            dotY += dp(4f)
          }
          drawCircle(color = StageDark.copy(alpha = 0.85f), radius = dp(3.2f), center = Offset(stubEnd, centerY - dp(9f)))
          drawCircle(color = StageDark.copy(alpha = 0.85f), radius = dp(3.2f), center = Offset(stubEnd, centerY + dp(9f)))
        }
        stubX += stubWidth
      }
    }

    VideoProgressStyle.ApertureFocus -> {
      bar(0f, width, 2.5f, colors.unplayed)
      gradientBar(0f, headX, 2.5f)
      var tickX = 0f
      var tickIndex = 0
      while (tickX <= width) {
        val major = tickIndex % 5 == 0
        val tickHeight = dp(if (major) 16f else 9f)
        drawLine(
          color =
            if (tickX <= headX) {
              colors.at(tickX / width)
            } else {
              Color.White.copy(alpha = 0.32f)
            },
          start = Offset(tickX, centerY - tickHeight / 2f),
          end = Offset(tickX, centerY + tickHeight / 2f),
          strokeWidth = dp(if (major) 2.2f else 1.5f),
          cap = StrokeCap.Round,
        )
        tickX += dp(10f)
        tickIndex++
      }
    }

    VideoProgressStyle.CaptionTrack -> {
      val pillWidths = listOf(46f, 30f, 58f, 36f, 52f, 28f, 62f, 40f)
      for (row in 0..1) {
        val rowY = centerY + if (row == 0) -dp(6f) else dp(6f)
        var pillX = if (row == 0) 0f else dp(18f)
        var pillIndex = row
        while (pillX < width) {
          val pillEnd = minOf(pillX + dp(pillWidths[pillIndex % pillWidths.size]), width)
          bar(pillX, pillEnd, 8f, Color.White.copy(alpha = 0.20f), y = rowY)
          val playedEnd = minOf(pillEnd, headX)
          if (playedEnd > pillX) {
            gradientBar(pillX, playedEnd, 8f, y = rowY, alpha = 0.95f)
          }
          pillX = pillEnd + dp(7f)
          pillIndex++
        }
      }
    }

    VideoProgressStyle.RedCarpet -> {
      val carpetGradient =
        Brush.horizontalGradient(
          listOf(CarpetDeepRed, CarpetRed, CarpetDeepRed),
          startX = 0f,
          endX = width,
        )
      val carpetHeight = dp(16f)
      drawRoundRect(
        brush = carpetGradient,
        topLeft = Offset(0f, centerY - carpetHeight / 2f),
        size = Size(width, carpetHeight),
        cornerRadius = CornerRadius(dp(4f)),
        alpha = 0.38f,
      )
      if (headX > 0f) {
        drawRoundRect(
          brush = carpetGradient,
          topLeft = Offset(0f, centerY - carpetHeight / 2f),
          size = Size(headX, carpetHeight),
          cornerRadius = CornerRadius(dp(4f)),
        )
      }
      // Gold rails and stanchion posts.
      for (railOffset in listOf(-10f, 10f)) {
        drawLine(
          color = PremiereGold.copy(alpha = 0.90f),
          start = Offset(0f, centerY + dp(railOffset)),
          end = Offset(width, centerY + dp(railOffset)),
          strokeWidth = dp(1.8f),
          cap = StrokeCap.Round,
        )
      }
      var postX = dp(24f)
      while (postX < width) {
        drawLine(
          color = PremiereGold.copy(alpha = 0.85f),
          start = Offset(postX, centerY - dp(10f)),
          end = Offset(postX, centerY + dp(10f)),
          strokeWidth = dp(2f),
        )
        drawCircle(color = PremiereGold, radius = dp(2.8f), center = Offset(postX, centerY - dp(10f)))
        drawCircle(color = PremiereGold, radius = dp(2.8f), center = Offset(postX, centerY + dp(10f)))
        postX += dp(48f)
      }
      // Dashed gold centre line.
      var dashX = dp(4f)
      while (dashX < width - dp(6f)) {
        drawLine(
          color = PremiereGold.copy(alpha = 0.75f),
          start = Offset(dashX, centerY),
          end = Offset(minOf(dashX + dp(7f), width), centerY),
          strokeWidth = dp(1.6f),
          cap = StrokeCap.Round,
        )
        dashX += dp(13f)
      }
    }

    VideoProgressStyle.NeonCinema -> {
      // A dark sign board with twin neon tubes; the played tubes light up.
      bar(0f, width, 21f, StageDark.copy(alpha = 0.55f))
      for (tubeOffset in listOf(-6f, 6f)) {
        val tubeY = centerY + dp(tubeOffset)
        bar(0f, width, 2.5f, Color.White.copy(alpha = 0.16f), y = tubeY)
        gradientBar(0f, headX, 8f, y = tubeY, alpha = 0.22f)
        gradientBar(0f, headX, 2.5f, y = tubeY)
      }
      // Little mounting clips holding the tubes.
      var clipX = dp(18f)
      while (clipX < width) {
        drawLine(
          color = Color.White.copy(alpha = 0.35f),
          start = Offset(clipX, centerY - dp(8f)),
          end = Offset(clipX, centerY + dp(8f)),
          strokeWidth = dp(1.6f),
          cap = StrokeCap.Round,
        )
        clipX += dp(36f)
      }
    }

    VideoProgressStyle.Anaglyph3D -> {
      // Red and cyan channels offset like 3D glasses; they meet at the head.
      val anaglyphRed = Color(0xFFFF2E4D)
      val anaglyphCyan = Color(0xFF00E5FF)
      bar(0f, width, 5f, anaglyphRed.copy(alpha = 0.20f), y = centerY - dp(3.5f))
      bar(0f, width, 5f, anaglyphCyan.copy(alpha = 0.20f), y = centerY + dp(3.5f))
      bar(0f, headX, 5f, anaglyphRed.copy(alpha = 0.88f), y = centerY - dp(3.5f))
      bar(0f, headX, 5f, anaglyphCyan.copy(alpha = 0.88f), y = centerY + dp(3.5f))
      bar(0f, headX, 1.8f, Color.White.copy(alpha = 0.55f))
    }

    VideoProgressStyle.DirectorMonitor -> {
      bar(0f, width, 2.5f, colors.unplayed)
      gradientBar(0f, headX, 2.5f)
      // Viewfinder safe-frame corners marching along the track.
      val frameWidth = dp(44f)
      val frameHeight = dp(23f)
      val corner = dp(8f)
      var frameX = dp(2f)
      while (frameX + dp(10f) < width) {
        val frameEnd = minOf(frameX + frameWidth, width)
        val frameColor =
          if (frameX + frameWidth / 2f <= headX) {
            colors.at(((frameX + frameWidth / 2f) / width).coerceIn(0f, 1f))
          } else {
            Color.White.copy(alpha = 0.34f)
          }
        val top = centerY - frameHeight / 2f
        val bottom = centerY + frameHeight / 2f
        // Four L corners.
        for ((cornerX, cornerY, dirX, dirY) in
          listOf(
            floatArrayOf(frameX, top, 1f, 1f),
            floatArrayOf(frameEnd, top, -1f, 1f),
            floatArrayOf(frameX, bottom, 1f, -1f),
            floatArrayOf(frameEnd, bottom, -1f, -1f),
          )) {
          drawLine(
            color = frameColor,
            start = Offset(cornerX, cornerY),
            end = Offset(cornerX + dirX * corner, cornerY),
            strokeWidth = dp(2f),
            cap = StrokeCap.Round,
          )
          drawLine(
            color = frameColor,
            start = Offset(cornerX, cornerY),
            end = Offset(cornerX, cornerY + dirY * corner),
            strokeWidth = dp(2f),
            cap = StrokeCap.Round,
          )
        }
        // REC dot in the frame's top-left, lit once the frame is played.
        if (frameX + frameWidth / 2f <= headX) {
          drawCircle(
            color = Color(0xFFFF3B30),
            radius = dp(2.2f),
            center = Offset(frameX + dp(7f), top + dp(5f)),
          )
        }
        frameX += frameWidth + dp(10f)
      }
    }

    VideoProgressStyle.Letterbox -> {
      // Widescreen black bars above and below the picture strip.
      for (barOffset in listOf(-10.5f, 10.5f)) {
        drawRoundRect(
          color = StageDark.copy(alpha = 0.92f),
          topLeft = Offset(0f, centerY + dp(barOffset) - dp(3f)),
          size = Size(width, dp(6f)),
          cornerRadius = CornerRadius(dp(2f)),
        )
        drawLine(
          color = Color.White.copy(alpha = 0.45f),
          start = Offset(0f, centerY + dp(barOffset) + if (barOffset < 0) dp(3f) else -dp(3f)),
          end = Offset(width, centerY + dp(barOffset) + if (barOffset < 0) dp(3f) else -dp(3f)),
          strokeWidth = dp(1.2f),
        )
      }
      bar(0f, width, 9f, Color.White.copy(alpha = 0.15f))
      gradientBar(0f, headX, 9f, alpha = 0.96f)
      // Scope marks inside the picture strip.
      var markX = dp(32f)
      while (markX < width) {
        drawLine(
          color = Color.White.copy(alpha = 0.40f),
          start = Offset(markX, centerY - dp(4.5f)),
          end = Offset(markX, centerY + dp(4.5f)),
          strokeWidth = dp(1.4f),
        )
        markX += dp(64f)
      }
    }

    VideoProgressStyle.GoldenLaurel -> {
      bar(0f, width, 2.5f, PremiereGold.copy(alpha = 0.35f))
      bar(0f, headX, 2.5f, PremiereGold)
      // Laurel leaves alternating above and below the stem.
      var leafX = dp(6f)
      var leafIndex = 0
      while (leafX < width - dp(4f)) {
        val played = leafX <= headX
        val leafColor =
          if (played) PremiereGold else Color.White.copy(alpha = 0.20f)
        val direction = if (leafIndex % 2 == 0) -1f else 1f
        val tipX = leafX + dp(8f)
        val tipY = centerY + direction * dp(10f)
        val leaf =
          Path().apply {
            moveTo(leafX, centerY)
            quadraticTo(leafX + dp(1f), centerY + direction * dp(8f), tipX, tipY)
            quadraticTo(leafX + dp(7f), centerY + direction * dp(2f), leafX, centerY)
            close()
          }
        drawPath(leaf, leafColor.copy(alpha = if (played) 0.95f else 1f))
        leafX += dp(13f)
        leafIndex++
      }
    }
    else ->
      drawThemedProgress(
        styleName = style.name,
        left = 0f,
        right = width,
        centerY = centerY,
        progress = progress,
        stops = colors.stops,
        unplayed = colors.unplayed,
        headScale = headScale,
      )
  }

  // ---- Functional overlays, identical for every style --------------------
  val bufferedX = width * bufferedFraction.coerceIn(0f, 1f)
  if (bufferedX > headX + dp(2f)) {
    bar(headX, bufferedX, 3.5f, colors.buffered)
  }
  skipSpans.forEach { span ->
    val spanStart = width * span.startFraction.coerceIn(0f, 1f)
    val spanEnd = width * span.endFraction.coerceIn(0f, 1f)
    if (spanEnd > spanStart) {
      val spanColor = if (spanStart <= headX) span.playedColor else span.unplayedColor
      bar(spanStart, maxOf(spanEnd, spanStart + dp(3f)), 5f, spanColor.copy(alpha = 0.92f))
    }
  }
  chapterFractions.forEach { fraction ->
    val chapterX = width * fraction
    drawLine(
      color = StageDark.copy(alpha = 0.45f),
      start = Offset(chapterX, centerY - dp(7f)),
      end = Offset(chapterX, centerY + dp(7f)),
      strokeWidth = dp(3.6f),
      cap = StrokeCap.Round,
    )
    drawLine(
      color = Color.White.copy(alpha = 0.92f),
      start = Offset(chapterX, centerY - dp(7f)),
      end = Offset(chapterX, centerY + dp(7f)),
      strokeWidth = dp(1.8f),
      cap = StrokeCap.Round,
    )
  }
  if (loopStartFraction != null && loopEndFraction != null && loopEndFraction > loopStartFraction) {
    val loopStartX = width * loopStartFraction
    val loopEndX = width * loopEndFraction
    val bracketY = centerY - dp(13f)
    drawLine(
      color = PremiereGold,
      start = Offset(loopStartX, bracketY),
      end = Offset(loopEndX, bracketY),
      strokeWidth = dp(2f),
      cap = StrokeCap.Round,
    )
    for (loopX in listOf(loopStartX, loopEndX)) {
      drawLine(
        color = PremiereGold,
        start = Offset(loopX, bracketY),
        end = Offset(loopX, bracketY + dp(5f)),
        strokeWidth = dp(2f),
        cap = StrokeCap.Round,
      )
    }
  } else if (loopStartFraction != null) {
    val loopX = width * loopStartFraction
    drawLine(
      color = PremiereGold,
      start = Offset(loopX, centerY - dp(13f)),
      end = Offset(loopX, centerY - dp(7f)),
      strokeWidth = dp(2.4f),
      cap = StrokeCap.Round,
    )
  }

  // ---- Playheads ----------------------------------------------------------
  when (style) {
    VideoProgressStyle.CleanLine -> {
      drawCircle(
        color = Color.White,
        radius = dp(6f) * headScale,
        center = Offset(headX, centerY),
      )
      drawCircle(
        color = colors.at(progress),
        radius = dp(3.4f) * headScale,
        center = Offset(headX, centerY),
      )
    }

    VideoProgressStyle.CinematicGlow -> {
      glowOrb(headX, 7f, colors.at(progress))
      drawCircle(
        color = Color.White.copy(alpha = 0.95f),
        radius = dp(7f) * headScale,
        center = Offset(headX, centerY),
        style = Stroke(width = dp(2f)),
      )
    }

    VideoProgressStyle.CinemaReel -> {
      val windowWidth = dp(17f) * headScale
      val windowHeight = dp(25f) * headScale
      drawRoundRect(
        color = Color.White,
        topLeft = Offset(headX - windowWidth / 2f, centerY - windowHeight / 2f),
        size = Size(windowWidth, windowHeight),
        cornerRadius = CornerRadius(dp(3f)),
        style = Stroke(width = dp(2.4f)),
      )
      drawCircle(color = colors.at(progress), radius = dp(3.4f) * headScale, center = Offset(headX, centerY))
    }

    VideoProgressStyle.MarqueeLights -> glowOrb(headX, 7.5f, colors.at(progress))

    VideoProgressStyle.ClapperStripes -> {
      drawLine(
        color = Color.White,
        start = Offset(headX, centerY - dp(11f) * headScale),
        end = Offset(headX, centerY + dp(11f) * headScale),
        strokeWidth = dp(3f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 5.5f, colors.at(progress))
    }

    VideoProgressStyle.EditingTimeline -> {
      drawLine(
        color = Color.White,
        start = Offset(headX, centerY - dp(13f)),
        end = Offset(headX, centerY + dp(12f)),
        strokeWidth = dp(2.4f),
      )
      val marker =
        Path().apply {
          moveTo(headX - dp(6f) * headScale, centerY - dp(15f))
          lineTo(headX + dp(6f) * headScale, centerY - dp(15f))
          lineTo(headX, centerY - dp(7f))
          close()
        }
      drawPath(marker, colors.at(progress))
    }

    VideoProgressStyle.StoryboardFrames -> {
      drawLine(
        color = Color.White,
        start = Offset(headX, centerY - dp(13f) * headScale),
        end = Offset(headX, centerY + dp(13f) * headScale),
        strokeWidth = dp(2.6f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 5f, colors.at(progress))
    }

    VideoProgressStyle.VelvetCurtain -> {
      drawLine(
        color = PremiereGold,
        start = Offset(headX, centerY - dp(13f)),
        end = Offset(headX, centerY + dp(4f)),
        strokeWidth = dp(2f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 6f, PremiereGold, y = centerY + dp(8f))
    }

    VideoProgressStyle.SpotlightBeam -> {
      glowOrb(headX, 6.5f, Color.White)
      val flareLength = dp(13f) * headScale
      drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(headX - flareLength, centerY),
        end = Offset(headX + flareLength, centerY),
        strokeWidth = dp(1.8f),
        cap = StrokeCap.Round,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(headX, centerY - flareLength),
        end = Offset(headX, centerY + flareLength),
        strokeWidth = dp(1.8f),
        cap = StrokeCap.Round,
      )
    }

    VideoProgressStyle.TicketStub -> {
      glowOrb(headX, 6.5f, colors.at(progress))
      drawCircle(
        color = Color.White,
        radius = dp(6.5f) * headScale,
        center = Offset(headX, centerY),
        style = Stroke(width = dp(2f)),
      )
    }

    VideoProgressStyle.ApertureFocus -> {
      val irisRadius = dp(10f) * headScale
      drawCircle(
        color = StageDark.copy(alpha = 0.72f),
        radius = irisRadius,
        center = Offset(headX, centerY),
      )
      drawCircle(
        color = Color.White,
        radius = irisRadius,
        center = Offset(headX, centerY),
        style = Stroke(width = dp(2.2f)),
      )
      for (blade in 0 until 6) {
        val angle = blade * (Math.PI / 3.0) + 0.5
        drawLine(
          color = colors.at(progress),
          start =
            Offset(
              headX + (cos(angle) * irisRadius * 0.35f).toFloat(),
              centerY + (sin(angle) * irisRadius * 0.35f).toFloat(),
            ),
          end =
            Offset(
              headX + (cos(angle + 1.1) * irisRadius).toFloat(),
              centerY + (sin(angle + 1.1) * irisRadius).toFloat(),
            ),
          strokeWidth = dp(1.8f),
          cap = StrokeCap.Round,
        )
      }
      drawCircle(color = Color.White, radius = dp(2.4f) * headScale, center = Offset(headX, centerY))
    }

    VideoProgressStyle.CaptionTrack -> {
      drawLine(
        color = Color.White,
        start = Offset(headX, centerY - dp(13f) * headScale),
        end = Offset(headX, centerY + dp(13f) * headScale),
        strokeWidth = dp(2.6f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 5f, colors.at(progress))
    }

    VideoProgressStyle.RedCarpet -> {
      glowOrb(headX, 7f, PremiereGold)
      drawCircle(color = CarpetRed, radius = dp(3.2f) * headScale, center = Offset(headX, centerY))
    }

    VideoProgressStyle.NeonCinema -> {
      drawLine(
        color = Color.White.copy(alpha = 0.90f),
        start = Offset(headX, centerY - dp(11f) * headScale),
        end = Offset(headX, centerY + dp(11f) * headScale),
        strokeWidth = dp(2.6f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 5.5f, colors.at(progress))
    }

    VideoProgressStyle.Anaglyph3D -> {
      drawCircle(
        color = Color(0xFFFF2E4D).copy(alpha = 0.85f),
        radius = dp(6.5f) * headScale,
        center = Offset(headX - dp(3f), centerY - dp(3f)),
      )
      drawCircle(
        color = Color(0xFF00E5FF).copy(alpha = 0.85f),
        radius = dp(6.5f) * headScale,
        center = Offset(headX + dp(3f), centerY + dp(3f)),
      )
      drawCircle(color = Color.White, radius = dp(2.6f) * headScale, center = Offset(headX, centerY))
    }

    VideoProgressStyle.DirectorMonitor -> {
      val ringRadius = dp(8.5f) * headScale
      drawCircle(
        color = Color.White,
        radius = ringRadius,
        center = Offset(headX, centerY),
        style = Stroke(width = dp(2f)),
      )
      drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(headX - ringRadius - dp(4f), centerY),
        end = Offset(headX - ringRadius + dp(3f), centerY),
        strokeWidth = dp(1.8f),
        cap = StrokeCap.Round,
      )
      drawLine(
        color = Color.White.copy(alpha = 0.85f),
        start = Offset(headX + ringRadius - dp(3f), centerY),
        end = Offset(headX + ringRadius + dp(4f), centerY),
        strokeWidth = dp(1.8f),
        cap = StrokeCap.Round,
      )
      drawCircle(color = colors.at(progress), radius = dp(2.8f) * headScale, center = Offset(headX, centerY))
    }

    VideoProgressStyle.Letterbox -> {
      drawLine(
        color = Color.White,
        start = Offset(headX, centerY - dp(14f) * headScale),
        end = Offset(headX, centerY + dp(14f) * headScale),
        strokeWidth = dp(2.6f),
        cap = StrokeCap.Round,
      )
      glowOrb(headX, 5f, PremiereGold)
    }

    VideoProgressStyle.GoldenLaurel -> {
      drawCircle(
        color = StageDark.copy(alpha = 0.80f),
        radius = dp(8f) * headScale,
        center = Offset(headX, centerY),
      )
      drawCircle(
        color = PremiereGold,
        radius = dp(8f) * headScale,
        center = Offset(headX, centerY),
        style = Stroke(width = dp(2.2f)),
      )
      drawCircle(color = PremiereGold, radius = dp(3f) * headScale, center = Offset(headX, centerY))
    }
    // Themed styles draw their own head inside drawThemedProgress.
    else -> Unit
  }
}
