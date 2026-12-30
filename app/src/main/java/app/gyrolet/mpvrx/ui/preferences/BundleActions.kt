// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Mediated per-profile, per-plugin KV storage bridge (T-04/T-17).
 * Enforces key/value hygiene, 64 KiB per-plugin cap, and the 10 MiB per-profile quota via [PluginInvocationBroker].
 */
internal object PluginStorageBridge {
  const val MAX_PLUGIN_STORAGE_BYTES = 64 * 1024
  private const val MAX_KEYS = 64
  private const val MAX_VALUE_LEN = 4096
  private val keyRegex = Regex("^[A-Za-z0-9_.-]{1,64}$")
  private val json = Json { ignoreUnknownKeys = true }

  private fun sanitize(segment: String): String =
    segment.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(80).ifBlank { "default" }

  private fun fileFor(baseDir: File, profileId: String, pluginId: String): File =
    File(File(baseDir, "ondalira_plugin_storage/${sanitize(profileId)}"), "${sanitize(pluginId)}.json")

  fun readMap(baseDir: File, profileId: String, pluginId: String): Map<String, String> {
    val file = fileFor(baseDir, profileId, pluginId)
    if (!file.isFile || file.length() > MAX_PLUGIN_STORAGE_BYTES) return emptyMap()
    return runCatching {
      json.decodeFromString<Map<String, String>>(file.readText(Charsets.UTF_8))
    }.getOrDefault(emptyMap())
  }

  fun applyMutationsInDir(
    baseDir: File,
    profileId: String,
    pluginId: String,
    setEntries: Map<String, String>,
    removeKeys: List<String>,
    quotaCheck: (deltaBytes: Long) -> Boolean = { true },
  ): Result<Map<String, String>> =
    runCatching {
      val current = readMap(baseDir, profileId, pluginId).toMutableMap()
      val prevBytes = json.encodeToString(current as Map<String, String>).toByteArray(Charsets.UTF_8).size
      for (k in removeKeys) {
        current.remove(k)
      }
      for ((k, v) in setEntries) {
        require(keyRegex.matches(k)) { "Invalid storage key" }
        require(v.length <= MAX_VALUE_LEN) { "Storage value exceeds 4096 chars" }
        current[k] = v
      }
      require(current.size <= MAX_KEYS) { "Plugin storage key limit exceeded ($MAX_KEYS)" }
      val encoded = json.encodeToString(current as Map<String, String>).toByteArray(Charsets.UTF_8)
      require(encoded.size <= MAX_PLUGIN_STORAGE_BYTES) { "Plugin storage exceeds 64 KiB cap" }
      val delta = (encoded.size - prevBytes).coerceAtLeast(0).toLong()
      check(quotaCheck(delta)) { "Per-profile plugin storage quota exceeded (10 MiB limit)" }
      val target = fileFor(baseDir, profileId, pluginId)
      if (current.isEmpty()) {
        val _ = target.delete()
      } else {
        target.parentFile?.mkdirs()
        target.writeBytes(encoded)
      }
      current.toMap()
    }

  fun applyMutations(
    context: Context,
    profileId: String,
    pluginId: String,
    setEntries: Map<String, String>,
    removeKeys: List<String>,
  ): Result<Map<String, String>> =
    applyMutationsInDir(
      baseDir = context.filesDir,
      profileId = profileId,
      pluginId = pluginId,
      setEntries = setEntries,
      removeKeys = removeKeys,
      quotaCheck = { delta -> PluginInvocationBroker.checkProfileStorageQuota(context, profileId, delta).withinLimit },
    )
}

/**
 * Supports bounded chapter/more-slot actions (1..4 actions per bundle).
 * Runtimes:
 * - `recipe-json`: declarative bookmark recipe
 * - `js-module`: isolated AndroidX JavaScriptSandbox supporting `onPosition(positionMs)`,
 *   generic `onAction(ctx, action)` with mediated KV storage, and optional `onEvent(ctx, event)` lifecycle hook
 *   (no ambient filesystem or network bridge).
 */
internal object BundleActions {
  const val MAX_ACTIONS_PER_BUNDLE = 4

  enum class JsEntryKind { ON_POSITION, ON_ACTION, ON_EVENT }

  data class DecodedBundleAction(
    val spec: PluginActionSpec,
    val playerAction: PlayerAction,
    val jsEntryKind: JsEntryKind = JsEntryKind.ON_POSITION,
    val allowsBookmarkWrite: Boolean = false,
  )

  fun supported(m: PluginManifestV2): Boolean {
    if (m.actions.isEmpty() || m.actions.size > MAX_ACTIONS_PER_BUNDLE) return false
    if (m.actions.map { it.id }.distinct().size != m.actions.size) return false
    val validActions = m.actions.all { button ->
      button.id.isNotBlank() &&
        button.slot in setOf("player.more", "player.chapters") &&
        button.title.isNotBlank() && button.title.length <= 40
    }
    if (!validActions || m.allowedDomains.isNotEmpty()) return false
    val perms = m.permissions.toSet()
    val required = setOf("player.read", "ui.action")
    return when (m.runtime) {
      "recipe-json" -> perms == required + "markers.write"
      "js-module" -> perms == required || perms == required + "markers.write"
      else -> false
    }
  }

  fun decode(bundle: InstalledBundleV2, bytes: ByteArray): PlayerAction =
    decodeAction(bundle, bytes, bundle.manifest.actions.first().id).playerAction

  fun decodeAction(bundle: InstalledBundleV2, bytes: ByteArray, actionId: String? = null): DecodedBundleAction {
    val m = bundle.manifest
    require(supported(m) && PluginPlatformV2.sha256Hex(bytes) == bundle.sha256)
    require(PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow().manifest == m)
    val source = ZipInputStream(bytes.inputStream()).use { zip ->
      while (checkNotNull(zip.nextEntry).name != m.entry) zip.closeEntry()
      zip.readBytes().also { require(it.size <= 2048) }.decodeToString(throwOnInvalidSequence = true)
    }
    val spec =
      if (actionId == null) m.actions.first()
      else requireNotNull(m.actions.firstOrNull { it.id == actionId }) { "Action not declared in manifest" }
    val allowsWrite = "markers.write" in m.permissions
    return if (m.runtime == "recipe-json") {
      val recipe = Json.decodeFromString(SceneRecipe.serializer(), source)
      DecodedBundleAction(
        spec = spec,
        playerAction = PlayerAction(1, "recipe", spec.title, recipe.label, "bookmark"),
        allowsBookmarkWrite = true,
      )
    } else {
      val body = source.trim()
      when {
        body.startsWith("export function onPosition(positionMs) {") && body.endsWith("}") ->
          DecodedBundleAction(
            spec = spec,
            playerAction = PlayerAction(1, "position", spec.title, spec.title, "javascript", body.substringAfter('{').dropLast(1)),
            jsEntryKind = JsEntryKind.ON_POSITION,
            allowsBookmarkWrite = false,
          )
        body.startsWith("export function onAction(ctx, action) {") && body.endsWith("}") -> {
          val fnBody = body.substringAfter('{').dropLast(1)
          DecodedBundleAction(
            spec = spec,
            playerAction = PlayerAction(1, "action", spec.title, spec.title, "javascript", fnBody),
            jsEntryKind = JsEntryKind.ON_ACTION,
            allowsBookmarkWrite = allowsWrite,
          )
        }
        body.startsWith("export function onEvent(ctx, event) {") && body.endsWith("}") -> {
          val fnBody = body.substringAfter('{').dropLast(1)
          DecodedBundleAction(
            spec = spec,
            playerAction = PlayerAction(1, "event", spec.title, spec.title, "javascript", fnBody),
            jsEntryKind = JsEntryKind.ON_EVENT,
            allowsBookmarkWrite = false,
          )
        }
        else -> error("Unsupported JS bundle entry; expected onPosition(positionMs), onAction(ctx, action), or onEvent(ctx, event)")
      }
    }
  }

  fun available(context: Context): List<InstalledBundleV2> {
    PluginInvocationBroker.attach(context)
    return if (QuickScene.prefs(context).getBoolean("paused", false)) emptyList()
    else PluginBundleV2Store.all(context).filter {
      it.enabled && it.grantScope in setOf("Allow once", "While enabled", "Always") &&
        it.failureCount < 3 && !PluginInvocationBroker.isQuarantined(it.manifest.id) && supported(it.manifest)
    }
  }

  // Grant decisions and all store mutations are serialized on the UI thread.
  suspend fun execute(
    context: Context,
    bundle: InstalledBundleV2,
    position: Long,
    invocationId: String? = null,
    actionId: String? = null,
    snapshotSessionId: String? = null,
    activeSessionId: String? = null,
    durationMs: Long = 0L,
    mediaTitle: String = "",
  ): Pair<Boolean, String> {
    PluginInvocationBroker.attach(context)
    check(bundle in available(context))
    val id = bundle.manifest.id
    val profileId = UserProfileStore.getActiveId(context)
    if (snapshotSessionId != null || activeSessionId != null) {
      check(PluginInvocationBroker.isSessionCurrent(snapshotSessionId, activeSessionId)) {
        "Stale playback session rejected"
      }
    }
    if (invocationId != null) {
      check(PluginInvocationBroker.consumeInvocationId(invocationId)) { "Duplicate action invocation rejected" }
    }
    val quota = PluginInvocationBroker.checkProfileStorageQuota(context, profileId, 0L)
    check(quota.withinLimit) { "Per-profile plugin storage quota exceeded (10 MiB limit)" }
    val once = bundle.grantScope == "Allow once"
    val claimed = if (once) bundle.copy(enabled = false, grantScope = "Deny") else bundle
    fun replace(old: InstalledBundleV2, next: InstalledBundleV2) {
      val entries = PluginBundleV2Store.all(context)
      check(old in entries)
      PluginBundleV2Store.saveAll(context, entries.map { if (it == old) next else it })
    }
    if (once) replace(bundle, claimed)
    val generation = PluginBundleV2Store.generation
    try {
      val decoded = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "ondalira_plugins_v2/$id/package.vqp")
        require(file.length() in 1L..PluginPlatformV2.MAX_BUNDLE_ZIP_BYTES.toLong())
        decodeAction(bundle, file.readBytes(), actionId)
      }
      check(generation == PluginBundleV2Store.generation)
      val result: Pair<Boolean, String> =
        when {
          !decoded.playerAction.script -> decoded.playerAction.writes to decoded.playerAction.render(position)
          decoded.jsEntryKind == JsEntryKind.ON_ACTION -> {
            val storageSnapshot = withContext(Dispatchers.IO) {
              PluginStorageBridge.readMap(context.filesDir, profileId, id)
            }
            val parsed = TimeScript.runActionFull(
              context = context,
              body = decoded.playerAction.source.orEmpty(),
              ctx = ActionScriptContext(
                positionMs = position,
                durationMs = durationMs,
                title = mediaTitle.take(80),
                profile = profileId,
                storage = storageSnapshot,
              ),
              spec = ActionScriptSpec(decoded.spec.id, decoded.spec.slot, decoded.spec.title),
              canWriteBookmark = decoded.allowsBookmarkWrite,
            )
            check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
            if (parsed.storageSet.isNotEmpty() || parsed.storageRemove.isNotEmpty()) {
              withContext(Dispatchers.IO) {
                PluginStorageBridge.applyMutations(context, profileId, id, parsed.storageSet, parsed.storageRemove).getOrThrow()
              }
            }
            parsed.writesBookmark to parsed.text
          }
          decoded.jsEntryKind == JsEntryKind.ON_EVENT -> {
            val storageSnapshot = withContext(Dispatchers.IO) {
              PluginStorageBridge.readMap(context.filesDir, profileId, id)
            }
            val parsed = TimeScript.runEvent(
              context = context,
              body = decoded.playerAction.source.orEmpty(),
              ctx = ActionScriptContext(
                positionMs = position,
                durationMs = durationMs,
                title = mediaTitle.take(80),
                profile = profileId,
                storage = storageSnapshot,
              ),
              eventName = decoded.spec.id,
            )
            check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
            if (parsed.storageSet.isNotEmpty() || parsed.storageRemove.isNotEmpty()) {
              withContext(Dispatchers.IO) {
                PluginStorageBridge.applyMutations(context, profileId, id, parsed.storageSet, parsed.storageRemove).getOrThrow()
              }
            }
            false to parsed.text
          }
          else -> false to TimeScript.run(context, decoded.playerAction, position)
        }
      check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
      if (claimed.failureCount != 0) replace(claimed, claimed.copy(failureCount = 0, lastError = null))
      PluginInvocationBroker.recordSuccess(id)
      PluginActivityLog.record(context, id, "chapter", "Action completed (${decoded.spec.id})")
      return result
    } catch (e: kotlinx.coroutines.CancellationException) {
      throw e
    } catch (e: Exception) {
      if (generation == PluginBundleV2Store.generation) {
        val failures = claimed.failureCount + 1
        PluginInvocationBroker.recordFailure(id)
        replace(claimed, claimed.copy(failureCount = failures, lastError = TimeScript.reason(e),
          enabled = claimed.enabled && failures < 3, grantScope = if (failures >= 3) "Deny" else claimed.grantScope))
        PluginActivityLog.record(context, id, "failed", TimeScript.reason(e))
      }
      throw e
    }
  }
}
