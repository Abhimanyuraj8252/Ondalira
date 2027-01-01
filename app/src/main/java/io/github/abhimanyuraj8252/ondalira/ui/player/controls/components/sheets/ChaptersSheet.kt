/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.ui.player.PlayerViewModel
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberConnectedShape
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics
import dev.vivvvek.seeker.Segment
import `is`.xyz.mpv.Utils
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField

@Composable
fun ChaptersSheet(
  chapters: ImmutableList<Segment>,
  currentChapter: Segment?,
  onClick: (Segment) -> Unit,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  quickScene: (@Composable () -> Unit)? = null,
  itemActions: @Composable (Segment) -> Unit = {},
) {
  var searching by rememberSaveable { mutableStateOf(false) }
  val isAudiobook =
    io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession.state
      .collectAsStateWithLifecycle()
      .value.currentItem
      ?.audiobook != null
  PlayerSheet(
    onDismissRequest,
    title = stringResource(if (isAudiobook) R.string.audiobook_chapters else R.string.btn_label_bookmarks),
    subtitle = if (chapters.isEmpty()) null else "${chapters.size} saved positions",
    actions = {
      if (chapters.isNotEmpty()) {
        androidx.compose.material3.IconButton(onClick = { searching = !searching }) {
          Icon(if (searching) Icons.RoundedFilled.Close else Icons.RoundedFilled.Search,
            if (searching) "Close search" else "Search positions")
        }
      }
    },
  ) {
    PositionList(chapters, currentChapter, onClick, searching && chapters.isNotEmpty(), modifier, quickScene, itemActions)
  }
}

@Composable
internal fun PositionList(
  chapters: List<Segment>,
  currentChapter: Segment?,
  onClick: (Segment) -> Unit,
  searching: Boolean,
  modifier: Modifier = Modifier,
  quickScene: (@Composable () -> Unit)? = null,
  itemActions: @Composable (Segment) -> Unit = {},
) {
  // Keep the original index and segment for seeking, editing and deletion after filtering.
  val query = if (searching) remember { mutableStateOf("") } else null
  val term = query?.value.orEmpty().trim()
  val visible = remember(chapters, term) {
    if (term.isEmpty()) chapters.indices.toList() else chapters.indices.filter { i ->
      chapters[i].name.orEmpty().contains(term, ignoreCase = true) ||
        Utils.prettyTime(chapters[i].start.toInt()).contains(term)
    }
  }
  val initial = remember {
    val index = currentChapter?.let(chapters::indexOf) ?: -1
    if (index > 0 && quickScene != null) index + 1 else index.coerceAtLeast(0)
  }
  val normalState = rememberLazyListState(initialFirstVisibleItemIndex = initial)
  val searchState = rememberLazyListState()
  LaunchedEffect(searching, term) { if (searching) searchState.scrollToItem(0) }
  LazyColumn(
      modifier = modifier.fillMaxWidth(),
      state = if (searching) searchState else normalState,
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
    ) {
      if (query != null) {
        item(key = "position-search") {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = query.value, onValueChange = { query.value = it.take(128) },
              modifier = Modifier.fillMaxWidth(), singleLine = true,
              label = { Text("Search by name or time") },
            )
            Text(if (visible.isEmpty()) "No matching positions" else "${visible.size} of ${chapters.size} positions",
              style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
          }
        }
      } else if (quickScene != null) item(key = "actions") { quickScene() }
      if (chapters.isEmpty()) {
        item {
          Text(
            stringResource(R.string.playback_bookmarks_empty),
            Modifier.padding(MaterialTheme.spacing.medium),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      itemsIndexed(
        visible,
        key = { _, original -> "${chapters[original].start}_$original" },
      ) { index, original ->
        val chapter = chapters[original]
        ChapterTrack(
          chapter = chapter,
          index = index,
          chapterCount = visible.size,
          number = original + 1,
          selected = currentChapter == chapter,
          onClick = { onClick(chapter) },
          trailingContent = { itemActions(chapter) },
        )
      }
    }
}

@Composable
fun ChapterTrack(
  chapter: Segment,
  index: Int,
  chapterCount: Int,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  number: Int = index + 1,
  trailingContent: @Composable () -> Unit = {},
) {
  val shape =
    rememberConnectedShape(
      index = index,
      itemCount = chapterCount,
      layout = ConnectedLayout.Vertical,
    )
  val containerColor by
    animateColorAsState(
      targetValue =
        playerSheetSelectionColor(selected),
      animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
      label = "chapterSelection",
    )
  Surface(
    modifier =
      modifier
        .fillMaxWidth(),
    shape = shape,
    color = containerColor,
    tonalElevation = if (selected) 1.dp else 0.dp,
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 64.dp)
          .clickable(onClick = onClick)
          .padding(vertical = 10.dp, horizontal = 16.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          stringResource(R.string.player_sheets_track_title_wo_lang, number, chapter.name),
          style = MaterialTheme.typography.bodyLarge,
          fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        Surface(shape = MaterialTheme.shapes.small, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh) {
          Text(
            (if (selected) "Current · " else "") + Utils.prettyTime(chapter.start.toInt()),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelMedium,
          )
        }
      }
      trailingContent()
    }
  }
}

@Composable
internal fun PlaybackBookmarkEditor(
  viewModel: PlayerViewModel,
  onSaved: () -> Unit,
  onDismiss: () -> Unit,
) {
  val draft by viewModel.bookmarkDraft.collectAsStateWithLifecycle()
  val mediaId by viewModel.bookmarkMediaId.collectAsStateWithLifecycle()
  val bookmark = draft?.takeIf { it.mediaId == mediaId }
  if (bookmark == null) {
    LaunchedEffect(draft, mediaId) { onDismiss() }
    return
  }
  var name by rememberSaveable(bookmark.mediaId, bookmark.id, bookmark.positionMs) { mutableStateOf(bookmark.title) }
  var saving by remember(bookmark) { mutableStateOf(false) }
  var failed by remember(bookmark) { mutableStateOf(false) }
  val scope = rememberCoroutineScope()
  val haptics = rememberAppHaptics()
  PlayerSheet(
    onDismissRequest = { if (!saving) onDismiss() },
    title = stringResource(R.string.audiobook_bookmark_name),
  ) {
    Column(
      Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        Utils.prettyTime((viewModel.bookmarkPositionMs(bookmark) / 1000).toInt()),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      OutlinedTextField(
        name,
        { name = it },
        modifier = Modifier.fillMaxWidth(),
        enabled = !saving,
        maxLines = 3,
        label = { Text(stringResource(R.string.audiobook_bookmark_name)) },
      )
      if (failed) {
        Text(
          stringResource(R.string.playback_bookmark_update_failed),
          color = MaterialTheme.colorScheme.error,
        )
      }
      Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        TextButton(onClick = onDismiss, enabled = !saving) { Text(stringResource(R.string.generic_cancel)) }
        TextButton(enabled = name.isNotBlank() && !saving, onClick = {
          saving = true
          failed = false
          scope.launch {
            try {
              viewModel.savePlaybackBookmark(bookmark, name)
              haptics.confirm()
              onSaved()
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (_: Exception) {
              failed = true
            } finally {
              saving = false
            }
          }
        }) { Text(stringResource(R.string.audiobook_save)) }
      }
    }
  }
}
