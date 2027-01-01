// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Shared defaults for screens that do not supply a media-specific surface. */
object OndaliraControls {
  @Composable
  fun pageColor(): Color =
    if (LocalSoftGlassActive.current && LocalAppWallpaperActive.current) {
      Color.Transparent
    } else {
      MaterialTheme.colorScheme.background
    }

  @Composable
  fun filterColors() =
    FilterChipDefaults.filterChipColors(
      containerColor = OndaliraSurface.actionChipColor(),
      labelColor = MaterialTheme.colorScheme.onSurface,
      iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
      selectedContainerColor = MaterialTheme.colorScheme.primary,
      selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
      selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
      selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
    )

  @Composable
  fun tab(selected: Boolean): Modifier {
    val shape = MaterialTheme.shapes.medium
    return Modifier
      .padding(horizontal = 3.dp, vertical = 4.dp)
      .clip(shape)
      .background(if (selected) MaterialTheme.colorScheme.primary else OndaliraSurface.actionChipColor())
  }
}
