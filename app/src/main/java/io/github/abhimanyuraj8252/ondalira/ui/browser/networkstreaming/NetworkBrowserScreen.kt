/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.networkstreaming

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.database.repository.PlaylistItemInput
import io.github.abhimanyuraj8252.ondalira.database.repository.PlaylistRepository
import io.github.abhimanyuraj8252.ondalira.domain.network.DlnaPath
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkConnection
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkFile
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkPath
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkPlaybackUri
import io.github.abhimanyuraj8252.ondalira.domain.network.NetworkProtocol
import io.github.abhimanyuraj8252.ondalira.domain.network.isNetworkImageFile
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.MediaLayoutMode
import io.github.abhimanyuraj8252.ondalira.preferences.NetworkBookmarkPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.NetworkFolderBookmark
import io.github.abhimanyuraj8252.ondalira.preferences.NetworkSortType
import io.github.abhimanyuraj8252.ondalira.preferences.SortOrder
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.pullrefresh.PullRefreshBox
import io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.MediaSelectionGridGap
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.MediaSelectionListGap
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.NetworkFolderCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.NetworkImageCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.NetworkVideoCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.mediaSelectionNeighbors
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserBottomActionButton
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.ExpressiveScrollBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.NetworkMediaType
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.fastScrollGlyph
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.AddToPlaylistDialog
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.NetworkSortDialog
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.PlaylistAddCandidate
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.FabPlacement
import io.github.abhimanyuraj8252.ondalira.ui.browser.playlist.PlaylistDetailScreen
import io.github.abhimanyuraj8252.ondalira.ui.browser.selection.rememberSelectionManager
import io.github.abhimanyuraj8252.ondalira.ui.browser.states.EmptyState
import io.github.abhimanyuraj8252.ondalira.ui.components.InlineSearchBar
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.imageviewer.ImageViewerItem
import io.github.abhimanyuraj8252.ondalira.ui.imageviewer.ImageViewerScreen
import io.github.abhimanyuraj8252.ondalira.ui.preferences.PreferencesScreen
import io.github.abhimanyuraj8252.ondalira.ui.utils.BottomOverlayAwareScreen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.ui.utils.popUpTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast
import io.github.abhimanyuraj8252.ondalira.ui.utils.NavigationBackHandler as BackHandler

@Serializable
data class NetworkBrowserScreen(
  val connectionId: Long,
  val connectionName: String,
  val currentPath: String = "/",
  val currentFolderName: String? = null,
  /**
   * When set, the browser runs as a picker for that playlist: selecting files is enabled and
   * confirming writes them via `PlaylistRepository`. Null means the normal browse/play mode.
   */
  val targetPlaylistId: Int? = null,
  /** Media type of the target playlist; decides what the picker may offer. Null outside picker use. */
  val targetPlaylistIsAudio: Boolean? = null,
) : BottomOverlayAwareScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val scope = rememberCoroutineScope()
    val browserPreferences = koinInject<BrowserPreferences>()
    val bookmarkPreferences = koinInject<NetworkBookmarkPreferences>()
    val playlistRepository = koinInject<PlaylistRepository>()

    val isPickerMode = targetPlaylistId != null

    val networkSortType by browserPreferences.networkSortType.collectAsState()
    val networkSortOrder by browserPreferences.networkSortOrder.collectAsState()
    val networkLayoutMode by browserPreferences.networkLayoutMode.collectAsState()
    val manualGridColumnsEnabled by browserPreferences.manualGridColumnsEnabled.collectAsState()
    val videoGridColumnsPortrait by browserPreferences.videoGridColumnsPortrait.collectAsState()
    val videoGridColumnsLandscape by browserPreferences.videoGridColumnsLandscape.collectAsState()
    val includeAudioInBrowser by browserPreferences.includeAudioBrowser.collectAsState()
    val includeImagesInBrowser by browserPreferences.includeImagesInBrowser.collectAsState()
    val bookmarks by bookmarkPreferences.bookmarks.collectAsState()
    val normalizedPath = remember(currentPath) { NetworkPath.from(currentPath) }
    val canBookmarkCurrentFolder = normalizedPath.segments.isNotEmpty()
    val isCurrentFolderBookmarked =
      remember(bookmarks, connectionId, normalizedPath.value) {
        bookmarkPreferences.contains(connectionId, normalizedPath.value)
      }

    val viewModel: NetworkBrowserViewModel =
      viewModel(
        key = "NetworkBrowser_${connectionId}_$currentPath",
        factory =
          NetworkBrowserViewModel.factory(
            context.applicationContext as android.app.Application,
            connectionId,
            currentPath,
          ),
      )

    val files by viewModel.files.collectAsState()
    val connection by viewModel.connection.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    val isDlna = connection?.protocol == NetworkProtocol.DLNA
    val orderedDlnaFolder = isDlna && DlnaPath.isOrderedContainer(normalizedPath)
    val showAudio = isDlna || includeAudioInBrowser

    // Keep the last successful directory listing in place on transient failures, but
    // report the failed operation rather than silently swallowing its error.
    LaunchedEffect(error, files.isNotEmpty()) {
      if (error != null && files.isNotEmpty()) {
        Toast.makeText(context, error, Toast.LENGTH_SHORT).show()
      }
    }

    // UI State
    val isRefreshing = remember { mutableStateOf(false) }
    val sortDialogOpen = rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var isSearching by rememberSaveable { mutableStateOf(false) }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(isSearching) {
      if (isSearching) focusRequester.requestFocus()
    }

    // Each resolved path has its own ViewModel. Reload when that particular
    // owner changes, including when Navigation 3 restores a previous entry.
    LaunchedEffect(viewModel) {
      viewModel.loadFiles()
    }

    LaunchedEffect(viewModel) {
      viewModel.importedPlaylistId.collect { playlistId ->
        backstack.navigateTo(PlaylistDetailScreen(playlistId))
      }
    }

    // Picker mode: what may be added is decided by the target playlist's own media type, matching
    // how the local flow filters (video.path == isAudio). Outside picker mode the browser keeps
    // following its include-audio preference.
    fun isSelectable(file: NetworkFile): Boolean =
      when (targetPlaylistIsAudio) {
        null -> file.isPlayableNetworkMedia(showAudio)
        true -> file.isPlayableNetworkAudio()
        false -> file.isPlayableNetworkVideo()
      }

    // Only the media files currently visible (search applied) are selectable, so select-all and
    // select-invert match what the user can actually see.
    val selectableVideos =
      remember(files, showAudio, searchQuery, targetPlaylistIsAudio) {
        val visible =
          if (searchQuery.isBlank()) files else files.filter { it.name.contains(searchQuery, ignoreCase = true) }
        visible.filter(::isSelectable)
      }

    // Membership set: in normal browsing the list also renders files that cannot be added to a
    // playlist (e.g. .m3u), and toggling one would count it without getSelectedItems() ever
    // returning it. Picker mode hides such files entirely (see isVisibleNetworkMedia).
    val selectablePaths = remember(selectableVideos) { selectableVideos.mapTo(mutableSetOf()) { it.path } }

    // The picker writes straight into the playlist it was opened for; the ordinary browser has no
    // target, so it collects a selection and hands it to AddToPlaylistDialog instead.
    val selectionManager =
      rememberSelectionManager(
        items = selectableVideos,
        getId = { it.path },
        onDeleteItems = { _, _ -> Pair(0, 0) },
      )
    val addToPlaylistDialogOpen = rememberSaveable { mutableStateOf(false) }

    // The manager counts the ids it holds, while getSelectedItems() resolves them against the list
    // it was given. Editing a search query can leave a selected id pointing at a file that is no
    // longer listed, so every count shown here is taken from the resolved list — otherwise the
    // bottom bar promises more files than the dialog can actually add.
    val selectedFiles = selectionManager.getSelectedItems()

    fun addSelectedToPlaylist() {
      val target = targetPlaylistId ?: return
      val selected = selectionManager.getSelectedItems()
      if (selected.isEmpty()) return
      scope.launch {
        withContext(Dispatchers.IO) {
          playlistRepository.addItemsToPlaylist(
            target,
            selected.map { file ->
              PlaylistItemInput(
                filePath = NetworkPlaybackUri.create(connectionId, file.path),
                fileName = file.name,
                // -1 means the share did not report a size.
                fileSize = file.size.takeIf { it > 0L },
              )
            },
          )
        }
        Toast
          .makeText(
            context,
            resources.getString(R.string.playlist_add_videos_success, selected.size),
            Toast.LENGTH_SHORT,
          ).show()
        // Leave the whole picker flow (this browser plus the source picker that opened it).
        backstack.popUpTo { it is PlaylistDetailScreen }
      }
    }

    // Leaving the screen is the navigation host's Back, so the gesture can preview it.
    BackHandler(enabled = isSearching || selectionManager.isInSelectionMode) {
      if (isSearching) {
        isSearching = false
        searchQuery = ""
      } else {
        selectionManager.clear()
      }
    }

    val hasBottomAction = selectedFiles.isNotEmpty()
    Scaffold(
      contentWindowInsets = FabPlacement.scaffoldInsets(),
      containerColor =
        io.github.abhimanyuraj8252.ondalira.ui.theme
          .wallpaperAwareBackgroundColor(),
      topBar = {
        if (isSearching) {
          InlineSearchBar(
            query = searchQuery,
            onQueryChange = { searchQuery = it },
            onSearch = { },
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            inputFieldModifier = Modifier.focusRequester(focusRequester),
            placeholder = {
              Text(stringResource(R.string.settings_search_title))
            },
            leadingIcon = {
              Icon(
                imageVector = Icons.RoundedFilled.Search,
                contentDescription = stringResource(R.string.settings_search_title),
              )
            },
            trailingIcon = {
              IconButton(
                onClick = {
                  isSearching = false
                  searchQuery = ""
                },
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.Close,
                  contentDescription = stringResource(R.string.generic_cancel),
                )
              }
            },
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 0.dp,
          )
        } else {
          BrowserTopBar(
            title = connectionName,
            isInSelectionMode = selectionManager.isInSelectionMode,
            selectedCount = selectedFiles.size,
            // Folders and playlist files are not selectable here, so the selectable media is the
            // only meaningful total for select-all.
            totalCount = selectableVideos.size,
            onBackClick = {
              if (selectionManager.isInSelectionMode) {
                selectionManager.clear()
              } else {
                backstack.popSafely()
              }
            },
            onCancelSelection = { selectionManager.clear() },
            onSortClick = { sortDialogOpen.value = true },
            onSearchClick = { isSearching = true },
            onSettingsClick = {
              backstack.navigateTo(PreferencesScreen)
            },
            onDeleteClick = null,
            onRenameClick = null,
            isSingleSelection = false,
            onInfoClick = null,
            onShareClick = null,
            onPlayClick = null,
            onSelectAll = { selectionManager.selectAll() },
            onInvertSelection = { selectionManager.invertSelection() },
            onDeselectAll = { selectionManager.clear() },
            additionalActions = {
              if (canBookmarkCurrentFolder) {
                IconButton(
                  onClick = {
                    bookmarkPreferences.toggle(
                      NetworkFolderBookmark(
                        connectionId = connectionId,
                        path = normalizedPath.value,
                        folderName = currentFolderName ?: normalizedPath.segments.last(),
                      ),
                    )
                  },
                ) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Star,
                    contentDescription =
                      stringResource(
                        if (isCurrentFolderBookmarked) {
                          R.string.network_bookmark_remove
                        } else {
                          R.string.network_bookmark_add
                        },
                      ),
                    tint =
                      if (isCurrentFolderBookmarked) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                      },
                  )
                }
              }
            },
          )
        }
      },
      bottomBar = {
        if (hasBottomAction) {
          BrowserBottomActionButton(
            stringResource(
              if (isPickerMode && targetPlaylistIsAudio == true) {
                R.string.playlist_add_songs_button
              } else {
                R.string.playlist_add_videos_button
              },
              selectedFiles.size,
            ),
          ) {
            if (isPickerMode) addSelectedToPlaylist() else addToPlaylistDialogOpen.value = true
          }
        }
      },
    ) { padding ->
      NetworkBrowserContent(
        files = files,
        connection = connection,
        isLoading = isLoading && files.isEmpty(),
        isRefreshing = isRefreshing,
        error = error,
        networkSortType = networkSortType,
        networkSortOrder = networkSortOrder,
        networkLayoutMode = networkLayoutMode,
        manualGridColumnsEnabled = manualGridColumnsEnabled,
        videoGridColumnsPortrait = videoGridColumnsPortrait,
        videoGridColumnsLandscape = videoGridColumnsLandscape,
        // The picker filters by the target playlist's media type inside the content (see
        // isVisibleNetworkMedia); include-audio stays the normal-browser preference and only
        // decides a picker whose playlist type is unknown, matching isSelectable above.
        includeAudio = showAudio,
        isPickerMode = isPickerMode,
        pickerIsAudio = targetPlaylistIsAudio,
        preserveServerOrder = orderedDlnaFolder,
        searchQuery = searchQuery,
        bottomClearance = if (hasBottomAction) 0.dp else LocalNavigationBarHeight.current,
        onRefresh = { viewModel.loadFiles() },
        onFolderClick = { folder ->
          backstack.navigateTo(
            NetworkBrowserScreen(
              connectionId = connectionId,
              connectionName = connectionName,
              currentPath = folder.path,
              currentFolderName = folder.name,
              targetPlaylistId = targetPlaylistId,
              targetPlaylistIsAudio = targetPlaylistIsAudio,
            ),
          )
        },
        onVideoClick = { video ->
          if (isPickerMode || selectionManager.isInSelectionMode) {
            if (video.path in selectablePaths) selectionManager.toggleFromUser(video)
          } else {
            viewModel.openMedia(video)
          }
        },
        onVideoLongClick = { video ->
          // In normal browsing playlist files are listed but cannot be added to a playlist, so
          // they must not open selection mode either. Picker mode does not list them at all.
          if (video.path in selectablePaths) selectionManager.handleLongClick(video)
        },
        isVideoSelected = { video -> selectionManager.isSelected(video) },
        // Images can never be added to a playlist, so the picker ignores the images preference;
        // forcing it off also keeps media-type badges and the hidden-images hint out of the picker.
        includeImages = !isPickerMode && includeImagesInBrowser,
        onImageClick = { image, visibleImages ->
          val index = visibleImages.indexOfFirst { it.path == image.path }
          if (index >= 0) {
            backstack.navigateTo(
              ImageViewerScreen(
                connectionId = connectionId,
                folderPath = currentPath,
                items =
                  visibleImages.map {
                    ImageViewerItem(
                      path = it.path,
                      name = it.name,
                      lastModified = it.lastModified,
                    )
                  },
                initialIndex = index,
              ),
            )
          }
        },
        modifier = Modifier.padding(padding),
      )

      if (!isPickerMode) {
        AddToPlaylistDialog(
          isOpen = addToPlaylistDialogOpen.value,
          candidates =
            selectedFiles.map { file ->
              PlaylistAddCandidate(
                path = NetworkPlaybackUri.create(connectionId, file.path),
                name = file.name,
                isAudio = file.isPlayableNetworkAudio(),
              )
            },
          onDismiss = { addToPlaylistDialogOpen.value = false },
          onSuccess = { selectionManager.clear() },
        )
      }

      NetworkSortDialog(
        isOpen = sortDialogOpen.value,
        onDismiss = { sortDialogOpen.value = false },
        showSortOptions = !orderedDlnaFolder,
      )
    }
  }
}

/** Minimum total item count before the scrollbar is shown. */
private const val SCROLLBAR_MIN_ITEM_COUNT = 20

@Composable
private fun BrowserSectionHeader(
  text: String,
  topPadding: Dp = 16.dp,
) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    color = MaterialTheme.colorScheme.primary,
    modifier = Modifier.padding(start = 16.dp, top = topPadding, bottom = 8.dp),
  )
}

private inline fun LazyGridScope.browserSection(
  gridColumns: Int,
  items: List<NetworkFile>,
  headerText: String?,
  topPadding: Dp = 16.dp,
  crossinline itemContent: @Composable LazyGridItemScope.(NetworkFile) -> Unit,
) {
  if (items.isNotEmpty()) {
    headerText?.let { header ->
      item(span = { GridItemSpan(gridColumns) }) {
        BrowserSectionHeader(header, topPadding)
      }
    }
    items(
      items,
      key = { it.path },
      contentType = { if (it.isDirectory) "network_folder" else "network_file" },
    ) { itemContent(it) }
  }
}

private inline fun LazyListScope.browserSection(
  items: List<NetworkFile>,
  headerText: String?,
  topPadding: Dp = 16.dp,
  crossinline itemContent: @Composable LazyItemScope.(NetworkFile) -> Unit,
) {
  if (items.isNotEmpty()) {
    headerText?.let { header ->
      item {
        BrowserSectionHeader(header, topPadding)
      }
    }
    items(
      items,
      key = { it.path },
      contentType = { if (it.isDirectory) "network_folder" else "network_file" },
    ) { itemContent(it) }
  }
}

/**
 * Corner label for a row in the videos or images run, or null when it should carry none.
 *
 * Images are only badged while the Images toggle is on — that is the only time the two kinds share
 * one list, and with images off this row set is unambiguous. Audio and playlist rows are left
 * unlabelled on purpose: they share the videos run but calling them "Video" would be a lie.
 */
private fun mediaTypeBadgeFor(
  file: NetworkFile,
  includeImages: Boolean,
  isImage: Boolean,
): NetworkMediaType? =
  when {
    isImage -> NetworkMediaType.IMAGE.takeIf { includeImages }
    !includeImages -> null
    file.isPlayableNetworkVideo() -> NetworkMediaType.VIDEO
    file.isPlayableNetworkAudio() -> NetworkMediaType.AUDIO
    else -> null
  }

@Composable
private fun NetworkBrowserContent(
  files: List<NetworkFile>,
  connection: NetworkConnection?,
  isLoading: Boolean,
  isRefreshing: MutableState<Boolean>,
  error: String?,
  networkSortType: NetworkSortType,
  networkSortOrder: SortOrder,
  networkLayoutMode: MediaLayoutMode,
  manualGridColumnsEnabled: Boolean,
  videoGridColumnsPortrait: Int,
  videoGridColumnsLandscape: Int,
  includeAudio: Boolean,
  isPickerMode: Boolean = false,
  pickerIsAudio: Boolean? = null,
  preserveServerOrder: Boolean,
  searchQuery: String,
  bottomClearance: Dp,
  onRefresh: suspend () -> Unit,
  onFolderClick: (NetworkFile) -> Unit,
  onVideoClick: (NetworkFile) -> Unit,
  onVideoLongClick: ((NetworkFile) -> Unit)? = null,
  isVideoSelected: (NetworkFile) -> Boolean = { false },
  includeImages: Boolean = false,
  onImageClick: (NetworkFile, List<NetworkFile>) -> Unit = { _, _ -> },
  modifier: Modifier = Modifier,
) {
  val sortedFiles =
    remember(files, networkSortType, networkSortOrder, preserveServerOrder) {
      if (preserveServerOrder) files else files.sortedForNetworkBrowser(networkSortType, networkSortOrder)
    }

  // Search narrows by name first; the picker media-type filter is applied when the media/image
  // runs are derived below, so searching cannot surface files the picker cannot add.
  val filteredFiles =
    remember(sortedFiles, searchQuery) {
      if (searchQuery.isBlank()) {
        sortedFiles
      } else {
        sortedFiles.filter { it.name.contains(searchQuery, ignoreCase = true) }
      }
    }

  when {
    isLoading -> {
      Box(
        modifier =
          modifier
            .fillMaxSize()
            .padding(bottom = 80.dp),
        contentAlignment = Alignment.Center,
      ) {
        CircularProgressIndicator(
          modifier = Modifier.size(48.dp),
          color = MaterialTheme.colorScheme.primary,
        )
      }
    }

    error != null && files.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.RoundedFilled.Folder,
          title = stringResource(R.string.ui_error_loading_files),
          message = error,
        )
      }
    }

    files.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.RoundedFilled.Folder,
          title = stringResource(R.string.ui_empty_folder),
          message = stringResource(R.string.ui_folder_no_files_or_folders),
        )
      }
    }

    filteredFiles.isEmpty() -> {
      Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        EmptyState(
          icon = Icons.RoundedFilled.Search,
          title = stringResource(R.string.settings_search_title),
          message = stringResource(R.string.ui_no_items_match, searchQuery),
        )
      }
    }

    else -> {
      // Folders always stay listed so the picker can navigate into them; only the media run is
      // restricted to the target playlist's type.
      val folders = remember(filteredFiles) { filteredFiles.filter { it.isDirectory } }
      val videos =
        remember(filteredFiles, includeAudio, isPickerMode, pickerIsAudio) {
          filteredFiles.filter {
            it.isVisibleNetworkMedia(
              includeAudio = includeAudio,
              isPickerMode = isPickerMode,
              pickerIsAudio = pickerIsAudio,
            )
          }
        }
      val videoIndices = remember(videos) { videos.mapIndexed { index, file -> file.path to index }.toMap() }
      val images =
        remember(filteredFiles, includeImages, isPickerMode) {
          filteredFiles.filter {
            it.isVisibleNetworkImage(includeImages = includeImages, isPickerMode = isPickerMode)
          }
        }
      // Images hidden by the toggle still count as "the folder has content" — reporting an empty
      // folder here would be wrong and leaves the user no way to discover the toggle. In picker
      // mode images are excluded by design, so the hint must not appear there.
      val hasHiddenImages = !isPickerMode && !includeImages && filteredFiles.any { it.isNetworkImageFile() }
      if (folders.isEmpty() && videos.isEmpty() && images.isEmpty()) {
        Box(
          modifier = modifier.fillMaxSize(),
          contentAlignment = Alignment.Center,
        ) {
          EmptyState(
            icon = Icons.RoundedFilled.Image,
            title =
              stringResource(
                when {
                  isPickerMode && pickerIsAudio == true -> R.string.playlist_add_songs_empty_title
                  isPickerMode && pickerIsAudio == false -> R.string.playlist_add_videos_empty_title
                  else -> R.string.ui_no_items
                },
              ),
            message =
              when {
                // A folder full of the other media type is simply empty for this picker.
                isPickerMode && pickerIsAudio == true ->
                  stringResource(R.string.playlist_add_songs_empty_message)
                isPickerMode && pickerIsAudio == false ->
                  stringResource(R.string.playlist_add_videos_empty_message)
                isPickerMode -> stringResource(R.string.ui_folder_no_media)
                hasHiddenImages -> stringResource(R.string.ui_folder_only_images_hidden)
                includeImages -> stringResource(R.string.ui_folder_no_media)
                else -> stringResource(R.string.ui_folder_no_videos_or_folders)
              },
          )
        }
        return
      }

      val isGrid = networkLayoutMode == MediaLayoutMode.GRID

      val configuration = LocalConfiguration.current
      val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
      val isTablet = configuration.smallestScreenWidthDp >= 600
      val dynamicVideos = if (isTablet || isLandscape) 4 else 2
      val gridColumns =
        if (manualGridColumnsEnabled) {
          val pref = if (isLandscape) videoGridColumnsLandscape else videoGridColumnsPortrait
          pref.coerceIn(1, dynamicVideos + 4)
        } else {
          dynamicVideos
        }

      val listState = rememberLazyListState()
      val gridState = rememberLazyGridState()
      val hasEnoughItems = (folders.size + videos.size + images.size) > SCROLLBAR_MIN_ITEM_COUNT

      val scrollbarAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (hasEnoughItems) 1f else 0f,
        animationSpec =
          androidx.compose.animation.core.spring(
            dampingRatio = io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion.Effect.Alpha.dampingRatio,
            stiffness = io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion.Effect.Alpha.stiffness,
          ),
        label = "scrollbarAlpha",
      )

      PullRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        listState = listState,
        modifier = modifier.fillMaxSize(),
      ) {
        val scrollbarLabels =
          remember(folders, videos, images) {
            buildList<String?> {
              // Only the folders run renders a header item, so only it needs a placeholder slot for
              // the glyph list to stay aligned with the rows.
              if (folders.isNotEmpty()) {
                add(null)
                addAll(folders.map { it.name })
              }
              addAll(videos.map { it.name })
              addAll(images.map { it.name })
            }
          }
        Box(modifier = Modifier.fillMaxSize()) {
          val folderHeaderText = stringResource(R.string.pref_folders_title)

          if (isGrid) {
            LazyVerticalGrid(
              columns = GridCells.Fixed(gridColumns),
              state = gridState,
              modifier = Modifier.fillMaxSize(),
              contentPadding =
                PaddingValues(
                  start = 8.dp,
                  end = 8.dp,
                  top = 8.dp,
                  bottom = bottomClearance,
                ),
              horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
              verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
            ) {
              browserSection(gridColumns, folders, folderHeaderText, topPadding = 8.dp) { folder ->
                NetworkFolderCard(
                  file = folder,
                  onClick = { onFolderClick(folder) },
                  isGridMode = true,
                )
              }
              browserSection(gridColumns, videos, null) { video ->
                connection?.let { conn ->
                  NetworkVideoCard(
                    file = video,
                    connection = conn,
                    onClick = { onVideoClick(video) },
                    onLongClick = onVideoLongClick?.let { handler -> { handler(video) } },
                    isSelected = isVideoSelected(video),
                    selectionNeighbors =
                      mediaSelectionNeighbors(
                        videoIndices[video.path] ?: -1,
                        videos.size,
                        gridColumns,
                      ) { neighbor -> isVideoSelected(videos[neighbor]) },
                    isGridMode = true,
                    mediaType = mediaTypeBadgeFor(video, includeImages, isImage = false),
                  )
                }
              }
              browserSection(gridColumns, images, null) { image ->
                connection?.let { conn ->
                  NetworkImageCard(
                    file = image,
                    connection = conn,
                    onClick = { onImageClick(image, images) },
                    isGridMode = true,
                    mediaType = mediaTypeBadgeFor(image, includeImages, isImage = true),
                  )
                }
              }
            }
          } else {
            LazyColumn(
              state = listState,
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap),
              contentPadding =
                PaddingValues(
                  start = 8.dp,
                  end = 8.dp,
                  top = 8.dp,
                  bottom = bottomClearance,
                ),
            ) {
              browserSection(folders, folderHeaderText, topPadding = 8.dp) { folder ->
                NetworkFolderCard(
                  file = folder,
                  onClick = { onFolderClick(folder) },
                  isGridMode = false,
                )
              }
              browserSection(videos, null) { video ->
                connection?.let { conn ->
                  NetworkVideoCard(
                    file = video,
                    connection = conn,
                    onClick = { onVideoClick(video) },
                    onLongClick = onVideoLongClick?.let { handler -> { handler(video) } },
                    isSelected = isVideoSelected(video),
                    selectionNeighbors =
                      mediaSelectionNeighbors(
                        videoIndices[video.path] ?: -1,
                        videos.size,
                        1,
                      ) { neighbor -> isVideoSelected(videos[neighbor]) },
                    isGridMode = false,
                    mediaType = mediaTypeBadgeFor(video, includeImages, isImage = false),
                  )
                }
              }
              browserSection(images, null) { image ->
                connection?.let { conn ->
                  NetworkImageCard(
                    file = image,
                    connection = conn,
                    onClick = { onImageClick(image, images) },
                    isGridMode = false,
                    mediaType = mediaTypeBadgeFor(image, includeImages, isImage = true),
                  )
                }
              }
            }
          }

          if (hasEnoughItems && scrollbarAlpha > 0.01f) {
            ExpressiveScrollBar(
              listState = if (!isGrid) listState else null,
              gridState = if (isGrid) gridState else null,
              dragLabelProvider = { index: Int ->
                fastScrollGlyph(scrollbarLabels.getOrNull(index))
              },
              modifier =
                Modifier
                  .align(Alignment.CenterEnd)
                  .padding(end = 4.dp, bottom = bottomClearance)
                  .graphicsLayer { alpha = scrollbarAlpha },
            )
          }
        }
      }
    }
  }
}
