// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.popSafely
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable

// Only the reviewed sample has a native equivalent. Never evaluate imported source.
internal object QuickScene {
  const val HASH = "6898ae0dfef020da4c49df2642a32d65447f8c8b09cee7bc7df6a315327e59bf"
  fun prefs(context: Context) = context.getSharedPreferences("ondalira_extensions", Context.MODE_PRIVATE)
  fun enabled(context: Context) = prefs(context).getInt(HASH, 0) == 2
}

@Serializable
object PluginsScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var review by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var state by remember { mutableIntStateOf(QuickScene.prefs(context).getInt(QuickScene.HASH, 0)) }
    fun change(next: Int) {
      QuickScene.prefs(context).edit().putInt(QuickScene.HASH, next).apply()
      state = next
      review = false
      failed = false
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        busy = true
        scope.launch {
          try {
            review = withContext(Dispatchers.IO) {
              val digest = MessageDigest.getInstance("SHA-256")
              checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                  val n = input.read(buffer)
                  if (n < 0) break
                  total += n
                  require(n > 0 && total <= 65536)
                  digest.update(buffer, 0, n)
                }
              }
              digest.digest().joinToString("") { "%02x".format(it) } == QuickScene.HASH
            }
            failed = !review
          } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
          } catch (e: Exception) {
            review = false
            failed = true
          } finally {
            busy = false
          }
        }
      }
    }
    Scaffold(topBar = {
      SettingsTopAppBar(title = stringResource(R.string.ond_plugins), onBack = { stack.popSafely() })
    }) { padding ->
      Column(
        Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text(stringResource(R.string.ond_search)) })
        if (state == 0) {
          Button(enabled = !busy, onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.ond_install)) }
        }
        if (busy) LinearProgressIndicator()
        if (failed) Text(stringResource(R.string.ond_rejected))
        if (review || "Quick Scene dev.ondalira.samples.quickscene bookmark".contains(query.trim(), true)) {
          Text("Quick Scene · 1.0.0", style = MaterialTheme.typography.titleLarge)
          Text(stringResource(R.string.ond_grants))
          Text("API 1 · SHA-256\n" + QuickScene.HASH, style = MaterialTheme.typography.bodySmall)
          when (state) {
            0 -> Button(onClick = { change(1) }) {
              Text(stringResource(if (review) R.string.ond_confirm else R.string.ond_builtin))
            }
            1 -> Button(onClick = { change(2) }) { Text(stringResource(R.string.ond_enable)) }
            2 -> Button(onClick = { change(1) }) { Text(stringResource(R.string.ond_revoke)) }
          }
          if (state > 0) {
            TextButton(onClick = { change(0) }) { Text(stringResource(R.string.ond_remove)) }
          }
        }
      }
    }
  }
}
