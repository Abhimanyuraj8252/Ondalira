// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.preferences.BackupInputStream
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class PlayerAction(val api: Int, val id: String, val title: String, val label: String, val operation: String) {
  init {
    require(api == 1 && id.matches(Regex("[a-z][a-z0-9-]{0,39}")))
    require(listOf(title, label).all { s ->
      s.isNotBlank() && s.length <= 40 && s == s.trim() &&
        s.none { it.isISOControl() || it.category == CharCategory.FORMAT || it == '\u2028' || it == '\u2029' }
    })
    require(operation in listOf("bookmark", "timestamp"))
  }
  fun render(ms: Long) = SceneRecipe(label = label).bookmarkTitle(ms)
  val writes get() = operation == "bookmark"
}

@Serializable
internal data class InstalledAction(
  val action: PlayerAction,
  val enabled: Boolean = false,
  val previous: PlayerAction? = null,
  val pinned: Boolean = false,
) {
  fun replace(next: PlayerAction): InstalledAction {
    require(next.id == action.id)
    return InstalledAction(next, enabled = false, previous = action, pinned = pinned)
  }
}

internal object ActionStore {
  // Only the current process can use a single-use grant. Never serialize it.
  private val once = mutableStateMapOf<String, PlayerAction>()
  fun pending(action: PlayerAction) = once[action.id] == action
  fun grantOnce(action: PlayerAction) { once[action.id] = action }
  fun revokeOnce(action: PlayerAction) { once.remove(action.id) }
  fun clearTemporary() { once.clear() }

  fun claim(context: Context, action: PlayerAction): Boolean {
    if (QuickScene.prefs(context).getBoolean("paused", false)) return false
    val entry = all(context).firstOrNull { it.action == action } ?: return false
    return consume(entry)
  }

  internal fun consume(entry: InstalledAction): Boolean =
    entry.enabled || (pending(entry.action) && once.remove(entry.action.id) == entry.action)

  fun all(context: Context): List<InstalledAction> = runCatching {
    Json.decodeFromString<List<InstalledAction>>(QuickScene.prefs(context).getString("actions_v1", null) ?: "[]")
  }.getOrDefault(emptyList())

  fun active(context: Context) = if (QuickScene.prefs(context).getBoolean("paused", false)) emptyList()
    else all(context).filter { it.enabled || pending(it.action) }.sortedByDescending { it.pinned }.map { it.action }

  fun save(context: Context, entries: List<InstalledAction>) {
    require(entries.size <= 24 && entries.distinctBy { it.action.id }.size == entries.size)
    once.keys.toList().forEach { id ->
      if (entries.none { it.action == once[id] && !it.enabled }) once.remove(id)
    }
    QuickScene.prefs(context).edit().putString("actions_v1", Json.encodeToString(entries)).apply()
  }
}

@Composable
internal fun ActionStudio(
  query: String,
  searchChanged: (String) -> Unit,
  paused: Boolean,
  toggle: (Boolean) -> Unit,
  builtinState: Int,
  builtinOpen: () -> Unit,
) {
  val context = LocalContext.current
  val scope = rememberCoroutineScope()
  var entries by remember { mutableStateOf(ActionStore.all(context)) }
  var details by rememberSaveable { mutableStateOf<String?>(null) }
  var editingId by rememberSaveable { mutableStateOf<String?>(null) }
  var editor by rememberSaveable { mutableStateOf(false) }
  var id by rememberSaveable { mutableStateOf("") }
  var title by rememberSaveable { mutableStateOf("") }
  var label by rememberSaveable { mutableStateOf("") }
  var writes by rememberSaveable { mutableStateOf(true) }
  var review by rememberSaveable { mutableStateOf<String?>(null) }
  var export by rememberSaveable { mutableStateOf<String?>(null) }
  var remove by remember { mutableStateOf<InstalledAction?>(null) }
  var status by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  fun save(next: List<InstalledAction>) {
    ActionStore.save(context, next)
    entries = next
    status = ""
  }
  fun transfer(block: suspend () -> Unit) {
    busy = true
    status = ""
    scope.launch {
      try { block() }
      catch (e: CancellationException) { throw e }
      catch (_: Exception) { status = "Could not read or write this file. Check access and the API 1 action format (4 KB maximum)." }
      finally { busy = false }
    }
  }
  val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) transfer {
      review = withContext(Dispatchers.IO) {
        checkNotNull(context.contentResolver.openInputStream(uri)).use {
          val raw = BackupInputStream(it, 4096L).readBytes().decodeToString(throwOnInvalidSequence = true)
          Json.encodeToString(Json.decodeFromString<PlayerAction>(raw))
        }
      }
    }
  }
  val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
    val payload = export
    export = null
    if (uri != null && payload != null) transfer {
      withContext(Dispatchers.IO) {
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(payload.encodeToByteArray()) }
      }
      status = "Action exported"
    }
  }
  if (editor) {
    val draft = runCatching { PlayerAction(1, id.trim(), title.trim(), label.trim(), if (writes) "bookmark" else "timestamp") }.getOrNull()
    AlertDialog(onDismissRequest = { editor = false }, title = { Text(if (editingId == null) "Create player action" else "Edit player action") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(id, { id = it.take(40) }, readOnly = editingId != null, singleLine = true, label = { Text("Unique ID") },
            supportingText = { Text("Start with a lowercase letter. Use a–z, 0–9 and hyphens.") })
          OutlinedTextField(title, { title = it.take(40) }, singleLine = true, label = { Text("Button title") })
          OutlinedTextField(label, { label = it.take(40) }, singleLine = true, label = { Text("Timestamp label") })
          FilterChip(selected = writes, onClick = { writes = true }, label = { Text("Save bookmark") })
          FilterChip(selected = !writes, onClick = { writes = false }, label = { Text("Show timestamp only") })
          draft?.let { Text("Preview at 00:42 · " + it.render(42000)) }
        }
      },
      confirmButton = { TextButton(enabled = draft != null, onClick = {
        draft?.let { review = Json.encodeToString(it) }
        editor = false
      }) { Text("Review") } },
      dismissButton = { TextButton(onClick = { editor = false }) { Text("Cancel") } })
  }
  review?.let { raw ->
    val action = Json.decodeFromString<PlayerAction>(raw)
    val existing = entries.firstOrNull { it.action.id == editingId && action.id == editingId }
    val conflict = entries.any {
      it != existing && (it.action.id == action.id || it.action.title.equals(action.title, true))
    }
    AlertDialog(onDismissRequest = { review = null }, title = { Text("Review local action") },
      text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(action.title, style = MaterialTheme.typography.titleMedium)
        Text("API 1 · " + action.id + "\nPlayer → Chapters")
        Text(if (action.writes) "Reads playback time and writes a bookmark on tap." else "Reads and displays playback time on tap.")
        Text("Example · " + action.render(42000))
        if (existing != null) {
          Text("Replacing: " + existing.action.title + " · " + existing.action.operation)
          if (!existing.action.writes && action.writes) Text("New permission: save bookmarks", color = MaterialTheme.colorScheme.error)
          Text("The previous version will be available for rollback. Enable again after updating.")
        }
        Text("Unsigned · No network or script access. Installed disabled.")
        if (conflict) Text("ID or title already installed. Choose another.", color = MaterialTheme.colorScheme.error)
      } },
      confirmButton = { TextButton(enabled = !conflict && (existing != null || entries.size < 24) && existing?.action != action, onClick = {
        if (existing == null) save(entries + InstalledAction(action))
        else save(entries.map { if (it == existing) it.replace(action) else it })
        details = action.id
        searchChanged("")
        editingId = null
        review = null
      }) { Text(if (existing == null) "Install" else "Update") } },
      dismissButton = { TextButton(onClick = { review = null }) { Text("Cancel") } })
  }
  remove?.let { entry ->
    AlertDialog(onDismissRequest = { remove = null }, title = { Text("Remove " + entry.action.title + "?") },
      text = { Text("Existing bookmarks will stay in your library.") },
      confirmButton = { TextButton(onClick = { save(entries - entry); remove = null }) { Text("Remove") } },
      dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
  }
  var filter by rememberSaveable { mutableStateOf("All") }
  var byName by rememberSaveable { mutableStateOf(false) }
  PluginBanner(
    entries.size + if (builtinState > 0) 1 else 0,
    entries.count { it.enabled || ActionStore.pending(it.action) } + if (builtinState == 2) 1 else 0,
    paused, toggle,
  )
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Button(modifier = Modifier.weight(1f), enabled = !busy && entries.size < 24, onClick = {
      editingId = null; id = ""; title = ""; label = ""; writes = true; editor = true
    }) { Text("+  Create") }
    FilledTonalButton(modifier = Modifier.weight(1f), enabled = !busy && entries.size < 24, onClick = {
      editingId = null; open.launch(arrayOf("*/*"))
    }) { Text("Import JSON") }
  }
  if (entries.size == 24) Text("Remove an action to free one of the 24 local slots.")
  if (busy) LinearProgressIndicator()
  if (status.isNotEmpty()) Text(status)
  OutlinedTextField(value = query, onValueChange = searchChanged, modifier = Modifier.fillMaxWidth(),
    placeholder = { Text("Search plugins") }, singleLine = true, shape = androidx.compose.foundation.shape.RoundedCornerShape(18.dp),
    trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { searchChanged("") }) { Text("Clear") } })
  Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf("All", "Installed", "Active", "Disabled").forEach { option ->
      FilterChip(selected = filter == option, onClick = { filter = option }, label = { Text(option) })
    }
    FilterChip(selected = byName, onClick = { byName = !byName }, label = { Text("A–Z") })
  }
  fun accepts(installed: Boolean, enabled: Boolean) = when (filter) {
    "Installed" -> installed
    "Active" -> enabled && !paused
    "Disabled" -> installed && !enabled
    else -> true
  }
  val matches = entries.filter { entry ->
    val a = entry.action
    accepts(true, entry.enabled || ActionStore.pending(a)) && listOf(a.title, a.id, a.operation, a.label).any { it.contains(query.trim(), true) }
  }.sortedWith(compareByDescending<InstalledAction> { it.pinned }.thenBy { if (byName) it.action.title.lowercase() else "" })
  val showBuiltin = accepts(builtinState > 0, builtinState == 2) &&
    "Quick Scene dev.ondalira.samples.quickscene bookmark".contains(query.trim(), true)
  if (showBuiltin) {
    PluginCard("Quick Scene", "Built-in", when {
      builtinState == 0 -> "Available"
      builtinState == 1 -> "Disabled"
      paused -> "Paused"
      else -> "Active"
    }, builtinState == 2 && !paused, builtinOpen)
  }
  if (matches.isEmpty() && !showBuiltin) {
    Text(if (query.isBlank()) "No plugins in this view. Select All to browse." else "No matching plugins.")
  }
  matches.forEach { entry ->
    val a = entry.action
    PluginCard(a.title, (if (entry.pinned) "Pinned · " else "") + if (a.writes) "Bookmark" else "Timestamp",
      when {
        paused -> "Paused"
        ActionStore.pending(a) -> "One use"
        entry.enabled -> "Active"
        else -> "Disabled"
      }, (entry.enabled || ActionStore.pending(a)) && !paused) { details = a.id }
  }
  entries.firstOrNull { it.action.id == details }?.let { entry ->
    val a = entry.action
    PluginDetails(a.title, "Local action  ·  API 1", { details = null }) {
      Text(a.id, style = MaterialTheme.typography.bodySmall)
      Text("Player → Chapters", style = MaterialTheme.typography.titleMedium)
      Text(if (a.writes) "Reads playback time and saves a bookmark when you tap this action." else "Shows the elapsed time without writing to your library.")
      var sampleSeconds by rememberSaveable(a.id) { mutableIntStateOf(42) }
      Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
          Text("Test with sample time", style = MaterialTheme.typography.labelLarge)
          Slider(value = sampleSeconds.toFloat(), onValueChange = { sampleSeconds = it.toInt() }, valueRange = 0f..600f)
          Text(a.render(sampleSeconds * 1000L), color = MaterialTheme.colorScheme.primary)
          Text("Preview only. Nothing is saved.", style = MaterialTheme.typography.bodySmall)
        }
      }
      if (paused) Text("Plugins are paused globally.")
      Button(modifier = Modifier.fillMaxWidth(), onClick = {
        save(entries.map { if (it == entry) entry.copy(enabled = !entry.enabled) else it })
      }) { Text(if (entry.enabled) "Disable and revoke" else "Allow and enable") }
      if (!entry.enabled && !paused) {
        val pending = ActionStore.pending(a)
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
          if (pending) ActionStore.revokeOnce(a) else ActionStore.grantOnce(a)
        }) { Text(if (pending) "Revoke single use" else "Allow once") }
        Text("Expires after one tap in Chapters, pausing plugins or closing the app process.", style = MaterialTheme.typography.bodySmall)
      }
      FilterChip(selected = entry.pinned, onClick = {
        save(entries.map { if (it == entry) entry.copy(pinned = !entry.pinned) else it })
      }, label = { Text(if (entry.pinned) "Pinned in Chapters" else "Pin in Chapters") })
      HorizontalDivider()
      Row {
            TextButton(enabled = !busy, onClick = {
              details = null
              editingId = a.id
              id = a.id
              title = a.title
              label = a.label
              writes = a.writes
              editor = true
            }) { Text("Edit") }
            entry.previous?.let { older ->
              TextButton(enabled = !busy, onClick = {
                details = null
                editingId = a.id
                review = Json.encodeToString(older)
              }) { Text("Roll back") }
            }
          }
          Row {
            TextButton(enabled = !busy, onClick = {
              export = Json.encodeToString(a)
              create.launch(a.id + ".json")
            }) { Text("Export") }
            TextButton(onClick = { details = null; remove = entry }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
          }
    }
  }
}
