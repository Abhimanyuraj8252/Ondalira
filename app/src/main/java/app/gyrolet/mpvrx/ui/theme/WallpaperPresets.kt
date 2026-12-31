/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.theme

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import app.gyrolet.mpvrx.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

/**
 * Wallpapers that are drawn in code, so no image assets are needed.
 *
 * A preset is stored in preferences as `preset:<id>` (see [WallpaperPreset.uri]) and turned into a
 * bitmap on demand by [createWallpaperPresetBitmap]. The same [drawWallpaperPreset] function is used
 * for the small picker cards, so the card always matches the real wallpaper.
 */
enum class WallpaperPreset(
  val id: String,
  @StringRes val labelRes: Int,
) {
  Aurora("aurora", R.string.wallpaper_preset_aurora),
  Sunset("sunset", R.string.wallpaper_preset_sunset),
  Ocean("ocean", R.string.wallpaper_preset_ocean),
  Midnight("midnight", R.string.wallpaper_preset_midnight),
  Mist("mist", R.string.wallpaper_preset_mist),
  Blossom("blossom", R.string.wallpaper_preset_blossom),
  CreamDawn("cream_dawn", R.string.wallpaper_preset_cream_dawn),
  WarmSand("warm_sand", R.string.wallpaper_preset_warm_sand),
  MintLight("mint_light", R.string.wallpaper_preset_mint_light),
  RoseLight("rose_light", R.string.wallpaper_preset_rose_light),
  NavyWaves("navy_waves", R.string.wallpaper_preset_navy_waves),
  DeepOceanGlass("deep_ocean_glass", R.string.wallpaper_preset_deep_ocean_glass),
  CoralDusk("coral_dusk", R.string.wallpaper_preset_coral_dusk),
  VioletNight("violet_night", R.string.wallpaper_preset_violet_night),
  AmberGlow("amber_glow", R.string.wallpaper_preset_amber_glow),
  TealAurora("teal_aurora", R.string.wallpaper_preset_teal_aurora),
  GraySlate("gray_slate", R.string.wallpaper_preset_gray_slate),
  GraphiteMist("graphite_mist", R.string.wallpaper_preset_graphite_mist),
  ;

  val uri: String get() = PREFIX + id

  companion object {
    const val PREFIX = "preset:"

    fun isPresetUri(uri: String): Boolean = uri.startsWith(PREFIX, ignoreCase = true)

    fun fromUri(uri: String): WallpaperPreset? = entries.firstOrNull { uri.equals(it.uri, ignoreCase = true) }
  }
}

private const val PRESET_WIDTH_PX = 1080
private const val PRESET_HEIGHT_PX = 2340

fun createWallpaperPresetBitmap(
  preset: WallpaperPreset,
  width: Int = PRESET_WIDTH_PX,
  height: Int = PRESET_HEIGHT_PX,
): Bitmap {
  val image = ImageBitmap(width, height)
  CanvasDrawScope().draw(
    density = Density(1f),
    layoutDirection = LayoutDirection.Ltr,
    canvas = ComposeCanvas(image),
    size = Size(width.toFloat(), height.toFloat()),
  ) {
    drawWallpaperPreset(preset)
  }
  return image.asAndroidBitmap()
}

fun DrawScope.drawWallpaperPreset(preset: WallpaperPreset) {
  when (preset) {
    WallpaperPreset.Aurora -> drawAurora()
    WallpaperPreset.Sunset -> drawSunset()
    WallpaperPreset.Ocean -> drawOcean()
    WallpaperPreset.Midnight -> drawMidnight()
    WallpaperPreset.Mist -> drawMist()
    WallpaperPreset.Blossom -> drawBlossom()
    WallpaperPreset.CreamDawn -> drawCreamDawn()
    WallpaperPreset.WarmSand -> drawWarmSand()
    WallpaperPreset.MintLight -> drawMintLight()
    WallpaperPreset.RoseLight -> drawRoseLight()
    WallpaperPreset.NavyWaves -> drawNavyWaves()
    WallpaperPreset.DeepOceanGlass -> drawDeepOceanGlass()
    WallpaperPreset.CoralDusk -> drawCoralDusk()
    WallpaperPreset.VioletNight -> drawVioletNight()
    WallpaperPreset.AmberGlow -> drawAmberGlow()
    WallpaperPreset.TealAurora -> drawTealAurora()
    WallpaperPreset.GraySlate -> drawGraySlate()
    WallpaperPreset.GraphiteMist -> drawGraphiteMist()
  }
}

private fun DrawScope.glow(
  color: Color,
  cx: Float,
  cy: Float,
  radius: Float,
  alpha: Float,
) {
  drawCircle(
    brush =
      Brush.radialGradient(
        colors = listOf(color.copy(alpha = alpha), color.copy(alpha = alpha * 0.35f), Color.Transparent),
        center = Offset(cx, cy),
        radius = radius,
      ),
    radius = radius,
    center = Offset(cx, cy),
  )
}

private fun waveAt(
  t: Float,
  freqA: Float,
  phaseA: Float,
  freqB: Float,
  phaseB: Float,
): Float =
  0.65f * sin((t * freqA * 2f * PI + phaseA).toFloat()) +
    0.35f * sin((t * freqB * 2f * PI + phaseB).toFloat())

/** Filled silhouette with a soft rolling ridge line. */
private fun DrawScope.ridge(
  baseY: Float,
  amplitude: Float,
  freqA: Float,
  phaseA: Float,
  freqB: Float,
  phaseB: Float,
  brush: Brush,
) {
  val path = Path()
  val steps = 60
  path.moveTo(0f, size.height)
  for (i in 0..steps) {
    val t = i / steps.toFloat()
    val wave = waveAt(t, freqA, phaseA, freqB, phaseB)
    path.lineTo(t * size.width, baseY - amplitude * wave)
  }
  path.lineTo(size.width, size.height)
  path.close()
  drawPath(path, brush)
}

/** Small round stars, thinning out towards [maxY] so they fade into the horizon. */
private fun DrawScope.stars(
  seed: Int,
  count: Int,
  maxY: Float,
  minAlpha: Float = 0.3f,
  tint: Color = Color.White,
) {
  val unit = size.width / 1080f
  val random = Random(seed)
  repeat(count) {
    val x = random.nextFloat() * size.width
    val y = random.nextFloat() * maxY
    val r = (0.7f + random.nextFloat() * 2.4f) * unit
    val a = minAlpha + random.nextFloat() * (1f - minAlpha)
    val fade = 1f - (y / maxY) * 0.6f
    drawCircle(tint.copy(alpha = (a * fade).coerceIn(0f, 1f)), radius = r, center = Offset(x, y))
  }
}

/** Three stacked triangles, base at [baseY], used as tree silhouettes on the ridges. */
private fun DrawScope.pine(
  cx: Float,
  baseY: Float,
  height: Float,
  color: Color,
) {
  for (tier in 0 until 3) {
    val top = baseY - height + height * 0.26f * tier
    val bottom = top + height * 0.46f
    val halfWidth = height * (0.11f + 0.04f * tier)
    val path = Path()
    path.moveTo(cx, top)
    path.lineTo(cx + halfWidth, bottom)
    path.lineTo(cx - halfWidth, bottom)
    path.close()
    drawPath(path, color)
  }
}

/** Scatters [pine]s along the same wave a [ridge] with these parameters follows. */
private fun DrawScope.pinesAlongRidge(
  baseY: Float,
  amplitude: Float,
  freqA: Float,
  phaseA: Float,
  freqB: Float,
  phaseB: Float,
  seed: Int,
  count: Int,
  minHeight: Float,
  maxHeight: Float,
  color: Color,
) {
  val random = Random(seed)
  repeat(count) {
    val t = random.nextFloat()
    val height = minHeight + random.nextFloat() * (maxHeight - minHeight)
    val ridgeY = baseY - amplitude * waveAt(t, freqA, phaseA, freqB, phaseB)
    pine(t * size.width, ridgeY + height * 0.06f, height, color)
  }
}

/** Soft cones of light fanning out from ([cx], [cy]); [angles] are degrees from straight down. */
private fun DrawScope.lightBeams(
  cx: Float,
  cy: Float,
  length: Float,
  angles: List<Float>,
  spread: Float,
  color: Color,
  alpha: Float,
) {
  angles.forEach { degrees ->
    val radians = degrees * (PI / 180.0)
    val dirX = sin(radians).toFloat()
    val dirY = cos(radians).toFloat()
    val endX = cx + dirX * length
    val endY = cy + dirY * length
    val path = Path()
    path.moveTo(cx, cy)
    path.lineTo(endX + dirY * spread, endY - dirX * spread)
    path.lineTo(endX - dirY * spread, endY + dirX * spread)
    path.close()
    drawPath(
      path,
      Brush.linearGradient(
        listOf(color.copy(alpha = alpha), Color.Transparent),
        start = Offset(cx, cy),
        end = Offset(endX, endY),
      ),
    )
  }
}

/** Horizontal band of haze that fades in and out, sitting between two ridges. */
private fun DrawScope.fogBand(
  y: Float,
  thickness: Float,
  alpha: Float,
) {
  drawRect(
    brush =
      Brush.verticalGradient(
        listOf(Color.Transparent, Color(0xFFD5F2E4).copy(alpha = alpha), Color.Transparent),
        startY = y,
        endY = y + thickness,
      ),
    topLeft = Offset(0f, y),
    size = Size(size.width, thickness),
  )
}

/** Smooth pseudo-random value in 0..1 that varies along [t] (0..1); a/b/c pick the pattern. */
private fun noise01(
  t: Float,
  a: Float,
  b: Float,
  c: Float,
): Float =
  0.5f +
    0.5f *
    (
      0.5f * sin(t * a * 6.2832f + b) +
        0.3f * sin(t * (a * 2.3f + 1f) * 6.2832f + c) +
        0.2f * sin(t * (a * 4.1f + 2f) * 6.2832f + b * 2f + c)
    )

/** A few larger stars with a soft halo. Each entry is (x fraction, y fraction, radius in 1080p px). */
private fun DrawScope.brightStars(stars: List<Triple<Float, Float, Float>>) {
  val unit = size.width / 1080f
  stars.forEach { (fx, fy, radius) ->
    val x = size.width * fx
    val y = size.height * fy
    glow(Color(0xFFCFE8FF), x, y, radius * unit * 7f, 0.30f)
    drawCircle(Color.White, radius = radius * unit, center = Offset(x, y))
  }
}

/**
 * One aurora curtain, drawn as many thin vertical strips that share a single gradient (bright and
 * sharp at the bottom, fading upwards). Each strip is scaled to its own height and alpha, which
 * gives the streaky, folded look of a real aurora.
 */
private fun DrawScope.auroraCurtain(
  baseY: Float,
  amplitude: Float,
  maxHeight: Float,
  freqA: Float,
  phaseA: Float,
  freqB: Float,
  phaseB: Float,
  top: Color,
  mid: Color,
  low: Color,
  alpha: Float,
  seed: Float,
  strips: Int = 240,
) {
  val brush =
    Brush.verticalGradient(
      0f to top.copy(alpha = 0f),
      0.30f to top.copy(alpha = 0.16f),
      0.62f to mid.copy(alpha = 0.42f),
      0.90f to low.copy(alpha = 0.85f),
      1f to low.copy(alpha = 0.95f),
      startY = -maxHeight,
      endY = 0f,
    )
  val stripWidth = size.width / strips
  for (i in 0 until strips) {
    val t = (i + 0.5f) / strips
    val baseline = baseY - amplitude * waveAt(t, freqA, phaseA, freqB, phaseB)
    val stripHeight = maxHeight * (0.30f + 0.70f * noise01(t, 2.2f, seed, seed * 1.7f))
    val stripAlpha = alpha * (0.55f + 0.45f * noise01(t, 6.0f, seed * 2.1f, seed * 0.3f))
    withTransform({
      translate(t * size.width - stripWidth / 2f, baseline)
      scale(1f, stripHeight / maxHeight, pivot = Offset.Zero)
    }) {
      drawRect(
        brush = brush,
        topLeft = Offset(0f, -maxHeight),
        size = Size(stripWidth + 1.2f, maxHeight + 2f),
        alpha = stripAlpha,
      )
    }
  }
}

/** Jagged mountain range: [count] peaks along the width, each with a sharp summit. */
private fun DrawScope.jaggedRange(
  baseY: Float,
  amplitude: Float,
  seed: Int,
  count: Int,
  brush: Brush,
) {
  val random = Random(seed)
  val xs = FloatArray(count + 1) { it / count.toFloat() }
  val ys = FloatArray(count + 1) { baseY - amplitude * (0.25f + 0.75f * random.nextFloat()) }
  val path = Path()
  path.moveTo(0f, size.height)
  path.lineTo(0f, ys[0])
  for (i in 1..count) {
    val summitX = (xs[i - 1] + xs[i]) / 2f + (random.nextFloat() - 0.5f) / count * 0.5f
    val summitY = minOf(ys[i - 1], ys[i]) - amplitude * (0.15f + 0.45f * random.nextFloat())
    path.lineTo(summitX * size.width, summitY)
    path.lineTo(xs[i] * size.width, ys[i])
  }
  path.lineTo(size.width, size.height)
  path.close()
  drawPath(path, brush)
}

private fun DrawScope.drawAurora() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF02040F),
      0.45f to Color(0xFF061336),
      0.78f to Color(0xFF0A2E4A),
      1f to Color(0xFF0B3B48),
    ),
  )
  stars(seed = 11, count = 170, maxY = h * 0.62f)
  brightStars(
    listOf(
      Triple(0.14f, 0.070f, 3.4f),
      Triple(0.83f, 0.120f, 3.0f),
      Triple(0.55f, 0.045f, 2.6f),
      Triple(0.32f, 0.200f, 2.8f),
      Triple(0.90f, 0.290f, 2.4f),
      Triple(0.08f, 0.310f, 2.6f),
    ),
  )
  // Light pooling behind the curtains.
  glow(Color(0xFF2AF5B0), w * 0.40f, h * 0.50f, w * 0.95f, 0.28f)
  glow(Color(0xFF7B5CFF), w * 0.85f, h * 0.40f, w * 0.70f, 0.22f)
  auroraCurtain(
    baseY = h * 0.60f,
    amplitude = h * 0.050f,
    maxHeight = h * 0.36f,
    freqA = 0.8f,
    phaseA = 0.7f,
    freqB = 1.9f,
    phaseB = 2.1f,
    top = Color(0xFF8A5CFF),
    mid = Color(0xFF2AF5B0),
    low = Color(0xFF7CFFC8),
    alpha = 0.70f,
    seed = 1.3f,
  )
  auroraCurtain(
    baseY = h * 0.66f,
    amplitude = h * 0.045f,
    maxHeight = h * 0.30f,
    freqA = 1.2f,
    phaseA = 3.9f,
    freqB = 2.6f,
    phaseB = 0.6f,
    top = Color(0xFFFF6BD6),
    mid = Color(0xFF6C7CFF),
    low = Color(0xFF3BE0FF),
    alpha = 0.50f,
    seed = 4.1f,
  )
  auroraCurtain(
    baseY = h * 0.55f,
    amplitude = h * 0.040f,
    maxHeight = h * 0.20f,
    freqA = 0.7f,
    phaseA = 5.0f,
    freqB = 2.4f,
    phaseB = 1.4f,
    top = Color(0xFF6B7CFF),
    mid = Color(0xFF29D6F6),
    low = Color(0xFF6BFFD0),
    alpha = 0.42f,
    seed = 7.7f,
  )
  // Faint reflection of the aurora on a lake.
  val lakeGlow = Color(0xFF2AF5B0)
  drawRect(
    brush =
      Brush.verticalGradient(
        0f to lakeGlow.copy(alpha = 0f),
        0.5f to lakeGlow.copy(alpha = 0.10f),
        1f to lakeGlow.copy(alpha = 0f),
        startY = h * 0.80f,
        endY = h * 0.92f,
      ),
    topLeft = Offset(0f, h * 0.80f),
    size = Size(w, h * 0.12f),
  )
  // Far range, near range, then the treeline.
  jaggedRange(
    baseY = h * 0.79f,
    amplitude = h * 0.075f,
    seed = 5,
    count = 9,
    brush = Brush.verticalGradient(listOf(Color(0xFF123048), Color(0xFF08182A)), startY = h * 0.70f, endY = h * 0.86f),
  )
  jaggedRange(
    baseY = h * 0.865f,
    amplitude = h * 0.060f,
    seed = 8,
    count = 7,
    brush = Brush.verticalGradient(listOf(Color(0xFF06141D), Color(0xFF030A10)), startY = h * 0.80f, endY = h * 0.93f),
  )
  ridge(
    baseY = h * 0.925f,
    amplitude = h * 0.018f,
    freqA = 1.3f,
    phaseA = 0.4f,
    freqB = 3.0f,
    phaseB = 1.1f,
    brush = Brush.verticalGradient(listOf(Color(0xFF02070C), Color(0xFF010306)), startY = h * 0.90f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.925f,
    amplitude = h * 0.018f,
    freqA = 1.3f,
    phaseA = 0.4f,
    freqB = 3.0f,
    phaseB = 1.1f,
    seed = 32,
    count = 22,
    minHeight = h * 0.028f,
    maxHeight = h * 0.060f,
    color = Color(0xFF02070C),
  )
}

private fun DrawScope.drawSunset() {
  val w = size.width
  val h = size.height
  val horizon = h * 0.62f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF1B1140),
      0.35f to Color(0xFF6A1B9A),
      0.55f to Color(0xFFE8546B),
      0.68f to Color(0xFFFFB35C),
      0.68f to Color(0xFF2A1240),
      1f to Color(0xFF120824),
    ),
  )
  glow(Color(0xFFFFE29A), w * 0.5f, horizon, w * 0.75f, 0.75f)
  drawCircle(Color(0xFFFFF3C4), radius = w * 0.13f, center = Offset(w * 0.5f, horizon - w * 0.02f))
  ridge(
    baseY = horizon + h * 0.03f,
    amplitude = h * 0.04f,
    freqA = 1.5f,
    phaseA = 0.2f,
    freqB = 3.4f,
    phaseB = 2.0f,
    brush = Brush.verticalGradient(listOf(Color(0xFF3A1650), Color(0xFF1A0B2C)), startY = horizon, endY = h),
  )
  ridge(
    baseY = h * 0.80f,
    amplitude = h * 0.05f,
    freqA = 1.1f,
    phaseA = 2.4f,
    freqB = 2.3f,
    phaseB = 0.6f,
    brush = Brush.verticalGradient(listOf(Color(0xFF241038), Color(0xFF0B0416)), startY = h * 0.75f, endY = h),
  )
}

/** Underwater scene: light from the surface, drifting bubbles and kelp on a dark seabed. */
private fun DrawScope.drawOcean() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF46D2DC),
      0.16f to Color(0xFF1AA3C6),
      0.42f to Color(0xFF0B66A6),
      0.72f to Color(0xFF073A78),
      1f to Color(0xFF021535),
    ),
  )
  val lightX = w * 0.74f
  val lightY = -h * 0.05f
  glow(Color(0xFFD6FBFF), lightX, -h * 0.03f, w * 1.0f, 0.60f)
  val rayColor = Color(0xFFE6FDFF)
  lightBeams(lightX, lightY, h * 0.95f, listOf(-52f, -36f, -22f, -9f, 4f, 16f, 28f), w * 0.14f, rayColor, 0.10f)
  lightBeams(lightX, lightY, h * 0.80f, listOf(-44f, -28f, -15f, -2f, 10f, 22f), w * 0.05f, rayColor, 0.12f)
  lightBeams(lightX, lightY, h * 0.60f, listOf(-31f, -6f, 14f), w * 0.02f, rayColor, 0.14f)

  // Floating plankton.
  val plankton = Random(3)
  repeat(70) {
    val x = plankton.nextFloat() * w
    val y = plankton.nextFloat() * h * 0.85f
    val a = 0.12f + 0.25f * plankton.nextFloat()
    val r = (0.8f + 1.8f * plankton.nextFloat()) * unit
    drawCircle(rayColor.copy(alpha = a), radius = r, center = Offset(x, y))
  }

  // Bubbles: a soft ring with a small highlight.
  val bubbles = Random(14)
  repeat(30) {
    val cx = (0.12f + 0.80f * bubbles.nextFloat()) * w
    val cy = h * (0.10f + 0.78f * bubbles.nextFloat().pow(1.2f))
    val squared = bubbles.nextFloat()
    val r = (5f + 20f * squared * squared) * unit
    val ring =
      Brush.radialGradient(
        0f to Color.White.copy(alpha = 0f),
        0.62f to Color.White.copy(alpha = 0.06f),
        0.90f to Color.White.copy(alpha = 0.55f),
        1f to Color.White.copy(alpha = 0f),
        center = Offset(cx, cy),
        radius = r,
      )
    drawCircle(ring, radius = r, center = Offset(cx, cy))
    drawCircle(Color.White.copy(alpha = 0.7f), radius = r * 0.16f, center = Offset(cx - r * 0.35f, cy - r * 0.38f))
  }

  // Seabed dunes with kelp swaying in front of the far one.
  ridge(
    baseY = h * 0.86f,
    amplitude = h * 0.030f,
    freqA = 1.0f,
    phaseA = 2.0f,
    freqB = 2.4f,
    phaseB = 0.5f,
    brush =
      Brush.verticalGradient(
        listOf(Color(0xFF0B5E8C).copy(alpha = 0.85f), Color(0xFF04264B).copy(alpha = 0.95f)),
        startY = h * 0.82f,
        endY = h,
      ),
  )
  val kelp = Random(21)
  for (i in 0 until 9) {
    val baseX = (0.04f + 0.92f * (i + kelp.nextFloat() * 0.6f) / 9f) * w
    val baseY = h * (0.90f + 0.03f * kelp.nextFloat())
    val height = h * (0.10f + 0.16f * kelp.nextFloat())
    val sway = (30f + 50f * kelp.nextFloat()) * unit * (if (i % 2 == 1) 1f else -1f)
    val color = lerp(Color(0xFF0E6B62), Color(0xFF2BA37A), kelp.nextFloat()).copy(alpha = 0.9f)
    val p0 = Offset(baseX, baseY)
    val p1 = Offset(baseX + sway * 0.9f, baseY - height * 0.35f)
    val p2 = Offset(baseX - sway * 0.7f, baseY - height * 0.70f)
    val p3 = Offset(baseX + sway * 0.4f, baseY - height)
    drawTaperedCurve(color, 14f * unit, 4f * unit, 26) { bezierPoint(p0, p1, p2, p3, it) }
  }
  ridge(
    baseY = h * 0.93f,
    amplitude = h * 0.022f,
    freqA = 1.4f,
    phaseA = 0.6f,
    freqB = 3.1f,
    phaseB = 1.7f,
    brush = Brush.verticalGradient(listOf(Color(0xFF031B3A), Color(0xFF010A1E)), startY = h * 0.90f, endY = h),
  )
}

private fun DrawScope.drawMidnight() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(listOf(Color(0xFF02030A), Color(0xFF0B1030), Color(0xFF1B1F4B))),
  )
  val unit = w / 1080f
  val random = Random(7)
  repeat(170) {
    val x = random.nextFloat() * w
    val y = random.nextFloat() * h * 0.85f
    val r = (0.7f + random.nextFloat() * 2.6f) * unit
    val a = 0.35f + random.nextFloat() * 0.65f
    drawCircle(Color.White.copy(alpha = a), radius = r, center = Offset(x, y))
  }
  glow(Color(0xFFFFF6D5), w * 0.72f, h * 0.19f, w * 0.45f, 0.35f)
  drawCircle(Color(0xFFFFF6E0), radius = w * 0.06f, center = Offset(w * 0.72f, h * 0.19f))
  drawCircle(Color(0xFF0B1030).copy(alpha = 0.55f), radius = w * 0.05f, center = Offset(w * 0.745f, h * 0.185f))
  ridge(
    baseY = h * 0.93f,
    amplitude = h * 0.025f,
    freqA = 1.0f,
    phaseA = 1.0f,
    freqB = 2.2f,
    phaseB = 0.3f,
    brush = Brush.verticalGradient(listOf(Color(0xFF0A0D24), Color(0xFF02030A)), startY = h * 0.9f, endY = h),
  )
}

private class MistLayer(
  val y: Float,
  val color: Color,
  val alpha: Float,
)

private fun DrawScope.drawMist() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF061A1E),
      0.30f to Color(0xFF12423F),
      0.52f to Color(0xFF3E8C7C),
      0.74f to Color(0xFF9ED4BE),
      1f to Color(0xFFB8E6D2),
    ),
  )
  stars(seed = 5, count = 90, maxY = h * 0.34f, minAlpha = 0.2f)

  // Pale sun low in the haze, with light fanning out of it.
  val sunX = w * 0.72f
  val sunY = h * 0.31f
  glow(Color(0xFFEFFFF6), sunX, sunY, w * 0.62f, 0.50f)
  lightBeams(
    cx = sunX,
    cy = sunY,
    length = h * 0.62f,
    angles = listOf(-38f, -24f, -12f, 0f, 11f, 23f, 36f),
    spread = w * 0.06f,
    color = Color(0xFFEFFFF6),
    alpha = 0.16f,
  )
  drawCircle(Color(0xFFF4FFF8).copy(alpha = 0.90f), radius = w * 0.05f, center = Offset(sunX, sunY))

  val layers =
    listOf(
      MistLayer(0.42f, Color(0xFF7FBFAA), 0.55f),
      MistLayer(0.50f, Color(0xFF5AA090), 0.65f),
      MistLayer(0.58f, Color(0xFF3F8677), 0.78f),
      MistLayer(0.67f, Color(0xFF2B6A5F), 0.88f),
      MistLayer(0.76f, Color(0xFF1B4F49), 0.95f),
      MistLayer(0.86f, Color(0xFF0E322F), 1.00f),
    )
  layers.forEachIndexed { index, layer ->
    val amplitude = h * (0.05f - 0.005f * index)
    val freqA = 1.1f + 0.35f * index
    val phaseA = index * 1.7f
    val freqB = 2.4f + 0.5f * index
    val phaseB = index * 0.9f + 0.5f
    ridge(
      baseY = h * layer.y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush =
        Brush.verticalGradient(
          listOf(layer.color.copy(alpha = layer.alpha), Color(0xFF071B1A).copy(alpha = layer.alpha)),
          startY = h * (layer.y - 0.06f),
          endY = h,
        ),
    )
    // Trees only on the three nearest ridges, hazier the further back they are.
    if (index >= layers.size - 3) {
      pinesAlongRidge(
        baseY = h * layer.y,
        amplitude = amplitude,
        freqA = freqA,
        phaseA = phaseA,
        freqB = freqB,
        phaseB = phaseB,
        seed = 40 + index,
        count = 10 + 3 * (index - (layers.size - 3)),
        minHeight = h * (0.012f + 0.004f * (index - (layers.size - 3))),
        maxHeight = h * (0.022f + 0.008f * (index - (layers.size - 3))),
        color = lerp(layer.color, Color(0xFF071B1A), 0.55f).copy(alpha = layer.alpha),
      )
    }
    // Haze pooling between this ridge and the next one.
    if (index < layers.lastIndex) {
      fogBand(y = h * layer.y + h * 0.02f, thickness = h * 0.11f, alpha = 0.20f + 0.03f * index)
    }
  }
}

private fun DrawScope.drawBlossom() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFF3B8D1),
      0.45f to Color(0xFFE087AC),
      1f to Color(0xFF6E5A96),
    ),
  )
  glow(Color(0xFFFF6FA0), w * 0.12f, h * 0.16f, w * 0.90f, 0.42f)
  glow(Color(0xFFFF9E5C), w * 0.95f, h * 0.52f, w * 0.85f, 0.34f)
  glow(Color(0xFF7C5FCF), w * 0.22f, h * 0.88f, w * 0.95f, 0.40f)

  // Out-of-focus light spots (kept subtle so they don't wash out foreground UI/text).
  val bokeh = Random(9)
  repeat(8) {
    val color = if (bokeh.nextBoolean()) Color(0xFFFFE3EF) else Color(0xFFFF8FB6)
    glow(
      color,
      bokeh.nextFloat() * w,
      h * (0.25f + 0.70f * bokeh.nextFloat()),
      (40f + bokeh.nextFloat() * 80f) * unit,
      0.07f + bokeh.nextFloat() * 0.06f,
    )
  }
  // A few soft, blurred blossoms in the far distance for depth.
  softBlossom(w * -0.02f, h * 0.30f, w * 0.22f, 20f, 0.30f)
  softBlossom(w * 1.02f, h * 0.70f, w * 0.26f, 200f, 0.26f)
  softBlossom(w * 0.12f, h * 0.93f, w * 0.20f, 75f, 0.24f)

  drawSakuraBranch()
  drawFallingPetals()
}

/** An unfocused, translucent blossom used only for background depth (no stem or stamens). */
private fun DrawScope.softBlossom(
  cx: Float,
  cy: Float,
  r: Float,
  rotation: Float,
  alpha: Float,
) {
  val center = Offset(cx, cy)
  val brush =
    Brush.radialGradient(
      colors =
        listOf(
          Color(0xFFFF7FA8).copy(alpha = alpha),
          Color(0xFFFFB3CB).copy(alpha = alpha * 0.8f),
          Color(0xFFFFEAF1).copy(alpha = alpha * 0.35f),
        ),
      center = center,
      radius = r * 1.05f,
    )
  for (i in 0 until 5) {
    rotate(rotation + i * 72f, center) {
      drawPath(petalPath(cx, cy, r), brush)
    }
  }
}

private fun bezierPoint(
  p0: Offset,
  p1: Offset,
  p2: Offset,
  p3: Offset,
  t: Float,
): Offset {
  val u = 1f - t
  val a = u * u * u
  val b = 3f * u * u * t
  val c = 3f * u * t * t
  val d = t * t * t
  return Offset(
    a * p0.x + b * p1.x + c * p2.x + d * p3.x,
    a * p0.y + b * p1.y + c * p2.y + d * p3.y,
  )
}

private fun quadPoint(
  p0: Offset,
  control: Offset,
  p1: Offset,
  t: Float,
): Offset {
  val u = 1f - t
  return Offset(
    u * u * p0.x + 2f * u * t * control.x + t * t * p1.x,
    u * u * p0.y + 2f * u * t * control.y + t * t * p1.y,
  )
}

/** Draws a curve as short round-capped segments whose width tapers from [startWidth] to [endWidth]. */
private fun DrawScope.drawTaperedCurve(
  color: Color,
  startWidth: Float,
  endWidth: Float,
  steps: Int = 22,
  point: (Float) -> Offset,
) {
  var previous = point(0f)
  for (i in 1..steps) {
    val s = i / steps.toFloat()
    val next = point(s)
    drawLine(color, previous, next, strokeWidth = startWidth + (endWidth - startWidth) * s, cap = StrokeCap.Round)
    previous = next
  }
}

/** A petal pointing up from ([cx], [cy]) with a small notch in its tip. */
private fun petalPath(
  cx: Float,
  cy: Float,
  r: Float,
): Path {
  val path = Path()
  path.moveTo(cx, cy)
  path.cubicTo(cx - r * 0.85f, cy - r * 0.30f, cx - r * 0.60f, cy - r * 1.05f, cx - r * 0.10f, cy - r * 0.98f)
  path.lineTo(cx, cy - r * 0.86f)
  path.lineTo(cx + r * 0.10f, cy - r * 0.98f)
  path.cubicTo(cx + r * 0.60f, cy - r * 1.05f, cx + r * 0.85f, cy - r * 0.30f, cx, cy)
  path.close()
  return path
}

private fun DrawScope.sakuraFlower(
  cx: Float,
  cy: Float,
  r: Float,
  rotation: Float,
) {
  val center = Offset(cx, cy)
  glow(Color(0xFFFF8FB1), cx, cy, r * 2.2f, 0.18f)
  val petalBrush =
    Brush.radialGradient(
      colors = listOf(Color(0xFFFF6F9C), Color(0xFFFFB3CB), Color(0xFFFFEAF1)),
      center = center,
      radius = r * 1.05f,
    )
  for (i in 0 until 5) {
    rotate(rotation + i * 72f, center) {
      val petal = petalPath(cx, cy, r)
      drawPath(petal, petalBrush)
      drawPath(petal, Color(0xFFFF8FB1).copy(alpha = 0.55f), style = Stroke(width = r * 0.03f))
    }
  }
  for (i in 0 until 6) {
    val angle = (rotation + i * 60f + 20f) * (PI / 180.0)
    val end = Offset(cx + (sin(angle) * r * 0.42f).toFloat(), cy - (cos(angle) * r * 0.42f).toFloat())
    drawLine(Color(0xFFE0457B).copy(alpha = 0.9f), center, end, strokeWidth = r * 0.035f)
    drawCircle(Color(0xFFFFD27A), radius = r * 0.06f, center = end)
  }
  drawCircle(Color(0xFFD6336C).copy(alpha = 0.85f), radius = r * 0.10f, center = center)
}

private fun DrawScope.sakuraBud(
  cx: Float,
  cy: Float,
  r: Float,
) {
  drawCircle(Color(0xFFFF6F9C), radius = r * 0.55f, center = Offset(cx, cy))
  drawCircle(Color(0xFFFFB3CB), radius = r * 0.32f, center = Offset(cx - r * 0.12f, cy - r * 0.14f))
}

/** One rigid segment of branch: a dark bark stroke plus a thinner highlight along its top edge. */
private fun DrawScope.limb(
  p0: Offset,
  p1: Offset,
  p2: Offset,
  p3: Offset,
  startWidth: Float,
  endWidth: Float,
  unit: Float,
) {
  drawTaperedCurve(BARK_COLOR, startWidth * unit, endWidth * unit, 30) { bezierPoint(p0, p1, p2, p3, it) }
  drawTaperedCurve(BARK_HIGHLIGHT, startWidth * 0.32f * unit, endWidth * 0.30f * unit, 30) {
    bezierPoint(p0, p1, p2, p3, it) + Offset(-3f * unit, -4f * unit)
  }
}

private val BARK_COLOR = Color(0xFF5B3445)
private val BARK_HIGHLIGHT = Color(0xFF8A566A).copy(alpha = 0.55f)

/** Sakura branch reaching in from the top-right corner: two limbs, twigs, blossoms and buds. */
private fun DrawScope.drawSakuraBranch() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  val flowers = ArrayList<Triple<Offset, Float, Float>>() // centre, radius factor, rotation
  val buds = ArrayList<Pair<Offset, Float>>() // centre, radius factor

  fun addTwigs(
    main: List<Offset>,
    specs: List<Triple<Float, Offset, Offset>>,
    widths: List<Float>,
  ) {
    specs.forEachIndexed { index, (t, control, end) ->
      val start = bezierPoint(main[0], main[1], main[2], main[3], t)
      val width = widths[index]
      drawTaperedCurve(BARK_COLOR, width * unit, width * 0.38f * unit, 20) { quadPoint(start, control, end, it) }
      flowers.add(Triple(end, 1.0f + 0.14f * (index % 3), index * 37f + 11f))
      flowers.add(Triple(quadPoint(start, control, end, 0.55f), 0.74f + 0.08f * (index % 3), index * 53f + 20f))
      val q = quadPoint(start, control, end, 0.78f)
      buds.add(q + Offset(12f * unit, 14f * unit) to 0.55f)
    }
  }

  // Main limb.
  val m1 =
    listOf(
      Offset(w * 1.10f, h * 0.045f),
      Offset(w * 0.95f, h * 0.000f),
      Offset(w * 0.56f, h * 0.170f),
      Offset(
        w * 0.10f,
        h * 0.125f,
      ),
    )
  limb(m1[0], m1[1], m1[2], m1[3], 30f, 8f, unit)
  addTwigs(
    m1,
    listOf(
      Triple(0.10f, Offset(w * 0.99f, h * 0.100f), Offset(w * 0.93f, h * 0.155f)),
      Triple(0.24f, Offset(w * 0.90f, h * 0.130f), Offset(w * 0.84f, h * 0.225f)),
      Triple(0.42f, Offset(w * 0.74f, h * 0.210f), Offset(w * 0.68f, h * 0.285f)),
      Triple(0.60f, Offset(w * 0.55f, h * 0.220f), Offset(w * 0.47f, h * 0.285f)),
      Triple(0.78f, Offset(w * 0.32f, h * 0.190f), Offset(w * 0.24f, h * 0.245f)),
      Triple(0.94f, Offset(w * 0.16f, h * 0.170f), Offset(w * 0.06f, h * 0.190f)),
    ),
    listOf(13f, 14f, 14f, 12f, 11f, 9f),
  )
  listOf(0.06f to 1.25f, 0.19f to 1.05f, 0.33f to 1.25f, 0.50f to 1.00f, 0.67f to 1.20f, 0.85f to 1.0f)
    .forEachIndexed { index, (t, factor) ->
      val onBranch = bezierPoint(m1[0], m1[1], m1[2], m1[3], t)
      flowers.add(Triple(onBranch + Offset(0f, -8f * unit), factor, index * 71f + 9f))
    }

  // Secondary, shorter limb branching lower down.
  val m2 =
    listOf(
      Offset(w * 1.08f, h * 0.30f),
      Offset(w * 0.96f, h * 0.26f),
      Offset(w * 0.80f, h * 0.34f),
      Offset(
        w * 0.60f,
        h * 0.36f,
      ),
    )
  limb(m2[0], m2[1], m2[2], m2[3], 20f, 6f, unit)
  addTwigs(
    m2,
    listOf(
      Triple(0.35f, Offset(w * 0.90f, h * 0.33f), Offset(w * 0.86f, h * 0.395f)),
      Triple(0.72f, Offset(w * 0.72f, h * 0.375f), Offset(w * 0.66f, h * 0.44f)),
    ),
    listOf(10f, 9f),
  )
  listOf(0.10f to 1.1f, 0.55f to 1.0f, 0.98f to 0.9f).forEachIndexed { index, (t, factor) ->
    val onBranch = bezierPoint(m2[0], m2[1], m2[2], m2[3], t)
    flowers.add(Triple(onBranch + Offset(0f, -6f * unit), factor, index * 61f + 5f))
  }

  val baseRadius = w * 0.050f
  buds.forEach { (center, factor) -> sakuraBud(center.x, center.y, baseRadius * factor) }
  flowers.forEach { (center, factor, rotation) -> sakuraFlower(center.x, center.y, baseRadius * factor, rotation) }
}

/** One petal drawn with a small gradient (base colour deepening towards a warmer pink) instead of a flat fill. */
private fun DrawScope.gradientPetal(
  x: Float,
  y: Float,
  r: Float,
  rotation: Float,
  color: Color,
  alpha: Float,
) {
  val tip = Offset(x, y + r * 0.5f)
  val brush =
    Brush.radialGradient(
      colors = listOf(lerp(color, Color(0xFFFF7FA8), 0.55f).copy(alpha = alpha), color.copy(alpha = alpha)),
      center = tip,
      radius = r * 0.95f,
    )
  rotate(rotation, Offset(x, y)) {
    drawPath(petalPath(x, y + r * 0.5f, r), brush)
  }
}

/** Petals drifting down: most stream diagonally away from the branch, the rest scattered loosely. */
private fun DrawScope.drawFallingPetals() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  val palette = listOf(Color(0xFFFFB3C7), Color(0xFFFFC7D6), Color(0xFFFF9DB8), Color(0xFFFFDCE6), Color(0xFFFFFFFF))
  val random = Random(21)
  repeat(72) { i ->
    val depth = random.nextFloat()
    val fall = random.nextFloat()
    val y = h * (0.08f + 0.90f * fall.pow(1.15f))
    val x =
      if (i % 5 < 3) {
        w * (0.86f - 0.70f * (y / h)) + (random.nextFloat() - 0.5f) * w * 0.55f
      } else {
        random.nextFloat() * w
      }
    val r = (14f + 40f * depth * depth) * unit
    val alpha = 0.60f + 0.38f * random.nextFloat()
    gradientPetal(x, y, r, random.nextFloat() * 360f, palette[random.nextInt(palette.size)], alpha)
  }
  // A few big, faint petals close to the camera.
  repeat(5) {
    val x = random.nextFloat() * w
    val y = h * (0.15f + 0.8f * random.nextFloat())
    val r = (75f + random.nextFloat() * 50f) * unit
    gradientPetal(x, y, r, random.nextFloat() * 360f, Color(0xFFFFB3C7), 0.22f)
  }
}

/*
 * Ondalira palette presets: light = warm cream canvas with blue/coral accents, dark = deep
 * navy-teal with cyan/coral, gray = charcoal slate. Light presets keep their average luminance
 * above 0.55 and dark/gray presets below it, so the on-wallpaper text mode flips correctly.
 * Everything is procedural and drawn once into the preset bitmap; no per-frame work.
 */

/** Thin highlight stroke along the same wave a [ridge] with these parameters follows. */
private fun DrawScope.ridgeLine(
  baseY: Float,
  amplitude: Float,
  freqA: Float,
  phaseA: Float,
  freqB: Float,
  phaseB: Float,
  color: Color,
  strokeWidth: Float,
) {
  val path = Path()
  val steps = 60
  for (i in 0..steps) {
    val t = i / steps.toFloat()
    val y = baseY - amplitude * waveAt(t, freqA, phaseA, freqB, phaseB)
    if (i == 0) path.moveTo(0f, y) else path.lineTo(t * size.width, y)
  }
  drawPath(path, color, style = Stroke(width = strokeWidth, cap = StrokeCap.Round))
}

/** Soft glass orb: a radial glow with a faint rim ring inside it. */
private fun DrawScope.glassOrb(
  cx: Float,
  cy: Float,
  radius: Float,
  color: Color,
  alpha: Float,
) {
  glow(color, cx, cy, radius, alpha)
  drawCircle(
    color.copy(alpha = alpha * 0.85f),
    radius = radius * 0.70f,
    center = Offset(cx, cy),
    style = Stroke(width = radius * 0.018f),
  )
}

private fun DrawScope.drawCreamDawn() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFFFF8EC),
      0.45f to Color(0xFFF6EFE3),
      0.78f to Color(0xFFF3E2C8),
      1f to Color(0xFFEFD9BC),
    ),
  )
  // Coral dawn pooling top-right, reference blue resting bottom-left.
  glow(Color(0xFFF08A72), w * 0.88f, h * 0.10f, w * 0.85f, 0.34f)
  glow(Color(0xFF1565C0), w * 0.06f, h * 0.94f, w * 0.80f, 0.16f)
  glow(Color(0xFFFFE3B3), w * 0.68f, h * 0.30f, w * 0.55f, 0.45f)
  drawCircle(Color(0xFFFFF1D6), radius = w * 0.085f, center = Offset(w * 0.68f, h * 0.30f))
  ridge(
    baseY = h * 0.78f,
    amplitude = h * 0.028f,
    freqA = 1.1f,
    phaseA = 0.6f,
    freqB = 2.6f,
    phaseB = 1.9f,
    brush = Brush.verticalGradient(listOf(Color(0xFFEAD6B0), Color(0xFFE2C79B)), startY = h * 0.74f, endY = h),
  )
  ridge(
    baseY = h * 0.88f,
    amplitude = h * 0.024f,
    freqA = 1.4f,
    phaseA = 2.8f,
    freqB = 3.0f,
    phaseB = 0.4f,
    brush = Brush.verticalGradient(listOf(Color(0xFFDFC096), Color(0xFFD3AE7C)), startY = h * 0.84f, endY = h),
  )
  ridgeLine(
    baseY = h * 0.88f,
    amplitude = h * 0.024f,
    freqA = 1.4f,
    phaseA = 2.8f,
    freqB = 3.0f,
    phaseB = 0.4f,
    color = Color(0xFFFFF6E6).copy(alpha = 0.55f),
    strokeWidth = w * 0.004f,
  )
}

private fun DrawScope.drawWarmSand() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFFDF3E0),
      0.40f to Color(0xFFF5E3C2),
      0.72f to Color(0xFFECCFA3),
      1f to Color(0xFFE3BE8B),
    ),
  )
  glow(Color(0xFFF2A183), w * 0.24f, h * 0.22f, w * 0.70f, 0.38f)
  drawCircle(Color(0xFFFBE8C8), radius = w * 0.11f, center = Offset(w * 0.24f, h * 0.22f))
  glow(Color(0xFF1565C0), w * 0.96f, h * 0.06f, w * 0.55f, 0.12f)
  // Rolling dunes, each crest catching a pale rim of light.
  val dunes =
    listOf(
      Triple(0.62f, Color(0xFFE9CD9F), Color(0xFFE0BC85)),
      Triple(0.76f, Color(0xFFDFBB84), Color(0xFFD2A96E)),
      Triple(0.89f, Color(0xFFD2A96E), Color(0xFFBE9257)),
    )
  dunes.forEachIndexed { index, (y, top, bottom) ->
    val amplitude = h * (0.035f - 0.004f * index)
    val freqA = 0.9f + 0.35f * index
    val phaseA = 1.2f + 1.9f * index
    val freqB = 2.2f + 0.6f * index
    val phaseB = 0.5f + 1.1f * index
    ridge(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush = Brush.verticalGradient(listOf(top, bottom), startY = h * (y - 0.05f), endY = h),
    )
    ridgeLine(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      color = Color(0xFFFFF3DC).copy(alpha = 0.60f),
      strokeWidth = w * 0.004f,
    )
  }
}

private fun DrawScope.drawMintLight() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFF2FBF2),
      0.42f to Color(0xFFDFF3E2),
      0.75f to Color(0xFFC4E8D2),
      1f to Color(0xFFA9D8BE),
    ),
  )
  glow(Color(0xFF8CD9A0), w * 0.14f, h * 0.14f, w * 0.75f, 0.30f)
  glow(Color(0xFF4FD3E8), w * 0.92f, h * 0.34f, w * 0.65f, 0.20f)
  glow(Color(0xFFFFFFFF), w * 0.55f, h * 0.20f, w * 0.60f, 0.40f)
  drawCircle(Color(0xFFFFFCF6), radius = w * 0.07f, center = Offset(w * 0.55f, h * 0.20f))
  val hills =
    listOf(
      Triple(0.70f, Color(0xFFB7DFC6), Color(0xFF9CCFB2)),
      Triple(0.82f, Color(0xFF93CBA9), Color(0xFF79B894)),
      Triple(0.93f, Color(0xFF74B48F), Color(0xFF5C9C78)),
    )
  hills.forEachIndexed { index, (y, top, bottom) ->
    val amplitude = h * (0.030f - 0.004f * index)
    val freqA = 1.0f + 0.4f * index
    val phaseA = 0.9f + 2.1f * index
    val freqB = 2.5f + 0.5f * index
    val phaseB = 1.4f + 0.8f * index
    ridge(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush = Brush.verticalGradient(listOf(top, bottom), startY = h * (y - 0.05f), endY = h),
    )
    if (index == hills.lastIndex) {
      pinesAlongRidge(
        baseY = h * y,
        amplitude = amplitude,
        freqA = freqA,
        phaseA = phaseA,
        freqB = freqB,
        phaseB = phaseB,
        seed = 61,
        count = 14,
        minHeight = h * 0.018f,
        maxHeight = h * 0.036f,
        color = Color(0xFF4E7D63).copy(alpha = 0.85f),
      )
    }
  }
}

private fun DrawScope.drawRoseLight() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFFFF5F2),
      0.42f to Color(0xFFFBE3E0),
      0.75f to Color(0xFFF5CFCB),
      1f to Color(0xFFEFB4B8),
    ),
  )
  glow(Color(0xFFF08A72), w * 0.85f, h * 0.16f, w * 0.80f, 0.32f)
  glow(Color(0xFF9AAEC9), w * 0.08f, h * 0.58f, w * 0.65f, 0.20f)
  glow(Color(0xFFFFFFFF), w * 0.38f, h * 0.28f, w * 0.55f, 0.38f)
  // Faint blossoms for depth, kept well under the text luminance budget.
  softBlossom(w * 0.06f, h * 0.24f, w * 0.20f, 30f, 0.16f)
  softBlossom(w * 0.98f, h * 0.52f, w * 0.24f, 160f, 0.14f)
  softBlossom(w * 0.18f, h * 0.68f, w * 0.16f, 90f, 0.12f)
  ridge(
    baseY = h * 0.82f,
    amplitude = h * 0.026f,
    freqA = 1.2f,
    phaseA = 2.2f,
    freqB = 2.8f,
    phaseB = 0.7f,
    brush = Brush.verticalGradient(listOf(Color(0xFFEFC0C4), Color(0xFFE2A6B0)), startY = h * 0.78f, endY = h),
  )
  ridge(
    baseY = h * 0.92f,
    amplitude = h * 0.020f,
    freqA = 1.5f,
    phaseA = 4.4f,
    freqB = 3.2f,
    phaseB = 1.6f,
    brush = Brush.verticalGradient(listOf(Color(0xFFE2A6B0), Color(0xFFD18A9B)), startY = h * 0.88f, endY = h),
  )
}

private fun DrawScope.drawNavyWaves() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF07141D),
      0.40f to Color(0xFF0A2436),
      0.72f to Color(0xFF0E3348),
      1f to Color(0xFF071A28),
    ),
  )
  stars(seed = 23, count = 90, maxY = h * 0.42f, minAlpha = 0.25f, tint = Color(0xFFCFE8FF))
  glow(Color(0xFF4FD3E8), w * 0.78f, h * 0.18f, w * 0.75f, 0.26f)
  glow(Color(0xFFF08A72), w * 0.10f, h * 0.62f, w * 0.55f, 0.16f)
  drawCircle(Color(0xFFF2F7FB), radius = w * 0.045f, center = Offset(w * 0.78f, h * 0.18f))
  // Layered navy-teal waves, each crest lit by a cyan rim.
  val waves =
    listOf(
      Triple(0.56f, Color(0xFF12405A), Color(0xFF0A2436)),
      Triple(0.70f, Color(0xFF0E3348), Color(0xFF071C2C)),
      Triple(0.84f, Color(0xFF092636), Color(0xFF04121E)),
    )
  waves.forEachIndexed { index, (y, top, bottom) ->
    val amplitude = h * (0.034f - 0.005f * index)
    val freqA = 1.1f + 0.45f * index
    val phaseA = 0.4f + 1.8f * index
    val freqB = 2.6f + 0.7f * index
    val phaseB = 2.0f + 0.9f * index
    ridge(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush = Brush.verticalGradient(listOf(top, bottom), startY = h * (y - 0.06f), endY = h),
    )
    ridgeLine(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      color = Color(0xFF4FD3E8).copy(alpha = 0.42f - 0.08f * index),
      strokeWidth = w * 0.0035f,
    )
  }
}

private fun DrawScope.drawDeepOceanGlass() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF04121E),
      0.36f to Color(0xFF07293D),
      0.68f to Color(0xFF0A3A4A),
      1f to Color(0xFF051A2A),
    ),
  )
  glow(Color(0xFF4FD3E8), w * 0.50f, -h * 0.02f, w * 1.0f, 0.34f)
  lightBeams(
    cx = w * 0.50f,
    cy = -h * 0.04f,
    length = h * 0.78f,
    angles = listOf(-30f, -17f, -6f, 5f, 16f, 27f),
    spread = w * 0.07f,
    color = Color(0xFFBFF3FF),
    alpha = 0.09f,
  )
  // Large glass orbs drifting at different depths.
  glassOrb(w * 0.22f, h * 0.30f, w * 0.34f, Color(0xFF4FD3E8), 0.20f)
  glassOrb(w * 0.82f, h * 0.48f, w * 0.42f, Color(0xFF2BA3C6), 0.18f)
  glassOrb(w * 0.36f, h * 0.66f, w * 0.26f, Color(0xFF8CD9A0), 0.14f)
  glassOrb(w * 0.90f, h * 0.14f, w * 0.20f, Color(0xFFF08A72), 0.12f)
  // Small rising bubbles: a soft ring with a highlight.
  val bubbles = Random(37)
  repeat(26) {
    val cx = (0.08f + 0.86f * bubbles.nextFloat()) * w
    val cy = h * (0.12f + 0.72f * bubbles.nextFloat())
    val r = (4f + 16f * bubbles.nextFloat()) * unit
    drawCircle(
      Color(0xFFBFF3FF).copy(alpha = 0.35f),
      radius = r,
      center = Offset(cx, cy),
      style = Stroke(width = 1.6f * unit),
    )
    drawCircle(Color.White.copy(alpha = 0.65f), radius = r * 0.18f, center = Offset(cx - r * 0.35f, cy - r * 0.38f))
  }
  ridge(
    baseY = h * 0.92f,
    amplitude = h * 0.022f,
    freqA = 1.3f,
    phaseA = 1.1f,
    freqB = 3.0f,
    phaseB = 0.2f,
    brush = Brush.verticalGradient(listOf(Color(0xFF06222E), Color(0xFF020C16)), startY = h * 0.88f, endY = h),
  )
}

private fun DrawScope.drawCoralDusk() {
  val w = size.width
  val h = size.height
  val horizon = h * 0.66f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF0B1424),
      0.36f to Color(0xFF232544),
      0.56f to Color(0xFF7A3B4F),
      0.66f to Color(0xFFF08A72),
      0.66f to Color(0xFF1A1E33),
      1f to Color(0xFF070D18),
    ),
  )
  stars(seed = 41, count = 80, maxY = h * 0.36f, minAlpha = 0.25f, tint = Color(0xFFFFE3D6))
  glow(Color(0xFFF6B08C), w * 0.5f, horizon, w * 0.78f, 0.62f)
  drawCircle(Color(0xFFFBD9C4), radius = w * 0.115f, center = Offset(w * 0.5f, horizon - w * 0.015f))
  ridge(
    baseY = horizon + h * 0.035f,
    amplitude = h * 0.036f,
    freqA = 1.4f,
    phaseA = 0.9f,
    freqB = 3.2f,
    phaseB = 1.4f,
    brush = Brush.verticalGradient(listOf(Color(0xFF2A2440), Color(0xFF141126)), startY = horizon, endY = h),
  )
  ridge(
    baseY = h * 0.84f,
    amplitude = h * 0.042f,
    freqA = 1.0f,
    phaseA = 3.1f,
    freqB = 2.4f,
    phaseB = 0.3f,
    brush = Brush.verticalGradient(listOf(Color(0xFF171430), Color(0xFF070D18)), startY = h * 0.80f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.84f,
    amplitude = h * 0.042f,
    freqA = 1.0f,
    phaseA = 3.1f,
    freqB = 2.4f,
    phaseB = 0.3f,
    seed = 43,
    count = 16,
    minHeight = h * 0.022f,
    maxHeight = h * 0.048f,
    color = Color(0xFF0B0A1C),
  )
}

private fun DrawScope.drawVioletNight() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF0A0A24),
      0.42f to Color(0xFF1B1440),
      0.74f to Color(0xFF2E1E5C),
      1f to Color(0xFF14102E),
    ),
  )
  stars(seed = 53, count = 160, maxY = h * 0.68f, minAlpha = 0.3f, tint = Color(0xFFE4DCFF))
  brightStars(
    listOf(
      Triple(0.18f, 0.09f, 3.0f),
      Triple(0.62f, 0.06f, 2.6f),
      Triple(0.88f, 0.24f, 2.8f),
      Triple(0.40f, 0.28f, 2.4f),
    ),
  )
  glow(Color(0xFF7B5CFF), w * 0.24f, h * 0.52f, w * 0.85f, 0.26f)
  glow(Color(0xFF4FD3E8), w * 0.92f, h * 0.66f, w * 0.60f, 0.16f)
  // Crescent moon.
  glow(Color(0xFFE9E2FF), w * 0.74f, h * 0.16f, w * 0.42f, 0.34f)
  drawCircle(Color(0xFFF4EFFF), radius = w * 0.055f, center = Offset(w * 0.74f, h * 0.16f))
  drawCircle(Color(0xFF171238).copy(alpha = 0.92f), radius = w * 0.047f, center = Offset(w * 0.765f, h * 0.154f))
  jaggedRange(
    baseY = h * 0.84f,
    amplitude = h * 0.070f,
    seed = 59,
    count = 8,
    brush = Brush.verticalGradient(listOf(Color(0xFF241A4A), Color(0xFF100C2A)), startY = h * 0.76f, endY = h * 0.92f),
  )
  ridge(
    baseY = h * 0.93f,
    amplitude = h * 0.020f,
    freqA = 1.2f,
    phaseA = 1.8f,
    freqB = 2.8f,
    phaseB = 0.6f,
    brush = Brush.verticalGradient(listOf(Color(0xFF120E2C), Color(0xFF060418)), startY = h * 0.90f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.93f,
    amplitude = h * 0.020f,
    freqA = 1.2f,
    phaseA = 1.8f,
    freqB = 2.8f,
    phaseB = 0.6f,
    seed = 67,
    count = 18,
    minHeight = h * 0.024f,
    maxHeight = h * 0.052f,
    color = Color(0xFF08061A),
  )
}

private fun DrawScope.drawAmberGlow() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF140D08),
      0.40f to Color(0xFF2A1A0E),
      0.70f to Color(0xFF4A2A12),
      1f to Color(0xFF1C110A),
    ),
  )
  // Rising embers.
  stars(seed = 71, count = 90, maxY = h * 0.80f, minAlpha = 0.25f, tint = Color(0xFFFFC98A))
  glow(Color(0xFFF0A04A), w * 0.5f, h * 0.78f, w * 0.95f, 0.52f)
  glow(Color(0xFFF08A72), w * 0.86f, h * 0.20f, w * 0.55f, 0.20f)
  drawCircle(Color(0xFFFBE3BC), radius = w * 0.09f, center = Offset(w * 0.5f, h * 0.78f))
  ridge(
    baseY = h * 0.82f,
    amplitude = h * 0.032f,
    freqA = 1.3f,
    phaseA = 2.6f,
    freqB = 3.0f,
    phaseB = 1.0f,
    brush = Brush.verticalGradient(listOf(Color(0xFF33200F), Color(0xFF1C110A)), startY = h * 0.78f, endY = h),
  )
  ridgeLine(
    baseY = h * 0.82f,
    amplitude = h * 0.032f,
    freqA = 1.3f,
    phaseA = 2.6f,
    freqB = 3.0f,
    phaseB = 1.0f,
    color = Color(0xFFF0A04A).copy(alpha = 0.45f),
    strokeWidth = w * 0.0035f,
  )
  ridge(
    baseY = h * 0.93f,
    amplitude = h * 0.022f,
    freqA = 1.1f,
    phaseA = 0.3f,
    freqB = 2.6f,
    phaseB = 2.2f,
    brush = Brush.verticalGradient(listOf(Color(0xFF1A0F08), Color(0xFF0B0603)), startY = h * 0.90f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.93f,
    amplitude = h * 0.022f,
    freqA = 1.1f,
    phaseA = 0.3f,
    freqB = 2.6f,
    phaseB = 2.2f,
    seed = 73,
    count = 16,
    minHeight = h * 0.024f,
    maxHeight = h * 0.050f,
    color = Color(0xFF0B0603),
  )
}

private fun DrawScope.drawTealAurora() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF03141C),
      0.42f to Color(0xFF062A38),
      0.74f to Color(0xFF0A3D4A),
      1f to Color(0xFF06222E),
    ),
  )
  stars(seed = 79, count = 140, maxY = h * 0.58f, minAlpha = 0.3f, tint = Color(0xFFD6F6FF))
  brightStars(
    listOf(
      Triple(0.22f, 0.08f, 3.0f),
      Triple(0.78f, 0.12f, 2.7f),
      Triple(0.52f, 0.20f, 2.4f),
    ),
  )
  glow(Color(0xFF4FD3E8), w * 0.45f, h * 0.46f, w * 0.95f, 0.28f)
  glow(Color(0xFFF08A72), w * 0.88f, h * 0.30f, w * 0.55f, 0.15f)
  auroraCurtain(
    baseY = h * 0.58f,
    amplitude = h * 0.048f,
    maxHeight = h * 0.34f,
    freqA = 0.9f,
    phaseA = 2.4f,
    freqB = 2.1f,
    phaseB = 0.9f,
    top = Color(0xFFF08A72),
    mid = Color(0xFF4FD3E8),
    low = Color(0xFF8CD9A0),
    alpha = 0.66f,
    seed = 3.7f,
  )
  auroraCurtain(
    baseY = h * 0.65f,
    amplitude = h * 0.040f,
    maxHeight = h * 0.26f,
    freqA = 1.3f,
    phaseA = 5.2f,
    freqB = 2.8f,
    phaseB = 2.0f,
    top = Color(0xFF9AAEC9),
    mid = Color(0xFF2BA3C6),
    low = Color(0xFF6BFFD0),
    alpha = 0.46f,
    seed = 6.3f,
  )
  jaggedRange(
    baseY = h * 0.83f,
    amplitude = h * 0.065f,
    seed = 83,
    count = 8,
    brush = Brush.verticalGradient(listOf(Color(0xFF0E3442), Color(0xFF061C28)), startY = h * 0.75f, endY = h * 0.91f),
  )
  ridge(
    baseY = h * 0.93f,
    amplitude = h * 0.018f,
    freqA = 1.4f,
    phaseA = 1.0f,
    freqB = 3.1f,
    phaseB = 0.5f,
    brush = Brush.verticalGradient(listOf(Color(0xFF04161F), Color(0xFF020A10)), startY = h * 0.90f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.93f,
    amplitude = h * 0.018f,
    freqA = 1.4f,
    phaseA = 1.0f,
    freqB = 3.1f,
    phaseB = 0.5f,
    seed = 89,
    count = 20,
    minHeight = h * 0.026f,
    maxHeight = h * 0.056f,
    color = Color(0xFF020A10),
  )
}

private fun DrawScope.drawGraySlate() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF2B333A),
      0.42f to Color(0xFF23292E),
      0.74f to Color(0xFF1B2126),
      1f to Color(0xFF14181C),
    ),
  )
  glow(Color(0xFF9AB2C0), w * 0.18f, h * 0.12f, w * 0.75f, 0.18f)
  glow(Color(0xFFF08A72), w * 0.94f, h * 0.88f, w * 0.55f, 0.10f)
  glassOrb(w * 0.76f, h * 0.24f, w * 0.38f, Color(0xFFB3BEC6), 0.13f)
  stars(seed = 97, count = 50, maxY = h * 0.40f, minAlpha = 0.15f, tint = Color(0xFFD8E2E8))
  // Layered slate ridges with cool rim light.
  val layers =
    listOf(
      Triple(0.60f, Color(0xFF394249), Color(0xFF2B333A)),
      Triple(0.74f, Color(0xFF2F373D), Color(0xFF20262C)),
      Triple(0.87f, Color(0xFF23292E), Color(0xFF14181C)),
    )
  layers.forEachIndexed { index, (y, top, bottom) ->
    val amplitude = h * (0.030f - 0.005f * index)
    val freqA = 1.0f + 0.4f * index
    val phaseA = 1.5f + 2.0f * index
    val freqB = 2.4f + 0.6f * index
    val phaseB = 0.8f + 1.0f * index
    ridge(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush = Brush.verticalGradient(listOf(top, bottom), startY = h * (y - 0.06f), endY = h),
    )
    ridgeLine(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      color = Color(0xFF8FA3B0).copy(alpha = 0.38f - 0.07f * index),
      strokeWidth = w * 0.0035f,
    )
  }
}

private fun DrawScope.drawGraphiteMist() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF1E2429),
      0.34f to Color(0xFF2A333B),
      0.58f to Color(0xFF3A454E),
      1f to Color(0xFF20262C),
    ),
  )
  stars(seed = 101, count = 60, maxY = h * 0.30f, minAlpha = 0.18f, tint = Color(0xFFE8EEF2))
  // Pale moon behind the mist.
  glow(Color(0xFFE8EEF2), w * 0.26f, h * 0.18f, w * 0.58f, 0.30f)
  drawCircle(Color(0xFFF0F3F5).copy(alpha = 0.88f), radius = w * 0.048f, center = Offset(w * 0.26f, h * 0.18f))
  val layers =
    listOf(
      Triple(0.46f, Color(0xFF4A565F), 0.55f),
      Triple(0.58f, Color(0xFF3A454E), 0.70f),
      Triple(0.71f, Color(0xFF2C353D), 0.85f),
      Triple(0.85f, Color(0xFF1E2429), 1.00f),
    )
  layers.forEachIndexed { index, (y, color, alpha) ->
    val amplitude = h * (0.040f - 0.006f * index)
    val freqA = 1.1f + 0.35f * index
    val phaseA = index * 1.9f + 0.4f
    val freqB = 2.5f + 0.5f * index
    val phaseB = index * 1.1f + 0.6f
    ridge(
      baseY = h * y,
      amplitude = amplitude,
      freqA = freqA,
      phaseA = phaseA,
      freqB = freqB,
      phaseB = phaseB,
      brush =
        Brush.verticalGradient(
          listOf(color.copy(alpha = alpha), Color(0xFF14181C).copy(alpha = alpha)),
          startY = h * (y - 0.06f),
          endY = h,
        ),
    )
    if (index == layers.lastIndex) {
      pinesAlongRidge(
        baseY = h * y,
        amplitude = amplitude,
        freqA = freqA,
        phaseA = phaseA,
        freqB = freqB,
        phaseB = phaseB,
        seed = 103,
        count = 16,
        minHeight = h * 0.022f,
        maxHeight = h * 0.048f,
        color = Color(0xFF12161A),
      )
    } else {
      // Haze pooling between this ridge and the next.
      glow(Color(0xFFD8E2E8), w * 0.5f, h * (y + 0.05f), w * 0.85f, 0.10f)
    }
  }
}
