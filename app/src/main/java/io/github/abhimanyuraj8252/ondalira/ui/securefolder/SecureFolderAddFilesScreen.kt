/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.securefolder

import android.app.Application
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.database.repository.SecureFolderRepository
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.media.model.VideoFolder
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.SecureFolderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.FolderCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.VideoCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.rememberVideoCardUiConfig
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserBottomActionButton
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.FolderSortDialog
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.VideoSortDialog
import io.github.abhimanyuraj8252.ondalira.ui.browser.folderlist.FolderListViewModel
import io.github.abhimanyuraj8252.ondalira.ui.browser.selection.rememberSelectionManager
import io.github.abhimanyuraj8252.ondalira.ui.browser.states.EmptyState
import io.github.abhimanyuraj8252.ondalira.ui.browser.videolist.VideoListViewModel
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.wallpaperAwareBackgroundColor
import io.github.abhimanyuraj8252.ondalira.ui.utils.BottomOverlayAwareScreen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.utils.sort.SortUtils
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast

/**
 * In-app file picker for the Secure Folder: browse storage folders (same folder browsing/sort
 * experience as [io.github.abhimanyuraj8252.ondalira.ui.browser.folderlist.FolderListScreen]), drill into one and
 * multi-select videos using the app's own [rememberSelectionManager] + [BrowserTopBar] (same as
 * [io.github.abhimanyuraj8252.ondalira.ui.browser.videolist.VideoListScreen]), then move them in — all without
 * leaving the Secure Folder flow. The actual move reuses [SecureFolderRepository.moveIn] and the
 * existing [SecureConfirmDialog] / [SecureFolderProgressDialog] flow.
 */
@Serializable
data object SecureFolderAddFilesScreen : BottomOverlayAwareScreen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val application = context.applicationContext as Application
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()

    val secureFolderRepository = koinInject<SecureFolderRepository>()
    val secureFolderPreferences = koinInject<SecureFolderPreferences>()
    val browserPreferences = koinInject<BrowserPreferences>()
    val videoCardUiConfig = rememberVideoCardUiConfig()
    val showSubtitleIndicator by browserPreferences.showSubtitleIndicator.collectAsState()
    val videoListState = rememberLazyListState()

    // Folder list step (mirrors FolderListScreen's browsing + sort)
    val folderListViewModel: FolderListViewModel =
      viewModel(factory = FolderListViewModel.factory(application))
    val videoFolders by folderListViewModel.videoFolders.collectAsState()
    val folderSortType by browserPreferences.folderSortType.collectAsState()
    val folderSortOrder by browserPreferences.folderSortOrder.collectAsState()
    val sortedFolders =
      remember(videoFolders, folderSortType, folderSortOrder) {
        SortUtils.sortFolders(videoFolders, folderSortType, folderSortOrder)
      }

    var selectedFolder by remember { mutableStateOf<VideoFolder?>(null) }
    val folder = selectedFolder

    var sortDialogOpen by remember { mutableStateOf(false) }
    var confirmOpen by remember { mutableStateOf(false) }
    var progressOpen by remember { mutableStateOf(false) }
    val progress by secureFolderRepository.progress.collectAsState()

    // Video list step (mirrors VideoListScreen's browsing, sort and selection)
    val videoListViewModel: VideoListViewModel? =
      if (folder != null) {
        viewModel(
          key = "SecureFolderAddFilesVideos_${folder.bucketId}",
          factory = VideoListViewModel.factory(application, folder.bucketId),
        )
      } else {
        null
      }
    val currentVideos: List<Video> =
      if (videoListViewModel != null) {
        videoListViewModel.videos.collectAsState().value
      } else {
        emptyList()
      }
    val videoSortType by browserPreferences.videoSortType.collectAsState()
    val videoSortOrder by browserPreferences.videoSortOrder.collectAsState()
    val sortedVideos =
      remember(currentVideos, videoSortType, videoSortOrder) {
        SortUtils.sortVideos(currentVideos, videoSortType, videoSortOrder)
      }

    val selectionManager =
      if (folder != null) {
        key(folder.bucketId) {
          rememberSelectionManager(
            items = sortedVideos,
            getId = { it.id },
            onDeleteItems = { _, _ -> 0 to 0 },
          )
        }
      } else {
        null
      }

    fun addSelectedToSecureFolder() {
      val videos = selectionManager?.getSelectedItems() ?: emptyList()
      if (videos.isEmpty()) return
      progressOpen = true
      scope.launch {
        val result = secureFolderRepository.moveIn(context, videos)
        progressOpen = false
        result
          .onSuccess { batch ->
            val message =
              if (batch.failedIds.isEmpty()) {
                resources.getString(R.string.secure_folder_moved_success, batch.succeededIds.size)
              } else {
                resources.getString(R.string.secure_folder_moved_partial, batch.succeededIds.size, batch.failedIds.size)
              }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
          }.onFailure { error ->
            Toast.error(
              context,
              resources.getString(
                R.string.secure_folder_move_failed_details,
                error.localizedMessage ?: resources.getString(R.string.generic_unknown_error),
              ),
            )
          }
        if (result.isSuccess) {
          selectionManager?.clear()
          backstack.popSafely()
        }
      }
    }

    // Leaving the screen is the navigation host's Back, so the gesture can preview it.
    BackHandler(enabled = selectionManager?.isInSelectionMode == true || folder != null) {
      when {
        selectionManager?.isInSelectionMode == true -> selectionManager.clear()
        else -> selectedFolder = null
      }
    }

    val selectedCount = selectionManager?.selectedCount ?: 0
    val contentPadding = PaddingValues(bottom = if (selectedCount > 0) 0.dp else LocalNavigationBarHeight.current)

    Scaffold(
      containerColor = wallpaperAwareBackgroundColor(),
      topBar = {
        if (folder == null) {
          BrowserTopBar(
            title = stringResource(R.string.secure_folder_add_files_title),
            isInSelectionMode = false,
            selectedCount = 0,
            totalCount = sortedFolders.size,
            onCancelSelection = {},
            onBackClick = { backstack.popSafely() },
            onSortClick = { sortDialogOpen = true },
          )
        } else {
          BrowserTopBar(
            title = folder.name,
            isInSelectionMode = selectionManager?.isInSelectionMode == true,
            selectedCount = selectionManager?.selectedCount ?: 0,
            totalCount = sortedVideos.size,
            onCancelSelection = { selectionManager?.clear() },
            onBackClick = { selectedFolder = null },
            onSortClick = { sortDialogOpen = true },
            onSelectAll = { selectionManager?.selectAll() },
            onInvertSelection = { selectionManager?.invertSelection() },
            onDeselectAll = { selectionManager?.clear() },
          )
        }
      },
      bottomBar = {
        if (selectedCount > 0) {
          BrowserBottomActionButton(stringResource(R.string.secure_folder_add_files_button, selectedCount)) {
            if (secureFolderPreferences.dontAskBeforeMove.get()) {
              addSelectedToSecureFolder()
            } else {
              confirmOpen = true
            }
          }
        }
      },
    ) { padding ->
      if (folder == null) {
        if (sortedFolders.isEmpty()) {
          EmptyState(
            icon = Icons.RoundedFilled.Folder,
            title = stringResource(R.string.secure_folder_add_files_empty_title),
            message = stringResource(R.string.secure_folder_add_files_empty_message),
            modifier = Modifier.padding(padding),
          )
        } else {
          LazyColumn(
            modifier = Modifier.padding(padding),
            contentPadding = contentPadding,
          ) {
            items(
              items = sortedFolders,
              key = { it.bucketId },
              contentType = { "folder" },
            ) { videoFolder ->
              FolderCard(
                folder = videoFolder,
                onClick = { selectedFolder = videoFolder },
                onThumbClick = { selectedFolder = videoFolder },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
              )
            }
          }
        }
      } else if (sortedVideos.isEmpty()) {
        EmptyState(
          icon = Icons.RoundedFilled.Folder,
          title = stringResource(R.string.secure_folder_add_files_empty_title),
          message = stringResource(R.string.secure_folder_add_files_empty_message),
          modifier = Modifier.padding(padding),
        )
      } else {
        LazyColumn(
          state = videoListState,
          modifier = Modifier.padding(padding),
          contentPadding = contentPadding,
        ) {
          items(
            items = sortedVideos,
            key = { it.id },
            contentType = { "video" },
          ) { video: Video ->
            VideoCard(
              video = video,
              isSelected = selectionManager?.isSelected(video) == true,
              onClick = { selectionManager?.toggle(video) },
              onThumbClick = { selectionManager?.toggle(video) },
              onLongClick = { selectionManager?.handleLongClick(video) },
              uiConfig = videoCardUiConfig,
              showSubtitleIndicator = showSubtitleIndicator,
              modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
          }
        }
      }
    }

    if (folder == null) {
      FolderSortDialog(
        isOpen = sortDialogOpen,
        onDismiss = { sortDialogOpen = false },
        sortType = folderSortType,
        sortOrder = folderSortOrder,
        onSortTypeChange = { browserPreferences.folderSortType.set(it) },
        onSortOrderChange = { browserPreferences.folderSortOrder.set(it) },
        embeddedAlbumView = true,
        pickerMode = true,
        fixedLayoutMode = io.github.abhimanyuraj8252.ondalira.preferences.MediaLayoutMode.LIST,
      )
    } else {
      VideoSortDialog(
        isOpen = sortDialogOpen,
        onDismiss = { sortDialogOpen = false },
        sortType = videoSortType,
        sortOrder = videoSortOrder,
        onSortTypeChange = { browserPreferences.videoSortType.set(it) },
        onSortOrderChange = { browserPreferences.videoSortOrder.set(it) },
        enableViewModeOptions = false,
        pickerMode = true,
        fixedLayoutMode = io.github.abhimanyuraj8252.ondalira.preferences.MediaLayoutMode.LIST,
      )
    }

    SecureConfirmDialog(
      isOpen = confirmOpen,
      title = stringResource(R.string.secure_folder_move_items_title, selectionManager?.selectedCount ?: 0),
      subtitle = stringResource(R.string.secure_folder_move_items_subtitle),
      dontAskAgain = secureFolderPreferences.dontAskBeforeMove,
      onConfirm = {
        confirmOpen = false
        addSelectedToSecureFolder()
      },
      onDismiss = { confirmOpen = false },
    )

    SecureFolderProgressDialog(
      isOpen = progressOpen,
      progress = progress,
      label = stringResource(R.string.secure_folder_moving_progress),
      onCancel = { secureFolderRepository.cancelOperation() },
    )
  }
}
