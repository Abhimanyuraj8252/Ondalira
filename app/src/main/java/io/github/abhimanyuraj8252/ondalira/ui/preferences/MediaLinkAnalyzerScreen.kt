// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator.Format
import io.github.abhimanyuraj8252.ondalira.domain.download.ResolvedMediaInfo
import io.github.abhimanyuraj8252.ondalira.preferences.YtdlPreferences
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.player.ytdlp.YtdlpManager
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

internal data class AnalyzedLink(
  val original: String,
  val cleaned: String,
  val valid: Boolean,
  val kind: String,
)

internal object MediaLinkUtils {
  private val TRACKING_PARAMS =
    setOf("utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content", "fbclid", "gclid", "si", "feature", "pp")

  fun cleanAndClassify(raw: String): AnalyzedLink {
    val trimmed = raw.trim()
    val schemeOk = trimmed.startsWith("https://", true) || trimmed.startsWith("http://", true)
    val parsed = runCatching { java.net.URI(trimmed) }.getOrNull()
    if (parsed == null || parsed.host.isNullOrBlank() || parsed.userInfo != null || !schemeOk || trimmed.contains(" ") || trimmed.contains("`") || trimmed.contains(";")) {
      return AnalyzedLink(trimmed, trimmed, valid = false, kind = "Unsupported / invalid URL")
    }
    val hashSplit = trimmed.split("#", limit = 2)
    val baseAndQuery = hashSplit[0].split("?", limit = 2)
    val cleaned =
      if (baseAndQuery.size == 2) {
        val kept =
          baseAndQuery[1]
            .split("&")
            .filter { pair ->
              val key = pair.substringBefore("=").lowercase()
              key.isNotBlank() && key !in TRACKING_PARAMS
            }
        if (kept.isEmpty()) baseAndQuery[0] else "${baseAndQuery[0]}?${kept.joinToString("&")}"
      } else {
        baseAndQuery[0]
      }
    val lower = cleaned.substringBefore("?").lowercase()
    val kind =
      when {
        parsed.rawQuery.orEmpty().split("&").any { it.startsWith("list=") } || lower.contains("/playlist") -> "Playlist"
        lower.endsWith(".m3u8") || lower.endsWith(".mpd") -> "HLS / DASH Stream"
        listOf(".mp3", ".m4a", ".flac", ".opus", ".wav").any(lower::endsWith) -> "Direct Audio"
        listOf(".mp4", ".mkv", ".webm", ".mov").any(lower::endsWith) -> "Direct Video"
        else -> "Web Media Page"
      }
    return AnalyzedLink(trimmed, cleaned, valid = true, kind = kind)
  }

  fun analyzeBatch(text: String): List<AnalyzedLink> =
    text
      .lineSequence()
      .map(String::trim)
      .filter(String::isNotBlank)
      .distinct()
      .map(::cleanAndClassify)
      .toList()
}

@Serializable
object MediaLinkAnalyzerScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val coordinator = koinInject<LinkDownloadCoordinator>()
    val ytdlPrefs = koinInject<YtdlPreferences>()
    val db = koinInject<OndaliraDatabase>()
    var downloadInput by remember { mutableStateOf("") }
    var downloadSelectors by remember { mutableStateOf<Map<String, String>>(emptyMap()) }

    var batchInput by remember { mutableStateOf("") }
    var selectedPresetId by remember { mutableStateOf("best_video") }
    var probingUrl by remember { mutableStateOf<String?>(null) }
    val probedMap = remember { mutableStateMapOf<String, ResolvedMediaInfo>() }
    val chosenSelectors = remember { mutableStateMapOf<String, String>() }
    val selectedPlaylistChildren = remember { mutableStateMapOf<String, Set<String>>() }
    var existingDownloadUrls by remember { mutableStateOf<Set<String>>(emptySet()) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
      val pid = UserProfileStore.getActiveId(context)
      existingDownloadUrls = withContext(Dispatchers.IO) {
        db.downloadItemDao().getAll(pid).mapNotNull { it.sourceUrl ?: it.url }.toSet()
      }
    }
    val analyzed = remember(batchInput) { MediaLinkUtils.analyzeBatch(batchInput) }
    val format = when (selectedPresetId) {
      "data_saver" -> Format.MOBILE
      "audio_only" -> Format.AUDIO
      "compat_mp4" -> Format.MP4
      else -> Format.AUTO
    }
    if (downloadInput.isNotEmpty()) {
      io.github.abhimanyuraj8252.ondalira.ui.downloads.BatchLinksDialog(
        singleVideo = !downloadInput.contains('\n'),
        initialInput = downloadInput,
        initialFormat = format,
        initialCustomSelectors = downloadSelectors,
        onDismiss = { downloadInput = ""; downloadSelectors = emptyMap() },
        onQueued = { count -> AppToast.makeText(context, "Queued $count downloads", AppToast.LENGTH_SHORT).show() },
      )
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_link_analyzer),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      val cs = MaterialTheme.colorScheme
      LazyColumn(
        contentPadding = settingsContentPadding(),
        modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        verticalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        item {
          ToolHero(
            icon = Icons.RoundedFilled.Language,
            title = "Safe Link Analyzer",
            summary = "Paste links to strip trackers, check quality and queue only what you trust.",
            category = "Downloads · Safety",
            accentKey = "link analyzer",
            modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
          )
        }
        item {
          Surface(
            shape = RoundedCornerShape(18.dp),
            color = OndaliraSurface.cardColor(),
            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
          ) {
            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("BATCH / SINGLE LINK INSPECTOR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
              AppTextField(
                value = batchInput,
                onValueChange = { batchInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Paste one or more https:// links (one per line)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                maxLines = 5,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf("best_video" to "Best", "data_saver" to "480p", "audio_only" to "Audio", "compat_mp4" to "MP4").forEach { (id, label) ->
                  FilterChip(
                    colors = OndaliraControls.filterColors(),
                    shape = CircleShape,
                    selected = selectedPresetId == id,
                    onClick = { selectedPresetId = id },
                    label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text(
                "Fallback preset · ${format.label}. Tap Analyze Streams on any link to inspect real provider tracks or playlist items.",
                style = MaterialTheme.typography.bodySmall,
              )
              val valid = analyzed.filter { it.valid }.map { it.cleaned }.distinct()
              if (valid.size > 1) {
                Button(
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  onClick = {
                    downloadSelectors = chosenSelectors.toMap()
                    downloadInput = valid.joinToString("\n")
                  },
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Review ${valid.size} downloads", maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
              }
            }
          }
        }

        if (probingUrl != null) {
          item { LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin)) }
        }

        if (analyzed.isNotEmpty()) {
          item { PreferenceSectionHeader(title = "Validated Links (${analyzed.size})", topPadding = 0.dp) }
          items(analyzed, key = { it.original }) { link ->
            val info = probedMap[link.cleaned]
            val duplicate = link.cleaned in existingDownloadUrls
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(0.95.dp, (if (link.valid) cs.primary else cs.error).copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                  buildString {
                    append(link.kind)
                    if (duplicate) append(" · Already queued/downloaded")
                  },
                  style = MaterialTheme.typography.labelMedium,
                  fontWeight = FontWeight.Bold,
                  color = if (link.valid) cs.primary else cs.error,
                )
                Text(link.cleaned, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                if (link.valid) {
                  OutlinedButton(
                    onClick = {
                      probingUrl = link.cleaned
                      scope.launch {
                        val res = withContext(Dispatchers.IO) {
                          val route = coordinator.routeFor(link.cleaned)
                          if (route == LinkDownloadCoordinator.Route.DIRECT) {
                            coordinator.probeDirectLink(link.cleaned)
                          } else {
                            YtdlpManager.probeMedia(context, link.cleaned, ytdlPrefs)
                          }
                        }
                        probingUrl = null
                        res.onSuccess { resolved ->
                          probedMap[link.cleaned] = resolved
                          if (resolved.isPlaylist) {
                            selectedPlaylistChildren[link.cleaned] = resolved.entries.map { it.url }.toSet()
                          }
                        }.onFailure { err ->
                          AppToast.makeText(context, err.message ?: "Could not probe streams", AppToast.LENGTH_LONG).show()
                        }
                      }
                    },
                    enabled = probingUrl == null,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.fillMaxWidth(),
                  ) { Text(if (probingUrl == link.cleaned) "Analyzing streams…" else "Analyze Streams / Tracks") }

                  if (info != null) {
                    Text("${info.title} · ${info.note}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    if (info.isPlaylist && info.entries.isNotEmpty()) {
                      val checked = selectedPlaylistChildren[link.cleaned].orEmpty()
                      info.entries.take(50).forEach { entry ->
                        val isConflict = entry.url in existingDownloadUrls
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          Checkbox(
                            checked = entry.url in checked,
                            onCheckedChange = { on ->
                              selectedPlaylistChildren[link.cleaned] = if (on) checked + entry.url else checked - entry.url
                            },
                          )
                          Column(Modifier.weight(1f)) {
                            Text(entry.title, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (isConflict) {
                              Text("Conflict: already in downloads", style = MaterialTheme.typography.labelSmall, color = cs.error)
                            }
                          }
                        }
                      }
                      Button(
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                        onClick = {
                          val chosenUrls = checked.toList()
                          if (chosenUrls.isNotEmpty()) {
                            downloadSelectors = chosenSelectors.toMap()
                            downloadInput = chosenUrls.joinToString("\n")
                          }
                        },
                        enabled = checked.isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                      ) { Text("Review ${checked.size} playlist items") }
                    } else if (info.formats.isNotEmpty()) {
                      val selectedSel = chosenSelectors[link.cleaned]
                      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        info.formats.take(12).forEach { fmt ->
                          FilterChip(
                            selected = selectedSel == fmt.selector,
                            onClick = { chosenSelectors[link.cleaned] = fmt.selector },
                            label = { Text(fmt.summaryLine(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                          )
                        }
                      }
                    }
                  }

                  Button(
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    onClick = {
                      downloadSelectors = chosenSelectors.toMap()
                      downloadInput = link.cleaned
                    },
                    modifier = Modifier.fillMaxWidth(),
                  ) { Text("Review download") }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                      onClick = {
                        val _ =
                          runCatching {
                            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link.cleaned)).apply {
                              setPackage(context.packageName)
                            }
                            context.startActivity(intent)
                          }
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) { Text("Play Now") }
                    OutlinedButton(
                      onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Cleaned Media Link", link.cleaned))
                        AppToast.makeText(context, "Cleaned link copied", AppToast.LENGTH_SHORT).show()
                      },
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) { Text("Copy Clean") }
                  }
                }
              }
            }
          }
        }
      }
    }
  }
}
