// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** Shared edge and tonal wash for opaque, glass and wallpaper-backed page headers.
 * Draw in the existing bounds so toolbar insets and touch targets remain unchanged.
 */
@Composable
internal fun Modifier.ondaliraHeader(): Modifier {
  val palette = MaterialTheme.colorScheme
  val wallpaper = LocalAppWallpaperActive.current
  return drawWithCache {
    val inset = 18.dp.toPx()
    val width = (size.width - inset * 2).coerceAtLeast(0f)
    val thickness = 2.dp.toPx()
    val start = if (layoutDirection == LayoutDirection.Ltr) 0f else size.width
    val end = size.width - start
    val wash = Brush.horizontalGradient(
      listOf(palette.primary.copy(alpha = if (wallpaper) 0.035f else 0.075f), palette.tertiary.copy(alpha = 0.01f)),
      startX = start, endX = end,
    )
    val edge = Brush.horizontalGradient(
      0f to palette.primary, 0.22f to palette.tertiary.copy(alpha = 0.7f),
      1f to palette.outlineVariant.copy(alpha = 0.1f), startX = start, endX = end,
    )
    onDrawWithContent {
      drawContent()
      drawRect(wash)
      drawRect(edge, Offset(inset, size.height - thickness), Size(width, thickness))
    }
  }
}
