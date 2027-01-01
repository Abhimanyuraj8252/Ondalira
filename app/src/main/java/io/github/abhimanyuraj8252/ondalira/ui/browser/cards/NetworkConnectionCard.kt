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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkConnection
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDropdownMenu
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDropdownMenuItem
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.referenceSelectedColor
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

/**
 * Saved-server row from the Core Workspace Network board: protocol tile, bold name, muted
 * address, a status dot with its label and an overflow menu, all in one compact card.
 * Tapping the row connects (or browses when already connected).
 */
@Composable
fun NetworkConnectionCard(
  connection: NetworkConnection,
  onConnect: (NetworkConnection) -> Unit,
  onDisconnect: (NetworkConnection) -> Unit,
  onEdit: (NetworkConnection) -> Unit,
  onDelete: (NetworkConnection) -> Unit,
  onBrowse: (NetworkConnection) -> Unit,
  onAutoConnectChange: (NetworkConnection, Boolean) -> Unit,
  modifier: Modifier = Modifier,
  isConnected: Boolean = false,
  isConnecting: Boolean = false,
  error: String? = null,
) {
  var showOptions by remember { mutableStateOf(false) }
  val cs = MaterialTheme.colorScheme
  val status =
    when {
      isConnecting -> R.string.ui_connecting
      isConnected -> R.string.network_server_connected
      error != null -> R.string.network_server_connection_error
      else -> R.string.network_server_disconnected
    }
  val statusColor =
    when {
      isConnected -> Color(0xFF3FB96B)
      error != null -> cs.error
      isConnecting -> referenceSelectedColor()
      else -> cs.onSurfaceVariant.copy(alpha = 0.55f)
    }
  val address =
    buildString {
      append(connection.protocol.displayName.lowercase())
      append("://")
      append(connection.host)
      append(':')
      append(connection.port)
      if (connection.path.isNotBlank() && connection.path != "/") append(connection.path)
    }

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .clickable(enabled = !isConnecting) {
          if (isConnected) onBrowse(connection) else onConnect(connection)
        },
    shape = RoundedCornerShape(24.dp),
    color = OndaliraSurface.cardColor(elevated = isConnected),
    border = OndaliraSurface.cardBorder(selected = isConnected),
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = OndaliraSurface.softAccentPillColor(referenceSelectedColor()),
          modifier = Modifier.size(48.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.FolderOpen,
              contentDescription = null,
              tint = referenceSelectedColor(),
              modifier = Modifier.size(23.dp),
            )
          }
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            connection.name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            address,
            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
            color = cs.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
        if (isConnecting) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(statusColor))
            Text(
              text = stringResource(status),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = if (isConnected || error != null) statusColor else cs.onSurfaceVariant,
              maxLines = 1,
              softWrap = false,
            )
          }
        }
        Box {
          IconButton(onClick = { showOptions = true }, modifier = Modifier.size(40.dp)) {
            Icon(
              Icons.RoundedFilled.MoreVert,
              contentDescription = stringResource(R.string.network_server_actions),
              modifier = Modifier.size(20.dp),
              tint = cs.onSurfaceVariant,
            )
          }
          val menuSize = if (isConnected) 4 else 3
          AppDropdownMenu(showOptions, onDismissRequest = { showOptions = false }) {
            AppDropdownMenuItem(
              text = { Text(stringResource(R.string.ui_edit)) },
              index = 0,
              itemCount = menuSize,
              onClick = {
                showOptions = false
                onEdit(connection)
              },
            )
            AppDropdownMenuItem(
              text = { Text(stringResource(R.string.ui_connect_automatically_on_app_launch)) },
              trailingIcon = { Checkbox(checked = connection.autoConnect, onCheckedChange = null) },
              selected = connection.autoConnect,
              index = 1,
              itemCount = menuSize,
              onClick = {
                showOptions = false
                onAutoConnectChange(connection, !connection.autoConnect)
              },
            )
            if (isConnected) {
              AppDropdownMenuItem(
                text = { Text(stringResource(R.string.ui_disconnect)) },
                index = 2,
                itemCount = menuSize,
                onClick = {
                  showOptions = false
                  onDisconnect(connection)
                },
              )
            }
            AppDropdownMenuItem(
              text = { Text(stringResource(R.string.delete), color = cs.error) },
              index = menuSize - 1,
              itemCount = menuSize,
              onClick = {
                showOptions = false
                onDelete(connection)
              },
            )
          }
        }
      }
      if (error != null) {
        Text(
          error,
          style = MaterialTheme.typography.bodySmall,
          color = cs.error,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}
