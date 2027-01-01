// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class BackupCategory(
  val id: String,
  val label: String,
  val prefFile: String?,
) {
  PLAYBACK_PROFILES("playback_profiles", "Playback Profiles", "ondalira_playback_profiles"),
  OFFLINE_PLANNER("offline_planner", "Offline Planner", "ondalira_offline_planner"),
  ACCESSIBILITY("accessibility", "Accessibility", "ondalira_accessibility"),
  PODCASTS("podcasts", "Podcasts & Feeds", "ondalira_podcasts"),
  DOWNLOAD_TEMPLATES("download_templates", "Download Templates", "ondalira_download_templates"),
  STUDY_MODE("study_mode", "Study Mode & Vocab", "ondalira_study_mode"),
  SCENE_NOTEBOOK("scene_notebook", "Scene Notebook", "ondalira_scene_notebook"),
  DASHBOARD("dashboard", "Personal Dashboard", "ondalira_dashboard"),
  WATCH_INBOX("watch_inbox", "Watch Inbox Pins & Mutes", "ondalira_watch_inbox"),
  USER_PROFILES("user_profiles", "Profiles & Kids Allow-List", "ondalira_user_profiles"),
  BOOKMARKS("bookmarks", "Playback Bookmarks", null),
  PLAYLISTS("playlists", "Playlists (No Credentials)", null),
  WATCH_STATE("watch_state", "Watch State & NEW Flags", null),
}

enum class BackupRestoreMode(val label: String) {
  MERGE("Merge (keep existing untouched)"),
  REPLACE("Replace selected categories"),
}

@Serializable
data class BackupBookmarkRecord(
  val mediaId: String,
  val positionMs: Long,
  val title: String,
  val createdAt: Long,
)

@Serializable
data class BackupPlaylistItemRecord(
  val filePath: String,
  val fileName: String,
  val position: Int,
  val addedAt: Long,
  val isFavorite: Boolean = false,
)

@Serializable
data class BackupPlaylistRecord(
  val name: String,
  val isAudio: Boolean = false,
  val createdAt: Long,
  val updatedAt: Long,
  val items: List<BackupPlaylistItemRecord> = emptyList(),
)

@Serializable
data class BackupWatchStateRecord(
  val mediaTitle: String,
  val lastPosition: Int,
  val timeRemaining: Int = 0,
  val hasBeenWatched: Boolean = false,
  val newLabelOverride: Boolean? = null,
)

@Serializable
data class BackupFullPlaylistSnapshot(
  val name: String,
  val isAudio: Boolean,
  val createdAt: Long,
  val updatedAt: Long,
  val items: List<BackupPlaylistItemRecord> = emptyList(),
)

/** Full reversible snapshot stored encrypted inside rollback.ondbak before any restore commits. */
@Serializable
data class BackupRollbackSnapshot(
  val schemaVersion: Int = CURRENT_ROLLBACK_SCHEMA,
  val profileId: String = "default",
  val preferences: Map<String, String> = emptyMap(),
  val affectedPrefFiles: List<String> = emptyList(),
  val bookmarks: List<BackupBookmarkRecord> = emptyList(),
  val playlists: List<BackupFullPlaylistSnapshot> = emptyList(),
  val watchStates: List<BackupWatchStateRecord> = emptyList(),
  val restoreBookmarks: Boolean = false,
  val restorePlaylists: Boolean = false,
  val restoreWatchStates: Boolean = false,
) {
  companion object {
    const val CURRENT_ROLLBACK_SCHEMA = 2
  }
}

@Serializable
data class BackupPayloadV2(
  val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
  val createdAtMs: Long = 0L,
  val preferences: Map<String, String> = emptyMap(),
  val bookmarks: List<BackupBookmarkRecord> = emptyList(),
  val playlists: List<BackupPlaylistRecord> = emptyList(),
  val watchStates: List<BackupWatchStateRecord> = emptyList(),
  val redactedCount: Int = 0,
  val categories: List<String> = emptyList(),
) {
  companion object {
    const val CURRENT_SCHEMA_VERSION = 2
  }
}

data class BackupPreviewSummary(
  val schemaVersion: Int,
  val totalEntries: Int,
  val bookmarkCount: Int,
  val playlistCount: Int,
  val watchStateCount: Int,
  val redactedCount: Int,
  val estimatedBytes: Int,
  val conflictCount: Int,
  val categoryCounts: Map<BackupCategory, Int>,
)

object EncryptedBackupV2Codec {
  private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
  private val legacyMapCodec = MapSerializer(String.serializer(), String.serializer())
  val allowedPrefFiles: Set<String> = BackupCategory.entries.mapNotNull { it.prefFile }.toSet()

  /** Strips secrets, credentials, device-local locks, and active plugin privilege grants. */
  fun isExcludedSecurityKey(key: String): Boolean {
    if (EncryptedBackupCrypto.isSecretKey(key)) return true
    val k = key.lowercase()
    return listOf("pin_lock", "grant", "biometric", "keystore", "auth_header", "session_cookie").any(k::contains)
  }

  fun encodeV2(payload: BackupPayloadV2): ByteArray {
    require(payload.schemaVersion <= BackupPayloadV2.CURRENT_SCHEMA_VERSION) {
      "Unsupported backup schema v${payload.schemaVersion}"
    }
    return json.encodeToString(payload).encodeToByteArray()
  }

  /** Decodes either v2 structured envelope or legacy v1 flat map seamlessly. */
  fun decodeAny(rawBytes: ByteArray): BackupPayloadV2 {
    val text = rawBytes.decodeToString(throwOnInvalidSequence = true).trim()
    require(text.startsWith("{")) { "Corrupt backup JSON" }
    val v2Attempt = runCatching { json.decodeFromString<BackupPayloadV2>(text) }.getOrNull()
    if (v2Attempt != null && (text.contains("\"schemaVersion\"") || text.contains("\"preferences\""))) {
      require(v2Attempt.schemaVersion in 1..BackupPayloadV2.CURRENT_SCHEMA_VERSION) {
        "This backup requires a newer version of Ondalira (schema v${v2Attempt.schemaVersion})."
      }
      return v2Attempt
    }
    val legacy = json.decodeFromString(legacyMapCodec, text)
    return BackupPayloadV2(
      schemaVersion = 1,
      preferences = legacy,
      categories = legacy.keys.map { it.substringBefore("::") }.distinct(),
    )
  }

  fun buildPreview(
    payload: BackupPayloadV2,
    currentPreferences: Map<String, String>,
    encodedSizeBytes: Int,
  ): BackupPreviewSummary {
    val counts = linkedMapOf<BackupCategory, Int>()
    var conflicts = 0
    for ((fullKey, incomingValue) in payload.preferences) {
      val file = fullKey.substringBefore("::")
      val cat = BackupCategory.entries.firstOrNull { it.prefFile == file } ?: continue
      counts[cat] = (counts[cat] ?: 0) + 1
      val existing = currentPreferences[fullKey]
      if (existing != null && existing != incomingValue) conflicts++
    }
    if (payload.bookmarks.isNotEmpty()) counts[BackupCategory.BOOKMARKS] = payload.bookmarks.size
    if (payload.playlists.isNotEmpty()) counts[BackupCategory.PLAYLISTS] = payload.playlists.size
    if (payload.watchStates.isNotEmpty()) counts[BackupCategory.WATCH_STATE] = payload.watchStates.size
    return BackupPreviewSummary(
      schemaVersion = payload.schemaVersion,
      totalEntries = payload.preferences.size,
      bookmarkCount = payload.bookmarks.size,
      playlistCount = payload.playlists.size,
      watchStateCount = payload.watchStates.size,
      redactedCount = payload.redactedCount,
      estimatedBytes = encodedSizeBytes,
      conflictCount = conflicts,
      categoryCounts = counts,
    )
  }

  fun encodeRollback(snapshot: BackupRollbackSnapshot): ByteArray =
    json.encodeToString(snapshot).encodeToByteArray()

  /** Decodes either v2 structured rollback snapshot or legacy v1 preference-only map. */
  fun decodeRollbackAny(rawBytes: ByteArray): BackupRollbackSnapshot {
    val text = rawBytes.decodeToString(throwOnInvalidSequence = true).trim()
    val v2Attempt = runCatching { json.decodeFromString<BackupRollbackSnapshot>(text) }.getOrNull()
    if (v2Attempt != null && text.contains("\"schemaVersion\"") && text.contains("\"affectedPrefFiles\"")) {
      return v2Attempt
    }
    val legacyPrefs = json.decodeFromString(legacyMapCodec, text)
    return BackupRollbackSnapshot(
      schemaVersion = 1,
      preferences = legacyPrefs,
      affectedPrefFiles = legacyPrefs.keys.map { it.substringBefore("::") }.distinct(),
    )
  }

  fun filterSafePreferences(
    raw: Map<String, String>,
    selectedCategories: Set<BackupCategory>,
    excludeSecrets: Boolean,
  ): Pair<Map<String, String>, Int> {
    val allowedFiles = selectedCategories.mapNotNull { it.prefFile }.toSet()
    val kept = linkedMapOf<String, String>()
    var redacted = 0
    for ((fullKey, value) in raw) {
      val file = fullKey.substringBefore("::")
      val key = fullKey.substringAfter("::", "")
      if (file !in allowedFiles || key.isBlank()) continue
      if (excludeSecrets && isExcludedSecurityKey(key)) {
        redacted++
        continue
      }
      kept[fullKey] = value
    }
    return kept to redacted
  }
}
