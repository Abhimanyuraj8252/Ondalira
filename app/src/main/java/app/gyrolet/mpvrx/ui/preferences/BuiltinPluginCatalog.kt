// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.AudioPreferences
import app.gyrolet.mpvrx.preferences.DecoderPreferences
import app.gyrolet.mpvrx.preferences.PlayerPreferences
import app.gyrolet.mpvrx.preferences.SubtitlesPreferences
import app.gyrolet.mpvrx.presentation.Screen
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.icons.AppIcon
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.player.Debanding
import app.gyrolet.mpvrx.ui.player.controls.components.panels.SubtitlesBorderStyle
import app.gyrolet.mpvrx.ui.securefolder.SecureFolderSettingsScreen
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject

@Serializable
data class BuiltinPluginSpec(
  val id: String,
  val name: String,
  val category: String,
  val version: String,
  val apiLevel: Int,
  val permissions: List<String>,
  val whatItDoes: String,
  val howItWorks: String,
  val actionLabel: String,
) {
  fun manifestJson(): String =
    """
    {
      "id": "$id",
      "name": "$name",
      "category": "$category",
      "version": "$version",
      "hostApi": $apiLevel,
      "runtime": "native-sandboxed",
      "permissions": [${permissions.joinToString { "\"$it\"" }}],
      "description": "${whatItDoes.replace("\"", "\\\"")}"
    }
    """.trimIndent()
}

internal object BuiltinPluginCatalog {
  const val PREFS_KEY_PREFIX = "builtin_enabled_"

  val all: List<BuiltinPluginSpec> =
    listOf(
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.op_ed_skip",
        name = "Anime OP/ED Smart Skip",
        category = "Anime",
        version = "2.1.0",
        apiLevel = 1,
        permissions = listOf("playback.position.read", "playback.seek", "markers.read"),
        whatItDoes = "Detects anime openings, endings, recaps and previews using IntroDB/AniSkip markers with exact Skip Intro / Skip Outro labels.",
        howItWorks = "Evaluates active segment boundaries with lag tolerance, triggers auto-skip when enabled, and keeps the Skip pill visible while inside any active OP/ED segment with 6-second Undo.",
        actionLabel = "Open Player Settings",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.cinema_hdr",
        name = "Cinema HDR & Debanding",
        category = "Video",
        version = "1.4.0",
        apiLevel = 1,
        permissions = listOf("decoder.profile.write", "renderer.hdr.toggle"),
        whatItDoes = "Applies high-quality rendering with gpu-next, HDR screen output and CPU debanding for films and dark-scene gradients.",
        howItWorks = "Writes DecoderPreferences (profile=high-quality, gpuNext=true, hdrScreenOutput=true, debanding=CPU) without altering your source video files.",
        actionLabel = "Apply Cinema Pipeline",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.anime4k",
        name = "Anime4K Super Resolution",
        category = "Anime",
        version = "1.3.0",
        apiLevel = 1,
        permissions = listOf("decoder.shader.toggle", "renderer.gpu_next"),
        whatItDoes = "Enables real-time Anime4K Mode A upscaling shaders to sharpen cel-shaded animation lines and reduce compression blur.",
        howItWorks = "Activates bundled Anime4K shaders in libmpv's gpu-next pipeline; toggle off anytime on low-end GPUs for maximum battery life.",
        actionLabel = "Toggle Anime4K Mode A",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.dialogue_boost",
        name = "Dialogue Boost & Night Mode",
        category = "Audio",
        version = "1.2.0",
        apiLevel = 1,
        permissions = listOf("audio.normalize", "audio.drc"),
        whatItDoes = "Balances quiet spoken dialogue against loud explosions or music peaks for late-night headphone and phone speaker viewing.",
        howItWorks = "Enables real-time volume normalization and Dynamic Range Compression (DRC) inside libmpv's audio filter chain.",
        actionLabel = "Enable Dialogue Boost",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.silence_trimmer",
        name = "Lecture Silence Trimmer",
        category = "Study",
        version = "1.1.0",
        apiLevel = 1,
        permissions = listOf("audio.filter.skip_silence", "playback.speed.write"),
        whatItDoes = "Automatically skips silent pauses during lectures, tutorials and podcasts while keeping natural voice pitch at 1.25× speed.",
        howItWorks = "Turns on skipSilence, pitch correction, and a speech-friendly playback speed preset without modifying media files.",
        actionLabel = "Apply Lecture Mode",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.high_contrast_subs",
        name = "High-Contrast Captions",
        category = "Accessibility",
        version = "1.5.0",
        apiLevel = 1,
        permissions = listOf("subtitles.style.write"),
        whatItDoes = "Switches captions to bold white text inside an opaque dark box with heavy outlines for outdoor glare and low-vision readability.",
        howItWorks = "Updates SubtitlesPreferences (bold, opaque-box border style, 1.2× scale, high-contrast colors) immediately across local and online streams.",
        actionLabel = "Apply Caption Preset",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.playback_profiles",
        name = "Adaptive Playback Profiles",
        category = "Automation",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("preferences.read", "preferences.write"),
        whatItDoes = "Switch between Balanced, Cinema, Anime, Speech, Battery Saver and your saved Custom playback snapshot in one tap.",
        howItWorks = "Reads and writes live decoder, audio, subtitle and speed preferences while displaying the exact effective values on screen.",
        actionLabel = "Open Playback Profiles",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.offline_planner",
        name = "Smart Offline Planner",
        category = "Storage",
        version = "1.2.0",
        apiLevel = 1,
        permissions = listOf("storage.stats.read", "cache.cleanup"),
        whatItDoes = "Tracks real free device space, manages your offline storage budget, keeps next N unwatched episodes, and cleans temp/cache safely.",
        howItWorks = "Uses Android StatFs and cacheDir scanning to compute exact byte savings before any deletion — never touches pinned or personal originals.",
        actionLabel = "Open Offline Planner",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.lan_share",
        name = "LAN Consent Share",
        category = "Network",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("network.lan_server", "documents.selected_only"),
        whatItDoes = "Shares explicitly picked media files over local Wi-Fi using a 6-digit pairing PIN, random 128-bit token, expiry timer and instant Revoke.",
        howItWorks = "Starts a scoped NanoHTTPD server bound only to user-chosen Document URIs; revoking rotates the token and blocks every old link immediately.",
        actionLabel = "Open Local Sharing",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.podcasts",
        name = "Podcast RSS / OPML Hub",
        category = "Audio",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("network.https", "storage.feed_cache"),
        whatItDoes = "Subscribes to RSS 2.0/Atom feeds and imports OPML lists with offline-cached episode metadata, played tracking and direct playback.",
        howItWorks = "Parses XML using Android's native XmlPullParser off the UI thread, caches episodes locally for airplane mode, and launches playback via Ondalira.",
        actionLabel = "Open Podcasts",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.download_templates",
        name = "Seal yt-dlp Templates",
        category = "Downloads",
        version = "1.6.0",
        apiLevel = 1,
        permissions = listOf("ytdlp.options.write"),
        whatItDoes = "Provides quick download presets (Best, Data Saver, Audio Only, Compatible MP4, SponsorBlock) plus named custom yt-dlp templates and export.",
        howItWorks = "Writes validated, non-shell key=value options directly into YtdlPreferences with readable preview and clone/reset support.",
        actionLabel = "Open Templates",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.privacy_vault",
        name = "Privacy Vault Shield",
        category = "Privacy",
        version = "1.4.0",
        apiLevel = 1,
        permissions = listOf("history.filter", "vault.settings.open"),
        whatItDoes = "Protects hidden/dot/.nomedia and Secure Folder videos from appearing in History, Recents, Most Played and Watch Stats.",
        howItWorks = "Enforces HiddenPath and HiddenHistory checks before storing or returning any playback stat, with retroactive purge on read/write.",
        actionLabel = "Open Secure Folder",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.reels_feed",
        name = "Short-Video Reels Feed",
        category = "Media",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("documents.selected_only", "playback.exoplayer"),
        whatItDoes = "Vertical swipe feed for selected local video clips with single reusable player, loop, mute, speed and shuffle controls.",
        howItWorks = "Uses Compose VerticalPager with one ExoPlayer instance so only the visible clip plays and hidden/vault files stay excluded.",
        actionLabel = "Open Reels Feed",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.encrypted_backup",
        name = "Encrypted Backup Vault",
        category = "Privacy",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("crypto.aes_gcm", "preferences.snapshot"),
        whatItDoes = "Exports and restores preferences inside an AES-256-GCM passphrase-encrypted .ondbak file with automatic pre-restore rollback.",
        howItWorks = "Derives a 256-bit key with PBKDF2-HMAC-SHA256 (100k rounds), verifies the GCM tag before applying, and strips secrets by default.",
        actionLabel = "Open Encrypted Backup",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.command_hub",
        name = "Unified Command Hub",
        category = "Productivity",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("navigation.jump"),
        whatItDoes = "Instant fuzzy command launcher to jump directly to any Ondalira tool, plugin, preset or setting in one tap.",
        howItWorks = "Matches titles, categories and keywords locally in memory with zero network calls or indexing overhead.",
        actionLabel = "Open Command Hub",
      ),
      BuiltinPluginSpec(
        id = "dev.ondalira.builtin.link_analyzer",
        name = "Safe Link Analyzer",
        category = "Downloads",
        version = "1.0.0",
        apiLevel = 1,
        permissions = listOf("url.sanitize", "ytdlp.options.write"),
        whatItDoes = "Validates single or batch media links, strips tracking query parameters, classifies streams and launches playback safely.",
        howItWorks = "Parses URLs locally, blocks unsafe schemes/shell characters, and pairs with Seal yt-dlp presets before handing off to Ondalira.",
        actionLabel = "Open Link Analyzer",
      ),
    )

  fun iconFor(id: String): AppIcon =
    when (id) {
      "dev.ondalira.builtin.op_ed_skip" -> Icons.RoundedFilled.SkipNext
      "dev.ondalira.builtin.cinema_hdr" -> Icons.RoundedFilled.Slideshow
      "dev.ondalira.builtin.anime4k" -> Icons.RoundedFilled.AutoAwesome
      "dev.ondalira.builtin.dialogue_boost" -> Icons.RoundedFilled.Audiotrack
      "dev.ondalira.builtin.silence_trimmer" -> Icons.RoundedFilled.Speed
      "dev.ondalira.builtin.high_contrast_subs" -> Icons.RoundedFilled.Subtitles
      "dev.ondalira.builtin.playback_profiles" -> Icons.RoundedFilled.Tune
      "dev.ondalira.builtin.offline_planner" -> Icons.RoundedFilled.Download
      "dev.ondalira.builtin.lan_share" -> Icons.RoundedFilled.Share
      "dev.ondalira.builtin.podcasts" -> Icons.RoundedFilled.Mic
      "dev.ondalira.builtin.download_templates" -> Icons.RoundedFilled.Language
      "dev.ondalira.builtin.privacy_vault" -> Icons.RoundedFilled.Lock
      "dev.ondalira.builtin.reels_feed" -> Icons.RoundedFilled.Slideshow
      "dev.ondalira.builtin.encrypted_backup" -> Icons.RoundedFilled.Lock
      "dev.ondalira.builtin.command_hub" -> Icons.RoundedFilled.Search
      "dev.ondalira.builtin.link_analyzer" -> Icons.RoundedFilled.Language
      else -> Icons.RoundedFilled.Tune
    }
}

@Composable
internal fun BuiltinPluginsGallery(
  query: String,
  paused: Boolean,
) {
  val context = LocalContext.current
  val backstack = LocalBackStack.current
  val decoder = koinInject<DecoderPreferences>()
  val audio = koinInject<AudioPreferences>()
  val player = koinInject<PlayerPreferences>()
  val subtitles = koinInject<SubtitlesPreferences>()
  val prefs = remember { QuickScene.prefs(context) }

  var selectedSpec by remember { mutableStateOf<BuiltinPluginSpec?>(null) }
  var revision by remember { mutableStateOf(0) }

  val filtered =
    remember(query) {
      val term = query.trim()
      BuiltinPluginCatalog.all.filter {
        term.isBlank() ||
          it.name.contains(term, ignoreCase = true) ||
          it.category.contains(term, ignoreCase = true) ||
          it.whatItDoes.contains(term, ignoreCase = true)
      }
    }

  fun isEnabled(spec: BuiltinPluginSpec): Boolean =
    prefs.getBoolean(BuiltinPluginCatalog.PREFS_KEY_PREFIX + spec.id, true)

  fun setEnabled(spec: BuiltinPluginSpec, enabled: Boolean) {
    prefs.edit().putBoolean(BuiltinPluginCatalog.PREFS_KEY_PREFIX + spec.id, enabled).apply()
    revision++
  }

  fun runAction(spec: BuiltinPluginSpec) {
    if (paused) {
      AppToast.makeText(context, "Resume plugins first using the top switch.", AppToast.LENGTH_SHORT).show()
      return
    }
    if (!isEnabled(spec)) {
      AppToast.makeText(context, "Enable ${spec.name} first.", AppToast.LENGTH_SHORT).show()
      return
    }
    when (spec.id) {
      "dev.ondalira.builtin.op_ed_skip" -> backstack.navigateTo(PlayerPreferencesScreen)
      "dev.ondalira.builtin.cinema_hdr" -> {
        decoder.profile.set("high-quality")
        decoder.gpuNext.set(true)
        decoder.hdrScreenOutput.set(true)
        decoder.debanding.set(Debanding.CPU)
        AppToast.makeText(context, "Cinema HDR & Debanding applied", AppToast.LENGTH_SHORT).show()
      }
      "dev.ondalira.builtin.anime4k" -> {
        val next = !decoder.enableAnime4K.get()
        decoder.enableAnime4K.set(next)
        if (next) {
          decoder.gpuNext.set(true)
          decoder.anime4kMode.set("A")
        }
        AppToast.makeText(context, if (next) "Anime4K Mode A enabled" else "Anime4K disabled", AppToast.LENGTH_SHORT).show()
      }
      "dev.ondalira.builtin.dialogue_boost" -> {
        audio.volumeNormalization.set(true)
        audio.drcEnabled.set(true)
        AppToast.makeText(context, "Dialogue Boost & Night Mode enabled", AppToast.LENGTH_SHORT).show()
      }
      "dev.ondalira.builtin.silence_trimmer" -> {
        audio.skipSilence.set(true)
        audio.audioPitchCorrection.set(true)
        player.defaultSpeed.set(1.25f)
        AppToast.makeText(context, "Lecture Silence Trimmer enabled (1.25×)", AppToast.LENGTH_SHORT).show()
      }
      "dev.ondalira.builtin.high_contrast_subs" -> {
        subtitles.bold.set(true)
        subtitles.textColor.set(Color.White.toArgb())
        subtitles.backgroundColor.set(Color(0xE6000000).toArgb())
        subtitles.borderSize.set(4)
        subtitles.borderStyle.set(SubtitlesBorderStyle.OpaqueBox)
        subtitles.subScale.set(1.2f)
        AppToast.makeText(context, "High-contrast captions applied", AppToast.LENGTH_SHORT).show()
      }
      "dev.ondalira.builtin.playback_profiles" -> backstack.navigateTo(PlaybackProfilesScreen)
      "dev.ondalira.builtin.offline_planner" -> backstack.navigateTo(SmartOfflinePlannerScreen)
      "dev.ondalira.builtin.lan_share" -> backstack.navigateTo(LocalSharingScreen)
      "dev.ondalira.builtin.podcasts" -> backstack.navigateTo(PodcastLibraryScreen)
      "dev.ondalira.builtin.download_templates" -> backstack.navigateTo(DownloadTemplatesScreen)
      "dev.ondalira.builtin.privacy_vault" -> backstack.navigateTo(SecureFolderSettingsScreen)
      "dev.ondalira.builtin.reels_feed" -> backstack.navigateTo(ShortVideoFeedScreen)
      "dev.ondalira.builtin.encrypted_backup" -> backstack.navigateTo(EncryptedBackupScreen)
      "dev.ondalira.builtin.command_hub" -> backstack.navigateTo(CommandHubScreen)
      "dev.ondalira.builtin.link_analyzer" -> backstack.navigateTo(MediaLinkAnalyzerScreen)
    }
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    val activeCount = remember(revision, paused) {
      if (paused) 0 else BuiltinPluginCatalog.all.count { isEnabled(it) }
    }
    PreferenceSectionHeader(
      title = "Built-in Suite (${filtered.size} · $activeCount active)",
      topPadding = 8.dp,
    )
    filtered.chunked(2).forEach { pair ->
      Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
        pair.forEach { spec ->
          val enabled = revision >= 0 && isEnabled(spec) && !paused
          val cs = MaterialTheme.colorScheme
          val shape = RoundedCornerShape(20.dp)
          Surface(
            modifier = Modifier.weight(1f).clip(shape).clickable { selectedSpec = spec },
            shape = shape,
            color = cs.surfaceContainer,
            border = BorderStroke(if (enabled) 1.dp else 0.8.dp, if (enabled) cs.primary.copy(alpha = 0.42f) else cs.outlineVariant.copy(alpha = 0.35f)),
          ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(12.dp), color = if (enabled) cs.primaryContainer else cs.surfaceContainerHigh) {
                  Box(modifier = Modifier.size(36.dp), contentAlignment = Alignment.Center) {
                    Icon(
                      BuiltinPluginCatalog.iconFor(spec.id),
                      null,
                      Modifier.size(20.dp),
                      tint = if (enabled) cs.onPrimaryContainer else cs.onSurfaceVariant,
                    )
                  }
                }
                Surface(shape = RoundedCornerShape(50), color = if (enabled) cs.primary.copy(alpha = 0.16f) else cs.surfaceContainerHigh) {
                  Text(
                    if (enabled) "ON" else "OFF",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (enabled) cs.primary else cs.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                  )
                }
              }
              Text(spec.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
              Text(spec.category + " · v" + spec.version, style = MaterialTheme.typography.labelSmall, color = cs.primary)
              Text(
                spec.whatItDoes,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 2,
                minLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
      }
    }
  }

  selectedSpec?.let { spec ->
    val enabled = revision >= 0 && isEnabled(spec)
    var showManifest by remember(spec.id) { mutableStateOf(false) }
    PluginDetails(
      title = spec.name,
      subtitle = "${spec.category}  ·  v${spec.version}  ·  API ${spec.apiLevel}",
      dismiss = { selectedSpec = null },
    ) {
      PluginGroup("What it does") {
        Text(spec.whatItDoes, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(16.dp))
      }
      PluginGroup("How it works") {
        Text(
          spec.howItWorks,
          style = MaterialTheme.typography.bodySmall,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(16.dp),
        )
      }
      PluginGroup("Sandbox Permissions") {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          spec.permissions.forEach { perm ->
            Text("• $perm", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
          }
        }
      }
      PluginAccess(enabled = enabled, paused = paused) { setEnabled(spec, !enabled) }
      Button(
        onClick = {
          runAction(spec)
          selectedSpec = null
        },
        enabled = enabled && !paused,
        shape = RoundedCornerShape(50),
        modifier = Modifier.fillMaxWidth(),
      ) {
        Text(spec.actionLabel)
      }
      PluginGroup("Developer Manifest") {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          OutlinedButton(onClick = { showManifest = !showManifest }, shape = RoundedCornerShape(50), modifier = Modifier.weight(1f)) {
            Text(if (showManifest) "Hide JSON" else "View JSON")
          }
          OutlinedButton(
            onClick = {
              val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
              cm.setPrimaryClip(ClipData.newPlainText("${spec.id}.manifest.json", spec.manifestJson()))
              AppToast.makeText(context, "Manifest JSON copied", AppToast.LENGTH_SHORT).show()
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier.weight(1f),
          ) {
            Text("Copy JSON")
          }
        }
        if (showManifest) {
          HorizontalDivider(Modifier.padding(horizontal = 16.dp))
          SelectionContainer {
            Text(
              spec.manifestJson(),
              style = MaterialTheme.typography.bodySmall,
              fontFamily = FontFamily.Monospace,
              modifier = Modifier.padding(16.dp),
            )
          }
        }
      }
    }
  }
}
