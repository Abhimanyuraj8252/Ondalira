/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.fab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingActionButtonMenuScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.ToggleFloatingActionButtonDefaults
import androidx.compose.material3.ToggleFloatingActionButtonDefaults.animateIcon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon

/**
 * Bottom-end FAB with an optional expanding menu — the only way screens
 * place a [FloatingActionButtonMenu].
 *
 * A menu with no items must never be composed: Material3's menu layout
 * then drops the button at the top-start of the page instead of the
 * bottom-end, which is how the Music Playlists "New Playlist" button
 * ended up as a brown primaryContainer box (white +) sitting over the
 * Ondalira logo in the header, while Folders — which renders its own
 * FAB and skips this one — looked correct. The same empty-menu state
 * happens on every quick-play page when direct-play mode is on (menu
 * items are not composed then), so those pages showed the box too.
 *
 * With [hasMenuItems] false the button is placed standalone at the exact
 * same bottom-end anchor the menu button uses ([FabPlacement.overlayButton]
 * accounts for the menu's internal spacing).
 *
 * The menu anchors itself inside its own full-size overlay instead of
 * relying on a parent `BoxScope.align`: Music composed its FAB inside the
 * Scaffold content lambda (the outer Box was only a lexical receiver), so
 * Scaffold — which ignores Box parent data — placed the button at the
 * top-start of the screen, over the logo and into the status bar, on every
 * Music tab. A self-anchoring overlay lands bottom-end (above the bottom
 * navigation / mini player via [FabPlacement]) no matter which layout
 * parent composes it, and the empty overlay area passes touches through
 * to the list underneath.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppFabMenu(
  expanded: Boolean,
  hasMenuItems: Boolean,
  button: @Composable () -> Unit,
  content: @Composable FloatingActionButtonMenuScope.() -> Unit,
) {
  Box(
    modifier = Modifier.fillMaxSize(),
    contentAlignment = Alignment.BottomEnd,
  ) {
    if (hasMenuItems) {
      FloatingActionButtonMenu(
        modifier = FabPlacement.overlayMenu(),
        expanded = expanded,
        button = button,
        content = content,
      )
    } else {
      Box(modifier = FabPlacement.overlayButton()) {
        button()
      }
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppToggleFab(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (checkedProgress: Float) -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  ToggleFloatingActionButton(
    checked = checked,
    onCheckedChange = onCheckedChange,
    // Quiet container colour at rest (no solid coral/red block over the list); full primary
    // only while the menu is expanded/checked.
    containerColor = ToggleFloatingActionButtonDefaults.containerColor(cs.primaryContainer, cs.primary),
    modifier = modifier,
  ) {
    content(checkedProgress)
  }
}

@Composable
internal fun AppToggleFabIcon(
  imageVector: AppIcon,
  checkedProgress: Float,
  contentDescription: String? = null,
  enabled: Boolean = true,
) {
  Icon(
    imageVector = imageVector,
    contentDescription = contentDescription,
    tint =
      if (checkedProgress > 0.5f) {
        MaterialTheme.colorScheme.onPrimary
      } else {
        MaterialTheme.colorScheme.onPrimaryContainer
      },
    modifier = Modifier.animateIcon({ if (enabled) checkedProgress else 0f }),
  )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FloatingActionButtonMenuScope.AppFabMenuItem(
  onClick: () -> Unit,
  text: @Composable () -> Unit,
  icon: @Composable () -> Unit,
  modifier: Modifier = Modifier,
) {
  FloatingActionButtonMenuItem(
    onClick = onClick,
    text = text,
    icon = icon,
    modifier = modifier,
  )
}

