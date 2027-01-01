/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.drawCapsuleTint
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.liquidGlassEffects
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.outsideShadow
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.rememberLiquidGlassSettings
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule

/** The selection action bar surface: solid opaque in Normal mode, Soft Optical Glass when enabled. */
@Composable
fun LiquidGlassEditingBarSurface(
  backdrop: Backdrop?,
  content: @Composable BoxScope.() -> Unit,
) {
  val glassActive = LocalSoftGlassActive.current
  val lowEnd = rememberLowEndDevice()
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f
  val sceneBackdrop = if (glassActive && !lowEnd) rememberSceneGlassBackdrop(backdrop) else null
  // The list capture behind this bar only records while the bar is actually showing.
  GlassBackdropDemand(backdrop, active = glassActive && sceneBackdrop != null)
  val settings = rememberLiquidGlassSettings()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val shape = CircleShape
  val barFill = OndaliraSurface.barColor(glass = glassActive)
  val neutralRim =
    remember(isLight) {
      Brush.verticalGradient(
        listOf(
          Color.White.copy(alpha = if (isLight) 0.55f else 0.34f),
          Color.White.copy(alpha = if (isLight) 0.18f else 0.10f),
        ),
      )
    }

  val surfaceModifier =
    if (glassActive && sceneBackdrop != null) {
      Modifier
        .drawBackdrop(
          backdrop = sceneBackdrop,
          shape = { Capsule() },
          effects = {
            liquidGlassEffects(
              settings,
              blurRadius = 10.dp.toPx(),
              refractionHeight = 8.dp.toPx(),
              refractionAmount = 10.dp.toPx(),
              vibrant = true,
              refractionEnabled = !reducedMotion && settings.allowRefraction,
            )
          },
          highlight = {
            settings.highlight(Highlight.Ambient.copy(alpha = if (reducedMotion) 0.14f else 0.28f))
          },
          shadow = {
            Shadow(radius = 4.dp, color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.20f))
          },
          innerShadow = {
            InnerShadow(radius = 1.5.dp, color = Color.White.copy(alpha = if (isLight) 0.26f else 0.12f))
          },
          onDrawSurface = { drawCapsuleTint(settings.surfaceColor(barFill)) },
        ).border(0.85.dp, neutralRim, shape)
    } else if (glassActive) {
      Modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else 4.dp, color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.20f))
        .clip(shape)
        .background(barFill)
        .border(0.85.dp, neutralRim, shape)
    } else {
      Modifier
        .outsideShadow(shape, radius = if (lowEnd) 0.dp else 4.dp, color = Color.Black.copy(alpha = if (isLight) 0.08f else 0.20f))
        .clip(shape)
        .background(barFill.copy(alpha = 1f))
        .border(BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)), shape)
    }

  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Box(modifier = surfaceModifier, content = content)
  }
}
