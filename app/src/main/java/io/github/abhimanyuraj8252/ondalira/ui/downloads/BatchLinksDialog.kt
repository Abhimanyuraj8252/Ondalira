// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator.Format
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.domain.download.DownloadLinkList
import io.github.abhimanyuraj8252.ondalira.domain.download.LinkDownloadCoordinator
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.net.URI

@Composable
internal fun BatchLinksDialog(
  singleVideo: Boolean,
  onDismiss: () -> Unit,
  onQueued: (Int) -> Unit,
  initialInput: String = "",
  initialFormat: Format = Format.AUTO,
  initialCustomSelectors: Map<String, String> = emptyMap(),
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val coordinator = koinInject<LinkDownloadCoordinator>()
  val ytdlPrefs = koinInject<io.github.abhimanyuraj8252.ondalira.preferences.YtdlPreferences>()
  var videoTitle by remember { mutableStateOf("") }
  var input by remember { mutableStateOf(initialInput) }
  var formats by remember { mutableStateOf(emptyMap<String, Format>()) }
  var customSelectors by remember { mutableStateOf(initialCustomSelectors) }
  var probedInfo by remember { mutableStateOf<Map<String, io.github.abhimanyuraj8252.ondalira.domain.download.ResolvedMediaInfo>>(emptyMap()) }
  var probingUrl by remember { mutableStateOf<String?>(null) }
  var showPreview by remember { mutableStateOf(false) }
  var excluded by remember { mutableStateOf(emptySet<String>()) }
  var loading by remember { mutableStateOf(false) }
  var fileError by remember { mutableStateOf(false) }
  var review by remember(input) { mutableStateOf<Pair<DownloadLinkList.Draft, Map<String, LinkDownloadCoordinator.Route>>?>(null) }
  var enqueueError by remember { mutableStateOf(false) }
  LaunchedEffect(input) {
    val source = input
    if (source.isNotBlank()) kotlinx.coroutines.delay(150)
    review = withContext(Dispatchers.Default) {
      val parsed = DownloadLinkList.parse(source)
      parsed to parsed.links.associateWith { coordinator.routeFor(it) }.filterValues { it != LinkDownloadCoordinator.Route.UNSUPPORTED }
    }
  }
  val draft = review?.first ?: DownloadLinkList.Draft(emptyList(), emptyList(), 0, false)
  val routes = review?.second.orEmpty()
  val supported = routes.keys.toList()
  val selected = supported.filterNot { it in excluded }

  val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) {
      loading = true
      scope.launch {
        try {
          input = withContext(Dispatchers.IO) {
            val maximum = DownloadLinkList.MAX_BYTES
            checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
              // Read the limit plus one byte to reject oversized documents without trusting provider metadata.
              val bytes = ByteArray(maximum + 1)
              var total = 0
              while (total < bytes.size) {
                val read = stream.read(bytes, total, bytes.size - total)
                if (read < 0) break
                check(read > 0)
                total += read
              }
              require(total <= maximum)
              bytes.decodeToString(0, total, throwOnInvalidSequence = true)
            }
          }
          fileError = false
          excluded = emptySet()
        } catch (cancelled: CancellationException) {
          throw cancelled
        } catch (_: Exception) {
          fileError = true
        } finally {
          loading = false
        }
      }
    }
  }

  AppAlertDialog(
    onDismissRequest = { if (!loading) onDismiss() },
    title = { Text(if (singleVideo) "Download video" else stringResource(R.string.ond_batch_title)) },
    text = {
      Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
        if (loading || review == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        if (enqueueError) Text(if (singleVideo) "Could not submit this video. Check the link and try again." else "Some transfers could not start. Only failed submissions are selected.", color = MaterialTheme.colorScheme.error)
        if (singleVideo) {
          Text("Paste a video URL you have permission to download.", style = MaterialTheme.typography.bodyMedium)
          AppTextField(value = input, enabled = !loading, maxLines = 3,
            onValueChange = { input = it; enqueueError = false },
            label = { Text("Video URL") })
          AppTextField(value = videoTitle, enabled = !loading, maxLines = 1,
            onValueChange = { videoTitle = it.replace("\n", " ").take(128) },
            label = { Text("Display title (optional)") })
          if (input.isNotBlank() && review != null) {
            val link = supported.singleOrNull()
            if (link == null || draft.invalidLines.isNotEmpty() || draft.duplicates > 0 || draft.tooMany) {
              Text("Enter one supported HTTP or HTTPS link.", color = MaterialTheme.colorScheme.error)
            } else {
              val engine = if (routes[link] == LinkDownloadCoordinator.Route.DIRECT) "Direct file" else "Video extractor"
              Text("$engine · ${URI(link).host}", color = MaterialTheme.colorScheme.primary)
              if (routes[link] == LinkDownloadCoordinator.Route.YTDLP) {
                val info = probedInfo[link]
                val chosenSelector = customSelectors[link]
                AppDialogTextButton(
                  enabled = !loading && probingUrl == null,
                  onClick = {
                    probingUrl = link
                    scope.launch {
                      val res = withContext(Dispatchers.IO) {
                        io.github.abhimanyuraj8252.ondalira.ui.player.ytdlp.YtdlpManager.probeMedia(context, link, ytdlPrefs)
                      }
                      probingUrl = null
                      res.onSuccess { probedInfo = probedInfo + (link to it) }
                    }
                  },
                ) { Text(if (probingUrl == link) "Probing streams…" else if (info == null) "Probe provider formats" else "Re-probe (${info.formats.size} tracks)") }
                if (info != null && info.formats.isNotEmpty()) {
                  var open by remember { mutableStateOf(false) }
                  val selectedLabel = info.formats.firstOrNull { it.selector == chosenSelector }?.summaryLine() ?: "Preset · ${(formats[link] ?: initialFormat).label}"
                  androidx.compose.foundation.layout.Box {
                    AppDialogTextButton(enabled = !loading, onClick = { open = true }) { Text("Stream · $selectedLabel ▾") }
                    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                      info.formats.forEach { fmt ->
                        androidx.compose.material3.DropdownMenuItem(
                          text = { Text(fmt.summaryLine()) },
                          onClick = { customSelectors = customSelectors + (link to fmt.selector); open = false },
                        )
                      }
                    }
                  }
                } else {
                  TransferFormat(formats[link] ?: initialFormat, !loading) {
                    formats = formats + (link to it)
                    customSelectors = customSelectors - link
                  }
                }
              }
            }
          }
        } else if (showPreview) {
          Text(stringResource(R.string.ond_batch_review_count, selected.size, supported.size))
          Row {
            AppDialogTextButton(enabled = !loading, onClick = { excluded = emptySet() }) { Text("Select all") }
            AppDialogTextButton(enabled = !loading, onClick = { excluded = supported.toSet() }) { Text("Clear") }
          }
          supported.forEachIndexed { index, link ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(
                enabled = !loading,
                checked = link !in excluded,
                onCheckedChange = { checked -> excluded = if (checked) excluded - link else excluded + link },
              )
              // Omit query strings, fragments and paths that may contain access tokens.
              Column {
                Text(stringResource(R.string.ond_batch_link, index + 1, URI(link).host))
                Text(if (routes[link] == LinkDownloadCoordinator.Route.DIRECT) "Direct" else "yt-dlp",
                  style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                if (routes[link] == LinkDownloadCoordinator.Route.YTDLP) {
                  TransferFormat(formats[link] ?: initialFormat, !loading && link !in excluded) {
                    formats = formats + (link to it)
                  }
                }
              }
            }
          }
        } else {
          Text("Up to 100 links · 64 KiB UTF-8", style = MaterialTheme.typography.bodySmall)
          AppTextField(
            value = input,
            onValueChange = { if (it.length <= DownloadLinkList.MAX_BYTES) { input = it; enqueueError = false } },
            label = { Text(stringResource(R.string.ond_batch_paste)) },
            maxLines = 6,
            enabled = !loading,
          )
          AppDialogTextButton(enabled = !loading, onClick = { picker.launch(arrayOf("text/plain", "*/*")) }) {
            Text(stringResource(R.string.ond_batch_import))
          }
          if (fileError) Text(stringResource(R.string.ond_batch_file_error))
          if (draft.tooMany) Text(stringResource(R.string.ond_batch_limit, DownloadLinkList.MAX_LINKS))
          if (draft.invalidLines.isNotEmpty()) {
            Text(stringResource(R.string.ond_batch_invalid, draft.invalidLines.take(12).joinToString(", "), draft.invalidLines.size))
          }
          if (draft.duplicates > 0) Text(stringResource(R.string.ond_batch_duplicates, draft.duplicates))
          if (supported.size < draft.links.size) {
            Text(stringResource(R.string.ond_batch_unsupported, draft.links.size - supported.size))
          }
        }
      }
    },
    confirmButton = {
      AppDialogTextButton(
        enabled = !loading && selected.isNotEmpty() && !draft.tooMany &&
          (!singleVideo || (selected.size == 1 && draft.invalidLines.isEmpty() && draft.duplicates == 0)) ,
        onClick = {
          if (loading) return@AppDialogTextButton
          if (!singleVideo && !showPreview) {
            showPreview = true
          } else {
            loading = true
            scope.launch {
              try {
                val failed = withContext(Dispatchers.IO) {
                  selected.filter { url ->
                    try {
                      coordinator.enqueue(
                        url = url,
                        title = videoTitle.trim().takeIf { singleVideo && it.isNotEmpty() },
                        format = formats[url] ?: initialFormat,
                        customFormatSelector = customSelectors[url],
                      ) == LinkDownloadCoordinator.Route.UNSUPPORTED
                    }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { true }
                  }
                }
                val submitted = selected.size - failed.size
                if (submitted > 0) onQueued(submitted)
                if (failed.isEmpty()) onDismiss() else {
                  excluded = supported.toSet() - failed.toSet()
                  enqueueError = true
                }
              } finally { loading = false }
            }
          }
        },
      ) { Text(if (singleVideo) "Download" else stringResource(if (showPreview) R.string.ond_batch_queue else R.string.ond_batch_review)) }
    },
    dismissButton = {
      AppDialogTextButton(enabled = !loading, onClick = { if (showPreview) showPreview = false else onDismiss() }) {
        Text(stringResource(if (showPreview) R.string.ond_batch_edit else R.string.generic_cancel))
      }
    },
  )
}

@Composable
private fun TransferFormat(value: Format, enabled: Boolean, select: (Format) -> Unit) {
  var open by remember { mutableStateOf(false) }
  androidx.compose.foundation.layout.Box {
    AppDialogTextButton(enabled = enabled, onClick = { open = true }) { Text("Format · " + value.label + " ▾") }
    androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
      Format.entries.forEach { format ->
        androidx.compose.material3.DropdownMenuItem(
          text = { Text(format.label) },
          onClick = { select(format); open = false },
        )
      }
    }
  }
  if (value != Format.AUTO) Text("Requires a matching stream from the provider.", style = MaterialTheme.typography.bodySmall)
}
