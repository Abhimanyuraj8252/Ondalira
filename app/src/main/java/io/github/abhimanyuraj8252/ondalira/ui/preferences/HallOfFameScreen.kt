/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable

@Serializable
object HallOfFameScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val stack = LocalBackStack.current
    Scaffold(containerColor = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls.pageColor(), topBar = { SettingsTopAppBar("Hall of Fame", { stack.popSafely() }) }) { padding ->
      androidx.compose.foundation.lazy.LazyColumn(
        modifier = Modifier.settingsScaffoldPadding(padding),
        contentPadding = settingsContentPadding(PaddingValues(16.dp)),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Surface(color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(), border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(), shape = MaterialTheme.shapes.large) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text("ONDALIRA", style = MaterialTheme.typography.labelLarge)
              Text("Community credits", style = MaterialTheme.typography.headlineSmall)
              if (honorees.isEmpty()) Text("No contributors have been featured yet.")
            }
          }
        }
        items(honorees.size) { index ->
          val (name, contribution) = honorees[index]
          ListItem(supportingContent = { Text(contribution) }) { Text(name) }
        }
      }
    }
  }
}

// Curated locally. Each entry pairs a public display name with a contribution.
private val honorees = listOf<Pair<String, String>>()
