/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppComboBoxChipAnchor
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons

/**
 * Which online source the lyrics are coming from, and the row that opens the
 * sheet asking for another one.
 *
 * The label doubles as the indicator: an automatic lookup shows the provider
 * that actually answered in brackets, so "Auto (LRCLIB)" says both what the
 * picker is set to and who is talking. A chosen provider shows itself alone,
 * because then the two agree.
 */
@Composable
fun LyricsProviderPicker(
  preferredProvider: LyricsProvider?,
  onlineProvider: LyricsProvider?,
  onOpenSheet: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val label =
    when {
      preferredProvider != null -> preferredProvider.label
      onlineProvider != null -> stringResource(R.string.lyrics_provider_auto_with, onlineProvider.label)
      else -> stringResource(R.string.lyrics_provider_auto)
    }

  // Opens the provider sheet, but looks and behaves like every other combobox in the app.
  AppComboBoxChipAnchor(
    text = label,
    expanded = false,
    onClick = onOpenSheet,
    enabled = enabled,
    modifier = modifier,
  )
}

/**
 * The single line above the scrubber naming who supplied the lyrics on screen,
 * which opens the source sheet when tapped.
 *
 * This sits where the current-line strip sits when the lyrics are closed, so the
 * row under the track metadata always says something rather than leaving a gap.
 *
 * The credit follows the source actually standing on screen
 * ([selectedSource]), never merely the last online provider that answered:
 * with Embedded selected the line says "Embedded", not "Lyrics by
 * LyricsPlus" for an online copy that is not being shown.
 */
@Composable
fun LyricsSourceLine(
  selectedSource: LyricsSourceType,
  preferredProvider: LyricsProvider?,
  onlineProvider: LyricsProvider?,
  isLoading: Boolean,
  onOpenSheet: () -> Unit,
  modifier: Modifier = Modifier,
  hasSavedEdits: Boolean = false,
  hasImportedLyrics: Boolean = false,
  hasAutoSyncedLyrics: Boolean = false,
) {
  val provider = preferredProvider ?: onlineProvider
  val loadingLine = rememberPlaceholderLine(LyricsPlaceholders.LOADING, PLACEHOLDER_ROTATE_MS)
  val label =
    when {
      isLoading -> loadingLine
      hasImportedLyrics -> stringResource(R.string.lyrics_source_imported)
      hasSavedEdits -> stringResource(R.string.lyrics_source_edited)
      hasAutoSyncedLyrics -> stringResource(R.string.lyrics_source_saved_synced)
      selectedSource == LyricsSourceType.ONLINE && provider != null ->
        stringResource(R.string.lyrics_by, provider.label)
      selectedSource == LyricsSourceType.ONLINE ->
        stringResource(R.string.lyrics_source_online)
      selectedSource == LyricsSourceType.LOCAL ->
        stringResource(R.string.lyrics_source_local)
      selectedSource == LyricsSourceType.IMPORTED ->
        stringResource(R.string.lyrics_source_imported)
      else -> stringResource(R.string.lyrics_source_embedded)
    }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onOpenSheet)
        .padding(horizontal = 4.dp, vertical = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.titleMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f, fill = false),
    )
    Icon(
      imageVector = Icons.RoundedFilled.ArrowDropDown,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.size(18.dp),
    )
  }
}
