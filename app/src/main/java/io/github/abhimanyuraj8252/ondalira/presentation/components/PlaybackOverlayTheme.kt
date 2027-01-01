// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalKyantPlayerBackdrop
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.LocalPlayerGlassSurfaceActive
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.playerGlassSurface
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.playerGlassSurfaceEnabled
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.panels.PlaybackPanelHeader
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusGroup
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion

// Keep video overlays readable over bright frames, independent of the library theme.
internal val LocalPlaybackSheets = staticCompositionLocalOf { false }
internal val LocalOverlayStyle = staticCompositionLocalOf { false }
internal val TrackShape = RoundedCornerShape(14.dp)

@Composable
internal fun PlaybackOverlayTheme(glass: Boolean = playerGlassSurfaceEnabled(), content: @Composable () -> Unit) {
  val primary = MaterialTheme.colorScheme.primary
  val scheme = remember(primary) {
    val accent = if (primary.luminance() < 0.36f) lerp(primary, Color.White, 0.54f) else primary
    darkColorScheme(
      primary = accent,
      onPrimary = Color(0xFF0A141A),
      primaryContainer = lerp(Color(0xFF0B1726), accent, 0.22f),
      onPrimaryContainer = Color.White,
      secondary = Color(0xFF9AB2C0),
      onSecondary = Color(0xFF0B1726),
      secondaryContainer = Color(0xFF1A3048),
      onSecondaryContainer = Color(0xFFF2F7FB),
      tertiary = Color(0xFF64D8E8),
      surface = Color(0xFF0B1726),
      onSurface = Color(0xFFF2F7FB),
      onSurfaceVariant = Color(0xFFA5B7C5),
      surfaceContainerLow = Color(0xFF102136),
      surfaceContainer = Color(0xFF122338),
      surfaceContainerHigh = Color(0xFF1A3048),
      surfaceContainerHighest = Color(0xFF213E57),
      outlineVariant = Color(0xFF2D4B63),
    )
  }
  val shapes = remember { Shapes(small = TrackShape, medium = TrackShape, large = TrackShape, extraLarge = RoundedCornerShape(16.dp)) }
  CompositionLocalProvider(
    io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive provides glass,
    LocalOverlayStyle provides true,
    LocalCompactSheetControls provides true,
    LocalContentColor provides Color.White,
    LocalPlayerGlassSurfaceActive provides glass,
  ) {
    MaterialTheme(colorScheme = scheme, shapes = shapes, content = content)
  }
}

/** A fixed video overlay. Only the lists scroll, so sliders never move the overlay. */
@Composable
internal fun PlaybackOverlay(
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  railWidth: Dp = 380.dp,
  useFrostedGlass: Boolean = true,
  content: @Composable ColumnScope.() -> Unit,
) {
  val focus = rememberTvInitialFocusRequester()
  val glass = useFrostedGlass && playerGlassSurfaceEnabled()
  PlaybackOverlayTheme(glass) {
    Box(modifier.fillMaxSize()) {
      Box(
        Modifier.matchParentSize()
          .drawWithCache {
            // Light shade only: the panel is compact and the video stays visible around it.
            val side = Brush.horizontalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.42f)))
            val top = Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.42f), Color.Transparent))
            val shade = Color.Black.copy(alpha = if (size.width > size.height) 0.08f else 0.20f)
            onDrawBehind {
              drawRect(side)
              drawRect(shade)
              drawRect(top)
            }
          }
          .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismissRequest),
      )
      BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        val horizontal = if (maxWidth >= 840.dp) 32.dp else 16.dp
        val vertical = if (maxHeight >= 420.dp) 20.dp else 8.dp
        val reducedMotion = AppMotion.playerReducedMotion()
        // Sample the player once for the whole panel. Native HDR can supply a
        // null backdrop, in which case the shared surface uses a translucent tint.
        val panelShape = RoundedCornerShape(18.dp)
        val panelRim =
          Brush.verticalGradient(
            0f to MaterialTheme.colorScheme.primary.copy(alpha = 0.24f),
            0.5f to MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.38f),
            1f to MaterialTheme.colorScheme.secondary.copy(alpha = 0.36f),
          )
        val material =
          if (glass) {
            Modifier
              .playerGlassSurface(
                backdrop = LocalKyantPlayerBackdrop.current,
                shape = panelShape,
                containerColor = MaterialTheme.colorScheme.surface,
              )
              .border(1.dp, panelRim, panelShape)
              .padding(horizontal = 10.dp, vertical = 6.dp)
          } else {
            Modifier
              .background(MaterialTheme.colorScheme.surface, panelShape)
              .border(1.dp, panelRim, panelShape)
              .padding(horizontal = 10.dp, vertical = 6.dp)
          }
        Column(
          Modifier.align(AbsoluteAlignment.BottomRight)
            .padding(horizontal = horizontal, vertical = vertical)
            .widthIn(max = railWidth).fillMaxWidth()
            // Only as tall as its content needs, capped so the video always stays
            // visible: taller panels scroll inside instead of covering the frame.
            .heightIn(max = maxHeight * if (maxWidth > maxHeight) 0.94f else 0.80f)
            // Grow/shrink instead of jumping when a section appears or is hidden: the
            // bottom-right corner (and therefore the header's screen edge) stays pinned
            // while the size animates, instead of the whole rail snapping to a new origin.
            .animateContentSize(
              animationSpec =
                if (reducedMotion) androidx.compose.animation.core.snap() else AppMotion.Spatial.StandardSize,
            )
            .then(material)
            .tvFocusGroup().tvInitialFocus(focus)
            .pointerInput(Unit) {}
            .semantics { dismiss { onDismissRequest(); true } },
          content = content,
        )
      }
    }
  }
}

@Composable
internal fun TrackSheet(
  title: String,
  onDismissRequest: () -> Unit,
  modifier: Modifier,
  adjustmentsFirst: Boolean = false,
  languages: LazyListScope.() -> Unit = {},
  hasLanguages: Boolean = false,
  tracks: LazyListScope.() -> Unit,
  adjustments: LazyListScope.() -> Unit,
) {
  BackHandler(onBack = onDismissRequest)
  val window = sheetWindow()
  PlaybackOverlay(
    onDismissRequest = onDismissRequest,
    modifier = Modifier.semantics { paneTitle = title },
    railWidth = if (window.width > window.height && window.width >= 600.dp) 680.dp else 400.dp,
  ) {
    PlaybackPanelHeader(title, onDismissRequest)
    BoxWithConstraints(modifier.fillMaxWidth().weight(1f, fill = false)) {
      val padding = PaddingValues(vertical = 8.dp)
      if (maxWidth >= if (hasLanguages) 620.dp else 500.dp) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
          LazyColumn(Modifier.weight(1f), contentPadding = padding, content = adjustments)
          LazyColumn(Modifier.weight(1f), contentPadding = padding, content = tracks)
          if (hasLanguages) {
            LazyColumn(Modifier.width(152.dp), contentPadding = padding, content = languages)
          }
        }
      } else {
        LazyColumn(Modifier.fillMaxWidth(), contentPadding = padding) {
          if (adjustmentsFirst) adjustments()
          if (hasLanguages) {
            item {
              LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), content = languages)
            }
          }
          tracks()
          if (!adjustmentsFirst) adjustments()
        }
      }
    }
  }
}

// Only used when a sheet is presented by PlayerControls. Other hosts keep the standard sheet.
@Composable
internal fun PlaybackOptions(
  onDismissRequest: () -> Unit,
  confirmDismiss: () -> Boolean,
  title: String?,
  subtitle: String?,
  leadingIcon: io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon?,
  modifier: Modifier,
  preferredWidth: Dp?,
  actions: @Composable RowScope.() -> Unit,
  showClose: Boolean,
  useFrostedGlass: Boolean,
  content: @Composable () -> Unit,
) {
  val close: () -> Unit = { if (confirmDismiss()) onDismissRequest() }
  BackHandler(onBack = close)
  val reduced = AppMotion.playerReducedMotion()
  val opacity = remember { Animatable(if (reduced) 1f else 0f) }
  LaunchedEffect(Unit) { if (!reduced) opacity.animateTo(1f, tween(200)) }
  PlaybackOverlay(
    onDismissRequest = close,
    useFrostedGlass = useFrostedGlass,
    modifier = Modifier.graphicsLayer { alpha = opacity.value }.semantics { if (title != null) paneTitle = title },
    railWidth = preferredWidth ?: if (title == null) 560.dp else 440.dp,
  ) {
    if (title != null) {
      PlaybackPanelHeader(
        title = title,
        onDismissRequest = close,
        subtitle = subtitle,
        leadingContent = { SheetHeaderIcon(leadingIcon) },
        actions = actions,
        showClose = showClose,
      )
    }
    Box(Modifier.weight(1f, fill = false).fillMaxWidth().then(modifier)) { content() }
  }
}

@Composable
internal fun playbackChipColors() = with(MaterialTheme.colorScheme) {
  androidx.compose.material3.FilterChipDefaults.filterChipColors(
    containerColor = onSurface.copy(alpha = 0.08f),
    // Quiet accent: selected reads clearly without a solid coral block.
    selectedContainerColor = primary.copy(alpha = 0.30f),
    selectedLabelColor = onSurface,
    selectedLeadingIconColor = onSurface,
    selectedTrailingIconColor = onSurface,
  )
}
