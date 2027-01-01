/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.runtime.Composable

/**
 * Clean reference-matched colors for [androidx.compose.material3.SegmentedButton].
 * Active segment uses a crisp solid accent fill (matching approved File Browser,
 * Music, Network, Subtitle and System boards). Both segments are fully opaque even in
 * Liquid Glass: translucent segments let borders of the cards behind a sheet show
 * through as a stray horizontal line across the control (seen across A-Z/Z-A).
 */
@Composable
fun themedSegmentedButtonColors(
  borderAlpha: Float = 0.50f,
): SegmentedButtonColors {
  val colorScheme = MaterialTheme.colorScheme
  // Reference boards select in blue on the warm-cream canvas, cyan on navy/gray.
  val active = colorScheme.primary
  val onActive = colorScheme.onPrimary
  return SegmentedButtonDefaults.colors(
    activeContainerColor = active.copy(alpha = 1f),
    activeContentColor = onActive,
    activeBorderColor = active.copy(alpha = 0.55f),
    inactiveContainerColor = colorScheme.surfaceContainer.copy(alpha = 1f),
    inactiveContentColor = colorScheme.onSurfaceVariant,
    inactiveBorderColor = colorScheme.outlineVariant.copy(alpha = borderAlpha),
  )
}
