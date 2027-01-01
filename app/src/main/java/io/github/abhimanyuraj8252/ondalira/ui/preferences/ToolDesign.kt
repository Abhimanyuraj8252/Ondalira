// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalIsGrayTheme
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen

/**
 * Shared design language for every tool screen, identical to the Developer Mode
 * page: one compact grouped card per section — never a big card holding more
 * cards. Rows sit directly on the card face, separated by hairline dividers
 * inset to the text column, so the lining reads as one clean grid:
 * 18dp card corners, 12dp row inset, 40dp emblem (46dp in the hero),
 * ExtraBold title over a wrapping summary, no dead space.
 *
 * Text contract: nothing is ellipsized or clipped — titles, summaries, chips
 * and button labels wrap in full. Colours come only from
 * [MaterialTheme.colorScheme] / [OndaliraSurface] tokens (the emblem palette
 * is the theme's own folder palette), so light, dark, gray and Liquid Glass
 * (translucent fill + optical rim + sheen) render the exact same geometry;
 * gray mode falls back to the neutral primary accent. Each tool keeps its
 * own identity through its icon, accent key, category and stat chips.
 */

/** The one card shape of the tool pages, matching Developer Mode. */
internal val ToolCardShape = RoundedCornerShape(18.dp)

/** Stable per-tool accent from the theme palette; neutral in gray mode. */
@Composable
internal fun toolAccent(accentKey: String): Color =
  if (LocalIsGrayTheme.current) {
    MaterialTheme.colorScheme.primary
  } else {
    OndaliraSurface.folderColorFor(accentKey)
  }

/** Colourful rounded emblem tile that identifies a tool at a glance. */
@Composable
internal fun ToolEmblem(
  icon: AppIcon,
  accentKey: String,
  modifier: Modifier = Modifier,
  size: Dp = 40.dp,
) {
  val accent = toolAccent(accentKey)
  val glass = LocalSoftGlassActive.current
  Surface(
    shape = RoundedCornerShape(size * 0.32f),
    color = OndaliraSurface.softAccentPillColor(accent, glass),
    border = OndaliraSurface.cardBorder(glass = glass),
    modifier = modifier.size(size),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(size * 0.52f), tint = accent)
    }
  }
}

/** Small pill label (category / stat). Wraps in full, never ellipsizes. */
@Composable
internal fun ToolInfoChip(
  text: String,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
  accentKey: String? = null,
) {
  val cs = MaterialTheme.colorScheme
  val glass = LocalSoftGlassActive.current
  Surface(
    shape = CircleShape,
    color = OndaliraSurface.actionChipColor(glass),
    border = OndaliraSurface.cardBorder(glass = glass),
    modifier = modifier,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      if (icon != null) {
        Icon(
          icon,
          contentDescription = null,
          modifier = Modifier.size(14.dp),
          tint = if (accentKey != null) toolAccent(accentKey) else cs.primary,
        )
      }
      Text(
        text = text,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.chipLabel,
        color = cs.onSurface,
      )
    }
  }
}

/**
 * The one grouped card surface of the tool pages: 18dp corners, hairline
 * border, glass sheen in Liquid Glass. Content clips to the card corners so
 * row ripples never square off the lining. Put rows directly inside,
 * separated by [ToolRowDivider] — do not nest another card in here.
 */
@Composable
internal fun ToolGroupedCard(
  modifier: Modifier = Modifier,
  elevated: Boolean = false,
  content: @Composable ColumnScope.() -> Unit,
) {
  val glass = LocalSoftGlassActive.current
  Surface(
    shape = ToolCardShape,
    color = OndaliraSurface.cardColor(elevated = elevated, glass = glass),
    border = OndaliraSurface.cardBorder(glass = glass),
    modifier = modifier.fillMaxWidth().ondaliraGlassSheen(ToolCardShape, glass),
  ) {
    Column(Modifier.clip(ToolCardShape), content = content)
  }
}

/**
 * Hairline between grouped rows, inset to the text column
 * (12dp row inset + 40dp emblem + 12dp gap = 64dp). Pass a smaller [inset]
 * for rows without an emblem so the line still starts under the text.
 */
@Composable
internal fun ToolRowDivider(inset: Dp = 68.dp) {
  val glass = LocalSoftGlassActive.current
  HorizontalDivider(
    modifier = Modifier.padding(start = inset, end = 16.dp),
    thickness = 0.85.dp,
    color = OndaliraSurface.dividerColor(glass = glass),
  )
}

/** Bold section header sitting directly above its grouped card. */
@Composable
internal fun ToolSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
) {
  io.github.abhimanyuraj8252.ondalira.presentation.components.AppSectionHeader(
    title = title,
    subtitle = subtitle?.takeIf { it.isNotBlank() },
    modifier = modifier,
  )
}

/**
 * One tappable option row on the grouped-card face — emblem, bold title over
 * a wrapping summary, chevron. No nested card, no dead space.
 */
@Composable
internal fun ToolOptionRow(
  title: String,
  summary: String,
  icon: AppIcon,
  accentKey: String,
  modifier: Modifier = Modifier,
  onClick: (() -> Unit)? = null,
  trailing: (@Composable () -> Unit)? = null,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 13.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    ToolEmblem(icon = icon, accentKey = accentKey, size = 40.dp)
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        title,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
        color = cs.onSurface,
      )
      if (summary.isNotBlank()) {
        Text(
          summary,
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
          color = cs.onSurfaceVariant,
        )
      }
    }
    if (trailing != null) {
      trailing()
    } else if (onClick != null) {
      Icon(
        Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = cs.onSurfaceVariant,
      )
    }
  }
}

/**
 * Tool hero header, same compact geometry as the Developer Mode hero:
 * 46dp emblem + category + bold tool name, one wrapping summary, live stat
 * chips underneath. Each tool passes its own icon, accent key, summary and
 * stats, so no two tool screens open the same way.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ToolHero(
  icon: AppIcon,
  title: String,
  summary: String,
  category: String,
  accentKey: String,
  modifier: Modifier = Modifier,
  stats: List<String> = emptyList(),
) {
  val cs = MaterialTheme.colorScheme
  ToolGroupedCard(modifier = modifier, elevated = true) {
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
      verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ToolEmblem(icon = icon, accentKey = accentKey, size = 46.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
          Text(
            text = category.uppercase(),
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = toolAccent(accentKey),
          )
          Text(
            text = title,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
            color = cs.onSurface,
          )
        }
      }
      Text(
        text = summary,
        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
        color = cs.onSurfaceVariant,
      )
      if (stats.isNotEmpty()) {
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          stats.forEach { stat -> ToolInfoChip(text = stat, accentKey = accentKey) }
        }
      }
    }
  }
}

/**
 * Grouped options/result section: emblem-led compact header row on the card
 * face, a hairline divider inset to the text column, then the tool-specific
 * content at the same 12dp inset. Content must be rows/controls directly —
 * never another card.
 */
@Composable
internal fun ToolSectionCard(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  icon: AppIcon? = null,
  accentKey: String = title,
  content: @Composable ColumnScope.() -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  ToolGroupedCard(modifier = modifier) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      if (icon != null) ToolEmblem(icon = icon, accentKey = accentKey, size = 40.dp)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = title,
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
          color = cs.onSurface,
        )
        if (!subtitle.isNullOrBlank()) {
          Text(
            text = subtitle,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
            color = cs.onSurfaceVariant,
          )
        }
      }
    }
    ToolRowDivider(inset = if (icon != null) 68.dp else 16.dp)
    Column(
      modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
      content = content,
    )
  }
}

/**
 * Compact pill primary action. Minimum 48dp tall; a long label wraps in full
 * to centred lines instead of being clipped, and the icon never pushes the
 * text off the pill.
 */
@Composable
internal fun ToolPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
  enabled: Boolean = true,
) {
  Button(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      textAlign = TextAlign.Center,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}

/** Compact pill secondary action with the same wrap-in-full label contract. */
@Composable
internal fun ToolSecondaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  icon: AppIcon? = null,
  enabled: Boolean = true,
) {
  val cs = MaterialTheme.colorScheme
  OutlinedButton(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    border = BorderStroke(1.dp, cs.outlineVariant),
    colors = ButtonDefaults.outlinedButtonColors(contentColor = cs.onSurface),
    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
    modifier = modifier.fillMaxWidth().heightIn(min = 44.dp),
  ) {
    if (icon != null) {
      Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
      Spacer(Modifier.width(8.dp))
    }
    Text(
      text = text,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      textAlign = TextAlign.Center,
      modifier = Modifier.weight(1f, fill = false),
    )
  }
}
