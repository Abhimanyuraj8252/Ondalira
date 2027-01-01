/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.theme.AlternatingHeadingText
import app.gyrolet.mpvrx.ui.theme.LocalAppWallpaperActive
import app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive
import app.gyrolet.mpvrx.ui.theme.ondaliraHeader
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.LocalShowSettingsBackArrow
import app.gyrolet.mpvrx.ui.utils.navigateTo

/** Reserves mini-player clearance inside scrolling content, not around the whole page. */
interface ScrollableSettingsScreen : Screen

@Composable
internal fun settingsContentPadding(padding: PaddingValues = PaddingValues(0.dp)): PaddingValues {
  val direction = LocalLayoutDirection.current
  val clearance = if (LocalPlayerSettingsPanel.current) 0.dp else LocalNavigationBarHeight.current
  val navBarBottom =
    if (LocalPlayerSettingsPanel.current) {
      0.dp
    } else {
      WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    }
  return PaddingValues(
    start = padding.calculateStartPadding(direction),
    top = padding.calculateTopPadding(),
    end = padding.calculateEndPadding(direction),
    bottom = padding.calculateBottomPadding() + clearance + navBarBottom,
  )
}

@Composable
internal fun Modifier.settingsScaffoldPadding(padding: PaddingValues): Modifier {
  val direction = LocalLayoutDirection.current
  return this.padding(
    start = padding.calculateStartPadding(direction),
    top = padding.calculateTopPadding(),
    end = padding.calculateEndPadding(direction),
  )
}

@Composable
internal fun settingsContentWindowInsets(): WindowInsets =
  if (LocalPlayerSettingsPanel.current) WindowInsets(0, 0, 0, 0) else ScaffoldDefaults.contentWindowInsets

/** Clean Material-inspired settings top bar matching approved Appearance & System boards. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsTopAppBar(
  title: String,
  onBack: () -> Unit,
  titleModifier: Modifier = Modifier,
  onClose: (() -> Unit)? = null,
  windowInsets: WindowInsets = TopAppBarDefaults.windowInsets,
  extraActions: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {},
) {
  if (LocalPlayerSettingsPanel.current) return
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val wallpaper = LocalAppWallpaperActive.current
  val barContainerColor = if (wallpaper || glass) Color.Transparent else cs.background
  TopAppBar(
    modifier = Modifier.ondaliraHeader(),
    colors =
      TopAppBarDefaults.topAppBarColors(
        containerColor = barContainerColor,
        scrolledContainerColor = if (wallpaper || glass) Color.Transparent else cs.surfaceContainerLow,
      ),
    title = {
      // Alternating word colors when the user turned them on; plain otherwise.
      AlternatingHeadingText(
        modifier = titleModifier,
        text = title,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        style = app.gyrolet.mpvrx.ui.theme.OndaliraText.pageTitle,
        color = cs.onSurface,
      )
    },
    navigationIcon = {
      if (onClose == null && LocalShowSettingsBackArrow.current) {
        // Same glass-circle chip as Home/Preferences root chrome.
        app.gyrolet.mpvrx.ui.browser.components.BrowserTopBarActionButton(
          icon = Icons.RoundedFilled.ArrowBack,
          contentDescription = stringResource(R.string.back),
          onClick = onBack,
          modifier = Modifier.padding(start = 4.dp),
        )
      }
    },
    actions = {
      extraActions()
      val stack = LocalBackStack.current
      if (onClose == null && stack.lastOrNull() != SettingsSearchScreen && LocalShowSettingsBackArrow.current) {
        app.gyrolet.mpvrx.ui.browser.components.BrowserTopBarActionButton(
          icon = Icons.RoundedFilled.Search,
          contentDescription = stringResource(R.string.settings_search_title),
          onClick = { stack.navigateTo(SettingsSearchScreen) },
          modifier = Modifier.padding(end = 4.dp),
        )
      }
      if (onClose != null) {
        app.gyrolet.mpvrx.ui.browser.components.BrowserTopBarActionButton(
          icon = Icons.RoundedFilled.Close,
          contentDescription = stringResource(R.string.ui_close),
          onClick = onClose,
          modifier = Modifier.padding(end = 4.dp),
        )
      }
    },
    windowInsets = windowInsets,
  )
}
