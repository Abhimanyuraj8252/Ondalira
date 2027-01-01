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
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.ConfirmDialog
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LiquidButton
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LiquidToggle
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.drawShapeTint
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.liquidGlassEffects
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.rememberLiquidGlassSettings
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.liquidGlassPreferences
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
object LiquidGlassPreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val preferences = koinInject<AppearancePreferences>()
    val backstack = LocalBackStack.current
    val playerPanel = LocalPlayerSettingsPanel.current
    val supported = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val enabled by preferences.liquidGlassEnabled.collectAsState()
    val glassMode by preferences.liquidGlassMode.collectAsState()
    val glassInHdr by preferences.liquidGlassInHdr.collectAsState()
    val glassInVideoPlayer by preferences.liquidGlassInVideoPlayer.collectAsState()
    val glassInAudioPlayer by preferences.liquidGlassInAudioPlayer.collectAsState()
    var showHdrWarning by rememberSaveable { mutableStateOf(false) }

    if (showHdrWarning) {
      ConfirmDialog(
        title = stringResource(R.string.pref_liquid_glass_in_hdr_warning_title),
        subtitle = stringResource(R.string.pref_liquid_glass_in_hdr_warning_message),
        confirmText = stringResource(R.string.pref_liquid_glass_in_hdr_warning_confirm),
        onConfirm = {
          showHdrWarning = false
          preferences.liquidGlassInHdr.set(true)
        },
        onCancel = { showHdrWarning = false },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_category_liquid_glass),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (listState, highlight) =
          rememberSettingsSearchList(LiquidGlassPreferencesScreen, MaterialTheme.colorScheme.primary)
        BoxWithConstraints(
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          val compactPreview = maxHeight < 420.dp
          Column(Modifier.fillMaxSize()) {
            if (!LocalPlayerSettingsPanel.current) {
              LiquidGlassComparisonHeader(
                enabled = enabled && glassMode != io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid && supported,
                supported = supported,
                onSelectOptical = {
                  if (supported) {
                    preferences.liquidGlassEnabled.set(true)
                    if (glassMode == io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid) {
                      preferences.liquidGlassMode.set(io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Auto)
                    }
                  }
                },
                onSelectSolid = {
                  preferences.liquidGlassEnabled.set(false)
                },
              )
            }
            LazyColumn(
              state = listState,
              modifier = Modifier.weight(1f).fillMaxWidth().then(highlight),
              contentPadding = settingsContentPadding(PaddingValues(bottom = 28.dp)),
            ) {
              item {
                Row(
                  modifier =
                    Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  androidx.compose.material3.Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape =
                      androidx.compose.foundation.shape
                        .RoundedCornerShape(50.dp),
                  ) {
                    Text(
                      text = stringResource(R.string.pref_experimental_badge),
                      style = MaterialTheme.typography.labelSmall,
                      color = MaterialTheme.colorScheme.onTertiaryContainer,
                      modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                  }
                  Text(
                    text = stringResource(R.string.pref_liquid_glass_experimental_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                  )
                }
              }
              if (!playerPanel) {
                item {
                  val lowEnd = rememberLowEndDevice()
                  val currentMode =
                    if (!enabled || !supported) {
                      io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid
                    } else {
                      glassMode
                    }
                  PreferenceSectionHeader(title = "Glass Mode")
                  PreferenceCard {
                    Column(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                      verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                      Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                      ) {
                        io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.entries.forEach { mode ->
                          val isSelected = currentMode == mode
                          val isEnabled = supported || mode == io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid
                          Surface(
                            onClick = {
                              if (isEnabled) {
                                preferences.liquidGlassMode.set(mode)
                                when (mode) {
                                  io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Solid -> {
                                    preferences.liquidGlassEnabled.set(false)
                                  }
                                  io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Balanced -> {
                                    preferences.liquidGlassEnabled.set(true)
                                    preferences.liquidGlassBlur.set(0.72f)
                                    preferences.liquidGlassOpacity.set(0.86f)
                                    preferences.liquidGlassRefractionHeight.set(0.45f)
                                    preferences.liquidGlassRefractionAmount.set(0.45f)
                                    preferences.liquidGlassDepthEffect.set(false)
                                    preferences.liquidGlassVibrancy.set(true)
                                  }
                                  io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Full -> {
                                    preferences.liquidGlassEnabled.set(true)
                                    preferences.liquidGlassBlur.set(1f)
                                    preferences.liquidGlassOpacity.set(0.95f)
                                    preferences.liquidGlassRefractionHeight.set(1f)
                                    preferences.liquidGlassRefractionAmount.set(1f)
                                    preferences.liquidGlassDepthEffect.set(true)
                                    preferences.liquidGlassVibrancy.set(true)
                                  }
                                  io.github.abhimanyuraj8252.ondalira.preferences.LiquidGlassMode.Auto -> {
                                    preferences.liquidGlassEnabled.set(true)
                                    if (lowEnd) {
                                      preferences.liquidGlassBlur.set(0.55f)
                                      preferences.liquidGlassOpacity.set(0.90f)
                                      preferences.liquidGlassRefractionHeight.set(0f)
                                      preferences.liquidGlassRefractionAmount.set(0f)
                                      preferences.liquidGlassDepthEffect.set(false)
                                    } else {
                                      preferences.resetLiquidGlassOptions()
                                    }
                                  }
                                }
                              }
                            },
                            enabled = isEnabled,
                            modifier = Modifier.weight(1f),
                            shape = androidx.compose.foundation.shape.CircleShape,
                            color =
                              if (isSelected) {
                                MaterialTheme.colorScheme.primary
                              } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                              },
                            contentColor =
                              if (isSelected) {
                                MaterialTheme.colorScheme.onPrimary
                              } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                              },
                          ) {
                            Box(
                              modifier = Modifier.padding(vertical = 9.dp, horizontal = 4.dp),
                              contentAlignment = Alignment.Center,
                            ) {
                              Text(
                                text = stringResource(mode.titleRes),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                softWrap = false,
                              )
                            }
                          }
                        }
                      }
                      Text(
                        text = stringResource(R.string.pref_liquid_glass_mode_auto_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                      if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && supported) {
                        Text(
                          "Refraction lens requires Android 13+; soft frosted glass fallback stays active.",
                          style = MaterialTheme.typography.bodySmall,
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      }
                    }
                  }
                }
                item {
                  PreferenceSectionHeader(title = stringResource(R.string.pref_section_general))
                }
                item {
                  PreferenceCard {
                    SwitchPreference(
                      value = enabled && supported,
                      onValueChange = preferences.liquidGlassEnabled::set,
                      title = { Text(stringResource(R.string.pref_appearance_liquid_glass_title)) },
                      summary = {
                        Text(
                          text =
                            stringResource(
                              if (supported) {
                                R.string.pref_appearance_liquid_glass_summary
                              } else {
                                R.string.pref_appearance_liquid_glass_summary_unavailable
                              },
                            ),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      enabled = supported,
                      modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_liquid_glass_title),
                    )
                    PreferenceDivider()
                    SwitchPreference(
                      value = glassInHdr && enabled && supported,
                      onValueChange = { checked ->
                        if (checked) showHdrWarning = true else preferences.liquidGlassInHdr.set(false)
                      },
                      title = { Text(stringResource(R.string.pref_liquid_glass_in_hdr_title)) },
                      summary = {
                        Text(
                          text = stringResource(R.string.pref_liquid_glass_in_hdr_summary),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      enabled = enabled && supported,
                      modifier = Modifier.settingsSearchTarget(R.string.pref_liquid_glass_in_hdr_title),
                    )
                    PreferenceDivider()
                    SwitchPreference(
                      value = glassInVideoPlayer,
                      onValueChange = preferences.liquidGlassInVideoPlayer::set,
                      title = { Text(stringResource(R.string.pref_liquid_glass_in_video_player_title)) },
                      summary = {
                        Text(
                          text = stringResource(R.string.pref_liquid_glass_in_video_player_summary),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      enabled = enabled && supported,
                      modifier = Modifier.settingsSearchTarget(R.string.pref_liquid_glass_in_video_player_title),
                    )
                    PreferenceDivider()
                    SwitchPreference(
                      value = glassInAudioPlayer,
                      onValueChange = preferences.liquidGlassInAudioPlayer::set,
                      title = { Text(stringResource(R.string.pref_liquid_glass_in_audio_player_title)) },
                      summary = {
                        Text(
                          text = stringResource(R.string.pref_liquid_glass_in_audio_player_summary),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      enabled = enabled && supported,
                      modifier = Modifier.settingsSearchTarget(R.string.pref_liquid_glass_in_audio_player_title),
                    )
                  }
                }
              }
              liquidGlassPreferences(preferences, enabled = enabled && supported)
            }
          }
        }
      }
    }
  }
}

@Composable
private fun LiquidGlassComparisonHeader(
  enabled: Boolean,
  supported: Boolean,
  onSelectOptical: () -> Unit,
  onSelectSolid: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    GlassStyleOptionCard(
      title = "Solid (Standard)",
      selected = !enabled,
      optical = false,
      enabled = true,
      onClick = onSelectSolid,
      modifier = Modifier.weight(1f),
    )
    GlassStyleOptionCard(
      title = "Optical (Liquid Glass)",
      selected = enabled,
      optical = true,
      enabled = supported,
      onClick = onSelectOptical,
      modifier = Modifier.weight(1f),
    )
  }
}

@Composable
private fun GlassStyleOptionCard(
  title: String,
  selected: Boolean,
  optical: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val cardShape = RoundedCornerShape(18.dp)
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = cardShape,
    color =
      if (selected) {
        io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.softAccentPillColor(colors.primary)
      } else {
        io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor()
      },
    border =
      BorderStroke(
        width = if (selected) 1.5.dp else 0.85.dp,
        color = if (selected) colors.primary else colors.outlineVariant.copy(alpha = 0.65f),
      ),
    modifier = modifier,
  ) {
    Column(
      modifier = Modifier.padding(10.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = title,
        style = MaterialTheme.typography.labelMedium,
        color = colors.onSurface,
        maxLines = 1,
      )
      Box(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
              if (optical) {
                androidx.compose.ui.graphics.Brush.linearGradient(
                  listOf(
                    androidx.compose.ui.graphics.Color(0xFF92B7D3),
                    androidx.compose.ui.graphics.Color(0xFFD8E8F3),
                    androidx.compose.ui.graphics.Color(0xFF5E82A5),
                  ),
                )
              } else {
                androidx.compose.ui.graphics.Brush.linearGradient(
                  listOf(colors.surfaceContainerHigh, colors.surfaceContainer),
                )
              },
            ),
        contentAlignment = Alignment.BottomCenter,
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(horizontal = 8.dp, vertical = 7.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (optical) {
                  androidx.compose.ui.graphics.Color.White.copy(alpha = 0.4f)
                } else {
                  colors.surfaceContainerLow
                },
              ).padding(horizontal = 8.dp, vertical = 6.dp),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          val iconTint =
            if (optical) androidx.compose.ui.graphics.Color.White else colors.onSurfaceVariant
          Icon(Icons.RoundedFilled.Home, null, Modifier.size(13.dp), tint = iconTint)
          Icon(Icons.RoundedFilled.Audiotrack, null, Modifier.size(13.dp), tint = iconTint.copy(alpha = 0.8f))
          Icon(Icons.RoundedFilled.GridView, null, Modifier.size(13.dp), tint = iconTint.copy(alpha = 0.8f))
          Icon(Icons.RoundedFilled.AccountCircle, null, Modifier.size(13.dp), tint = iconTint.copy(alpha = 0.8f))
        }
      }
    }
  }
}

@Composable
private fun LiquidGlassPreview(
  enabled: Boolean,
  height: Dp = 200.dp,
  compact: Boolean = false,
) {
  val backdrop = rememberLayerBackdrop()
  val lowEnd = rememberLowEndDevice()
  val settings = rememberLiquidGlassSettings()
  val colors = MaterialTheme.colorScheme
  val shape = MaterialTheme.shapes.extraLargeIncreased
  var playing by rememberSaveable { mutableStateOf(false) }
  var repeating by rememberSaveable { mutableStateOf(false) }
  val playLabel = stringResource(R.string.pref_gesture_media_play)
  val repeatLabel = stringResource(R.string.btn_label_repeat_mode)

  Box(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(horizontal = 16.dp, vertical = 8.dp)
        .height(height)
        .clip(shape),
    contentAlignment = Alignment.Center,
  ) {
    Canvas(Modifier.matchParentSize().layerBackdrop(backdrop)) {
      val tileSize = 40.dp.toPx()
      val palette = listOf(colors.primaryContainer, colors.secondaryContainer, colors.tertiaryContainer)
      for (row in 0..(size.height / tileSize).toInt()) {
        for (column in 0..(size.width / tileSize).toInt()) {
          drawRect(
            color = palette[(row + column) % palette.size],
            topLeft = Offset(column * tileSize, row * tileSize),
            size = Size(tileSize, tileSize),
          )
        }
      }
    }
    Column(
      modifier =
        Modifier
          .padding(if (compact) 8.dp else 20.dp)
          .fillMaxWidth()
          .then(
            if (enabled && !lowEnd) {
              Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                  liquidGlassEffects(
                    settings,
                    6.dp.toPx(),
                    12.dp.toPx(),
                    24.dp.toPx(),
                    vibrant = true,
                    refractionEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
                  )
                },
                highlight = { settings.highlight(Highlight.Default) },
                shadow = { Shadow.Default },
                innerShadow = { InnerShadow(radius = 4.dp, alpha = 0.2f) },
                onDrawSurface = { drawShapeTint(shape, settings.surfaceColor(colors.surface.copy(alpha = 0.35f))) },
              )
            } else {
              Modifier
                .background(
                  if (enabled) settings.surfaceColor(colors.surface.copy(alpha = 0.42f)) else colors.surfaceContainerHigh,
                  shape,
                ).then(
                  if (enabled) {
                    Modifier.background(
                      androidx.compose.ui.graphics.Brush.linearGradient(
                        listOf(
                          androidx.compose.ui.graphics.Color.White.copy(alpha = 0.14f),
                          androidx.compose.ui.graphics.Color.Transparent,
                          colors.primary.copy(alpha = 0.08f),
                        ),
                      ),
                      shape,
                    )
                  } else {
                    Modifier
                  },
                )
            },
          ).padding(if (compact) 8.dp else 16.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (!compact) {
        Text(
          text = stringResource(R.string.app_name),
          style = MaterialTheme.typography.titleMedium,
          color = colors.onSurface,
        )
      }
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (enabled && !lowEnd) {
          LiquidButton(
            onClick = { playing = !playing },
            backdrop = backdrop,
            modifier = Modifier.size(48.dp),
            horizontalPadding = 0.dp,
          ) {
            Icon(
              if (playing) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
              contentDescription = playLabel,
              tint = colors.onSurface,
            )
          }
        } else {
          IconButton(onClick = { playing = !playing }, modifier = Modifier.size(48.dp)) {
            Icon(
              if (playing) Icons.RoundedFilled.Pause else Icons.RoundedFilled.PlayArrow,
              contentDescription = playLabel,
              tint = colors.onSurface,
            )
          }
        }
        Row(
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(Icons.RoundedFilled.Repeat, contentDescription = null, tint = colors.onSurface)
          if (enabled && !lowEnd) {
            LiquidToggle(
              selected = { repeating },
              onSelect = { repeating = it },
              backdrop = backdrop,
              modifier =
                Modifier.width(64.dp).height(48.dp).semantics {
                  contentDescription = repeatLabel
                  toggleableState = if (repeating) ToggleableState.On else ToggleableState.Off
                  onClick {
                    repeating = !repeating
                    true
                  }
                },
            )
          } else {
            io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(
              checked = repeating,
              onCheckedChange = { repeating = it },
              modifier = Modifier.width(64.dp).height(48.dp).semantics { contentDescription = repeatLabel },
            )
          }
        }
      }
    }
  }
}
