/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppLetterSpacing
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppTextWeight
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton

/**
 * Whole-app text styling: weight (Regular/Medium/Bold step shift) and
 * letter spacing (Compact/Default/Spacious), applied through the
 * typography to every screen. Selecting applies immediately, so the
 * preview card — and the app behind the sheet — show the real result.
 * Medium + Default is the designed look, unchanged.
 */
@Composable
internal fun TextStyleSheet(
  preferences: AppearancePreferences,
  onDismiss: () -> Unit,
) {
  val weight by preferences.appTextWeight.collectAsState()
  val spacing by preferences.appLetterSpacing.collectAsState()

  AppPickerSheet(
    onDismissRequest = onDismiss,
    title = stringResource(R.string.pref_appearance_text_style_title),
    subtitle = stringResource(R.string.pref_appearance_text_style_sheet_summary),
    actions = {
      TextButton(
        onClick = {
          preferences.appTextWeight.set(AppTextWeight.Medium)
          preferences.appLetterSpacing.set(AppLetterSpacing.Default)
        },
      ) {
        Text(stringResource(R.string.text_style_reset))
      }
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.ui_done))
      }
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
          verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
          Text(
            text = stringResource(R.string.text_style_preview_title),
            style = OndaliraText.pageTitle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = stringResource(R.string.text_style_preview_card),
            style = OndaliraText.cardTitle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.text_style_preview_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Spacer(Modifier.height(18.dp))
      Text(
        text = stringResource(R.string.text_style_section_weight),
        style = OndaliraText.sectionHeader,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppTextWeight.entries.forEach { option ->
          StyleChip(
            label = stringResource(option.titleRes),
            selected = weight == option,
            modifier = Modifier.weight(1f),
            previewWeight =
              FontWeight(
                (FontWeight.Medium.weight + option.weightDelta).coerceIn(100, 900),
              ),
            previewLetterSpacing = spacing.deltaSp,
            onClick = { preferences.appTextWeight.set(option) },
          )
        }
      }

      Spacer(Modifier.height(18.dp))
      Text(
        text = stringResource(R.string.text_style_section_spacing),
        style = OndaliraText.sectionHeader,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(horizontal = 4.dp),
      )
      Spacer(Modifier.height(10.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        AppLetterSpacing.entries.forEach { option ->
          StyleChip(
            label = stringResource(option.titleRes),
            selected = spacing == option,
            modifier = Modifier.weight(1f),
            previewWeight = FontWeight.SemiBold,
            previewLetterSpacing = option.deltaSp,
            onClick = { preferences.appLetterSpacing.set(option) },
          )
        }
      }
    }
  }
}

@Composable
private fun StyleChip(
  label: String,
  selected: Boolean,
  modifier: Modifier = Modifier,
  previewWeight: FontWeight,
  previewLetterSpacing: Float,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color =
      if (selected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerLow
      },
    modifier = modifier.semantics { this.selected = selected },
  ) {
    Text(
      text = label,
      style =
        MaterialTheme.typography.labelLarge.copy(
          fontWeight = previewWeight,
          letterSpacing = previewLetterSpacing.sp,
        ),
      color =
        if (selected) {
          MaterialTheme.colorScheme.onPrimaryContainer
        } else {
          MaterialTheme.colorScheme.onSurfaceVariant
        },
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
    )
  }
}
