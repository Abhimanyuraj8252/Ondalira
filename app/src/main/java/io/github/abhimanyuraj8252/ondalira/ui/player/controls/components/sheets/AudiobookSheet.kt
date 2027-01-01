/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.presentation.components.PlayerSheet
import io.github.abhimanyuraj8252.ondalira.ui.player.AudiobookPlayback
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackPhase
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.ui.player.Sheets
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics

@Composable
internal fun AudiobookSheet(
  sheet: Sheets,
  onChapterEnd: () -> Unit,
  onDismiss: () -> Unit,
) {
  val state by PlaybackSession.state.collectAsStateWithLifecycle()
  val info = state.currentItem?.audiobook ?: return
  val activeBook by AudiobookPlayback.book.collectAsStateWithLifecycle()
  val book = activeBook?.takeIf { it.book.id == info.bookId }
  val timer by AudiobookPlayback.timer.collectAsStateWithLifecycle()
  val ready = state.phase in setOf(PlaybackPhase.READY, PlaybackPhase.BACKGROUND)
  val haptics = rememberAppHaptics()
  PlayerSheet(
    onDismissRequest = onDismiss,
    title =
      stringResource(
        when (sheet) {
          Sheets.AudiobookRewind -> R.string.audiobook_smart_rewind
          else -> R.string.audiobook_sleep_timer
        },
      ),
  ) {
    LazyColumn(
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      when (sheet) {
        Sheets.AudiobookRewind -> {
          val choices = listOf(0, 5, 10, 15, 30)
          items(choices, key = { seconds -> seconds }) { seconds ->
            BookSettingOption(
              label =
                if (seconds == 0) {
                  stringResource(R.string.audiobook_timer_off)
                } else {
                  stringResource(R.string.audiobook_seconds, seconds)
                },
              selected = book?.book?.rewindSeconds == seconds,
              enabled = book != null,
            ) {
              if (book?.book?.rewindSeconds != seconds) {
                AudiobookPlayback.setRewind(seconds)
                haptics.selection(true)
              }
              onDismiss()
            }
          }
        }
        Sheets.AudiobookSleepTimer -> {
          val choices = listOf(5, 10, 15, 30, 45, 60, 90)
          item {
            BookSettingOption(
              stringResource(R.string.audiobook_timer_off),
              timer == null,
            ) {
              AudiobookPlayback.clearTimer()
              onDismiss()
            }
          }
          items(choices, key = { minutes -> minutes }) { minutes ->
            BookSettingOption(
              stringResource(R.string.audiobook_minutes, minutes),
              timer?.durationMinutes == minutes,
              enabled = ready,
            ) {
              AudiobookPlayback.setTimer(minutes)
              haptics.selection(true)
              onDismiss()
            }
          }
          item {
            BookSettingOption(
              label = stringResource(R.string.audiobook_end_chapter),
              selected = timer?.chapterEndMs != null,
              enabled = ready && book != null,
            ) {
              onChapterEnd()
              haptics.selection(true)
              onDismiss()
            }
          }
        }
        else -> Unit
      }
    }
  }
}

@Composable
private fun BookSettingOption(
  label: String,
  selected: Boolean,
  enabled: Boolean = true,
  onClick: () -> Unit,
) {
  AudioTrackRow(
    title = label,
    isSelected = selected,
    enabled = enabled,
    onClick = onClick,
  )
}
