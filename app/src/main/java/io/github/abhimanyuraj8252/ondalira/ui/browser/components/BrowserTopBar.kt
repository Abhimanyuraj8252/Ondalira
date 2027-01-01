/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.components

import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraHeader
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.DarkMode
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAppWallpaperActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalThemeTransitionState
import io.github.abhimanyuraj8252.ondalira.ui.theme.onWallpaper
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDropdownMenu as DropdownMenu
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDropdownMenuItem as DropdownMenuItem

internal val BrowserHeaderCornerRadius = 14.dp
internal val BrowserHeaderShape =
  RoundedCornerShape(bottomStart = BrowserHeaderCornerRadius, bottomEnd = BrowserHeaderCornerRadius)

@Composable
internal fun browserHeaderColor(): Color =
  when {
    LocalAppWallpaperActive.current || io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current -> Color.Transparent
    MaterialTheme.colorScheme.background == Color.Black -> Color.Black
    else -> MaterialTheme.colorScheme.background
  }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun browserTopBarColors(containerColor: Color = browserHeaderColor()): TopAppBarColors =
  TopAppBarDefaults.topAppBarColors(
    containerColor = containerColor,
    titleContentColor = MaterialTheme.colorScheme.onSurface.onWallpaper(),
    navigationIconContentColor = MaterialTheme.colorScheme.onSurface.onWallpaper(),
    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant.onWallpaper(),
  )

private fun Modifier.browserTopBarFocus(enabled: Boolean = true): Modifier =
  tvFocusHighlight(CircleShape, enabled = enabled, focusedScale = 1.06f)

/**
 * Reference-board top-bar action: each icon in its own glass circle
 * (search / A-Z / bookmark / gear circles on the Four Modes and Liquid
 * Glass boards) — never one joined pill with dividers, which washed the
 * glyphs out in dark/glass mode. The circle is a lit material in every
 * mode: a vertical face gradient (bright top, settled bottom), a rim that
 * catches light at the top and quiets at the bottom, and in Liquid Glass
 * the shared optical sheen on top. Solid light/dark keep the same recipe
 * at opaque alpha, so the row reads identical in shape across modes and
 * only the material changes. Callers pass the full-ink tint (onSurface);
 * the muted secondary tint made the glyphs look grey and unfinished.
 */
@Composable
private fun TopBarActionChip(
  icon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon,
  contentDescription: String?,
  tint: Color,
) {
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val light = cs.background.luminance() >= 0.5f
  val base = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.actionChipColor(glass = glass)
  // Face gradient keeps the base alpha: in glass the circle stays genuinely
  // translucent over the backdrop instead of firming up into a solid disc.
  val faceTop = lerp(base, Color.White, if (light) 0.38f else 0.16f).copy(alpha = base.alpha)
  val faceBottom = lerp(base, Color.Black, if (light) 0.05f else 0.20f).copy(alpha = base.alpha)
  val rimTop =
    when {
      glass && !light -> Color.White.copy(alpha = 0.42f)
      glass -> Color.White.copy(alpha = 0.75f)
      light -> cs.outlineVariant.copy(alpha = 0.85f)
      else -> Color.White.copy(alpha = 0.28f)
    }
  val rimBottom =
    when {
      glass && !light -> Color.White.copy(alpha = 0.12f)
      glass -> cs.outline.copy(alpha = 0.45f)
      light -> cs.outlineVariant.copy(alpha = 0.55f)
      else -> cs.outlineVariant.copy(alpha = 0.45f)
    }
  Box(
    modifier =
      Modifier
        .size(41.dp)
        .background(Brush.verticalGradient(listOf(faceTop, faceBottom)), CircleShape)
        .border(
          BorderStroke(1.dp, Brush.verticalGradient(listOf(rimTop, rimBottom))),
          CircleShape,
        ).ondaliraGlassSheen(CircleShape, glass),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      icon,
      contentDescription = contentDescription,
      modifier = Modifier.size(22.dp),
      tint = tint,
    )
  }
}

/**
 * Section label strip directly under the unified Ondalira TopAppBar (matches Core Workspace
 * reference boards: colored icon + crisp bold screen title + optional trailing slot).
 */
@Composable
fun OndaliraSectionTitleRow(
  title: String,
  icon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon,
  modifier: Modifier = Modifier,
  iconTint: Color = MaterialTheme.colorScheme.primary,
  trailing: (@Composable RowScope.() -> Unit)? = null,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 14.dp, top = 6.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = iconTint,
      modifier = Modifier.size(27.dp),
    )
    androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(9.dp))
    Text(
      text = title,
      style =
        MaterialTheme.typography.headlineSmall.copy(
          fontWeight = FontWeight.ExtraBold,
          letterSpacing = (-0.3).sp,
        ),
      color = MaterialTheme.colorScheme.onSurface.onWallpaper(),
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    if (trailing != null) {
      trailing()
    }
  }
}

/**
 * Top-bar action matching the built-in [BrowserTopBar] actions (touch target, spacing, glass-circle chip,
 * TV focus), for screens that add their own actions via `additionalActions`.
 */
@Composable
fun BrowserTopBarActionButton(
  icon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon,
  contentDescription: String?,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  tint: Color = MaterialTheme.colorScheme.onSurface.onWallpaper(),
) {
  IconButton(
    onClick = onClick,
    modifier = modifier.size(46.dp).browserTopBarFocus(),
  ) {
    TopBarActionChip(icon = icon, contentDescription = contentDescription, tint = tint)
  }
}

/**
 * Unified top bar for browser screens that switches between normal and selection modes
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTopBar(
  title: String,
  isInSelectionMode: Boolean,
  selectedCount: Int,
  totalCount: Int,
  onCancelSelection: () -> Unit,
  modifier: Modifier = Modifier,
  onBackClick: (() -> Unit)? = null,
  onSortClick: (() -> Unit)? = null,
  onSearchClick: (() -> Unit)? = null,
  onRequestClick: (() -> Unit)? = null,
  onSettingsClick: (() -> Unit)? = null,
  onDeleteClick: (() -> Unit)? = null,
  onRenameClick: (() -> Unit)? = null,
  isSingleSelection: Boolean = false,
  onInfoClick: (() -> Unit)? = null,
  onShareClick: (() -> Unit)? = null,
  onPlayClick: (() -> Unit)? = null,
  onBlacklistClick: (() -> Unit)? = null,
  onSelectAll: (() -> Unit)? = null,
  onInvertSelection: (() -> Unit)? = null,
  onDeselectAll: (() -> Unit)? = null,
  preSearchActions: @Composable RowScope.() -> Unit = { },
  postSearchActions: @Composable RowScope.() -> Unit = { },
  additionalActions: @Composable RowScope.() -> Unit = { },
  titleTrailing: (@Composable RowScope.() -> Unit)? = null,
  onTitleLongPress: (() -> Unit)? = null,
  onTitleDoubleTap: (() -> Unit)? = null,
  onMoveToSecureClick: (() -> Unit)? = null,
  useRemoveIcon: Boolean = false,
  onRestoreClick: (() -> Unit)? = null,
  colors: TopAppBarColors? = null,
  forceHeadlineSmall: Boolean = false,
  customTitle: (@Composable () -> Unit)? = null,
) {
  val reducedMotion = AppMotion.shouldReduceMotion()
  val haptics = rememberAppHaptics()
  val toolbarColors = colors ?: browserTopBarColors()
  val contentColors = toolbarColors.copy(containerColor = Color.Transparent, scrolledContainerColor = Color.Transparent)
  AnimatedContent(
    targetState = isInSelectionMode,
    modifier = modifier.background(toolbarColors.containerColor, BrowserHeaderShape).ondaliraHeader(),
    transitionSpec = {
      val enter = fadeIn(tween(if (reducedMotion) 0 else 180))
      val exit = fadeOut(tween(if (reducedMotion) 0 else 100))
      if (reducedMotion) {
        (enter togetherWith exit).using(null)
      } else {
        ((enter + slideInVertically(tween(180)) { it / 10 }) togetherWith exit).using(null)
      }
    },
    label = "browserToolbarMode",
  ) { selectionMode ->
    val outgoing = selectionMode != isInSelectionMode
    val toolbarModifier =
      if (outgoing) {
        Modifier
          .clearAndSetSemantics { }
          .onPreviewKeyEvent { true }
          .pointerInput(Unit) {
            awaitPointerEventScope {
              while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
            }
          }
      } else {
        Modifier
      }
    if (selectionMode) {
      SelectionTopBar(
        selectedCount = selectedCount,
        totalCount = totalCount,
        onCancel = {
          onCancelSelection()
          if (selectedCount > 0) haptics.selection(false)
        },
        onDelete = onDeleteClick,
        onRename = onRenameClick,
        isSingleSelection = isSingleSelection,
        onInfo = onInfoClick,
        onShare = onShareClick,
        onPlay = onPlayClick,
        onBlacklist = onBlacklistClick,
        onSelectAll = onSelectAll,
        onInvertSelection = onInvertSelection,
        onDeselectAll = onDeselectAll,
        onMoveToSecure = onMoveToSecureClick,
        onRestore = onRestoreClick,
        modifier = toolbarModifier,
        useRemoveIcon = useRemoveIcon,
        colors = contentColors,
        additionalActions = additionalActions,
      )
    } else {
      NormalTopBar(
        title = title,
        onBackClick = onBackClick,
        onSortClick = onSortClick,
        onSearchClick = onSearchClick,
        onRequestClick = onRequestClick,
        onSettingsClick = onSettingsClick,
        preSearchActions = preSearchActions,
        postSearchActions = postSearchActions,
        additionalActions = additionalActions,
        titleTrailing = titleTrailing,
        modifier = toolbarModifier,
        onTitleLongPress = onTitleLongPress,
        onTitleDoubleTap = onTitleDoubleTap,
        colors = contentColors,
        forceHeadlineSmall = forceHeadlineSmall,
        customTitle = customTitle,
      )
    }
  }
}

/**
 * Normal mode top bar
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NormalTopBar(
  title: String,
  onBackClick: (() -> Unit)?,
  onSortClick: (() -> Unit)?,
  onSearchClick: (() -> Unit)?,
  onRequestClick: (() -> Unit)? = null,
  onSettingsClick: (() -> Unit)?,
  preSearchActions: @Composable RowScope.() -> Unit = { },
  postSearchActions: @Composable RowScope.() -> Unit = { },
  additionalActions: @Composable RowScope.() -> Unit,
  titleTrailing: (@Composable RowScope.() -> Unit)? = null,
  modifier: Modifier = Modifier,
  onTitleLongPress: (() -> Unit)?,
  onTitleDoubleTap: (() -> Unit)? = null,
  colors: TopAppBarColors,
  forceHeadlineSmall: Boolean = false,
  customTitle: (@Composable () -> Unit)? = null,
) {
  val preferences = koinInject<AppearancePreferences>()
  val darkMode by preferences.darkMode.collectAsState()
  val darkTheme = isSystemInDarkTheme()
  val themeTransition = LocalThemeTransitionState.current
  val coroutineScope = rememberCoroutineScope()
  val compactAppTitle = title == stringResource(R.string.app_name) &&
    androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp < 360

  // Track title bounds for animation position
  val titleBounds = remember { mutableStateOf(Rect.Zero) }

  // Helper function to toggle dark mode
  fun toggleDarkMode() {
    when (darkMode) {
      DarkMode.System ->
        if (darkTheme) {
          preferences.darkMode.set(DarkMode.Light)
        } else {
          preferences.darkMode.set(DarkMode.Dark)
        }
      DarkMode.Light -> preferences.darkMode.set(DarkMode.Dark)
      DarkMode.Dark -> preferences.darkMode.set(DarkMode.Gray)
      DarkMode.Gray -> preferences.darkMode.set(DarkMode.Light)
    }
  }

  val currentOnTitleLongPress by rememberUpdatedState(onTitleLongPress)
  val currentOnTitleDoubleTap by rememberUpdatedState(onTitleDoubleTap)
  val currentOnTitleTap by rememberUpdatedState(
    newValue = { localOffset: Offset ->
      if (themeTransition?.isAnimating != true) {
        val windowOffset =
          Offset(
            titleBounds.value.left + localOffset.x,
            titleBounds.value.top + localOffset.y,
          )
        themeTransition?.startTransition(windowOffset)
        coroutineScope.launch {
          delay(50)
          toggleDarkMode()
        }
      }
    },
  )

  TopAppBar(
    colors = colors,
    title = {
      if (customTitle != null) {
        customTitle()
      } else {
        val titleModifier =
          Modifier
            .onGloballyPositioned { coordinates ->
              titleBounds.value = coordinates.boundsInWindow()
            }.pointerInput(onTitleLongPress != null, onTitleDoubleTap != null) {
              // Keep an in-progress hold or double tap alive across callback/state updates.
              detectTapGestures(
                onTap = { currentOnTitleTap(it) },
                onDoubleTap =
                  if (onTitleDoubleTap != null) {
                    { currentOnTitleDoubleTap?.invoke() }
                  } else {
                    null
                  },
                onLongPress =
                  if (onTitleLongPress != null) {
                    { currentOnTitleLongPress?.invoke() }
                  } else {
                    null
                  },
              )
            }

        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            if (onBackClick == null) {
              Modifier.padding(start = 8.dp)
            } else {
              Modifier
            },
        ) {
          if (title == stringResource(R.string.app_name) && onBackClick == null &&
            androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 360) {
            io.github.abhimanyuraj8252.ondalira.presentation.components.OndaliraLogo(
              modifier = Modifier.padding(end = 10.dp),
              size = 40.dp,
            )
          }
          Box(
            modifier =
              Modifier
                .weight(1f, fill = false)
                .heightIn(min = 48.dp)
                .then(titleModifier),
            contentAlignment = Alignment.CenterStart,
          ) {
            Text(
              title,
              // Match the Profile hero title: headline styles use the app's bundled
              // expressive Google Sans Flex variable-display cut (or the user's chosen
              // display font), without overriding accessibility or language fallbacks.
              style =
                when {
                  compactAppTitle -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold)
                  forceHeadlineSmall -> MaterialTheme.typography.headlineSmallEmphasized.copy(fontWeight = FontWeight.ExtraBold)
                  else -> MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold)
                },
              color = MaterialTheme.colorScheme.onSurface.onWallpaper(),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
          }
          if (titleTrailing != null) {
            Row(
              modifier = Modifier.padding(start = 12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              titleTrailing()
            }
          }
        }
      }
    },
    navigationIcon = {
      if (onBackClick != null) {
        IconButton(
          onClick = onBackClick,
          modifier = Modifier.padding(start = 4.dp).size(46.dp).browserTopBarFocus(),
        ) {
          TopBarActionChip(
            icon = Icons.RoundedFilled.ArrowBack,
            contentDescription = stringResource(R.string.back),
            tint = MaterialTheme.colorScheme.onSurface.onWallpaper(),
          )
        }
      }
    },
    actions = {
      preSearchActions()
      if (onRequestClick != null) {
        IconButton(
          onClick = onRequestClick,
          modifier = Modifier.size(46.dp).browserTopBarFocus(),
        ) {
          TopBarActionChip(
            icon = Icons.RoundedFilled.Seerr,
            contentDescription =
              androidx.compose.ui.res.stringResource(
                io.github.abhimanyuraj8252.ondalira.R.string.seerr_discover,
              ),
            tint = MaterialTheme.colorScheme.onSurface.onWallpaper(),
          )
        }
      }
      if (onSearchClick != null) {
        IconButton(
          onClick = onSearchClick,
          modifier = Modifier.size(46.dp).browserTopBarFocus(),
        ) {
          TopBarActionChip(
            icon = Icons.RoundedFilled.Search,
            contentDescription =
              androidx.compose.ui.res.stringResource(
                io.github.abhimanyuraj8252.ondalira.R.string.settings_search_title,
              ),
            tint = MaterialTheme.colorScheme.onSurface.onWallpaper(),
          )
        }
      }
      postSearchActions()
      if (onSortClick != null) {
        IconButton(
          onClick = onSortClick,
          modifier = Modifier.size(46.dp).browserTopBarFocus(),
        ) {
          TopBarActionChip(
            icon = Icons.RoundedFilled.SortByAlpha,
            contentDescription = stringResource(R.string.sort),
            tint = MaterialTheme.colorScheme.onSurface.onWallpaper(),
          )
        }
      }
      additionalActions()
      if (onSettingsClick != null) {
        IconButton(
          onClick = onSettingsClick,
          modifier = Modifier.padding(end = 4.dp).size(46.dp).browserTopBarFocus(),
        ) {
          TopBarActionChip(
            icon = Icons.RoundedFilled.Settings,
            contentDescription =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_settings),
            tint = MaterialTheme.colorScheme.onSurface.onWallpaper(),
          )
        }
      }
    },
    modifier = modifier,
  )
}

/**
 * Selection mode top bar
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
  selectedCount: Int,
  totalCount: Int,
  onCancel: () -> Unit,
  onDelete: (() -> Unit)?,
  onRename: (() -> Unit)?,
  isSingleSelection: Boolean,
  onInfo: (() -> Unit)?,
  onShare: (() -> Unit)?,
  onPlay: (() -> Unit)?,
  onBlacklist: (() -> Unit)?,
  onSelectAll: (() -> Unit)?,
  onInvertSelection: (() -> Unit)?,
  onDeselectAll: (() -> Unit)?,
  modifier: Modifier = Modifier,
  useRemoveIcon: Boolean = false,
  onMoveToSecure: (() -> Unit)? = null,
  onRestore: (() -> Unit)? = null,
  colors: TopAppBarColors,
  additionalActions: @Composable RowScope.() -> Unit = { },
) {
  var showDropdown by remember { mutableStateOf(false) }
  val wallpaperActive = LocalAppWallpaperActive.current
  val haptics = rememberAppHaptics()
  val reducedMotion = AppMotion.shouldReduceMotion()
  val selectionDropdownShape = RoundedCornerShape(16.dp)
  val selectionActionCount = listOfNotNull(onSelectAll, onInvertSelection).size + 1

  TopAppBar(
    colors = colors,
    title = {
      Box {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          modifier =
            Modifier
              .clip(selectionDropdownShape)
              .background(
                MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (wallpaperActive) 0.78f else 1f),
              ).border(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (wallpaperActive) 0.5f else 0.35f),
                selectionDropdownShape,
              ).tvFocusHighlight(selectionDropdownShape, focusedScale = 1.02f)
              .clickable { showDropdown = true }
              .padding(horizontal = 10.dp, vertical = 8.dp),
        ) {
          Box(Modifier.weight(1f, fill = false)) {
            Text(
              stringResource(R.string.selected_items, totalCount, totalCount),
              style = MaterialTheme.typography.titleMedium,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.alpha(0f).clearAndSetSemantics { },
            )
            AnimatedContent(
              targetState = selectedCount,
              transitionSpec = {
                if (reducedMotion) {
                  (fadeIn(tween(0)) togetherWith fadeOut(tween(0))).using(null)
                } else {
                  val direction = if (targetState > initialState) 1 else -1
                  (
                    (fadeIn(tween(160)) + slideInVertically(tween(160)) { it * direction / 3 }) togetherWith
                      (fadeOut(tween(100)) + slideOutVertically(tween(100)) { -it * direction / 3 })
                  ).using(null)
                }
              },
              label = "selectionCount",
            ) { count ->
              Text(
                stringResource(R.string.selected_items, count, totalCount),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary.onWallpaper(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
          Icon(
            Icons.RoundedFilled.ArrowDropDown,
            contentDescription = stringResource(R.string.selection_options),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.primary.onWallpaper(),
          )
        }
        DropdownMenu(
          expanded = showDropdown,
          onDismissRequest = { showDropdown = false },
          offset = DpOffset(0.dp, 8.dp),
          modifier = Modifier.widthIn(min = 208.dp, max = 300.dp),
        ) {
          if (onSelectAll != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.select_all)) },
              index = 0,
              itemCount = selectionActionCount,
              onClick = {
                onSelectAll()
                if (selectedCount != totalCount) haptics.selection(true)
                showDropdown = false
              },
            )
          }
          if (onInvertSelection != null) {
            DropdownMenuItem(
              text = { Text(stringResource(R.string.invert_selection)) },
              index = if (onSelectAll != null) 1 else 0,
              itemCount = selectionActionCount,
              onClick = {
                onInvertSelection()
                if (totalCount > 0) haptics.confirm()
                showDropdown = false
              },
            )
          }
          DropdownMenuItem(
            text = { Text(stringResource(R.string.deselect_all)) },
            index = (if (onSelectAll != null) 1 else 0) + (if (onInvertSelection != null) 1 else 0),
            itemCount = selectionActionCount,
            onClick = {
              if (onDeselectAll != null) {
                onDeselectAll()
                if (selectedCount > 0) haptics.selection(false)
              } else {
                // onCancel already plays the deselect haptic.
                onCancel()
              }
              showDropdown = false
            },
          )
        }
      }
    },
    actions = {
      additionalActions()
      if (onRestore != null) {
        IconButton(
          onClick = onRestore,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(),
        ) {
          Icon(
            Icons.RoundedFilled.Restore,
            contentDescription = stringResource(R.string.secure_folder_restore),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.secondary.onWallpaper(),
          )
        }
      }
      // Play icon
      if (onPlay != null) {
        IconButton(
          onClick = onPlay,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(),
        ) {
          Icon(
            Icons.RoundedFilled.PlayArrow,
            contentDescription =
              androidx.compose.ui.res
                .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_play),
            modifier = Modifier.size(28.dp),
            tint = MaterialTheme.colorScheme.primary.onWallpaper(),
          )
        }
      }

      // Rename icon
      if (onRename != null) {
        IconButton(
          onClick = onRename,
          enabled = isSingleSelection,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(enabled = isSingleSelection),
        ) {
          Icon(
            Icons.RoundedFilled.DriveFileRenameOutline,
            contentDescription = stringResource(R.string.rename),
            modifier = Modifier.size(24.dp),
            tint =
              if (isSingleSelection) {
                MaterialTheme.colorScheme.secondary
              } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
              },
          )
        }
      }

      if (onInfo != null) {
        val infoEnabled = selectedCount > 0
        IconButton(
          onClick = onInfo,
          enabled = infoEnabled,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(enabled = infoEnabled),
        ) {
          Icon(
            Icons.RoundedFilled.Info,
            contentDescription = stringResource(R.string.info),
            modifier = Modifier.size(24.dp),
            tint =
              if (infoEnabled) {
                MaterialTheme.colorScheme.secondary.onWallpaper()
              } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
              },
          )
        }
      }

      // Share icon
      if (onShare != null) {
        IconButton(
          onClick = onShare,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(),
        ) {
          Icon(
            Icons.RoundedFilled.Share,
            contentDescription = stringResource(R.string.generic_share),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.secondary.onWallpaper(),
          )
        }
      }

      // Move to Secure Folder icon
      if (onMoveToSecure != null) {
        IconButton(
          onClick = onMoveToSecure,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(),
        ) {
          Icon(
            Icons.RoundedFilled.Lock,
            contentDescription = stringResource(R.string.secure_folder_move_to),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.secondary.onWallpaper(),
          )
        }
      }

      // Blacklist icon
      if (onBlacklist != null) {
        IconButton(
          onClick = onBlacklist,
          modifier = Modifier.padding(horizontal = 1.dp).browserTopBarFocus(),
        ) {
          Icon(
            Icons.RoundedFilled.Block,
            contentDescription = stringResource(R.string.pref_folders_blacklist),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.secondary.onWallpaper(),
          )
        }
      }

      // Delete/Remove icon
      if (onDelete != null) {
        IconButton(
          onClick = onDelete,
          modifier = Modifier.padding(horizontal = 2.dp).browserTopBarFocus(),
        ) {
          Icon(
            imageVector = if (useRemoveIcon) Icons.RoundedFilled.RemoveCircle else Icons.RoundedFilled.Delete,
            contentDescription = stringResource(R.string.delete),
            modifier = Modifier.size(24.dp),
            tint = MaterialTheme.colorScheme.error,
          )
        }
      }
    },
    modifier = modifier,
  )
}
