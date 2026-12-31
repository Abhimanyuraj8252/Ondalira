/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

val controlColor = Color(0xFFFFFFFF)

// Ondalira approved palette tokens — clean Material-inspired neutral slates & restrained accents.
val ondaliraTealLight = Color(0xFF1565C0) // reference blue (light)
val ondaliraTealDark = Color(0xFF4FD3E8) // reference cyan (dark)
val ondaliraCoralLight = Color(0xFFE26A52)
val ondaliraCoralDark = Color(0xFFF08A72)
val ondaliraBlueLight = ondaliraTealLight
val ondaliraBlueDark = ondaliraTealDark
val ondaliraMintDark = Color(0xFF8CD9A0)

// Neutral opaque canvas surfaces (Normal mode — zero blur/glass).
val ondaliraLightCanvas = Color(0xFFF6EFE3) // warm cream canvas
val ondaliraLightSurface = Color(0xFFFFFCF6)
val ondaliraLightSurfaceHigh = Color(0xFFF1E6D4)
val ondaliraLightSurfaceHighest = Color(0xFFE7D8BE)
val ondaliraLightOutline = Color(0xFFE0D0B8)
val ondaliraLightInk = Color(0xFF1C2833)
val ondaliraLightInkMuted = Color(0xFF71665A)

val ondaliraDarkCanvas = Color(0xFF07141D) // deep navy-teal canvas
val ondaliraDarkSurface = Color(0xFF0E2231)
val ondaliraDarkSurfaceHigh = Color(0xFF16303F)
val ondaliraDarkSurfaceHighest = Color(0xFF1F3F52)
val ondaliraDarkOutline = Color(0xFF2B4B5E)
val ondaliraDarkInk = Color(0xFFF2F7FB)
val ondaliraDarkInkMuted = Color(0xFFA5B7C5)

val ondaliraGrayCanvas = Color(0xFF23292E)
val ondaliraGraySurface = Color(0xFF2F373D)
val ondaliraGraySurfaceHigh = Color(0xFF394249)
val ondaliraGraySurfaceHighest = Color(0xFF434E56)
val ondaliraGrayOutline = Color(0xFF46515A)
val ondaliraGrayInk = Color(0xFFF0F3F5)
val ondaliraGrayInkMuted = Color(0xFFB3BEC6)

// Legacy named tokens kept for callers referencing Color.kt directly.
val ondaliraCyanDark = ondaliraTealDark
val ondaliraVioletDark = Color(0xFF9AAEC9)
val ondaliraGoldDark = Color(0xFFE4C08A)
val ondaliraObsidian = ondaliraDarkCanvas

val primaryLight = ondaliraTealLight
val secondaryLight = Color(0xFF4E6B7C)
val tertiaryLight = ondaliraCoralLight
val backgroundLight = ondaliraLightCanvas

val primaryDark = ondaliraTealDark
val secondaryDark = Color(0xFF9AB2C0)
val tertiaryDark = ondaliraCoralDark
val backgroundDark = ondaliraDarkCanvas

// AMOLED true black surfaces.
val backgroundPureBlack = Color(0xFF000000)
val surfacePureBlack = Color(0xFF000000)
val surfaceDimPureBlack = Color(0xFF000000)
val surfaceBrightPureBlack = Color(0xFF1A2229)
val surfaceContainerLowestPureBlack = Color(0xFF000000)
val surfaceContainerHighPureBlack = Color(0xFF12181D)
val surfaceContainerHighestPureBlack = Color(0xFF1C252C)

/**
 * Amber for rating stars and the fourth categorical accent (after
 * primary/secondary/tertiary) when it sits on app surfaces: bright amber is
 * unreadable on the light cream canvas, so light schemes get a deep amber
 * that clears 4.5:1 there, dark schemes keep the bright one.
 */
fun ColorScheme.accentAmber(): Color =
  if (background.luminance() >= 0.5f) Color(0xFF8A5700) else Color(0xFFFFB300)

/** Bright amber for rating/warning marks on black scrims over artwork, in any theme. */
val ondaliraRatingAmber = Color(0xFFFFC107)

// Semantic soft glass tints (used ONLY when Soft Optical Liquid Glass is active).
val ondaliraSoftGlassLightFill = Color(0xC4FFFFFF)
val ondaliraSoftGlassDarkFill = Color(0xA8122E40)
val ondaliraSoftGlassGrayFill = Color(0xA82D3A45)
val ondaliraSoftGlassLightRim = Color(0xD9FFFFFF)
val ondaliraSoftGlassDarkRim = Color(0x45FFFFFF)
