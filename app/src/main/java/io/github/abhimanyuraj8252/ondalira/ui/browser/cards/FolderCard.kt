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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.archive.ZipArchiveMedia
import io.github.abhimanyuraj8252.ondalira.domain.media.model.VideoFolder
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPageViewPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailGenerator
import io.github.abhimanyuraj8252.ondalira.preferences.VideoSwipeAction
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvContextMenu
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.ui.theme.onWallpaper
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberConnectedShape
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvFocusMemory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@androidx.compose.runtime.Immutable
data class FolderCardUiConfig(
  val unlimitedNameLines: Boolean = false,
  val showTotalVideosChip: Boolean = true,
  val showTotalDurationChip: Boolean = true,
  val showTotalSizeChip: Boolean = true,
  val showDateChip: Boolean = false,
  val showFolderPath: Boolean = false,
  val centerGridTitles: Boolean = false,
  val showFolderThumbnails: Boolean = false,
  val includeAudio: Boolean = false,
  val swipeLeft: VideoSwipeAction = VideoSwipeAction.AddToPlaylist,
  val swipeRight: VideoSwipeAction = VideoSwipeAction.ToggleWatched,
  val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator.Auto,
)

/** Hoist this once per screen and pass the result to every card rather than collecting per item. */
@Composable
fun rememberFolderCardUiConfig(viewPreferences: BrowserPageViewPreferences? = null): FolderCardUiConfig {
  val appearancePreferences = koinInject<AppearancePreferences>()
  val browserPreferences = koinInject<BrowserPreferences>()

  val unlimitedNameLines by (viewPreferences?.unlimitedNameLines ?: appearancePreferences.unlimitedNameLines)
    .collectAsState()
  val showTotalVideosChip by (viewPreferences?.showItemCount ?: browserPreferences.showTotalVideosChip).collectAsState()
  val showTotalDurationChip by browserPreferences.showTotalDurationChip.collectAsState()
  val showTotalSizeChip by browserPreferences.showTotalSizeChip.collectAsState()
  val showDateChip by (viewPreferences?.showDateChip ?: browserPreferences.showDateChip).collectAsState()
  val showFolderPath by browserPreferences.showFolderPath.collectAsState()
  val centerGridTitles by (viewPreferences?.centerGridTitles ?: browserPreferences.centerGridTitles).collectAsState()
  val showFolderThumbnails by (viewPreferences?.showThumbnails ?: browserPreferences.showFolderThumbnails)
    .collectAsState()
  val thumbnailGenerator by browserPreferences.thumbnailGenerator.collectAsState()
  val includeAudio by browserPreferences.includeAudioBrowser.collectAsState()
  val swipeLeft by browserPreferences.videoSwipeLeft.collectAsState()
  val swipeRight by browserPreferences.videoSwipeRight.collectAsState()

  return remember(
    unlimitedNameLines,
    showTotalVideosChip,
    showTotalDurationChip,
    showTotalSizeChip,
    showDateChip,
    showFolderPath,
    centerGridTitles,
    showFolderThumbnails,
    thumbnailGenerator,
    includeAudio,
    swipeLeft,
    swipeRight,
  ) {
    FolderCardUiConfig(
      unlimitedNameLines = unlimitedNameLines,
      showTotalVideosChip = showTotalVideosChip,
      showTotalDurationChip = showTotalDurationChip,
      showTotalSizeChip = showTotalSizeChip,
      showDateChip = showDateChip,
      showFolderPath = showFolderPath,
      centerGridTitles = centerGridTitles,
      showFolderThumbnails = showFolderThumbnails,
      thumbnailGenerator = thumbnailGenerator,
      includeAudio = includeAudio,
      swipeLeft = swipeLeft,
      swipeRight = swipeRight,
    )
  }
}

/**
 * Whether a folder grid preview may use a media item of the given type: an audio-only folder
 * previews song artwork only, a video-only folder ([FolderCardUiConfig.includeAudio] off) previews
 * video frames only, and the mixed browser previews either.
 */
internal fun folderPreviewIncludesMedia(
  isAudioOnly: Boolean,
  includeAudio: Boolean,
  mediaIsAudio: Boolean,
): Boolean =
  when {
    isAudioOnly -> mediaIsAudio
    includeAudio -> true
    else -> !mediaIsAudio
  }

@Composable
fun FolderCard(
  folder: VideoFolder,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isRecentlyPlayed: Boolean = false,
  onLongClick: (() -> Unit)? = null,
  isSelected: Boolean = false,
  onThumbClick: () -> Unit = onClick,
  showDateModified: Boolean = false,
  customIcon: AppIcon? = null,
  newVideoCount: Int = 0,
  customChipContent: @Composable (() -> Unit)? = null,
  isGridMode: Boolean = false,
  gridRowMinHeight: Dp = 0.dp,
  onGridContentHeightChanged: ((Int) -> Unit)? = null,
  isPinned: Boolean = false,
  onPinClick: (() -> Unit)? = null,
  thumbnail: ImageBitmap? = null,
  isDualPane: Boolean = false,
  isActive: Boolean = false,
  isAudioOnly: Boolean = false,
  onSwipeAction: ((VideoFolder, VideoSwipeAction) -> Unit)? = null,
  placeholderIconSize: Dp? = null,
  viewPreferences: BrowserPageViewPreferences? = null,
  uiConfig: FolderCardUiConfig? = null,
  allowThumbnailGeneration: Boolean = true,
  listThumbnailSize: Dp = 52.dp,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
) {
  val resolvedUiConfig = uiConfig ?: rememberFolderCardUiConfig(viewPreferences)
  val unlimitedNameLines = resolvedUiConfig.unlimitedNameLines
  val showTotalVideosChip = resolvedUiConfig.showTotalVideosChip
  val showTotalDurationChip = resolvedUiConfig.showTotalDurationChip
  val showTotalSizeChip = resolvedUiConfig.showTotalSizeChip
  val showDateChip = resolvedUiConfig.showDateChip
  val showFolderPath = resolvedUiConfig.showFolderPath
  val centerGridTitles = resolvedUiConfig.centerGridTitles
  val showFolderThumbnails = resolvedUiConfig.showFolderThumbnails
  val thumbnailGenerator = resolvedUiConfig.thumbnailGenerator
  val includeAudio = resolvedUiConfig.includeAudio
  val (swipeLeft, swipeRight) =
    rememberSwipeActions(isAudioOnly, resolvedUiConfig.swipeLeft, resolvedUiConfig.swipeRight)
  val context = androidx.compose.ui.platform.LocalContext.current
  val thumbnailRepository = koinInject<ThumbnailRepository>()
  val thumbnailCacheRevision by thumbnailRepository.cacheRevision.collectAsState()
  var thumbnailSize by remember { mutableStateOf(IntSize.Zero) }
  // Keyed on the media-type mode too, so switching between an audio and a video list never
  // reuses the other type's preview frames for the same folder.
  var folderThumbnail by
    remember(folder.bucketId, thumbnailGenerator, thumbnailCacheRevision, isAudioOnly, includeAudio) {
      mutableStateOf<android.graphics.Bitmap?>(null)
    }
  var folderPreviewFrames by
    remember(folder.bucketId, thumbnailGenerator, thumbnailCacheRevision, isAudioOnly, includeAudio) {
      mutableStateOf<List<android.graphics.Bitmap?>>(emptyList())
    }
  // The available tile width, rather than device class alone, determines whether
  // four video previews remain readable at the current grid column count.
  val showPreviewCollage = with(LocalDensity.current) { thumbnailSize.width >= 148.dp.roundToPx() }

  // Keyed on "has a measured size" rather than the size itself: pixel changes (rotation,
  // dual-pane resize, column-count change) must not restart this card's MediaStore query and
  // thumbnail decodes. The effect body reads the latest thumbnailSize when it runs.
  LaunchedEffect(
    folder.bucketId,
    folder.path,
    showFolderThumbnails,
    thumbnailGenerator,
    thumbnailCacheRevision,
    isGridMode,
    thumbnailSize.width > 0,
    showPreviewCollage,
    allowThumbnailGeneration,
    isAudioOnly,
    includeAudio,
  ) {
    if (folder.path.isNotBlank() &&
      isGridMode &&
      showFolderThumbnails &&
      thumbnailSize.width > 0 &&
      thumbnailSize.height > 0
    ) {
      delay(350L)
      withContext(Dispatchers.IO) {
        // On a fresh install there is nothing to reuse. Avoid querying every folder
        // from the Home grid just to discover that the thumbnail cache is empty.
        if (!allowThumbnailGeneration && !thumbnailRepository.hasLocalCachedThumbnails()) {
          return@withContext
        }
        // Fetch and filter by this card's media-type mode, not the browser preference alone:
        // an audio folder must not preview a video frame, nor a video-only folder song artwork.
        val videos =
          (
            if (ZipArchiveMedia.isBrowserPath(folder.bucketId)) {
              ZipArchiveMedia
                .allMedia(context, folder.bucketId, includeAudio || isAudioOnly)
                .getOrDefault(emptyList())
            } else {
              io.github.abhimanyuraj8252.ondalira.repository.MediaFileRepository
                .getVideosInFolder(
                  context,
                  folder.bucketId,
                  includeAudioOverride = includeAudio || isAudioOnly,
                  deferFileMetadata = true,
                )
            }
          ).filter { folderPreviewIncludesMedia(isAudioOnly, includeAudio, it.isAudio) }
        if (videos.isNotEmpty()) {
          // On narrow cells keep one full cover instead of an unreadable 4-tile preview.
          val preview = videos.take(if (showPreviewCollage) 4 else 1)
          val columns = if (preview.size > 1) 2 else 1
          val cellWidth = (thumbnailSize.width / columns).coerceAtLeast(1)
          val cellHeight = (thumbnailSize.height / columns).coerceAtLeast(1)
          val bitmaps =
            preview.map { video ->
              if (allowThumbnailGeneration) {
                thumbnailRepository.getThumbnail(video, cellWidth, cellHeight)
              } else {
                thumbnailRepository.getCachedThumbnail(video, cellWidth, cellHeight)
              }
            }
          withContext(Dispatchers.Main) {
            folderPreviewFrames = bitmaps
            folderThumbnail = bitmaps.firstOrNull()
          }
        } else {
          withContext(Dispatchers.Main) {
            folderPreviewFrames = emptyList()
            folderThumbnail = null
          }
        }
      }
    } else if (!showFolderThumbnails) {
      folderThumbnail = null
      folderPreviewFrames = emptyList()
    }
  }

  val maxLines = if (unlimitedNameLines) Int.MAX_VALUE else 2
  val selectionContainerColor = animatedSelectionColor(isSelected)
  val showSelectionBadge = isSelected || selectionContainerColor.alpha > 0.001f

  // Remove the redundant folder name from the path
  val parentPath = folder.path.substringBeforeLast("/", folder.path)

  val hiddenFolderLabel =
    androidx.compose.ui.res
      .stringResource(R.string.ui_hidden_folder)

  @Composable
  fun PinnedFolderBadge(modifier: Modifier = Modifier) {
    Surface(
      shape = AppShapeScale.full,
      color = MaterialTheme.colorScheme.primary,
      contentColor = MaterialTheme.colorScheme.onPrimary,
      shadowElevation = 3.dp,
      modifier = modifier.rotate(-18f),
    ) {
      Icon(
        imageVector = Icons.RoundedFilled.PushPin,
        contentDescription =
          androidx.compose.ui.res
            .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_pinned_folder),
        modifier =
          Modifier
            .padding(horizontal = 6.dp, vertical = 4.dp)
            .size(12.dp),
      )
    }
  }

  val cardShape = rememberMediaSelectionShape(isSelected, isGridMode, selectionNeighbors)
  // Derive row height from actual measured labels and chips instead of a fixed footer.

  // Scoped document-tree folders can be swiped for playback, playlists and watched state,
  // but Delete must not target a directory in the Play Store flavor.
  val scopedFolder = io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY
  VideoSwipeSurface(
    identity = folder.path,
    leftAction = if (scopedFolder && swipeLeft == VideoSwipeAction.Delete) VideoSwipeAction.None else swipeLeft,
    rightAction = if (scopedFolder && swipeRight == VideoSwipeAction.Delete) VideoSwipeAction.None else swipeRight,
    isAudio = isAudioOnly,
    isWatched = null,
    enabled =
      !isGridMode &&
        !isSelected &&
        (
          folder.path.startsWith('/') ||
            (
              io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY &&
                io.github.abhimanyuraj8252.ondalira.utils.media.ScopedHiddenFolderScanner
                  .isScopedFolder(folder.bucketId)
            )
        ),
    onAction = onSwipeAction?.let { action -> { swipe -> action(folder, swipe) } },
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (isGridMode && gridRowMinHeight > 0.dp) Modifier.heightIn(min = gridRowMinHeight) else Modifier)
        .tvFocusMemory("folder:${folder.bucketId}:${folder.path}")
        .tvFocusHighlight(cardShape, focusedScale = 1.03f)
        .clip(cardShape)
        .semantics { selected = isSelected }
        .tvContextMenu(onLongClick)
        .mediaCardClickable(
          onClick = onClick,
          onLongClick = onLongClick,
        ),
    shape = cardShape,
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = isSelected || isActive),
    colors =
      CardDefaults.cardColors(
        containerColor =
          io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(
            selected = isSelected,
            elevated = isActive,
          ),
      ),
  ) {
    // Size the actual Card content, not just the swipe wrapper's outer box; otherwise
    // the selected tonal background stops above a taller neighbor in the same row.
    Box(
      modifier = if (isGridMode) Modifier.fillMaxWidth().heightIn(min = gridRowMinHeight) else Modifier.fillMaxWidth(),
    ) {
      if (showSelectionBadge) {
        Box(
          modifier =
            Modifier
              .matchParentSize()
              .clip(cardShape)
              .background(selectionContainerColor),
        )
      }

      if (isGridMode) {
        // GRID LAYOUT — File Browser board: colorful folder emblem top-start, overflow
        // affordance top-end, bold name and one muted metadata line ("142 items • 3.28 GB").
        // With folder thumbnails enabled the cover takes the emblem's place as a wide frame.
        val folderImageBitmap = remember(folderThumbnail) { folderThumbnail?.asImageBitmap() }
        val resolvedThumbnail = thumbnail ?: folderImageBitmap.takeIf { showFolderThumbnails }
        val showMosaic =
          thumbnail == null &&
            showFolderThumbnails &&
            folderPreviewFrames.size > 1 &&
            folderPreviewFrames.any { it != null }
        val showCover = showFolderThumbnails || thumbnail != null
        val previewReveal =
          rememberThumbnailReveal(
            showMosaic || resolvedThumbnail != null,
            folder.bucketId,
            thumbnailGenerator,
            thumbnailCacheRevision,
          )
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp)
              .onSizeChanged { size -> onGridContentHeightChanged?.invoke(size.height) },
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .then(if (showCover) Modifier.aspectRatio(1.7f) else Modifier.height(46.dp))
                .onSizeChanged { thumbnailSize = it }
                .tvFocusHighlight(AppShapeScale.medium, focusedScale = 1.03f)
                .mediaCardClickable(
                  onClick = onThumbClick,
                  onLongClick = onLongClick,
                ),
          ) {
            if (showMosaic) {
              FolderPreviewMosaic(
                folderPreviewFrames,
                Modifier.matchParentSize().clip(AppShapeScale.medium).thumbnailReveal(previewReveal),
              )
            } else if (resolvedThumbnail != null) {
              androidx.compose.foundation.Image(
                bitmap = resolvedThumbnail,
                contentDescription = null,
                modifier = Modifier.matchParentSize().clip(AppShapeScale.medium).thumbnailReveal(previewReveal),
                contentScale = ContentScale.Crop,
              )
            } else {
              FolderPlaceholderIcon(
                name = folder.name,
                path = folder.path,
                customIcon = customIcon,
                contentDescription =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_folder),
                modifier =
                  placeholderIconSize?.let {
                    Modifier.size(it)
                  } ?: Modifier.size(44.dp),
                tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f),
              )
            }

            if (newVideoCount > 0 && !showSelectionBadge) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 30.dp)
                    .cardOverlay(containerColor = MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
              ) {
                Text(
                  text = newVideoCount.toString(),
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      fontFeatureSettings = "tnum",
                    ),
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              }
            }

            SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd))

            if (isPinned) {
              PinnedFolderBadge(
                modifier =
                  Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp),
              )
            }

            // A .nomedia or dot folder, marked on its image in the corner the other badges leave free.
            if (folder.isHidden) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomStart)
                    .cardOverlay()
                    .padding(horizontal = 5.dp, vertical = 3.dp),
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.VisibilityOff,
                  contentDescription = hiddenFolderLabel,
                  modifier = Modifier.size(12.dp),
                  tint = Color.White,
                )
              }
            }

            if (!isSelected && onLongClick != null) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .size(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .mediaCardClickable(onClick = onLongClick, onLongClick = onLongClick),
                contentAlignment = Alignment.Center,
              ) {
                Icon(
                  imageVector = Icons.RoundedFilled.MoreVert,
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          Text(
            folder.name,
            style = OndaliraText.cardTitle,
            color =
              when {
                isActive -> MaterialTheme.colorScheme.primary
                isRecentlyPlayed -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.onSurface.onWallpaper()
              },
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
            textAlign =
              if (centerGridTitles) {
                androidx.compose.ui.text.style.TextAlign.Center
              } else {
                androidx.compose.ui.text.style.TextAlign.Start
              },
            modifier = if (centerGridTitles) Modifier.fillMaxWidth() else Modifier,
          )

          val gridMetaParts =
            buildList {
              if (showTotalVideosChip && folder.videoCount > 0) {
                add(
                  androidx.compose.ui.res.pluralStringResource(
                    when {
                      isAudioOnly -> R.plurals.folder_song_count
                      includeAudio -> R.plurals.folder_media_item_count
                      else -> R.plurals.folder_video_count
                    },
                    folder.videoCount,
                    folder.videoCount,
                  ),
                )
              }
              if (showTotalSizeChip && folder.totalSize > 0) add(formatFileSize(folder.totalSize))
              if (showTotalDurationChip && folder.totalDuration > 0) add(formatDuration(folder.totalDuration))
              if (showDateChip && folder.lastModified > 0) add(formatDate(folder.lastModified))
            }
          if (gridMetaParts.isNotEmpty()) {
            Text(
              text = gridMetaParts.joinToString(" \u2022 "),
              style = OndaliraText.cardMeta,
              color = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (showFolderPath && parentPath.isNotEmpty()) {
            Text(
              parentPath,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (customChipContent != null) {
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(4.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              customChipContent()
            }
          }
        }
      } else {
        val semanticColor = remember(folder.name, folder.path) {
          io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.folderColorFor("${folder.name} ${folder.path}")
        }
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 14.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier
                .size(if (thumbnail != null) listThumbnailSize else 52.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                  if (thumbnail != null) {
                    Color.Transparent
                  } else {
                    Color.Transparent
                  },
                )
                .tvFocusHighlight(RoundedCornerShape(14.dp), focusedScale = 1.03f)
                .mediaCardClickable(
                  onClick = onThumbClick,
                  onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (thumbnail != null) {
              androidx.compose.foundation.Image(
                bitmap = thumbnail,
                contentDescription = null,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(14.dp)),
                contentScale = ContentScale.Crop,
              )
            } else {
              FolderPlaceholderIcon(
                name = folder.name,
                path = folder.path,
                customIcon = customIcon,
                contentDescription =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_folder),
                modifier = placeholderIconSize?.let { Modifier.size(it.coerceAtMost(44.dp)) } ?: Modifier.size(48.dp),
                tint = semanticColor,
              )
            }

            if (newVideoCount > 0 && !showSelectionBadge) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.TopEnd)
                    .padding(2.dp)
                    .cardOverlay(containerColor = MaterialTheme.colorScheme.primary)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
              ) {
                Text(
                  text = newVideoCount.toString(),
                  style =
                    MaterialTheme.typography.labelSmall.copy(
                      fontWeight = FontWeight.Bold,
                      fontFeatureSettings = "tnum",
                    ),
                  color = MaterialTheme.colorScheme.onPrimary,
                )
              }
            }

            SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(2.dp))

            if (isPinned) {
              PinnedFolderBadge(
                modifier =
                  Modifier
                    .align(Alignment.TopStart)
                    .padding(2.dp),
              )
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              folder.name,
              style = OndaliraText.cardTitle,
              color =
                when {
                  isActive -> MaterialTheme.colorScheme.primary
                  isRecentlyPlayed -> MaterialTheme.colorScheme.secondary
                  else -> MaterialTheme.colorScheme.onSurface.onWallpaper()
                },
              maxLines = maxLines,
              overflow = TextOverflow.Ellipsis,
            )
            if (showFolderPath && parentPath.isNotEmpty()) {
              Text(
                parentPath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            val metaParts =
              buildList {
                if (showTotalVideosChip && folder.videoCount > 0) {
                  add(
                    androidx.compose.ui.res.pluralStringResource(
                      when {
                        isAudioOnly -> R.plurals.folder_song_count
                        includeAudio -> R.plurals.folder_media_item_count
                        else -> R.plurals.folder_video_count
                      },
                      folder.videoCount,
                      folder.videoCount,
                    ),
                  )
                }
                if (showTotalSizeChip && folder.totalSize > 0) add(formatFileSize(folder.totalSize))
                if (showTotalDurationChip && folder.totalDuration > 0) add(formatDuration(folder.totalDuration))
                if (showDateChip && folder.lastModified > 0) add(formatDate(folder.lastModified))
              }
            // Reference list row: count/size as separate inset pill chips under
            // the name (not one muted dot-joined line), chevron at the end.
            FlowRow(
              horizontalArrangement = Arrangement.spacedBy(6.dp),
              verticalArrangement = Arrangement.spacedBy(4.dp),
              itemVerticalAlignment = Alignment.CenterVertically,
            ) {
              if (folder.isHidden) {
                Icon(
                  imageVector = Icons.RoundedFilled.VisibilityOff,
                  contentDescription = hiddenFolderLabel,
                  modifier = Modifier.size(13.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
              if (customChipContent != null) {
                customChipContent()
              }
              metaParts.forEach { part ->
                Text(
                  text = part,
                  style = OndaliraText.cardMeta,
                  color = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
                  maxLines = 1,
                  softWrap = false,
                  overflow = TextOverflow.Ellipsis,
                  modifier =
                    Modifier
                      .background(
                        io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.insetColor(),
                        RoundedCornerShape(8.dp),
                      ).padding(horizontal = 8.dp, vertical = 3.dp),
                )
              }
            }
          }
          Spacer(modifier = Modifier.width(6.dp))
          Icon(
            imageVector = Icons.RoundedFilled.ChevronRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
          )
        }
      }
    }
  }
}

private fun formatDuration(durationMs: Long): String {
  val seconds = durationMs / 1000
  val hours = seconds / 3600
  val minutes = (seconds % 3600) / 60
  val secs = seconds % 60

  return when {
    hours > 0 -> "${hours}h ${minutes}m"
    minutes > 0 -> "${minutes}m"
    else -> "${secs}s"
  }
}

private fun formatFileSize(bytes: Long): String =
  io.github.abhimanyuraj8252.ondalira.utils.storage.VideoScanUtils
    .formatFileSize(bytes)

// Hoisted because a card formats a date on every recomposition and SimpleDateFormat construction
// parses the pattern and clones a Calendar each time.
private val FOLDER_DATE_FORMATTER: java.time.format.DateTimeFormatter =
  java.time.format.DateTimeFormatter
    .ofPattern("MMM dd, yyyy")
    .withZone(java.time.ZoneId.systemDefault())

private fun formatDate(timestampSeconds: Long): String =
  FOLDER_DATE_FORMATTER.format(java.time.Instant.ofEpochSecond(timestampSeconds))

// The collage uses at most four images and responds to the actual display cell width.
// Two frames divide the cover horizontally; three/four use connected 2x2 blocks.
@Composable
private fun FolderPreviewMosaic(
  frames: List<android.graphics.Bitmap?>,
  modifier: Modifier = Modifier,
) {
  val visible = frames.take(4)
  if (visible.isEmpty()) return
  val columns = if (visible.size == 1) 1 else 2
  val rows = (visible.size + columns - 1) / columns
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    repeat(rows) { row ->
      Row(
        modifier = Modifier.fillMaxWidth().weight(1f),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        val first = row * columns
        val last = minOf(first + columns, visible.size)
        for (index in first until last) {
          val bitmap = visible[index]
          Box(
            modifier =
              Modifier
                .weight(1f)
                .fillMaxHeight()
                .clip(rememberConnectedShape(index, visible.size, ConnectedLayout.Grid, columns))
                .background(OndaliraSurface.cardColor(elevated = true)),
            contentAlignment = Alignment.Center,
          ) {
            if (bitmap != null) {
              val image = remember(bitmap) { bitmap.asImageBitmap() }
              androidx.compose.foundation.Image(
                bitmap = image,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
              )
            } else {
              Icon(
                Icons.RoundedFilled.Folder,
                contentDescription = null,
                modifier = Modifier.size(24.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
              )
            }
          }
        }
      }
    }
  }
}
