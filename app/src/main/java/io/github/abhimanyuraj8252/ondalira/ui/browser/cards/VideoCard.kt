/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.cards

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.media.model.Video
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailGenerator
import io.github.abhimanyuraj8252.ondalira.preferences.VideoSwipeAction
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.RemoteImage
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvContextMenu
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvFocusMemory
import io.github.abhimanyuraj8252.ondalira.utils.storage.VideoScanUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText

@Immutable
data class VideoCardUiConfig(
  val unlimitedNameLines: Boolean,
  val showThumbnails: Boolean,
  val showSizeChip: Boolean,
  val showResolutionChip: Boolean,
  val showFramerateInResolution: Boolean,
  val showCodecSupportIndicator: Boolean,
  val showProgressBar: Boolean,
  val showDateChip: Boolean,
  val showUnplayedOldVideoLabel: Boolean,
  val unplayedOldVideoDays: Int,
  val grayscaleWatchedThumbnails: Boolean = true,
  val showExtensionField: Boolean = true,
  val showDurationField: Boolean = true,
  val centerGridTitles: Boolean = false,
  val swipeLeft: VideoSwipeAction = VideoSwipeAction.AddToPlaylist,
  val swipeRight: VideoSwipeAction = VideoSwipeAction.ToggleWatched,
  val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator.Auto,
)


/**
 * Load a card thumbnail, retrying transient generation failures while the card stays visible.
 *
 * A single attempt used to be final: one decoder hiccup (or a shared generation cancelled by
 * another surface) left the letter placeholder on screen until the card left composition and
 * came back. Retries are bounded and spaced past the repository's failure throttle; the
 * LaunchedEffect owning this call cancels the loop as soon as the card scrolls offscreen, so
 * no offscreen work accumulates. Cache-only mode never retries generation it may not run.
 */
private suspend fun loadCardThumbnail(
  thumbnailRepository: ThumbnailRepository,
  video: Video,
  widthPx: Int,
  heightPx: Int,
  allowThumbnailGeneration: Boolean,
): android.graphics.Bitmap? {
  val retryDelaysMs = if (allowThumbnailGeneration) listOf(0L, 21_000L, 45_000L) else listOf(0L)
  for (retryDelayMs in retryDelaysMs) {
    if (retryDelayMs > 0L) delay(retryDelayMs)
    val loaded =
      withContext(Dispatchers.IO) {
        if (allowThumbnailGeneration) {
          thumbnailRepository.getThumbnail(video, widthPx, heightPx)
        } else {
          thumbnailRepository.getCachedThumbnail(video, widthPx, heightPx)
        }
      }
    if (loaded != null) return loaded
  }
  return null
}

/** Hoist this once per screen and pass the result to every card rather than collecting per item. */
@Composable
fun rememberVideoCardUiConfig(): VideoCardUiConfig {
  val appearancePreferences = koinInject<AppearancePreferences>()
  val browserPreferences = koinInject<BrowserPreferences>()

  val unlimitedNameLines by appearancePreferences.unlimitedNameLines.collectAsState()
  val showVideoThumbnails by browserPreferences.showVideoThumbnails.collectAsState()
  val showSizeChipPref by browserPreferences.showSizeChip.collectAsState()
  val showResolutionChipPref by browserPreferences.showResolutionChip.collectAsState()
  val showFramerateInResolutionConfig by browserPreferences.showFramerateInResolution.collectAsState()
  val showCodecSupportIndicator by browserPreferences.showCodecSupportIndicator.collectAsState()
  val showProgressBarConfig by browserPreferences.showProgressBar.collectAsState()
  val grayscaleWatchedThumbnailsConfig by browserPreferences.grayscaleWatchedThumbnails.collectAsState()
  val showDateChipConfig by browserPreferences.showDateChip.collectAsState()
  val showUnplayedOldVideoLabelConfig by appearancePreferences.showUnplayedOldVideoLabel.collectAsState()
  val unplayedOldVideoDaysConfig by appearancePreferences.unplayedOldVideoDays.collectAsState()
  val showExtensionField by browserPreferences.showExtensionField.collectAsState()
  val showDurationFieldConfig by browserPreferences.showDurationField.collectAsState()
  val centerGridTitles by browserPreferences.centerGridTitles.collectAsState()
  val thumbnailGenerator by browserPreferences.thumbnailGenerator.collectAsState()
  val swipeLeft by browserPreferences.videoSwipeLeft.collectAsState()
  val swipeRight by browserPreferences.videoSwipeRight.collectAsState()

  return remember(
    unlimitedNameLines,
    showVideoThumbnails,
    showSizeChipPref,
    showResolutionChipPref,
    showFramerateInResolutionConfig,
    showCodecSupportIndicator,
    showProgressBarConfig,
    grayscaleWatchedThumbnailsConfig,
    showDateChipConfig,
    showUnplayedOldVideoLabelConfig,
    unplayedOldVideoDaysConfig,
    showExtensionField,
    showDurationFieldConfig,
    centerGridTitles,
    thumbnailGenerator,
    swipeLeft,
    swipeRight,
  ) {
    VideoCardUiConfig(
      unlimitedNameLines = unlimitedNameLines,
      showThumbnails = showVideoThumbnails,
      showSizeChip = showSizeChipPref,
      showResolutionChip = showResolutionChipPref,
      showFramerateInResolution = showFramerateInResolutionConfig,
      showCodecSupportIndicator = showCodecSupportIndicator,
      showProgressBar = showProgressBarConfig,
      grayscaleWatchedThumbnails = grayscaleWatchedThumbnailsConfig,
      showDateChip = showDateChipConfig,
      showUnplayedOldVideoLabel = showUnplayedOldVideoLabelConfig,
      unplayedOldVideoDays = unplayedOldVideoDaysConfig,
      showExtensionField = showExtensionField,
      showDurationField = showDurationFieldConfig,
      centerGridTitles = centerGridTitles,
      thumbnailGenerator = thumbnailGenerator,
      swipeLeft = swipeLeft,
      swipeRight = swipeRight,
    )
  }
}

@Composable
private fun VideoTopStartBadges(
  isPinned: Boolean,
  showNewLabel: Boolean,
  modifier: Modifier = Modifier,
) {
  if (!isPinned && !showNewLabel) return
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    if (isPinned) {
      Surface(
        shape = AppShapeScale.full,
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shadowElevation = 3.dp,
        modifier = Modifier.rotate(-18f),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.PushPin,
          contentDescription = stringResource(R.string.ui_pinned_video),
          modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp).size(12.dp),
        )
      }
    }
    if (showNewLabel) {
      Box(
        modifier =
          Modifier
            .cardOverlay(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            .padding(horizontal = 8.dp, vertical = 3.dp),
      ) {
        Text(
          text = stringResource(R.string.video_label_new),
          style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.onTertiaryContainer,
        )
      }
    }
  }
}

@Composable
fun VideoCard(
  video: Video,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  isRecentlyPlayed: Boolean = false,
  onLongClick: (() -> Unit)? = null,
  isSelected: Boolean = false,
  progressPercentage: Float? = null,
  isOldAndUnplayed: Boolean = false,
  isWatched: Boolean = false,
  isPinned: Boolean = false,
  onThumbClick: () -> Unit = onClick,
  isGridMode: Boolean = false,
  gridColumns: Int = 1,
  thumbnailWidthPx: Int? = null,
  thumbnailHeightPx: Int? = null,
  showSubtitleIndicator: Boolean = true,
  overrideShowSizeChip: Boolean? = null,
  overrideShowResolutionChip: Boolean? = null,
  useFolderNameStyle: Boolean = false,
  allowThumbnailGeneration: Boolean = true,
  allowThumbnailLoading: Boolean = true,
  uiConfig: VideoCardUiConfig? = null,
  onSwipeAction: ((Video, Boolean, VideoSwipeAction) -> Unit)? = null,
  /** Source badge shown ahead of the metadata chips, e.g. "Local". Null renders nothing. */
  sourceLabel: String? = null,
  sourceColor: Color? = null,
  /** Path line under the title, mirroring the network card's source line. */
  sourceSubtitle: String? = null,
  titleAction: (@Composable () -> Unit)? = null,
  selectionNeighbors: MediaSelectionNeighbors = MediaSelectionNeighbors(),
) {
  // Screens hoist this once and pass it down; collecting per card would register a dozen
  // preference observers for every visible item in a grid.
  val thumbnailCacheRevision by koinInject<ThumbnailRepository>().cacheRevision.collectAsState()
  val resolvedUiConfig = uiConfig ?: rememberVideoCardUiConfig()
  val maxLines = if (resolvedUiConfig.unlimitedNameLines) Int.MAX_VALUE else 2

  val showThumbnails = resolvedUiConfig.showThumbnails
  val thumbnailGenerator = resolvedUiConfig.thumbnailGenerator
  val showFramerateInResolution = resolvedUiConfig.showFramerateInResolution
  val showCodecSupportIndicator = resolvedUiConfig.showCodecSupportIndicator
  val showProgressBar = resolvedUiConfig.showProgressBar
  val showDateChip = resolvedUiConfig.showDateChip
  val showUnplayedOldVideoLabel = resolvedUiConfig.showUnplayedOldVideoLabel
  val showDurationField = resolvedUiConfig.showDurationField
  val showSizeChip = overrideShowSizeChip ?: resolvedUiConfig.showSizeChip
  val showResolutionChip = overrideShowResolutionChip ?: resolvedUiConfig.showResolutionChip
  val hasDuration = showDurationField && video.durationFormatted.isNotBlank() && video.durationFormatted != "--"
  val hasSizeChip =
    showSizeChip &&
      video.sizeFormatted.isNotBlank() &&
      video.sizeFormatted != "0 B" &&
      video.sizeFormatted != "--"
  // Built from the stored dimensions every time, so every screen labels a video the way its
  // MediaStore size does; a cached label string can be stale or missing ("--").
  val resolutionBase =
    VideoScanUtils.formatResolution(video.width, video.height).takeUnless { it == "--" }
      ?: video.resolution
        .substringBefore("@")
        .trim()
        .takeUnless { it.isBlank() || it == "--" }
  val hasResolution = !video.isAudio && resolutionBase != null
  // Some sources keep the frame rate in Video.fps without an '@' suffix in resolution.
  // Prefer the numeric metadata, then fall back to older cached resolution strings.
  val fpsOnly =
    video.fps.takeIf { it.isFinite() && it > 0f }?.let { fps ->
      if (fps % 1f == 0f) {
        fps.toInt().toString()
      } else {
        "%.2f".format(java.util.Locale.US, fps).trimEnd('0').trimEnd('.')
      }
    } ?: video.resolution
      .substringAfter("@", "")
      .trim()
      .removeSuffix("FPS")
      .removeSuffix("fps")
      .trim()
  val hasFps = !video.isAudio && fpsOnly.isNotBlank()
  val resolutionText =
    resolutionBase.orEmpty().let { base ->
      if (showFramerateInResolution && hasFps) "$base@$fpsOnly" else base
    }
  val hasCodecChip = showCodecSupportIndicator && !video.isAudio && video.videoCodec.isNotBlank()
  val hasSubtitleChips =
    showSubtitleIndicator &&
      !video.isAudio &&
      (video.hasEmbeddedSubtitles || video.subtitleCodec.isNotBlank())
  val subtitleCodecs =
    video.subtitleCodec
      .split(" ")
      .filter(String::isNotBlank)
      .ifEmpty { listOf("TEXT") }
  val hasDateMetadataChip = showDateChip && video.dateModified > 0
  val hasResolutionMetadataChip = !isGridMode && showResolutionChip && hasResolution
  val hasFramerateMetadataChip =
    !isGridMode && showFramerateInResolution && hasFps && !(showResolutionChip && hasResolution)
  val hasMetadataChips =
    sourceLabel != null ||
      hasCodecChip ||
      hasSubtitleChips ||
      hasSizeChip ||
      hasResolutionMetadataChip ||
      hasFramerateMetadataChip ||
      hasDateMetadataChip
  val rawDisplayName =
    if (resolvedUiConfig.showExtensionField) {
      video.displayName
    } else if (video.isAudio && video.title.isNotBlank()) {
      video.title
    } else {
      io.github.abhimanyuraj8252.ondalira.utils.storage.FileTypeUtils
        .stripExtension(video.displayName)
    }
  // Long file-name tokens ("[HindiAnimesZone.com] …") are wider than the title column,
  // so Compose broke them mid-word ("…Zone.c / om] …"). Zero-width spaces after
  // punctuation give the line breaker clean places to wrap instead.
  val displayName =
    remember(rawDisplayName) {
      // "[HindiAnimesZone.com] Mushoku Tensei..." - the bracketed source tag is
      // not the title; it forced the real title to break mid-word.
      val cleaned =
        rawDisplayName
          .replace(Regex("^\\s*\\[[^\\]]{1,40}\\]\\s*"), "")
          .replace(Regex("^\\s*\\([^\\)]{1,40}\\)\\s*"), "")
          .trim()
          .ifBlank { rawDisplayName }
      cleaned.replace(Regex("(?<=[.\\]}/_-])"), "\u200B")
    }

  val selectionContainerColor = animatedSelectionColor(isSelected)
  val showSelectionBadge = isSelected || selectionContainerColor.alpha > 0.001f
  val thumbnailColorFilter =
    if (isWatched &&
      resolvedUiConfig.grayscaleWatchedThumbnails
    ) {
      WatchedThumbnailFilter
    } else {
      null
    }

  // Hold the last displayed thumbnail for this file across grid/list size changes.
  // Repository memory remains the source of truth for new requests.
  var retainedThumbnail by remember(
    video.path,
    video.dateModified,
    video.size,
    thumbnailGenerator,
    thumbnailCacheRevision,
  ) {
    mutableStateOf<Bitmap?>(null)
  }

  val cardShape = rememberMediaSelectionShape(isSelected, isGridMode, selectionNeighbors)
  val (swipeLeftAction, swipeRightAction) =
    rememberSwipeActions(video.isAudio, resolvedUiConfig.swipeLeft, resolvedUiConfig.swipeRight)

  VideoSwipeSurface(
    identity = video.path,
    leftAction = swipeLeftAction,
    rightAction = swipeRightAction,
    isAudio = video.isAudio,
    isWatched = isWatched,
    enabled =
      !isGridMode &&
        !isSelected &&
        (
          video.path.startsWith('/') ||
            (
              io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY &&
                video.uri.scheme == "content" &&
                android.provider.DocumentsContract.isDocumentUri(
                  androidx.compose.ui.platform.LocalContext.current,
                  video.uri,
                )
            )
        ),
    onAction = onSwipeAction?.let { action -> { swipe -> action(video, isWatched, swipe) } },
    modifier =
      modifier
        .fillMaxWidth()
        .tvFocusMemory("video:${video.path}")
        .tvFocusHighlight(cardShape, focusedScale = 1.03f)
        .clip(cardShape)
        .semantics { selected = isSelected }
        .tvContextMenu(onLongClick)
        .mediaCardClickable(
          onClick = onClick,
          onLongClick = onLongClick,
        ),
    shape = cardShape,
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = isSelected),
    colors =
      CardDefaults.cardColors(
        containerColor = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(selected = isSelected),
      ),
  ) {
    // Measure visible content so short titles and fewer chips leave no reserved footer.
    Box(modifier = Modifier.fillMaxWidth()) {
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
        val centerGridTitles = resolvedUiConfig.centerGridTitles
        val horizontalAlignment = if (centerGridTitles) Alignment.CenterHorizontally else Alignment.Start
        // GRID LAYOUT - Vertical arrangement
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 8.dp),
          horizontalAlignment = horizontalAlignment,
          verticalArrangement = if (sourceLabel != null) Arrangement.spacedBy(6.dp) else Arrangement.Top,
        ) {
          val thumbnailRepository = koinInject<ThumbnailRepository>()
          val aspect = if (video.isAudio) 1f else 16f / 10f
          // Screens that know their grid-cell dimensions pass them here. This is
          // essential for a one-column grid, whose full-width artwork used to be
          // rendered from a fixed 160 dp thumbnail.
          val defaultThumbWidthPx = with(LocalDensity.current) { 160.dp.roundToPx() }
          val resolvedThumbWidthPx = thumbnailWidthPx?.takeIf { it > 0 } ?: defaultThumbWidthPx
          val resolvedThumbHeightPx =
            thumbnailHeightPx?.takeIf { it > 0 }
              ?: (resolvedThumbWidthPx / aspect).roundToInt()

          val thumbnailRequestKey =
            remember(
              video.id,
              video.path,
              video.dateModified,
              video.size,
              video.duration,
              resolvedThumbWidthPx,
              resolvedThumbHeightPx,
              thumbnailGenerator,
              thumbnailCacheRevision,
            ) {
              Any()
            }

          // Seeded during composition: reading the cache asynchronously shows the placeholder icon
          // for a frame first, which flickers every visible card when the list recomposes.
          val exactMemoryThumbnail =
            remember(thumbnailRequestKey) {
              thumbnailRepository.peekThumbnailFromMemory(video, resolvedThumbWidthPx, resolvedThumbHeightPx)
            }
          var thumbnail by remember(thumbnailRequestKey) {
            mutableStateOf<Bitmap?>(exactMemoryThumbnail ?: retainedThumbnail)
          }
          var showingSoftPreview by remember(thumbnailRequestKey) {
            mutableStateOf(exactMemoryThumbnail == null && retainedThumbnail != null)
          }

          // Read cached thumbnail immediately from disk if not in memory, or generate if permitted
          LaunchedEffect(thumbnailRequestKey, allowThumbnailGeneration, allowThumbnailLoading, showThumbnails) {
            thumbnail?.let { retainedThumbnail = it }
            // A fallback frame from another size is displayed immediately; fetch the exact size
            // without clearing it. Memory hits require no disk read or decoding.
            if (allowThumbnailLoading && exactMemoryThumbnail == null && showThumbnails) {
              val loaded =
                loadCardThumbnail(
                  thumbnailRepository,
                  video,
                  resolvedThumbWidthPx,
                  resolvedThumbHeightPx,
                  allowThumbnailGeneration,
                )
              if (loaded != null) {
                thumbnail = loaded
                retainedThumbnail = loaded
                showingSoftPreview = false
              }
            }
          }

          val thumbnailBitmap =
            remember(thumbnail) {
              thumbnail
                ?.takeUnless { io.github.abhimanyuraj8252.ondalira.domain.thumbnail.isNearBlackThumbnail(it) }
                ?.asImageBitmap()
            }
          val thumbnailReveal = rememberThumbnailReveal(thumbnail != null, thumbnailRequestKey)

          // Thumbnail
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(aspect)
                .clip(AppShapeScale.medium)
                .background(OndaliraSurface.cardColor(elevated = true))
                .mediaCardClickable(
                  onClick = onThumbClick,
                  onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (showThumbnails) {
              if (!video.artworkUrl.isNullOrBlank() &&
                !io.github.abhimanyuraj8252.ondalira.domain.thumbnail
                  .isLocalArtworkSource(video.path)
              ) {
                RemoteImage(
                  url = video.artworkUrl,
                  contentDescription = stringResource(R.string.ui_thumbnail),
                  modifier = Modifier.matchParentSize(),
                  contentScale = ContentScale.Crop,
                  colorFilter = thumbnailColorFilter,
                )
              } else {
                thumbnailBitmap?.let {
                  Image(
                    bitmap = it,
                    contentDescription =
                      androidx.compose.ui.res
                        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_thumbnail),
                    modifier =
                      Modifier
                        .matchParentSize()
                        .then(if (showingSoftPreview) Modifier.blur(2.dp) else Modifier)
                        .thumbnailReveal(thumbnailReveal),
                    contentScale = ContentScale.Crop,
                    colorFilter = thumbnailColorFilter,
                  )
                } ?: run {
                  MediaThumbnailPlaceholder(isAudio = video.isAudio, seed = displayName)
                }
              }
            } else {
              MediaThumbnailPlaceholder(isAudio = video.isAudio, seed = displayName)
            }

            VideoTopStartBadges(
              // The pin always stays visible, including on a selected card: it says the video is
              // pinned, not anything about the current selection.
              isPinned = isPinned,
              showNewLabel = showUnplayedOldVideoLabel && isOldAndUnplayed && !showSelectionBadge,
              modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            )

            SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))

            if (
              !showSelectionBadge &&
              (isWatched || (showCodecSupportIndicator && !video.isAudio && video.videoCodec.isNotBlank()))
            ) {
              Row(
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (isWatched) {
                  Icon(
                    imageVector = Icons.RoundedFilled.Check,
                    contentDescription = stringResource(R.string.video_label_watched),
                    modifier = Modifier.size(24.dp),
                    tint = Color.White,
                  )
                }
                if (showCodecSupportIndicator && !video.isAudio && video.videoCodec.isNotBlank()) {
                  CodecSupportIndicator(video = video, compact = true)
                }
              }
            }

            // Duration overlay
            if (hasDuration) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .cardOverlay()
                    .padding(horizontal = 5.dp, vertical = 1.dp),
              ) {
                Text(
                  text = video.durationFormatted,
                  style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                  color = Color.White,
                )
              }
            }

            if (isGridMode && ((showResolutionChip && hasResolution) || (showFramerateInResolution && hasFps))) {
              val displayResolution =
                if (showResolutionChip && hasResolution) resolutionText else "$fpsOnly FPS"
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomStart)
                    .padding(6.dp)
                    .cardOverlay()
                    .padding(horizontal = 5.dp, vertical = 1.dp),
              ) {
                Text(
                  text = displayResolution,
                  style = MaterialTheme.typography.labelSmall,
                  color = Color.White,
                )
              }
            }

            // Progress bar
            if (progressPercentage != null && showProgressBar) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
              ) {
                Box(modifier = Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.6f)))
                Box(
                  modifier =
                    Modifier
                      .fillMaxHeight()
                      .fillMaxWidth(progressPercentage)
                      .background(MaterialTheme.colorScheme.primary),
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(4.dp))

          // Title below thumbnail
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = if (centerGridTitles) Arrangement.Center else Arrangement.Start,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (isRecentlyPlayed) {
              RecentlyPlayedDot()
              Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
              text = displayName,
              modifier = if (titleAction != null) Modifier.weight(1f) else Modifier,
              style = OndaliraText.cardTitle,
              color =
                if (isWatched) {
                  MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                  MaterialTheme.colorScheme.onSurface
                },
              maxLines = maxLines,
              overflow = TextOverflow.Ellipsis,
              textAlign = if (centerGridTitles) TextAlign.Center else TextAlign.Start,
            )
            titleAction?.invoke()
          }
          if (!sourceSubtitle.isNullOrBlank()) {
            Text(
              text = sourceSubtitle,
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (hasMetadataChips) {
            Spacer(modifier = Modifier.height(if (sourceLabel != null) 0.dp else 4.dp))
            FlowRow(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement =
                androidx.compose.foundation.layout.Arrangement
                  .spacedBy(4.dp, if (centerGridTitles) Alignment.CenterHorizontally else Alignment.Start),
              verticalArrangement =
                androidx.compose.foundation.layout.Arrangement
                  .spacedBy(4.dp),
            ) {
              if (sourceLabel != null) {
                SourceChip(label = sourceLabel, color = sourceColor ?: MaterialTheme.colorScheme.surfaceContainerHigh)
              }
              if (hasSubtitleChips) {
                SubtitleMetadataChips(subtitleCodecs)
              }
              if (hasSizeChip) {
                Text(
                  video.sizeFormatted,
                  style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                  modifier =
                    Modifier
                      .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        AppShapeScale.small,
                      ).padding(horizontal = 8.dp, vertical = 4.dp),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (!isGridMode && showResolutionChip && !video.isAudio) {
                if (hasResolution) {
                  Text(
                    resolutionText,
                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                    modifier =
                      Modifier
                        .background(
                          MaterialTheme.colorScheme.surfaceContainerHigh,
                          AppShapeScale.small,
                        ).padding(horizontal = 8.dp, vertical = 4.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
              if (!video.isAudio && showFramerateInResolution && hasFps && !(showResolutionChip && hasResolution)) {
                Text(
                  "$fpsOnly FPS",
                  style = MaterialTheme.typography.labelSmall,
                  modifier =
                    Modifier
                      .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        AppShapeScale.small,
                      ).padding(horizontal = 8.dp, vertical = 4.dp),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              if (hasDateMetadataChip) {
                Text(
                  formatVideoCardDate(video.dateModified),
                  style = MaterialTheme.typography.labelSmall,
                  modifier =
                    Modifier
                      .background(
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                        AppShapeScale.small,
                      ).padding(horizontal = 8.dp, vertical = 4.dp),
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      } else {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 12.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val thumbnailRepository = koinInject<ThumbnailRepository>()
          // Audio artwork is square; video thumbnails retain their 16:9 presentation.
          val aspect = if (video.isAudio) 1f else 16f / 9f
          // Respect a caller-supplied size (e.g. the configurable Music cover-art size) instead of
          // always hardcoding 128dp, otherwise controls like the Cover Art Size slider have no effect
          // on this list layout.
          val thumbWidthPx =
            thumbnailWidthPx?.takeIf { it > 0 }
              ?: with(LocalDensity.current) { (if (video.isAudio) 56.dp else 128.dp).roundToPx() }
          val thumbWidthDp = with(LocalDensity.current) { thumbWidthPx.toDp() }
          val thumbHeightPx = thumbnailHeightPx?.takeIf { it > 0 } ?: (thumbWidthPx / aspect).roundToInt()

          // Load thumbnail with optimized state management
          // Key includes video identity to prevent reloading same thumbnail
          val thumbnailRequestKey =
            remember(
              video.id,
              video.path,
              video.dateModified,
              video.size,
              video.duration,
              thumbWidthPx,
              thumbHeightPx,
              thumbnailGenerator,
              thumbnailCacheRevision,
            ) {
              Any()
            }

          // Seeded during composition: reading the cache asynchronously shows the placeholder icon
          // for a frame first, which flickers every visible card when the list recomposes.
          val exactMemoryThumbnail =
            remember(thumbnailRequestKey) {
              thumbnailRepository.peekThumbnailFromMemory(video, thumbWidthPx, thumbHeightPx)
            }
          var thumbnail by remember(thumbnailRequestKey) {
            mutableStateOf<Bitmap?>(exactMemoryThumbnail ?: retainedThumbnail)
          }
          var showingSoftPreview by remember(thumbnailRequestKey) {
            mutableStateOf(exactMemoryThumbnail == null && retainedThumbnail != null)
          }

          // Read cached thumbnail immediately from disk if not in memory, or generate if permitted
          LaunchedEffect(thumbnailRequestKey, allowThumbnailGeneration, allowThumbnailLoading, showThumbnails) {
            thumbnail?.let { retainedThumbnail = it }
            // A fallback frame from another size is displayed immediately; fetch the exact size
            // without clearing it. Memory hits require no disk read or decoding.
            if (allowThumbnailLoading && exactMemoryThumbnail == null && showThumbnails) {
              val loaded =
                loadCardThumbnail(
                  thumbnailRepository,
                  video,
                  thumbWidthPx,
                  thumbHeightPx,
                  allowThumbnailGeneration,
                )
              if (loaded != null) {
                thumbnail = loaded
                retainedThumbnail = loaded
                showingSoftPreview = false
              }
            }
          }

          val listThumbnailBitmap =
            remember(thumbnail) {
              thumbnail
                ?.takeUnless { io.github.abhimanyuraj8252.ondalira.domain.thumbnail.isNearBlackThumbnail(it) }
                ?.asImageBitmap()
            }
          val listThumbnailReveal = rememberThumbnailReveal(thumbnail != null, thumbnailRequestKey)

          Box(
            modifier =
              Modifier
                .width(thumbWidthDp)
                .aspectRatio(aspect)
                .clip(AppShapeScale.medium)
                .background(OndaliraSurface.cardColor(elevated = true))
                .mediaCardClickable(
                  onClick = onThumbClick,
                  onLongClick = onLongClick,
                ),
            contentAlignment = Alignment.Center,
          ) {
            if (showThumbnails) {
              if (!video.artworkUrl.isNullOrBlank() &&
                !io.github.abhimanyuraj8252.ondalira.domain.thumbnail
                  .isLocalArtworkSource(video.path)
              ) {
                RemoteImage(
                  url = video.artworkUrl,
                  contentDescription = stringResource(R.string.ui_thumbnail),
                  modifier = Modifier.matchParentSize(),
                  contentScale = ContentScale.Crop,
                  colorFilter = thumbnailColorFilter,
                )
              } else {
                listThumbnailBitmap?.let {
                  Image(
                    bitmap = it,
                    contentDescription =
                      androidx.compose.ui.res
                        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_thumbnail),
                    modifier =
                      Modifier
                        .matchParentSize()
                        .then(if (showingSoftPreview) Modifier.blur(2.dp) else Modifier)
                        .thumbnailReveal(listThumbnailReveal),
                    contentScale = ContentScale.Crop,
                    colorFilter = thumbnailColorFilter,
                  )
                } ?: run {
                  MediaThumbnailPlaceholder(isAudio = video.isAudio, seed = displayName)
                }
              }
            } else {
              MediaThumbnailPlaceholder(isAudio = video.isAudio, seed = displayName)
            }

            VideoTopStartBadges(
              // The pin always stays visible, including on a selected card: it says the video is
              // pinned, not anything about the current selection.
              isPinned = isPinned,
              showNewLabel = showUnplayedOldVideoLabel && isOldAndUnplayed && !showSelectionBadge,
              modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            )

            SelectionIndicator(isSelected, Modifier.align(Alignment.TopEnd).padding(6.dp))

            if (isWatched && !showSelectionBadge) {
              Icon(
                imageVector = Icons.RoundedFilled.Check,
                contentDescription = stringResource(R.string.video_label_watched),
                modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp),
                tint = Color.White,
              )
            }

            // Duration timestamp overlay at bottom-right of the thumbnail (video only in list view)
            if (hasDuration && !video.isAudio) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .cardOverlay()
                    .padding(horizontal = 5.dp, vertical = 1.dp),
              ) {
                Text(
                  text = video.durationFormatted,
                  style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                  color = Color.White,
                )
              }
            }

            // Progress bar at bottom of thumbnail
            if (progressPercentage != null && showProgressBar) {
              Box(
                modifier =
                  Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(4.dp),
              ) {
                // Background (unwatched portion)
                Box(
                  modifier =
                    Modifier
                      .matchParentSize()
                      .background(Color.Black.copy(alpha = 0.6f)),
                )
                // Progress (watched portion)
                Box(
                  modifier =
                    Modifier
                      .fillMaxHeight()
                      .fillMaxWidth(progressPercentage)
                      .background(MaterialTheme.colorScheme.primary),
                )
              }
            }
          }
          Spacer(modifier = Modifier.width(12.dp))
          Column(
            modifier = Modifier.weight(1f),
            // Mirror M3UVideoCard's line rhythm when a source line is present, so the two card
            // types produce the same text-block height in a mixed playlist and stay aligned.
            verticalArrangement = if (sourceLabel != null) Arrangement.spacedBy(6.dp) else Arrangement.Top,
          ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
              if (isRecentlyPlayed) {
                RecentlyPlayedDot()
                Spacer(modifier = Modifier.width(6.dp))
              }
              Text(
                displayName,
                modifier = Modifier.weight(1f),
                style =
                  OndaliraText.cardTitle,
                color =
                  if (isWatched) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                  } else {
                    MaterialTheme.colorScheme.onSurface
                  },
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
              )
              titleAction?.invoke()
            }
            if (!sourceSubtitle.isNullOrBlank()) {
              Text(
                text = sourceSubtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
            if (hasMetadataChips) {
              Spacer(modifier = Modifier.height(if (sourceLabel != null) 2.dp else 3.dp))
              val cleanMeta =
                remember(
                  showResolutionChip,
                  video.isAudio,
                  hasResolution,
                  resolutionText,
                  showFramerateInResolution,
                  hasFps,
                  fpsOnly,
                  hasSizeChip,
                  video.sizeFormatted,
                  hasDateMetadataChip,
                  video.dateModified,
                ) {
                  buildList {
                    if (showResolutionChip && !video.isAudio && hasResolution) {
                      add(resolutionText)
                    } else if (!video.isAudio && showFramerateInResolution && hasFps && !(showResolutionChip && hasResolution)) {
                      add("$fpsOnly FPS")
                    }
                    if (hasSizeChip) add(video.sizeFormatted)
                    if (hasDateMetadataChip) add(formatVideoCardDate(video.dateModified))
                  }.joinToString(" \u2022 ")
                }
              FlowRow(
                horizontalArrangement =
                  androidx.compose.foundation.layout.Arrangement
                    .spacedBy(6.dp),
                verticalArrangement =
                  androidx.compose.foundation.layout.Arrangement
                    .spacedBy(4.dp),
              ) {
                if (sourceLabel != null) {
                  SourceChip(label = sourceLabel, color = sourceColor ?: MaterialTheme.colorScheme.surfaceContainerHigh)
                }
                if (showCodecSupportIndicator && !video.isAudio && video.videoCodec.isNotBlank()) {
                  CodecSupportIndicator(video = video)
                }
                if (hasSubtitleChips) {
                  SubtitleMetadataChips(subtitleCodecs)
                }
                if (cleanMeta.isNotBlank()) {
                  Text(
                    text = cleanMeta,
                    style = OndaliraText.cardMeta,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
          if (video.isAudio && hasDuration) {
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = video.durationFormatted,
              style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          if (!isSelected && onLongClick != null) {
            Box(
              modifier =
                Modifier
                  .size(36.dp)
                  .clip(RoundedCornerShape(10.dp))
                  .mediaCardClickable(onClick = onLongClick, onLongClick = onLongClick),
              contentAlignment = Alignment.Center,
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.MoreVert,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

/** Small non-italic marker for the most recently played item; resume progress stays on the thumbnail. */
@Composable
private fun RecentlyPlayedDot() {
  Box(
    modifier =
      Modifier
        .size(7.dp)
        .background(MaterialTheme.colorScheme.primary, CircleShape),
  )
}

/**
 * Full-bleed themed placeholder so a missing thumbnail never reads as a broken black
 * rectangle. The gradient pair is picked deterministically from the title hash, using only
 * theme container tokens, so it stays harmonious in light and dark themes.
 */
@Composable
private fun MediaThumbnailPlaceholder(
  isAudio: Boolean,
  seed: String = "",
  modifier: Modifier = Modifier,
) {
  // Beautiful fallback (never a black box): deep reference gradient seeded by
  // the title, soft glow disc, play/music mark and the title initial.
  val pairs =
    listOf(
      Color(0xFF0E3A5D) to Color(0xFF1565C0),
      Color(0xFF123B3C) to Color(0xFF1B8A7A),
      Color(0xFF2A2356) to Color(0xFF6A5ACD),
      Color(0xFF4A2C14) to Color(0xFFD98A3D),
      Color(0xFF3D1D3A) to Color(0xFFB0527A),
    )
  val (start, end) = pairs[(seed.hashCode() and Int.MAX_VALUE) % pairs.size]
  val initial = seed.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString().orEmpty()
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(Brush.linearGradient(listOf(start, end))),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      Modifier
        .size(72.dp)
        .background(Color.White.copy(alpha = 0.14f), CircleShape),
    )
    if (initial.isNotEmpty()) {
      Text(
        initial,
        style = MaterialTheme.typography.headlineMedium,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White.copy(alpha = 0.92f),
      )
    }
    Box(
      modifier =
        Modifier
          .align(Alignment.BottomEnd)
          .padding(6.dp)
          .size(28.dp)
          .background(Color.Black.copy(alpha = 0.38f), CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = if (isAudio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.PlayArrow,
        contentDescription = stringResource(R.string.ui_play),
        modifier = Modifier.size(16.dp),
        tint = Color.White,
      )
    }
  }
}

@Composable
private fun SubtitleMetadataChips(codecs: List<String>) {
  codecs.forEach { codec ->
    Text(
      text = codec,
      modifier =
        Modifier
          .background(MaterialTheme.colorScheme.secondaryContainer, AppShapeScale.small)
          .border(
            0.75.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            AppShapeScale.small,
          ).padding(horizontal = 7.dp, vertical = 3.dp),
      style = OndaliraText.chipLabel,
      color = MaterialTheme.colorScheme.onSecondaryContainer,
      maxLines = 1,
    )
  }
}

@Composable
private fun CodecSupportIndicator(
  video: Video,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val support =
    remember(video.videoCodec, video.videoCodecMimeType, video.width, video.height, video.fps) {
      io.github.abhimanyuraj8252.ondalira.utils.media.VideoCodecSupportInspector.inspect(
        codecLabel = video.videoCodec,
        mimeType = video.videoCodecMimeType,
        width = video.width,
        height = video.height,
        frameRate = video.fps,
      )
    }
  val statusLabel =
    when (support.decodeSupport) {
      io.github.abhimanyuraj8252.ondalira.utils.media.VideoDecodeSupport.HARDWARE -> "HW"
      io.github.abhimanyuraj8252.ondalira.utils.media.VideoDecodeSupport.SOFTWARE -> "SW"
      io.github.abhimanyuraj8252.ondalira.utils.media.VideoDecodeSupport.UNSUPPORTED -> if (compact) "NO" else "Unsupported"
      io.github.abhimanyuraj8252.ondalira.utils.media.VideoDecodeSupport.UNKNOWN -> "Unknown"
    }
  Text(
    text = "${support.codecLabel} · $statusLabel",
    modifier =
      modifier
        .cardOverlay(
          shape = AppShapeScale.small,
          containerColor = OndaliraSurface.cardColor(elevated = true),
        ).padding(horizontal = if (compact) 6.dp else 8.dp, vertical = if (compact) 3.dp else 4.dp),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

// Hoisted because a card formats a date on every recomposition and SimpleDateFormat construction
// parses the pattern and clones a Calendar each time.
private val CARD_DATE_FORMATTER: java.time.format.DateTimeFormatter =
  java.time.format.DateTimeFormatter
    .ofPattern("MMM dd, yyyy")
    .withZone(java.time.ZoneId.systemDefault())

internal fun formatVideoCardDate(timestampSeconds: Long): String =
  CARD_DATE_FORMATTER.format(java.time.Instant.ofEpochSecond(timestampSeconds))
