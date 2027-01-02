// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            "Extension Points",
            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          AppBulletList(
            "${ExtensionPointRegistry.points.size} stable IDs" to
              "Pick a place, then tap \"Create plugin here\" — or copy the ID.",
            "Inspector tip" to
              "Turn it on and tap any element in the app to see its ID.",
          )
        }
      }
      item(key = "export-actions") {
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
      item(key = "search") {
        OutlinedTextField(
          query, { query = it },
          label = { Text("Search ID, place, permission…", fontWeight = FontWeight.SemiBold) },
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
                  ExtensionPointKind.UI_POINT -> "Your element renders here."
                  ExtensionPointKind.ACTION_SLOT -> "Buttons inside the player."
                  ExtensionPointKind.EVENT -> "onEvent runs automatically."
                  ExtensionPointKind.COMMAND -> "Return these in commands[]."
                  ExtensionPointKind.CAPABILITY -> "ctx snapshots and results."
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
          "Plugin Developer Guide",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
          color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
          "How the plugin platform works, point by point.",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      AppInfoCard(
        title = "Make a Plugin in 3 Steps",
        subtitle = "No code needed to start.",
      ) {
        AppNumberedList(
          listOf(
            "Pick a place" to
              "Choose an extension-point ID in the catalog below, or turn on the " +
              "Inspector and tap any element in the app to get its ID.",
            "Design your UI" to
              "In Plugin Studio: buttons, inputs, layouts, or your own full-screen " +
              "page/tool from child elements, with your colors and action.",
            "Install it" to
              "It installs disabled. Review its permissions under My Plugins, " +
              "then enable it.",
          ),
        )
      }
      AppInfoCard(
        title = "Build Without Code",
        subtitle = "Plugin Studio — no-code, low-code or code.",
      ) {
        AppBulletList(
          "Pick" to "An extension point and an element type (14 types, including row / column / grid layouts and page).",
          "Design" to "Add child elements to build your own page/tool; set your colors, a function and a condition.",
          "Install" to "The Studio generates a real V2 bundle and installs it disabled for your review.",
        )
      }
      Button(
        onClick = { stack.navigateTo(PluginStudioScreen()) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
      ) {
        Text("Open Plugin Studio", fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
      }
      AppInfoCard(
        title = "Every ID, One Catalog",
        subtitle = "${ExtensionPointRegistry.points.size} stable extension-point IDs.",
      ) {
        AppBulletList(
          "Covers" to "UI points, player slots, events, host commands and capabilities.",
          "Each entry shows" to "Where it lives and how to target it.",
          "Same list in the repo" to "docs/PLUGIN_SYSTEM.md.",
        )
      }
      OutlinedButton(
        onClick = { stack.navigateTo(ExtensionCatalogScreen) },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
      ) {
        Text(
          "Browse extension-point catalog",
          fontWeight = FontWeight.Bold,
          maxLines = 1,
          softWrap = false,
          overflow = TextOverflow.Ellipsis,
        )
      }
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
                "Inspector",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                "Find the ID of anything on screen.",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            AppBulletList(
              "Tap the inspector" to "A side tool appears over the app.",
              "Tap any element" to "Its extension-point ID is shown — copy it, or create a plugin right there with your own colors and function.",
            )
          }
          IconSwitch(
            checked = developerMode,
            onCheckedChange = { next -> DeveloperMode.setEnabled(context, next) },
          )
        }
      }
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
          "lua-restricted, wasm · Import only" to
            "Validation only, badged \"Import only — will not run\".",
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
