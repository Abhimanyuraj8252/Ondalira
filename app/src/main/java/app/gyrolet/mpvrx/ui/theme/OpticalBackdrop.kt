// SPDX-License-Identifier: AGPL-3.0-or-later

package app.gyrolet.mpvrx.ui.theme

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
    val pearl = lerp(canvas, Color.White, if (light) 0.92f else 0.32f)
    val shade = lerp(canvas, if (light) Color(0xFF697D94) else Color.Black, 0.44f)
    val tint = lerp(canvas, accent, if (light) 0.10f else 0.14f)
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
    val edge = Stroke(width = density)
    onDrawBehind {
      drawRect(ground)
      drawPath(fold, fabric)
      drawPath(fold, Color.White.copy(alpha = 0.24f), style = edge)
    }
  }
