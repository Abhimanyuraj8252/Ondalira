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
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.VideoSwipeAction
import io.github.abhimanyuraj8252.ondalira.preferences.isAudioCompatible
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.containerColor
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.contentColor
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.icon
import io.github.abhimanyuraj8252.ondalira.ui.browser.cards.labelRes
import io.github.abhimanyuraj8252.ondalira.ui.components.themedSegmentedButtonColors
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAdjustmentHaptics
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider as Slider
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
object VideoSwipePreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val preferences = koinInject<BrowserPreferences>()
    val separateAudio by preferences.separateAudioSwipeActions.collectAsState()
    var audioTabSelected by rememberSaveable { mutableStateOf(false) }
    val editingAudio = separateAudio && audioTabSelected
    val rightPreference = if (editingAudio) preferences.audioSwipeRight else preferences.videoSwipeRight
    val leftPreference = if (editingAudio) preferences.audioSwipeLeft else preferences.videoSwipeLeft
    val rightZonePreference =
      if (editingAudio) preferences.audioSwipeRightZonePercent else preferences.videoSwipeRightZonePercent
    val leftZonePreference =
      if (editingAudio) preferences.audioSwipeLeftZonePercent else preferences.videoSwipeLeftZonePercent
    val right by rightPreference.collectAsState()
    val left by leftPreference.collectAsState()
    val rightAction = if (editingAudio && !right.isAudioCompatible) VideoSwipeAction.None else right
    val leftAction = if (editingAudio && !left.isAudioCompatible) VideoSwipeAction.None else left
    val rightZonePercent by rightZonePreference.collectAsState()
    val leftZonePercent by leftZonePreference.collectAsState()
    val backStack = LocalBackStack.current
    val haptics = rememberAppHaptics()
    var editingRight by rememberSaveable { mutableStateOf<Boolean?>(null) }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_video_swipe_title),
          onBack = { backStack.popSafely() },
        )
      },
    ) { padding ->
      val (listState, highlight) =
        rememberSettingsSearchList(VideoSwipePreferencesScreen, MaterialTheme.colorScheme.primary)
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding).then(highlight),
        contentPadding =
          settingsContentPadding(
            androidx.compose.foundation.layout
              .PaddingValues(horizontal = 16.dp, vertical = 12.dp),
          ),
        verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
      ) {
        item(key = "separate-audio") {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = OndaliraSurface.cardColor(),
            border = androidx.compose.foundation.BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
          ) {
            Column {
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_video_swipe_separate_audio),
                value = separateAudio,
                onValueChange = { enabled ->
                  if (enabled && !preferences.separateAudioSwipeActions.get()) {
                    // Start the audio set from the current video set so enabling it changes nothing yet.
                    preferences.audioSwipeRight.set(
                      preferences.videoSwipeRight.get().let { if (it.isAudioCompatible) it else VideoSwipeAction.None },
                    )
                    preferences.audioSwipeLeft.set(
                      preferences.videoSwipeLeft.get().let { if (it.isAudioCompatible) it else VideoSwipeAction.None },
                    )
                    preferences.audioSwipeRightZonePercent.set(preferences.videoSwipeRightZonePercent.get())
                    preferences.audioSwipeLeftZonePercent.set(preferences.videoSwipeLeftZonePercent.get())
                  }
                  preferences.separateAudioSwipeActions.set(enabled)
                },
                title = { Text(stringResource(R.string.pref_video_swipe_separate_audio)) },
                summary = { Text(stringResource(R.string.pref_video_swipe_separate_audio_summary)) },
              )
              if (separateAudio) {
                SingleChoiceSegmentedButtonRow(
                  modifier =
                    Modifier.fillMaxWidth().padding(
                      start = SettingsLayout.rowHorizontalPadding,
                      end = SettingsLayout.rowHorizontalPadding,
                      bottom = 16.dp,
                    ),
                ) {
                  listOf(false, true).forEachIndexed { index, audio ->
                    SegmentedButton(
                      selected = audioTabSelected == audio,
                      onClick = {
                        if (audioTabSelected != audio) {
                          audioTabSelected = audio
                          haptics.selection(true)
                        }
                      },
                      shape = SegmentedButtonDefaults.itemShape(index = index, count = 2),
                      colors = themedSegmentedButtonColors(),
                      icon = {
                        Icon(
                          if (audio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.PlayArrow,
                          null,
                          modifier = Modifier.size(16.dp),
                        )
                      },
                    ) {
                      Text(
                        stringResource(
                          if (audio) R.string.pref_video_swipe_target_audio else R.string.pref_video_swipe_target_video,
                        ),
                      )
                    }
                  }
                }
              }
            }
          }
        }
        item(key = "right-swipe") {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = OndaliraSurface.cardColor(),
            border = androidx.compose.foundation.BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
          ) {
            SwipeDirectionPreference(
              right = true,
              action = rightAction,
              zonePercent = rightZonePercent,
              onZonePercentChange = { rightZonePreference.set(it) },
              isAudio = editingAudio,
              modifier = Modifier.settingsSearchTarget(R.string.pref_video_swipe_right),
              onChange = { editingRight = true },
            )
          }
        }
        item(key = "left-swipe") {
          Surface(
            shape = RoundedCornerShape(20.dp),
            color = OndaliraSurface.cardColor(),
            border = androidx.compose.foundation.BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.22f)),
          ) {
            SwipeDirectionPreference(
              right = false,
              action = leftAction,
              zonePercent = leftZonePercent,
              onZonePercentChange = { leftZonePreference.set(it) },
              isAudio = editingAudio,
              modifier = Modifier.settingsSearchTarget(R.string.pref_video_swipe_left),
              onChange = { editingRight = false },
            )
          }
        }
      }
    }

    editingRight?.let { isRight ->
      val selectedAction = if (isRight) rightAction else leftAction
      AppPickerSheet(
        onDismissRequest = { editingRight = null },
        title =
          stringResource(
            if (isRight) R.string.pref_video_swipe_choose_right else R.string.pref_video_swipe_choose_left,
          ),
        actions = {
          TextButton(onClick = { editingRight = null }) {
            Text(stringResource(R.string.generic_cancel))
          }
        },
      ) {
        Column(Modifier.selectableGroup()) {
          VideoSwipeAction.entries.filter { !editingAudio || it.isAudioCompatible }.forEach { action ->
            val selectedRow = action == selectedAction
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .padding(vertical = 4.dp)
                  .clip(RoundedCornerShape(18.dp))
                  .background(
                    if (selectedRow) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else OndaliraSurface.insetColor(),
                  )
                  .selectable(selected = selectedRow, role = Role.RadioButton) {
                    if (action != selectedAction) {
                      if (isRight) rightPreference.set(action) else leftPreference.set(action)
                      haptics.selection(true)
                    }
                    editingRight = null
                  }.heightIn(min = 60.dp)
                  .padding(horizontal = 12.dp, vertical = 8.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Box(
                Modifier
                  .size(44.dp)
                  .background(action.containerColor(), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
              ) {
                Icon(action.icon(), null, tint = action.contentColor(), modifier = Modifier.size(24.dp))
              }
              Text(
                stringResource(action.labelRes(null)),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selectedRow) androidx.compose.ui.text.font.FontWeight.Bold else androidx.compose.ui.text.font.FontWeight.Medium,
                modifier = Modifier.weight(1f),
              )
              RadioButton(selected = selectedRow, onClick = null)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SwipeDirectionPreference(
  right: Boolean,
  action: VideoSwipeAction,
  zonePercent: Int,
  onZonePercentChange: (Int) -> Unit,
  modifier: Modifier = Modifier,
  isAudio: Boolean = false,
  onChange: () -> Unit,
) {
  val zoneRange = BrowserPreferences.VIDEO_SWIPE_ZONE_RANGE
  val configuredZonePercent = zonePercent.coerceIn(zoneRange)
  val zoneEnabled = action != VideoSwipeAction.None
  val effectiveZonePercent = if (zoneEnabled) configuredZonePercent else 0
  val zoneLabel = stringResource(R.string.pref_video_swipe_zone_width)
  val zoneValue = stringResource(R.string.update_progress_percent, effectiveZonePercent)
  val zoneSteps = zoneRange.last - zoneRange.first - 1
  val haptics =
    rememberAdjustmentHaptics(
      zoneRange.first.toFloat(),
      zoneRange.last.toFloat(),
      zoneSteps,
      listOf(BrowserPreferences.DEFAULT_VIDEO_SWIPE_ZONE_PERCENT.toFloat()),
    )
  Column(
    modifier.fillMaxWidth().padding(
      horizontal = SettingsLayout.rowHorizontalPadding,
      vertical = SettingsLayout.rowVerticalPadding,
    ),
  ) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Column(Modifier.weight(1f)) {
        Text(
          stringResource(if (right) R.string.pref_video_swipe_right else R.string.pref_video_swipe_left),
          style = MaterialTheme.typography.bodyLargeEmphasized,
        )
        Text(
          stringResource(action.labelRes(null)),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      TextButton(onClick = onChange) {
        Icon(Icons.RoundedFilled.Edit, null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.pref_video_swipe_change))
      }
    }
    Spacer(Modifier.height(12.dp))
    SwipeActionPreview(right, action, effectiveZonePercent, isAudio)
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(zoneLabel, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
      if (zoneEnabled && configuredZonePercent != BrowserPreferences.DEFAULT_VIDEO_SWIPE_ZONE_PERCENT) {
        IconButton(
          onClick = { onZonePercentChange(BrowserPreferences.DEFAULT_VIDEO_SWIPE_ZONE_PERCENT) },
          modifier = Modifier.size(30.dp),
        ) {
          Icon(
            Icons.RoundedFilled.Refresh,
            contentDescription = "Reset zone width to default",
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
      ) {
        Text(
          zoneValue,
          style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
        )
      }
    }
    Slider(
      value = configuredZonePercent.toFloat(),
      onValueChange = { value ->
        val updatedPercent = value.roundToInt().coerceIn(zoneRange)
        if (updatedPercent != configuredZonePercent) {
          onZonePercentChange(updatedPercent)
          haptics.move(configuredZonePercent.toFloat(), updatedPercent.toFloat())
        }
      },
      modifier =
        Modifier.fillMaxWidth().semantics {
          contentDescription = zoneLabel
          stateDescription = zoneValue
        },
      valueRange = zoneRange.first.toFloat()..zoneRange.last.toFloat(),
      // Continuous track: 40+ tick dots read as a red comb in the recording.
      steps = 0,
      enabled = zoneEnabled,
    )
  }
}

@Composable
private fun SwipeActionPreview(
  right: Boolean,
  action: VideoSwipeAction,
  zonePercent: Int,
  isAudio: Boolean,
) {
  val density = LocalDensity.current
  // Offset follows the zone width but is capped so the row (and its title)
  // never slides off the card and gets cut (owner screenshot 2 Jan).
  val offset by animateFloatAsState(
    targetValue =
      if (action == VideoSwipeAction.None) 0f
      else with(density) { (28 + zonePercent).coerceAtMost(72).dp.toPx() } * if (right) 1f else -1f,
    animationSpec = AppMotion.spatial(AppMotion.Spatial.ExpressiveFast, snap()),
    label = "swipePreviewOffset",
  )
  val background by animateColorAsState(
    targetValue = action.containerColor(),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "swipePreviewColor",
  )
  val zoneColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
  Box(
    Modifier
      .fillMaxWidth()
      .height(88.dp)
      .clip(RoundedCornerShape(20.dp))
      .background(background)
      .clearAndSetSemantics { },
  ) {
    // Revealed action: icon + label, centred in the exposed strip.
    Crossfade(
      targetState = action,
      animationSpec = AppMotion.spatial(AppMotion.Effect.Alpha, snap()),
      modifier =
        Modifier
          .align(if (right) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
          .width(76.dp),
      label = "swipePreviewAction",
    ) { previewAction ->
      Column(
        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Icon(previewAction.icon(), null, tint = previewAction.contentColor(), modifier = Modifier.size(28.dp))
        Text(
          stringResource(previewAction.labelRes(null)),
          style = MaterialTheme.typography.labelSmall,
          fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
          color = previewAction.contentColor(),
          maxLines = 2,
          textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
      }
    }
    // The media row itself: inset card so nothing touches the edge.
    Row(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(6.dp)
          .graphicsLayer { translationX = offset }
          .clip(RoundedCornerShape(16.dp))
          .background(OndaliraSurface.insetColor())
          .padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        Modifier.size(48.dp).background(OndaliraSurface.wellColor(), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          if (isAudio) Icons.RoundedFilled.Audiotrack else Icons.RoundedFilled.PlayArrow,
          null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(26.dp),
        )
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          if (isAudio) "Song title" else "Video title",
          style = MaterialTheme.typography.titleMedium,
          fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
        )
        Text(
          stringResource(action.labelRes(null)),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 2,
        )
      }
      Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
      ) {
        Text(
          if (isAudio) "3:45" else "12:30",
          style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
          fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
          color = MaterialTheme.colorScheme.primary,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
      }
    }
    // Zone edge: a clear line + soft shade at the swipe-zone boundary.
    if (zonePercent > 0) {
      Box(
        Modifier
          .align(if (right) AbsoluteAlignment.CenterLeft else AbsoluteAlignment.CenterRight)
          .fillMaxWidth(zonePercent / 100f)
          .height(88.dp)
          .background(zoneColor),
      )
    }
  }
}
