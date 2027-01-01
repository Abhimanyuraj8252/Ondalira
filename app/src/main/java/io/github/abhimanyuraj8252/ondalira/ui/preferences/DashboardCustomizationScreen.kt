// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
object DashboardCustomizationScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val appearance = koinInject<AppearancePreferences>()
    val prefs = remember { context.getSharedPreferences("ondalira_dashboard", Context.MODE_PRIVATE) }

    val showMusic by appearance.showMusicTab.collectAsState()
    val showNetwork by appearance.showNetworkTab.collectAsState()
    val showJellyfin by appearance.showJellyfinTab.collectAsState()
    val showProfile by appearance.showProfileTab.collectAsState()
    val showPluginsShortcut by appearance.showPluginsShortcut.collectAsState()
    var localOnlyMode by remember { mutableStateOf(prefs.getBoolean("local_only_mode", false)) }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = "Personal Dashboard",
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.GridView,
              title = "Personal Dashboard",
              summary = "Choose which tabs you see, or go fully local-only for distraction-free viewing.",
              category = "Power · Layout",
              accentKey = "dashboard grid",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf(if (localOnlyMode) "Local-only on" else "Online tabs allowed"),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("DASHBOARD LAYOUT", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                Text(
                  "Show or hide main navigation tabs, enable quick plugin toolbar access, or toggle Local-Only mode to hide online areas.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
                OutlinedButton(
                  onClick = {
                    appearance.showMusicTab.set(true)
                    appearance.showNetworkTab.set(false)
                    appearance.showJellyfinTab.set(false)
                    appearance.showProfileTab.set(true)
                    appearance.showPluginsShortcut.set(true)
                    localOnlyMode = false
                    prefs.edit().putBoolean("local_only_mode", false).apply()
                    AppToast.makeText(context, "Dashboard reset to default", AppToast.LENGTH_SHORT).show()
                  },
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                ) { Text("Restore Default Layout") }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Visible Tabs", position = PreferenceSectionPosition.First) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = showMusic,
                onValueChange = { appearance.showMusicTab.set(it) },
                title = { Text("Music Tab") },
                summary = { Text("Local albums, artists, playlists & lyrics") },
              )
              SwitchPreference(
                value = showNetwork,
                onValueChange = {
                  if (!localOnlyMode || !it) {
                    appearance.showNetworkTab.set(it)
                  } else {
                    AppToast.makeText(context, "Turn off Local-Only Mode first", AppToast.LENGTH_SHORT).show()
                  }
                },
                title = { Text("Network Tab") },
                summary = { Text("SMB, FTP, WebDAV, IPTV & Play Link") },
              )
              SwitchPreference(
                value = showJellyfin,
                onValueChange = {
                  if (!localOnlyMode || !it) {
                    appearance.showJellyfinTab.set(it)
                  } else {
                    AppToast.makeText(context, "Turn off Local-Only Mode first", AppToast.LENGTH_SHORT).show()
                  }
                },
                title = { Text("Jellyfin Tab") },
                summary = { Text("Self-hosted media server library") },
              )
              SwitchPreference(
                value = showProfile,
                onValueChange = { appearance.showProfileTab.set(it) },
                title = { Text("Profile Tab") },
                summary = { Text("Watch stats, recents, playlists & snapshots") },
              )
            }
          }

          item { PreferenceSectionHeader(title = "Privacy & Shortcuts", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = localOnlyMode,
                onValueChange = { enabled ->
                  localOnlyMode = enabled
                  prefs.edit().putBoolean("local_only_mode", enabled).apply()
                  if (enabled) {
                    appearance.showNetworkTab.set(false)
                    appearance.showJellyfinTab.set(false)
                  }
                },
                title = { Text("Local-Only Mode") },
                summary = { Text("Hides Network and Jellyfin tabs for distraction-free offline viewing") },
              )
              SwitchPreference(
                value = showPluginsShortcut,
                onValueChange = { appearance.showPluginsShortcut.set(it) },
                title = { Text("Plugins Toolbar Shortcut") },
                summary = { Text("Shows quick Plugins icon in folder toolbar") },
              )
            }
          }
        }
      }
    }
  }
}
