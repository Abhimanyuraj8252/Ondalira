// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import java.util.concurrent.ConcurrentHashMap

data class PluginQuotaStatus(
  val usedBytes: Long,
  val limitBytes: Long = PluginInvocationBroker.DEFAULT_PROFILE_STORAGE_LIMIT_BYTES,
  val withinLimit: Boolean = usedBytes <= limitBytes,
)

/**
 * Thread-safe invocation broker implementing Section 14.4/14.6 guarantees:
 * - Single-use grant consumption (prevents duplicate replay across concurrent taps)
 * - Stale media-session rejection
 * - Per-profile 10 MiB storage quota check
 * - Automatic quarantine after 3 consecutive failures
 */
object PluginInvocationBroker {
  const val DEFAULT_PROFILE_STORAGE_LIMIT_BYTES = 10L * 1024L * 1024L
  const val QUARANTINE_FAILURE_THRESHOLD = 3

  private val consumedInvocations = ConcurrentHashMap.newKeySet<String>()
  private val failureCounts = ConcurrentHashMap<String, Int>()
  private val quarantined = ConcurrentHashMap.newKeySet<String>()

  fun consumeInvocationId(invocationId: String): Boolean {
    if (invocationId.isBlank()) return false
    return consumedInvocations.add(invocationId)
  }

  fun isSessionCurrent(snapshotSessionId: String?, activeSessionId: String?): Boolean =
    !snapshotSessionId.isNullOrBlank() && snapshotSessionId == activeSessionId

  fun checkStorageQuota(currentUsedBytes: Long, incomingBytes: Long): PluginQuotaStatus {
    val total = currentUsedBytes.coerceAtLeast(0L) + incomingBytes.coerceAtLeast(0L)
    return PluginQuotaStatus(usedBytes = total, withinLimit = total <= DEFAULT_PROFILE_STORAGE_LIMIT_BYTES)
  }

  fun recordFailure(pluginId: String): Boolean {
    val count = failureCounts.merge(pluginId, 1, Int::plus) ?: 1
    val nowQuarantined = count >= QUARANTINE_FAILURE_THRESHOLD
    if (nowQuarantined) quarantined.add(pluginId)
    return nowQuarantined
  }

  fun recordSuccess(pluginId: String) {
    failureCounts.remove(pluginId)
  }

  fun isQuarantined(pluginId: String): Boolean = pluginId in quarantined

  fun clearQuarantine(pluginId: String) {
    failureCounts.remove(pluginId)
    quarantined.remove(pluginId)
  }

  fun resetForTests() {
    consumedInvocations.clear()
    failureCounts.clear()
    quarantined.clear()
  }
}
