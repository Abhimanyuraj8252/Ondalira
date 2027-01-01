/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.preferences

import android.content.Context
import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.preference.Preference
import io.github.abhimanyuraj8252.ondalira.preferences.preference.PreferenceStore
import io.github.abhimanyuraj8252.ondalira.preferences.preference.getEnum
import io.github.abhimanyuraj8252.ondalira.ui.background.BackgroundType
import io.github.abhimanyuraj8252.ondalira.ui.background.RandomInterval
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusGroup
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppFontChoice
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppLetterSpacing
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppTextWeight
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppTheme
import io.github.abhimanyuraj8252.ondalira.ui.theme.CustomThemeDefinition
import io.github.abhimanyuraj8252.ondalira.ui.theme.DarkMode
import io.github.abhimanyuraj8252.ondalira.ui.theme.WallpaperScaleMode
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import io.github.abhimanyuraj8252.ondalira.utils.device.DeviceFormFactor
import io.github.abhimanyuraj8252.ondalira.utils.device.DevicePerformance
import kotlinx.collections.immutable.ImmutableList

enum class LiquidGlassHighlightStyle { Component, Default, Ambient, Plain }

enum class LiquidGlassMode(
  @StringRes val titleRes: Int,
) {
  Auto(R.string.pref_liquid_glass_mode_auto),
  Full(R.string.pref_liquid_glass_mode_full),
  Balanced(R.string.pref_liquid_glass_mode_balanced),
  Solid(R.string.pref_liquid_glass_mode_solid),
}

class AppearancePreferences(
  preferenceStore: PreferenceStore,
  context: Context,
) {
  companion object {
    const val CUSTOM_WALLPAPER_URI_KEY = "custom_wallpaper_uri"

    // Every customizable player button in enum order (allPlayerButtons);
    // parseButtons drops entries a build does not support.
    const val DEFAULT_DRAWER_CONTROLS =
      "BOOKMARKS_CHAPTERS,PLAYBACK_SPEED,DECODER,HDR_MODE,SCREEN_ROTATION," +
        "FRAME_NAVIGATION,VIDEO_ZOOM,PICTURE_IN_PICTURE,POPUP_PLAY,CAST,ASPECT_RATIO," +
        "LOCK_CONTROLS,VIDEO_QUALITY,AUDIO_TRACK,SUBTITLES,CLIP,MEDIA_INFO,MORE_OPTIONS," +
        "CURRENT_CHAPTER,REPEAT_MODE,SHUFFLE,MIRROR,VERTICAL_FLIP,AB_LOOP,CUSTOM_SKIP," +
        "BACKGROUND_PLAYBACK,AMBIENT_MODE,POST_PROCESSING,TIME_NETWORK,EQUALIZER,SCOPES," +
        "PLAYLIST,MOTION_INTERPOLATION,SWITCH_PLAYER_LAYOUT,VIDEO_PROGRESS_STYLE"

    // The drawer default before the Video progress item existed; a stored
    // legacy list equal to this was never really edited.
    const val LEGACY_DEFAULT_DRAWER_CONTROLS =
      "BOOKMARKS_CHAPTERS,PLAYBACK_SPEED,DECODER,HDR_MODE,SCREEN_ROTATION," +
        "FRAME_NAVIGATION,VIDEO_ZOOM,PICTURE_IN_PICTURE,POPUP_PLAY,CAST,ASPECT_RATIO," +
        "LOCK_CONTROLS,VIDEO_QUALITY,AUDIO_TRACK,SUBTITLES,CLIP,MEDIA_INFO,MORE_OPTIONS," +
        "CURRENT_CHAPTER,REPEAT_MODE,SHUFFLE,MIRROR,VERTICAL_FLIP,AB_LOOP,CUSTOM_SKIP," +
        "BACKGROUND_PLAYBACK,AMBIENT_MODE,POST_PROCESSING,TIME_NETWORK,EQUALIZER,SCOPES," +
        "PLAYLIST,MOTION_INTERPOLATION,SWITCH_PLAYER_LAYOUT"

    /**
     * One-time unification of the old per-orientation drawer lists. A null
     * side was never stored (never edited), so the stored side wins as-is —
     * including a deliberately emptied drawer. When both sides were stored
     * and one is still the untouched default, the edited side wins alone, so
     * controls the user removed stay removed. When both were edited, the
     * more complete list keeps its order and anything only the other side
     * had is appended in that side's order, so nothing the user placed is
     * lost. Returns null when neither side was ever stored: the unified
     * preference then stays unset and the default applies.
     */
    internal fun mergeLegacyDrawerControls(
      landscape: String?,
      portrait: String?,
      defaultCsv: String = LEGACY_DEFAULT_DRAWER_CONTROLS,
    ): String? {
      fun names(csv: String): List<String> =
        csv.split(',').map { it.trim().uppercase() }.filter(String::isNotBlank).distinct()
      if (landscape == null && portrait == null) return null
      if (landscape == null) return names(portrait!!).joinToString(",")
      if (portrait == null) return names(landscape).joinToString(",")
      val landscapeNames = names(landscape)
      val portraitNames = names(portrait)
      if (landscapeNames == portraitNames) return landscapeNames.joinToString(",")
      val defaultNames = names(defaultCsv)
      if (landscapeNames == defaultNames) return portraitNames.joinToString(",")
      if (portraitNames == defaultNames) return landscapeNames.joinToString(",")
      val base = if (portraitNames.size > landscapeNames.size) portraitNames else landscapeNames
      val other = if (base === portraitNames) landscapeNames else portraitNames
      return (base + other.filterNot { it in base }).joinToString(",")
    }
  }

  private val television = DeviceFormFactor.isTelevision(context)

  val darkMode = preferenceStore.getEnum("dark_mode", DarkMode.System)
  val appTheme = preferenceStore.getEnum("app_theme", AppTheme.Lavender)
  val customTheme = preferenceStore.getString("custom_theme", "")
  val selectedCustomThemeName = preferenceStore.getString("selected_custom_theme_name", "")
  val customWallpaperUri = preferenceStore.getString(CUSTOM_WALLPAPER_URI_KEY, "")
  val customWallpaperZoom = preferenceStore.getFloat("custom_wallpaper_zoom", 1f)
  val customWallpaperOffsetX = preferenceStore.getFloat("custom_wallpaper_offset_x", 0f)
  val customWallpaperOffsetY = preferenceStore.getFloat("custom_wallpaper_offset_y", 0f)
  val customWallpaperScaleMode = preferenceStore.getEnum("custom_wallpaper_scale_mode", WallpaperScaleMode.Fit)
  val customWallpaperBlur = preferenceStore.getFloat("custom_wallpaper_blur", 0f)
  val customWallpaperAlpha = preferenceStore.getFloat("custom_wallpaper_alpha", 1f)
  val customWallpaperUseColors = preferenceStore.getBoolean("custom_wallpaper_use_colors", false)
  val amoledMode = preferenceStore.getBoolean("amoled_mode", false)
  val enableBounceAnimation = preferenceStore.getBoolean("enable_bounce_animation", false)

  // Multi-color accent gradient (2-5 stops, "AARRGGBB,..."). Stored separately from
  // custom-theme serialization so backups/downgrades never break on it.
  val accentGradientEnabled = preferenceStore.getBoolean("accent_gradient_enabled", false)
  val accentGradientColors = preferenceStore.getString("accent_gradient_colors", "FF54E1E9,FF1565C0")

  // Liquid Glass is opt-in only: it applies when the user turns it on in Appearance
  // (Opaque/Solid vs Optical/Liquid Glass). The solid UI carries the full premium look
  // by itself; glass adds the optical layer on top. A stored choice always wins.
  val liquidGlassEnabled = preferenceStore.getBoolean("liquid_glass_enabled", false)
  val liquidGlassMode = preferenceStore.getEnum("liquid_glass_mode", LiquidGlassMode.Auto)
  val liquidGlassInHdr = preferenceStore.getBoolean("liquid_glass_in_hdr", false)
  val liquidGlassInVideoPlayer = preferenceStore.getBoolean("liquid_glass_in_video_player", true)
  val liquidGlassInAudioPlayer = preferenceStore.getBoolean("liquid_glass_in_audio_player", true)
  val liquidGlassOpacity = preferenceStore.getFloat("liquid_glass_opacity", 1f)
  val liquidGlassBlur = preferenceStore.getFloat("liquid_glass_blur", 1f)
  val liquidGlassRefractionHeight = preferenceStore.getFloat("liquid_glass_refraction_height", 1f)
  val liquidGlassRefractionAmount = preferenceStore.getFloat("liquid_glass_refraction_amount", 1f)
  val liquidGlassDepthEffect = preferenceStore.getBoolean("liquid_glass_depth_effect", false)
  val liquidGlassChromaticAberration = preferenceStore.getBoolean("liquid_glass_chromatic_aberration", true)
  val liquidGlassVibrancy = preferenceStore.getBoolean("liquid_glass_vibrancy", true)
  val liquidGlassSaturation = preferenceStore.getFloat("liquid_glass_saturation", 1f)
  val liquidGlassBrightness = preferenceStore.getFloat("liquid_glass_brightness", 0f)
  val liquidGlassContrast = preferenceStore.getFloat("liquid_glass_contrast", 1f)
  val liquidGlassHighlightStyle =
    preferenceStore.getEnum(
      "liquid_glass_highlight_style",
      LiquidGlassHighlightStyle.Component,
    )
  val liquidGlassHighlightStrength = preferenceStore.getFloat("liquid_glass_highlight_strength", 1f)
  val liquidGlassHighlightWidth = preferenceStore.getFloat("liquid_glass_highlight_width", 1f)
  val liquidGlassHighlightBlur = preferenceStore.getFloat("liquid_glass_highlight_blur", 1f)
  val navigationBarGlow = preferenceStore.getBoolean("navigation_bar_glow", true)
  val connectedMiniPlayerNavigation = preferenceStore.getBoolean("connected_mini_player_navigation", true)

  // Android 11 and older have no RenderEffect blur for the floating bar.
  val legacyNavigationBar =
    preferenceStore.getBoolean("legacy_navigation_bar", Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
  val progressiveNavigationBlur = preferenceStore.getBoolean("progressive_navigation_blur", !DevicePerformance.isLowEnd)
  val useSystemFont = preferenceStore.getBoolean("use_system_font", false)
  val googleFontFamily = preferenceStore.getString("google_font_family", "")

  // The one remembered app-font choice. useSystemFont/googleFontFamily stay as
  // mirrors (subtitles and older backups read them); this enum wins in the theme.
  val appFontChoice = preferenceStore.getEnum("app_font_choice", AppFontChoice.Rounded)
  val googleFontRevision = preferenceStore.getInt("google_font_revision", 0)

  // User-picked app text color (ARGB). 0 = theme default ink. Any picked
  // color is contrast-corrected in the theme (hue kept, lightness adjusted
  // only as far as needed) so text stays readable on every surface,
  // wallpaper scrims included — see withAppTextColor/withReadableTextColors.
  val appTextColor = preferenceStore.getInt("app_text_color", 0)

  // Multi-color (gradient) text: 2-5 stops in the same "AARRGGBB,..." format
  // as the accent gradient. When enabled, headings/titles paint with the
  // gradient brush and body text uses its contrast-safe midpoint; every stop
  // is corrected to the 4.5:1 text floor against the current surfaces.
  val appTextGradientEnabled = preferenceStore.getBoolean("app_text_gradient_enabled", false)
  val appTextGradientColors =
    preferenceStore.getString("app_text_gradient_colors", "FF54E1E9,FF7C4DFF")

  // User-saved custom gradients (builder), shared by the accent and text
  // gradient pickers. One string, "Name|AARRGGBB,...;..." — see
  // parseSavedGradients. Separate key so backups/downgrades never break.
  val savedCustomGradients = preferenceStore.getString("saved_custom_gradients", "")

  // Highlighted text (selected/active/emphasized: selected tabs and chips,
  // active rows, accent headings) as its own optional color, independent of
  // the normal text color. 0 = theme accent (the default; nothing is
  // forced). highlightedTextSameAsNormal makes it follow the normal text
  // color instead, for a true single-color look. Either way the theme
  // contrast-corrects it to the 4.5:1 text floor on its surfaces.
  val highlightedTextColor = preferenceStore.getInt("highlighted_text_color", 0)
  val highlightedTextSameAsNormal =
    preferenceStore.getBoolean("highlighted_text_same_as_normal", false)

  // Alternating multi-color headings/lists (off by default): headings cycle
  // these 2-3 colors word by word, bullet/numbered lines line by line;
  // body text stays in the normal ink. Colors are contrast-corrected in
  // the theme like every other text color.
  val alternatingTextEnabled = preferenceStore.getBoolean("alternating_text_enabled", false)
  val alternatingTextColors =
    preferenceStore.getString("alternating_text_colors", "FF1565C0,FF7C4DFF,FF0E9594")

  // Whole-app text styling: weight step + letter-spacing delta applied to
  // every typography style (see Typography.withTextStyling). Defaults are
  // the designed look, unchanged.
  val appTextWeight = preferenceStore.getEnum("app_text_weight", AppTextWeight.Medium)
  val appLetterSpacing = preferenceStore.getEnum("app_letter_spacing", AppLetterSpacing.Default)
  val appUiScale = preferenceStore.getFloat("app_ui_scale", 1f)
  val unlimitedNameLines = preferenceStore.getBoolean("unlimited_name_lines", false)
  val forceDarkPlayerButtonsBackground = preferenceStore.getBoolean("force_dark_player_buttons_background", false)
  val showMediaFormatBadges = preferenceStore.getBoolean("show_media_format_badges", true)
  val colorizeMediaFormatBadges = preferenceStore.getBoolean("colorize_media_format_badges", true)
  val showUnplayedOldVideoLabel = preferenceStore.getBoolean("show_unplayed_old_video_label", true)
  val unplayedOldVideoDays = preferenceStore.getInt("unplayed_old_video_days", 7)
  val showNetworkThumbnails = preferenceStore.getBoolean("show_network_thumbnails", false)
  val seekbarStyle = preferenceStore.getEnum("seekbar_style", SeekbarStyle.Thick)

  // Video progress-bar style: twelve cinema styles picked from the video
  // player's three-dot (More) menu or Player Layout settings. Separate from
  // seekbarStyle, which now only drives the audio player's fallback bar.
  val videoProgressStyle =
    preferenceStore.getEnum("video_progress_style", VideoProgressStyle.CinematicGlow)
  val portraitSeekbarPlacement =
    preferenceStore.getEnum("portrait_seekbar_placement", SeekbarPlacement.AboveButtons)
  val landscapeSeekbarPlacement =
    preferenceStore.getEnum("landscape_seekbar_placement", SeekbarPlacement.AboveButtons)
  val portraitPlaybackControlsPlacement =
    preferenceStore.getEnum("portrait_playback_controls_placement", PlaybackControlsPlacement.Center)

  // Reuse the existing key so an explicitly saved Center choice is restored.
  // Both legacy seekbar-relative values use the combined landscape button row.
  val landscapePlaybackControlsPlacement =
    preferenceStore.getEnum("landscape_playback_controls_placement", PlaybackControlsPlacement.Center)

  // Absolute background level: 0.55 keeps each button's designed tint, 1 is opaque, 0 is clear.
  // A new key, because "player_buttons_opacity" stored a multiplier whose 100% kept buttons translucent.
  val playerButtonsBackgroundOpacity = preferenceStore.getFloat("player_buttons_background_opacity", 0.55f)
  val showPluginsShortcut = preferenceStore.getBoolean("ondalira_plugins_shortcut", true)
  val showMusicTab = preferenceStore.getBoolean("show_music_tab", true)
  val showToolsTab = preferenceStore.getBoolean("show_tools_tab", true)
  val showProfileTab = preferenceStore.getBoolean("show_profile_tab", true)
  val profileName = preferenceStore.getString("profile_name", "")
  val profileImagePath = preferenceStore.getString("profile_image_path", "")
  val profileSectionOrder =
    preferenceStore.profileLayoutOrder(
      "profile_section_order",
      ProfileSection.entries.map {
        it.name
      },
    )
  val profileHiddenSections = preferenceStore.getStringSet("profile_hidden_sections")
  val showNetworkTab = preferenceStore.getBoolean("show_network_tab", true)
  val showJellyfinTab = preferenceStore.getBoolean("show_jellyfin_tab", true)

  /**
   * Persistent visual order of bottom navigation tabs. The first tab in the order is the
   * default (root) destination shown on a fresh start; every tab including HOME can be
   * reordered and moved to/from that position.
   */
  val bottomNavigationOrder =
    preferenceStore.getObject(
      key = "bottom_navigation_tab_order",
      defaultValue = listOf("HOME", "MUSIC", "TOOLS", "NETWORK", "JELLYFIN", "PROFILE"),
      serializer = { order -> order.joinToString(",") },
      deserializer = { stored ->
        val defaults = listOf("HOME", "MUSIC", "TOOLS", "NETWORK", "JELLYFIN", "PROFILE")
        val parsed =
          stored
            .split(",")
            .map(String::trim)
            .filter { it in defaults }
            .distinct()
        parsed + defaults.filterNot { it in parsed }
      },
    )
  val showQuickPlayFab = preferenceStore.getBoolean("show_quick_play_fab", true)
  val quickPlayFabDirect = preferenceStore.getBoolean("quick_play_fab_direct", false)

  // Background animation (see ui/background)
  val backgroundType = preferenceStore.getEnum("background_type", BackgroundType.NONE)
  val backgroundParallax = preferenceStore.getBoolean("background_parallax", true)
  val backgroundOverWallpaper = preferenceStore.getBoolean("background_over_wallpaper", true)

  // Seasonal backdrops animate behind every screen; TV boxes start without them.
  val seasonalThemes = preferenceStore.getBoolean("seasonal_themes", !television)
  val randomBackgroundInterval = preferenceStore.getEnum("random_background_interval", RandomInterval.EACH_LAUNCH)
  val lastRandomBackground = preferenceStore.getString("last_random_background", "")
  val lastRandomBackgroundDay = preferenceStore.getLong("last_random_background_day", 0L)

  fun resetLiquidGlassOptions() {
    listOf<Preference<*>>(
      liquidGlassOpacity,
      liquidGlassBlur,
      liquidGlassRefractionHeight,
      liquidGlassRefractionAmount,
      liquidGlassDepthEffect,
      liquidGlassChromaticAberration,
      liquidGlassVibrancy,
      liquidGlassSaturation,
      liquidGlassBrightness,
      liquidGlassContrast,
      liquidGlassHighlightStyle,
      liquidGlassHighlightStrength,
      liquidGlassHighlightWidth,
      liquidGlassHighlightBlur,
    ).forEach { it.delete() }
  }

  val topLeftControls =
    preferenceStore.getString(
      "top_left_controls",
      "BACK_ARROW,VIDEO_TITLE",
    )

  val topRightControls =
    preferenceStore.getString(
      "top_right_controls",
      "AUDIO_TRACK,SUBTITLES,MEDIA_INFO,MORE_OPTIONS",
    )

  val bottomRightControls =
    preferenceStore.getString(
      "bottom_right_controls",
      "PLAYLIST,ASPECT_RATIO,SWITCH_PLAYER_LAYOUT",
    )

  val bottomLeftControls =
    preferenceStore.getString(
      "bottom_left_controls",
      "LOCK_CONTROLS,PLAYBACK_SPEED",
    )

  val portraitBottomControls =
    preferenceStore.getString(
      "portrait_bottom_controls",
      "SCREEN_ROTATION,SWITCH_PLAYER_LAYOUT,AUDIO_TRACK,SUBTITLES,PLAYBACK_SPEED,BACKGROUND_PLAYBACK,LOCK_CONTROLS,MEDIA_INFO,MORE_OPTIONS",
    )

  // Controls-drawer options: ONE list for portrait and landscape, edited in
  // its own Controls Drawer section of Player Layout (add, remove, reorder —
  // a drawer option may also live in a button row). The default is every
  // player button in enum order. The two per-orientation keys below are the
  // pre-unification storage: read once by the migration in init, never by
  // the player or the editor, and left in place so a downgrade or an old
  // backup still finds them.
  val drawerControls =
    preferenceStore.getString("controls_drawer_controls", DEFAULT_DRAWER_CONTROLS)

  val landscapeDrawerControls =
    preferenceStore.getString("landscape_drawer_controls", LEGACY_DEFAULT_DRAWER_CONTROLS)

  val portraitDrawerControls =
    preferenceStore.getString("portrait_drawer_controls", LEGACY_DEFAULT_DRAWER_CONTROLS)

  private val videoProgressDrawerItemMigrationComplete =
    preferenceStore.getBoolean("video_progress_drawer_item_migration_complete", false)

  private val castButtonMigrationComplete =
    preferenceStore.getBoolean("cast_button_migration_complete", false)
  private val clipButtonMigrationComplete =
    preferenceStore.getBoolean("clip_button_migration_complete", false)
  private val switchPlayerLayoutButtonMigrationComplete =
    preferenceStore.getBoolean("switch_player_layout_button_migration_complete", false)
  private val mediaInfoButtonMigrationComplete =
    preferenceStore.getBoolean("media_info_button_migration_complete", false)

  // Same key PlayerPreferences.portraitTopControls owns; read here only so the
  // Media Info migration can land in the portrait upper row of installs whose
  // layout editor already materialised both portrait rows.
  private val portraitTopControlsForMigration =
    preferenceStore.getString("portrait_top_controls", "")

  init {
    // Unify the controls drawer: portrait and landscape used to keep separate
    // lists, which meant editing the same drawer twice. The first launch
    // after the unification carries the user's own list over (see
    // mergeLegacyDrawerControls) — a stored list is never replaced by the
    // empty/default one. Once the unified key is set, this never runs again,
    // so later edits (including emptying the drawer) always stick.
    if (!drawerControls.isSet()) {
      mergeLegacyDrawerControls(
        landscape = landscapeDrawerControls.get().takeIf { landscapeDrawerControls.isSet() },
        portrait = portraitDrawerControls.get().takeIf { portraitDrawerControls.isSet() },
      )?.let { drawerControls.set(it) }
    }

    // The Video progress item joins the drawer once, at the end, the same way
    // Cast/Clip/Media Info joined stored layouts: existing drawers gain the
    // new option without losing their order, and removing it afterwards
    // sticks. A deliberately emptied drawer is left empty — the item can be
    // added back from the drawer editor.
    if (!videoProgressDrawerItemMigrationComplete.get()) {
      if (drawerControls.isSet()) {
        // Raw names, so entries this build does not know survive untouched.
        val current =
          drawerControls.get().split(',').map { it.trim().uppercase() }.filter(String::isNotBlank)
        if (current.isNotEmpty() && PlayerButton.VIDEO_PROGRESS_STYLE.name !in current) {
          drawerControls.set((current + PlayerButton.VIDEO_PROGRESS_STYLE.name).joinToString(","))
        }
      }
      videoProgressDrawerItemMigrationComplete.set(true)
    }

    // Migrate the pre-choice font settings once: an existing system/downloaded
    // selection must survive the upgrade instead of snapping back to Rounded.
    if (!appFontChoice.isSet()) {
      appFontChoice.set(
        when {
          useSystemFont.get() -> AppFontChoice.System
          googleFontFamily.get().isNotBlank() -> AppFontChoice.Downloaded
          else -> AppFontChoice.Rounded
        },
      )
    }

    // The advanced Liquid Glass optics rely on modern Android rendering primitives. A restored
    // preference must not re-enable the expensive glass path on Android 11 or below.
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && liquidGlassEnabled.get()) {
      liquidGlassEnabled.set(false)
    }

    if (selectedCustomThemeName.get().isBlank()) {
      CustomThemeDefinition.parse(customTheme.get())?.let { legacyTheme ->
        selectedCustomThemeName.set(legacyTheme.name)
      }
    }

    // Only stored layouts predate the Cast and Clip buttons; the minimal defaults omit them on purpose.
    val landscapeLayoutStored =
      listOf(topLeftControls, topRightControls, bottomRightControls, bottomLeftControls).any { it.isSet() }
    val portraitLayoutStored = portraitBottomControls.isSet()

    if (!castButtonMigrationComplete.get()) {
      val landscapeButtons =
        listOf(
          topLeftControls.get(),
          topRightControls.get(),
          bottomRightControls.get(),
          bottomLeftControls.get(),
        ).flatMap { it.split(',') }
          .map { it.trim().uppercase() }
      if (landscapeLayoutStored && "CAST" !in landscapeButtons) {
        topRightControls.set("CAST,${topRightControls.get()}")
      }
      val portraitButtons = portraitBottomControls.get().split(',').map { it.trim().uppercase() }
      if (portraitLayoutStored && "CAST" !in portraitButtons) {
        portraitBottomControls.set("CAST,${portraitBottomControls.get()}")
      }
      castButtonMigrationComplete.set(true)
    }

    if (!clipButtonMigrationComplete.get()) {
      val landscapeButtons =
        listOf(
          topLeftControls.get(),
          topRightControls.get(),
          bottomRightControls.get(),
          bottomLeftControls.get(),
        ).flatMap { it.split(',') }
          .map { it.trim().uppercase() }
      if (landscapeLayoutStored && "CLIP" !in landscapeButtons) {
        bottomRightControls.set("${bottomRightControls.get()},CLIP")
      }
      val portraitButtons = portraitBottomControls.get().split(',').map { it.trim().uppercase() }
      if (portraitLayoutStored && "CLIP" !in portraitButtons) {
        portraitBottomControls.set("${portraitBottomControls.get()},CLIP")
      }
      clipButtonMigrationComplete.set(true)
    }

    if (!switchPlayerLayoutButtonMigrationComplete.get()) {
      val switchButton = PlayerButton.SWITCH_PLAYER_LAYOUT
      val usedButtons = mutableSetOf<PlayerButton>()
      listOf(topRightControls, bottomRightControls, bottomLeftControls).forEach {
        parseButtons(it.get(), usedButtons)
      }
      if (landscapeLayoutStored && switchButton !in usedButtons) {
        bottomRightControls.set(
          listOf(bottomRightControls.get(), switchButton.name).filter(String::isNotBlank).joinToString(","),
        )
      }
      if (portraitLayoutStored && switchButton !in parseButtons(portraitBottomControls.get(), mutableSetOf())) {
        portraitBottomControls.set(
          listOf(portraitBottomControls.get(), switchButton.name).filter(String::isNotBlank).joinToString(","),
        )
      }
      switchPlayerLayoutButtonMigrationComplete.set(true)
    }

    if (!mediaInfoButtonMigrationComplete.get()) {
      // Media Info joins the default video control row (top-right in
      // landscape, upper row in portrait, just before More Options — the
      // same corner the audio player's Info button sits in). Stored layouts
      // get it inserted once; removing it in the layout editor afterwards
      // sticks, because this migration never runs again.
      fun withMediaInfo(csv: String): String {
        val buttons = csv.split(',').map { it.trim().uppercase() }.filter(String::isNotBlank).toMutableList()
        val moreIndex = buttons.indexOf(PlayerButton.MORE_OPTIONS.name)
        if (moreIndex >= 0) {
          buttons.add(moreIndex, PlayerButton.MEDIA_INFO.name)
        } else {
          buttons.add(PlayerButton.MEDIA_INFO.name)
        }
        return buttons.joinToString(",")
      }
      val landscapeButtons =
        listOf(
          topLeftControls.get(),
          topRightControls.get(),
          bottomRightControls.get(),
          bottomLeftControls.get(),
        ).flatMap { it.split(',') }
          .map { it.trim().uppercase() }
      if (landscapeLayoutStored && PlayerButton.MEDIA_INFO.name !in landscapeButtons) {
        topRightControls.set(withMediaInfo(topRightControls.get()))
      }
      val portraitTopStored = portraitTopControlsForMigration.isSet()
      val portraitButtons =
        (portraitBottomControls.get().split(',') +
          if (portraitTopStored) portraitTopControlsForMigration.get().split(',') else emptyList())
          .map { it.trim().uppercase() }
      if ((portraitLayoutStored || portraitTopStored) &&
        PlayerButton.MEDIA_INFO.name !in portraitButtons
      ) {
        // Explicit upper row: land there. Legacy single list: the upper row
        // is derived from it (PortraitControlLayout.defaultTop), so inserting
        // here still surfaces Info in the upper row.
        if (portraitTopStored) {
          portraitTopControlsForMigration.set(withMediaInfo(portraitTopControlsForMigration.get()))
        } else {
          portraitBottomControls.set(withMediaInfo(portraitBottomControls.get()))
        }
      }
      mediaInfoButtonMigrationComplete.set(true)
    }
  }

  fun parseButtons(
    csv: String,
    usedButtons: MutableSet<PlayerButton>,
  ): List<PlayerButton> =
    csv
      .splitToSequence(',')
      .map { it.trim().uppercase() }
      .mapNotNull { name ->
        try {
          PlayerButton.valueOf(name)
        } catch (_: IllegalArgumentException) {
          null
        }
      }.filter { it != PlayerButton.NONE }
      // A layout restored from the FongMi build must not show motion interpolation on another APK.
      .filter { it in allPlayerButtons || it == PlayerButton.BACK_ARROW || it == PlayerButton.VIDEO_TITLE }
      .filter { usedButtons.add(it) }
      .toList()
}

enum class SeekbarPlacement {
  AboveButtons,
  BelowButtons,
}

enum class PlaybackControlsPlacement(
  @StringRes val titleRes: Int,
) {
  Center(R.string.pref_layout_playback_center),
  AboveSeekbar(R.string.pref_layout_playback_above_seekbar),
  BelowSeekbar(R.string.pref_layout_playback_below_seekbar),
}

@Composable
fun MultiChoiceSegmentedButton(
  choices: ImmutableList<String>,
  selectedIndices: ImmutableList<Int>,
  onClick: (Int, Offset) -> Unit,
  modifier: Modifier = Modifier,
) {
  val initialFocusRequester =
    rememberTvInitialFocusRequester(
      enabled = choices.isNotEmpty(),
      requestKey = selectedIndices,
    )
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .tvFocusGroup()
        .padding(MaterialTheme.spacing.medium),
    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
  ) {
    choices.forEachIndexed { index, choice ->
      var buttonCenter by remember(choice) { mutableStateOf(Offset.Zero) }
      ToggleButton(
        checked = selectedIndices.contains(index),
        onCheckedChange = { onClick(index, buttonCenter) },
        modifier =
          Modifier
            .weight(1f)
            .then(
              if (index == selectedIndices.firstOrNull()) {
                Modifier.tvInitialFocus(initialFocusRequester)
              } else {
                Modifier
              },
            ).tvFocusHighlight(MaterialTheme.shapes.medium, focusedScale = 1.03f)
            .defaultMinSize(minHeight = MaterialTheme.spacing.extraLarge)
            .onGloballyPositioned { buttonCenter = it.boundsInWindow().center }
            .semantics { role = Role.RadioButton },
        colors =
          ToggleButtonDefaults.colors(
            checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            contentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
          ),
        shapes =
          when (index) {
            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
            choices.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
          },
      ) {
        Text(text = choice)
      }
    }
  }
}
