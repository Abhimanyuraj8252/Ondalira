/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.recentlyplayed

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.animateFloatingActionButton
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.media.model.VideoFolder
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.GesturePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.MediaLayoutMode
import io.github.abhimanyuraj8252.ondalira.preferences.MediaLibraryType
import io.github.abhimanyuraj8252.ondalira.preferences.RecentSortType
import io.github.abhimanyuraj8252.ondalira.preferences.SortOrder
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.presentation.components.ConfirmDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.pullrefresh.PullRefreshBox
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.FolderCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.MediaSelectionGridGap
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.MediaSelectionListGap
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.VideoCard
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.VideoCardUiConfig
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.mediaSelectionNeighbors
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.ExpressiveScrollBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.fastScrollGlyph
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.rememberSwipePlaybackInfo
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.rememberVideoSwipeActions
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.RecentSortDialog
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.AppFabMenu
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.AppFabMenuItem
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.AppToggleFab
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.AppToggleFabIcon
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.FabPlacement
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.FabScrollHelper
import io.github.abhimanyuraj8252.ondalira.ui.browser.playlist.PlaylistDetailScreen
import io.github.abhimanyuraj8252.ondalira.ui.browser.selection.rememberSelectionManager
import io.github.abhimanyuraj8252.ondalira.ui.browser.sheets.PlayLinkSheet
import io.github.abhimanyuraj8252.ondalira.ui.browser.states.EmptyState
import io.github.abhimanyuraj8252.ondalira.ui.components.themedSegmentedButtonColors
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.tv.focusableWhen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.NavigationPager
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberTabNavigation
import io.github.abhimanyuraj8252.ondalira.utils.media.MediaUtils
import io.github.abhimanyuraj8252.ondalira.utils.sort.SortUtils
import io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast
import io.github.abhimanyuraj8252.ondalira.ui.utils.NavigationBackHandler as BackHandler

private fun isRecentlyPlayedItemAudio(item: RecentlyPlayedItem): Boolean =
  when (item) {
    is RecentlyPlayedItem.VideoItem -> item.video.isAudio
    is RecentlyPlayedItem.PlaylistItem -> item.playlist.isAudio
  }

@Serializable
object RecentlyPlayedScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val backStack = LocalBackStack.current
    val viewModel: RecentlyPlayedViewModel =
      viewModel(factory = RecentlyPlayedViewModel.factory(context.applicationContext as android.app.Application))

    val browserPreferences = koinInject<BrowserPreferences>()
    val sortType by browserPreferences.recentSortType.collectAsState()
    val sortOrder by browserPreferences.recentSortOrder.collectAsState()
    val mediaLayoutMode by browserPreferences.recentView.layoutMode.collectAsState()
    var showSortDialog by rememberSaveable { mutableStateOf(false) }
    var contentWidthDp by remember { mutableStateOf<Int?>(null) }
    val density = LocalDensity.current
    val recentItems by viewModel.recentItems.collectAsState()
    val sortedRecentItems =
      remember(recentItems, sortType, sortOrder) {
        sortRecentItems(recentItems, sortType, sortOrder)
      }
    val isLoading by viewModel.isLoading.collectAsState()
    var recentlyPlayedFilter by rememberSaveable { mutableStateOf(MediaLibraryType.Video) }
    val videoItems =
      remember(sortedRecentItems) {
        sortedRecentItems.filterNot(::isRecentlyPlayedItemAudio)
      }
    val audioItems =
      remember(sortedRecentItems) {
        sortedRecentItems.filter(::isRecentlyPlayedItemAudio)
      }
    val filteredRecentItems = if (recentlyPlayedFilter == MediaLibraryType.Audio) audioItems else videoItems
    val deleteDialogOpen = rememberSaveable { mutableStateOf(false) }
    val deleteFilesCheckbox = rememberSaveable { mutableStateOf(false) }
    val advancedPreferences = koinInject<AdvancedPreferences>()
    val appearancePreferences = koinInject<AppearancePreferences>()
    val enableRecentlyPlayed by advancedPreferences.enableRecentlyPlayed.collectAsState()
    val showQuickPlayFab by appearancePreferences.showQuickPlayFab.collectAsState()
    val quickPlayFabDirect by appearancePreferences.quickPlayFabDirect.collectAsState()

    // FAB visibility for scroll-based hiding
    val isFabVisible = remember { mutableStateOf(true) }
    val isFabExpanded = remember { mutableStateOf(false) }
    val showLinkDialog = remember { mutableStateOf(false) }

    val coroutineScope = rememberCoroutineScope()

    // Selection manager for all items (videos and playlists)
    val selectionManager =
      rememberSelectionManager(
        items = filteredRecentItems,
        getId = ::recentlyPlayedItemKey,
        onDeleteItems = { items, deleteFiles ->
          val videos = items.filterIsInstance<RecentlyPlayedItem.VideoItem>().map { it.video }
          val playlistIds = items.filterIsInstance<RecentlyPlayedItem.PlaylistItem>().map { it.playlist.id }

          var successCount = 0
          var failCount = 0

          // Delete videos from history
          if (videos.isNotEmpty()) {
            val (videoSuccess, videoFail) = viewModel.deleteVideosFromHistory(videos, deleteFiles)
            successCount += videoSuccess
            failCount += videoFail
          }

          // Delete playlist items from history
          if (playlistIds.isNotEmpty()) {
            val (playlistSuccess, playlistFail) = viewModel.deletePlaylistsFromHistory(playlistIds)
            successCount += playlistSuccess
            failCount += playlistFail
          }

          Pair(successCount, failCount)
        },
        onRenameItem = null, // Cannot rename from history screen
        onOperationComplete = { },
      )

    // Selection actions live in the top bar; there is no bottom selection dock to reserve.
    BackHandler(enabled = selectionManager.isInSelectionMode || isFabExpanded.value) {
      when {
        isFabExpanded.value -> isFabExpanded.value = false
        selectionManager.isInSelectionMode -> selectionManager.clear()
      }
    }

    // File picker for opening external files
    val filePicker =
      rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
      ) { uri ->
        uri?.let {
          val _ =
            runCatching {
              context.contentResolver.takePersistableUriPermission(
                it,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
              )
            }
          MediaUtils.playFile(it.toString(), context, "open_file")
        }
      }

    // Track scroll for FAB visibility - create per-tab states so swiping between
    // Video/Audio doesn't share scroll position, then expose whichever pair is active.
    val videoListState = remember { LazyListState() }
    val videoGridState = remember { LazyGridState() }
    val audioListState = remember { LazyListState() }
    val audioGridState = remember { LazyGridState() }
    val listState = if (recentlyPlayedFilter == MediaLibraryType.Audio) audioListState else videoListState
    val gridState = if (recentlyPlayedFilter == MediaLibraryType.Audio) audioGridState else videoGridState
    io.github.abhimanyuraj8252.ondalira.ui.browser.fab.FabScrollHelper.trackScrollForFabVisibility(
      listState = listState,
      gridState = if (mediaLayoutMode == MediaLayoutMode.GRID) gridState else null,
      isFabVisible = isFabVisible,
      expanded = isFabExpanded.value,
      onExpandedChange = { isFabExpanded.value = it },
    )

    // Swipe between the Video/Audio tabs, kept in sync with the segmented buttons.
    val pagerState = rememberPagerState(initialPage = recentlyPlayedFilter.ordinal) { MediaLibraryType.entries.size }
    val navigateTab = rememberTabNavigation(pagerState)
    LaunchedEffect(pagerState.settledPage, pagerState.isScrollInProgress) {
      if (!pagerState.isScrollInProgress) {
        MediaLibraryType.entries.getOrNull(pagerState.settledPage)?.let { type ->
          if (recentlyPlayedFilter != type) {
            selectionManager.clear()
            recentlyPlayedFilter = type
          }
        }
      }
    }
    LaunchedEffect(recentlyPlayedFilter) {
      navigateTab(recentlyPlayedFilter.ordinal)
    }

    Box(modifier = Modifier.fillMaxSize()) {
    Scaffold(
      contentWindowInsets = FabPlacement.scaffoldInsets(),
      modifier =
        Modifier
          .onSizeChanged { size ->
          contentWidthDp =
            with(density) {
              size.width
                .toDp()
                .value
                .toInt()
            }
        },
      containerColor =
        io.github.abhimanyuraj8252.ondalira.ui.theme
          .wallpaperAwareBackgroundColor(),
      topBar = {
        BrowserTopBar(
          title = stringResource(R.string.pref_advanced_enable_recently_played_title),
          isInSelectionMode = selectionManager.isInSelectionMode,
          selectedCount = selectionManager.selectedCount,
          totalCount = filteredRecentItems.size,
          onBackClick =
            if (io.github.abhimanyuraj8252.ondalira.ui.browser.LocalIsMainTabPage.current) {
              null
            } else {
              { backStack.popSafely() }
            },
          onCancelSelection = { selectionManager.clear() },
          onSortClick = { showSortDialog = true },
          onSettingsClick = {
            backStack.navigateTo(io.github.abhimanyuraj8252.ondalira.ui.preferences.PreferencesScreen)
          },
          isSingleSelection = selectionManager.isSingleSelection,
          onInfoClick = null, // No info in recently played
          onShareClick = null,
          onPlayClick = null,
          onSelectAll = { selectionManager.selectAll() },
          onInvertSelection = { selectionManager.invertSelection() },
          onDeselectAll = { selectionManager.clear() },
          onDeleteClick = { deleteDialogOpen.value = true },
        )
      },
    ) { padding ->
      Box(
        modifier =
          Modifier
            .fillMaxSize()
            .padding(padding),
      ) {
        Column(
          modifier = Modifier.fillMaxSize(),
        ) {
          if (enableRecentlyPlayed) {
            SingleChoiceSegmentedButtonRow(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
              MediaLibraryType.entries.forEachIndexed { index, type ->
                SegmentedButton(
                  selected = recentlyPlayedFilter == type,
                  onClick = {
                    if (recentlyPlayedFilter != type) {
                      selectionManager.clear()
                      recentlyPlayedFilter = type
                    }
                  },
                  shape = SegmentedButtonDefaults.itemShape(index, MediaLibraryType.entries.size),
                  colors = themedSegmentedButtonColors(borderAlpha = 0.72f),
                ) {
                  Text(
                    text =
                      if (type == MediaLibraryType.Audio) {
                        stringResource(R.string.ui_audio_tab)
                      } else {
                        stringResource(R.string.ui_videos)
                      },
                  )
                }
              }
            }
          }

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .weight(1f),
          ) {
            when {
              !enableRecentlyPlayed -> {
                Box(
                  modifier = Modifier.fillMaxSize(),
                  contentAlignment = Alignment.Center,
                ) {
                  EmptyState(
                    icon = Icons.RoundedFilled.History,
                    title = stringResource(R.string.ui_recently_played_disabled),
                    message = stringResource(R.string.ui_recently_played_disabled_message),
                  )
                }
              }

              isLoading && recentItems.isEmpty() -> {
                Box(
                  modifier = Modifier.fillMaxSize(),
                  contentAlignment = Alignment.Center,
                ) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(48.dp),
                    color = MaterialTheme.colorScheme.primary,
                  )
                }
              }

              else -> {
                NavigationPager(
                  state = pagerState,
                  modifier = Modifier.fillMaxSize(),
                  allowNestedSwipes = true,
                ) { page ->
                  val pageType = MediaLibraryType.entries.getOrNull(page) ?: MediaLibraryType.Video
                  val pageIsAudio = pageType == MediaLibraryType.Audio
                  val pageItems = if (pageIsAudio) audioItems else videoItems
                  val pageListState = if (pageIsAudio) audioListState else videoListState
                  val pageGridState = if (pageIsAudio) audioGridState else videoGridState

                  if (pageItems.isEmpty()) {
                    Box(
                      modifier = Modifier.fillMaxSize(),
                      contentAlignment = Alignment.Center,
                    ) {
                      EmptyState(
                        icon = Icons.RoundedFilled.History,
                        title =
                          if (pageIsAudio) {
                            stringResource(R.string.ui_no_audio_found)
                          } else {
                            stringResource(R.string.ui_no_recently_played_videos)
                          },
                        message = "Items you play will appear here",
                      )
                    }
                  } else {
                    RecentItemsContent(
                      onChanged = { coroutineScope.launch { viewModel.refresh() } },
                      onRefresh = viewModel::refresh,
                      recentItems = pageItems,
                      selectionManager = selectionManager,
                      onVideoClick = { video ->
                        coroutineScope.launch {
                          val playableVideo = viewModel.resolvePlayableRecentVideo(video)
                          if (playableVideo != null) {
                            // Always play individual videos without creating a playlist.
                            MediaUtils.playFile(playableVideo, context, "recently_played")
                          } else {
                            Toast
                              .makeText(
                                context,
                                resources.getString(io.github.abhimanyuraj8252.ondalira.R.string.ui_recent_file_no_longer_exists),
                                Toast.LENGTH_SHORT,
                              ).show()
                          }
                        }
                      },
                      onPlaylistClick = { playlistItem ->
                        // Navigate to playlist detail screen
                        backStack.navigateTo(PlaylistDetailScreen(playlistItem.playlist.id))
                      },
                      modifier = Modifier,
                      isInSelectionMode = selectionManager.isInSelectionMode,
                      isAudioTab = pageIsAudio,
                      listState = pageListState,
                      gridState = pageGridState,
                      availableWidthDp = contentWidthDp,
                    )
                  }
                }
              }
            }
          }
        }

        RecentSortDialog(
          isOpen = showSortDialog,
          onDismiss = { showSortDialog = false },
          isAudioTab = recentlyPlayedFilter == MediaLibraryType.Audio,
          availableWidthDp = contentWidthDp,
        )

        // Delete confirmation dialog
        if (deleteDialogOpen.value && selectionManager.isInSelectionMode) {
          // Remove selected items from history
          val itemCount = selectionManager.selectedCount
          val itemText = if (itemCount == 1) "item" else "items"
          val deleteFiles = deleteFilesCheckbox.value

          val title =
            if (deleteFiles) {
              "Delete $itemCount $itemText?"
            } else {
              "Remove $itemCount $itemText from history?"
            }

          val subtitle =
            buildString {
              if (deleteFiles) {
                append("This will permanently delete the original video file(s) from your device storage.\n\n")
                append("This action cannot be undone.")
              } else {
                append("This will remove the selected $itemText from your recently played list. ")
                append("The original video files will not be deleted.")
              }
            }

          ConfirmDialog(
            title = title,
            subtitle = subtitle,
            confirmContent =
              if (deleteFiles) {
                {
                  io.github.abhimanyuraj8252.ondalira.presentation.components.DeleteSizeButton(
                    paths =
                      selectionManager.getSelectedItems().filterIsInstance<RecentlyPlayedItem.VideoItem>().map {
                        it.video.uri.toString()
                      },
                    onClick = {
                      selectionManager.deleteSelected(true)
                      deleteDialogOpen.value = false
                      deleteFilesCheckbox.value = false
                    },
                  )
                }
              } else {
                null
              },
            customContent = {
              androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
              ) {
                androidx.compose.material3.Checkbox(
                  checked = deleteFilesCheckbox.value,
                  onCheckedChange = {
                    deleteFilesCheckbox.value = it
                  },
                )
                androidx.compose.material3.Text(
                  text =
                    androidx.compose.ui.res.stringResource(
                      io.github.abhimanyuraj8252.ondalira.R.string.ui_also_delete_original_file_s,
                    ),
                  modifier = Modifier.padding(start = 8.dp),
                  style = MaterialTheme.typography.bodyMedium,
                )
              }
            },
            onConfirm = {
              selectionManager.deleteSelected(deleteFilesCheckbox.value)
              deleteDialogOpen.value = false
              deleteFilesCheckbox.value = false
            },
            onCancel = {
              deleteDialogOpen.value = false
              deleteFilesCheckbox.value = false
            },
          )
        }

        // Link dialog
        PlayLinkSheet(
          isOpen = showLinkDialog.value,
          onDismiss = { showLinkDialog.value = false },
          onPlayLink = { url -> MediaUtils.playFile(url, context, "play_link") },
        )
      }
    }

    FabScrollHelper.FabScrim(
      visible = isFabExpanded.value && !quickPlayFabDirect,
      onDismiss = { isFabExpanded.value = false },
    )

    val isFabShouldBeVisible =
        showQuickPlayFab &&
          !selectionManager.isInSelectionMode &&
          isFabVisible.value &&
          filteredRecentItems.isNotEmpty()
      val menuVisible = isFabExpanded.value && !quickPlayFabDirect

      AppFabMenu(
        expanded = menuVisible,
        hasMenuItems = !quickPlayFabDirect,
        button = {
          TooltipBox(
            positionProvider =
              TooltipDefaults.rememberTooltipPositionProvider(
                if (menuVisible) TooltipAnchorPosition.Start else TooltipAnchorPosition.Above,
              ),
            tooltip = {
              PlainTooltip {
                Text(
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_toggle_menu),
                )
              }
            },
            state = rememberTooltipState(),
          ) {
            AppToggleFab(
              modifier =
                Modifier
                  .animateFloatingActionButton(
                    visible = isFabShouldBeVisible,
                    alignment = Alignment.BottomEnd,
                  ).focusableWhen(isFabShouldBeVisible),
              checked = menuVisible,
              onCheckedChange = {
                if (quickPlayFabDirect) {
                  coroutineScope.launch {
                    val lastPlayed =
                      io.github.abhimanyuraj8252.ondalira.utils.history.RecentlyPlayedOps
                        .getLastPlayedEntity()
                    if (lastPlayed != null) {
                      MediaUtils.playFile(
                        source = lastPlayed.filePath,
                        context = context,
                        launchSource = "quick_play_fab",
                        title =
                          lastPlayed.videoTitle?.takeIf { it.isNotBlank() }
                            ?: lastPlayed.fileName.takeIf { it.isNotBlank() },
                      )
                    }
                  }
                } else {
                  isFabExpanded.value = !isFabExpanded.value
                }
              },
            ) { checkedProgress ->
              val showClose = checkedProgress > 0.5f && !quickPlayFabDirect
              AppToggleFabIcon(
                imageVector = if (showClose) Icons.RoundedFilled.Close else Icons.RoundedFilled.PlayArrow,
                checkedProgress = checkedProgress,
                enabled = !quickPlayFabDirect,
              )
            }
          }
        },
      ) {
        if (!quickPlayFabDirect) {
          AppFabMenuItem(
            onClick = {
              isFabExpanded.value = false
              filePicker.launch(FileTypeUtils.videoPickerMimeTypes())
            },
            icon = { Icon(Icons.RoundedFilled.FileOpen, contentDescription = null) },
            text = {
              Text(
                text =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_open_file),
              )
            },
          )

          AppFabMenuItem(
            onClick = {
              isFabExpanded.value = false
              coroutineScope.launch {
                val lastPlayed =
                  io.github.abhimanyuraj8252.ondalira.utils.history.RecentlyPlayedOps
                    .getLastPlayedEntity()
                if (lastPlayed != null) {
                  MediaUtils.playFile(
                    source = lastPlayed.filePath,
                    context = context,
                    launchSource = "recently_played_button",
                    title =
                      lastPlayed.videoTitle?.takeIf { it.isNotBlank() }
                        ?: lastPlayed.fileName.takeIf { it.isNotBlank() },
                  )
                }
              }
            },
            icon = { Icon(Icons.RoundedFilled.History, contentDescription = null) },
            text = {
              Text(
                text =
                  androidx.compose.ui.res.stringResource(
                    io.github.abhimanyuraj8252.ondalira.R.string.pref_advanced_enable_recently_played_title,
                  ),
              )
            },
          )

          AppFabMenuItem(
            onClick = {
              isFabExpanded.value = false
              showLinkDialog.value = true
            },
            icon = { Icon(Icons.RoundedFilled.Link, contentDescription = null) },
            text = {
              Text(
                text =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_open_link),
              )
            },
          )
        }
    }
    }
  }
}

@Composable
private fun RecentItemsContent(
  recentItems: List<RecentlyPlayedItem>,
  selectionManager: io.github.abhimanyuraj8252.ondalira.ui.browser.selection.SelectionManager<RecentlyPlayedItem, String>,
  onVideoClick: (Video) -> Unit,
  onPlaylistClick: suspend (RecentlyPlayedItem.PlaylistItem) -> Unit,
  modifier: Modifier = Modifier,
  isInSelectionMode: Boolean = false,
  isAudioTab: Boolean = false,
  listState: LazyListState,
  gridState: LazyGridState,
  onChanged: () -> Unit,
  onRefresh: suspend () -> Unit,
  availableWidthDp: Int? = null,
) {
  val swipeActions = rememberVideoSwipeActions(onChanged = onChanged)
  val swipePlaybackInfo =
    rememberSwipePlaybackInfo(
      recentItems.filterIsInstance<RecentlyPlayedItem.VideoItem>().map { it.video },
    )
  val gesturePreferences = koinInject<GesturePreferences>()
  val browserPreferences = koinInject<io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences>()
  val viewPreferences = browserPreferences.recentView
  val appearancePreferences = koinInject<AppearancePreferences>()
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val density = LocalDensity.current
  val tapThumbnailToSelect by gesturePreferences.tapThumbnailToSelect.collectAsState()
  val showSubtitleIndicator by viewPreferences.showSubtitleIndicator.collectAsState()
  val showVideoThumbnails by viewPreferences.showThumbnails.collectAsState()
  val showNetworkThumbnails by appearancePreferences.showNetworkThumbnails.collectAsState()
  val unlimitedNameLines by viewPreferences.unlimitedNameLines.collectAsState()
  val showSizeChip by viewPreferences.showSizeChip.collectAsState()
  val showResolutionChip by viewPreferences.showResolutionChip.collectAsState()
  val showFramerateInResolution by viewPreferences.showFramerateInResolution.collectAsState()
  val showProgressBar by viewPreferences.showProgressBar.collectAsState()
  val grayscaleWatchedThumbnails by viewPreferences.grayscaleWatchedThumbnails.collectAsState()
  val showDateChip by viewPreferences.showDateChip.collectAsState()
  val showCodecSupportIndicator by viewPreferences.showCodecSupportIndicator.collectAsState()
  val showUnplayedOldVideoLabel by appearancePreferences.showUnplayedOldVideoLabel.collectAsState()
  val unplayedOldVideoDays by appearancePreferences.unplayedOldVideoDays.collectAsState()
  val mediaLayoutMode by viewPreferences.layoutMode.collectAsState()
  val showExtensionField by viewPreferences.showExtensionField.collectAsState()
  val showDurationField by viewPreferences.showDurationField.collectAsState()
  val centerGridTitles by viewPreferences.centerGridTitles.collectAsState()
  val thumbnailGenerator by browserPreferences.thumbnailGenerator.collectAsState()
  val swipeLeft by browserPreferences.videoSwipeLeft.collectAsState()
  val swipeRight by browserPreferences.videoSwipeRight.collectAsState()
  val manualGridColumnsEnabled by viewPreferences.manualGridColumnsEnabled.collectAsState()
  val videoGridColumnsPortrait by viewPreferences.gridColumnsPortrait.collectAsState()
  val videoGridColumnsLandscape by viewPreferences.gridColumnsLandscape.collectAsState()
  val audioCoverArtSize by viewPreferences.audioCoverArtSize.collectAsState()
  val configuration = androidx.compose.ui.platform.LocalConfiguration.current
  val isLandscape = configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE
  val screenWidthDp = (availableWidthDp ?: configuration.screenWidthDp).dp
  val contentHorizontalPadding = 8.dp
  val itemSpacing = 2.dp
  val isTelevision =
    io.github.abhimanyuraj8252.ondalira.utils.device.DeviceFormFactor
      .isTelevision(LocalContext.current)
  val videoGridColumnsPref = if (isLandscape) videoGridColumnsLandscape else videoGridColumnsPortrait
  val computedVideoColumns =
    recentGridColumns(
      screenWidthDp.value.toInt(),
      if (manualGridColumnsEnabled) videoGridColumnsPref else 0,
      isTelevision,
    )

  val isGridMode = mediaLayoutMode == MediaLayoutMode.GRID

  val coroutineScope = rememberCoroutineScope()
  val isRefreshing = remember { mutableStateOf(false) }

  val thumbWidthDp =
    if (isGridMode) {
      val cellWidth =
        (screenWidthDp - contentHorizontalPadding * 2 - itemSpacing * (computedVideoColumns - 1)) / computedVideoColumns
      (cellWidth - 8.dp).coerceAtLeast(1.dp)
    } else if (isAudioTab) {
      audioCoverArtSize.dp
    } else {
      160.dp
    }
  val aspect =
    if (isAudioTab) {
      1f
    } else if (isGridMode) {
      16f / 10f
    } else {
      16f / 9f
    }
  val thumbWidthPx = with(density) { thumbWidthDp.roundToPx() }
  val thumbHeightPx = (thumbWidthPx / aspect).toInt()
  val videoCardUiConfig =
    remember(
      unlimitedNameLines,
      showVideoThumbnails,
      showSizeChip,
      showResolutionChip,
      showFramerateInResolution,
      showCodecSupportIndicator,
      showProgressBar,
      grayscaleWatchedThumbnails,
      showDateChip,
      showUnplayedOldVideoLabel,
      unplayedOldVideoDays,
      showExtensionField,
      showDurationField,
      centerGridTitles,
      thumbnailGenerator,
      swipeLeft,
      swipeRight,
    ) {
      VideoCardUiConfig(
        unlimitedNameLines = unlimitedNameLines,
        showThumbnails = showVideoThumbnails,
        showSizeChip = showSizeChip,
        showResolutionChip = showResolutionChip,
        showFramerateInResolution = showFramerateInResolution,
        showCodecSupportIndicator = showCodecSupportIndicator,
        showProgressBar = showProgressBar,
        grayscaleWatchedThumbnails = grayscaleWatchedThumbnails,
        showDateChip = showDateChip,
        showUnplayedOldVideoLabel = showUnplayedOldVideoLabel,
        unplayedOldVideoDays = unplayedOldVideoDays,
        showExtensionField = showExtensionField,
        showDurationField = showDurationField,
        centerGridTitles = centerGridTitles,
        thumbnailGenerator = thumbnailGenerator,
        swipeLeft = swipeLeft,
        swipeRight = swipeRight,
      )
    }

  val recentVideos =
    remember(recentItems) {
      recentItems.filterIsInstance<RecentlyPlayedItem.VideoItem>().map { it.video }
    }

  // Unified thumbnail generation - starts with initial batch and continues as needed
  // This avoids the overhead of multiple conflicting LaunchedEffect calls
  LaunchedEffect(
    showVideoThumbnails,
    showNetworkThumbnails,
    thumbnailGenerator,
    thumbWidthPx,
    thumbHeightPx,
    recentItems.size,
    mediaLayoutMode,
  ) {
    if (showVideoThumbnails && recentVideos.isNotEmpty()) {
      val allVideos =
        recentItems
          .filterIsInstance<RecentlyPlayedItem.VideoItem>()
          .map { it.video }
      try {
        snapshotFlow {
          if (mediaLayoutMode == MediaLayoutMode.GRID) {
            gridState.isScrollInProgress
          } else {
            listState.isScrollInProgress
          }
        }.collectLatest { scrolling ->
          // Visible cards have priority: bulk generation resumes only after the scroll
          // settles (same pattern as VideoListScreen) instead of competing with the fling.
          // The ThumbnailRepository still batches internally.
          thumbnailRepository.pauseFolderThumbnailGeneration("recently_played")
          if (!scrolling) {
            delay(1_500L)
            thumbnailRepository.startFolderThumbnailGeneration(
              folderId = "recently_played",
              videos = allVideos,
              widthPx = thumbWidthPx,
              heightPx = thumbHeightPx,
            )
          }
        }
      } finally {
        thumbnailRepository.cancelFolderThumbnailGeneration("recently_played")
      }
    }
  }

  val hasEnoughItems = recentItems.size > 20

  val scrollbarAlpha by androidx.compose.animation.core.animateFloatAsState(
    targetValue = if (!hasEnoughItems) 0f else 1f,
    animationSpec =
      androidx.compose.animation.core.spring(
        dampingRatio = io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion.Effect.Alpha.dampingRatio,
        stiffness = io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion.Effect.Alpha.stiffness,
      ),
    label = "scrollbarAlpha",
  )

  val bottomClearance = io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight.current

  PullRefreshBox(
    isRefreshing = isRefreshing,
    onRefresh = onRefresh,
    listState = listState,
    modifier = modifier.fillMaxSize(),
  ) {
    if (isGridMode) {
      BoxWithConstraints(
        modifier =
          Modifier
            .fillMaxSize(),
      ) {
        val columns =
          recentGridColumns(
            maxWidth.value.toInt(),
            if (manualGridColumnsEnabled) videoGridColumnsPref else 0,
            isTelevision,
          )
        LazyVerticalGrid(
          columns = GridCells.Fixed(columns),
          state = gridState,
          modifier = Modifier.fillMaxSize(),
          contentPadding =
            PaddingValues(
              start = 8.dp,
              end = 8.dp,
              bottom = bottomClearance + 8.dp,
            ),
          horizontalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
          verticalArrangement = Arrangement.spacedBy(MediaSelectionGridGap),
        ) {
          item(key = "plugin_contributions_recents_top") {
            io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost("recents.top")
          }
          items(
            count = recentItems.size,
            key = { index -> recentlyPlayedItemKey(recentItems[index]) },
            contentType = { index ->
              when (recentItems[index]) {
                is RecentlyPlayedItem.VideoItem -> "video_item"
                is RecentlyPlayedItem.PlaylistItem -> "playlist_item"
              }
            },
          ) { index ->
            val neighbors =
              mediaSelectionNeighbors(index, recentItems.size, columns) { n ->
                selectionManager.isSelected(recentItems[n])
              }
            when (val item = recentItems[index]) {
              is RecentlyPlayedItem.VideoItem -> {
                VideoCard(
                  video = item.video,
                  isWatched = swipePlaybackInfo[item.video.path]?.isWatched == true,
                  isOldAndUnplayed = swipePlaybackInfo[item.video.path]?.isOldAndUnplayed == true,
                  progressPercentage = null,
                  isSelected = selectionManager.isSelected(item),
                  selectionNeighbors = neighbors,
                  onClick = {
                    if (selectionManager.isInSelectionMode) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      onVideoClick(item.video)
                    }
                  },
                  onLongClick = { selectionManager.handleLongClick(item) },
                  onThumbClick =
                    if (tapThumbnailToSelect) {
                      { selectionManager.toggleFromUser(item) }
                    } else {
                      {
                        if (selectionManager.isInSelectionMode) {
                          selectionManager.toggleFromUser(item)
                        } else {
                          onVideoClick(item.video)
                        }
                      }
                    },
                  isGridMode = true,
                  gridColumns = columns,
                  showSubtitleIndicator = showSubtitleIndicator,
                  uiConfig = videoCardUiConfig,
                )
              }

              is RecentlyPlayedItem.PlaylistItem -> {
                val folderModel =
                  VideoFolder(
                    bucketId = item.playlist.id.toString(),
                    name = item.playlist.name,
                    path = "",
                    videoCount = item.videoCount,
                    totalSize = 0,
                    totalDuration = 0,
                    lastModified = item.playlist.updatedAt / 1000,
                  )
                FolderCard(
                  folder = folderModel,
                  isSelected = selectionManager.isSelected(item),
                  selectionNeighbors = neighbors,
                  isRecentlyPlayed = false,
                  onClick = {
                    if (selectionManager.isInSelectionMode) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      coroutineScope.launch {
                        onPlaylistClick(item)
                      }
                    }
                  },
                  onLongClick = { selectionManager.handleLongClick(item) },
                  onThumbClick = {
                    if (tapThumbnailToSelect) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      if (selectionManager.isInSelectionMode) {
                        selectionManager.toggleFromUser(item)
                      } else {
                        coroutineScope.launch {
                          onPlaylistClick(item)
                        }
                      }
                    }
                  },
                  customIcon = Icons.RoundedFilled.PlaylistPlay,
                  showDateModified = true,
                  isGridMode = true,
                  viewPreferences = viewPreferences,
                )
              }
            }
          }
        }
        if (hasEnoughItems && scrollbarAlpha > 0.01f) {
          ExpressiveScrollBar(
            gridState = gridState,
            dragLabelProvider = { index: Int ->
              fastScrollGlyph(
                when (val item = recentItems.getOrNull(index)) {
                  is RecentlyPlayedItem.VideoItem -> item.video.displayName
                  is RecentlyPlayedItem.PlaylistItem -> item.playlist.name
                  null -> null
                },
              )
            },
            modifier =
              Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp, top = 6.dp, bottom = bottomClearance + 6.dp)
                .graphicsLayer { alpha = scrollbarAlpha },
          )
        }
      }
    } else {
      Box(
        modifier =
          Modifier
            .fillMaxSize(),
      ) {
        LazyColumn(
          state = listState,
          modifier = Modifier.fillMaxSize(),
          verticalArrangement = Arrangement.spacedBy(MediaSelectionListGap),
          contentPadding =
            PaddingValues(
              start = 8.dp,
              end = 8.dp,
              bottom = bottomClearance + 8.dp,
            ),
        ) {
          items(
            count = recentItems.size,
            key = { index -> recentlyPlayedItemKey(recentItems[index]) },
            contentType = { index ->
              when (recentItems[index]) {
                is RecentlyPlayedItem.VideoItem -> "video_item"
                is RecentlyPlayedItem.PlaylistItem -> "playlist_item"
              }
            },
          ) { index ->
            val neighbors =
              mediaSelectionNeighbors(index, recentItems.size, 1) { n ->
                selectionManager.isSelected(recentItems[n])
              }
            when (val item = recentItems[index]) {
              is RecentlyPlayedItem.VideoItem -> {
                VideoCard(
                  video = item.video,
                  progressPercentage = null,
                  isSelected = selectionManager.isSelected(item),
                  selectionNeighbors = neighbors,
                  onClick = {
                    if (selectionManager.isInSelectionMode) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      onVideoClick(item.video)
                    }
                  },
                  onLongClick = { selectionManager.handleLongClick(item) },
                  onThumbClick =
                    if (tapThumbnailToSelect) {
                      { selectionManager.toggleFromUser(item) }
                    } else {
                      {
                        if (selectionManager.isInSelectionMode) {
                          selectionManager.toggleFromUser(item)
                        } else {
                          onVideoClick(item.video)
                        }
                      }
                    },
                  isGridMode = false,
                  onSwipeAction =
                    swipeActions.video.takeUnless { selectionManager.isInSelectionMode || isInSelectionMode },
                  isWatched = swipePlaybackInfo[item.video.path]?.isWatched == true,
                  isOldAndUnplayed = swipePlaybackInfo[item.video.path]?.isOldAndUnplayed == true,
                  thumbnailWidthPx = if (isAudioTab) with(density) { audioCoverArtSize.dp.roundToPx() } else null,
                  thumbnailHeightPx = if (isAudioTab) with(density) { audioCoverArtSize.dp.roundToPx() } else null,
                  showSubtitleIndicator = showSubtitleIndicator,
                  uiConfig = videoCardUiConfig,
                )
              }

              is RecentlyPlayedItem.PlaylistItem -> {
                val folderModel =
                  VideoFolder(
                    bucketId = item.playlist.id.toString(),
                    name = item.playlist.name,
                    path = "",
                    videoCount = item.videoCount,
                    totalSize = 0,
                    totalDuration = 0,
                    lastModified = item.playlist.updatedAt / 1000,
                  )
                FolderCard(
                  folder = folderModel,
                  isSelected = selectionManager.isSelected(item),
                  selectionNeighbors = neighbors,
                  isRecentlyPlayed = false,
                  onClick = {
                    if (selectionManager.isInSelectionMode) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      coroutineScope.launch {
                        onPlaylistClick(item)
                      }
                    }
                  },
                  onLongClick = { selectionManager.handleLongClick(item) },
                  onThumbClick = {
                    if (tapThumbnailToSelect) {
                      selectionManager.toggleFromUser(item)
                    } else {
                      if (selectionManager.isInSelectionMode) {
                        selectionManager.toggleFromUser(item)
                      } else {
                        coroutineScope.launch {
                          onPlaylistClick(item)
                        }
                      }
                    }
                  },
                  customIcon = Icons.RoundedFilled.PlaylistPlay,
                  showDateModified = true,
                  isGridMode = false,
                  viewPreferences = viewPreferences,
                )
              }
            }
          }
        }
        if (hasEnoughItems && scrollbarAlpha > 0.01f) {
          ExpressiveScrollBar(
            listState = listState,
            dragLabelProvider = { index: Int ->
              fastScrollGlyph(
                when (val item = recentItems.getOrNull(index)) {
                  is RecentlyPlayedItem.VideoItem -> item.video.displayName
                  is RecentlyPlayedItem.PlaylistItem -> item.playlist.name
                  null -> null
                },
              )
            },
            modifier =
              Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 2.dp, top = 6.dp, bottom = bottomClearance + 6.dp)
                .graphicsLayer { alpha = scrollbarAlpha },
          )
        }
      }
    }
  }
}

internal fun recentGridColumns(
  availableWidthDp: Int,
  requestedColumns: Int = 0,
  isTelevision: Boolean = false,
): Int {
  val minimumWidth = if (isTelevision) 240 else 130
  val maximumColumns = ((availableWidthDp - 16 + 2) / (minimumWidth + 2)).coerceIn(1, 8)
  return if (requestedColumns > 0) requestedColumns.coerceIn(1, maximumColumns) else maximumColumns
}

private fun sortRecentItems(
  items: List<RecentlyPlayedItem>,
  type: RecentSortType,
  order: SortOrder,
): List<RecentlyPlayedItem> {
  val comparator =
    when (type) {
      RecentSortType.LastPlayed -> compareBy { item: RecentlyPlayedItem -> item.timestamp }
      RecentSortType.Name ->
        compareBy<RecentlyPlayedItem, String>(SortUtils.NaturalOrderComparator.DEFAULT) { item ->
          when (item) {
            is RecentlyPlayedItem.VideoItem -> item.video.displayName
            is RecentlyPlayedItem.PlaylistItem -> item.playlist.name
          }
        }
    }
  val ordered = if (order.isAscending) comparator else comparator.reversed()
  return items.sortedWith(ordered.thenBy(::recentlyPlayedItemKey))
}

private fun recentlyPlayedItemKey(item: RecentlyPlayedItem): String =
  when (item) {
    is RecentlyPlayedItem.VideoItem -> "video_${item.video.id}_${item.timestamp}_${item.video.path}"
    is RecentlyPlayedItem.PlaylistItem -> "playlist_${item.playlist.id}_${item.timestamp}_${item.mostRecentVideoPath}"
  }
