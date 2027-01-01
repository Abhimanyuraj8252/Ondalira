/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AudioPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheetAction
import io.github.abhimanyuraj8252.ondalira.presentation.components.RepeatingIconButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.TrackShape
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider as Slider
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt
import org.koin.compose.koinInject

/**
 * Compact MX-style speed panel: only as wide/tall as its rows need, video visible
 * around it. The slider covers the everyday 0.1–4x range; the custom field takes
 * any precise value mpv accepts (0.01–100x, e.g. 2.0523) with no narrower limit.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlaybackSpeedSheet(
  speed: Float,
  speedPresets: List<Float>,
  onSpeedChange: (Float) -> Unit,
  onAddSpeedPreset: (Float) -> Unit,
  onRemoveSpeedPreset: (Float) -> Unit,
  onDismissRequest: () -> Unit,
  speedControlEnabled: Boolean = true,
  pitchCorrectionEnabled: Boolean = true,
  modifier: Modifier = Modifier,
) {
  val speedHaptics =
    io.github.abhimanyuraj8252.ondalira.ui.utils
      .rememberAdjustmentHaptics(0.05f, 4f, landmarks = listOf(1f))
  val actionHaptics =
    io.github.abhimanyuraj8252.ondalira.ui.utils
      .rememberAppHaptics()
  val focusManager = LocalFocusManager.current
  // Effective speed shown/applied; precise values outside the slider range live here.
  var currentSpeed by remember(speed) {
    mutableFloatStateOf(speed.takeIf { it.isFinite() && it > 0f } ?: 1f)
  }
  // Slider drags stay local (label live) and commit once on release: writing
  // speed on every drag tick re-trims the native audio queue each time.
  var sliderSpeed by remember(speed) { mutableFloatStateOf(currentSpeed.coerceIn(0.1f, 4f)) }
  // Last value actually sent to mpv; slider drags preview in currentSpeed first.
  var committedSpeed by remember(speed) { mutableFloatStateOf(currentSpeed) }
  var customText by remember { mutableStateOf("") }
  var customError by remember { mutableStateOf(false) }
  var clampedTo by remember { mutableStateOf<Float?>(null) }

  fun applySpeed(target: Float) {
    val safe = target.takeIf { it.isFinite() }?.coerceIn(MPV_MIN_SPEED, MPV_MAX_SPEED) ?: return
    if (abs(safe - committedSpeed) > 0.000001f) {
      speedHaptics.move(committedSpeed.coerceIn(0.1f, 4f), safe.coerceIn(0.1f, 4f))
      committedSpeed = safe
      onSpeedChange(safe)
    }
    currentSpeed = safe
    sliderSpeed = safe.coerceIn(0.1f, 4f)
  }

  fun applyCustom() {
    when (val result = parseCustomSpeed(customText)) {
      is CustomSpeedResult.Valid -> {
        customError = false
        clampedTo = if (result.clamped) result.speed else null
        customText = formatSpeedValue(result.speed)
        applySpeed(result.speed)
        actionHaptics.selection(true)
        focusManager.clearFocus()
      }
      CustomSpeedResult.Invalid -> {
        customError = true
        clampedTo = null
      }
    }
  }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    title = stringResource(R.string.btn_label_speed),
    leadingIcon = Icons.RoundedFilled.Speed,
    showDragHandle = false,
    customMaxWidth = 420.dp,
  ) {
    Column(
      modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 12.dp, vertical = 6.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stackValue = maxWidth < 240.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val valueLabel: @Composable () -> Unit = {
          Text(
            text = "${formatSpeedValue(currentSpeed)}x",
            modifier = Modifier.widthIn(min = 56.dp),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
          )
        }
        Column {
          if (stackValue) valueLabel()
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            if (!stackValue) valueLabel()
            RepeatingIconButton(
              onClick = { applySpeed(currentSpeed - 0.05f) },
              enabled = speedControlEnabled,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                Icons.RoundedFilled.Remove,
                stringResource(R.string.player_speed_decrease),
                modifier = Modifier.size(20.dp),
              )
            }
            Slider(
              value = sliderSpeed,
              onValueChange = { dragged ->
                val target = (dragged * 20).roundToInt() / 20f
                if (abs(target - sliderSpeed) > 0.001f) {
                  speedHaptics.move(sliderSpeed, target)
                  sliderSpeed = target
                  currentSpeed = target
                }
              },
              onValueChangeFinished = { applySpeed(sliderSpeed) },
              valueRange = 0.1f..4f,
              enabled = speedControlEnabled,
              modifier =
                Modifier
                  .weight(1f)
                  .tvFocusHighlight(MaterialTheme.shapes.small, enabled = speedControlEnabled),
            )
            RepeatingIconButton(
              onClick = { applySpeed(currentSpeed + 0.05f) },
              enabled = speedControlEnabled,
              modifier = Modifier.size(44.dp),
            ) {
              Icon(
                Icons.RoundedFilled.Add,
                stringResource(R.string.player_speed_increase),
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }
      }

      val defaultPresets =
        remember {
          listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f, 3.0f, 3.5f, 4.0f)
        }
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        speedPresets.forEach { presetSpeed ->
          val isDefault = defaultPresets.any { abs(it - presetSpeed) < 0.0001f }
          val isSelected = abs(presetSpeed - currentSpeed) < 0.0001f
          val frostedGlass = io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalPlayerGlassSurfaceActive.current
          FilterChip(
            shape = TrackShape,
            selected = isSelected,
            onClick = {
              applySpeed(presetSpeed)
              actionHaptics.selection(true)
            },
            label = { Text(formatSpeedValue(presetSpeed)) },
            leadingIcon = null,
            enabled = speedControlEnabled,
            border =
              if (frostedGlass) {
                androidx.compose.foundation.BorderStroke(
                  1.dp,
                  MaterialTheme.colorScheme.onSurface.copy(alpha = if (isSelected) 0.34f else 0.14f),
                )
              } else {
                androidx.compose.material3.FilterChipDefaults.filterChipBorder(
                  enabled = speedControlEnabled,
                  selected = isSelected,
                )
              },
            colors =
              androidx.compose.material3.FilterChipDefaults.filterChipColors(
                containerColor =
                  when {
                    frostedGlass -> playerSheetSelectionColor(false)
                    isDefault -> playerSheetSelectionColor(false)
                    else -> MaterialTheme.colorScheme.tertiaryContainer
                  },
                labelColor =
                  when {
                    frostedGlass -> MaterialTheme.colorScheme.onSurfaceVariant
                    isDefault -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onTertiaryContainer
                  },
                selectedContainerColor = playerSheetSelectionColor(true),
                selectedLabelColor = MaterialTheme.colorScheme.onSurface,
              ),
          )
        }
      }

      // Custom precise speed + save/remove the current value as a preset, one row.
      val isCurrentSpeedSaved = speedPresets.any { abs(it - currentSpeed) < 0.0001f }
      val isDefaultPreset = defaultPresets.any { abs(it - currentSpeed) < 0.0001f }
      Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          AppTextField(
            value = customText,
            onValueChange = { input ->
              // Digits and decimal separators only; length capped so paste bombs stay harmless.
              customText = input.filter { it.isDigit() || it in ".,-xX" }.take(16)
              customError = false
              clampedTo = null
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            enabled = speedControlEnabled,
            singleLine = true,
            isError = customError,
            label = { Text(stringResource(R.string.timer_custom)) },
            placeholder = { Text("2.0523") },
            suffix = { Text("x") },
            keyboardOptions =
              KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { applyCustom() }),
          )
          FilledTonalButton(
            onClick = ::applyCustom,
            enabled = speedControlEnabled && customText.isNotBlank(),
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text(stringResource(R.string.app_icon_apply))
          }
          if (isCurrentSpeedSaved && !isDefaultPreset) {
            PlayerSheetAction(
              icon = Icons.RoundedFilled.Remove,
              label = stringResource(R.string.ui_remove),
              onClick = { onRemoveSpeedPreset(currentSpeed) },
              enabled = speedControlEnabled,
            )
          } else if (!isCurrentSpeedSaved) {
            PlayerSheetAction(
              icon = Icons.RoundedFilled.Add,
              label = stringResource(R.string.ui_add),
              onClick = { onAddSpeedPreset(currentSpeed) },
              enabled = speedControlEnabled,
            )
          }
        }
        // Range hint doubles as clamp feedback; numbers need no translation.
        Text(
          text =
            when {
              customError -> stringResource(R.string.numeric_chooser_invalid_value)
              clampedTo != null -> "→ ${formatSpeedValue(clampedTo!!)}x  (0.01x – 100x)"
              else -> "0.01x – 100x"
            },
          style = MaterialTheme.typography.bodySmall,
          color =
            if (customError) {
              MaterialTheme.colorScheme.error
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
          modifier = Modifier.padding(start = 4.dp),
        )
      }

      val audioPreferences = koinInject<AudioPreferences>()
      val pitchCorrection by audioPreferences.audioPitchCorrection.collectAsState()
      PlaybackSwitchRow(
        checked = pitchCorrection,
        enabled = pitchCorrectionEnabled,
        onChange = { newValue ->
          audioPreferences.audioPitchCorrection.set(newValue)
          PlaybackSession.setPropertyBoolean("audio-pitch-correction", newValue)
        },
        label = stringResource(R.string.pref_audio_pitch_correction_title),
        summary = stringResource(R.string.pref_audio_pitch_correction_summary),
      )
    }
  }
}

fun Float.toFixed(precision: Int = 1): Float {
  val factor = 10.0f.pow(precision)
  return (this * factor).roundToInt() / factor
}
