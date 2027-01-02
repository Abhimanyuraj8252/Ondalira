// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.abhimanyuraj8252.ondalira.BuildConfig
import io.github.abhimanyuraj8252.ondalira.R
import io.github.abhimanyuraj8252.ondalira.preferences.AdvancedPreferences
import io.github.abhimanyuraj8252.ondalira.preferences.AppearancePreferences
import io.github.abhimanyuraj8252.ondalira.preferences.preference.collectAsState
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppAlertDialog as AlertDialog
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppDialogTextButton as TextButton
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletList
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppCodeBlock
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppKeyValue
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppNotice
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSectionHeader
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecondaryText
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTagFlow
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.components.IconSwitch
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.lua.resolveLuaScriptsDir
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.navigateTo
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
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
  /** Staged on disk; large bundles are never held in memory. Deleted after install/dismiss. */
  val stagedFile: File,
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
    var restoreStockConfirm by remember { mutableStateOf(false) }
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

    // V2 bundles are inspected streamed from the staged file (large asset
    // packs never enter memory). Legacy script and API 1 formats are
    // inherently in-memory and read the staged file's bytes.
    fun inspectStagedFile(rawName: String, staged: File, origin: String) {
      val ext = rawName.substringAfterLast('.', "").lowercase(Locale.ROOT)
      val digest = PluginPlatformV2.sha256Hex(staged)

      // 1) Quick Scene exact reference bundle check
      if (digest == QuickScene.HASH) {
        staged.delete()
        reviewQuickScene = true
        builtinDetails = true
        failed = false
        statusMessage = "Recognized official Quick Scene bundle."
        return
      }

      // 2) Standalone legacy mpv script (.lua / .js / .mjs)
      if (ext in setOf("lua", "js", "mjs")) {
        val bytes = staged.readBytes()
        staged.delete()
        if (bytes.firstOrNull() != '{'.code.toByte()) {
          runCatching {
            require(bytes.isNotEmpty()) { "Script file is empty." }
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
        // JSON in a script-named file falls through to API 1 below.
        val api1 = runCatching { ActionPackage.read(bytes) }.getOrNull()
        if (api1 != null) {
          pendingApi1Action = api1 to "$origin · ${bytes.size} bytes\nSHA-256 · ${digest.chunked(8).joinToString(" ")}"
          failed = false
          return
        }
        failed = true
        statusMessage = "Rejected: not a valid plugin package"
        return
      }

      // 3) API 1 ActionPackage: flat JSON, or zip with exactly manifest+action.
      val entryNames = PluginPlatformV2.archiveEntryNames(staged)
      if (ext == "json" || entryNames == listOf("manifest.json", "action.json")) {
        val bytes = staged.readBytes()
        staged.delete()
        val api1 = runCatching { ActionPackage.read(bytes) }.getOrNull()
        if (api1 != null) {
          pendingApi1Action = api1 to "$origin · ${bytes.size} bytes\nSHA-256 · ${digest.chunked(8).joinToString(" ")}"
          failed = false
          return
        }
        failed = true
        statusMessage = "Rejected: not a valid API 1 plugin package"
        PluginActivityLog.record(context, rawName.take(40), "import_rejected", "invalid API 1 package")
        logsVersion++
        return
      }

      // 4) Full Section 14.4 V2 manifest bundle (.vqp / .zip), streamed.
      PluginPlatformV2.inspectBundleArchiveFile(staged, origin).onSuccess { inspected ->
        pendingBundle = PendingBundleV2Import(inspected, staged)
        failed = false
      }.onFailure { err ->
        staged.delete()
        failed = true
        statusMessage = "Rejected: ${err.message ?: "invalid plugin package"}"
        PluginActivityLog.record(context, rawName.take(40), "import_rejected", err.message ?: "invalid")
        logsVersion++
      }
    }

    fun stagingFile(): File =
      File(File(context.cacheDir, "plugin_imports").apply { mkdirs() }, java.util.UUID.randomUUID().toString() + ".bin")

    val unifiedPicker =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          busy = true
          statusMessage = ""
          failed = false
          scope.launch {
            try {
              val (name, staged) =
                withContext(Dispatchers.IO) {
                  var displayName = uri.lastPathSegment.orEmpty().substringAfterLast('/')
                  context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) displayName = cursor.getString(0) ?: displayName
                  }
                  val staged = stagingFile()
                  checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
                    staged.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
                  }
                  displayName to staged
                }
              withContext(Dispatchers.IO) { inspectStagedFile(name, staged, "Local file ($name)") }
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
                      it.readBytes()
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

    // Plugin backup (list + settings): export to / restore from a
    // user-chosen JSON file. Restore never enables or grants anything.
    val backupExport =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
          scope.launch {
            val result =
              withContext(Dispatchers.IO) {
                runCatching {
                  val payload = PluginBackupStore.export(context)
                  checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use {
                    it.write(payload.encodeToByteArray())
                  }
                }
              }
            result.onSuccess {
              failed = false
              statusMessage = "Plugin backup exported (plugin list + settings; packages are re-imported by checksum)."
              PluginActivityLog.record(context, "host", "backup_exported", "Plugin list + settings")
              logsVersion++
            }.onFailure { err ->
              failed = true
              statusMessage = "Backup export failed: ${err.message ?: "could not write file"}"
            }
          }
        }
      }

    val backupImport =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
          scope.launch {
            val result =
              withContext(Dispatchers.IO) {
                runCatching {
                  val text =
                    checkNotNull(context.contentResolver.openInputStream(uri)).use {
                      it.readBytes().decodeToString(throwOnInvalidSequence = true)
                    }
                  PluginBackupStore.restore(context, text).getOrThrow()
                }
              }
            result.onSuccess { report ->
              bundles = PluginBundleV2Store.all(context)
              logsVersion++
              failed = false
              statusMessage = report.describe()
            }.onFailure { err ->
              failed = true
              statusMessage = "Backup restore failed: ${err.message ?: "invalid backup file"}"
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
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AppBulletList(
              "Source" to "A clean HTTPS raw.githubusercontent.com URL.",
              "File types" to ".vqp, .json, .lua, .js or .mjs.",
              "Safety" to "Redirects are blocked, and packages always install disabled for your review.",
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
                val staged = stagingFile()
                val fetched = withContext(Dispatchers.IO) { PluginPlatformV2.fetchRemoteFileToFile(targetUrl, staged) }
                busy = false
                fetched.onSuccess { file ->
                  scope.launch(Dispatchers.IO) {
                    inspectStagedFile(targetUrl.substringAfterLast('/'), file, "GitHub raw URL")
                  }
                }.onFailure { err ->
                  staged.delete()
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
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(action.title, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.onSurface)
              SelectionContainer {
                Text(info, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText, color = cs.onSurfaceVariant, softWrap = true)
              }
            }
            AppKeyValue("Operation", action.operation)
            AppKeyValue("ID", action.id, monospace = true)
            if (action.script) {
              AppNotice(
                "Runs inside AndroidX JavaScriptSandbox — 32 MiB heap, 750 ms timeout. " +
                  "Review the source before enabling.",
              )
              AppCodeBlock(
                title = "Action source",
                code = action.source.orEmpty(),
                language = "JavaScript",
                maxHeight = 220.dp,
              )
            }
            AppNotice("Installs disabled by default. No silent activation.")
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
      val existingBundle = bundles.firstOrNull { it.manifest.id == m.id }
      val installPlan = PluginUpdatePolicy.plan(existingBundle, candidate.bundle)
      val consentDiff = installPlan.diff
      AlertDialog(
        onDismissRequest = {
          candidate.stagedFile.delete()
          pendingBundle = null
        },
        scrollableBody = true,
        title = { Text("Review Plugin Bundle") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
              Text(m.name, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.onSurface)
              Text(
                "${m.id}  ·  v${m.version}  ·  ${m.runtime}",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
                color = cs.primary,
              )
            }
            if (PluginThemeBundle.isEligible(m)) {
              PluginThemeBadge()
              AppNotice(
                "Theme bundle: no code runs. Enable it with a granting scope and " +
                  "its accent/surface colors apply live across Ondalira; disable " +
                  "it, deny it or turn on Safe Mode and the stock theme returns. " +
                  "Only one plugin theme can be live at a time.",
              )
              PluginFullTheme.parse(m.id, candidate.bundle.entryPreview)
                .getOrNull()?.let { tokens -> PluginFullThemeSwatches(tokens) }
            } else if (PluginUiPowerHost.hasUiPowerDeclarations(m)) {
              AppNotice(
                "This plugin asks to replace a stock screen and/or add a " +
                  "navigation tab. Installing and enabling change nothing by " +
                  "themselves — you approve each screen/tab separately in " +
                  "Plugins → Installed → Screen & Tab Approvals, and revoking " +
                  "or Safe Mode restores the stock UI.",
              )
            } else if (!BundleActions.supported(m)) {
              PluginImportOnlyBadge()
              AppNotice(
                if (m.runtime == "theme-json") {
                  "This theme bundle cannot apply live yet: " +
                    PluginThemeBundle.eligibilityIssues(m).joinToString(" ")
                } else {
                  "This bundle can be imported and inspected, but Ondalira will not " +
                    "execute it: its runtime or requested permissions have no in-app " +
                    "execution support."
                },
                error = true,
              )
            }
            if (m.dependencies.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                  "DEPENDENCIES (${m.dependencies.size})",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                  color = cs.onSurfaceVariant,
                )
                AppTagFlow(
                  m.dependencies.map { dep ->
                    if (dep.minVersion.isBlank()) dep.id else "${dep.id} ≥ v${dep.minVersion}"
                  },
                )
                AppSecondaryText(
                  "Every dependency must be installed and enabled before this plugin can run.",
                )
              }
            }
            AppKeyValue("Source", candidate.bundle.sourceLabel)
            AppKeyValue("Size", "${candidate.bundle.sizeBytes} bytes")
            PluginHashText("SHA-256", candidate.bundle.sha256)
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
              Text(
                "FILES (${candidate.bundle.files.size})",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                color = cs.onSurfaceVariant,
              )
              AppTagFlow(candidate.bundle.files)
            }
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
              Text(
                "REQUESTED PERMISSIONS (${m.permissions.size})",
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                color = cs.onSurfaceVariant,
              )
              AppTagFlow(m.permissions.ifEmpty { listOf("None") })
            }
            if (m.allowedDomains.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                  "ALLOWED DOMAINS",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                  color = cs.onSurfaceVariant,
                )
                AppTagFlow(m.allowedDomains)
              }
            }
            if (existingBundle != null && consentDiff != null) {
              AppNotice(
                when {
                  installPlan.samePackage ->
                    "Already installed: v${existingBundle.manifest.version} (identical " +
                      "package). Reinstalling changes nothing."
                  consentDiff.isDowngrade ->
                    "Downgrade: v${consentDiff.fromVersion} → v${consentDiff.toVersion}. " +
                      "It will install disabled; the current version is kept for rollback."
                  else ->
                    "Update: v${consentDiff.fromVersion} → v${consentDiff.toVersion}. " +
                      "The current version is kept — you can roll back from the plugin details."
                },
                error = consentDiff.isDowngrade,
              )
              if (consentDiff.addedPermissions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                  AppNotice(
                    "New permissions in this update. They are not granted " +
                      "automatically — the plugin stays disabled until you allow it again.",
                    error = true,
                  )
                  AppTagFlow(consentDiff.addedPermissions)
                }
              }
              if (consentDiff.addedDomains.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                  AppNotice(
                    "New network domains in this update. Consent is required " +
                      "again before the plugin can run.",
                    error = true,
                  )
                  AppTagFlow(consentDiff.addedDomains)
                }
              }
              if (consentDiff.removedPermissions.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                  Text(
                    "PERMISSIONS REMOVED BY THIS UPDATE",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                    color = cs.onSurfaceVariant,
                  )
                  AppTagFlow(consentDiff.removedPermissions)
                }
              }
            }
            AppCodeBlock(
              title = "Entry preview",
              code = candidate.bundle.entryPreview,
              language = m.entry,
              maxHeight = 220.dp,
            )
            AppNotice(
              when {
                existingBundle == null -> "Installs disabled, with permissions set to Deny."
                installPlan.samePackage -> "Identical package: enabled state and permissions stay as they are."
                installPlan.pendingConsent.isNotEmpty() ->
                  "Updates disabled, with permissions set to Deny, until you consent to the new items above."
                installPlan.enabled -> "No new permissions: it stays enabled with your existing grant."
                else -> "No new permissions: your existing grant state is kept."
              },
            )
          }
        },
        confirmButton = {
          TextButton(onClick = {
            val staged = candidate.stagedFile
            scope.launch {
              val installed = withContext(Dispatchers.IO) {
                PluginBundleV2Store.installFromFile(context, candidate.bundle, staged)
              }
              staged.delete()
              installed.onSuccess { next ->
                bundles = next
                logsVersion++
                pendingBundle = null
                activeTab = 0
                failed = false
                statusMessage =
                  when {
                    existingBundle == null ->
                      "Installed bundle '${m.name}' (disabled, permissions denied)."
                    installPlan.samePackage ->
                      "'${m.name}' is already installed at v${m.version}; nothing changed."
                    installPlan.pendingConsent.isNotEmpty() ->
                      "Updated '${m.name}' to v${m.version} (disabled). New consent needed: " +
                        "${installPlan.pendingConsent.joinToString()}. Allow it in the plugin details to activate."
                    installPlan.enabled ->
                      "Updated '${m.name}' to v${m.version}; still enabled, previous version kept for rollback."
                    else ->
                      "Updated '${m.name}' to v${m.version}; previous version kept for rollback."
                  }
              }.onFailure { err ->
                failed = true
                statusMessage = "Install failed: ${err.message ?: "could not copy package"}"
                pendingBundle = null
              }
            }
          }) {
            Text(
              when {
                existingBundle == null -> "Install Disabled"
                installPlan.samePackage -> "Reinstall"
                installPlan.pendingConsent.isNotEmpty() -> "Update (consent needed)"
                else -> "Update"
              },
            )
          }
        },
        dismissButton = {
          TextButton(onClick = {
            candidate.stagedFile.delete()
            pendingBundle = null
          }) { Text("Cancel") }
        },
      )
    }

    // ── Review Dialog: Legacy mpv .lua / .js / .mjs Script Import ──────────
    pendingScript?.let { candidate ->
      AlertDialog(
        onDismissRequest = { pendingScript = null },
        scrollableBody = true,
        title = { Text("Import Legacy mpv Script") },
        text = {
          Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(candidate.fileName, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.onSurface)
            AppKeyValue("Source", candidate.origin)
            AppKeyValue("Size", "${candidate.bytes.size} bytes")
            PluginHashText("SHA-256", candidate.sha256)
            AppNotice(
              "Trust warning: legacy mpv Lua/JS scripts run inside libmpv, outside " +
                "the Ondalira JS sandbox. Only import scripts you trust, and enable " +
                "them separately in Developer → Legacy Scripts.",
              error = true,
            )
            AppCodeBlock(
              title = "Script preview",
              code = candidate.sourcePreview,
              language = candidate.fileName.substringAfterLast('.', "script"),
              maxHeight = 220.dp,
            )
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
          .padding(horizontal = SettingsLayout.horizontalMargin, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        val glass = io.github.abhimanyuraj8252.ondalira.ui.theme.LocalSoftGlassActive.current
        // ── Entry: the five-step journey, then the three starting actions
        // in order. The old compact card squeezed the flow into one pill
        // ("1 Pick · 2 Design · 3 Install") next to equal buttons, so a new
        // user could not tell what to tap first. Now the order IS the UI:
        // read the journey, then tap Step 1, 2 or 3 top to bottom.
        PluginJourneyCard(
          currentStep = 1,
          title = "Make your own plugin",
          subtitle =
            "Your own button, card or page anywhere in the app — no code " +
              "needed. Follow the five steps in order; start with Step 1.",
        )
        PluginStepAction(
          step = 1,
          title = "Understand — read the guide first",
          subtitle = "Two minutes. What a plugin is, with simple examples.",
          onClick = { guideOpen = true },
        )
        PluginStepAction(
          step = 2,
          title = "Choose a place",
          subtitle = "Pick where your plugin will appear, from every place in the app.",
          onClick = { stack.navigateTo(ExtensionCatalogScreen) },
        )
        PluginStepAction(
          step = 3,
          title = "Build it in Plugin Studio",
          subtitle = "Design it with a simple form. Then test (Step 4) and install (Step 5) inside Studio.",
          onClick = { stack.navigateTo(PluginStudioScreen()) },
          primary = true,
        )

        // ── Optional tools (not part of the five steps) ──
        AppSectionHeader(
          "Optional · Learn & inspect",
          subtitle = "Extra tools for when you want to go deeper. Not needed for your first plugin.",
          modifier = Modifier.padding(top = 8.dp),
        )
        Surface(
          onClick = { stack.navigateTo(DeveloperModeScreen) },
          shape = RoundedCornerShape(20.dp),
          color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
          border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(glass = glass),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.RoundedFilled.Code, contentDescription = null, modifier = Modifier.size(24.dp), tint = cs.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text("Developer Mode", style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.onSurface)
              Text(
                "Inspector, Plugin Studio, extension IDs and diagnostics in one place.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
              )
            }
            Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, modifier = Modifier.size(24.dp), tint = cs.onSurfaceVariant)
          }
        }
        Surface(
          onClick = { stack.navigateTo(ExtensionInfoScreen) },
          shape = RoundedCornerShape(20.dp),
          color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
          border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(glass = glass),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            Icon(Icons.RoundedFilled.MenuBook, contentDescription = null, modifier = Modifier.size(24.dp), tint = cs.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
              Text("Plugin Developer Guide", style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.onSurface)
              Text(
                "Formats, permissions, events and security rules, explained simply.",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
              )
            }
            Icon(Icons.RoundedFilled.ChevronRight, contentDescription = null, modifier = Modifier.size(24.dp), tint = cs.onSurfaceVariant)
          }
        }

        // ── Step 5 · Install, enable & manage ──
        AppSectionHeader(
          "Step 5 · Install, enable & manage",
          subtitle = "Your installed plugins live here. New plugins arrive turned OFF — review permissions, then enable.",
          modifier = Modifier.padding(top = 8.dp),
        )

        // Segmented tabs: My Plugins | Discover | Developer | Recovery
        Surface(
          shape = RoundedCornerShape(18.dp),
          color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = false, glass = glass),
          border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
          modifier = Modifier.fillMaxWidth(),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
          ) {
            listOf(
              "My Plugins" to Icons.RoundedFilled.CheckCircle,
              "Discover" to Icons.RoundedFilled.FileDownload,
              "Developer" to Icons.RoundedFilled.Code,
              "Recovery" to Icons.RoundedFilled.Settings,
            ).forEachIndexed { idx, (label, icon) ->
              val selected = activeTab == idx
              Surface(
                onClick = { activeTab = idx },
                shape = RoundedCornerShape(14.dp),
                color = if (selected) cs.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
                contentColor = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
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
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
          }
        }

        PluginContributionHost("plugins.top")
        // User placement: pin/move/reorder/hide plugin UI elements (reversible).
        PluginUiPlacementManager()

        // Primary Import Bar — visible across Installed and Import tabs
        if (activeTab == 0 || activeTab == 1) {
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Surface(
              onClick = { if (!busy) unifiedPicker.launch(arrayOf("*/*")) },
              enabled = !busy,
              shape = RoundedCornerShape(14.dp),
              color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
              border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.FileDownload, null, Modifier.size(17.dp), tint = cs.primary)
                Text("Import from file", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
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
              color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true, glass = glass),
              border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(selected = false, glass = glass),
              modifier = Modifier.weight(1f),
            ) {
              Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
              ) {
                Icon(Icons.RoundedFilled.Language, null, Modifier.size(17.dp), tint = cs.tertiary)
                Text("Import from URL", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
              }
            }
          }
        }

        if (busy) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        if (statusMessage.isNotBlank()) {
          AppNotice(statusMessage, error = failed)
        }

        when (activeTab) {
          // ── TAB 0: INSTALLED ───────────────────────────────────────────
          0 -> {
            ActionStudio(
              query = query,
              searchChanged = { query = it },
              paused = paused,
              toggle = {
                // Safe Mode: non-destructive — exiting restores the exact
                // enabled/grant state from before (see PluginSafeMode).
                paused = it
                PluginSafeMode.set(context, it)
                logsVersion++
              },
              builtinState = state,
              builtinOpen = { builtinDetails = true },
            )

            // Plugin health at a glance: active / blocked / quarantined /
            // import-only, plus theme conflicts. Derived from the same
            // state the host enforces — no separate bookkeeping to drift.
            if (bundles.isNotEmpty()) {
              PluginHealthCard(
                summary = PluginHealth.summarize(
                  catalog = bundles,
                  themeOwnerId = PluginThemeStore.ownerId(context),
                  safeModeActive = paused,
                ),
                paused = paused,
              )
            }

            // Screen-replacement / nav-tab approvals (renders nothing when
            // no installed plugin declares either).
            PluginUiPowerApprovalSection(bundles = bundles, paused = paused)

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
                val health = PluginHealth.entryFor(b, bundles)
                val statusLabel =
                  when {
                    b.lastError != null && PluginWatchdog.isQuarantined(b) -> "Quarantined"
                    b.pendingConsent.isNotEmpty() -> "Consent needed"
                    paused -> "Paused"
                    b.enabled && health.dependencyIssues.isNotEmpty() -> "Blocked"
                    b.enabled -> "Active · ${b.grantScope}"
                    else -> "Disabled"
                  }
                PluginCard(
                  b.manifest.name,
                  "${b.manifest.runtime} · v${b.manifest.version}",
                  statusLabel,
                  b.enabled && !paused,
                  importOnly = !health.activatable,
                  isTheme = health.isTheme,
                  healthLabel = health.badge,
                ) {
                  selectedBundle = b
                }
              }
            }

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(12.dp),
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
            ) {
              Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                  "Show shortcut in folder toolbar",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
                  color = cs.onSurface,
                )
                Text(
                  "Quick access to Plugins from the folder screen.",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                  color = cs.onSurfaceVariant,
                )
              }
              IconSwitch(checked = shortcut, onCheckedChange = { appearance.showPluginsShortcut.set(it) })
            }
          }

          // ── TAB 1: IMPORT & DISCOVER ───────────────────────────────────
          1 -> {
            val api1Entries = remember(ActionStore.generation) { ActionStore.all(context) }
            CatalogPanel(query, api1Entries) { action, catalog ->
              pendingApi1Action = action to "Verified publisher · ${catalog.signer}\nRevision ${catalog.revision}"
            }
            PluginGroup(
              "Install Requirements & Contract",
              subtitle = "What each package type needs before it can run.",
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                AppBulletList(
                  "API 1 Action" to
                    ".vqp / .json, no fixed size cap. Runs sandboxed in JavaScriptSandbox.",
                  "V2 Bundle" to
                    ".vqp / .zip, no fixed size cap. Needs manifest.json + an entry module " +
                    "(js-module, lua-restricted, theme-json, recipe-json or wasm). " +
                    "Executable binaries (.so / .dex / .apk / .jar / .sh) are strictly blocked.",
                  "Legacy Scripts" to
                    ".lua / .js / .mjs, no fixed size cap. Saved to scripts/ and activated " +
                    "only by you, in Developer → Legacy Scripts.",
                )
              }
            }
          }

          // ── TAB 2: DEVELOPER & LEGACY SCRIPTS ──────────────────────────
          2 -> {
            PluginGroup(
              "Legacy mpv Scripts & Config",
              subtitle = "Separate trust zone — these run outside the plugin sandbox.",
            ) {
              PluginRow("Lua & JS Scripts Manager", Icons.RoundedFilled.Code) { stack.navigateTo(LuaScriptsScreen) }
              HorizontalDivider(
                Modifier.padding(start = 64.dp, end = 16.dp),
                color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
              )
              PluginRow("Script Editor", Icons.RoundedFilled.Edit) { stack.navigateTo(LuaScriptEditorScreen(scriptName = null)) }
              HorizontalDivider(
                Modifier.padding(start = 64.dp, end = 16.dp),
                color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
              )
              PluginRow("mpv.conf Editor", Icons.RoundedFilled.Settings) { stack.navigateTo(ConfigEditorScreen(ConfigEditorScreen.ConfigType.MPV_CONF)) }
              HorizontalDivider(
                Modifier.padding(start = 64.dp, end = 16.dp),
                color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
              )
              PluginRow("input.conf Editor", Icons.RoundedFilled.Settings) { stack.navigateTo(ConfigEditorScreen(ConfigEditorScreen.ConfigType.INPUT_CONF)) }
            }
            PluginGroup(
              "Runtime Compatibility Matrix",
              subtitle = "Host API 1 — what actually executes, and what is contract-only.",
            ) {
              Column(modifier = Modifier.padding(16.dp)) {
                AppBulletList(
                  "API 1 JavaScript Sandbox · Supported" to
                    "AndroidX JavaScriptSandbox, 32 MiB heap, 750 ms deadline.",
                  "Signed Action Catalogs · Supported" to
                    "RSA-3072 (SHA256withRSA), pinned SHA-256 fingerprint, anti-downgrade.",
                  "V2 Bundles · Supported" to
                    "Bookmark recipes and sandboxed js-module actions/events — " +
                    "player.more / player.panel in the More sheet, player.chapters in " +
                    "Chapters. Network requests are host-mediated and gated by the " +
                    "manifest allowedDomains. Archives are validated for zip-slip, " +
                    "bombs, collisions and binary payloads.",
                  "Legacy mpv Lua / JS · Supported" to
                    "Outside the sandbox — explicit user enable required.",
                  "Theme JSON · Applies live" to
                    "Declarative full-theme tokens (colors, corner radius, font, " +
                    "icon pack) with only the ui.theme permission. Enabling applies " +
                    "them across the app; disabling, denying or Safe Mode restores " +
                    "the stock theme.",
                  "TypeScript / Lua-SDK / WASM / AIDL · Contract only" to
                    "Starter SDK contracts under sdk/samples/. Import/contract only, " +
                    "not executed in-app; legacy mpv Lua above is the separate " +
                    "Developer trust zone.",
                )
              }
            }
          }

          // ── TAB 3: RECOVERY & ACTIVITY LOGS ────────────────────────────
          else -> {
            val quarantinedApi1 = remember(ActionStore.generation) { ActionStore.all(context).filter { it.failure != null } }
            val quarantinedV2 = bundles.filter { PluginWatchdog.isQuarantined(it) || it.lastError != null }

            Surface(
              shape = RoundedCornerShape(20.dp),
              color = cs.surfaceContainer,
              border = BorderStroke(0.85.dp, cs.outlineVariant.copy(alpha = 0.28f)),
              modifier = Modifier.fillMaxWidth(),
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                  Text(
                    "Safe Mode & Emergency Controls",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
                    color = cs.onSurface,
                  )
                  Text(
                    if (paused) "Safe Mode is ON — every plugin is paused." else "Pause everything, keep everything.",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
                    color = if (paused) cs.error else cs.onSurfaceVariant,
                  )
                }
                AppBulletList(
                  "Stock UI restored" to "Every extension pauses and the original interface returns.",
                  "Nothing deleted" to "Packages and enabled/grant state stay exactly as they were.",
                  "Single-use grants revoked" to "Temporary one-time permissions are cancelled.",
                  "Fully reversible" to "Exit Safe Mode to resume exactly as before.",
                )
                Button(
                  onClick = {
                    val next = !paused
                    paused = next
                    PluginSafeMode.set(context, next)
                    bundles = PluginBundleV2Store.all(context)
                    logsVersion++
                    statusMessage =
                      if (next) {
                        "Safe Mode engaged: all plugins paused, stock UI restored, temporary grants revoked."
                      } else {
                        "Safe Mode off: plugins resumed with their previous enabled/grant state."
                      }
                  },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text(if (paused) "Exit Safe Mode" else "Disable All Plugins (Safe Mode)") }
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
                OutlinedButton(
                  onClick = { restoreStockConfirm = true },
                  shape = RoundedCornerShape(50),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text("Restore Stock UI (disable & deny all)", color = cs.error)
                }
                AppSecondaryText(
                  "Safe Mode pauses and resumes exactly as before. Restore Stock UI " +
                    "goes further: every plugin is disabled, grants reset to Deny and " +
                    "plugin theme colors deleted. Packages and settings are kept.",
                )
              }
            }

            if (restoreStockConfirm) {
              AlertDialog(
                onDismissRequest = { restoreStockConfirm = false },
                title = { Text("Restore stock UI?") },
                text = {
                  Text(
                    "Every V2 plugin will be disabled, its grant reset to Deny, " +
                      "plugin theme colors deleted and Safe Mode turned on. " +
                      "Packages, settings and private data stay on this device; " +
                      "re-allow each plugin explicitly when you want it back.",
                  )
                },
                confirmButton = {
                  TextButton(onClick = {
                    restoreStockConfirm = false
                    bundles = PluginBundleV2Store.restoreStockUi(context)
                    paused = true
                    selectedBundle = null
                    failed = false
                    statusMessage =
                      "Stock UI restored: all plugins disabled and denied, " +
                        "plugin theme cleared, Safe Mode on."
                    logsVersion++
                  }) { Text("Restore Stock UI", color = cs.error) }
                },
                dismissButton = {
                  TextButton(onClick = { restoreStockConfirm = false }) { Text("Cancel") }
                },
              )
            }

            // Health + dependency problems: every blocked plugin, why, and
            // a tap through to its details. Failure counts are visible here
            // before quarantine, not only after it.
            if (bundles.isNotEmpty()) {
              val health = PluginHealth.summarize(
                catalog = bundles,
                themeOwnerId = PluginThemeStore.ownerId(context),
                safeModeActive = paused,
              )
              PluginHealthCard(summary = health, paused = paused)
              val problemEntries = health.entries.filter {
                it.dependencyIssues.isNotEmpty() || it.failureCount > 0 || it.pendingConsent.isNotEmpty()
              }
              PluginGroup(
                "Dependency & Health Problems (${problemEntries.size})",
                subtitle = "Blocked plugins and saved failures, before they quarantine.",
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  if (problemEntries.isEmpty()) {
                    AppSecondaryText(
                      "No dependency problems and no saved failures. " +
                        "Enable order is healthy.",
                    )
                  } else {
                    problemEntries.forEach { entry ->
                      val bundle = bundles.firstOrNull { it.manifest.id == entry.pluginId }
                      Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                          bundle?.manifest?.name ?: entry.pluginId,
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
                          color = cs.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        entry.dependencyIssues.forEach { issue ->
                          AppSecondaryText("• ${issue.message}")
                        }
                        if (entry.pendingConsent.isNotEmpty()) {
                          AppSecondaryText(
                            "• Waiting for your consent: ${entry.pendingConsent.joinToString()}",
                          )
                        }
                        if (entry.failureCount > 0) {
                          Text(
                            "• ${entry.failureCount} of ${PluginWatchdog.QUARANTINE_THRESHOLD} " +
                              "failures before quarantine" +
                              (entry.lastError?.let { " — $it" } ?: ""),
                            style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                            color = cs.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                          )
                        }
                        if (bundle != null) {
                          TextButton(onClick = { selectedBundle = bundle }) {
                            Text("Open plugin")
                          }
                        }
                      }
                    }
                  }
                  val order = PluginHealth.enableOrder(bundles)
                  if (order.cyclic.isNotEmpty()) {
                    AppNotice(
                      "Dependency cycle: ${order.cyclic.joinToString()} can never be " +
                        "enabled until one of them is updated or removed.",
                      error = true,
                    )
                  } else if (order.ordered.size > 1) {
                    AppSecondaryText(
                      "Safe enable order: ${order.ordered.joinToString(" → ")}",
                    )
                  }
                }
              }
            }

            PluginGroup(
              "Quarantined Plugins (${quarantinedApi1.size + quarantinedV2.size})",
              subtitle = "Stopped automatically after repeated failures.",
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (quarantinedApi1.isEmpty() && quarantinedV2.isEmpty()) {
                  AppSecondaryText("Zero quarantined plugins — everything is healthy.")
                } else {
                  quarantinedApi1.forEach { entry ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(entry.action.title, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle, color = cs.onSurface)
                        Text(entry.failure.orEmpty(), style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary, color = cs.error)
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
                      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(b.manifest.name, style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle, color = cs.onSurface)
                        Text(
                          "${b.lastError ?: "Exceeded failure threshold"} (${b.failureCount} failure(s))",
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                          color = cs.error,
                        )
                      }
                      TextButton(onClick = {
                        PluginBundleV2Store.resetQuarantine(context, b.manifest.id)
                          .onSuccess { next ->
                            bundles = next
                            failed = false
                            statusMessage =
                              "'${b.manifest.name}' quarantine reset. It stays disabled — " +
                                "allow it again to re-activate."
                          }
                          .onFailure { err ->
                            failed = true
                            statusMessage = err.message ?: "Could not reset '${b.manifest.name}'."
                          }
                        logsVersion++
                      }) { Text("Reset") }
                      TextButton(onClick = {
                        bundles = PluginBundleV2Store.uninstall(context, b.manifest.id, deleteData = true)
                        logsVersion++
                      }) { Text("Remove") }
                    }
                  }
                }
              }
            }

            PluginGroup(
              "Plugin Backup & Restore",
              subtitle = "Your plugin list and settings, in one JSON file.",
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AppBulletList(
                  "What is saved" to "The plugin list and each plugin's own settings.",
                  "Packages stay separate" to "Identified by checksum and re-imported on their own.",
                  "Restore is safe" to
                    "Settings are applied and API 1 actions reinstall disabled — " +
                    "restoring never enables a plugin or grants a permission.",
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                  Button(
                    onClick = { backupExport.launch("ondalira-plugins-backup.json") },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                  ) { Text("Export Backup") }
                  OutlinedButton(
                    onClick = { backupImport.launch(arrayOf("application/json", "*/*")) },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.weight(1f),
                  ) { Text("Restore Backup") }
                }
              }
            }

            PluginGroup(
              "Activity Log (${logs.size})",
              subtitle = "Latest plugin events, newest first.",
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (logs.isEmpty()) {
                  AppSecondaryText("No plugin events recorded yet.")
                } else {
                  val fmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }
                  logs.take(30).forEach { ev ->
                    Row(
                      horizontalArrangement = Arrangement.spacedBy(10.dp),
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Text(
                        fmt.format(Date(ev.timestampMs)),
                        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                        color = cs.primary,
                      )
                      Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                          "${ev.pluginId} · ${ev.action}",
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
                          color = cs.onSurface,
                          maxLines = 1,
                          overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                          ev.detail,
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                          color = cs.onSurfaceVariant,
                          maxLines = 2,
                          overflow = TextOverflow.Ellipsis,
                        )
                      }
                    }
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
            val activatable =
              BundleActions.activatable(b.manifest) ||
                PluginUiPowerHost.hasUiPowerDeclarations(b.manifest)
            val health = PluginHealth.entryFor(b, bundles)
            if (health.isTheme) {
              PluginGroup(
                "Live Theme",
                subtitle = "Declarative colors only — this plugin runs no code.",
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  PluginFullTheme.parse(b.manifest.id, b.entryPreview)
                    .getOrNull()?.let { tokens -> PluginFullThemeSwatches(tokens) }
                  AppBulletList(
                    "When enabled" to
                      "Its colors, corner radius, font and icons apply live across Ondalira.",
                    "When disabled or denied" to
                      "The stock theme returns immediately; nothing else changes.",
                    "One theme at a time" to
                      "Enabling another plugin theme replaces this one. " +
                        "Disabling this one restores stock colors — a previous " +
                        "plugin theme is not brought back automatically.",
                    "Safe Mode" to "Plugin colors are paused with everything else.",
                  )
                  if (PluginThemeStore.ownerId(context) == b.manifest.id && b.enabled) {
                    AppNotice("This plugin's colors are the live plugin theme right now.")
                  }
                }
              }
            } else if (b.manifest.runtime == "theme-json") {
              AppNotice(
                "This theme bundle cannot apply live yet: " +
                  PluginThemeBundle.eligibilityIssues(b.manifest).joinToString(" "),
                error = true,
              )
            }
            if (b.manifest.dependencies.isNotEmpty() || health.dependents.isNotEmpty()) {
              PluginGroup(
                "Dependencies",
                subtitle = "What this plugin needs, and what needs it.",
              ) {
                Column(
                  modifier = Modifier.padding(16.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  b.manifest.dependencies.forEach { dep ->
                    val target = bundles.firstOrNull { it.manifest.id == dep.id }
                    val issue = health.dependencyIssues.firstOrNull { it.dependencyId == dep.id }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                      Text(
                        (target?.manifest?.name ?: dep.id) +
                          if (dep.minVersion.isBlank()) "" else "  ·  needs v${dep.minVersion}+",
                        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                      Text(
                        issue?.message
                          ?: "Ready · v${target?.manifest?.version} installed and enabled.",
                        style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                        color = if (issue == null) cs.onSurfaceVariant else cs.error,
                      )
                    }
                  }
                  if (health.dependents.isNotEmpty()) {
                    AppNotice(
                      "Needed by: ${health.dependents.joinToString()}. " +
                        "Disabling this plugin blocks them until it is enabled again.",
                    )
                  }
                }
              }
            }
            PluginGroup(
              "Health",
              subtitle = "Failures, quarantine and activation state.",
            ) {
              Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                AppKeyValue(
                  "Failures",
                  "${b.failureCount} of ${PluginWatchdog.QUARANTINE_THRESHOLD} before quarantine",
                )
                AppKeyValue(
                  "State",
                  when {
                    PluginWatchdog.isQuarantined(b) -> "Quarantined"
                    paused -> "Paused by Safe Mode"
                    b.enabled && health.dependencyIssues.isNotEmpty() -> "Enabled but blocked"
                    b.enabled -> "Enabled · ${b.grantScope}"
                    else -> "Disabled"
                  },
                )
                if (b.lastError != null) {
                  Text(
                    "Last error: ${b.lastError}",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                    color = cs.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                  )
                }
              }
            }
            if (executable) {
              Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                  "RUNS IN · PLAYER → CHAPTERS",
                  style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                  color = cs.primary,
                )
                AppTagFlow(b.manifest.actions.map { it.title }, monospace = false)
              }
            } else if (!health.isTheme) {
              AppNotice(
                "Inspection only — this runtime or permission set cannot run in Chapters.",
                error = true,
              )
            }
            if (b.pendingConsent.isNotEmpty()) {
              Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AppNotice(
                  "An update added items you have not consented to yet. " +
                    "The plugin stays disabled until you choose a grant below.",
                  error = true,
                )
                AppTagFlow(b.pendingConsent)
              }
            }
            if (PluginWatchdog.isQuarantined(b)) {
              Surface(
                shape = RoundedCornerShape(14.dp),
                color = cs.errorContainer.copy(alpha = 0.35f),
                border = BorderStroke(0.8.dp, cs.error.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth(),
              ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                  Text(
                    "Quarantined after ${b.failureCount} consecutive failures" +
                      (b.lastError?.let { ": $it" } ?: "."),
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.secondaryText,
                    fontWeight = FontWeight.SemiBold,
                    color = cs.error,
                  )
                  AppSecondaryText("Reset the failure record, then allow it again to re-activate.")
                  TextButton(onClick = {
                    PluginBundleV2Store.resetQuarantine(context, b.manifest.id)
                      .onSuccess { next ->
                        bundles = next
                        selectedBundle = next.firstOrNull { it.manifest.id == b.manifest.id }
                        failed = false
                        statusMessage = "'${b.manifest.name}' quarantine reset; allow it again to re-activate."
                      }
                      .onFailure { err ->
                        failed = true
                        statusMessage = err.message ?: "Could not reset '${b.manifest.name}'."
                      }
                    logsVersion++
                  }) { Text("Reset Quarantine") }
                }
              }
            }
            b.previous?.let { previous ->
              PluginGroup(
                "Previous Version",
                subtitle = "v${previous.manifest.version} is kept from the last update.",
              ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                  AppBulletList(
                    "Rolling back" to "Restores v${previous.manifest.version} disabled, with permissions denied.",
                    "Nothing is lost" to
                      "The current v${b.manifest.version} is kept in its place, so you can " +
                      "roll forward again the same way.",
                  )
                  OutlinedButton(
                    onClick = {
                      scope.launch {
                        val result =
                          withContext(Dispatchers.IO) {
                            PluginBundleV2Store.rollback(context, b.manifest.id)
                          }
                        result.onSuccess { next ->
                          bundles = next
                          selectedBundle = next.firstOrNull { it.manifest.id == b.manifest.id }
                          logsVersion++
                          failed = false
                          statusMessage =
                            "Rolled back '${b.manifest.name}' to v${previous.manifest.version} " +
                              "(disabled, permissions denied). Allow it to re-activate."
                        }.onFailure { err ->
                          failed = true
                          statusMessage = err.message ?: "Rollback failed for '${b.manifest.name}'."
                        }
                      }
                    },
                    shape = RoundedCornerShape(50),
                    modifier = Modifier.fillMaxWidth(),
                  ) { Text("Roll Back to v${previous.manifest.version}") }
                }
              }
            }
            PluginGroup(
              "Permission Grant Scope",
              subtitle = "How long this plugin keeps the permissions it declared.",
            ) {
              Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                listOf("Deny", "Allow once", "While enabled", "Always").forEach { scopeOpt ->
                  FilterChip(
                    colors = pluginChipColors(),
                    shape = AppShapeScale.medium,
                    enabled = scopeOpt == "Deny" ||
                      (activatable && !PluginWatchdog.isQuarantined(b) &&
                        // A theme has no single run to consume an
                        // "Allow once" grant; While enabled / Always only.
                        !(health.isTheme && scopeOpt == "Allow once")),
                    selected = b.grantScope == scopeOpt,
                    onClick = {
                      // Grant scope is saved first, then enable/disable goes
                      // through the registry (PluginBundleV2Store.setEnabled):
                      // enabling is refused with a clear reason when the
                      // catalog entry is inconsistent or a dependency is
                      // missing/disabled/below its minimum version.
                      val granted = bundles.map {
                        if (it.manifest.id == b.manifest.id) {
                          // Choosing a granting scope is the explicit consent
                          // for anything an update added (pendingConsent).
                          it.copy(
                            grantScope = scopeOpt,
                            pendingConsent = if (scopeOpt == "Deny") it.pendingConsent else emptyList(),
                          )
                        } else {
                          it
                        }
                      }
                      PluginBundleV2Store.saveAll(context, granted)
                      PluginBundleV2Store.setEnabled(context, b.manifest.id, scopeOpt != "Deny")
                        .onSuccess { next ->
                          bundles = next
                          selectedBundle = next.firstOrNull { it.manifest.id == b.manifest.id }
                          failed = false
                          statusMessage = if (scopeOpt == "Deny") {
                            "'${b.manifest.name}' disabled and permissions denied."
                          } else {
                            "'${b.manifest.name}' enabled · $scopeOpt"
                          }
                        }
                        .onFailure { err ->
                          bundles = PluginBundleV2Store.all(context)
                          selectedBundle = bundles.firstOrNull { it.manifest.id == b.manifest.id }
                          failed = true
                          statusMessage = err.message ?: "Could not enable '${b.manifest.name}'."
                        }
                      PluginActivityLog.record(context, b.manifest.id, "grant_scope", scopeOpt)
                      logsVersion++
                    },
                    label = { Text(scopeOpt) },
                  )
                }
              }
            }
            if (b.manifest.permissions.isNotEmpty()) {
              PluginGroup(
                "Individual Permissions",
                subtitle =
                  "Turn any single permission off; the plugin keeps the rest. " +
                    "Turning off player.read or ui.action hides its UI and " +
                    "stops it running until you turn it back on.",
              ) {
                Column(
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                  verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                  b.manifest.permissions.forEach { permission ->
                    val allowed = permission !in b.deniedPermissions
                    Row(
                      verticalAlignment = Alignment.CenterVertically,
                      modifier = Modifier.fillMaxWidth(),
                    ) {
                      Column(Modifier.weight(1f)) {
                        Text(
                          permission,
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle,
                          color = cs.onSurface,
                        )
                        Text(
                          if (allowed) "Allowed" else "Revoked by you",
                          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowSummary,
                          color = if (allowed) cs.onSurfaceVariant else cs.error,
                        )
                      }
                      IconSwitch(
                        checked = allowed,
                        onCheckedChange = { next ->
                          val updated = bundles.map {
                            if (it.manifest.id == b.manifest.id) {
                              it.copy(
                                deniedPermissions =
                                  if (next) {
                                    it.deniedPermissions - permission
                                  } else {
                                    (it.deniedPermissions + permission).distinct()
                                  },
                              )
                            } else {
                              it
                            }
                          }
                          PluginBundleV2Store.saveAll(context, updated)
                          bundles = updated
                          selectedBundle =
                            updated.firstOrNull { it.manifest.id == b.manifest.id }
                          PluginActivityLog.record(
                            context,
                            b.manifest.id,
                            if (next) "permission_allowed" else "permission_revoked",
                            permission,
                          )
                          logsVersion++
                          failed = false
                          statusMessage =
                            if (next) {
                              "'$permission' allowed for '${b.manifest.name}'."
                            } else {
                              "'$permission' revoked for '${b.manifest.name}'."
                            }
                        },
                      )
                    }
                  }
                }
              }
            }
            if (b.manifest.settings.isNotEmpty()) {
              PluginGroup("Plugin Settings", subtitle = "This plugin's own options.") {
                var settingsVersion by remember(b.manifest.id) { mutableIntStateOf(0) }
                val values = remember(b.manifest.id, settingsVersion) {
                  PluginSettingsStore.read(context.filesDir, b.manifest)
                }
                Column(
                  modifier = Modifier.padding(12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  if ("settings.own" !in b.manifest.permissions) {
                    AppNotice(
                      "This plugin declares settings without the settings.own " +
                        "permission, so these values are read-only.",
                      error = true,
                    )
                  }
                  b.manifest.settings.forEach { spec ->
                    val value = values[spec.key] ?: spec.defaultValue
                    when (spec.type) {
                      "boolean" -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                      ) {
                        Text(spec.title, Modifier.weight(1f), style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.rowTitle, color = cs.onSurface)
                        IconSwitch(
                          checked = value == "true",
                          enabled = "settings.own" in b.manifest.permissions,
                          onCheckedChange = { checked ->
                            PluginSettingsStore.applyMutations(
                              context.filesDir, b.manifest, mapOf(spec.key to checked.toString()),
                            ).onSuccess { settingsVersion++ }
                              .onFailure { err ->
                                failed = true
                                statusMessage = err.message ?: "Setting update refused."
                              }
                          },
                        )
                      }
                      else -> {
                        var draft by remember(b.manifest.id, spec.key, settingsVersion) {
                          mutableStateOf(value)
                        }
                        Row(
                          verticalAlignment = Alignment.CenterVertically,
                          horizontalArrangement = Arrangement.spacedBy(8.dp),
                          modifier = Modifier.fillMaxWidth(),
                        ) {
                          AppTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = { Text(spec.title) },
                            singleLine = true,
                            enabled = "settings.own" in b.manifest.permissions,
                            modifier = Modifier.weight(1f),
                          )
                          TextButton(
                            enabled = "settings.own" in b.manifest.permissions && draft != value,
                            onClick = {
                              PluginSettingsStore.applyMutations(
                                context.filesDir, b.manifest, mapOf(spec.key to draft),
                              ).onSuccess {
                                settingsVersion++
                                failed = false
                                statusMessage = "Setting '${spec.title}' saved."
                              }.onFailure { err ->
                                failed = true
                                statusMessage = err.message ?: "Setting update refused."
                              }
                            },
                          ) { Text("Save") }
                        }
                      }
                    }
                  }
                }
              }
            }
            PluginGroup(
              "Manifest & Integrity",
              subtitle = "Exactly what was installed, and its checksum.",
            ) {
              Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
                AppKeyValue("Source", b.sourceLabel)
                AppKeyValue("Host API", "${b.manifest.hostApi.min} – ${b.manifest.hostApi.max}")
                AppKeyValue("Entry", b.manifest.entry, monospace = true)
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                  Text(
                    "FILES",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                    color = cs.onSurfaceVariant,
                  )
                  AppTagFlow(b.files)
                }
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                  Text(
                    "PERMISSIONS",
                    style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
                    color = cs.onSurfaceVariant,
                  )
                  AppTagFlow(b.manifest.permissions.ifEmpty { listOf("None") })
                }
                PluginHashText("SHA-256", b.sha256)
              }
            }
            AppCodeBlock(
              title = "Entry preview",
              code = b.entryPreview,
              language = b.manifest.entry,
              maxHeight = 260.dp,
            )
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
            AppSecondaryText("Save the current playback time as a bookmark from Player → Chapters.")
            if (recipeError) Text(stringResource(R.string.ond_recipe_error), color = cs.error)
            if (state == 0) {
              Button(shape = AppShapeScale.large, modifier = Modifier.fillMaxWidth(), enabled = !busy, onClick = { changeQuickScene(1) }) {
                Text(stringResource(if (reviewQuickScene) R.string.ond_confirm else R.string.ond_builtin))
              }
            } else {
              PluginAccess(state == 2, paused) { changeQuickScene(if (state == 2) 1 else 2) }
              PluginGroup("Bookmark preset") {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                  Text("PREVIEW AT 00:42", style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow, color = cs.onSurfaceVariant)
                  Text(recipe.bookmarkTitle(42000), style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle, color = cs.primary)
                }
                HorizontalDivider(
                  Modifier.padding(horizontal = 16.dp),
                  color = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.dividerColor(),
                )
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
                Column(
                  Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                  verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                  AppTagFlow(listOf("Native action", "No scripts"), monospace = false)
                  AppKeyValue("Package ID", "dev.ondalira.samples.quickscene", monospace = true)
                  PluginHashText("Local package checksum (SHA-256)", QuickScene.HASH)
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
    title = {
      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          "STEP 1 OF 5 · UNDERSTAND",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.eyebrow,
          color = cs.primary,
        )
        Text(
          "Plugin Guide",
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.pageTitle,
          color = cs.onSurface,
        )
        Text(
          "Read top to bottom. Five steps, in order — then reference details " +
            "only if you need them.",
          style = MaterialTheme.typography.bodyMedium,
          color = cs.onSurfaceVariant,
        )
      }
    },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GuideSectionCard(
          step = 1,
          title = "Understand — what a plugin is",
          items =
            listOf(
              "A plugin adds your own feature inside Ondalira — it is not a separate app",
              "Example: your own button on the home screen, a card or dialog in your colors, or your own full-screen page/tool",
              "Example: an action inside the player (bookmark, speed, panel), or code that runs by itself when playback starts or ends",
              "You stay in control: every new plugin installs turned OFF, and runs only with the permissions you grant",
            ),
        )
        GuideSectionCard(
          step = 2,
          title = "Choose a place",
          items =
            listOf(
              "Every place a plugin can appear has a short ID — the catalog lists them all with search and filters",
              "Pick a place, then tap \"Create plugin here\": Studio opens with it already chosen",
              "Or turn on the Inspector and tap any element in the app to see its ID",
              "First plugin? A UI point (button/card on a screen) is the easiest place to start",
            ),
        )
        GuideSectionCard(
          step = 3,
          title = "Build it — Plugin Studio",
          items =
            listOf(
              "No-code: fill a simple form — name, place, element type (14 types), colors, and what it does when tapped",
              "Low-code: same form, plus edit the generated code and manifest JSON",
              "Code: write the entry yourself (JavaScript onAction / onPosition / onEvent, helpers allowed, no async/import), with templates",
              "Live preview shows exactly how your element will look while you design it",
              "Building on a computer instead? sdk/vqp validates and packs .vqp bundles (init / validate / pack)",
            ),
        )
        GuideSectionCard(
          step = 4,
          title = "Test it safely",
          items =
            listOf(
              "Validate: checks name, place, permissions and code against the app's rules",
              "Test run (dry): runs it in a sandbox with sample data — commands and storage are only reported, never applied",
              "Importing a file instead? Review its SHA-256, permissions and full source first — it also installs turned OFF",
            ),
        )
        GuideSectionCard(
          step = 5,
          title = "Install & enable",
          items =
            listOf(
              "Build & install in Studio (or import the .vqp file / GitHub raw URL) — it arrives turned OFF",
              "Open My Plugins, review its permissions, then enable it: \"Allow once\" or \"While enabled\"",
              "It now appears at the place you chose in Step 2",
              "Manage it anytime from My Plugins: disable, update, roll back or remove",
            ),
        )
        GuideSectionCard(
          title = "Reference · Formats & languages",
          items =
            listOf(
              ".vqp (API 1) — Flat manifest + action.json sandboxed player actions",
              ".vqp / .zip (V2 Bundle) — manifest.json + entry module; js-module and recipe-json execute, theme-json applies its colors live when enabled, lua-restricted and wasm run in bounded in-app interpreters",
              ".json — Standalone API 1 bookmark / timestamp / JS formatter definition",
              ".lua / .js / .mjs — Legacy libmpv scripts copied to scripts/ (separate trust zone)",
              "Signed Catalogs — RSA-3072 verified raw.githubusercontent.com feeds with pinned SHA-256 fingerprint",
              "TypeScript — Source-only reference (sdk/samples/typescript-panel/); compile externally and port the entry to the sync onAction(ctx, action) host format — the sample's async fake-host API does not execute in Ondalira",
              "Lua — lua-restricted bundles execute in the bounded in-app Lua interpreter (onAction/onPosition, ondalira.command). Full legacy mpv Lua scripts run under Developer, a separate trust zone",
              "Rust / C / C++ → WebAssembly — wasm bundles execute in the bounded in-app WASM interpreter (onAction/onPosition/main/run, ondalira.command host import)",
              "Kotlin / Java (AIDL Companion APK) — Contract only: companion APKs are not executed or loaded by Ondalira (no DEX loading into the player)",
            ),
        )
        GuideSectionCard(
          title = "Reference · Events, network & places",
          items =
            listOf(
              "Player slots: player.more / player.panel actions in the More sheet, player.chapters actions in Chapters — timestamp loggers, scene bookmarks, intro/outro markers",
              "Events & Network: events.subscribe + onEvent(ctx, event) for playback_started/paused/resumed/completed, chapter_changed, track_changed; network.request runs host-side only to manifest allowedDomains (https), result arrives as ctx.networkResult next run",
              "Playback & Automation: Speed/track helpers, subtitle formatters, chapter navigation tools",
              "UI & Discovery: Smart collections, pinned player actions, player panels (ui.panel), theme tokens via the js-module ui.theme command, and theme-json bundles that apply accent/surface colors live while enabled",
              "Trusted Scripts: Full mpv.conf, input.conf & libmpv Lua/JS hooks under Developer tab",
              "External Sharing: Package your plugin with sdk/vqp and share via GitHub raw URL or local .vqp file",
            ),
        )
        GuideSectionCard(
          title = "Reference · Security & recovery",
          items =
            listOf(
              "Sandbox budgets: 32 MiB isolate heap · 750 ms timeout · no fixed package/script size cap",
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
  step: Int? = null,
) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(18.dp),
    color =
      io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardColor(elevated = true),
    border = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface.cardBorder(),
    modifier = Modifier.fillMaxWidth(),
  ) {
    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(11.dp),
      ) {
        if (step != null) {
          Surface(
            shape = androidx.compose.foundation.shape.CircleShape,
            color = cs.primary,
            contentColor = cs.onPrimary,
            modifier = Modifier.size(32.dp),
          ) {
            Box(contentAlignment = Alignment.Center) {
              Text(
                "$step",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.ExtraBold,
              )
            }
          }
        }
        Text(
          title,
          style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardTitle,
          color = cs.onSurface,
          modifier = Modifier.weight(1f),
        )
      }
      io.github.abhimanyuraj8252.ondalira.presentation.components.AppBulletTextList(items)
    }
  }
}

/**
 * Health summary card for Installed/Recovery: counts that wrap into chips on
 * narrow screens (never overflow), theme-conflict and Safe Mode state in
 * plain words. All values come from [PluginHealth.summarize].
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PluginHealthCard(summary: PluginHealthSummary, paused: Boolean) {
  val cs = MaterialTheme.colorScheme
  PluginGroup(
    "Plugin Health",
    subtitle =
      if (paused) {
        "Safe Mode is on — everything is paused, stock UI restored."
      } else {
        "Live state of every installed V2 plugin."
      },
  ) {
    Column(
      modifier = Modifier.padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        PluginHealthCountChip("${summary.active} active", healthy = summary.active > 0)
        PluginHealthCountChip("${summary.disabled} disabled", healthy = true)
        if (summary.blocked > 0) {
          PluginHealthCountChip("${summary.blocked} blocked", healthy = false)
        }
        if (summary.quarantined > 0) {
          PluginHealthCountChip("${summary.quarantined} quarantined", healthy = false)
        }
        if (summary.importOnly > 0) {
          PluginHealthCountChip("${summary.importOnly} import-only", healthy = true)
        }
        PluginHealthCountChip("${summary.total} installed", healthy = true)
      }
      when {
        summary.themeConflict ->
          AppNotice(
            "Theme conflict: ${summary.enabledThemes.joinToString()} are all enabled, " +
              "but only one plugin theme can be live" +
              (summary.themeOwnerId?.let { " — '$it' is applied now." } ?: ".") +
              " Disable the others to keep colors predictable.",
            error = true,
          )
        summary.themeOwnerId != null && !paused ->
          AppSecondaryText("Live plugin theme: ${summary.themeOwnerId}")
        else ->
          AppSecondaryText("Stock theme is showing; no plugin colors are live.")
      }
    }
  }
}

@Composable
private fun PluginHealthCountChip(label: String, healthy: Boolean) {
  val cs = MaterialTheme.colorScheme
  Surface(
    shape = RoundedCornerShape(50),
    color = if (healthy) cs.primaryContainer.copy(alpha = 0.55f) else cs.errorContainer.copy(alpha = 0.6f),
  ) {
    Text(
      text = label,
      style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.chipLabel,
      color = if (healthy) cs.onPrimaryContainer else cs.onErrorContainer,
      modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
      maxLines = 1,
      softWrap = false,
    )
  }
}

/** Accent/surface swatches for a theme bundle; hex stays readable and copyable via entry preview. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PluginThemeSwatches(tokens: PluginThemeTokens) {
  val cs = MaterialTheme.colorScheme
  FlowRow(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    listOfNotNull(
      "Accent" to tokens.accentHex,
      tokens.surfaceHex?.let { "Surface" to it },
    ).forEach { (label, hex) ->
      val argb = PluginThemeStore.parseHexColor(hex)
      Surface(
        shape = RoundedCornerShape(14.dp),
        color = cs.surfaceContainerHigh,
        border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.3f)),
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (argb != null) Color(argb) else cs.surfaceVariant,
            border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.45f)),
            modifier = Modifier.size(26.dp),
          ) {}
          Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
              label,
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
              color = cs.onSurfaceVariant,
              maxLines = 1,
            )
            Text(
              hex.uppercase(),
              style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
              color = cs.onSurface,
              maxLines = 1,
            )
          }
        }
      }
    }
  }
}

/** Full-theme token swatches: every declared color plus radius/font/icon facts. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun PluginFullThemeSwatches(tokens: PluginFullThemeTokens) {
  val cs = MaterialTheme.colorScheme
  Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      listOfNotNull(
        tokens.accentHex?.let { "Accent" to it },
        tokens.surfaceHex?.let { "Surface" to it },
        tokens.backgroundHex?.let { "Background" to it },
        tokens.onSurfaceHex?.let { "On surface" to it },
        tokens.primaryHex?.let { "Primary" to it },
        tokens.secondaryHex?.let { "Secondary" to it },
        tokens.errorHex?.let { "Error" to it },
      ).forEach { (label, hex) ->
        val argb = PluginThemeStore.parseHexColor(hex)
        Surface(
          shape = RoundedCornerShape(14.dp),
          color = cs.surfaceContainerHigh,
          border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.3f)),
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Surface(
              shape = RoundedCornerShape(8.dp),
              color = if (argb != null) Color(argb) else cs.surfaceVariant,
              border = BorderStroke(0.75.dp, cs.outlineVariant.copy(alpha = 0.45f)),
              modifier = Modifier.size(26.dp),
            ) {}
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
              Text(
                label,
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.cardMeta,
                color = cs.onSurfaceVariant,
                maxLines = 1,
              )
              Text(
                hex.uppercase(),
                style = io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraText.codeText,
                color = cs.onSurface,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
    val facts =
      listOfNotNull(
        tokens.cornerRadiusDp?.let { "Corner radius ${it}dp" },
        tokens.fontAsset?.let { "Font: $it" },
        tokens.iconPack.takeIf { it.isNotEmpty() }
          ?.let { "Icons: ${it.keys.sorted().joinToString()}" },
      )
    if (facts.isNotEmpty()) {
      AppSecondaryText(facts.joinToString(" · "))
    }
    PluginFullTheme.contrastWarnings(tokens).forEach { warning ->
      AppNotice(warning, error = true)
    }
  }
}
