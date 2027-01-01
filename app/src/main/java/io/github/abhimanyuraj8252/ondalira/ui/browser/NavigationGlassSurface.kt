/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.connectedGlassRim
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.HazeColorEffect
import dev.chrisbanes.haze.blur.hazeBlur

@Composable
internal fun NavigationGlassSurface(
  backdrop: HazeState?,
  surfaceColor: Color,
  glowStrength: Float,
  modifier: Modifier = Modifier,
  shape: Shape = CircleShape,
  connectionProgress: Float = 0f,
) {
  val glassActive = LocalSoftGlassActive.current
  val lowEnd = rememberLowEndDevice()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val isLight = MaterialTheme.colorScheme.background.luminance() >= 0.5f

  // Normal mode: genuinely opaque solid pill with clean subtle hairline. Zero blur/sheen.
  if (!glassActive) {
    Box(
      modifier
        .clip(shape)
        .background(surfaceColor.copy(alpha = 1f))
        .border(BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)), shape),
    )
    return
  }

  val neutralRim =
    remember(isLight) {
      Brush.verticalGradient(
        listOf(
          Color.White.copy(alpha = if (isLight) 0.88f else 0.68f),
          Color.White.copy(alpha = if (isLight) 0.34f else 0.22f),
          Color.White.copy(alpha = if (isLight) 0.52f else 0.40f),
        ),
      )
    }

  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || lowEnd || reducedMotion) {
    Box(
      modifier
        .clip(shape)
        .background(surfaceColor.copy(alpha = 0.74f))
        .ondaliraGlassSheen(shape)
        .border(0.85.dp, neutralRim, shape),
    )
    return
  }

  val blurStyle =
    remember(surfaceColor) {
      HazeBlurStyle {
        // 10dp frosts the same as 12dp behind a pill this size; the smaller
        // radius is cheaper on every scroll frame the bar floats over.
        blurRadius(14.dp)
        backgroundColor(surfaceColor)
        colorEffects(listOf(HazeColorEffect.tint(Color.Transparent)))
        noiseFactor(0f)
      }
    }
  val backing =
    if (backdrop != null) {
      Modifier.hazeBlur(input = HazeInput.Sources(backdrop), style = blurStyle)
    } else {
      Modifier
    }
  // The refraction shader is a second full-pill sampling pass on top of the Haze
  // blur; constrained devices keep blur + sheen + rim (the optical read) and skip
  // the shader so scrolling under the bar stays smooth.
  val constrained =
    remember { io.github.abhimanyuraj8252.ondalira.utils.device.DevicePerformance.isConstrained }
  if (shape == CircleShape &&
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    backdrop != null &&
    glowStrength > 0f &&
    !constrained
  ) {
    RefractedNavigationGlass(surfaceColor, glowStrength, modifier, backing)
  } else {
    Box(
      modifier
        .clip(shape)
        .then(backing)
        .background(surfaceColor.copy(alpha = if (backdrop != null) 0.46f else 0.62f))
        .ondaliraGlassSheen(shape)
        .navigationGlassRim(glowStrength * 0.95f, shape, connectionProgress),
    )
  }
}

internal fun Modifier.navigationGlassRim(
  strength: Float = 1f,
  shape: Shape = CircleShape,
  connectionProgress: Float = 0f,
): Modifier = connectedGlassRim(shape, joinedAtTop = true, strength = strength, connectionProgress = connectionProgress)

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun RefractedNavigationGlass(
  surfaceColor: Color,
  glowStrength: Float,
  modifier: Modifier,
  backing: Modifier,
) {
  val shader = remember { RuntimeShader(NAVIGATION_GLASS_SHADER) }
  Box(
    modifier
      .layout { measurable, constraints ->
        val outset = 18.dp.roundToPx()
        val placeable = measurable.measure(constraints.offset(outset * 2, outset * 2))
        layout(placeable.width - outset * 2, placeable.height - outset * 2) {
          placeable.place(-outset, -outset)
        }
      }.graphicsLayer {
        shader.setFloatUniform("resolution", size.width, size.height)
        shader.setFloatUniform("density", density)
        shader.setFloatUniform("outset", 18.dp.roundToPx().toFloat())
        shader.setFloatUniform("glowStrength", glowStrength.coerceIn(0f, 1f))
        shader.setFloatUniform("surfaceTint", surfaceColor.red, surfaceColor.green, surfaceColor.blue)
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop").asComposeRenderEffect()
      }.then(backing),
  )
}

// Soft Optical Liquid Glass shader: restrained neutral refraction and white specular edge (no neon prism tint).
private const val NAVIGATION_GLASS_SHADER = """
uniform shader backdrop;
uniform float2 resolution;
uniform float density;
uniform float outset;
uniform float glowStrength;
uniform float3 surfaceTint;

half3 sampleLight(float2 position, float2 tangent) {
    float2 spread = tangent * density * 8.0;
    return backdrop.eval(position).rgb * 0.5
        + backdrop.eval(position - spread).rgb * 0.25
        + backdrop.eval(position + spread).rgb * 0.25;
}

half4 main(float2 position) {
    float2 halfSize = resolution * 0.5 - outset;
    float radius = halfSize.y;
    float2 local = position - resolution * 0.5;
    float2 capsule = float2(max(abs(local.x) - halfSize.x + radius, 0.0), local.y);
    float distanceToCenter = length(capsule);
    float distanceToEdge = distanceToCenter - radius;
    float coverage = 1.0 - smoothstep(-0.5, 0.5, distanceToEdge);
    if (coverage <= 0.0) return half4(0.0);

    float2 normal = float2(capsule.x * sign(local.x), capsule.y) / max(distanceToCenter, 0.001);
    float2 tangent = float2(-normal.y, normal.x);
    float depth = max(-distanceToEdge, 0.0) / density;
    half3 surface = mix(backdrop.eval(position).rgb, surfaceTint, 0.56);
    if (depth >= 16.0 || glowStrength <= 0.0) return half4(surface * coverage, coverage);

    float rim = exp(-0.09 * depth - 0.028 * depth * depth);
    float upperLight = 0.24 + 0.76 * pow(max(-normal.y, 0.0), 0.7);
    float bend = pow(rim, 0.35);
    half3 refracted = sampleLight(position - normal * density * 18.0 * bend, tangent);
    half3 color = mix(surface, refracted, 0.30 * rim * glowStrength);
    float highlight = exp(-pow((depth - 0.45) / 0.55, 2.0));
    float highlightLight = 0.18 + 0.82 * sqrt(max((1.0 - normal.y) * 0.5, 0.0));
    color += half3(0.30, 0.31, 0.33) * highlight * highlightLight * glowStrength * upperLight;
    return half4(clamp(color, 0.0, 1.0) * coverage, coverage);
}
"""
