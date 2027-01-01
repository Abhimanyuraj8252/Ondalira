// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.components

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur
import dev.chrisbanes.haze.blur.material3.Material3
import dev.chrisbanes.haze.hazeSource

/**
 * Shares the app content behind every popup with Haze. Popups live in their own windows, so
 * they read the app through [hazeState] instead of sampling their own window.
 */
internal class PopupBackdrop {
  val hazeState = HazeState()
  private var consumers by mutableIntStateOf(0)

  val active: Boolean get() = consumers > 0

  fun acquire() {
    consumers++
  }

  fun release() {
    consumers = (consumers - 1).coerceAtLeast(0)
  }
}

internal val LocalPopupBackdrop = staticCompositionLocalOf<PopupBackdrop?> { null }

/**
 * Hosts the popup backdrop and captures the app content only while a popup is showing, so
 * ordinary screens do not pay for an offscreen capture layer.
 */
@Composable
internal fun PopupBackdropHost(content: @Composable () -> Unit) {
  val backdrop = remember { PopupBackdrop() }
  CompositionLocalProvider(LocalPopupBackdrop provides backdrop) {
    Box(Modifier.fillMaxSize()) {
      Box(
        Modifier
          .fillMaxSize()
          .then(if (backdrop.active) Modifier.hazeSource(backdrop.hazeState) else Modifier),
      ) {
        content()
      }
    }
  }
}

/** Blur modifier and surface color for a popup surface. */
internal class PopupBlur(
  val modifier: Modifier,
  val surfaceColor: Color,
  val contentColor: Color,
)

/**
 * Returns the Haze treatment for a popup surface, or null when the host has no backdrop or the
 * platform cannot render blur (Android 11 and below), in which case callers keep their regular
 * surface.
 */
@Composable
internal fun rememberPopupBlur(
  containerColor: Color,
  shape: Shape? = null,
  blurRadius: Dp = 12.dp,
  enabled: Boolean = true,
): PopupBlur? {
  val backdrop = LocalPopupBackdrop.current
  // Frosted popups are part of the Liquid glass look; with it off they keep their plain surface.
  val liquidGlassEnabled = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  // Low-end devices keep the plain (near-opaque glass-tinted) popup surface: a
  // full-screen Haze capture + blur behind every dialog/sheet is exactly the
  // hitch those devices feel, and the tint + rim still read as glass.
  val lowEnd = io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice()
  val active =
    enabled && liquidGlassEnabled && !lowEnd && backdrop != null &&
      Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
  // Remembered: a fresh style instance per recomposition made Haze rebuild its blur
  // pipeline while the popup content (e.g. a scrolling sheet) recomposed.
  // HazeBlurStyle.Material3 is itself @Composable, so it cannot be built inside remember {}.
  val style =
    HazeBlurStyle.Material3(containerColor).then {
      blurRadius(blurRadius)
      noiseFactor(0f)
      colorEffects(listOf(HazeColorEffect.tint(containerColor.copy(alpha = 0.36f))))
      fallbackColorEffect(HazeColorEffect.tint(containerColor.copy(alpha = 0.82f)))
    }
  val bd = if (active) backdrop else null
  if (bd != null) {
    DisposableEffect(bd) {
      bd.acquire()
      onDispose { bd.release() }
    }
  }
  if (bd == null) return null
  val modifier =
    (if (shape != null) Modifier.clip(shape) else Modifier)
      .hazeBlur(input = HazeInput.Sources(bd.hazeState), style = style)
  return PopupBlur(
    modifier = modifier,
    surfaceColor = Color.Transparent,
    contentColor = contentColorFor(containerColor),
  )
}
