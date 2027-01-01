/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * One spacing grid for every page, matched to the reference boards: 14dp page edge,
 * 12dp between cards/sections on a page, 16dp card interior, 8dp inside rows/chips.
 * Pages must take their margins from here (or SettingsLayout, which mirrors these
 * values) instead of inventing per-screen padding, so opening any page lands on the
 * same vertical grid.
 */
@Immutable
data class Spacing(
  val extraSmall: Dp = 4.dp,
  val smaller: Dp = 8.dp,
  val small: Dp = 12.dp,
  val medium: Dp = 16.dp,
  val large: Dp = 24.dp,
  val larger: Dp = 32.dp,
  val extraLarge: Dp = 48.dp,
  val largest: Dp = 64.dp,
  /** Page edge margin (boards sit ~14dp from the screen edge). */
  val pageMargin: Dp = 14.dp,
  /** Gap between stacked cards / sections on a page. */
  val pageGap: Dp = 12.dp,
  /** Interior padding of a page card. */
  val cardPadding: Dp = 16.dp,
  /** Bottom clearance so the last card never hides behind the floating nav. */
  val pageBottom: Dp = 32.dp,
)

@Suppress("CompositionLocalAllowlist")
val LocalSpacing = compositionLocalOf { Spacing() }

val MaterialTheme.spacing
  @Composable
  @ReadOnlyComposable
  get() = LocalSpacing.current
