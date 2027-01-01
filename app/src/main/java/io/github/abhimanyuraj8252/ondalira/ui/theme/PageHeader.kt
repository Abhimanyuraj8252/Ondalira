// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/** Clean subtle bottom hairline for opaque, gray, glass and wallpaper-backed page headers. */
@Composable
internal fun Modifier.ondaliraHeader(): Modifier {
  val palette = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val wallpaper = LocalAppWallpaperActive.current
  val dividerColor =
    if (wallpaper && !glass) {
      palette.onSurface.copy(alpha = 0.08f)
    } else {
      OndaliraSurface.dividerColor(glass = glass)
    }
  if (!glass) {
    return drawWithCache {
      val thickness = 1.dp.toPx()
      onDrawWithContent {
        drawContent()
        drawRect(dividerColor, Offset(0f, size.height - thickness), Size(size.width, thickness))
      }
    }
  }
  // Glass header: translucent bar fill over the backdrop, specular top edge and a
  // brighter refraction line at the bottom so the bar reads as a floating pane.
  val light = palette.background.luminance() >= 0.5f
  val fill = OndaliraSurface.barColor(glass = true)
  return drawWithCache {
    val thickness = 1.dp.toPx()
    val sheen =
      Brush.verticalGradient(
        0f to Color.White.copy(alpha = if (light) 0.30f else 0.18f),
        0.45f to Color.Transparent,
        1f to Color.White.copy(alpha = if (light) 0.10f else 0.07f),
      )
    onDrawWithContent {
      drawRect(fill)
      drawContent()
      drawRect(sheen)
      drawRect(
        Color.White.copy(alpha = if (light) 0.55f else 0.28f),
        Offset(0f, size.height - thickness),
        Size(size.width, thickness),
      )
    }
  }
}
