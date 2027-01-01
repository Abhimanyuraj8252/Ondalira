/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.VideoProgressStyle
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.VideoProgressStylePreview
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

/**
 * The video progress-bar styles on their own page, opened from the single
 * entry row in Player Layout. The selected style sits large at the top with
 * its real preview; every style is a compact grid card below — two across
 * on a phone, more on wider screens — so the whole set is a glance away
 * instead of a long scroll, and adding more styles later only adds cards.
 * Tapping a card applies it immediately and remembers it: this is the same
 * one setting the player's three-dot menu and the controls drawer's
 * "Video progress" item write.
 */
@Serializable
object VideoProgressStylePreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val appearancePrefs = koinInject<AppearancePreferences>()
    val selectedStyle by appearancePrefs.videoProgressStyle.collectAsState()

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.video_progress_style_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        LazyVerticalGrid(
          columns = GridCells.Adaptive(minSize = 150.dp),
          contentPadding =
            PaddingValues(
              start = 16.dp,
              end = 16.dp,
              top = 8.dp,
              bottom = 24.dp,
            ),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
          modifier =
            Modifier
              .fillMaxSize()
              .settingsScaffoldPadding(padding),
        ) {
          item(key = "selected-hero", span = { GridItemSpan(maxLineSpan) }) {
            Column {
              Text(
                text = stringResource(R.string.video_progress_style_page_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
              )
              Spacer(Modifier.height(12.dp))
              Surface(
                shape = RoundedCornerShape(24.dp),
                color = OndaliraSurface.cardColor(),
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .border(
                      width = 1.5.dp,
                      color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                      shape = RoundedCornerShape(24.dp),
                    ),
              ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) {
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                      text = stringResource(selectedStyle.title),
                      style = MaterialTheme.typography.titleLarge,
                      fontWeight = FontWeight.Bold,
                      modifier = Modifier.weight(1f),
                    )
                    SelectedBadge()
                  }
                  Text(
                    text = stringResource(selectedStyle.summary),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp),
                  )
                  Spacer(Modifier.height(12.dp))
                  VideoProgressStylePreview(style = selectedStyle)
                }
              }
              Spacer(Modifier.height(4.dp))
            }
          }

          items(
            items = VideoProgressStyle.entries,
            key = { it.name },
          ) { style ->
            val isSelected = style == selectedStyle
            val shape = RoundedCornerShape(20.dp)
            Surface(
              shape = shape,
              color =
                if (isSelected) {
                  MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                } else {
                  OndaliraSurface.cardColor()
                },
              modifier =
                Modifier
                  .fillMaxWidth()
                  .border(
                    width = if (isSelected) 2.dp else 1.dp,
                    color =
                      if (isSelected) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                      },
                    shape = shape,
                  ).selectable(
                    selected = isSelected,
                    role = Role.RadioButton,
                    onClick = { appearancePrefs.videoProgressStyle.set(style) },
                  ),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)) {
                VideoProgressStylePreview(style = style)
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Text(
                    text = stringResource(style.title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color =
                      if (isSelected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                      } else {
                        MaterialTheme.colorScheme.onSurface
                      },
                    modifier = Modifier.weight(1f),
                  )
                  if (isSelected) {
                    Box(
                      modifier =
                        Modifier
                          .size(22.dp)
                          .clip(CircleShape)
                          .background(MaterialTheme.colorScheme.primary),
                      contentAlignment = Alignment.Center,
                    ) {
                      Icon(
                        imageVector = Icons.RoundedFilled.Check,
                        contentDescription = stringResource(R.string.video_progress_style_selected),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
    }
  }

  @Composable
  private fun SelectedBadge() {
    Surface(
      shape = RoundedCornerShape(50),
      color = MaterialTheme.colorScheme.primary,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Check,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.size(14.dp),
        )
        Text(
          text = stringResource(R.string.video_progress_style_selected),
          style = MaterialTheme.typography.labelMedium,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier.padding(start = 4.dp),
        )
      }
    }
  }
}
