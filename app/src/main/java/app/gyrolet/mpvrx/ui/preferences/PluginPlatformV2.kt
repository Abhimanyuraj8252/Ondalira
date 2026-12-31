// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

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
      val entryBytes = readEntryBytes(openStream, manifest.entry)
        ?: error("Manifest entry file not found in archive: ${manifest.entry}")
      val entryPreview =
        if (manifest.runtime == "wasm") {
          "WebAssembly binary · ${entryBytes.size} bytes · SHA-256 ${sha256Hex(entryBytes).take(16)}…"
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

  fun install(context: Context, bundle: InstalledBundleV2, archiveBytes: ByteArray): List<InstalledBundleV2> {
    val safeFolder = bundle.manifest.id.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
    val dir = File(File(context.filesDir, "ondalira_plugins_v2"), safeFolder)
    dir.mkdirs()
    File(dir, "package.vqp").writeBytes(archiveBytes)
    return finishInstall(context, bundle)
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
      val safeFolder = bundle.manifest.id.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
      val dir = File(File(context.filesDir, "ondalira_plugins_v2"), safeFolder)
      dir.mkdirs()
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
      finishInstall(context, bundle)
    }

  private fun finishInstall(context: Context, bundle: InstalledBundleV2): List<InstalledBundleV2> {
    val next = listOf(bundle.copy(enabled = false, grantScope = "Deny")) + all(context).filterNot { it.manifest.id == bundle.manifest.id }
    saveAll(context, next)
    PluginActivityLog.record(context, bundle.manifest.id, "installed", "v${bundle.manifest.version} (${bundle.manifest.runtime}, ${bundle.sizeBytes} B)")
    return next
  }

  fun uninstall(context: Context, pluginId: String, deleteData: Boolean): List<InstalledBundleV2> {
    if (deleteData) {
      val safeFolder = pluginId.replace(Regex("""[^a-zA-Z0-9._-]"""), "_")
      File(File(context.filesDir, "ondalira_plugins_v2"), safeFolder).deleteRecursively()
    }
    val next = all(context).filterNot { it.manifest.id == pluginId }
    saveAll(context, next)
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
    }

  fun pauseAll(context: Context): List<InstalledBundleV2> {
    val next = all(context).map { it.copy(enabled = false) }
    saveAll(context, next)
    PluginActivityLog.record(context, "host", "safe_mode", "Disabled all V2 plugin bundles")
    return next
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
