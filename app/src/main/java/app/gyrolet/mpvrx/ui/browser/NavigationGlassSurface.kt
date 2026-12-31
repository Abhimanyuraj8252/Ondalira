package app.gyrolet.mpvrx.ui.browser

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
import app.gyrolet.mpvrx.ui.liquidglass.connectedGlassRim
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive
import app.gyrolet.mpvrx.ui.theme.ondaliraSoftGlassLightFill
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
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
    Brush.verticalGradient(
      listOf(
        Color.White.copy(alpha = if (isLight) 0.76f else 0.24f),
        Color.White.copy(alpha = if (isLight) 0.26f else 0.06f),
      ),
    )

  if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || lowEnd || reducedMotion) {
    Box(
      modifier
        .clip(shape)
        .background(if (isLight) ondaliraSoftGlassLightFill else surfaceColor.copy(alpha = 0.78f))
        .border(0.85.dp, neutralRim, shape),
    )
    return
  }

  val blurStyle =
    remember(surfaceColor) {
      HazeBlurStyle {
        blurRadius(16.dp)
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
  if (shape == CircleShape &&
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
    backdrop != null &&
    glowStrength > 0f
  ) {
    RefractedNavigationGlass(surfaceColor, glowStrength, modifier, backing)
  } else {
    Box(
      modifier
        .clip(shape)
        .then(backing)
        .background(surfaceColor.copy(alpha = if (backdrop != null) 0.56f else 0.80f))
        .navigationGlassRim(glowStrength * 0.65f, shape, connectionProgress),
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
    half3 surface = mix(backdrop.eval(position).rgb, surfaceTint, 0.58);
    if (depth >= 12.0 || glowStrength <= 0.0) return half4(surface * coverage, coverage);

    float rim = exp(-0.12 * depth - 0.04 * depth * depth);
    float upperLight = 0.24 + 0.76 * pow(max(-normal.y, 0.0), 0.7);
    float bend = pow(rim, 0.35);
    half3 refracted = sampleLight(position - normal * density * 14.0 * bend, tangent);
    half3 color = mix(surface, refracted, 0.14 * rim * glowStrength);
    float highlight = exp(-pow((depth - 0.45) / 0.55, 2.0));
    float highlightLight = 0.18 + 0.82 * sqrt(max((1.0 - normal.y) * 0.5, 0.0));
    color += half3(0.28, 0.29, 0.30) * highlight * highlightLight * glowStrength * upperLight;
    return half4(clamp(color, 0.0, 1.0) * coverage, coverage);
}
"""
