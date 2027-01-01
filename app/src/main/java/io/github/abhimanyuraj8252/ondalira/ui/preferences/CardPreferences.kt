/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.liquidglass.playerGlassContainerColor
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.animatedConnectedContainerColorState
import io.github.abhimanyuraj8252.ondalira.ui.theme.rememberLowEndDevice
import io.github.abhimanyuraj8252.ondalira.ui.tv.isTelevision
import io.github.abhimanyuraj8252.ondalira.ui.theme.AlternatingHeadingText

/**
 * Shared rounded preference group container used across Appearance, Player, Audio,
 * Subtitle, Decoder, Advanced, AI, About and every settings screen.
 *
 * Uses genuinely opaque solid surfaces in Normal mode and Soft Optical translucent
 * surfaces when Liquid Glass is active — zero residual blur, glow or sheen when OFF.
 */
internal val LocalInsidePreferenceCard = staticCompositionLocalOf { false }
private const val CONNECTED_PREFERENCE_GAP = "ondalira-settings-connected-gap"
internal const val SELECTED_PREFERENCE_TILE = "ondalira-settings-selected-tile"

internal data class PreferenceTileVisualState(
  val selected: Boolean,
  val pressed: Boolean,
)

private data class ConnectedPreferenceFrame(
  val top: Int,
  val bottom: Int,
  val selected: Boolean,
  val pressed: Boolean,
)

@Composable
fun PreferenceCard(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val spacingPx = with(LocalDensity.current) { 1.dp.roundToPx() }
  var tileFrames by remember { mutableStateOf(emptyList<ConnectedPreferenceFrame>()) }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val playerPanel = LocalPlayerSettingsPanel.current
  val lowEnd = rememberLowEndDevice()
  val groupShape = SettingsLayout.cardShape
  val baseFill = OndaliraSurface.cardColor(glass = glass)
  val dividerColor = OndaliraSurface.dividerColor(glass = glass)
  val frames = tileFrames
  // Every tile shares the same two fills, so the four selected/pressed
  // combinations are animated once here — a @Composable call inside
  // frames.map {} is illegal, and per-tile states would only duplicate these.
  val selectedFill =
    androidx.compose.ui.graphics
      .lerp(baseFill, colors.primaryContainer, 0.55f)
  val tileMotionReduced = reduceMotion || lowEnd
  val plainTileColor =
    animatedConnectedContainerColorState(
      selected = false,
      pressed = false,
      containerColor = baseFill,
      selectedContainerColor = selectedFill,
      reduceMotion = tileMotionReduced,
    )
  val selectedTileColor =
    animatedConnectedContainerColorState(
      selected = true,
      pressed = false,
      containerColor = baseFill,
      selectedContainerColor = selectedFill,
      reduceMotion = tileMotionReduced,
    )
  val pressedTileColor =
    animatedConnectedContainerColorState(
      selected = false,
      pressed = true,
      containerColor = baseFill,
      selectedContainerColor = selectedFill,
      reduceMotion = tileMotionReduced,
    )
  val selectedPressedTileColor =
    animatedConnectedContainerColorState(
      selected = true,
      pressed = true,
      containerColor = baseFill,
      selectedContainerColor = selectedFill,
      reduceMotion = tileMotionReduced,
    )
  val tileColors =
    frames.map { frame ->
      when {
        frame.selected && frame.pressed -> selectedPressedTileColor
        frame.selected -> selectedTileColor
        frame.pressed -> pressedTileColor
        else -> plainTileColor
      }
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(
          horizontal = if (playerPanel) SettingsLayout.panelHorizontalMargin else SettingsLayout.horizontalMargin,
          vertical = if (playerPanel) 0.dp else SettingsLayout.cardVerticalPadding,
        ).then(if (lowEnd || reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring)),
  ) {
    val columnScope = this
    Surface(
      shape = groupShape,
      color = baseFill,
      border = OndaliraSurface.cardBorder(glass = glass),
    ) {
      // Glass sheen painted on the card face itself: in Liquid Glass this is
      // what makes the group read as a frosted pane over the backdrop instead
      // of a flat translucent tint. No-op in solid mode.
      Box(modifier = Modifier.ondaliraGlassSheen(groupShape, glass)) {
      Layout(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(groupShape)
            .drawWithCache {
              val strokeWidth = 0.85.dp.toPx()
              val frameData =
                frames.mapIndexedNotNull { index, frame ->
                  val top = frame.top.toFloat()
                  val bottom = frame.bottom.toFloat()
                  if (bottom <= top) return@mapIndexedNotNull null
                  Triple(index, top, bottom - top)
                }
              onDrawBehind {
                frameData.forEachIndexed { pos, (index, top, height) ->
                  val frame = frames.getOrNull(index)
                  val fill = tileColors.getOrNull(index)?.value ?: baseFill
                  if (frame?.selected == true || frame?.pressed == true) {
                    val outline =
                      RoundedCornerShape(0.dp).createOutline(Size(size.width, height), layoutDirection, this)
                    translate(top = top) {
                      drawOutline(outline, color = fill)
                    }
                  }
                  if (pos < frameData.lastIndex) {
                    val lineY = top + height
                    val inset = 16.dp.toPx()
                    drawLine(
                      color = dividerColor,
                      start =
                        androidx.compose.ui.geometry
                          .Offset(inset, lineY),
                      end =
                        androidx.compose.ui.geometry
                          .Offset(size.width - inset, lineY),
                      strokeWidth = strokeWidth,
                    )
                  }
                }
              }
            },
        content = {
          CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
            content(columnScope)
          }
        },
      ) { measurables, constraints ->
        val childConstraints = constraints.copy(minWidth = 0, minHeight = 0)
        val placeables = measurables.map { it.measure(childConstraints) }
        val positions = IntArray(placeables.size)
        val nextFrames = ArrayList<ConnectedPreferenceFrame>(placeables.size)
        var y = 0
        var precedingTile = false
        placeables.forEachIndexed { index, placeable ->
          if (placeable.height == 0) return@forEachIndexed
          val isDivider = measurables[index].layoutId == CONNECTED_PREFERENCE_GAP
          if (!isDivider && precedingTile) y += spacingPx
          positions[index] = y
          if (!isDivider && placeable.height > 0) {
            val visualState = measurables[index].layoutId as? PreferenceTileVisualState
            nextFrames.add(
              ConnectedPreferenceFrame(
                y,
                y + placeable.height,
                selected = visualState?.selected ?: (measurables[index].layoutId == SELECTED_PREFERENCE_TILE),
                pressed = visualState?.pressed == true,
              ),
            )
            precedingTile = true
          } else if (isDivider) {
            precedingTile = false
          }
          y += placeable.height
        }
        if (tileFrames != nextFrames) tileFrames = nextFrames
        layout(
          constraints.maxWidth,
          y.coerceIn(constraints.minHeight, constraints.maxHeight),
        ) {
          placeables.forEachIndexed { index, placeable ->
            placeable.placeRelative(0, positions[index])
          }
        }
      }
      }
    }
  }
}

/** A clean vertical group of individual preference tiles. */
@Composable
fun ExpressivePreferenceGroup(
  modifier: Modifier = Modifier,
  content: @Composable ColumnScope.() -> Unit,
) {
  val reduceMotion = AppMotion.shouldReduceMotion()
  val lowEnd = rememberLowEndDevice()
  val playerPanel = LocalPlayerSettingsPanel.current
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (lowEnd || reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring))
        .padding(
          horizontal = if (playerPanel) SettingsLayout.panelHorizontalMargin else SettingsLayout.horizontalMargin,
          vertical = if (playerPanel) 0.dp else SettingsLayout.cardVerticalPadding,
        ),
    verticalArrangement = Arrangement.spacedBy(8.dp),
    content = content,
  )
}

/** A full-width rounded card tile for Ondalira preference lists. */
@Composable
fun ExpressivePreferenceTile(
  index: Int,
  itemCount: Int,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  content: @Composable () -> Unit,
) {
  val glass = LocalSoftGlassActive.current
  val baseColor = OndaliraSurface.cardColor(selected = selected, glass = glass)
  val containerColor by animateColorAsState(
    targetValue = playerGlassContainerColor(baseColor, selected = selected, frosted = false),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "expressivePreferenceTileColor",
  )
  val shape =
    remember(index, itemCount) {
      val top = if (index == 0) SettingsLayout.cardCorner else 6.dp
      val bottom = if (index == itemCount - 1) SettingsLayout.cardCorner else 6.dp
      RoundedCornerShape(top, top, bottom, bottom)
    }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = containerColor,
    border = OndaliraSurface.cardBorder(selected = selected, glass = glass),
  ) {
    Box(modifier = Modifier.ondaliraGlassSheen(shape, glass)) {
      CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
        content()
      }
    }
  }
}

@Composable
fun ExpressivePreferenceItem(
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  standalone: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val insideGroup = LocalInsidePreferenceCard.current
  val playerPanel = LocalPlayerSettingsPanel.current
  val shape = if (insideGroup && !standalone) MaterialTheme.shapes.small else SettingsLayout.cardShape
  val television = isTelevision()
  val targetColor =
    if (insideGroup) {
      Color.Transparent
    } else {
      OndaliraSurface.cardColor(selected = selected, glass = glass)
    }
  val color by animateColorAsState(
    targetValue = playerGlassContainerColor(targetColor, selected = selected, frosted = false),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "preferenceItemColor",
  )
  Surface(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (television) Modifier.tvFocusHighlight(shape, clipToShape = false) else Modifier)
        .then(if (insideGroup && selected) Modifier.layoutId(SELECTED_PREFERENCE_TILE) else Modifier)
        .then(
          if (insideGroup) {
            Modifier
          } else {
            Modifier.padding(
              horizontal = if (playerPanel) SettingsLayout.panelHorizontalMargin else SettingsLayout.horizontalMargin,
              vertical = if (playerPanel) 2.dp else SettingsLayout.cardVerticalPadding,
            )
          },
        ),
    shape = shape,
    color = color,
    border =
      if (insideGroup && !standalone) {
        null
      } else {
        OndaliraSurface.cardBorder(selected = selected, glass = glass)
      },
  ) {
    if (insideGroup && !standalone) {
      content()
    } else {
      Box(modifier = Modifier.ondaliraGlassSheen(shape, glass)) { content() }
    }
  }
}

@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
  if (LocalPlayerSettingsPanel.current) return
  if (LocalInsidePreferenceCard.current) {
    Spacer(
      modifier = modifier.fillMaxWidth().height(1.dp).layoutId(CONNECTED_PREFERENCE_GAP),
    )
  } else {
    HorizontalDivider(
      modifier = modifier.padding(horizontal = SettingsLayout.horizontalMargin),
      color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
    )
  }
}

enum class PreferenceSectionPosition { First, Middle, Last, Single }

/**
 * Category heading aligned to the card grid (approved Settings boards):
 * a short accent bar on the card edge, then the extra-bold section title.
 * The bar is what makes a long category list scannable at a glance instead
 * of a wall of same-weight text; the title cut is the shared
 * [io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.sectionHeader] token.
 */
@Composable
fun PreferenceSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  topPadding: Dp = SettingsLayout.sectionHeaderTop,
  position: PreferenceSectionPosition = PreferenceSectionPosition.Single,
  subtitle: String? = null,
) {
  val horizontalMargin =
    if (LocalPlayerSettingsPanel.current) SettingsLayout.panelHorizontalMargin else SettingsLayout.horizontalMargin
  val cs = MaterialTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(
          start = horizontalMargin,
          end = horizontalMargin,
          top = topPadding,
          bottom = SettingsLayout.sectionHeaderBottom,
        ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    Box(
      modifier =
        Modifier
          .width(4.dp)
          .height(18.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(
            androidx.compose.ui.graphics.Brush.verticalGradient(
              listOf(
                androidx.compose.ui.graphics.lerp(cs.primary, Color.White, 0.22f),
                cs.primary,
              ),
            ),
          ),
    )
    Column(
      modifier = Modifier.weight(1f),
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      AlternatingHeadingText(
        text = title,
        modifier = Modifier.semantics { heading() },
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.sectionHeader,
        color = cs.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
      )
      if (subtitle != null) {
        Text(
          text = subtitle,
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
          color = cs.onSurfaceVariant,
        )
      }
    }
  }
}
