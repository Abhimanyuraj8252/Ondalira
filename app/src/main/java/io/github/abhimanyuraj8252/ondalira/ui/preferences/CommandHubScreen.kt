// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.Screen
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.icons.AppIcon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.securefolder.SecureFolderSettingsScreen
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.serialization.Serializable
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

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
      CommandAction("Audio Settings", "Settings", "volume boost delay equalizer pitch track language", Icons.RoundedFilled.VolumeUp, AudioPreferencesScreen),
      CommandAction("Subtitles Settings", "Settings", "font style scale delay outline secondary srt ass", Icons.RoundedFilled.Subtitles, SubtitlesPreferencesScreen),
      CommandAction("Decoder & Rendering", "Settings", "hwdec gpu vo vulkan opengl yuv", Icons.RoundedFilled.Memory, DecoderPreferencesScreen),
      CommandAction("Player Settings", "Settings", "seek resume speed rotation pip background", Icons.RoundedFilled.PlayArrow, PlayerPreferencesScreen),
      CommandAction("Player Layout & Controls", "Settings", "buttons overlay bar theme chips", Icons.RoundedFilled.Tune, PlayerControlsPreferencesScreen),
      CommandAction("Gestures & Controls", "Settings", "swipe brightness volume double tap seek", Icons.RoundedFilled.Tune, GesturePreferencesScreen),
      CommandAction("Folders & Hidden Filters", "Settings", "blacklist whitelist nomedia dot folder scan", Icons.RoundedFilled.Folder, FoldersPreferencesScreen),
      CommandAction("Advanced & Logs", "Settings", "mpv conf cache crash log debug", Icons.RoundedFilled.Settings, AdvancedPreferencesScreen),
      CommandAction("Search All Settings", "Settings", "find preference option toggle", Icons.RoundedFilled.Search, SettingsSearchScreen),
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

/**
 * Runs every Command Hub search input load — including the scene-notes JSON
 * parse in [SceneNotebookStore.loadNotes] — plus the search itself on
 * [dispatcher] (IO by default), never on the caller's (main/UI) thread.
 * Cancellation propagates through [withContext]: if the caller is cancelled
 * (e.g. the query changed) while parsing/searching, no result is delivered.
 */
internal suspend fun commandHubSearchOffMain(
  dispatcher: CoroutineDispatcher = Dispatchers.IO,
  loadKidsAllowedFolders: () -> Set<String>,
  loadSceneNotes: () -> List<SceneNoteEntry>,
  loadSettingHits: () -> List<CommandHit>,
  search: suspend (
    kidsAllowedFolders: Set<String>,
    sceneNotes: List<SceneNoteEntry>,
    settingHits: List<CommandHit>,
  ) -> List<CommandHit>,
): List<CommandHit> =
  withContext(dispatcher) {
    search(loadKidsAllowedFolders(), loadSceneNotes(), loadSettingHits())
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
    val db = koinInject<io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase>()
    val prefs = remember { context.getSharedPreferences("ondalira_search_scope", android.content.Context.MODE_PRIVATE) }
    var folders by remember { mutableStateOf(prefs.getStringSet("folders", null).orEmpty()) }
    val profileVersion by UserProfileStore.changes.collectAsState()
    var hits by remember(query, folders, profileVersion) { mutableStateOf(emptyList<CommandHit>()) }
    LaunchedEffect(query, folders, profileVersion) {
      val term = query.trim()
      val activeProfile = UserProfileStore.getActive(context)
      if (term.length < 2 || activeProfile.kidSafeDefault) {
        hits = emptyList()
        return@LaunchedEffect
      }
      kotlinx.coroutines.delay(300)
      // Notes JSON parse + prefs reads + search all run off the main thread;
      // only the resulting hits are assigned back here on the UI thread.
      hits =
        commandHubSearchOffMain(
          loadKidsAllowedFolders = { UserProfileStore.getKidsAllowedFolders(context) },
          loadSceneNotes = { runCatching { SceneNotebookStore.loadNotes(context) }.getOrDefault(emptyList()) },
          loadSettingHits = {
            CommandCatalog.all.map {
              CommandHit(path = "", label = it.title, kind = CommandHitKind.SETTING, detail = "${it.category} ${it.keywords}")
            }
          },
        ) { kidsFolders, notes, settingHits ->
          LocalCommandSearch.find(db, term, folders, activeProfile, kidsFolders, notes, settingHits)
        }
    }
    val results = remember(query) { CommandCatalog.filter(query) }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_command_hub),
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
          ToolHero(
            icon = Icons.RoundedFilled.Search,
            title = "Command Search",
            summary = "Jump to any tool, file, bookmark or line of dialogue without digging through menus.",
            category = "Power · Launcher",
            accentKey = "command search",
            modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            stats = listOf("${results.size} commands"),
          )
        }
        item {
          AppTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 8.dp),
            singleLine = true,
            placeholder = { Text("Search tools, files, bookmarks or dialogue…", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
          )
        }
        if (hits.isNotEmpty()) {
          item { PreferenceSectionHeader(title = "Local matches · ${hits.size}", topPadding = 4.dp) }
          items(hits, key = { hit -> "${hit.kind}:${hit.path}:${hit.label}:${hit.seconds}:${hit.detail}" }) { hit ->
            val hasPath = hit.path.isNotBlank()
            val file = if (hasPath) java.io.File(hit.path) else null
            val folder = file?.parent.orEmpty()
            Column(Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin)) {
              androidx.compose.material3.TextButton(onClick = {
                when {
                  hit.kind == CommandHitKind.SETTING -> {
                    CommandCatalog.all.firstOrNull { it.title == hit.label }?.let { backstack.navigateTo(it.target) }
                  }
                  hasPath -> {
                    scope.launch {
                      val profile = UserProfileStore.getActive(context)
                      val allowed = UserProfileStore.getKidsAllowedFolders(context)
                      if (UserProfileStore.isPathAllowedForProfile(profile, hit.path, allowed) &&
                        withContext(Dispatchers.IO) { LocalCommandSearch.visible(hit.path) }) {
                        io.github.abhimanyuraj8252.ondalira.utils.media.MediaUtils.playFile(hit.path, context, startPositionSeconds = hit.seconds)
                      }
                    }
                  }
                  else -> {
                    val target = if (hit.kind == CommandHitKind.SCENE_NOTE) SceneNotebookScreen else null
                    if (target != null) backstack.navigateTo(target)
                  }
                }
              }) {
                Text(
                  "[${hit.kind.name}] ${hit.label}" + (hit.seconds?.let { " · ${it.toInt()}s" } ?: ""),
                  maxLines = 2,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              if (hasPath) {
                Text(
                  hit.path,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
                if (folder.isNotBlank()) {
                  androidx.compose.material3.TextButton(onClick = {
                    folders = if (folder in folders) folders - folder else folders + folder
                    if (folder !in folders) CommandSearchIndex.removeFolder(folder)
                    prefs.edit().putStringSet("folders", folders).apply()
                  }) { Text(if (folder in folders) "Stop searching subtitles in this folder" else "Search SRT/VTT in this folder") }
                }
              } else if (hit.detail.isNotBlank()) {
                Text(
                  hit.detail,
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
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
            color = OndaliraSurface.cardColor(),
            border = OndaliraSurface.cardBorder(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Surface(shape = RoundedCornerShape(12.dp), color = cs.primaryContainer) {
                Box(modifier = Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                  Icon(action.icon, null, Modifier.size(20.dp), tint = cs.onPrimaryContainer)
                }
              }
              Column(modifier = Modifier.weight(1f)) {
                Text(action.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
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
