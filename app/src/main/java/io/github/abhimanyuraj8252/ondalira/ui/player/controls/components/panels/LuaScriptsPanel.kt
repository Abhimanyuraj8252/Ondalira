/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.panels

import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.TrackShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaRuntimeStatusCard
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptToggleCard
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptsEmptyState
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptsLoadingState
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaSelectionFootnote
import io.github.abhimanyuraj8252.ondalira.ui.lua.rememberLuaScriptsCatalog
import io.github.abhimanyuraj8252.ondalira.ui.lua.toggleLuaScriptSelection
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import org.koin.compose.koinInject

@Composable
fun LuaScriptsPanel(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val preferences = koinInject<AdvancedPreferences>()
  val enableLuaScripts by preferences.enableLuaScripts.collectAsState()
  val mpvConfStorageLocation by preferences.mpvConfStorageUri.collectAsState()
  val selectedScripts by preferences.selectedLuaScripts.collectAsState()
  val catalog =
    rememberLuaScriptsCatalog(
      storageUri = mpvConfStorageLocation,
      selectedScripts = selectedScripts,
      onSelectionPruned = preferences.selectedLuaScripts::set,
    )
  val enabledScriptsCount = selectedScripts.count { it in catalog.availableScripts }
  val scriptsListEnabled = enableLuaScripts && mpvConfStorageLocation.isNotBlank()

  PlaybackPanel(
    onDismissRequest = onDismissRequest,
    modifier = modifier,
    header = {
      PlaybackPanelHeader(
        title = stringResource(R.string.pref_section_scripts),
        onDismissRequest = onDismissRequest,
      )
    },
  ) {
    Column(
      modifier =
        Modifier
          .padding(MaterialTheme.spacing.medium)
          .imePadding(),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LuaRuntimeStatusCard(
        enabled = enableLuaScripts,
        hasStorageLocation = mpvConfStorageLocation.isNotBlank(),
        enabledScriptsCount = enabledScriptsCount,
        availableScriptsCount = catalog.availableScripts.size,
        onEnabledChange = preferences.enableLuaScripts::set,
        shape = TrackShape,
      )

      when {
        catalog.isLoading -> {
          LuaScriptsLoadingState()
        }
        mpvConfStorageLocation.isBlank() -> {
          LuaScriptsEmptyState(
            title = stringResource(R.string.lua_no_mpv_folder),
            summary = "Choose an MPV config folder in Advanced settings, then open this panel again to manage scripts.",
          )
        }
        catalog.availableScripts.isEmpty() -> {
          LuaScriptsEmptyState(
            title = stringResource(R.string.lua_no_scripts_found),
            summary = "Put your .lua or .js files inside the MPV scripts folder to manage them here.",
          )
        }
        else -> {
          catalog.availableScripts.forEach { scriptName ->
            LuaScriptToggleCard(
              scriptName = scriptName,
              shape = TrackShape,
              selected = selectedScripts.contains(scriptName),
              controlsEnabled = scriptsListEnabled,
              onToggle = { toggleLuaScriptSelection(preferences, scriptName) },
            )
          }
        }
      }

      Box(Modifier.padding(top = MaterialTheme.spacing.medium)) {
        LuaSelectionFootnote()
      }
    }
  }
}
