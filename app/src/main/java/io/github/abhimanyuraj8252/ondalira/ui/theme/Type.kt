/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.theme

import android.graphics.Typeface
import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.isUnspecified
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import java.util.Locale

private const val GOOGLE_SANS_ROUNDED_AXIS = 8f

/**
 * One cut of the bundled Google Sans Flex variable font. Every weight is a real
 * variation instance (never synthetic bold), so the extra-bold title / semi-bold
 * meta hierarchy holds in every cut. All cuts share the single bundled file —
 * extra font choices cost no APK size and work on every device, offline.
 */
@OptIn(ExperimentalTextApi::class)
private fun googleSansFlexCut(
  roundedAxis: Float,
  widthAxis: Float = 100f,
  gradeAxis: Float = 0f,
): FontFamily =
  FontFamily(
    listOf(
      FontWeight.Thin,
      FontWeight.ExtraLight,
      FontWeight.Light,
      FontWeight.Normal,
      FontWeight.Medium,
      FontWeight.SemiBold,
      FontWeight.Bold,
      FontWeight.ExtraBold,
      FontWeight.Black,
    ).map { weight ->
      Font(
        resId = R.font.gflex_variable,
        weight = weight,
        variationSettings =
          FontVariation.Settings(
            FontVariation.weight(weight.weight),
            FontVariation.width(widthAxis),
            FontVariation.Setting("GRAD", gradeAxis),
            FontVariation.Setting("ROND", roundedAxis),
          ),
      )
    },
  )

/** Default Ondalira voice: gently rounded terminals. */
val GoogleSansRounded = googleSansFlexCut(GOOGLE_SANS_ROUNDED_AXIS)

/** Fully rounded terminals — soft, friendly, still extra-bold where it counts. */
val GoogleSansSoft = googleSansFlexCut(roundedAxis = 100f)

/** Square terminals with a touch of grade — crisp, technical, premium. */
val GoogleSansSharp = googleSansFlexCut(roundedAxis = 0f, gradeAxis = 10f)

/** Narrow cut: long folder/video titles fit instead of truncating. */
val GoogleSansCondensed = googleSansFlexCut(GOOGLE_SANS_ROUNDED_AXIS, widthAxis = 72f)

/** Wide cut: poster-like titles; body scale is trimmed to compensate. */
val GoogleSansWide = googleSansFlexCut(GOOGLE_SANS_ROUNDED_AXIS, widthAxis = 122f)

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

/**
 * Reference-board type scale: compact and bold-led, like the owner's boards — page titles
 * ~20sp extra-bold, card titles 15-16sp bold, body 14sp medium, muted meta 12.5sp,
 * chips/labels 11.5-13.5sp semi-bold. One step down from the previous scale (21sp page
 * titles, 17sp card titles, 15sp regular body): on the phone that scale read oversized,
 * pushed one-line labels into truncation and made body copy look thin next to the bold
 * headings. Headings stay clearly heavier than body; body is medium, never regular-thin.
 */
fun typographyWithFontFamily(
  fontFamily: FontFamily,
  displayFontFamily: FontFamily = fontFamily,
  sizeScale: Float = 1f,
  tightTracking: Boolean = true,
): Typography =
  Typography().run {
    copy(
      displayLarge =
        displayLarge.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 42.sp,
          lineHeight = 48.sp,
          letterSpacing = (-0.4).sp,
          lineBreak = LineBreak.Heading,
        ),
      displayMedium =
        displayMedium.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 36.sp,
          lineHeight = 42.sp,
          letterSpacing = (-0.3).sp,
          lineBreak = LineBreak.Heading,
        ),
      displaySmall =
        displaySmall.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 30.sp,
          lineHeight = 36.sp,
          letterSpacing = (-0.2).sp,
          lineBreak = LineBreak.Heading,
        ),
      headlineLarge =
        headlineLarge.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 32.sp,
          lineHeight = 38.sp,
          letterSpacing = (-0.3).sp,
        ),
      headlineMedium =
        headlineMedium.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 27.sp,
          lineHeight = 33.sp,
          letterSpacing = (-0.2).sp,
        ),
      headlineSmall =
        headlineSmall.copy(
          fontFamily = displayFontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 23.sp,
          lineHeight = 29.sp,
          letterSpacing = (-0.15).sp,
        ),
      titleLarge =
        titleLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.ExtraBold,
          fontSize = 20.sp,
          lineHeight = 26.sp,
          letterSpacing = (-0.2).sp,
          lineBreak = LineBreak.Heading,
        ),
      titleMedium =
        titleMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 16.sp,
          lineHeight = 21.sp,
          letterSpacing = (-0.15).sp,
          lineBreak = LineBreak.Heading,
        ),
      titleSmall =
        titleSmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Bold,
          fontSize = 14.5.sp,
          lineHeight = 19.sp,
          letterSpacing = (-0.1).sp,
          lineBreak = LineBreak.Heading,
        ),
      bodyLarge =
        bodyLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 15.5.sp,
          lineHeight = 23.sp,
          letterSpacing = 0.sp,
          lineBreak = LineBreak.Paragraph,
        ),
      bodyMedium =
        bodyMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 14.sp,
          lineHeight = 21.sp,
          letterSpacing = 0.sp,
          lineBreak = LineBreak.Paragraph,
        ),
      bodySmall =
        bodySmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.Medium,
          fontSize = 13.sp,
          lineHeight = 18.5.sp,
          letterSpacing = 0.05.sp,
          lineBreak = LineBreak.Paragraph,
        ),
      labelLarge =
        labelLarge.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 13.5.sp,
          lineHeight = 17.sp,
          letterSpacing = 0.sp,
        ),
      labelMedium =
        labelMedium.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.5.sp,
          lineHeight = 16.5.sp,
          letterSpacing = 0.1.sp,
        ),
      labelSmall =
        labelSmall.copy(
          fontFamily = fontFamily,
          fontWeight = FontWeight.SemiBold,
          fontSize = 12.sp,
          lineHeight = 16.sp,
          letterSpacing = 0.1.sp,
        ),
    ).scaledForFont(sizeScale, tightTracking).withExpressiveEmphasis()
  }

/**
 * Per-family optical correction so the hierarchy stays premium in every font:
 * condensed/cursive cuts read small and scale up a touch, wide/mono read large
 * and scale down; mono and handwriting cuts must never get the negative title
 * tracking that suits the rounded sans. Sizes and line heights scale together
 * so line rhythm is unchanged.
 */
private fun Typography.scaledForFont(
  sizeScale: Float,
  tightTracking: Boolean,
): Typography {
  if (sizeScale == 1f && tightTracking) return this
  fun TextStyle.adjusted(): TextStyle =
    copy(
      fontSize = fontSize * sizeScale,
      lineHeight = lineHeight * sizeScale,
      letterSpacing =
        if (tightTracking || letterSpacing.value >= 0f) letterSpacing else 0.sp,
    )
  return copy(
    displayLarge = displayLarge.adjusted(),
    displayMedium = displayMedium.adjusted(),
    displaySmall = displaySmall.adjusted(),
    headlineLarge = headlineLarge.adjusted(),
    headlineMedium = headlineMedium.adjusted(),
    headlineSmall = headlineSmall.adjusted(),
    titleLarge = titleLarge.adjusted(),
    titleMedium = titleMedium.adjusted(),
    titleSmall = titleSmall.adjusted(),
    bodyLarge = bodyLarge.adjusted(),
    bodyMedium = bodyMedium.adjusted(),
    bodySmall = bodySmall.adjusted(),
    labelLarge = labelLarge.adjusted(),
    labelMedium = labelMedium.adjusted(),
    labelSmall = labelSmall.adjusted(),
  )
}

/** System-font / non-Latin-locale path: same premium scale and weights, system family only. */
val SystemTypography = typographyWithFontFamily(FontFamily.SansSerif)

// Use PixelPlayer's rounded Google Sans Flex typography app-wide by default.
val AppTypography = typographyWithFontFamily(GoogleSansRounded, GoogleSansExpressiveDisplay)

val LocalAppFontFamily = staticCompositionLocalOf { GoogleSansRounded }

/** Bundled cuts lack non-Latin glyphs, so they share the whole-string fallback. */
private val BundledFontFamilies =
  setOf(GoogleSansRounded, GoogleSansSoft, GoogleSansSharp, GoogleSansCondensed, GoogleSansWide)

// Android generic family, present on every device; resolved lazily so merely
// listing the choices never touches the platform typeface machinery.
private val CasualFontFamily: FontFamily by lazy {
  FontFamily(Typeface.create("casual", Typeface.NORMAL))
}

/**
 * Every app-font choice that works on every device with no download: cuts of
 * the bundled variable font plus Android's generic families (which each OEM
 * maps to its own face, with full script fallback). [Downloaded] is the
 * sentinel for a user-downloaded Google Font, resolved from its file by the
 * theme; it is never offered as a row of its own.
 */
enum class AppFontChoice(
  @StringRes val titleRes: Int,
  @StringRes val subtitleRes: Int,
  val sizeScale: Float = 1f,
  val tightTracking: Boolean = true,
) {
  Rounded(R.string.app_font_choice_rounded, R.string.app_font_choice_rounded_summary),
  Soft(R.string.app_font_choice_soft, R.string.app_font_choice_soft_summary),
  Sharp(R.string.app_font_choice_sharp, R.string.app_font_choice_sharp_summary),
  Condensed(
    R.string.app_font_choice_condensed,
    R.string.app_font_choice_condensed_summary,
    sizeScale = 1.03f,
  ),
  Wide(
    R.string.app_font_choice_wide,
    R.string.app_font_choice_wide_summary,
    sizeScale = 0.95f,
  ),
  System(
    R.string.pref_appearance_system_font_title,
    R.string.pref_appearance_system_font_summary,
  ),
  Serif(R.string.app_font_choice_serif, R.string.app_font_choice_serif_summary),
  Mono(
    R.string.app_font_choice_mono,
    R.string.app_font_choice_mono_summary,
    sizeScale = 0.95f,
    tightTracking = false,
  ),
  Casual(
    R.string.app_font_choice_casual,
    R.string.app_font_choice_casual_summary,
    tightTracking = false,
  ),
  Handwritten(
    R.string.app_font_choice_handwritten,
    R.string.app_font_choice_handwritten_summary,
    sizeScale = 1.06f,
    tightTracking = false,
  ),
  Downloaded(R.string.app_font_downloaded, R.string.app_font_downloaded),
  ;

  /** True for cuts of the bundled file (Latin-only, whole-string fallback). */
  val isBundled: Boolean
    get() = this in BundledChoices

  fun fontFamily(): FontFamily =
    when (this) {
      Rounded, Downloaded -> GoogleSansRounded
      Soft -> GoogleSansSoft
      Sharp -> GoogleSansSharp
      Condensed -> GoogleSansCondensed
      Wide -> GoogleSansWide
      System -> FontFamily.SansSerif
      Serif -> FontFamily.Serif
      Mono -> FontFamily.Monospace
      Casual -> CasualFontFamily
      Handwritten -> FontFamily.Cursive
    }

  /** Hero/display cut; only the default voice has a separate expressive cut. */
  fun displayFontFamily(): FontFamily =
    if (this == Rounded) GoogleSansExpressiveDisplay else fontFamily()

  companion object {
    private val BundledChoices = setOf(Rounded, Soft, Sharp, Condensed, Wide)

    /** Choices offered in Appearance, in display order (no [Downloaded]). */
    val selectable: List<AppFontChoice> = entries.filter { it != Downloaded }
  }
}

@Composable
fun fontFamilyForText(text: String): FontFamily {
  val current = LocalAppFontFamily.current
  // An explicitly downloaded family (#1210) is used as-is for every script: platform glyph
  // fallback covers glyphs it lacks, whereas forcing the system font for the whole string
  // would discard the user's chosen font for exactly the text it was picked for. The
  // built-in rounded font and the system font keep the whole-string fallback below.
  if (current !in BundledFontFamilies && current != FontFamily.SansSerif) return current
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
    headlineSmallEmphasized = headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
    titleLargeEmphasized = titleLarge.copy(fontWeight = FontWeight.ExtraBold),
    titleMediumEmphasized = titleMedium.copy(fontWeight = FontWeight.ExtraBold),
    titleSmallEmphasized = titleSmall.copy(fontWeight = FontWeight.ExtraBold),
    bodyLargeEmphasized = bodyLarge.copy(fontWeight = FontWeight.SemiBold),
    bodyMediumEmphasized = bodyMedium.copy(fontWeight = FontWeight.SemiBold),
    bodySmallEmphasized = bodySmall.copy(fontWeight = FontWeight.SemiBold),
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

/**
 * Paints display/headline/title styles (and their emphasized twins) with the
 * user's text-gradient [brush]. Body and label styles stay solid — long text
 * in a gradient is harder to read, and labels sit on filled chips/buttons
 * whose on-colors are already paired. A style brush paints over any explicit
 * Text color, so titles gradient everywhere without touching call sites;
 * OndaliraText styles derive from these and inherit it.
 */
fun Typography.withTextGradientBrush(brush: Brush): Typography =
  copy(
    displayLarge = displayLarge.copy(brush = brush),
    displayMedium = displayMedium.copy(brush = brush),
    displaySmall = displaySmall.copy(brush = brush),
    headlineLarge = headlineLarge.copy(brush = brush),
    headlineMedium = headlineMedium.copy(brush = brush),
    headlineSmall = headlineSmall.copy(brush = brush),
    titleLarge = titleLarge.copy(brush = brush),
    titleMedium = titleMedium.copy(brush = brush),
    titleSmall = titleSmall.copy(brush = brush),
    displayLargeEmphasized = displayLargeEmphasized.copy(brush = brush),
    displayMediumEmphasized = displayMediumEmphasized.copy(brush = brush),
    displaySmallEmphasized = displaySmallEmphasized.copy(brush = brush),
    headlineLargeEmphasized = headlineLargeEmphasized.copy(brush = brush),
    headlineMediumEmphasized = headlineMediumEmphasized.copy(brush = brush),
    headlineSmallEmphasized = headlineSmallEmphasized.copy(brush = brush),
    titleLargeEmphasized = titleLargeEmphasized.copy(brush = brush),
    titleMediumEmphasized = titleMediumEmphasized.copy(brush = brush),
    titleSmallEmphasized = titleSmallEmphasized.copy(brush = brush),
  )


// User text styling (weight + letter spacing)

/**
 * Whole-app text weight choice. It shifts every style's designed weight by
 * one step (body Medium→Normal/SemiBold, titles ExtraBold→Bold/Black), so
 * the heading/body hierarchy survives in every option instead of flattening
 * everything to one absolute weight. [Medium] is the designed default and
 * changes nothing.
 */
enum class AppTextWeight(
  @StringRes val titleRes: Int,
  val weightDelta: Int,
) {
  Regular(R.string.text_style_weight_regular, -100),
  Medium(R.string.text_style_weight_medium, 0),
  Bold(R.string.text_style_weight_bold, 100),
}

/** Whole-app letter-spacing choice, added to every style's designed tracking. */
enum class AppLetterSpacing(
  @StringRes val titleRes: Int,
  val deltaSp: Float,
) {
  Compact(R.string.text_style_spacing_compact, -0.25f),
  Default(R.string.text_style_spacing_default, 0f),
  Spacious(R.string.text_style_spacing_spacious, 0.35f),
}

/** The active styling deltas, for semantic tokens that set absolute values. */
data class TextStyleAdjustment(
  val weightDelta: Int = 0,
  val letterSpacingDeltaSp: Float = 0f,
) {
  val isDefault: Boolean get() = weightDelta == 0 && letterSpacingDeltaSp == 0f
}

val LocalTextStyleAdjustment = staticCompositionLocalOf { TextStyleAdjustment() }

internal fun TextStyle.withTextStyleAdjustment(adjustment: TextStyleAdjustment): TextStyle {
  if (adjustment.isDefault) return this
  val baseWeight = fontWeight ?: FontWeight.Normal
  return copy(
    fontWeight = FontWeight((baseWeight.weight + adjustment.weightDelta).coerceIn(100, 900)),
    letterSpacing =
      if (letterSpacing.isUnspecified) {
        adjustment.letterSpacingDeltaSp.sp
      } else {
        (letterSpacing.value + adjustment.letterSpacingDeltaSp).sp
      },
  )
}

/**
 * Applies the user's weight/spacing choice to every Material style,
 * emphasized twins included, so native components and app text move
 * together. OndaliraText tokens apply the same deltas via
 * [LocalTextStyleAdjustment] because they override weight/tracking with
 * absolute values.
 */
fun Typography.withTextStyling(adjustment: TextStyleAdjustment): Typography {
  if (adjustment.isDefault) return this
  fun TextStyle.adjusted() = withTextStyleAdjustment(adjustment)
  return copy(
    displayLarge = displayLarge.adjusted(),
    displayMedium = displayMedium.adjusted(),
    displaySmall = displaySmall.adjusted(),
    headlineLarge = headlineLarge.adjusted(),
    headlineMedium = headlineMedium.adjusted(),
    headlineSmall = headlineSmall.adjusted(),
    titleLarge = titleLarge.adjusted(),
    titleMedium = titleMedium.adjusted(),
    titleSmall = titleSmall.adjusted(),
    bodyLarge = bodyLarge.adjusted(),
    bodyMedium = bodyMedium.adjusted(),
    bodySmall = bodySmall.adjusted(),
    labelLarge = labelLarge.adjusted(),
    labelMedium = labelMedium.adjusted(),
    labelSmall = labelSmall.adjusted(),
    displayLargeEmphasized = displayLargeEmphasized.adjusted(),
    displayMediumEmphasized = displayMediumEmphasized.adjusted(),
    displaySmallEmphasized = displaySmallEmphasized.adjusted(),
    headlineLargeEmphasized = headlineLargeEmphasized.adjusted(),
    headlineMediumEmphasized = headlineMediumEmphasized.adjusted(),
    headlineSmallEmphasized = headlineSmallEmphasized.adjusted(),
    titleLargeEmphasized = titleLargeEmphasized.adjusted(),
    titleMediumEmphasized = titleMediumEmphasized.adjusted(),
    titleSmallEmphasized = titleSmallEmphasized.adjusted(),
    bodyLargeEmphasized = bodyLargeEmphasized.adjusted(),
    bodyMediumEmphasized = bodyMediumEmphasized.adjusted(),
    bodySmallEmphasized = bodySmallEmphasized.adjusted(),
    labelLargeEmphasized = labelLargeEmphasized.adjusted(),
    labelMediumEmphasized = labelMediumEmphasized.adjusted(),
    labelSmallEmphasized = labelSmallEmphasized.adjusted(),
  )
}

val AppEmphasizedTypography = emphasizedTypography(AppTypography)

val LocalEmphasizedTypography = staticCompositionLocalOf { AppEmphasizedTypography }

/**
 * Semantic text styles for cards, rows and section headers — the reference-board
 * hierarchy in one place so video, folder and music titles can never drift apart:
 * bold tight title in full ink, one muted metadata line under it, small semi-bold
 * chips. Accent color is reserved for state (playing/active) and eyebrows, never
 * for ordinary titles. Colors stay at the call site (onSurface / onSurfaceVariant,
 * both contrast-corrected by [withReadableTextColors] on every surface).
 */
object OndaliraText {
  /**
   * Every token below sets absolute weight/tracking, so the user's text
   * styling choice is re-applied here once (the typography styles they
   * derive from already carry it, but the absolute overrides would
   * otherwise discard it). Tokens therefore all declare letterSpacing
   * explicitly, even when it matches the base style.
   */
  @Composable
  private fun TextStyle.userStyled(): TextStyle =
    withTextStyleAdjustment(LocalTextStyleAdjustment.current)

  /**
   * List-row / grid card title: 16sp extra-bold, tight tracking. Plain Bold
   * read weak next to the reference boards' folder/video names on the phone,
   * so card titles carry the same extra-bold cut as page titles, one size down.
   */
  val cardTitle: TextStyle
    @Composable get() =
      MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 20.sp,
        letterSpacing = (-0.25).sp,
      ).userStyled()

  /** Compact grid-tile title where 16sp would truncate: 14.5sp extra-bold. */
  val cardTitleSmall: TextStyle
    @Composable get() =
      MaterialTheme.typography.titleSmall.copy(
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 18.5.sp,
        letterSpacing = (-0.15).sp,
      ).userStyled()

  /**
   * The single organized metadata line under a title; tabular figures for
   * counts/sizes. Semi-bold, not medium: at 12.5sp the medium cut turned
   * grey and ragged under the extra-bold title instead of reading as its
   * tidy second line (reference meta pills are small but crisp).
   */
  val cardMeta: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodySmall.copy(
        fontWeight = FontWeight.SemiBold,
        lineHeight = 17.sp,
        letterSpacing = 0.05.sp,
        fontFeatureSettings = "tnum",
      ).userStyled()

  /** Metadata pill/chip label: small, fully bold so it survives the pill fill. */
  val chipLabel: TextStyle
    @Composable get() =
      MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.05.sp,
        fontFeatureSettings = "tnum",
      ).userStyled()

  /** Section header beside the accent bar: 20sp extra-bold. */
  val sectionTitle: TextStyle
    @Composable get() =
      MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = (-0.25).sp,
      ).userStyled()

  /**
   * Settings/list row title: 15.5sp extra-bold. One token for the root
   * category rows and every inner preference row (switch/list/slider), so a
   * row title never alternates SemiBold/Bold between neighbouring rows.
   */
  val rowTitle: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodyLarge.copy(
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 20.sp,
        letterSpacing = (-0.15).sp,
      ).userStyled()

  /**
   * Row summary under [rowTitle]: 13sp medium with a full 18sp line. One step
   * up from bodySmall — long summaries at 12.5sp looked cramped and cheap
   * under the bold title; this stays clearly subordinate yet clean.
   */
  val rowSummary: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodySmall.copy(
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 19.sp,
        letterSpacing = 0.02.sp,
      ).userStyled()

  /** Category/section header inside a settings page: 16sp extra-bold. */
  val sectionHeader: TextStyle
    @Composable get() =
      MaterialTheme.typography.titleMedium.copy(
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 21.sp,
        letterSpacing = (-0.2).sp,
      ).userStyled()

  /** Page title in a settings/header bar: 20sp extra-bold, tight tracking. */
  val pageTitle: TextStyle
    @Composable get() =
      MaterialTheme.typography.titleLarge.copy(
        fontWeight = FontWeight.ExtraBold,
        lineHeight = 25.sp,
        letterSpacing = (-0.3).sp,
      ).userStyled()

  /** Muted line under [pageTitle]; same cut as [rowSummary]. */
  val pageSubtitle: TextStyle
    @Composable get() = rowSummary

  /** Small tracked caps kicker; pair with the accent (primary) color. */
  val eyebrow: TextStyle
    @Composable get() =
      MaterialTheme.typography.labelSmall.copy(
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.1.sp,
      ).userStyled()

  /**
   * Reading copy inside cards/sections: 14sp medium on a full 21.5sp line.
   * Long explanations must use this (or [secondaryText]) with real structure
   * around them — never a bare bodySmall paragraph dropped on the page,
   * which is what made whole screens read as unstructured walls of text.
   */
  val bodyText: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodyMedium.copy(
        fontWeight = FontWeight.Medium,
        lineHeight = 21.5.sp,
        letterSpacing = 0.sp,
      ).userStyled()

  /**
   * Secondary/explanatory copy under a title or inside an info card:
   * 13.5sp medium, 19.5sp line — clearly subordinate to [bodyText] yet
   * comfortably readable, instead of shrinking explanations to 12.5sp.
   */
  val secondaryText: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodySmall.copy(
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 19.5.sp,
        letterSpacing = 0.02.sp,
      ).userStyled()

  /** Bold lead-in at the start of a bullet/paragraph, same size as [secondaryText]. */
  val leadText: TextStyle
    @Composable get() =
      secondaryText.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.sp).userStyled()

  /** Monospace code/ID text: 12.5sp on a 19sp line so code never looks crushed. */
  val codeText: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodySmall.copy(
        fontFamily = FontFamily.Monospace,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 19.sp,
        letterSpacing = 0.sp,
      ).userStyled()

  /** Small caption/footnote under a control or card; still a full 17sp line. */
  val captionText: TextStyle
    @Composable get() =
      MaterialTheme.typography.bodySmall.copy(
        fontWeight = FontWeight.Medium,
        lineHeight = 17.5.sp,
        letterSpacing = 0.05.sp,
      ).userStyled()
}
