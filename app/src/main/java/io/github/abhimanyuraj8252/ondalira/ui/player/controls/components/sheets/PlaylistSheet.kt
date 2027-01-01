/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import android.net.Uri
import android.view.ViewConfiguration
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.LocalPlaybackSheets
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheetAction
import io.github.abhimanyuraj8252.ondalira.presentation.components.RemoteImage
import io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs.AddToPlaylistDialog
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalPlayerGlassSurfaceActive
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.MiniAudioVisualizer
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.connectedShape
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import io.github.abhimanyuraj8252.ondalira.ui.utils.ReorderFeedback
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberReorderFeedback
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.abs

fun PlaylistItem.toVideo(): Video {
  val cleanPath =
    if (path.startsWith("file://", ignoreCase = true)) {
      runCatching { Uri.parse(path).path }.getOrNull() ?: path.removePrefix("file://")
    } else {
      path.ifBlank { uri.path.orEmpty().ifBlank { uri.toString() } }
    }
  return Video(
    id = uri.toString().hashCode().toLong(),
    title = title,
    displayName = title,
    path = cleanPath,
    uri = uri,
    duration = 0L,
    durationFormatted = duration,
    size = 0L,
    sizeFormatted = "",
    dateModified = 0L,
    dateAdded = 0L,
    mimeType = if (isAudio) "audio/*" else "video/*",
    bucketId = "",
    bucketDisplayName = "",
    width = 0,
    height = 0,
    fps = 0f,
    resolution = resolution,
    isAudio = isAudio,
  )
}

// Every field is a read-only value (Uri is immutable), so rows whose item is unchanged skip
// recomposition when the queue is republished with copied items.
@Immutable
data class PlaylistItem(
  val uri: Uri,
  val title: String,
  val artist: String = "",
  val index: Int,
  val isPlaying: Boolean,
  val progressPercent: Float = 0f, // 0-100, progress of video watched
  val isWatched: Boolean = false, // True if video is fully watched (100%)
  val path: String = "", // Video path for thumbnail loading
  val duration: String = "", // Duration in formatted string (e.g., "10:30")
  val resolution: String = "", // Resolution (e.g., "1920x1080")
  val isAudio: Boolean = false,
  val tvgLogo: String = "", // M3U channel logo URL for fallback
  val networkConnectionId: Long? = null,
  val networkPath: String = "",
  val queueEntryId: Long = index.toLong(),
  val metadataLoading: Boolean = false,
)

@Composable
private fun PlaylistThumbnail(
  item: PlaylistItem,
  thumbnailRepository: ThumbnailRepository,
  contentDescription: String?,
  modifier: Modifier = Modifier,
  contentScale: ContentScale = ContentScale.Crop,
) {
  val revision by thumbnailRepository.cacheRevision.collectAsState()
  val generator by koinInject<io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences>().thumbnailGenerator.collectAsState()
  val isLocal =
    io.github.abhimanyuraj8252.ondalira.domain.thumbnail
      .isLocalArtworkSource(item.path.ifBlank { item.uri.toString() })
  val hasArtwork = !isLocal && item.tvgLogo.isNotBlank()
  val isYouTubeArtwork =
    remember(item.tvgLogo) {
      val host =
        runCatching {
          Uri
            .parse(item.tvgLogo)
            .host
            .orEmpty()
            .lowercase()
        }.getOrDefault("")
      host == "i.ytimg.com" || host.endsWith(".ytimg.com")
    }
  val cleanPath =
    remember(item.path, item.uri) {
      val raw = item.path.ifBlank { item.uri.toString() }
      if (raw.startsWith("file://", ignoreCase = true)) {
        runCatching { Uri.parse(raw).path }.getOrNull() ?: raw.removePrefix("file://")
      } else {
        raw
      }
    }
  val video =
    remember(item.uri, cleanPath, item.title, item.isAudio) {
      Video(
        id =
          item.uri
            .toString()
            .hashCode()
            .toLong(),
        title = item.title,
        displayName = item.title,
        path = cleanPath,
        uri = item.uri,
        duration = 0L,
        durationFormatted = item.duration,
        size = 0L,
        sizeFormatted = "",
        dateModified = 0L,
        dateAdded = 0L,
        mimeType = if (item.isAudio) "audio/*" else "video/*",
        bucketId = "",
        bucketDisplayName = "",
        width = 0,
        height = 0,
        fps = 0f,
        resolution = item.resolution,
        isAudio = item.isAudio,
      )
    }
  val (thumbWidth, thumbHeight) =
    remember(item.isAudio) {
      if (item.isAudio) 512 to 512 else PLAYLIST_THUMBNAIL_WIDTH to PLAYLIST_THUMBNAIL_HEIGHT
    }
  val thumbnailKey =
    remember(video, item.networkConnectionId, item.networkPath, thumbWidth, thumbHeight, generator, revision) {
      if (item.networkConnectionId != null && item.networkPath.isNotBlank()) {
        "network-playlist|${item.networkConnectionId}|${item.networkPath}|$thumbWidth|$thumbHeight|$revision"
      } else {
        "${item.uri}|$thumbWidth|$thumbHeight|$generator|$revision"
      }
    }
  var bitmap by remember(thumbnailKey) {
    mutableStateOf(
      if (!hasArtwork && (item.networkConnectionId == null || item.networkPath.isBlank())) {
        thumbnailRepository.peekThumbnailFromMemory(video, thumbWidth, thumbHeight)
      } else {
        null
      },
    )
  }

  LaunchedEffect(thumbnailKey) {
    // Bounded retry while visible: a transient extraction failure must not
    // leave the fallback up for the whole session (repository throttles 20s).
    var attempt = 0
    while (!hasArtwork && bitmap == null && attempt < 3) {
      if (attempt > 0) kotlinx.coroutines.delay(if (attempt == 1) 21_000L else 45_000L)
      attempt++
      bitmap =
        withContext(Dispatchers.IO) {
          val connectionId = item.networkConnectionId
          if (connectionId != null && item.networkPath.isNotBlank()) {
            thumbnailRepository.getThumbnailForNetworkSource(
              connectionId = connectionId,
              path = item.networkPath,
              widthPx = thumbWidth,
              heightPx = thumbHeight,
            )
          } else {
            thumbnailRepository.getThumbnail(video, thumbWidth, thumbHeight)
          }
        }
    }
  }

  // A frame grabbed from a black intro/fade must never render as an empty black box:
  // treat a (near-)uniform black bitmap as missing so the premium fallback shows instead.
  val nearBlackFrame = remember(bitmap) { bitmap?.let { isNearBlackFrame(it) } ?: false }
  val currentImageBitmap =
    remember(bitmap, nearBlackFrame) {
      if (nearBlackFrame) null else bitmap?.asImageBitmap()
    }
  val isEdgeToEdge = item.isAudio || isYouTubeArtwork
  if (hasArtwork) {
    RemoteImage(
      maxDimensionPx = maxOf(thumbWidth, thumbHeight),
      url = item.tvgLogo,
      contentDescription = contentDescription,
      contentScale = if (isEdgeToEdge) ContentScale.Crop else contentScale,
      modifier = if (isEdgeToEdge) modifier else modifier.padding(4.dp),
    )
  } else if (currentImageBitmap != null) {
    androidx.compose.foundation.Image(
      bitmap = currentImageBitmap,
      contentDescription = contentDescription,
      modifier = modifier,
      contentScale = contentScale,
    )
  }
}

/**
 * Cheap sampled check (at most 24x14 pixels) for a uniformly black extracted frame.
 * Strict thresholds keep genuinely dark scenes; hardware bitmaps that cannot be sampled
 * are assumed to be real artwork.
 */
private fun isNearBlackFrame(bitmap: android.graphics.Bitmap): Boolean =
  runCatching {
    val columns = 24
    val rows = 14
    var luminanceSum = 0L
    var luminanceMax = 0
    var samples = 0
    for (row in 0 until rows) {
      val y = ((row + 0.5f) * bitmap.height / rows).toInt().coerceIn(0, bitmap.height - 1)
      for (column in 0 until columns) {
        val x = ((column + 0.5f) * bitmap.width / columns).toInt().coerceIn(0, bitmap.width - 1)
        val pixel = bitmap.getPixel(x, y)
        val luminance =
          (android.graphics.Color.red(pixel) * 299 +
            android.graphics.Color.green(pixel) * 587 +
            android.graphics.Color.blue(pixel) * 114) / 1000
        luminanceSum += luminance
        if (luminance > luminanceMax) luminanceMax = luminance
        samples++
      }
    }
    samples > 0 && luminanceSum / samples < 12 && luminanceMax < 40
  }.getOrDefault(false)

// Bounded decode size for the full-width 16:9 card artwork (low-end friendly).
private const val PLAYLIST_THUMBNAIL_WIDTH = 640
private const val PLAYLIST_THUMBNAIL_HEIGHT = 360

// Inset plus thumbnail radius equals the connected outer corner, so the end items round concentrically.
private val PlaylistItemInset = 12.dp
private val PlaylistThumbnailCorner = AppConnectedShapeTokens.outerCorner - PlaylistItemInset

@Composable
fun PlaylistSheet(
  playlist: ImmutableList<PlaylistItem>,
  onDismissRequest: () -> Unit,
  onItemClick: (PlaylistItem) -> Unit,
  onReorder: ((Int, Int) -> Unit)? = null,
  onRemove: ((Int) -> Unit)? = null,
  totalCount: Int = playlist.size,
  isM3UPlaylist: Boolean = false,
  playerPreferences: io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences,
  isSwipeActive: Boolean = false,
  swipeOffset: Float = 0f,
  isAudioOnly: Boolean = false,
  modifier: Modifier = Modifier,
  onOpenSleepTimer: (() -> Unit)? = null,
) {
  val configuration = LocalConfiguration.current
  val thumbnailRepository = koinInject<ThumbnailRepository>()

  val accentColor = MaterialTheme.colorScheme.primary

  // Check portrait mode
  val isPortrait = configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT

  // Portrait mode => list mode (v2.5.0 behavior: grid toggle is landscape-only,
  // portrait is always forced to list so phones/tablet portrait stay readable)
  val isListModePreference by playerPreferences.playlistViewMode.collectAsState()
  var isListMode by remember { mutableStateOf(if (isPortrait) true else isListModePreference) }

  LaunchedEffect(isPortrait) {
    if (isPortrait && !isListMode) {
      isListMode = true
    }
  }

  // Update preference when view mode changes (only in landscape)
  LaunchedEffect(isListMode) {
    if (!isPortrait && isListMode != isListModePreference) {
      playerPreferences.playlistViewMode.set(isListMode)
    }
  }

  // Scroll state for the playlist
  val lazyListState = rememberLazyListState()
  val gridState = rememberLazyGridState()
  // Video overlay only: grid mode becomes a proper multi-row grid filling the widened
  // right rail. The old bottom sheet (music player) keeps the single-row LazyRow below.
  val useOverlayGrid = LocalPlaybackSheets.current && !isListMode && !isPortrait

  // Find the currently playing item index - tracks changes in playlist items
  val playingItemIndex = remember(playlist) { playlist.indexOfFirst { it.isPlaying } }
  val playingItemKey = playlist.getOrNull(playingItemIndex)?.queueEntryId

  var hasPositionedInitialPlayingItem by remember { mutableStateOf(false) }

  // Position the initial item without competing with the sheet entrance animation. Animate only
  // actual track changes: moving the playing row must not scroll it back to the top.
  LaunchedEffect(playingItemKey, isListMode) {
    if (playingItemIndex >= 0) {
      if (useOverlayGrid) {
        if (hasPositionedInitialPlayingItem) {
          gridState.animateScrollToItem(playingItemIndex)
        } else {
          gridState.scrollToItem(playingItemIndex)
          hasPositionedInitialPlayingItem = true
        }
      } else if (hasPositionedInitialPlayingItem) {
        val distanceFromVisibleItem = playingItemIndex - lazyListState.firstVisibleItemIndex
        if (abs(distanceFromVisibleItem) > PLAYLIST_SCROLL_APPROACH_ITEMS) {
          val approachOffset =
            if (distanceFromVisibleItem > 0) {
              PLAYLIST_SCROLL_APPROACH_ITEMS
            } else {
              -PLAYLIST_SCROLL_APPROACH_ITEMS
            }
          val approachIndex = playingItemIndex - approachOffset
          lazyListState.scrollToItem(approachIndex.coerceIn(0, playlist.lastIndex))
        }
        lazyListState.animateScrollToItem(playingItemIndex)
      } else {
        lazyListState.scrollToItem(playingItemIndex)
        hasPositionedInitialPlayingItem = true
      }
    }
  }

  var showAddToPlaylistDialog by rememberSaveable { mutableStateOf(false) }

  PlayerSheet(
    onDismissRequest = onDismissRequest,
    modifier = Modifier.fillMaxWidth(),
    title = stringResource(if (playingItemIndex >= 0) R.string.ui_now_playing else R.string.player_up_next_title),
    subtitle = pluralStringResource(R.plurals.playlist_item_count_value, totalCount, totalCount),
    leadingIcon = Icons.RoundedFilled.QueueMusic,
    actions = {
      onOpenSleepTimer?.let {
        val sleepTimerRemaining by PlaybackSession.sleepTimerRemaining.collectAsStateWithLifecycle()
        PlayerSheetAction(
          Icons.RoundedFilled.MoonStars,
          stringResource(R.string.timer_title),
          it,
          highlighted = sleepTimerRemaining > 0,
        )
      }
      PlayerSheetAction(Icons.RoundedFilled.PlaylistAdd, stringResource(R.string.save_queue_as_playlist), {
        showAddToPlaylistDialog =
          true
      })
      if (!isPortrait) {
        PlayerSheetAction(
          if (isListMode) Icons.RoundedFilled.GridView else Icons.RoundedFilled.ViewList,
          stringResource(if (isListMode) R.string.playlist_view_grid else R.string.playlist_view_list),
          { isListMode = !isListMode },
        )
      }
    },
    customMaxWidth =
      when {
        useOverlayGrid -> 960.dp
        !isPortrait && !isListMode && configuration.smallestScreenWidthDp >= 600 -> 1280.dp
        else -> null
      },
    isSwipeActive = isSwipeActive,
    swipeOffset = swipeOffset,
    useFrostedGlass = true,
  ) {
    val horizontalPadding = if (isListMode) 0.dp else MaterialTheme.spacing.medium
    Column(
      modifier =
        modifier.padding(
          start = horizontalPadding,
          top = if (isListMode) 0.dp else MaterialTheme.spacing.smaller,
          end = horizontalPadding,
          bottom = MaterialTheme.spacing.smaller,
        ),
    ) {
      // Conditional rendering based on view mode
      if (isListMode) {
        // Vertical list mode (original implementation)
        // Keep a stable drag preview while queue metadata updates in the background.
        var displayPlaylist by remember { mutableStateOf(playlist) }
        var dragInProgress by remember { mutableStateOf(false) }
        var pendingOrder by remember { mutableStateOf<List<Long>?>(null) }
        LaunchedEffect(playlist, dragInProgress, pendingOrder) {
          if (!dragInProgress) {
            val expected = pendingOrder
            val incomingOrder = playlist.map { it.queueEntryId }
            if (expected == null || incomingOrder == expected || incomingOrder.toSet() != expected.toSet()) {
              pendingOrder = null
              displayPlaylist = playlist
            }
          }
        }

        val showDragHandle = onReorder != null && !isM3UPlaylist && displayPlaylist.size > 1
        // Horizontal swipe and the drag handle use different axes, so removal stays available on
        // playlists that can also be reordered.
        val swipeRemovalEnabled = onRemove != null && !isM3UPlaylist

        var dragStartIndex by remember { mutableIntStateOf(-1) }
        var dragEndIndex by remember { mutableIntStateOf(-1) }
        val reorderFeedback = rememberReorderFeedback()

        val reorderableLazyListState =
          rememberReorderableLazyListState(lazyListState) { from, to ->
            if (showDragHandle) {
              if (dragStartIndex == -1) {
                dragStartIndex = from.index
              }
              dragEndIndex = to.index
              if (from.index in displayPlaylist.indices &&
                to.index in displayPlaylist.indices &&
                from.index != to.index
              ) {
                displayPlaylist =
                  displayPlaylist
                    .toMutableList()
                    .apply {
                      add(to.index, removeAt(from.index))
                    }.toImmutableList()
                reorderFeedback.move(from.index, to.index)
              }
            }
          }

        LazyColumn(
          state = lazyListState,
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(top = MaterialTheme.spacing.smaller, bottom = 16.dp),
          verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
        ) {
          items(
            displayPlaylist.size,
            key = { index -> displayPlaylist[index].queueEntryId },
            contentType = { "playlist_row" },
          ) { index ->
            val item = displayPlaylist[index]
            val rowShape = connectedShape(index, displayPlaylist.size, ConnectedLayout.Vertical)
            if (showDragHandle) {
              ReorderableItem(
                reorderableLazyListState,
                key = item.queueEntryId,
                animateItemModifier = Modifier,
              ) { isDragging ->
                val isDraggingPrev = remember { mutableStateOf(false) }
                LaunchedEffect(isDragging) {
                  if (isDraggingPrev.value && !isDragging) {
                    if (dragStartIndex != -1 && dragEndIndex != -1 && dragStartIndex != dragEndIndex) {
                      pendingOrder = displayPlaylist.map { it.queueEntryId }
                      onReorder.invoke(dragStartIndex, dragEndIndex)
                    }
                    dragInProgress = false
                    dragStartIndex = -1
                    dragEndIndex = -1
                  }
                  isDraggingPrev.value = isDragging
                }

                PlaylistTrackListItem(
                  item = item,
                  thumbnailRepository = thumbnailRepository,
                  onClick = { onItemClick(item.copy(index = index)) },
                  skipThumbnail = false,
                  accentColor = accentColor,
                  isAudioOnly = isAudioOnly,
                  displayPosition = index,
                  shape = rowShape,
                  onRemove = { onRemove?.invoke(index) },
                  isSwipeRemovalEnabled = swipeRemovalEnabled,
                  dragHandle = {
                    DragHandle(
                      scope = this,
                      isDragging = isDragging,
                      feedback = reorderFeedback,
                      onDragStart = { dragInProgress = true },
                      onArtwork = true,
                    )
                  },
                )
              }
            } else {
              PlaylistTrackListItem(
                item = item,
                thumbnailRepository = thumbnailRepository,
                onClick = { onItemClick(item.copy(index = index)) },
                skipThumbnail = false,
                accentColor = accentColor,
                isAudioOnly = isAudioOnly,
                displayPosition = index,
                shape = rowShape,
                onRemove = { onRemove?.invoke(index) },
                isSwipeRemovalEnabled = swipeRemovalEnabled,
              )
            }
          }
        }
      } else if (useOverlayGrid) {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 170.dp),
          state = gridState,
          modifier = Modifier.fillMaxWidth(),
          contentPadding =
            PaddingValues(
              horizontal = MaterialTheme.spacing.medium,
              vertical = MaterialTheme.spacing.small,
            ),
          horizontalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
          verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
        ) {
          items(
            playlist.size,
            key = { playlist[it].queueEntryId },
            contentType = { "playlist_grid_item" },
          ) { index ->
            val item = playlist[index]
            PlaylistTrackGridItem(
              item = item,
              thumbnailRepository = thumbnailRepository,
              onClick = { onItemClick(item) },
              skipThumbnail = false,
              isAudioOnly = isAudioOnly,
              cardWidth = Dp.Unspecified,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      } else {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
          val cardWidth =
            if (configuration.smallestScreenWidthDp >= 600) {
              ((maxWidth - AppConnectedShapeTokens.spacing * 4) / 5 - 1.dp).coerceIn(140.dp, 200.dp)
            } else {
              200.dp
            }
          LazyRow(
            state = lazyListState,
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(vertical = MaterialTheme.spacing.small),
            horizontalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
          ) {
            items(
              playlist.size,
              key = { playlist[it].queueEntryId },
              contentType = { "playlist_grid_item" },
            ) { index ->
              val item = playlist[index]
              PlaylistTrackGridItem(
                item = item,
                shape = connectedShape(index, playlist.size, ConnectedLayout.Horizontal),
                thumbnailRepository = thumbnailRepository,
                onClick = { onItemClick(item) },
                skipThumbnail = false,
                isAudioOnly = isAudioOnly,
                cardWidth = cardWidth,
              )
            }
          }
        }
      }
    }
  }

  if (showAddToPlaylistDialog && playlist.isNotEmpty()) {
    val queueVideos = remember(playlist) { playlist.map { it.toVideo() } }
    AddToPlaylistDialog(
      isOpen = true,
      videos = queueVideos,
      onDismiss = { showAddToPlaylistDialog = false },
      onSuccess = { showAddToPlaylistDialog = false },
    )
  }
}

@Composable
private fun DragHandle(
  scope: ReorderableCollectionItemScope,
  isDragging: Boolean,
  feedback: ReorderFeedback,
  onDragStart: () -> Unit = {},
  modifier: Modifier = Modifier,
  // Sitting on artwork needs a near-opaque container so the handle stays readable
  // over any thumbnail, in light, dark and glass modes alike.
  onArtwork: Boolean = false,
) {
  Box(
    modifier =
      with(scope) {
        modifier
          .size(40.dp)
          .clip(RoundedCornerShape(14.dp))
          .background(
            when {
              isDragging -> MaterialTheme.colorScheme.primaryContainer
              onArtwork -> MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f)
              else -> playlistUnselectedRowColor()
            },
          ).draggableHandle(
            interactionSource = feedback.interactions,
            onDragStarted = {
              onDragStart()
              feedback.start()
            },
          )
      },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      imageVector = Icons.RoundedFilled.DragHandle,
      contentDescription = "Drag to reorder",
      tint =
        when {
          isDragging -> MaterialTheme.colorScheme.primary
          onArtwork -> MaterialTheme.colorScheme.onSurface
          else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
      modifier = Modifier.size(24.dp),
    )
  }
}

/**
 * Artwork frame shared by the list card and the grid card: full-width thumbnail on top
 * with a premium gradient + monogram fallback underneath, so a missing or black frame
 * never shows as an empty black box. Badges/handles are overlaid via [content].
 */
@Composable
private fun PlaylistArtworkFrame(
  item: PlaylistItem,
  thumbnailRepository: ThumbnailRepository,
  skipThumbnail: Boolean,
  isAudioItem: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  // Deterministic per-title gradient so fallback cards still feel distinct, not templated.
  val gradient =
    remember(item.title, colors) {
      val palettes =
        listOf(
          colors.primaryContainer to colors.secondaryContainer,
          colors.secondaryContainer to colors.tertiaryContainer,
          colors.tertiaryContainer to colors.primaryContainer,
        )
      val (start, end) = palettes[(item.title.hashCode() and Int.MAX_VALUE) % palettes.size]
      Brush.linearGradient(listOf(start, end))
    }
  val monogram =
    remember(item.title) {
      item.title.stripExtension().firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString()
    }
  Box(
    modifier =
      modifier
        .clip(RoundedCornerShape(PlaylistThumbnailCorner))
        .background(gradient),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier
          .size(64.dp)
          .clip(CircleShape)
          .background(colors.onSurface.copy(alpha = 0.08f)),
      contentAlignment = Alignment.Center,
    ) {
      if (monogram != null) {
        Text(
          text = monogram,
          style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
          color = accentColor.copy(alpha = 0.85f),
          maxLines = 1,
          softWrap = false,
        )
      } else {
        Icon(
          imageVector = if (isAudioItem) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.Videocam,
          contentDescription = null,
          tint = colors.onSurfaceVariant.copy(alpha = 0.8f),
          modifier = Modifier.size(32.dp),
        )
      }
    }
    if (!skipThumbnail) {
      PlaylistThumbnail(
        item = item,
        thumbnailRepository = thumbnailRepository,
        contentDescription = stringResource(R.string.ui_thumbnail),
        modifier = Modifier.matchParentSize(),
        contentScale = ContentScale.Crop,
      )
    }
    // Watched progress along the artwork's bottom edge; overlay only, never resizes the card.
    if (item.progressPercent > 1f && item.progressPercent < 99f) {
      Box(
        modifier =
          Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth()
            .height(3.dp)
            .background(Color.White.copy(alpha = 0.35f)),
      ) {
        Box(
          modifier =
            Modifier
              .fillMaxWidth((item.progressPercent / 100f).coerceIn(0f, 1f))
              .height(3.dp)
              .background(accentColor),
        )
      }
    }
    content()
  }
}

/** Queue position badge overlaid on the artwork; readable over any thumbnail. */
@Composable
private fun PlaylistNumberBadge(
  position: Int,
  isPlaying: Boolean,
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    color = if (isPlaying) accentColor else Color.Black.copy(alpha = 0.55f),
    shape = RoundedCornerShape(50),
  ) {
    Text(
      text = "${position + 1}",
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
      style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
      color = if (isPlaying) MaterialTheme.colorScheme.onPrimary else Color.White,
      maxLines = 1,
      softWrap = false,
    )
  }
}

/** "Now Playing" pill overlaid on the artwork; the playing card keeps the same size. */
@Composable
private fun PlaylistPlayingPill(
  accentColor: Color,
  modifier: Modifier = Modifier,
) {
  val paused by PlaybackSession.propBoolean["pause"].collectAsState()
  Surface(
    modifier = modifier,
    color = accentColor,
    shape = RoundedCornerShape(50),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      MiniAudioVisualizer(
        isPlaying = paused != true,
        color = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(width = 16.dp, height = 14.dp),
      )
      Text(
        text = stringResource(R.string.ui_now_playing),
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onPrimary,
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

/** Duration/resolution chip: one line, never wraps (e.g. "718x1280" stays whole). */
@Composable
private fun PlaylistMetaChip(
  text: String,
  isPlaying: Boolean,
  accentColor: Color,
) {
  Surface(
    color = playlistChipColor(isPlaying),
    shape = RoundedCornerShape(6.dp),
  ) {
    Text(
      text = text,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
      style =
        MaterialTheme.typography.labelSmall.copy(
          fontSize = 11.sp,
          fontWeight = FontWeight.Medium,
        ),
      color = if (isPlaying) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
fun PlaylistTrackListItem(
  item: PlaylistItem,
  thumbnailRepository: ThumbnailRepository,
  onClick: () -> Unit,
  skipThumbnail: Boolean = false,
  accentColor: Color,
  isAudioOnly: Boolean = false,
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(12.dp),
  displayPosition: Int = item.index,
  onRemove: () -> Unit = {},
  isSwipeRemovalEnabled: Boolean = false,
  dragHandle: @Composable () -> Unit = {},
) {
  val isAudioItem = item.isAudio || isAudioOnly
  val effectiveItem =
    remember(item, isAudioItem) {
      if (item.isAudio != isAudioItem) item.copy(isAudio = isAudioItem) else item
    }

  val context = LocalContext.current
  val density = LocalDensity.current
  val swipeThresholdPx = with(density) { 64.dp.toPx() }
  val swipeLimitPx = swipeThresholdPx * 1.5f

  var dragOffset by remember(item.queueEntryId) { mutableFloatStateOf(0f) }
  var dragging by remember(item.queueEntryId) { mutableStateOf(false) }
  val swipeOffset =
    animateFloatAsState(
      targetValue = if (dragging) dragOffset else 0f,
      animationSpec = tween(durationMillis = 120),
    ).value

  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(
          horizontal = MaterialTheme.spacing.medium,
          vertical = 0.dp,
        ).clip(shape)
        .graphicsLayer { translationX = swipeOffset }
        .clickable(onClick = onClick)
        // Re-key on the row position: the gesture invokes the removal callback captured here, so a
        // stale key would remove the wrong item after rows shift.
        .pointerInput(item.queueEntryId, displayPosition, isSwipeRemovalEnabled) {
          if (!isSwipeRemovalEnabled) return@pointerInput
          val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
          awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var totalDeltaX = 0f
            var totalDeltaY = 0f
            var dragStarted = false
            try {
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                val currentPos = change.position
                val prevPos = change.previousPosition
                totalDeltaX += currentPos.x - prevPos.x
                totalDeltaY += currentPos.y - prevPos.y
                if (!dragStarted) {
                  if (change.isConsumed) break
                  if (
                    abs(totalDeltaX) > touchSlop &&
                    abs(totalDeltaX) > abs(totalDeltaY)
                  ) {
                    dragStarted = true
                    dragging = true
                    dragOffset = 0f
                    change.consume()
                  } else if (abs(totalDeltaY) > touchSlop) {
                    // Vertical scrolling took precedence; release the gesture so the list scrolls.
                    break
                  }
                } else {
                  change.consume()
                  dragOffset =
                    (dragOffset + (currentPos.x - prevPos.x)).coerceIn(
                      -swipeLimitPx,
                      swipeLimitPx,
                    )
                }
              }
              if (dragStarted) {
                dragging = false
                if (abs(dragOffset) >= swipeThresholdPx) {
                  onRemove()
                } else {
                  dragOffset = 0f
                }
              }
            } finally {
              if (dragStarted) dragging = false
            }
          }
        },
    color =
      if (effectiveItem.isPlaying) {
        animatedPlayerSheetSelectionColor(true, label = "playlistItemSelection")
      } else {
        playlistUnselectedRowColor()
      },
    shape = shape,
    // Premium playing highlight that does not change the card's size.
    border = if (item.isPlaying) BorderStroke(1.5.dp, accentColor) else null,
  ) {
    // Card layout: full-width 16:9 artwork on top, then the title at full width and a
    // single meta line below. Nothing shares the title's row, so the title can never be
    // squeezed by the thumbnail, number, badges or drag handle (the old horizontal row
    // starved it on narrow sheets and wrapped the chips character by character).
    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(PlaylistItemInset),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      PlaylistArtworkFrame(
        item = effectiveItem,
        thumbnailRepository = thumbnailRepository,
        skipThumbnail = skipThumbnail,
        isAudioItem = isAudioItem,
        accentColor = accentColor,
        modifier =
          Modifier
            .fillMaxWidth()
            .aspectRatio(16f / 9f),
      ) {
        PlaylistNumberBadge(
          position = displayPosition,
          isPlaying = item.isPlaying,
          accentColor = accentColor,
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .padding(8.dp),
        )
        Box(
          modifier =
            Modifier
              .align(Alignment.TopEnd)
              .padding(8.dp),
        ) {
          dragHandle()
        }
        if (item.isPlaying) {
          PlaylistPlayingPill(
            accentColor = accentColor,
            modifier =
              Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp),
          )
        }
      }

      Column(
        modifier = Modifier.padding(horizontal = 2.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        // Full-width title, always exactly two lines tall so every card — playing or
        // not — is the same height.
        Text(
          text = item.title.stripExtension(),
          style =
            MaterialTheme.typography.bodyLarge.copy(
              fontWeight = if (item.isPlaying) FontWeight.Bold else FontWeight.SemiBold,
              lineHeight = 22.sp,
              color =
                if (item.isPlaying) {
                  accentColor
                } else if (item.isWatched) {
                  MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
            ),
          minLines = 2,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (item.artist.isNotBlank()) {
          Text(
            text = item.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // One meta line: duration + resolution chips, never wrapping.
        // Missing metadata is not a loading state once probing has finished.
        Row(
          modifier = Modifier.heightIn(min = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (item.duration.isNotEmpty()) {
            PlaylistMetaChip(item.duration, item.isPlaying, accentColor)
          } else if (item.metadataLoading) {
            LoadingChip(width = 40.dp)
          }

          if (item.resolution.isNotEmpty()) {
            PlaylistMetaChip(item.resolution, item.isPlaying, accentColor)
          } else if (!item.isAudio && item.metadataLoading) {
            LoadingChip(width = 60.dp)
          }
        }
      }
    }
  }
}

@Composable
fun PlaylistTrackGridItem(
  item: PlaylistItem,
  thumbnailRepository: ThumbnailRepository,
  onClick: () -> Unit,
  skipThumbnail: Boolean = false,
  isAudioOnly: Boolean = false,
  modifier: Modifier = Modifier,
  shape: Shape = RoundedCornerShape(12.dp),
  cardWidth: Dp = 200.dp,
) {
  val isAudioItem = item.isAudio || isAudioOnly
  val effectiveItem =
    remember(item, isAudioItem) {
      if (item.isAudio != isAudioItem) item.copy(isAudio = isAudioItem) else item
    }

  val accentColor = MaterialTheme.colorScheme.primary

  // YouTube-style vertical card, same artwork/title/meta structure as the list card.
  Surface(
    modifier =
      modifier
        .then(if (cardWidth == Dp.Unspecified) Modifier.fillMaxWidth() else Modifier.width(cardWidth))
        .clip(shape)
        .clickable(onClick = onClick),
    color =
      if (effectiveItem.isPlaying) {
        animatedPlayerSheetSelectionColor(true, label = "playlistItemSelection")
      } else {
        playlistUnselectedRowColor()
      },
    shape = shape,
    border = if (item.isPlaying) BorderStroke(1.5.dp, accentColor) else null,
  ) {
    Column(
      modifier = Modifier.padding(PlaylistItemInset),
      verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.smaller),
    ) {
      PlaylistArtworkFrame(
        item = effectiveItem,
        thumbnailRepository = thumbnailRepository,
        skipThumbnail = skipThumbnail,
        isAudioItem = isAudioItem,
        accentColor = accentColor,
        modifier =
          Modifier
            .fillMaxWidth()
            .then(
              // Album art stays square in the landscape grid; video is always 16:9.
              if (isAudioItem) Modifier.aspectRatio(1f) else Modifier.aspectRatio(16f / 9f),
            ),
      ) {
        PlaylistNumberBadge(
          position = item.index,
          isPlaying = item.isPlaying,
          accentColor = accentColor,
          modifier =
            Modifier
              .align(Alignment.TopStart)
              .padding(6.dp),
        )

        // Duration badge in bottom-right, never wraps.
        if (item.duration.isNotEmpty()) {
          Box(
            modifier =
              Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp)
                .background(
                  color = Color.Black.copy(alpha = 0.8f),
                  shape = RoundedCornerShape(4.dp),
                ).padding(horizontal = 6.dp, vertical = 2.dp),
          ) {
            Text(
              text = item.duration,
              style =
                MaterialTheme.typography.labelSmall.copy(
                  fontSize = 11.sp,
                  fontWeight = FontWeight.Medium,
                ),
              color = Color.White,
              maxLines = 1,
              softWrap = false,
            )
          }
        } else if (item.metadataLoading) {
          Box(
            modifier =
              Modifier
                .align(Alignment.BottomEnd)
                .padding(6.dp),
          ) {
            LoadingChip(width = 40.dp, height = 18.dp, isDark = true)
          }
        }

        if (item.isPlaying) {
          PlaylistPlayingPill(
            accentColor = accentColor,
            modifier =
              Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp),
          )
        }
      }

      Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = item.title.stripExtension(),
          style =
            MaterialTheme.typography.bodyMedium.copy(
              fontWeight = if (item.isPlaying) FontWeight.Bold else FontWeight.Medium,
              fontSize = 14.sp,
              color =
                if (item.isPlaying) {
                  accentColor
                } else if (item.isWatched) {
                  MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
            ),
          minLines = 2,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (item.artist.isNotBlank()) {
          Text(
            text = item.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
        }

        // One meta line; the chip never wraps and missing metadata is not a
        // permanent loading shimmer once probing has finished.
        Row(
          modifier = Modifier.heightIn(min = 24.dp),
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (item.resolution.isNotEmpty()) {
            PlaylistMetaChip(item.resolution, item.isPlaying, accentColor)
          } else if (!item.isAudio && item.metadataLoading) {
            LoadingChip(width = 60.dp)
          }
          Spacer(Modifier.weight(1f))
        }
      }
    }
  }
}

@Composable
fun LoadingChip(
  width: androidx.compose.ui.unit.Dp,
  height: androidx.compose.ui.unit.Dp = 18.dp,
  isDark: Boolean = false,
  modifier: Modifier = Modifier,
) {
  val infiniteTransition = rememberInfiniteTransition(label = "shimmer")
  val shimmerTranslate =
    infiniteTransition.animateFloat(
      initialValue = 0f,
      targetValue = 1000f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 1200, easing = LinearEasing),
          repeatMode = RepeatMode.Restart,
        ),
      label = "shimmer",
    )

  val baseColor =
    if (isDark) {
      Color.White.copy(alpha = 0.1f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerHighest
    }

  val shimmerColor =
    if (isDark) {
      Color.White.copy(alpha = 0.2f)
    } else {
      MaterialTheme.colorScheme.surfaceContainerHigh
    }

  Box(
    modifier =
      modifier
        .width(width)
        .height(height)
        .clip(RoundedCornerShape(4.dp))
        // Read the sweep while drawing so the chip redraws each frame without recomposing.
        .drawBehind {
          drawRect(
            Brush.linearGradient(
              colors =
                listOf(
                  baseColor,
                  shimmerColor,
                  baseColor,
                ),
              start = Offset(shimmerTranslate.value - 200f, 0f),
              end = Offset(shimmerTranslate.value, 0f),
            ),
          )
        },
  )
}

private fun String.stripExtension(): String {
  val dotIndex = lastIndexOf('.')
  if (dotIndex <= 0) return this
  val ext = substring(dotIndex + 1)
  return if (ext.length in 2..5 && ext.none { it.isWhitespace() }) substring(0, dotIndex) else this
}

/**
 * Unselected playlist rows read the shared frosted palette on a liquid-glass sheet and
 * keep their plain, non-glass container when the sheet is solid.
 */
@Composable
private fun playlistUnselectedRowColor(): Color =
  if (LocalPlayerGlassSurfaceActive.current) {
    playerSheetSelectionColor(false)
  } else {
    MaterialTheme.colorScheme.surfaceContainerLow
  }

/** Small duration/resolution/status chips, translated the same way as the rows. */
@Composable
private fun playlistChipColor(isPlaying: Boolean): Color =
  when {
    isPlaying -> MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    LocalPlayerGlassSurfaceActive.current -> playerSheetSelectionColor(false)
    else -> MaterialTheme.colorScheme.surfaceContainerHighest
  }

private const val PLAYLIST_SCROLL_APPROACH_ITEMS = 6
