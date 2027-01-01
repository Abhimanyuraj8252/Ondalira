/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraHeader
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.browser.fab.FabPlacement
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaRuntimeStatusCard
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptToggleCard
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptsEmptyState
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaScriptsLoadingState
import io.github.abhimanyuraj8252.ondalira.ui.lua.LuaSelectionFootnote
import io.github.abhimanyuraj8252.ondalira.ui.lua.rememberLuaScriptsCatalog
import io.github.abhimanyuraj8252.ondalira.ui.lua.resolveLuaScriptsDir
import io.github.abhimanyuraj8252.ondalira.ui.lua.shareLuaScriptFile
import io.github.abhimanyuraj8252.ondalira.ui.lua.toggleLuaScriptSelection
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppConnectedShapeTokens
import io.github.abhimanyuraj8252.ondalira.ui.theme.ConnectedLayout
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberConnectedShape
import io.github.abhimanyuraj8252.ondalira.ui.theme.spacing
import io.github.abhimanyuraj8252.ondalira.ui.tv.tvContentFocus
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalRootBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import java.io.File
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast

@Serializable
object LuaScriptsScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val resources = androidx.compose.ui.platform.LocalResources.current
    val backStack = LocalBackStack.current
    val editorBackStack = LocalRootBackStack.current ?: backStack
    val preferences = koinInject<AdvancedPreferences>()
    val mpvConfStorageLocation by preferences.mpvConfStorageUri.collectAsState()
    val selectedScripts by preferences.selectedLuaScripts.collectAsState()
    val enableLuaScripts by preferences.enableLuaScripts.collectAsState()
    val catalog =
      rememberLuaScriptsCatalog(
        storageUri = mpvConfStorageLocation,
        selectedScripts = selectedScripts,
        onSelectionPruned = preferences.selectedLuaScripts::set,
        refreshKey = editorBackStack.size to backStack.size,
      )
    val enabledScriptsCount = selectedScripts.count { it in catalog.availableScripts }
    val scriptsListEnabled = enableLuaScripts && mpvConfStorageLocation.isNotBlank()

    fun shareScript(scriptName: String) {
      if (mpvConfStorageLocation.isBlank()) {
        Toast
          .makeText(
            context,
            resources.getString(R.string.ui_no_storage_location_configured),
            Toast.LENGTH_SHORT,
          ).show()
        return
      }

      runCatching {
        val scriptFile =
          resolveLuaScriptsDir(context, mpvConfStorageLocation)
            ?.listFiles()
            ?.firstOrNull { it.isFile && it.name == scriptName }

        if (scriptFile != null) {
          val cacheFile = File(context.cacheDir, scriptName)
          context.contentResolver.openInputStream(scriptFile.uri)?.use { input ->
            cacheFile.outputStream().use { output -> input.copyTo(output) }
          }
          shareLuaScriptFile(context, scriptName, cacheFile)
        } else {
          Toast
            .makeText(
              context,
              resources.getString(R.string.ui_script_file_not_found),
              Toast.LENGTH_SHORT,
            ).show()
        }
      }.onFailure { error ->
        Toast
          .makeText(
            context,
            resources.getString(
              R.string.toast_error_sharing_script,
              error.message ?: resources.getString(R.string.generic_unknown_error),
            ),
            Toast.LENGTH_LONG,
          ).show()
      }
    }

    Scaffold(
      containerColor = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls.pageColor(),
      contentWindowInsets = FabPlacement.scaffoldInsets(),
      topBar = {
        TopAppBar(
          modifier = androidx.compose.ui.Modifier.ondaliraHeader(),
          title = {
            Text(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.pref_section_scripts),
              style = MaterialTheme.typography.headlineSmall,
            )
          },
          navigationIcon = {
            IconButton(onClick = { backStack.popSafely() }) {
              Icon(
                imageVector = Icons.RoundedFilled.ArrowBack,
                contentDescription =
                  androidx.compose.ui.res
                    .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.back),
              )
            }
          },
        )
      },
      floatingActionButton = {
        FloatingActionButton(
          onClick = { editorBackStack.navigateTo(LuaScriptEditorScreen(scriptName = null)) },
          containerColor = MaterialTheme.colorScheme.primary,
          modifier = FabPlacement.scaffoldButton(),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Add,
            contentDescription =
              androidx.compose.ui.res.stringResource(
                io.github.abhimanyuraj8252.ondalira.R.string.ui_create_new_script,
              ),
            tint = MaterialTheme.colorScheme.onPrimary,
          )
        }
      },
    ) { padding ->
      LazyColumn(
        modifier =
          Modifier
            .fillMaxSize()
            .tvContentFocus()
            .settingsScaffoldPadding(padding),
        contentPadding =
          settingsContentPadding(
            PaddingValues(
              start = MaterialTheme.spacing.medium,
              top = MaterialTheme.spacing.medium,
              end = MaterialTheme.spacing.medium,
              // Extra clearance so the FAB doesn't overlap the last item
              bottom = MaterialTheme.spacing.medium + 80.dp,
            ),
          ),
        verticalArrangement = Arrangement.spacedBy(AppConnectedShapeTokens.spacing),
      ) {
        item {
          LuaRuntimeStatusCard(
            enabled = enableLuaScripts,
            hasStorageLocation = mpvConfStorageLocation.isNotBlank(),
            enabledScriptsCount = enabledScriptsCount,
            availableScriptsCount = catalog.availableScripts.size,
            onEnabledChange = preferences.enableLuaScripts::set,
            shape = rememberConnectedShape(0, catalog.availableScripts.size + 1, ConnectedLayout.Vertical),
          )
        }

        when {
          catalog.isLoading -> {
            item {
              LuaScriptsLoadingState()
            }
          }
          mpvConfStorageLocation.isBlank() -> {
            item {
              LuaScriptsEmptyState(
                title = stringResource(R.string.lua_no_mpv_folder),
                summary = "Choose an MPV config folder in Advanced settings to browse and manage scripts.",
              )
            }
          }
          catalog.availableScripts.isEmpty() -> {
            item {
              LuaScriptsEmptyState(
                title = stringResource(R.string.lua_no_scripts_found),
                summary = "Put your .lua or .js files inside the MPV scripts folder to manage them here.",
              )
            }
          }
          else -> {
            itemsIndexed(catalog.availableScripts, key = { _, name -> name }) { index, scriptName ->
              LuaScriptToggleCard(
                scriptName = scriptName,
                shape = rememberConnectedShape(index + 1, catalog.availableScripts.size + 1, ConnectedLayout.Vertical),
                selected = selectedScripts.contains(scriptName),
                controlsEnabled = scriptsListEnabled,
                onToggle = { toggleLuaScriptSelection(preferences, scriptName) },
                trailingContent = {
                  IconButton(onClick = { shareScript(scriptName) }) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Share,
                      contentDescription =
                        androidx.compose.ui.res.stringResource(
                          io.github.abhimanyuraj8252.ondalira.R.string.generic_share,
                        ),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                  IconButton(onClick = { editorBackStack.navigateTo(LuaScriptEditorScreen(scriptName = scriptName)) }) {
                    Icon(
                      imageVector = Icons.RoundedFilled.Edit,
                      contentDescription =
                        androidx.compose.ui.res
                          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_edit),
                      tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                  }
                },
              )
            }
          }
        }

        item {
          Column(
            verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacing.small),
          ) {
            LuaSelectionFootnote()
          }
        }
      }
    }
  }
}
