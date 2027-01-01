/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.cards

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkProtocol
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale

/**
 * Quiet label identifying where a video comes from, followed by its path on the card.
 *
 * The chip surface and text come from the theme (secondaryContainer) so it never shouts over the
 * artwork in any theme; [color] survives only as a small identity dot, so the same source keeps
 * the same hue across the app without a saturated block behind the text.
 */
@Composable
fun SourceChip(
  label: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .widthIn(max = 180.dp)
        .background(MaterialTheme.colorScheme.secondaryContainer, AppShapeScale.small)
        .padding(horizontal = 8.dp, vertical = 4.dp),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier
          .size(7.dp)
          .background(color, CircleShape),
    )
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

/**
 * A null [protocol] is a local file, unless [isNetwork] says the entry came from a share we can no
 * longer name — an entry whose connection row is gone must not be painted as local.
 */
fun sourceChipColor(
  protocol: NetworkProtocol?,
  isNetwork: Boolean = false,
): Color =
  when (protocol) {
    NetworkProtocol.WEBDAV -> Color(0xFF1E88E5)
    NetworkProtocol.SMB -> Color(0xFF8E24AA)
    NetworkProtocol.FTP -> Color(0xFFF4511E)
    NetworkProtocol.SFTP -> Color(0xFF00897B)
    NetworkProtocol.DLNA -> Color(0xFF5E35B1)
    null -> if (isNetwork) Color(0xFF607D8B) else Color(0xFF2E7D32)
  }
