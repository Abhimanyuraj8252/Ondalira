// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppInfoCard
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNumberedList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSectionHeader
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTagFlow
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The one plugin journey, shown the same way on Plugins, the Guide, the
 * Catalog and Studio so the order never has to be guessed:
 * 1 Understand → 2 Choose a place → 3 Build it → 4 Test it → 5 Install &
 * enable. [currentStep] is highlighted as "You are here"; earlier steps get
 * a check, later steps stay quiet. All surfaces go through [OndaliraSurface],
 * so the card is opaque in solid light/dark and translucent only when the
 * user turned Liquid Glass on. Text wraps inside its column — nothing is
 * forced onto one line, so narrow phones never clip a step.
 */
internal val PluginJourneySteps =
  listOf(
    "Understand" to "What a plugin is, with simple examples. Start here.",
    "Choose a place" to "Pick where your plugin will appear in the app.",
    "Build it" to "Design it in Plugin Studio. No code needed.",
    "Test it" to "Check it safely first. Nothing changes yet.",
    "Install & enable" to "Review its permissions, then turn it on.",
  )

@Composable
internal fun PluginJourneyCard(
  currentStep: Int,
  title: String,
  subtitle: String,
  modifier: Modifier = Modifier,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(24.dp),
    color = OndaliraSurface.cardColor(elevated = true),
    border = OndaliraSurface.cardBorder(),
    modifier = modifier.fillMaxWidth(),
  ) {
    Column(
      Modifier.padding(horizontal = 18.dp, vertical = 18.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          "PLUGIN JOURNEY · STEP $currentStep OF ${PluginJourneySteps.size}",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
          color = cs.primary,
        )
        Text(
          title,
          style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.ExtraBold),
          color = cs.onSurface,
        )
        Text(
          subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = cs.onSurfaceVariant,
        )
      }
      Column {
        PluginJourneySteps.forEachIndexed { index, (stepTitle, stepBody) ->
          val step = index + 1
          val isCurrent = step == currentStep
          val isDone = step < currentStep
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .then(
                  if (isCurrent) {
                    Modifier.background(OndaliraSurface.insetColor(), RoundedCornerShape(16.dp))
                  } else {
                    Modifier
                  },
                ).padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
              Surface(
                shape = CircleShape,
                color =
                  when {
                    isCurrent -> cs.primary
                    isDone -> cs.primary.copy(alpha = 0.16f)
                    else -> OndaliraSurface.insetColor()
                  },
                contentColor =
                  when {
                    isCurrent -> cs.onPrimary
                    isDone -> cs.primary
                    else -> cs.onSurfaceVariant
                  },
                border = if (isCurrent) null else OndaliraSurface.cardBorder(),
                modifier = Modifier.size(34.dp),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  if (isDone) {
                    Icon(Icons.RoundedFilled.Check, null, Modifier.size(18.dp))
                  } else {
                    Text(
                      "$step",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.ExtraBold,
                    )
                  }
                }
              }
              if (step < PluginJourneySteps.size) {
                Box(
                  Modifier
                    .padding(top = 4.dp)
                    .width(2.dp)
                    .height(14.dp)
                    .background(
                      if (isDone || isCurrent) {
                        cs.primary.copy(alpha = 0.45f)
                      } else {
                        cs.outlineVariant.copy(alpha = 0.55f)
                      },
                      RoundedCornerShape(1.dp),
                    ),
                )
              }
            }
            Column(
              Modifier.weight(1f).padding(top = 2.dp),
              verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Text(
                  stepTitle,
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
                  color = if (isCurrent || isDone) cs.onSurface else cs.onSurfaceVariant,
                  modifier = Modifier.weight(1f, fill = false),
                )
                if (isCurrent) {
                  Surface(
                    shape = CircleShape,
                    color = cs.primary.copy(alpha = 0.14f),
                    contentColor = cs.primary,
                  ) {
                    Text(
                      "YOU ARE HERE",
                      style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                      modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                      maxLines = 1,
                      softWrap = false,
                    )
                  }
                }
              }
              Text(
                stepBody,
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
              )
            }
          }
        }
      }
    }
  }
}

/**
 * One full-width sequential action: numbered badge, big title, one plain
 * sentence on what happens next, chevron. Used for the entry actions on
 * Plugins and in the Guide so "what do I tap first?" is answered by order,
 * not by guessing between equal-looking buttons in a row.
 */
@Composable
internal fun PluginStepAction(
  step: Int,
  title: String,
  subtitle: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  primary: Boolean = false,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(20.dp),
    color = if (primary) cs.primary else OndaliraSurface.cardColor(elevated = true),
    contentColor = if (primary) cs.onPrimary else cs.onSurface,
    border = if (primary) null else OndaliraSurface.cardBorder(),
    modifier = modifier.fillMaxWidth().heightIn(min = 68.dp),
  ) {
    Row(
      Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(13.dp),
    ) {
      Surface(
        shape = CircleShape,
        color = if (primary) cs.onPrimary.copy(alpha = 0.18f) else cs.primary.copy(alpha = 0.14f),
        contentColor = if (primary) cs.onPrimary else cs.primary,
        modifier = Modifier.size(38.dp),
      ) {
        Box(contentAlignment = Alignment.Center) {
          Text(
            "$step",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
          )
        }
      }
      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          title,
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
          color = if (primary) cs.onPrimary else cs.onSurface,
        )
        Text(
          subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color =
            if (primary) cs.onPrimary.copy(alpha = 0.88f) else cs.onSurfaceVariant,
        )
      }
      Icon(
        Icons.RoundedFilled.ChevronRight,
        contentDescription = null,
        modifier = Modifier.size(24.dp),
        tint = if (primary) cs.onPrimary else cs.onSurfaceVariant,
      )
    }
  }
}

/**
 * Extension-point catalog: every stable ID a plugin can target, from
 * [ExtensionPointRegistry] (single source of truth — the
 * docs/PLUGIN_SYSTEM.md table mirrors this list). Tap Copy to copy an ID, or Create to open the
 * Studio prefilled with that point.
 *
 * Layout follows the reference boards and the shared page grid: status-bar inset,
 * 14dp page margin, 12dp between blocks, bold page title, one-line bold button/chip
 * labels that scroll or ellipsize instead of wrapping mid-word ("EVE / NT"), and a
 * LazyColumn so the 50 cards keep an even rhythm with no phantom empty space.
 */
@Serializable
internal object ExtensionCatalogScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    var query by rememberSaveable { mutableStateOf("") }
    var kindFilter by rememberSaveable { mutableStateOf("All") }
    // null = any permission, "" = needs no permission, else exact permission.
    var permissionFilter by rememberSaveable { mutableStateOf<String?>(null) }
    val kinds = listOf("All") + ExtensionPointKind.entries.map { it.name }
    val permissions = PluginCatalogFilter.permissions(ExtensionPointRegistry.points)
    val points =
      PluginCatalogFilter.filter(
        points = ExtensionPointRegistry.points,
        query = query,
        kind = ExtensionPointKind.entries.firstOrNull { it.name == kindFilter },
        permission = permissionFilter,
      )
    val filtersActive = query.isNotBlank() || kindFilter != "All" || permissionFilter != null
    val bottomClearance = LocalNavigationBarHeight.current
    LazyColumn(
      modifier = Modifier.fillMaxSize().statusBarsPadding(),
      contentPadding =
        PaddingValues(
          start = SettingsLayout.horizontalMargin,
          end = SettingsLayout.horizontalMargin,
          top = 14.dp,
          bottom = 24.dp + bottomClearance,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item(key = "header") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
              "STEP 2 OF 5 · CHOOSE A PLACE",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              "Where should your plugin appear?",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              "Every place in the app where a plugin can appear has a short ID. " +
                "Find the place you want below, then tap \"Create plugin here\" — " +
                "Plugin Studio opens with that place already chosen.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          PluginJourneyCard(
            currentStep = 2,
            title = "You are choosing the place",
            subtitle =
              "${ExtensionPointRegistry.points.size} places in total. " +
                "Not sure of the ID? Turn on the Inspector in the Guide and tap " +
                "any element in the app — it shows that element's ID.",
          )
          AppSectionHeader(
            title = "Find your place",
            subtitle = "Search by name, or filter by type and permission.",
            modifier = Modifier.padding(top = 6.dp),
          )
        }
      }
      item(key = "search") {
        OutlinedTextField(
          query, { query = it },
          label = { Text("Search a place, ID or permission…", fontWeight = FontWeight.SemiBold) },
          modifier = Modifier.fillMaxWidth(),
          singleLine = true,
        )
      }
      item(key = "kind-filter") {
        // One scrollable row: six fixed chips overflowed the phone width and wrapped
        // their labels mid-word. Friendly labels, filter values stay the kind names.
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          kinds.forEach { kind ->
            FilterChip(
              selected = kindFilter == kind,
              onClick = { kindFilter = kind },
              label = {
                Text(
                  kindLabel(kind),
                  fontWeight = if (kindFilter == kind) FontWeight.Bold else FontWeight.SemiBold,
                  maxLines = 1,
                  softWrap = false,
                )
              },
            )
          }
        }
      }
      item(key = "permission-filter") {
        // Permission filter derived from the registry itself, so it can
        // never offer a permission no ID requires (or miss one that exists).
        Row(
          modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          FilterChip(
            selected = permissionFilter == null,
            onClick = { permissionFilter = null },
            label = {
              Text(
                "Any permission",
                fontWeight = if (permissionFilter == null) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
              )
            },
          )
          FilterChip(
            selected = permissionFilter == "",
            onClick = { permissionFilter = "" },
            label = {
              Text(
                "No permission",
                fontWeight = if (permissionFilter == "") FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
              )
            },
          )
          permissions.forEach { permission ->
            FilterChip(
              selected = permissionFilter == permission,
              onClick = { permissionFilter = permission },
              label = {
                Text(
                  permission,
                  fontWeight = if (permissionFilter == permission) FontWeight.Bold else FontWeight.SemiBold,
                  maxLines = 1,
                  softWrap = false,
                )
              },
            )
          }
        }
      }
      item(key = "result-count") {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            "Showing ${points.size} of ${ExtensionPointRegistry.points.size} IDs",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          if (filtersActive) {
            OutlinedButton(
              onClick = {
                query = ""
                kindFilter = "All"
                permissionFilter = null
              },
              modifier = Modifier.heightIn(min = 40.dp),
            ) {
              Text("Clear filters", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
            }
          }
        }
      }
      ExtensionPointKind.entries.forEach { kind ->
        val group = points.filter { it.kind == kind }
        if (group.isNotEmpty()) {
          item(key = "header-${kind.name}") {
            AppSectionHeader(
              title =
                when (kind) {
                  ExtensionPointKind.UI_POINT -> "UI Points"
                  ExtensionPointKind.ACTION_SLOT -> "Player Action Slots"
                  ExtensionPointKind.EVENT -> "Playback Events"
                  ExtensionPointKind.COMMAND -> "Host Commands"
                  ExtensionPointKind.CAPABILITY -> "Capabilities"
                },
              subtitle =
                when (kind) {
                  ExtensionPointKind.UI_POINT -> "Your button, card or page appears here. Best place to start."
                  ExtensionPointKind.ACTION_SLOT -> "Your action appears as a button inside the player."
                  ExtensionPointKind.EVENT -> "No button. Your code runs by itself when this happens."
                  ExtensionPointKind.COMMAND -> "Things your plugin can ask the app to do."
                  ExtensionPointKind.CAPABILITY -> "Information the app gives your plugin when it runs."
                },
              modifier = Modifier.padding(top = 10.dp),
            )
          }
          items(group, key = { it.id }) { point ->
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = OndaliraSurface.cardColor(elevated = true),
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(
                Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  SelectionContainer {
                    Text(
                      point.id,
                      style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  Text(
                    "${point.title} · ${point.location}",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
                Text(
                  point.capability,
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                  shape = RoundedCornerShape(12.dp),
                  color = OndaliraSurface.insetColor(),
                  border = OndaliraSurface.cardBorder(),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  SelectionContainer {
                    Text(
                      point.usage,
                      style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                      color = MaterialTheme.colorScheme.onSurface,
                      modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    )
                  }
                }
                if (point.requiredPermissions.isNotEmpty()) {
                  Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                      "REQUIRED PERMISSIONS",
                      style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                      color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    AppTagFlow(point.requiredPermissions)
                  }
                }
                Row(
                  modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                  horizontalArrangement = Arrangement.spacedBy(8.dp),
                  verticalAlignment = Alignment.CenterVertically,
                ) {
                  OutlinedButton(
                    modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    onClick = {
                      val clipboard =
                        context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                      clipboard.setPrimaryClip(ClipData.newPlainText("extension-point", point.id))
                      Toast.makeText(context, "Copied ${point.id}", Toast.LENGTH_SHORT).show()
                    },
                  ) {
                    Text("Copy ID", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                  }
                  if (ExtensionPointRegistry.isUiPoint(point.id)) {
                    Button(
                      onClick = { stack.navigateTo(PluginStudioScreen(point.id)) },
                      modifier = Modifier.weight(1f).heightIn(min = 44.dp),
                    ) {
                      Text(
                        "Create plugin here",
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }
      item(key = "advanced-export") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          AppSectionHeader(
            title = "Advanced · Export this catalog",
            subtitle = "For developers building on a computer. You can ignore this.",
            modifier = Modifier.padding(top = 10.dp),
          )
          Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(
            onClick = {
              val send =
                Intent(Intent.ACTION_SEND).apply {
                  type = "application/json"
                  putExtra(Intent.EXTRA_SUBJECT, "Ondalira extension-point catalog")
                  putExtra(Intent.EXTRA_TEXT, extensionCatalogJson())
                }
              context.startActivity(Intent.createChooser(send, "Export catalog JSON"))
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(
              "Export JSON",
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
          OutlinedButton(
            onClick = {
              val clipboard =
                context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              clipboard.setPrimaryClip(
                ClipData.newPlainText("extension-catalog", extensionCatalogJson()),
              )
              Toast.makeText(context, "Catalog JSON copied", Toast.LENGTH_SHORT).show()
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
          ) {
            Text(
              "Copy JSON",
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
            )
          }
          }
        }
      }
      if (points.isEmpty()) {
        item(key = "empty") {
          AppNotice(
            "No extension points match the current search and filters. " +
              "Try fewer words, or clear the filters above.",
          )
        }
      }
    }
  }
}

/** Board-style chip labels; the filter value remains the raw kind name. */
private fun kindLabel(kind: String): String =
  when (kind) {
    "All" -> "All"
    ExtensionPointKind.UI_POINT.name -> "UI Points"
    ExtensionPointKind.ACTION_SLOT.name -> "Action Slots"
    ExtensionPointKind.EVENT.name -> "Events"
    ExtensionPointKind.COMMAND.name -> "Commands"
    ExtensionPointKind.CAPABILITY.name -> "Capabilities"
    else -> kind
  }

/**
 * Plugin developer info page: how the platform works end to end — formats,
 * permissions, events, network, Developer Mode inspector and the Studio.
 * The full ID list lives in [ExtensionCatalogScreen] and docs/PLUGIN_SYSTEM.md.
 */
@Serializable
internal object ExtensionInfoScreen : ScrollableSettingsScreen {
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    DeveloperMode.isEnabled(context)
    val developerMode = DeveloperMode.enabledState
    val bottomClearance = LocalNavigationBarHeight.current
    Column(
      Modifier
        .fillMaxSize()
        .statusBarsPadding()
        .verticalScroll(rememberScrollState())
        .padding(
          start = SettingsLayout.horizontalMargin,
          end = SettingsLayout.horizontalMargin,
          top = 14.dp,
          bottom = 24.dp + bottomClearance,
        ),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          "STEP 1 OF 5 · UNDERSTAND",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          "Plugin Guide",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          "Read this page top to bottom once. It follows the same five steps " +
            "you will use to make your first plugin — nothing here is needed " +
            "out of order.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      PluginJourneyCard(
        currentStep = 1,
        title = "Making a plugin, in five steps",
        subtitle = "You are on Step 1. Each step below has its own section on this page.",
      )

      // ── Step 1 · Understand ──────────────────────────────────────────
      AppSectionHeader(
        title = "Step 1 · Understand",
        subtitle = "What a plugin is, in plain words.",
        modifier = Modifier.padding(top = 8.dp),
      )
      AppInfoCard(
        title = "A plugin adds your own feature to the app",
        subtitle = "It lives inside Ondalira. It is not a separate app.",
      ) {
        AppBulletList(
          "Example" to "Your own button on the home screen that saves a bookmark.",
          "Example" to "Your own card, dialog or full-screen page/tool, in your colors.",
          "Example" to "An action inside the player, or something that runs by itself when playback starts or ends.",
          "You stay in control" to
            "A new plugin always installs turned OFF. Nothing runs until you " +
            "review its permissions and turn it on yourself (Step 5).",
        )
      }

      // ── Step 2 · Choose a place ──────────────────────────────────────
      AppSectionHeader(
        title = "Step 2 · Choose a place",
        subtitle = "Decide where your plugin will appear.",
        modifier = Modifier.padding(top = 8.dp),
      )
      AppInfoCard(
        title = "Every place has a short ID",
        subtitle = "${ExtensionPointRegistry.points.size} places in total — the catalog lists them all.",
      ) {
        AppNumberedList(
          listOf(
            "Open the catalog" to "Each entry says where it is and what it can do.",
            "Pick one place" to "For your first plugin, a UI point is easiest.",
            "Tap \"Create plugin here\"" to
              "Plugin Studio opens with that place already chosen, so you " +
              "never have to type an ID yourself.",
          ),
        )
      }
      PluginStepAction(
        step = 2,
        title = "Choose a place in the catalog",
        subtitle = "Browse all ${ExtensionPointRegistry.points.size} places with search and filters.",
        onClick = { stack.navigateTo(ExtensionCatalogScreen) },
      )
      Surface(
        shape = RoundedCornerShape(20.dp),
        color = OndaliraSurface.cardColor(elevated = true),
        border = OndaliraSurface.cardBorder(),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Row(
          Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text(
                "Or find a place by tapping it — Inspector",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                "Find the ID of anything on screen.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            AppNumberedList(
              listOf(
                "Turn the Inspector on" to "A small side tool appears over the app.",
                "Tap any element" to "Its ID is shown — copy it, or create a plugin right there.",
              ),
            )
          }
          IconSwitch(
            checked = developerMode,
            onCheckedChange = { next -> DeveloperMode.setEnabled(context, next) },
          )
        }
      }

      // ── Step 3 · Build it ────────────────────────────────────────────
      AppSectionHeader(
        title = "Step 3 · Build it",
        subtitle = "Design your plugin in Plugin Studio.",
        modifier = Modifier.padding(top = 8.dp),
      )
      AppInfoCard(
        title = "No code needed to start",
        subtitle = "Plugin Studio has three levels — pick the one you are comfortable with.",
      ) {
        AppNumberedList(
          listOf(
            "No-code" to
              "Fill a simple form: name, place, element type (14 types — button, " +
              "card, list, page and more), colors, and what it does when tapped.",
            "Low-code" to "Same form, plus you can edit the generated code and manifest.",
            "Code" to "Write the entry code yourself, with templates to start from.",
          ),
        )
        AppBulletList(
          "Live preview" to "Studio shows exactly how your element will look, while you design it.",
          "Your page/tool" to "A page element becomes your own full-screen page built from child elements.",
        )
      }
      PluginStepAction(
        step = 3,
        title = "Build it in Plugin Studio",
        subtitle = "Opens the form. Your draft can be saved and finished later.",
        onClick = { stack.navigateTo(PluginStudioScreen()) },
        primary = true,
      )

      // ── Step 4 · Test it ─────────────────────────────────────────────
      AppSectionHeader(
        title = "Step 4 · Test it",
        subtitle = "Check it safely before it goes live.",
        modifier = Modifier.padding(top = 8.dp),
      )
      AppInfoCard(
        title = "Testing changes nothing",
        subtitle = "Both checks live at the bottom of Plugin Studio.",
      ) {
        AppNumberedList(
          listOf(
            "Validate" to "Checks the name, place, permissions and code against the app's rules.",
            "Test run (dry)" to
              "Runs your plugin in a sandbox with sample data and shows the " +
              "result. Commands and storage are only reported — never applied.",
            "Fix and re-test" to "If something is wrong, Studio tells you what, in plain words.",
          ),
        )
      }

      // ── Step 5 · Install & enable ────────────────────────────────────
      AppSectionHeader(
        title = "Step 5 · Install & enable",
        subtitle = "The last step — only when you are happy with the test.",
        modifier = Modifier.padding(top = 8.dp),
      )
      AppInfoCard(
        title = "Install first, turn on second",
        subtitle = "Two separate actions, so you are never surprised.",
      ) {
        AppNumberedList(
          listOf(
            "Build & install" to "Studio installs your plugin turned OFF.",
            "Review permissions" to
              "Open My Plugins and see exactly what it is allowed to do. " +
              "Deny-by-default: it runs only with what it declared and you granted.",
            "Enable it" to "Turn it on. It now appears at the place you chose in Step 2.",
            "Manage it anytime" to "Disable, update, roll back or remove it from My Plugins.",
          ),
        )
      }

      // ── Reference ────────────────────────────────────────────────────
      AppSectionHeader(
        title = "Reference — read only when needed",
        subtitle = "Formats, permissions, events and security rules in detail.",
        modifier = Modifier.padding(top = 14.dp),
      )
      AppInfoCard(
        title = "Formats That Execute",
        subtitle = "What runs in-app, and what is import-only.",
      ) {
        AppBulletList(
          "js-module · Executes" to
            "Sandboxed JavaScript: onAction / onPosition / onEvent, helpers allowed, " +
            "no async/import.",
          "recipe-json · Executes" to "Declarative bookmark recipes.",
          "theme-json · Applies live" to
            "Declarative accent/surface colors (ui.theme only). No code runs; " +
            "enabling applies the colors, disabling restores the stock theme.",
          "lua-restricted · Executes" to "Bounded in-app Lua interpreter: onAction / onPosition, ondalira.command bridge, no os/io.",
          "wasm · Executes" to "Bounded in-app WASM interpreter: onAction/onPosition/main/run, ondalira.command host import, fuel/memory caps.",
          "Legacy mpv Lua/JS" to "Runs only in the separate Developer trust zone.",
        )
      }
      AppInfoCard(
        title = "Permissions (${PluginPlatformV2.knownPermissions.size}, All Enforced)",
        subtitle = "Deny-by-default: a bundle runs only with what it declared and you granted.",
      ) {
        AppTagFlow(PluginPlatformV2.knownPermissions.sorted())
      }
      AppInfoCard(
        title = "Events",
        subtitle = "Run automatically — never rendered as buttons.",
      ) {
        AppBulletList(
          "Declare" to "An action with an event ID, plus the events.subscribe permission.",
          "Export" to "onEvent(ctx, event) in your entry module.",
          "Dispatch" to "The host calls it automatically when the event happens.",
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "EVENT IDS",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          AppTagFlow(
            listOf(
              "playback_started",
              "playback_paused",
              "playback_resumed",
              "playback_completed",
              "chapter_changed",
              "track_changed",
            ),
          )
        }
      }
      AppInfoCard(
        title = "Network",
        subtitle = "Host-executed, allowlist only.",
      ) {
        AppBulletList(
          "network.request" to
            "The host performs the https request for you — your code never " +
            "touches the network directly.",
          "Allowed domains only" to
            "Your manifest allowedDomains, exact host or *.example.com. " +
            "Private/local targets are always refused.",
          "Result" to "Arrives as ctx.networkResult on the next run.",
        )
      }
      AppInfoCard(
        title = "Dynamic UI",
        subtitle = "Your designed UI, rendered by the host at any UI point.",
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "COMPONENT TYPES (${PluginContributionTypes.ALL.size})",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          AppTagFlow(PluginContributionTypes.ALL.sorted())
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "UI POINTS",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          AppTagFlow(
            ExtensionPointRegistry.uiPoints.map { it.id },
          )
        }
        AppBulletList(
          "Your design" to
            "Your colors, nested children (depth ${PluginContributionTypes.MAX_DEPTH}), " +
            "items and style fields.",
          "Page" to "A page contribution opens your own full-screen page/tool.",
          "Values back to JS" to
            "Toggle, slider, list and input values reach your code via ctx.storage.",
          "Live binding" to
            "Text/progress elements can bind to live playback data " +
            "(media.title, playback.state, playback.position, " +
            "playback.percent) — the host updates them, no code runs.",
          "User control" to
            "Users can pin, move, reorder or hide your element from Plugin UI " +
            "placement on the Plugins screen; reset restores your layout.",
        )
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "STYLE FIELDS",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          AppTagFlow(
            listOf("cornerRadiusDp", "paddingDp", "spacingDp", "columns", "align"),
          )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
          Text(
            "VISIBILITY RULES",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          AppTagFlow(PluginContributionTypes.VISIBILITY.sorted())
        }
      }
      AppInfoCard(
        title = "Desktop SDK",
        subtitle = "Build and pack bundles on your computer.",
      ) {
        AppBulletList(
          "sdk/vqp" to
            "Validates and packs Quick Scene and general V2 bundles " +
            "(--template bundle) against the same rules the app enforces.",
          "Docs" to "See sdk/README.md in the repo.",
        )
      }
    }
  }
}

/**
 * Machine-readable export of the whole extension-point catalog, generated
 * from [ExtensionPointRegistry] (never a hand-maintained copy), so external
 * tools and docs can consume the same IDs the app actually dispatches.
 * Format: docs/PLUGIN_SYSTEM.md, "Catalog export (JSON)".
 */
private val CatalogJson = Json { prettyPrint = true }

fun extensionCatalogJson(): String {
  val root =
    buildJsonObject {
      put("schema", "ondalira-extension-catalog")
      put("schemaVersion", 1)
      put("hostApi", PluginPlatformV2.SUPPORTED_HOST_API)
      put("count", ExtensionPointRegistry.points.size)
      put(
        "componentTypes",
        buildJsonArray {
          PluginContributionTypes.DESCRIPTIONS.forEach { (type, description) ->
            add(
              buildJsonObject {
                put("type", type)
                put("description", description)
                put("interactive", type in PluginContributionTypes.INTERACTIVE)
                put("container", type in PluginContributionTypes.CONTAINERS)
                put("topLevelOnly", type in PluginContributionTypes.TOP_LEVEL_ONLY)
              },
            )
          }
        },
      )
      put(
        "liveBindings",
        buildJsonArray {
          PluginContributionTypes.BINDINGS.filter { it.isNotEmpty() }
            .forEach { add(it) }
        },
      )
      put(
        "points",
        buildJsonArray {
          ExtensionPointRegistry.points.forEach { point ->
            add(
              buildJsonObject {
                put("id", point.id)
                put("title", point.title)
                put("kind", point.kind.name)
                put("location", point.location)
                put("capability", point.capability)
                put("usage", point.usage)
                put(
                  "requiredPermissions",
                  buildJsonArray { point.requiredPermissions.forEach { add(it) } },
                )
              },
            )
          }
        },
      )
    }
  return CatalogJson.encodeToString(JsonObject.serializer(), root)
}
