// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppInfoCard
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppKeyValue
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import okhttp3.OkHttpClient
import okhttp3.Request

private val catalogClient by lazy {
  OkHttpClient.Builder().followRedirects(false).followSslRedirects(false)
    .callTimeout(15, TimeUnit.SECONDS).build()
}

@Composable
internal fun CatalogPanel(
  query: String,
  entries: List<InstalledAction>,
  open: (PlayerAction, SignedCatalog) -> Unit,
) {
  val prefs = LocalContext.current.getSharedPreferences("ondalira_catalog", 0)
  val scope = rememberCoroutineScope()
  var url by remember { mutableStateOf(prefs.getString("url", "").orEmpty()) }
  var pin by remember { mutableStateOf(prefs.getString("pin", "").orEmpty()) }
  var catalog by remember { mutableStateOf<SignedCatalog?>(null) }
  var busy by remember { mutableStateOf(true) }
  var message by remember { mutableStateOf("") }
  LaunchedEffect(Unit) {
    val raw = prefs.getString("data", null)
    if (raw != null) {
      catalog = withContext(Dispatchers.Default) { runCatching { SignedCatalog.verify(raw, pin) }.getOrNull() }
      if (catalog == null) message = "Cached signature invalid. Refresh or remove this catalog."
    }
    busy = false
  }
  val current = catalog
  AppInfoCard(
    title = "Publisher Catalog",
    subtitle = "Signed actions from a publisher you trust.",
    icon = Icons.RoundedFilled.Language,
  ) {
      if (current == null) {
        AppBulletList(
          "Catalog URL" to "A public raw.githubusercontent.com address.",
          "Before connecting" to "Confirm the publisher’s key fingerprint separately.",
        )
        OutlinedTextField(url, { url = it.trim().take(512) }, enabled = !busy, singleLine = true, label = { Text("HTTPS catalog URL") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(pin, { pin = it.trim().lowercase().replace(":", "") }, enabled = !busy, singleLine = true, label = { Text("Public key SHA-256 · hex") }, modifier = Modifier.fillMaxWidth())
      } else {
        AppBulletList(
          "Verified" to "Revision ${current.revision} · ${current.actions.size} actions.",
        )
        AppKeyValue("Catalog URL", url, monospace = true)
        PluginHashText("Publisher key (SHA-256)", current.signer)
      }
      if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
      if (message.isNotEmpty()) {
        AppNotice(
          message,
          error = message.contains("invalid", true) || message.contains("rejected", true),
        )
      }
      Row {
        TextButton(enabled = !busy && SignedCatalog.validUrl(url) && pin.matches(Regex("[0-9a-f]{64}")), onClick = {
          busy = true
          message = ""
          scope.launch {
            try {
              val next = withContext(Dispatchers.IO) {
                val request = Request.Builder().url(url).build()
                val raw = catalogClient.newCall(request).execute().use { response ->
                  require(response.code == 200)
                  checkNotNull(response.body).byteStream()
                    .readBytes().decodeToString(throwOnInvalidSequence = true)
                }
                val verified = SignedCatalog.verify(raw, pin)
                if (current != null) require(verified.revision > current.revision || verified == current)
                ensureActive()
                check(prefs.edit().putString("url", url).putString("pin", pin).putString("data", raw).commit())
                verified
              }
              catalog = next
              message = "Signature checked. Choose an action to review."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Fetch rejected. Check the URL, trusted fingerprint, format and revision." }
            finally { busy = false }
          }
        }) { Text(if (current == null) "Verify and cache" else "Refresh", fontWeight = FontWeight.Bold) }
        TextButton(enabled = !busy, onClick = {
          prefs.edit().clear().apply()
          url = ""; pin = ""; catalog = null; message = "Cache cleared. Installed actions are unchanged."
        }) {
          Text(
            "Remove cache",
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
          )
        }
      }
  }
  current?.actions?.filter { a ->
    listOf(a.title, a.id, a.operation, a.label).any { it.contains(query.trim(), true) }
  }?.forEach { a ->
    val old = entries.find { it.action.id == a.id }
    val status = when {
      old == null -> "Available"
      old.signer != current.signer -> "Different source"
      old.action == a -> "Installed"
      old.revision >= current.revision -> "Older or conflicting"
      else -> "Update"
    }
    PluginCard(a.title, "Signed · " + a.operation, status, old?.enabled == true) { open(a, current) }
  }
}
