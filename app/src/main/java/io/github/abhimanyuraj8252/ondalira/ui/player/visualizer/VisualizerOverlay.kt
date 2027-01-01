/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.visualizer

import android.opengl.GLSurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import kotlin.math.sin

@Composable
internal fun ParticleOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  // True only when fully covered by another visualizer copy (immersive overlay).
  // A sheet over the player must NOT hide/pause it: the style sheet is a live
  // preview and Particles keeps animating visibly behind it.
  isCovered: Boolean = false,
  features: AudioFeatures,
  isPlaying: Boolean = true,
  // Shared viewport touch: drag fling + tap burst in the sim, ripple overlay
  // on top, and single-frame wake while paused so the hand still moves it.
  touch: VisualizerTouch? = null,
) {
  var viewRef by remember { mutableStateOf<ParticleVisualizerView?>(null) }
  LaunchedEffect(touch, isPlaying, isCovered) {
    while (true) {
      if (!isPlaying && !isCovered && touch?.isActiveOrRecent == true) {
        viewRef?.requestRender()
        delay(40L)
      } else {
        delay(120L)
      }
    }
  }
  VisualizerOverlay(
    modifier = modifier,
    palette = palette,
    isCovered = isCovered,
    features = features,
    isPlaying = isPlaying,
    factory = { ctx, features, p ->
      ParticleVisualizerView(ctx, features, p, touch = touch).also { viewRef = it }
    },
  )
}

internal interface PaletteConsumer {
  fun updatePalette(value: VisualizerPalette)
}

@Composable
private fun <T> VisualizerOverlay(
  modifier: Modifier = Modifier,
  palette: VisualizerPalette,
  isCovered: Boolean = false,
  features: AudioFeatures,
  isPlaying: Boolean = true,
  factory: (android.content.Context, AudioFeatures, VisualizerPalette) -> T,
) where T : VisualizerTextureView, T : PaletteConsumer {
  AndroidView(
    factory = { ctx ->
      factory(ctx, features, palette).apply {
        layoutParams =
          ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          )
      }
    },
    modifier = modifier,
    update = { view ->
      view.updatePalette(palette)
      if (isCovered) {
        // Hide and pause the GL surface only while another visualizer copy
        // fully covers this one (immersive overlay), never for a bottom sheet.
        view.visibility = View.INVISIBLE
        view.renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
      } else {
        view.visibility = View.VISIBLE
        // Paused playback freezes the last frame instead of burning GPU/battery;
        // the surface still draws once when it first appears.
        view.renderMode =
          if (isPlaying) {
            GLSurfaceView.RENDERMODE_CONTINUOUSLY
          } else {
            GLSurfaceView.RENDERMODE_WHEN_DIRTY
          }
      }
    },
  )
}

/** Lightweight feature state shared by every renderer and the audio-reactive seekbar. */
@Composable
internal fun rememberAudioVisualizerFeatures(
  isPlaying: Boolean,
  volumeScale: Float,
): AudioFeatures {
  val features = remember { AudioFeatures() }
  val lifecycleOwner = LocalLifecycleOwner.current

  LaunchedEffect(volumeScale) {
    features.volumeScale = volumeScale.coerceIn(0f, 1f)
  }

  LaunchedEffect(isPlaying, lifecycleOwner) {
    lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
      withContext(Dispatchers.Default) {
        while (isActive) {
          val captureEpoch = features.lastCaptureNanos
          val realCapture = features.active && features.hasRecentCapture(1_500_000_000L)
          if (!realCapture && isPlaying) {
            val time = System.nanoTime() / 1_000_000_000f
            // A real capture can land while the idle frame is being synthesized. Re-check the
            // capture epoch right before writing so fresh analyzer data is never clobbered.
            if (features.lastCaptureNanos == captureEpoch) {
              features.energy = 0.025f + sin(time * 0.72f) * 0.006f
              features.bass = 0.018f + sin(time * 0.55f) * 0.004f
              features.mid = 0.014f + sin(time * 0.83f) * 0.003f
              features.treble = 0.010f + sin(time * 1.05f) * 0.002f
              features.beat = 0f
              features.loudness = 0f
              features.centroid = 0.35f
              features.voice = 0f
              features.vocal = 0f
              features.syllable = 0f
              features.active = false
            }
          } else if (!isPlaying) {
            features.decay(0.90f, beatFactor = 0.75f)
          }
          delay(33)
        }
      }
    }
  }
  return features
}
