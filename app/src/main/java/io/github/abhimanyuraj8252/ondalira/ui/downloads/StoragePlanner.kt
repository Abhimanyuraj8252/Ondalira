// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.downloads

import android.os.StatFs
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.domain.download.*
import io.github.abhimanyuraj8252.ondalira.preferences.DownloadPreferences
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class PlannerFile(val key: String, val name: String, val bytes: Long)
private data class FolderSnapshot(val free: Long, val files: List<PlannerFile>, val used: Long)

@Composable
internal fun StoragePlanner(
  manager: AppDownloadManager,
  extractor: YtdlpDownloadEngine,
  preferences: DownloadPreferences,
  dismiss: () -> Unit,
) {
  val context = LocalContext.current
  val prefs = remember { context.getSharedPreferences("ondalira_planner", 0) }
  var pins by remember { mutableStateOf(prefs.getStringSet("pins", emptySet()).orEmpty().toSet()) }
  var budget by rememberSaveable { mutableStateOf(preferences.storageBudgetMb.get().toString()) }
  var request by rememberSaveable { mutableStateOf("") }
  var estimates by rememberSaveable { mutableStateOf(intArrayOf()) }
  var refresh by remember { mutableIntStateOf(0) }
  var error by remember { mutableStateOf(false) }
  var snapshot by remember { mutableStateOf<FolderSnapshot?>(null) }
  LaunchedEffect(refresh) {
    error = false
    snapshot = null
    try {
      snapshot = withContext(Dispatchers.IO) {
        val root = manager.locations.root().canonicalFile
        val paths = manager.downloads.value.filter { it.isCompleted }.map { it.file } +
          extractor.jobs.value.filter { it.state == YtdlpDownloadEngine.JobState.SUCCESS }.mapNotNull { it.outputFile?.let(::File) }
        val digest = MessageDigest.getInstance("SHA-256")
        val files = paths.mapNotNull { path ->
          ensureActive()
          val file = try { path.canonicalFile } catch (_: java.io.IOException) { return@mapNotNull null }
          if (!file.path.startsWith(root.path.trimEnd('/') + "/") || !file.isFile) return@mapNotNull null
          val key = android.util.Base64.encodeToString(digest.digest(file.path.encodeToByteArray()), android.util.Base64.NO_WRAP)
          PlannerFile(key, file.name, file.length())
        }.distinctBy { it.key }.sortedByDescending { it.bytes }
        FolderSnapshot(StatFs(root.path).availableBytes, files, files.sumOf { it.bytes })
      }
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
      throw cancelled
    } catch (_: Exception) {
      error = true
    }
  }
  val limit = budget.toIntOrNull()?.takeIf { it in 1..9999999 }
  val pending = request.toIntOrNull() ?: 0
  val sizes = (estimates.toList() + listOfNotNull(pending.takeIf { it > 0 })).map { it * MIB }
  val expected = sizes.sum()
  val data = snapshot
  AlertDialog(
    onDismissRequest = dismiss,
    title = { Text("Offline storage") },
    text = {
      LazyColumn(Modifier.fillMaxWidth().heightIn(max = 460.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
          Text("Estimate space in your download folder. This planner never deletes files or blocks transfers.", style = MaterialTheme.typography.bodyMedium)
        }
        item {
          TextButton(onClick = { budget = "1024" }) { Text("Use 1 GiB budget") }
          OutlinedTextField(budget, { if (it.length <= 7 && it.all { c -> c in '0'..'9' }) budget = it },
            label = { Text("Budget in MiB") }, singleLine = true, isError = limit == null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        item {
          OutlinedTextField(request, { if (it.length <= 7 && it.all { c -> c in '0'..'9' }) request = it },
            label = { Text("Next download in MiB") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
        }
        item {
          Row {
            TextButton(enabled = pending > 0 && estimates.size < 99, onClick = {
              estimates = estimates + pending
              request = ""
            }) { Text("Add another") }
            TextButton(enabled = estimates.isNotEmpty(), onClick = {
              estimates = estimates.copyOf(estimates.size - 1)
            }) { Text("Remove last") }
          }
          if (sizes.isNotEmpty()) Text(sizes.joinToString(" + ") { (it / MIB).toString() } + " MiB")
        }
        if (data == null) {
          item { if (error) Text("Cannot inspect this folder. Check storage access.") else LinearProgressIndicator() }
        } else {
          item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(formatBytes(data.used) + " downloaded · " + formatBytes(data.free) + " device space free")
              if (limit != null) {
                val plan = planStorage(data.used, data.free, limit * MIB, expected)
                if (sizes.isNotEmpty()) Text("In order · " + fittingDownloads(plan.available, sizes) + " of " + sizes.size + " fit · Total " + formatBytes(expected))
                LinearProgressIndicator(progress = { (data.used.toFloat() / (limit * MIB)).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                Text("Available within budget · " + formatBytes(plan.available), style = MaterialTheme.typography.titleSmall)
                if (plan.diskExceeded) Text("Choose a smaller format or another drive. Device storage is insufficient.", color = MaterialTheme.colorScheme.error)
                if (plan.budgetExceeded) Text("Increase the budget or review completed downloads.", color = MaterialTheme.colorScheme.error)
                if (plan.shortfall > 0) Text("Request exceeds available space by " + formatBytes(plan.shortfall))
                else if (expected > 0 && !plan.budgetExceeded) Text("Estimated queue fits. Merging may need additional temporary space.")
              }
            }
          }
          item {
            val candidates = data.files.filterNot { it.key in pins }
            Text("Cleanup review · " + formatBytes(candidates.sumOf { it.bytes }), style = MaterialTheme.typography.titleMedium)
            Text("Largest first. Pin items to exclude them from the estimate. Only tracked completed files are counted.", style = MaterialTheme.typography.bodySmall)
          }
          items(data.files, key = { it.key }) { file ->
            Row(verticalAlignment = Alignment.CenterVertically) {
              Column(Modifier.weight(1f)) {
                Text(file.name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                  formatBytes(file.bytes),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                )
              }
              FilterChip(selected = file.key in pins, onClick = {
                pins = if (file.key in pins) pins - file.key else pins + file.key
                prefs.edit().putStringSet("pins", pins).apply()
              }, label = { Text(if (file.key in pins) "Pinned" else "Pin") })
            }
          }
        }
      }
    },
    confirmButton = { TextButton(enabled = limit != null, onClick = {
      limit?.let { preferences.storageBudgetMb.set(it) }
      dismiss()
    }) { Text("Save budget") } },
    dismissButton = { TextButton(onClick = { refresh++ }) { Text("Refresh") } },
  )
}
