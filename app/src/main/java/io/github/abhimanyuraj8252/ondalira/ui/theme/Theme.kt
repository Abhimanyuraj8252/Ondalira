/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Typeface
import android.os.Build
import android.view.View
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.RippleConfiguration
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.drawToBitmap
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.fonts.GoogleFontsRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.components.PopupBackdropHost
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import org.koin.compose.koinInject
import kotlin.math.hypot

// ============================================================================
// Theme Transition Animation State & Components
// ============================================================================

/**
 * State for managing theme transition animations.
 * This class holds the animation state and provides methods to trigger transitions.
 */
class ThemeTransitionState {
  var isAnimating by mutableStateOf(false)
    private set
  var clickPosition by mutableStateOf(Offset.Zero)
    private set
  var screenshotBitmap by mutableStateOf<Bitmap?>(null)
    private set
  var animationProgress = Animatable(0f)
    private set

  private var captureView: View? = null

  fun setView(view: View?) {
    captureView = view
  }

  /**
   * Start a theme transition animation from the given position.
   * Captures the current screen and begins the reveal animation.
   * Will NOT start a new animation if one is already in progress.
   */
  fun startTransition(position: Offset) {
    // Don't allow new animation while one is in progress
    if (isAnimating) return

    captureView?.let { view ->
      try {
        // Capture before setting isAnimating to ensure we get the current state
        val bitmap = view.drawToBitmap()
        animationProgress = Animatable(0f)
        screenshotBitmap = bitmap
        clickPosition = position
        isAnimating = true
      } catch (e: Exception) {
        // If capture fails, just skip the animation
        screenshotBitmap = null
        isAnimating = false
      }
    }
  }

  fun finishTransition() {
    val oldBitmap = screenshotBitmap
    screenshotBitmap = null
    clickPosition = Offset.Zero
    isAnimating = false
    // Let Compose detach the ImageBitmap before releasing its Android backing bitmap.
    captureView?.postDelayed(
      { oldBitmap?.takeUnless { it.isRecycled }?.recycle() },
      BITMAP_RECYCLE_DELAY_MS,
    )
  }

  suspend fun resetProgress() {
    animationProgress.snapTo(0f)
  }

  private companion object {
    const val BITMAP_RECYCLE_DELAY_MS = 96L
  }
}

/**
 * CompositionLocal to provide ThemeTransitionState down the composition tree
 */
val LocalThemeTransitionState = staticCompositionLocalOf<ThemeTransitionState?> { null }

/** Dark counterpart of the selected app palette, even while the app itself is using light mode. */
internal val LocalDarkAppColorScheme = staticCompositionLocalOf<ColorScheme?> { null }

/** True when the user selected the neutral Gray surface theme. */
internal val LocalIsGrayTheme = staticCompositionLocalOf { false }

/** True when Soft Optical Liquid Glass is enabled AND not set to Solid fallback. */
internal val LocalSoftGlassActive = staticCompositionLocalOf { false }

@Composable
fun rememberThemeTransitionState(): ThemeTransitionState = remember { ThemeTransitionState() }

/**
 * Reveals the new theme below a frozen frame of the old theme. The old frame is
 * removed by a feathered radial alpha mask, which gives the transition the soft
 * blur edge used by Telegram-style theme switches without blurring text or video.
 */
@Composable
private fun ThemeTransitionOverlay(
  state: ThemeTransitionState,
  content: @Composable () -> Unit,
) {
  val view = LocalView.current
  val reduceMotion = LocalMotionPolicy.current.reduceMotion
  val featherPx = with(LocalDensity.current) { THEME_REVEAL_FEATHER.toPx() }
  val bitmap = state.screenshotBitmap
  val progress = state.animationProgress.value

  DisposableEffect(view, state) {
    state.setView(view)
    onDispose { state.setView(null) }
  }

  LaunchedEffect(state.isAnimating, bitmap, reduceMotion) {
    if (!state.isAnimating || bitmap == null) return@LaunchedEffect

    state.resetProgress()
    // Give the newly selected Material color scheme one frame to settle below the snapshot.
    withFrameNanos { }
    if (reduceMotion) {
      state.animationProgress.snapTo(1f)
    } else {
      // Keep the frozen frame opaque while the new theme finishes its root recomposition.
      kotlinx.coroutines.delay(THEME_CONTENT_SETTLE_DELAY_MS.toLong())
      state.animationProgress.animateTo(
        targetValue = 1f,
        animationSpec =
          tween(
            durationMillis = THEME_REVEAL_DURATION_MS,
            easing = FastOutSlowInEasing,
          ),
      )
    }
    state.finishTransition()
  }

  Box(modifier = Modifier.fillMaxSize()) {
    content()

    if (bitmap != null && state.isAnimating) {
      val frozenFrame = remember(bitmap) { bitmap.asImageBitmap() }
      Image(
        bitmap = frozenFrame,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier =
          Modifier
            .fillMaxSize()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithCache {
              val center =
                state.clickPosition.takeUnless { it == Offset.Zero }
                  ?: Offset(size.width / 2f, size.height / 2f)
              val maxRadius =
                maxOf(
                  hypot(center.x, center.y),
                  hypot(size.width - center.x, center.y),
                  hypot(center.x, size.height - center.y),
                  hypot(size.width - center.x, size.height - center.y),
                )
              val revealRadius = (maxRadius + featherPx) * progress
              val maskRadius = (revealRadius + featherPx).coerceAtLeast(1f)
              val clearStop = ((revealRadius - featherPx) / maskRadius).coerceIn(0f, 1f)
              val softStop = (revealRadius / maskRadius).coerceIn(clearStop, 1f)
              val mask =
                Brush.radialGradient(
                  colorStops =
                    arrayOf(
                      0f to Color.Transparent,
                      clearStop to Color.Transparent,
                      softStop to Color.Black.copy(alpha = 0.28f),
                      1f to Color.Black,
                    ),
                  center = center,
                  radius = maskRadius,
                )

              onDrawWithContent {
                drawContent()
                if (progress > 0f) {
                  drawRect(brush = mask, blendMode = BlendMode.DstIn)
                }
              }
            }.pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  awaitPointerEvent().changes.forEach { it.consume() }
                }
              }
            },
      )
    }
  }
}

private const val THEME_CONTENT_SETTLE_DELAY_MS = 100
private const val THEME_REVEAL_DURATION_MS = 650
private val THEME_REVEAL_FEATHER = 30.dp

@Composable
private fun ThemeTransitionContent(content: @Composable () -> Unit) {
  val state = LocalThemeTransitionState.current

  if (state != null) {
    ThemeTransitionOverlay(state = state, content = content)
  } else {
    content()
  }
}

// ============================================================================
// Main Theme
// ============================================================================

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun OndaliraTheme(
  transitionState: ThemeTransitionState = rememberThemeTransitionState(),
  // The isolated :crash process registers only PreferencesModule, not domainModule.
  // It must not try to resolve GoogleFontsRepository while drawing the recovery UI.
  loadDownloadedFonts: Boolean = true,
  hostToasts: Boolean = true,
  content: @Composable () -> Unit,
) {
  val preferences = koinInject<AppearancePreferences>()
  val darkMode by preferences.darkMode.collectAsState()
  val amoledMode by preferences.amoledMode.collectAsState()
  val appTheme by preferences.appTheme.collectAsState()
  val customTheme by preferences.customTheme.collectAsState()
  val selectedCustomThemeName by preferences.selectedCustomThemeName.collectAsState()
  val liquidGlassEnabled by preferences.liquidGlassEnabled.collectAsState()
  val accentGradientEnabled by preferences.accentGradientEnabled.collectAsState()
  val accentGradientColors by preferences.accentGradientColors.collectAsState()
  val liquidGlassMode by preferences.liquidGlassMode.collectAsState()
  val appFontChoice by preferences.appFontChoice.collectAsState()
  val appTextColor by preferences.appTextColor.collectAsState()
  val appTextGradientEnabled by preferences.appTextGradientEnabled.collectAsState()
  val appTextGradientColors by preferences.appTextGradientColors.collectAsState()
  val highlightedTextColor by preferences.highlightedTextColor.collectAsState()
  val highlightedTextSameAsNormal by preferences.highlightedTextSameAsNormal.collectAsState()
  val alternatingTextEnabled by preferences.alternatingTextEnabled.collectAsState()
  val alternatingTextColors by preferences.alternatingTextColors.collectAsState()
  val appTextWeight by preferences.appTextWeight.collectAsState()
  val appLetterSpacing by preferences.appLetterSpacing.collectAsState()
  val googleFontFamily by preferences.googleFontFamily.collectAsState()
  val googleFontRevision by preferences.googleFontRevision.collectAsState()
  val googleFontsRepository =
    if (loadDownloadedFonts) koinInject<GoogleFontsRepository>() else null
  val darkTheme = isSystemInDarkTheme()
  val configuration = LocalConfiguration.current
  val context = LocalContext.current
  val localeNeedsSystemFont =
    remember(configuration) {
      localeRequiresSystemFont(configuration.locales[0])
    }
  // ui.theme plugin contribution: legacy accent/surface + full-theme tokens,
  // applied only while the owning plugin is enabled and granted. Reading the
  // bundle-store generation recomposes this on any install/enable/grant
  // change, so disabling or revoking reverts the theme immediately.
  val pluginBundleGeneration =
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginBundleV2Store.generation
  val pluginThemeTokens by
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeStore.tokens.collectAsState()
  val activePluginTheme =
    remember(context, pluginThemeTokens, pluginBundleGeneration) {
      io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeStore.activeTokens(context)
    }
  val pluginFullThemeTokens by
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginFullThemeStore.tokens
      .collectAsState()
  val activePluginFullTheme =
    remember(context, pluginFullThemeTokens, pluginBundleGeneration) {
      io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginFullThemeStore
        .activeTokens(context)
    }
  // Plugin theme font: extracted + magic-validated at apply time; here it is
  // a cache hit only (never extract during composition). While a theme with
  // a font is live it wins over the app font choice, and reverts with it.
  val pluginFontFamily =
    remember(context, activePluginFullTheme) {
      if (activePluginFullTheme?.fontAsset == null) {
        null
      } else {
        io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginFullThemeStore
          .cachedFontFile(context)
          ?.let { file ->
            runCatching { FontFamily(Typeface.createFromFile(file)) }
              .onFailure { Log.w("OndaliraTheme", "Could not load plugin theme font", it) }
              .getOrNull()
          }
      }
    }
  val downloadedFontFamily =
    remember(googleFontFamily, googleFontRevision, googleFontsRepository) {
      googleFontFamily
        .takeIf { it.isNotBlank() }
        ?.let {
          googleFontsRepository
            ?.fontFile(it)
            ?.let { file ->
              runCatching { FontFamily(Typeface.createFromFile(file)) }
                .onFailure { Log.w("OndaliraTheme", "Could not load downloaded app font", it) }
                .getOrNull()
            }
        }
    }
  // The remembered choice wins. Bundled cuts lack non-Latin glyphs, so a
  // non-Latin locale still gets the system face for them; an explicitly
  // downloaded font wins over that locale default (#1210) and generic
  // families resolve through the platform fallback chain on every device.
  val bundledBlockedByLocale = appFontChoice.isBundled && localeNeedsSystemFont
  val resolvedFontFamily =
    when {
      pluginFontFamily != null -> pluginFontFamily
      appFontChoice == AppFontChoice.Downloaded ->
        downloadedFontFamily ?: GoogleSansRounded
      bundledBlockedByLocale -> FontFamily.SansSerif
      else -> appFontChoice.fontFamily()
    }
  val textStyleAdjustment =
    remember(appTextWeight, appLetterSpacing) {
      TextStyleAdjustment(appTextWeight.weightDelta, appLetterSpacing.deltaSp)
    }
  val baseTypography =
    remember(
      appFontChoice,
      resolvedFontFamily,
      bundledBlockedByLocale,
      textStyleAdjustment,
      pluginFontFamily,
    ) {
      val unstyled =
        if (bundledBlockedByLocale && pluginFontFamily == null) {
          SystemTypography
        } else {
          typographyWithFontFamily(
            fontFamily = resolvedFontFamily,
            displayFontFamily =
              if (pluginFontFamily != null || appFontChoice == AppFontChoice.Downloaded) {
                resolvedFontFamily
              } else {
                appFontChoice.displayFontFamily()
              },
            sizeScale = appFontChoice.sizeScale,
            tightTracking = appFontChoice.tightTracking,
          )
        }
      // Weight/spacing choice shifts every style (emphasized twins too);
      // OndaliraText tokens re-apply the same deltas via the local below.
      unstyled.withTextStyling(textStyleAdjustment)
    }
  val isGrayTheme = darkMode == DarkMode.Gray
  val useDarkTheme =
    when (darkMode) {
      DarkMode.Dark -> true
      DarkMode.Gray -> true
      DarkMode.Light -> false
      DarkMode.System -> darkTheme
    }
  val softGlassActive =
    liquidGlassEnabled &&
      liquidGlassMode != io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  val customThemeDefinition =
    remember(customTheme, selectedCustomThemeName) {
      CustomThemeDefinition
        .parseCollection(customTheme)
        .firstOrNull { it.name == selectedCustomThemeName }
        ?: CustomThemeDefinition.parse(customTheme).takeIf { selectedCustomThemeName.isBlank() }
    }

  // Parsing/resolving schemes used to run on every recomposition, handing
  // MaterialExpressiveTheme a fresh ColorScheme each time and recomposing the
  // whole tree. Remember on the inputs that can actually change it. The same
  // resolveDisplayedColorScheme path feeds the Appearance previews, so a
  // preview card can never promise an accent the app will not actually use.
  val accentGradientStops =
    remember(accentGradientEnabled, accentGradientColors) {
      if (accentGradientEnabled) parseAccentGradientColors(accentGradientColors) else emptyList()
    }
  val (resolvedDark, darkAccentGradient) =
    remember(
      context,
      appTheme,
      customThemeDefinition,
      amoledMode,
      isGrayTheme,
      softGlassActive,
      accentGradientStops,
      configuration.uiMode,
    ) {
      resolveDisplayedColorScheme(
        context = context,
        appTheme = appTheme,
        customTheme = customThemeDefinition,
        useDarkTheme = true,
        amoledMode = amoledMode,
        grayMode = isGrayTheme,
        glass = softGlassActive,
        accentGradientStops = accentGradientStops,
      )
    }
  val (resolvedScheme, accentGradient) =
    if (useDarkTheme) {
      resolvedDark to darkAccentGradient
    } else {
      remember(
        context,
        appTheme,
        customThemeDefinition,
        amoledMode,
        softGlassActive,
        accentGradientStops,
        configuration.uiMode,
      ) {
        resolveDisplayedColorScheme(
          context = context,
          appTheme = appTheme,
          customTheme = customThemeDefinition,
          useDarkTheme = false,
          amoledMode = amoledMode,
          grayMode = false,
          glass = softGlassActive,
          accentGradientStops = accentGradientStops,
        )
      }
    }

  // The user's own text color wins over palette/plugin ink, then the same
  // readability pass corrects its lightness (hue preserved) until it clears
  // 4.5:1 on the surfaces it sits on — wallpaper scrims match the page
  // background, so text over a wallpaper stays clear too. In gradient mode
  // the scheme ink is the gradient's contrast-safe midpoint (body/meta
  // text) and headings paint with the gradient brush via the typography
  // below; stops are corrected per light/dark scheme, so the same pick
  // stays readable in both.
  val textGradientStops =
    remember(appTextGradientEnabled, appTextGradientColors) {
      if (appTextGradientEnabled) parseAccentGradientColors(appTextGradientColors) else emptyList()
    }
  fun ColorScheme.withUserTextInk(): ColorScheme {
    val gradient =
      textGradientOrNull(
        textGradientStops,
        listOf(background, surface, surfaceContainer, surfaceContainerHigh),
      )
    val inkArgb = gradient?.solid?.toArgb() ?: appTextColor
    // Highlighted text is optional and independent: unset keeps the theme
    // accent exactly as designed; "same as normal" follows the normal ink
    // (gradient midpoint in gradient mode) for a single-color look.
    val highlightedArgb =
      resolveHighlightedTextArgb(
        highlightedArgb = highlightedTextColor,
        sameAsNormal = highlightedTextSameAsNormal,
        normalInkArgb = inkArgb,
        themeInkArgb = onSurface.toArgb(),
      )
    return if (inkArgb == 0 && highlightedArgb == 0 && activePluginTheme == null &&
        activePluginFullTheme == null
      ) {
      this
    } else {
      withAppTextColor(inkArgb)
        .withHighlightedTextColor(highlightedArgb)
        .withReadableTextColors()
    }
  }
  val themedScheme =
    remember(
      resolvedScheme,
      activePluginTheme,
      activePluginFullTheme,
      appTextColor,
      textGradientStops,
      highlightedTextColor,
      highlightedTextSameAsNormal,
    ) {
      var base =
        activePluginTheme?.let { resolvedScheme.withPluginThemeTokens(it) } ?: resolvedScheme
      activePluginFullTheme?.let { base = base.withPluginFullThemeTokens(it) }
      base.withUserTextInk()
    }
  val themedDark =
    remember(
      resolvedDark,
      activePluginTheme,
      activePluginFullTheme,
      appTextColor,
      textGradientStops,
      highlightedTextColor,
      highlightedTextSameAsNormal,
    ) {
      var base =
        activePluginTheme?.let { resolvedDark.withPluginThemeTokens(it) } ?: resolvedDark
      activePluginFullTheme?.let { base = base.withPluginFullThemeTokens(it) }
      base.withUserTextInk()
    }
  // Heading brush for the mode actually on screen, corrected against that
  // mode's surfaces (the dark variant above only feeds previews).
  val textGradientBrush =
    remember(themedScheme, textGradientStops) {
      textGradientOrNull(
        textGradientStops,
        listOf(
          themedScheme.background,
          themedScheme.surface,
          themedScheme.surfaceContainer,
          themedScheme.surfaceContainerHigh,
        ),
      )?.brush()
    }
  val typography =
    remember(baseTypography, textGradientBrush) {
      textGradientBrush?.let { baseTypography.withTextGradientBrush(it) } ?: baseTypography
    }
  // Alternating heading/list palette, corrected against the surfaces on
  // screen (glass panels composite over the same background, so one
  // correction covers solid and glass). Null keeps every heading plain.
  val alternatingColors =
    remember(themedScheme, alternatingTextEnabled, alternatingTextColors) {
      if (!alternatingTextEnabled) {
        null
      } else {
        alternatingTextColorsOrNull(
          parseAccentGradientColors(alternatingTextColors),
          listOf(
            themedScheme.background,
            themedScheme.surface,
            themedScheme.surfaceContainer,
            themedScheme.surfaceContainerHigh,
          ),
        )
      }
    }
  val emphasizedTypography = remember(typography) { emphasizedTypography(typography) }

  // Collect the 16 glass preference flows once here instead of in every glass surface
  // (nav pill, mini player, editing bar, each player button used to collect its own
  // copy, so any glass change recomposed all of them and each held its own settings
  // instance). PlayerControls still overrides with its HDR-aware collection.
  val glassSettings =
    if (softGlassActive) {
      io.github.abhimanyuraj8252.ondalira.ui.liquidglass.collectGlassSettings(hdrVideoOutput = false)
    } else {
      null
    }
  // Haze blur (popups, toasts, nav fallback) downsamples its input at Balanced/
  // Performance instead of blurring a full-resolution capture.
  val hazePerformanceMode =
    remember {
      val performance = io.github.abhimanyuraj8252.ondalira.utils.device.DevicePerformance
      performance.init(context)
      when {
        performance.isLowEnd -> dev.chrisbanes.haze.HazePerformanceMode.Performance
        performance.isConstrained -> dev.chrisbanes.haze.HazePerformanceMode.Balanced
        else -> dev.chrisbanes.haze.HazePerformanceMode.Default
      }
    }

  CompositionLocalProvider(
    io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalGlassSettings provides glassSettings,
    dev.chrisbanes.haze.LocalHazePerformanceMode provides hazePerformanceMode,
    LocalSpacing provides Spacing(),
    LocalThemeTransitionState provides transitionState,
    LocalMotionPolicy provides rememberMotionPolicy(),
    LocalAppFontFamily provides resolvedFontFamily,
    // Bare Text outside a Surface inherits the scheme ink (contrast-corrected
    // for light/dark/gray/glass alike) instead of the platform black default.
    LocalContentColor provides themedScheme.onBackground,
    LocalEmphasizedTypography provides emphasizedTypography,
    LocalDarkAppColorScheme provides themedDark,
    LocalIsGrayTheme provides isGrayTheme,
    LocalSoftGlassActive provides softGlassActive,
    LocalAccentGradient provides accentGradient,
    LocalAlternatingTextColors provides alternatingColors,
    LocalTextStyleAdjustment provides textStyleAdjustment,
  ) {
    ThemeTransitionContent {
      MaterialExpressiveTheme(
        colorScheme = themedScheme,
        typography = typography,
        shapes =
          remember(activePluginFullTheme?.cornerRadiusDp) {
            pluginThemeShapes(activePluginFullTheme?.cornerRadiusDp)
          },
        motionScheme = MotionScheme.expressive(),
        content = {
          ProvideTvFocusRipple {
            io.github.abhimanyuraj8252.ondalira.ui.utils.ProvideAppHaptics {
              PopupBackdropHost {
                if (hostToasts) {
                  io.github.abhimanyuraj8252.ondalira.ui.components
                    .AppToastHost(content)
                } else {
                  content()
                }
              }
            }
          }
        },
      )
    }
  }
}

/**
 * The one resolution path from theme choices to the scheme actually displayed:
 * base palette ([resolveAppColorScheme]) -> brand/glass window palette -> accent
 * gradient. [OndaliraTheme] and the Appearance previews (theme picker cards, dark-mode
 * tiles) all resolve through here, so previews show the real accent — e.g. the
 * default Lavender theme displays reference blue (light) / cyan (dark) / mint (gray), not
 * the lavender primary stored in its palette. Returns the scheme plus the derived
 * gradient (null when the gradient accent is off or has too few usable stops).
 * Pure and cheap; callers remember it on the inputs above.
 */
internal fun resolveDisplayedColorScheme(
  context: Context,
  appTheme: AppTheme,
  customTheme: CustomThemeDefinition?,
  useDarkTheme: Boolean,
  amoledMode: Boolean,
  grayMode: Boolean,
  glass: Boolean,
  accentGradientStops: List<Color>,
): Pair<ColorScheme, AccentGradient?> {
  val dark = useDarkTheme || grayMode
  // Keep explicit custom and dynamic palettes intact. Default optical controls use
  // Reference palette: warm-cream canvas with a blue accent in light mode.
  val useBrand = appTheme == AppTheme.Lavender && customTheme == null
  val base =
    resolveAppColorScheme(
      context = context,
      appTheme = appTheme,
      customTheme = customTheme,
      useDarkTheme = dark,
      amoledMode = amoledMode,
      grayMode = grayMode,
    ).windowPalette(useBrand, glass, dark, grayMode)
  // Gradient accent: normalized stops for brush surfaces, contrast-safe solid
  // midpoint as Material primary so single-Color components stay harmonious.
  val gradient =
    accentGradientOrNull(
      rawStops = accentGradientStops,
      surfaces = listOf(base.background, base.surfaceContainer, base.surfaceContainerHigh),
    )
  val scheme =
    if (gradient == null) {
      base
    } else {
      base.copy(
        primary = gradient.solid,
        onPrimary = gradient.onColor,
        surfaceTint = gradient.solid,
      )
    }
  // Whatever palette won above (preset, custom, dynamic, gray, glass), the
  // displayed text colors clear 4.5:1 on their surfaces before anyone sees them.
  return scheme.withReadableTextColors() to gradient
}

internal fun ColorScheme.windowPalette(brand: Boolean, glass: Boolean, dark: Boolean, gray: Boolean): ColorScheme {
  // Glass never recolors the design: the accent is identical in solid and glass,
  // only the surface material (alpha/rim/sheen/blur) changes.
  val accent = when {
    !brand -> primary
    gray -> Color(0xFF99DEB0)
    dark -> Color(0xFF54E1E9)
    else -> Color(0xFF1565C0)
  }
  // Glass panel = the solid card tone itself, translucent. Deriving it from the
  // scheme (instead of fixed blue-grey fills) keeps custom/dynamic/gray palettes
  // in their own hue family when glass is switched on.
  val panel =
    if (!glass) {
      surfaceContainer
    } else {
      androidx.compose.ui.graphics
        .lerp(surfaceContainer, surfaceContainerHigh, 0.5f)
        .copy(alpha = 0.64f)
    }
  val container = if (brand) androidx.compose.ui.graphics.lerp(surface, accent, if (dark) 0.24f else 0.14f) else primaryContainer
  return copy(
    primary = accent,
    onPrimary = accent.accessibleContentColor(),
    primaryContainer = container,
    onPrimaryContainer = container.accessibleContentColor(),
    surfaceTint = accent,
    surfaceContainer = panel,
    // Glass: every container tier keeps its solid tone and only gains alpha, so
    // the tonal ladder (inset < card < elevated < well) reads exactly as in solid
    // mode while plain Material cards/wells/chips still show the backdrop through
    // them. Solid mode keeps the original opaque tiers.
    surfaceContainerLowest = if (glass) surfaceContainerLowest.copy(alpha = 0.50f) else surfaceContainerLowest,
    surfaceContainerLow = if (glass) surfaceContainerLow.copy(alpha = 0.58f) else surfaceContainerLow,
    surfaceContainerHigh = if (glass) surfaceContainerHigh.copy(alpha = 0.72f) else surfaceContainerHigh,
    surfaceContainerHighest = if (glass) surfaceContainerHighest.copy(alpha = 0.80f) else surfaceContainerHighest,
    surfaceVariant = if (glass) surfaceVariant.copy(alpha = 0.68f) else surfaceVariant,
  )
}

private fun ColorScheme.ondaliraSurfaces(
  useDarkTheme: Boolean,
  amoledMode: Boolean,
  grayMode: Boolean,
  isDefaultPalette: Boolean,
): ColorScheme {
  if (grayMode) return withGraySurfaces()
  if (useDarkTheme && amoledMode) return this
  // Keep Light/Dark Normal mode surfaces crisp, neutral and genuinely opaque so accents
  // highlight selection/actions without tinting every card or washing out contrast.
  return if (isDefaultPalette && !useDarkTheme) {
    copy(
      background = ondaliraLightCanvas,
      surface = ondaliraLightCanvas,
      onBackground = ondaliraLightInk,
      onSurface = ondaliraLightInk,
      onSurfaceVariant = ondaliraLightInkMuted,
      surfaceContainerLowest = Color(0xFFFFFFFF),
      surfaceContainerLow = Color(0xFFFFF9EF),
      surfaceContainer = ondaliraLightSurface,
      surfaceContainerHigh = ondaliraLightSurfaceHigh,
      surfaceContainerHighest = ondaliraLightSurfaceHighest,
      surfaceVariant = ondaliraLightSurfaceHigh,
      outline = ondaliraLightOutline,
      outlineVariant = ondaliraLightOutline,
    )
  } else if (isDefaultPalette && useDarkTheme) {
    copy(
      background = ondaliraDarkCanvas,
      surface = ondaliraDarkCanvas,
      onBackground = ondaliraDarkInk,
      onSurface = ondaliraDarkInk,
      onSurfaceVariant = ondaliraDarkInkMuted,
      surfaceContainerLowest = Color(0xFF050E14),
      surfaceContainerLow = Color(0xFF0B1C29),
      surfaceContainer = ondaliraDarkSurface,
      surfaceContainerHigh = ondaliraDarkSurfaceHigh,
      surfaceContainerHighest = ondaliraDarkSurfaceHighest,
      surfaceVariant = ondaliraDarkSurfaceHigh,
      outline = Color(0xFF3E5E72),
      outlineVariant = ondaliraDarkOutline,
    )
  } else {
    copy(
      outlineVariant = androidx.compose.ui.graphics.lerp(outlineVariant, onSurface, 0.08f),
    )
  }
}

internal fun resolveAppColorScheme(
  context: Context,
  appTheme: AppTheme,
  customTheme: CustomThemeDefinition?,
  useDarkTheme: Boolean,
  amoledMode: Boolean,
  grayMode: Boolean = false,
): ColorScheme =
  (
    customTheme?.let { definition ->
      if (useDarkTheme || grayMode) definition.darkColorScheme(amoledMode && !grayMode) else definition.lightColorScheme()
    } ?: when {
      appTheme.isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
        when {
          grayMode -> dynamicDarkColorScheme(context).withGraySurfaces()
          useDarkTheme && amoledMode -> {
            dynamicDarkColorScheme(context).copy(
              background = backgroundPureBlack,
              surface = surfacePureBlack,
              surfaceDim = surfaceDimPureBlack,
              surfaceBright = surfaceBrightPureBlack,
              surfaceContainerLowest = surfaceContainerLowestPureBlack,
              surfaceContainerLow = surfaceContainerHighPureBlack,
              surfaceContainer = surfaceContainerHighPureBlack,
              surfaceContainerHigh = surfaceContainerHighPureBlack,
              surfaceContainerHighest = surfaceContainerHighestPureBlack,
            )
          }
          useDarkTheme -> dynamicDarkColorScheme(context)
          else -> dynamicLightColorScheme(context).withComfortableLightSurfaces()
        }
      }
      grayMode -> appTheme.getGrayColorScheme()
      useDarkTheme && amoledMode -> appTheme.getAmoledColorScheme()
      useDarkTheme -> appTheme.getDarkColorScheme()
      else -> appTheme.getLightColorScheme()
    }
  ).ondaliraSurfaces(
    useDarkTheme = useDarkTheme,
    amoledMode = amoledMode,
    grayMode = grayMode,
    isDefaultPalette = customTheme == null && appTheme == AppTheme.Lavender,
  )

/** Keeps wallpaper-derived accents while replacing near-white full-screen surfaces. */
private fun ColorScheme.withComfortableLightSurfaces(): ColorScheme =
  copy(
    background = ondaliraLightCanvas,
    surface = ondaliraLightCanvas,
    surfaceDim = ondaliraLightSurfaceHighest,
    surfaceBright = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFF9EF),
    surfaceContainer = ondaliraLightSurface,
    surfaceContainerHigh = ondaliraLightSurfaceHigh,
    surfaceContainerHighest = ondaliraLightSurfaceHighest,
    outlineVariant = ondaliraLightOutline,
  )

/** Applies broker-approved plugin accent/surface tokens over a resolved scheme. */
internal fun ColorScheme.withPluginThemeTokens(
  tokens: io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeTokens,
): ColorScheme {
  val accentArgb =
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeStore.parseHexColor(tokens.accentHex)
      ?: return this
  val surfaceArgb =
    tokens.surfaceHex?.let {
      io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeStore.parseHexColor(it)
    }
  val pluginSurface = surfaceArgb?.let { Color(it).copy(alpha = 1f) }
  val baseSurface = pluginSurface ?: surface
  // Contrast-safe derivation, same helpers as custom themes: accent clears
  // 3:1 UI contrast against the surfaces it sits on; ink clears 4.5:1 text
  // contrast against a plugin surface.
  val accent =
    Color(accentArgb).copy(alpha = 1f).withMinimumContrastAgainst(
      listOf(background, baseSurface, surfaceContainer, surfaceContainerHigh),
      MINIMUM_UI_CONTRAST,
    )
  val container = androidx.compose.ui.graphics.lerp(baseSurface, accent, 0.18f)
  val withAccent =
    copy(
      primary = accent,
      onPrimary = accent.accessibleContentColor(),
      primaryContainer = container,
      onPrimaryContainer = container.accessibleContentColor(),
      surfaceTint = accent,
    )
  if (pluginSurface == null) return withAccent
  val ink = onSurface.withMinimumContrastAgainst(listOf(pluginSurface))
  val inkMuted = onSurfaceVariant.withMinimumContrastAgainst(listOf(pluginSurface))
  return withAccent.copy(
    background = pluginSurface,
    surface = pluginSurface,
    onBackground = ink,
    onSurface = ink,
    onSurfaceVariant = inkMuted,
    surfaceContainer = androidx.compose.ui.graphics.lerp(pluginSurface, accent, 0.06f),
    surfaceContainerHigh = androidx.compose.ui.graphics.lerp(pluginSurface, accent, 0.10f),
  )
}

/**
 * Applies full plugin-theme tokens over a resolved scheme: background /
 * surface / onSurface, primary (or accent), secondary and error, each with
 * accessible on/container pairings derived the same way as custom themes.
 * Unset tokens keep the stock value; the readability pass in OndaliraTheme
 * still floors text contrast afterwards, hue preserved.
 */
internal fun ColorScheme.withPluginFullThemeTokens(
  tokens: io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginFullThemeTokens,
): ColorScheme {
  fun color(hex: String?): Color? =
    hex?.let {
      io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginThemeStore.parseHexColor(it)
    }?.let { Color(it).copy(alpha = 1f) }
  var scheme = this
  val background = color(tokens.backgroundHex)
  val surface = color(tokens.surfaceHex)
  val onSurface = color(tokens.onSurfaceHex)
  if (background != null || surface != null || onSurface != null) {
    val bg = background ?: scheme.background
    val surf = surface ?: background ?: scheme.surface
    val ink =
      onSurface
        ?: scheme.onSurface.withMinimumContrastAgainst(listOf(bg, surf))
    scheme =
      scheme.copy(
        background = bg,
        surface = surf,
        onBackground = ink,
        onSurface = ink,
        onSurfaceVariant =
          androidx.compose.ui.graphics.lerp(ink, bg, 0.34f).copy(alpha = 1f),
        surfaceContainer =
          androidx.compose.ui.graphics.lerp(surf, ink, 0.05f).copy(alpha = surf.alpha),
        surfaceContainerHigh =
          androidx.compose.ui.graphics.lerp(surf, ink, 0.09f).copy(alpha = surf.alpha),
      )
  }
  // Explicit primary wins over accent; accent alone already arrived via the
  // legacy store, but a full theme applied without it still gets its accent.
  val primary = color(tokens.primaryHex) ?: color(tokens.accentHex)
  if (primary != null) {
    val accent =
      primary.withMinimumContrastAgainst(
        listOf(scheme.background, scheme.surface, scheme.surfaceContainer),
        MINIMUM_UI_CONTRAST,
      )
    val container = androidx.compose.ui.graphics.lerp(scheme.surface, accent, 0.18f)
    scheme =
      scheme.copy(
        primary = accent,
        onPrimary = accent.accessibleContentColor(),
        primaryContainer = container,
        onPrimaryContainer = container.accessibleContentColor(),
        surfaceTint = accent,
      )
  }
  color(tokens.secondaryHex)?.let { secondary ->
    val container = androidx.compose.ui.graphics.lerp(scheme.surface, secondary, 0.18f)
    scheme =
      scheme.copy(
        secondary = secondary,
        onSecondary = secondary.accessibleContentColor(),
        secondaryContainer = container,
        onSecondaryContainer = container.accessibleContentColor(),
      )
  }
  color(tokens.errorHex)?.let { error ->
    val container = androidx.compose.ui.graphics.lerp(scheme.surface, error, 0.18f)
    scheme =
      scheme.copy(
        error = error,
        onError = error.accessibleContentColor(),
        errorContainer = container,
        onErrorContainer = container.accessibleContentColor(),
      )
  }
  return scheme
}

/**
 * Material shapes for a plugin theme corner radius: the declared radius is
 * the large-surface radius, smaller tiers scale down from it. Null (no
 * plugin radius) keeps the stock AppShapes exactly.
 */
internal fun pluginThemeShapes(cornerRadiusDp: Int?): androidx.compose.material3.Shapes {
  if (cornerRadiusDp == null) return AppShapes
  val r = cornerRadiusDp.coerceIn(0, 48).toFloat()
  fun shape(dp: Float) =
    androidx.compose.foundation.shape.RoundedCornerShape(dp.dp)
  return androidx.compose.material3.Shapes(
    extraSmall = shape(r * 0.3f),
    small = shape(r * 0.6f),
    medium = shape(r * 0.8f),
    large = shape(r),
    largeIncreased = shape(r * 1.2f),
    extraLarge = shape(r * 1.4f),
    extraLargeIncreased = shape(r * 1.4f),
    extraExtraLarge = shape(r * 1.6f),
  )
}

/**
 * Applies the user's picked text color ([argb], 0 = theme default) as the
 * scheme ink. Muted text is the same hue stepped toward the background so
 * the title/meta hierarchy survives; [withReadableTextColors] afterwards
 * corrects both until they clear 4.5:1 on their surfaces, so any pick —
 * white on the cream canvas, black on navy, yellow on white — stays
 * readable with its hue intact. Container on-colors (chips, buttons) keep
 * their designed pairing with their fills.
 */
internal fun ColorScheme.withAppTextColor(argb: Int): ColorScheme {
  if (argb == 0) return this
  val ink = Color(argb).copy(alpha = 1f)
  val inkMuted = androidx.compose.ui.graphics.lerp(ink, background, 0.34f).copy(alpha = 1f)
  return copy(
    onBackground = ink,
    onSurface = ink,
    onSurfaceVariant = inkMuted,
  )
}

/**
 * Which color highlighted text uses: an explicit pick wins; "same as
 * normal" follows the normal ink (theme ink when normal is default);
 * otherwise 0 = keep the theme accent, untouched. Pure — unit-tested.
 */
internal fun resolveHighlightedTextArgb(
  highlightedArgb: Int,
  sameAsNormal: Boolean,
  normalInkArgb: Int,
  themeInkArgb: Int,
): Int =
  when {
    highlightedArgb != 0 -> highlightedArgb
    sameAsNormal -> if (normalInkArgb != 0) normalInkArgb else themeInkArgb
    else -> 0
  }

/**
 * Applies the user's highlighted-text color ([argb], 0 = theme accent) to
 * the tokens selected/active/emphasized text actually uses app-wide:
 * [ColorScheme.primary] (selected tabs/chips text, links, eyebrows, active
 * rows and lyric line), the on-container colors (selected pill/chip/nav
 * text) and [ColorScheme.inversePrimary]. Container fills become tints of
 * the same hue (alpha preserved, so glass stays glass) and filled-button
 * text re-pairs accessibly; [withReadableTextColors] afterwards corrects
 * every one of them to the 4.5:1 text floor on its own surface, hue kept.
 * Normal ink (onSurface family) is not touched here.
 */
internal fun ColorScheme.withHighlightedTextColor(argb: Int): ColorScheme {
  if (argb == 0) return this
  val highlight = Color(argb).copy(alpha = 1f)
  fun tint(alpha: Float): Color =
    androidx.compose.ui.graphics.lerp(background, highlight, 0.18f).copy(alpha = alpha)
  return copy(
    primary = highlight,
    onPrimary = highlight.accessibleContentColor(),
    primaryContainer = tint(primaryContainer.alpha),
    onPrimaryContainer = highlight,
    secondaryContainer = tint(secondaryContainer.alpha),
    onSecondaryContainer = highlight,
    tertiaryContainer = tint(tertiaryContainer.alpha),
    onTertiaryContainer = highlight,
    inversePrimary = highlight,
    surfaceTint = highlight,
  )
}

enum class DarkMode(
  @StringRes val titleRes: Int,
) {
  Dark(R.string.pref_appearance_darkmode_dark),
  Light(R.string.pref_appearance_darkmode_light),
  System(R.string.pref_appearance_darkmode_system),
  Gray(R.string.pref_appearance_darkmode_gray),
}

private const val RIPPLE_DRAGGED_ALPHA = .5f
private const val RIPPLE_FOCUSED_ALPHA = .6f
private const val RIPPLE_HOVERED_ALPHA = .4f
private const val RIPPLE_PRESSED_ALPHA = .6f

// The default ~10% focus tint is invisible from couch distance; rows from libraries rely on it.
// D-pad scrolling also keeps the focused item away from the screen edges on every TV.
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
@Composable
private fun ProvideTvFocusRipple(content: @Composable () -> Unit) {
  val isTelevision =
    io.github.abhimanyuraj8252.ondalira.utils.device.DeviceFormFactor
      .isTelevision(LocalContext.current)
  if (!isTelevision) {
    content()
    return
  }
  CompositionLocalProvider(
    LocalBringIntoViewSpec provides io.github.abhimanyuraj8252.ondalira.ui.tv.TvBringIntoViewSpec,
    LocalRippleConfiguration provides
      RippleConfiguration(
        color = MaterialTheme.colorScheme.primary,
        rippleAlpha =
          RippleAlpha(
            draggedAlpha = RIPPLE_DRAGGED_ALPHA,
            focusedAlpha = TV_RIPPLE_FOCUSED_ALPHA,
            hoveredAlpha = RIPPLE_HOVERED_ALPHA,
            pressedAlpha = RIPPLE_PRESSED_ALPHA,
          ),
      ),
    content = content,
  )
}

private const val TV_RIPPLE_FOCUSED_ALPHA = .32f

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("DEPRECATION")
val playerRippleConfiguration
  @Composable get() =
    RippleConfiguration(
      color = MaterialTheme.colorScheme.primaryContainer,
      rippleAlpha =
        RippleAlpha(
          draggedAlpha = RIPPLE_DRAGGED_ALPHA,
          focusedAlpha = RIPPLE_FOCUSED_ALPHA,
          hoveredAlpha = RIPPLE_HOVERED_ALPHA,
          pressedAlpha = RIPPLE_PRESSED_ALPHA,
        ),
    )
