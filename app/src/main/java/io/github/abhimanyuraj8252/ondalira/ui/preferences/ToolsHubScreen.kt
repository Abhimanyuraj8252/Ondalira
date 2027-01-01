// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSingleChoiceDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.browser.LocalNavigationBarHeight
import io.github.abhimanyuraj8252.ondalira.ui.browser.components.BrowserTopBar
import io.github.abhimanyuraj8252.ondalira.ui.browser.jellyfin.JellyfinContent
import io.github.abhimanyuraj8252.ondalira.ui.browser.jellyfin.JellyfinViewModel
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.securefolder.SecureFolderSettingsScreen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

internal data class HubToolItem(
  val id: String,
  val title: String,
  val category: String,
  val summary: String,
  val howToUse: String,
  val icon: AppIcon,
  val target: Screen,
)

internal enum class ToolsSortMode(val label: String) {
  POPULAR("Popular"),
  NAME_ASC("Name (A–Z)"),
  NAME_DESC("Name (Z–A)"),
  CATEGORY("Category"),
}

internal object ToolsHubCatalog {
  val categories = listOf("All", "Streaming", "Media", "Downloads", "Storage", "Power")

  private val popularOrder =
    listOf(
      "plugins",
      "media_studio",
      "watch_inbox",
      "link_analyzer",
      "seal_templates",
      "lan_share",
      "offline_planner",
      "encrypted_backup",
      "profiles",
      "study_mode",
      "scene_notebook",
      "diagnostics",
      "podcasts",
      "reels",
      "secure_folder",
      "command_hub",
      "dashboard",
      "accessibility",
      "user_profiles",
    )

  val all: List<HubToolItem> =
    listOf(
      HubToolItem(
        id = "reels",
        title = "Short-Video Feed",
        category = "Media",
        summary = "Vertical swipe feed for local video clips",
        howToUse = "Pick local clips; only the visible clip plays with mute, loop & speed.",
        icon = Icons.RoundedFilled.Slideshow,
        target = ShortVideoFeedScreen,
      ),
      HubToolItem(
        id = "podcasts",
        title = "Podcasts & Lectures",
        category = "Media",
        summary = "RSS/Atom feeds, OPML import & offline episodes",
        howToUse = "Add any RSS URL or OPML file; listen offline with played tracking.",
        icon = Icons.RoundedFilled.Mic,
        target = PodcastLibraryScreen,
      ),
      HubToolItem(
        id = "profiles",
        title = "Playback Profiles",
        category = "Media",
        summary = "Balanced, Cinema, Anime, Speech, Battery & Custom",
        howToUse = "Switch full decoder/audio/subtitle setups in one tap.",
        icon = Icons.RoundedFilled.Tune,
        target = PlaybackProfilesScreen,
      ),
      HubToolItem(
        id = "link_analyzer",
        title = "Safe Link Analyzer",
        category = "Downloads",
        summary = "Clean tracking params, batch inspect & play links",
        howToUse = "Paste YouTube or media links to strip trackers, pick quality & play.",
        icon = Icons.RoundedFilled.Language,
        target = MediaLinkAnalyzerScreen,
      ),
      HubToolItem(
        id = "seal_templates",
        title = "Download Templates",
        category = "Downloads",
        summary = "Seal-style presets, MP4/Audio modes & naming rules",
        howToUse = "Apply Best, 480p Saver, Audio Only or clone your own yt-dlp template.",
        icon = Icons.RoundedFilled.Download,
        target = DownloadTemplatesScreen,
      ),
      HubToolItem(
        id = "lan_share",
        title = "Local Sharing (LAN)",
        category = "Streaming",
        summary = "Consent-based Wi-Fi share with 6-digit PIN",
        howToUse = "Pick exact files to share over Wi-Fi; revoke anytime to kill old links.",
        icon = Icons.RoundedFilled.Share,
        target = LocalSharingScreen,
      ),
      HubToolItem(
        id = "offline_planner",
        title = "Offline Planner & Cleanup",
        category = "Storage",
        summary = "Storage budget, free space & cache/temp cleanup",
        howToUse = "See exact byte savings before cleaning temp buffers or thumbnail cache.",
        icon = Icons.RoundedFilled.Delete,
        target = SmartOfflinePlannerScreen,
      ),
      HubToolItem(
        id = "encrypted_backup",
        title = "Encrypted Backup",
        category = "Storage",
        summary = "AES-256-GCM .ondbak export, restore & rollback",
        howToUse = "Back up settings safely without leaking API keys; undo restores anytime.",
        icon = Icons.RoundedFilled.Lock,
        target = EncryptedBackupScreen,
      ),
      HubToolItem(
        id = "accessibility",
        title = "Accessibility Tools",
        category = "Media",
        summary = "High-contrast captions, dialogue boost & guides",
        howToUse = "Apply bold opaque captions, silence skipping, or handedness swap.",
        icon = Icons.RoundedFilled.Visibility,
        target = OfflineAccessibilityScreen,
      ),
      HubToolItem(
        id = "dashboard",
        title = "Personal Dashboard",
        category = "Power",
        summary = "Customize visible tabs & Local-Only offline mode",
        howToUse = "Pin Network/Jellyfin to the bottom bar or hide online areas completely.",
        icon = Icons.RoundedFilled.GridView,
        target = DashboardCustomizationScreen,
      ),
      HubToolItem(
        id = "command_hub",
        title = "Command Search Hub",
        category = "Power",
        summary = "Instant launcher for every tool, action & setting",
        howToUse = "Type any keyword to jump directly without digging through menus.",
        icon = Icons.RoundedFilled.Search,
        target = CommandHubScreen,
      ),
      HubToolItem(
        id = "plugins",
        title = "Plugins & Extensions",
        category = "Power",
        summary = "Import .vqp / .json / .lua / .js plugins & signed catalogs",
        howToUse = "Inspect permissions & SHA-256, run sandboxed actions, roll back or manage recovery.",
        icon = Icons.RoundedFilled.AutoAwesome,
        target = PluginsScreen,
      ),
      HubToolItem(
        id = "media_studio",
        title = "Local Media Studio",
        category = "Media",
        summary = "Clip trim, remux, audio extract, subtitles & contact sheets",
        howToUse = "Losslessly trim clips, extract M4A, convert SRT/VTT/LRC/ASS or export PNG grids.",
        icon = Icons.RoundedFilled.Movie,
        target = LocalMediaStudioScreen,
      ),
      HubToolItem(
        id = "diagnostics",
        title = "Player Diagnostics",
        category = "Power",
        summary = "Live decoder, codec, audio route, drops & thermal monitor",
        howToUse = "Inspect active hwdec, FPS, storage and copy a redacted diagnostics report.",
        icon = Icons.RoundedFilled.Info,
        target = PlayerDiagnosticsScreen,
      ),
      HubToolItem(
        id = "study_mode",
        title = "Study Mode & Vocab",
        category = "Media",
        summary = "Sentence loops, reflection gaps, speed ramp & phrase deck",
        howToUse = "Configure N-time dialogue repeats and export Markdown vocabulary cards.",
        icon = Icons.RoundedFilled.Translate,
        target = StudyModeScreen,
      ),
      HubToolItem(
        id = "scene_notebook",
        title = "Scene Notebook",
        category = "Media",
        summary = "Timestamped scene notes, quotes & Markdown/JSON export",
        howToUse = "Capture timestamps and dialogue notes from playback and export cleanly.",
        icon = Icons.RoundedFilled.Bookmark,
        target = SceneNotebookScreen,
      ),
      HubToolItem(
        id = "watch_inbox",
        title = "Watch Inbox",
        category = "Media",
        summary = "In-progress, recents & paused downloads with Undo snooze",
        howToUse = "Review unfinished items in one inbox and snooze or dismiss with Undo.",
        icon = Icons.RoundedFilled.VideoLibrary,
        target = WatchInboxScreen,
      ),
      HubToolItem(
        // Unique ID (was a duplicate of Playback Profiles' "profiles");
        // tools.run whitelisting requires stable unique tool IDs.
        id = "user_profiles",
        title = "Profiles & Guest Mode",
        category = "Power",
        summary = "Personal, Anime, Study, Kids & History-Free Guest mode",
        howToUse = "Switch viewing profiles or enable Guest privacy with optional lock.",
        icon = Icons.RoundedFilled.AccountCircle,
        target = UserProfilesScreen,
      ),
      HubToolItem(
        id = "secure_folder",
        title = "Secure Folder Vault",
        category = "Storage",
        summary = "PIN/biometric vault hidden from History & Most Played",
        howToUse = "Store private files separately with zero appearance in Recents or stats.",
        icon = Icons.RoundedFilled.Lock,
        target = SecureFolderSettingsScreen,
      ),
    )

  fun filter(
    query: String,
    category: String,
    sortMode: ToolsSortMode = ToolsSortMode.POPULAR,
  ): List<HubToolItem> {
    val q = query.trim().lowercase()
    val matched =
      all.filter { item ->
        val catMatch = category == "All" || item.category.equals(category, ignoreCase = true)
        val textMatch =
          q.isEmpty() ||
            item.title.lowercase().contains(q) ||
            item.summary.lowercase().contains(q) ||
            item.howToUse.lowercase().contains(q) ||
            item.category.lowercase().contains(q)
        catMatch && textMatch
      }
    return when (sortMode) {
      ToolsSortMode.POPULAR ->
        matched.sortedBy { item ->
          val idx = popularOrder.indexOf(item.id)
          if (idx >= 0) idx else Int.MAX_VALUE
        }
      ToolsSortMode.NAME_ASC -> matched.sortedBy { it.title.lowercase() }
      ToolsSortMode.NAME_DESC -> matched.sortedByDescending { it.title.lowercase() }
      ToolsSortMode.CATEGORY -> matched.sortedWith(compareBy<HubToolItem> { it.category.lowercase() }.thenBy { it.title.lowercase() })
    }
  }
}

@Serializable
object ToolsHubScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val navBottom = LocalNavigationBarHeight.current
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("All") }
    var sortModeName by rememberSaveable { mutableStateOf(ToolsSortMode.POPULAR.name) }
    val sortMode = remember(sortModeName) { runCatching { ToolsSortMode.valueOf(sortModeName) }.getOrDefault(ToolsSortMode.POPULAR) }
    var showSortDialog by rememberSaveable { mutableStateOf(false) }
    var gridView by rememberSaveable { mutableStateOf(true) }

    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val columns = (config.screenWidthDp / (174f * config.fontScale.coerceAtLeast(1f))).toInt().coerceIn(1, 4)
    val filtered = remember(query, category, sortMode) { ToolsHubCatalog.filter(query, category, sortMode) }
    val cs = MaterialTheme.colorScheme

    if (showSortDialog) {
      AppSingleChoiceDialog(
        value = sortMode,
        values = ToolsSortMode.entries,
        onValueChange = {
          sortModeName = it.name
          showSortDialog = false
        },
        onDismissRequest = { showSortDialog = false },
        title = { Text("Sort Tools") },
        valueToText = { AnnotatedString(it.label) },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        BrowserTopBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.app_name),
          isInSelectionMode = false,
          selectedCount = 0,
          totalCount = filtered.size,
          onCancelSelection = {},
          onSettingsClick = { backstack.navigateTo(PreferencesScreen) },
          additionalActions = {
            IconButton(onClick = { showSortDialog = true }) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color =
                  if (sortMode != ToolsSortMode.POPULAR) {
                    cs.primaryContainer.copy(alpha = 1f)
                  } else {
                    cs.surfaceContainerHigh.copy(alpha = 1f)
                  },
                border = OndaliraSurface.cardBorder(),
              ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                  Icon(
                    Icons.RoundedFilled.SwapVert,
                    contentDescription = "Sort tools (${sortMode.label})",
                    modifier = Modifier.size(20.dp),
                    tint = if (sortMode != ToolsSortMode.POPULAR) cs.onPrimaryContainer else cs.secondary,
                  )
                }
              }
            }
            IconButton(onClick = { gridView = !gridView }) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceContainerHigh.copy(alpha = 1f),
                border = OndaliraSurface.cardBorder(),
              ) {
                Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                  Icon(
                    if (gridView) Icons.RoundedFilled.ViewList else Icons.RoundedFilled.GridView,
                    contentDescription = if (gridView) "Switch to list view" else "Switch to grid view",
                    modifier = Modifier.size(20.dp),
                    tint = cs.secondary,
                  )
                }
              }
            }
          },
        )
      },
    ) { padding ->
      LazyColumn(
        // Opaque page + clip: translucent cards over the previous tab read as
        // ghost/double text while scrolling.
        modifier =
          Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())
            .background(OndaliraControls.pageColor()),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = navBottom + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            io.github.abhimanyuraj8252.ondalira.ui.browser.components.OndaliraSectionTitleRow(
              title = "Tools",
              icon = Icons.RoundedFilled.Tune,
              iconTint = cs.primary,
              modifier = Modifier.padding(horizontal = 0.dp),
            )
            Text(
              text = "Convert, download, back up, share and tune playback — every tool works on-device.",
              style = MaterialTheme.typography.bodyMedium,
              color = cs.onSurfaceVariant,
              maxLines = 2,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }
        item {
          PluginContributionHost("tools.top")
        }
        item {
          AppTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = CircleShape,
            leadingIcon = {
              Icon(Icons.RoundedFilled.Search, contentDescription = null, modifier = Modifier.size(18.dp), tint = cs.onSurfaceVariant)
            },
            colors =
              androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                focusedContainerColor = cs.surfaceContainerHigh,
                unfocusedContainerColor = cs.surfaceContainerHigh,
                focusedBorderColor = cs.primary.copy(alpha = 0.55f),
                unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
              ),
            placeholder = { Text("Search tools, backup, templates…", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
          )
        }

        item {
          val toolsGlass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            ToolsHubCatalog.categories.forEach { cat ->
              val selected = category == cat
              Surface(
                onClick = { category = cat },
                shape = CircleShape,
                color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.pillColor(selected, toolsGlass),
                contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
                border =
                  if (selected) {
                    null
                  } else {
                    io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = toolsGlass)
                  },
              ) {
                Text(
                  text = cat,
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  softWrap = false,
                  modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                )
              }
            }
            Spacer(modifier = Modifier.width(8.dp))
          }
        }

        item {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "${filtered.size} ${if (filtered.size == 1) "tool" else "tools"}",
              style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
              color = cs.onSurfaceVariant,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier = Modifier.weight(1f),
            )
            Surface(
              shape = CircleShape,
              color = OndaliraSurface.cardColor(elevated = true),
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.clip(CircleShape).clickable { showSortDialog = true },
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
              ) {
                Icon(Icons.RoundedFilled.SwapVert, null, Modifier.size(14.dp), tint = cs.primary)
                Text(
                  "Sort: ${sortMode.label}",
                  style = MaterialTheme.typography.labelMedium,
                  color = cs.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  softWrap = false,
                )
              }
            }
          }
        }

        if (filtered.isEmpty()) {
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                "No tools match \"$query\". Try another keyword or tap All.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
              )
            }
          }
        } else if (gridView) {
          items(filtered.chunked(columns), key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            ) {
              pair.forEach { item ->
                ToolGridCard(item, modifier = Modifier.weight(1f).fillMaxHeight()) {
                  backstack.navigateTo(item.target)
                }
              }
              repeat(columns - pair.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
          }
        } else {
          items(filtered, key = { it.id }) { item ->
            ToolListCard(item) { backstack.navigateTo(item.target) }
          }
        }
      }
    }
  }
}

@Composable
private fun ToolGridCard(
  item: HubToolItem,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  val shape = RoundedCornerShape(18.dp)
  Surface(
    modifier = modifier.clip(shape).clickable(onClick = onClick),
    shape = shape,
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(9.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        ToolEmblem(icon = item.icon, accentKey = item.id + " " + item.category, size = 40.dp)
        ToolInfoChip(text = item.category, accentKey = item.id)
      }
      Text(
        text = item.title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.ExtraBold,
        color = cs.onSurface,
      )
      Text(
        text = item.summary,
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ToolListCard(
  item: HubToolItem,
  onClick: () -> Unit,
) {
  val cs = MaterialTheme.colorScheme
  val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
  val shape = RoundedCornerShape(18.dp)
  Surface(
    modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
    shape = shape,
    color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(glass = glass),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      ToolEmblem(icon = item.icon, accentKey = item.id + " " + item.category, size = 40.dp)
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
          item.title,
          style = MaterialTheme.typography.titleSmall,
          fontWeight = FontWeight.ExtraBold,
          color = cs.onSurface,
        )
        Text(
          item.summary,
          style = MaterialTheme.typography.bodySmall,
          color = cs.onSurfaceVariant,
        )
        ToolInfoChip(text = item.category, accentKey = item.id)
      }
      Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
    }
  }
}

@Serializable
object JellyfinHubScreen : Screen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val vm: JellyfinViewModel =
      androidx.lifecycle.viewmodel.compose.viewModel(
        factory = JellyfinViewModel.factory(context.applicationContext as android.app.Application),
      )
    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        SettingsTopAppBar(
          title = "Jellyfin",
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      Box(modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding())) {
        JellyfinContent(viewModel = vm)
      }
    }
  }
}
