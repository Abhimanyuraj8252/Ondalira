// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import org.koin.compose.koinInject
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
import kotlinx.serialization.json.Json
import app.gyrolet.mpvrx.preferences.BackupInputStream
import app.gyrolet.mpvrx.presentation.components.AppTextField as OutlinedTextField
import app.gyrolet.mpvrx.ui.components.IconSwitch

private val sceneRecipeJson = Json { encodeDefaults = true }

// Only the reviewed sample has a native equivalent. Never evaluate imported source.
internal object QuickScene {
  const val HASH = "6898ae0dfef020da4c49df2642a32d65447f8c8b09cee7bc7df6a315327e59bf"
  fun prefs(context: Context) = context.getSharedPreferences("ondalira_extensions", Context.MODE_PRIVATE)
  fun enabled(context: Context) = prefs(context).let { it.getInt(HASH, 0) == 2 && !it.getBoolean("paused", false) }
  fun recipe(context: Context): SceneRecipe = runCatching {
    Json.decodeFromString<SceneRecipe>(prefs(context).getString("scene_recipe", null) ?: "{}")
  }.getOrDefault(SceneRecipe())
}

@Serializable
object PluginsScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val stack = LocalBackStack.current
    val appearance = koinInject<app.gyrolet.mpvrx.preferences.AppearancePreferences>()
    val shortcut by appearance.showPluginsShortcut.collectAsState()
    val scope = rememberCoroutineScope()
    var query by rememberSaveable { mutableStateOf("") }
    var builtinDetails by rememberSaveable { mutableStateOf(false) }
    var review by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var state by remember { mutableIntStateOf(QuickScene.prefs(context).getInt(QuickScene.HASH, 0)) }
    var paused by remember { mutableStateOf(QuickScene.prefs(context).getBoolean("paused", false)) }
    var recipe by remember { mutableStateOf(QuickScene.recipe(context)) }
    var recipeEditor by remember { mutableStateOf(false) }
    var recipeLabel by remember { mutableStateOf(recipe.label) }
    var recipeError by remember { mutableStateOf(false) }
    var reviewedRecipe by remember { mutableStateOf<SceneRecipe?>(null) }
    var recipeBusy by remember { mutableStateOf(false) }
    fun saveRecipe(next: SceneRecipe) {
      QuickScene.prefs(context).edit().putString("scene_recipe", Json.encodeToString(SceneRecipe.serializer(), next)).apply()
      recipe = next
    }
    val recipeImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        recipeBusy = true
        scope.launch {
          try {
            reviewedRecipe = withContext(Dispatchers.IO) {
              val content = checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                BackupInputStream(stream, SceneRecipe.MAX_BYTES.toLong()).readBytes().decodeToString(throwOnInvalidSequence = true)
              }
              Json.decodeFromString<SceneRecipe>(content)
            }
            recipeError = false
          } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
          } catch (_: Exception) {
            recipeError = true
            reviewedRecipe = null
          } finally {
            recipeBusy = false
          }
        }
      }
    }
    val recipeExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
      if (uri != null) {
        recipeBusy = true
        val snapshot = recipe
        scope.launch {
          try {
            withContext(Dispatchers.IO) {
              val payload = sceneRecipeJson.encodeToString(SceneRecipe.serializer(), snapshot)
              checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                it.write(payload.encodeToByteArray())
              }
            }
            recipeError = false
          } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
          } catch (_: Exception) {
            recipeError = true
          } finally {
            recipeBusy = false
          }
        }
      }
    }

    fun change(next: Int) {
      QuickScene.prefs(context).edit().putInt(QuickScene.HASH, next).apply()
      builtinDetails = next != 0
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
    if (recipeEditor) {
      val preview = runCatching { SceneRecipe(label = recipeLabel.trim()) }.getOrNull()
      AlertDialog(
        onDismissRequest = { recipeEditor = false },
        title = { Text(stringResource(R.string.ond_recipe_edit)) },
        text = {
          Column {
            OutlinedTextField(
              value = recipeLabel,
              onValueChange = { if (it.length <= SceneRecipe.MAX_LABEL_LENGTH) recipeLabel = it },
              singleLine = true,
              label = { Text(stringResource(R.string.ond_recipe_label)) },
            )
            preview?.let { Text(stringResource(R.string.ond_recipe_preview, it.bookmarkTitle(42000))) }
          }
        },
        confirmButton = {
          TextButton(enabled = preview != null, onClick = {
            preview?.let(::saveRecipe)
            recipeEditor = false
          }) { Text(stringResource(R.string.ond_recipe_save)) }
        },
        dismissButton = {
          TextButton(onClick = { recipeEditor = false }) { Text(stringResource(R.string.generic_cancel)) }
        },
      )
    }
    reviewedRecipe?.let { candidate ->
      AlertDialog(
        onDismissRequest = { reviewedRecipe = null },
        title = { Text(stringResource(R.string.ond_recipe_import)) },
        text = { Text(stringResource(R.string.ond_recipe_preview, candidate.bookmarkTitle(42000))) },
        confirmButton = {
          TextButton(onClick = {
            saveRecipe(candidate)
            reviewedRecipe = null
          }) { Text(stringResource(R.string.ond_recipe_save)) }
        },
        dismissButton = {
          TextButton(onClick = { reviewedRecipe = null }) { Text(stringResource(R.string.generic_cancel)) }
        },
      )
    }
    Scaffold(topBar = {
      SettingsTopAppBar(title = stringResource(R.string.ond_plugins), onBack = { stack.popSafely() })
    }) { padding ->
      Column(
        Modifier.fillMaxSize().settingsScaffoldPadding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        ActionStudio(query, { query = it }, paused, {
          paused = it
          if (it) ActionStore.clearTemporary()
          QuickScene.prefs(context).edit().putBoolean("paused", it).apply()
        }, state) { builtinDetails = true }
        BuiltinPluginsGallery(query = query, paused = paused)
        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
          Text("Show shortcut in folder toolbar", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
          IconSwitch(checked = shortcut, onCheckedChange = { appearance.showPluginsShortcut.set(it) })
        }
        if (busy) LinearProgressIndicator()
        if (failed) Text(stringResource(R.string.ond_rejected), color = MaterialTheme.colorScheme.error)
        if ((review || builtinDetails) && !recipeEditor && reviewedRecipe == null) {
          PluginDetails("Quick Scene", "Built-in  ·  1.0.0  ·  API 1", {
            review = false
            builtinDetails = false
          }) {
            Text("Save the current playback time as a bookmark from Player → Bookmarks.",
              style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (recipeError) Text(stringResource(R.string.ond_recipe_error), color = MaterialTheme.colorScheme.error)
            if (state == 0) {
              Button(modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { change(1) }) {
                Text(stringResource(if (review) R.string.ond_confirm else R.string.ond_builtin))
              }
              if (!review) OutlinedButton(modifier = Modifier.fillMaxWidth(), enabled = !busy,
                onClick = { picker.launch(arrayOf("*/*")) }) { Text(stringResource(R.string.ond_install)) }
            } else {
              PluginAccess(state == 2, paused) { change(if (state == 2) 1 else 2) }
              PluginGroup("Bookmark preset") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                  Text("Preview at 00:42", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                  Text(recipe.bookmarkTitle(42000), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                PluginRow("Edit label", Icons.RoundedFilled.Edit, !recipeBusy) {
                  recipeLabel = recipe.label
                  recipeEditor = true
                }
                PluginRow("Import preset", Icons.RoundedFilled.FileDownload, !recipeBusy) {
                  recipeImport.launch(arrayOf("application/json", "*/*"))
                }
                PluginRow("Export preset", Icons.RoundedFilled.FileUpload, !recipeBusy) {
                  recipeExport.launch("ondalira-scene-recipe.json")
                }
              }
            }
            var technical by remember { mutableStateOf(false) }
            PluginGroup("About") {
              PluginRow(if (technical) "Hide package details" else "Package details", Icons.RoundedFilled.Info) { technical = !technical }
              if (technical) androidx.compose.foundation.text.selection.SelectionContainer {
                Text("Native action · No scripts\ndev.ondalira.samples.quickscene\nLocal package checksum (SHA-256)\n" + QuickScene.HASH,
                  modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall)
              }
            }
            if (state > 0) {
              var confirm by remember { mutableStateOf(false) }
              PluginRow("Uninstall Quick Scene", Icons.RoundedFilled.Delete, !recipeBusy, destructive = true) { confirm = true }
              if (confirm) AlertDialog(onDismissRequest = { confirm = false },
                title = { Text("Uninstall Quick Scene?") },
                text = { Text("Your bookmarks and saved label will stay on this device.") },
                confirmButton = { TextButton(onClick = { confirm = false; change(0) }) { Text("Uninstall", color = MaterialTheme.colorScheme.error) } },
                dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } })
            }
          }
        }
      }
    }
  }
}
