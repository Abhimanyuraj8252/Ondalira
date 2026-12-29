// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class SnoozeDuration(val label: String, val durationMs: Long?) {
  ONE_HOUR("1 hour", 3_600_000L),
  ONE_DAY("24 hours", 86_400_000L),
  UNTIL_RESTORED("Until restored", null),
}

@Serializable
data class WatchInboxState(
  val pinnedKeys: Set<String> = emptySet(),
  /** Maps item key -> epochMillis when snooze expires (Long.MAX_VALUE means until restored). */
  val snoozedUntil: Map<String, Long> = emptyMap(),
  val mutedSources: Set<String> = emptySet(),
) {
  fun isSnoozed(key: String, nowMs: Long): Boolean {
    val expiry = snoozedUntil[key] ?: return false
    return expiry > nowMs
  }

  fun isSourceMuted(source: String?): Boolean {
    if (source.isNullOrBlank()) return false
    return source.trim().lowercase() in mutedSources
  }

  fun pruneExpired(nowMs: Long): WatchInboxState {
    val active = snoozedUntil.filterValues { it > nowMs }
    return if (active.size == snoozedUntil.size) this else copy(snoozedUntil = active)
  }

  fun togglePin(key: String): WatchInboxState =
    if (key in pinnedKeys) copy(pinnedKeys = pinnedKeys - key) else copy(pinnedKeys = pinnedKeys + key)

  fun snooze(key: String, duration: SnoozeDuration, nowMs: Long): WatchInboxState {
    val expiry = duration.durationMs?.let { nowMs + it } ?: Long.MAX_VALUE
    return pruneExpired(nowMs).copy(
      snoozedUntil = snoozedUntil.filterValues { it > nowMs } + (key to expiry),
      pinnedKeys = pinnedKeys - key,
    )
  }

  fun unsnooze(key: String): WatchInboxState = copy(snoozedUntil = snoozedUntil - key)

  fun muteSource(source: String): WatchInboxState {
    val normalized = source.trim().lowercase()
    if (normalized.isEmpty()) return this
    return copy(mutedSources = mutedSources + normalized)
  }

  fun unmuteSource(source: String): WatchInboxState {
    val normalized = source.trim().lowercase()
    return copy(mutedSources = mutedSources - normalized)
  }

  fun clearAllSnoozed(): WatchInboxState = copy(snoozedUntil = emptyMap())

  fun clearAllMuted(): WatchInboxState = copy(mutedSources = emptySet())

  fun activeSnoozedCount(nowMs: Long): Int = snoozedUntil.count { it.value > nowMs }
}

sealed class WatchInboxUndo {
  data class Snoozed(val key: String, val wasPinned: Boolean, val previousExpiry: Long?) : WatchInboxUndo()

  data class Muted(val source: String) : WatchInboxUndo()

  data class Snapshot(val previous: WatchInboxState) : WatchInboxUndo()
}

object WatchInboxStateCodec {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

  fun encode(state: WatchInboxState): String = json.encodeToString(state)

  fun decode(raw: String?, legacySnoozed: Set<String> = emptySet()): WatchInboxState {
    val parsed =
      if (raw.isNullOrBlank()) {
        WatchInboxState()
      } else {
        runCatching { json.decodeFromString<WatchInboxState>(raw) }.getOrDefault(WatchInboxState())
      }
    if (legacySnoozed.isEmpty()) return parsed
    val merged = parsed.snoozedUntil.toMutableMap()
    for (k in legacySnoozed) merged.putIfAbsent(k, Long.MAX_VALUE)
    return parsed.copy(snoozedUntil = merged)
  }

  fun applyUndo(state: WatchInboxState, undo: WatchInboxUndo): WatchInboxState =
    when (undo) {
      is WatchInboxUndo.Snoozed -> {
        val nextSnoozed =
          if (undo.previousExpiry == null) {
            state.snoozedUntil - undo.key
          } else {
            state.snoozedUntil + (undo.key to undo.previousExpiry)
          }
        val nextPins = if (undo.wasPinned) state.pinnedKeys + undo.key else state.pinnedKeys
        state.copy(snoozedUntil = nextSnoozed, pinnedKeys = nextPins)
      }
      is WatchInboxUndo.Muted -> state.unmuteSource(undo.source)
      is WatchInboxUndo.Snapshot -> undo.previous
    }

  fun <T> sortPinnedFirst(items: List<T>, keyOf: (T) -> String, pinnedKeys: Set<String>): List<T> =
    items.sortedByDescending { keyOf(it) in pinnedKeys }
}
