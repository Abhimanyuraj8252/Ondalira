// SPDX-License-Identifier: AGPL-3.0-or-later

package io.github.abhimanyuraj8252.ondalira.ui.browser.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.onWallpaper
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheenModifier

/**
 * Reference-board chrome shared by the main screens (File Browser / Core Workspace boards):
 * a full-width pill segmented bar whose selected segment is a filled pill, pill chips, a
 * list/grid pill toggle and icon + bold-heading section rows. Colors come from the theme
 * tokens so light (warm cream, blue selection), dark (deep navy-teal, teal selection),
 * gray and Soft Glass all keep the same reference geometry.
 */

/** Filled-pill selection color on the boards: blue on cream, teal on navy/gray. */
@Composable
@ReadOnlyComposable
fun referenceSelectedColor(): Color {
  // Reference boards: selected = blue on warm cream (light), cyan on navy (dark).
  // Tertiary stays a tiny categorical accent, never the selection fill.
  return MaterialTheme.colorScheme.primary
}

@Composable
@ReadOnlyComposable
fun referenceOnSelectedColor(): Color = MaterialTheme.colorScheme.onPrimary

/** Soft blue/cyan tint behind the selected bottom-nav tab and selected rows. */
@Composable
@ReadOnlyComposable
fun referenceSelectedTintColor(): Color {
  val cs = MaterialTheme.colorScheme
  val light = cs.background.luminance() >= 0.5f
  return androidx.compose.ui.graphics.lerp(
    cs.surfaceContainerHigh,
    cs.primary,
    if (light) 0.22f else 0.34f,
  )
}

@Composable
@ReadOnlyComposable
fun referenceSelectedTintContentColor(): Color {
  val cs = MaterialTheme.colorScheme
  return if (cs.background.luminance() >= 0.5f) cs.primary else cs.onSurface
}

data class ReferenceSegment(
  val label: String,
  val icon: AppIcon,
)

/**
 * Full-width segmented pill bar (Home / Folder Tree / Library, Local Network / Media /
 * Syncplay): one rounded container, equal segments, selected segment filled.
 */
@Composable
fun OndaliraSegmentedBar(
  segments: List<ReferenceSegment>,
  selectedIndex: Int,
  onSelect: (Int) -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val containerShape = CircleShape
  Surface(
    shape = containerShape,
    color = OndaliraSurface.cardColor(elevated = true, glass = glass),
    border = OndaliraSurface.cardBorder(selected = false, glass = glass),
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (enabled) Modifier else Modifier.graphicsLayer { alpha = 0.55f })
        .then(ondaliraGlassSheenModifier(containerShape, glass)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(3.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      segments.forEachIndexed { index, segment ->
        val selected = index == selectedIndex
        val segmentShape = CircleShape
        Box(
          modifier =
            Modifier
              // Width follows label length (plus icon room) so a long label
              // like "Local Network" gets the space it needs instead of
              // truncating to "Local Net..." in an equal third.
              .weight(segment.label.length + 6f)
              .heightIn(min = 38.dp)
              .clip(segmentShape)
              .background(if (selected) referenceSelectedColor() else Color.Transparent, segmentShape)
              .tvFocusHighlight(segmentShape)
              .clickable(enabled = enabled) { onSelect(index) }
              .semantics {
                role = Role.Tab
                this.selected = selected
              },
          contentAlignment = Alignment.Center,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
          ) {
            Icon(
              imageVector = segment.icon,
              contentDescription = null,
              modifier = Modifier.size(17.dp),
              tint = if (selected) referenceOnSelectedColor() else cs.onSurfaceVariant.onWallpaper(),
            )
            Text(
              text = segment.label,
              style = MaterialTheme.typography.labelLarge,
              fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
              color = if (selected) referenceOnSelectedColor() else cs.onSurface.onWallpaper(),
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Visible,
            )
          }
        }
      }
    }
  }
}

/** List/grid pill toggle from the boards: two icon cells, selected cell filled. */
@Composable
fun OndaliraListGridToggle(
  gridSelected: Boolean,
  onSelect: (grid: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  accent: Color = referenceSelectedColor(),
  onAccent: Color = referenceOnSelectedColor(),
) {
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  Surface(
    shape = CircleShape,
    color = OndaliraSurface.cardColor(elevated = true, glass = glass),
    border = OndaliraSurface.cardBorder(selected = false, glass = glass),
    modifier = modifier.then(ondaliraGlassSheenModifier(CircleShape, glass)),
  ) {
    Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
      listOf(false to Icons.RoundedFilled.ViewList, true to Icons.RoundedFilled.GridView).forEach { (grid, icon) ->
        val selected = grid == gridSelected
        Box(
          modifier =
            Modifier
              .size(width = 46.dp, height = 38.dp)
              .clip(CircleShape)
              .background(if (selected) accent else Color.Transparent, CircleShape)
              .tvFocusHighlight(CircleShape)
              .clickable { onSelect(grid) }
              .semantics {
                role = Role.Tab
                this.selected = selected
              },
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (selected) onAccent else cs.onSurfaceVariant.onWallpaper(),
          )
        }
      }
    }
  }
}

/** Outlined pill chip with a leading icon (Local source chip, filter chips). */
@Composable
fun OndaliraPillChip(
  label: String,
  icon: AppIcon? = null,
  selected: Boolean = false,
  showChevron: Boolean = false,
  onClick: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val contentColor =
    when {
      selected -> referenceOnSelectedColor()
      else -> cs.onSurface.onWallpaper()
    }
  Row(
    modifier =
      modifier
        .heightIn(min = 40.dp)
        .clip(CircleShape)
        .background(
          if (selected) referenceSelectedColor() else OndaliraSurface.cardColor(elevated = true, glass = glass),
          CircleShape,
        ).then(ondaliraGlassSheenModifier(CircleShape, glass))
        .border(
          if (selected) {
            androidx.compose.foundation.BorderStroke(0.dp, Color.Transparent)
          } else {
            OndaliraSurface.cardBorder(selected = false, glass = glass)
          },
          CircleShape,
        ).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 14.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    if (icon != null) {
      Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(19.dp), tint = contentColor)
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = contentColor,
      maxLines = 1,
      softWrap = false,
      overflow = TextOverflow.Visible,
    )
    if (showChevron) {
      Icon(
        imageVector = Icons.RoundedFilled.KeyboardArrowDown,
        contentDescription = null,
        modifier = Modifier.size(18.dp),
        tint = contentColor,
      )
    }
  }
}

/**
 * Section heading from the Core Workspace board: colored icon, large bold title and an
 * optional trailing action ("See All ›" in the accent color).
 */
@Composable
fun OndaliraSectionHeader(
  title: String,
  icon: AppIcon? = null,
  iconTint: Color = referenceSelectedColor(),
  modifier: Modifier = Modifier,
  actionLabel: String? = null,
  onAction: (() -> Unit)? = null,
  trailing: (@Composable RowScope.() -> Unit)? = null,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    if (icon != null) {
      Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = iconTint)
    }
    Text(
      text = title,
      style = MaterialTheme.typography.titleLarge,
      fontWeight = FontWeight.ExtraBold,
      color = cs.onSurface.onWallpaper(),
      maxLines = 2,
      overflow = TextOverflow.Visible,
      modifier = Modifier.weight(1f),
    )
    if (trailing != null) trailing()
    if (actionLabel != null && onAction != null) {
      Row(
        modifier =
          Modifier
            .clip(CircleShape)
            .clickable(onClick = onAction)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          text = actionLabel,
          style = MaterialTheme.typography.labelLarge,
          fontWeight = FontWeight.Bold,
          color = referenceSelectedColor(),
          maxLines = 1,
          softWrap = false,
        )
        Icon(
          imageVector = Icons.RoundedFilled.ChevronRight,
          contentDescription = null,
          modifier = Modifier.size(17.dp),
          tint = referenceSelectedColor(),
        )
      }
    }
  }
}

/** Card radius used by every reference-board card. */
val ReferenceCardShape = RoundedCornerShape(20.dp)
