/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.ExpressiveColorPicker
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.MAX_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.MIN_GRADIENT_STOPS
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.ui.theme.SavedGradient
import io.github.abhimanyuraj8252.ondalira.ui.theme.accentGradientOrNull
import io.github.abhimanyuraj8252.ondalira.ui.theme.gradientReadability
import io.github.abhimanyuraj8252.ondalira.ui.theme.gradientStopsMoved
import io.github.abhimanyuraj8252.ondalira.ui.theme.gradientStopsWithAdded
import io.github.abhimanyuraj8252.ondalira.ui.theme.gradientStopsWithColor
import io.github.abhimanyuraj8252.ondalira.ui.theme.gradientStopsWithRemoved
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.parseSavedGradients
import io.github.abhimanyuraj8252.ondalira.ui.theme.sanitizeSavedGradientName
import io.github.abhimanyuraj8252.ondalira.ui.theme.savedGradientsWithAdded
import io.github.abhimanyuraj8252.ondalira.ui.theme.savedGradientsWithRemoved
import io.github.abhimanyuraj8252.ondalira.ui.theme.serializeAccentGradientColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.serializeSavedGradients
import io.github.abhimanyuraj8252.ondalira.ui.theme.textGradientOrNull
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast as Toast

/** Which gradient the builder is editing; preview + contrast floor differ. */
enum class GradientBuilderTarget { Accent, Text, Wallpaper, Icon }

/**
 * Custom gradient builder: 2-5 stops the user adds, removes, recolours and
 * reorders, with a large live preview in the exact contrast-safe form the
 * app will apply. Apply uses it immediately; Save keeps it in the shared
 * saved list (selectable/deletable here and from both gradient pickers).
 * Presets stay where they were — this is the build-your-own path.
 */
@Composable
internal fun CustomGradientBuilderSheet(
  preferences: AppearancePreferences,
  target: GradientBuilderTarget,
  initialStops: List<Color>,
  onApply: (List<Color>) -> Unit,
  onDismiss: () -> Unit,
) {
  val context = LocalContext.current
  val savedValue by preferences.savedCustomGradients.collectAsState()
  val saved = remember(savedValue) { parseSavedGradients(savedValue) }
  var stopsValue by rememberSaveable {
    mutableStateOf(
      serializeAccentGradientColors(
        initialStops.ifEmpty { listOf(Color(0xFF54E1E9), Color(0xFF7C4DFF)) },
      ),
    )
  }
  val stops = remember(stopsValue) { parseAccentGradientColors(stopsValue) }
  var editingIndex by rememberSaveable { mutableIntStateOf(0) }
  var name by rememberSaveable { mutableStateOf("") }
  val editing = editingIndex.coerceIn(0, stops.lastIndex.coerceAtLeast(0))

  fun updateStops(next: List<Color>) {
    stopsValue = serializeAccentGradientColors(next)
    editingIndex = editingIndex.coerceIn(0, next.lastIndex.coerceAtLeast(0))
  }

  val surfaces =
    listOf(
      MaterialTheme.colorScheme.background,
      MaterialTheme.colorScheme.surface,
      MaterialTheme.colorScheme.surfaceContainer,
      MaterialTheme.colorScheme.surfaceContainerHigh,
    )
  // Accent/text gradients are applied contrast-corrected, so their preview
  // shows the safe version. Wallpaper/icon gradients are applied exactly as
  // picked (the wallpaper scrim keeps text readable over them), so their
  // preview shows the raw stops — what you see is what you get either way.
  val safeGradient =
    remember(stops, surfaces, target) {
      when (target) {
        GradientBuilderTarget.Accent -> accentGradientOrNull(stops, surfaces)
        GradientBuilderTarget.Text -> textGradientOrNull(stops, surfaces)
        GradientBuilderTarget.Wallpaper, GradientBuilderTarget.Icon ->
          accentGradientOrNull(stops, surfaces)?.copy(stops = stops)
      }
    }
  val readability =
    remember(stops, surfaces, target) {
      gradientReadability(
        stops = stops,
        surfaces = surfaces,
        minimum =
          when (target) {
            GradientBuilderTarget.Text -> 4.5f
            GradientBuilderTarget.Accent -> 3f
            // Raw-applied targets have no correction to warn about.
            GradientBuilderTarget.Wallpaper, GradientBuilderTarget.Icon -> 1f
          },
      )
    }
  val savedToast = stringResource(R.string.gradient_builder_saved_toast)
  val fallbackName = stringResource(R.string.gradient_builder_default_name, saved.size + 1)

  AppPickerSheet(
    onDismissRequest = onDismiss,
    title = stringResource(R.string.gradient_builder_title),
    subtitle = stringResource(R.string.gradient_builder_summary),
    actions = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.ui_close))
      }
      Button(
        onClick = {
          onApply(stops)
          onDismiss()
        },
        enabled = stops.size >= MIN_GRADIENT_STOPS,
      ) {
        Text(stringResource(R.string.gradient_builder_apply))
      }
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
      // Large live preview: the safe version, with real text on/in it.
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          if (target == GradientBuilderTarget.Text && safeGradient != null) {
            Text(
              text = stringResource(R.string.gradient_builder_preview_title),
              style = OndaliraText.pageTitle.copy(brush = safeGradient.brush()),
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Text(
              text = stringResource(R.string.gradient_builder_preview_body),
              style = MaterialTheme.typography.bodyMedium,
              color = safeGradient.solid,
            )
          } else if (safeGradient != null) {
            Box(
              modifier =
                Modifier
                  .fillMaxWidth()
                  .height(
                    when (target) {
                      GradientBuilderTarget.Wallpaper -> 150.dp
                      GradientBuilderTarget.Icon -> 110.dp
                      else -> 64.dp
                    },
                  )
                  .clip(RoundedCornerShape(18.dp))
                  .background(safeGradient.brush()),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = stringResource(R.string.gradient_builder_preview_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                color = safeGradient.onColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 16.dp),
              )
            }
            Text(
              text = stringResource(R.string.gradient_builder_preview_body),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (readability.needsAdjustment) {
        Spacer(Modifier.height(10.dp))
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          verticalAlignment = Alignment.Top,
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(18.dp).padding(top = 1.dp),
          )
          Text(
            text = stringResource(R.string.gradient_builder_contrast_warning),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
        }
      }

      Spacer(Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.gradient_builder_stops),
        style = OndaliraText.sectionHeader,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(8.dp))

      stops.forEachIndexed { index, stop ->
        val isEditing = editing == index
        Surface(
          onClick = { editingIndex = index },
          shape = RoundedCornerShape(14.dp),
          color =
            if (isEditing) {
              MaterialTheme.colorScheme.primaryContainer
            } else {
              MaterialTheme.colorScheme.surfaceContainerLow
            },
          modifier =
            Modifier
              .fillMaxWidth()
              .padding(vertical = 3.dp)
              .semantics {
                role = Role.RadioButton
                selected = isEditing
              },
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Box(
              modifier =
                Modifier
                  .size(34.dp)
                  .clip(CircleShape)
                  .background(stop)
                  .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = stringResource(R.string.gradient_builder_stop_label, index + 1),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
              Text(
                text = "#%06X".format(stop.toArgb() and 0xFFFFFF),
                style = OndaliraText.captionText,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
              )
            }
            IconButton(
              onClick = {
                updateStops(gradientStopsMoved(stops, index, index - 1))
                editingIndex = (index - 1).coerceAtLeast(0)
              },
              enabled = index > 0,
              modifier = Modifier.size(36.dp).alpha(if (index > 0) 1f else 0.35f),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.KeyboardArrowUp,
                contentDescription =
                  stringResource(R.string.gradient_builder_move_up, index + 1),
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(
              onClick = {
                updateStops(gradientStopsMoved(stops, index, index + 1))
                editingIndex = (index + 1).coerceAtMost(stops.lastIndex)
              },
              enabled = index < stops.lastIndex,
              modifier =
                Modifier.size(36.dp).alpha(if (index < stops.lastIndex) 1f else 0.35f),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.KeyboardArrowDown,
                contentDescription =
                  stringResource(R.string.gradient_builder_move_down, index + 1),
                modifier = Modifier.size(20.dp),
              )
            }
            IconButton(
              onClick = { updateStops(gradientStopsWithRemoved(stops, index)) },
              enabled = stops.size > MIN_GRADIENT_STOPS,
              modifier =
                Modifier
                  .size(36.dp)
                  .alpha(if (stops.size > MIN_GRADIENT_STOPS) 1f else 0.35f),
            ) {
              Icon(
                imageVector = Icons.RoundedFilled.Delete,
                contentDescription =
                  stringResource(R.string.gradient_builder_remove_stop, index + 1),
                modifier = Modifier.size(19.dp),
              )
            }
          }
        }
      }

      if (stops.size < MAX_GRADIENT_STOPS) {
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
          onClick = {
            val next = gradientStopsWithAdded(stops, editing)
            updateStops(next)
            editingIndex = (editing + 1).coerceAtMost(next.lastIndex)
          },
          modifier = Modifier.fillMaxWidth(),
        ) {
          Icon(
            imageVector = Icons.RoundedFilled.Add,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(stringResource(R.string.gradient_builder_add_stop))
        }
      }

      if (stops.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        ExpressiveColorPicker(
          color = stops[editing].toArgb(),
          onColorChange = { argb ->
            updateStops(
              gradientStopsWithColor(stops, editing, Color(argb or 0xFF000000.toInt())),
            )
          },
          showAlpha = false,
          modifier = Modifier.fillMaxWidth(),
        )
      }

      Spacer(Modifier.height(16.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        AppTextField(
          value = name,
          onValueChange = { name = it },
          label = { Text(stringResource(R.string.gradient_builder_name_label)) },
          placeholder = { Text(stringResource(R.string.gradient_builder_name_hint)) },
          singleLine = true,
          modifier = Modifier.weight(1f),
        )
        OutlinedButton(
          onClick = {
            val fallback = fallbackName
            val gradient =
              SavedGradient(
                name = sanitizeSavedGradientName(name).ifBlank { fallback },
                stops = stops,
              )
            preferences.savedCustomGradients.set(
              serializeSavedGradients(savedGradientsWithAdded(saved, gradient)),
            )
            Toast.makeText(context, savedToast, Toast.LENGTH_SHORT).show()
          },
          enabled = stops.size >= MIN_GRADIENT_STOPS,
        ) {
          Text(stringResource(R.string.ui_save))
        }
      }

      Spacer(Modifier.height(18.dp))
      Text(
        text = stringResource(R.string.gradient_builder_saved),
        style = OndaliraText.sectionHeader,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(Modifier.height(8.dp))
      if (saved.isEmpty()) {
        Text(
          text = stringResource(R.string.gradient_builder_saved_empty),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 4.dp),
        )
      } else {
        saved.forEach { gradient ->
          SavedGradientRowItem(
            gradient = gradient,
            selected = serializeAccentGradientColors(gradient.stops) == stopsValue,
            onSelect = {
              updateStops(gradient.stops)
              name = gradient.name
              editingIndex = 0
            },
            onDelete = {
              preferences.savedCustomGradients.set(
                serializeSavedGradients(savedGradientsWithRemoved(saved, gradient)),
              )
            },
          )
        }
      }
    }
  }
}

@Composable
private fun SavedGradientRowItem(
  gradient: SavedGradient,
  selected: Boolean,
  onSelect: () -> Unit,
  onDelete: () -> Unit,
) {
  Surface(
    onClick = onSelect,
    shape = RoundedCornerShape(14.dp),
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border =
      if (selected) {
        androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
      } else {
        null
      },
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(vertical = 3.dp)
        .semantics {
          role = Role.RadioButton
          this.selected = selected
          contentDescription = gradient.name
        },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .width(72.dp)
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.horizontalGradient(gradient.stops)),
      )
      Text(
        text = gradient.name,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
        Icon(
          imageVector = Icons.RoundedFilled.Delete,
          contentDescription =
            stringResource(R.string.gradient_builder_delete_saved, gradient.name),
          modifier = Modifier.size(19.dp),
        )
      }
    }
  }
}

/**
 * Saved gradients as a quick-pick row for the accent/text gradient pickers:
 * tap applies, the small delete removes it from the saved list.
 */
@Composable
internal fun SavedGradientsQuickRow(
  preferences: AppearancePreferences,
  selectedStopsValue: String,
  onSelect: (SavedGradient) -> Unit,
  modifier: Modifier = Modifier,
) {
  val savedValue by preferences.savedCustomGradients.collectAsState()
  val saved = remember(savedValue) { parseSavedGradients(savedValue) }
  if (saved.isEmpty()) return
  Column(modifier = modifier) {
    Text(
      text = stringResource(R.string.gradient_builder_saved),
      style = MaterialTheme.typography.bodyMedium,
      fontWeight = FontWeight.SemiBold,
      color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(8.dp))
    Row(
      modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      saved.forEach { gradient ->
        val selected = serializeAccentGradientColors(gradient.stops) == selectedStopsValue
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Box(
            modifier =
              Modifier
                .width(92.dp)
                .height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.horizontalGradient(gradient.stops))
                .border(
                  width = if (selected) 3.dp else 1.dp,
                  color =
                    if (selected) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.outlineVariant
                    },
                  shape = RoundedCornerShape(14.dp),
                )
                .clickable { onSelect(gradient) }
                .semantics {
                  role = Role.RadioButton
                  this.selected = selected
                  contentDescription = gradient.name
                },
          )
          Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = gradient.name,
              style = MaterialTheme.typography.labelSmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.width(64.dp),
            )
            Icon(
              imageVector = Icons.RoundedFilled.Close,
              contentDescription =
                stringResource(R.string.gradient_builder_delete_saved, gradient.name),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier =
                Modifier
                  .size(16.dp)
                  .clickable {
                    preferences.savedCustomGradients.set(
                      serializeSavedGradients(savedGradientsWithRemoved(saved, gradient)),
                    )
                  },
            )
          }
        }
      }
    }
  }
}
