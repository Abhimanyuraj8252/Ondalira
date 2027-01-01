/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheetSearchField
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalPlayerGlassSurfaceActive
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets.playerSheetSelectionColor
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast

@Composable
fun AddToPlaylistDialog(
  isOpen: Boolean,
  candidates: List<PlaylistAddCandidate> = emptyList(),
  onDismiss: () -> Unit,
  onSuccess: () -> Unit,
  isJellyfin: Boolean = false,
  modifier: Modifier = Modifier,
  onItemsAdded: () -> Unit = {},
  videos: List<Video> = emptyList(),
  usePlayerSheet: Boolean = false,
) {
  val viewModel: AddToPlaylistViewModel = viewModel()
  val playlistOptions by viewModel.playlistOptions.collectAsState()
  val isLoading by viewModel.isLoading.collectAsState()
  val scope = rememberCoroutineScope()
  var showCreateDialog by rememberSaveable(isOpen) { mutableStateOf(false) }
  var query by rememberSaveable(isOpen) { mutableStateOf("") }
  var submittingId by rememberSaveable(isOpen) { mutableStateOf<String?>(null) }
  val context = LocalContext.current
  val resources = androidx.compose.ui.platform.LocalResources.current
  val resolvedCandidates =
    remember(candidates, videos) {
      if (candidates.isNotEmpty()) candidates else videos.toPlaylistCandidates()
    }
  val isAudio = remember(resolvedCandidates) { resolvedCandidates.firstOrNull()?.isAudio == true }
  val compatibleCandidates =
    remember(resolvedCandidates, isAudio) {
      resolvedCandidates.filter { it.isAudio == isAudio }
    }
  val filteredOptions =
    remember(playlistOptions, query) {
      val normalized = query.trim()
      if (normalized.isEmpty()) {
        playlistOptions
      } else {
        playlistOptions.filter { option ->
          option.name.contains(normalized, ignoreCase = true)
        }
      }
    }
  val candidateCountText =
    pluralStringResource(
      if (isAudio) R.plurals.playlist_picker_song_count else R.plurals.playlist_picker_video_count,
      compatibleCandidates.size,
      compatibleCandidates.size,
    )

  androidx.compose.runtime.LaunchedEffect(isOpen, isAudio, isJellyfin) {
    if (isOpen) {
      viewModel.loadPlaylists(isAudio = isAudio, isJellyfin = isJellyfin)
    }
  }

  if (!isOpen) return

  if (showCreateDialog) {
    io.github.abhimanyuraj8252.ondalira.ui.browser.playlist.PlaylistNameDialog(
      title =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create_new_playlist),
      initialName = "",
      confirmLabel =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create),
      existingNames = playlistOptions.map { it.name },
      onDismiss = { showCreateDialog = false },
      onConfirm = { name ->
        if (submittingId != null || compatibleCandidates.isEmpty()) return@PlaylistNameDialog
        submittingId = "new"
        scope.launch {
          try {
            val added =
              viewModel.createAndAdd(name, compatibleCandidates, isJellyfin = isJellyfin).getOrThrow()
            val message =
              resources.getString(
                if (isAudio) R.string.playlist_add_songs_success else R.string.playlist_add_videos_success,
                added,
              )
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            showCreateDialog = false
            onItemsAdded()
            onSuccess()
            onDismiss()
          } catch (cancelled: CancellationException) {
            throw cancelled
          } catch (_: Exception) {
            submittingId = null
            Toast.makeText(context, R.string.playlist_add_failed, Toast.LENGTH_SHORT).show()
          }
        }
      },
    )
    return
  }

  AppPickerSheet(
    onDismissRequest = onDismiss,
    title =
      androidx.compose.ui.res
        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_add_to_playlist),
    subtitle = candidateCountText,
    warning =
      if (compatibleCandidates.isEmpty()) {
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_no_compatible_items)
      } else {
        null
      },
    scrollContent = false,
    usePlayerSheet = usePlayerSheet,
    actions = {
      TextButton(onClick = onDismiss, enabled = submittingId == null) {
        Text(
          androidx.compose.ui.res
            .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.generic_cancel),
          fontWeight = FontWeight.Medium,
        )
      }
    },
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      OutlinedButton(
        onClick = { showCreateDialog = true },
        enabled = compatibleCandidates.isNotEmpty() && submittingId == null,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Add,
          contentDescription = null,
          modifier = Modifier.size(20.dp),
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
          text =
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create_new_playlist),
          fontWeight = FontWeight.Medium,
        )
      }

      PlayerSheetSearchField(
        query = query,
        onQueryChange = { query = it },
        placeholder =
          androidx.compose.ui.res
            .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_search_hint),
      )

      when {
        isLoading -> {
          Box(
            modifier = Modifier.fillMaxWidth().height(160.dp),
            contentAlignment = Alignment.Center,
          ) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp))
          }
        }
        filteredOptions.isNotEmpty() -> {
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_existing_playlists),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
          ) {
            items(filteredOptions, key = { it.id }) { option ->
              PlaylistItemCard(
                option = option,
                enabled = submittingId == null && compatibleCandidates.isNotEmpty(),
                isWorking = submittingId == option.id,
                onClick = {
                  if (submittingId != null || compatibleCandidates.isEmpty()) return@PlaylistItemCard
                  submittingId = option.id
                  scope.launch {
                    try {
                      val added =
                        viewModel.addToPlaylist(option, compatibleCandidates, isJellyfin = isJellyfin).getOrThrow()
                      val message =
                        if (added == 0) {
                          resources.getString(R.string.playlist_all_already_added)
                        } else {
                          resources.getString(
                            if (isAudio) R.string.playlist_add_songs_success else R.string.playlist_add_videos_success,
                            added,
                          )
                        }
                      Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                      onItemsAdded()
                      onSuccess()
                      onDismiss()
                    } catch (cancelled: CancellationException) {
                      throw cancelled
                    } catch (_: Exception) {
                      submittingId = null
                      Toast.makeText(context, R.string.playlist_add_failed, Toast.LENGTH_SHORT).show()
                    }
                  }
                },
              )
            }
          }
        }
        query.isNotBlank() ->
          EmptyPlaylistsMessage(
            title =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_search_empty),
            subtitle =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.playlist_search_empty_hint),
          )
        else -> EmptyPlaylistsMessage()
      }
    }
  }
}

@Composable
private fun PlaylistItemCard(
  option: PlaylistOption,
  enabled: Boolean,
  isWorking: Boolean,
  onClick: () -> Unit,
) {
  Card(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(AppShapeScale.medium)
        .clickable(enabled = enabled, onClick = onClick)
        .alpha(if (enabled || isWorking) 1f else 0.55f),
    shape = AppShapeScale.medium,
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (LocalPlayerGlassSurfaceActive.current) {
            playerSheetSelectionColor(isWorking)
          } else {
            MaterialTheme.colorScheme.surfaceVariant
          },
      ),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      if (isWorking) {
        CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
      } else {
        Surface(
          shape = AppShapeScale.medium,
          color = MaterialTheme.colorScheme.secondaryContainer,
          contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
          Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(
              imageVector = Icons.RoundedFilled.PlaylistPlay,
              contentDescription = null,
              modifier = Modifier.size(22.dp),
            )
          }
        }
      }
      Spacer(modifier = Modifier.width(12.dp))
      Column(
        modifier = Modifier.weight(1f),
      ) {
        Text(
          text = option.name,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
          text = pluralStringResource(R.plurals.playlist_item_count_value, option.itemCount, option.itemCount),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }
  }
}

@Composable
private fun EmptyPlaylistsMessage(
  title: String =
    androidx.compose.ui.res
      .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_no_playlists_yet),
  subtitle: String =
    androidx.compose.ui.res
      .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_create_your_first_playlist_above),
) {
  Card(
    modifier = Modifier.fillMaxWidth(),
    shape = AppShapeScale.medium,
    colors =
      CardDefaults.cardColors(
        containerColor =
          if (LocalPlayerGlassSurfaceActive.current) {
            playerSheetSelectionColor(false)
          } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
          },
      ),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Surface(
        shape = AppShapeScale.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
      ) {
        Box(modifier = Modifier.size(56.dp), contentAlignment = Alignment.Center) {
          Icon(
            imageVector = Icons.RoundedFilled.PlaylistAdd,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
          )
        }
      }
      Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
  }
}
