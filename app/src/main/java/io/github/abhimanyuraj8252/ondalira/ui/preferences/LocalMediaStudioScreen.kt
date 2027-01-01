// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.domain.media.CompressionPreset
import io.github.abhimanyuraj8252.ondalira.domain.media.LocalMediaStudioEngine
import io.github.abhimanyuraj8252.ondalira.domain.media.SubtitleFormat
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

@Serializable
object LocalMediaStudioScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val backstack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme

    var activeTool by rememberSaveable { mutableIntStateOf(0) } // 0=Trim/Audio, 1=Subtitles, 2=ContactSheet, 3=SizeEstimator
    var sourceUriString by rememberSaveable { mutableStateOf("") }
    var startSecText by rememberSaveable { mutableStateOf("0") }
    var endSecText by rememberSaveable { mutableStateOf("30") }
    var audioOnly by rememberSaveable { mutableStateOf(false) }

    var subInput by rememberSaveable { mutableStateOf("1\n00:00:01,000 --> 00:00:04,500\nWelcome to Ondalira Studio") }
    var subFrom by rememberSaveable { mutableStateOf(SubtitleFormat.SRT) }
    var subTo by rememberSaveable { mutableStateOf(SubtitleFormat.VTT) }
    var subOutput by rememberSaveable { mutableStateOf("") }

    var estimateDurationMin by rememberSaveable { mutableStateOf("24") }
    var selectedPreset by rememberSaveable { mutableStateOf(CompressionPreset.BALANCED) }

    var busy by rememberSaveable { mutableStateOf(false) }
    var statusText by rememberSaveable { mutableStateOf("") }

    val pickMedia =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
          sourceUriString = uri.toString()
          statusText = "Source selected: ${uri.lastPathSegment ?: "media"}"
        }
      }

    val exportMedia =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { destUri: Uri? ->
        val src = sourceUriString.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return@rememberLauncherForActivityResult
        if (destUri == null) return@rememberLauncherForActivityResult
        val startMs = (startSecText.toLongOrNull() ?: 0L) * 1000L
        val endMs = (endSecText.toLongOrNull() ?: 0L) * 1000L
        busy = true
        statusText = "Processing lossless cut..."
        scope.launch {
          val tempOut = File(context.cacheDir, "studio_export_${System.currentTimeMillis()}.mp4")
          val result =
            withContext(Dispatchers.IO) {
              LocalMediaStudioEngine.trimOrRemux(context, src, tempOut, startMs, endMs, audioOnly).mapCatching { file ->
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                  file.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Cannot write destination")
                file.length()
              }
            }
          if (tempOut.exists()) tempOut.delete()
          busy = false
          statusText =
            result.fold(
              onSuccess = { bytes -> "Exported cleanly (${formatBytes(bytes)}). Original untouched." },
              onFailure = { err -> "Export failed: ${err.message ?: "unsupported codec"}" },
            )
        }
      }

    val exportContactSheet =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { destUri: Uri? ->
        val src = sourceUriString.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return@rememberLauncherForActivityResult
        if (destUri == null) return@rememberLauncherForActivityResult
        busy = true
        statusText = "Rendering 3x3 contact sheet..."
        scope.launch {
          val tempPng = File(context.cacheDir, "contact_${System.currentTimeMillis()}.png")
          val result =
            withContext(Dispatchers.IO) {
              LocalMediaStudioEngine.generateContactSheet(context, src, tempPng).mapCatching { file ->
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                  file.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Cannot write PNG")
                file.length()
              }
            }
          if (tempPng.exists()) tempPng.delete()
          busy = false
          statusText =
            result.fold(
              onSuccess = { bytes -> "Contact sheet saved (${formatBytes(bytes)})." },
              onFailure = { err -> "Contact sheet failed: ${err.message ?: "error"}" },
            )
        }
      }

    val exportCompressed =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { destUri: Uri? ->
        val src = sourceUriString.takeIf { it.isNotBlank() }?.let(Uri::parse) ?: return@rememberLauncherForActivityResult
        if (destUri == null) return@rememberLauncherForActivityResult
        busy = true
        statusText = "Compressing with Media3 Transformer (${selectedPreset.label})…"
        scope.launch {
          val ext = if (selectedPreset == CompressionPreset.AUDIO_ONLY) "m4a" else "mp4"
          val tempOut = File(context.cacheDir, "studio_comp_${System.currentTimeMillis()}.$ext")
          val result =
            LocalMediaStudioEngine.compressMedia(context, src, tempOut, selectedPreset).mapCatching { file ->
              withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(destUri, "wt")?.use { out ->
                  file.inputStream().use { input -> input.copyTo(out) }
                } ?: error("Cannot write destination")
                file.length()
              }
            }
          if (tempOut.exists()) tempOut.delete()
          busy = false
          statusText =
            result.fold(
              onSuccess = { bytes -> "Compressed cleanly (${formatBytes(bytes)}). Original untouched." },
              onFailure = { err -> "Compression failed: ${err.message ?: "unsupported codec"}" },
            )
        }
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_local_media_studio),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      Column(
        modifier =
          Modifier
            .fillMaxSize()
            .settingsScaffoldPadding(padding)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ToolHero(
          icon = Icons.RoundedFilled.Movie,
          title = "Local Media Studio",
          summary = "Trim clips, extract audio, convert subtitles and build contact sheets on-device.",
          category = "Media · Creator",
          accentKey = "media studio video",
          stats = listOf("Trim", "Subtitles", "Contact sheet", "Compress"),
        )
        val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = false, glass = glass),
          border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            listOf(
              "Trim" to Icons.RoundedFilled.Movie,
              "Subtitles" to Icons.RoundedFilled.Subtitles,
              "Contact" to Icons.RoundedFilled.GridView,
              "Presets" to Icons.RoundedFilled.Tune,
            ).forEachIndexed { idx, (label, icon) ->
              val selected = activeTool == idx
              Surface(
                onClick = { activeTool = idx },
                shape = RoundedCornerShape(14.dp),
                color =
                  if (selected) cs.primaryContainer.copy(alpha = 0.6f)
                  else androidx.compose.ui.graphics.Color.Transparent,
                contentColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                modifier = Modifier.weight(1f),
              ) {
                Column(
                  modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
                  horizontalAlignment = Alignment.CenterHorizontally,
                  verticalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                  Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = false,
                  )
                }
              }
            }
          }
        }

        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (statusText.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = OndaliraSurface.cardColor(elevated = true),
            border = OndaliraSurface.cardBorder(),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(statusText, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall)
          }
        }

        when (activeTool) {
          0 -> {
            StudioCard("Lossless Clip Trim, Remux & Audio Extract") {
              Text(
                "Uses hardware-backed Android MediaExtractor + MediaMuxer. Keeps source files untouched.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
              )
              OutlinedButton(shape = RoundedCornerShape(50), onClick = { pickMedia.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceUriString.isBlank()) "Pick video or audio file" else "Change source file")
              }
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppTextField(
                  value = startSecText,
                  onValueChange = { startSecText = it.filter(Char::isDigit).take(6) },
                  label = { Text("Start (sec)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
                AppTextField(
                  value = endSecText,
                  onValueChange = { endSecText = it.filter(Char::isDigit).take(6) },
                  label = { Text("End (sec, 0=full)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  singleLine = true,
                  modifier = Modifier.weight(1f),
                )
              }
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                FilterChip(
                  colors = OndaliraControls.filterColors(),
                  shape = CircleShape,
                  selected = !audioOnly,
                  onClick = { audioOnly = false },
                  label = { Text("Video + Audio MP4", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                FilterChip(
                  colors = OndaliraControls.filterColors(),
                  shape = CircleShape,
                  selected = audioOnly,
                  onClick = { audioOnly = true },
                  label = { Text("Audio Only M4A", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                )
                Spacer(modifier = Modifier.width(8.dp))
              }
              Button(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = {
                  val suffix = if (audioOnly) "m4a" else "mp4"
                  exportMedia.launch("ondalira_clip_${System.currentTimeMillis()}.$suffix")
                },
                enabled = sourceUriString.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text(if (audioOnly) "Extract Audio (.m4a)" else "Export Lossless Clip (.mp4)")
              }
            }
          }

          1 -> {
            StudioCard("Subtitle Converter (SRT / VTT / LRC / ASS)") {
              Text("From format:", style = MaterialTheme.typography.labelMedium)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                SubtitleFormat.entries.forEach { fmt ->
                  FilterChip(
                    colors = OndaliraControls.filterColors(),
                    shape = CircleShape,
                    selected = subFrom == fmt,
                    onClick = { subFrom = fmt },
                    label = { Text(fmt.extension.uppercase(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              Text("To format:", style = MaterialTheme.typography.labelMedium)
              Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                SubtitleFormat.entries.forEach { fmt ->
                  FilterChip(
                    colors = OndaliraControls.filterColors(),
                    shape = CircleShape,
                    selected = subTo == fmt,
                    onClick = { subTo = fmt },
                    label = { Text(fmt.extension.uppercase(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                  )
                }
                Spacer(modifier = Modifier.width(8.dp))
              }
              AppTextField(
                value = subInput,
                onValueChange = { subInput = it },
                label = { Text("Input subtitles", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                minLines = 4,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth(),
              )
              Button(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = {
                  subOutput = LocalMediaStudioEngine.convertSubtitles(subInput, subFrom, subTo)
                  statusText = if (subOutput.isBlank()) "No valid cues parsed." else "Converted cleanly to ${subTo.extension.uppercase()}."
                },
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Convert Subtitles", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
              if (subOutput.isNotBlank()) {
                AppTextField(
                  value = subOutput,
                  onValueChange = {},
                  readOnly = true,
                  label = { Text("Converted ${subTo.extension.uppercase()} output", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  minLines = 4,
                  maxLines = 8,
                  modifier = Modifier.fillMaxWidth(),
                )
              }
            }
          }

          2 -> {
            StudioCard("3x3 Video Contact Sheet Generator") {
              Text(
                "Samples 9 evenly spaced frames with timestamps into a shareable PNG grid.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
              )
              OutlinedButton(shape = RoundedCornerShape(50), onClick = { pickMedia.launch(arrayOf("video/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceUriString.isBlank()) "Pick video file" else "Change video file")
              }
              Button(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = { exportContactSheet.launch("ondalira_sheet_${System.currentTimeMillis()}.png") },
                enabled = sourceUriString.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Generate & Save PNG", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
          }

          else -> {
            StudioCard("Compression & Size Estimator") {
              AppTextField(
                value = estimateDurationMin,
                onValueChange = { estimateDurationMin = it.filter(Char::isDigit).take(4) },
                label = { Text("Video duration (minutes)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
              )
              CompressionPreset.entries.forEach { preset ->
                val isSelected = selectedPreset == preset
                val cardShape = RoundedCornerShape(14.dp)
                Surface(
                  modifier =
                    Modifier
                      .fillMaxWidth()
                      .clip(cardShape)
                      .clickable { selectedPreset = preset },
                  shape = cardShape,
                  color = if (isSelected) cs.primaryContainer.copy(alpha = 0.5f) else cs.surfaceContainerHigh,
                  border =
                    BorderStroke(
                      if (isSelected) 1.dp else 0.75.dp,
                      if (isSelected) cs.primary.copy(alpha = 0.55f) else cs.outlineVariant.copy(alpha = 0.25f),
                    ),
                ) {
                  Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                  ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        preset.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isSelected) cs.onPrimaryContainer else cs.onSurface,
                      )
                      Text(
                        preset.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isSelected) cs.onPrimaryContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant,
                      )
                    }
                    if (isSelected) {
                      Icon(Icons.RoundedFilled.Check, contentDescription = null, modifier = Modifier.size(18.dp), tint = cs.primary)
                    }
                  }
                }
              }
              val mins = estimateDurationMin.toLongOrNull() ?: 0L
              val estimated = LocalMediaStudioEngine.estimateOutputBytes(mins * 60_000L, selectedPreset)
              Text(
                "Estimated output size: ${formatBytes(estimated)}",
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = cs.primary,
                fontWeight = FontWeight.Bold,
              )
              OutlinedButton(shape = RoundedCornerShape(50), onClick = { pickMedia.launch(arrayOf("video/*", "audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (sourceUriString.isBlank()) "Pick source video to compress" else "Change source video")
              }
              Button(
                shape = RoundedCornerShape(50),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                onClick = {
                  val ext = if (selectedPreset == CompressionPreset.AUDIO_ONLY) "m4a" else "mp4"
                  exportCompressed.launch("ondalira_${selectedPreset.name.lowercase()}_${System.currentTimeMillis()}.$ext")
                },
                enabled = sourceUriString.isNotBlank() && !busy,
                modifier = Modifier.fillMaxWidth(),
              ) {
                Text("Compress & Export (${selectedPreset.label})", maxLines = 2, overflow = TextOverflow.Ellipsis)
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun StudioCard(
  title: String,
  content: @Composable () -> Unit,
) {
  // Each studio sub-tool carries its own emblem so Trim / Subtitles / Contact / Compress
  // read as four distinct tools, not one generic form.
  val (icon, subtitle) =
    when {
      title.startsWith("Lossless") ->
        Icons.RoundedFilled.Movie to "Pick a clip, set start/end, export video or audio only."
      title.startsWith("Subtitle") ->
        Icons.RoundedFilled.Subtitles to "Convert between SRT, VTT, LRC and ASS cue formats."
      title.startsWith("3x3") ->
        Icons.RoundedFilled.GridView to "Export a 3x3 PNG frame grid from any video."
      else ->
        Icons.RoundedFilled.Tune to "Estimate output size and compress with a preset."
    }
  ToolSectionCard(title = title, subtitle = subtitle, icon = icon, accentKey = "studio $title") {
    content()
  }
}
