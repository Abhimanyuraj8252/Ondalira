/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.ui.geometry.CornerRadius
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
import io.github.abhimanyuraj8252.ondalira.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random
import androidx.compose.ui.graphics.Canvas as ComposeCanvas

/**
 * Ondalira's own wallpapers, drawn entirely in code: no image assets, so the APK stays lean and
 * every wallpaper is rendered once into a cached bitmap (never redrawn per frame).
 *
 * A preset is stored in preferences as `preset:<id>` (see [WallpaperPreset.uri]) and turned into a
 * bitmap on demand by [createWallpaperPresetBitmap]. The same [drawWallpaperPreset] function is used
 * for the picker cards, so a card always matches the real wallpaper. A user's own photo/link
 * wallpaper is separate and untouched by presets.
 *
 * The built-in set is Anime (13) + Manga (12) plus every earlier Ondalira wallpaper, restored:
 * Premium (7), Nature (10), Cosmos (4) and Abstract (3) — 49 presets in all. Nothing the owner
 * had before was removed. Every scene gets the same premium finish (vignette, fine grain, soft
 * sheen) in [drawWallpaperPreset], and the readability scrim in AppWallpaper washes each one
 * toward the theme background, so theme text stays clear on any of them in light, dark and
 * gray alike while glass still has colour to refract.
 */
enum class WallpaperCategory(
  @StringRes val labelRes: Int,
) {
  Anime(R.string.wallpaper_category_anime),
  Manga(R.string.wallpaper_category_manga),
  Premium(R.string.wallpaper_category_premium),
  Nature(R.string.wallpaper_category_nature),
  Cosmos(R.string.wallpaper_category_cosmos),
  Abstract(R.string.wallpaper_category_abstract),
}

enum class WallpaperPreset(
  val id: String,
  val category: WallpaperCategory,
  @StringRes val labelRes: Int,
) {
  // Anime (13): cel-shaded skies, bold silhouettes, saturated colour.
  SakuraSky("anime_sakura_sky", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_sakura_sky),
  NeonCity("anime_neon_city", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_neon_city),
  HeroSunset("anime_hero_sunset", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_hero_sunset),
  CometNight("anime_comet_night", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_comet_night),
  MoonlitShrine("anime_moonlit_shrine", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_moonlit_shrine),
  CloudSeaDawn("anime_cloud_sea_dawn", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_cloud_sea_dawn),
  StarfallMeadow("anime_starfall_meadow", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_starfall_meadow),
  RainyStation("anime_rainy_station", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_rainy_station),
  AuroraValley("anime_aurora_valley", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_aurora_valley),
  GoldenWheat("anime_golden_wheat", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_golden_wheat),
  CrystalCave("anime_crystal_cave", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_crystal_cave),
  FloatingIsles("anime_floating_isles", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_floating_isles),
  EmberDragon("anime_ember_dragon", WallpaperCategory.Anime, R.string.wallpaper_preset_anime_ember_dragon),

  // Manga (12): ink, halftone screentone, speed lines and panels on paper.
  InkHalftone("manga_ink_halftone", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_ink_halftone),
  SpeedLines("manga_speed_lines", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_speed_lines),
  NightPanels("manga_night_panels", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_night_panels),
  WaveInk("manga_wave_ink", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_wave_ink),
  RoninMoon("manga_ronin_moon", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_ronin_moon),
  InkDragon("manga_ink_dragon", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_ink_dragon),
  CityInk("manga_city_ink", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_city_ink),
  SamuraiRain("manga_samurai_rain", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_samurai_rain),
  SakuraInk("manga_sakura_ink", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_sakura_ink),
  MechaDawn("manga_mecha_dawn", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_mecha_dawn),
  SpiritLanterns("manga_spirit_lanterns", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_spirit_lanterns),
  StoryPanels("manga_story_panels", WallpaperCategory.Manga, R.string.wallpaper_preset_manga_story_panels),
  // Premium (7): soft glass gradients matched to the light/gray canvases.
  CreamDawn("cream_dawn", WallpaperCategory.Premium, R.string.wallpaper_preset_cream_dawn),
  WarmSand("warm_sand", WallpaperCategory.Premium, R.string.wallpaper_preset_warm_sand),
  MintLight("mint_light", WallpaperCategory.Premium, R.string.wallpaper_preset_mint_light),
  RoseLight("rose_light", WallpaperCategory.Premium, R.string.wallpaper_preset_rose_light),
  AmberGlow("amber_glow", WallpaperCategory.Premium, R.string.wallpaper_preset_amber_glow),
  GraySlate("gray_slate", WallpaperCategory.Premium, R.string.wallpaper_preset_gray_slate),
  GraphiteMist("graphite_mist", WallpaperCategory.Premium, R.string.wallpaper_preset_graphite_mist),

  // Nature (10): skies, seas and mist, the original Ondalira scenes.
  Aurora("aurora", WallpaperCategory.Nature, R.string.wallpaper_preset_aurora),
  Sunset("sunset", WallpaperCategory.Nature, R.string.wallpaper_preset_sunset),
  Ocean("ocean", WallpaperCategory.Nature, R.string.wallpaper_preset_ocean),
  Mist("mist", WallpaperCategory.Nature, R.string.wallpaper_preset_mist),
  Blossom("blossom", WallpaperCategory.Nature, R.string.wallpaper_preset_blossom),
  EmeraldMist("nature_emerald_mist", WallpaperCategory.Nature, R.string.wallpaper_preset_nature_emerald_mist),
  TealAurora("teal_aurora", WallpaperCategory.Nature, R.string.wallpaper_preset_teal_aurora),
  NavyWaves("navy_waves", WallpaperCategory.Nature, R.string.wallpaper_preset_navy_waves),
  DeepOceanGlass("deep_ocean_glass", WallpaperCategory.Nature, R.string.wallpaper_preset_deep_ocean_glass),
  CoralDusk("coral_dusk", WallpaperCategory.Nature, R.string.wallpaper_preset_coral_dusk),

  // Cosmos (4): deep space, nebulae and an eclipse.
  Midnight("midnight", WallpaperCategory.Cosmos, R.string.wallpaper_preset_midnight),
  VioletNight("violet_night", WallpaperCategory.Cosmos, R.string.wallpaper_preset_violet_night),
  NebulaDrift("cosmos_nebula_drift", WallpaperCategory.Cosmos, R.string.wallpaper_preset_cosmos_nebula_drift),
  Eclipse("cosmos_eclipse", WallpaperCategory.Cosmos, R.string.wallpaper_preset_cosmos_eclipse),

  // Abstract (3): prism ribbons, liquid chrome and a pastel mesh.
  PrismFlow("abstract_prism_flow", WallpaperCategory.Abstract, R.string.wallpaper_preset_abstract_prism_flow),
  LiquidChrome("abstract_liquid_chrome", WallpaperCategory.Abstract, R.string.wallpaper_preset_abstract_liquid_chrome),
  MeshGlow("abstract_mesh_glow", WallpaperCategory.Abstract, R.string.wallpaper_preset_abstract_mesh_glow),
  ;

  val uri: String get() = PREFIX + id

  companion object {
    const val PREFIX = "preset:"

    fun isPresetUri(uri: String): Boolean = uri.startsWith(PREFIX, ignoreCase = true)

    fun fromUri(uri: String): WallpaperPreset? {
      if (!isPresetUri(uri)) return null
      val id = uri.substring(PREFIX.length).lowercase()
      return entries.firstOrNull { it.id == id }
    }

    fun byCategory(category: WallpaperCategory): List<WallpaperPreset> =
      entries.filter { it.category == category }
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
    WallpaperPreset.SakuraSky -> drawSakuraSky()
    WallpaperPreset.NeonCity -> drawNeonCity()
    WallpaperPreset.HeroSunset -> drawHeroSunset()
    WallpaperPreset.CometNight -> drawCometNight()
    WallpaperPreset.MoonlitShrine -> drawMoonlitShrine()
    WallpaperPreset.CloudSeaDawn -> drawCloudSeaDawn()
    WallpaperPreset.StarfallMeadow -> drawStarfallMeadow()
    WallpaperPreset.RainyStation -> drawRainyStation()
    WallpaperPreset.AuroraValley -> drawAuroraValley()
    WallpaperPreset.GoldenWheat -> drawGoldenWheat()
    WallpaperPreset.CrystalCave -> drawCrystalCave()
    WallpaperPreset.FloatingIsles -> drawFloatingIsles()
    WallpaperPreset.EmberDragon -> drawEmberDragon()
    WallpaperPreset.InkHalftone -> drawInkHalftone()
    WallpaperPreset.SpeedLines -> drawSpeedLines()
    WallpaperPreset.NightPanels -> drawNightPanels()
    WallpaperPreset.WaveInk -> drawWaveInk()
    WallpaperPreset.RoninMoon -> drawRoninMoon()
    WallpaperPreset.InkDragon -> drawInkDragon()
    WallpaperPreset.CityInk -> drawCityInk()
    WallpaperPreset.SamuraiRain -> drawSamuraiRain()
    WallpaperPreset.SakuraInk -> drawSakuraInk()
    WallpaperPreset.MechaDawn -> drawMechaDawn()
    WallpaperPreset.SpiritLanterns -> drawSpiritLanterns()
    WallpaperPreset.StoryPanels -> drawStoryPanels()
    WallpaperPreset.CreamDawn -> drawCreamDawn()
    WallpaperPreset.WarmSand -> drawWarmSand()
    WallpaperPreset.MintLight -> drawMintLight()
    WallpaperPreset.RoseLight -> drawRoseLight()
    WallpaperPreset.AmberGlow -> drawAmberGlow()
    WallpaperPreset.GraySlate -> drawGraySlate()
    WallpaperPreset.GraphiteMist -> drawGraphiteMist()
    WallpaperPreset.Aurora -> drawAurora()
    WallpaperPreset.Sunset -> drawSunset()
    WallpaperPreset.Ocean -> drawOcean()
    WallpaperPreset.Mist -> drawMist()
    WallpaperPreset.Blossom -> drawBlossom()
    WallpaperPreset.EmeraldMist -> drawEmeraldMist()
    WallpaperPreset.TealAurora -> drawTealAurora()
    WallpaperPreset.NavyWaves -> drawNavyWaves()
    WallpaperPreset.DeepOceanGlass -> drawDeepOceanGlass()
    WallpaperPreset.CoralDusk -> drawCoralDusk()
    WallpaperPreset.Midnight -> drawMidnight()
    WallpaperPreset.VioletNight -> drawVioletNight()
    WallpaperPreset.NebulaDrift -> drawNebulaDrift()
    WallpaperPreset.Eclipse -> drawEclipse()
    WallpaperPreset.PrismFlow -> drawPrismFlow()
    WallpaperPreset.LiquidChrome -> drawLiquidChrome()
    WallpaperPreset.MeshGlow -> drawMeshGlow()
  }
  premiumFinish()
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

/* Anime and Manga scene helpers. All procedural canvas work, drawn once into the cached bitmap. */

/** Flat cel-shaded cloud: overlapping discs with a darker outline disc behind each, flat base. */
private fun DrawScope.celCloud(
  cx: Float,
  cy: Float,
  scale: Float,
  fill: Color,
  outline: Color,
) {
  val puffs =
    listOf(
      Triple(-0.62f, 0.10f, 0.34f),
      Triple(-0.28f, -0.14f, 0.46f),
      Triple(0.14f, -0.22f, 0.54f),
      Triple(0.52f, -0.06f, 0.42f),
      Triple(0.78f, 0.12f, 0.30f),
    )
  val baseY = cy + scale * 0.28f
  // Outline pass, slightly larger and dropped, then the fill pass on top.
  for (pass in 0..1) {
    val color = if (pass == 0) outline else fill
    val grow = if (pass == 0) scale * 0.055f else 0f
    val drop = if (pass == 0) scale * 0.045f else 0f
    drawRect(
      color,
      topLeft = Offset(cx - scale * 0.92f, cy + drop),
      size = Size(scale * 1.84f, baseY - cy + grow),
    )
    puffs.forEach { (fx, fy, fr) ->
      drawCircle(color, radius = scale * fr + grow, center = Offset(cx + scale * fx, cy + scale * fy + drop))
    }
  }
}

/** Torii gate silhouette centred on [cx], feet at [baseY]. */
private fun DrawScope.torii(
  cx: Float,
  baseY: Float,
  width: Float,
  height: Float,
  color: Color,
) {
  val topY = baseY - height
  val pillarW = width * 0.075f
  val pillarX = width * 0.36f
  // Pillars, leaning very slightly inwards towards the top.
  listOf(-1f, 1f).forEach { side ->
    val path = Path()
    path.moveTo(cx + side * pillarX - pillarW / 2f, baseY)
    path.lineTo(cx + side * pillarX * 0.92f - pillarW * 0.42f, topY + height * 0.10f)
    path.lineTo(cx + side * pillarX * 0.92f + pillarW * 0.42f, topY + height * 0.10f)
    path.lineTo(cx + side * pillarX + pillarW / 2f, baseY)
    path.close()
    drawPath(path, color)
  }
  // Curved top beam (kasagi) with upturned ends.
  val beam = Path()
  beam.moveTo(cx - width * 0.56f, topY + height * 0.055f)
  beam.quadraticTo(cx, topY - height * 0.045f, cx + width * 0.56f, topY + height * 0.055f)
  beam.lineTo(cx + width * 0.56f, topY + height * 0.135f)
  beam.quadraticTo(cx, topY + height * 0.035f, cx - width * 0.56f, topY + height * 0.135f)
  beam.close()
  drawPath(beam, color)
  // Second beam and the centre pillar between them.
  drawRect(
    color,
    topLeft = Offset(cx - width * 0.44f, topY + height * 0.27f),
    size = Size(width * 0.88f, height * 0.055f),
  )
  drawRect(
    color,
    topLeft = Offset(cx - pillarW * 0.36f, topY + height * 0.10f),
    size = Size(pillarW * 0.72f, height * 0.20f),
  )
}

/** Small "seagull" birds: two arcs meeting at the body. */
private fun DrawScope.birds(
  seed: Int,
  count: Int,
  color: Color,
  maxY: Float,
) {
  val unit = size.width / 1080f
  val random = Random(seed)
  repeat(count) {
    val cx = (0.08f + 0.84f * random.nextFloat()) * size.width
    val cy = (0.06f + 0.9f * random.nextFloat()) * maxY
    val wing = (16f + 26f * random.nextFloat()) * unit
    val lift = wing * (0.35f + 0.3f * random.nextFloat())
    val path = Path()
    path.moveTo(cx - wing, cy)
    path.quadraticTo(cx - wing * 0.45f, cy - lift, cx, cy)
    path.quadraticTo(cx + wing * 0.45f, cy - lift, cx + wing, cy)
    drawPath(path, color, style = Stroke(width = 3.2f * unit, cap = StrokeCap.Round))
  }
}

/** Halftone screentone: a dot grid inside a circle, dots growing towards ([focusX], [focusY]). */
private fun DrawScope.halftone(
  cx: Float,
  cy: Float,
  radius: Float,
  spacing: Float,
  maxDot: Float,
  color: Color,
  focusX: Float = cx,
  focusY: Float = cy,
) {
  var y = cy - radius
  var row = 0
  while (y <= cy + radius) {
    var x = cx - radius + if (row % 2 == 0) 0f else spacing / 2f
    while (x <= cx + radius) {
      val dx = x - cx
      val dy = y - cy
      if (dx * dx + dy * dy <= radius * radius) {
        val focusDist = sqrt((x - focusX) * (x - focusX) + (y - focusY) * (y - focusY))
        val t = (1f - focusDist / (radius * 1.9f)).coerceIn(0f, 1f)
        val dot = maxDot * t * t
        if (dot > 0.6f) drawCircle(color, radius = dot, center = Offset(x, y))
      }
      x += spacing
    }
    y += spacing * 0.87f
    row++
  }
}

/** Manga speed-line burst radiating from ([cx], [cy]), leaving a clear centre. */
private fun DrawScope.speedLineBurst(
  cx: Float,
  cy: Float,
  innerRadius: Float,
  outerRadius: Float,
  count: Int,
  color: Color,
  seed: Int,
  maxWidth: Float,
) {
  val random = Random(seed)
  repeat(count) { i ->
    val angle = (i + random.nextFloat() * 0.7f) / count * 2f * PI
    val dirX = cos(angle).toFloat()
    val dirY = sin(angle).toFloat()
    val inner = innerRadius * (0.85f + 0.5f * random.nextFloat())
    val outer = outerRadius * (0.55f + 0.55f * random.nextFloat())
    drawLine(
      color.copy(alpha = 0.55f + 0.45f * random.nextFloat()),
      Offset(cx + dirX * inner, cy + dirY * inner),
      Offset(cx + dirX * outer, cy + dirY * outer),
      strokeWidth = maxWidth * (0.35f + 0.65f * random.nextFloat()),
      cap = StrokeCap.Round,
    )
  }
}

/** Row of building silhouettes with lit windows, feet at [baseY]. */
private fun DrawScope.buildingRow(
  baseY: Float,
  seed: Int,
  color: Color,
  windowColors: List<Color>,
  minHeight: Float,
  maxHeight: Float,
  windowAlpha: Float,
) {
  val unit = size.width / 1080f
  val random = Random(seed)
  var x = -size.width * 0.03f
  while (x < size.width * 1.02f) {
    val bw = size.width * (0.10f + 0.13f * random.nextFloat())
    val bh = minHeight + (maxHeight - minHeight) * random.nextFloat()
    drawRect(color, topLeft = Offset(x, baseY - bh), size = Size(bw, bh))
    if (random.nextFloat() < 0.5f) {
      // Rooftop block / antenna.
      drawRect(
        color,
        topLeft = Offset(x + bw * 0.30f, baseY - bh - 26f * unit),
        size = Size(bw * 0.36f, 26f * unit),
      )
    }
    val cols = (bw / (34f * unit)).toInt().coerceAtLeast(1)
    val rows = (bh / (46f * unit)).toInt().coerceAtLeast(1)
    for (c in 0 until cols) {
      for (r in 0 until rows) {
        if (random.nextFloat() < 0.42f) {
          val wx = x + bw * (c + 0.5f) / cols
          val wy = baseY - bh + bh * (r + 0.5f) / rows
          drawRect(
            windowColors[random.nextInt(windowColors.size)].copy(alpha = windowAlpha),
            topLeft = Offset(wx - 7f * unit, wy - 10f * unit),
            size = Size(14f * unit, 20f * unit),
          )
        }
      }
    }
    x += bw + size.width * 0.012f
  }
}

private fun DrawScope.drawSakuraSky() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF4FA8E8),
      0.38f to Color(0xFF9FD4F5),
      0.68f to Color(0xFFFFD9E4),
      1f to Color(0xFFFFB9C9),
    ),
  )
  // Big anime sun disc with a coral ring.
  glow(Color(0xFFFFE9B8), w * 0.30f, h * 0.26f, w * 0.62f, 0.55f)
  drawCircle(Color(0xFFFFF6DC), radius = w * 0.155f, center = Offset(w * 0.30f, h * 0.26f))
  drawCircle(
    Color(0xFFF08A72).copy(alpha = 0.85f),
    radius = w * 0.175f,
    center = Offset(w * 0.30f, h * 0.26f),
    style = Stroke(width = w * 0.012f),
  )
  celCloud(w * 0.72f, h * 0.16f, w * 0.30f, Color.White, Color(0xFF7FB6DE))
  celCloud(w * 0.16f, h * 0.44f, w * 0.24f, Color(0xFFFFF2F6), Color(0xFFD98CA8))
  celCloud(w * 0.86f, h * 0.52f, w * 0.20f, Color.White.copy(alpha = 0.92f), Color(0xFF9CC4E4))
  birds(seed = 7, count = 7, color = Color(0xFF274B73).copy(alpha = 0.8f), maxY = h * 0.42f)
  // Snow-capped cone mountain behind the gate.
  val peakX = w * 0.62f
  val peakY = h * 0.60f
  val footY = h * 0.86f
  val mountain = Path()
  mountain.moveTo(peakX - w * 0.52f, footY)
  mountain.quadraticTo(peakX - w * 0.16f, h * 0.70f, peakX, peakY)
  mountain.quadraticTo(peakX + w * 0.16f, h * 0.70f, peakX + w * 0.52f, footY)
  mountain.close()
  drawPath(
    mountain,
    Brush.verticalGradient(listOf(Color(0xFF5B7FB8), Color(0xFF33507E)), startY = peakY, endY = footY),
  )
  val snow = Path()
  snow.moveTo(peakX - w * 0.115f, h * 0.665f)
  snow.quadraticTo(peakX - w * 0.05f, h * 0.625f, peakX, peakY)
  snow.quadraticTo(peakX + w * 0.05f, h * 0.625f, peakX + w * 0.115f, h * 0.665f)
  snow.lineTo(peakX + w * 0.055f, h * 0.645f)
  snow.lineTo(peakX + w * 0.01f, h * 0.675f)
  snow.lineTo(peakX - w * 0.045f, h * 0.645f)
  snow.close()
  drawPath(snow, Color.White)
  // Foreground hill and the torii gate.
  ridge(
    baseY = h * 0.90f,
    amplitude = h * 0.016f,
    freqA = 1.2f,
    phaseA = 0.8f,
    freqB = 2.8f,
    phaseB = 1.9f,
    brush = Brush.verticalGradient(listOf(Color(0xFF2E4A6B), Color(0xFF16283F)), startY = h * 0.86f, endY = h),
  )
  torii(cx = w * 0.34f, baseY = h * 0.985f, width = w * 0.52f, height = h * 0.20f, color = Color(0xFF8E2A3C))
  torii(cx = w * 0.34f, baseY = h * 0.985f, width = w * 0.52f, height = h * 0.20f, color = Color(0xFFB03A4B).copy(alpha = 0.35f))
  drawSakuraBranch()
  drawFallingPetals()
}

private fun DrawScope.drawNeonCity() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF07031C),
      0.45f to Color(0xFF180B3D),
      0.78f to Color(0xFF2A1052),
      1f to Color(0xFF12082B),
    ),
  )
  stars(seed = 17, count = 110, maxY = h * 0.45f, minAlpha = 0.25f, tint = Color(0xFFD8E6FF))
  glow(Color(0xFFBFE9FF), w * 0.80f, h * 0.13f, w * 0.40f, 0.32f)
  drawCircle(Color(0xFFF2F8FF), radius = w * 0.052f, center = Offset(w * 0.80f, h * 0.13f))
  drawCircle(Color(0xFF140A38).copy(alpha = 0.85f), radius = w * 0.045f, center = Offset(w * 0.822f, h * 0.124f))
  glow(Color(0xFFFF4FD8), w * 0.16f, h * 0.58f, w * 0.62f, 0.20f)
  glow(Color(0xFF2BD9FF), w * 0.88f, h * 0.66f, w * 0.58f, 0.18f)
  buildingRow(
    baseY = h * 0.92f,
    seed = 23,
    color = Color(0xFF241447),
    windowColors = listOf(Color(0xFF2BD9FF), Color(0xFFFFE29A), Color(0xFFFF8FE0)),
    minHeight = h * 0.30f,
    maxHeight = h * 0.52f,
    windowAlpha = 0.75f,
  )
  buildingRow(
    baseY = h * 1.0f,
    seed = 29,
    color = Color(0xFF0D0524),
    windowColors = listOf(Color(0xFFFFE29A), Color(0xFF2BD9FF), Color(0xFFFFFFFF)),
    minHeight = h * 0.20f,
    maxHeight = h * 0.38f,
    windowAlpha = 0.9f,
  )
  // Neon signs: a glowing plate with bright strokes inside, no lettering needed.
  val signs =
    listOf(
      Triple(0.14f, 0.60f, Color(0xFFFF4FD8)),
      Triple(0.46f, 0.70f, Color(0xFF2BD9FF)),
      Triple(0.78f, 0.62f, Color(0xFFFFB35C)),
      Triple(0.62f, 0.82f, Color(0xFF7CFF6B)),
    )
  signs.forEachIndexed { index, (fx, fy, color) ->
    val sx = w * fx
    val sy = h * fy
    val sw = w * 0.085f
    val sh = h * 0.115f
    glow(color, sx + sw / 2f, sy + sh / 2f, w * 0.20f, 0.30f)
    drawRoundRect(
      color.copy(alpha = 0.16f),
      topLeft = Offset(sx, sy),
      size = Size(sw, sh),
      cornerRadius = CornerRadius(10f * unit, 10f * unit),
    )
    drawRoundRect(
      color,
      topLeft = Offset(sx, sy),
      size = Size(sw, sh),
      cornerRadius = CornerRadius(10f * unit, 10f * unit),
      style = Stroke(width = 4f * unit),
    )
    repeat(3) { line ->
      val ly = sy + sh * (0.26f + 0.24f * line)
      val inset = sw * (0.18f + 0.10f * ((index + line) % 2))
      drawLine(
        color,
        Offset(sx + inset, ly),
        Offset(sx + sw - inset, ly),
        strokeWidth = 6f * unit,
        cap = StrokeCap.Round,
      )
    }
  }
  // Rain streaks slanting through the neon light.
  val rain = Random(31)
  repeat(130) {
    val x = rain.nextFloat() * w
    val y = rain.nextFloat() * h
    val len = (26f + 44f * rain.nextFloat()) * unit
    drawLine(
      Color(0xFFBFE9FF).copy(alpha = 0.10f + 0.22f * rain.nextFloat()),
      Offset(x, y),
      Offset(x - len * 0.22f, y + len),
      strokeWidth = 2.2f * unit,
      cap = StrokeCap.Round,
    )
  }
  // Wet-street reflections pooling at the bottom.
  drawRect(
    Brush.verticalGradient(
      listOf(Color.Transparent, Color(0xFFFF4FD8).copy(alpha = 0.14f), Color(0xFF2BD9FF).copy(alpha = 0.10f)),
      startY = h * 0.90f,
      endY = h,
    ),
    topLeft = Offset(0f, h * 0.90f),
    size = Size(w, h * 0.10f),
  )
}

private fun DrawScope.drawHeroSunset() {
  val w = size.width
  val h = size.height
  val sunX = w * 0.5f
  val sunY = h * 0.46f
  val sunR = w * 0.34f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF24104D),
      0.34f to Color(0xFF7A2456),
      0.55f to Color(0xFFE8546B),
      0.72f to Color(0xFFFF9E4F),
      0.86f to Color(0xFFFFD23F),
      1f to Color(0xFF3A1650),
    ),
  )
  stars(seed = 37, count = 60, maxY = h * 0.26f, minAlpha = 0.2f, tint = Color(0xFFFFE3D6))
  speedLineBurst(sunX, sunY, sunR * 1.06f, w * 0.95f, 46, Color.White, seed = 41, maxWidth = w * 0.006f)
  glow(Color(0xFFFFC46B), sunX, sunY, w * 0.85f, 0.55f)
  // Striped retro sun: gradient disc with sky-coloured cuts thickening towards its base.
  drawCircle(
    Brush.verticalGradient(
      listOf(Color(0xFFFFF3C4), Color(0xFFFFB35C), Color(0xFFFF6B6B)),
      startY = sunY - sunR,
      endY = sunY + sunR,
    ),
    radius = sunR,
    center = Offset(sunX, sunY),
  )
  var cutY = sunY + sunR * 0.08f
  var cutH = sunR * 0.028f
  while (cutY < sunY + sunR) {
    val dy = (cutY - sunY) / sunR
    val halfChord = sunR * sqrt((1f - dy * dy).coerceAtLeast(0f))
    drawRect(
      lerp(Color(0xFFE8546B), Color(0xFFFF9E4F), ((cutY / h) - 0.45f).coerceIn(0f, 1f)),
      topLeft = Offset(sunX - halfChord, cutY),
      size = Size(halfChord * 2f, cutH),
    )
    cutY += cutH + sunR * 0.11f
    cutH *= 1.55f
  }
  celCloud(w * 0.18f, h * 0.30f, w * 0.26f, Color(0xFFFFD9C4), Color(0xFFB83A5E))
  celCloud(w * 0.84f, h * 0.22f, w * 0.22f, Color(0xFFFFE3D6), Color(0xFF9A3A6B))
  birds(seed = 43, count = 9, color = Color(0xFF2A1240).copy(alpha = 0.9f), maxY = h * 0.52f)
  jaggedRange(
    baseY = h * 0.82f,
    amplitude = h * 0.075f,
    seed = 47,
    count = 8,
    brush = Brush.verticalGradient(listOf(Color(0xFF4A1E52), Color(0xFF2A1240)), startY = h * 0.72f, endY = h * 0.90f),
  )
  ridge(
    baseY = h * 0.92f,
    amplitude = h * 0.020f,
    freqA = 1.3f,
    phaseA = 2.2f,
    freqB = 3.0f,
    phaseB = 0.7f,
    brush = Brush.verticalGradient(listOf(Color(0xFF241038), Color(0xFF0B0416)), startY = h * 0.88f, endY = h),
  )
  pinesAlongRidge(
    baseY = h * 0.92f,
    amplitude = h * 0.020f,
    freqA = 1.3f,
    phaseA = 2.2f,
    freqB = 3.0f,
    phaseB = 0.7f,
    seed = 53,
    count = 18,
    minHeight = h * 0.026f,
    maxHeight = h * 0.056f,
    color = Color(0xFF120826),
  )
}

private fun DrawScope.drawCometNight() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF030826),
      0.42f to Color(0xFF0B2060),
      0.72f to Color(0xFF1D4390),
      1f to Color(0xFF0A1C44),
    ),
  )
  stars(seed = 59, count = 190, maxY = h * 0.78f)
  brightStars(
    listOf(
      Triple(0.12f, 0.10f, 3.2f),
      Triple(0.88f, 0.08f, 2.8f),
      Triple(0.64f, 0.30f, 2.5f),
      Triple(0.30f, 0.38f, 2.4f),
    ),
  )
  // Milky-way band: soft glows strung along a diagonal with dense tiny stars.
  for (i in 0..7) {
    val t = i / 7f
    glow(
      Color(0xFFBFD8FF),
      w * (0.08f + 0.80f * t),
      h * (0.62f - 0.48f * t),
      w * 0.30f,
      0.10f,
    )
  }
  val milky = Random(61)
  repeat(150) {
    val t = milky.nextFloat()
    val spread = (milky.nextFloat() - 0.5f) * 0.16f
    val x = w * (0.08f + 0.80f * t + spread)
    val y = h * (0.62f - 0.48f * t + spread * 0.7f)
    drawCircle(
      Color.White.copy(alpha = 0.25f + 0.55f * milky.nextFloat()),
      radius = (0.7f + 1.6f * milky.nextFloat()) * unit,
      center = Offset(x, y),
    )
  }
  // Comet: bright head with a fanning tapered tail.
  val headX = w * 0.72f
  val headY = h * 0.20f
  val tail = Random(67)
  repeat(26) {
    val spreadY = (tail.nextFloat() - 0.5f) * h * 0.10f
    val length = w * (0.42f + 0.34f * tail.nextFloat())
    drawLine(
      Color(0xFF9FE8FF).copy(alpha = 0.10f + 0.30f * tail.nextFloat()),
      Offset(headX, headY),
      Offset(headX - length, headY - length * 0.42f + spreadY),
      strokeWidth = (1.6f + 3.4f * tail.nextFloat()) * unit,
      cap = StrokeCap.Round,
    )
  }
  glow(Color(0xFFBFF3FF), headX, headY, w * 0.26f, 0.65f)
  drawCircle(Color.White, radius = w * 0.020f, center = Offset(headX, headY))
  // Hill, lone tree and a house with one lit window.
  ridge(
    baseY = h * 0.88f,
    amplitude = h * 0.030f,
    freqA = 1.0f,
    phaseA = 1.4f,
    freqB = 2.4f,
    phaseB = 0.4f,
    brush = Brush.verticalGradient(listOf(Color(0xFF0D2450), Color(0xFF050F28)), startY = h * 0.82f, endY = h),
  )
  val treeX = w * 0.24f
  val treeBase = h * 0.905f
  drawTaperedCurve(Color(0xFF040B1E), 26f * unit, 10f * unit, 18) { t ->
    Offset(treeX + sin(t * 2.2f) * 22f * unit, treeBase - t * h * 0.13f)
  }
  val canopy = Random(71)
  repeat(26) {
    val angle = canopy.nextFloat() * 2f * PI
    val dist = canopy.nextFloat() * w * 0.115f
    drawCircle(
      Color(0xFF071633),
      radius = w * (0.035f + 0.045f * canopy.nextFloat()),
      center = Offset(
        treeX + (cos(angle) * dist).toFloat(),
        treeBase - h * 0.155f + (sin(angle) * dist * 0.62f).toFloat(),
      ),
    )
  }
  val houseX = w * 0.66f
  val houseY = h * 0.925f
  drawRect(Color(0xFF040B1E), topLeft = Offset(houseX, houseY), size = Size(w * 0.16f, h * 0.055f))
  val roof = Path()
  roof.moveTo(houseX - w * 0.02f, houseY)
  roof.lineTo(houseX + w * 0.08f, houseY - h * 0.042f)
  roof.lineTo(houseX + w * 0.18f, houseY)
  roof.close()
  drawPath(roof, Color(0xFF040B1E))
  glow(Color(0xFFFFC46B), houseX + w * 0.08f, houseY + h * 0.028f, w * 0.09f, 0.5f)
  drawRect(
    Color(0xFFFFD98A),
    topLeft = Offset(houseX + w * 0.062f, houseY + h * 0.016f),
    size = Size(w * 0.036f, h * 0.026f),
  )
  // Distant town lights along the horizon.
  val town = Random(73)
  repeat(42) {
    val x = town.nextFloat() * w
    val y = h * (0.855f + 0.03f * town.nextFloat())
    drawCircle(
      Color(0xFFFFD98A).copy(alpha = 0.35f + 0.55f * town.nextFloat()),
      radius = (1.4f + 2.2f * town.nextFloat()) * unit,
      center = Offset(x, y),
    )
  }
}

private val MANGA_PAPER = Color(0xFFF7F1E3)
private val MANGA_INK = Color(0xFF14141A)
private val MANGA_RED = Color(0xFFC62F3B)

private fun DrawScope.drawInkHalftone() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(listOf(Color(0xFFFBF6EA), MANGA_PAPER, Color(0xFFEFE4CE))),
  )
  // Screentone clouds: dense at the focus, dissolving outwards.
  halftone(w * 0.86f, h * 0.14f, w * 0.52f, w * 0.045f, w * 0.016f, MANGA_INK.copy(alpha = 0.88f), w * 0.98f, h * 0.02f)
  halftone(w * 0.08f, h * 0.88f, w * 0.46f, w * 0.045f, w * 0.015f, MANGA_INK.copy(alpha = 0.80f), -w * 0.05f, h * 1.02f)
  halftone(w * 0.92f, h * 0.62f, w * 0.30f, w * 0.040f, w * 0.011f, MANGA_INK.copy(alpha = 0.55f), w * 1.05f, h * 0.62f)
  // Bold ink sun with a paper ring and a thin orbit line.
  val sunX = w * 0.42f
  val sunY = h * 0.36f
  drawCircle(MANGA_INK, radius = w * 0.235f, center = Offset(sunX, sunY))
  drawCircle(
    MANGA_INK.copy(alpha = 0.75f),
    radius = w * 0.285f,
    center = Offset(sunX, sunY),
    style = Stroke(width = w * 0.008f),
  )
  drawCircle(
    MANGA_RED,
    radius = w * 0.052f,
    center = Offset(sunX + w * 0.285f * 0.72f, sunY - w * 0.285f * 0.70f),
  )
  // Diagonal brush strokes sweeping under the sun.
  val strokes =
    listOf(
      Triple(0.60f, 0.030f, 1.0f),
      Triple(0.665f, 0.020f, 0.75f),
      Triple(0.72f, 0.013f, 0.5f),
    )
  strokes.forEachIndexed { index, (fy, widthFrac, alpha) ->
    val y = h * fy
    drawTaperedCurve(MANGA_INK.copy(alpha = alpha), w * widthFrac, w * widthFrac * 0.25f, 26) { t ->
      Offset(w * (-0.05f + 1.10f * t), y - h * 0.05f * t + sin(t * 5f + index) * h * 0.004f)
    }
  }
  // Hanko stamp: red square with paper strokes, bottom right.
  val stamp = w * 0.115f
  val stampX = w * 0.80f
  val stampY = h * 0.845f
  rotate(-4f, Offset(stampX + stamp / 2f, stampY + stamp / 2f)) {
    drawRoundRect(
      MANGA_RED,
      topLeft = Offset(stampX, stampY),
      size = Size(stamp, stamp),
      cornerRadius = CornerRadius(stamp * 0.10f, stamp * 0.10f),
    )
    drawLine(
      MANGA_PAPER,
      Offset(stampX + stamp * 0.24f, stampY + stamp * 0.30f),
      Offset(stampX + stamp * 0.76f, stampY + stamp * 0.30f),
      strokeWidth = stamp * 0.09f,
      cap = StrokeCap.Round,
    )
    drawLine(
      MANGA_PAPER,
      Offset(stampX + stamp * 0.50f, stampY + stamp * 0.18f),
      Offset(stampX + stamp * 0.50f, stampY + stamp * 0.62f),
      strokeWidth = stamp * 0.09f,
      cap = StrokeCap.Round,
    )
    drawLine(
      MANGA_PAPER,
      Offset(stampX + stamp * 0.28f, stampY + stamp * 0.78f),
      Offset(stampX + stamp * 0.72f, stampY + stamp * 0.78f),
      strokeWidth = stamp * 0.09f,
      cap = StrokeCap.Round,
    )
  }
}

private fun DrawScope.drawSpeedLines() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFFFBF2), MANGA_PAPER, Color(0xFFF1E7D2))))
  val cx = w * 0.5f
  val cy = h * 0.44f
  halftone(w * 0.02f, h * 0.04f, w * 0.34f, w * 0.042f, w * 0.013f, MANGA_INK.copy(alpha = 0.7f), -w * 0.08f, -h * 0.04f)
  halftone(w * 0.98f, h * 0.94f, w * 0.34f, w * 0.042f, w * 0.013f, MANGA_INK.copy(alpha = 0.7f), w * 1.08f, h * 1.04f)
  speedLineBurst(cx, cy, w * 0.30f, w * 1.05f, 110, MANGA_INK, seed = 79, maxWidth = w * 0.009f)
  speedLineBurst(cx, cy, w * 0.24f, w * 0.62f, 60, MANGA_INK.copy(alpha = 0.55f), seed = 83, maxWidth = w * 0.006f)
  // Clear centre: paper disc, ink ring, red core with a paper highlight.
  drawCircle(MANGA_PAPER, radius = w * 0.235f, center = Offset(cx, cy))
  drawCircle(MANGA_INK, radius = w * 0.235f, center = Offset(cx, cy), style = Stroke(width = w * 0.016f))
  drawCircle(
    MANGA_INK.copy(alpha = 0.6f),
    radius = w * 0.275f,
    center = Offset(cx, cy),
    style = Stroke(width = w * 0.006f),
  )
  drawCircle(MANGA_RED, radius = w * 0.105f, center = Offset(cx, cy))
  drawCircle(Color.White.copy(alpha = 0.85f), radius = w * 0.030f, center = Offset(cx - w * 0.038f, cy - w * 0.040f))
  // Ink ground strokes anchoring the bottom.
  repeat(3) { i ->
    val y = h * (0.86f + 0.035f * i)
    drawTaperedCurve(MANGA_INK.copy(alpha = 0.85f - 0.2f * i), w * (0.020f - 0.004f * i), w * 0.004f, 24) { t ->
      Offset(w * (0.06f + 0.88f * t), y + sin(t * 4f + i * 2f) * h * 0.003f)
    }
  }
}

private fun DrawScope.drawNightPanels() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(listOf(Color(0xFF0B0B12), Color(0xFF14141E), Color(0xFF0A0A10))))
  halftone(w * 0.95f, h * 0.05f, w * 0.36f, w * 0.040f, w * 0.011f, Color.White.copy(alpha = 0.5f), w * 1.08f, -h * 0.03f)
  halftone(w * 0.04f, h * 0.97f, w * 0.36f, w * 0.040f, w * 0.011f, Color.White.copy(alpha = 0.45f), -w * 0.08f, h * 1.05f)
  val panelBorder = Color(0xFFF2EDE0)
  fun panel(
    x: Float,
    y: Float,
    pw: Float,
    ph: Float,
    tilt: Float,
    content: DrawScope.() -> Unit,
  ) {
    rotate(tilt, Offset(x + pw / 2f, y + ph / 2f)) {
      drawRect(Color(0xFF101018), topLeft = Offset(x, y), size = Size(pw, ph))
      withTransform({ clipRect(x, y, x + pw, y + ph) }) { content() }
      drawRect(panelBorder, topLeft = Offset(x, y), size = Size(pw, ph), style = Stroke(width = 5f * unit))
    }
  }
  // Panel 1: crescent moon over screentone sky.
  panel(w * 0.09f, h * 0.07f, w * 0.82f, h * 0.30f, -1.2f) {
    halftone(w * 0.5f, h * 0.22f, w * 0.55f, w * 0.038f, w * 0.010f, Color.White.copy(alpha = 0.55f), w * 0.5f, h * 0.05f)
    stars(seed = 89, count = 70, maxY = h * 0.36f, minAlpha = 0.3f)
    drawCircle(Color(0xFFF7F1E3), radius = w * 0.085f, center = Offset(w * 0.68f, h * 0.19f))
    drawCircle(Color(0xFF101018), radius = w * 0.075f, center = Offset(w * 0.715f, h * 0.178f))
    ridge(
      baseY = h * 0.345f,
      amplitude = h * 0.012f,
      freqA = 1.4f,
      phaseA = 0.6f,
      freqB = 3.0f,
      phaseB = 1.2f,
      brush = Brush.verticalGradient(listOf(Color(0xFF23232F), Color(0xFF101018)), startY = h * 0.32f, endY = h * 0.38f),
    )
  }
  // Panel 2: city silhouette, white windows, one red sign.
  panel(w * 0.09f, h * 0.405f, w * 0.52f, h * 0.27f, 0.8f) {
    buildingRow(
      baseY = h * 0.675f,
      seed = 97,
      color = Color(0xFF050508),
      windowColors = listOf(Color.White, Color(0xFFFFD98A)),
      minHeight = h * 0.10f,
      maxHeight = h * 0.20f,
      windowAlpha = 0.9f,
    )
    drawRect(MANGA_RED, topLeft = Offset(w * 0.20f, h * 0.50f), size = Size(w * 0.045f, h * 0.085f))
    drawLine(
      Color.White,
      Offset(w * 0.222f, h * 0.515f),
      Offset(w * 0.222f, h * 0.57f),
      strokeWidth = 4f * unit,
      cap = StrokeCap.Round,
    )
  }
  // Panel 3: speed-line burst with a red core.
  panel(w * 0.645f, h * 0.405f, w * 0.265f, h * 0.27f, -0.8f) {
    speedLineBurst(w * 0.777f, h * 0.54f, w * 0.055f, w * 0.30f, 56, Color.White, seed = 101, maxWidth = w * 0.006f)
    drawCircle(MANGA_RED, radius = w * 0.042f, center = Offset(w * 0.777f, h * 0.54f))
  }
  // Panel 4: ink waves.
  panel(w * 0.09f, h * 0.71f, w * 0.82f, h * 0.22f, 0.6f) {
    for (row in 0 until 4) {
      val y = h * (0.775f + 0.042f * row)
      val offset = if (row % 2 == 0) 0f else w * 0.07f
      var x = w * 0.02f + offset
      while (x < w * 0.98f) {
        drawArc(
          color = Color.White.copy(alpha = 0.85f - 0.14f * row),
          startAngle = 180f,
          sweepAngle = 180f,
          useCenter = false,
          topLeft = Offset(x, y - w * 0.045f),
          size = Size(w * 0.14f, w * 0.09f),
          style = Stroke(width = 4.5f * unit, cap = StrokeCap.Round),
        )
        x += w * 0.14f
      }
    }
  }
}

private fun DrawScope.drawWaveInk() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  val indigo = Color(0xFF1D3557)
  val midBlue = Color(0xFF457B9D)
  val paleBlue = Color(0xFFA8DADC)
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFBF3DF), Color(0xFFF3E7CB), Color(0xFFEAD9B8))))
  // Red sun behind the wave.
  drawCircle(MANGA_RED.copy(alpha = 0.92f), radius = w * 0.17f, center = Offset(w * 0.72f, h * 0.20f))
  halftone(w * 0.10f, h * 0.10f, w * 0.34f, w * 0.042f, w * 0.012f, indigo.copy(alpha = 0.55f), -w * 0.04f, -h * 0.03f)
  // The great curl: concentric ink arcs spiralling in, foam claws along the crest.
  val curlX = w * 0.40f
  val curlY = h * 0.42f
  val arcColors = listOf(indigo, midBlue, indigo, paleBlue, midBlue, indigo)
  for (i in 0 until 6) {
    val r = w * (0.46f - 0.062f * i)
    drawArc(
      color = arcColors[i],
      startAngle = 105f + i * 14f,
      sweepAngle = 235f - i * 10f,
      useCenter = false,
      topLeft = Offset(curlX - r, curlY - r),
      size = Size(r * 2f, r * 2f),
      style = Stroke(width = w * (0.052f - 0.005f * i), cap = StrokeCap.Round),
    )
  }
  // Foam: white discs with indigo rims riding the outer crest, shrinking down the face.
  val foam = Random(103)
  repeat(34) {
    val t = it / 33f
    val angle = (200f - 215f * t) * PI / 180.0
    val r = w * (0.475f + 0.02f * foam.nextFloat())
    val fx = curlX + (cos(angle) * r).toFloat()
    val fy = curlY + (sin(angle) * r).toFloat()
    val fr = w * (0.020f + 0.030f * sin(t * PI).toFloat()) * (0.7f + 0.6f * foam.nextFloat())
    drawCircle(Color.White, radius = fr, center = Offset(fx, fy))
    drawCircle(indigo.copy(alpha = 0.8f), radius = fr, center = Offset(fx, fy), style = Stroke(width = 3f * unit))
  }
  // Spray droplets flung off the crest.
  repeat(46) {
    val angle = (150f + 130f * foam.nextFloat()) * PI / 180.0
    val r = w * (0.50f + 0.16f * foam.nextFloat())
    drawCircle(
      midBlue.copy(alpha = 0.35f + 0.5f * foam.nextFloat()),
      radius = (2f + 6f * foam.nextFloat()) * unit,
      center = Offset(curlX + (cos(angle) * r).toFloat(), curlY + (sin(angle) * r).toFloat()),
    )
  }
  // Wave body sweeping to the bottom, then scalloped sea rows.
  val body = Path()
  body.moveTo(-w * 0.05f, h * 0.72f)
  body.quadraticTo(w * 0.30f, h * 0.58f, w * 0.62f, h * 0.70f)
  body.quadraticTo(w * 0.88f, h * 0.79f, w * 1.05f, h * 0.74f)
  body.lineTo(w * 1.05f, h * 1.02f)
  body.lineTo(-w * 0.05f, h * 1.02f)
  body.close()
  drawPath(body, Brush.verticalGradient(listOf(midBlue, indigo), startY = h * 0.62f, endY = h))
  for (row in 0 until 4) {
    val y = h * (0.80f + 0.052f * row)
    val offset = if (row % 2 == 0) 0f else w * 0.075f
    var x = -w * 0.04f + offset
    while (x < w * 1.02f) {
      drawArc(
        color = Color.White.copy(alpha = 0.75f - 0.13f * row),
        startAngle = 180f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(x, y - w * 0.05f),
        size = Size(w * 0.15f, w * 0.10f),
        style = Stroke(width = 5f * unit, cap = StrokeCap.Round),
      )
      x += w * 0.15f
    }
  }
}

/*
 * Anime/Manga scene helpers. Every scene is procedural canvas work drawn once into the cached
 * bitmap: no image assets, so the APK stays lean, and the glass backdrop has colour to refract
 * in light, dark and gray alike (text clarity is the scrim's job, in AppWallpaper).
 */

/** Paper lantern: glowing ribbed oval with caps and a hanging string, centre at ([cx], [cy]). */
private fun DrawScope.lantern(
  cx: Float,
  cy: Float,
  radius: Float,
  body: Color,
  glowColor: Color,
) {
  val unit = size.width / 1080f
  glow(glowColor, cx, cy, radius * 2.6f, 0.35f)
  drawLine(Color.White.copy(alpha = 0.35f), Offset(cx, cy - radius * 2.2f), Offset(cx, cy - radius * 0.92f), strokeWidth = 2.4f * unit)
  drawOval(
    Brush.verticalGradient(
      listOf(lerp(body, Color.White, 0.45f), body, lerp(body, Color.Black, 0.25f)),
      startY = cy - radius,
      endY = cy + radius,
    ),
    topLeft = Offset(cx - radius * 0.78f, cy - radius),
    size = Size(radius * 1.56f, radius * 2f),
  )
  for (i in -2..2) {
    val fx = i / 2.6f
    drawArc(
      color = Color.Black.copy(alpha = 0.18f),
      startAngle = -90f,
      sweepAngle = 180f,
      useCenter = false,
      topLeft = Offset(cx - radius * 0.78f * (1f - fx * fx * 0.55f) + radius * fx * 0.30f, cy - radius),
      size = Size(radius * 1.56f * (1f - fx * fx * 0.55f), radius * 2f),
      style = Stroke(width = 2f * unit),
    )
  }
  drawRect(Color(0xFF2A1A12), topLeft = Offset(cx - radius * 0.30f, cy - radius * 1.06f), size = Size(radius * 0.60f, radius * 0.14f))
  drawRect(Color(0xFF2A1A12), topLeft = Offset(cx - radius * 0.30f, cy + radius * 0.92f), size = Size(radius * 0.60f, radius * 0.14f))
  drawLine(MANGA_RED, Offset(cx, cy + radius * 1.06f), Offset(cx, cy + radius * 1.45f), strokeWidth = 3.4f * unit, cap = StrokeCap.Round)
}

/** Faceted crystal shard rising from ([cx], [baseY]). */
private fun DrawScope.crystal(
  cx: Float,
  baseY: Float,
  height: Float,
  halfWidth: Float,
  color: Color,
) {
  val tip = Offset(cx, baseY - height)
  val left = Path()
  left.moveTo(cx - halfWidth, baseY)
  left.lineTo(cx - halfWidth * 0.55f, baseY - height * 0.62f)
  left.lineTo(tip.x, tip.y)
  left.lineTo(cx, baseY)
  left.close()
  drawPath(left, Brush.verticalGradient(listOf(lerp(color, Color.White, 0.55f), color), startY = tip.y, endY = baseY))
  val right = Path()
  right.moveTo(cx + halfWidth, baseY)
  right.lineTo(cx + halfWidth * 0.55f, baseY - height * 0.62f)
  right.lineTo(tip.x, tip.y)
  right.lineTo(cx, baseY)
  right.close()
  drawPath(right, Brush.verticalGradient(listOf(lerp(color, Color.White, 0.15f), lerp(color, Color.Black, 0.35f)), startY = tip.y, endY = baseY))
  drawLine(Color.White.copy(alpha = 0.75f), tip, Offset(cx, baseY), strokeWidth = halfWidth * 0.07f, cap = StrokeCap.Round)
}

/** Hanko stamp: red rounded square with paper strokes, top-left at ([x], [y]). */
private fun DrawScope.hankoStamp(
  x: Float,
  y: Float,
  stamp: Float,
  tilt: Float = -4f,
) {
  rotate(tilt, Offset(x + stamp / 2f, y + stamp / 2f)) {
    drawRoundRect(MANGA_RED, topLeft = Offset(x, y), size = Size(stamp, stamp), cornerRadius = CornerRadius(stamp * 0.10f, stamp * 0.10f))
    drawLine(MANGA_PAPER, Offset(x + stamp * 0.24f, y + stamp * 0.30f), Offset(x + stamp * 0.76f, y + stamp * 0.30f), strokeWidth = stamp * 0.09f, cap = StrokeCap.Round)
    drawLine(MANGA_PAPER, Offset(x + stamp * 0.50f, y + stamp * 0.18f), Offset(x + stamp * 0.50f, y + stamp * 0.62f), strokeWidth = stamp * 0.09f, cap = StrokeCap.Round)
    drawLine(MANGA_PAPER, Offset(x + stamp * 0.28f, y + stamp * 0.78f), Offset(x + stamp * 0.72f, y + stamp * 0.78f), strokeWidth = stamp * 0.09f, cap = StrokeCap.Round)
  }
}

private fun DrawScope.drawMoonlitShrine() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(0f to Color(0xFF060B26), 0.45f to Color(0xFF12245C), 0.75f to Color(0xFF274B8F), 1f to Color(0xFF0A1738)))
  stars(seed = 211, count = 150, maxY = h * 0.55f, minAlpha = 0.25f, tint = Color(0xFFDCE9FF))
  glow(Color(0xFFF4E9C8), w * 0.72f, h * 0.20f, w * 0.55f, 0.50f)
  drawCircle(Color(0xFFFFF6DC), radius = w * 0.145f, center = Offset(w * 0.72f, h * 0.20f))
  drawCircle(Color(0xFFF0DFB2).copy(alpha = 0.7f), radius = w * 0.030f, center = Offset(w * 0.675f, h * 0.185f))
  drawCircle(Color(0xFFF0DFB2).copy(alpha = 0.55f), radius = w * 0.020f, center = Offset(w * 0.755f, h * 0.225f))
  celCloud(w * 0.22f, h * 0.30f, w * 0.30f, Color(0xFF2A4478), Color(0xFF16295A))
  celCloud(w * 0.88f, h * 0.42f, w * 0.24f, Color(0xFF243C6E), Color(0xFF12224C))
  jaggedRange(baseY = h * 0.80f, amplitude = h * 0.07f, seed = 223, count = 7, brush = Brush.verticalGradient(listOf(Color(0xFF1B3263), Color(0xFF0D1E42)), startY = h * 0.68f, endY = h * 0.86f))
  ridge(baseY = h * 0.90f, amplitude = h * 0.018f, freqA = 1.1f, phaseA = 0.5f, freqB = 2.6f, phaseB = 1.7f, brush = Brush.verticalGradient(listOf(Color(0xFF0A1836), Color(0xFF04091C)), startY = h * 0.86f, endY = h))
  pinesAlongRidge(baseY = h * 0.90f, amplitude = h * 0.018f, freqA = 1.1f, phaseA = 0.5f, freqB = 2.6f, phaseB = 1.7f, seed = 227, count = 16, minHeight = h * 0.028f, maxHeight = h * 0.058f, color = Color(0xFF050E24))
  torii(cx = w * 0.50f, baseY = h * 0.99f, width = w * 0.62f, height = h * 0.24f, color = Color(0xFF7E2233))
  torii(cx = w * 0.50f, baseY = h * 0.99f, width = w * 0.62f, height = h * 0.24f, color = Color(0xFFC24055).copy(alpha = 0.30f))
  lantern(w * 0.16f, h * 0.66f, w * 0.045f, Color(0xFFFFD98A), Color(0xFFFFB35C))
  lantern(w * 0.86f, h * 0.60f, w * 0.038f, Color(0xFFFFB3C7), Color(0xFFFF8FB1))
  lantern(w * 0.78f, h * 0.78f, w * 0.030f, Color(0xFFFFE3A3), Color(0xFFFFC46B))
}

private fun DrawScope.drawCloudSeaDawn() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(0f to Color(0xFF7FC4F0), 0.35f to Color(0xFFBFE6FA), 0.62f to Color(0xFFFFE3C2), 1f to Color(0xFFFFC9A8)))
  glow(Color(0xFFFFE9B8), w * 0.50f, h * 0.34f, w * 0.80f, 0.60f)
  drawCircle(Color(0xFFFFF8E0), radius = w * 0.17f, center = Offset(w * 0.50f, h * 0.34f))
  drawCircle(Color(0xFFF6A56B).copy(alpha = 0.8f), radius = w * 0.19f, center = Offset(w * 0.50f, h * 0.34f), style = Stroke(width = w * 0.010f))
  birds(seed = 229, count = 8, color = Color(0xFF3A5A80).copy(alpha = 0.85f), maxY = h * 0.30f)
  celCloud(w * 0.14f, h * 0.52f, w * 0.34f, Color.White, Color(0xFFF2B8A0))
  celCloud(w * 0.88f, h * 0.48f, w * 0.30f, Color(0xFFFFF4E8), Color(0xFFEDAA94))
  celCloud(w * 0.42f, h * 0.66f, w * 0.40f, Color.White, Color(0xFFF6C4A8))
  celCloud(w * 0.95f, h * 0.78f, w * 0.36f, Color(0xFFFFEFE2), Color(0xFFF0B294))
  celCloud(w * 0.08f, h * 0.86f, w * 0.38f, Color.White, Color(0xFFF8CDB2))
  celCloud(w * 0.55f, h * 0.97f, w * 0.46f, Color(0xFFFFF8F0), Color(0xFFF2BEA2))
}

private fun DrawScope.drawStarfallMeadow() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF02181F), 0.45f to Color(0xFF07303A), 0.75f to Color(0xFF0E4A4A), 1f to Color(0xFF04222A)))
  stars(seed = 233, count = 210, maxY = h * 0.70f, minAlpha = 0.25f, tint = Color(0xFFD8FFF2))
  brightStars(listOf(Triple(0.16f, 0.12f, 3.0f), Triple(0.82f, 0.18f, 2.6f), Triple(0.55f, 0.08f, 2.4f)))
  val meteors = Random(239)
  repeat(9) {
    val hx = w * (0.15f + 0.80f * meteors.nextFloat())
    val hy = h * (0.06f + 0.42f * meteors.nextFloat())
    val len = w * (0.22f + 0.30f * meteors.nextFloat())
    repeat(7) { strand ->
      val spread = (meteors.nextFloat() - 0.5f) * h * 0.03f
      drawLine(Color(0xFFBFFFE8).copy(alpha = 0.10f + 0.30f * meteors.nextFloat()), Offset(hx, hy), Offset(hx - len, hy - len * 0.38f + spread), strokeWidth = (1.4f + 2.6f * meteors.nextFloat()) * unit, cap = StrokeCap.Round)
    }
    glow(Color(0xFFD8FFF2), hx, hy, w * 0.07f, 0.55f)
    drawCircle(Color.White, radius = w * 0.007f, center = Offset(hx, hy))
  }
  ridge(baseY = h * 0.86f, amplitude = h * 0.026f, freqA = 0.9f, phaseA = 1.1f, freqB = 2.2f, phaseB = 0.3f, brush = Brush.verticalGradient(listOf(Color(0xFF0B3D34), Color(0xFF04231D)), startY = h * 0.80f, endY = h))
  ridge(baseY = h * 0.94f, amplitude = h * 0.016f, freqA = 1.4f, phaseA = 2.6f, freqB = 3.1f, phaseB = 1.2f, brush = Brush.verticalGradient(listOf(Color(0xFF062A22), Color(0xFF021511)), startY = h * 0.90f, endY = h))
  val flies = Random(241)
  repeat(70) {
    val x = flies.nextFloat() * w
    val y = h * (0.72f + 0.26f * flies.nextFloat())
    glow(Color(0xFFFFE29A), x, y, w * 0.020f, 0.35f)
    drawCircle(Color(0xFFFFF3C4).copy(alpha = 0.5f + 0.5f * flies.nextFloat()), radius = (1.6f + 2.2f * flies.nextFloat()) * unit, center = Offset(x, y))
  }
}

private fun DrawScope.drawRainyStation() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF2E3D5C), 0.45f to Color(0xFF46587C), 0.72f to Color(0xFF6E7FA3), 1f to Color(0xFF232F4A)))
  celCloud(w * 0.20f, h * 0.14f, w * 0.34f, Color(0xFF54678C), Color(0xFF3A4C6E))
  celCloud(w * 0.82f, h * 0.10f, w * 0.30f, Color(0xFF4A5E84), Color(0xFF334562))
  buildingRow(baseY = h * 0.74f, seed = 251, color = Color(0xFF26334F), windowColors = listOf(Color(0xFFFFD98A), Color(0xFFBFE9FF)), minHeight = h * 0.26f, maxHeight = h * 0.44f, windowAlpha = 0.8f)
  // Train crossing the middle: body, lit windows, stripe and wheels on the track bed.
  val trainY = h * 0.74f
  glow(Color(0xFFFFD98A), w * 0.5f, trainY + h * 0.05f, w * 0.75f, 0.22f)
  drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF3E5A8C), Color(0xFF24365A)), startY = trainY, endY = trainY + h * 0.11f), topLeft = Offset(-w * 0.04f, trainY), size = Size(w * 1.08f, h * 0.11f), cornerRadius = CornerRadius(w * 0.03f, w * 0.03f))
  drawRect(Color(0xFFE8546B), topLeft = Offset(-w * 0.04f, trainY + h * 0.082f), size = Size(w * 1.08f, h * 0.012f))
  repeat(7) { i ->
    val wx = w * (0.04f + 0.135f * i)
    drawRoundRect(Color(0xFFFFE3A3), topLeft = Offset(wx, trainY + h * 0.026f), size = Size(w * 0.095f, h * 0.042f), cornerRadius = CornerRadius(w * 0.012f, w * 0.012f))
    drawLine(Color(0xFF24365A).copy(alpha = 0.55f), Offset(wx + w * 0.047f, trainY + h * 0.026f), Offset(wx + w * 0.047f, trainY + h * 0.068f), strokeWidth = 3f * unit)
  }
  drawRect(Color(0xFF141E33), topLeft = Offset(0f, trainY + h * 0.115f), size = Size(w, h * 0.02f))
  // Wet platform with reflections and a lone umbrella silhouette.
  drawRect(Brush.verticalGradient(listOf(Color(0xFF2A3854), Color(0xFF121B2E)), startY = h * 0.855f, endY = h), topLeft = Offset(0f, h * 0.855f), size = Size(w, h * 0.145f))
  repeat(7) { i ->
    val wx = w * (0.04f + 0.135f * i)
    drawRect(Color(0xFFFFD98A).copy(alpha = 0.16f), topLeft = Offset(wx, h * 0.865f), size = Size(w * 0.095f, h * 0.09f))
  }
  val ux = w * 0.68f
  val uy = h * 0.905f
  val umbrella = Path()
  umbrella.moveTo(ux - w * 0.13f, uy)
  umbrella.quadraticTo(ux, uy - h * 0.075f, ux + w * 0.13f, uy)
  umbrella.quadraticTo(ux + w * 0.065f, uy - h * 0.012f, ux, uy)
  umbrella.quadraticTo(ux - w * 0.065f, uy - h * 0.012f, ux - w * 0.13f, uy)
  umbrella.close()
  drawPath(umbrella, Color(0xFF0B1224))
  drawLine(Color(0xFF0B1224), Offset(ux, uy - h * 0.045f), Offset(ux, uy + h * 0.055f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
  drawCircle(Color(0xFF0B1224), radius = w * 0.020f, center = Offset(ux, uy + h * 0.018f))
  val body = Path()
  body.moveTo(ux - w * 0.026f, h * 0.995f)
  body.lineTo(ux - w * 0.016f, uy + h * 0.032f)
  body.lineTo(ux + w * 0.016f, uy + h * 0.032f)
  body.lineTo(ux + w * 0.026f, h * 0.995f)
  body.close()
  drawPath(body, Color(0xFF0B1224))
  val rain = Random(257)
  repeat(170) {
    val x = rain.nextFloat() * w
    val y = rain.nextFloat() * h
    val len = (30f + 52f * rain.nextFloat()) * unit
    drawLine(Color(0xFFCFE4FF).copy(alpha = 0.08f + 0.20f * rain.nextFloat()), Offset(x, y), Offset(x - len * 0.18f, y + len), strokeWidth = 2f * unit, cap = StrokeCap.Round)
  }
}

private fun DrawScope.drawAuroraValley() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(0f to Color(0xFF020A18), 0.40f to Color(0xFF06283B), 0.70f to Color(0xFF0B3D4A), 1f to Color(0xFF04141F)))
  stars(seed = 263, count = 170, maxY = h * 0.50f, minAlpha = 0.25f, tint = Color(0xFFD8FFF2))
  auroraCurtain(baseY = h * 0.46f, amplitude = h * 0.05f, maxHeight = h * 0.40f, freqA = 0.8f, phaseA = 0.4f, freqB = 1.9f, phaseB = 1.6f, top = Color(0xFF7CFFB2), mid = Color(0xFF2BD9A8), low = Color(0xFFB6FFD9), alpha = 0.85f, seed = 3.1f)
  auroraCurtain(baseY = h * 0.56f, amplitude = h * 0.04f, maxHeight = h * 0.30f, freqA = 1.1f, phaseA = 2.2f, freqB = 2.4f, phaseB = 0.8f, top = Color(0xFF8FE0FF), mid = Color(0xFF3FA8E0), low = Color(0xFFC9F2FF), alpha = 0.55f, seed = 5.7f)
  jaggedRange(baseY = h * 0.82f, amplitude = h * 0.09f, seed = 269, count = 8, brush = Brush.verticalGradient(listOf(Color(0xFF12384A), Color(0xFF071E2A)), startY = h * 0.68f, endY = h * 0.88f))
  ridge(baseY = h * 0.92f, amplitude = h * 0.018f, freqA = 1.2f, phaseA = 0.9f, freqB = 2.8f, phaseB = 2.1f, brush = Brush.verticalGradient(listOf(Color(0xFF06202B), Color(0xFF020D14)), startY = h * 0.88f, endY = h))
  pinesAlongRidge(baseY = h * 0.92f, amplitude = h * 0.018f, freqA = 1.2f, phaseA = 0.9f, freqB = 2.8f, phaseB = 2.1f, seed = 271, count = 20, minHeight = h * 0.030f, maxHeight = h * 0.062f, color = Color(0xFF03141C))
  val cabinX = w * 0.62f
  val cabinY = h * 0.935f
  drawRect(Color(0xFF03141C), topLeft = Offset(cabinX, cabinY), size = Size(w * 0.15f, h * 0.045f))
  val roof = Path()
  roof.moveTo(cabinX - w * 0.02f, cabinY)
  roof.lineTo(cabinX + w * 0.075f, cabinY - h * 0.036f)
  roof.lineTo(cabinX + w * 0.17f, cabinY)
  roof.close()
  drawPath(roof, Color(0xFF03141C))
  glow(Color(0xFFFFC46B), cabinX + w * 0.075f, cabinY + h * 0.023f, w * 0.085f, 0.5f)
  drawRect(Color(0xFFFFD98A), topLeft = Offset(cabinX + w * 0.058f, cabinY + h * 0.012f), size = Size(w * 0.034f, h * 0.024f))
}

private fun DrawScope.drawGoldenWheat() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF8FD0F2), 0.34f to Color(0xFFCDEFFA), 0.58f to Color(0xFFFFEBC2), 1f to Color(0xFFF6C46B)))
  glow(Color(0xFFFFE9B8), w * 0.26f, h * 0.22f, w * 0.62f, 0.55f)
  drawCircle(Color(0xFFFFF8E0), radius = w * 0.115f, center = Offset(w * 0.26f, h * 0.22f))
  celCloud(w * 0.74f, h * 0.16f, w * 0.28f, Color.White, Color(0xFF9CC8E4))
  celCloud(w * 0.14f, h * 0.42f, w * 0.22f, Color(0xFFFFF8EC), Color(0xFFB8D4E8))
  birds(seed = 277, count = 7, color = Color(0xFF4A5A78).copy(alpha = 0.85f), maxY = h * 0.36f)
  ridge(baseY = h * 0.66f, amplitude = h * 0.020f, freqA = 0.9f, phaseA = 0.6f, freqB = 2.1f, phaseB = 1.4f, brush = Brush.verticalGradient(listOf(Color(0xFFF2C46B), Color(0xFFE09A3E)), startY = h * 0.60f, endY = h))
  ridge(baseY = h * 0.80f, amplitude = h * 0.016f, freqA = 1.3f, phaseA = 2.0f, freqB = 2.9f, phaseB = 0.5f, brush = Brush.verticalGradient(listOf(Color(0xFFE8A83E), Color(0xFFC97E26)), startY = h * 0.74f, endY = h))
  // Wheat stalks in the foreground: curved stem with grain chevrons, swaying one way.
  val wheat = Random(281)
  repeat(64) {
    val x = wheat.nextFloat() * w
    val baseY = h * (0.86f + 0.14f * wheat.nextFloat())
    val stalkH = h * (0.10f + 0.13f * wheat.nextFloat())
    val lean = w * (0.02f + 0.05f * wheat.nextFloat())
    val topX = x + lean
    val topY = baseY - stalkH
    val color = if (wheat.nextFloat() < 0.5f) Color(0xFFB8741F) else Color(0xFFD98E2B)
    drawTaperedCurve(color, 4.5f * unit, 2f * unit, 14) { t ->
      Offset(x + lean * t * t, baseY - stalkH * t)
    }
    repeat(6) { grain ->
      val t = grain / 5f
      val gx = topX - lean * (1f - t) * 0.25f
      val gy = topY + stalkH * 0.20f * t
      val gl = w * (0.016f + 0.010f * (1f - t))
      drawLine(color, Offset(gx, gy), Offset(gx - gl, gy - gl * 1.15f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
      drawLine(color, Offset(gx, gy), Offset(gx + gl, gy - gl * 1.15f), strokeWidth = 5f * unit, cap = StrokeCap.Round)
    }
  }
}

private fun DrawScope.drawCrystalCave() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF0A0620), 0.45f to Color(0xFF1B0F42), 0.78f to Color(0xFF123A4A), 1f to Color(0xFF06121F)))
  glow(Color(0xFF2BD9FF), w * 0.30f, h * 0.62f, w * 0.70f, 0.28f)
  glow(Color(0xFFB46BFF), w * 0.78f, h * 0.40f, w * 0.60f, 0.26f)
  // Stalactites hanging from the cave roof.
  val roof = Random(283)
  var rx = -w * 0.02f
  while (rx < w * 1.02f) {
    val rw = w * (0.05f + 0.07f * roof.nextFloat())
    val rh = h * (0.05f + 0.13f * roof.nextFloat())
    val spike = Path()
    spike.moveTo(rx, 0f)
    spike.lineTo(rx + rw, 0f)
    spike.lineTo(rx + rw * 0.5f, rh)
    spike.close()
    drawPath(spike, Brush.verticalGradient(listOf(Color(0xFF241457), Color(0xFF120A33)), startY = 0f, endY = rh))
    rx += rw * 0.82f
  }
  crystal(w * 0.20f, h * 0.98f, h * 0.42f, w * 0.085f, Color(0xFF2BD9FF))
  crystal(w * 0.34f, h * 0.99f, h * 0.30f, w * 0.062f, Color(0xFF7CFFD4))
  crystal(w * 0.10f, h * 0.99f, h * 0.24f, w * 0.050f, Color(0xFF3FA8E0))
  crystal(w * 0.78f, h * 0.98f, h * 0.48f, w * 0.095f, Color(0xFFB46BFF))
  crystal(w * 0.92f, h * 0.99f, h * 0.32f, w * 0.066f, Color(0xFFFF6BD5))
  crystal(w * 0.64f, h * 0.99f, h * 0.26f, w * 0.054f, Color(0xFF8F6BFF))
  crystal(w * 0.50f, h * 1.0f, h * 0.18f, w * 0.042f, Color(0xFF2BD9FF))
  // Light motes drifting up between the shards.
  val motes = Random(293)
  repeat(80) {
    val x = motes.nextFloat() * w
    val y = h * (0.25f + 0.70f * motes.nextFloat())
    val tint = if (motes.nextFloat() < 0.5f) Color(0xFFBFF3FF) else Color(0xFFE3C9FF)
    drawCircle(tint.copy(alpha = 0.25f + 0.60f * motes.nextFloat()), radius = (1.4f + 2.6f * motes.nextFloat()) * unit, center = Offset(x, y))
  }
  lightBeams(w * 0.50f, -h * 0.02f, h * 0.55f, listOf(-16f, -5f, 7f, 18f), w * 0.045f, Color(0xFFBFE9FF), 0.10f)
}

private fun DrawScope.drawFloatingIsles() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(0f to Color(0xFF5FB2EC), 0.40f to Color(0xFFA8DCFA), 0.72f to Color(0xFFD8F2E8), 1f to Color(0xFFFFE8C9)))
  glow(Color(0xFFFFE9B8), w * 0.84f, h * 0.14f, w * 0.50f, 0.50f)
  drawCircle(Color(0xFFFFF8E0), radius = w * 0.085f, center = Offset(w * 0.84f, h * 0.14f))
  birds(seed = 307, count = 8, color = Color(0xFF2E4A6B).copy(alpha = 0.85f), maxY = h * 0.34f)

  fun isle(
    cx: Float,
    topY: Float,
    halfW: Float,
    depth: Float,
    seed: Int,
  ) {
    // Waterfall spilling off one edge before the rock body covers its source.
    drawRect(
      Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.85f), Color(0xFFBFE9FF).copy(alpha = 0f)), startY = topY, endY = topY + depth * 1.5f),
      topLeft = Offset(cx + halfW * 0.42f, topY),
      size = Size(halfW * 0.16f, depth * 1.5f),
    )
    val rock = Path()
    rock.moveTo(cx - halfW, topY)
    rock.quadraticTo(cx - halfW * 0.55f, topY + depth * 0.55f, cx - halfW * 0.10f, topY + depth)
    rock.quadraticTo(cx + halfW * 0.30f, topY + depth * 0.70f, cx + halfW, topY)
    rock.close()
    drawPath(rock, Brush.verticalGradient(listOf(Color(0xFF7A6A8C), Color(0xFF463A5E)), startY = topY, endY = topY + depth))
    val grass = Path()
    grass.moveTo(cx - halfW * 1.04f, topY + depth * 0.03f)
    grass.quadraticTo(cx, topY - depth * 0.22f, cx + halfW * 1.04f, topY + depth * 0.03f)
    grass.quadraticTo(cx, topY + depth * 0.16f, cx - halfW * 1.04f, topY + depth * 0.03f)
    grass.close()
    drawPath(grass, Brush.verticalGradient(listOf(Color(0xFF7ED491), Color(0xFF3E9E5C)), startY = topY - depth * 0.2f, endY = topY + depth * 0.16f))
    val trees = Random(seed)
    repeat(4) {
      val tx = cx + (trees.nextFloat() - 0.5f) * halfW * 1.3f
      pine(tx, topY - depth * 0.02f, depth * (0.30f + 0.22f * trees.nextFloat()), Color(0xFF1E6B3E))
    }
  }

  isle(w * 0.30f, h * 0.34f, w * 0.30f, h * 0.16f, seed = 311)
  isle(w * 0.78f, h * 0.54f, w * 0.24f, h * 0.13f, seed = 313)
  isle(w * 0.24f, h * 0.72f, w * 0.20f, h * 0.11f, seed = 317)
  celCloud(w * 0.62f, h * 0.26f, w * 0.24f, Color.White.copy(alpha = 0.95f), Color(0xFF9CC8E4))
  celCloud(w * 0.10f, h * 0.56f, w * 0.26f, Color.White, Color(0xFFA8D0E8))
  celCloud(w * 0.72f, h * 0.88f, w * 0.34f, Color(0xFFFFF8F0), Color(0xFFF2C9A8))
  celCloud(w * 0.16f, h * 0.96f, w * 0.30f, Color.White, Color(0xFFF6D2B2))
}

private fun DrawScope.drawEmberDragon() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF1A0A2E), 0.38f to Color(0xFF5C1A3E), 0.62f to Color(0xFFC23E4E), 0.82f to Color(0xFFF28C4B), 1f to Color(0xFF2A0E24)))
  stars(seed = 331, count = 70, maxY = h * 0.30f, minAlpha = 0.2f, tint = Color(0xFFFFE3D6))
  glow(Color(0xFFFFC46B), w * 0.50f, h * 0.58f, w * 0.85f, 0.55f)
  drawCircle(Brush.verticalGradient(listOf(Color(0xFFFFF3C4), Color(0xFFFF9E4F)), startY = h * 0.40f, endY = h * 0.76f), radius = w * 0.30f, center = Offset(w * 0.50f, h * 0.58f))
  val ink = Color(0xFF160A1E)
  // Dragon silhouette circling the sun: body thick mid-way, thin at neck and tail, membrane
  // wings, horned head. Drawn in two halves so the taper peaks in the middle.
  fun bodyPoint(t: Float): Offset {
    val angle = (0.15f + 1.55f * t) * PI
    return Offset(w * 0.50f + (cos(angle) * w * 0.40f).toFloat(), h * 0.52f + (sin(angle) * h * 0.20f).toFloat() - h * 0.10f * t)
  }
  drawTaperedCurve(ink, w * 0.008f, w * 0.052f, 24) { bodyPoint(it * 0.5f) }
  drawTaperedCurve(ink, w * 0.052f, w * 0.014f, 24) { bodyPoint(0.5f + it * 0.5f) }
  fun wing(
    rootX: Float,
    rootY: Float,
    dir: Float,
    scale: Float,
  ) {
    val path = Path()
    path.moveTo(rootX, rootY)
    path.quadraticTo(rootX + dir * w * 0.20f * scale, rootY - h * 0.13f * scale, rootX + dir * w * 0.38f * scale, rootY - h * 0.15f * scale)
    path.quadraticTo(rootX + dir * w * 0.30f * scale, rootY - h * 0.05f * scale, rootX + dir * w * 0.34f * scale, rootY + h * 0.015f * scale)
    path.quadraticTo(rootX + dir * w * 0.22f * scale, rootY - h * 0.015f * scale, rootX + dir * w * 0.24f * scale, rootY + h * 0.045f * scale)
    path.quadraticTo(rootX + dir * w * 0.12f * scale, rootY + h * 0.02f * scale, rootX, rootY + h * 0.035f * scale)
    path.close()
    drawPath(path, ink)
  }
  wing(w * 0.46f, h * 0.40f, -1f, 1.0f)
  wing(w * 0.56f, h * 0.38f, 1f, 0.82f)
  val headX = w * 0.50f + (cos(1.70 * PI) * w * 0.40f).toFloat()
  val headY = h * 0.52f + (sin(1.70 * PI) * h * 0.20f).toFloat() - h * 0.10f
  drawCircle(ink, radius = w * 0.038f, center = Offset(headX, headY))
  val snout = Path()
  snout.moveTo(headX + w * 0.01f, headY - w * 0.02f)
  snout.lineTo(headX + w * 0.11f, headY + w * 0.012f)
  snout.lineTo(headX + w * 0.01f, headY + w * 0.035f)
  snout.close()
  drawPath(snout, ink)
  drawLine(ink, Offset(headX - w * 0.015f, headY - w * 0.03f), Offset(headX - w * 0.075f, headY - w * 0.10f), strokeWidth = 7f * unit, cap = StrokeCap.Round)
  drawLine(ink, Offset(headX + w * 0.02f, headY - w * 0.035f), Offset(headX - w * 0.01f, headY - w * 0.11f), strokeWidth = 6f * unit, cap = StrokeCap.Round)
  glow(Color(0xFFFFB35C), headX + w * 0.035f, headY - w * 0.008f, w * 0.035f, 0.8f)
  drawCircle(Color(0xFFFFD23F), radius = w * 0.008f, center = Offset(headX + w * 0.035f, headY - w * 0.008f))
  // Embers rising from the ridge below.
  jaggedRange(baseY = h * 0.92f, amplitude = h * 0.06f, seed = 337, count = 8, brush = Brush.verticalGradient(listOf(Color(0xFF2A1030), Color(0xFF0E0518)), startY = h * 0.84f, endY = h))
  val embers = Random(347)
  repeat(90) {
    val x = embers.nextFloat() * w
    val y = h * (0.45f + 0.55f * embers.nextFloat())
    drawCircle(Color(0xFFFFB35C).copy(alpha = 0.25f + 0.65f * embers.nextFloat()), radius = (1.4f + 2.8f * embers.nextFloat()) * unit, center = Offset(x, y))
  }
}

private fun DrawScope.drawRoninMoon() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFBF6EA), MANGA_PAPER, Color(0xFFEFE0C4))))
  halftone(w * 0.08f, h * 0.06f, w * 0.38f, w * 0.042f, w * 0.013f, MANGA_INK.copy(alpha = 0.75f), -w * 0.06f, -h * 0.04f)
  halftone(w * 0.94f, h * 0.90f, w * 0.34f, w * 0.042f, w * 0.012f, MANGA_INK.copy(alpha = 0.65f), w * 1.06f, h * 1.02f)
  // Big ink moon with a red ring, brush-stroke clouds crossing it.
  drawCircle(MANGA_INK, radius = w * 0.27f, center = Offset(w * 0.50f, h * 0.32f))
  drawCircle(MANGA_RED, radius = w * 0.305f, center = Offset(w * 0.50f, h * 0.32f), style = Stroke(width = w * 0.010f))
  repeat(3) { i ->
    val y = h * (0.26f + 0.075f * i)
    drawTaperedCurve(MANGA_PAPER.copy(alpha = 0.92f - 0.18f * i), w * (0.030f - 0.006f * i), w * 0.004f, 24) { t ->
      Offset(w * (0.08f + 0.84f * t), y + sin(t * 4f + i * 2f) * h * 0.006f)
    }
  }
  birds(seed = 349, count = 6, color = MANGA_INK.copy(alpha = 0.9f), maxY = h * 0.20f)
  ridge(baseY = h * 0.86f, amplitude = h * 0.022f, freqA = 1.0f, phaseA = 0.7f, freqB = 2.5f, phaseB = 1.9f, brush = Brush.verticalGradient(listOf(Color(0xFF2A2A33), MANGA_INK), startY = h * 0.80f, endY = h))
  torii(cx = w * 0.50f, baseY = h * 0.985f, width = w * 0.56f, height = h * 0.21f, color = MANGA_INK)
  drawLine(MANGA_RED, Offset(w * 0.50f, h * 0.775f), Offset(w * 0.50f, h * 0.83f), strokeWidth = w * 0.012f, cap = StrokeCap.Round)
  hankoStamp(w * 0.82f, h * 0.62f, w * 0.10f)
}

private fun DrawScope.drawInkDragon() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFCF8EE), MANGA_PAPER, Color(0xFFF0E3C8))))
  halftone(w * 0.92f, h * 0.08f, w * 0.40f, w * 0.044f, w * 0.014f, MANGA_INK.copy(alpha = 0.8f), w * 1.05f, -h * 0.03f)
  speedLineBurst(w * 0.50f, h * 0.46f, w * 0.42f, w * 0.95f, 64, MANGA_INK.copy(alpha = 0.45f), seed = 353, maxWidth = w * 0.006f)
  drawCircle(MANGA_RED.copy(alpha = 0.92f), radius = w * 0.13f, center = Offset(w * 0.24f, h * 0.20f))
  // Coiled ink dragon: thick tapered body, scale arcs, mane strokes, whiskers, red eye.
  drawTaperedCurve(MANGA_INK, w * 0.075f, w * 0.012f, 48) { t ->
    val angle = (0.30f + 1.85f * t) * PI
    Offset(w * 0.50f + (cos(angle) * w * 0.34f).toFloat(), h * 0.52f + (sin(angle) * h * 0.24f).toFloat())
  }
  repeat(26) { i ->
    val t = i / 25f
    val angle = (0.30f + 1.85f * t) * PI
    val cx = w * 0.50f + (cos(angle) * w * 0.34f).toFloat()
    val cy = h * 0.52f + (sin(angle) * h * 0.24f).toFloat()
    val r = w * (0.052f - 0.034f * t)
    drawArc(color = MANGA_PAPER.copy(alpha = 0.85f), startAngle = (angle * 180.0 / PI).toFloat() + 40f, sweepAngle = 150f, useCenter = false, topLeft = Offset(cx - r, cy - r), size = Size(r * 2f, r * 2f), style = Stroke(width = 3.4f * unit, cap = StrokeCap.Round))
  }
  val headAngle = 0.30 * PI
  val headX = w * 0.50f + (cos(headAngle) * w * 0.34f).toFloat()
  val headY = h * 0.52f + (sin(headAngle) * h * 0.24f).toFloat()
  drawCircle(MANGA_INK, radius = w * 0.062f, center = Offset(headX, headY))
  val jaw = Path()
  jaw.moveTo(headX + w * 0.02f, headY - w * 0.035f)
  jaw.lineTo(headX + w * 0.17f, headY + w * 0.01f)
  jaw.lineTo(headX + w * 0.03f, headY + w * 0.055f)
  jaw.close()
  drawPath(jaw, MANGA_INK)
  repeat(7) { i ->
    val a = (140f + i * 26f) * PI / 180.0
    drawLine(MANGA_INK, Offset(headX, headY), Offset(headX + (cos(a) * w * 0.13f).toFloat(), headY + (sin(a) * w * 0.13f).toFloat()), strokeWidth = 6f * unit, cap = StrokeCap.Round)
  }
  drawTaperedCurve(MANGA_INK, 5f * unit, 1.6f * unit, 20) { t ->
    Offset(headX + w * (0.15f + 0.16f * t), headY + w * 0.01f - sin(t * 3.2f) * w * 0.035f)
  }
  drawCircle(MANGA_PAPER, radius = w * 0.020f, center = Offset(headX + w * 0.028f, headY - w * 0.018f))
  drawCircle(MANGA_RED, radius = w * 0.011f, center = Offset(headX + w * 0.030f, headY - w * 0.018f))
  hankoStamp(w * 0.10f, h * 0.84f, w * 0.10f, tilt = 3f)
}

private fun DrawScope.drawCityInk() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFCF8EE), MANGA_PAPER, Color(0xFFF1E4C9))))
  halftone(w * 0.50f, h * 0.16f, w * 0.62f, w * 0.046f, w * 0.015f, MANGA_INK.copy(alpha = 0.85f), w * 0.50f, -h * 0.10f)
  drawCircle(MANGA_RED, radius = w * 0.105f, center = Offset(w * 0.76f, h * 0.20f))
  drawCircle(MANGA_PAPER, radius = w * 0.105f, center = Offset(w * 0.76f, h * 0.20f), style = Stroke(width = w * 0.008f))
  buildingRow(baseY = h * 0.86f, seed = 359, color = Color(0xFF3A3A44), windowColors = listOf(MANGA_PAPER, Color(0xFFFFD98A)), minHeight = h * 0.30f, maxHeight = h * 0.52f, windowAlpha = 0.9f)
  buildingRow(baseY = h * 1.0f, seed = 367, color = MANGA_INK, windowColors = listOf(MANGA_PAPER, Color(0xFFFFE3A3)), minHeight = h * 0.20f, maxHeight = h * 0.38f, windowAlpha = 0.95f)
  // Vertical sign plates with stroke glyphs, one red.
  val signs = listOf(Triple(0.16f, 0.58f, MANGA_RED), Triple(0.52f, 0.66f, MANGA_PAPER), Triple(0.82f, 0.60f, MANGA_PAPER))
  signs.forEachIndexed { index, (fx, fy, plate) ->
    val sx = w * fx
    val sy = h * fy
    val sw = w * 0.085f
    val sh = h * 0.13f
    drawRect(plate, topLeft = Offset(sx, sy), size = Size(sw, sh))
    drawRect(if (plate == MANGA_RED) MANGA_RED else MANGA_INK, topLeft = Offset(sx, sy), size = Size(sw, sh), style = Stroke(width = 4f * unit))
    val glyph = if (plate == MANGA_RED) MANGA_PAPER else MANGA_INK
    repeat(3) { line ->
      val ly = sy + sh * (0.24f + 0.26f * line)
      val inset = sw * (0.18f + 0.10f * ((index + line) % 2))
      drawLine(glyph, Offset(sx + inset, ly), Offset(sx + sw - inset, ly), strokeWidth = 6f * unit, cap = StrokeCap.Round)
    }
  }
  birds(seed = 373, count = 6, color = MANGA_INK.copy(alpha = 0.85f), maxY = h * 0.30f)
}

private fun DrawScope.drawSamuraiRain() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(listOf(Color(0xFF17171F), Color(0xFF23232E), Color(0xFF101016))))
  halftone(w * 0.06f, h * 0.04f, w * 0.36f, w * 0.040f, w * 0.011f, Color.White.copy(alpha = 0.5f), -w * 0.06f, -h * 0.03f)
  drawCircle(MANGA_RED.copy(alpha = 0.95f), radius = w * 0.16f, center = Offset(w * 0.70f, h * 0.22f))
  drawCircle(Color(0xFFF2EDE0), radius = w * 0.16f, center = Offset(w * 0.70f, h * 0.22f), style = Stroke(width = w * 0.007f))
  // Bamboo stalks framing both edges.
  listOf(0.06f, 0.13f, 0.90f, 0.96f).forEachIndexed { index, fx ->
    val bx = w * fx
    val bw = w * (0.030f - 0.004f * (index % 2))
    drawRect(Color(0xFF0C0C12), topLeft = Offset(bx - bw / 2f, 0f), size = Size(bw, h))
    var ny = h * 0.10f
    while (ny < h) {
      drawLine(Color(0xFFF2EDE0).copy(alpha = 0.35f), Offset(bx - bw / 2f, ny), Offset(bx + bw / 2f, ny), strokeWidth = 3f * unit)
      ny += h * 0.13f
    }
    repeat(5) { leaf ->
      val ly = h * (0.08f + 0.16f * leaf + 0.02f * index)
      val dir = if (fx < 0.5f) 1f else -1f
      drawTaperedCurve(Color(0xFF0C0C12), 7f * unit, 1.5f * unit, 12) { t ->
        Offset(bx + dir * w * 0.11f * t, ly - h * 0.035f * t + h * 0.05f * t * t)
      }
    }
  }
  ridge(baseY = h * 0.90f, amplitude = h * 0.016f, freqA = 1.2f, phaseA = 1.3f, freqB = 2.7f, phaseB = 0.6f, brush = Brush.verticalGradient(listOf(Color(0xFF1E1E28), Color(0xFF08080D)), startY = h * 0.86f, endY = h))
  // Lone swordsman silhouette: hat, robe, katana held low.
  val cx = w * 0.50f
  val groundY = h * 0.985f
  val hat = Path()
  hat.moveTo(cx - w * 0.14f, h * 0.665f)
  hat.quadraticTo(cx, h * 0.615f, cx + w * 0.14f, h * 0.665f)
  hat.quadraticTo(cx, h * 0.688f, cx - w * 0.14f, h * 0.665f)
  hat.close()
  drawPath(hat, Color(0xFF050508))
  val robe = Path()
  robe.moveTo(cx - w * 0.035f, h * 0.685f)
  robe.lineTo(cx + w * 0.035f, h * 0.685f)
  robe.lineTo(cx + w * 0.085f, groundY)
  robe.lineTo(cx + w * 0.018f, groundY)
  robe.lineTo(cx, h * 0.86f)
  robe.lineTo(cx - w * 0.018f, groundY)
  robe.lineTo(cx - w * 0.085f, groundY)
  robe.close()
  drawPath(robe, Color(0xFF050508))
  drawLine(Color(0xFF050508), Offset(cx + w * 0.03f, h * 0.76f), Offset(cx + w * 0.16f, h * 0.83f), strokeWidth = 9f * unit, cap = StrokeCap.Round)
  drawLine(Color(0xFFF2EDE0), Offset(cx + w * 0.16f, h * 0.83f), Offset(cx + w * 0.30f, h * 0.895f), strokeWidth = 4.5f * unit, cap = StrokeCap.Round)
  drawLine(MANGA_RED, Offset(cx - w * 0.045f, h * 0.795f), Offset(cx + w * 0.045f, h * 0.795f), strokeWidth = 7f * unit, cap = StrokeCap.Round)
  val rain = Random(379)
  repeat(190) {
    val x = rain.nextFloat() * w
    val y = rain.nextFloat() * h
    val len = (34f + 60f * rain.nextFloat()) * unit
    drawLine(Color.White.copy(alpha = 0.10f + 0.26f * rain.nextFloat()), Offset(x, y), Offset(x - len * 0.24f, y + len), strokeWidth = 2.2f * unit, cap = StrokeCap.Round)
  }
}

private fun DrawScope.drawSakuraInk() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFCF6EC), MANGA_PAPER, Color(0xFFF3E6CC))))
  halftone(w * 0.94f, h * 0.94f, w * 0.36f, w * 0.042f, w * 0.012f, MANGA_INK.copy(alpha = 0.65f), w * 1.06f, h * 1.04f)
  drawCircle(MANGA_RED.copy(alpha = 0.90f), radius = w * 0.115f, center = Offset(w * 0.24f, h * 0.72f))
  drawSakuraBranch()
  drawFallingPetals()
  // Ink ground strokes and stamp anchor the paper composition.
  repeat(3) { i ->
    val y = h * (0.90f + 0.032f * i)
    drawTaperedCurve(MANGA_INK.copy(alpha = 0.85f - 0.2f * i), w * (0.018f - 0.004f * i), w * 0.004f, 24) { t ->
      Offset(w * (0.05f + 0.62f * t), y + sin(t * 4f + i * 2f) * h * 0.003f)
    }
  }
  hankoStamp(w * 0.84f, h * 0.86f, w * 0.10f)
}

private fun DrawScope.drawMechaDawn() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(0f to Color(0xFF0B0B14), 0.42f to Color(0xFF1D1626), 0.68f to Color(0xFF4A1E33), 1f to Color(0xFF0A0A10)))
  halftone(w * 0.95f, h * 0.05f, w * 0.34f, w * 0.040f, w * 0.011f, Color.White.copy(alpha = 0.5f), w * 1.07f, -h * 0.03f)
  speedLineBurst(w * 0.50f, h * 0.44f, w * 0.40f, w * 0.95f, 72, Color.White.copy(alpha = 0.35f), seed = 383, maxWidth = w * 0.006f)
  glow(Color(0xFFF28C4B), w * 0.50f, h * 0.66f, w * 0.80f, 0.40f)
  drawCircle(MANGA_RED.copy(alpha = 0.92f), radius = w * 0.24f, center = Offset(w * 0.50f, h * 0.66f))
  buildingRow(baseY = h * 1.0f, seed = 389, color = Color(0xFF050508), windowColors = listOf(Color(0xFFFFD98A), Color.White), minHeight = h * 0.14f, maxHeight = h * 0.30f, windowAlpha = 0.9f)
  // Giant mecha head silhouette: angular helm, V-fin, glowing eyes, jaw vents.
  val ink = Color(0xFF0D0D16)
  val helm = Path()
  helm.moveTo(w * 0.30f, h * 0.30f)
  helm.lineTo(w * 0.38f, h * 0.16f)
  helm.lineTo(w * 0.62f, h * 0.16f)
  helm.lineTo(w * 0.70f, h * 0.30f)
  helm.lineTo(w * 0.66f, h * 0.50f)
  helm.lineTo(w * 0.58f, h * 0.60f)
  helm.lineTo(w * 0.42f, h * 0.60f)
  helm.lineTo(w * 0.34f, h * 0.50f)
  helm.close()
  drawPath(helm, ink)
  drawPath(helm, Color(0xFFF2EDE0).copy(alpha = 0.85f), style = Stroke(width = 4f * unit))
  val fin = Path()
  fin.moveTo(w * 0.50f, h * 0.20f)
  fin.lineTo(w * 0.30f, h * 0.055f)
  fin.lineTo(w * 0.42f, h * 0.185f)
  fin.lineTo(w * 0.50f, h * 0.135f)
  fin.lineTo(w * 0.58f, h * 0.185f)
  fin.lineTo(w * 0.70f, h * 0.055f)
  fin.close()
  drawPath(fin, MANGA_RED)
  glow(Color(0xFF2BD9FF), w * 0.43f, h * 0.36f, w * 0.09f, 0.65f)
  glow(Color(0xFF2BD9FF), w * 0.57f, h * 0.36f, w * 0.09f, 0.65f)
  drawLine(Color(0xFFBFF3FF), Offset(w * 0.395f, h * 0.365f), Offset(w * 0.465f, h * 0.350f), strokeWidth = 9f * unit, cap = StrokeCap.Round)
  drawLine(Color(0xFFBFF3FF), Offset(w * 0.605f, h * 0.365f), Offset(w * 0.535f, h * 0.350f), strokeWidth = 9f * unit, cap = StrokeCap.Round)
  repeat(3) { i ->
    val y = h * (0.48f + 0.035f * i)
    drawLine(Color(0xFFF2EDE0).copy(alpha = 0.75f), Offset(w * 0.45f, y), Offset(w * 0.55f, y), strokeWidth = 5f * unit, cap = StrokeCap.Round)
  }
  drawRect(MANGA_RED, topLeft = Offset(w * 0.475f, h * 0.415f), size = Size(w * 0.05f, h * 0.030f))
}

private fun DrawScope.drawSpiritLanterns() {
  val w = size.width
  val h = size.height
  drawRect(Brush.verticalGradient(0f to Color(0xFF070714), 0.45f to Color(0xFF141428), 0.78f to Color(0xFF241A33), 1f to Color(0xFF090912)))
  stars(seed = 397, count = 120, maxY = h * 0.60f, minAlpha = 0.2f, tint = Color(0xFFFFE9C9))
  halftone(w * 0.04f, h * 0.96f, w * 0.34f, w * 0.040f, w * 0.011f, Color.White.copy(alpha = 0.45f), -w * 0.07f, h * 1.05f)
  drawCircle(Color(0xFFF7F1E3), radius = w * 0.070f, center = Offset(w * 0.82f, h * 0.12f))
  drawCircle(Color(0xFF10101E), radius = w * 0.062f, center = Offset(w * 0.852f, h * 0.108f))
  lantern(w * 0.24f, h * 0.26f, w * 0.085f, Color(0xFFFFD98A), Color(0xFFFFB35C))
  lantern(w * 0.62f, h * 0.18f, w * 0.062f, Color(0xFFFFB3C7), Color(0xFFFF8FB1))
  lantern(w * 0.44f, h * 0.48f, w * 0.105f, Color(0xFFFFE3A3), Color(0xFFFFC46B))
  lantern(w * 0.80f, h * 0.52f, w * 0.072f, Color(0xFFBFE9FF), Color(0xFF2BD9FF))
  lantern(w * 0.16f, h * 0.66f, w * 0.058f, Color(0xFFFFC9A8), Color(0xFFF28C4B))
  lantern(w * 0.66f, h * 0.78f, w * 0.092f, Color(0xFFFFD98A), Color(0xFFFFB35C))
  ridge(baseY = h * 0.94f, amplitude = h * 0.016f, freqA = 1.1f, phaseA = 0.4f, freqB = 2.6f, phaseB = 1.8f, brush = Brush.verticalGradient(listOf(Color(0xFF12121F), Color(0xFF05050A)), startY = h * 0.90f, endY = h))
  torii(cx = w * 0.30f, baseY = h * 0.995f, width = w * 0.34f, height = h * 0.13f, color = Color(0xFF05050A))
}

private fun DrawScope.drawStoryPanels() {
  val w = size.width
  val h = size.height
  val unit = w / 1080f
  drawRect(Brush.verticalGradient(listOf(Color(0xFFFCF8EE), MANGA_PAPER, Color(0xFFF0E2C6))))

  fun panel(
    x: Float,
    y: Float,
    pw: Float,
    ph: Float,
    tilt: Float,
    content: DrawScope.() -> Unit,
  ) {
    rotate(tilt, Offset(x + pw / 2f, y + ph / 2f)) {
      drawRect(Color(0xFFFFFCF4), topLeft = Offset(x, y), size = Size(pw, ph))
      withTransform({ clipRect(x, y, x + pw, y + ph) }) { content() }
      drawRect(MANGA_INK, topLeft = Offset(x, y), size = Size(pw, ph), style = Stroke(width = 5f * unit))
    }
  }

  // Panel 1: ink sun over screentone hills.
  panel(w * 0.09f, h * 0.06f, w * 0.82f, h * 0.28f, -1.0f) {
    halftone(w * 0.5f, h * 0.10f, w * 0.58f, w * 0.040f, w * 0.011f, MANGA_INK.copy(alpha = 0.8f), w * 0.5f, -h * 0.06f)
    drawCircle(MANGA_RED, radius = w * 0.085f, center = Offset(w * 0.66f, h * 0.17f))
    ridge(baseY = h * 0.30f, amplitude = h * 0.014f, freqA = 1.3f, phaseA = 0.5f, freqB = 2.9f, phaseB = 1.1f, brush = Brush.verticalGradient(listOf(Color(0xFF3A3A44), MANGA_INK), startY = h * 0.26f, endY = h * 0.36f))
    birds(seed = 401, count = 5, color = MANGA_INK, maxY = h * 0.16f)
  }
  // Panel 2: great wave curl.
  panel(w * 0.09f, h * 0.375f, w * 0.52f, h * 0.28f, 0.8f) {
    val curlX = w * 0.32f
    val curlY = h * 0.50f
    for (i in 0 until 5) {
      val r = w * (0.20f - 0.034f * i)
      drawArc(color = if (i % 2 == 0) MANGA_INK else Color(0xFF457B9D), startAngle = 100f + i * 16f, sweepAngle = 240f - i * 12f, useCenter = false, topLeft = Offset(curlX - r, curlY - r), size = Size(r * 2f, r * 2f), style = Stroke(width = w * (0.030f - 0.004f * i), cap = StrokeCap.Round))
    }
    repeat(3) { row ->
      val y = h * (0.60f + 0.028f * row)
      var x = w * 0.04f + if (row % 2 == 0) 0f else w * 0.05f
      while (x < w * 0.62f) {
        drawArc(color = MANGA_INK.copy(alpha = 0.85f - 0.18f * row), startAngle = 180f, sweepAngle = 180f, useCenter = false, topLeft = Offset(x, y - w * 0.032f), size = Size(w * 0.10f, w * 0.064f), style = Stroke(width = 4f * unit, cap = StrokeCap.Round))
        x += w * 0.10f
      }
    }
  }
  // Panel 3: torii under speed lines.
  panel(w * 0.645f, h * 0.375f, w * 0.265f, h * 0.28f, -0.8f) {
    speedLineBurst(w * 0.777f, h * 0.47f, w * 0.10f, w * 0.34f, 48, MANGA_INK.copy(alpha = 0.7f), seed = 409, maxWidth = w * 0.005f)
    torii(cx = w * 0.777f, baseY = h * 0.645f, width = w * 0.20f, height = h * 0.13f, color = MANGA_RED)
  }
  // Panel 4: sakura branch over ink ground.
  panel(w * 0.09f, h * 0.69f, w * 0.82f, h * 0.24f, 0.6f) {
    halftone(w * 0.88f, h * 0.72f, w * 0.30f, w * 0.038f, w * 0.010f, MANGA_INK.copy(alpha = 0.7f), w * 0.98f, h * 0.66f)
    softBlossom(w * 0.30f, h * 0.80f, w * 0.11f, 18f, 0.85f)
    softBlossom(w * 0.52f, h * 0.76f, w * 0.085f, 64f, 0.75f)
    softBlossom(w * 0.70f, h * 0.84f, w * 0.10f, 110f, 0.8f)
    repeat(2) { i ->
      val y = h * (0.895f + 0.026f * i)
      drawTaperedCurve(MANGA_INK.copy(alpha = 0.85f - 0.25f * i), w * (0.014f - 0.004f * i), w * 0.003f, 22) { t ->
        Offset(w * (0.06f + 0.88f * t), y + sin(t * 4f + i * 2f) * h * 0.003f)
      }
    }
  }
}

/* Restored Premium/Nature/Cosmos scenes (the pre-Anime/Manga set), plus the Abstract scenes
 * and the shared premium finish. All procedural, drawn once into the cached bitmap. */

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

/**
 * Shared premium finish over every preset: a soft vignette for depth, a gentle top sheen like
 * light on glass, a deeper foot so the navigation area sits calmly, and fine deterministic grain
 * so gradients never band. Drawn once into the cached bitmap; grain count scales with area and
 * is capped, so thumbnails and low-end phones pay almost nothing.
 */
private fun DrawScope.premiumFinish() {
  val w = size.width
  val h = size.height
  // Top sheen.
  drawRect(
    Brush.verticalGradient(
      0f to Color.White.copy(alpha = 0.10f),
      0.28f to Color.White.copy(alpha = 0.02f),
      0.55f to Color.Transparent,
    ),
  )
  // Deeper foot.
  drawRect(
    Brush.verticalGradient(
      0.72f to Color.Transparent,
      1f to Color.Black.copy(alpha = 0.14f),
    ),
  )
  // Vignette.
  drawRect(
    Brush.radialGradient(
      colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = 0.16f)),
      center = Offset(w * 0.5f, h * 0.46f),
      radius = maxOf(w, h) * 0.72f,
    ),
  )
  // Fine grain (seeded, so the picker card and the real wallpaper match exactly).
  val random = Random(0x0DA11)
  val dots = ((w * h) / 850f).toInt().coerceIn(240, 3000)
  val unit = w / 1080f
  repeat(dots) {
    val x = random.nextFloat() * w
    val y = random.nextFloat() * h
    val light = random.nextBoolean()
    drawCircle(
      color = if (light) Color.White.copy(alpha = 0.035f) else Color.Black.copy(alpha = 0.035f),
      radius = (0.7f + random.nextFloat() * 0.9f) * unit,
      center = Offset(x, y),
    )
  }
}

private fun DrawScope.drawEmeraldMist() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF06231B),
      0.42f to Color(0xFF0A3A2A),
      0.75f to Color(0xFF0E4D36),
      1f to Color(0xFF052018),
    ),
  )
  glow(Color(0xFF7FE3B0), w * 0.72f, h * 0.16f, w * 0.75f, 0.30f)
  glow(Color(0xFFFFE9A8), w * 0.30f, h * 0.30f, w * 0.55f, 0.16f)
  drawCircle(Color(0xFFF4FFE9), radius = w * 0.052f, center = Offset(w * 0.72f, h * 0.16f))
  lightBeams(w * 0.72f, h * 0.16f, h * 0.62f, listOf(-24f, -11f, 2f, 15f, 27f), w * 0.05f, Color(0xFFCFF5D8), 0.07f)
  ridge(
    baseY = h * 0.62f, amplitude = h * 0.030f, freqA = 1.0f, phaseA = 0.8f, freqB = 2.4f, phaseB = 2.2f,
    brush = Brush.verticalGradient(listOf(Color(0xFF14573D), Color(0xFF0C3B2A)), startY = h * 0.58f, endY = h),
  )
  fogBand(h * 0.66f, h * 0.07f, 0.20f)
  ridge(
    baseY = h * 0.78f, amplitude = h * 0.026f, freqA = 1.3f, phaseA = 2.6f, freqB = 2.9f, phaseB = 0.6f,
    brush = Brush.verticalGradient(listOf(Color(0xFF0B402C), Color(0xFF062A1E)), startY = h * 0.74f, endY = h),
  )
  fogBand(h * 0.82f, h * 0.06f, 0.14f)
  pinesAlongRidge(baseY = h * 0.92f, amplitude = h * 0.016f, freqA = 1.1f, phaseA = 1.4f, freqB = 2.7f, phaseB = 0.9f, seed = 311, count = 18, minHeight = h * 0.030f, maxHeight = h * 0.064f, color = Color(0xFF03170F))
  // Fireflies.
  val random = Random(97)
  repeat(46) {
    val x = random.nextFloat() * w
    val y = h * (0.52f + random.nextFloat() * 0.42f)
    glow(Color(0xFFFFE98A), x, y, w * 0.020f, 0.35f)
    drawCircle(Color(0xFFFFF6C8), radius = w * 0.0028f, center = Offset(x, y))
  }
}

private fun DrawScope.drawNebulaDrift() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF050714),
      0.45f to Color(0xFF0B1030),
      0.78f to Color(0xFF160E33),
      1f to Color(0xFF04050F),
    ),
  )
  // Nebula clouds, kept toward the edges so the middle stays calm behind text.
  glow(Color(0xFF7C4DFF), w * 0.12f, h * 0.18f, w * 0.85f, 0.42f)
  glow(Color(0xFFFF4D8D), w * 0.90f, h * 0.30f, w * 0.72f, 0.30f)
  glow(Color(0xFF26C6DA), w * 0.84f, h * 0.72f, w * 0.80f, 0.30f)
  glow(Color(0xFF5E35B1), w * 0.10f, h * 0.86f, w * 0.78f, 0.36f)
  glow(Color(0xFFFFB74D), w * 0.52f, h * 0.08f, w * 0.45f, 0.16f)
  stars(seed = 401, count = 260, maxY = h, minAlpha = 0.25f)
  stars(seed = 409, count = 90, maxY = h * 0.7f, minAlpha = 0.55f, tint = Color(0xFFD6E9FF))
  brightStars(listOf(Triple(0.22f, 0.14f, 3.2f), Triple(0.78f, 0.22f, 2.6f), Triple(0.62f, 0.58f, 2.2f), Triple(0.30f, 0.80f, 2.8f), Triple(0.88f, 0.88f, 2.0f)))
  // Dust lane sweeping diagonally.
  drawTaperedCurve(Color(0xFFB39DDB).copy(alpha = 0.16f), w * 0.16f, w * 0.03f, 30) { t ->
    Offset(w * (-0.05f + 1.1f * t), h * (0.78f - 0.52f * t) + sin(t * 5.2f) * h * 0.02f)
  }
  drawTaperedCurve(Color.White.copy(alpha = 0.10f), w * 0.05f, w * 0.008f, 30) { t ->
    Offset(w * (-0.05f + 1.1f * t), h * (0.80f - 0.52f * t) + sin(t * 5.2f + 0.6f) * h * 0.02f)
  }
}

private fun DrawScope.drawEclipse() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF03040C),
      0.50f to Color(0xFF0A0E24),
      0.82f to Color(0xFF131038),
      1f to Color(0xFF05060F),
    ),
  )
  stars(seed = 503, count = 300, maxY = h * 0.85f, minAlpha = 0.30f)
  val cx = w * 0.50f
  val cy = h * 0.30f
  // Corona: layered glows plus fine rays.
  glow(Color(0xFFFFF3D6), cx, cy, w * 0.95f, 0.34f)
  glow(Color(0xFFFFC46B), cx, cy, w * 0.55f, 0.34f)
  lightBeams(cx, cy, w * 0.85f, listOf(-70f, -45f, -20f, 5f, 30f, 55f, 80f, 105f, 130f, 155f, 180f, 205f), w * 0.012f, Color(0xFFFFE9BE), 0.16f)
  drawCircle(
    brush = Brush.radialGradient(
      colors = listOf(Color.Transparent, Color(0xFFFFE9BE).copy(alpha = 0.85f), Color.Transparent),
      center = Offset(cx, cy),
      radius = w * 0.30f,
    ),
    radius = w * 0.30f,
    center = Offset(cx, cy),
  )
  // The dark disc with a hairline rim of fire.
  drawCircle(Color(0xFF05060F), radius = w * 0.235f, center = Offset(cx, cy))
  drawCircle(Color(0xFFFFD98A).copy(alpha = 0.9f), radius = w * 0.238f, center = Offset(cx, cy), style = Stroke(width = w * 0.006f))
  // Diamond ring sparkle at the rim.
  val sparkX = cx + w * 0.165f
  val sparkY = cy - w * 0.165f
  glow(Color.White, sparkX, sparkY, w * 0.16f, 0.75f)
  drawCircle(Color.White, radius = w * 0.012f, center = Offset(sparkX, sparkY))
  brightStars(listOf(Triple(0.16f, 0.12f, 2.4f), Triple(0.84f, 0.16f, 2.0f), Triple(0.24f, 0.52f, 1.8f)))
  jaggedRange(
    baseY = h * 0.94f, amplitude = h * 0.055f, seed = 521, count = 9,
    brush = Brush.verticalGradient(listOf(Color(0xFF0D1030), Color(0xFF04050F)), startY = h * 0.86f, endY = h),
  )
  ridgeLine(baseY = h * 0.94f, amplitude = h * 0.020f, freqA = 1.2f, phaseA = 1.1f, freqB = 2.8f, phaseB = 2.4f, color = Color(0xFFFFD98A).copy(alpha = 0.28f), strokeWidth = w * 0.0035f)
}

private fun DrawScope.drawPrismFlow() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF070A1C),
      0.52f to Color(0xFF0D1230),
      1f to Color(0xFF05060F),
    ),
  )
  glow(Color(0xFF3949AB), w * 0.85f, h * 0.10f, w * 0.70f, 0.35f)
  glow(Color(0xFF8E24AA), w * 0.08f, h * 0.92f, w * 0.72f, 0.32f)
  // Flowing prism ribbons: wide soft pass under a bright core, spectrum order.
  val ribbons = listOf(
    Triple(Color(0xFF29B6F6), 0.20f, 0.0f),
    Triple(Color(0xFF5C6BC0), 0.34f, 1.3f),
    Triple(Color(0xFFAB47BC), 0.48f, 2.6f),
    Triple(Color(0xFFEC407A), 0.62f, 3.9f),
    Triple(Color(0xFFFFA726), 0.76f, 5.2f),
  )
  for ((color, baseFrac, phase) in ribbons) {
    drawTaperedCurve(color.copy(alpha = 0.20f), w * 0.20f, w * 0.05f, 36) { t ->
      Offset(w * (-0.08f + 1.16f * t), h * (baseFrac + 0.10f * sin(t * 4.4f + phase) - 0.06f * t))
    }
    drawTaperedCurve(color.copy(alpha = 0.55f), w * 0.055f, w * 0.012f, 36) { t ->
      Offset(w * (-0.08f + 1.16f * t), h * (baseFrac + 0.10f * sin(t * 4.4f + phase) - 0.06f * t))
    }
    drawTaperedCurve(Color.White.copy(alpha = 0.35f), w * 0.012f, w * 0.003f, 36) { t ->
      Offset(w * (-0.08f + 1.16f * t), h * (baseFrac - 0.012f + 0.10f * sin(t * 4.4f + phase) - 0.06f * t))
    }
  }
  glassOrb(w * 0.82f, h * 0.16f, w * 0.16f, Color(0xFF81D4FA), 0.5f)
  glassOrb(w * 0.14f, h * 0.86f, w * 0.20f, Color(0xFFCE93D8), 0.45f)
  stars(seed = 601, count = 70, maxY = h, minAlpha = 0.35f)
}

private fun DrawScope.drawLiquidChrome() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFF2A2F36),
      0.45f to Color(0xFF171B21),
      1f to Color(0xFF0B0E13),
    ),
  )
  glow(Color(0xFF90CAF9), w * 0.88f, h * 0.08f, w * 0.65f, 0.20f)
  glow(Color(0xFFCE93D8), w * 0.06f, h * 0.94f, w * 0.65f, 0.16f)
  // Chrome blobs: silver radial falloff, dark base, bright rim arc and a specular dot.
  fun chromeBlob(cx: Float, cy: Float, radius: Float) {
    drawCircle(
      brush = Brush.radialGradient(
        colors = listOf(
          Color(0xFFF7FAFC),
          Color(0xFFC3CEDA),
          Color(0xFF6E7B8C),
          Color(0xFF232A33),
        ),
        center = Offset(cx - radius * 0.35f, cy - radius * 0.40f),
        radius = radius * 1.55f,
      ),
      radius = radius,
      center = Offset(cx, cy),
    )
    drawArc(
      color = Color.White.copy(alpha = 0.75f),
      startAngle = 130f,
      sweepAngle = 110f,
      useCenter = false,
      topLeft = Offset(cx - radius * 0.92f, cy - radius * 0.92f),
      size = Size(radius * 1.84f, radius * 1.84f),
      style = Stroke(width = radius * 0.045f, cap = StrokeCap.Round),
    )
    drawCircle(Color.White.copy(alpha = 0.9f), radius = radius * 0.10f, center = Offset(cx - radius * 0.42f, cy - radius * 0.48f))
    glow(Color(0xFFB0BEC5), cx, cy + radius * 1.05f, radius * 0.9f, 0.18f)
  }
  chromeBlob(w * 0.74f, h * 0.20f, w * 0.30f)
  chromeBlob(w * 0.18f, h * 0.46f, w * 0.20f)
  chromeBlob(w * 0.80f, h * 0.68f, w * 0.16f)
  chromeBlob(w * 0.30f, h * 0.88f, w * 0.34f)
  chromeBlob(w * 0.92f, h * 0.92f, w * 0.10f)
  chromeBlob(w * 0.08f, h * 0.10f, w * 0.09f)
}

private fun DrawScope.drawMeshGlow() {
  val w = size.width
  val h = size.height
  drawRect(
    Brush.verticalGradient(
      0f to Color(0xFFFFFBF2),
      0.50f to Color(0xFFF7F0E4),
      1f to Color(0xFFF1E6D2),
    ),
  )
  // Pastel mesh: overlapping colour pools, richest at the corners.
  glow(Color(0xFFFFAB91), w * 0.92f, h * 0.06f, w * 0.85f, 0.55f)
  glow(Color(0xFFB39DDB), w * 0.04f, h * 0.22f, w * 0.78f, 0.50f)
  glow(Color(0xFF80CBC4), w * 0.94f, h * 0.62f, w * 0.80f, 0.48f)
  glow(Color(0xFFFFCC80), w * 0.10f, h * 0.90f, w * 0.85f, 0.52f)
  glow(Color(0xFF90CAF9), w * 0.55f, h * 0.44f, w * 0.62f, 0.34f)
  glow(Color(0xFFF48FB1), w * 0.40f, h * 0.78f, w * 0.58f, 0.36f)
  glassOrb(w * 0.78f, h * 0.26f, w * 0.17f, Color(0xFFFF8A65), 0.55f)
  glassOrb(w * 0.16f, h * 0.66f, w * 0.13f, Color(0xFF7E57C2), 0.45f)
  ridgeLine(baseY = h * 0.84f, amplitude = h * 0.022f, freqA = 1.1f, phaseA = 0.7f, freqB = 2.6f, phaseB = 1.8f, color = Color.White.copy(alpha = 0.65f), strokeWidth = w * 0.004f)
  ridgeLine(baseY = h * 0.90f, amplitude = h * 0.020f, freqA = 1.4f, phaseA = 2.4f, freqB = 3.0f, phaseB = 0.5f, color = Color(0xFFD8C3A5).copy(alpha = 0.55f), strokeWidth = w * 0.004f)
}
