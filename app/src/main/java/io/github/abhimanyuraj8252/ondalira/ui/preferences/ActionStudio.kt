// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppCodeBlock
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppKeyValue
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecondaryText
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTagFlow
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField as OutlinedTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppSlider
import kotlinx.coroutines.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
internal data class PlayerAction(val api: Int, val id: String, val title: String, val label: String, val operation: String, val source: String? = null) {
  init {
    require(api == 1 && id.matches(Regex("[a-z][a-z0-9-]{0,39}")))
    require(listOf(title, label).all { s ->
      s.isNotBlank() && s.length <= 40 && s == s.trim() &&
        s.none { it.isISOControl() || it.category == CharCategory.FORMAT || it == '\u2028' || it == '\u2029' }
    })
    if (script) {
      require(!source.isNullOrBlank() && '\u0000' !in source)
    } else require(source == null && operation in listOf("bookmark", "timestamp"))
  }
  fun render(ms: Long) = SceneRecipe(label = label).bookmarkTitle(ms)
  val script get() = operation == "javascript"
  val writes get() = operation == "bookmark"
}

@Serializable
internal data class InstalledAction(
  val action: PlayerAction,
  val enabled: Boolean = false,
  val previous: PlayerAction? = null,
  val pinned: Boolean = false,
  val failure: String? = null,
  val signer: String? = null,
  val revision: Int = 0,
  val previousRevision: Int = 0,
  val highestRevision: Int = 0,
) {
  fun allows(next: PlayerAction, key: String?, version: Int, rollback: Boolean = false): Boolean =
    action.id == next.id && signer == key && when {
      rollback -> next == previous && version == previousRevision
      signer == null -> version == 0
      else -> version > highestRevision
    }

  fun replace(next: PlayerAction, key: String? = null, version: Int = 0, rollback: Boolean = false): InstalledAction {
    require(allows(next, key, version, rollback))
    return InstalledAction(next, enabled = false, previous = action, pinned = pinned,
      signer = key, revision = version, previousRevision = revision, highestRevision = maxOf(version, highestRevision))
  }
}

internal object ActionStore {
  // Only the current process can use a single-use grant. Never serialize it.
  var generation by mutableIntStateOf(0)
    private set
  private val once = mutableStateMapOf<String, PlayerAction>()
  fun pending(action: PlayerAction) = once[action.id] == action
  fun grantOnce(action: PlayerAction) { once[action.id] = action }
  fun revokeOnce(action: PlayerAction) { once.remove(action.id) }
  fun clearTemporary() { once.clear(); generation++ }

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

  fun active(context: Context): List<PlayerAction> {
    generation
    return if (QuickScene.prefs(context).getBoolean("paused", false)) emptyList()
    else all(context).filter { it.enabled || pending(it.action) }.sortedByDescending { it.pinned }.map { it.action }
  }

  fun quarantine(context: Context, action: PlayerAction, reason: String) {
    revokeOnce(action)
    PluginActivityLog.record(context, action.id, "quarantined", reason)
    save(context, all(context).map {
      if (it.action == action) it.copy(enabled = false, failure = reason) else it
    })
  }

  fun save(context: Context, entries: List<InstalledAction>) {
    require(entries.size <= 24 && entries.distinctBy { it.action.id }.size == entries.size)
    once.keys.toList().forEach { id ->
      if (entries.none { it.action == once[id] && !it.enabled }) once.remove(id)
    }
    QuickScene.prefs(context).edit().putString("actions_v1", Json.encodeToString(entries)).apply()
    generation++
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
  val entries = remember(ActionStore.generation) { ActionStore.all(context) }
  var details by rememberSaveable { mutableStateOf<String?>(null) }
  var editingId by rememberSaveable { mutableStateOf<String?>(null) }
  var editor by rememberSaveable { mutableStateOf(false) }
  var id by rememberSaveable { mutableStateOf("") }
  var title by rememberSaveable { mutableStateOf("") }
  var label by rememberSaveable { mutableStateOf("") }
  var writes by rememberSaveable { mutableStateOf(true) }
  var scripted by rememberSaveable { mutableStateOf(false) }
  var source by rememberSaveable { mutableStateOf(TimeScript.SAMPLE) }
  var review by rememberSaveable { mutableStateOf<String?>(null) }
  var publisher by rememberSaveable { mutableStateOf<String?>(null) }
  var version by rememberSaveable { mutableIntStateOf(0) }
  var rollback by rememberSaveable { mutableStateOf(false) }
  fun localReview() { publisher = null; version = 0; rollback = false }
  var fileInfo by rememberSaveable { mutableStateOf("") }
  var bundle by rememberSaveable { mutableStateOf(false) }
  var filter by rememberSaveable { mutableStateOf("All") }
  var export by rememberSaveable { mutableStateOf<String?>(null) }
  var remove by remember { mutableStateOf<InstalledAction?>(null) }
  var status by remember { mutableStateOf("") }
  var busy by remember { mutableStateOf(false) }
  fun save(next: List<InstalledAction>) {
    ActionStore.save(context, next)
    status = ""
  }
  fun transfer(block: suspend () -> Unit) {
    busy = true
    status = ""
    scope.launch {
      try { block() }
      catch (e: CancellationException) { throw e }
      catch (_: Exception) { status = "Could not read or write this file. Check access and package integrity." }
      finally { busy = false }
    }
  }
  val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
    if (uri != null) transfer {
      val result = withContext(Dispatchers.IO) {
        val bytes = checkNotNull(context.contentResolver.openInputStream(uri)).use {
          it.readBytes()
        }
        Json.encodeToString(ActionPackage.read(bytes)) to
          ("Local file · " + bytes.size + " bytes\nSHA-256 · " + ActionPackage.hash(bytes))
      }
      localReview()
      fileInfo = result.second
      review = result.first
    }
  }
  val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
    val payload = export
    val packaged = bundle
    export = null
    if (uri != null && payload != null) transfer {
      withContext(Dispatchers.IO) {
        val bytes = if (packaged) ActionPackage.pack(Json.decodeFromString<PlayerAction>(payload)) else payload.encodeToByteArray()
        checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
      }
      status = "Action exported"
    }
  }
  if (editor) {
    val draft = runCatching { PlayerAction(1, id.trim(), title.trim(), label.trim(), if (scripted) "javascript" else if (writes) "bookmark" else "timestamp", if (scripted) source else null) }.getOrNull()
    AlertDialog(onDismissRequest = { editor = false }, title = { Text(if (editingId == null) "Create player action" else "Edit player action") },
      text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          OutlinedTextField(id, { id = it.take(40) }, readOnly = editingId != null, singleLine = true, label = { Text("Unique ID") },
            supportingText = { Text("Start with a lowercase letter. Use a–z, 0–9 and hyphens.") })
          OutlinedTextField(title, { title = it.take(40) }, singleLine = true, label = { Text("Button title") })
          OutlinedTextField(label, { label = it.take(40) }, singleLine = true, label = { Text("Timestamp label") })
          FilterChip(colors = pluginChipColors(), selected = writes && !scripted, onClick = { scripted = false; writes = true }, label = { Text("Save bookmark") })
          FilterChip(colors = pluginChipColors(), selected = !writes && !scripted, onClick = { scripted = false; writes = false }, label = { Text("Show timestamp only") })
          FilterChip(colors = pluginChipColors(), selected = scripted, onClick = { scripted = true }, label = { Text("JavaScript formatter") })
          if (scripted) {
            OutlinedTextField(source, { source = it }, minLines = 3, maxLines = 8,
              label = { Text("Function body") }, supportingText = { Text("Return one short string using positionMs. Test after installation.") })
          } else draft?.let { Text("Preview at 00:42 · " + it.render(42000)) }
        }
      },
      confirmButton = { TextButton(enabled = draft != null, onClick = {
        draft?.let { localReview(); fileInfo = "Local editor"; review = Json.encodeToString(it) }
        editor = false
      }) { Text("Review") } },
      dismissButton = { TextButton(onClick = { editor = false }) { Text("Cancel") } })
  }
  review?.let { raw ->
    val action = Json.decodeFromString<PlayerAction>(raw)
    val existing = entries.firstOrNull { it.action.id == action.id }
    val blocked = existing != null && !existing.allows(action, publisher, version, rollback)
    val conflict = entries.any {
      it != existing && (it.action.id == action.id || it.action.title.equals(action.title, true))
    }
    AlertDialog(onDismissRequest = { review = null }, title = { Text("Review action") },
      text = { Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
          Text(action.title, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = MaterialTheme.colorScheme.onSurface)
          SelectionContainer {
            Text(fileInfo, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
              color = MaterialTheme.colorScheme.onSurfaceVariant, softWrap = true)
          }
        }
        AppTagFlow(listOf("API 1", action.id, "Player → Chapters"))
        AppBulletList(
          "On tap" to
            if (action.writes) {
              "Reads the playback time and writes a bookmark."
            } else {
              "Reads and displays the playback time."
            },
        )
        if (action.script) {
          AppNotice(
            "JavaScript — reads milliseconds only and runs in the isolated " +
              "sandbox engine. Review the entire source before granting access.",
          )
          AppCodeBlock(
            title = "Action source",
            code = action.source.orEmpty(),
            language = "JavaScript",
            maxHeight = 240.dp,
          )
        } else {
          AppKeyValue("Example", action.render(42000))
        }
        if (existing != null) {
          AppBulletList(
            "Replacing" to "${existing.action.title} · ${existing.action.operation}.",
            "Rollback" to "The previous version stays available. Enable again after updating.",
          )
          if (existing.action == action) AppNotice("Already installed — this is the same action.")
          if (!existing.action.script && action.script) {
            AppNotice("New capability: run JavaScript.", error = true)
          }
          if (!existing.action.writes && action.writes) {
            AppNotice("New permission: save bookmarks.", error = true)
          }
        }
        AppNotice(
          if (publisher == null) {
            "Unsigned · No network access. Installs disabled."
          } else {
            "Signed · Revision $version. Installs disabled."
          },
        )
        if (blocked) {
          AppNotice(
            "Publisher mismatch, or this revision was already seen. Remove the " +
              "installed action first to change publishers.",
            error = true,
          )
        }
        if (conflict) {
          AppNotice("That ID or title is already installed. Choose another.", error = true)
        }
      } },
      confirmButton = { TextButton(enabled = !blocked && !conflict && (existing != null || entries.size < 24) && existing?.action != action, onClick = {
        if (existing == null) {
          save(entries + InstalledAction(action, signer = publisher, revision = version, highestRevision = version))
          PluginActivityLog.record(context, action.id, "installed", "API 1 (${action.operation}) rev=$version")
        } else {
          save(entries.map { if (it == existing) it.replace(action, publisher, version, rollback) else it })
          PluginActivityLog.record(context, action.id, if (rollback) "rolled_back" else "updated", "rev=$version")
        }
        filter = "Installed"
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
      confirmButton = { TextButton(onClick = { save(entries - entry); PluginActivityLog.record(context, entry.action.id, "removed", "Uninstalled"); remove = null }) { Text("Remove") } },
      dismissButton = { TextButton(onClick = { remove = null }) { Text("Cancel") } })
  }
  var byName by rememberSaveable { mutableStateOf(false) }
  OutlinedTextField(
    value = query,
    onValueChange = searchChanged,
    modifier = Modifier.fillMaxWidth(),
    leadingIcon = { Icon(Icons.RoundedFilled.Search, null, Modifier.size(18.dp)) },
    placeholder = { Text("Search plugins…") },
    singleLine = true,
    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    colors =
      androidx.compose.material3.OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
      ),
    trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { searchChanged("") }) { Text("Clear") } },
  )
  PluginBanner(
    entries.size + if (builtinState > 0) 1 else 0,
    entries.count { it.enabled || ActionStore.pending(it.action) } + if (builtinState == 2) 1 else 0,
    paused, toggle,
  )
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Button(
      modifier = Modifier.weight(1f),
      shape = androidx.compose.foundation.shape.CircleShape,
      enabled = !busy && entries.size < 24,
      onClick = {
        editingId = null; scripted = false; source = TimeScript.SAMPLE; id = ""; title = ""; label = ""; writes = true; editor = true
      },
    ) { Text("+ Create Plugin", maxLines = 1) }
    FilledTonalButton(
      modifier = Modifier.weight(1f),
      shape = androidx.compose.foundation.shape.CircleShape,
      enabled = !busy,
      onClick = { editingId = null; open.launch(arrayOf("*/*")) },
    ) { Text("Action Package", maxLines = 1) }
  }
  if (entries.size == 24) AppNotice("All 24 local slots are full. Remove an action to free one.")
  if (busy) LinearProgressIndicator()
  if (status.isNotEmpty()) AppNotice(status, error = status.contains("Could not"))
  var choosingFilter by remember { mutableStateOf(false) }
  Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Box(Modifier.weight(1f)) {
      OutlinedButton(onClick = { choosingFilter = true }, modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp), shape = MaterialTheme.shapes.small) {
        Text(if (filter == "All") "All plugins" else filter, Modifier.weight(1f))
        Icon(Icons.RoundedFilled.ArrowDropDown, null)
      }
      DropdownMenu(expanded = choosingFilter, onDismissRequest = { choosingFilter = false }) {
        listOf("All", "Installed", "Active", "Disabled", "Quarantined").forEach { option ->
          DropdownMenuItem(text = { Text(option) }, onClick = { filter = option; choosingFilter = false },
            trailingIcon = { if (filter == option) Icon(Icons.RoundedFilled.Check, null) })
        }
      }
    }
    FilterChip(colors = pluginChipColors(), selected = filter == "Discover", onClick = { filter = if (filter == "Discover") "All" else "Discover" },
      label = { Text("Discover") })
    FilledTonalIconToggleButton(checked = byName, onCheckedChange = { byName = it }) {
      Icon(Icons.RoundedFilled.SortByAlpha, "Sort by name")
    }
  }
  fun accepts(installed: Boolean, enabled: Boolean) = when (filter) {
    "Discover" -> !installed
    "Installed" -> installed
    "Active" -> enabled && !paused
    "Disabled" -> installed && !enabled
    else -> true
  }
  val matches = entries.filter { entry ->
    val a = entry.action
    (if (filter == "Quarantined") entry.failure != null else accepts(true, entry.enabled || ActionStore.pending(a))) && listOf(a.title, a.id, a.operation, a.label).any { it.contains(query.trim(), true) }
  }.sortedWith(compareByDescending<InstalledAction> { it.pinned }.thenBy { if (byName) it.action.title.lowercase() else "" })
  val showBuiltin = filter != "Quarantined" && accepts(builtinState > 0, builtinState == 2) &&
    "Quick Scene dev.ondalira.samples.quickscene bookmark".contains(query.trim(), true)
  if (showBuiltin) {
    PluginCard("Quick Scene", "Built-in", when {
      builtinState == 0 -> "Available"
      builtinState == 1 -> "Disabled"
      paused -> "Paused"
      else -> "Active"
    }, builtinState == 2 && !paused, open = builtinOpen)
  }
  val recipes = remember {
    listOf(
      PlayerAction(1, "clock", "Show minutes and seconds", "Elapsed", "javascript", TimeScript.SAMPLE),
      PlayerAction(1, "study-note", "Mark for revision", "Review", "bookmark"),
      PlayerAction(1, "elapsed", "Show elapsed seconds", "Elapsed", "timestamp"),
      PlayerAction(1, "intro-start", "Mark intro start", "Intro start", "bookmark"),
      PlayerAction(1, "intro-end", "Mark intro end", "Intro end", "bookmark"),
    )
  }
  val available = recipes.filter { sample ->
    filter == "Discover" && entries.none { it.action.id == sample.id } &&
      listOf(sample.title, sample.operation, sample.id, "Ondalira").any { it.contains(query.trim(), true) }
  }
  if (filter == "Discover") {
    CatalogPanel(query, entries) { action, catalog ->
      publisher = catalog.signer
      version = catalog.revision
      rollback = false
      fileInfo = "Verified publisher key · " + catalog.signer
      review = Json.encodeToString(action)
    }
    AppSecondaryText("Offline examples — tap one to review its permissions and source.")
  }
  available.forEach { sample ->
    PluginCard(sample.title, "Ondalira · " + sample.operation, "Available", false) {
      localReview()
      fileInfo = "Included example · Ondalira"
      review = Json.encodeToString(sample)
    }
  }
  if (filter != "Discover" && matches.isEmpty() && !showBuiltin && available.isEmpty()) {
    AppNotice(
      if (query.isBlank()) {
        "No plugins in this view. Select All to browse everything."
      } else {
        "No plugins match your search."
      },
    )
  }
  matches.forEach { entry ->
    val a = entry.action
    PluginCard(a.title, (if (entry.pinned) "Pinned · " else "") + if (a.script) "JavaScript" else if (a.writes) "Bookmark" else "Timestamp",
      when {
        entry.failure != null -> "Quarantined"
        paused -> "Paused"
        ActionStore.pending(a) -> "One use"
        entry.enabled -> "Active"
        else -> "Disabled"
      }, (entry.enabled || ActionStore.pending(a)) && !paused) { details = a.id }
  }
  entries.firstOrNull { it.action.id == details }?.let { entry ->
    val a = entry.action
    PluginDetails(a.title, if (entry.signer == null) "Local action  ·  API 1" else "Signed · Revision " + entry.revision, { details = null }) {
      entry.signer?.let {
        PluginHashText("Publisher key (SHA-256)", it)
        AppSecondaryText("Exports are unsigned copies.")
      }
      AppKeyValue("Action ID", a.id, monospace = true)
      Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
          "RUNS IN · PLAYER → CHAPTERS",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
          color = MaterialTheme.colorScheme.primary,
        )
        AppBulletList(
          "On tap" to
            if (a.writes) {
              "Reads the playback time and saves a bookmark."
            } else {
              "Shows the elapsed time without writing to your library."
            },
        )
      }
      entry.failure?.let { AppNotice(it, error = true) }
      PluginAccess(entry.enabled, paused) {
        save(entries.map { if (it == entry) entry.copy(enabled = !entry.enabled, failure = null) else it })
        PluginActivityLog.record(context, a.id, if (!entry.enabled) "enabled" else "disabled", "Access toggled")
      }
      var sampleSeconds by rememberSaveable(a.id) { mutableIntStateOf(42) }
      Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        Column(
          Modifier.fillMaxWidth().padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
              "Test with Sample Time",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitleSmall,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              "Preview only — nothing is saved.",
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
          AppSlider(value = sampleSeconds.toFloat(), onValueChange = { sampleSeconds = it.toInt() }, valueRange = 0f..600f)
          if (a.script) {
            var result by remember(a) { mutableStateOf("") }
            var running by remember(a) { mutableStateOf(false) }
            val testScope = rememberCoroutineScope()
            AppCodeBlock(
              title = "Action source",
              code = a.source.orEmpty(),
              language = "JavaScript",
              maxHeight = 200.dp,
            )
            TextButton(enabled = !running && !paused, onClick = {
              running = true
              val ms = sampleSeconds * 1000L
              testScope.launch {
                try { result = TimeScript.run(context, a, ms) }
                catch (e: CancellationException) { throw e }
                catch (e: Exception) { result = TimeScript.reason(e) }
                finally { running = false }
              }
            }) { Text(if (running) "Running…" else "Run with " + sampleSeconds + "s") }
            if (result.isNotBlank()) AppNotice(result)
          } else {
            AppKeyValue("Preview", a.render(sampleSeconds * 1000L))
          }
        }
      }
      if (!entry.enabled && !paused && entry.failure == null) {
        val pending = ActionStore.pending(a)
        OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
          if (pending) ActionStore.revokeOnce(a) else ActionStore.grantOnce(a)
        }) { Text(if (pending) "Revoke single use" else "Allow once") }
        AppSecondaryText("Expires after one tap in Chapters, when plugins are paused, or when the app process closes.")
      }
      FilterChip(colors = pluginChipColors(), selected = entry.pinned, onClick = {
        save(entries.map { if (it == entry) entry.copy(pinned = !entry.pinned) else it })
      }, label = { Text(if (entry.pinned) "Pinned in Chapters" else "Pin in Chapters") })
      PluginGroup("Manage action") {
            PluginRow(if (entry.signer == null) "Edit action" else "Fork action", Icons.RoundedFilled.Edit, !busy) {
              details = null
              editingId = if (entry.signer == null) a.id else null
              id = if (entry.signer == null) a.id else ""
              title = a.title
              label = a.label
              scripted = a.script
              source = a.source ?: TimeScript.SAMPLE
              writes = a.writes
              editor = true
            }
            entry.previous?.let { older ->
              PluginRow("Roll back", Icons.RoundedFilled.Refresh, !busy) {
                details = null
                editingId = a.id
                publisher = entry.signer
                version = entry.previousRevision
                rollback = true
                fileInfo = "Previous installed version"
                review = Json.encodeToString(older)
              }
            }
            PluginRow("Export JSON", Icons.RoundedFilled.FileUpload, !busy) {
              bundle = false
              export = Json.encodeToString(a)
              create.launch(a.id + ".json")
            }
            PluginRow("Export VQP package", Icons.RoundedFilled.FileUpload, !busy) {
              bundle = true
              export = Json.encodeToString(a)
              create.launch(a.id + ".vqp")
            }
      }
      PluginRow("Remove action", Icons.RoundedFilled.Delete, !busy, destructive = true) { details = null; remove = entry }
    }
  }
}
