/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerButton
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerClockFormat
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.VideoProgressStylePreview
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppSliderPreference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.PlayerButtonChip
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppListPreference as ListPreference

// Enum to identify which region we are editing
@Serializable
enum class ControlRegion(
  @StringRes val titleRes: Int,
) {
  TOP_RIGHT(R.string.pref_layout_top_right_controls),
  BOTTOM_RIGHT(R.string.pref_layout_bottom_right_controls),
  BOTTOM_LEFT(R.string.pref_layout_bottom_left_controls),
  PORTRAIT_BOTTOM(R.string.pref_layout_portrait_bottom_controls),

  PORTRAIT_TOP(R.string.pref_layout_portrait_top_controls),

  // One controls drawer for both orientations: a single list, edited once,
  // shown the same in portrait and landscape.
  DRAWER(R.string.pref_layout_controls_drawer),

  // Restore-only aliases for saved navigation from before the drawer was
  // unified; they edit the same one drawer list and are never offered.
  LANDSCAPE_DRAWER(R.string.pref_layout_controls_drawer),
  PORTRAIT_DRAWER(R.string.pref_layout_controls_drawer),
  ;

  val isPortrait: Boolean
    get() = this == PORTRAIT_BOTTOM || this == PORTRAIT_TOP

  /** The drawer region edits the controls-drawer options, not a button row. */
  val isDrawer: Boolean
    get() = this == DRAWER || this == LANDSCAPE_DRAWER || this == PORTRAIT_DRAWER
}

@Serializable
object PlayerControlsPreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val television =
      io.github.abhimanyuraj8252.ondalira.ui.tv
        .isTelevision()
    val backstack = LocalBackStack.current
    val appearancePrefs = koinInject<AppearancePreferences>()
    val playerPrefs = koinInject<PlayerPreferences>()

    // Get the current state for all four regions
    val topRState by appearancePrefs.topRightControls.collectAsState()
    val bottomRState by appearancePrefs.bottomRightControls.collectAsState()
    val bottomLState by appearancePrefs.bottomLeftControls.collectAsState()
    val portraitBottomState by appearancePrefs.portraitBottomControls.collectAsState()
    val portraitTopState by playerPrefs.portraitTopControls.collectAsState()
    val drawerState by appearancePrefs.drawerControls.collectAsState()

    val topRightButtons =
      remember(topRState) {
        appearancePrefs.parseButtons(topRState, mutableSetOf())
      }

    val bottomRightButtons =
      remember(bottomRState) {
        appearancePrefs.parseButtons(bottomRState, mutableSetOf())
      }

    val bottomLeftButtons =
      remember(bottomLState) {
        appearancePrefs.parseButtons(bottomLState, mutableSetOf())
      }

    // Same resolution as the player, including the legacy upper-row derivation,
    // so the editor summary always matches what portrait actually shows.
    val (portraitTopButtons, portraitBottomButtons) =
      remember(portraitTopState, portraitBottomState) {
        io.github.abhimanyuraj8252.ondalira.ui.player.controls.PortraitControlLayout.resolve(
          topCsv = portraitTopState.takeIf { playerPrefs.portraitTopControls.isSet() },
          bottomCsv = portraitBottomState,
          parse = appearancePrefs::parseButtons,
        )
      }

    val drawerButtons =
      remember(drawerState) {
        appearancePrefs.parseButtons(drawerState, mutableSetOf())
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title =
            stringResource(
              id = if (television) R.string.pref_section_display_controls else R.string.pref_layout_title,
            ),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (settingsListState, settingsHighlight) =
          rememberSettingsSearchList(PlayerControlsPreferencesScreen, MaterialTheme.colorScheme.primary)
        LazyColumn(
          state = settingsListState,
          contentPadding = settingsContentPadding(),
          modifier =
            Modifier
              .fillMaxSize()
              .settingsScaffoldPadding(padding)
              .then(settingsHighlight),
        ) {
          if (!television) {
            // Landscape Controls Section
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.First,
                title = stringResource(R.string.pref_section_landscape_controls),
                modifier = Modifier.settingsSearchTarget(R.string.pref_layout_title),
              )
            }

            item {
              PreferenceCard {
                // Each region owns its own fully rounded surface, rather than sharing
                // a rectangular backdrop with neighboring regions.
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_top_right_controls),
                      title = stringResource(R.string.pref_layout_top_right_controls),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.TOP_RIGHT)) },
                    )
                    PreferenceIconSummary(buttons = topRightButtons)
                  }
                }
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_bottom_right_controls),
                      title = stringResource(R.string.pref_layout_bottom_right_controls),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.BOTTOM_RIGHT)) },
                    )
                    PreferenceIconSummary(buttons = bottomRightButtons)
                  }
                }
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_bottom_left_controls),
                      title = stringResource(R.string.pref_layout_bottom_left_controls),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.BOTTOM_LEFT)) },
                    )
                    PreferenceIconSummary(buttons = bottomLeftButtons)
                  }
                }
              }
            }

            // Portrait Controls Section
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = stringResource(R.string.pref_section_portrait_controls),
              )
            }

            item {
              PreferenceCard {
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_portrait_top_controls),
                      title = stringResource(R.string.pref_layout_portrait_top_controls),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.PORTRAIT_TOP)) },
                    )
                    PreferenceIconSummary(buttons = portraitTopButtons)
                  }
                }
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_portrait_bottom_controls),
                      title = stringResource(R.string.pref_layout_portrait_bottom_controls),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.PORTRAIT_BOTTOM)) },
                    )
                    PreferenceIconSummary(buttons = portraitBottomButtons)
                  }
                }
              }
            }
          }

          if (!television) {
            // Controls Drawer: its own section, because there is only one
            // drawer — the same list opens in portrait and landscape, so it
            // is edited once here instead of once per orientation.
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = stringResource(R.string.pref_section_controls_drawer),
                modifier = Modifier.settingsSearchTarget(R.string.pref_layout_controls_drawer),
              )
            }

            item {
              PreferenceCard {
                ExpressivePreferenceItem(standalone = true) {
                  Column {
                    PreferenceCategoryWithEditButton(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_layout_controls_drawer),
                      title = stringResource(R.string.pref_layout_controls_drawer),
                      onClick = { backstack.navigateTo(ControlLayoutEditorScreen(ControlRegion.DRAWER)) },
                    )
                    Text(
                      text = stringResource(R.string.pref_layout_controls_drawer_shared_summary),
                      style = MaterialTheme.typography.bodyMedium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    DrawerControlsSummary(count = drawerButtons.size)
                  }
                }
              }
            }
          }

          // Persistent in-video HUD controls, immediately after portrait layout controls.
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = stringResource(R.string.pref_persistent_status_title),
              modifier = Modifier.settingsSearchTarget(R.string.pref_persistent_status_title),
            )
          }
          item {
            PreferenceCard {
              ExpressivePreferenceItem {
                io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppPreference(
                  title = { Text(stringResource(R.string.pref_persistent_status_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.pref_persistent_status_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  onClick = { backstack.navigateTo(PersistentStatusBarPreferencesScreen) },
                )
              }
            }
          }

          if (!television) {
            // Video progress bar style: one entry row showing the selected
            // style with its real preview. The styles themselves live on
            // their own page, so Player Layout stays short however many
            // styles are added later.
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = stringResource(R.string.video_progress_style_title),
                modifier = Modifier.settingsSearchTarget(R.string.video_progress_style_title),
              )
            }

            item {
              val videoProgressStyle by appearancePrefs.videoProgressStyle.collectAsState()

              PreferenceCard {
                ExpressivePreferenceItem(standalone = true) {
                  Column(
                    modifier =
                      Modifier
                        .settingsSearchTarget(R.string.video_progress_style_title)
                        .clickable { backstack.navigateTo(VideoProgressStylePreferencesScreen) }
                        .padding(
                          horizontal = SettingsLayout.rowHorizontalPadding,
                          vertical = SettingsLayout.rowVerticalPadding,
                        ),
                  ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(
                          text = stringResource(videoProgressStyle.title),
                          style = MaterialTheme.typography.bodyLargeEmphasized,
                        )
                        Text(
                          text = stringResource(videoProgressStyle.summary),
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                      Icon(
                        imageVector = Icons.RoundedFilled.ChevronRight,
                        contentDescription = stringResource(R.string.video_progress_style_title),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                    Spacer(Modifier.height(8.dp))
                    VideoProgressStylePreview(style = videoProgressStyle)
                  }
                }
              }
            }
          }

          // Appearance Section
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Last,
              title = stringResource(R.string.pref_section_player_controls_appearance),
            )
          }

          item {
            val forceDarkPlayerButtonsBackground by appearancePrefs.forceDarkPlayerButtonsBackground.collectAsState()
            val showMediaFormatBadges by appearancePrefs.showMediaFormatBadges.collectAsState()
            val colorizeMediaFormatBadges by appearancePrefs.colorizeMediaFormatBadges.collectAsState()
            val playerButtonsBackgroundOpacity by appearancePrefs.playerButtonsBackgroundOpacity.collectAsState()
            val storedPlayerTimeToDisappear by playerPrefs.playerTimeToDisappear.collectAsState()
            val playerTimeToDisappear =
              if (television) storedPlayerTimeToDisappear.coerceAtLeast(4000) else storedPlayerTimeToDisappear
            val clockFormat by playerPrefs.clockFormat.collectAsState()
            val predefinedTimeValues =
              if (television) {
                listOf(4000, 4500, 5000, 7500, 10000)
              } else {
                listOf(500, 1000, 1500, 2000, 2500, 3000, 3500, 4000, 4500, 5000)
              }
            val isCustomTimeValue = !predefinedTimeValues.contains(playerTimeToDisappear)

            var showCustomTimeDialog by remember { mutableStateOf(false) }
            var customTimeValue by remember { mutableStateOf("") }

            PreferenceCard {
              SwitchPreference(
                groupIndex = 0,
                groupSize = 2,
                modifier = Modifier.settingsSearchTarget(R.string.pref_layout_media_format_badges_title),
                value = showMediaFormatBadges,
                onValueChange = { appearancePrefs.showMediaFormatBadges.set(it) },
                title = { Text(stringResource(R.string.pref_layout_media_format_badges_title)) },
                summary = { Text(stringResource(R.string.pref_layout_media_format_badges_summary)) },
              )

              SwitchPreference(
                groupIndex = 1,
                groupSize = 2,
                enabled = showMediaFormatBadges,
                modifier = Modifier.settingsSearchTarget(R.string.pref_layout_colorize_media_format_badges_title),
                value = colorizeMediaFormatBadges,
                onValueChange = { appearancePrefs.colorizeMediaFormatBadges.set(it) },
                title = { Text(stringResource(R.string.pref_layout_colorize_media_format_badges_title)) },
                summary = { Text(stringResource(R.string.pref_layout_colorize_media_format_badges_summary)) },
              )

              PreferenceDivider()

              DevicePreference(R.string.pref_player_buttons_opacity) {
                ExpressivePreferenceItem(standalone = true) {
                  AppSliderPreference(
                    modifier = Modifier.settingsSearchTarget(R.string.pref_player_buttons_opacity),
                    value = playerButtonsBackgroundOpacity,
                    onValueChange = { appearancePrefs.playerButtonsBackgroundOpacity.set(it) },
                    sliderValue = playerButtonsBackgroundOpacity,
                    onSliderValueChange = { appearancePrefs.playerButtonsBackgroundOpacity.set(it) },
                    valueRange = 0f..1f,
                    // 5% increments, so the 55% default is reachable again.
                    valueSteps = 19,
                    defaultValue = appearancePrefs.playerButtonsBackgroundOpacity.defaultValue(),
                    title = { Text(stringResource(R.string.pref_player_buttons_opacity)) },
                    summary = {
                      Text(
                        text = "${(playerButtonsBackgroundOpacity.coerceIn(0f, 1f) * 100).roundToInt()}%",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                  )
                }

                PreferenceDivider()

                SwitchPreference(
                  groupIndex = 0,
                  groupSize = 1,
                  modifier =
                    Modifier.settingsSearchTarget(
                      R.string.pref_appearance_force_dark_player_buttons_background_title,
                    ),
                  value = forceDarkPlayerButtonsBackground,
                  onValueChange = { appearancePrefs.forceDarkPlayerButtonsBackground.set(it) },
                  title = {
                    Text(
                      text = stringResource(R.string.pref_appearance_force_dark_player_buttons_background_title),
                    )
                  },
                  summary = {
                    Text(
                      text = stringResource(R.string.pref_appearance_force_dark_player_buttons_background_summary),
                    )
                  },
                )

                PreferenceDivider()
              }

              ExpressivePreferenceItem(standalone = true) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_player_display_hide_player_control_time),
                  value = if (isCustomTimeValue) -1 else playerTimeToDisappear,
                  onValueChange = { newValue ->
                    if (newValue == -1) {
                      customTimeValue = playerTimeToDisappear.toString()
                      showCustomTimeDialog = true
                    } else {
                      playerPrefs.playerTimeToDisappear.set(newValue)
                    }
                  },
                  values = predefinedTimeValues + listOf(-1),
                  valueToText = { value ->
                    if (value == -1) {
                      AnnotatedString(stringResource(R.string.pref_gesture_double_tap_custom))
                    } else {
                      AnnotatedString(stringResource(R.string.pref_time_ms_summary, value))
                    }
                  },
                  title = { Text(text = stringResource(R.string.pref_player_display_hide_player_control_time)) },
                  summary = {
                    Text(
                      text =
                        if (isCustomTimeValue) {
                          stringResource(R.string.pref_custom_time_summary_format, playerTimeToDisappear)
                        } else {
                          stringResource(R.string.pref_time_ms_summary, playerTimeToDisappear)
                        },
                    )
                  },
                )
              }

              PreferenceDivider()

              ExpressivePreferenceItem(standalone = true) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.ui_time_network_clock),
                  value = clockFormat,
                  onValueChange = { playerPrefs.clockFormat.set(it) },
                  values = PlayerClockFormat.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = {
                    Text(
                      androidx.compose.ui.res
                        .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_time_network_clock),
                    )
                  },
                  summary = { Text(clockFormat.displayName) },
                )
              }
            }

            if (showCustomTimeDialog) {
              AlertDialog(
                onDismissRequest = { showCustomTimeDialog = false },
                title = { Text(text = stringResource(R.string.pref_player_display_hide_player_control_time)) },
                text = {
                  Column(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                  ) {
                    Text(
                      text = stringResource(R.string.pref_custom_time_dialog_text),
                      modifier = Modifier.padding(bottom = 8.dp),
                    )
                    OutlinedTextField(
                      value = customTimeValue,
                      onValueChange = { customTimeValue = it },
                      label = { Text(stringResource(R.string.pref_custom_time_label)) },
                      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                      modifier = Modifier.fillMaxWidth(),
                      singleLine = true,
                    )
                  }
                },
                confirmButton = {
                  TextButton(
                    onClick = {
                      val value = customTimeValue.toIntOrNull()
                      if (value != null && value in 100..1000000000000) {
                        playerPrefs.playerTimeToDisappear.set(if (television) value.coerceAtLeast(4000) else value)
                        showCustomTimeDialog = false
                      }
                    },
                  ) {
                    Text(stringResource(R.string.generic_ok))
                  }
                },
                dismissButton = {
                  TextButton(onClick = { showCustomTimeDialog = false }) {
                    Text(stringResource(R.string.generic_cancel))
                  }
                },
              )
            }
          }
        }
      }
    }
  }

  /**
   * Custom composable for the category header with an Edit button.
   */
  @Composable
  private fun PreferenceCategoryWithEditButton(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
  ) {
    Row(
      modifier =
        modifier
          .fillMaxWidth()
          .padding(
            start = SettingsLayout.rowHorizontalPadding,
            end = SettingsLayout.rowHorizontalPadding,
            top = SettingsLayout.rowVerticalPadding,
            bottom = SettingsLayout.rowVerticalPadding,
          ),
      // Apply padding to Row - minimal padding for tighter appearance
      verticalAlignment = Alignment.CenterVertically, // Align items vertically
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.bodyLargeEmphasized,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.weight(1f), // Text takes all available space, pushing button to end
      )
      IconButton(onClick = onClick) {
        Icon(
          imageVector = Icons.RoundedFilled.Edit,
          contentDescription = stringResource(R.string.pref_edit_region_content_desc, title),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }

  @Composable
  private fun DrawerControlsSummary(count: Int) {
    Text(
      text = stringResource(R.string.pref_layout_drawer_controls_summary, count),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
  }

  /**
   * Custom composable to show a row of icons for the summary.
   */
  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  private fun PreferenceIconSummary(buttons: List<PlayerButton>) {
    FlowRow(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(horizontal = 16.dp, vertical = 8.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp), // Increased spacing
      verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
      if (buttons.isEmpty()) {
        Text(
          stringResource(R.string.pref_none),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      } else {
        buttons.forEach { button ->
          // Use the chip in "preview mode" (no badge, enabled=true but no onClick)
          PlayerButtonChip(
            button = button,
            enabled = true,
            onClick = null,
            badgeIcon = null,
            badgeColor = null,
          )
        }
      }
    }
  }
}
