// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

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
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Hacker / anime / manga progress styles (owner order 2 Jan 2027): five of
 * each theme for the audio bar and five of each for the video bar. Every
 * style has its own silhouette and head — terminal blocks, falling code,
 * circuit traces, glitch slices, binary digits, star wand, spirit flames,
 * idol lights, mecha gauge, hearts/dragon aura, ink brush, speed lines,
 * comic panels, screentone dots, speech bubble / action burst. Static
 * drawing only (redraws on position/scrub), layered alpha instead of blur,
 * so low-end phones stay smooth. Played range always reads clearly.
 */
internal fun DrawScope.drawThemedProgress(
  styleName: String,
  left: Float,
  right: Float,
  centerY: Float,
  progress: Float,
  stops: List<Color>,
  unplayed: Color,
  headScale: Float,
) {
  val width = (right - left).coerceAtLeast(1f)
  val headX = left + width * progress.coerceIn(0f, 1f)
  val start = stops.first()
  val end = stops.last()
  val mid = stops[stops.size / 2]
  val gradient = Brush.horizontalGradient(stops, startX = left, endX = right)
  val dark = Color(0xFF0B0F16)
  fun dp(v: Float) = v.dp.toPx()
  fun track(heightDp: Float, color: Color = unplayed, y: Float = centerY) {
    drawLine(color, Offset(left, y), Offset(right, y), dp(heightDp), StrokeCap.Round)
  }
  fun played(heightDp: Float, y: Float = centerY) {
    if (headX > left) {
      drawLine(gradient, Offset(left, y), Offset(headX, y), dp(heightDp), StrokeCap.Round)
    }
  }
  fun orb(x: Float = headX, y: Float = centerY, rDp: Float = 6f, color: Color = end) {
    val r = dp(rDp) * headScale
    drawCircle(color.copy(alpha = 0.22f), r * 2.1f, Offset(x, y))
    drawCircle(color, r, Offset(x, y))
    drawCircle(Color.White.copy(alpha = 0.92f), r * 0.36f, Offset(x - r * 0.25f, y - r * 0.25f))
  }
  fun star(cx: Float, cy: Float, r: Float, color: Color) {
    val path = Path()
    for (i in 0 until 10) {
      val angle = -Math.PI / 2 + i * Math.PI / 5
      val radius = if (i % 2 == 0) r else r * 0.45f
      val x = cx + (cos(angle) * radius).toFloat()
      val y = cy + (sin(angle) * radius).toFloat()
      if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
  }
  fun heart(cx: Float, cy: Float, s: Float, color: Color) {
    val path = Path().apply {
      moveTo(cx, cy + s * 0.85f)
      cubicTo(cx - s * 1.5f, cy - s * 0.1f, cx - s * 0.75f, cy - s * 1.25f, cx, cy - s * 0.45f)
      cubicTo(cx + s * 0.75f, cy - s * 1.25f, cx + s * 1.5f, cy - s * 0.1f, cx, cy + s * 0.85f)
      close()
    }
    drawPath(path, color)
  }
  fun flame(cx: Float, cy: Float, s: Float, color: Color, lean: Float) {
    val path = Path().apply {
      moveTo(cx, cy - s * 1.7f)
      cubicTo(cx + s * (0.9f + lean), cy - s * 0.5f, cx + s * 0.8f, cy + s * 0.7f, cx, cy + s)
      cubicTo(cx - s * 0.8f, cy + s * 0.7f, cx - s * 0.7f, cy - s * 0.4f, cx, cy - s * 1.7f)
      close()
    }
    drawPath(path, color.copy(alpha = 0.85f))
    drawCircle(Color.White.copy(alpha = 0.85f), s * 0.32f, Offset(cx, cy + s * 0.35f))
  }

  when (styleName) {
    // ── Hacker ──────────────────────────────────────────────────────────
    "HackerTerminal" -> {
      drawRoundRect(dark.copy(alpha = 0.88f), Offset(left, centerY - dp(11f)), Size(width, dp(22f)), CornerRadius(dp(5f)))
      val cell = dp(11f)
      var x = left + dp(4f)
      var i = 0
      while (x < right - cell) {
        val lit = x + cell / 2 <= headX
        drawRoundRect(
          if (lit) lerp(start, end, (x - left) / width) else Color.White.copy(alpha = 0.14f),
          Offset(x, centerY - dp(4f)), Size(cell - dp(3f), dp(8f)), CornerRadius(dp(1.5f)),
        )
        x += cell; i++
      }
      // Blinking-style cursor block at the head + prompt chevron.
      drawRoundRect(Color.White, Offset(headX - dp(2f), centerY - dp(8f) * headScale), Size(dp(4f), dp(16f) * headScale), CornerRadius(dp(1f)))
      drawLine(end, Offset(left + dp(2f), centerY - dp(6f)), Offset(left + dp(8f), centerY), dp(2.4f), StrokeCap.Round)
      drawLine(end, Offset(left + dp(8f), centerY), Offset(left + dp(2f), centerY + dp(6f)), dp(2.4f), StrokeCap.Round)
    }
    "HackerMatrix" -> {
      track(3f, dark.copy(alpha = 0.55f))
      val cols = 36
      for (c in 0 until cols) {
        val fraction = c.toFloat() / (cols - 1)
        val x = left + width * fraction
        val lit = x <= headX
        val len = 3 + (abs(sin(c * 2.7f)) * 4).toInt()
        for (r in 0 until len) {
          val y = centerY - dp(12f) + r * dp(5.5f)
          val fade = 1f - r.toFloat() / len
          drawRoundRect(
            if (lit) lerp(start, Color.White, fade * 0.5f).copy(alpha = 0.25f + 0.75f * fade)
            else unplayed.copy(alpha = 0.35f * fade),
            Offset(x - dp(1.6f), y), Size(dp(3.2f), dp(4f)), CornerRadius(dp(1f)),
          )
        }
      }
      orb(rDp = 5.5f)
    }
    "HackerCircuit", "HackerHud", "AnimeMechaHud" -> {
      track(2.5f, unplayed.copy(alpha = 0.7f), centerY - dp(8f))
      track(2.5f, unplayed.copy(alpha = 0.7f), centerY + dp(8f))
      played(4.5f)
      val nodes = 12
      for (n in 0 until nodes) {
        val fraction = n.toFloat() / (nodes - 1)
        val x = left + width * fraction
        val up = n % 2 == 0
        val y = centerY + if (up) -dp(8f) else dp(8f)
        val lit = x <= headX
        drawLine(if (lit) mid else unplayed, Offset(x, centerY), Offset(x, y), dp(2f))
        drawCircle(if (lit) end else unplayed, dp(3.4f), Offset(x, y))
        drawCircle(dark.copy(alpha = 0.85f), dp(1.5f), Offset(x, y))
      }
      // HUD bracket frame locking onto the head.
      val bw = dp(13f) * headScale; val bh = dp(15f) * headScale; val arm = dp(6f)
      for (sx in listOf(-1f, 1f)) for (sy in listOf(-1f, 1f)) {
        drawLine(end, Offset(headX + sx * bw, centerY + sy * bh), Offset(headX + sx * (bw - arm), centerY + sy * bh), dp(2.6f), StrokeCap.Round)
        drawLine(end, Offset(headX + sx * bw, centerY + sy * bh), Offset(headX + sx * bw, centerY + sy * (bh - arm)), dp(2.6f), StrokeCap.Round)
      }
      orb(rDp = 4.5f)
    }
    "HackerGlitch" -> {
      track(6f)
      // RGB-split played slices with deterministic offsets.
      val slices = 22
      for (sIdx in 0 until slices) {
        val from = left + width * sIdx / slices
        val to = left + width * (sIdx + 1) / slices
        if (from >= headX) break
        val jitter = sin(sIdx * 12.9898f) * dp(4.5f)
        val sliceEnd = minOf(to, headX)
        drawLine(Color(0xFFFF2E63).copy(alpha = 0.75f), Offset(from, centerY + jitter), Offset(sliceEnd, centerY + jitter), dp(5f), StrokeCap.Round)
        drawLine(Color(0xFF00E5FF).copy(alpha = 0.75f), Offset(from, centerY - jitter), Offset(sliceEnd, centerY - jitter), dp(5f), StrokeCap.Round)
        drawLine(lerp(start, end, sIdx.toFloat() / slices), Offset(from, centerY), Offset(sliceEnd, centerY), dp(5f), StrokeCap.Round)
      }
      drawRoundRect(Color.White, Offset(headX - dp(2.5f), centerY - dp(11f) * headScale), Size(dp(5f), dp(22f) * headScale), CornerRadius(dp(1.5f)))
    }
    "HackerBinary" -> {
      track(3f, unplayed.copy(alpha = 0.6f))
      played(3f)
      val count = 30
      for (i in 0 until count) {
        val fraction = i.toFloat() / (count - 1)
        val x = left + width * fraction
        val lit = x <= headX
        val color = if (lit) lerp(start, end, fraction) else unplayed
        val y = centerY + sin(i * 1.9f) * dp(7f)
        if (i % 2 == 0) { // "1"
          drawLine(color, Offset(x, y - dp(5f)), Offset(x, y + dp(5f)), dp(2.6f), StrokeCap.Round)
          drawLine(color, Offset(x - dp(3f), y - dp(2.5f)), Offset(x, y - dp(5f)), dp(2.2f), StrokeCap.Round)
        } else { // "0"
          drawCircle(color, dp(4.2f), Offset(x, y), style = Stroke(dp(2.4f)))
        }
      }
      orb(rDp = 5f)
    }
    // ── Anime ───────────────────────────────────────────────────────────
    "AnimeStarWand", "AnimeStarlight" -> {
      track(4f)
      played(5f)
      for (i in 0 until 16) {
        val fraction = i.toFloat() / 15
        val x = left + width * fraction
        if (x > headX) break
        star(x, centerY + sin(i * 2.1f) * dp(9f), dp(3f + 2.5f * abs(sin(i * 1.3f))), lerp(start, end, fraction).copy(alpha = 0.9f))
      }
      // Wand: tilted stick + big glowing star head.
      drawLine(mid, Offset(headX - dp(9f), centerY + dp(13f)), Offset(headX, centerY), dp(3.4f), StrokeCap.Round)
      drawCircle(end.copy(alpha = 0.30f), dp(15f) * headScale, Offset(headX, centerY))
      star(headX, centerY, dp(11f) * headScale, end)
      star(headX, centerY, dp(5.5f) * headScale, Color.White)
    }
    "AnimeSpiritFlame" -> {
      track(4f)
      played(4f)
      val count = 14
      for (i in 0 until count) {
        val fraction = i.toFloat() / (count - 1)
        val x = left + width * fraction
        val lit = x <= headX
        flame(
          x, centerY - dp(3f), dp(if (lit) 6.5f else 4.5f),
          if (lit) lerp(start, end, fraction) else unplayed,
          sin(i * 2.4f) * 0.35f,
        )
      }
      flame(headX, centerY - dp(4f), dp(10f) * headScale, end, 0.2f)
    }
    "AnimeIdolStage", "AnimeIdolMarquee" -> {
      drawRoundRect(dark.copy(alpha = 0.72f), Offset(left, centerY - dp(12f)), Size(width, dp(24f)), CornerRadius(dp(7f)))
      played(5f)
      val bulbs = 18
      for (i in 0 until bulbs) {
        val fraction = i.toFloat() / (bulbs - 1)
        val x = left + width * fraction
        val lit = x <= headX
        val color = if (lit) lerp(start, end, fraction) else Color.White.copy(alpha = 0.22f)
        drawCircle(color.copy(alpha = 0.35f), dp(5f), Offset(x, centerY - dp(8.5f)))
        drawCircle(color, dp(2.6f), Offset(x, centerY - dp(8.5f)))
        drawCircle(color, dp(2.6f), Offset(x, centerY + dp(8.5f)))
      }
      // Glow stick head: tilted capsule with bright tip.
      drawLine(mid, Offset(headX - dp(4f), centerY + dp(11f)), Offset(headX + dp(3f), centerY - dp(8f)), dp(5f), StrokeCap.Round)
      orb(headX + dp(3f), centerY - dp(9f), 5f, Color.White)
    }
    "AnimeMechaGauge" -> {
      val segments = 16
      val segW = width / segments
      for (i in 0 until segments) {
        val fraction = (i + 0.5f) / segments
        val lit = fraction <= progress
        val h = dp(7f + 11f * fraction)
        val path = Path().apply {
          val x0 = left + i * segW + dp(1.5f); val x1 = left + (i + 1) * segW - dp(1.5f)
          moveTo(x0, centerY + h / 2); lineTo(x0 + dp(4f), centerY - h / 2)
          lineTo(x1, centerY - h / 2); lineTo(x1 - dp(4f), centerY + h / 2); close()
        }
        drawPath(path, if (lit) lerp(start, end, fraction) else unplayed.copy(alpha = 0.55f))
      }
      // Core diamond head.
      val s = dp(9f) * headScale
      val core = Path().apply {
        moveTo(headX, centerY - s); lineTo(headX + s * 0.7f, centerY)
        lineTo(headX, centerY + s); lineTo(headX - s * 0.7f, centerY); close()
      }
      drawCircle(end.copy(alpha = 0.30f), s * 1.5f, Offset(headX, centerY))
      drawPath(core, end)
      drawCircle(Color.White, dp(2.6f), Offset(headX, centerY))
    }
    "AnimeKawaiiHearts" -> {
      track(5f)
      played(6f)
      for (i in 0 until 13) {
        val fraction = i.toFloat() / 12
        val x = left + width * fraction
        val lit = x <= headX
        heart(
          x, centerY + sin(i * 1.8f) * dp(6f), dp(if (lit) 5.5f else 4f),
          if (lit) lerp(start, end, fraction) else unplayed,
        )
      }
      heart(headX, centerY - dp(2f), dp(9f) * headScale, end)
      drawCircle(Color.White.copy(alpha = 0.9f), dp(2f), Offset(headX - dp(3f), centerY - dp(5f)))
    }
    "AnimeDragonAura" -> {
      track(4f)
      // Coiling aura: two sine ribbons wrapping the track, lit behind head.
      for (ribbon in 0..1) {
        val path = Path()
        val steps = 60
        for (i in 0..steps) {
          val fraction = i.toFloat() / steps
          val x = left + width * fraction
          val y = centerY + sin(fraction * 22f + ribbon * Math.PI.toFloat()) * dp(8f)
          if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, unplayed.copy(alpha = 0.5f), style = Stroke(dp(3f), cap = StrokeCap.Round))
        val litPath = Path()
        val litSteps = (steps * progress).toInt().coerceAtLeast(0)
        for (i in 0..litSteps) {
          val fraction = i.toFloat() / steps
          val x = left + width * fraction
          val y = centerY + sin(fraction * 22f + ribbon * Math.PI.toFloat()) * dp(8f)
          if (i == 0) litPath.moveTo(x, y) else litPath.lineTo(x, y)
        }
        if (litSteps > 0) drawPath(litPath, gradient, style = Stroke(dp(3.6f), cap = StrokeCap.Round))
      }
      flame(headX, centerY - dp(3f), dp(9f) * headScale, end, 0.3f)
    }
    // ── Manga / webtoon ─────────────────────────────────────────────────
    "MangaInkStroke" -> {
      track(3f, unplayed.copy(alpha = 0.6f))
      // Tapered brush stroke: thick in the middle, dry-brush streaks.
      val steps = 40
      for (i in 0 until steps) {
        val from = left + width * i / steps
        val to = left + width * (i + 1) / steps
        if (from >= headX) break
        val t = i.toFloat() / steps
        val thickness = 2.5f + 8f * sin(t * Math.PI.toFloat()).toFloat().coerceAtLeast(0.15f)
        drawLine(lerp(start, end, t), Offset(from, centerY + sin(i * 1.7f) * dp(1.2f)), Offset(minOf(to, headX), centerY), dp(thickness), StrokeCap.Round)
        if (i % 3 == 0) {
          drawLine(end.copy(alpha = 0.45f), Offset(from, centerY - dp(7f)), Offset(minOf(to, headX), centerY - dp(7f)), dp(1.6f), StrokeCap.Round)
        }
      }
      drawCircle(end, dp(6.5f) * headScale, Offset(headX, centerY))
      drawCircle(Color.White, dp(2.2f), Offset(headX - dp(2f), centerY - dp(2f)))
    }
    "MangaSpeedLines", "MangaSpeedFrame" -> {
      track(4f)
      played(5f)
      // Radiating speed lines behind the head, denser near it.
      for (i in 0 until 26) {
        val t = i / 25f
        val x = headX - dp(6f) - t * width * 0.42f
        if (x < left) break
        val spread = dp(3f + 13f * t)
        val alpha = (1f - t) * 0.85f
        drawLine(lerp(end, start, t).copy(alpha = alpha), Offset(x, centerY - spread), Offset(x + dp(10f + 16f * (1f - t)), centerY - spread * 0.55f), dp(2.2f), StrokeCap.Round)
        drawLine(lerp(end, start, t).copy(alpha = alpha), Offset(x, centerY + spread), Offset(x + dp(10f + 16f * (1f - t)), centerY + spread * 0.55f), dp(2.2f), StrokeCap.Round)
      }
      orb(rDp = 6.5f)
    }
    "MangaPanelFrame", "MangaInkPanel" -> {
      val panels = 7
      val panelW = width / panels
      for (i in 0 until panels) {
        val x0 = left + i * panelW + dp(2f)
        val w = panelW - dp(4f)
        val fraction = (i + 1).toFloat() / panels
        val fill = ((progress - i.toFloat() / panels) * panels).coerceIn(0f, 1f)
        drawRoundRect(dark.copy(alpha = 0.80f), Offset(x0, centerY - dp(11f)), Size(w, dp(22f)), CornerRadius(dp(3f)))
        if (fill > 0f) {
          drawRoundRect(lerp(start, end, fraction), Offset(x0, centerY - dp(11f)), Size(w * fill, dp(22f)), CornerRadius(dp(3f)))
        }
        drawRoundRect(Color.White.copy(alpha = 0.92f), Offset(x0, centerY - dp(11f)), Size(w, dp(22f)), CornerRadius(dp(3f)), style = Stroke(dp(2.2f)))
        // Panel corner ticks.
        drawLine(Color.White.copy(alpha = 0.9f), Offset(x0, centerY - dp(11f)), Offset(x0 + dp(7f), centerY - dp(11f)), dp(3.4f))
      }
      orb(rDp = 5.5f)
    }
    "MangaScreentone" -> {
      val cols = 34
      for (row in -1..1) {
        for (c in 0 until cols) {
          val fraction = c.toFloat() / (cols - 1)
          val x = left + width * fraction + if (row == 0) 0f else dp(4f)
          if (x > right) continue
          val lit = x <= headX
          val r = dp(1.2f + 2.6f * fraction) * if (row == 0) 1.25f else 0.85f
          drawCircle(
            if (lit) lerp(start, end, fraction) else unplayed.copy(alpha = 0.55f),
            r, Offset(x, centerY + row * dp(8f)),
          )
        }
      }
      orb(rDp = 6f)
    }
    "MangaSpeechBubble", "MangaSpeechCaption" -> {
      track(5f)
      played(6f)
      // Speech bubble riding above the head with a tail to the exact point.
      val bubbleW = dp(34f) * headScale; val bubbleH = dp(21f) * headScale
      val bubbleLeft = (headX - bubbleW / 2f).coerceIn(left, right - bubbleW)
      val bubbleTop = (centerY - bubbleH - dp(9f)).coerceAtLeast(dp(1f))
      val tail = Path().apply {
        moveTo(headX - dp(4f), bubbleTop + bubbleH - dp(2f))
        lineTo(headX, centerY - dp(3f))
        lineTo(headX + dp(5f), bubbleTop + bubbleH - dp(2f))
        close()
      }
      drawPath(tail, Color.White)
      drawRoundRect(Color.White, Offset(bubbleLeft, bubbleTop), Size(bubbleW, bubbleH), CornerRadius(bubbleH / 2f))
      drawRoundRect(end, Offset(bubbleLeft, bubbleTop), Size(bubbleW, bubbleH), CornerRadius(bubbleH / 2f), style = Stroke(dp(2.2f)))
      for (d in 0..2) {
        drawCircle(end, dp(2.4f), Offset(bubbleLeft + bubbleW * (0.32f + d * 0.18f), bubbleTop + bubbleH / 2f))
      }
      orb(rDp = 5f)
    }
    "MangaActionBurst" -> {
      track(4f)
      played(5f)
      // Burst rays exploding from the playhead.
      for (i in 0 until 18) {
        val angle = i / 18f * Math.PI.toFloat() * 2f
        val inner = dp(8f) * headScale
        val outer = dp(if (i % 2 == 0) 19f else 13f) * headScale
        drawLine(
          lerp(start, end, i / 18f).copy(alpha = 0.9f),
          Offset(headX + cos(angle) * inner, centerY + sin(angle) * inner * 0.72f),
          Offset(headX + cos(angle) * outer, centerY + sin(angle) * outer * 0.72f),
          dp(2.6f), StrokeCap.Round,
        )
      }
      orb(rDp = 6.5f)
    }
    else -> {
      track(5f)
      played(6f)
      orb()
    }
  }
}
