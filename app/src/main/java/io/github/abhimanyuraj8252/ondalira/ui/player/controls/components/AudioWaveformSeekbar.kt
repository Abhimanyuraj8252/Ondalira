/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.player.visualizer.AudioFeatures
import `is`.xyz.mpv.Utils
import kotlin.math.abs
import kotlin.math.sin

/**
 * Interactive vertical-bar waveform seekbar matching the approved Ondalira Audio Player boards.
 * Precomputes the bar silhouette per track id with zero per-frame object allocations during redraws.
 */
@Composable
fun AudioWaveformSeekbar(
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
  accentColor: Color = MaterialTheme.colorScheme.primary,
  unplayedColor: Color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.28f),
  timeColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  val safeDuration = durationSeconds.coerceAtLeast(1f)
  var isDragging by remember { mutableStateOf(false) }
  var dragSeconds by remember { mutableFloatStateOf(positionSeconds) }

  val shownPosition = (if (isDragging) dragSeconds else positionSeconds).coerceIn(0f, safeDuration)
  val shownRemaining =
    if (isDragging) {
      (safeDuration - shownPosition).coerceAtLeast(0f)
    } else {
      remainingSeconds.coerceAtLeast(0f)
    }
  val progress = (shownPosition / safeDuration).coerceIn(0f, 1f)

  val barAmplitudes =
    remember(trackSeed) {
      val count = 58
      FloatArray(count) { i ->
        val x = i.toFloat() / count
        val macro = 0.36f + 0.34f * abs(sin(x * 9.5f + (trackSeed % 17) * 0.31f))
        val detail = 0.24f * abs(sin(i * 1.43f + (trackSeed % 31) * 0.19f))
        (macro + detail).coerceIn(0.18f, 1f)
      }
    }

  Column(
    modifier = modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Canvas(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(42.dp)
          .pointerInput(safeDuration) {
            detectTapGestures { offset ->
              val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
              val target = frac * safeDuration
              dragSeconds = target
              onSeekFinished(target)
            }
          }
          .pointerInput(safeDuration) {
            detectHorizontalDragGestures(
              onDragStart = { offset ->
                isDragging = true
                val frac = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                dragSeconds = frac * safeDuration
                onScrub(dragSeconds)
              },
              onDragEnd = {
                isDragging = false
                onSeekFinished(dragSeconds)
              },
              onDragCancel = {
                isDragging = false
              },
              onHorizontalDrag = { change, _ ->
                change.consume()
                val frac = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                dragSeconds = frac * safeDuration
                onScrub(dragSeconds)
              },
            )
          },
    ) {
      val count = barAmplitudes.size
      val slotW = size.width / count
      val barW = (slotW * 0.56f).coerceIn(2.dp.toPx(), 4.dp.toPx())
      val centerY = size.height / 2f
      val maxBarH = size.height * 0.86f
      val minBarH = 4.dp.toPx()
      val radius = CornerRadius(barW / 2f, barW / 2f)
      val playedBars = progress * count
      val liveEnergy = if (isPlaying && waveFeatures != null) (0.75f + 0.35f * waveFeatures.bass).coerceIn(0.65f, 1.15f) else 1f

      for (i in 0 until count) {
        val x = i * slotW + (slotW - barW) / 2f
        val distToHead = abs(i - playedBars)
        val headBoost = if (distToHead < 2.2f) (1f - distToHead / 2.2f) * 0.22f else 0f
        val amp = (barAmplitudes[i] * liveEnergy + headBoost).coerceIn(0.16f, 1f)
        val h = (minBarH + (maxBarH - minBarH) * amp).coerceAtMost(size.height)
        val top = centerY - h / 2f
        val color =
          when {
            i <= playedBars.toInt() -> accentColor
            else -> unplayedColor
          }
        drawRoundRect(
          color = color,
          topLeft = Offset(x, top),
          size = Size(barW, h),
          cornerRadius = radius,
        )
      }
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
        modifier = Modifier.clickable(onClick = onToggleInvertDuration),
      )
    }
  }
}
