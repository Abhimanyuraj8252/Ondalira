/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.gyrolet.mpvrx.ui.icons.AnimatedIcon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.utils.rememberAppHaptics

@Composable
fun IconSwitch(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val haptics = rememberAppHaptics()
  val cs = MaterialTheme.colorScheme
  Switch(
    checked = checked,
    onCheckedChange =
      onCheckedChange?.let { callback ->
        { value ->
          if (value != checked) {
            callback(value)
            haptics.selection(value)
          }
        }
      },
    modifier = modifier,
    enabled = enabled,
    colors =
      SwitchDefaults.colors(
        checkedThumbColor = cs.onPrimary,
        checkedTrackColor = cs.primary,
        checkedBorderColor = cs.primary,
        checkedIconColor = cs.primary,
        uncheckedThumbColor = cs.onSurfaceVariant,
        uncheckedTrackColor = cs.surfaceContainerHighest,
        uncheckedBorderColor = cs.outlineVariant.copy(alpha = 0.55f),
        uncheckedIconColor = cs.surfaceContainerHighest,
      ),
    thumbContent = {
      AnimatedIcon(
        imageVector = if (checked) Icons.RoundedFilled.Check else Icons.RoundedFilled.Close,
        contentDescription = null,
        modifier = Modifier.size(SwitchDefaults.IconSize),
      )
    },
  )
}
