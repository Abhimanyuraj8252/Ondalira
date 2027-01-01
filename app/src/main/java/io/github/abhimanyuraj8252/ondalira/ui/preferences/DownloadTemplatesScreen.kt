// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.preferences.YtdlPreferences
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.player.ytdlp.YtdlPlaylistMode
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
data class DownloadTemplate(
  val id: String,
  val name: String,
  val description: String,
  val rawOptions: String,
  val writeSubs: Boolean = true,
  val writeAutoSubs: Boolean = false,
  val sponsorBlockRemove: String = "",
  val playlistMode: String = YtdlPlaylistMode.DEFAULT.name,
  val builtIn: Boolean = false,
)

internal object DownloadTemplatePresets {
  val defaults: List<DownloadTemplate> =
    listOf(
      DownloadTemplate(
        id = "best_video",
        name = "Best Quality + Subs",
        description = "Highest video+audio stream with embedded subtitles and SponsorBlock cut.",
        rawOptions = "format-sort=res,fps,vcodec:av01:vp9,embed-subs=yes,embed-chapters=yes",
        writeSubs = true,
        writeAutoSubs = false,
        sponsorBlockRemove = "sponsor",
        playlistMode = YtdlPlaylistMode.SINGLE_VIDEO.name,
        builtIn = true,
      ),
      DownloadTemplate(
        id = "data_saver",
        name = "Data Saver (480p)",
        description = "Caps resolution to 480p for fast mobile downloads and small file sizes.",
        rawOptions = "format-sort=res:480,vcodec:h264",
        writeSubs = true,
        writeAutoSubs = false,
        sponsorBlockRemove = "",
        playlistMode = YtdlPlaylistMode.SINGLE_VIDEO.name,
        builtIn = true,
      ),
      DownloadTemplate(
        id = "audio_only",
        name = "Audio Only (M4A/Opus)",
        description = "Best audio track with cover metadata for offline music & lectures.",
        rawOptions = "extract-audio=yes,audio-format=m4a,embed-thumbnail=yes",
        writeSubs = false,
        writeAutoSubs = false,
        sponsorBlockRemove = "sponsor,music_offtopic",
        playlistMode = YtdlPlaylistMode.SINGLE_VIDEO.name,
        builtIn = true,
      ),
      DownloadTemplate(
        id = "compat_mp4",
        name = "Compatible MP4 (H.264)",
        description = "Plays cleanly on older phones, TVs and car head units (H.264 + AAC).",
        rawOptions = "format-sort=ext:mp4:m4a,vcodec:h264,acodec:aac",
        writeSubs = true,
        writeAutoSubs = false,
        sponsorBlockRemove = "",
        playlistMode = YtdlPlaylistMode.SINGLE_VIDEO.name,
        builtIn = true,
      ),
      DownloadTemplate(
        id = "playlist_archive",
        name = "Playlist / Course Archive",
        description = "Downloads full playlist with auto-captions & chapter markers.",
        rawOptions = "embed-subs=yes,embed-chapters=yes,write-info-json=yes",
        writeSubs = true,
        writeAutoSubs = true,
        sponsorBlockRemove = "",
        playlistMode = YtdlPlaylistMode.WHOLE_PLAYLIST.name,
        builtIn = true,
      ),
    )

  val safeNamingTokens = listOf("%(title)s", "%(uploader)s", "%(resolution)s", "%(upload_date)s", "%(id)s")

  fun sanitizeRawOptions(input: String): String =
    input
      .replace(Regex("[\\r\\n;`$|&]"), "")
      .trim()
}

@Serializable
object DownloadTemplatesScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val ytdl = koinInject<YtdlPreferences>()
    val json = koinInject<Json>()
    val prefs = remember { context.getSharedPreferences("ondalira_download_templates", Context.MODE_PRIVATE) }

    var customTemplates by remember {
      mutableStateOf(
        runCatching {
          val raw = prefs.getString("custom_templates_json", "[]") ?: "[]"
          json.decodeFromString(ListSerializer(DownloadTemplate.serializer()), raw)
        }.getOrDefault(emptyList()),
      )
    }
    var namingRule by remember { mutableStateOf(prefs.getString("naming_rule", "%(title)s [%(resolution)s]") ?: "%(title)s [%(resolution)s]") }
    var editorOpen by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf("") }
    var editDesc by remember { mutableStateOf("") }
    var editRaw by remember { mutableStateOf("") }
    var subscriptions by remember { mutableStateOf(DownloadSubscriptionStore.load(context)) }
    var subSchedule by remember { mutableStateOf(DownloadSubscriptionStore.getSchedule(context)) }
    var subWifiOnly by remember { mutableStateOf(DownloadSubscriptionStore.isWifiOnly(context)) }
    var subUrl by remember { mutableStateOf("") }
    var subLabel by remember { mutableStateOf("") }
    var subPreset by remember { mutableStateOf("best_video") }
    var subEnqueueFirst by remember { mutableStateOf(false) }
    var pollingSubs by remember { mutableStateOf(false) }
    val subScope = androidx.compose.runtime.rememberCoroutineScope()

    fun saveCustom(list: List<DownloadTemplate>) {
      customTemplates = list
      prefs.edit().putString("custom_templates_json", json.encodeToString(ListSerializer(DownloadTemplate.serializer()), list)).apply()
    }

    fun applyTemplate(t: DownloadTemplate) {
      val safeRaw = DownloadTemplatePresets.sanitizeRawOptions(t.rawOptions)
      ytdl.writeSubs.set(t.writeSubs)
      ytdl.writeAutoSubs.set(t.writeAutoSubs)
      ytdl.sponsorBlockRemove.set(t.sponsorBlockRemove)
      runCatching { YtdlPlaylistMode.valueOf(t.playlistMode) }.getOrNull()?.let { ytdl.playlistMode.set(it) }
      ytdl.customRawOptions.set(safeRaw)
      AppToast.makeText(context, "Applied '${t.name}' template", AppToast.LENGTH_SHORT).show()
    }

    val allTemplates = remember(customTemplates) { DownloadTemplatePresets.defaults + customTemplates }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_download_templates),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Download,
              title = "Download Templates",
              summary = "Seal-style presets and naming rules so every download lands clean and consistent.",
              category = "Downloads",
              accentKey = "download templates",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
              stats = listOf("${customTemplates.size} custom", "${subscriptions.size} subscriptions"),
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
                Text("SAFE NAMING TEMPLATE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                AppTextField(
                  value = namingRule,
                  onValueChange = {
                    val clean = it.replace(Regex("[\\\\:*?\"<>|]"), "").take(120)
                    namingRule = clean
                    prefs.edit().putString("naming_rule", clean).apply()
                  },
                  modifier = Modifier.fillMaxWidth(),
                  singleLine = true,
                )
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  DownloadTemplatePresets.safeNamingTokens.take(3).forEach { token ->
                    FilterChip(
                      colors = OndaliraControls.filterColors(),
                      shape = CircleShape,
                      selected = false,
                      onClick = {
                        namingRule = "$namingRule $token".trim().take(120)
                        prefs.edit().putString("naming_rule", namingRule).apply()
                      },
                      label = { Text(token, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                  }
                  Spacer(modifier = Modifier.width(8.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                  Button(
                    onClick = {
                      editName = ""
                      editDesc = ""
                      editRaw = ytdl.customRawOptions.get()
                      editorOpen = true
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) {
                    Icon(Icons.RoundedFilled.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("New Template", maxLines = 2, overflow = TextOverflow.Ellipsis)
                  }
                  OutlinedButton(
                    onClick = {
                      val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                      cm.setPrimaryClip(ClipData.newPlainText("Ondalira yt-dlp options", ytdl.customRawOptions.get()))
                      AppToast.makeText(context, "Active options copied", AppToast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text("Copy Active") }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Scheduled Subscriptions (HTTPS)") }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 6.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  SubscriptionSchedule.entries.forEach { sched ->
                    FilterChip(
                      colors = OndaliraControls.filterColors(),
                      shape = CircleShape,
                      selected = subSchedule == sched,
                      onClick = {
                        subSchedule = sched
                        DownloadSubscriptionStore.applySchedule(context, sched, subWifiOnly)
                      },
                      label = { Text(sched.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text("Wi-Fi / unmetered only", style = MaterialTheme.typography.bodySmall)
                  io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(
                    checked = subWifiOnly,
                    onCheckedChange = {
                      subWifiOnly = it
                      DownloadSubscriptionStore.applySchedule(context, subSchedule, it)
                    },
                  )
                }
                AppTextField(
                  value = subLabel,
                  onValueChange = { subLabel = it.take(60) },
                  label = { Text("Source label", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                AppTextField(
                  value = subUrl,
                  onValueChange = { subUrl = it.trim().take(256) },
                  label = { Text("HTTPS feed / channel URL", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  singleLine = true,
                  modifier = Modifier.fillMaxWidth(),
                )
                Row(
                  modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                  horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                  listOf("best_video" to "Best", "data_saver" to "480p", "audio_only" to "Audio", "compat_mp4" to "MP4").forEach { (id, label) ->
                    FilterChip(
                      colors = OndaliraControls.filterColors(),
                      shape = CircleShape,
                      selected = subPreset == id,
                      onClick = { subPreset = id },
                      label = { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    )
                  }
                  Spacer(Modifier.width(8.dp))
                }
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                  Text("Queue existing items on first poll", style = MaterialTheme.typography.bodySmall)
                  io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch(
                    checked = subEnqueueFirst,
                    onCheckedChange = { subEnqueueFirst = it },
                  )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  Button(
                    onClick = {
                      val safeUrl = DownloadSubscriptionStore.validateUrl(subUrl)
                      if (safeUrl == null) {
                        AppToast.makeText(context, "Enter a clean https:// URL without credentials", AppToast.LENGTH_SHORT).show()
                        return@Button
                      }
                      val next =
                        subscriptions +
                          DownloadSubscription(
                            id = "sub_${System.currentTimeMillis()}",
                            url = safeUrl,
                            label = subLabel.trim().ifBlank { safeUrl.substringAfter("://").substringBefore('/') },
                            formatPresetId = subPreset,
                            wifiOnly = subWifiOnly,
                            enqueueOnFirstPoll = subEnqueueFirst,
                          )
                      subscriptions = next
                      DownloadSubscriptionStore.save(context, next)
                      subUrl = ""
                      subLabel = ""
                    },
                    enabled = subUrl.isNotBlank(),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text("Add Source") }
                  OutlinedButton(
                    onClick = {
                      if (pollingSubs) return@OutlinedButton
                      pollingSubs = true
                      subScope.launch {
                        val res = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                          runCatching { DownloadSubscriptionStore.pollAllNow(context) }
                        }
                        pollingSubs = false
                        res.onSuccess { (updated, queued) ->
                          subscriptions = updated
                          AppToast.makeText(context, "Polled ${updated.size} source(s) · $queued new queued", AppToast.LENGTH_SHORT).show()
                        }.onFailure { err ->
                          AppToast.makeText(context, "Poll failed: ${err.message}", AppToast.LENGTH_LONG).show()
                        }
                      }
                    },
                    enabled = subscriptions.isNotEmpty() && !pollingSubs,
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text(if (pollingSubs) "Polling…" else "Poll Now") }
                }
                OutlinedButton(
                  onClick = {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Ondalira subscriptions", DownloadSubscriptionStore.exportCredentialFreeJson(subscriptions)))
                    AppToast.makeText(context, "Copied credential-free JSON", AppToast.LENGTH_SHORT).show()
                  },
                  enabled = subscriptions.isNotEmpty(),
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Export Credential-Free JSON") }
                subscriptions.forEach { sub ->
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = OndaliraSurface.cardColor(elevated = true),
                    border = OndaliraSurface.cardBorder(),
                    modifier = Modifier.fillMaxWidth(),
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                      verticalAlignment = Alignment.CenterVertically,
                    ) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(sub.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text("${sub.formatPresetId} · ${sub.lastStatus}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                      }
                      IconButton(onClick = {
                        val next = subscriptions.filterNot { it.id == sub.id }
                        subscriptions = next
                        DownloadSubscriptionStore.save(context, next)
                      }) { Icon(Icons.RoundedFilled.Delete, "Remove subscription", Modifier.size(18.dp)) }
                    }
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Presets & Saved Templates", position = PreferenceSectionPosition.First) }

          items(allTemplates, key = { it.id }) { tpl ->
            val shape = RoundedCornerShape(18.dp)
            Surface(
              shape = shape,
              color = OndaliraSurface.cardColor(),
              border = OndaliraSurface.cardBorder(),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 4.dp),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                  Column(modifier = Modifier.weight(1f)) {
                    Text(tpl.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(tpl.description, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                  }
                  if (!tpl.builtIn) {
                    IconButton(onClick = { saveCustom(customTemplates.filterNot { it.id == tpl.id }) }) {
                      Icon(Icons.RoundedFilled.Delete, "Delete template")
                    }
                  }
                }
                Text(
                  tpl.rawOptions.ifBlank { "(default options)" },
                  style = MaterialTheme.typography.labelSmall,
                  fontFamily = FontFamily.Monospace,
                  color = cs.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  Button(onClick = { applyTemplate(tpl) }, shape = RoundedCornerShape(50)) { Text("Apply") }
                  OutlinedButton(
                    onClick = {
                      val clone = tpl.copy(id = "custom_${System.currentTimeMillis()}", name = "${tpl.name} Copy", builtIn = false)
                      saveCustom(customTemplates + clone)
                      AppToast.makeText(context, "Template cloned", AppToast.LENGTH_SHORT).show()
                    },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  ) { Text("Clone") }
                }
              }
            }
          }
        }
      }
    }

    if (editorOpen) {
      AppAlertDialog(
        scrollableBody = true,
        onDismissRequest = { editorOpen = false },
        title = { Text("Create yt-dlp Template") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AppTextField(editName, { editName = it.take(48) }, label = { Text("Name", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) }, singleLine = true)
            AppTextField(editDesc, { editDesc = it.take(120) }, label = { Text("Description", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) }, singleLine = true)
            AppTextField(
              editRaw,
              { editRaw = it.take(400) },
              label = { Text("Safe options (key=value,...)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
              maxLines = 4,
            )
            Text("Shell characters (` ; $ | &) are stripped automatically for safety.", style = MaterialTheme.typography.labelSmall)
          }
        },
        confirmButton = {
          AppDialogTextButton(
            enabled = editName.isNotBlank(),
            onClick = {
              val item =
                DownloadTemplate(
                  id = "custom_${System.currentTimeMillis()}",
                  name = editName.trim(),
                  description = editDesc.trim().ifBlank { "Custom user template" },
                  rawOptions = DownloadTemplatePresets.sanitizeRawOptions(editRaw),
                  builtIn = false,
                )
              saveCustom(customTemplates + item)
              editorOpen = false
            },
          ) { Text("Save") }
        },
        dismissButton = { AppDialogTextButton(onClick = { editorOpen = false }) { Text("Cancel") } },
      )
    }
  }
}
