// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

/** A bundle may supply one explicit chapter button. No ambient player or filesystem bridge. */
internal object BundleActions {
  fun supported(m: PluginManifestV2): Boolean {
    val button = m.actions.singleOrNull() ?: return false
    val required = setOf("player.read", "ui.action")
    return button.slot in setOf("player.more", "player.chapters") &&
      button.title.isNotBlank() && button.title.length <= 40 &&
      m.allowedDomains.isEmpty() && m.permissions.toSet() == when (m.runtime) {
        "recipe-json" -> required + "markers.write"
        "js-module" -> required
        else -> return false
      }
  }

  fun decode(bundle: InstalledBundleV2, bytes: ByteArray): PlayerAction {
    val m = bundle.manifest
    require(supported(m) && PluginPlatformV2.sha256Hex(bytes) == bundle.sha256)
    require(PluginPlatformV2.inspectBundleArchive(bytes).getOrThrow().manifest == m)
    val source = ZipInputStream(bytes.inputStream()).use { zip ->
      while (checkNotNull(zip.nextEntry).name != m.entry) zip.closeEntry()
      zip.readBytes().also { require(it.size <= 2048) }.decodeToString(throwOnInvalidSequence = true)
    }
    val title = m.actions.single().title
    return if (m.runtime == "recipe-json") {
      val recipe = Json.decodeFromString(SceneRecipe.serializer(), source)
      PlayerAction(1, "recipe", title, recipe.label, "bookmark")
    } else {
      val body = source.trim()
      require(body.startsWith("export function onPosition(positionMs) {") && body.endsWith("}"))
      PlayerAction(1, "position", title, title, "javascript", body.substringAfter('{').dropLast(1))
    }
  }

  fun available(context: Context): List<InstalledBundleV2> =
    if (QuickScene.prefs(context).getBoolean("paused", false)) emptyList()
    else PluginBundleV2Store.all(context).filter {
      it.enabled && it.grantScope in setOf("Allow once", "While enabled", "Always") &&
        it.failureCount < 3 && !PluginInvocationBroker.isQuarantined(it.manifest.id) && supported(it.manifest)
    }

  // Grant decisions and all store mutations are serialized on the UI thread.
  suspend fun execute(
    context: Context,
    bundle: InstalledBundleV2,
    position: Long,
    invocationId: String? = null,
  ): Pair<Boolean, String> {
    check(bundle in available(context))
    val id = bundle.manifest.id
    if (invocationId != null) {
      check(PluginInvocationBroker.consumeInvocationId(invocationId)) { "Duplicate action invocation rejected" }
    }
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
      val action = withContext(Dispatchers.IO) {
        val file = File(context.filesDir, "ondalira_plugins_v2/$id/package.vqp")
        require(file.length() in 1L..PluginPlatformV2.MAX_BUNDLE_ZIP_BYTES.toLong())
        decode(bundle, file.readBytes())
      }
      check(generation == PluginBundleV2Store.generation)
      val result = if (action.script) TimeScript.run(context, action, position) else action.render(position)
      check(generation == PluginBundleV2Store.generation && !QuickScene.prefs(context).getBoolean("paused", false))
      if (claimed.failureCount != 0) replace(claimed, claimed.copy(failureCount = 0, lastError = null))
      PluginInvocationBroker.recordSuccess(id)
      PluginActivityLog.record(context, id, "chapter", "Action completed")
      return action.writes to result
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
