// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.theme.ondaliraGlassSheen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import kotlinx.serialization.Serializable

/**
 * Developer Mode: the one page for everything developer-facing — the
 * tap-to-identify inspector, Plugin Studio, the extension-point catalog,
 * the developer guide and diagnostics.
 *
 * Card language (reference boards): one compact grouped card per section —
 * never a card inside a card. Rows sit directly on the card face, separated
 * by hairline dividers inset to the text column, so the lining reads as one
 * clean grid: 14dp page margin, 12dp row inset, 40dp emblem, bold title over
 * a wrapping summary. Colours come only from [OndaliraSurface] tokens, so
 * light, dark, gray and Liquid Glass (translucent fill + optical rim +
 * sheen) all render the same geometry. Text always wraps in full; nothing
 * is ellipsized.
 *
 * Adding a future dev option = one [DevOption] entry in the matching
 * section list in [Content]; the rows render generically.
 */
@Serializable
internal object DeveloperModeScreen : ScrollableSettingsScreen {

  private val CardShape = RoundedCornerShape(18.dp)

  private data class DevOption(
    val title: String,
    val summary: String,
    val icon: AppIcon,
    val accentKey: String,
    val onClick: () -> Unit,
  )

  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    var developerMode by remember { mutableStateOf(DeveloperMode.isEnabled(context)) }

    val buildOptions =
      listOf(
        DevOption(
          title = "Plugin Studio",
          summary = "No-code / low-code / code — pick a point, design your element, install it.",
          icon = Icons.RoundedFilled.Code,
          accentKey = "plugin-studio",
        ) { stack.navigateTo(PluginStudioScreen()) },
        DevOption(
          title = "Extension-point catalog",
          summary =
            "All ${ExtensionPointRegistry.points.size} stable IDs — UI points, player slots, " +
              "events, commands and capabilities, with copy + create.",
          icon = Icons.RoundedFilled.Tune,
          accentKey = "extension-catalog",
        ) { stack.navigateTo(ExtensionCatalogScreen) },
        DevOption(
          title = "Plugin Developer Guide",
          summary = "Formats, permissions, events, network rules and the dynamic-UI system.",
          icon = Icons.RoundedFilled.MenuBook,
          accentKey = "dev-guide",
        ) { stack.navigateTo(ExtensionInfoScreen) },
        DevOption(
          title = "Copy catalog JSON",
          summary = "Machine-readable export of every extension-point ID for external tools.",
          icon = Icons.RoundedFilled.ContentCopy,
          accentKey = "catalog-json",
        ) {
          val clipboard =
            context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
          clipboard.setPrimaryClip(
            ClipData.newPlainText("extension-catalog", extensionCatalogJson()),
          )
          Toast.makeText(context, "Catalog JSON copied", Toast.LENGTH_SHORT).show()
        },
      )

    val diagnosticsOptions =
      listOf(
        DevOption(
          title = "Player Diagnostics",
          summary = "Decoder, codec, fps, dropped frames, thermal and audio-route status.",
          icon = Icons.RoundedFilled.Speed,
          accentKey = "player-diagnostics",
        ) { stack.navigateTo(PlayerDiagnosticsScreen) },
        DevOption(
          title = "Codec Capabilities",
          summary = "What this device can decode in hardware and software, per codec.",
          icon = Icons.RoundedFilled.Memory,
          accentKey = "codec-capabilities",
        ) { stack.navigateTo(CodecCapabilitiesScreen) },
        DevOption(
          title = "Command Hub",
          summary = "Every in-app tool and command in one searchable list.",
          icon = Icons.RoundedFilled.DeveloperBoard,
          accentKey = "command-hub",
        ) { stack.navigateTo(CommandHubScreen) },
      )

    Column(
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(
          start = SettingsLayout.horizontalMargin,
          end = SettingsLayout.horizontalMargin,
          top = 12.dp,
          bottom = 20.dp + io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight.current,
        ),
      verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
      PluginContributionHost("developer.top")
      HeroCard(developerMode = developerMode)

      DevSection(
        title = "Inspector",
        subtitle = "Get any element's ID, build a plugin right there",
      ) {
        DevCard {
          Row(
            Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            ToolEmblem(icon = Icons.RoundedFilled.Code, accentKey = "inspector", size = 40.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                "Inspector",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                if (developerMode) {
                  "ON — the Inspector button is showing on screen."
                } else {
                  "Turn it on and the Inspector button shows on every screen."
                },
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            IconSwitch(
              checked = developerMode,
              onCheckedChange = { next ->
                developerMode = next
                DeveloperMode.setEnabled(context, next)
              },
            )
          }
          RowDivider()
          StepsBlock(
            accentKey = "inspector",
            steps =
              listOf(
                "Drag the Inspector button anywhere — its position is remembered.",
                "Tap it once — Inspector stays ON and every element is highlighted " +
                  "with an outlined box + ID label.",
                "Tap anywhere — that element's ID opens right away. Copy it, or tap " +
                  "\"Create plugin here\". Tap Turn off (or the Inspector button " +
                  "again) to stop.",
              ),
          )
          RowDivider()
          DevOptionRow(
            DevOption(
              title = "Reset Inspector button position",
              summary = "Moves it back to the right edge of the screen.",
              icon = Icons.RoundedFilled.DragHandle,
              accentKey = "inspector-reset",
            ) {
              DeveloperMode.resetFabFraction(context)
              Toast
                .makeText(context, "Inspector button reset to the right edge", Toast.LENGTH_SHORT)
                .show()
            },
          )
        }
      }

      DevSection(
        title = "Create a plugin",
        subtitle = "Pick a place, design it, install it",
      ) {
        DevCard {
          StepsBlock(
            accentKey = "build-plugins",
            steps =
              listOf(
                "Pick a place by its ID (catalog below, or the Inspector above).",
                "Design your element in Plugin Studio — no code needed.",
                "Install it disabled, then review and enable it under My Plugins.",
              ),
          )
          buildOptions.forEach { option ->
            RowDivider()
            DevOptionRow(option)
          }
        }
      }

      DevSection(
        title = "Diagnostics",
        subtitle = "The real state of the player and device",
      ) {
        DevCard {
          diagnosticsOptions.forEachIndexed { index, option ->
            if (index > 0) RowDivider()
            DevOptionRow(option)
          }
        }
      }
    }
  }

  /** Compact hero: emblem + category + bold name, one summary, live stat chips. */
  @OptIn(ExperimentalLayoutApi::class)
  @Composable
  private fun HeroCard(developerMode: Boolean) {
    val cs = MaterialTheme.colorScheme
    DevCard(elevated = true) {
      Column(
        Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          ToolEmblem(icon = Icons.RoundedFilled.Code, accentKey = "developer-mode", size = 46.dp)
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              "DEVELOPER",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
              color = toolAccent("developer-mode"),
            )
            Text(
              "Developer Mode",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
              color = cs.onSurface,
            )
          }
        }
        Text(
          "Inspector, Plugin Studio, every extension-point ID and diagnostics — " +
            "all developer options in one place.",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
          color = cs.onSurfaceVariant,
        )
        FlowRow(
          horizontalArrangement = Arrangement.spacedBy(6.dp),
          verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          ToolInfoChip(
            text = if (developerMode) "Inspector ON" else "Inspector OFF",
            accentKey = "developer-mode",
          )
          ToolInfoChip(
            text = "${ExtensionPointRegistry.points.size} extension IDs",
            accentKey = "developer-mode",
          )
        }
      }
    }
  }

  /** Bold section header sitting directly above its grouped card. */
  @Composable
  private fun DevSection(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
  ) {
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
      io.github.abhimanyuraj8252.ondalira.presentation.components.AppSectionHeader(
        title = title,
        subtitle = subtitle,
      )
      content()
    }
  }

  /**
   * The one card surface of this page: 18dp corners, hairline border, glass
   * sheen in Liquid Glass. Rows clip to the card corners via [clip] on the
   * content column so row ripples never square off the lining.
   */
  @Composable
  private fun DevCard(
    elevated: Boolean = false,
    content: @Composable () -> Unit,
  ) {
    val glass = LocalSoftGlassActive.current
    Surface(
      shape = CardShape,
      color = OndaliraSurface.cardColor(elevated = elevated, glass = glass),
      border = OndaliraSurface.cardBorder(glass = glass),
      modifier = Modifier.fillMaxWidth().ondaliraGlassSheen(CardShape, glass),
    ) {
      Column(Modifier.clip(CardShape)) { content() }
    }
  }

  /** Hairline between rows, inset to the text column (12 inset + 40 emblem + 12 gap). */
  @Composable
  private fun RowDivider() {
    val glass = LocalSoftGlassActive.current
    HorizontalDivider(
      modifier = Modifier.padding(start = 68.dp, end = 16.dp),
      thickness = 0.85.dp,
      color = OndaliraSurface.dividerColor(glass = glass),
    )
  }

  /** Numbered how-to steps: small accent number pill + wrapping text, tight lines. */
  @Composable
  private fun StepsBlock(
    accentKey: String,
    steps: List<String>,
  ) {
    val cs = MaterialTheme.colorScheme
    val glass = LocalSoftGlassActive.current
    val accent = toolAccent(accentKey)
    Column(
      Modifier.padding(horizontal = 16.dp, vertical = 13.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      steps.forEachIndexed { index, step ->
        Row(
          verticalAlignment = Alignment.Top,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Surface(
            shape = CircleShape,
            color = OndaliraSurface.softAccentPillColor(accent, glass),
            border = OndaliraSurface.cardBorder(glass = glass),
            modifier = Modifier.size(22.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                "${index + 1}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.ExtraBold,
                color = accent,
              )
            }
          }
          Text(
            step,
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
            color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(top = 1.dp),
          )
        }
      }
    }
  }

  /** One tappable option row on the card face — no nested card, no dead space. */
  @Composable
  private fun DevOptionRow(option: DevOption) {
    val cs = MaterialTheme.colorScheme
    Row(
      Modifier
        .fillMaxWidth()
        .clickable(onClick = option.onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ToolEmblem(icon = option.icon, accentKey = option.accentKey, size = 40.dp)
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
          option.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.ExtraBold,
          color = cs.onSurface,
        )
        Text(
          option.summary,
          style = MaterialTheme.typography.bodySmall,
          color = cs.onSurfaceVariant,
        )
      }
      Icon(
        Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
        tint = cs.onSurfaceVariant,
      )
    }
  }
}
