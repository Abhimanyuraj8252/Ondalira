// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.presentation.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.AlternatingHeadingText
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalAlternatingTextColors
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.alternatingColorFor
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText

/**
 * The structured text blocks every screen must use instead of dropping bare
 * paragraphs on the page. One hierarchy everywhere:
 *
 * - [AppSectionHeader] — accent bar + extra-bold title (+ optional subtitle),
 *   aligned to the card edge it introduces.
 * - [AppInfoCard] — titled card whose interior is padded once, consistently.
 * - [AppBulletList] — real bullet rows: dot in its own gutter, bold lead-in,
 *   readable body, wrapped lines hang under the text (never under the dot).
 * - [AppTagFlow] — ID/permission/component names as tidy mono chips instead
 *   of a comma-separated wall of text.
 * - [AppCodeBlock] — header bar + copy, line numbers, horizontal scroll so
 *   code never wraps mid-token, monospace on a full line height.
 * - [AppStepHeader] — numbered badge, eyebrow, title, description, progress.
 * - [AppNotice] — status/warning text in a tinted, icon-led surface.
 * - [AppKeyValue] — label/value rows for manifest/detail listings.
 *
 * All surfaces go through [OndaliraSurface], so solid mode stays opaque and
 * Liquid Glass only appears when the user turned it on. No blur anywhere:
 * these are cheap flat surfaces, safe on low-end devices and in long lists.
 */

/** Reading paragraph with the shared body size/line-height. */
@Composable
fun AppBodyText(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Text(text, modifier = modifier, style = OndaliraText.bodyText, color = color)
}

/** Secondary/explanatory paragraph: subordinate, still comfortably readable. */
@Composable
fun AppSecondaryText(
  text: String,
  modifier: Modifier = Modifier,
  color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
  Text(text, modifier = modifier, style = OndaliraText.secondaryText, color = color)
}

/**
 * Section heading on the card grid: accent bar, extra-bold title, optional
 * subtitle aligned under the title. No page margin of its own — the caller
 * owns the page edge, so the bar lines up with the card below it.
 */
@Composable
fun AppSectionHeader(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(9.dp),
  ) {
    Box(
      modifier =
        Modifier
          .padding(top = 2.dp)
          .width(4.dp)
          .height(18.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(
            Brush.verticalGradient(
              listOf(
                androidx.compose.ui.graphics.lerp(cs.primary, Color.White, 0.22f),
                cs.primary,
              ),
            ),
          ),
    )
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      AlternatingHeadingText(
        title,
        modifier = Modifier.semantics { heading() },
        style = OndaliraText.sectionHeader,
        color = cs.onSurface,
      )
      if (subtitle != null) {
        Text(subtitle, style = OndaliraText.rowSummary, color = cs.onSurfaceVariant)
      }
    }
  }
}

/** Small label above a control/group, with an optional one-line explanation. */
@Composable
fun AppFieldLabel(
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
) {
  val cs = MaterialTheme.colorScheme
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
    AlternatingHeadingText(
      title,
      style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.ExtraBold),
      color = cs.onSurface,
    )
    if (description != null) {
      Text(description, style = OndaliraText.rowSummary, color = cs.onSurfaceVariant)
    }
  }
}

/**
 * Titled information card. The title sits inside the card with its content —
 * never a heading floating on the page above one card and inside the next.
 */
@Composable
fun AppInfoCard(
  title: String,
  modifier: Modifier = Modifier,
  subtitle: String? = null,
  icon: AppIcon? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(20.dp),
    color = OndaliraSurface.cardColor(elevated = true),
    border = OndaliraSurface.cardBorder(),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
      ) {
        if (icon != null) {
          Surface(
            shape = RoundedCornerShape(11.dp),
            color = cs.primary.copy(alpha = 0.14f),
            modifier = Modifier.size(36.dp),
          ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
              Icon(icon, null, Modifier.size(19.dp), tint = cs.primary)
            }
          }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
          AlternatingHeadingText(
            title,
            modifier = Modifier.semantics { heading() },
            style = OndaliraText.cardTitle,
            color = cs.onSurface,
          )
          if (subtitle != null) {
            Text(subtitle, style = OndaliraText.cardMeta, color = cs.onSurfaceVariant)
          }
        }
      }
      content()
    }
  }
}

/**
 * Bullet rows with a bold lead-in per item. The dot lives in its own gutter
 * and wrapped lines align under the text, so a long item reads as one tidy
 * block instead of a paragraph with a stray "•" at the start.
 */
@Composable
fun AppBulletList(
  vararg items: Pair<String, String>,
  modifier: Modifier = Modifier,
  dotColor: Color? = null,
  bodyColor: Color? = null,
) {
  val cs = MaterialTheme.colorScheme
  // Alternating mode: each line's lead-in and dot take the next palette
  // color; the body stays in the normal muted ink.
  val alternatingColors = LocalAlternatingTextColors.current
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
    items.forEachIndexed { index, (lead, body) ->
      val lineColor = alternatingColors?.let { alternatingColorFor(index, it) }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
          Modifier
            .padding(top = 7.dp)
            .size(6.dp)
            .clip(CircleShape)
            .background(dotColor ?: lineColor ?: cs.primary),
        )
        Text(
          buildAnnotatedString {
            if (lead.isNotBlank()) {
              withStyle(
                SpanStyle(color = lineColor ?: cs.onSurface, fontWeight = FontWeight.Bold),
              ) {
                append(lead)
              }
              if (body.isNotBlank()) append("  ")
            }
            append(body)
          },
          style = OndaliraText.secondaryText,
          color = bodyColor ?: cs.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/**
 * Bullet rows from plain strings: a short lead before the first " — " or
 * ": " is set bold automatically, the rest stays readable body text.
 */
@Composable
fun AppBulletTextList(
  items: List<String>,
  modifier: Modifier = Modifier,
  dotColor: Color? = null,
  bodyColor: Color? = null,
) {
  AppBulletList(
    *items
      .map { line ->
        val dash = line.indexOf(" — ")
        val colon = line.indexOf(": ")
        val split =
          when {
            dash in 1..52 -> dash to 3
            colon in 1..52 -> colon to 2
            else -> -1 to 0
          }
        if (split.first > 0) {
          line.substring(0, split.first) to line.substring(split.first + split.second)
        } else {
          "" to line
        }
      }
      .toTypedArray(),
    modifier = modifier,
    dotColor = dotColor,
    bodyColor = bodyColor,
  )
}

/** Numbered rows (1. 2. 3.) with the number in a small accent badge. */
@Composable
fun AppNumberedList(
  items: List<Pair<String, String>>,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  val alternatingColors = LocalAlternatingTextColors.current
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(11.dp)) {
    items.forEachIndexed { index, (lead, body) ->
      val lineColor = alternatingColors?.let { alternatingColorFor(index, it) }
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Surface(
          shape = CircleShape,
          color = (lineColor ?: cs.primary).copy(alpha = 0.15f),
          modifier = Modifier.padding(top = 1.dp).size(22.dp),
        ) {
          Box(contentAlignment = Alignment.Center) {
            Text(
              "${index + 1}",
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.ExtraBold,
              color = lineColor ?: cs.primary,
            )
          }
        }
        Text(
          buildAnnotatedString {
            if (lead.isNotBlank()) {
              withStyle(
                SpanStyle(color = lineColor ?: cs.onSurface, fontWeight = FontWeight.Bold),
              ) {
                append(lead)
              }
              if (body.isNotBlank()) append("  ")
            }
            append(body)
          },
          style = OndaliraText.secondaryText,
          color = cs.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

/**
 * Names/IDs as tidy chips. A list of permissions, event IDs or component
 * types is scannable as chips; as a comma paragraph it is a wall.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AppTagFlow(
  tags: List<String>,
  modifier: Modifier = Modifier,
  monospace: Boolean = true,
) {
  val cs = MaterialTheme.colorScheme
  FlowRow(
    modifier = modifier,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    tags.forEach { tag ->
      Surface(
        shape = RoundedCornerShape(8.dp),
        color = OndaliraSurface.insetColor(),
        border = OndaliraSurface.cardBorder(),
      ) {
        Text(
          tag,
          style =
            if (monospace) {
              OndaliraText.codeText.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize)
            } else {
              MaterialTheme.typography.labelMedium
            },
          fontWeight = FontWeight.SemiBold,
          color = cs.onSurface,
          maxLines = 1,
          modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
        )
      }
    }
  }
}

/**
 * Code/ID preview in a proper well: header bar with title, language/line
 * count and copy; line-number gutter; horizontal scroll so long lines slide
 * instead of wrapping mid-token and destroying the indentation.
 */
@Composable
fun AppCodeBlock(
  title: String,
  code: String,
  modifier: Modifier = Modifier,
  language: String? = null,
  maxHeight: Dp? = null,
) {
  val cs = MaterialTheme.colorScheme
  val context = LocalContext.current
  val copyLabel = stringResource(R.string.ui_copy)
  val trimmed = code.trimEnd()
  val lineCount = if (trimmed.isEmpty()) 0 else trimmed.count { it == '\n' } + 1
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = OndaliraSurface.insetColor(),
    border = OndaliraSurface.cardBorder(),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column {
      Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
      ) {
        Icon(Icons.RoundedFilled.Code, null, Modifier.size(18.dp), tint = cs.primary)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(0.dp)) {
          Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = cs.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            listOfNotNull(language, if (lineCount > 0) "$lineCount lines" else null)
              .joinToString(" · "),
            style = OndaliraText.captionText,
            color = cs.onSurfaceVariant,
            maxLines = 1,
          )
        }
        IconButton(
          onClick = {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText(title, trimmed))
            AppToast.makeText(context, copyLabel, AppToast.LENGTH_SHORT).show()
          },
          modifier = Modifier.size(38.dp),
        ) {
          Icon(Icons.RoundedFilled.ContentCopy, copyLabel, Modifier.size(17.dp), tint = cs.primary)
        }
      }
      HorizontalDivider(color = OndaliraSurface.dividerColor())
      val scrollModifier =
        if (maxHeight != null) {
          Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState())
        } else {
          Modifier
        }
      Box(scrollModifier.horizontalScroll(rememberScrollState())) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
          if (lineCount > 1) {
            Text(
              (1..lineCount).joinToString("\n"),
              style = OndaliraText.codeText,
              color = cs.onSurfaceVariant.copy(alpha = 0.55f),
              modifier = Modifier.padding(end = 12.dp),
            )
          }
          SelectionContainer {
            Text(
              trimmed,
              style = OndaliraText.codeText,
              color = cs.onSurface,
              softWrap = false,
            )
          }
        }
      }
    }
  }
}

/**
 * Wizard step heading: numbered badge, tracked eyebrow, extra-bold title,
 * one readable description line and a segmented progress bar — instead of a
 * lone bold line floating on the page background.
 */
@Composable
fun AppStepHeader(
  step: Int,
  total: Int,
  title: String,
  modifier: Modifier = Modifier,
  description: String? = null,
) {
  val cs = MaterialTheme.colorScheme
  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
      Surface(
        shape = CircleShape,
        color = cs.primary,
        modifier = Modifier.size(36.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            "$step",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = cs.onPrimary,
          )
        }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          "STEP $step OF $total",
          style = OndaliraText.eyebrow,
          color = cs.primary,
        )
        AlternatingHeadingText(
          title,
          modifier = Modifier.semantics { heading() },
          style = OndaliraText.sectionHeader,
          color = cs.onSurface,
        )
        if (description != null) {
          Text(description, style = OndaliraText.secondaryText, color = cs.onSurfaceVariant)
        }
      }
    }
    Row(
      Modifier.fillMaxWidth().padding(start = 48.dp),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      repeat(total) { index ->
        Box(
          Modifier
            .weight(1f)
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(
              if (index < step) cs.primary else cs.surfaceContainerHighest,
            ),
        )
      }
    }
  }
}

/** Status/warning message in a tinted, icon-led surface — never bare colored text. */
@Composable
fun AppNotice(
  text: String,
  modifier: Modifier = Modifier,
  error: Boolean = false,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = if (error) cs.errorContainer.copy(alpha = 0.38f) else cs.surfaceContainerHigh,
    border =
      if (error) {
        androidx.compose.foundation.BorderStroke(0.85.dp, cs.error.copy(alpha = 0.45f))
      } else {
        OndaliraSurface.cardBorder()
      },
    modifier = modifier.fillMaxWidth(),
  ) {
    Row(
      Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Icon(
        if (error) Icons.RoundedFilled.Warning else Icons.RoundedFilled.Info,
        null,
        Modifier.padding(top = 1.dp).size(19.dp),
        tint = if (error) cs.error else cs.primary,
      )
      Text(
        text,
        style = OndaliraText.secondaryText,
        fontWeight = FontWeight.SemiBold,
        color = if (error) cs.error else cs.onSurface,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

/** Label/value row for detail listings; the value stays selectable. */
@Composable
fun AppKeyValue(
  label: String,
  value: String,
  modifier: Modifier = Modifier,
  monospace: Boolean = false,
) {
  val cs = MaterialTheme.colorScheme
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      label,
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.Bold,
      color = cs.onSurfaceVariant,
      modifier = Modifier.width(104.dp),
    )
    SelectionContainer(Modifier.weight(1f)) {
      Text(
        value,
        style = if (monospace) OndaliraText.codeText else OndaliraText.secondaryText,
        color = cs.onSurface,
      )
    }
  }
}
