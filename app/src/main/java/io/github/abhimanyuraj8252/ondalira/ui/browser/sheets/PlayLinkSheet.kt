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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.database.repository.NetworkStreamEntryRepository
import io.github.abhimanyuraj8252.ondalira.domain.torrent.isTorrentSource
import io.github.abhimanyuraj8252.ondalira.domain.torrent.normalizeTorrentSource
import io.github.abhimanyuraj8252.ondalira.preferences.YtdlPreferences
import io.github.abhimanyuraj8252.ondalira.presentation.components.ResponsiveBottomSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.ytdlp.YtdlpManager
import io.github.abhimanyuraj8252.ondalira.utils.history.RecentlyPlayedOps
import io.github.abhimanyuraj8252.ondalira.utils.media.MediaInfoParser
import io.github.abhimanyuraj8252.ondalira.utils.media.MediaUtils
import io.github.abhimanyuraj8252.ondalira.utils.media.SharedUrlExtractor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayLinkSheet(
  isOpen: Boolean,
  onDismiss: () -> Unit,
  onPlayLink: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (!isOpen) return

  var linkInputUrl by remember { mutableStateOf("") }
  var isLinkInputUrlValid by remember { mutableStateOf(true) }
  var isSubmitting by remember { mutableStateOf(false) }
  val coroutineScope = rememberCoroutineScope()
  val context = LocalContext.current
  val ytdlPreferences = koinInject<YtdlPreferences>()
  val streamEntryRepository = koinInject<NetworkStreamEntryRepository>()

  val handleDismiss = { onDismiss() }

  val normalizedInput = SharedUrlExtractor.normalizeInput(linkInputUrl)
  val isPlaylistInput =
    isLinkInputUrlValid &&
      YtdlpManager.isPotentialPlaylistUrl(normalizedInput) &&
      YtdlpManager.requiresYtdlp(normalizedInput)

  val handleConfirm = {
    val url = normalizedInput
    if (url.isNotBlank() && MediaUtils.isURLValid(url)) {
      val playableSource = normalizeTorrentSource(url) ?: url
      isSubmitting = true
      coroutineScope.launch {
        try {
          val extractedPlaylist =
            if (isPlaylistInput) {
              YtdlpManager.extractPlaylist(context, playableSource, ytdlPreferences).getOrNull()
            } else {
              null
            }
          val firstEntry = extractedPlaylist?.entries?.firstOrNull()
          val selectedSource = firstEntry?.url ?: playableSource
          val selectedName = firstEntry?.title ?: MediaInfoParser.parseStreamTitle(playableSource)
          val selectedUri = runCatching { android.net.Uri.parse(selectedSource) }.getOrNull()
          val artworkUrl =
            firstEntry?.thumbnailUrl
              ?: if (
                io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils
                  .isMusicStreamingUrl(selectedUri) ||
                io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils
                  .isYouTubeUrl(selectedUri)
              ) {
                io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils
                  .fetchMusicStreamingArtwork(selectedSource)
              } else {
                null
              }
          if (!isTorrentSource(selectedSource)) {
            try {
              RecentlyPlayedOps.addRecentlyPlayed(
                filePath = selectedSource,
                fileName = selectedName,
                launchSource = "play_link",
                artworkUrl = artworkUrl,
              )
              streamEntryRepository.saveNormalEntry(
                canonicalSourceUri = selectedSource,
                fileName = selectedName,
                posterUrl = firstEntry?.thumbnailUrl,
                backdropUrl = firstEntry?.thumbnailUrl,
              )

              val uri = selectedUri
              if (firstEntry == null &&
                io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils
                  .isYouTubeUrl(uri)
              ) {
                val ytMeta =
                  io.github.abhimanyuraj8252.ondalira.utils.media.HttpUtils
                    .fetchYouTubeMetadata(playableSource)
                if (ytMeta != null && ytMeta.title.isNotBlank()) {
                  RecentlyPlayedOps.updateVideoMetadata(
                    filePath = selectedSource,
                    videoTitle = ytMeta.title,
                    duration = 0L,
                    fileSize = 0L,
                    width = 0,
                    height = 0,
                  )
                  streamEntryRepository.saveNormalEntry(
                    canonicalSourceUri = selectedSource,
                    fileName = ytMeta.title,
                    posterUrl = ytMeta.thumbnailUrl,
                    backdropUrl = ytMeta.thumbnailUrl,
                  )
                }
              }
            } catch (cancellation: CancellationException) {
              throw cancellation
            } catch (_: Exception) {
              // Playback must still open even if optional history persistence fails.
            }
          }
          if (extractedPlaylist != null) {
            YtdlpManager.playPlaylist(context, extractedPlaylist, "play_link")
          } else {
            onPlayLink(playableSource)
          }
          onDismiss()
        } finally {
          isSubmitting = false
        }
      }
    }
  }

  ResponsiveBottomSheet(
    onDismissRequest = handleDismiss,
    modifier = modifier,
    title =
      androidx.compose.ui.res
        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_play_link),
    leadingIcon = Icons.RoundedFilled.Link,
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
      // URL Input
      Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OutlinedTextField(
          value = linkInputUrl,
          onValueChange = { newValue ->
            linkInputUrl = newValue
            val normalizedInput = SharedUrlExtractor.normalizeInput(newValue)
            isLinkInputUrlValid = newValue.isBlank() || MediaUtils.isURLValid(normalizedInput)
          },
          modifier = Modifier.fillMaxWidth(),
          label = {
            Text(
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_enter_url),
            )
          },
          placeholder = { Text("https://example.com/video.mp4") },
          singleLine = true,
          enabled = !isSubmitting,
          isError = linkInputUrl.isNotBlank() && !isLinkInputUrlValid,
          trailingIcon = {
            if (linkInputUrl.isNotBlank()) {
              ValidationIcon(isValid = isLinkInputUrlValid)
            }
          },
        )

        if (linkInputUrl.isNotBlank() && !isLinkInputUrlValid) {
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_unsupported_url_protocol),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
          )
        }
      }

      // Buttons
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
      ) {
        TextButton(onClick = handleDismiss) {
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.generic_cancel),
            fontWeight = FontWeight.Medium,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        val linkDownloadCoordinator = koinInject<io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator>()
        OutlinedButton(
          shape = AppShapeScale.large,
          onClick = {
            val url = normalizedInput
            if (url.isNotBlank() && MediaUtils.isURLValid(url)) {
              val playableSource = normalizeTorrentSource(url) ?: url
              if (isTorrentSource(playableSource)) {
                // Torrents download through the torrent flow.
                onPlayLink(playableSource)
              } else {
                when (
                  linkDownloadCoordinator.enqueue(
                    playableSource,
                    MediaInfoParser.parseStreamTitle(playableSource),
                  )
                ) {
                  io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator.Route.UNSUPPORTED ->
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                      .makeText(
                        context,
                        io.github.abhimanyuraj8252.ondalira.R.string.downloads_location_invalid,
                        io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                      ).show()
                  else ->
                    io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
                      .makeText(
                        context,
                        io.github.abhimanyuraj8252.ondalira.R.string.downloads_started,
                        io.github.abhimanyuraj8252.ondalira.ui.components.AppToast.LENGTH_SHORT,
                      ).show()
                }
              }
              onDismiss()
            }
          },
          enabled = linkInputUrl.isNotBlank() && isLinkInputUrlValid && !isSubmitting,
        ) {
          Text(
            text =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.downloads_download),
            fontWeight = FontWeight.Medium,
          )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Button(
          shape = AppShapeScale.large,
          onClick = handleConfirm,
          enabled = linkInputUrl.isNotBlank() && isLinkInputUrlValid && !isSubmitting,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primary,
            ),
        ) {
          if (isSubmitting) {
            CircularProgressIndicator(
              modifier = Modifier.height(18.dp).width(18.dp),
              strokeWidth = 2.dp,
            )
          } else {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_play),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      Spacer(modifier = Modifier.height(8.dp))
    }
  }
}

@Composable
private fun ValidationIcon(isValid: Boolean) {
  if (isValid) {
    Icon(
      Icons.RoundedFilled.Check,
      contentDescription =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_valid_url),
      tint = MaterialTheme.colorScheme.primary,
    )
  } else {
    Icon(
      Icons.RoundedFilled.Close,
      contentDescription =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_invalid_url),
      tint = MaterialTheme.colorScheme.error,
    )
  }
}
