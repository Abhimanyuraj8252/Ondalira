/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.components.ExpressiveColorPicker
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.preferences.CustomGradientBuilderSheet
import io.github.abhimanyuraj8252.ondalira.ui.preferences.GradientBuilderTarget
import io.github.abhimanyuraj8252.ondalira.ui.preferences.PreferenceDivider
import io.github.abhimanyuraj8252.ondalira.ui.preferences.SavedGradientsQuickRow
import io.github.abhimanyuraj8252.ondalira.ui.theme.AccentGradientPresets
import io.github.abhimanyuraj8252.ondalira.ui.theme.MAX_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.MIN_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.accentGradientOrNull
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.serializeAccentGradientColors

/**
 * Gradient accent picker: preset multi-color gradients, custom 2-5 stops,
 * the full custom builder, and the user's saved gradients.
 * The preview shows the contrast-normalized result, so what the user sees here
 * is what the app will actually use — any picked colors stay readable.
 */
@Composable
fun AccentGradientPreference(preferences: AppearancePreferences) {
  val enabled by preferences.accentGradientEnabled.collectAsState()
  val colorsValue by preferences.accentGradientColors.collectAsState()
  val stops = remember(colorsValue) { parseAccentGradientColors(colorsValue) }
  val surfaces =
    listOf(
      MaterialTheme.colorScheme.background,
      MaterialTheme.colorScheme.surfaceContainer,
      MaterialTheme.colorScheme.surfaceContainerHigh,
    )
  val preview = remember(stops, surfaces) { accentGradientOrNull(stops, surfaces) }
  var editingStop by remember { mutableIntStateOf(-1) }
  var isBuilderOpen by rememberSaveable { mutableStateOf(false) }

  if (isBuilderOpen) {
    CustomGradientBuilderSheet(
      preferences = preferences,
      target = GradientBuilderTarget.Accent,
      initialStops = stops,
      onApply = { built ->
        preferences.accentGradientColors.set(serializeAccentGradientColors(built))
        preferences.accentGradientEnabled.set(true)
        editingStop = -1
      },
      onDismiss = { isBuilderOpen = false },
    )
  }

  Column {
    SwitchPreference(
      value = enabled,
      onValueChange = preferences.accentGradientEnabled::set,
      title = { Text(stringResource(R.string.pref_appearance_gradient_accent_title)) },
      summary = {
        Text(
          stringResource(R.string.pref_appearance_gradient_accent_summary),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
    )

    if (enabled) {
      // Live preview pill in the exact normalized gradient.
      if (preview != null) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 16.dp, vertical = 6.dp)
              .height(44.dp)
              .clip(RoundedCornerShape(22.dp))
              .background(preview.brush()),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(R.string.pref_appearance_gradient_accent_preview),
            color = preview.onColor,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }

      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        AccentGradientPresets.forEach { (name, presetStops) ->
          val selected = serializeAccentGradientColors(presetStops) == colorsValue
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(width = 64.dp, height = 40.dp)
                  .clip(RoundedCornerShape(14.dp))
                  .background(Brush.horizontalGradient(presetStops))
                  .then(
                    if (selected) {
                      Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(14.dp))
                    } else {
                      Modifier
                    },
                  )
                  .clickable {
                    preferences.accentGradientColors.set(serializeAccentGradientColors(presetStops))
                    editingStop = -1
                  },
              contentAlignment = Alignment.Center,
            ) {
              if (selected) {
                Icon(
                  imageVector = Icons.RoundedFilled.Check,
                  contentDescription = name,
                  tint = Color.White,
                  modifier = Modifier.size(18.dp),
                )
              }
            }
            Text(
              text = name,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // Custom stops: tap a dot to edit that color, + adds a third stop.
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.pref_appearance_gradient_accent_custom),
          style = MaterialTheme.typography.bodyMedium,
          modifier = Modifier.weight(1f),
        )
        stops.forEachIndexed { index, color ->
          Box(
            modifier =
              Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(color)
                .border(
                  width = if (editingStop == index) 2.dp else 1.dp,
                  color =
                    if (editingStop == index) {
                      MaterialTheme.colorScheme.onSurface
                    } else {
                      MaterialTheme.colorScheme.outlineVariant
                    },
                  shape = CircleShape,
                )
                .clickable { editingStop = if (editingStop == index) -1 else index },
          )
        }
        if (stops.size < MAX_GRADIENT_STOPS) {
          Box(
            modifier =
              Modifier
                .size(36.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable {
                  val next = stops + (stops.lastOrNull() ?: Color(0xFF54E1E9))
                  preferences.accentGradientColors.set(serializeAccentGradientColors(next))
                  editingStop = next.lastIndex
                },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Add,
              contentDescription = stringResource(R.string.pref_appearance_gradient_accent_add_stop),
              modifier = Modifier.size(18.dp),
            )
          }
        }
        if (stops.size > MIN_GRADIENT_STOPS) {
          Box(
            modifier =
              Modifier
                .size(36.dp)
                .clip(CircleShape)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                .clickable {
                  preferences.accentGradientColors.set(serializeAccentGradientColors(stops.dropLast(1)))
                  editingStop = -1
                },
            contentAlignment = Alignment.Center,
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Remove,
              contentDescription = stringResource(R.string.pref_appearance_gradient_accent_remove_stop),
              modifier = Modifier.size(18.dp),
            )
          }
        }
      }

      if (editingStop in stops.indices) {
        ExpressiveColorPicker(
          color = stops[editingStop].toArgb(),
          onColorChange = { argb ->
            val next = stops.toMutableList().also { it[editingStop] = Color(argb) }
            preferences.accentGradientColors.set(serializeAccentGradientColors(next))
          },
          showAlpha = false,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
      }
      OutlinedButton(
        onClick = { isBuilderOpen = true },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      ) {
        Text(stringResource(R.string.gradient_builder_open))
      }

      SavedGradientsQuickRow(
        preferences = preferences,
        selectedStopsValue = colorsValue,
        onSelect = { gradient ->
          preferences.accentGradientColors.set(serializeAccentGradientColors(gradient.stops))
          editingStop = -1
        },
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
      )
      PreferenceDivider()
    }
  }
}
