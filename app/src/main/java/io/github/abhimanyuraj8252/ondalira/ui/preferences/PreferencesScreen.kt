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
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.rememberNavBackStack
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.SecureFolderPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusGroup
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.remote.RemoteControlScreen
import io.github.abhimanyuraj8252.ondalira.ui.securefolder.SecureFolderSettingsScreen
import io.github.abhimanyuraj8252.ondalira.ui.sync.DeviceSyncScreen
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.ui.tv.TvFocusMemory
import io.github.abhimanyuraj8252.ondalira.ui.tv.isTelevision
import io.github.abhimanyuraj8252.ondalira.ui.tv.tryRequestFocus
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvContentFocus
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvFocusMemory
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalShowSettingsBackArrow
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalTwoPaneSettings
import io.github.abhimanyuraj8252.ondalira.ui.utils.ScreenNavDisplay
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

private data class SettingsDestination(
  val title: String,
  val summary: String,
  val icon: AppIcon,
  val screen: Screen,
  val experimental: Boolean = false,
)

private data class SettingsSection(
  val title: String,
  /**
   * Stable plugin extension-point ID rendered below this category's card
   * (ExtensionPointRegistry settings.section.*). Never derived from the
   * translated [title].
   */
  val pointId: String,
  val items: List<SettingsDestination>,
)

/** One compact root tile / grouped row, already resolved to display text and accent. */
private data class SettingsTile(
  val title: String,
  val summary: String,
  val icon: AppIcon?,
  val screen: Screen,
  val accent: Color,
  val useLogo: Boolean = false,
)

@Serializable
object PreferencesScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    // Approved ui.screen replacement may take over Settings; the gate keeps
    // a host-drawn "Stock settings" escape bar above any plugin page, so
    // Plugins / Restore Stock UI always stay reachable.
    PluginScreenGate(PluginReplaceableScreen.SETTINGS) {
      StockContent()
    }
  }

  @OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
  @Composable
  private fun StockContent() {
    val backstack = LocalBackStack.current
    val colorScheme = MaterialTheme.colorScheme
    val television = isTelevision()
    val sections =
      settingsSections().mapNotNull { section ->
        val items = section.items.filter { !television || TvSettingsPolicy.supportsScreen(it.screen) }
        section.copy(items = items).takeIf { items.isNotEmpty() }
      }

    val configuration = LocalConfiguration.current
    val useTwoPane = television || configuration.screenWidthDp >= 600
    val categoryPaneFraction = if (!television && configuration.screenWidthDp < 840) 0.5f else 0.4f

    if (useTwoPane) {
      @Suppress("UNCHECKED_CAST")
      val detailBackstack = rememberNavBackStack(AppearancePreferencesScreen) as NavBackStack<Screen>
      val selectedScreen = detailBackstack.first()
      val categoryFocusRequester = remember { FocusRequester() }
      var detailFocusRequested by remember { mutableIntStateOf(0) }
      var detailPaneFocused by remember { mutableStateOf(false) }
      var detailPaneActivated by remember { mutableStateOf(false) }
      BackHandler(enabled = television && detailPaneFocused && detailBackstack.size == 1) {
        if (!TvFocusMemory.restore(PreferencesScreen)) categoryFocusRequester.tryRequestFocus()
      }
      Row(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.weight(categoryPaneFraction).tvFocusGroup()) {
          SettingsPane(
            sections = sections,
            selectedScreen = selectedScreen,
            modifier = Modifier.focusRequester(categoryFocusRequester),
            onScreenSelected = { screen ->
              if (screen != selectedScreen || (television && detailBackstack.size > 1)) {
                // Replace the category atomically without ever exposing an empty stack.
                Snapshot.withMutableSnapshot {
                  detailBackstack[0] = screen
                  while (detailBackstack.size > 1) detailBackstack.removeAt(detailBackstack.lastIndex)
                }
              }
              if (television) {
                detailPaneActivated = true
                detailFocusRequested++
              }
            },
          )
        }
        VerticalDivider(
          modifier = Modifier.fillMaxHeight(),
          color = colorScheme.outlineVariant.copy(alpha = 0.5f),
          thickness = 1.dp,
        )
        Box(
          modifier =
            Modifier
              .weight(1f - categoryPaneFraction)
              .onFocusChanged { focus ->
                detailPaneFocused = focus.hasFocus
                if (focus.hasFocus) detailPaneActivated = true
              }.tvFocusGroup(),
        ) {
          CompositionLocalProvider(
            LocalBackStack provides detailBackstack,
            LocalTwoPaneSettings provides true,
          ) {
            ScreenNavDisplay(
              backStack = detailBackstack,
              modifier = Modifier.fillMaxSize(),
              opaqueBackground = true,
              tvAutoFocus = !television || detailPaneActivated,
              tvFocusRequestKey = detailFocusRequested,
            ) { screen ->
              CompositionLocalProvider(LocalShowSettingsBackArrow provides (screen != selectedScreen)) {
                screen.Content()
              }
            }
          }
        }
      }
    } else {
      SettingsPane(
        sections = sections,
        selectedScreen = null,
        onScreenSelected = { backstack.navigateTo(it) },
      )
    }
  }

  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  private fun SettingsPane(
    sections: List<SettingsSection>,
    selectedScreen: Screen?,
    onScreenSelected: (Screen) -> Unit,
    modifier: Modifier = Modifier,
  ) {
    val backstack = LocalBackStack.current
    val colorScheme = MaterialTheme.colorScheme
    // Plugins and Developer Mode are first-class rows in the same grouped
    // list system as every other destination — no oversized banner cards. The
    // Developer Mode row only opens its page (where the toggle lives) and
    // shows the current state in its summary; there is no switch here.
    val devContext = androidx.compose.ui.platform.LocalContext.current
    io.github.abhimanyuraj8252.ondalira.ui.preferences.DeveloperMode.isEnabled(devContext)
    val devMode = io.github.abhimanyuraj8252.ondalira.ui.preferences.DeveloperMode.enabledState
    val leadTiles =
      listOf(
        SettingsTile(
          title = stringResource(R.string.ond_plugins),
          summary = "Extensions & plugin studio",
          icon = null,
          screen = PluginsScreen,
          accent = Color(0xFF9B8CF2),
          useLogo = true,
        ),
        SettingsTile(
          title = "Developer Mode",
          summary = "Inspector & studio \u00B7 " + if (devMode) "On" else "Off",
          icon = Icons.RoundedFilled.Code,
          screen = DeveloperModeScreen,
          accent = Color(0xFF7FB3D5),
        ),
      )
    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        TopAppBar(
          modifier = androidx.compose.ui.Modifier.ondaliraHeader(),
          title = {
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                text = stringResource(R.string.pref_preferences),
                style = OndaliraText.pageTitle,
                color = colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
              Text(
                text = "Customize Ondalira to your style",
                style = OndaliraText.pageSubtitle,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          },
          navigationIcon = {
            // Same glass-circle chip as the Home top bar, so Settings opens
            // with the identical premium chrome instead of a bare glyph.
            io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBarActionButton(
              icon = Icons.RoundedFilled.ArrowBack,
              contentDescription = stringResource(R.string.back),
              onClick = { backstack.popSafely() },
              modifier = Modifier.padding(start = 4.dp),
            )
          },
        )
      },
    ) { padding ->
      LazyColumn(
        modifier =
          modifier
            .fillMaxSize()
            .tvContentFocus()
            .settingsScaffoldPadding(padding),
        contentPadding = settingsContentPadding(PaddingValues(top = 6.dp, bottom = 32.dp)),
      ) {
        item {
          SettingsSearchEntry(
            onClick = { backstack.navigateTo(SettingsSearchScreen) },
            modifier =
              Modifier
                .padding(
                  start = SettingsLayout.horizontalMargin,
                  end = SettingsLayout.horizontalMargin,
                  top = 6.dp,
                  bottom = 10.dp,
                ).tvFocusMemory("settings-search"),
          )
        }
        item(key = "ondalira-plugin-contributions") {
          io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
            "settings.top",
            Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 4.dp),
          )
        }
        // One systematic grouped list on every form factor (reference boards):
        // section header, then one card of full-width rows — accent icon chip,
        // title, subtitle, chevron. No tile grid: half-width tiles truncated
        // titles ("Developer M...") and broke the section system.
        item(key = "ondalira-lead-group") {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = SettingsLayout.sectionHeaderTop),
          ) {
            PreferenceSectionHeader(title = "Plugins & Developer", topPadding = 0.dp)
            SettingsTileGroup(
              tiles = leadTiles,
              selectedScreen = selectedScreen,
              onTileClick = { onScreenSelected(it.screen) },
            )
            // Plugin UI inside this category, below its card; collapses to
            // nothing when no enabled plugin contributes here.
            io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
              "settings.section.plugins",
              Modifier.padding(
                start = SettingsLayout.horizontalMargin,
                end = SettingsLayout.horizontalMargin,
                top = 6.dp,
              ),
              collapseWhenEmpty = true,
            )
          }
        }
        itemsIndexed(sections, key = { _, section -> section.title }) { _, section ->
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(top = SettingsLayout.sectionHeaderTop),
          ) {
            PreferenceSectionHeader(title = section.title, topPadding = 0.dp)
            SettingsTileGroup(
              tiles =
                section.items.map { item ->
                  SettingsTile(
                    title = item.title,
                    summary = item.summary,
                    icon = item.icon,
                    screen = item.screen,
                    accent = settingsDestinationAccent(item.screen),
                  )
                },
              selectedScreen = selectedScreen,
              onTileClick = { onScreenSelected(it.screen) },
            )
            // Plugin UI inside this category, below its card; collapses to
            // nothing when no enabled plugin contributes here.
            io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
              section.pointId,
              Modifier.padding(
                start = SettingsLayout.horizontalMargin,
                end = SettingsLayout.horizontalMargin,
                top = 6.dp,
              ),
              collapseWhenEmpty = true,
            )
          }
        }
      }
    }
  }

  @Composable
  private fun settingsSections(): List<SettingsSection> {
    val television = isTelevision()
    val secureFolderPreferences = koinInject<SecureFolderPreferences>()
    val isSecureFolderEntryHidden by secureFolderPreferences.isEntryPointHidden.collectAsState()
    return listOfNotNull(
      SettingsSection(
        title = stringResource(R.string.pref_section_appearance),
        pointId = "settings.section.appearance",
        items =
          listOf(
            SettingsDestination(
              title = stringResource(R.string.pref_appearance_title),
              summary = stringResource(R.string.pref_appearance_summary),
              icon = Icons.RoundedFilled.Palette,
              screen = AppearancePreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_appearance_category_liquid_glass),
              summary =
                listOf(
                  stringResource(R.string.pref_liquid_glass_optics),
                  stringResource(R.string.pref_liquid_glass_colors),
                  stringResource(R.string.pref_liquid_glass_highlights),
                ).joinToString(", "),
              icon = Icons.RoundedFilled.BlurOn,
              screen = LiquidGlassPreferencesScreen,
              experimental = true,
            ),
          ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_playback),
        pointId = "settings.section.playback",
        items =
          listOf(
            SettingsDestination(
              title = stringResource(R.string.pref_player),
              summary =
                listOf(
                  stringResource(R.string.pref_section_general),
                  stringResource(R.string.pref_player_seeking_title),
                  stringResource(R.string.pref_section_display_controls),
                  stringResource(R.string.pref_screenshots_section),
                ).joinToString(", "),
              icon = Icons.RoundedFilled.Slideshow,
              screen = PlayerPreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_audio),
              summary = stringResource(R.string.pref_audio_summary),
              icon = Icons.RoundedFilled.Audiotrack,
              screen = AudioPreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_subtitles),
              summary = stringResource(R.string.pref_subtitles_summary),
              icon = Icons.RoundedFilled.Subtitles,
              screen = SubtitlesPreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_decoder),
              summary = stringResource(R.string.pref_decoder_summary),
              icon = Icons.RoundedFilled.DeveloperBoard,
              screen = DecoderPreferencesScreen,
            ),
          ),
      ),
      SettingsSection(
        title =
          stringResource(
            if (television) R.string.pref_section_display_controls else R.string.pref_section_gestures_controls,
          ),
        pointId = "settings.section.controls",
        items =
          listOf(
            SettingsDestination(
              title =
                stringResource(
                  if (television) R.string.pref_section_display_controls else R.string.pref_layout_title,
                ),
              summary =
                stringResource(
                  if (television) R.string.pref_persistent_status_summary else R.string.pref_layout_summary,
                ),
              icon = Icons.RoundedFilled.GridView,
              screen = PlayerControlsPreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_gesture),
              summary = stringResource(R.string.pref_gesture_summary),
              icon = Icons.RoundedFilled.Gesture,
              screen = GesturePreferencesScreen,
            ),
          ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_storage),
        pointId = "settings.section.storage",
        items =
          listOfNotNull(
            SettingsDestination(
              title = stringResource(R.string.pref_folders_title),
              summary = stringResource(R.string.pref_folders_summary),
              icon = Icons.RoundedFilled.Folder,
              screen = FoldersPreferencesScreen,
            ),
            if (!isSecureFolderEntryHidden) {
              SettingsDestination(
                title = stringResource(R.string.secure_folder_settings_title),
                summary = stringResource(R.string.secure_folder_settings_summary),
                icon = Icons.RoundedFilled.Lock,
                screen = SecureFolderSettingsScreen,
              )
            } else {
              null
            },
          ),
      ),
      SettingsSection(
        title = stringResource(R.string.ui_network),
        pointId = "settings.section.network",
        items =
          listOfNotNull(
            if (io.github.abhimanyuraj8252.ondalira.BuildConfig.ENABLE_YTDLP || !io.github.abhimanyuraj8252.ondalira.BuildConfig.IS_PLAY_STORE_BUILD) {
              SettingsDestination(
                title = stringResource(R.string.ui_network),
                summary = stringResource(R.string.pref_network_summary),
                icon = Icons.RoundedFilled.Language,
                screen = NetworkConfigurationPreferencesScreen,
              )
            } else {
              null
            },
            SettingsDestination(
              title = stringResource(R.string.pref_media_servers_title),
              summary = stringResource(R.string.pref_media_servers_summary),
              icon = Icons.RoundedFilled.BringYourOwnIp,
              screen = MediaServersPreferencesScreen,
            ),
            SettingsDestination(
              title =
                stringResource(
                  if (television) R.string.remote_settings_title_tv else R.string.remote_settings_title_phone,
                ),
              summary =
                stringResource(
                  if (television) R.string.remote_settings_summary_tv else R.string.remote_settings_summary_phone,
                ),
              icon = Icons.RoundedFilled.Tv,
              screen = RemoteControlScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.sync_settings_title),
              summary = stringResource(R.string.sync_settings_summary),
              icon = Icons.RoundedFilled.Sync,
              screen = DeviceSyncScreen,
            ),
          ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_ai),
        pointId = "settings.section.ai",
        items =
          listOf(
            SettingsDestination(
              title = stringResource(R.string.pref_section_ai_title),
              summary = stringResource(R.string.pref_section_ai_summary),
              icon = Icons.RoundedFilled.AutoAwesome,
              screen = AiIntegrationScreen,
            ),
          ),
      ).takeUnless { io.github.abhimanyuraj8252.ondalira.BuildConfig.IS_PLAY_STORE_BUILD },
      SettingsSection(
        title = stringResource(R.string.pref_section_advanced),
        pointId = "settings.section.advanced",
        items =
          listOf(
            SettingsDestination(
              title = stringResource(R.string.pref_advanced),
              summary =
                listOf(
                  stringResource(R.string.pref_section_app_language),
                  stringResource(R.string.pref_section_backup_restore),
                  stringResource(R.string.pref_section_mpv_config),
                ).joinToString(", "),
              icon = Icons.Alternatives.AdvancedSettings,
              screen = AdvancedPreferencesScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_codecs_title),
              summary = stringResource(R.string.pref_codecs_summary),
              icon = Icons.RoundedFilled.Memory,
              screen = CodecCapabilitiesScreen,
            ),
          ),
      ),
      SettingsSection(
        title = stringResource(R.string.pref_section_about),
        pointId = "settings.section.about",
        items =
          listOf(
            SettingsDestination(
              title = stringResource(R.string.pref_about_title),
              summary = stringResource(R.string.pref_about_summary),
              icon = Icons.RoundedFilled.Info,
              screen = AboutScreen,
            ),
            SettingsDestination(
              title = stringResource(R.string.pref_hall_of_fame_title),
              summary = stringResource(R.string.pref_hall_of_fame_summary),
              icon = Icons.RoundedFilled.Star,
              screen = HallOfFameScreen,
            ),
          ),
      ),
    )
  }
}

@Composable
private fun SettingsSearchEntry(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  val pillShape = SettingsLayout.tileShape
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .tvFocusHighlight(pillShape, focusedScale = 1.01f)
        .clip(pillShape)
        .clickable(onClick = onClick),
    shape = pillShape,
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
    tonalElevation = 0.dp,
  ) {
    Row(
      modifier =
        Modifier
          .ondaliraGlassSheen(pillShape, glass)
          .fillMaxWidth()
          .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // Accent glass circle, matching the Home top-bar search chip.
      Box(
        modifier =
          Modifier
            .size(36.dp)
            .background(
              Brush.verticalGradient(
                listOf(cs.primary.copy(alpha = 0.26f), cs.primary.copy(alpha = 0.12f)),
              ),
              CircleShape,
            ).border(0.85.dp, cs.primary.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.Search,
          contentDescription = null,
          modifier = Modifier.size(19.dp),
          tint = cs.primary,
        )
      }
      Spacer(modifier = Modifier.width(12.dp))
      Text(
        text = stringResource(R.string.settings_search_hint),
        modifier = Modifier.weight(1f),
        style =
          MaterialTheme.typography.bodyMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.02.sp,
          ),
        color = cs.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/** Reference-board icon colours: one restrained accent per destination. */
private fun settingsDestinationAccent(screen: Screen): Color =
  when (screen) {
    AppearancePreferencesScreen -> Color(0xFFFF8A75)
    LiquidGlassPreferencesScreen -> Color(0xFF35C4DC)
    PlayerPreferencesScreen -> Color(0xFF4FC3F7)
    AudioPreferencesScreen -> Color(0xFFB388FF)
    SubtitlesPreferencesScreen -> Color(0xFFFFB74D)
    DecoderPreferencesScreen -> Color(0xFF8B9DFF)
    PlayerControlsPreferencesScreen -> Color(0xFF4DB6AC)
    GesturePreferencesScreen -> Color(0xFFF48FB1)
    FoldersPreferencesScreen -> Color(0xFFFFCA28)
    SecureFolderSettingsScreen -> Color(0xFFEF5350)
    NetworkConfigurationPreferencesScreen -> Color(0xFF66BB6A)
    MediaServersPreferencesScreen -> Color(0xFF9575CD)
    RemoteControlScreen -> Color(0xFF26C6DA)
    DeviceSyncScreen -> Color(0xFF4FD3A5)
    AiIntegrationScreen -> Color(0xFFF06292)
    AdvancedPreferencesScreen -> Color(0xFF90A4AE)
    CodecCapabilitiesScreen -> Color(0xFF4FB3BF)
    AboutScreen -> Color(0xFF64B5F6)
    HallOfFameScreen -> Color(0xFFFFD54F)
    else -> Color(0xFF7FB3D5)
  }

/**
 * The one root destination row: accent icon chip, bold title, compact muted
 * summary, chevron. The single root row used by every grouped section.
 */
@Composable
private fun SettingsTileRowContent(
  tile: SettingsTile,
  isSelected: Boolean,
  showChevron: Boolean,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  val light = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.isLight
  // Reference accents are tuned for the dark board; deepen them on the cream
  // light canvas so icons keep contrast without changing hue.
  val accent = if (light) lerp(tile.accent, Color.Black, 0.24f) else tile.accent
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .heightIn(min = 72.dp)
        .padding(
          horizontal = SettingsLayout.rowHorizontalPadding,
          vertical = 12.dp,
        ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    // Lit accent chip: vertical gradient face + accent rim, the same material
    // language as the Home glass circles, tinted per destination. A flat
    // 14%-alpha square read dull in dark and glass mode.
    Box(
      modifier =
        Modifier
          .size(42.dp)
          .background(
            Brush.verticalGradient(
              if (isSelected) {
                listOf(
                  androidx.compose.ui.graphics.lerp(cs.primary, Color.White, 0.16f),
                  cs.primary,
                )
              } else {
                listOf(
                  accent.copy(alpha = if (light) 0.24f else 0.32f),
                  accent.copy(alpha = if (light) 0.12f else 0.16f),
                )
              },
            ),
            SettingsLayout.iconShape,
          ).border(
            BorderStroke(
              0.85.dp,
              Brush.verticalGradient(
                listOf(
                  (if (isSelected) cs.primary else accent).copy(alpha = 0.55f),
                  (if (isSelected) cs.primary else accent).copy(alpha = 0.25f),
                ),
              ),
            ),
            SettingsLayout.iconShape,
          ).ondaliraGlassSheen(SettingsLayout.iconShape),
      contentAlignment = Alignment.Center,
    ) {
      if (tile.useLogo) {
        io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(size = 28.dp)
      } else if (tile.icon != null) {
        Icon(
          imageVector = tile.icon,
          contentDescription = null,
          modifier = Modifier.size(22.dp),
          tint = if (isSelected) cs.onPrimary else accent,
        )
      }
    }
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = tile.title,
        style = OndaliraText.rowTitle,
        color = if (isSelected) cs.primary else cs.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = tile.summary,
        style = OndaliraText.rowSummary,
        color = cs.onSurfaceVariant,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
    }
    if (showChevron) {
      // Inset chevron well: one quiet circle at the row end instead of a
      // loose faint glyph, aligned on every row.
      Box(
        modifier =
          Modifier
            .size(28.dp)
            .background(
              io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.insetColor(),
              CircleShape,
            ).border(
              0.85.dp,
              io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
              CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.ChevronRight,
          contentDescription = null,
          modifier = Modifier.size(16.dp),
          tint = cs.onSurfaceVariant.copy(alpha = 0.9f),
        )
      }
    }
  }
}

/** Grouped list card: rows in one hairline-lined card, dividers inset to text. */
@Composable
private fun SettingsTileGroup(
  tiles: List<SettingsTile>,
  selectedScreen: Screen?,
  onTileClick: (SettingsTile) -> Unit,
) {
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  val shape = SettingsLayout.cardShape
  Surface(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(
          horizontal = SettingsLayout.horizontalMargin,
          vertical = SettingsLayout.cardVerticalPadding,
        ),
    shape = shape,
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(glass = glass),
    tonalElevation = 0.dp,
    shadowElevation = if (glass) 0.dp else 2.dp,
  ) {
    Column(modifier = Modifier.ondaliraGlassSheen(shape, glass).clip(shape)) {
      tiles.forEachIndexed { index, tile ->
        val isSelected = selectedScreen == tile.screen
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .tvFocusMemory(tile.screen)
              .semantics { selected = isSelected }
              .clickable { onTileClick(tile) },
        ) {
          SettingsTileRowContent(tile = tile, isSelected = isSelected, showChevron = true)
        }
        if (index < tiles.lastIndex) {
          HorizontalDivider(
            modifier = Modifier.padding(start = 68.dp, end = 14.dp),
            thickness = 0.85.dp,
            color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(glass = glass),
          )
        }
      }
    }
  }
}
