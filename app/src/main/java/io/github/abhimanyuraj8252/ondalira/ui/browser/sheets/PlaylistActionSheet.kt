/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.sheets

import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.ResponsiveBottomSheet
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.AddXtreamPlaylistDialog
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.utils.media.SharedUrlExtractor
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistActionSheet(
  isOpen: Boolean,
  onDismiss: () -> Unit,
  onCreatePlaylist: suspend (String) -> Long,
  onCreateM3UPlaylistFromFile: suspend (Uri) -> Result<Long>,
  onCreateZipPlaylist: suspend (Uri) -> Result<Long>,
  onCreateM3UPlaylist: suspend (String, String?) -> Result<Long>,
  onCreateXtreamPlaylist: suspend (String, String, String) -> Result<Long>,
  context: android.content.Context,
  modifier: Modifier = Modifier,
  savedXtreamServerUrls: List<String> = emptyList(),
  existingPlaylistNames: List<String> = emptyList(),
) {
  var showCreateDialog by remember { mutableStateOf(false) }
  var showM3UDialog by remember { mutableStateOf(false) }
  var showXtreamDialog by remember { mutableStateOf(false) }
  val zipScope = rememberCoroutineScope()
  var zipImportJob by remember { mutableStateOf<Job?>(null) }
  var isImportingZip by remember { mutableStateOf(false) }
  val zipPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null && !isImportingZip) {
        isImportingZip = true
        zipImportJob =
          zipScope.launch {
            try {
              onCreateZipPlaylist(uri)
                .onSuccess {
                  io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                    .makeText(
                      context,
                      io.github.abhimanyuraj8252.ondalira.R.string.playlist_zip_import_success,
                      io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                    ).show()
                  onDismiss()
                }.onFailure {
                  io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                    .makeText(
                      context,
                      io.github.abhimanyuraj8252.ondalira.R.string.playlist_zip_import_failed,
                      io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
                    ).show()
                }
            } finally {
              isImportingZip = false
            }
          }
      }
    }
  val folderPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
      if (uri != null) {
        runCatching {
          context.contentResolver.takePersistableUriPermission(
            uri,
            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
          )
        }.onSuccess {
          io.github.abhimanyuraj8252.ondalira.utils.media.MediaLibraryEvents
            .notifyChanged()
          onDismiss()
        }.onFailure { error ->
          io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
            .makeText(
              context,
              context.getString(
                io.github.abhimanyuraj8252.ondalira.R.string.playlist_local_access_failed,
                error.localizedMessage.orEmpty(),
              ),
              io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
            ).show()
        }
      }
    }

  if (!isOpen) return

  ResponsiveBottomSheet(
    onDismissRequest = {
      zipImportJob?.cancel()
      onDismiss()
    },
    modifier = modifier,
    title =
      androidx.compose.ui.res
        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_playlist_options),
    leadingIcon = Icons.RoundedFilled.PlaylistPlay,
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
          .verticalScroll(rememberScrollState())
          .padding(top = 12.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Card(
        shape = AppShapeScale.large,
        onClick = {
          zipPickerLauncher.launch(
            arrayOf("application/zip", "application/x-zip-compressed", "application/x-zip", "application/octet-stream"),
          )
        },
        enabled = !isImportingZip,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.RoundedFilled.FolderZip,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_add_zip),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
          )
        }
        if (isImportingZip) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
      }

      // Action cards
      Card(
        shape = AppShapeScale.large,
        onClick = {
          showCreateDialog = true
        },
        modifier = Modifier.fillMaxWidth(),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
          ),
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.PlaylistAdd,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_create_empty),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create_a_new_blank_playlist),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Card(
        shape = AppShapeScale.large,
        onClick = {
          showM3UDialog = true
        },
        modifier = Modifier.fillMaxWidth(),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
          ),
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Link,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_add_playlist_from_url),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text =
                androidx.compose.ui.res.stringResource(
                  io.github.abhimanyuraj8252.ondalira.R.string.ui_import_a_playlist_from_a_web_url,
                ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Card(
        shape = AppShapeScale.large,
        onClick = { showXtreamDialog = true },
        modifier = Modifier.fillMaxWidth(),
        colors =
          CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Tv,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_xtream_add_action),
              style = MaterialTheme.typography.bodyLarge,
              fontWeight = FontWeight.Medium,
            )
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_xtream_add_action_description),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      Card(
        shape = AppShapeScale.large,
        onClick = { folderPickerLauncher.launch(null) },
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(16.dp),
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            Icons.RoundedFilled.Folder,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp),
          )
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_add_local_folder),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }

  // Create Playlist Dialog
  if (showCreateDialog) {
    val coroutineScope = rememberCoroutineScope()
    io.github.abhimanyuraj8252.ondalira.ui.browser.playlist.PlaylistNameDialog(
      title =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create_playlist),
      initialName = "",
      confirmLabel =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create),
      existingNames = existingPlaylistNames,
      onDismiss = { showCreateDialog = false },
      onConfirm = { name ->
        coroutineScope.launch {
          try {
            val id = onCreatePlaylist(name)
            if (id > 0) {
              io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                .makeText(
                  context,
                  context.getString(io.github.abhimanyuraj8252.ondalira.R.string.ui_playlist_created_successfully),
                  io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                ).show()
              showCreateDialog = false
              onDismiss()
            } else {
              io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                .makeText(
                  context,
                  context.getString(io.github.abhimanyuraj8252.ondalira.R.string.playlist_name_taken),
                  io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
                ).show()
            }
          } catch (e: Exception) {
            io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
              .makeText(
                context,
                "Failed to create playlist: ${e.message}",
                io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
              ).show()
          }
        }
      },
    )
  }

  // M3U Playlist Dialog
  if (showM3UDialog) {
    var playlistUrl by remember { mutableStateOf("") }
    var playlistUserAgent by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()

    // File picker launcher
    val filePickerLauncher =
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
      ) { uri: Uri? ->
        uri?.let {
          val permissionGranted =
            runCatching {
              context.contentResolver.takePersistableUriPermission(
                it,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
              )
            }.onFailure { error ->
              io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                .makeText(
                  context,
                  context.getString(
                    io.github.abhimanyuraj8252.ondalira.R.string.playlist_local_access_failed,
                    error.localizedMessage.orEmpty(),
                  ),
                  io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
                ).show()
            }.isSuccess
          if (!permissionGranted) return@rememberLauncherForActivityResult
          isLoading = true
          coroutineScope.launch {
            val result = onCreateM3UPlaylistFromFile(it)
            result
              .onSuccess {
                io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                  .makeText(
                    context,
                    context.getString(io.github.abhimanyuraj8252.ondalira.R.string.playlist_add_success),
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                  ).show()
                showM3UDialog = false
                onDismiss()
              }.onFailure { error ->
                io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                  .makeText(
                    context,
                    "Failed to add M3U playlist: ${error.message}",
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
                  ).show()
              }
            isLoading = false
          }
        }
      }

    AppAlertDialog(
      onDismissRequest = { showM3UDialog = false },
      title = {
        Text(
          text =
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_add_remote_title),
          style = MaterialTheme.typography.headlineSmall,
        )
      },
      text = {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
          verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = playlistUrl,
              onValueChange = { playlistUrl = it },
              label = {
                Text(
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_url_label),
                )
              },
              singleLine = false,
              maxLines = 3,
              modifier = Modifier.fillMaxWidth(),
              enabled = !isLoading,
            )

            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(
                    if (io.github.abhimanyuraj8252.ondalira.BuildConfig.ENABLE_YTDLP) {
                      io.github.abhimanyuraj8252.ondalira.R.string.playlist_remote_url_hint
                    } else {
                      io.github.abhimanyuraj8252.ondalira.R.string.playlist_url_hint
                    },
                  ),
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
              value = playlistUserAgent,
              onValueChange = { playlistUserAgent = it },
              label = {
                Text(
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_custom_user_agent_optional),
                )
              },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
              enabled = !isLoading,
            )

            // OR divider
            Row(
              modifier = Modifier.fillMaxWidth(),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              androidx.compose.material3.HorizontalDivider(modifier = Modifier.weight(1f))
              Text(
                text =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_or),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              androidx.compose.material3.HorizontalDivider(modifier = Modifier.weight(1f))
            }

            // Local file picker button
            OutlinedButton(
              shape = AppShapeScale.large,
              onClick = {
                filePickerLauncher.launch(arrayOf("*/*"))
              },
              enabled = !isLoading,
              modifier = Modifier.fillMaxWidth(),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.FolderOpen,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_choose_local_m3u_file),
              )
            }

            if (isLoading) {
              Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center,
              ) {
                androidx.compose.material3.CircularProgressIndicator(
                  modifier = Modifier.size(32.dp),
                )
              }
            }
          }
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showM3UDialog = false },
          shape = MaterialTheme.shapes.extraLarge,
        ) {
          Text(
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.generic_cancel),
          )
        }
      },
      confirmButton = {
        TextButton(
          onClick = {
            val normalizedPlaylistUrl = SharedUrlExtractor.normalizeInput(playlistUrl)
            if (normalizedPlaylistUrl.isNotBlank()) {
              isLoading = true
              coroutineScope.launch {
                val result =
                  onCreateM3UPlaylist(
                    normalizedPlaylistUrl,
                    playlistUserAgent.trim().takeIf { it.isNotEmpty() },
                  )
                result
                  .onSuccess {
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                      .makeText(
                        context,
                        context.getString(io.github.abhimanyuraj8252.ondalira.R.string.playlist_import_success),
                        io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                      ).show()
                    showM3UDialog = false
                    onDismiss()
                  }.onFailure { error ->
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                      .makeText(
                        context,
                        context.getString(
                          io.github.abhimanyuraj8252.ondalira.R.string.playlist_import_error,
                          error.message ?: context.getString(io.github.abhimanyuraj8252.ondalira.R.string.generic_unknown_error),
                        ),
                        io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_LONG,
                      ).show()
                  }
                isLoading = false
              }
            }
          },
          enabled = playlistUrl.isNotBlank() && !isLoading,
          shape = MaterialTheme.shapes.extraLarge,
        ) {
          Text(
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_add_from_url),
          )
        }
      },
    )
  }

  AddXtreamPlaylistDialog(
    isOpen = showXtreamDialog,
    savedServerUrls = savedXtreamServerUrls,
    onDismiss = { showXtreamDialog = false },
    onImported = {
      showXtreamDialog = false
      onDismiss()
    },
    onCreateXtreamPlaylist = onCreateXtreamPlaylist,
  )
}
