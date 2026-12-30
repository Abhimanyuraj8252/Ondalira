/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.ui.graphics.Color

val controlColor = Color(0xFFFFFFFF)

// Ondalira approved palette tokens — clean Material-inspired neutral slates & restrained accents.
val ondaliraTealLight = Color(0xFF0E7C86)
val ondaliraTealDark = Color(0xFF52CFD2)
val ondaliraCoralLight = Color(0xFFE0624D)
val ondaliraCoralDark = Color(0xFFF28574)
val ondaliraBlueLight = Color(0xFF1565C0)
val ondaliraBlueDark = Color(0xFF6BA6F8)
val ondaliraMintDark = Color(0xFF8CD9A0)

// Neutral opaque canvas surfaces (Normal mode — zero blur/glass).
val ondaliraLightCanvas = Color(0xFFFAF5F0)
val ondaliraLightSurface = Color(0xFFFFFFFF)
val ondaliraLightSurfaceHigh = Color(0xFFF1EAE2)
val ondaliraLightSurfaceHighest = Color(0xFFE8DFD5)
val ondaliraLightOutline = Color(0xFFE0D6CB)
val ondaliraLightInk = Color(0xFF16222B)
val ondaliraLightInkMuted = Color(0xFF5C6C78)

val ondaliraDarkCanvas = Color(0xFF0E1A22)
val ondaliraDarkSurface = Color(0xFF162530)
val ondaliraDarkSurfaceHigh = Color(0xFF1E303D)
val ondaliraDarkSurfaceHighest = Color(0xFF263B4A)
val ondaliraDarkOutline = Color(0xFF2A404F)
val ondaliraDarkInk = Color(0xFFF0F5F8)
val ondaliraDarkInkMuted = Color(0xFF9BB0BD)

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

// Semantic soft glass tints (used ONLY when Soft Optical Liquid Glass is active).
val ondaliraSoftGlassLightFill = Color(0x9EFFFFFF)
val ondaliraSoftGlassDarkFill = Color(0x9414232E)
val ondaliraSoftGlassGrayFill = Color(0x942C343A)
val ondaliraSoftGlassLightRim = Color(0xB8FFFFFF)
val ondaliraSoftGlassDarkRim = Color(0x2EFFFFFF)
