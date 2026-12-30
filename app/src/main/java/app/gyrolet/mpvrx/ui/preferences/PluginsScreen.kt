// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import app.gyrolet.mpvrx.ui.theme.OndaliraControls
import app.gyrolet.mpvrx.ui.theme.AppShapeScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.gyrolet.mpvrx.BuildConfig
import app.gyrolet.mpvrx.R
import app.gyrolet.mpvrx.preferences.AdvancedPreferences
import app.gyrolet.mpvrx.preferences.AppearancePreferences
import app.gyrolet.mpvrx.preferences.BackupInputStream
import app.gyrolet.mpvrx.preferences.preference.collectAsState
import app.gyrolet.mpvrx.presentation.components.AppAlertDialog as AlertDialog
import app.gyrolet.mpvrx.presentation.components.AppDialogTextButton as TextButton
import app.gyrolet.mpvrx.presentation.components.AppTextField
import app.gyrolet.mpvrx.ui.components.AppToast
import app.gyrolet.mpvrx.ui.components.IconSwitch
import app.gyrolet.mpvrx.ui.icons.Icon
import app.gyrolet.mpvrx.ui.icons.Icons
import app.gyrolet.mpvrx.ui.lua.resolveLuaScriptsDir
import app.gyrolet.mpvrx.ui.utils.LocalBackStack
import app.gyrolet.mpvrx.ui.utils.navigateTo
import app.gyrolet.mpvrx.ui.utils.popSafely
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject

// Only the reviewed sample has a native equivalent. Never evaluate imported source.
internal object QuickScene {
  const val HASH = "6898ae0dfef020da4c49df2642a32d65447f8c8b09cee7bc7df6a315327e59bf"
  fun prefs(context: Context) = context.getSharedPreferences("ondalira_extensions", Context.MODE_PRIVATE)
  fun enabled(context: Context) = prefs(context).let { it.getInt(HASH, 0) == 2 && !it.getBoolean("paused", false) }
  fun recipe(context: Context): SceneRecipe =
    runCatching {
      Json.decodeFromString<SceneRecipe>(prefs(context).getString("scene_recipe", null) ?: "{}")
    }.getOrDefault(SceneRecipe())
}

private val sceneRecipeJson = Json { encodeDefaults = true }

private data class PendingScriptImport(
  val fileName: String,
  val bytes: ByteArray,
  val sha256: String,
  val sourcePreview: String,
  val origin: String,
)

private data class PendingBundleV2Import(
  val bundle: InstalledBundleV2,
  val archiveBytes: ByteArray,
)

@Serializable
object PluginsScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val stack = LocalBackStack.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val appearance = koinInject<AppearancePreferences>()
    val advanced = koinInject<AdvancedPreferences>()
    val shortcut by appearance.showPluginsShortcut.collectAsState()
    val mpvConfStorageUri by advanced.mpvConfStorageUri.collectAsState()

    var activeTab by rememberSaveable { mutableIntStateOf(0) } // 0=Installed, 1=Import & Discover, 2=Developer, 3=Recovery
    var query by rememberSaveable { mutableStateOf("") }
    var paused by remember { mutableStateOf(QuickScene.prefs(context).getBoolean("paused", false)) }
    var state by remember { mutableIntStateOf(QuickScene.prefs(context).getInt(QuickScene.HASH, 0)) }
    var builtinDetails by rememberSaveable { mutableStateOf(false) }
    var reviewQuickScene by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var statusMessage by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    var bundles by remember { mutableStateOf(PluginBundleV2Store.all(context)) }
    var selectedBundle by remember { mutableStateOf<InstalledBundleV2?>(null) }
    var pendingBundle by remember { mutableStateOf<PendingBundleV2Import?>(null) }
    var pendingScript by remember { mutableStateOf<PendingScriptImport?>(null) }
    var pendingApi1Action by remember { mutableStateOf<Pair<PlayerAction, String>?>(null) }
    var urlDialogOpen by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }
    var guideOpen by rememberSaveable { mutableStateOf(false) }
    var logsVersion by remember { mutableIntStateOf(0) }
    val logs = remember(logsVersion) { PluginActivityLog.read(context) }

    var recipe by remember { mutableStateOf(QuickScene.recipe(context)) }
    var recipeEditor by rememberSaveable { mutableStateOf(false) }
    var recipeLabel by rememberSaveable { mutableStateOf(recipe.label) }
    var reviewedRecipe by remember { mutableStateOf<SceneRecipe?>(null) }
    var recipeBusy by remember { mutableStateOf(false) }
    var recipeError by remember { mutableStateOf(false) }

    fun saveRecipe(next: SceneRecipe) {
      QuickScene.prefs(context).edit().putString("scene_recipe", sceneRecipeJson.encodeToString(SceneRecipe.serializer(), next)).apply()
      recipe = next
      recipeError = false
    }

    fun changeQuickScene(next: Int) {
      QuickScene.prefs(context).edit().putInt(QuickScene.HASH, next).apply()
      builtinDetails = next != 0
      state = next
      reviewQuickScene = false
      failed = false
      PluginActivityLog.record(context, "dev.ondalira.samples.quickscene", "state_change", "state=$next")
      logsVersion++
    }

    fun inspectBytes(rawName: String, bytes: ByteArray, origin: String) {
      val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
      val digest = PluginPlatformV2.sha256Hex(bytes)

      // 1) Quick Scene exact reference bundle check
      if (digest == QuickScene.HASH) {
        reviewQuickScene = true
        builtinDetails = true
        failed = false
        statusMessage = "Recognized official Quick Scene bundle."
        return
      }

      // 2) Standalone legacy mpv script (.lua / .js / .mjs)
      if (ext in setOf("lua", "js", "mjs") && bytes.firstOrNull() != '{'.code.toByte()) {
        runCatching {
          require(bytes.size in 1..PluginPlatformV2.MAX_SCRIPT_BYTES) {
            "Script exceeds ${PluginPlatformV2.MAX_SCRIPT_BYTES / 1024} KiB limit."
          }
          val safeName = PluginPlatformV2.sanitizeScriptFilename(rawName)
          val text = bytes.decodeToString(throwOnInvalidSequence = true)
          PendingScriptImport(safeName, bytes, digest, text.take(2000), origin)
        }.onSuccess {
          pendingScript = it
          failed = false
        }.onFailure { err ->
          failed = true
          statusMessage = err.message ?: "Invalid script file."
        }
        return
      }

      // 3) Try strict API 1 ActionPackage (.vqp / .json) first
      val api1 = runCatching { ActionPackage.read(bytes) }.getOrNull()
      if (api1 != null) {
        pendingApi1Action = api1 to "$origin · ${bytes.size} bytes\nSHA-256 · $digest"
        failed = false
        return
      }

      // 4) Try full Section 14.4 V2 manifest bundle (.vqp / .zip)
      PluginPlatformV2.inspectBundleArchive(bytes, origin).onSuccess { inspected ->
        pendingBundle = PendingBundleV2Import(inspected, bytes)
        failed = false
      }.onFailure { err ->
        failed = true
        statusMessage = "Rejected: ${err.message ?: "invalid plugin package"}"
        PluginActivityLog.record(context, rawName.take(40), "import_rejected", err.message ?: "invalid")
        logsVersion++
      }
    }

    val unifiedPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          busy = true
          statusMessage = ""
          failed = false
          scope.launch {
            try {
              val (name, bytes) =
                withContext(Dispatchers.IO) {
                  var displayName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                  context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                  }
                  val data =
                    checkNotNull(context.contentResolver.openInputStream(uri)).use {
                      BackupInputStream(it, PluginPlatformV2.MAX_BUNDLE_ZIP_BYTES.toLong()).readBytes()
                    }
                  displayName to data
                }
              inspectBytes(name, bytes, "Local file ($name)")
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (e: Exception) {
              failed = true
              statusMessage = "Import failed: ${e.message ?: "unreadable file"}"
            } finally {
              busy = false
            }
          }
        }
      }

    val recipeImport =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          recipeBusy = true
          scope.launch {
            try {
              val candidate =
                withContext(Dispatchers.IO) {
                  val data =
                    checkNotNull(context.contentResolver.openInputStream(uri)).use {
                      BackupInputStream(it, SceneRecipe.MAX_BYTES.toLong()).readBytes()
                    }
                  sceneRecipeJson.decodeFromString(SceneRecipe.serializer(), data.decodeToString(throwOnInvalidSequence = true))
                }
              recipeError = false
              reviewedRecipe = candidate
            } catch (cancelled: CancellationException) {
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

    val recipeExport =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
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
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (_: Exception) {
              recipeError = true
            } finally {
              recipeBusy = false
            }
          }
        }
      }

    // ── Review Dialog: Remote Plugin URL Import ────────────────────────────
    if (urlDialogOpen) {
      AlertDialog(
        onDismissRequest = { urlDialogOpen = false },
        title = { Text("Import Plugin from URL") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              "Enter a clean HTTPS raw.githubusercontent.com URL ending in .vqp, .json, .lua, .js, or .mjs. Redirects are blocked and packages always install disabled for review.",
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurfaceVariant,
            )
            AppTextField(
              value = urlInput,
              onValueChange = { urlInput = it.trim().take(512) },
              label = { Text("HTTPS GitHub Raw URL") },
              singleLine = true,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        },
        confirmButton = {
          TextButton(
            enabled = PluginPlatformV2.isValidSinglePluginUrl(urlInput) && !busy,
            onClick = {
              val targetUrl = urlInput.trim()
              urlDialogOpen = false
              busy = true
              statusMessage = ""
              scope.launch {
                val fetched = withContext(Dispatchers.IO) { PluginPlatformV2.fetchRemoteFile(targetUrl) }
                busy = false
                fetched.onSuccess { bytes ->
                  inspectBytes(targetUrl.substringAfterLast('/'), bytes, "GitHub raw URL")
                }.onFailure { err ->
                  failed = true
                  statusMessage = "URL import rejected: ${err.message}"
                }
              }
            },
          ) { Text("Fetch & Review") }
        },
        dismissButton = { TextButton(onClick = { urlDialogOpen = false }) { Text("Cancel") } },
      )
    }

    // ── Review Dialog: API 1 Sandboxed Action Package ──────────────────────
    pendingApi1Action?.let { (action, info) ->
      AlertDialog(
        onDismissRequest = { pendingApi1Action = null },
        scrollableBody = true,
        title = { Text("Review API 1 Plugin") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(action.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(info, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            Text("Operation: ${action.operation}  ·  ID: ${action.id}", style = MaterialTheme.typography.bodySmall)
            if (action.script) {
              Text(
                "Runs inside AndroidX JavaScriptSandbox (32 MiB heap · 750 ms timeout · 512 B return cap). Review source before enabling:",
                style = MaterialTheme.typography.bodySmall,
                color = cs.primary,
              )
              Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerHigh) {
                Text(action.source.orEmpty(), style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(10.dp))
              }
            }
            Text("Installs DISABLED by default. No silent activation.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
          }
        },
        confirmButton = {
          TextButton(onClick = {
            val current = ActionStore.all(context)
            val existing = current.firstOrNull { it.action.id == action.id }
            val next =
              if (existing == null && current.size < 24) {
                current + InstalledAction(action, enabled = false)
              } else if (existing != null && existing.signer == null) {
                current.map { if (it == existing) it.replace(action) else it }
              } else {
                current
              }
            ActionStore.save(context, next)
            PluginActivityLog.record(context, action.id, "installed", "API 1 (${action.operation}) disabled")
            logsVersion++
            pendingApi1Action = null
            activeTab = 0
            statusMessage = "Installed '${action.title}' (disabled). Enable or Allow once to use in Chapters."
          }) { Text("Install Disabled") }
        },
        dismissButton = { TextButton(onClick = { pendingApi1Action = null }) { Text("Cancel") } },
      )
    }

    // ── Review Dialog: V2 Multi-File .vqp Bundle (Section 14.4) ────────────
    pendingBundle?.let { candidate ->
      val m = candidate.bundle.manifest
      AlertDialog(
        onDismissRequest = { pendingBundle = null },
        scrollableBody = true,
        title = { Text("Review Plugin Bundle") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(m.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("${m.id}  ·  v${m.version}  ·  ${m.runtime}", style = MaterialTheme.typography.labelSmall, color = cs.primary)
            Text("Source: ${candidate.bundle.sourceLabel}  ·  ${candidate.bundle.sizeBytes} bytes", style = MaterialTheme.typography.bodySmall)
            SelectionContainer {
              Text("SHA-256: ${candidate.bundle.sha256}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            Text("Files (${candidate.bundle.files.size}): ${candidate.bundle.files.joinToString()}", style = MaterialTheme.typography.bodySmall)
            Text(
              "Requested Permissions (${m.permissions.size}): ${if (m.permissions.isEmpty()) "None" else m.permissions.joinToString()}",
              style = MaterialTheme.typography.bodySmall,
              color = cs.onSurface,
            )
            if (m.allowedDomains.isNotEmpty()) {
              Text("Allowed Domains: ${m.allowedDomains.joinToString()}", style = MaterialTheme.typography.bodySmall)
            }
            Text("Entry Preview (${m.entry}):", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
              Text(
                candidate.bundle.entryPreview,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(10.dp),
              )
            }
            Text("Installs DISABLED with permissions set to Deny.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
          }
        },
        confirmButton = {
          TextButton(onClick = {
            bundles = PluginBundleV2Store.install(context, candidate.bundle, candidate.archiveBytes)
            logsVersion++
            pendingBundle = null
            activeTab = 0
            statusMessage = "Installed bundle '${m.name}' (disabled, permissions denied)."
          }) { Text("Install Disabled") }
        },
        dismissButton = { TextButton(onClick = { pendingBundle = null }) { Text("Cancel") } },
      )
    }

    // ── Review Dialog: Legacy mpv .lua / .js / .mjs Script Import ──────────
    pendingScript?.let { candidate ->
      AlertDialog(
        onDismissRequest = { pendingScript = null },
        scrollableBody = true,
        title = { Text("Import Legacy mpv Script") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(candidate.fileName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Source: ${candidate.origin}  ·  ${candidate.bytes.size} bytes", style = MaterialTheme.typography.bodySmall)
            SelectionContainer {
              Text("SHA-256: ${candidate.sha256}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
            }
            Text(
              "Trust warning: Legacy mpv Lua/JS scripts run inside libmpv outside the Ondalira JS sandbox. Only import scripts you trust and enable them separately in Developer → Legacy Scripts.",
              style = MaterialTheme.typography.bodySmall,
              color = cs.error,
            )
            Surface(shape = RoundedCornerShape(12.dp), color = cs.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
              Text(candidate.sourcePreview, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace, modifier = Modifier.padding(10.dp))
            }
          }
        },
        confirmButton = {
          TextButton(onClick = {
            scope.launch {
              val destResult =
                withContext(Dispatchers.IO) {
                  runCatching {
                    if (mpvConfStorageUri.isNotBlank()) {
                      val scriptsDoc =
                        resolveLuaScriptsDir(context, mpvConfStorageUri)
                          ?: error("Cannot resolve scripts folder. Configure mpv.conf folder in Advanced.")
                      val existing = scriptsDoc.listFiles().firstOrNull { it.isFile && it.name == candidate.fileName }
                      val targetDoc =
                        existing
                          ?: scriptsDoc.createFile("application/octet-stream", candidate.fileName)
                          ?: error("Could not create ${candidate.fileName} in scripts folder.")
                      checkNotNull(context.contentResolver.openOutputStream(targetDoc.uri, "wt")).use { out ->
                        out.write(candidate.bytes)
                      }
                      targetDoc.name ?: candidate.fileName
                    } else {
                      val scriptsDir = File(context.filesDir, "scripts").apply { mkdirs() }
                      val dest = File(scriptsDir, candidate.fileName)
                      dest.writeBytes(candidate.bytes)
                      dest.name
                    }
                  }
                }
              pendingScript = null
              destResult.onSuccess { savedName ->
                PluginActivityLog.record(context, savedName, "script_imported", "Copied disabled to scripts/")
                logsVersion++
                statusMessage = "Saved '$savedName' to scripts/. Enable it explicitly under Developer → Legacy mpv Scripts."
                failed = false
              }.onFailure { err ->
                failed = true
                statusMessage = "Script copy failed: ${err.message}"
              }
            }
          }) { Text("Save to scripts/") }
        },
        dismissButton = { TextButton(onClick = { pendingScript = null }) { Text("Cancel") } },
      )
    }

    if (recipeEditor) {
      val preview = runCatching { SceneRecipe(label = recipeLabel.trim()) }.getOrNull()
      AlertDialog(
        onDismissRequest = { recipeEditor = false },
        title = { Text(stringResource(R.string.ond_recipe_edit)) },
        text = {
          Column {
            AppTextField(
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
        dismissButton = { TextButton(onClick = { recipeEditor = false }) { Text(stringResource(R.string.generic_cancel)) } },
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
        dismissButton = { TextButton(onClick = { reviewedRecipe = null }) { Text(stringResource(R.string.generic_cancel)) } },
      )
    }

    // ── Premium Plugin Developer Guide Dialog ──────────────────────────────
    if (guideOpen) {
      PluginGuideDialog(onDismiss = { guideOpen = false })
    }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      topBar = {
        SettingsTopAppBar(title = stringResource(R.string.ond_plugins), onBack = { stack.popSafely() })
      },
    ) { padding ->
      Column(
        Modifier
          .fillMaxSize()
          .settingsScaffoldPadding(padding)
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val glass = app.gyrolet.mpvrx.ui.theme.LocalSoftGlassActive.current
        // Ref #4 4-column segmented icon+label bar: Installed | Discover | Dev | Recovery
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(elevated = false, glass = glass),
          border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            listOf(
              "Installed" to Icons.RoundedFilled.CheckCircle,
              "Discover" to Icons.RoundedFilled.FileDownload,
              "Developer" to Icons.RoundedFilled.Code,
              "Recovery" to Icons.RoundedFilled.Settings,
            ).forEachIndexed { idx, (label, icon) ->
              val selected = activeTab == idx
              Surface(
                onClick = { activeTab = idx },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) cs.primary else Color.Transparent,
                contentColor = if (selected) cs.onPrimary else cs.onSurfaceVariant,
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
                    softWrap = false,
                  )
                }
              }
            }
          }
        }

        // Compact 1-line platform strip with 1-tap Developer Guide button
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            "Sandboxed JS · V2 .vqp · Legacy scripts",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
            modifier = Modifier.weight(1f),
          )
          Surface(
            onClick = { guideOpen = true },
            shape = androidx.compose.foundation.shape.CircleShape,
            color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
            border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(Icons.RoundedFilled.Info, null, Modifier.size(14.dp), tint = cs.primary)
              Text("Guide", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = cs.primary)
            }
          }
        }

        // Primary Import Bar — visible across Installed and Import tabs
        if (activeTab == 0 || activeTab == 1) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
              onClick = { if (!busy) unifiedPicker.launch(arrayOf("*/*")) },
              enabled = !busy,
              shape = RoundedCornerShape(14.dp),
              color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
              border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.FileDownload, null, Modifier.size(17.dp), tint = cs.primary)
                Text("Import Plugin", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
              }
            }
            Surface(
              onClick = {
                if (!busy) {
                  urlInput = ""
                  urlDialogOpen = true
                }
              },
              enabled = !busy,
              shape = RoundedCornerShape(14.dp),
              color = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
              border = app.gyrolet.mpvrx.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.Language, null, Modifier.size(17.dp), tint = cs.tertiary)
                Text("From URL", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
              }
            }
          }
        }

        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (statusMessage.isNotBlank()) {
          Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (failed) cs.errorContainer.copy(alpha = 0.35f) else cs.surfaceContainerHigh,
            border = BorderStroke(0.8.dp, if (failed) cs.error.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.28f)),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Text(
              statusMessage,
              style = MaterialTheme.typography.bodySmall,
              color = if (failed) cs.error else cs.onSurface,
              modifier = Modifier.padding(12.dp),
            )
          }
        }

        when (activeTab) {
          // ── TAB 0: INSTALLED ───────────────────────────────────────────
          0 -> {
            ActionStudio(
              query = query,
              searchChanged = { query = it },
              paused = paused,
              toggle = {
                paused = it
                if (it) ActionStore.clearTemporary()
                QuickScene.prefs(context).edit().putBoolean("paused", it).apply()
                PluginActivityLog.record(context, "host", if (it) "paused_all" else "resumed_all", "Global kill switch")
                logsVersion++
              },
              builtinState = state,
              builtinOpen = { builtinDetails = true },
            )

            // V2 Imported Multi-File Bundles
            val filteredBundles =
              bundles.filter {
                val q = query.trim().lowercase()
                q.isEmpty() ||
                  it.manifest.name.lowercase().contains(q) ||
                  it.manifest.id.lowercase().contains(q) ||
                  it.manifest.runtime.lowercase().contains(q)
              }
            if (filteredBundles.isNotEmpty()) {
              PreferenceSectionHeader(title = "Imported V2 Plugin Bundles (${filteredBundles.size})", topPadding = 6.dp)
              filteredBundles.forEach { b ->
                val statusLabel =
                  when {
                    b.lastError != null && b.failureCount >= 3 -> "Quarantined"
                    paused -> "Paused"
                    b.enabled -> "Active · ${b.grantScope}"
                    else -> "Disabled"
                  }
                PluginCard(b.manifest.name, "${b.manifest.runtime} · v${b.manifest.version}", statusLabel, b.enabled && !paused) {
                  selectedBundle = b
                }
              }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
              Text("Show shortcut in folder toolbar", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
              IconSwitch(checked = shortcut, onCheckedChange = { appearance.showPluginsShortcut.set(it) })
            }
          }

          // ── TAB 1: IMPORT & DISCOVER ───────────────────────────────────
          1 -> {
            val api1Entries = remember(ActionStore.generation) { ActionStore.all(context) }
            CatalogPanel(query, api1Entries) { action, catalog ->
              pendingApi1Action = action to "Verified publisher · ${catalog.signer}\nRevision ${catalog.revision}"
            }
            PluginGroup("Install Requirements & Contract") {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("• API 1 Action (.vqp ≤ 8 KB / .json ≤ 4 KB): Runs sandboxed in JavaScriptSandbox.", style = MaterialTheme.typography.bodySmall)
                Text("• V2 Bundle (.vqp / .zip ≤ 512 KB): Requires manifest.json + entry module (js-module, lua-restricted, theme-json, recipe-json, wasm). Executable binaries (.so/.dex/.apk/.jar/.sh) are strictly blocked.", style = MaterialTheme.typography.bodySmall)
                Text("• Legacy Scripts (.lua / .js / .mjs ≤ 128 KB): Saved to scripts/ for explicit activation in Developer → Legacy Scripts.", style = MaterialTheme.typography.bodySmall)
              }
            }
          }

          // ── TAB 2: DEVELOPER & LEGACY SCRIPTS ──────────────────────────
          2 -> {
            PluginGroup("Legacy mpv Scripts & Config (Separate Trust Zone)") {
              PluginRow("Lua & JS Scripts Manager", Icons.RoundedFilled.Code) { stack.navigateTo(LuaScriptsScreen) }
              HorizontalDivider(Modifier.padding(horizontal = 16.dp))
              PluginRow("Script Editor", Icons.RoundedFilled.Edit) { stack.navigateTo(LuaScriptEditorScreen(scriptName = null)) }
              HorizontalDivider(Modifier.padding(horizontal = 16.dp))
              PluginRow("mpv.conf Editor", Icons.RoundedFilled.Settings) { stack.navigateTo(ConfigEditorScreen(ConfigEditorScreen.ConfigType.MPV_CONF)) }
              HorizontalDivider(Modifier.padding(horizontal = 16.dp))
              PluginRow("input.conf Editor", Icons.RoundedFilled.Settings) { stack.navigateTo(ConfigEditorScreen(ConfigEditorScreen.ConfigType.INPUT_CONF)) }
            }
            PluginGroup("Runtime Compatibility Matrix (Host API 1)") {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("• API 1 JavaScript Sandbox: Supported (AndroidX JavaScriptSandbox, 32 MiB heap, 750 ms deadline, 512 B return cap)", style = MaterialTheme.typography.bodySmall)
                Text("• Signed Action Catalogs: Supported (RSA-3072 SHA256withRSA, pinned SHA-256 fingerprint, anti-downgrade)", style = MaterialTheme.typography.bodySmall)
                Text("• V2 Chapters: bookmark recipes and sandboxed onPosition modules. Archive validation (zip-slip, bomb, collision, binary payload rejection)", style = MaterialTheme.typography.bodySmall)
                Text("• Legacy mpv Lua / JS: Supported (outside sandbox — explicit user enable required)", style = MaterialTheme.typography.bodySmall)
                Text("• TypeScript / Lua-SDK / WASM / AIDL Companion: Starter SDK contracts shipped under sdk/samples/", style = MaterialTheme.typography.bodySmall)
              }
            }
          }

          // ── TAB 3: RECOVERY & ACTIVITY LOGS ────────────────────────────
          else -> {
            val quarantinedApi1 = remember(ActionStore.generation) { ActionStore.all(context).filter { it.failure != null } }
            val quarantinedV2 = bundles.filter { it.failureCount >= 3 || it.lastError != null }

            Surface(
              shape = RoundedCornerShape(20.dp),
              color = cs.surfaceContainer,
              border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.28f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Safe Mode & Emergency Controls", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(
                  "Pause every extension, revoke temporary single-use grants, and disable all V2 bundles without deleting installed packages.",
                  style = MaterialTheme.typography.bodySmall,
                  color = cs.onSurfaceVariant,
                )
                Button(
                  onClick = {
                    paused = true
                    ActionStore.clearTemporary()
                    QuickScene.prefs(context).edit().putBoolean("paused", true).apply()
                    bundles = PluginBundleV2Store.pauseAll(context)
                    logsVersion++
                    statusMessage = "Safe Mode engaged: all plugins paused and temporary grants revoked."
                  },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Disable All Plugins (Safe Mode)") }
                OutlinedButton(
                  onClick = {
                    val report =
                      PluginPlatformV2.redactDiagnostics(
                        appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        abi = Build.SUPPORTED_ABIS.joinToString(","),
                        apiLevel = Build.VERSION.SDK_INT,
                        actions = ActionStore.all(context),
                        bundles = bundles,
                        logs = logs,
                      )
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("Ondalira Plugin Diagnostics", report))
                    AppToast.makeText(context, "Redacted plugin diagnostics copied", AppToast.LENGTH_SHORT).show()
                  },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Copy Redacted Diagnostics") }
              }
            }

            PluginGroup("Quarantined Plugins (${quarantinedApi1.size + quarantinedV2.size})") {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (quarantinedApi1.isEmpty() && quarantinedV2.isEmpty()) {
                  Text("Zero quarantined plugins — everything healthy.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                } else {
                  quarantinedApi1.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(entry.action.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(entry.failure.orEmpty(), style = MaterialTheme.typography.bodySmall, color = cs.error)
                      }
                      TextButton(onClick = {
                        ActionStore.save(context, ActionStore.all(context).filterNot { it.action.id == entry.action.id })
                        PluginActivityLog.record(context, entry.action.id, "removed_quarantined", "Removed without loading")
                        logsVersion++
                      }) { Text("Remove") }
                    }
                  }
                  quarantinedV2.forEach { b ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                      Column(modifier = Modifier.weight(1f)) {
                        Text(b.manifest.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(b.lastError ?: "Exceeded failure threshold", style = MaterialTheme.typography.bodySmall, color = cs.error)
                      }
                      TextButton(onClick = {
                        bundles = PluginBundleV2Store.uninstall(context, b.manifest.id, deleteData = true)
                        logsVersion++
                      }) { Text("Remove") }
                    }
                  }
                }
              }
            }

            PluginGroup("Activity Log (${logs.size})") {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (logs.isEmpty()) {
                  Text("No plugin events recorded yet.", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                } else {
                  val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                  logs.take(30).forEach { ev ->
                    Text(
                      "[${fmt.format(Date(ev.timestampMs))}] ${ev.pluginId} · ${ev.action}: ${ev.detail}",
                      style = MaterialTheme.typography.bodySmall,
                      fontFamily = FontFamily.Monospace,
                      maxLines = 2,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }
                  OutlinedButton(
                    onClick = {
                      PluginActivityLog.clear(context)
                      logsVersion++
                    },
                    shape = RoundedCornerShape(50),
                  ) { Text("Clear Log") }
                }
              }
            }
          }
        }

        // ── V2 Bundle Details Modal ────────────────────────────────────────
        selectedBundle?.let { b ->
          PluginDetails(
            title = b.manifest.name,
            subtitle = "${b.manifest.id}  ·  v${b.manifest.version}  ·  ${b.manifest.runtime}",
            dismiss = { selectedBundle = null },
          ) {
            val executable = BundleActions.supported(b.manifest)
            Text(
              if (executable) "Player → Chapters · " + b.manifest.actions.joinToString(" · ") { it.title }
              else "Inspection only · This runtime or permission set cannot run in Chapters.",
            )
            PluginGroup("Permission Grant Scope") {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf("Deny", "Allow once", "While enabled", "Always").forEach { scopeOpt ->
                  FilterChip(
                    colors = OndaliraControls.filterColors(),
                    shape = AppShapeScale.medium,
                    enabled = scopeOpt == "Deny" || (executable && b.failureCount < 3),
                    selected = b.grantScope == scopeOpt,
                    onClick = {
                      val updated = b.copy(grantScope = scopeOpt, enabled = scopeOpt != "Deny")
                      val next = bundles.map { if (it.manifest.id == b.manifest.id) updated else it }
                      PluginBundleV2Store.saveAll(context, next)
                      bundles = next
                      selectedBundle = updated
                      PluginActivityLog.record(context, b.manifest.id, "grant_scope", scopeOpt)
                      logsVersion++
                    },
                    label = { Text(scopeOpt) },
                  )
                }
              }
            }
            PluginGroup("Manifest & Integrity") {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Source: ${b.sourceLabel}", style = MaterialTheme.typography.bodySmall)
                Text("Host API: ${b.manifest.hostApi.min}..${b.manifest.hostApi.max}", style = MaterialTheme.typography.bodySmall)
                Text("Files: ${b.files.joinToString()}", style = MaterialTheme.typography.bodySmall)
                Text("Permissions: ${b.manifest.permissions.ifEmpty { listOf("None") }.joinToString()}", style = MaterialTheme.typography.bodySmall)
                SelectionContainer {
                  Text("SHA-256: ${b.sha256}", style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
              }
            }
            PluginGroup("Entry Preview (${b.manifest.entry})") {
              SelectionContainer {
                Text(
                  b.entryPreview,
                  style = MaterialTheme.typography.bodySmall,
                  fontFamily = FontFamily.Monospace,
                  modifier = Modifier.padding(14.dp).heightIn(max = 220.dp),
                )
              }
            }
            PluginRow("Uninstall bundle & delete data", Icons.RoundedFilled.Delete, destructive = true) {
              bundles = PluginBundleV2Store.uninstall(context, b.manifest.id, deleteData = true)
              logsVersion++
              selectedBundle = null
            }
          }
        }

        // ── Built-in Quick Scene Details Modal ─────────────────────────────
        if ((reviewQuickScene || builtinDetails) && !recipeEditor && reviewedRecipe == null) {
          PluginDetails(
            "Quick Scene",
            "Built-in  ·  1.0.0  ·  API 1",
            {
              reviewQuickScene = false
              builtinDetails = false
            },
          ) {
            Text(
              "Save the current playback time as a bookmark from Player → Chapters.",
              style = MaterialTheme.typography.bodyMedium,
              color = cs.onSurfaceVariant,
            )
            if (recipeError) Text(stringResource(R.string.ond_recipe_error), color = cs.error)
            if (state == 0) {
              Button(shape = AppShapeScale.large, modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { changeQuickScene(1) }) {
                Text(stringResource(if (reviewQuickScene) R.string.ond_confirm else R.string.ond_builtin))
              }
            } else {
              PluginAccess(state == 2, paused) { changeQuickScene(if (state == 2) 1 else 2) }
              PluginGroup("Bookmark preset") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                  Text("Preview at 00:42", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                  Text(recipe.bookmarkTitle(42000), style = MaterialTheme.typography.titleMedium, color = cs.primary)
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
              if (technical) {
                SelectionContainer {
                  Text(
                    "Native action · No scripts\ndev.ondalira.samples.quickscene\nLocal package checksum (SHA-256)\n${QuickScene.HASH}",
                    modifier = Modifier.padding(16.dp),
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                  )
                }
              }
            }
            if (state > 0) {
              var confirm by remember { mutableStateOf(false) }
              PluginRow("Uninstall Quick Scene", Icons.RoundedFilled.Delete, !recipeBusy, destructive = true) { confirm = true }
              if (confirm) {
                AlertDialog(
                  onDismissRequest = { confirm = false },
                  title = { Text("Uninstall Quick Scene?") },
                  text = { Text("Your bookmarks and saved label will stay on this device.") },
                  confirmButton = {
                    TextButton(onClick = {
                      confirm = false
                      changeQuickScene(0)
                    }) { Text("Uninstall", color = cs.error) }
                  },
                  dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun PluginGuideDialog(onDismiss: () -> Unit) {
  val cs = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = onDismiss,
    scrollableBody = true,
    title = { Text("Ondalira Plugin Developer Guide") },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GuideSectionCard(
          title = "1. Supported Formats",
          items =
            listOf(
              ".vqp (API 1, ≤ 8 KB) — Flat manifest + action.json sandboxed player actions",
              ".vqp / .zip (V2 Bundle, ≤ 512 KB) — manifest.json + entry module (js-module, lua-restricted, theme-json, recipe-json, wasm)",
              ".json (≤ 4 KB) — Standalone API 1 bookmark / timestamp / JS formatter definition",
              ".lua / .js / .mjs (≤ 128 KB) — Legacy libmpv scripts copied to scripts/ (separate trust zone)",
              "Signed Catalogs — RSA-3072 verified raw.githubusercontent.com feeds with pinned SHA-256 fingerprint",
            ),
        )
        GuideSectionCard(
          title = "2. Languages & Runtimes You Can Use",
          items =
            listOf(
              "JavaScript (ES Modules) — Runs safely inside AndroidX JavaScriptSandbox (API 1)",
              "TypeScript — Compile externally to JS bundle using sdk/samples/typescript-panel/",
              "Lua — Restricted SDK sample + full legacy mpv Lua scripts under Developer",
              "JSON — Declarative manifests, bookmark presets, and theme/panel definitions",
              "Rust / C / C++ → WebAssembly — Sample marker validator under sdk/samples/wasm-markers/",
              "Kotlin / Java (AIDL Companion APK) — Deep integrations without loading DEX into Ondalira",
            ),
        )
        GuideSectionCard(
          title = "3. What You Can Build & Connect Across the App",
          items =
            listOf(
              "Player → Chapters / Notes: Custom timestamp loggers, scene bookmarks, intro/outro markers",
              "Playback & Automation: Speed/track helpers, subtitle formatters, chapter navigation tools",
              "UI & Discovery: Theme token definitions, smart collections, pinned player actions",
              "Trusted Scripts: Full mpv.conf, input.conf & libmpv Lua/JS hooks under Developer tab",
              "External Sharing: Package your plugin with sdk/vqp and share via GitHub raw URL or local .vqp file",
            ),
        )
        GuideSectionCard(
          title = "4. How to Build & Import Step-by-Step",
          items =
            listOf(
              "Step 1 (Desktop CLI): Run `python3 sdk/vqp init my-plugin --template action` or `--template js`",
              "Step 2 (Validate & Pack): Run `python3 sdk/vqp validate` and `python3 sdk/vqp pack` to produce `.vqp`",
              "Step 3 (Import on Phone): Tap `Import Plugin` (local file) or `From URL` (raw.githubusercontent.com)",
              "Step 4 (Review & Test): Inspect SHA-256, permissions & full source — installs DISABLED by default",
              "Step 5 (Activate): Choose `Allow once`, `While enabled`, or enable inside Player → Chapters",
            ),
        )
        GuideSectionCard(
          title = "5. Security, Sandbox & Recovery Rules",
          items =
            listOf(
              "Sandbox limits: 32 MiB isolate heap · 750 ms timeout · 512 B return cap",
              "Blocked payloads: Zip-slip (`..`), case collisions, decompression bombs, and `.so`/`.dex`/`.apk`/`.jar`/`.sh` binaries",
              "Auto-Quarantine: Failing scripts disable automatically with error logged under Recovery",
              "Safe Mode: Emergency kill switch pauses every extension & revokes temporary grants instantly",
            ),
        )
      }
    },
    confirmButton = {
      TextButton(onClick = onDismiss) { Text("Got It") }
    },
  )
}

@Composable
private fun GuideSectionCard(
  title: String,
  items: List<String>,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(16.dp),
    color = cs.surfaceContainerHigh,
    border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.25f)),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
      Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = cs.primary)
      items.forEach { line ->
        Text("• $line", style = MaterialTheme.typography.bodySmall, color = cs.onSurface)
      }
    }
  }
}
