// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.ProfileSection
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons

@Composable
internal fun ProfileLayoutPreferences(preferences: AppearancePreferences) {
  val order by preferences.profileSectionOrder.collectAsState()
  val hidden by preferences.profileHiddenSections.collectAsState()
  PreferenceSectionHeader(
    title = stringResource(R.string.profile_layout_sections),
    modifier =
      Modifier
        .settingsSearchTarget(R.string.profile_layout_title)
        .settingsSearchTarget(R.string.profile_layout_sections),
  )
  ExpressivePreferenceGroup {
    ReorderableTabPreferences(
      tabs =
        order.map { id ->
          val section = ProfileSection.entries.first { it.name == id }
          val icon =
            when (section) {
              ProfileSection.RECENTS -> Icons.RoundedFilled.History
              ProfileSection.RECENTLY_ADDED -> Icons.RoundedFilled.VideoLibrary
              ProfileSection.PLAYLISTS -> Icons.RoundedFilled.Subscriptions
              ProfileSection.SNAPSHOTS -> Icons.RoundedFilled.Image
              ProfileSection.STATISTICS -> Icons.RoundedFilled.Info
            }
          ReorderableTabItem(
            id = id,
            title = stringResource(section.titleRes),
            summary = "",
            enabled = id !in hidden,
            icon = icon,
          )
        },
      onEnabledChange = { id, enabled ->
        preferences.profileHiddenSections.set(if (enabled) hidden - id else hidden + id)
      },
      onMove = { id, destination ->
        val moved = order.toMutableList()
        if (moved.remove(id)) {
          moved.add(destination.coerceIn(0, moved.size), id)
          preferences.profileSectionOrder.set(moved)
        }
      },
    )
  }
}
