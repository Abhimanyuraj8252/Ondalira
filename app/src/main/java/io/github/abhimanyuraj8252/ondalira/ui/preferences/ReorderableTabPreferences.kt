// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.tv.TvReorderButtons
import io.github.abhimanyuraj8252.ondalira.ui.tv.isTelevision
import sh.calvin.reorderable.ReorderableColumn
import sh.calvin.reorderable.ReorderableItem

internal data class ReorderableTabItem(
  val id: String,
  val title: String,
  val summary: String,
  val enabled: Boolean,
  val required: Boolean = false,
  @StringRes val titleRes: Int? = null,
  val icon: AppIcon? = null,
  @DrawableRes val iconRes: Int? = null,
)

/** REX-style animated drag-and-drop with the app's normal connected preference surfaces. */
@Composable
internal fun ReorderableTabPreferences(
  tabs: List<ReorderableTabItem>,
  onEnabledChange: (String, Boolean) -> Unit,
  onMove: (String, Int) -> Unit,
) {
  val isTelevision = isTelevision()
  val cs = MaterialTheme.colorScheme
  ReorderableColumn(
    list = tabs,
    onSettle = { from, to ->
      tabs.getOrNull(from)?.let { item ->
        if (!item.required && from != to) onMove(item.id, to)
      }
    },
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) { index, tab, isDragging ->
    ReorderableItem {
      ExpressivePreferenceTile(
        index = index,
        itemCount = tabs.size,
        modifier =
          Modifier
            .then(tab.titleRes?.let { Modifier.settingsSearchTarget(it) } ?: Modifier)
            .graphicsLayer { alpha = if (isDragging) 0.95f else 1f },
      ) {
        Row(
          modifier =
            Modifier
              .fillMaxWidth()
              .heightIn(min = 72.dp)
              .padding(start = 12.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          if (isTelevision && !tab.required) {
            // A remote cannot drag: explicit steps, and the moved row keeps focus.
            TvReorderButtons(
              canMoveUp = index > 0,
              canMoveDown = index < tabs.lastIndex,
              onMoveUp = { onMove(tab.id, index - 1) },
              onMoveDown = { onMove(tab.id, index + 1) },
            )
          } else {
            Icon(
              imageVector = Icons.RoundedFilled.DragHandle,
              contentDescription = if (tab.required) "Fixed tab" else "Drag to reorder ${tab.title}",
              modifier = Modifier.size(28.dp).then(if (tab.required) Modifier else Modifier.draggableHandle()),
              tint = cs.onSurfaceVariant,
            )
          }
          if (tab.icon != null || tab.iconRes != null) {
            Surface(
              shape = RoundedCornerShape(11.dp),
              color = if (tab.enabled) cs.primary.copy(alpha = 0.14f) else cs.surfaceContainerHigh,
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.size(36.dp),
            ) {
              Box(contentAlignment = Alignment.Center) {
                if (tab.icon != null) {
                  Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = if (tab.enabled) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                  )
                } else if (tab.iconRes != null) {
                  androidx.compose.material3.Icon(
                    painter = painterResource(tab.iconRes),
                    contentDescription = null,
                    tint = if (tab.enabled) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.size(19.dp),
                  )
                }
              }
            }
          }
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(tab.title, style = MaterialTheme.typography.bodyLargeEmphasized)
            if (tab.summary.isNotBlank()) {
              Text(
                tab.summary,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
              )
            }
          }
          IconSwitch(
            checked = tab.enabled,
            onCheckedChange = if (tab.required) null else { value -> onEnabledChange(tab.id, value) },
          )
        }
      }
    }
  }
}
