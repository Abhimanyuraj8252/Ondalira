/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.ui.liquidglass.playerGlassContainerColor
import app.gyrolet.mpvrx.ui.player.controls.components.tvFocusHighlight
import app.gyrolet.mpvrx.ui.theme.AppConnectedShapeTokens
import app.gyrolet.mpvrx.ui.theme.AppMotion
import app.gyrolet.mpvrx.ui.theme.ConnectedLayout
import app.gyrolet.mpvrx.ui.theme.animatedConnectedContainerColorState
import app.gyrolet.mpvrx.ui.theme.rememberConnectedShape
import app.gyrolet.mpvrx.ui.theme.rememberLowEndDevice
import app.gyrolet.mpvrx.ui.tv.isTelevision

/**
 * A connected Material 3 Expressive group for legacy Compose Preference rows.
 *
 * Draws each measured row separately with a small transparent gap, and only rounds
 * the exposed group corners. This is shared by the Appearance, Player, Audio,
 * Subtitle, Advanced, AI, About and other preference pages.
 */
internal val LocalInsidePreferenceCard = staticCompositionLocalOf { false }
private const val CONNECTED_PREFERENCE_GAP = "mpvrx-settings-connected-gap"
internal const val SELECTED_PREFERENCE_TILE = "mpvrx-settings-selected-tile"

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
  val spacingPx = with(LocalDensity.current) { 8.dp.roundToPx() }
  var tileFrames by remember { mutableStateOf(emptyList<ConnectedPreferenceFrame>()) }
  val reduceMotion = AppMotion.shouldReduceMotion()
  val playerPanel = LocalPlayerSettingsPanel.current
  val lowEnd = rememberLowEndDevice()
  val cardShape = remember { RoundedCornerShape(18.dp) }
  val frames = tileFrames
  val tileColors =
    frames.map { frame ->
      animatedConnectedContainerColorState(
        selected = frame.selected,
        pressed = frame.pressed,
        containerColor = colors.surfaceContainer,
        reduceMotion = reduceMotion || lowEnd,
      )
    }
  val tileShapes =
    frames.map { cardShape }
  val groupShape = cardShape

  // The outer mask keeps highlight/ripple surfaces within the expressive group boundary.
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(
          horizontal = if (playerPanel) SettingsLayout.panelHorizontalMargin else SettingsLayout.horizontalMargin,
          vertical = if (playerPanel) 0.dp else SettingsLayout.cardVerticalPadding,
        )
        .then(if (lowEnd || reduceMotion) Modifier else Modifier.animateContentSize(AppMotion.IntSizeSpring)),
  ) {
    val columnScope = this
    Layout(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(groupShape)
          .drawWithCache {
            val connectedOutlines =
              frames.mapIndexedNotNull { index, frame ->
                val top = frame.top.toFloat()
                val bottom = frame.bottom.toFloat()
                if (bottom <= top) return@mapIndexedNotNull null
                val outline = tileShapes[index].createOutline(Size(size.width, bottom - top), layoutDirection, this)
                Triple(outline, index, top)
              }
            val rimStroke = Stroke(width = 1.dp.toPx())
            val selectedRimStroke = Stroke(width = 1.4.dp.toPx())
            val rimColor = colors.outlineVariant.copy(alpha = 0.45f)
            val activeRimColor = colors.primary.copy(alpha = 0.72f)
            onDrawBehind {
              connectedOutlines.forEach { (outline, index, top) ->
                val frame = frames.getOrNull(index)
                val fill = tileColors.getOrNull(index)?.value ?: return@forEach
                val isActive = frame?.selected == true || frame?.pressed == true
                translate(top = top) {
                  drawOutline(outline, color = fill)
                  // Subtle top-to-bottom depth glaze gives every floating card crisp tactile separation
                  drawOutline(
                    outline,
                    brush =
                      Brush.verticalGradient(
                        listOf(
                          Color.White.copy(alpha = if (isActive) 0.06f else 0.035f),
                          Color.Transparent,
                          Color.Black.copy(alpha = 0.04f),
                        ),
                      ),
                  )
                  drawOutline(
                    outline,
                    color = if (isActive) activeRimColor else rimColor,
                    style = if (isActive) selectedRimStroke else rimStroke,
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
      val frames = ArrayList<ConnectedPreferenceFrame>(placeables.size)
      var y = 0
      var precedingTile = false
      placeables.forEachIndexed { index, placeable ->
        if (placeable.height == 0) return@forEachIndexed
        val isDivider = measurables[index].layoutId == CONNECTED_PREFERENCE_GAP
        // Adjacent rows without an explicit PreferenceDivider still get a small connected gap.
        if (!isDivider && precedingTile) y += spacingPx
        positions[index] = y
        if (!isDivider && placeable.height > 0) {
          val visualState = measurables[index].layoutId as? PreferenceTileVisualState
          frames.add(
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
      if (tileFrames != frames) tileFrames = frames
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

/**
 * A Material 3 Expressive preference section made from individually connected tiles.
 *
 * Unlike [PreferenceCard], this does not draw one large container behind every setting. Each
 * child owns its complete row and uses [ExpressivePreferenceTile] or the connected parameters on
 * a preference component. This keeps selected states full-width while preserving a clear visual
 * relationship between adjacent settings.
 */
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

/** A full-width floating rounded card tile for Ondalira preference lists. */
@Composable
fun ExpressivePreferenceTile(
  index: Int,
  itemCount: Int,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val containerColor by animateColorAsState(
    targetValue =
      playerGlassContainerColor(
        if (selected) {
          androidx.compose.ui.graphics.lerp(colors.surfaceContainer, colors.primary, 0.09f)
        } else {
          colors.surfaceContainer
        },
        selected = selected,
      ),
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "expressivePreferenceTileColor",
  )
  val shape = remember { RoundedCornerShape(18.dp) }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = shape,
    color = containerColor,
    border =
      BorderStroke(
        width = if (selected) 1.4.dp else 1.dp,
        color = if (selected) colors.primary.copy(alpha = 0.72f) else colors.outlineVariant.copy(alpha = 0.45f),
      ),
  ) {
    // The tile already owns the row surface and the 16dp group inset. Nested
    // ComposePreference rows (especially sliders) must not add another inset.
    CompositionLocalProvider(LocalInsidePreferenceCard provides true) {
      content()
    }
  }
}

/**
 * A neutral per-preference Material 3 container for ComposePreference-backed rows.
 *
 * The external preference library renders interactive content without its own surface;
 * wrapping its existing interaction preserves the click/slider callbacks while matching
 * SwitchPreference and the other Expressive tiles. The parent section stays transparent.
 */
@Composable
fun ExpressivePreferenceItem(
  modifier: Modifier = Modifier,
  selected: Boolean = false,
  // Standalone keeps its content shape; grouped selection is drawn by PreferenceCard.
  standalone: Boolean = false,
  content: @Composable () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val insideGroup = LocalInsidePreferenceCard.current
  val playerPanel = LocalPlayerSettingsPanel.current
  val shape = if (insideGroup && !standalone) MaterialTheme.shapes.small else MaterialTheme.shapes.large
  val television = isTelevision()
  val color by animateColorAsState(
    // PreferenceCard paints both selected and unselected tiles at their measured connected
    // corners; a child surface must not override that geometry.
    targetValue =
      playerGlassContainerColor(
        when {
          insideGroup -> androidx.compose.ui.graphics.Color.Transparent
          selected -> androidx.compose.ui.graphics.lerp(colors.surfaceContainer, colors.primary, 0.09f)
          else -> colors.surfaceContainerLow
        },
        selected = selected,
      ),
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
        BorderStroke(
          width = if (selected) 1.25.dp else 0.8.dp,
          color = if (selected) colors.primary.copy(alpha = 0.6f) else colors.outlineVariant.copy(alpha = 0.34f),
        )
      },
  ) {
    content()
  }
}

/**
 * A divider to separate preferences within a card.
 */
@Composable
fun PreferenceDivider(modifier: Modifier = Modifier) {
  if (LocalPlayerSettingsPanel.current) return
  if (LocalInsidePreferenceCard.current) {
    Spacer(
      modifier = modifier.fillMaxWidth().height(8.dp).layoutId(CONNECTED_PREFERENCE_GAP),
    )
  } else {
    HorizontalDivider(
      modifier = modifier.padding(horizontal = SettingsLayout.horizontalMargin),
      color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
    )
  }
}

/**
 * Controls which ends of the narrow section marker are exposed in a connected sequence.
 * A single section deliberately rounds both ends.
 */
enum class PreferenceSectionPosition { First, Middle, Last, Single }

/**
 * A section header for preferences, displayed outside cards.
 */
@Composable
fun PreferenceSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  topPadding: Dp = SettingsLayout.sectionHeaderTop,
  position: PreferenceSectionPosition = PreferenceSectionPosition.Single,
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
  ) {
    Box(
      modifier =
        Modifier
          .size(7.dp)
          .background(cs.primary, RoundedCornerShape(2.dp)),
    )
    Spacer(modifier = Modifier.width(8.dp))
    Text(
      text = title.uppercase(java.util.Locale.getDefault()),
      modifier = Modifier.semantics { heading() },
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.ExtraBold,
      color = cs.primary,
      letterSpacing = 1.2.sp,
      maxLines = 2,
    )
    Spacer(modifier = Modifier.width(12.dp))
    Box(
      modifier =
        Modifier
          .weight(1f)
          .height(if (position == PreferenceSectionPosition.First) 1.5.dp else 1.dp)
          .background(
            Brush.horizontalGradient(
              listOf(
                cs.primary.copy(alpha = 0.58f),
                cs.secondary.copy(alpha = 0.25f),
                Color.Transparent,
              ),
            ),
          ),
    )
  }
}
