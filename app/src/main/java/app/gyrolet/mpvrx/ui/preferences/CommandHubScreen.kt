// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.securefolder.SecureFolderSettingsScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import org.koin.compose.koinInject

internal data class CommandAction(
  val title: String,
  val category: String,
  val keywords: String,
  val icon: AppIcon,
  val target: Screen,
)

internal object CommandCatalog {
  val all: List<CommandAction> =
    listOf(
      CommandAction("Tools Hub", "Power", "network jellyfin reels podcasts backup hub all tools", Icons.RoundedFilled.GridView, ToolsHubScreen),
      CommandAction("Playback Profiles", "Playback", "anime cinema battery speech speed preset", Icons.RoundedFilled.Tune, PlaybackProfilesScreen),
      CommandAction("Short-Video Feed", "Media", "reels vertical swipe clips shorts", Icons.RoundedFilled.Slideshow, ShortVideoFeedScreen),
      CommandAction("Offline Planner & Cleanup", "Storage", "cache temp budget free space delete", Icons.RoundedFilled.Download, SmartOfflinePlannerScreen),
      CommandAction("Local Sharing (LAN)", "Network", "wifi qr pin transfer share nanohttpd", Icons.RoundedFilled.Share, LocalSharingScreen),
      CommandAction("Podcasts & Lectures", "Audio", "rss opml feed lecture offline", Icons.RoundedFilled.Mic, PodcastLibraryScreen),
      CommandAction("Download Templates (Seal)", "Downloads", "ytdlp preset mp4 audio sponsorblock naming", Icons.RoundedFilled.Language, DownloadTemplatesScreen),
      CommandAction("Media Link Analyzer", "Downloads", "url link sanitize batch track play", Icons.RoundedFilled.Language, MediaLinkAnalyzerScreen),
      CommandAction("Encrypted Backup & Rollback", "Privacy", "aes backup restore passphrase rollback", Icons.RoundedFilled.Lock, EncryptedBackupScreen),
      CommandAction("Personal Dashboard", "Appearance", "tabs home music network jellyfin profile offline", Icons.RoundedFilled.GridView, DashboardCustomizationScreen),
      CommandAction("Offline Accessibility", "Accessibility", "contrast captions dialogue drc silence guide", Icons.RoundedFilled.Visibility, OfflineAccessibilityScreen),
      CommandAction("Plugins & Extensions", "Plugins", "extensions vqp json lua js signed catalog import recovery", Icons.RoundedFilled.AutoAwesome, PluginsScreen),
      CommandAction("AI Integration", "AI", "openrouter openai groq anthropic subtitle translate", Icons.RoundedFilled.AutoAwesome, AiIntegrationScreen),
      CommandAction("Local Media Studio", "Media", "trim remux audio extract subtitle convert contact sheet ffmpeg", Icons.RoundedFilled.Movie, LocalMediaStudioScreen),
      CommandAction("Player Diagnostics", "Power", "decoder hwdec codec fps dropped thermal audio route", Icons.RoundedFilled.Info, PlayerDiagnosticsScreen),
      CommandAction("Study Mode & Vocab", "Media", "study dialogue loop repeat bilingual vocab markdown", Icons.RoundedFilled.Translate, StudyModeScreen),
      CommandAction("Scene Notebook", "Media", "notes timestamp scene quote markdown json export", Icons.RoundedFilled.Bookmark, SceneNotebookScreen),
      CommandAction("Watch Inbox", "Media", "inbox resume recents downloads snooze undo", Icons.RoundedFilled.VideoLibrary, WatchInboxScreen),
      CommandAction("Profiles & Guest Mode", "Privacy", "profile guest kids anime study history-free", Icons.RoundedFilled.AccountCircle, UserProfilesScreen),
      CommandAction("Secure Folder Vault", "Privacy", "hidden pin biometric vault lock", Icons.RoundedFilled.Lock, SecureFolderSettingsScreen),
      CommandAction("Appearance & Liquid Glass", "Appearance", "theme amoled colors font glass", Icons.RoundedFilled.Palette, AppearancePreferencesScreen),
      CommandAction("About & Auto-Updater", "App", "version github update changelog", Icons.RoundedFilled.Info, AboutScreen),
    )

  fun filter(query: String): List<CommandAction> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return all
    return all
      .filter { it.title.lowercase().contains(q) || it.category.lowercase().contains(q) || it.keywords.lowercase().contains(q) }
      .sortedByDescending { it.title.lowercase().startsWith(q) }
  }
}

@Serializable
object CommandHubScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    var query by remember { mutableStateOf("") }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val db = koinInject<app.gyrolet.mpvrx.database.MpvRxDatabase>()
    val prefs = remember { context.getSharedPreferences("ondalira_search_scope", android.content.Context.MODE_PRIVATE) }
    var folders by remember { mutableStateOf(prefs.getStringSet("folders", null).orEmpty()) }
    var hits by remember(query, folders) { mutableStateOf(emptyList<CommandHit>()) }
    LaunchedEffect(query, folders) {
      val term = query.trim()
      if (term.length < 2 || UserProfileStore.getActive(context).kidSafeDefault) return@LaunchedEffect
      kotlinx.coroutines.delay(300)
      val activeProfile = UserProfileStore.getActive(context)
      val kidsFolders = UserProfileStore.getKidsAllowedFolders(context)
      hits = withContext(Dispatchers.IO) { LocalCommandSearch.find(db, term, folders, activeProfile, kidsFolders) }
    }
    val results = remember(query) { CommandCatalog.filter(query) }

    Scaffold(
      topBar = {
        SettingsTopAppBar(
          title = "Command Search Hub",
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      val cs = MaterialTheme.colorScheme
      LazyColumn(
        contentPadding = settingsContentPadding(),
        modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        item {
          AppTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 8.dp),
            singleLine = true,
            placeholder = { Text("Search tools, files, bookmarks or dialogue…") },
          )
        }
        if (hits.isNotEmpty()) {
          item { PreferenceSectionHeader(title = "Local matches · ${hits.size}", topPadding = 4.dp) }
          items(hits) { hit ->
            val file = java.io.File(hit.path)
            val folder = file.parent.orEmpty()
            Column(Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin)) {
              androidx.compose.material3.TextButton(onClick = {
                scope.launch {
                  if (!UserProfileStore.getActive(context).kidSafeDefault &&
                    withContext(Dispatchers.IO) { LocalCommandSearch.visible(hit.path) }) {
                    app.gyrolet.mpvrx.utils.media.MediaUtils.playFile(hit.path, context, startPositionSeconds = hit.seconds)
                  }
                }
              }) {
                Text(hit.label + (hit.seconds?.let { " · ${it.toInt()}s" } ?: ""))
              }
              Text(hit.path, style = MaterialTheme.typography.bodySmall, maxLines = 2)
              androidx.compose.material3.TextButton(onClick = {
                folders = if (folder in folders) folders - folder else folders + folder
                prefs.edit().putStringSet("folders", folders).apply()
              }) { Text(if (folder in folders) "Stop searching subtitles in this folder" else "Search SRT/VTT in this folder") }
            }
          }
        }
        item {
          PreferenceSectionHeader(title = "Commands (${results.size})", topPadding = 4.dp)
        }
        items(results, key = { it.title }) { action ->
          val shape = RoundedCornerShape(18.dp)
          Surface(
            modifier =
              Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsLayout.horizontalMargin)
                .clip(shape)
                .clickable { backstack.navigateTo(action.target) },
            shape = shape,
            color = cs.surfaceContainer,
            border = BorderStroke(0.95.dp, cs.outlineVariant.copy(alpha = 0.45f)),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(14.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer) {
                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                  Icon(action.icon, null, Modifier.size(20.dp), tint = cs.onPrimaryContainer)
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(action.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(action.category, style = MaterialTheme.typography.labelSmall, color = cs.primary)
              }
              Icon(Icons.RoundedFilled.ChevronRight, null, Modifier.size(20.dp), tint = cs.onSurfaceVariant)
            }
          }
        }
      }
    }
  }
}
