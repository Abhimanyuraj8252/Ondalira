// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import io.github.abhimanyuraj8252.ondalira.ui.components.rememberPopupBlur
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.preferences.DeveloperInspectorHost
import io.github.abhimanyuraj8252.ondalira.ui.theme.appDialogEnter

internal enum class DialogActionEmphasis { None, Primary, Secondary }

internal val LocalDialogActionEmphasis = staticCompositionLocalOf { DialogActionEmphasis.None }

/** Clean Material-inspired dialog shell with optional Soft Optical Glass backing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppAlertDialog(
  onDismissRequest: () -> Unit,
  confirmButton: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  dismissButton: (@Composable () -> Unit)? = null,
  icon: (@Composable () -> Unit)? = null,
  title: (@Composable () -> Unit)? = null,
  text: (@Composable () -> Unit)? = null,
  shape: Shape = MaterialTheme.shapes.extraLarge,
  containerColor: Color = OndaliraSurface.dialogColor(),
  iconContentColor: Color = AlertDialogDefaults.iconContentColor,
  titleContentColor: Color = AlertDialogDefaults.titleContentColor,
  textContentColor: Color = AlertDialogDefaults.textContentColor,
  tonalElevation: Dp = AlertDialogDefaults.TonalElevation,
  properties: DialogProperties = DialogProperties(),
  singleRowActions: Boolean = false,
  scrollableBody: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  val configuration = LocalConfiguration.current
  val compactHeight = configuration.screenHeightDp < 500 || configuration.fontScale >= 1.35f
  val maximumHeight =
    (configuration.screenHeightDp.dp - if (compactHeight) 24.dp else 48.dp).coerceAtLeast(120.dp)
  val sectionPadding = if (compactHeight) 10.dp else 16.dp
  val bodyScrollState = rememberScrollState()
  val hasHeader = title != null || icon != null
  val unifiedShape = shape
  val popupBlur = if (glass) rememberPopupBlur(containerColor, unifiedShape) else null
  val surfaceColor = popupBlur?.surfaceColor ?: containerColor
  BasicAlertDialog(onDismissRequest = onDismissRequest, modifier = modifier, properties = properties) {
    Surface(
      modifier =
        Modifier.appDialogEnter().then(popupBlur?.modifier ?: Modifier)
          .then(io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheenModifier(unifiedShape, glass)),
      shape = unifiedShape,
      color = surfaceColor,
      border = OndaliraSurface.cardBorder(selected = false, glass = glass),
      tonalElevation = if (glass) 0.dp else tonalElevation,
    ) {
      Box {
      Column(
        modifier =
          Modifier
            .widthIn(min = 260.dp, max = 520.dp)
            .heightIn(max = maximumHeight),
      ) {
        if (hasHeader) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(
                  start = if (compactHeight) 16.dp else 22.dp,
                  end = if (compactHeight) 16.dp else 22.dp,
                  top = if (compactHeight) 14.dp else 20.dp,
                  bottom = if (text != null) 8.dp else 14.dp,
                ),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            if (icon != null) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = OndaliraSurface.softAccentPillColor(colors.primary, glass),
                contentColor = colors.primary,
              ) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) { icon() }
              }
            }
            if (title != null) {
              Box(Modifier.weight(1f).semantics { heading() }) {
                ProvideTextStyle(
                  io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle.copy(color = titleContentColor),
                ) { title() }
              }
            }
          }
        }
        if (text != null) {
          Box(
            Modifier
              .fillMaxWidth()
              .weight(1f, fill = false)
              .padding(
                start = if (compactHeight) 16.dp else 22.dp,
                end = if (compactHeight) 16.dp else 22.dp,
                top = if (hasHeader) 4.dp else sectionPadding,
                bottom = if (compactHeight) 12.dp else 16.dp,
              )
              .then(if (scrollableBody) Modifier.verticalScroll(bodyScrollState) else Modifier),
          ) {
            ProvideTextStyle(io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.bodyText.copy(color = textContentColor)) { text() }
          }
        }
        HorizontalDivider(
          modifier = Modifier.padding(horizontal = 16.dp),
          color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
        )
        Box(modifier = Modifier.fillMaxWidth()) {
          if (singleRowActions) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              if (dismissButton != null) {
                CompositionLocalProvider(
                  LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary,
                ) { dismissButton() }
              }
              Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.CenterEnd) {
                CompositionLocalProvider(
                  LocalDialogActionEmphasis provides DialogActionEmphasis.Primary,
                ) { confirmButton() }
              }
            }
          } else {
            FlowRow(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
              horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
              verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              if (dismissButton != null) {
                CompositionLocalProvider(
                  LocalDialogActionEmphasis provides DialogActionEmphasis.Secondary,
                ) { dismissButton() }
              }
              CompositionLocalProvider(
                LocalDialogActionEmphasis provides DialogActionEmphasis.Primary,
              ) { confirmButton() }
            }
          }
        }
      }
      // Inspector inside the dialog window too (separate window).
      DeveloperInspectorHost(modifier = Modifier.matchParentSize())
      }
    }
  }
}
