// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.downloads

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.domain.download.DownloadLinkList
import app.gyrolet.mpvrx.domain.download.LinkDownloadCoordinator
import app.gyrolet.mpvrx.presentation.components.AppAlertDialog
import app.gyrolet.mpvrx.presentation.components.AppDialogTextButton
import app.gyrolet.mpvrx.presentation.components.AppTextField
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import java.net.URI

@Composable
internal fun BatchLinksDialog(onDismiss: () -> Unit, onQueued: (Int) -> Unit) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val coordinator = koinInject<LinkDownloadCoordinator>()
  var input by remember { mutableStateOf("") }
  var showPreview by remember { mutableStateOf(false) }
  var excluded by remember { mutableStateOf(emptySet<String>()) }
  var loading by remember { mutableStateOf(false) }
  var fileError by remember { mutableStateOf(false) }
  val draft = remember(input) { DownloadLinkList.parse(input) }
  val supported = remember(draft) {
    draft.links.filter { coordinator.routeFor(it) != LinkDownloadCoordinator.Route.UNSUPPORTED }
  }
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
    onDismissRequest = onDismiss,
    title = { Text(stringResource(R.string.ond_batch_title)) },
    text = {
      Column(Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())) {
        if (showPreview) {
          Text(stringResource(R.string.ond_batch_review_count, selected.size, supported.size))
          supported.forEachIndexed { index, link ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Checkbox(
                checked = link !in excluded,
                onCheckedChange = { checked -> excluded = if (checked) excluded - link else excluded + link },
              )
              // Omit query strings, fragments and paths that may contain access tokens.
              Text(stringResource(R.string.ond_batch_link, index + 1, URI(link).host))
            }
          }
        } else {
          AppTextField(
            value = input,
            onValueChange = { if (it.length <= DownloadLinkList.MAX_BYTES) input = it },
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
        enabled = !loading && selected.isNotEmpty() && !draft.tooMany,
        onClick = {
          if (!showPreview) {
            showPreview = true
          } else {
            // The coordinator chooses the existing direct-transfer or extractor queue.
            val count = selected.count { coordinator.enqueue(it, null) != LinkDownloadCoordinator.Route.UNSUPPORTED }
            onQueued(count)
            onDismiss()
          }
        },
      ) { Text(stringResource(if (showPreview) R.string.ond_batch_queue else R.string.ond_batch_review)) }
    },
    dismissButton = {
      AppDialogTextButton(onClick = { if (showPreview) showPreview = false else onDismiss() }) {
        Text(stringResource(if (showPreview) R.string.ond_batch_edit else R.string.generic_cancel))
      }
    },
  )
}
