// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppKeyValue
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Host surface for pending plugin requests (files.pick, files.export,
 * library.edit, tools.run). Shows one request at a time, naming the plugin
 * and the exact operation; nothing happens until the user taps confirm,
 * which launches the SAF picker / executes the edit / opens the tool.
 *
 * Placed in the main navigator ([includeNavigation] = true, where the
 * backstack exists) and in the player chapters drawer (false: tool requests
 * wait until the user is back in the main UI, everything else works there).
 */

/** CreateDocument with per-request mime type + suggested name. */
private class PluginExportContract :
  ActivityResultContract<Pair<String, String>, Uri?>() {
  private val createDocument = ActivityResultContracts.CreateDocument("*/*")

  override fun createIntent(context: Context, input: Pair<String, String>): Intent =
    createDocument.createIntent(context, input.second).apply { type = input.first }

  override fun parseResult(resultCode: Int, intent: Intent?): Uri? =
    createDocument.parseResult(resultCode, intent)
}

@Composable
internal fun PluginRequestSurface(includeNavigation: Boolean) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  val pending by PluginPendingRequests.pending.collectAsState()
  val request =
    pending.firstOrNull { includeNavigation || it.kind != PluginPendingKind.TOOL_RUN }
  var busy by remember(request) { mutableStateOf(false) }
  val backStack = if (includeNavigation) LocalBackStack.current else null
  // Launchers are always registered; the request they serve is captured at
  // launch time so callbacks never act on a stale composition value.
  var activePick by remember { mutableStateOf<PluginPendingRequest?>(null) }
  var activeExport by remember { mutableStateOf<PluginPendingRequest?>(null) }

  fun toast(message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
  }

  val pickLauncher =
    androidx.activity.compose.rememberLauncherForActivityResult(
      ActivityResultContracts.OpenDocument(),
    ) { uri ->
      val served = activePick
      activePick = null
      if (served != null) PluginPendingRequests.consume(served)
      if (uri == null || served == null) {
        if (served != null) toast("File pick cancelled")
      } else {
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              PluginHostCapabilities.deliverPick(context, served, uri)
            }
          toast(
            result.fold(
              onSuccess = { "File shared with ${served.pluginName}" },
              onFailure = { "Pick failed: ${it.message}" },
            ),
          )
        }
      }
    }

  val exportLauncher =
    androidx.activity.compose.rememberLauncherForActivityResult(PluginExportContract()) { uri ->
      val served = activeExport
      activeExport = null
      if (served != null) PluginPendingRequests.consume(served)
      if (uri == null || served == null) {
        if (served != null) toast("Export cancelled")
      } else {
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              PluginHostCapabilities.executeExport(context, served, uri)
            }
          toast(
            result.fold(
              onSuccess = { "Exported ${served.fileName.orEmpty()}" },
              onFailure = { "Export failed: ${it.message}" },
            ),
          )
        }
      }
    }

  if (request == null) return

  val destructive = request.kind == PluginPendingKind.LIBRARY_DELETE
  AlertDialog(
    onDismissRequest = { if (!busy) PluginPendingRequests.consume(request) },
    title = { Text("Plugin Request") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AppKeyValue("Plugin", request.pluginName)
        AppKeyValue("Plugin ID", request.pluginId, monospace = true)
        AppBulletList("Wants to" to request.describe())
        if (destructive) {
          AppNotice("This cannot be undone.", error = true)
        } else {
          AppNotice("Nothing happens until you confirm.")
        }
      }
    },
    confirmButton = {
      TextButton(
        enabled = !busy,
        onClick = {
          when (request.kind) {
            PluginPendingKind.FILE_PICK -> {
              activePick = request
              pickLauncher.launch(arrayOf(request.mimeType ?: "*/*"))
            }
            PluginPendingKind.FILE_EXPORT -> {
              activeExport = request
              exportLauncher.launch(
                (request.mimeType ?: "application/octet-stream") to request.fileName.orEmpty(),
              )
            }
            PluginPendingKind.LIBRARY_RENAME,
            PluginPendingKind.LIBRARY_DELETE,
            PluginPendingKind.LIBRARY_MOVE -> {
              busy = true
              scope.launch {
                val result =
                  withContext(Dispatchers.IO) {
                    PluginHostCapabilities.executeLibraryEdit(context, request)
                  }
                PluginPendingRequests.consume(request)
                toast(
                  result.fold(
                    onSuccess = { "Done: ${request.describe()}" },
                    onFailure = { "Failed: ${it.message}" },
                  ),
                )
              }
            }
            PluginPendingKind.TOOL_RUN -> {
              PluginPendingRequests.consume(request)
              val target =
                ToolsHubCatalog.all.firstOrNull { it.id == request.toolId }?.target
              if (target != null && backStack != null) {
                backStack.navigateTo(target)
              } else {
                toast("Tool unavailable: ${request.toolId}")
              }
            }
          }
        },
      ) {
        Text(
          when (request.kind) {
            PluginPendingKind.FILE_PICK -> "Pick file"
            PluginPendingKind.FILE_EXPORT -> "Choose location"
            PluginPendingKind.LIBRARY_DELETE -> "Delete"
            PluginPendingKind.TOOL_RUN -> "Open"
            else -> "Confirm"
          },
        )
      }
    },
    dismissButton = {
      TextButton(
        enabled = !busy,
        onClick = { PluginPendingRequests.consume(request) },
      ) { Text("Dismiss") }
    },
  )
}
