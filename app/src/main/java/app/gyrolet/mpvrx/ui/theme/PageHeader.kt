// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.dp

/** Clean subtle bottom hairline for opaque, gray, glass and wallpaper-backed page headers. */
@Composable
internal fun Modifier.ondaliraHeader(): Modifier {
  val palette = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val wallpaper = LocalAppWallpaperActive.current
  val dividerColor =
    if (glass || wallpaper) {
      palette.onSurface.copy(alpha = 0.08f)
    } else {
      palette.outlineVariant.copy(alpha = 0.55f)
    }
  return drawWithCache {
    val thickness = 1.dp.toPx()
    onDrawWithContent {
      drawContent()
      drawRect(dividerColor, Offset(0f, size.height - thickness), Size(size.width, thickness))
    }
  }
}
