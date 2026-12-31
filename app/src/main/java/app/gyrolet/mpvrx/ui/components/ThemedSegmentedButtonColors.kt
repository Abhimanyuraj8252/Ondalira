/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive

/**
 * Clean reference-matched colors for [androidx.compose.material3.SegmentedButton].
 * Active segment uses a crisp solid accent fill (matching approved File Browser,
 * Music, Network, Subtitle and System boards); inactive segments remain transparent.
 */
@Composable
fun themedSegmentedButtonColors(
  activeContainerAlpha: Float = 1f,
  borderAlpha: Float = 0.50f,
): SegmentedButtonColors {
  val colorScheme = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  return SegmentedButtonDefaults.colors(
    activeContainerColor = colorScheme.primary.copy(alpha = if (glass) 0.88f else activeContainerAlpha.coerceAtLeast(0.9f)),
    activeContentColor = colorScheme.onPrimary,
    activeBorderColor = colorScheme.primary.copy(alpha = 0.55f),
    inactiveContainerColor = if (glass) colorScheme.surfaceContainer.copy(alpha = 0.45f) else colorScheme.surfaceContainer,
    inactiveContentColor = colorScheme.onSurfaceVariant,
    inactiveBorderColor = colorScheme.outlineVariant.copy(alpha = borderAlpha),
  )
}
