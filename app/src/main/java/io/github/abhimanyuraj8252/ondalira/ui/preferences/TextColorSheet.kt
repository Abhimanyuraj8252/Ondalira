/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.ui.components.ExpressiveColorPicker
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.theme.AccentGradientPresets
import io.github.abhimanyuraj8252.ondalira.ui.theme.AlternatingHeadingText
import io.github.abhimanyuraj8252.ondalira.ui.theme.AlternatingTextPresets
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAlternatingTextColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.MAX_ALTERNATING_COLORS
import io.github.abhimanyuraj8252.ondalira.ui.theme.MAX_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.MIN_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.ui.theme.alternatingColorFor
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseSavedGradients
import io.github.abhimanyuraj8252.ondalira.ui.theme.savedGradientsWithRemoved
import io.github.abhimanyuraj8252.ondalira.ui.theme.serializeAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.serializeSavedGradients
import io.github.abhimanyuraj8252.ondalira.ui.theme.textGradientOrNull
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton

/** Quick-pick inks; the wheel below covers every other color. */
private val TextColorPresets =
  listOf(
    0xFFFFFFFF.toInt(),
    0xFF101418.toInt(),
    0xFFFFD54F.toInt(),
    0xFF81D4FA.toInt(),
    0xFFA5D6A7.toInt(),
    0xFFF48FB1.toInt(),
    0xFFCE93D8.toInt(),
    0xFFFFAB91.toInt(),
    0xFF80CBC4.toInt(),
    0xFF90CAF9.toInt(),
  )

private enum class NormalTextMode { Default, Single, Gradient }

private enum class HighlightedTextMode { Default, SameAsNormal, Custom }

/**
 * App text colors, in three numbered steps (all optional, all
 * contrast-corrected by the theme to the 4.5:1 text floor, hue preserved,
 * on light/dark/gray/glass and over wallpaper scrims):
 *
 * 1. Normal text: theme default, one single color for all normal text, or a
 *    2-5 stop gradient (presets, custom stops, the shared custom builder and
 *    saved gradients) flowing through headings while body uses its midpoint.
 * 2. Highlighted text: selected/active/emphasized text (selected tabs and
 *    chips, active rows, accent headings) in its own color, the same color
 *    as normal text, or the untouched theme accent.
 * 3. Alternating colors: headings cycle 2-3 colors word by word and list
 *    lines line by line; body stays in the normal ink.
 *
 * Layout rules (the old three-across chips truncated "Theme default" /
 * "Same as normal" and gave no hint what tapping did): the live preview is
 * pinned above the scrolling options so the effect of every tap is visible,
 * every choice is a full-width row with its full name, a plain-English
 * description of what happens, a color swatch and a radio check (plus an
 * "In use" pill on the active one), and the controls for a choice open
 * directly under that row. No text in this sheet is ellipsized. Picking
 * applies immediately — the preview and the app behind the sheet are the
 * live preview, and they show exactly what the app shows.
 */
@Composable
internal fun TextColorSheet(
  preferences: AppearancePreferences,
  onDismiss: () -> Unit,
) {
  val storedColor by preferences.appTextColor.collectAsState()
  val gradientEnabled by preferences.appTextGradientEnabled.collectAsState()
  val gradientColorsValue by preferences.appTextGradientColors.collectAsState()
  val gradientStops =
    remember(gradientColorsValue) { parseAccentGradientColors(gradientColorsValue) }
      .ifEmpty { listOf(Color(0xFF54E1E9), Color(0xFF7C4DFF)) }
  val mode =
    when {
      gradientEnabled -> NormalTextMode.Gradient
      storedColor != 0 -> NormalTextMode.Single
      else -> NormalTextMode.Default
    }
  val highlightedColor by preferences.highlightedTextColor.collectAsState()
  val highlightedSameAsNormal by preferences.highlightedTextSameAsNormal.collectAsState()
  val highlightedMode =
    when {
      highlightedColor != 0 -> HighlightedTextMode.Custom
      highlightedSameAsNormal -> HighlightedTextMode.SameAsNormal
      else -> HighlightedTextMode.Default
    }
  val alternatingEnabled by preferences.alternatingTextEnabled.collectAsState()
  val alternatingColorsValue by preferences.alternatingTextColors.collectAsState()
  val alternatingStops =
    remember(alternatingColorsValue) { parseAccentGradientColors(alternatingColorsValue) }
      .ifEmpty { AlternatingTextPresets.first().second }
      .take(MAX_ALTERNATING_COLORS)

  val themeInk = MaterialTheme.colorScheme.onSurface
  val themeAccent = MaterialTheme.colorScheme.primary
  // Pickers edit local copies, never the contrast-corrected theme colors:
  // feeding a corrected color back would fight the wheel while dragging.
  var picked by remember {
    mutableIntStateOf(
      if (storedColor != 0) storedColor else themeInk.copy(alpha = 1f).toArgb(),
    )
  }
  var highlightedPicked by remember {
    mutableIntStateOf(
      if (highlightedColor != 0) highlightedColor else themeAccent.copy(alpha = 1f).toArgb(),
    )
  }
  var editingStop by remember { mutableIntStateOf(0) }
  var editingAlternating by remember { mutableIntStateOf(0) }
  var isBuilderOpen by rememberSaveable { mutableStateOf(false) }

  fun applySingle(argb: Int) {
    picked = argb
    preferences.appTextGradientEnabled.set(false)
    preferences.appTextColor.set(argb)
  }

  fun applyGradient(stops: List<Color>) {
    preferences.appTextGradientColors.set(serializeAccentGradientColors(stops))
    preferences.appTextGradientEnabled.set(true)
  }

  fun applyHighlighted(argb: Int) {
    highlightedPicked = argb
    preferences.highlightedTextSameAsNormal.set(false)
    preferences.highlightedTextColor.set(argb)
  }

  fun applyAlternating(stops: List<Color>) {
    preferences.alternatingTextColors.set(serializeAccentGradientColors(stops))
    preferences.alternatingTextEnabled.set(true)
  }

  if (isBuilderOpen) {
    CustomGradientBuilderSheet(
      preferences = preferences,
      target = GradientBuilderTarget.Text,
      initialStops = gradientStops,
      onApply = { built -> applyGradient(built) },
      onDismiss = { isBuilderOpen = false },
    )
  }

  AppPickerSheet(
    onDismissRequest = onDismiss,
    title = stringResource(R.string.pref_appearance_text_color_title),
    subtitle = stringResource(R.string.text_color_sheet_instruction),
    // Full-height sheet with the preview pinned: options scroll under it, so
    // the user always sees the result of the option they just tapped instead
    // of the preview scrolling away (same pattern as the font picker).
    scrollContent = false,
    fixedHeight = true,
    actions = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.ui_done))
      }
    },
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().fillMaxHeight().padding(horizontal = 4.dp),
    ) {
      TextColorLivePreview(
        mode = mode,
        alternatingEnabled = alternatingEnabled,
      )
      Spacer(Modifier.height(14.dp))

      Column(
        modifier =
          Modifier
            .fillMaxWidth()
            .weight(1f)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
      ) {
        // ---- Step 1: normal text -------------------------------------------
        SectionHeader(
          step = 1,
          title = stringResource(R.string.text_color_section_normal),
          subtitle = stringResource(R.string.text_color_normal_subtitle),
        )
        Spacer(Modifier.height(12.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_theme_default),
          description = stringResource(R.string.text_color_default_desc),
          selected = mode == NormalTextMode.Default,
          swatch = { IconSwatch(Icons.RoundedFilled.Palette) },
          onClick = {
            preferences.appTextGradientEnabled.set(false)
            preferences.appTextColor.set(0)
          },
        )
        if (mode == NormalTextMode.Default) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelNote(stringResource(R.string.text_color_default_detail))
          }
        }
        Spacer(Modifier.height(10.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_mode_single),
          description = stringResource(R.string.text_color_single_desc),
          selected = mode == NormalTextMode.Single,
          swatch = { SolidSwatch(Color(picked)) },
          onClick = { applySingle(picked) },
        )
        if (mode == NormalTextMode.Single) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelTitle(stringResource(R.string.text_color_pick_color_title))
            PanelNote(stringResource(R.string.text_color_pick_color_note))
            Spacer(Modifier.height(14.dp))
            ColorPresetDots(
              selectedArgb = storedColor,
              onPick = { applySingle(it) },
            )
            Spacer(Modifier.height(12.dp))
            ExpressiveColorPicker(
              color = picked,
              onColorChange = { argb -> applySingle(argb or 0xFF000000.toInt()) },
              showAlpha = false,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
        Spacer(Modifier.height(10.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_mode_gradient),
          description = stringResource(R.string.text_color_gradient_desc),
          selected = mode == NormalTextMode.Gradient,
          swatch = { GradientSwatch(gradientStops) },
          onClick = { applyGradient(gradientStops) },
        )
        if (mode == NormalTextMode.Gradient) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelTitle(stringResource(R.string.text_color_gradient_presets_title))
            PanelNote(stringResource(R.string.text_color_gradient_presets_note))
            Spacer(Modifier.height(12.dp))

            val surfaces =
              listOf(
                MaterialTheme.colorScheme.background,
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.surfaceContainer,
                MaterialTheme.colorScheme.surfaceContainerHigh,
              )
            PresetCardGrid(
              presets = AccentGradientPresets,
              selectedValue = gradientColorsValue,
              onPick = { applyGradient(it) },
            ) { presetStops ->
              val preview =
                remember(presetStops, surfaces) {
                  textGradientOrNull(presetStops, surfaces)
                }
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(preview?.brush() ?: Brush.horizontalGradient(presetStops))
                    .border(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant,
                      RoundedCornerShape(12.dp),
                    ),
              )
            }
            Spacer(Modifier.height(18.dp))

            PanelTitle(stringResource(R.string.text_color_your_gradient_title))
            PanelNote(stringResource(R.string.text_color_your_gradient_note))
            Spacer(Modifier.height(12.dp))
            StopDotsRow(
              stops = gradientStops,
              editingIndex = editingStop,
              maxStops = MAX_GRADIENT_STOPS,
              onEdit = { editingStop = it },
              onAdd = {
                val next = gradientStops + gradientStops.last()
                editingStop = next.lastIndex
                applyGradient(next)
              },
              onRemoveLast = {
                val next = gradientStops.dropLast(1)
                editingStop = editingStop.coerceAtMost(next.lastIndex)
                applyGradient(next)
              },
            )
            Spacer(Modifier.height(10.dp))

            val editingIndex = editingStop.coerceIn(0, gradientStops.lastIndex)
            EditingColorLabel(index = editingIndex, total = gradientStops.size)
            Spacer(Modifier.height(8.dp))
            ExpressiveColorPicker(
              color = gradientStops[editingIndex].toArgb(),
              onColorChange = { argb ->
                val next =
                  gradientStops.toMutableList().also {
                    it[editingIndex] = Color(argb or 0xFF000000.toInt())
                  }
                applyGradient(next)
              },
              showAlpha = false,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(14.dp))
            GradientBuilderRow(onClick = { isBuilderOpen = true })
            Spacer(Modifier.height(14.dp))
            SavedGradientsSection(
              preferences = preferences,
              selectedStopsValue = gradientColorsValue,
              onSelect = { savedStops -> applyGradient(savedStops) },
            )
          }
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(20.dp))

        // ---- Step 2: highlighted text --------------------------------------
        SectionHeader(
          step = 2,
          title = stringResource(R.string.text_color_section_highlighted),
          subtitle = stringResource(R.string.text_color_highlighted_subtitle),
        )
        Spacer(Modifier.height(12.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_theme_default),
          description = stringResource(R.string.text_color_highlighted_default_desc),
          selected = highlightedMode == HighlightedTextMode.Default,
          swatch = { IconSwatch(Icons.RoundedFilled.AutoAwesome) },
          onClick = {
            preferences.highlightedTextColor.set(0)
            preferences.highlightedTextSameAsNormal.set(false)
          },
        )
        if (highlightedMode == HighlightedTextMode.Default) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelNote(stringResource(R.string.text_color_highlighted_default_detail))
          }
        }
        Spacer(Modifier.height(10.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_highlighted_same_as_normal),
          description = stringResource(R.string.text_color_highlighted_same_desc),
          selected = highlightedMode == HighlightedTextMode.SameAsNormal,
          swatch = {
            if (mode == NormalTextMode.Gradient) {
              GradientSwatch(gradientStops)
            } else {
              SolidSwatch(MaterialTheme.colorScheme.onSurface)
            }
          },
          onClick = {
            preferences.highlightedTextColor.set(0)
            preferences.highlightedTextSameAsNormal.set(true)
          },
        )
        if (highlightedMode == HighlightedTextMode.SameAsNormal) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelNote(stringResource(R.string.text_color_highlighted_same_detail))
          }
        }
        Spacer(Modifier.height(10.dp))

        TextColorOptionRow(
          title = stringResource(R.string.text_color_highlighted_custom_title),
          description = stringResource(R.string.text_color_highlighted_custom_desc),
          selected = highlightedMode == HighlightedTextMode.Custom,
          swatch = { SolidSwatch(Color(highlightedPicked)) },
          onClick = { applyHighlighted(highlightedPicked) },
        )
        if (highlightedMode == HighlightedTextMode.Custom) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelTitle(stringResource(R.string.text_color_pick_color_title))
            PanelNote(stringResource(R.string.text_color_pick_color_note))
            Spacer(Modifier.height(14.dp))
            ColorPresetDots(
              selectedArgb = highlightedColor,
              onPick = { applyHighlighted(it) },
            )
            Spacer(Modifier.height(12.dp))
            ExpressiveColorPicker(
              color = highlightedPicked,
              onColorChange = { argb -> applyHighlighted(argb or 0xFF000000.toInt()) },
              showAlpha = false,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(Modifier.height(24.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(Modifier.height(20.dp))

        // ---- Step 3: alternating colors ------------------------------------
        SectionHeader(
          step = 3,
          title = stringResource(R.string.text_color_section_alternating),
          subtitle = stringResource(R.string.text_color_alternating_subtitle),
        )
        Spacer(Modifier.height(12.dp))
        SwitchPreference(
          value = alternatingEnabled,
          onValueChange = { preferences.alternatingTextEnabled.set(it) },
          title = { Text(stringResource(R.string.text_color_alternating_title)) },
          summary = {
            Text(
              stringResource(
                if (alternatingEnabled) {
                  R.string.text_color_alternating_on_summary
                } else {
                  R.string.text_color_alternating_off_summary
                },
              ),
            )
          },
        )
        if (alternatingEnabled) {
          Spacer(Modifier.height(10.dp))
          DetailPanel {
            PanelTitle(stringResource(R.string.text_color_alternating_presets_title))
            PanelNote(stringResource(R.string.text_color_alternating_presets_note))
            Spacer(Modifier.height(12.dp))
            PresetCardGrid(
              presets = AlternatingTextPresets,
              selectedValue = alternatingColorsValue,
              onPick = { applyAlternating(it) },
            ) { presetStops ->
              // Word sample, not a gradient bar: alternating colors cycle
              // word by word, and the card must not promise a gradient.
              Box(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant,
                      RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
              ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  listOf("Aa", "Bb", "Cc").forEachIndexed { index, sample ->
                    Text(
                      text = sample,
                      style = MaterialTheme.typography.bodyLarge,
                      fontWeight = FontWeight.ExtraBold,
                      color = presetStops[index % presetStops.size],
                    )
                  }
                }
              }
            }
            Spacer(Modifier.height(18.dp))
            PanelTitle(stringResource(R.string.text_color_alternating_custom))
            PanelNote(stringResource(R.string.text_color_alternating_your_note))
            Spacer(Modifier.height(12.dp))
            StopDotsRow(
              stops = alternatingStops,
              editingIndex = editingAlternating,
              maxStops = MAX_ALTERNATING_COLORS,
              onEdit = { editingAlternating = it },
              onAdd = {
                val next = alternatingStops + alternatingStops.last()
                editingAlternating = next.lastIndex
                applyAlternating(next)
              },
              onRemoveLast = {
                val next = alternatingStops.dropLast(1)
                editingAlternating = editingAlternating.coerceAtMost(next.lastIndex)
                applyAlternating(next)
              },
            )
            Spacer(Modifier.height(10.dp))
            val altEditingIndex = editingAlternating.coerceIn(0, alternatingStops.lastIndex)
            EditingColorLabel(index = altEditingIndex, total = alternatingStops.size)
            Spacer(Modifier.height(8.dp))
            ExpressiveColorPicker(
              color = alternatingStops[altEditingIndex].toArgb(),
              onColorChange = { argb ->
                val next =
                  alternatingStops.toMutableList().also {
                    it[altEditingIndex] = Color(argb or 0xFF000000.toInt())
                  }
                applyAlternating(next)
              },
              showAlpha = false,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }

        Spacer(Modifier.height(24.dp))
        Surface(
          shape = RoundedCornerShape(20.dp),
          color = MaterialTheme.colorScheme.surfaceContainerLow,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Info,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
            Column(
              modifier = Modifier.weight(1f),
              verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
              Text(
                text = stringResource(R.string.text_color_readable_title),
                style = OndaliraText.rowTitle,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = stringResource(R.string.text_color_readable_note),
                style = OndaliraText.secondaryText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

/** Numbered step heading: the number tells the user where to start. */
@Composable
private fun SectionHeader(
  step: Int,
  title: String,
  subtitle: String,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Box(
      modifier =
        Modifier
          .size(32.dp)
          .clip(CircleShape)
          .background(MaterialTheme.colorScheme.primaryContainer)
          .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = step.toString(),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onPrimaryContainer,
      )
    }
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Text(
        text = title,
        style = OndaliraText.sectionHeader,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = subtitle,
        style = OndaliraText.secondaryText,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

/**
 * One full-width choice: swatch, full name (never truncated), what tapping
 * does, and a radio check. The active choice also carries an "In use" pill,
 * a filled check, a stronger border and a tinted fill, so selection never
 * depends on color alone.
 */
@Composable
private fun TextColorOptionRow(
  title: String,
  description: String,
  selected: Boolean,
  swatch: @Composable () -> Unit,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color =
      if (selected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    border =
      BorderStroke(
        width = if (selected) 2.dp else 1.dp,
        color =
          if (selected) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.outlineVariant
          },
      ),
    modifier =
      Modifier
        .fillMaxWidth()
        .heightIn(min = 76.dp)
        .semantics(mergeDescendants = true) {
          role = Role.RadioButton
          this.selected = selected
          contentDescription = "$title. $description"
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      swatch()
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Row(
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = title,
            style = OndaliraText.rowTitle,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (selected) {
            InUsePill()
          }
        }
        Text(
          text = description,
          style = OndaliraText.secondaryText,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      RadioCheck(selected = selected)
    }
  }
}

@Composable
private fun InUsePill() {
  Surface(
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primary,
  ) {
    Text(
      text = stringResource(R.string.text_color_in_use),
      style = MaterialTheme.typography.labelSmall,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onPrimary,
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun RadioCheck(selected: Boolean) {
  Box(
    modifier =
      Modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(
          if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ).border(
          width = 2.dp,
          color =
            if (selected) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.outline
            },
          shape = CircleShape,
        ),
    contentAlignment = Alignment.Center,
  ) {
    if (selected) {
      Icon(
        imageVector = Icons.RoundedFilled.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(18.dp),
      )
    }
  }
}

@Composable
private fun IconSwatch(icon: AppIcon) {
  Box(
    modifier =
      Modifier
        .size(54.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.primary,
      modifier = Modifier.size(27.dp),
    )
  }
}

@Composable
private fun SolidSwatch(color: Color) {
  Box(
    modifier =
      Modifier
        .size(54.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(color)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = "Aa",
      style = MaterialTheme.typography.bodyLarge,
      fontWeight = FontWeight.ExtraBold,
      color = contrastContentColor(color),
    )
  }
}

@Composable
private fun GradientSwatch(stops: List<Color>) {
  Box(
    modifier =
      Modifier
        .size(54.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(Brush.horizontalGradient(stops))
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp)),
  )
}

/** Black or white, whichever stays readable on [color]. */
private fun contrastContentColor(color: Color): Color =
  if (color.luminance() > 0.45f) Color.Black else Color.White

/** Controls for the selected choice, opened directly under its row. */
@Composable
private fun DetailPanel(content: @Composable () -> Unit) {
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
    ) {
      content()
    }
  }
}

@Composable
private fun PanelTitle(text: String) {
  Text(
    text = text,
    style = OndaliraText.rowTitle,
    color = MaterialTheme.colorScheme.onSurface,
  )
}

@Composable
private fun PanelNote(text: String) {
  Text(
    text = text,
    style = OndaliraText.secondaryText,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
  )
}

/**
 * Ready-made presets as two-column cards (never a sideways-scrolling strip
 * with clipped names): full name, big tap target, check badge + "In use"
 * pill on the active preset.
 */
@Composable
private fun PresetCardGrid(
  presets: List<Pair<String, List<Color>>>,
  selectedValue: String,
  onPick: (List<Color>) -> Unit,
  sample: @Composable (List<Color>) -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    presets.chunked(2).forEach { rowPresets ->
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        rowPresets.forEach { (name, presetStops) ->
          val isSelected = serializeAccentGradientColors(presetStops) == selectedValue
          Surface(
            onClick = { onPick(presetStops) },
            shape = RoundedCornerShape(18.dp),
            color =
              if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer
              } else {
                MaterialTheme.colorScheme.surfaceContainer
              },
            border =
              BorderStroke(
                width = if (isSelected) 2.dp else 1.dp,
                color =
                  if (isSelected) {
                    MaterialTheme.colorScheme.primary
                  } else {
                    MaterialTheme.colorScheme.outlineVariant
                  },
              ),
            modifier =
              Modifier
                .weight(1f)
                .heightIn(min = 92.dp)
                .semantics(mergeDescendants = true) {
                  role = Role.RadioButton
                  selected = isSelected
                  contentDescription = name
                },
          ) {
            Column(
              modifier = Modifier.fillMaxWidth().padding(12.dp),
              verticalArrangement = Arrangement.spacedBy(9.dp),
            ) {
              Box {
                sample(presetStops)
                if (isSelected) {
                  Box(
                    modifier =
                      Modifier
                        .align(Alignment.TopEnd)
                        .padding(5.dp)
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Check,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onPrimary,
                      modifier = Modifier.size(15.dp),
                    )
                  }
                }
              }
              Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Text(
                  text = name,
                  style = MaterialTheme.typography.labelLarge,
                  fontWeight = FontWeight.ExtraBold,
                  color = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (isSelected) {
                  InUsePill()
                }
              }
            }
          }
        }
        if (rowPresets.size == 1) {
          Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}

/**
 * Saved gradients as full-width rows with the full name (the shared quick
 * row ellipsized names at 64dp). Tap applies; the close button deletes.
 */
@Composable
private fun SavedGradientsSection(
  preferences: AppearancePreferences,
  selectedStopsValue: String,
  onSelect: (List<Color>) -> Unit,
) {
  val savedValue by preferences.savedCustomGradients.collectAsState()
  val saved = remember(savedValue) { parseSavedGradients(savedValue) }
  if (saved.isEmpty()) return
  PanelTitle(stringResource(R.string.gradient_builder_saved))
  Spacer(Modifier.height(3.dp))
  PanelNote(stringResource(R.string.text_color_saved_note))
  Spacer(Modifier.height(12.dp))
  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    saved.forEach { gradient ->
      val isSelected = serializeAccentGradientColors(gradient.stops) == selectedStopsValue
      Surface(
        onClick = { onSelect(gradient.stops) },
        shape = RoundedCornerShape(18.dp),
        color =
          if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            MaterialTheme.colorScheme.surfaceContainer
          },
        border =
          BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color =
              if (isSelected) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.outlineVariant
              },
          ),
        modifier =
          Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .semantics {
              role = Role.RadioButton
              selected = isSelected
              contentDescription = gradient.name
            },
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .width(72.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Brush.horizontalGradient(gradient.stops))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp)),
          )
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = gradient.name,
                style = OndaliraText.rowTitle,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f, fill = false),
              )
              if (isSelected) {
                InUsePill()
              }
            }
            if (!isSelected) {
              Text(
                text = stringResource(R.string.text_color_tap_to_apply),
                style = OndaliraText.secondaryText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
          val deleteLabel = stringResource(R.string.gradient_builder_delete_saved, gradient.name)
          Box(
            modifier =
              Modifier
                .size(48.dp)
                .clip(CircleShape)
                .clickable {
                  preferences.savedCustomGradients.set(
                    serializeSavedGradients(savedGradientsWithRemoved(saved, gradient)),
                  )
                }.semantics {
                  role = Role.Button
                  contentDescription = deleteLabel
                },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
    }
  }
}

/** Opens the shared custom gradient builder; says so, with what it does. */
@Composable
private fun GradientBuilderRow(onClick: () -> Unit) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      horizontalArrangement = Arrangement.spacedBy(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      IconSwatch(Icons.RoundedFilled.Tune)
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = stringResource(R.string.gradient_builder_open),
          style = OndaliraText.rowTitle,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text = stringResource(R.string.text_color_builder_desc),
          style = OndaliraText.secondaryText,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      Icon(
        imageVector = Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(26.dp),
      )
    }
  }
}

@Composable
private fun EditingColorLabel(
  index: Int,
  total: Int,
) {
  Surface(
    shape = RoundedCornerShape(50),
    color = MaterialTheme.colorScheme.primaryContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Text(
      text = stringResource(R.string.text_color_editing_color, index + 1, total),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.ExtraBold,
      color = MaterialTheme.colorScheme.onPrimaryContainer,
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
    )
  }
}

@Composable
private fun ColorPresetDots(
  selectedArgb: Int,
  onPick: (Int) -> Unit,
) {
  FlowRow(
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
    modifier = Modifier.fillMaxWidth(),
  ) {
    TextColorPresets.forEach { preset ->
      val isSelected = selectedArgb == preset
      val presetColor = Color(preset)
      Box(
        modifier =
          Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(presetColor)
            .border(
              width = if (isSelected) 3.dp else 1.dp,
              color =
                if (isSelected) {
                  MaterialTheme.colorScheme.primary
                } else {
                  MaterialTheme.colorScheme.outlineVariant
                },
              shape = CircleShape,
            ).clickable { onPick(preset) }
            .semantics {
              role = Role.RadioButton
              selected = isSelected
              contentDescription = "#%06X".format(preset and 0xFFFFFF)
            },
        contentAlignment = Alignment.Center,
      ) {
        if (isSelected) {
          Icon(
            imageVector = Icons.RoundedFilled.Check,
            contentDescription = null,
            tint = contrastContentColor(presetColor),
            modifier = Modifier.size(24.dp),
          )
        }
      }
    }
  }
}

/**
 * Numbered, tappable color circles with an add circle (up to [maxStops]) and
 * a full-width remove-last button. The circle being edited is ringed and
 * captioned "Editing", so it is always clear which color the wheel changes.
 */
@Composable
private fun StopDotsRow(
  stops: List<Color>,
  editingIndex: Int,
  maxStops: Int,
  onEdit: (Int) -> Unit,
  onAdd: () -> Unit,
  onRemoveLast: () -> Unit,
) {
  Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Row(
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      modifier = Modifier.fillMaxWidth(),
    ) {
      stops.forEachIndexed { index, stop ->
        val isEditing = editingIndex == index
        val colorLabel = stringResource(R.string.text_color_color_number, index + 1)
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.width(56.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(stop)
                .border(
                  width = if (isEditing) 3.dp else 1.dp,
                  color =
                    if (isEditing) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.outlineVariant
                    },
                  shape = CircleShape,
                ).clickable { onEdit(index) }
                .semantics {
                  role = Role.RadioButton
                  selected = isEditing
                  contentDescription = colorLabel
                },
            contentAlignment = Alignment.Center,
          ) {
            Text(
              text = (index + 1).toString(),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.ExtraBold,
              color = contrastContentColor(stop),
            )
          }
          Text(
            text =
              if (isEditing) {
                stringResource(R.string.text_color_editing_short)
              } else {
                colorLabel
              },
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (isEditing) FontWeight.ExtraBold else FontWeight.SemiBold,
            color =
              if (isEditing) {
                MaterialTheme.colorScheme.primary
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
            modifier = Modifier.heightIn(min = 30.dp),
          )
        }
      }
      if (stops.size < maxStops) {
        val addLabel = stringResource(R.string.text_color_add_stop)
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(5.dp),
          modifier = Modifier.width(56.dp),
        ) {
          Box(
            modifier =
              Modifier
                .size(52.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable { onAdd() }
                .semantics {
                  role = Role.Button
                  contentDescription = addLabel
                },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Add,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(26.dp),
            )
          }
          Text(
            text = addLabel,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.heightIn(min = 30.dp),
          )
        }
      }
    }
    if (stops.size > MIN_GRADIENT_STOPS) {
      OutlinedButton(
        onClick = onRemoveLast,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text(stringResource(R.string.text_color_remove_last))
      }
    }
  }
}

/**
 * Pinned live preview in the exact applied inks: headings carry the gradient
 * brush or alternating word colors, body/meta the solid/midpoint tone, the
 * selected tab the highlighted color, and list lines cycle like real lists.
 * The caption names which step controls which part, so the user can connect
 * the preview to the options below. Nothing here is truncated.
 */
@Composable
private fun TextColorLivePreview(
  mode: NormalTextMode,
  alternatingEnabled: Boolean,
) {
  val alternatingColors = LocalAlternatingTextColors.current
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Visibility,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(19.dp),
        )
        Text(
          text = stringResource(R.string.text_color_preview_label).uppercase(),
          style = OndaliraText.eyebrow,
          color = MaterialTheme.colorScheme.primary,
          modifier = Modifier.weight(1f, fill = false),
        )
        Surface(
          shape = RoundedCornerShape(50),
          color = MaterialTheme.colorScheme.surfaceContainerHigh,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
          Text(
            text = stringResource(R.string.text_color_preview_live_badge),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Column(
          modifier = Modifier.weight(1f),
          verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          AlternatingHeadingText(
            text = stringResource(R.string.text_color_preview_title),
            style = OndaliraText.pageTitle,
            color = MaterialTheme.colorScheme.onSurface,
          )
          AlternatingHeadingText(
            text = stringResource(R.string.text_color_preview_card),
            style = OndaliraText.cardTitle,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = stringResource(R.string.text_color_preview_meta),
            style = OndaliraText.cardMeta,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
          Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(16.dp),
              )
              Text(
                text = stringResource(R.string.text_color_preview_selected_tab),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
              )
            }
          }
          Surface(
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Text(
              text = stringResource(R.string.text_color_preview_normal_tab),
              style = MaterialTheme.typography.labelLarge,
              fontWeight = FontWeight.SemiBold,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            )
          }
        }
      }

      val bulletLabels =
        listOf(
          stringResource(R.string.text_color_preview_bullet_one),
          stringResource(R.string.text_color_preview_bullet_two),
          stringResource(R.string.text_color_preview_bullet_three),
        )
      val bulletText =
        buildAnnotatedString {
          bulletLabels.forEachIndexed { index, label ->
            if (index > 0) {
              withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                append("  •  ")
              }
            }
            withStyle(
              SpanStyle(
                color =
                  alternatingColors?.let { alternatingColorFor(index, it) }
                    ?: MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Bold,
              ),
            ) {
              append(label)
            }
          }
        }
      Text(
        text = bulletText,
        style = OndaliraText.secondaryText,
      )

      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
      Text(
        text =
          stringResource(
            when {
              alternatingEnabled -> R.string.text_color_preview_caption_alternating
              mode == NormalTextMode.Gradient -> R.string.text_color_preview_caption_gradient
              else -> R.string.text_color_preview_caption_normal
            },
          ),
        style = OndaliraText.secondaryText,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}
