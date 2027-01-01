/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.panels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.DecoderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.preferences.preference.deleteAndGet
import io.github.abhimanyuraj8252.ondalira.presentation.components.ExpandableCard
import io.github.abhimanyuraj8252.ondalira.presentation.components.SliderItem
import io.github.abhimanyuraj8252.ondalira.presentation.components.TrackShape
import io.github.abhimanyuraj8252.ondalira.presentation.components.playbackChipColors
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.DebandSettings
import io.github.abhimanyuraj8252.ondalira.ui.player.Debanding
import io.github.abhimanyuraj8252.ondalira.ui.player.HwPlusGuard
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.CARDS_MAX_WIDTH
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.panelCardsColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import io.github.abhimanyuraj8252.ondalira.ui.utils.currentMpvConfigOverrideOptions
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import org.koin.compose.koinInject

@Composable
fun VideoSettingsDebandCard(
  modifier: Modifier = Modifier,
  shape: Shape = MaterialTheme.shapes.large,
) {
  val decoderPreferences = koinInject<DecoderPreferences>()
  val context = LocalContext.current
  val configOwnedOptions = currentMpvConfigOverrideOptions()
  val modeOptions = setOf("deband", "vf")
  val modeEnabled = modeOptions.none(configOwnedOptions::contains)
  val debandOptions = modeOptions + DebandSettings.entries.map(DebandSettings::mpvProperty)
  val deband by decoderPreferences.debanding.collectAsState()
  var isExpanded by remember { mutableStateOf(true) }

  ExpandableCard(
    isExpanded,
    title = {
      Row(horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.medium)) {
        Icon(Icons.RoundedFilled.Gradient, null)
        Text(stringResource(R.string.player_sheets_deband_title))
      }
    },
    onExpand = { isExpanded = !isExpanded },
    modifier.widthIn(max = CARDS_MAX_WIDTH),
    colors = panelCardsColors(),
    shape = shape,
  ) {
    ProvidePreferenceLocals {
      Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(
          Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Debanding.entries.forEach { mode ->
            FilterChip(
              colors = playbackChipColors(),
              shape = TrackShape,
              selected = deband == mode,
              enabled = modeEnabled,
              label = { Text(stringResource(mode.titleRes)) },
              onClick = {
                val select: () -> Unit = {
                  decoderPreferences.debanding.set(mode)
                  PlaybackSession.applyDebanding(mode)
                }
                val blocked =
                  mode == Debanding.CPU && HwPlusGuard.blocks(context, R.string.player_hwplus_cpu_deband, select)
                if (!blocked) select()
              },
            )
          }
          IconButton(
            enabled = debandOptions.none(configOwnedOptions::contains),
            onClick = {
              decoderPreferences.debanding.set(Debanding.None)
              PlaybackSession.applyDebanding(Debanding.None)
              DebandSettings.entries.forEach {
                PlaybackSession.setPropertyInt(it.mpvProperty, it.preference(decoderPreferences).deleteAndGet())
              }
            },
          ) {
            Icon(Icons.RoundedFilled.ResetIso, stringResource(R.string.generic_reset))
          }
        }

        DebandSettings.entries.forEach { debandSettings ->
          val value by debandSettings.preference(decoderPreferences).collectAsState()
          PanelControl {
            SliderItem(
              label = stringResource(debandSettings.titleRes),
              value = value,
              valueText = value.toString(),
              onChange = {
                debandSettings.preference(decoderPreferences).set(it)
                PlaybackSession.setPropertyInt(debandSettings.mpvProperty, it)
              },
              min = debandSettings.start,
              max = debandSettings.end,
              enabled = debandSettings.mpvProperty !in configOwnedOptions,
            )
          }
        }
      }
    }
  }
}
