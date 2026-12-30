// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

data class PluginQuotaStatus(
  val usedBytes: Long,
  val limitBytes: Long = PluginInvocationBroker.DEFAULT_PROFILE_STORAGE_LIMIT_BYTES,
  val withinLimit: Boolean = usedBytes <= limitBytes,
)

@Serializable
private data class PersistedBrokerState(
  val consumedIds: List<String> = emptyList(),
  val failureCounts: Map<String, Int> = emptyMap(),
  val quarantined: List<String> = emptyList(),
)

/**
 * Thread-safe, process-restart-persistent invocation broker implementing Section 14.4/14.6 guarantees:
 * - Single-use grant consumption (prevents duplicate replay across concurrent taps & restarts)
 * - Stale media-session rejection
 * - Per-profile 10 MiB measured storage quota check
 * - Automatic quarantine after 3 consecutive failures (persisted across restarts)
 */
object PluginInvocationBroker {
  const val DEFAULT_PROFILE_STORAGE_LIMIT_BYTES = 10L * 1024L * 1024L
  const val QUARANTINE_FAILURE_THRESHOLD = 3
  private const val MAX_PERSISTED_INVOCATION_IDS = 512
  private const val PREFS_NAME = "ondalira_plugin_broker"
  private const val KEY_STATE = "broker_state_v1"

  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val persistLock = Any()

  @Volatile
  private var appContext: Context? = null

  private val consumedInvocations = LinkedHashSet<String>()
  private val failureCounts = ConcurrentHashMap<String, Int>()
  private val quarantined = ConcurrentHashMap.newKeySet<String>()

  fun attach(context: Context) {
    val ctx = context.applicationContext ?: context
    synchronized(persistLock) {
      if (appContext != null) return
      appContext = ctx
      loadLocked(ctx)
    }
  }

  private fun loadLocked(context: Context) {
    val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_STATE, null) ?: return
    val decoded = runCatching { json.decodeFromString<PersistedBrokerState>(raw) }.getOrNull() ?: return
    consumedInvocations.clear()
    decoded.consumedIds.takeLast(MAX_PERSISTED_INVOCATION_IDS).forEach { consumedInvocations.add(it) }
    failureCounts.clear()
    failureCounts.putAll(decoded.failureCounts)
    quarantined.clear()
    quarantined.addAll(decoded.quarantined)
  }

  private fun persistLocked() {
    val ctx = appContext ?: return
    val snapshot =
      PersistedBrokerState(
        consumedIds = consumedInvocations.toList().takeLast(MAX_PERSISTED_INVOCATION_IDS),
        failureCounts = HashMap(failureCounts),
        quarantined = quarantined.toList(),
      )
    val encoded = runCatching { json.encodeToString(snapshot) }.getOrNull() ?: return
    ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
      .edit()
      .putString(KEY_STATE, encoded)
      .apply()
  }

  fun consumeInvocationId(invocationId: String): Boolean {
    if (invocationId.isBlank()) return false
    synchronized(persistLock) {
      if (invocationId in consumedInvocations) return false
      consumedInvocations.add(invocationId)
      while (consumedInvocations.size > MAX_PERSISTED_INVOCATION_IDS) {
        val it = consumedInvocations.iterator()
        if (it.hasNext()) {
          val _ = it.next()
          it.remove()
        }
      }
      persistLocked()
      return true
    }
  }

  fun isSessionCurrent(snapshotSessionId: String?, activeSessionId: String?): Boolean =
    !snapshotSessionId.isNullOrBlank() && snapshotSessionId == activeSessionId

  fun checkStorageQuota(currentUsedBytes: Long, incomingBytes: Long): PluginQuotaStatus {
    val total = currentUsedBytes.coerceAtLeast(0L) + incomingBytes.coerceAtLeast(0L)
    return PluginQuotaStatus(usedBytes = total, withinLimit = total <= DEFAULT_PROFILE_STORAGE_LIMIT_BYTES)
  }

  fun measureProfileStorageBytes(context: Context, profileId: String): Long {
    val safeProfile = profileId.replace(Regex("[^a-z0-9_-]"), "_")
    val roots = listOf(
      File(context.filesDir, "ondalira_plugins_v2"),
      File(context.filesDir, "ondalira_plugin_storage/$safeProfile"),
    )
    return roots.sumOf(::directoryBytes)
  }

  private fun directoryBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    if (dir.isFile) return dir.length()
    return dir.listFiles()?.sumOf(::directoryBytes) ?: 0L
  }

  fun checkProfileStorageQuota(context: Context, profileId: String, incomingBytes: Long): PluginQuotaStatus {
    val used = measureProfileStorageBytes(context, profileId)
    return checkStorageQuota(used, incomingBytes)
  }

  fun recordFailure(pluginId: String): Boolean {
    synchronized(persistLock) {
      val count = failureCounts.merge(pluginId, 1, Int::plus) ?: 1
      val nowQuarantined = count >= QUARANTINE_FAILURE_THRESHOLD
      if (nowQuarantined) quarantined.add(pluginId)
      persistLocked()
      return nowQuarantined
    }
  }

  fun recordSuccess(pluginId: String) {
    synchronized(persistLock) {
      if (failureCounts.remove(pluginId) != null) {
        persistLocked()
      }
    }
  }

  fun isQuarantined(pluginId: String): Boolean = pluginId in quarantined

  fun clearQuarantine(pluginId: String) {
    synchronized(persistLock) {
      failureCounts.remove(pluginId)
      quarantined.remove(pluginId)
      persistLocked()
    }
  }

  fun resetForTests() {
    synchronized(persistLock) {
      appContext = null
      consumedInvocations.clear()
      failureCounts.clear()
      quarantined.clear()
    }
  }
}
