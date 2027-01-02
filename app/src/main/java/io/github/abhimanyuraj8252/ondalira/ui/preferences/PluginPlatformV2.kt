// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.net.URI
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.zip.ZipInputStream
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request

@Serializable
data class PluginHostApiRange(
  val min: Int = 1,
  val max: Int = 1,
)

@Serializable
data class PluginActionSpec(
  val id: String,
  val slot: String = "player.more",
  val title: String,
)

/** One plugin-owned setting declared in the manifest; rendered by the host (settings.own). */
@Serializable
data class PluginSettingSpec(
  val key: String,
  val title: String,
  /** boolean | string | number */
  val type: String = "string",
  val defaultValue: String = "",
)

@Serializable
data class PluginManifestV2(
  val schemaVersion: Int = 1,
  val id: String,
  val name: String,
  val version: String = "1.0.0",
  val author: String = "",
  val description: String = "",
  val hostApi: PluginHostApiRange = PluginHostApiRange(),
  val runtime: String = "js-module",
  val entry: String,
  val permissions: List<String> = emptyList(),
  val allowedDomains: List<String> = emptyList(),
  val actions: List<PluginActionSpec> = emptyList(),
  /** Other plugins that must be installed (and enabled) before this one runs. */
  val dependencies: List<PluginDependency> = emptyList(),
  /** Plugin-owned settings; requires the settings.own permission. */
  val settings: List<PluginSettingSpec> = emptyList(),
  /** Dynamic UI elements rendered at extension points (ExtensionPointRegistry). */
  val contributions: List<PluginContribution> = emptyList(),
  /**
   * Whole-screen replacements (ui.screen + ui.action): each names a stock
   * screen and a top-level `page` contribution. The host forces
   * [ScreenReplacement.pluginId] to this manifest's id, so authors may omit
   * it or repeat it; a different id is rejected at install. Nothing replaces
   * anything until the user approves that exact replacement in Plugins.
   */
  val screenReplacements: List<ScreenReplacement> = emptyList(),
  /**
   * Bottom-navigation tabs (ui.navTab + ui.action): label, package icon
   * asset and a top-level `page` contribution, shown only after per-tab
   * user approval in Plugins. [PluginNavTab.pluginId] is host-forced as above.
   */
  val navTabs: List<PluginNavTab> = emptyList(),
)

/**
 * The previous installed version of a bundle, kept on update so the user can
 * roll back. Its package bytes live next to the current ones as
 * `package.prev.vqp`; [sha256] is re-verified before any rollback.
 */
@Serializable
data class PreviousBundleV2(
  val manifest: PluginManifestV2,
  val sha256: String,
  val sizeBytes: Long,
  val files: List<String>,
  val entryPreview: String,
  val sourceLabel: String = "Local unsigned package",
  val installedAtMs: Long = 0L,
)

@Serializable
data class InstalledBundleV2(
  val manifest: PluginManifestV2,
  val sha256: String,
  val sizeBytes: Long,
  val files: List<String>,
  val entryPreview: String,
  val sourceLabel: String = "Local unsigned package",
  val enabled: Boolean = false,
  val grantScope: String = "Deny", // Deny | Allow once | While enabled | Always
  val failureCount: Int = 0,
  val lastError: String? = null,
  val installedAtMs: Long = System.currentTimeMillis(),
  /** Version replaced by the last update, available for rollback. */
  val previous: PreviousBundleV2? = null,
  /**
   * Permissions/domains an update added that the user has not consented to
   * yet. Non-empty means the bundle was left disabled + denied on update;
   * granting a scope in Plugins is the consent and clears this list.
   */
  val pendingConsent: List<String> = emptyList(),
  /**
   * Declared permissions the user individually revoked in Plugins
   * (per-permission control on top of [grantScope]). The broker denies
   * these even when the scope grants; revoking player.read/ui.action
   * hides the plugin's UI and blocks execution until re-allowed.
   */
  val deniedPermissions: List<String> = emptyList(),
)

@Serializable
data class PluginLogEvent(
  val timestampMs: Long,
  val pluginId: String,
  val action: String,
  val detail: String,
)

object PluginPlatformV2 {
  // No fixed developer-facing package/script size caps (the old 512 KiB bundle,
  // 128 KiB script, 8 KiB / 4 KiB API 1 limits are removed). The only size
  // guard left is an adaptive decompression-abuse budget: an archive may
  // unpack to at most max(64 MiB, 100x its compressed size). Legitimate large
  // assets (already-compressed media, big scripts) pass; zip bombs that
  // expand far beyond their compressed size do not.
  private const val DECOMPRESSION_FLOOR_BYTES = 64L * 1024 * 1024
  private const val DECOMPRESSION_MAX_RATIO = 100L
  const val SUPPORTED_HOST_API = 1

  /** True when [unpackedBytes] is abusive expansion of a [compressedBytes] archive. */
  fun isDecompressionAbuse(compressedBytes: Long, unpackedBytes: Long): Boolean =
    unpackedBytes > maxOf(DECOMPRESSION_FLOOR_BYTES, compressedBytes.coerceAtLeast(0L) * DECOMPRESSION_MAX_RATIO)

  val supportedRuntimes = setOf("js-module", "lua-restricted", "theme-json", "recipe-json", "wasm")

  val knownPermissions =
    setOf(
      "player.read",
      "player.control",
      "markers.write",
      "queue.write",
      "library.read",
      "library.edit",
      "files.pick",
      "files.export",
      "ui.panel",
      "ui.action",
      "ui.theme",
      "ui.screen",
      "ui.navTab",
      "subtitles.read",
      "subtitles.write",
      "downloads.read",
      "downloads.enqueue",
      "network.request",
      "tools.run",
      "events.subscribe",
      "storage.private",
      "settings.own",
    )

  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
  private val idRegex = Regex("""^[a-z][a-z0-9._-]{2,79}$""")
  private val scriptNameRegex = Regex("""^[A-Za-z0-9][A-Za-z0-9._-]{0,63}\.(lua|js|mjs)$""", RegexOption.IGNORE_CASE)

  fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  fun isSafeArchivePath(rawName: String): Boolean {
    if (rawName.isBlank() || rawName.startsWith("/") || rawName.startsWith("\\")) return false
    if (rawName.contains('\\') || rawName.contains('\u0000')) return false
    val segments = rawName.split('/')
    return segments.none { it == ".." || it == "." || it.isEmpty() }
  }

  fun sanitizeScriptFilename(raw: String): String {
    val leaf = raw.substringAfterLast('/').substringAfterLast('\\').trim()
    val cleaned = leaf.replace(Regex("""[^A-Za-z0-9._-]"""), "_")
    require(scriptNameRegex.matches(cleaned)) {
      "Filename must end with .lua, .js, or .mjs and contain safe characters only."
    }
    return cleaned
  }

  fun isValidSinglePluginUrl(url: String): Boolean =
    runCatching {
      val uri = URI(url.trim())
      url.length <= 512 &&
        uri.scheme == "https" &&
        uri.rawAuthority == "raw.githubusercontent.com" &&
        uri.rawQuery == null &&
        uri.rawFragment == null &&
        uri.rawPath.matches(Regex("/[A-Za-z0-9._/-]+\\.(vqp|json|lua|js|mjs)")) &&
        uri.rawPath.drop(1).split('/').let { it.size >= 4 && it.none { seg -> seg in setOf("", ".", "..") } }
    }.getOrDefault(false)

  /** Streamed SHA-256 of a file; never loads it into memory. */
  fun sha256Hex(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    FileInputStream(file).use { input ->
      val buf = ByteArray(64 * 1024)
      while (true) {
        val read = input.read(buf)
        if (read < 0) break
        digest.update(buf, 0, read)
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it) }
  }

  private fun validateManifest(manifest: PluginManifestV2) {
    require(manifest.schemaVersion == 1) { "Unsupported manifest schemaVersion: ${manifest.schemaVersion}" }
    require(idRegex.matches(manifest.id)) { "Invalid plugin ID: ${manifest.id}" }
    require(manifest.name.isNotBlank() && manifest.name.length <= 120) { "Plugin name must be 1..120 characters." }
    require(manifest.hostApi.min <= SUPPORTED_HOST_API && manifest.hostApi.max >= SUPPORTED_HOST_API) {
      "Incompatible hostApi range (${manifest.hostApi.min}..${manifest.hostApi.max}); this host supports API $SUPPORTED_HOST_API."
    }
    require(manifest.runtime in supportedRuntimes) {
      "Unsupported runtime '${manifest.runtime}'. Supported: ${supportedRuntimes.joinToString()}"
    }
    require(manifest.permissions.all { it in knownPermissions }) { "Unknown permission" }
    require(PluginRegistry.parseVersion(manifest.version) != null) {
      "Plugin version '${manifest.version}' is not semantic (major.minor.patch)."
    }
    require(manifest.dependencies.none { it.id == manifest.id }) { "Plugin cannot depend on itself." }
    require(manifest.dependencies.all { idRegex.matches(it.id) }) { "Invalid dependency plugin ID." }
    require(manifest.dependencies.distinctBy { it.id }.size == manifest.dependencies.size) {
      "Duplicate dependency entries."
    }
    require(manifest.dependencies.all { it.minVersion.isBlank() || PluginRegistry.parseVersion(it.minVersion) != null }) {
      "Dependency minVersion must be semantic (major.minor.patch)."
    }
    require(manifest.settings.isEmpty() || "settings.own" in manifest.permissions) {
      "Manifest declares settings but not the settings.own permission."
    }
    require(manifest.settings.distinctBy { it.key }.size == manifest.settings.size) {
      "Duplicate setting keys."
    }
    require(
      manifest.settings.all {
        it.key.matches(Regex("^[A-Za-z0-9_.-]{1,64}$")) && it.title.isNotBlank() &&
          it.type in setOf("boolean", "string", "number")
      },
    ) { "Invalid setting declaration (key, title or type)." }
    // UI power declarations: permission-gated, page-bound, structurally
    // valid. pluginId is host-forced to the manifest id; declaring another
    // plugin's id is an impersonation attempt and is rejected, not rewritten.
    if (manifest.screenReplacements.isNotEmpty()) {
      require("ui.screen" in manifest.permissions && "ui.action" in manifest.permissions) {
        "Manifest declares screenReplacements but not the ui.screen + ui.action permissions."
      }
      require(manifest.screenReplacements.all { it.pluginId.isBlank() || it.pluginId == manifest.id }) {
        "Screen replacement pluginId must be this plugin's id (${manifest.id})."
      }
      val normalized = manifest.screenReplacements.map { it.copy(pluginId = manifest.id) }
      val issues = PluginScreenReplacements.validateAll(normalized)
      require(issues.isEmpty()) { issues.joinToString(" ") }
      require(
        normalized.all { replacement ->
          manifest.contributions.any { it.id == replacement.pageId && it.type == "page" }
        },
      ) { "Every screen replacement must name a top-level page contribution in this manifest." }
    }
    if (manifest.navTabs.isNotEmpty()) {
      require("ui.navTab" in manifest.permissions && "ui.action" in manifest.permissions) {
        "Manifest declares navTabs but not the ui.navTab + ui.action permissions."
      }
      require(manifest.navTabs.all { it.pluginId.isBlank() || it.pluginId == manifest.id }) {
        "Navigation tab pluginId must be this plugin's id (${manifest.id})."
      }
      val normalized = manifest.navTabs.map { it.copy(pluginId = manifest.id) }
      val issues = PluginNavTabs.validateAll(normalized)
      require(issues.isEmpty()) { issues.joinToString(" ") }
      require(
        normalized.all { tab ->
          manifest.contributions.any { it.id == tab.pageId && it.type == "page" }
        },
      ) { "Every navigation tab must name a top-level page contribution in this manifest." }
    }
    require(isSafeArchivePath(manifest.entry)) { "Unsafe entry path: ${manifest.entry}" }
  }

  /**
   * Validates a Section 14.4 `.vqp`/`.zip` plugin archive (manifest.json + entry module).
   * Streamed two-pass inspection: pass 1 validates every entry (zip-slip, duplicate/
   * case-colliding paths, executable payloads, decompression abuse) while discarding
   * asset bytes; pass 2 reads only the entry module. Large asset packs are never held
   * in memory. The manifest and entry module themselves are read fully (the entry is
   * sandbox-scanned), so a gigantic single entry script still needs RAM for that entry.
   * Never executes any code during inspection.
   */
  fun inspectBundleArchive(
    bytes: ByteArray,
    sourceLabel: String = "Local unsigned package",
  ): Result<InstalledBundleV2> =
    if (bytes.isEmpty()) {
      Result.failure(IllegalArgumentException("Archive is empty."))
    } else {
      inspectBundleArchiveStream({ ByteArrayInputStream(bytes) }, bytes.size.toLong(), sha256Hex(bytes), sourceLabel)
    }

  /** Streamed-to-disk variant for large bundles; see [inspectBundleArchive]. */
  fun inspectBundleArchiveFile(
    file: File,
    sourceLabel: String = "Local unsigned package",
  ): Result<InstalledBundleV2> = runCatching {
    require(file.isFile && file.length() > 0L) { "Archive is empty." }
    inspectBundleArchiveStream({ FileInputStream(file) }, file.length(), sha256Hex(file), sourceLabel).getOrThrow()
  }

  private fun inspectBundleArchiveStream(
    openStream: () -> InputStream,
    compressedBytes: Long,
    sha256: String,
    sourceLabel: String,
  ): Result<InstalledBundleV2> =
    runCatching {
      val names = linkedSetOf<String>()
      val seenLower = hashSetOf<String>()
      var manifestBytes: ByteArray? = null
      var totalUnpacked = 0L

      ZipInputStream(openStream()).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          if (entry.isDirectory) {
            require(zip.read() == -1) { "Invalid directory payload" }
            zip.closeEntry()
            continue
          }
          val name = entry.name
          require(isSafeArchivePath(name)) { "Unsafe path rejected: $name" }
          require(seenLower.add(name.lowercase(Locale.ROOT))) {
            "Duplicate or case-colliding file rejected: $name"
          }
          val lowerExt = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
          require(lowerExt !in setOf("so", "dex", "apk", "jar", "exe", "sh")) {
            "Executable binary payload rejected: $name"
          }
          val keep = name == "manifest.json"
          val out = if (keep) java.io.ByteArrayOutputStream() else null
          val buf = ByteArray(64 * 1024)
          while (true) {
            val read = zip.read(buf)
            if (read < 0) break
            totalUnpacked += read
            require(!isDecompressionAbuse(compressedBytes, totalUnpacked)) {
              "Archive rejected: decompression abuse (unpacked far beyond its compressed size)."
            }
            out?.write(buf, 0, read)
          }
          if (keep) manifestBytes = out!!.toByteArray()
          names += name
          zip.closeEntry()
        }
      }

      val manifestRaw = (manifestBytes ?: error("Missing root manifest.json"))
        .decodeToString(throwOnInvalidSequence = true)
      val manifest = json.decodeFromString(PluginManifestV2.serializer(), manifestRaw)
      validateManifest(manifest)
      require(manifest.entry in names) { "Manifest entry file not found in archive: ${manifest.entry}" }
      manifest.navTabs.forEach { tab ->
        require(tab.iconAsset in names) {
          "Navigation tab icon '${tab.iconAsset}' is not in the package."
        }
      }
      val entryBytes = readEntryBytes(openStream, manifest.entry)
        ?: error("Manifest entry file not found in archive: ${manifest.entry}")
      val entryPreview =
        if (manifest.runtime == "wasm") {
          "WebAssembly binary · ${entryBytes.size} bytes · SHA-256 ${sha256Hex(entryBytes).take(16)}…"
        } else if (manifest.runtime == "theme-json") {
          // A theme bundle's entry is a strict token document; validate it
          // for real at import so enabling can apply it live without ever
          // half-applying malformed colors. Eligibility (ui.theme only, no
          // actions/contributions) is surfaced in the manager, not hidden.
          require(entryBytes.size <= PluginFullTheme.MAX_ENTRY_BYTES) {
            "Theme entry is larger than ${PluginFullTheme.MAX_ENTRY_BYTES / 1024} KiB; a theme is tokens, not data."
          }
          val text = entryBytes.decodeToString(throwOnInvalidSequence = true)
          // Full token document (accent/surface/background/onSurface/
          // primary/secondary/error/cornerRadiusDp/fontAsset/iconPack),
          // strictly validated; font/icon assets must exist in the package.
          // Asset bytes are magic-validated when extracted for use.
          val parsedTheme = PluginFullTheme.parse(manifest.id, text, names).getOrThrow()
          require(parsedTheme.pluginId == manifest.id) { "Theme plugin mismatch." }
          text.take(2000)
        } else {
          val text = entryBytes.decodeToString(throwOnInvalidSequence = false)
          val scan = PluginRuntimeSandbox.scanSource(manifest.runtime, text)
          require(scan.allowed) { "Sandbox rejected entry: ${scan.findings.joinToString("; ")}" }
          text.take(2000)
        }

      InstalledBundleV2(
        manifest = manifest,
        sha256 = sha256,
        sizeBytes = compressedBytes,
        files = names.sorted(),
        entryPreview = entryPreview,
        sourceLabel = sourceLabel,
        enabled = false,
        grantScope = "Deny",
      )
    }

  /** Reads one named entry from an archive file, streaming past everything else. */
  fun readEntryBytes(file: File, entryName: String): ByteArray? =
    readEntryBytes({ FileInputStream(file) }, entryName)

  private fun readEntryBytes(openStream: () -> InputStream, entryName: String): ByteArray? {
    ZipInputStream(openStream()).use { zip ->
      while (true) {
        val entry = zip.nextEntry ?: return null
        if (entry.name == entryName && !entry.isDirectory) return zip.readBytes()
        zip.closeEntry()
      }
    }
  }

  /** Entry names of a zip archive, streamed without retaining any payload. */
  fun archiveEntryNames(file: File): List<String> =
    runCatching {
      val names = mutableListOf<String>()
      ZipInputStream(FileInputStream(file)).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          if (!entry.isDirectory) names += entry.name
          zip.closeEntry()
        }
      }
      names
    }.getOrDefault(emptyList())

  /** Downloads a plugin file streamed to [dest]; the body is never held in memory. */
  fun fetchRemoteFileToFile(url: String, dest: File): Result<File> =
    runCatching {
      require(isValidSinglePluginUrl(url)) {
        "Only clean HTTPS raw.githubusercontent.com plugin URLs (.vqp, .json, .lua, .js, .mjs) are allowed."
      }
      val client =
        OkHttpClient.Builder()
          .followRedirects(false)
          .followSslRedirects(false)
          .callTimeout(15, TimeUnit.SECONDS)
          .build()
      client.newCall(Request.Builder().url(url.trim()).build()).execute().use { response ->
        require(response.code == 200) { "Server returned HTTP ${response.code}" }
        val body = checkNotNull(response.body) { "Empty response body" }
        dest.parentFile?.mkdirs()
        body.byteStream().use { input ->
          dest.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }
        require(dest.length() > 0L) { "Empty response body" }
        dest
      }
    }

  internal fun redactDiagnostics(
    appVersion: String,
    abi: String,
    apiLevel: Int,
    actions: List<InstalledAction>,
    bundles: List<InstalledBundleV2>,
    logs: List<PluginLogEvent>,
  ): String =
    buildString {
      appendLine("Ondalira Plugin Diagnostics (Redacted)")
      appendLine("App: $appVersion | Android API: $apiLevel | ABI: $abi")
      appendLine("Host Plugin API: $SUPPORTED_HOST_API | Sandbox: 32 MiB heap / 750 ms / 1 MiB return budget")
      appendLine()
      appendLine("API 1 Actions (${actions.size}):")
      actions.forEach {
        val status =
          when {
            it.failure != null -> "QUARANTINED (${it.failure})"
            it.enabled -> "ACTIVE"
            else -> "DISABLED"
          }
        appendLine("- ${it.action.id} [${it.action.operation}] · $status · rev=${it.revision} · signed=${it.signer != null}")
      }
      appendLine()
      appendLine("V2 Bundles (${bundles.size}):")
      bundles.forEach {
        appendLine("- ${it.manifest.id} v${it.manifest.version} [${it.manifest.runtime}] · enabled=${it.enabled} · scope=${it.grantScope} · failures=${it.failureCount} · sha256=${it.sha256.take(12)}")
        if (it.lastError != null) appendLine("  lastError: ${it.lastError}")
        if (it.previous != null) appendLine("  previous: v${it.previous.manifest.version} (rollback available)")
        if (it.pendingConsent.isNotEmpty()) {
          appendLine("  pendingConsent: ${it.pendingConsent.joinToString()}")
        }
        PluginHealth.dependencyIssues(it, bundles).forEach { issue ->
          appendLine("  dependency: ${issue.message}")
        }
      }
      appendLine()
      appendLine("Recent Activity (${logs.take(25).size}):")
      val fmt = SimpleDateFormat("HH:mm:ss", Locale.US)
      logs.take(25).forEach { ev ->
        appendLine("[${fmt.format(Date(ev.timestampMs))}] ${ev.pluginId} · ${ev.action}: ${ev.detail}")
      }
    }
}

object PluginBundleV2Store {
  private val revision = androidx.compose.runtime.mutableIntStateOf(0)
  internal val generation get() = revision.intValue
  private const val PREFS = "ondalira_plugins_v2"
  private const val KEY_LIST = "bundles_v2"
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun all(context: Context): List<InstalledBundleV2> =
    runCatching {
      val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, "[]") ?: "[]"
      json.decodeFromString(ListSerializer(InstalledBundleV2.serializer()), raw)
    }.getOrDefault(emptyList())

  fun saveAll(context: Context, list: List<InstalledBundleV2>) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_LIST, json.encodeToString(ListSerializer(InstalledBundleV2.serializer()), list))
      .apply()
    revision.intValue++
  }

  private fun bundleDir(context: Context, pluginId: String): File {
    val safeFolder = pluginId.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
    return File(File(context.filesDir, "ondalira_plugins_v2"), safeFolder)
  }

  /**
   * Keeps live theme tokens in step with a theme-json bundle's state after
   * any store mutation. Enabled + granting + dependencies satisfied applies
   * the tokens from the installed package (hash re-verified, entry parsed
   * strictly, broker-checked by [PluginThemeStore.apply]); anything else
   * clears tokens this bundle owns so the stock theme returns immediately.
   * Failures never break the store mutation itself — the bundle record is
   * already saved and [PluginThemeStore.activeTokens] gates display anyway.
   */
  private fun reconcileTheme(context: Context, record: InstalledBundleV2) {
    if (!PluginThemeBundle.isEligible(record.manifest)) return
    val catalog = all(context)
    val shouldApply =
      record.enabled &&
        record.grantScope in PluginPermissionBroker.grantingScopes &&
        PluginRegistry.dependenciesSatisfied(record, catalog)
    if (!shouldApply) {
      PluginThemeStore.clearOwnedByHost(context, record.manifest.id)
      PluginFullThemeStore.clearOwnedByHost(context, record.manifest.id)
      return
    }
    runCatching {
      val packageFile = File(bundleDir(context, record.manifest.id), "package.vqp")
      require(packageFile.isFile && PluginPlatformV2.sha256Hex(packageFile) == record.sha256) {
        "Installed theme package failed its integrity check."
      }
      val entryBytes =
        checkNotNull(PluginPlatformV2.readEntryBytes(packageFile, record.manifest.entry)) {
          "Theme entry missing from installed package."
        }
      require(entryBytes.size <= PluginFullTheme.MAX_ENTRY_BYTES) { "Theme entry too large." }
      val tokens =
        PluginFullTheme
          .parse(
            record.manifest.id,
            entryBytes.decodeToString(throwOnInvalidSequence = true),
            record.files.toSet(),
          )
          .getOrThrow()
      // Extract + magic-validate font/icon assets now (apply time, already
      // doing file work) so Theme/nav rendering is a cache hit; a bad asset
      // fails the whole theme instead of half-applying.
      tokens.fontAsset?.let { asset ->
        checkNotNull(PluginUiPowerHost.extractAsset(context, record, asset, font = true)) {
          "Theme font asset '$asset' is not a valid ttf/otf font."
        }
      }
      tokens.iconPack.values.forEach { asset ->
        checkNotNull(PluginUiPowerHost.extractAsset(context, record, asset, font = false)) {
          "Theme icon asset '$asset' is not a valid png/webp/svg icon."
        }
      }
      PluginFullThemeStore.apply(context, record, tokens).getOrThrow()
      // Legacy two-token store keeps the existing accent derivation; a full
      // theme without accent clears any legacy tokens this bundle owned.
      val legacy = tokens.toLegacyTokens()
      if (legacy != null) {
        PluginThemeStore.apply(context, record, legacy).getOrThrow()
      } else {
        PluginThemeStore.clearOwnedByHost(context, record.manifest.id)
      }
      PluginActivityLog.record(
        context,
        record.manifest.id,
        "theme_applied",
        listOfNotNull(
          tokens.accentHex?.let { "Accent $it" },
          tokens.surfaceHex?.let { "surface $it" },
          tokens.backgroundHex?.let { "background $it" },
          tokens.fontAsset?.let { "font $it" },
          tokens.iconPack.takeIf { it.isNotEmpty() }?.let { "${it.size} icon(s)" },
        ).joinToString(" · ").ifBlank { "Full theme tokens applied" },
      )
    }.onFailure { err ->
      PluginThemeStore.clearOwnedByHost(context, record.manifest.id)
      PluginFullThemeStore.clearOwnedByHost(context, record.manifest.id)
      PluginActivityLog.record(
        context,
        record.manifest.id,
        "theme_apply_failed",
        err.message ?: "Theme could not be applied",
      )
    }
  }

  /**
   * Copies the current package aside as `package.prev.vqp` before an update
   * overwrites it, streamed so large packages never enter memory. Returns
   * false when there is no readable current package to preserve; the update
   * then records no previous version instead of promising a rollback it
   * cannot perform.
   */
  private fun preserveCurrentPackage(dir: File): Boolean =
    runCatching {
      val current = File(dir, "package.vqp")
      if (!current.isFile || current.length() == 0L) return@runCatching false
      val tmp = File(dir, "package.prev.vqp.tmp")
      try {
        FileInputStream(current).use { input ->
          tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }
        val target = File(dir, "package.prev.vqp")
        if (!tmp.renameTo(target)) {
          tmp.copyTo(target, overwrite = true)
          tmp.delete()
        }
        true
      } catch (e: Exception) {
        tmp.delete()
        throw e
      }
    }.getOrDefault(false)

  fun install(context: Context, bundle: InstalledBundleV2, archiveBytes: ByteArray): List<InstalledBundleV2> {
    val existing = all(context).firstOrNull { it.manifest.id == bundle.manifest.id }
    val plan = PluginUpdatePolicy.plan(existing, bundle)
    val dir = bundleDir(context, bundle.manifest.id)
    dir.mkdirs()
    val preserved = plan.preservePrevious && preserveCurrentPackage(dir)
    File(dir, "package.vqp").writeBytes(archiveBytes)
    return finishInstall(context, bundle, existing, plan, preserved)
  }

  /**
   * Streamed install for large bundles: verifies the staged file still hashes to the
   * reviewed bundle, copies it to disk in chunks (never in memory) via a temp file +
   * rename, so a failed copy leaves any previous version intact.
   */
  fun installFromFile(context: Context, bundle: InstalledBundleV2, stagedFile: File): Result<List<InstalledBundleV2>> =
    runCatching {
      require(stagedFile.isFile && stagedFile.length() == bundle.sizeBytes) {
        "Staged package size changed since review; import it again."
      }
      require(PluginPlatformV2.sha256Hex(stagedFile) == bundle.sha256) {
        "Staged package changed since review; import it again."
      }
      val existing = all(context).firstOrNull { it.manifest.id == bundle.manifest.id }
      val plan = PluginUpdatePolicy.plan(existing, bundle)
      val dir = bundleDir(context, bundle.manifest.id)
      dir.mkdirs()
      val preserved = plan.preservePrevious && preserveCurrentPackage(dir)
      val tmp = File(dir, "package.vqp.tmp")
      try {
        FileInputStream(stagedFile).use { input ->
          tmp.outputStream().use { output -> input.copyTo(output, 64 * 1024) }
        }
        val target = File(dir, "package.vqp")
        if (!tmp.renameTo(target)) {
          tmp.copyTo(target, overwrite = true)
          tmp.delete()
        }
      } catch (e: Exception) {
        tmp.delete()
        throw e
      }
      finishInstall(context, bundle, existing, plan, preserved)
    }

  /**
   * Records an install/update per [PluginUpdatePolicy]: fresh installs land
   * disabled + denied, updates that ask for nothing new keep the consent
   * already given, and updates adding permissions/domains (or downgrading)
   * land disabled + denied with the new items as pending consent. The
   * replaced version is kept as [InstalledBundleV2.previous] for rollback
   * whenever its package was preserved.
   */
  private fun finishInstall(
    context: Context,
    bundle: InstalledBundleV2,
    existing: InstalledBundleV2?,
    plan: PluginInstallPlan,
    preserved: Boolean,
  ): List<InstalledBundleV2> {
    val record =
      bundle.copy(
        enabled = plan.enabled,
        grantScope = plan.grantScope,
        failureCount = if (plan.resetFailures) 0 else existing?.failureCount ?: 0,
        lastError = if (plan.resetFailures) null else existing?.lastError,
        installedAtMs = if (plan.samePackage && existing != null) existing.installedAtMs else bundle.installedAtMs,
        previous =
          when {
            plan.samePackage -> existing?.previous
            preserved && existing != null -> existing.snapshot()
            else -> null
          },
        pendingConsent = plan.pendingConsent,
        // Per-permission revokes survive an update for permissions the new
        // version still declares; newly added permissions are never in this
        // list (they go through pendingConsent instead).
        deniedPermissions =
          existing?.deniedPermissions.orEmpty()
            .filter { it in bundle.manifest.permissions },
      )
    val next = listOf(record) + all(context).filterNot { it.manifest.id == bundle.manifest.id }
    saveAll(context, next)
    if (existing == null || (plan.resetFailures && !plan.samePackage)) {
      // New code (or a fresh install after uninstall) starts with a clean
      // watchdog record; a stale quarantine must not brick it.
      PluginInvocationBroker.clearQuarantine(bundle.manifest.id)
    }
    val action =
      when {
        existing == null -> "installed"
        plan.samePackage -> "reinstalled"
        plan.pendingConsent.isNotEmpty() -> "updated_consent_required"
        else -> "updated"
      }
    val detail =
      if (existing == null) {
        "v${bundle.manifest.version} (${bundle.manifest.runtime}, ${bundle.sizeBytes} B)"
      } else {
        "v${existing.manifest.version} → v${bundle.manifest.version}" +
          if (plan.pendingConsent.isNotEmpty()) {
            "; new consent needed: ${plan.pendingConsent.joinToString()}"
          } else {
            ""
          }
      }
    PluginActivityLog.record(context, bundle.manifest.id, action, detail)
    // An update that keeps consent re-applies its (new) theme tokens; an
    // update needing consent / a fresh install clears any tokens it owned.
    reconcileTheme(context, record)
    return next
  }

  /**
   * Rolls back to the version kept by the last update. The previous package
   * is integrity-checked against its recorded SHA-256 before anything
   * moves, the two package files swap (so rolling back again redoes the
   * update), and the restored record lands disabled + denied for explicit
   * re-activation. Refuses with a clear reason when no previous version or
   * package is available.
   */
  fun rollback(context: Context, pluginId: String): Result<List<InstalledBundleV2>> =
    runCatching {
      val catalog = all(context)
      val current = catalog.firstOrNull { it.manifest.id == pluginId }
        ?: error("Plugin not installed: $pluginId")
      val previous = current.previous
        ?: error("No previous version is kept for $pluginId; rollback is unavailable.")
      val dir = bundleDir(context, pluginId)
      val currentFile = File(dir, "package.vqp")
      val previousFile = File(dir, "package.prev.vqp")
      require(previousFile.isFile) {
        "Previous package file for $pluginId is missing; rollback is unavailable."
      }
      require(PluginPlatformV2.sha256Hex(previousFile) == previous.sha256) {
        "Previous package for $pluginId failed its integrity check; rollback refused."
      }
      val swap = File(dir, "package.swap.tmp")
      swap.delete()
      val hadCurrent = currentFile.isFile
      if (hadCurrent) {
        check(currentFile.renameTo(swap)) { "Could not set the current package aside." }
      }
      if (!previousFile.renameTo(currentFile)) {
        if (hadCurrent) swap.renameTo(currentFile)
        error("Could not restore the previous package.")
      }
      if (hadCurrent && !swap.renameTo(previousFile)) {
        swap.copyTo(previousFile, overwrite = true)
        swap.delete()
      }
      val restored = previous.toBundle(previous = current.snapshot())
      val next = catalog.map { if (it.manifest.id == pluginId) restored else it }
      saveAll(context, next)
      reconcileTheme(context, restored)
      PluginInvocationBroker.clearQuarantine(pluginId)
      PluginActivityLog.record(
        context,
        pluginId,
        "rolled_back",
        "v${current.manifest.version} → v${previous.manifest.version} (disabled, permissions denied)",
      )
      next
    }

  /**
   * User recovery from watchdog quarantine: clears the failure streak and
   * the persisted broker quarantine. The bundle stays disabled + denied
   * until the user explicitly re-activates it.
   */
  fun resetQuarantine(context: Context, pluginId: String): Result<List<InstalledBundleV2>> =
    runCatching {
      val catalog = all(context)
      require(catalog.any { it.manifest.id == pluginId }) { "Plugin not installed: $pluginId" }
      val next =
        catalog.map { if (it.manifest.id == pluginId) PluginWatchdog.reset(it) else it }
      saveAll(context, next)
      PluginInvocationBroker.clearQuarantine(pluginId)
      PluginActivityLog.record(context, pluginId, "quarantine_reset", "Failure record cleared by user")
      next
    }

  fun uninstall(context: Context, pluginId: String, deleteData: Boolean): List<InstalledBundleV2> {
    if (deleteData) {
      bundleDir(context, pluginId).deleteRecursively()
    }
    val next = all(context).filterNot { it.manifest.id == pluginId }
    saveAll(context, next)
    PluginThemeStore.clearOwnedByHost(context, pluginId)
    PluginFullThemeStore.clearOwnedByHost(context, pluginId)
    PluginInvocationBroker.clearQuarantine(pluginId)
    PluginActivityLog.record(context, pluginId, "uninstalled", if (deleteData) "Removed package & private data" else "Removed package (kept data)")
    return next
  }

  /**
   * Persisted enable/disable through the registry: enabling is refused when
   * the catalog entry is inconsistent or dependencies are unsatisfied;
   * disabling always succeeds. Returns the new catalog, or a failure with a
   * clear reason (never throws for a refused enable).
   */
  fun setEnabled(context: Context, pluginId: String, enabled: Boolean): Result<List<InstalledBundleV2>> =
    PluginRegistry.withEnabled(all(context), pluginId, enabled).onSuccess { next ->
      saveAll(context, next)
      PluginActivityLog.record(context, pluginId, if (enabled) "enabled" else "disabled", "Registry state change")
      next.firstOrNull { it.manifest.id == pluginId }?.let { reconcileTheme(context, it) }
    }

  /**
   * Destructive emergency disable of every V2 bundle (enabled state is not
   * remembered). Safe Mode ([PluginSafeMode]) is the non-destructive path
   * the UI uses; this remains for a hard reset of bundle state.
   */
  fun pauseAll(context: Context): List<InstalledBundleV2> {
    val next = all(context).map { it.copy(enabled = false) }
    saveAll(context, next)
    PluginThemeStore.clearAllByHost(context)
    PluginFullThemeStore.clearAllByHost(context)
    PluginActivityLog.record(context, "host", "safe_mode", "Disabled all V2 plugin bundles")
    return next
  }

  /**
   * Hard Restore Stock UI: every V2 bundle disabled with grant scope reset
   * to Deny, live plugin theme tokens deleted, pending confirmation
   * requests and any published panel dropped, and Safe Mode engaged.
   * Packages, settings and private data are kept — each plugin must be
   * explicitly re-allowed afterwards. Unlike exiting Safe Mode, this does
   * not resume the previous enabled/grant state, because that state is
   * exactly what the user asked to discard.
   */
  fun restoreStockUi(context: Context): List<InstalledBundleV2> {
    val next = all(context).map { it.copy(enabled = false, grantScope = "Deny") }
    saveAll(context, next)
    PluginThemeStore.clearAllByHost(context)
    PluginFullThemeStore.clearAllByHost(context)
    PluginUiPowerApprovals.restoreAll(context)
    PluginPendingRequests.clear()
    PluginPanelState.clear()
    PluginSafeMode.set(context, true)
    PluginActivityLog.record(
      context,
      "host",
      "restore_stock_ui",
      "All plugins disabled and denied; stock UI restored",
    )
    return all(context)
  }
}

object PluginActivityLog {
  private const val PREFS = "ondalira_plugin_logs"
  private const val KEY_LOGS = "events"
  private const val MAX_EVENTS = 100
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun read(context: Context): List<PluginLogEvent> =
    runCatching {
      val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LOGS, "[]") ?: "[]"
      json.decodeFromString(ListSerializer(PluginLogEvent.serializer()), raw)
    }.getOrDefault(emptyList())

  fun record(context: Context, pluginId: String, action: String, detail: String) {
    val safeDetail = detail.take(160).replace(Regex("""/storage/[^\s]+"""), "[path]")
    val next = (listOf(PluginLogEvent(System.currentTimeMillis(), pluginId, action, safeDetail)) + read(context)).take(MAX_EVENTS)
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_LOGS, json.encodeToString(ListSerializer(PluginLogEvent.serializer()), next))
      .apply()
  }

  fun clear(context: Context) {
    context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_LOGS).apply()
  }
}
