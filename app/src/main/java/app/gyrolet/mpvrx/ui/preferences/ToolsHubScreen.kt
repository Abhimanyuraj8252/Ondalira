// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.browser.LocalNavigationBarHeight
import app.gyrolet.mpvrx.ui.browser.components.BrowserTopBar
import app.gyrolet.mpvrx.ui.browser.jellyfin.JellyfinContent
import app.gyrolet.mpvrx.ui.browser.jellyfin.JellyfinViewModel
import app.gyrolet.mpvrx.ui.browser.networkstreaming.NetworkStreamingScreen
import app.gyrolet.mpvrx.ui.utils.popSafely
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.securefolder.SecureFolderSettingsScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import kotlinx.serialization.Serializable

internal data class HubToolItem(
  val id: String,
  val title: String,
  val category: String,
  val summary: String,
  val howToUse: String,
  val icon: AppIcon,
  val target: Screen,
)

internal object ToolsHubCatalog {
  val categories = listOf("All", "Streaming", "Media", "Downloads", "Storage", "Power")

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
        id = "profiles",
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

  fun filter(query: String, category: String): List<HubToolItem> {
    val q = query.trim().lowercase()
    return all.filter { item ->
      val catMatch = category == "All" || item.category.equals(category, ignoreCase = true)
      val textMatch =
        q.isEmpty() ||
          item.title.lowercase().contains(q) ||
          item.summary.lowercase().contains(q) ||
          item.howToUse.lowercase().contains(q) ||
          item.category.lowercase().contains(q)
      catMatch && textMatch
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
    var gridView by rememberSaveable { mutableStateOf(true) }

    val filtered = remember(query, category) { ToolsHubCatalog.filter(query, category) }
    val cs = MaterialTheme.colorScheme

    Scaffold(
      topBar = {
        BrowserTopBar(
          title = "Tools",
          isInSelectionMode = false,
          selectedCount = 0,
          totalCount = filtered.size,
          onCancelSelection = {},
          onSettingsClick = { backstack.navigateTo(PreferencesScreen) },
          additionalActions = {
            IconButton(onClick = { gridView = !gridView }) {
              Surface(
                shape = RoundedCornerShape(12.dp),
                color = cs.surfaceContainerHigh.copy(alpha = 0.9f),
                border = BorderStroke(0.9.dp, cs.outlineVariant.copy(alpha = 0.45f)),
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
        modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = navBottom + 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          AppTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("Search Reels, Podcasts, Backup, Templates…") },
          )
        }

        item {
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            ToolsHubCatalog.categories.forEach { cat ->
              FilterChip(
                selected = category == cat,
                onClick = { category = cat },
                label = { Text(cat) },
              )
            }
            Spacer(modifier = Modifier.width(8.dp))
          }
        }

        if (filtered.isEmpty()) {
          item {
            Surface(
              shape = RoundedCornerShape(20.dp),
              color = cs.surfaceContainer,
              border = BorderStroke(0.9.dp, cs.outlineVariant.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Text(
                "No tools match \"$query\". Try another keyword or tap All.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
              )
            }
          }
        } else if (gridView) {
          items(filtered.chunked(2), key = { pair -> pair.joinToString("_") { it.id } }) { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
              pair.forEach { item ->
                ToolGridCard(item, modifier = Modifier.weight(1f)) {
                  backstack.navigateTo(item.target)
                }
              }
              if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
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
  val shape = RoundedCornerShape(22.dp)
    Surface(
      modifier = modifier.clip(shape).clickable(onClick = onClick),
      shape = RoundedCornerShape(20.dp),
      color = cs.surfaceContainer,
      border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.22f)),
    ) {
    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Surface(shape = RoundedCornerShape(13.dp), color = cs.primaryContainer.copy(alpha = 0.85f)) {
          Box(modifier = Modifier.size(40.dp), contentAlignment = Alignment.Center) {
            Icon(item.icon, null, Modifier.size(22.dp), tint = cs.onPrimaryContainer)
          }
        }
        Surface(shape = CircleShape, color = cs.surfaceContainerHigh) {
          Box(modifier = Modifier.size(26.dp), contentAlignment = Alignment.Center) {
            Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(16.dp), tint = cs.onSurfaceVariant)
          }
        }
      }
      Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
      Text(item.category, style = MaterialTheme.typography.labelSmall, color = cs.primary)
      Text(
        item.summary,
        style = MaterialTheme.typography.bodySmall,
        color = cs.onSurfaceVariant,
        maxLines = 2,
        minLines = 2,
        overflow = TextOverflow.Ellipsis,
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
  val shape = RoundedCornerShape(20.dp)
  Surface(
    modifier = Modifier.fillMaxWidth().clip(shape).clickable(onClick = onClick),
    shape = RoundedCornerShape(20.dp),
    color = cs.surfaceContainer,
    border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.22f)),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Surface(shape = RoundedCornerShape(14.dp), color = cs.primaryContainer.copy(alpha = 0.85f)) {
        Box(modifier = Modifier.size(44.dp), contentAlignment = Alignment.Center) {
          Icon(item.icon, null, Modifier.size(22.dp), tint = cs.onPrimaryContainer)
        }
      }
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
          Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
          Text(item.category, style = MaterialTheme.typography.labelSmall, color = cs.primary)
        }
        Text(item.summary, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(item.howToUse, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant.copy(alpha = 0.85f), maxLines = 2, overflow = TextOverflow.Ellipsis)
      }
      Spacer(Modifier.width(2.dp))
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
