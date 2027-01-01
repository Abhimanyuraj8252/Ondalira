/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import me.zhanghai.compose.preference.ProvidePreferenceLocals
import me.zhanghai.compose.preference.preferenceTheme

/**
 * Shared visual contract for every preference-backed settings screen.
 *
 * Preference storage remains owned by ComposePreference; this wrapper only supplies Ondalira's
 * expressive density, hierarchy and semantic colors so individual screens cannot silently drift
 * back to the library defaults.
 */
@Composable
internal fun ProvideExpressivePreferenceLocals(
  horizontalSpacing: Dp = SettingsLayout.rowHorizontalPadding,
  content: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  ProvidePreferenceLocals(
    theme =
      preferenceTheme(
        categoryPadding =
          PaddingValues(
            start = SettingsLayout.horizontalMargin,
            top = SettingsLayout.sectionHeaderTop,
            end = SettingsLayout.horizontalMargin,
            bottom = SettingsLayout.sectionHeaderBottom,
          ),
        // Matches PreferenceSectionHeader exactly so library categories and hand-built
        // section headers read as one hierarchy (quiet onSurface, not accent-coloured).
        categoryColor = colors.onSurface,
        categoryTextStyle = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.sectionHeader,
        padding =
          PaddingValues(
            horizontal = SettingsLayout.rowHorizontalPadding,
            vertical = SettingsLayout.rowVerticalPadding,
          ),
        horizontalSpacing = horizontalSpacing,
        verticalSpacing = 4.dp,
        iconContainerMinWidth = 40.dp,
        iconColor = colors.onSurfaceVariant,
        titleColor = colors.onSurface,
        // Extra-bold row titles, clean muted summaries — the shared
        // OndaliraText hierarchy, identical to the root category rows and
        // SwitchPreference so switch, list and slider rows in one card
        // never alternate title weights or summary sizes.
        titleTextStyle = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
        summaryColor = colors.onSurfaceVariant,
        summaryTextStyle = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
        dividerHeight = 14.dp,
      ),
    content = content,
  )
}
