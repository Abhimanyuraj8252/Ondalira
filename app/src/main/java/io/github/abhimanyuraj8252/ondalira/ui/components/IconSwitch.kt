/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.abhimanyuraj8252.ondalira.ui.icons.AnimatedIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics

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
        // Unchecked must read at a glance on pale light surfaces too:
        // strong border + tinted track + solid thumb (was outlineVariant at
        // 55% over surfaceContainerHighest, which vanished in light mode).
        uncheckedThumbColor = cs.onSurfaceVariant,
        uncheckedTrackColor = cs.onSurfaceVariant.copy(alpha = 0.22f),
        uncheckedBorderColor = cs.onSurfaceVariant,
        uncheckedIconColor = cs.surface,
        disabledCheckedThumbColor = cs.surface,
        disabledCheckedTrackColor = cs.onSurface.copy(alpha = 0.38f),
        disabledCheckedBorderColor = cs.onSurface.copy(alpha = 0.38f),
        disabledCheckedIconColor = cs.onSurface.copy(alpha = 0.6f),
        disabledUncheckedThumbColor = cs.onSurface.copy(alpha = 0.55f),
        disabledUncheckedTrackColor = cs.onSurface.copy(alpha = 0.12f),
        disabledUncheckedBorderColor = cs.onSurface.copy(alpha = 0.45f),
        disabledUncheckedIconColor = cs.surface,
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
