// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.domain.download.LinkDownloadCoordinator.Format
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import kotlinx.serialization.Serializable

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
    var downloadInput by remember { mutableStateOf("") }

    var batchInput by remember { mutableStateOf("") }
    var selectedPresetId by remember { mutableStateOf("best_video") }
    val analyzed = remember(batchInput) { MediaLinkUtils.analyzeBatch(batchInput) }
    val format = when (selectedPresetId) {
      "data_saver" -> Format.MOBILE
      "audio_only" -> Format.AUDIO
      "compat_mp4" -> Format.MP4
      else -> Format.AUTO
    }
    if (downloadInput.isNotEmpty()) {
      app.gyrolet.mpvrx.ui.downloads.BatchLinksDialog(
        singleVideo = !downloadInput.contains('\n'),
        initialInput = downloadInput,
        initialFormat = format,
        onDismiss = { downloadInput = "" },
        onQueued = { count -> AppToast.makeText(context, "Queued $count downloads", AppToast.LENGTH_SHORT).show() },
      )
    }

    Scaffold(
      topBar = {
        SettingsTopAppBar(
          title = "Safe Link Analyzer",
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
          Surface(
            shape = RoundedCornerShape(22.dp),
            color = cs.surfaceContainer,
            border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.42f)),
            modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
          ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
              Text("BATCH / SINGLE LINK INSPECTOR", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
              AppTextField(
                value = batchInput,
                onValueChange = { batchInput = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Paste one or more https:// links (one per line)") },
                maxLines = 5,
              )
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf("best_video" to "Best", "data_saver" to "480p", "audio_only" to "Audio", "compat_mp4" to "MP4").forEach { (id, label) ->
                  FilterChip(
                    selected = selectedPresetId == id,
                    onClick = {
                      selectedPresetId = id
                    },
                    label = { Text(label, maxLines = 1, softWrap = false) },
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text("Extractor preference · " + format.label + ". Direct links keep the original file.",
                style = MaterialTheme.typography.bodySmall)
              val valid = analyzed.filter { it.valid }.map { it.cleaned }.distinct()
              if (valid.size > 1) {
                Button(onClick = { downloadInput = valid.joinToString("\n") }, modifier = Modifier.fillMaxWidth()) {
                  Text("Review ${valid.size} downloads")
                }
              }
            }
          }
        }

        if (analyzed.isNotEmpty()) {
          item { PreferenceSectionHeader(title = "Validated Links (${analyzed.size})", topPadding = 0.dp) }
          items(analyzed, key = { it.original }) { link ->
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = cs.surfaceContainer,
              border = BorderStroke(0.95.dp, (if (link.valid) cs.primary else cs.error).copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin),
            ) {
              Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(link.kind, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = if (link.valid) cs.primary else cs.error)
                Text(link.cleaned, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                if (link.valid) {
                  Button(onClick = { downloadInput = link.cleaned }, modifier = Modifier.fillMaxWidth()) {
                    Text("Review download")
                  }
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
                    ) { Text("Play Now") }
                    OutlinedButton(
                      onClick = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Cleaned Media Link", link.cleaned))
                        AppToast.makeText(context, "Cleaned link copied", AppToast.LENGTH_SHORT).show()
                      },
                      shape = RoundedCornerShape(50),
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
