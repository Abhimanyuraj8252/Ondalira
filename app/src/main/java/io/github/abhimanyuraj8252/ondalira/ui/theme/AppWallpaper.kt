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
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.background.AnimatedBackground
import io.github.abhimanyuraj8252.ondalira.ui.background.BackdropGate
import io.github.abhimanyuraj8252.ondalira.ui.background.BackgroundType
import io.github.abhimanyuraj8252.ondalira.ui.background.rememberActiveBackground
import io.github.abhimanyuraj8252.ondalira.ui.player.playerSheetWallpaper
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import org.koin.compose.koinInject
import java.util.concurrent.TimeUnit

val LocalAppWallpaperActive = compositionLocalOf { false }

/**
 * True only for a real wallpaper or animated backdrop (not the theme-derived
 * optical folds). Glass fills firm up over real art so card text stays clear;
 * over the optical backdrop the designed translucency is untouched.
 */
val LocalRealWallpaperActive = compositionLocalOf { false }

// Only the background is captured here; content and glass consumers remain outside this layer.
internal val LocalAppBackgroundBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Kept for call-site compatibility. Text no longer flips light over a dark
 * wallpaper: the readability scrim (see [wallpaperScrimColor]) now washes every
 * wallpaper toward the theme background strongly enough that the normal theme
 * ink — the same ink that is clear with no wallpaper — stays clear on top of
 * any wallpaper, in light, dark, gray and glass alike. Flipping only the text
 * that remembered to ask left every other label unreadable.
 */
val LocalLightTextOnWallpaper = compositionLocalOf { false }

/** Text/icons drawn directly on the wallpaper keep their theme color; the scrim guarantees contrast. */
@Composable
@androidx.compose.runtime.ReadOnlyComposable
fun Color.onWallpaper(): Color =
  if (LocalLightTextOnWallpaper.current) lerp(this, Color.White, 0.9f).copy(alpha = this.alpha) else this

enum class WallpaperScaleMode {
  Fit,
  Fill,
}

/**
 * A user-built gradient wallpaper, stored like a preset as a tiny reference:
 * `gradient:AARRGGBB,AARRGGBB[,...]` (2-5 stops from the shared custom
 * gradient builder). Rendered to a bitmap on load, so the scrim, blur,
 * alpha, zoom and wallpaper-color extraction all work exactly as they do
 * for preset and image wallpapers — text over it stays readable.
 */
const val GRADIENT_WALLPAPER_PREFIX = "gradient:"

fun gradientWallpaperUri(stops: List<Color>): String =
  GRADIENT_WALLPAPER_PREFIX + serializeAccentGradientColors(stops)

fun isGradientWallpaperUri(uri: String): Boolean =
  uri.startsWith(GRADIENT_WALLPAPER_PREFIX, ignoreCase = true)

fun parseGradientWallpaperUri(uri: String): List<Color>? {
  if (!isGradientWallpaperUri(uri)) return null
  val stops = parseAccentGradientColors(uri.substring(GRADIENT_WALLPAPER_PREFIX.length))
  return stops.takeIf { isValidGradientStops(it) }
}

/** Diagonal gradient bitmap for a custom gradient wallpaper. */
fun createGradientWallpaperBitmap(
  stops: List<Color>,
  width: Int,
  height: Int,
): Bitmap {
  val bitmap = Bitmap.createBitmap(width.coerceAtLeast(2), height.coerceAtLeast(2), Bitmap.Config.ARGB_8888)
  val paint =
    android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
      shader =
        android.graphics.LinearGradient(
          0f,
          0f,
          width.toFloat(),
          height.toFloat(),
          stops.map { it.copy(alpha = 1f).toArgb() }.toIntArray(),
          null,
          android.graphics.Shader.TileMode.CLAMP,
        )
    }
  android.graphics.Canvas(bitmap).drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
  return bitmap
}


@Composable
fun AppWallpaperHost(content: @Composable () -> Unit) {
  val context = LocalContext.current
  val preferences = koinInject<AppearancePreferences>()
  val wallpaperUri by preferences.customWallpaperUri.collectAsState()
  val wallpaperZoom by preferences.customWallpaperZoom.collectAsState()
  val wallpaperOffsetX by preferences.customWallpaperOffsetX.collectAsState()
  val wallpaperOffsetY by preferences.customWallpaperOffsetY.collectAsState()
  val wallpaperScaleMode by preferences.customWallpaperScaleMode.collectAsState()
  val wallpaperBlur by preferences.customWallpaperBlur.collectAsState()
  val wallpaperAlpha by preferences.customWallpaperAlpha.collectAsState()
  val liquidGlassEnabled = LocalSoftGlassActive.current
  // The navigation pill, mini player and selection bars all refract this background, so it is
  // captured whenever glass is on, the legacy navigation bar included.
  val backgroundBackdrop = if (liquidGlassEnabled) rememberLayerBackdrop() else null
  // Hold the UI back until the first wallpaper load finishes, so the app doesn't flash a plain
  // background and then pop the wallpaper in on launch.
  var initialWallpaperResolved by remember { mutableStateOf(wallpaperUri.isBlank()) }
  val wallpaper =
    produceState<Bitmap?>(initialValue = null, wallpaperUri) {
      val loadedWallpaper =
        if (wallpaperUri.isBlank()) {
          null
        } else {
          try {
            withContext(Dispatchers.IO) { loadWallpaperBitmap(context, wallpaperUri) }
          } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            null
          }
        }
      value = loadedWallpaper
      initialWallpaperResolved = true
    }.value
  val contentAlpha by animateFloatAsState(
    targetValue = if (initialWallpaperResolved) 1f else 0f,
    animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
    label = "wallpaperContentAlpha",
  )
  DisposableEffect(wallpaper) {
    val displayedWallpaper = wallpaper
    onDispose {
      if (displayedWallpaper != null) {
        Handler(Looper.getMainLooper()).postDelayed(
          { if (!displayedWallpaper.isRecycled) displayedWallpaper.recycle() },
          WALLPAPER_RECYCLE_DELAY_MS,
        )
      }
    }
  }
  val wallpaperActive = wallpaper != null
  // Animated backdrop: drawn over the wallpaper only when the user allows it, and screens go
  // transparent for it exactly as they do for a wallpaper.
  val activeBackground = rememberActiveBackground()
  val animationShown =
    activeBackground.type != BackgroundType.NONE && (!wallpaperActive || activeBackground.overWallpaper)
  val isLightTheme = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val showOpticalBackdrop = liquidGlassEnabled && !wallpaperActive && !animationShown
  // No light-text flip: the scrim below makes the effective background match
  // the theme background on every wallpaper, so theme ink reads everywhere.
  val lightTextOnWallpaper = false

  Box(
    modifier = Modifier.fillMaxSize(),
  ) {
    Box(
      modifier =
        Modifier
          .matchParentSize()
          .playerSheetWallpaper(MaterialTheme.colorScheme.background)
          .then(if (backgroundBackdrop != null) Modifier.layerBackdrop(backgroundBackdrop) else Modifier)
          .background(MaterialTheme.colorScheme.background)
          .then(
            if (showOpticalBackdrop) {
              Modifier.opticalBackdrop(MaterialTheme.colorScheme.background, MaterialTheme.colorScheme.primary, isLightTheme)
            } else {
              Modifier
            },
          ),
    ) {
      if (showOpticalBackdrop) {
        // Same readability rule as the wallpaper scrim, gentler: the optical
        // folds are theme-derived, but text sits directly on them too.
        Box(
          modifier =
            Modifier.fillMaxSize().background(
              MaterialTheme.colorScheme.background.copy(alpha = if (isLightTheme) 0.28f else 0.24f),
            ),
        )
      }
      // Fade the wallpaper in together with the content so the launch hands off from the splash
      // as one crossfade instead of the wallpaper hard-cutting in before the content. Saving a new
      // wallpaper crossfades old -> new instead of popping when the new bitmap finishes decoding.
      Crossfade(
        targetState = wallpaper,
        modifier = Modifier.fillMaxSize(),
        animationSpec = tween(durationMillis = WALLPAPER_CROSSFADE_MS, easing = FastOutSlowInEasing),
        label = "wallpaperCrossfade",
      ) { bitmap ->
        if (bitmap != null) {
          Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha }) {
            WallpaperImage(
              bitmap = bitmap,
              zoom = wallpaperZoom,
              offsetX = wallpaperOffsetX,
              offsetY = wallpaperOffsetY,
              scaleMode = wallpaperScaleMode,
              blurRadius = wallpaperBlur,
              imageAlpha = wallpaperAlpha,
              modifier = Modifier.fillMaxSize(),
            )
            Box(
              modifier = Modifier.fillMaxSize().background(rememberWallpaperScrimBrush(bitmap)),
            )
          }
        }
      }
      if (animationShown) {
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = contentAlpha }) {
          AnimatedBackground(
            type = activeBackground.type,
            parallax = activeBackground.parallax,
            paused = BackdropGate.covers > 0,
          )
          // Animated backdrops get the same readability wash as a wallpaper:
          // screens go transparent for them, so text sits directly on the art.
          Box(
            modifier =
              Modifier.fillMaxSize().background(
                MaterialTheme.colorScheme.background.copy(alpha = if (isLightTheme) 0.62f else 0.58f),
              ),
          )
        }
      }
    }
    CompositionLocalProvider(
      LocalAppWallpaperActive provides (wallpaperActive || animationShown || showOpticalBackdrop),
      LocalRealWallpaperActive provides (wallpaperActive || animationShown),
      LocalAppBackgroundBackdrop provides backgroundBackdrop,
      LocalLightTextOnWallpaper provides lightTextOnWallpaper,
    ) {
      // Only layer while fading in: a permanent full-screen graphicsLayer forces the
      // whole UI through an extra compositing pass on every scroll frame.
      val fadingIn by remember { androidx.compose.runtime.derivedStateOf { contentAlpha < 1f } }
      Box(
        modifier =
          Modifier.fillMaxSize().then(
            if (fadingIn) Modifier.graphicsLayer { alpha = contentAlpha } else Modifier,
          ),
      ) {
        content()
      }
    }
  }
}

@Composable
fun wallpaperAwareBackgroundColor(): Color =
  if (LocalAppWallpaperActive.current) Color.Transparent else MaterialTheme.colorScheme.background

@Composable
fun WallpaperImage(
  bitmap: Bitmap,
  zoom: Float,
  offsetX: Float,
  offsetY: Float,
  scaleMode: WallpaperScaleMode,
  blurRadius: Float = 0f,
  imageAlpha: Float = 1f,
  modifier: Modifier = Modifier,
) {
  val safeBlur = blurRadius.coerceIn(0f, MAX_WALLPAPER_BLUR_DP)
  val safeAlpha = imageAlpha.coerceIn(0f, 1f)
  val image = remember(bitmap) { bitmap.asImageBitmap() }
  Box(modifier = modifier.clipToBounds()) {
    if (scaleMode == WallpaperScaleMode.Fit) {
      Image(
        bitmap = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier =
          Modifier
            // The defocused fill needs only a quarter of the pixels of the sharp image.
            .align(Alignment.Center)
            .fillMaxSize(0.5f)
            .graphicsLayer {
              scaleX = 2.24f
              scaleY = 2.24f
              alpha = 0.72f * safeAlpha
            }.blur(14.dp),
      )
    }
    Image(
      bitmap = image,
      contentDescription = null,
      contentScale = if (scaleMode == WallpaperScaleMode.Fit) ContentScale.Fit else ContentScale.Crop,
      modifier =
        Modifier
          .fillMaxSize()
          .graphicsLayer {
            val safeZoom = zoom.coerceIn(1f, 3f)
            scaleX = safeZoom
            scaleY = safeZoom
            translationX = offsetX.coerceIn(-1f, 1f) * size.width * 0.35f
            translationY = offsetY.coerceIn(-1f, 1f) * size.height * 0.35f
            alpha = safeAlpha
          }.then(if (safeBlur > 0f) Modifier.blur(safeBlur.dp) else Modifier),
    )
  }
}

private const val MAX_WALLPAPER_BLUR_DP = 40f

/**
 * Readability scrim laid over EVERY wallpaper, on every page (Home, Music,
 * Tools, Network, settings — they all share this host). It is the theme
 * background color itself, washed over the art strongly enough that the
 * effective background behind text always lands close to the plain theme
 * background — the background the theme ink is already guaranteed readable
 * on with no wallpaper. That is the whole trick: text never has to adapt to
 * the wallpaper, because the wallpaper is brought to the text.
 *
 * Strength follows the wallpaper automatically:
 * - the further the wallpaper's brightness is from the theme (dark art in
 *   light mode, bright art in dark/gray mode), the stronger the wash;
 * - busy, high-contrast art (large luminance spread) gets an extra boost,
 *   because detail edges behind glyphs hurt reading even at a safe average.
 *
 * Even the worst single pixel (pure black detail in light mode, pure white
 * detail in dark/gray mode) keeps theme ink above 4.5:1 — verified by
 * ContrastDerivationTest across every brightness — while 10–32% of the art
 * still shows through and glass cards add their own fill on top.
 * One flat color fill — no blur, no per-frame cost.
 */
fun wallpaperScrimColor(
  background: Color,
  wallpaperLuminance: Float,
  wallpaperLuminanceSpread: Float = 0f,
): Color {
  val lum = wallpaperLuminance.coerceIn(0f, 1f)
  val busyBoost = (wallpaperLuminanceSpread.coerceIn(0f, 0.5f) * 0.35f).coerceAtMost(0.10f)
  val alpha =
    if (background.luminance() >= 0.5f) {
      // Light theme, dark ink: dark wallpaper needs the strongest light wash.
      0.68f + 0.20f * (1f - lum) + busyBoost
    } else {
      // Dark/gray/AMOLED theme, light ink: bright wallpaper needs the strongest dim.
      0.68f + 0.20f * lum + busyBoost
    }
  return background.copy(alpha = alpha.coerceIn(0.68f, 0.90f))
}

/**
 * The scrim as a gentle vertical gradient: the proven [wallpaperScrimColor] strength through
 * the middle (never weaker, so the contrast guarantee holds everywhere), firmer at the very
 * top and bottom where headers, the navigation pill and the mini player sit. One gradient
 * fill — no blur, no per-frame cost — and the art keeps its depth instead of looking flat-washed.
 */
@Composable
fun rememberWallpaperScrimBrush(bitmap: Bitmap?): Brush {
  val base = rememberWallpaperScrimColor(bitmap)
  return remember(base) {
    val edge = base.copy(alpha = (base.alpha + 0.06f).coerceAtMost(0.92f))
    Brush.verticalGradient(
      0f to edge,
      0.16f to base,
      0.84f to base,
      1f to edge,
    )
  }
}

@Composable
fun rememberWallpaperScrimColor(bitmap: Bitmap?): Color {
  val background = MaterialTheme.colorScheme.background
  val stats =
    produceState(initialValue = WallpaperLuminanceStats(mean = 0.4f, spread = 0.15f), bitmap) {
      value =
        if (bitmap == null) {
          WallpaperLuminanceStats(mean = 0.4f, spread = 0.15f)
        } else {
          withContext(Dispatchers.Default) { bitmap.estimateLuminanceStats() }
        }
    }.value
  return remember(background, stats) { wallpaperScrimColor(background, stats.mean, stats.spread) }
}

internal data class WallpaperLuminanceStats(
  val mean: Float,
  /** Standard deviation of luminance: how busy/contrasty the art is. */
  val spread: Float,
)

private fun Bitmap.estimateLuminanceStats(): WallpaperLuminanceStats =
  runCatching {
    if (isRecycled) return@runCatching WallpaperLuminanceStats(mean = 0.4f, spread = 0.15f)
    val small = Bitmap.createScaledBitmap(this, 24, 24, true)
    val pixels = IntArray(24 * 24)
    small.getPixels(pixels, 0, 24, 0, 0, 24, 24)
    if (small !== this) small.recycle()
    var sum = 0f
    var sumSquares = 0f
    for (px in pixels) {
      val r = ((px shr 16) and 0xFF) / 255f
      val g = ((px shr 8) and 0xFF) / 255f
      val b = (px and 0xFF) / 255f
      val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
      sum += lum
      sumSquares += lum * lum
    }
    val mean = sum / pixels.size
    val variance = (sumSquares / pixels.size - mean * mean).coerceAtLeast(0f)
    WallpaperLuminanceStats(mean = mean, spread = kotlin.math.sqrt(variance))
  }.getOrDefault(WallpaperLuminanceStats(mean = 0.4f, spread = 0.15f))

/**
 * Real window size in portrait orientation, so code-drawn presets are rendered at the device's
 * own aspect ratio and fill it top to bottom with no cropping. Capped for memory.
 */
private fun presetTargetSize(context: android.content.Context): Pair<Int, Int> {
  val (rawW, rawH) =
    runCatching {
      val wm = context.getSystemService(android.content.Context.WINDOW_SERVICE) as android.view.WindowManager
      if (android.os.Build.VERSION.SDK_INT >= 30) {
        val b = wm.maximumWindowMetrics.bounds
        b.width() to b.height()
      } else {
        val m = android.util.DisplayMetrics()
        @Suppress("DEPRECATION")
        wm.defaultDisplay.getRealMetrics(m)
        m.widthPixels to m.heightPixels
      }
    }.getOrElse {
      val m = context.resources.displayMetrics
      m.widthPixels to m.heightPixels
    }
  val w = minOf(rawW, rawH).coerceAtLeast(1)
  val h = maxOf(rawW, rawH).coerceAtLeast(1)
  val scale = minOf(1f, PRESET_MAX_WIDTH_PX / w.toFloat(), PRESET_MAX_HEIGHT_PX / h.toFloat())
  return (w * scale).toInt().coerceAtLeast(2) to (h * scale).toInt().coerceAtLeast(2)
}

private const val PRESET_MAX_WIDTH_PX = 1080f
private const val PRESET_MAX_HEIGHT_PX = 2600f

suspend fun saveWallpaperCopy(
  context: android.content.Context,
  sourceUri: String,
): String =
  withContext(Dispatchers.IO) {
    // Presets and custom gradients are drawn in code, so only the tiny
    // "preset:<id>" / "gradient:<stops>" reference is stored.
    if (WallpaperPreset.isPresetUri(sourceUri) || isGradientWallpaperUri(sourceUri)) {
      return@withContext sourceUri
    }
    val bitmap =
      requireNotNull(loadWallpaperBitmap(context, sourceUri)) {
        context.getString(io.github.abhimanyuraj8252.ondalira.R.string.wallpaper_save_failed)
      }
    try {
      if (sourceUri.startsWith(WALLPAPER_DATA_PREFIX)) return@withContext sourceUri
      val output = java.io.ByteArrayOutputStream()
      android.util.Base64OutputStream(output, android.util.Base64.NO_WRAP).use { encodedStream ->
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, encodedStream)) {
          context.getString(io.github.abhimanyuraj8252.ondalira.R.string.wallpaper_save_failed)
        }
      }
      require(output.size() <= MAX_WALLPAPER_ENCODED_LENGTH) {
        context.getString(io.github.abhimanyuraj8252.ondalira.R.string.wallpaper_save_failed)
      }
      WALLPAPER_DATA_PREFIX + output.toString(Charsets.US_ASCII.name())
    } finally {
      bitmap.recycle()
    }
  }

fun loadWallpaperBitmap(
  context: android.content.Context,
  wallpaperUri: String,
  maxDimension: Int = MAX_WALLPAPER_DIMENSION_PX,
): Bitmap? =
  runCatching {
    parseGradientWallpaperUri(wallpaperUri)?.let { stops ->
      val (gradientW, gradientH) = presetTargetSize(context)
      val scale = minOf(1f, maxDimension.toFloat() / maxOf(gradientW, gradientH))
      return@runCatching createGradientWallpaperBitmap(
        stops,
        (gradientW * scale).toInt().coerceAtLeast(2),
        (gradientH * scale).toInt().coerceAtLeast(2),
      )
    }
    WallpaperPreset.fromUri(wallpaperUri)?.let {
      val (presetW, presetH) = presetTargetSize(context)
      val scale = minOf(1f, maxDimension.toFloat() / maxOf(presetW, presetH))
      return@runCatching createWallpaperPresetBitmap(
        it,
        (presetW * scale).toInt().coerceAtLeast(2),
        (presetH * scale).toInt().coerceAtLeast(2),
      )
    }
    val uri = Uri.parse(wallpaperUri)
    if (uri.scheme.equals("file", ignoreCase = true)) {
      val file = uri.path?.let { java.io.File(it) }?.takeIf { it.isFile && it.canRead() } ?: return@runCatching null
      if (file.length() == 0L) return@runCatching null
    }
    val imageBytes =
      if (uri.scheme.equals("data", ignoreCase = true)) {
        val header = wallpaperUri.substringBefore(',')
        if (!header.startsWith("data:image/", ignoreCase = true) || !header.endsWith(";base64", ignoreCase = true)) {
          return@runCatching null
        }
        val encoded = wallpaperUri.substringAfter(',', "")
        if (encoded.isEmpty() || encoded.length > MAX_WALLPAPER_ENCODED_LENGTH) return@runCatching null
        android.util.Base64.decode(encoded, android.util.Base64.DEFAULT)
      } else {
        null
      }

    fun decode(options: BitmapFactory.Options): Bitmap? =
      if (imageBytes != null) {
        BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size, options)
      } else if (uri.scheme.equals("file", ignoreCase = true)) {
        BitmapFactory.decodeFile(uri.path, options)
      } else {
        context.contentResolver.openInputStream(uri)?.use { stream ->
          BitmapFactory.decodeStream(stream, null, options)
        }
      }

    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    decode(bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sampleSize = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sampleSize > maxDimension.coerceAtLeast(1)) {
      sampleSize *= 2
    }
    decode(BitmapFactory.Options().apply { inSampleSize = sampleSize })
  }.getOrNull()

private const val WALLPAPER_DATA_PREFIX = "data:image/png;base64,"
private const val MAX_WALLPAPER_ENCODED_LENGTH = 40 * 1024 * 1024
private const val MAX_WALLPAPER_DIMENSION_PX = 2560

// Must outlast the crossfade, or the outgoing bitmap is recycled while it is still being drawn.
private const val WALLPAPER_CROSSFADE_MS = 260
private const val WALLPAPER_RECYCLE_DELAY_MS = 800L
private const val MAX_WALLPAPER_DOWNLOAD_BYTES = 25L * 1024 * 1024
private const val WALLPAPER_DOWNLOAD_DIR = "wallpaper_downloads"

private val wallpaperDownloadClient by lazy {
  OkHttpClient
    .Builder()
    .connectTimeout(15, TimeUnit.SECONDS)
    .readTimeout(30, TimeUnit.SECONDS)
    .callTimeout(90, TimeUnit.SECONDS)
    .build()
}

fun isWallpaperLink(link: String): Boolean = link.trim().toHttpUrlOrNull() != null

/** Downloads an http(s) image into the cache; the editor's Save then stores its own copy. */
suspend fun downloadWallpaperFromLink(
  context: android.content.Context,
  link: String,
): String =
  withContext(Dispatchers.IO) {
    val url = requireNotNull(link.trim().toHttpUrlOrNull()) { "Unsupported wallpaper link" }
    val directory = java.io.File(context.cacheDir, WALLPAPER_DOWNLOAD_DIR).apply { mkdirs() }
    val file = java.io.File(directory, "wallpaper-${System.currentTimeMillis()}")
    try {
      val request =
        Request
          .Builder()
          .url(url)
          .header("Accept", "image/*")
          .build()
      wallpaperDownloadClient.newCall(request).execute().use { response ->
        check(response.isSuccessful) { "Wallpaper download failed: HTTP ${response.code}" }
        val body = response.body
        require(body.contentLength() <= MAX_WALLPAPER_DOWNLOAD_BYTES) { "Wallpaper is too large" }
        body.byteStream().use { input ->
          file.outputStream().use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            var total = 0L
            while (true) {
              ensureActive()
              val read = input.read(buffer)
              if (read < 0) break
              total += read
              require(total <= MAX_WALLPAPER_DOWNLOAD_BYTES) { "Wallpaper is too large" }
              output.write(buffer, 0, read)
            }
          }
        }
      }
      val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
      BitmapFactory.decodeFile(file.path, bounds)
      require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Link is not an image" }
      directory.listFiles()?.filter { it != file }?.forEach { it.delete() }
      Uri.fromFile(file).toString()
    } catch (error: Throwable) {
      file.delete()
      throw error
    }
  }

/**
 * Same rule the host uses; lets the settings preview match the real screen.
 * Always false now: the readability scrim keeps theme ink clear on every
 * wallpaper, so text never flips light (see [wallpaperScrimColor]).
 */
@Composable
fun rememberLightTextOnWallpaper(bitmap: Bitmap?): Boolean = false
