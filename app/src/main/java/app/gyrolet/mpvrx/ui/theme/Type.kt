/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.gyrolet.mpvrx.R
import java.util.Locale

val SystemTypography = Typography().withExpressiveEmphasis()

private const val GOOGLE_SANS_ROUNDED_AXIS = 8f

@OptIn(ExperimentalTextApi::class)
val GoogleSansRounded =
  FontFamily(
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Thin,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Thin.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.ExtraLight,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.ExtraLight.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Light,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Light.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Normal,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Normal.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Medium,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Medium.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.SemiBold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.SemiBold.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Bold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Bold.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.ExtraBold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.ExtraBold.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Black,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Black.weight),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
  )

/**
 * Display cut of the bundled Google Sans Flex variable font.
 *
 * The wider, lightly slanted axis mix gives app headings and hero copy a recognizable expressive
 * voice; body text keeps [GoogleSansRounded] for readability and predictable fallback. Multiple
 * weight instances keep the variable axes intentional instead of relying on synthetic bolding.
 */
@OptIn(ExperimentalTextApi::class)
val GoogleSansExpressiveDisplay =
  FontFamily(
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Medium,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Medium.weight),
          FontVariation.width(100f),
          FontVariation.slant(0f),
          FontVariation.Setting("GRAD", 0f),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.SemiBold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.SemiBold.weight),
          FontVariation.width(100f),
          FontVariation.slant(0f),
          FontVariation.Setting("GRAD", 0f),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Bold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Bold.weight),
          FontVariation.width(100f),
          FontVariation.slant(0f),
          FontVariation.Setting("GRAD", 12f),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.ExtraBold,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.ExtraBold.weight),
          FontVariation.width(100f),
          FontVariation.slant(0f),
          FontVariation.Setting("GRAD", 18f),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
    Font(
      resId = R.font.gflex_variable,
      weight = FontWeight.Black,
      variationSettings =
        FontVariation.Settings(
          FontVariation.weight(FontWeight.Black.weight),
          FontVariation.width(100f),
          FontVariation.slant(0f),
          FontVariation.Setting("GRAD", 24f),
          FontVariation.Setting("ROND", GOOGLE_SANS_ROUNDED_AXIS),
        ),
    ),
  )

fun typographyWithFontFamily(
  fontFamily: FontFamily,
  displayFontFamily: FontFamily = fontFamily,
): Typography =
  SystemTypography.run {
    copy(
      displayLarge =
        displayLarge.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.sp,
        ),
      displayMedium =
        displayMedium.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = 0.sp,
        ),
      displaySmall =
        displaySmall.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.sp,
        ),
      headlineLarge =
        headlineLarge.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.Bold,
          letterSpacing = 0.sp,
        ),
      headlineMedium =
        headlineMedium.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.sp,
        ),
      headlineSmall =
        headlineSmall.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 0.sp,
        ),
      titleLarge =
        titleLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 20.sp,
          lineHeight = 26.sp,
          letterSpacing = (-0.2).sp,
        ),
      titleMedium =
        titleMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 15.5.sp,
          lineHeight = 21.sp,
          letterSpacing = (-0.1).sp,
        ),
      titleSmall =
        titleSmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 14.sp,
          lineHeight = 19.sp,
          letterSpacing = 0.sp,
        ),
      bodyLarge =
        bodyLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Normal,
          fontSize = 15.sp,
          lineHeight = 22.sp,
          letterSpacing = 0.05.sp,
        ),
      bodyMedium =
        bodyMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Normal,
          fontSize = 13.5.sp,
          lineHeight = 19.sp,
          letterSpacing = 0.1.sp,
        ),
      bodySmall =
        bodySmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Normal,
          fontSize = 12.sp,
          lineHeight = 16.5.sp,
          letterSpacing = 0.15.sp,
        ),
      labelLarge =
        labelLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.sp,
          lineHeight = 18.sp,
          letterSpacing = 0.15.sp,
        ),
      labelMedium =
        labelMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 11.5.sp,
          lineHeight = 15.sp,
          letterSpacing = 0.35.sp,
        ),
      labelSmall =
        labelSmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 10.5.sp,
          lineHeight = 14.sp,
          letterSpacing = 0.3.sp,
        ),
    ).withExpressiveEmphasis()
  }

// Use PixelPlayer's rounded Google Sans Flex typography app-wide by default.
val AppTypography = typographyWithFontFamily(GoogleSansRounded, GoogleSansExpressiveDisplay)

val LocalAppFontFamily = staticCompositionLocalOf { GoogleSansRounded }

@Composable
fun fontFamilyForText(text: String): FontFamily {
  val current = LocalAppFontFamily.current
  // An explicitly downloaded family (#1210) is used as-is for every script: platform glyph
  // fallback covers glyphs it lacks, whereas forcing the system font for the whole string
  // would discard the user's chosen font for exactly the text it was picked for. The
  // built-in rounded font and the system font keep the whole-string fallback below.
  if (current != FontFamily.SansSerif && current != GoogleSansRounded) return current
  return if (text.requiresSystemFontFallback()) FontFamily.SansSerif else current
}

@Composable
fun expressiveDisplayFontForText(text: String): FontFamily {
  val fontFamily = fontFamilyForText(text)
  return if (fontFamily == GoogleSansRounded) GoogleSansExpressiveDisplay else fontFamily
}

fun localeRequiresSystemFont(locale: Locale): Boolean = locale.getDisplayName(locale).requiresSystemFontFallback()

private fun String.requiresSystemFontFallback(): Boolean {
  var index = 0
  while (index < length) {
    val codePoint = Character.codePointAt(this, index)
    when (Character.UnicodeScript.of(codePoint)) {
      Character.UnicodeScript.LATIN,
      Character.UnicodeScript.COMMON,
      Character.UnicodeScript.INHERITED,
      -> Unit
      else -> return true
    }
    index += Character.charCount(codePoint)
  }
  return false
}

// ═══════════════════════════════════════════════════════════
// Material 3 Expressive Typography Extensions
// Bumps font weights one step heavier for expressive emphasis
// ═══════════════════════════════════════════════════════════

@Immutable
data class EmphasizedTypography(
  val displayLarge: TextStyle,
  val displayMedium: TextStyle,
  val displaySmall: TextStyle,
  val headlineLarge: TextStyle,
  val headlineMedium: TextStyle,
  val headlineSmall: TextStyle,
  val titleLarge: TextStyle,
  val titleMedium: TextStyle,
  val titleSmall: TextStyle,
  val bodyLarge: TextStyle,
  val bodyMedium: TextStyle,
  val bodySmall: TextStyle,
  val labelLarge: TextStyle,
  val labelMedium: TextStyle,
  val labelSmall: TextStyle,
)

/** Keep native Material components and app headings on the same selected font and type scale. */
private fun Typography.withExpressiveEmphasis(): Typography =
  copy(
    displayLargeEmphasized = displayLarge.copy(fontWeight = FontWeight.Black),
    displayMediumEmphasized = displayMedium.copy(fontWeight = FontWeight.Black),
    displaySmallEmphasized = displaySmall.copy(fontWeight = FontWeight.ExtraBold),
    headlineLargeEmphasized = headlineLarge.copy(fontWeight = FontWeight.ExtraBold),
    headlineMediumEmphasized = headlineMedium.copy(fontWeight = FontWeight.ExtraBold),
    headlineSmallEmphasized = headlineSmall.copy(fontWeight = FontWeight.Bold),
    titleLargeEmphasized = titleLarge.copy(fontWeight = FontWeight.Bold),
    titleMediumEmphasized = titleMedium.copy(fontWeight = FontWeight.Bold),
    titleSmallEmphasized = titleSmall.copy(fontWeight = FontWeight.Bold),
    bodyLargeEmphasized = bodyLarge.copy(fontWeight = FontWeight.Medium),
    bodyMediumEmphasized = bodyMedium.copy(fontWeight = FontWeight.Medium),
    bodySmallEmphasized = bodySmall.copy(fontWeight = FontWeight.Medium),
    labelLargeEmphasized = labelLarge.copy(fontWeight = FontWeight.Bold),
    labelMediumEmphasized = labelMedium.copy(fontWeight = FontWeight.Bold),
    labelSmallEmphasized = labelSmall.copy(fontWeight = FontWeight.Bold),
  )

fun emphasizedTypography(typography: Typography): EmphasizedTypography =
  EmphasizedTypography(
    displayLarge = typography.displayLargeEmphasized,
    displayMedium = typography.displayMediumEmphasized,
    displaySmall = typography.displaySmallEmphasized,
    headlineLarge = typography.headlineLargeEmphasized,
    headlineMedium = typography.headlineMediumEmphasized,
    headlineSmall = typography.headlineSmallEmphasized,
    titleLarge = typography.titleLargeEmphasized,
    titleMedium = typography.titleMediumEmphasized,
    titleSmall = typography.titleSmallEmphasized,
    bodyLarge = typography.bodyLargeEmphasized,
    bodyMedium = typography.bodyMediumEmphasized,
    bodySmall = typography.bodySmallEmphasized,
    labelLarge = typography.labelLargeEmphasized,
    labelMedium = typography.labelMediumEmphasized,
    labelSmall = typography.labelSmallEmphasized,
  )

val AppEmphasizedTypography = emphasizedTypography(AppTypography)

val LocalEmphasizedTypography = staticCompositionLocalOf { AppEmphasizedTypography }
