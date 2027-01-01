/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.playlist

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.database.repository.PlaylistNameError
import io.github.abhimanyuraj8252.ondalira.database.repository.PlaylistNamePolicy
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField

/**
 * The one create/rename playlist dialog. Validation mirrors the repository exactly via
 * [PlaylistNamePolicy], so a name this dialog accepts is a name that will persist:
 * blank, the reserved "Favorites", and duplicates within the same media type are rejected
 * inline instead of failing silently after the tap.
 *
 * [existingNames] should hold the other playlists of the same media type; [initialName]
 * doubles as the current name when renaming, so keeping it stays valid.
 */
@Composable
fun PlaylistNameDialog(
  title: String,
  initialName: String,
  confirmLabel: String,
  existingNames: Collection<String> = emptyList(),
  onConfirm: (String) -> Unit,
  onDismiss: () -> Unit,
) {
  var name by rememberSaveable(initialName) { mutableStateOf(initialName) }
  val error = PlaylistNamePolicy.validate(name, existingNames, currentName = initialName)
  val showError = error != null && (name.isNotBlank() || initialName.isNotBlank())
  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, fontWeight = FontWeight.Bold) },
    text = {
      OutlinedTextField(
        value = name,
        onValueChange = { name = it.take(PlaylistNamePolicy.MAX_LENGTH) },
        label = { Text(stringResource(R.string.ui_playlist_name)) },
        singleLine = true,
        isError = showError,
        supportingText =
          if (showError) {
            {
              Text(
                stringResource(
                  when (error) {
                    PlaylistNameError.RESERVED -> R.string.playlist_name_reserved
                    PlaylistNameError.DUPLICATE -> R.string.playlist_name_taken
                    else -> R.string.playlist_name_blank
                  },
                ),
              )
            }
          } else {
            null
          },
        modifier = Modifier.fillMaxWidth(),
      )
    },
    confirmButton = {
      TextButton(
        onClick = { onConfirm(PlaylistNamePolicy.normalize(name)) },
        enabled = error == null,
      ) { Text(confirmLabel, fontWeight = FontWeight.Bold) }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(stringResource(R.string.generic_cancel)) }
    },
  )
}
