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
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraHeader
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.PlaybackControlsPlacement
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerButton
import io.github.abhimanyuraj8252.ondalira.preferences.allPlayerButtons
import io.github.abhimanyuraj8252.ondalira.preferences.getPlayerButtonLabel
import io.github.abhimanyuraj8252.ondalira.preferences.preference.Preference
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.presentation.components.ConfirmDialog
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.outsideShadow
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.VideoControlsLayoutPreset
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.AbLoopIcon
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppListPreference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.PlayerButtonChip
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.PlayerLayoutPreview
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalTwoPaneSettings
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyGridState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon as AppSymbolIcon
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class ControlLayoutEditorScreen(
  val region: ControlRegion,
) : Screen {
  @OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val preferences = koinInject<AppearancePreferences>()
    val playerPreferences = koinInject<io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences>()

    val prefToEdit: Preference<String> =
      when (region) {
        ControlRegion.TOP_RIGHT -> preferences.topRightControls
        ControlRegion.BOTTOM_RIGHT -> preferences.bottomRightControls
        ControlRegion.BOTTOM_LEFT -> preferences.bottomLeftControls
        ControlRegion.PORTRAIT_BOTTOM -> preferences.portraitBottomControls
        ControlRegion.PORTRAIT_TOP -> playerPreferences.portraitTopControls
        // One drawer list for both orientations (legacy regions included).
        ControlRegion.DRAWER,
        ControlRegion.LANDSCAPE_DRAWER,
        ControlRegion.PORTRAIT_DRAWER,
        -> preferences.drawerControls
      }
    val selection by prefToEdit.collectAsState()
    val portraitTopState by playerPreferences.portraitTopControls.collectAsState()
    val topRightState by preferences.topRightControls.collectAsState()
    val topLeftState by preferences.topLeftControls.collectAsState()
    val bottomRightState by preferences.bottomRightControls.collectAsState()
    val bottomLeftState by preferences.bottomLeftControls.collectAsState()
    val portraitState by preferences.portraitBottomControls.collectAsState()
    // Resolved exactly like the player (legacy installs derive the upper row), so
    // what the editor shows selected is what portrait renders.
    val (portraitTopButtons, portraitBottomButtons) =
      remember(portraitTopState, portraitState) {
        io.github.abhimanyuraj8252.ondalira.ui.player.controls.PortraitControlLayout.resolve(
          topCsv = portraitTopState.takeIf { playerPreferences.portraitTopControls.isSet() },
          bottomCsv = portraitState,
          parse = preferences::parseButtons,
        )
      }
    val parsedSelection = remember(selection) { preferences.parseButtons(selection, mutableSetOf()) }
    val selectedButtons =
      when (region) {
        ControlRegion.PORTRAIT_TOP -> portraitTopButtons
        ControlRegion.PORTRAIT_BOTTOM -> portraitBottomButtons
        else -> parsedSelection
      }
    val disabledButtons =
      remember(region, topRightState, topLeftState, bottomRightState, bottomLeftState) {
        val otherRegions =
          when (region) {
            ControlRegion.TOP_RIGHT -> listOf(topLeftState, bottomRightState, bottomLeftState)
            ControlRegion.BOTTOM_RIGHT -> listOf(topLeftState, topRightState, bottomLeftState)
            ControlRegion.BOTTOM_LEFT -> listOf(topLeftState, topRightState, bottomRightState)
            // Portrait rows can swap buttons: tapping one that lives in the other
            // row moves it here instead of being disabled.
            ControlRegion.PORTRAIT_BOTTOM, ControlRegion.PORTRAIT_TOP -> emptyList()
            // Drawer options are independent: an option may also live in a
            // button row, so nothing is ever disabled here.
            ControlRegion.DRAWER,
            ControlRegion.LANDSCAPE_DRAWER,
            ControlRegion.PORTRAIT_DRAWER,
            -> emptyList()
          }
        preferences.parseButtons(otherRegions.joinToString(","), mutableSetOf()).toSet()
      }
    val (topRightButtons, bottomRightButtons, bottomLeftButtons) =
      remember(topRightState, bottomRightState, bottomLeftState) {
        val used = mutableSetOf<PlayerButton>()
        listOf(
          preferences.parseButtons(topRightState, used),
          preferences.parseButtons(bottomRightState, used),
          preferences.parseButtons(bottomLeftState, used),
        )
      }
    val portraitButtons = portraitBottomButtons
    val seekbarPreference =
      if (region.isPortrait) preferences.portraitSeekbarPlacement else preferences.landscapeSeekbarPlacement
    val seekbarPlacement by seekbarPreference.collectAsState()
    val preset = VideoControlsLayoutPreset.fromPreferences(seekbarPlacement)
    val seekbarTitle =
      if (region.isPortrait) {
        R.string.ui_portrait_seekbar_position
      } else {
        R.string.ui_landscape_seekbar_position
      }
    val playbackPreference =
      if (region.isPortrait) {
        preferences.portraitPlaybackControlsPlacement
      } else {
        preferences.landscapePlaybackControlsPlacement
      }
    val storedPlaybackPlacement by playbackPreference.collectAsState()
    val playbackControlsPlacement =
      if (!region.isPortrait && storedPlaybackPlacement != PlaybackControlsPlacement.Center) {
        PlaybackControlsPlacement.BelowSeekbar
      } else {
        storedPlaybackPlacement
      }
    val playbackTitle =
      if (region.isPortrait) {
        R.string.pref_layout_portrait_playback_position
      } else {
        R.string.pref_layout_landscape_playback_position
      }
    val withButtonRowLabel = stringResource(R.string.pref_layout_playback_with_buttons)
    var previewPlaylist by rememberSaveable(region) { mutableStateOf(true) }
    var portraitPreviewExpanded by rememberSaveable(region) { mutableStateOf(true) }
    val configuration = LocalConfiguration.current
    val isTablet = configuration.smallestScreenWidthDp >= 600
    val portraitPreviewRatio =
      if (isTablet) {
        (9f / 16f)
      } else {
        minOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtLeast(1).toFloat() /
          maxOf(configuration.screenWidthDp, configuration.screenHeightDp).coerceAtLeast(1)
      }
    val embeddedInPlayer = LocalPlayerSettingsPanel.current
    val title = stringResource(region.titleRes)
    var showResetDialog by rememberSaveable(region) { mutableStateOf(false) }

    fun updateSelectedButtons(change: (List<PlayerButton>) -> List<PlayerButton>) {
      if (region.isDrawer) {
        // Add, remove and reorder freely; order here is the drawer order.
        val current = preferences.parseButtons(prefToEdit.get(), mutableSetOf())
        val value = change(current).distinct().joinToString(",") { it.name }
        if (prefToEdit.get() != value) prefToEdit.set(value)
        return
      }
      if (region.isPortrait) {
        // Materialise both rows on the first portrait edit so the legacy
        // derivation can never move a button the user just placed, and so a
        // button tapped from the other row moves instead of duplicating.
        val layout = io.github.abhimanyuraj8252.ondalira.ui.player.controls.PortraitControlLayout
        val (top, bottom) =
          layout.resolve(
            topCsv = playerPreferences.portraitTopControls.get()
              .takeIf { playerPreferences.portraitTopControls.isSet() },
            bottomCsv = preferences.portraitBottomControls.get(),
            parse = preferences::parseButtons,
          )
        val current = if (region == ControlRegion.PORTRAIT_TOP) top else bottom
        val other = if (region == ControlRegion.PORTRAIT_TOP) bottom else top
        val next = change(current).distinct()
        val nextOther = other.filterNot { it in next }
        val nextTop = if (region == ControlRegion.PORTRAIT_TOP) next else nextOther
        val nextBottom = if (region == ControlRegion.PORTRAIT_TOP) nextOther else next
        playerPreferences.portraitTopControls.set(nextTop.joinToString(",") { it.name })
        preferences.portraitBottomControls.set(nextBottom.joinToString(",") { it.name })
        return
      }
      val current = preferences.parseButtons(prefToEdit.get(), mutableSetOf())
      val next = change(current).distinct().filterNot { it in disabledButtons }
      val value = next.joinToString(",") { it.name }
      if (prefToEdit.get() != value) prefToEdit.set(value)
    }

    if (showResetDialog) {
      ConfirmDialog(
        title = stringResource(R.string.controls_reset_default_title),
        subtitle = stringResource(R.string.controls_reset_default_summary),
        onConfirm = {
          if (region.isDrawer) {
            updateSelectedButtons { preferences.parseButtons(prefToEdit.defaultValue(), mutableSetOf()) }
          } else if (region.isPortrait || region.isDrawer) {
            val layout = io.github.abhimanyuraj8252.ondalira.ui.player.controls.PortraitControlLayout
            updateSelectedButtons {
              if (region == ControlRegion.PORTRAIT_TOP) layout.defaultTop else layout.defaultBottom
            }
          } else {
            updateSelectedButtons { preferences.parseButtons(prefToEdit.defaultValue(), mutableSetOf()) }
          }
          showResetDialog = false
        },
        onCancel = {
          showResetDialog = false
        },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        if (embeddedInPlayer) {
          androidx.compose.foundation.layout.Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.End,
          ) {
            io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton(onClick = { showResetDialog = true }) {
              Text(stringResource(R.string.pref_layout_reset_default))
            }
          }
        } else {
          TopAppBar(
            modifier = androidx.compose.ui.Modifier.ondaliraHeader(),
            title = { Text(text = title) },
            navigationIcon = {
              IconButton(onClick = { backstack.popSafely() }) {
                AppSymbolIcon(
                  Icons.RoundedFilled.ArrowBack,
                  contentDescription =
                    androidx.compose.ui.res
                      .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.back),
                )
              }
            },
            actions = {
              IconButton(onClick = { showResetDialog = true }) {
                AppSymbolIcon(
                  Icons.RoundedFilled.Refresh,
                  contentDescription =
                    androidx.compose.ui.res.stringResource(
                      io.github.abhimanyuraj8252.ondalira.R.string.pref_layout_reset_default,
                    ),
                )
              }
            },
          )
        }
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val gridState = rememberLazyGridState()
        val searchTarget by SettingsSearchNavigation.target.collectAsState()
        LaunchedEffect(searchTarget?.requestId, region) {
          if (searchTarget?.screen == this@ControlLayoutEditorScreen) gridState.scrollToItem(0)
        }
        val reorderableState =
          rememberReorderableLazyGridState(gridState) { from, to ->
            val fromKey = from.key as? PlayerButton
            val toKey = to.key as? PlayerButton

            updateSelectedButtons { current ->
              val fromIndex = current.indexOf(fromKey)
              val toIndex = current.indexOf(toKey)
              if (fromIndex in current.indices && toIndex in current.indices && fromIndex != toIndex) {
                current.toMutableList().apply {
                  add(toIndex, removeAt(fromIndex))
                }
              } else {
                current
              }
            }
          }

        val previewContent: @Composable (Modifier, Boolean) -> Unit = { modifier, collapsible ->
          if (region.isDrawer) {
            DrawerLayoutPreview(
              buttons = selectedButtons,
              // The same list in both orientations; the preview simply
              // follows the orientation the editor is currently in.
              portrait =
                configuration.orientation ==
                  android.content.res.Configuration.ORIENTATION_PORTRAIT,
              modifier = modifier,
              expanded = !collapsible || portraitPreviewExpanded,
              onExpandedChange =
                if (collapsible) ({ portraitPreviewExpanded = !portraitPreviewExpanded }) else null,
            )
          } else PlayerLayoutPreview(
            region = region,
            topRightButtons = topRightButtons,
            bottomRightButtons = bottomRightButtons,
            bottomLeftButtons = bottomLeftButtons,
            portraitBottomButtons = portraitButtons,
            portraitTopButtons = portraitTopButtons,
            preset = preset,
            playlist = previewPlaylist,
            onPlaylistChange = { previewPlaylist = it },
            modifier = modifier,
            expanded = !collapsible || portraitPreviewExpanded,
            onExpandedChange = if (collapsible) ({ portraitPreviewExpanded = !portraitPreviewExpanded }) else null,
          )
        }
        val editorContent: @Composable (
          Modifier,
          androidx.compose.ui.unit.Dp?,
        ) -> Unit = { gridModifier, portraitPreviewHeight ->
          LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 72.dp),
            contentPadding =
              androidx.compose.foundation.layout
                .PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = gridModifier,
          ) {
            if (portraitPreviewHeight != null) {
              item(key = "portrait-preview", span = { GridItemSpan(maxLineSpan) }) {
                previewContent(Modifier.fillMaxWidth().height(portraitPreviewHeight).padding(bottom = 8.dp), true)
              }
            }
            if (!region.isDrawer) item(key = "layout-preset", span = { GridItemSpan(maxLineSpan) }) {
              androidx.compose.material3.Surface(
                shape = MaterialTheme.shapes.large,
                color = OndaliraSurface.insetColor(),
              ) {
                AppListPreference(
                  modifier = Modifier.settingsSearchTarget(seekbarTitle),
                  value = preset,
                  onValueChange = { seekbarPreference.set(it.seekbarPlacement) },
                  values = VideoControlsLayoutPreset.entries,
                  valueToText = { AnnotatedString(stringResource(it.titleRes)) },
                  title = { Text(stringResource(R.string.player_layout_preset_title)) },
                  summary = { Text(stringResource(preset.titleRes)) },
                )
              }
            }
            if (!region.isDrawer) item(key = "playback-placement", span = { GridItemSpan(maxLineSpan) }) {
              androidx.compose.material3.Surface(
                shape = MaterialTheme.shapes.large,
                color = OndaliraSurface.insetColor(),
              ) {
                AppListPreference(
                  modifier = Modifier.settingsSearchTarget(playbackTitle),
                  value = playbackControlsPlacement,
                  onValueChange = { playbackPreference.set(it) },
                  values =
                    if (region.isPortrait) {
                      PlaybackControlsPlacement.entries
                    } else {
                      listOf(
                        PlaybackControlsPlacement.BelowSeekbar,
                        PlaybackControlsPlacement.Center,
                      )
                    },
                  valueToText = {
                    AnnotatedString(
                      if (!region.isPortrait && it != PlaybackControlsPlacement.Center) {
                        withButtonRowLabel
                      } else {
                        stringResource(it.titleRes)
                      },
                    )
                  },
                  title = { Text(stringResource(playbackTitle)) },
                  summary = {
                    Text(
                      if (!region.isPortrait &&
                        playbackControlsPlacement != PlaybackControlsPlacement.Center
                      ) {
                        withButtonRowLabel
                      } else {
                        stringResource(playbackControlsPlacement.titleRes)
                      },
                    )
                  },
                )
              }
            }
            // --- 1. Header & Active Selected Zone ---
            item(span = { GridItemSpan(maxLineSpan) }) {
              androidx.compose.material3.Text(
                text =
                  androidx.compose.ui.res.stringResource(
                    io.github.abhimanyuraj8252.ondalira.R.string.ui_long_press_to_reorder_items_tap_the_icon_to_remove_them,
                  ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp, start = 4.dp),
              )
            }

            // --- 2. Selected Controls (Reorderable) ---
            if (selectedButtons.isEmpty()) {
              item(span = { GridItemSpan(maxLineSpan) }) {
                androidx.compose.material3.Surface(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .height(120.dp),
                  shape =
                    androidx.compose.foundation.shape
                      .RoundedCornerShape(24.dp),
                  color = MaterialTheme.colorScheme.surfaceContainerLowest,
                  border =
                    BorderStroke(
                      1.dp,
                      MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                  androidx.compose.foundation.layout.Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                  ) {
                    AppSymbolIcon(
                      imageVector = Icons.RoundedFilled.AddCircle,
                      contentDescription = null,
                      modifier =
                        Modifier
                          .size(32.dp)
                          .padding(bottom = 8.dp),
                      tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f),
                    )
                    androidx.compose.material3.Text(
                      text =
                        androidx.compose.ui.res.stringResource(
                          io.github.abhimanyuraj8252.ondalira.R.string.ui_drop_zone_is_empty,
                        ),
                      style = MaterialTheme.typography.bodyMedium,
                      fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.material3.Text(
                      text =
                        androidx.compose.ui.res.stringResource(
                          io.github.abhimanyuraj8252.ondalira.R.string.ui_tap_buttons_from_the_available_palette_below,
                        ),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                  }
                }
              }
            } else {
              items(
                count = selectedButtons.size,
                key = { selectedButtons[it] },
                span = { index ->
                  val button = selectedButtons[index]
                  if (button == PlayerButton.CURRENT_CHAPTER || button == PlayerButton.VIDEO_TITLE) {
                    GridItemSpan(maxLineSpan)
                  } else {
                    GridItemSpan(1)
                  }
                },
              ) { index ->
                val button = selectedButtons[index]
                ReorderableItem(reorderableState, key = button) { isDragging ->
                  val elevation by animateFloatAsState(
                    targetValue = if (isDragging) 8f else 0f,
                    label = "drag_elevation",
                  )

                  // Wrap in Box to control alignment/filling within the grid cell
                  androidx.compose.material3.Surface(
                    modifier =
                      Modifier
                        .draggableHandle()
                        .then(
                          if (button == PlayerButton.CURRENT_CHAPTER || button == PlayerButton.VIDEO_TITLE) {
                            Modifier.wrapContentWidth(Alignment.Start)
                          } else {
                            Modifier
                          },
                        ).outsideShadow(
                          androidx.compose.foundation.shape
                            .RoundedCornerShape(24.dp),
                          radius = elevation.dp,
                        ),
                    shape =
                      androidx.compose.foundation.shape
                        .RoundedCornerShape(24.dp),
                    // Match chip border radius
                    color = Color.Transparent,
                  ) {
                    PlayerButtonChip(
                      button = button,
                      enabled = true,
                      onClick = { updateSelectedButtons { it - button } },
                      badgeIcon = Icons.RoundedFilled.RemoveCircle,
                      badgeColor = MaterialTheme.colorScheme.error,
                    )
                  }
                }
              }
            }

            // --- 3. SPaceing ---
            item(span = { GridItemSpan(maxLineSpan) }) {
              Spacer(modifier = Modifier.height(16.dp))
            }

            // --- 4. Available Controls  ---
            item(span = { GridItemSpan(maxLineSpan) }) {
              androidx.compose.material3.Card(
                modifier = Modifier.fillMaxWidth(),
                shape =
                  androidx.compose.foundation.shape
                    .RoundedCornerShape(24.dp),
                colors =
                  androidx.compose.material3.CardDefaults.cardColors(
                    containerColor = OndaliraSurface.cardColor(),
                  ),
              ) {
                FlowRow(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .padding(16.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  val availableButtons = allPlayerButtons.filter { it !in selectedButtons }
                  availableButtons.forEach { button ->
                    val isEnabled = button !in disabledButtons
                    PlayerButtonChip(
                      button = button,
                      enabled = isEnabled,
                      onClick = { updateSelectedButtons { it + button } },
                      badgeIcon = Icons.RoundedFilled.AddCircle,
                      badgeColor =
                        if (isEnabled) {
                          MaterialTheme.colorScheme.primary
                        } else {
                          MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        },
                    )
                  }

                  if (availableButtons.isEmpty()) {
                    androidx.compose.foundation.layout.Box(
                      modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                      contentAlignment = Alignment.Center,
                    ) {
                      androidx.compose.material3.Text(
                        text =
                          androidx.compose.ui.res.stringResource(
                            io.github.abhimanyuraj8252.ondalira.R.string.ui_all_available_buttons_are_in_use,
                          ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    }
                  }
                }
              }
            }

            // --- 5. Icons Legend ---
            item(span = { GridItemSpan(maxLineSpan) }) {
              IconsLegend()
              Spacer(Modifier.height(16.dp))
            }
          }
        }
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
          val isTablet = configuration.smallestScreenWidthDp >= 600
          val inTwoPaneSettings = LocalTwoPaneSettings.current
          val sideBySide =
            !isTablet && !inTwoPaneSettings && (maxWidth >= 560.dp || (maxWidth >= 400.dp && maxHeight < 360.dp))
          val maxPreviewHeight = if (isTablet) 340.dp else 260.dp
          val previewHeight = (maxHeight * 0.38f).coerceIn(96.dp, maxPreviewHeight).coerceAtMost(maxHeight / 2)
          if (sideBySide) {
            Row(Modifier.fillMaxSize()) {
              previewContent(
                Modifier.weight(0.45f).fillMaxHeight().padding(start = 12.dp, top = 8.dp, bottom = 8.dp),
                false,
              )
              editorContent(Modifier.weight(0.55f).fillMaxHeight(), null)
            }
          } else if (region.isPortrait || region.isDrawer) {
            // A phone-shaped scene cannot remain readable in a short, fixed-height thumbnail.
            // On phones, let it scroll; on tablets, keep it at a compact, balanced height.
            // Compact preview: a full phone-ratio scene filled the whole screen
            // ("Too big") and pushed the editor controls out of reach.
            val expandedHeight =
              if (isTablet) {
                340.dp
              } else {
                ((maxWidth - 52.dp).coerceAtLeast(1.dp) / portraitPreviewRatio + 84.dp)
                  .coerceAtMost(360.dp)
              }
            val portraitPreviewHeight =
              if (portraitPreviewExpanded) {
                expandedHeight
              } else {
                84.dp
              }
            editorContent(Modifier.fillMaxSize(), portraitPreviewHeight)
          } else {
            Column(Modifier.fillMaxSize()) {
              previewContent(
                Modifier.fillMaxWidth().height(previewHeight).padding(horizontal = 16.dp, vertical = 4.dp),
                false,
              )
              editorContent(Modifier.weight(1f).fillMaxWidth(), null)
            }
          }
        }
      }
    }
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// UI Components
// ─────────────────────────────────────────────────────────────────────────────

/**
 * Preview of the controls drawer exactly as the player shows it: the edited
 * options as tiles, in the edited order, in the drawer's column count for
 * this orientation. Labels wrap to two lines instead of being cut.
 */
@Composable
private fun DrawerLayoutPreview(
  buttons: List<PlayerButton>,
  portrait: Boolean,
  modifier: Modifier = Modifier,
  expanded: Boolean = true,
  onExpandedChange: (() -> Unit)? = null,
) {
  androidx.compose.material3.Surface(
    modifier = modifier,
    shape = androidx.compose.foundation.shape.RoundedCornerShape(24.dp),
    color = OndaliraSurface.insetColor(),
  ) {
    Column(
      modifier =
        Modifier
          .fillMaxSize()
          .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.pref_layout_drawer_preview_title),
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.weight(1f),
        )
        if (onExpandedChange != null) {
          AppSymbolIcon(
            imageVector =
              if (expanded) Icons.RoundedFilled.ExpandLess else Icons.RoundedFilled.ExpandMore,
            contentDescription = stringResource(R.string.pref_layout_preview),
            tint = MaterialTheme.colorScheme.primary,
            modifier =
              Modifier
                .clickable { onExpandedChange() }
                .padding(6.dp)
                .size(22.dp),
          )
        }
      }
      Text(
        text = stringResource(R.string.pref_layout_controls_drawer_shared_summary),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      if (expanded) {
        val columns = if (portrait) 3 else 4
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .weight(1f)
              .verticalScroll(rememberScrollState())
              .padding(top = 8.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (buttons.isEmpty()) {
            Text(
              text = stringResource(R.string.ui_drop_zone_is_empty),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.padding(vertical = 16.dp),
            )
          }
          buttons.chunked(columns).forEach { rowButtons ->
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              rowButtons.forEach { button ->
                androidx.compose.material3.Surface(
                  modifier = Modifier.weight(1f),
                  shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
                  color = OndaliraSurface.cardColor(),
                ) {
                  Column(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                  ) {
                    AppSymbolIcon(
                      imageVector = button.icon,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                      modifier = Modifier.size(22.dp),
                    )
                    Text(
                      text = getPlayerButtonLabel(button),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onSurface,
                      textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                      maxLines = 2,
                    )
                  }
                }
              }
              repeat(columns - rowButtons.size) {
                Spacer(Modifier.weight(1f))
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun IconsLegend() {
  androidx.compose.material3.Card(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(top = 24.dp, bottom = 8.dp),
    shape =
      androidx.compose.foundation.shape
        .RoundedCornerShape(24.dp),
    colors =
      androidx.compose.material3.CardDefaults.cardColors(
        containerColor = OndaliraSurface.insetColor(),
      ),
  ) {
    androidx.compose.foundation.layout.Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .padding(20.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      // Header
      androidx.compose.foundation.layout.Column {
        Text(
          text =
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_icons_legend),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          text =
            androidx.compose.ui.res
              .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_what_is_each_icon_for),
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      // FlowRow grid of icons
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        // We use allPlayerButtons to avoid showing NONE and defaults like Back/Title which are static
        allPlayerButtons.forEach { button ->
          androidx.compose.foundation.layout.Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.wrapContentWidth(),
          ) {
            if (button == PlayerButton.AB_LOOP) {
              AbLoopIcon(
                modifier = Modifier.size(20.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            } else {
              val modifier =
                if (button == PlayerButton.VERTICAL_FLIP) {
                  Modifier.rotate(90f)
                } else {
                  Modifier
                }

              AppSymbolIcon(
                imageVector = button.icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier =
                  Modifier
                    .size(20.dp)
                    .then(modifier),
              )
            }

            Text(
              text =
                io.github.abhimanyuraj8252.ondalira.preferences
                  .getPlayerButtonLabel(button),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(end = 4.dp),
            )
          }
        }
      }
    }
  }
}
