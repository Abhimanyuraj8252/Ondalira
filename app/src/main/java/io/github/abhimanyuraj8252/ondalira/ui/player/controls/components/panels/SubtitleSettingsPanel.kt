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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.TrackShape
import io.github.abhimanyuraj8252.ondalira.ui.player.PlayerViewModel
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing

@Composable
fun SubtitleSettingsPanel(
  viewModel: PlayerViewModel,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  PlaybackPanel(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    header = {
      PlaybackPanelHeader(
        title = stringResource(R.string.player_sheets_subtitles_settings_title),
        onDismissRequest = onDismissRequest,
      )
    },
  ) {
    Column(
      Modifier.fillMaxWidth().padding(MaterialTheme.spacing.medium),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SubtitleSettingsTypographyCard(
        viewModel = viewModel,
        modifier = Modifier.fillMaxWidth(),
        shape = TrackShape,
      )
      SubtitleSettingsColorsCard(
        viewModel = viewModel,
        modifier = Modifier.fillMaxWidth(),
        shape = TrackShape,
      )
      SubtitlesMiscellaneousCard(modifier = Modifier.fillMaxWidth(), shape = TrackShape)
    }
  }
}
