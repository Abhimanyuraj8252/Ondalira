// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp

/** Static satin folds behind the entire window. Geometry is rebuilt only on size/theme changes. */
internal fun Modifier.opticalBackdrop(
  canvas: Color,
  accent: Color,
  light: Boolean,
): Modifier =
  drawWithCache {
    val w = size.width
    val h = size.height
    // Satin folds stay inside the solid canvas' own hue family and at low
    // contrast: glass must read as the same page with an optical material, not
    // as a different wallpaper design. Translucent panels still pick up the
    // light/shade movement, just without redrawing the whole screen.
    val pearl = lerp(canvas, Color.White, if (light) 0.55f else 0.16f)
    val shade = lerp(canvas, if (light) Color(0xFF8A7A63) else Color.Black, if (light) 0.22f else 0.28f)
    val tint = lerp(canvas, accent, if (light) 0.08f else 0.10f)
    val ground =
      Brush.linearGradient(
        listOf(pearl, tint, shade, pearl, canvas),
        start = Offset(w * 0.2f, 0f),
        end = Offset(w, h),
      )
    val fold =
      Path().apply {
        moveTo(-w * 0.1f, h * 0.72f)
        cubicTo(w * 0.54f, h * 0.59f, w * 0.14f, h * 0.25f, w * 1.1f, h * 0.08f)
        lineTo(w * 1.1f, h)
        lineTo(-w * 0.1f, h)
        close()
      }
    val fabric =
      Brush.linearGradient(
        listOf(pearl, canvas, tint, shade, pearl),
        start = Offset(0f, h * 0.42f),
        end = Offset(w, h * 0.92f),
      )
    // Second, counter-flowing fold across the top third: one fold left the upper
    // half of the screen flat, so glass panels there had nothing to refract and
    // read as solid. Both folds are static paths in the cached draw.
    val foldTop =
      Path().apply {
        moveTo(-w * 0.1f, h * 0.30f)
        cubicTo(w * 0.42f, h * 0.44f, w * 0.72f, h * 0.10f, w * 1.1f, h * 0.22f)
        lineTo(w * 1.1f, -h * 0.05f)
        lineTo(-w * 0.1f, -h * 0.05f)
        close()
      }
    val fabricTop =
      Brush.linearGradient(
        listOf(shade, tint, pearl, canvas),
        start = Offset(0f, 0f),
        end = Offset(w, h * 0.38f),
      )
    val edge = Stroke(width = density)
    // Two soft accent glows (static radial gradients, cached with the folds) so
    // glass panels pick up colour variation instead of a flat wash.
    val glowTop =
      Brush.radialGradient(
        listOf(accent.copy(alpha = if (light) 0.08f else 0.12f), Color.Transparent),
        center = Offset(w * 0.85f, h * 0.10f),
        radius = w * 0.85f,
      )
    val glowBottom =
      Brush.radialGradient(
        listOf(pearl.copy(alpha = if (light) 0.18f else 0.14f), Color.Transparent),
        center = Offset(w * 0.08f, h * 0.88f),
        radius = w * 0.95f,
      )
    onDrawBehind {
      drawRect(ground)
      drawRect(glowTop)
      drawPath(foldTop, fabricTop)
      drawPath(fold, fabric)
      drawRect(glowBottom)
      // Fold crest highlights: soft, not the hard 0.40-alpha line that cut
      // across panels like a scratch.
      drawPath(foldTop, Color.White.copy(alpha = if (light) 0.14f else 0.10f), style = edge)
      drawPath(fold, Color.White.copy(alpha = if (light) 0.15f else 0.11f), style = edge)
    }
  }
