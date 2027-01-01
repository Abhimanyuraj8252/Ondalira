// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.appPressFeedback

/** Clean Material-inspired immediate-selection picker. */
@Composable
fun <T> AppSingleChoiceDialog(
  value: T,
  values: List<T>,
  onValueChange: (T) -> Unit,
  onDismissRequest: () -> Unit,
  title: @Composable () -> Unit,
  valueToText: @Composable (T) -> AnnotatedString = { AnnotatedString(it.toString()) },
) {
  val selectedIndex = values.indexOf(value).coerceAtLeast(0)
  val compactHeight = LocalConfiguration.current.screenHeightDp < 500
  val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedIndex)
  val initialFocus = rememberTvInitialFocusRequester(requestKey = selectedIndex)
  val glass = LocalSoftGlassActive.current
  val cs = MaterialTheme.colorScheme
  AppAlertDialog(
    onDismissRequest = onDismissRequest,
    title = title,
    confirmButton = {
      AppDialogTextButton(onClick = onDismissRequest) {
        Text(stringResource(R.string.generic_cancel))
      }
    },
    text = {
      LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        itemsIndexed(values) { index, itemValue ->
          val selected = itemValue == value
          val interactionSource = remember { MutableInteractionSource() }
          val shape = RoundedCornerShape(14.dp)
          Surface(
            modifier = Modifier.appPressFeedback(interactionSource, pressedScale = 0.985f),
            shape = shape,
            color =
              if (selected) {
                OndaliraSurface.softAccentPillColor(cs.primary, glass)
              } else {
                cs.surfaceContainerLow
              },
            border =
              BorderStroke(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) cs.primary.copy(alpha = 0.50f) else cs.outlineVariant.copy(alpha = 0.45f),
              ),
            contentColor = cs.onSurface,
          ) {
            Row(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .heightIn(min = if (compactHeight) 48.dp else 52.dp)
                  .then(if (index == selectedIndex) Modifier.tvInitialFocus(initialFocus) else Modifier)
                  .tvFocusHighlight(shape, clipToShape = false)
                  .selectable(
                    selected = selected,
                    role = Role.RadioButton,
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = {
                      onDismissRequest()
                      onValueChange(itemValue)
                    },
                  ).padding(horizontal = 14.dp, vertical = if (compactHeight) 8.dp else 10.dp),
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Surface(
                shape = CircleShape,
                color = if (selected) cs.primary else Color.Transparent,
                border =
                  if (selected) {
                    null
                  } else {
                    BorderStroke(1.5.dp, cs.outline.copy(alpha = 0.7f))
                  },
                modifier = Modifier.size(20.dp),
              ) {
                if (selected) {
                  Box(contentAlignment = Alignment.Center) {
                    Icon(
                      Icons.RoundedFilled.Check,
                      contentDescription = null,
                      tint = cs.onPrimary,
                      modifier = Modifier.size(13.dp),
                    )
                  }
                }
              }
              Text(
                text = valueToText(itemValue),
                style =
                  if (selected) {
                    MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                  } else {
                    MaterialTheme.typography.bodyLarge
                  },
                color = if (selected) cs.onSurface else cs.onSurface,
                modifier = Modifier.weight(1f),
              )
            }
          }
        }
      }
    },
  )
}
