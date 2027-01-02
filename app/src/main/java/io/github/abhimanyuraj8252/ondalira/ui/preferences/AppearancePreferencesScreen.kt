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
import android.app.Activity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.thumbnail.ThumbnailRepository
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.GesturePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.MultiChoiceSegmentedButton
import io.github.abhimanyuraj8252.ondalira.preferences.PlayerPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailGenerator
import io.github.abhimanyuraj8252.ondalira.preferences.ThumbnailMode
import io.github.abhimanyuraj8252.ondalira.preferences.TreeFlattenDepth
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.ConfirmDialog
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToastType
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.BackAnimationStyle
import io.github.abhimanyuraj8252.ondalira.ui.player.ControlsAnimationStyle
import io.github.abhimanyuraj8252.ondalira.ui.player.VideoOpenAnimation
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.PreferenceAction
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.RestartRequiredDialog
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.ThemePicker
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppFontChoice
import io.github.abhimanyuraj8252.ondalira.ui.theme.CustomThemeDefinition
import io.github.abhimanyuraj8252.ondalira.ui.theme.DarkMode
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalThemeTransitionState
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.resolveDisplayedColorScheme
import io.github.abhimanyuraj8252.ondalira.ui.theme.WALLPAPER_DERIVED_THEME_NAME
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppListPreference as ListPreference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppPreference as Preference
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AppSliderPreference as SliderPreference

@Serializable
object AppearancePreferencesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val preferences = koinInject<AppearancePreferences>()
    val browserPreferences = koinInject<BrowserPreferences>()
    val gesturePreferences = koinInject<GesturePreferences>()
    val playerPreferences = koinInject<PlayerPreferences>()
    val thumbnailRepository = koinInject<ThumbnailRepository>()
    val television =
      io.github.abhimanyuraj8252.ondalira.ui.tv
        .isTelevision()
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val systemDarkTheme = isSystemInDarkTheme()
    val themeTransition = LocalThemeTransitionState.current

    val darkMode by preferences.darkMode.collectAsState()
    val amoledMode by preferences.amoledMode.collectAsState()
    val accentGradientEnabled by preferences.accentGradientEnabled.collectAsState()
    val accentGradientColors by preferences.accentGradientColors.collectAsState()
    val appTheme by preferences.appTheme.collectAsState()
    val customTheme by preferences.customTheme.collectAsState()
    val selectedCustomThemeName by preferences.selectedCustomThemeName.collectAsState()
    val customWallpaperUri by preferences.customWallpaperUri.collectAsState()
    var changingThumbnailGenerator by remember { mutableStateOf(false) }
    var pendingThumbnailMode by remember { mutableStateOf<ThumbnailMode?>(null) }
    var pendingAppUiScale by remember { mutableStateOf<Float?>(null) }
    var isThemeSectionExpanded by rememberSaveable { mutableStateOf(true) }
    val searchTarget by SettingsSearchNavigation.target.collectAsState()
    LaunchedEffect(searchTarget) {
      if (searchTarget?.screen == AppearancePreferencesScreen) isThemeSectionExpanded = true
    }
    var isAppFontSheetOpen by rememberSaveable { mutableStateOf(false) }
    var isTextColorSheetOpen by rememberSaveable { mutableStateOf(false) }
    var isTextStyleSheetOpen by rememberSaveable { mutableStateOf(false) }
    val backgroundType by preferences.backgroundType.collectAsState()
    val storedThumbnailMode by browserPreferences.thumbnailMode.collectAsState()
    val thumbnailGenerator by browserPreferences.thumbnailGenerator.collectAsState()
    val thumbnailFramePosition by browserPreferences.thumbnailFramePosition.collectAsState()
    val dualPaneForTablet by browserPreferences.dualPaneForTablet.collectAsState()
    val treeFlattenDepth by browserPreferences.treeFlattenDepth.collectAsState()
    val thumbnailCacheClearedMessage = stringResource(R.string.pref_thumbnail_cache_cleared)

    val thumbnailMode = storedThumbnailMode
    val customThemes = remember(customTheme) { CustomThemeDefinition.parseCollection(customTheme) }
    val selectedCustomTheme = customThemes.firstOrNull { it.name == selectedCustomThemeName }
    // The wallpaper-derived theme is managed from the wallpaper editor, so it's hidden from the picker.
    val pickerThemes = remember(customThemes) { customThemes.filterNot { it.name == WALLPAPER_DERIVED_THEME_NAME } }
    val selectedThemeLabel =
      if (selectedCustomTheme?.name == WALLPAPER_DERIVED_THEME_NAME) {
        stringResource(R.string.pref_appearance_custom_wallpaper_title)
      } else {
        selectedCustomTheme?.name ?: stringResource(appTheme.titleRes)
      }

    // Determine if we're in dark mode for theme preview
    val isDarkMode =
      when (darkMode) {
        DarkMode.Dark -> true
        DarkMode.Gray -> true
        DarkMode.Light -> false
        DarkMode.System -> systemDarkTheme
      }

    // Previews resolve through the live theme's own path, so the dark-mode
    // tiles and theme cards show the colors selecting them will really give
    // (brand accent, gray/AMOLED surfaces, glass panels, gradient accent).
    val glassActive = LocalSoftGlassActive.current
    val accentGradientStops =
      remember(accentGradientEnabled, accentGradientColors) {
        if (accentGradientEnabled) parseAccentGradientColors(accentGradientColors) else emptyList()
      }
    val uiMode = LocalConfiguration.current.uiMode
    val modePreviewSchemes =
      remember(context, appTheme, selectedCustomTheme, amoledMode, glassActive, accentGradientStops, uiMode) {
        fun preview(useDarkTheme: Boolean, grayMode: Boolean) =
          resolveDisplayedColorScheme(
            context = context,
            appTheme = appTheme,
            customTheme = selectedCustomTheme,
            useDarkTheme = useDarkTheme,
            amoledMode = amoledMode,
            grayMode = grayMode,
            glass = glassActive,
            accentGradientStops = accentGradientStops,
          ).first
        Triple(preview(false, false), preview(true, false), preview(true, true))
      }

    if (pendingThumbnailMode != null) {
      ConfirmDialog(
        title = stringResource(R.string.pref_appearance_thumbnail_generation_change_title),
        subtitle = stringResource(R.string.pref_appearance_thumbnail_generation_change_summary),
        onConfirm = {
          val selectedMode = pendingThumbnailMode
          pendingThumbnailMode = null
          if (selectedMode != null) {
            browserPreferences.thumbnailMode.set(selectedMode)
            scope.launch {
              val result =
                withContext(Dispatchers.IO) {
                  runCatching { thumbnailRepository.clearThumbnailCache() }
                }
              result
                .onSuccess {
                  Toast
                    .makeText(
                      context,
                      thumbnailCacheClearedMessage,
                      Toast.LENGTH_SHORT,
                    ).show()
                }.onFailure { error ->
                  Toast
                    .makeText(
                      context,
                      resources.getString(
                        R.string.pref_thumbnail_cache_clear_failed,
                        error.message ?: "Unknown error",
                      ),
                      Toast.LENGTH_LONG,
                    ).show()
                }
            }
          }
        },
        onCancel = { pendingThumbnailMode = null },
      )
    }

    pendingAppUiScale?.let { scale ->
      RestartRequiredDialog(
        title = stringResource(R.string.pref_appearance_ui_scale_restart_title),
        message =
          stringResource(
            R.string.pref_appearance_ui_scale_restart_message,
            (scale * 100).roundToInt(),
          ),
        confirmLabel = stringResource(R.string.pref_appearance_ui_scale_restart_now),
        onDismiss = { pendingAppUiScale = null },
        onConfirm = {
          pendingAppUiScale = null
          preferences.appUiScale.set(scale)
          (context as? Activity)?.recreate()
        },
      )
    }

    if (isAppFontSheetOpen) {
      GoogleFontsSheet(
        preferences = preferences,
        onDismiss = { isAppFontSheetOpen = false },
      )
    }

    if (isTextColorSheetOpen) {
      TextColorSheet(
        preferences = preferences,
        onDismiss = { isTextColorSheetOpen = false },
      )
    }

    if (isTextStyleSheetOpen) {
      TextStyleSheet(
        preferences = preferences,
        onDismiss = { isTextStyleSheetOpen = false },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        SettingsTopAppBar(
          title = stringResource(R.string.pref_appearance_title),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val (settingsListState, settingsHighlight) =
          rememberSettingsSearchList(AppearancePreferencesScreen, MaterialTheme.colorScheme.primary)
        LazyColumn(
          state = settingsListState,
          contentPadding = settingsContentPadding(),
          modifier =
            Modifier
              .fillMaxSize()
              .settingsScaffoldPadding(padding)
              .then(settingsHighlight),
        ) {
          item { PluginContributionHost("appearance.top") }
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.First,
              title = stringResource(id = R.string.pref_appearance_category_theme),
              modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_title),
            )
          }

          item {
            // Leave previews off a painted panel; only the actual preference controls
            // belong to the per-item connected background group.
            Column(modifier = Modifier.fillMaxWidth()) {
              Row(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .settingsSearchTarget(R.string.pref_appearance_category_theme)
                    .clickable { isThemeSectionExpanded = !isThemeSectionExpanded }
                    .padding(
                      horizontal = SettingsLayout.horizontalMargin,
                      vertical = SettingsLayout.rowVerticalPadding,
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
              ) {
                Column(
                  modifier = Modifier.weight(1f),
                  verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                  Text(
                    text = stringResource(id = R.string.pref_appearance_category_theme),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                  )
                  Text(
                    text = "${stringResource(darkMode.titleRes)} · $selectedThemeLabel",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
                Icon(
                  imageVector =
                    if (isThemeSectionExpanded) {
                      Icons.RoundedFilled.ExpandLess
                    } else {
                      Icons.RoundedFilled.ExpandMore
                    },
                  contentDescription = null,
                  modifier = Modifier.size(20.dp),
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }

              AnimatedVisibility(visible = isThemeSectionExpanded) {
                Column {
                  PreferenceDivider()

                  Row(
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    DarkMode.entries.forEach { mode ->
                      val isSelected = darkMode == mode
                      val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
                      val previewScheme =
                        when (mode) {
                          DarkMode.Light -> modePreviewSchemes.first
                          DarkMode.Dark -> modePreviewSchemes.second
                          DarkMode.Gray -> modePreviewSchemes.third
                          DarkMode.System -> modePreviewSchemes.second
                        }
                      val previewBg = previewScheme.background
                      val previewBar = previewScheme.surfaceContainer
                      androidx.compose.material3.Surface(
                        onClick = {
                          if (darkMode != mode && themeTransition?.isAnimating != true) {
                            themeTransition?.startTransition(androidx.compose.ui.geometry.Offset.Zero)
                            scope.launch {
                              delay(50)
                              preferences.darkMode.set(mode)
                            }
                          }
                        },
                        modifier = Modifier.weight(1f),
                        shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        color =
                          if (isSelected) {
                            io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.softAccentPillColor(
                              MaterialTheme.colorScheme.primary,
                              glass,
                            )
                          } else {
                            io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass)
                          },
                        border =
                          androidx.compose.foundation.BorderStroke(
                            width = if (isSelected) 1.5.dp else 0.85.dp,
                            color =
                              if (isSelected) {
                                MaterialTheme.colorScheme.primary
                              } else {
                                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                              },
                          ),
                      ) {
                        androidx.compose.foundation.layout.Column(
                          modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                          horizontalAlignment = Alignment.CenterHorizontally,
                          verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                          androidx.compose.foundation.layout.Box(
                            modifier =
                              Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(8.dp))
                                .background(previewBg),
                          ) {
                            if (mode == DarkMode.System) {
                              androidx.compose.foundation.layout.Box(
                                modifier =
                                  Modifier
                                    .fillMaxWidth(0.5f)
                                    .height(42.dp)
                                    .background(modePreviewSchemes.first.background),
                              )
                            }
                            androidx.compose.foundation.layout.Column(
                              modifier = Modifier.fillMaxSize().padding(6.dp),
                              verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                              androidx.compose.foundation.layout.Box(
                                modifier =
                                  Modifier
                                    .fillMaxWidth(0.65f)
                                    .height(5.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                                    .background(previewBar),
                              )
                              androidx.compose.foundation.layout.Box(
                                modifier =
                                  Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                                    .background(previewBar),
                              )
                              androidx.compose.foundation.layout.Box(
                                modifier =
                                  Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(6.dp)
                                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(3.dp))
                                    .background(previewBar),
                              )
                            }
                          }
                          Text(
                            text = stringResource(mode.titleRes),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                          )
                          androidx.compose.foundation.layout.Box(
                            modifier =
                              Modifier
                                .size(14.dp)
                                .border(
                                  width = if (isSelected) 4.5.dp else 1.5.dp,
                                  color =
                                    if (isSelected) {
                                      MaterialTheme.colorScheme.primary
                                    } else {
                                      MaterialTheme.colorScheme.outline
                                    },
                                  shape = androidx.compose.foundation.shape.CircleShape,
                                ),
                          )
                        }
                      }
                    }
                  }

                  PreferenceDivider()

                  ThemePicker(
                    currentTheme = appTheme,
                    customThemes = pickerThemes,
                    selectedCustomThemeName = selectedCustomThemeName,
                    isDarkMode = isDarkMode,
                    amoledMode = amoledMode,
                    grayMode = darkMode == DarkMode.Gray,
                    accentGradientStops = accentGradientStops,
                    onThemeSelected = { theme, position ->
                      if ((theme != appTheme || selectedCustomThemeName.isNotBlank()) &&
                        themeTransition?.isAnimating != true
                      ) {
                        themeTransition?.startTransition(position)
                        scope.launch {
                          delay(50)
                          preferences.appTheme.set(theme)
                          preferences.selectedCustomThemeName.set("")
                        }
                      }
                    },
                    onAddCustomTheme = { backstack.navigateTo(CustomThemeEditorScreen()) },
                    onCustomThemeSelected = { theme, position ->
                      if (theme.name != selectedCustomThemeName && themeTransition?.isAnimating != true) {
                        themeTransition?.startTransition(position)
                        scope.launch {
                          delay(50)
                          preferences.selectedCustomThemeName.set(theme.name)
                        }
                      }
                    },
                    onEditCustomTheme = { name -> backstack.navigateTo(CustomThemeEditorScreen(name)) },
                    onDeleteCustomTheme = { name ->
                      val remainingThemes = customThemes.filterNot { it.name == name }
                      preferences.customTheme.set(CustomThemeDefinition.serializeCollection(remainingThemes))
                      if (selectedCustomThemeName == name) preferences.selectedCustomThemeName.set("")
                    },
                    modifier = Modifier.padding(vertical = 8.dp),
                  )

                  PreferenceDivider()

                  WallpaperPreferenceCard(
                    modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_custom_wallpaper_title),
                    wallpaperUri = customWallpaperUri,
                    onClick = { backstack.navigateTo(WallpaperEditorScreen()) },
                  )

                  // Liquid Glass lives in Appearance: solid by default, optical
                  // only when the user turns it on here.
                  PreferenceCard {
                    ExpressivePreferenceItem {
                      Preference(
                        title = { Text(stringResource(R.string.pref_appearance_liquid_glass_title)) },
                        summary = {
                          val glassOn by preferences.liquidGlassEnabled.collectAsState()
                          Text(
                            stringResource(
                              if (glassOn) {
                                R.string.pref_appearance_liquid_glass_summary
                              } else {
                                R.string.pref_appearance_liquid_glass_off_summary
                              },
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_liquid_glass_title),
                        onClick = { backstack.navigateTo(LiquidGlassPreferencesScreen) },
                      )
                    }
                    PreferenceDivider()
                    io.github.abhimanyuraj8252.ondalira.ui.preferences.components.AccentGradientPreference(preferences)
                  }

                  PreferenceCard {
                    ExpressivePreferenceItem {
                      Preference(
                        title = { Text(stringResource(R.string.bg_pref_title)) },
                        summary = {
                          Text(
                            stringResource(backgroundType.labelRes),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        modifier = Modifier.settingsSearchTarget(R.string.bg_pref_title),
                        onClick = { backstack.navigateTo(BackgroundAnimationPreferencesScreen) },
                      )
                    }

                    PreferenceDivider()

                    DevicePreference(R.string.pref_app_icon_title) {
                      ExpressivePreferenceItem {
                        Preference(
                          modifier = Modifier.settingsSearchTarget(R.string.pref_app_icon_title),
                          title = { Text(stringResource(R.string.pref_app_icon_title)) },
                          summary = {
                            Text(
                              stringResource(R.string.pref_app_icon_summary),
                              color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                          },
                          onClick = { backstack.navigateTo(AppIconPreferencesScreen) },
                        )
                      }

                      PreferenceDivider()
                    }

                    SwitchPreference(
                      modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_amoled_mode_title),
                      value = amoledMode,
                      onValueChange = { newValue ->
                        if (themeTransition?.isAnimating != true) {
                          themeTransition?.startTransition(
                            androidx.compose.ui.geometry.Offset.Zero,
                          )
                          scope.launch {
                            delay(50)
                            preferences.amoledMode.set(newValue)
                          }
                        }
                      },
                      title = {
                        Text(
                          text = stringResource(id = R.string.pref_appearance_amoled_mode_title),
                        )
                      },
                      summary = {
                        Text(
                          text =
                            stringResource(
                              id = R.string.pref_appearance_amoled_mode_summary,
                            ),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                      enabled = darkMode != DarkMode.Light && darkMode != DarkMode.Gray,
                    )

                    PreferenceDivider()

                    val enableBounceAnimation by preferences.enableBounceAnimation.collectAsState()
                    SwitchPreference(
                      modifier =
                        Modifier.settingsSearchTarget(
                          R.string.pref_appearance_enable_bounce_animation_title,
                        ),
                      value = enableBounceAnimation,
                      onValueChange = preferences.enableBounceAnimation::set,
                      title = {
                        Text(
                          text = stringResource(id = R.string.pref_appearance_enable_bounce_animation_title),
                        )
                      },
                      summary = {
                        Text(
                          text =
                            stringResource(
                              id = R.string.pref_appearance_enable_bounce_animation_summary,
                            ),
                          color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                      },
                    )

                    PreferenceDivider()

                    val appFontChoice by preferences.appFontChoice.collectAsState()
                    val googleFontFamily by preferences.googleFontFamily.collectAsState()
                    val activeFontName =
                      if (appFontChoice == AppFontChoice.Downloaded &&
                        googleFontFamily.isNotBlank()
                      ) {
                        googleFontFamily
                      } else {
                        stringResource(appFontChoice.titleRes)
                      }
                    ExpressivePreferenceItem {
                      Preference(
                        modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_app_font_title),
                        title = { Text(stringResource(R.string.pref_appearance_app_font_title)) },
                        summary = {
                          Text(
                            text = stringResource(R.string.pref_appearance_app_font_summary, activeFontName),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        onClick = { isAppFontSheetOpen = true },
                        action = PreferenceAction.Dialog,
                      )
                    }

                    PreferenceDivider()

                    val appTextColor by preferences.appTextColor.collectAsState()
                    val appTextGradientEnabled by
                      preferences.appTextGradientEnabled.collectAsState()
                    val appTextGradientColors by
                      preferences.appTextGradientColors.collectAsState()
                    ExpressivePreferenceItem {
                      Preference(
                        modifier =
                          Modifier.settingsSearchTarget(
                            R.string.pref_appearance_text_color_title,
                          ),
                        icon = {
                          Box(
                            modifier =
                              Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .then(
                                  if (appTextGradientEnabled) {
                                    Modifier.background(
                                      androidx.compose.ui.graphics.Brush.horizontalGradient(
                                        io.github.abhimanyuraj8252.ondalira.ui.theme
                                          .parseAccentGradientColors(appTextGradientColors)
                                          .ifEmpty {
                                            listOf(Color(0xFF54E1E9), Color(0xFF7C4DFF))
                                          },
                                      ),
                                    )
                                  } else {
                                    Modifier.background(
                                      if (appTextColor != 0) {
                                        Color(appTextColor)
                                      } else {
                                        MaterialTheme.colorScheme.onSurface
                                      },
                                    )
                                  },
                                ).border(
                                  1.dp,
                                  MaterialTheme.colorScheme.outlineVariant,
                                  CircleShape,
                                ),
                          )
                        },
                        title = {
                          Text(stringResource(R.string.pref_appearance_text_color_title))
                        },
                        summary = {
                          Text(
                            text =
                              stringResource(
                                if (appTextGradientEnabled) {
                                  R.string.pref_appearance_text_color_summary_gradient
                                } else if (appTextColor != 0) {
                                  R.string.pref_appearance_text_color_summary_custom
                                } else {
                                  R.string.pref_appearance_text_color_summary_default
                                },
                              ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        onClick = { isTextColorSheetOpen = true },
                        action = PreferenceAction.Dialog,
                      )
                    }

                    PreferenceDivider()

                    val appTextWeight by preferences.appTextWeight.collectAsState()
                    val appLetterSpacing by preferences.appLetterSpacing.collectAsState()
                    ExpressivePreferenceItem {
                      Preference(
                        modifier =
                          Modifier.settingsSearchTarget(
                            R.string.pref_appearance_text_style_title,
                          ),
                        title = {
                          Text(stringResource(R.string.pref_appearance_text_style_title))
                        },
                        summary = {
                          Text(
                            text =
                              stringResource(
                                R.string.pref_appearance_text_style_summary,
                                stringResource(appTextWeight.titleRes),
                                stringResource(appLetterSpacing.titleRes),
                              ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        onClick = { isTextStyleSheetOpen = true },
                        action = PreferenceAction.Dialog,
                      )
                    }

                    PreferenceDivider()

                    val appUiScale by preferences.appUiScale.collectAsState()
                    ExpressivePreferenceItem {
                      SliderPreference(
                        modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_ui_scale_title),
                        value = pendingAppUiScale ?: appUiScale,
                        onValueChange = { pendingAppUiScale = it },
                        title = {
                          Text(stringResource(R.string.pref_appearance_ui_scale_title))
                        },
                        valueRange = 0.5f..1.5f,
                        valueSteps = 19,
                        summary = {
                          Text(
                            stringResource(
                              R.string.pref_appearance_ui_scale_summary,
                              ((pendingAppUiScale ?: appUiScale) * 100).roundToInt(),
                            ),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                          )
                        },
                        onSliderValueChange = { pendingAppUiScale = it },
                        sliderValue = pendingAppUiScale ?: appUiScale,
                        defaultValue = preferences.appUiScale.defaultValue(),
                      )
                    }
                  }
                }
              }
            }
          }

          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = stringResource(id = R.string.pref_appearance_category_file_browser),
            )
          }

          item {
            ExpressivePreferenceGroup {
              // Scoped storage (the Play Store build) never deletes folders, so it has no folder-delete mode.
              val showDeleteFolderMode = !io.github.abhimanyuraj8252.ondalira.BuildConfig.SCOPED_STORAGE_ONLY
              val itemCount = if (showDeleteFolderMode) 6 else 5
              val showUnplayedOldVideoLabel by preferences.showUnplayedOldVideoLabel.collectAsState()
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_show_unplayed_old_video_label_title),
                value = showUnplayedOldVideoLabel,
                onValueChange = { preferences.showUnplayedOldVideoLabel.set(it) },
                title = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_appearance_show_unplayed_old_video_label_title,
                      ),
                  )
                },
                summary = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_appearance_show_unplayed_old_video_label_summary,
                      ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                groupIndex = 0,
                groupSize = itemCount,
              )

              val unplayedOldVideoDays by preferences.unplayedOldVideoDays.collectAsState()
              ExpressivePreferenceTile(index = 1, itemCount = itemCount) {
                SliderPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_unplayed_old_video_days_title),
                  value = unplayedOldVideoDays.toFloat(),
                  onValueChange = { preferences.unplayedOldVideoDays.set(it.roundToInt()) },
                  title = {
                    Text(
                      text = stringResource(id = R.string.pref_appearance_unplayed_old_video_days_title),
                    )
                  },
                  valueRange = 0f..30f,
                  valueSteps = 29,
                  summary = {
                    Text(
                      text =
                        if (unplayedOldVideoDays == 0) {
                          "Unlimited — NEW stays until the watched threshold is reached"
                        } else {
                          stringResource(
                            id = R.string.pref_appearance_unplayed_old_video_days_summary,
                            unplayedOldVideoDays,
                          )
                        },
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  onSliderValueChange = { preferences.unplayedOldVideoDays.set(it.roundToInt()) },
                  sliderValue = unplayedOldVideoDays.toFloat(),
                  defaultValue = preferences.unplayedOldVideoDays.defaultValue().toFloat(),
                  enabled = showUnplayedOldVideoLabel,
                )
              }

              val autoScrollToLastPlayed by browserPreferences.autoScrollToLastPlayed.collectAsState()
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_auto_scroll_title),
                value = autoScrollToLastPlayed,
                onValueChange = { browserPreferences.autoScrollToLastPlayed.set(it) },
                title = {
                  Text(text = stringResource(R.string.pref_appearance_auto_scroll_title))
                },
                summary = {
                  Text(
                    text = stringResource(R.string.pref_appearance_auto_scroll_summary),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                groupIndex = 2,
                groupSize = itemCount,
              )

              ExpressivePreferenceTile(index = 3, itemCount = itemCount) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_tree_flatten_depth_title),
                  value = treeFlattenDepth,
                  onValueChange = browserPreferences.treeFlattenDepth::set,
                  values = TreeFlattenDepth.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_tree_flatten_depth_title)) },
                  summary = {
                    Text(
                      stringResource(
                        R.string.pref_tree_flatten_depth_summary,
                        treeFlattenDepth.displayName,
                      ),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                )
              }

              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.ui_dual_pane_view),
                value = dualPaneForTablet,
                onValueChange = { browserPreferences.dualPaneForTablet.set(it) },
                title = {
                  Text(
                    text =
                      androidx.compose.ui.res.stringResource(
                        io.github.abhimanyuraj8252.ondalira.R.string.ui_dual_pane_view,
                      ),
                  )
                },
                summary = {
                  Text(
                    text =
                      androidx.compose.ui.res.stringResource(
                        io.github.abhimanyuraj8252.ondalira.R.string.ui_enable_dual_pane_layout_on_tablets_in_folder_view,
                      ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                groupIndex = 4,
                groupSize = itemCount,
              )

              if (showDeleteFolderMode) {
                val deleteFolderAllContents by browserPreferences.deleteFolderAllContents.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.ui_delete_folder_all_contents),
                  value = deleteFolderAllContents,
                  onValueChange = { browserPreferences.deleteFolderAllContents.set(it) },
                  title = {
                    Text(
                      androidx.compose.ui.res.stringResource(
                        io.github.abhimanyuraj8252.ondalira.R.string.ui_delete_folder_all_contents,
                      ),
                    )
                  },
                  summary = {
                    Text(
                      text =
                        if (deleteFolderAllContents) {
                          "Deletes entire folder (all files)"
                        } else {
                          "Only media files (audio/video) are deleted"
                        },
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 5,
                  groupSize = itemCount,
                )
              }
            }
          }

          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = stringResource(id = R.string.pref_appearance_category_thumbnails),
            )
          }

          item {
            ExpressivePreferenceGroup {
              val showFramePosition =
                thumbnailGenerator != ThumbnailGenerator.MediaStore && thumbnailMode == ThumbnailMode.FrameAtPosition
              val itemCount = if (showFramePosition) 6 else 5
              val showVideoThumbnails by browserPreferences.showVideoThumbnails.collectAsState()
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_show_video_thumbnails_title),
                value = showVideoThumbnails,
                onValueChange = { browserPreferences.showVideoThumbnails.set(it) },
                title = {
                  Text(
                    text = stringResource(id = R.string.pref_appearance_show_video_thumbnails_title),
                  )
                },
                summary = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_appearance_show_video_thumbnails_summary,
                      ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                groupIndex = 0,
                groupSize = itemCount,
              )

              ExpressivePreferenceTile(index = 1, itemCount = itemCount) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_thumbnail_generator_title),
                  value = thumbnailGenerator,
                  onValueChange = { selected ->
                    if (!changingThumbnailGenerator && selected != thumbnailGenerator) {
                      changingThumbnailGenerator = true
                      val progressToast =
                        Toast.loading(
                          context,
                          resources.getString(R.string.toast_updating_thumbnail_generator),
                        )
                      scope.launch {
                        try {
                          thumbnailRepository.setThumbnailGenerator(selected)
                          io.github.abhimanyuraj8252.ondalira.ui.player.MediaPlayerWidget
                            .clearArtworkCache()
                          io.github.abhimanyuraj8252.ondalira.ui.player.MediaPlayerWidget
                            .requestUpdate(context)
                          progressToast.update(thumbnailCacheClearedMessage, AppToastType.Success)
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                          progressToast.cancel()
                          throw cancelled
                        } catch (error: Exception) {
                          progressToast.update(
                            resources.getString(
                              R.string.pref_thumbnail_cache_clear_failed,
                              error.message ?: "Unknown error",
                            ),
                            AppToastType.Error,
                          )
                        } finally {
                          changingThumbnailGenerator = false
                        }
                      }
                    }
                  },
                  values = ThumbnailGenerator.entries,
                  valueToText = {
                    AnnotatedString(
                      resources.getString(
                        when (it) {
                          ThumbnailGenerator.Auto -> R.string.pref_thumbnail_generator_auto
                          ThumbnailGenerator.Native -> R.string.pref_thumbnail_generator_native
                          ThumbnailGenerator.MediaStore -> R.string.pref_thumbnail_generator_mediastore
                        },
                      ),
                    )
                  },
                  title = { Text(stringResource(R.string.pref_appearance_thumbnail_generator_title)) },
                  summary = {
                    Text(
                      text =
                        stringResource(
                          when (thumbnailGenerator) {
                            ThumbnailGenerator.Auto -> R.string.pref_thumbnail_generator_auto_summary
                            ThumbnailGenerator.Native -> R.string.pref_thumbnail_generator_native_summary
                            ThumbnailGenerator.MediaStore -> R.string.pref_thumbnail_generator_mediastore_summary
                          },
                        ),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  enabled = !changingThumbnailGenerator,
                )
              }

              ExpressivePreferenceTile(index = 2, itemCount = itemCount) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_thumbnail_generation_title),
                  value = thumbnailMode,
                  onValueChange = { newMode ->
                    if (newMode != thumbnailMode) {
                      pendingThumbnailMode = newMode
                    }
                  },
                  values = ThumbnailMode.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = {
                    Text(
                      text = stringResource(id = R.string.pref_appearance_thumbnail_generation_title),
                    )
                  },
                  summary = {
                    Text(
                      text =
                        when (thumbnailMode) {
                          ThumbnailMode.FrameAtPosition ->
                            "${thumbnailMode.displayName} (${thumbnailFramePosition.roundToInt()}%)"
                          else -> thumbnailMode.displayName
                        },
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  enabled = showVideoThumbnails && thumbnailGenerator != ThumbnailGenerator.MediaStore,
                )
              }

              if (showFramePosition) {
                ExpressivePreferenceTile(index = 3, itemCount = itemCount) {
                  SliderPreference(
                    value = thumbnailFramePosition,
                    onValueChange = { browserPreferences.thumbnailFramePosition.set(it) },
                    sliderValue = thumbnailFramePosition,
                    onSliderValueChange = { browserPreferences.thumbnailFramePosition.set(it) },
                    title = {
                      Text(
                        text = stringResource(id = R.string.pref_appearance_thumbnail_position_title),
                      )
                    },
                    valueRange = 0f..100f,
                    valueSteps = 99,
                    summary = {
                      Text(
                        text =
                          stringResource(
                            id = R.string.pref_appearance_thumbnail_position_summary,
                            thumbnailFramePosition.roundToInt(),
                          ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                      )
                    },
                    enabled = showVideoThumbnails,
                    defaultValue = browserPreferences.thumbnailFramePosition.defaultValue(),
                  )
                }
              }

              val tapThumbnailToSelect by gesturePreferences.tapThumbnailToSelect.collectAsState()
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_gesture_tap_thumbnail_to_select_title),
                value = tapThumbnailToSelect,
                onValueChange = { gesturePreferences.tapThumbnailToSelect.set(it) },
                title = {
                  Text(
                    text = stringResource(id = R.string.pref_gesture_tap_thumbnail_to_select_title),
                  )
                },
                summary = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_gesture_tap_thumbnail_to_select_summary,
                      ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                enabled = showVideoThumbnails,
                groupIndex = if (showFramePosition) 4 else 3,
                groupSize = itemCount,
              )

              val showNetworkThumbnails by preferences.showNetworkThumbnails.collectAsState()
              SwitchPreference(
                modifier = Modifier.settingsSearchTarget(R.string.pref_appearance_show_network_thumbnails_title),
                value = showNetworkThumbnails,
                onValueChange = { preferences.showNetworkThumbnails.set(it) },
                title = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_appearance_show_network_thumbnails_title,
                      ),
                  )
                },
                summary = {
                  Text(
                    text =
                      stringResource(
                        id = R.string.pref_appearance_show_network_thumbnails_summary,
                      ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                },
                enabled = showVideoThumbnails,
                groupIndex = itemCount - 1,
                groupSize = itemCount,
              )
            }
          }

          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Middle,
              title = stringResource(R.string.pref_appearance_category_navigation),
            )
          }

          item {
            val showMusicTab by preferences.showMusicTab.collectAsState()
            val showToolsTab by preferences.showToolsTab.collectAsState()
            val showProfileTab by preferences.showProfileTab.collectAsState()
            val showNetworkTab by preferences.showNetworkTab.collectAsState()
            val showJellyfinTab by preferences.showJellyfinTab.collectAsState()
            val savedOrder by preferences.bottomNavigationOrder.collectAsState()
            val names = listOf("HOME", "MUSIC", "TOOLS", "NETWORK", "JELLYFIN", "PROFILE")
            val ordered = (savedOrder.filter { it in names } + names).distinct()
            val tabItems =
              ordered.map { id ->
                when (id) {
                  "HOME" ->
                    // Home must stay visible (switch is a no-op for it) but is freely
                    // reorderable: the first tab in the order is the default/root tab.
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_home_title),
                      stringResource(R.string.pref_nav_home_summary),
                      true,
                      icon = Icons.RoundedFilled.Home,
                    )
                  "MUSIC" ->
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_music_title),
                      stringResource(R.string.pref_nav_music_summary),
                      showMusicTab,
                      titleRes = R.string.pref_nav_music_title,
                      icon = Icons.RoundedFilled.Audiotrack,
                    )
                  "TOOLS" ->
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_tools_title),
                      stringResource(R.string.pref_nav_tools_summary),
                      showToolsTab,
                      titleRes = R.string.pref_nav_tools_title,
                      icon = Icons.RoundedFilled.GridView,
                    )
                  "NETWORK" ->
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_network_title),
                      stringResource(R.string.pref_nav_network_summary),
                      showNetworkTab,
                      titleRes = R.string.pref_nav_network_title,
                      icon = Icons.RoundedFilled.BringYourOwnIp,
                    )
                  "JELLYFIN" ->
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_jellyfin_title),
                      stringResource(R.string.pref_nav_jellyfin_summary),
                      showJellyfinTab,
                      titleRes = R.string.pref_nav_jellyfin_title,
                      iconRes = R.drawable.ic_jellyfin,
                    )
                  else ->
                    ReorderableTabItem(
                      id,
                      stringResource(R.string.pref_nav_profile_title),
                      stringResource(R.string.pref_nav_profile_summary),
                      showProfileTab,
                      titleRes = R.string.pref_nav_profile_title,
                      icon = Icons.RoundedFilled.AccountCircle,
                    )
                }
              }
            Column(modifier = Modifier.fillMaxWidth()) {
              ExpressivePreferenceGroup {
                ReorderableTabPreferences(
                  tabs = tabItems,
                  onEnabledChange = { id, enabled ->
                    when (id) {
                      "MUSIC" -> preferences.showMusicTab.set(enabled)
                      "TOOLS" -> preferences.showToolsTab.set(enabled)
                      "NETWORK" -> preferences.showNetworkTab.set(enabled)
                      "JELLYFIN" -> preferences.showJellyfinTab.set(enabled)
                      "PROFILE" -> preferences.showProfileTab.set(enabled)
                    }
                  },
                  onMove = { id, destination ->
                    val current = ordered.toMutableList()
                    current.remove(id)
                    current.add(destination.coerceIn(0, current.size), id)
                    preferences.bottomNavigationOrder.set(current)
                  },
                )
              }
              ProfileLayoutPreferences(preferences)
            }
          }

          if (!television) {
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = stringResource(R.string.pref_nav_actions_section),
              )
            }

            item {
              ExpressivePreferenceGroup {
                val showQuickPlayFab by preferences.showQuickPlayFab.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_quick_play_fab_title),
                  value = showQuickPlayFab,
                  onValueChange = preferences.showQuickPlayFab::set,
                  title = { Text(text = stringResource(R.string.pref_quick_play_fab_title)) },
                  summary = {
                    Text(
                      text = stringResource(R.string.pref_quick_play_fab_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 0,
                  groupSize = 6,
                )
                val quickPlayFabDirect by preferences.quickPlayFabDirect.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_quick_play_fab_direct_title),
                  value = quickPlayFabDirect,
                  onValueChange = preferences.quickPlayFabDirect::set,
                  enabled = showQuickPlayFab,
                  title = { Text(text = stringResource(R.string.pref_quick_play_fab_direct_title)) },
                  summary = {
                    Text(
                      text = stringResource(R.string.pref_quick_play_fab_direct_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 1,
                  groupSize = 6,
                )
                val navigationBarGlow by preferences.navigationBarGlow.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.navbar_glow_title),
                  value = navigationBarGlow,
                  onValueChange = preferences.navigationBarGlow::set,
                  title = { Text(stringResource(R.string.navbar_glow_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.navbar_glow_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 2,
                  groupSize = 6,
                )
                val legacyNavigationBar by preferences.legacyNavigationBar.collectAsState()
                val progressiveNavigationBlur by preferences.progressiveNavigationBlur.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.legacy_navigation_bar_title),
                  value = legacyNavigationBar,
                  onValueChange = preferences.legacyNavigationBar::set,
                  title = { Text(stringResource(R.string.legacy_navigation_bar_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.legacy_navigation_bar_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 3,
                  groupSize = 6,
                )
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.progressive_navigation_blur_title),
                  value = progressiveNavigationBlur,
                  onValueChange = preferences.progressiveNavigationBlur::set,
                  title = { Text(stringResource(R.string.progressive_navigation_blur_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.progressive_navigation_blur_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 4,
                  groupSize = 6,
                )
                val connectedMiniPlayerNavigation by preferences.connectedMiniPlayerNavigation.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.connected_mini_player_navigation_title),
                  value = connectedMiniPlayerNavigation,
                  onValueChange = preferences.connectedMiniPlayerNavigation::set,
                  title = { Text(stringResource(R.string.connected_mini_player_navigation_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.connected_mini_player_navigation_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 5,
                  groupSize = 6,
                )
              }
            }
          } else {
            // Same item count as the phone block above, so later search anchors still line up.
            item {
              PreferenceSectionHeader(
                position = PreferenceSectionPosition.Middle,
                title = stringResource(R.string.pref_nav_actions_section),
              )
            }

            item {
              ExpressivePreferenceGroup {
                val confirmBackToExit by gesturePreferences.confirmBackToExit.collectAsState()
                SwitchPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_tv_double_back_exit_title),
                  value = confirmBackToExit,
                  onValueChange = gesturePreferences.confirmBackToExit::set,
                  title = { Text(stringResource(R.string.pref_tv_double_back_exit_title)) },
                  summary = {
                    Text(
                      stringResource(R.string.pref_tv_double_back_exit_summary),
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                  groupIndex = 0,
                  groupSize = 1,
                )
              }
            }
          }

          // ── Animations ────────────────────────────────────────
          item {
            PreferenceSectionHeader(
              position = PreferenceSectionPosition.Last,
              title = stringResource(R.string.pref_section_animations),
            )
          }

          item {
            ExpressivePreferenceGroup {
              val controlsAnimStyle by playerPreferences.controlsAnimStyle.collectAsState()
              ExpressivePreferenceTile(index = 0, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_controls_style_title),
                  value = controlsAnimStyle,
                  onValueChange = playerPreferences.controlsAnimStyle::set,
                  values = ControlsAnimationStyle.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_controls_style_title)) },
                  summary = {
                    Text(
                      controlsAnimStyle.displayName,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                )
              }

              val videoOpenAnim by playerPreferences.videoOpenAnimation.collectAsState()
              ExpressivePreferenceTile(index = 1, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_video_open_title),
                  value = videoOpenAnim,
                  onValueChange = playerPreferences.videoOpenAnimation::set,
                  values = VideoOpenAnimation.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_video_open_title)) },
                  summary = {
                    Text(
                      videoOpenAnim.displayName,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                )
              }

              val backStyle by playerPreferences.appBackStyle.collectAsState()
              ExpressivePreferenceTile(index = 2, itemCount = 4) {
                ListPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_back_style_title),
                  value = backStyle,
                  onValueChange = playerPreferences.appBackStyle::set,
                  values = BackAnimationStyle.entries,
                  valueToText = { AnnotatedString(it.displayName) },
                  title = { Text(stringResource(R.string.pref_anim_back_style_title)) },
                  summary = {
                    Text(
                      backStyle.displayName,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  },
                )
              }

              val animSpeed by playerPreferences.animationSpeed.collectAsState()
              ExpressivePreferenceTile(index = 3, itemCount = 4) {
                SliderPreference(
                  modifier = Modifier.settingsSearchTarget(R.string.pref_anim_speed_title),
                  value = animSpeed,
                  onValueChange = { playerPreferences.animationSpeed.set(it) },
                  title = { Text(stringResource(R.string.pref_anim_speed_title)) },
                  valueRange = 0.25f..2.5f,
                  summary = {
                    val label =
                      when {
                        animSpeed < 0.6f ->
                          stringResource(
                            R.string.pref_anim_speed_very_fast,
                            animSpeed,
                          )
                        animSpeed < 0.9f -> stringResource(R.string.pref_anim_speed_fast, animSpeed)
                        animSpeed < 1.1f -> stringResource(R.string.pref_anim_speed_normal, animSpeed)
                        animSpeed < 1.6f -> stringResource(R.string.pref_anim_speed_slow, animSpeed)
                        else -> stringResource(R.string.pref_anim_speed_very_slow, animSpeed)
                      }
                    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  },
                  onSliderValueChange = { playerPreferences.animationSpeed.set(it) },
                  sliderValue = animSpeed,
                  defaultValue = playerPreferences.animationSpeed.defaultValue(),
                )
              }
            }
          }
        }
      }
    }
  }
}
