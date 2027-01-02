/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.browser.dialogs

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.preferences.BrowserPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.FoldersPreferences
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppPickerSheet
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.rememberTvInitialFocusRequester
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusGroup
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvFocusHighlight
import io.github.abhimanyuraj8252.ondalira.ui.player.controls.components.tvInitialFocus
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppMotion
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import io.github.abhimanyuraj8252.ondalira.ui.utils.rememberAppHaptics
import kotlin.math.roundToInt
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider as Slider
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SortDialog(
  isOpen: Boolean,
  onDismiss: () -> Unit,
  title: String,
  sortType: String,
  onSortTypeChange: (String) -> Unit,
  sortOrderAsc: Boolean,
  onSortOrderChange: (Boolean) -> Unit,
  types: List<String>,
  icons: List<AppIcon>,
  getLabelForType: (String, Boolean) -> Pair<String, String>,
  modifier: Modifier = Modifier,
  libraryFilters: Boolean = false,
  mediaTypeToggles: List<VisibilityToggle> = emptyList(),
  visibilityToggles: List<VisibilityToggle> = emptyList(),
  viewModeSelector: MultiViewModeSelector? = null,
  layoutModeSelector: ViewModeSelector? = null,
  manualGridToggle: VisibilityToggle? = null,
  folderGridColumnSelector: GridColumnSelector? = null,
  videoGridColumnSelector: GridColumnSelector? = null,
  showSortOptions: Boolean = true,
  enableViewModeOptions: Boolean = true,
  enableLayoutModeOptions: Boolean = true,
) {
  if (!isOpen) return

  // The same movable content is reused by Home's Folder, Tree and Library call sites.
  // Moving only the open flag would recreate the modal and replay its opening animation.
  val sharedDialog = LocalBrowserSortDialogState.current
  val sheetContent: @Composable () -> Unit = {
    val haptics = rememberAppHaptics()
    // Secondary sections (Library filters, Media types, Fields) all start
    // collapsed every time the sheet opens and expand on tap; the collapsed
    // header summary keeps the current selection visible.
    var isFieldsExpanded by rememberSaveable { mutableStateOf(false) }
    var isMediaTypesExpanded by rememberSaveable { mutableStateOf(false) }

    val (ascLabel, descLabel) = getLabelForType(sortType, sortOrderAsc)

    AppPickerSheet(
      onDismissRequest = onDismiss,
      title = title,
      actions = {},
      modifier = modifier,
      // Opaque sheet surface (no backdrop blur) for this dense control sheet.
      // The fixed line that used to cut through the A-Z/Z-A pill was the sheet
      // border drawn from the window top (see ResponsiveBottomSheet); the
      // section hairlines that lined this sheet are gone too — titles and
      // spacing separate the sections now.
      opaqueContainer = true,
    ) {
      Column {
        Column(
          modifier = Modifier.fillMaxWidth(),
        ) {
          if (showSortOptions) {
            DialogSectionTitle(
              text =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_sort_by),
            )
            SortTypeSelector(
              sortType = sortType,
              onSortTypeChange = onSortTypeChange,
              types = types,
              icons = icons,
              modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(6.dp))
            SortOrderSelector(
              sortOrderAsc = sortOrderAsc,
              onSortOrderChange = onSortOrderChange,
              ascLabel = ascLabel,
              descLabel = descLabel,
              modifier = Modifier.fillMaxWidth(),
            )
          }

          if (viewModeSelector != null) {
            DialogSectionTitle(text = viewModeSelector.label)
            // Reference pill-in-pill control, not M3 SegmentedButton: the M3
            // border lining (double vertical rules + square selected edge
            // inside a rounded outline) read as a stray line across the
            // control while the sheet scrolled, and its check icon squeezed
            // "Library". Segment widths follow label length here.
            io.github.abhimanyuraj8252.ondalira.ui.browser.components.OndaliraSegmentedBar(
              segments =
                viewModeSelector.options.map { option ->
                  io.github.abhimanyuraj8252.ondalira.ui.browser.components.ReferenceSegment(
                    label = option.label,
                    icon = option.icon,
                  )
                },
              selectedIndex = viewModeSelector.options.indexOfFirst { it.isSelected }.coerceAtLeast(0),
              onSelect = { index ->
                val option = viewModeSelector.options[index]
                if (!option.isSelected) {
                  option.onClick()
                  haptics.selection(true)
                }
              },
              enabled = enableViewModeOptions,
            )
          }

          if (layoutModeSelector != null) {
            DialogSectionTitle(text = layoutModeSelector.label)
            // A page with three layouts owns its own selection, so the third option decides whether
            // the middle one is the one showing; with only two the flag still describes both.
            val thirdSelected = layoutModeSelector.thirdOption?.isSelected == true
            val isFirstSelected = layoutModeSelector.isFirstOptionSelected && !thirdSelected
            val options =
              buildList {
                add(
                  ViewModeOption(
                    label = layoutModeSelector.firstOptionLabel,
                    icon = layoutModeSelector.firstOptionIcon,
                    isSelected = isFirstSelected,
                    onClick = { layoutModeSelector.onViewModeChange(true) },
                  ),
                )
                add(
                  ViewModeOption(
                    label = layoutModeSelector.secondOptionLabel,
                    icon = layoutModeSelector.secondOptionIcon,
                    isSelected = !layoutModeSelector.isFirstOptionSelected && !thirdSelected,
                    onClick = { layoutModeSelector.onViewModeChange(false) },
                  ),
                )
                layoutModeSelector.thirdOption?.let(::add)
              }
            io.github.abhimanyuraj8252.ondalira.ui.browser.components.OndaliraSegmentedBar(
              segments =
                options.map { option ->
                  io.github.abhimanyuraj8252.ondalira.ui.browser.components.ReferenceSegment(
                    label = option.label,
                    icon = option.icon,
                  )
                },
              selectedIndex = options.indexOfFirst { it.isSelected }.coerceAtLeast(0),
              onSelect = { index ->
                val option = options[index]
                if (!option.isSelected) {
                  option.onClick()
                  haptics.selection(true)
                }
              },
              enabled = enableLayoutModeOptions,
            )
            val showSeparateLayout =
              !isFirstSelected &&
                layoutModeSelector.checkboxLabel != null &&
                layoutModeSelector.onCheckboxChange != null
            val showManualGrid = manualGridToggle != null && !isFirstSelected
            if (showSeparateLayout || showManualGrid) {
              Spacer(modifier = Modifier.height(4.dp))
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                if (layoutModeSelector.checkboxLabel != null && layoutModeSelector.onCheckboxChange != null) {
                  Row(
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                          value = layoutModeSelector.isCheckboxChecked,
                          enabled = enableLayoutModeOptions,
                          role = androidx.compose.ui.semantics.Role.Checkbox,
                          onValueChange = { checked ->
                            layoutModeSelector.onCheckboxChange.invoke(checked)
                            haptics.selection(checked)
                          },
                        ),
                    // Without this the label sits flush against the checkbox's own padding and reads
                    // as one glued block.
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    RoundedCheckbox(
                      checked = layoutModeSelector.isCheckboxChecked,
                      onCheckedChange = null,
                      enabled = enableLayoutModeOptions,
                    )
                    Text(
                      text = layoutModeSelector.checkboxLabel,
                      modifier = Modifier.weight(1f),
                      style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                }
                if (manualGridToggle != null && showManualGrid) {
                  val isEnabled = enableLayoutModeOptions && manualGridToggle.enabled
                  Row(
                    modifier =
                      Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .toggleable(
                          value = manualGridToggle.checked,
                          enabled = isEnabled,
                          role = androidx.compose.ui.semantics.Role.Checkbox,
                          onValueChange = { checked ->
                            manualGridToggle.onCheckedChange(checked)
                            haptics.selection(checked)
                          },
                        ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                  ) {
                    RoundedCheckbox(checked = manualGridToggle.checked, onCheckedChange = null, enabled = isEnabled)
                    Text(
                      text = manualGridToggle.label,
                      modifier = Modifier.weight(1f),
                      style = MaterialTheme.typography.bodyMedium,
                    )
                  }
                }
              }
            }
          }

          GridColumnsNextSection(
            folderGridColumnSelector = folderGridColumnSelector,
            videoGridColumnSelector = videoGridColumnSelector,
          )

          if (libraryFilters) LibraryFilters()
          if (mediaTypeToggles.isNotEmpty()) {
            ExpandableSectionCard(
              icon = Icons.RoundedFilled.Movie,
              title =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_media_types),
              summary =
                toggleSummary(
                  toggles = mediaTypeToggles,
                  emptyHint =
                    androidx.compose.ui.res
                      .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_media_types_hint),
                ),
              expanded = isMediaTypesExpanded,
              onToggle = { isMediaTypesExpanded = !isMediaTypesExpanded },
            ) {
              ToggleChipRow(mediaTypeToggles)
              // Plugin UI inside this section, below the chips; collapses to
              // nothing when no enabled plugin contributes here.
              io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
                "library.sort.mediaTypes",
                Modifier.padding(top = 12.dp),
                collapseWhenEmpty = true,
              )
            }
          }

          if (visibilityToggles.isNotEmpty()) {
            ExpandableSectionCard(
              icon = Icons.RoundedFilled.Visibility,
              title =
                androidx.compose.ui.res
                  .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_fields),
              summary =
                toggleSummary(
                  toggles = visibilityToggles,
                  emptyHint =
                    androidx.compose.ui.res
                      .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_fields_hint),
                ),
              expanded = isFieldsExpanded,
              onToggle = { isFieldsExpanded = !isFieldsExpanded },
            ) {
              FieldToggleChipRow(visibilityToggles)
              // Plugin UI inside the Fields section, below the field chips;
              // collapses to nothing when no enabled plugin contributes here.
              io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
                "library.sort.fields",
                Modifier.padding(top = 12.dp),
                collapseWhenEmpty = true,
              )
            }
          }

          // Plugin UI inside the sheet itself, below every option section;
          // collapses to nothing when no enabled plugin contributes here.
          io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
            "library.sort",
            Modifier.padding(top = 16.dp),
            collapseWhenEmpty = true,
          )

          // Board footer: one big filled Done button.
          Spacer(modifier = Modifier.height(20.dp))
          androidx.compose.material3.Button(
            onClick = onDismiss,
            shape = RoundedCornerShape(16.dp),
            colors =
              androidx.compose.material3.ButtonDefaults.buttonColors(
                containerColor = io.github.abhimanyuraj8252.ondalira.ui.browser.components.referenceSelectedColor(),
                contentColor = io.github.abhimanyuraj8252.ondalira.ui.browser.components.referenceOnSelectedColor(),
              ),
            modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
          ) {
            Icon(
              imageVector = Icons.RoundedFilled.Check,
              contentDescription = null,
              modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
              text = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ui_done),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(modifier = Modifier.height(8.dp))
        }
      }
    }
  }
  if (sharedDialog != null && sharedDialog.isOpen.value) {
    sharedDialog.content(sheetContent)
  } else {
    sheetContent()
  }
}

@Composable
private fun SortTypeSelector(
  sortType: String,
  onSortTypeChange: (String) -> Unit,
  types: List<String>,
  icons: List<AppIcon>,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberAppHaptics()
  val initialFocusRequester = rememberTvInitialFocusRequester(types.isNotEmpty(), requestKey = sortType)
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .tvFocusGroup()
        .selectableGroup()
        .horizontalScroll(rememberScrollState()),
    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    types.forEachIndexed { index, type ->
      val selected = sortType == type
      val containerColor by animateColorAsState(
        targetValue =
          if (selected) {
            io.github.abhimanyuraj8252.ondalira.ui.browser.components.referenceSelectedColor()
          } else {
            MaterialTheme.colorScheme.surfaceContainerHighest
          },
        animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
        label = "sortSelectionColor",
      )
      Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.padding(2.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(64.dp)
              .clip(AppShapeScale.large)
              .background(containerColor)
              .then(if (selected) Modifier.tvInitialFocus(initialFocusRequester) else Modifier)
              .tvFocusHighlight(AppShapeScale.large, focusedScale = 1.04f)
              .selectable(
                selected = selected,
                role = Role.RadioButton,
                onClick = {
                  if (!selected) {
                    onSortTypeChange(type)
                    haptics.selection(true)
                  }
                },
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = true),
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icons[index],
            contentDescription = type,
            modifier = Modifier.size(30.dp),
            tint =
              if (selected) {
                io.github.abhimanyuraj8252.ondalira.ui.browser.components.referenceOnSelectedColor()
              } else {
                MaterialTheme.colorScheme.onSurfaceVariant
              },
          )
        }
        Text(
          text = type,
          style = MaterialTheme.typography.labelSmall,
          fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
          color =
            if (selected) {
              MaterialTheme.colorScheme.primary
            } else {
              MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
      }
    }
  }
}

@Composable
private fun SortOrderSelector(
  sortOrderAsc: Boolean,
  onSortOrderChange: (Boolean) -> Unit,
  ascLabel: String,
  descLabel: String,
  modifier: Modifier = Modifier,
) {
  val haptics = rememberAppHaptics()
  val options = listOf(ascLabel, descLabel)
  val selectedIndex = if (sortOrderAsc) 0 else 1

  // Same pill-in-pill control as View Mode / Layout: no M3 border lining
  // across A-Z / Z-A while the sheet scrolls, selected side is a full pill.
  io.github.abhimanyuraj8252.ondalira.ui.browser.components.OndaliraSegmentedBar(
    segments =
      listOf(
        io.github.abhimanyuraj8252.ondalira.ui.browser.components.ReferenceSegment(
          label = ascLabel,
          icon = Icons.RoundedFilled.KeyboardArrowUp,
        ),
        io.github.abhimanyuraj8252.ondalira.ui.browser.components.ReferenceSegment(
          label = descLabel,
          icon = Icons.RoundedFilled.KeyboardArrowDown,
        ),
      ),
    selectedIndex = selectedIndex,
    onSelect = { index ->
      if (index != selectedIndex) {
        onSortOrderChange(index == 0)
        haptics.selection(true)
      }
    },
    modifier = modifier,
  )
}
@Composable
private fun DialogSectionTitle(text: String) {
  Text(
    text = text,
    style = MaterialTheme.typography.titleMedium,
    fontWeight = FontWeight.Bold,
    modifier = Modifier.padding(top = 12.dp, bottom = 8.dp),
  )
}

/**
 * One shared card for every secondary, tap-to-expand section of this sheet
 * (Library filters, Media types, Fields) so no section looks plainer or more
 * open than the others: tinted leading icon, bold title, a summary of what is
 * currently selected (visible while collapsed, so a chosen filter is never
 * hidden), and a clear chevron in its own circle. The card and its border are
 * part of the scrolling content, never a fixed line across the sheet.
 */
@Composable
private fun ExpandableSectionCard(
  icon: AppIcon,
  title: String,
  summary: String,
  expanded: Boolean,
  onToggle: () -> Unit,
  content: @Composable () -> Unit,
) {
  val haptics = rememberAppHaptics()
  val colors = MaterialTheme.colorScheme
  val chevronRotation by animateFloatAsState(
    targetValue = if (expanded) 180f else 0f,
    animationSpec = AppMotion.spatial(tween(durationMillis = 250), snap()),
    label = "sectionChevronRotation",
  )
  val actionLabel =
    androidx.compose.ui.res.stringResource(
      if (expanded) {
        io.github.abhimanyuraj8252.ondalira.R.string.generic_collapse
      } else {
        io.github.abhimanyuraj8252.ondalira.R.string.generic_expand
      },
    )
  val stateLabel =
    androidx.compose.ui.res.stringResource(
      if (expanded) {
        io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_expanded
      } else {
        io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_collapsed
      },
    )
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .padding(top = 12.dp)
        .clip(MaterialTheme.shapes.large)
        .background(OndaliraSurface.cardColor())
        .border(1.dp, colors.outlineVariant.copy(alpha = 0.35f), MaterialTheme.shapes.large)
        .animateContentSize(
          animationSpec = AppMotion.spatial(tween(durationMillis = 250), snap()),
        ),
  ) {
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .heightIn(min = 64.dp)
          .semantics { stateDescription = stateLabel }
          .clickable(role = Role.Button, onClickLabel = actionLabel) {
            haptics.selection(!expanded)
            onToggle()
          }.padding(horizontal = 14.dp, vertical = 12.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(colors.primary.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = colors.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = summary,
          style = MaterialTheme.typography.bodySmall,
          color = colors.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Box(
        modifier =
          Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(OndaliraSurface.actionChipColor()),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = Icons.RoundedFilled.ExpandMore,
          contentDescription = null,
          tint = if (expanded) colors.primary else colors.onSurfaceVariant,
          modifier =
            Modifier
              .size(22.dp)
              .graphicsLayer { rotationZ = chevronRotation },
        )
      }
    }
    if (expanded) {
      Column(modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)) {
        content()
      }
    }
  }
}

/** Collapsed-header summary: the selected options, or a hint when none are on. */
@Composable
private fun toggleSummary(
  toggles: List<VisibilityToggle>,
  emptyHint: String,
): String {
  val selected = toggles.filter { it.checked }.map { it.label }
  if (selected.isEmpty()) return emptyHint
  val shown = selected.take(3).joinToString(" · ")
  return if (selected.size > 3) {
    shown +
      " · " +
      androidx.compose.ui.res.stringResource(
        io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_more,
        selected.size - 3,
      )
  } else {
    shown
  }
}

/** Shared by the Media Types and Fields groups so the two chip rows cannot drift apart. */
@Composable
private fun ToggleChipRow(toggles: List<VisibilityToggle>) {
  FlowRow(
    modifier =
      Modifier
        .fillMaxWidth()
        .wrapContentHeight(align = Alignment.Top),
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    toggles.forEach { toggle ->
      FilterChip(
        colors = OndaliraControls.filterColors(),
        shape = AppShapeScale.medium,
        selected = toggle.checked,
        onClick = { toggle.onCheckedChange(!toggle.checked) },
        enabled = toggle.enabled,
        label = { Text(text = toggle.label) },
        border =
          FilterChipDefaults.filterChipBorder(
            enabled = toggle.enabled,
            selected = toggle.checked,
            selectedBorderWidth = 1.dp,
            selectedBorderColor = MaterialTheme.colorScheme.primary,
          ),
      )
    }
  }
}

/** Expressive selection chips are used only for the expanded Fields options. */
@Composable
private fun OptionChip(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  icon: AppIcon? = null,
  singleChoice: Boolean = false,
) {
  val haptics = rememberAppHaptics()
  FilterChip(
    selected = selected,
    onClick = {
      if (enabled && !(singleChoice && selected)) {
        onClick()
        haptics.selection(!selected)
      }
    },
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .tvFocusHighlight(AppShapeScale.medium, focusedScale = 1.03f),
    enabled = enabled,
    label = { Text(text = label, style = MaterialTheme.typography.labelLarge) },
    leadingIcon =
      if (icon != null) {
        { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(18.dp)) }
      } else {
        null
      },
    trailingIcon =
      if (selected) {
        { Icon(imageVector = Icons.RoundedFilled.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
      } else {
        null
      },
    shape = AppShapeScale.medium,
    colors =
      FilterChipDefaults.filterChipColors(
        containerColor = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.actionChipColor(),
        labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
        iconColor = MaterialTheme.colorScheme.onSurfaceVariant,
        selectedContainerColor = MaterialTheme.colorScheme.primary,
        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
        selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
        selectedTrailingIconColor = MaterialTheme.colorScheme.onPrimary,
      ),
    border = null,
  )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldToggleChipRow(toggles: List<VisibilityToggle>) {
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    toggles.forEach { toggle ->
      OptionChip(
        label = toggle.label,
        selected = toggle.checked,
        onClick = { toggle.onCheckedChange(!toggle.checked) },
        enabled = toggle.enabled,
        modifier = Modifier.semantics { role = Role.Checkbox },
      )
    }
  }
}

@Composable
private fun GridColumnsNextSection(
  folderGridColumnSelector: GridColumnSelector?,
  videoGridColumnSelector: GridColumnSelector?,
) {
  if (folderGridColumnSelector == null && videoGridColumnSelector == null) return

  val haptic = rememberAppHaptics()

  if (folderGridColumnSelector != null && videoGridColumnSelector != null) {
    DialogSectionTitle(
      text =
        androidx.compose.ui.res
          .stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_grid_columns),
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = folderGridColumnSelector.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (folderGridColumnSelector.unitSuffix.isEmpty()) {
                "${folderGridColumnSelector.currentValue}"
              } else {
                "${folderGridColumnSelector.currentValue} ${folderGridColumnSelector.unitSuffix}"
              },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = folderGridColumnSelector.currentValue.toFloat(),
          onValueChange = {
            val newValue = it.roundToInt()
            if (newValue != folderGridColumnSelector.currentValue) {
              folderGridColumnSelector.onValueChange(newValue)
              haptic.tick()
            }
          },
          valueRange = folderGridColumnSelector.valueRange,
          steps = folderGridColumnSelector.steps,
          modifier = Modifier.fillMaxWidth().tvFocusHighlight(RoundedCornerShape(8.dp), focusedScale = 1.01f),
        )
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text = videoGridColumnSelector.label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text =
              if (videoGridColumnSelector.unitSuffix.isEmpty()) {
                "${videoGridColumnSelector.currentValue}"
              } else {
                "${videoGridColumnSelector.currentValue} ${videoGridColumnSelector.unitSuffix}"
              },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
          )
        }
        Slider(
          value = videoGridColumnSelector.currentValue.toFloat(),
          onValueChange = {
            val newValue = it.roundToInt()
            if (newValue != videoGridColumnSelector.currentValue) {
              videoGridColumnSelector.onValueChange(newValue)
              haptic.tick()
            }
          },
          valueRange = videoGridColumnSelector.valueRange,
          steps = videoGridColumnSelector.steps,
          modifier = Modifier.fillMaxWidth().tvFocusHighlight(RoundedCornerShape(8.dp), focusedScale = 1.01f),
        )
      }
    }
  } else {
    val selector = folderGridColumnSelector ?: videoGridColumnSelector!!
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      DialogSectionTitle(text = selector.label)
      Text(
        text =
          if (selector.unitSuffix.isEmpty()) {
            "${selector.currentValue}"
          } else {
            "${selector.currentValue} ${selector.unitSuffix}"
          },
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
      )
    }
    Slider(
      value = selector.currentValue.toFloat(),
      onValueChange = {
        val newValue = it.roundToInt()
        if (newValue != selector.currentValue) {
          selector.onValueChange(newValue)
          haptic.tick()
        }
      },
      valueRange = selector.valueRange,
      steps = selector.steps,
      modifier = Modifier.fillMaxWidth().tvFocusHighlight(RoundedCornerShape(8.dp), focusedScale = 1.01f),
    )
  }
}

@Composable
private fun RoundedCheckbox(
  checked: Boolean,
  onCheckedChange: ((Boolean) -> Unit)?,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val checkColor = MaterialTheme.colorScheme.primary
  val uncheckedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
  val disabledAlpha = 0.38f

  val animatedBgColor by animateColorAsState(
    targetValue = if (checked) checkColor else Color.Transparent,
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "checkboxBg",
  )
  val animatedBorderColor by animateColorAsState(
    targetValue = if (checked) checkColor else uncheckedBorderColor,
    animationSpec = AppMotion.spatial(AppMotion.Effect.Color, snap()),
    label = "checkboxBorder",
  )

  val interactionModifier =
    if (onCheckedChange != null) {
      Modifier.clickable(
        enabled = enabled,
        role = Role.Checkbox,
        onClick = { onCheckedChange(!checked) },
      )
    } else {
      Modifier
    }

  Box(
    modifier =
      modifier
        .padding(8.dp)
        .size(20.dp)
        .graphicsLayer {
          if (!enabled) alpha = disabledAlpha
        }.background(animatedBgColor, CircleShape)
        .border(2.dp, animatedBorderColor, CircleShape)
        .then(interactionModifier),
    contentAlignment = Alignment.Center,
  ) {
    if (checked) {
      Icon(
        imageVector = Icons.RoundedFilled.Check,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onPrimary,
        modifier = Modifier.size(13.dp),
      )
    }
  }
}

data class VisibilityToggle(
  val label: String,
  val checked: Boolean,
  val onCheckedChange: (Boolean) -> Unit,
  val enabled: Boolean = true,
)

data class ViewModeOption(
  val label: String,
  val icon: AppIcon,
  val isSelected: Boolean,
  val onClick: () -> Unit,
)

data class MultiViewModeSelector(
  val label: String,
  val options: List<ViewModeOption>,
)

data class ViewModeSelector(
  val label: String,
  val firstOptionLabel: String,
  val secondOptionLabel: String,
  val firstOptionIcon: AppIcon,
  val secondOptionIcon: AppIcon,
  val isFirstOptionSelected: Boolean,
  val onViewModeChange: (Boolean) -> Unit,
  val checkboxLabel: String? = null,
  val isCheckboxChecked: Boolean = false,
  val onCheckboxChange: ((Boolean) -> Unit)? = null,
  /**
   * A third choice, for pages that have one — the snapshots' mosaic. When it is present it owns the
   * selection state: the caller passes [isFirstOptionSelected] = false and marks this one selected.
   */
  val thirdOption: ViewModeOption? = null,
)

data class GridColumnSelector(
  val label: String,
  val currentValue: Int,
  val onValueChange: (Int) -> Unit,
  val valueRange: ClosedFloatingPointRange<Float> = 1f..4f,
  val steps: Int = 2,
  val unitSuffix: String = "cols",
)

@Composable
internal fun LibraryFilters() {
  val prefs = koinInject<FoldersPreferences>()
  val browser = koinInject<BrowserPreferences>()
  // Same behaviour as Media types and Fields: collapsed when the sheet opens,
  // expanded on tap. The expanded state is deliberately not persisted — the
  // old persisted flag (default on) kept this section open on every visit
  // while the other sections started closed.
  var expanded by rememberSaveable { mutableStateOf(false) }
  val audio by browser.includeAudioBrowser.collectAsState()
  val hidden by prefs.sharedScanDotFolders.collectAsState()
  val master by prefs.includeNoMediaFolders.collectAsState()
  val scanMarkers by prefs.sharedScanMarkedFolders.collectAsState()
  val names by prefs.hiddenFolderMarkerNames.collectAsState()
  val ignored by prefs.sharedIgnoredMarkers.collectAsState()
  val library by prefs.libraryHiddenScanEnabled.collectAsState()
  val tree by prefs.treeHiddenScanEnabled.collectAsState()
  val folders by prefs.foldersHiddenScanEnabled.collectAsState()
  val isNoMedia: (String) -> Boolean = { io.github.abhimanyuraj8252.ondalira.utils.storage.normalizeHiddenMarkerName(it) == ".nomedia" }
  val marked = master && scanMarkers && names.any(isNoMedia) && ignored.none(isNoMedia)
  val colors = MaterialTheme.colorScheme
  val onLabel = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_on)
  val offLabel = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_off)
  ExpandableSectionCard(
    icon = Icons.RoundedFilled.Tune,
    title =
      androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_library_filters),
    summary =
      androidx.compose.ui.res.stringResource(
        io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_filters_summary,
        if (audio) onLabel else offLabel,
        if (hidden) onLabel else offLabel,
        if (marked) onLabel else offLabel,
      ),
    expanded = expanded,
    onToggle = { expanded = !expanded },
  ) {
    FilterSwitch(io.github.abhimanyuraj8252.ondalira.R.string.ond_audio, audio) { browser.includeAudioBrowser.set(it) }
    FilterSwitch(io.github.abhimanyuraj8252.ondalira.R.string.ond_hidden, hidden) { prefs.sharedScanDotFolders.set(it) }
    FilterSwitch(io.github.abhimanyuraj8252.ondalira.R.string.ond_marker, marked) { show ->
      if (show) {
        if (names.none(isNoMedia)) prefs.hiddenFolderMarkerNames.set(names + ".nomedia")
        // Enabling .nomedia alone must not expose previously disabled custom markers.
        val keepHidden = if (master && scanMarkers) ignored else ignored + names
        prefs.sharedIgnoredMarkers.set(keepHidden.filterNot(isNoMedia).toSet())
        prefs.sharedScanMarkedFolders.set(true)
        prefs.includeNoMediaFolders.set(true)
      } else {
        if (names.none { !isNoMedia(it) && it !in ignored }) prefs.includeNoMediaFolders.set(false)
        else prefs.sharedIgnoredMarkers.set(ignored + ".nomedia")
      }
    }
    val disabled = listOfNotNull("Library".takeUnless { library }, "Tree".takeUnless { tree }, "Folders".takeUnless { folders })
    Text(
      text =
        if (disabled.isEmpty()) {
          androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_filters_applies)
        } else {
          androidx.compose.ui.res.stringResource(
            io.github.abhimanyuraj8252.ondalira.R.string.ond_sort_filters_disabled,
            disabled.joinToString(),
          )
        },
      style = MaterialTheme.typography.bodySmall,
      color = colors.onSurfaceVariant,
      modifier = Modifier.padding(top = 4.dp),
    )
    // Plugin UI inside the Library filters section, below the switches;
    // collapses to nothing when no enabled plugin contributes here.
    io.github.abhimanyuraj8252.ondalira.ui.preferences.PluginContributionHost(
      "library.sort.filters",
      Modifier.padding(top = 12.dp),
      collapseWhenEmpty = true,
    )
  }
}

@Composable
private fun FilterSwitch(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
  Row(
    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = change),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(androidx.compose.ui.res.stringResource(label), Modifier.weight(1f).padding(end = 8.dp))
    io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(checked = checked, onCheckedChange = null)
  }
}
