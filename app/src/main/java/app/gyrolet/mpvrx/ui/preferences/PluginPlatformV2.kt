// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import java.io.ByteArrayInputStream
import java.io.File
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
)

@Serializable
data class InstalledBundleV2(
  val manifest: PluginManifestV2,
  val sha256: String,
  val sizeBytes: Int,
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
  const val MAX_BUNDLE_ZIP_BYTES = 512 * 1024 // 512 KiB compressed archive limit
  const val MAX_UNPACKED_BYTES = 2 * 1024 * 1024 // 2 MiB total unpacked cap
  const val MAX_ARCHIVE_ENTRIES = 64
  const val MAX_SCRIPT_BYTES = 128 * 1024 // 128 KiB standalone .lua / .js / .mjs cap
  const val SUPPORTED_HOST_API = 1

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

  /**
   * Validates a full Section 14.4 `.vqp`/`.zip` plugin archive containing `manifest.json` + entry module.
   * Rejects zip-slip traversal, duplicate/case-colliding paths, decompression bombs, unsupported API ranges,
   * and missing entry files. Never executes any code during inspection.
   */
  fun inspectBundleArchive(
    bytes: ByteArray,
    sourceLabel: String = "Local unsigned package",
  ): Result<InstalledBundleV2> =
    runCatching {
      require(bytes.size in 1..MAX_BUNDLE_ZIP_BYTES) {
        "Archive size must be between 1 byte and ${MAX_BUNDLE_ZIP_BYTES / 1024} KiB."
      }
      val fileBytes = linkedMapOf<String, ByteArray>()
      val seenLower = hashSetOf<String>()
      var totalUnpacked = 0

      ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
        while (true) {
          val entry = zip.nextEntry ?: break
          if (entry.isDirectory) {
            require(zip.read() == -1) { "Invalid directory payload" }
            zip.closeEntry()
            continue
          }
          require(fileBytes.size < MAX_ARCHIVE_ENTRIES) { "Too many files in archive (max $MAX_ARCHIVE_ENTRIES)." }
          val name = entry.name
          require(isSafeArchivePath(name)) { "Unsafe path rejected: $name" }
          val lower = name.lowercase(Locale.ROOT)
          require(seenLower.add(lower)) { "Duplicate or case-colliding file rejected: $name" }
          val lowerExt = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
          require(lowerExt !in setOf("so", "dex", "apk", "jar", "exe", "sh")) {
            "Executable binary payload rejected: $name"
          }

          val buf = ByteArray(8192)
          val out = java.io.ByteArrayOutputStream()
          while (true) {
            val read = zip.read(buf)
            if (read < 0) break
            totalUnpacked += read
            require(totalUnpacked <= MAX_UNPACKED_BYTES) {
              "Archive exceeds unpacked limit (${MAX_UNPACKED_BYTES / 1024} KiB)."
            }
            out.write(buf, 0, read)
          }
          fileBytes[name] = out.toByteArray()
          zip.closeEntry()
        }
      }

      val manifestBytes = fileBytes["manifest.json"] ?: error("Missing root manifest.json")
      val manifestRaw = manifestBytes.decodeToString(throwOnInvalidSequence = true)
      val manifest = json.decodeFromString(PluginManifestV2.serializer(), manifestRaw)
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
      require(isSafeArchivePath(manifest.entry)) { "Unsafe entry path: ${manifest.entry}" }
      val entryBytes = fileBytes[manifest.entry] ?: error("Manifest entry file not found in archive: ${manifest.entry}")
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
        sha256 = sha256Hex(bytes),
        sizeBytes = bytes.size,
        files = fileBytes.keys.toList().sorted(),
        entryPreview = entryPreview,
        sourceLabel = sourceLabel,
        enabled = false,
        grantScope = "Deny",
      )
    }

  fun fetchRemoteFile(url: String): Result<ByteArray> =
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
        val maxLen = MAX_BUNDLE_ZIP_BYTES.toLong()
        app.gyrolet.mpvrx.preferences.BackupInputStream(body.byteStream(), maxLen).use { it.readBytes() }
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
      appendLine("Host Plugin API: $SUPPORTED_HOST_API | Sandbox: 32 MiB heap / 750 ms / 512 B cap")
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
