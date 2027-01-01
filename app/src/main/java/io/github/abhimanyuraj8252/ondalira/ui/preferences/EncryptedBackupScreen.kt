// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraControls
import io.github.abhimanyuraj8252.ondalira.ui.theme.AppShapeScale
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackBookmarkEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaybackStateEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistEntity
import io.github.abhimanyuraj8252.ondalira.database.entities.PlaylistItemEntity
import io.github.abhimanyuraj8252.ondalira.domain.download.formatBytes
import io.github.abhimanyuraj8252.ondalira.presentation.components.AppSecureTextField
import io.github.abhimanyuraj8252.ondalira.ui.components.AppToast
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icon
import io.github.abhimanyuraj8252.ondalira.ui.icons.Icons
import io.github.abhimanyuraj8252.ondalira.ui.preferences.components.SwitchPreference
import io.github.abhimanyuraj8252.ondalira.ui.utils.LocalBackStack
import io.github.abhimanyuraj8252.ondalira.ui.utils.popSafely
import java.io.File
import java.nio.ByteBuffer
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.SetSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import org.koin.compose.koinInject
import io.github.abhimanyuraj8252.ondalira.ui.theme.OndaliraSurface

internal object EncryptedBackupCrypto {
  private val MAGIC = byteArrayOf('O'.code.toByte(), 'N'.code.toByte(), 'D'.code.toByte(), 'B'.code.toByte(), 1)
  private const val SALT_LEN = 16
  private const val IV_LEN = 12
  private const val ITERATIONS = 100_000
  private const val KEY_BITS = 256
  private const val TAG_BITS = 128

  private fun deriveKey(passphrase: String, salt: ByteArray): SecretKeySpec {
    val spec = PBEKeySpec(passphrase.toCharArray(), salt, ITERATIONS, KEY_BITS)
    val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
    val bytes = factory.generateSecret(spec).encoded
    spec.clearPassword()
    return SecretKeySpec(bytes, "AES")
  }

  fun encrypt(plaintext: ByteArray, passphrase: String): ByteArray {
    require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
    val random = SecureRandom()
    val salt = ByteArray(SALT_LEN).also(random::nextBytes)
    val iv = ByteArray(IV_LEN).also(random::nextBytes)
    val key = deriveKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    val ciphertext = cipher.doFinal(plaintext)
    return ByteBuffer.allocate(MAGIC.size + SALT_LEN + IV_LEN + ciphertext.size)
      .put(MAGIC)
      .put(salt)
      .put(iv)
      .put(ciphertext)
      .array()
  }

  fun decrypt(blob: ByteArray, passphrase: String): ByteArray {
    require(blob.size > MAGIC.size + SALT_LEN + IV_LEN + 16) { "Invalid or truncated backup file" }
    for (i in MAGIC.indices) {
      require(blob[i] == MAGIC[i]) { "Not an Ondalira encrypted backup (.ondbak)" }
    }
    var pos = MAGIC.size
    val salt = blob.copyOfRange(pos, pos + SALT_LEN)
    pos += SALT_LEN
    val iv = blob.copyOfRange(pos, pos + IV_LEN)
    pos += IV_LEN
    val ciphertext = blob.copyOfRange(pos, blob.size)
    val key = deriveKey(passphrase, salt)
    val cipher = Cipher.getInstance("AES/GCM/NoPadding")
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
    return cipher.doFinal(ciphertext)
  }

  /** Strips secrets (API keys, passwords, cookies, tokens) by default. */
  fun isSecretKey(key: String): Boolean {
    val k = key.lowercase()
    return listOf("api_key", "apikey", "password", "cookie", "token", "secret", "passphrase", "credential").any(k::contains)
  }
}

private val restoreMutex = kotlinx.coroutines.sync.Mutex()
private const val MAX_BACKUP_BYTES = 16 * 1024 * 1024

private fun java.io.InputStream.readBackup(): ByteArray {
  val output = java.io.ByteArrayOutputStream()
  val buffer = ByteArray(8192)
  while (true) {
    val count = read(buffer)
    if (count < 0) break
    require(output.size() + count <= MAX_BACKUP_BYTES) { "Backup exceeds 16 MiB" }
    output.write(buffer, 0, count)
  }
  return output.toByteArray()
}

private data class PendingRestore(
  val payload: BackupPayloadV2,
  val summary: BackupPreviewSummary,
)

@Serializable
object EncryptedBackupScreen : ScrollableSettingsScreen {
  @OptIn(ExperimentalMaterial3Api::class)
  @Composable
  override fun Content() {
    val context = LocalContext.current
    val backstack = LocalBackStack.current
    val scope = rememberCoroutineScope()
    val db = koinInject<OndaliraDatabase>()
    val json = remember { Json { encodeDefaults = true } }
    val codec = remember { MapSerializer(String.serializer(), String.serializer()) }
    val rollbackFile = remember { android.util.AtomicFile(File(context.noBackupFilesDir, "rollback.ondbak")) }

    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var excludeSecrets by remember { mutableStateOf(true) }
    var selectedCategories by remember { mutableStateOf(BackupCategory.entries.toSet()) }
    var restoreMode by remember { mutableStateOf(BackupRestoreMode.MERGE) }
    var pendingRestore by remember { mutableStateOf<PendingRestore?>(null) }
    var statusText by remember { mutableStateOf("Encrypted Backup v2 · AES-256-GCM · PBKDF2 100k rounds") }
    var hasRollback by remember { mutableStateOf(rollbackFile.baseFile.exists()) }

    fun collectRawPreferences(): Map<String, String> {
      val map = linkedMapOf<String, String>()
      EncryptedBackupV2Codec.allowedPrefFiles.forEach { fileName ->
        val prefs = context.getSharedPreferences(fileName, Context.MODE_PRIVATE)
        prefs.all.forEach { (k, v) ->
          val typed =
            when (v) {
              is Boolean -> "B:$v"
              is Int -> "I:$v"
              is Long -> "L:$v"
              is Float -> "F:$v"
              is String -> "S:$v"
              is Set<*> -> "T:" + json.encodeToString(SetSerializer(String.serializer()), v.filterIsInstance<String>().toSet())
              else -> null
            }
          if (typed != null) map["$fileName::$k"] = typed
        }
      }
      return map
    }

    suspend fun buildExportPayload(): BackupPayloadV2 =
      withContext(Dispatchers.IO) {
        val activePid = UserProfileStore.getActiveId(context)
        val raw = collectRawPreferences()
        val (safePrefs, redacted) = EncryptedBackupV2Codec.filterSafePreferences(raw, selectedCategories, excludeSecrets)
        // Propagate DAO failures explicitly instead of silently writing empty lists (T-05).
        val bookmarks =
          if (BackupCategory.BOOKMARKS in selectedCategories) {
            db.playbackBookmarkDao().getAllForSync(activePid).map {
              BackupBookmarkRecord(it.mediaId, it.positionMs, it.title, it.createdAt)
            }
          } else {
            emptyList()
          }
        val playlists =
          if (BackupCategory.PLAYLISTS in selectedCategories) {
            val dao = db.playlistDao()
            dao.getAllPlaylists(activePid)
              .filterNot { it.isXtreamPlaylist || it.isM3uPlaylist }
              .map { pl ->
                val items =
                  dao.getPlaylistItems(pl.id).map { item ->
                    BackupPlaylistItemRecord(item.filePath, item.fileName, item.position, item.addedAt, item.isFavorite)
                  }
                BackupPlaylistRecord(pl.name, pl.isAudio, pl.createdAt, pl.updatedAt, items)
              }
          } else {
            emptyList()
          }
        val watchStates =
          if (BackupCategory.WATCH_STATE in selectedCategories) {
            db.videoDataDao().getAllPlaybackStates(activePid).map { st ->
              BackupWatchStateRecord(st.mediaTitle, st.lastPosition, st.timeRemaining, st.hasBeenWatched, st.newLabelOverride)
            }
          } else {
            emptyList()
          }
        BackupPayloadV2(
          schemaVersion = BackupPayloadV2.CURRENT_SCHEMA_VERSION,
          createdAtMs = System.currentTimeMillis(),
          preferences = safePrefs,
          bookmarks = bookmarks,
          playlists = playlists,
          watchStates = watchStates,
          redactedCount = redacted,
          categories = selectedCategories.map { it.id },
        )
      }

    fun prepareEditors(
      values: Map<String, String>,
      undo: Boolean,
      clearFiles: Set<String> = emptySet(),
    ): List<android.content.SharedPreferences.Editor> {
      val grouped = values.entries.groupBy { it.key.substringBefore("::") }.toMutableMap()
      for (file in clearFiles) grouped.putIfAbsent(file, emptyList())
      return grouped.map { (file, entries) ->
        require(file in EncryptedBackupV2Codec.allowedPrefFiles) { "Unsupported category: $file" }
        val editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit()
        if (file in clearFiles) editor.clear()
        entries.forEach { (fullKey, typed) ->
          val key = fullKey.substringAfter("::", "")
          require(key.isNotBlank())
          val value = typed.drop(2)
          when (typed.take(2)) {
            "B:" -> editor.putBoolean(key, value.toBooleanStrict())
            "I:" -> editor.putInt(key, value.toInt())
            "L:" -> editor.putLong(key, value.toLong())
            "F:" -> editor.putFloat(key, value.toFloat().also { require(it.isFinite()) })
            "S:" -> editor.putString(key, value)
            "T:" -> editor.putStringSet(key, json.decodeFromString(SetSerializer(String.serializer()), value))
            "X:" -> {
              require(undo && value.isEmpty())
              editor.remove(key)
            }
            else -> error("Unsupported preference type")
          }
        }
        editor
      }
    }

    suspend fun commitRestore(
      payload: BackupPayloadV2,
      password: String,
      mode: BackupRestoreMode,
    ): Pair<Int, Int> =
      withContext(Dispatchers.IO) {
        val activePid = UserProfileStore.getActiveId(context)
        val current = collectRawPreferences()
        val (safeIncoming, _) =
          EncryptedBackupV2Codec.filterSafePreferences(payload.preferences, BackupCategory.entries.toSet(), excludeSecrets = true)
        val categoryFiles =
          payload.categories
            .mapNotNull { catId -> BackupCategory.entries.firstOrNull { it.id == catId }?.prefFile }
            .toSet()
        val targetFiles =
          if (mode == BackupRestoreMode.REPLACE) {
            (safeIncoming.keys.map { it.substringBefore("::") }.toSet() + categoryFiles)
              .filter { it in EncryptedBackupV2Codec.allowedPrefFiles }
              .toSet()
          } else {
            emptySet()
          }
        val original = LinkedHashMap<String, String>()
        if (mode == BackupRestoreMode.REPLACE) {
          current.filterKeys { it.substringBefore("::") in targetFiles }.forEach { (k, v) -> original[k] = v }
        }
        safeIncoming.keys.forEach { key -> original.putIfAbsent(key, current[key] ?: "X:") }

        val touchesBookmarks = payload.bookmarks.isNotEmpty() || (mode == BackupRestoreMode.REPLACE && BackupCategory.BOOKMARKS.id in payload.categories)
        val touchesPlaylists = payload.playlists.isNotEmpty() || (mode == BackupRestoreMode.REPLACE && BackupCategory.PLAYLISTS.id in payload.categories)
        val touchesWatchStates = payload.watchStates.isNotEmpty() || (mode == BackupRestoreMode.REPLACE && BackupCategory.WATCH_STATE.id in payload.categories)

        // Snapshot full pre-restore Room state for the active profile so Rollback reverts DB + prefs (T-06).
        val preBookmarks =
          if (touchesBookmarks) {
            db.playbackBookmarkDao().getAllForSync(activePid).map {
              BackupBookmarkRecord(it.mediaId, it.positionMs, it.title, it.createdAt)
            }
          } else {
            emptyList()
          }
        val prePlaylists =
          if (touchesPlaylists) {
            val pDao = db.playlistDao()
            pDao.getAllPlaylists(activePid)
              .filterNot { it.isXtreamPlaylist || it.isM3uPlaylist }
              .map { pl ->
                val items =
                  pDao.getPlaylistItems(pl.id).map { item ->
                    BackupPlaylistItemRecord(item.filePath, item.fileName, item.position, item.addedAt, item.isFavorite)
                  }
                BackupFullPlaylistSnapshot(pl.name, pl.isAudio, pl.createdAt, pl.updatedAt, items)
              }
          } else {
            emptyList()
          }
        val preWatchStates =
          if (touchesWatchStates) {
            db.videoDataDao().getAllPlaybackStates(activePid).map { st ->
              BackupWatchStateRecord(st.mediaTitle, st.lastPosition, st.timeRemaining, st.hasBeenWatched, st.newLabelOverride)
            }
          } else {
            emptyList()
          }

        val rollbackSnapshot =
          BackupRollbackSnapshot(
            schemaVersion = BackupRollbackSnapshot.CURRENT_ROLLBACK_SCHEMA,
            profileId = activePid,
            preferences = original,
            affectedPrefFiles = targetFiles.toList(),
            bookmarks = preBookmarks,
            playlists = prePlaylists,
            watchStates = preWatchStates,
            restoreBookmarks = touchesBookmarks,
            restorePlaylists = touchesPlaylists,
            restoreWatchStates = touchesWatchStates,
          )
        val rollbackBytes = EncryptedBackupCrypto.encrypt(EncryptedBackupV2Codec.encodeRollback(rollbackSnapshot), password)
        require(rollbackBytes.size <= MAX_BACKUP_BYTES)
        val stream = rollbackFile.startWrite()
        try {
          stream.write(rollbackBytes)
          rollbackFile.finishWrite(stream)
        } catch (e: Exception) {
          rollbackFile.failWrite(stream)
          throw e
        }
        check(rollbackFile.readFully().contentEquals(rollbackBytes))

        val editors = prepareEditors(safeIncoming, undo = false, clearFiles = targetFiles)
        val recovery = prepareEditors(original, undo = true, clearFiles = targetFiles)
        if (!editors.all { it.commit() }) {
          val recovered = recovery.all { it.commit() }
          error(if (recovered) "Write failed. Changes reverted." else "Write failed. Retry rollback.")
        }

        // Execute all Room writes inside one atomic transaction; revert prefs if DB transaction fails.
        val dbRestoredCount =
          try {
            db.withTransaction {
              var restoredBookmarks = 0
              if (touchesBookmarks) {
                val dao = db.playbackBookmarkDao()
                if (mode == BackupRestoreMode.REPLACE) dao.deleteAllPlainForProfile(activePid)
                for (bm in payload.bookmarks) {
                  if (dao.countMatching(bm.mediaId, bm.positionMs, bm.title, activePid) == 0) {
                    dao.add(
                      PlaybackBookmarkEntity(
                        mediaId = bm.mediaId,
                        positionMs = bm.positionMs,
                        title = bm.title,
                        createdAt = bm.createdAt,
                        profileId = activePid,
                      ),
                    )
                    restoredBookmarks++
                  }
                }
              }
              var restoredPlaylists = 0
              if (touchesPlaylists) {
                val pDao = db.playlistDao()
                if (mode == BackupRestoreMode.REPLACE) pDao.deleteLocalPlaylistsForProfile(activePid)
                val existingNames = pDao.getAllPlaylists(activePid).map { it.name.lowercase() to it.isAudio }.toSet()
                for (pl in payload.playlists) {
                  if ((pl.name.lowercase() to pl.isAudio) in existingNames) continue
                  val items =
                    pl.items.map { item ->
                      PlaylistItemEntity(
                        playlistId = 0,
                        filePath = item.filePath,
                        fileName = item.fileName,
                        position = item.position,
                        addedAt = item.addedAt,
                        isFavorite = item.isFavorite,
                      )
                    }
                  pDao.insertPlaylistWithItems(
                    PlaylistEntity(
                      name = pl.name,
                      createdAt = pl.createdAt,
                      updatedAt = pl.updatedAt,
                      isAudio = pl.isAudio,
                      profileId = activePid,
                    ),
                    items,
                  )
                  restoredPlaylists++
                }
              }
              var restoredWatchStates = 0
              if (touchesWatchStates) {
                val wDao = db.videoDataDao()
                if (mode == BackupRestoreMode.REPLACE) wDao.clearAllPlaybackStates(activePid)
                for (ws in payload.watchStates) {
                  val existing = wDao.getVideoDataByTitle(ws.mediaTitle, activePid)
                  if (existing == null) {
                    wDao.upsert(
                      PlaybackStateEntity(
                        mediaTitle = ws.mediaTitle,
                        lastPosition = ws.lastPosition,
                        playbackSpeed = 1.0,
                        sid = -1,
                        subDelay = 0,
                        subSpeed = 1.0,
                        aid = -1,
                        audioDelay = 0,
                        timeRemaining = ws.timeRemaining,
                        hasBeenWatched = ws.hasBeenWatched,
                        newLabelOverride = ws.newLabelOverride,
                        profileId = activePid,
                      ),
                    )
                    restoredWatchStates++
                  } else if (mode == BackupRestoreMode.REPLACE) {
                    wDao.upsert(
                      existing.copy(
                        lastPosition = ws.lastPosition,
                        timeRemaining = ws.timeRemaining,
                        hasBeenWatched = ws.hasBeenWatched,
                        newLabelOverride = ws.newLabelOverride,
                      ),
                    )
                    restoredWatchStates++
                  }
                }
              }
              restoredBookmarks + restoredPlaylists + restoredWatchStates
            }
          } catch (dbErr: Exception) {
            val _ = recovery.all { it.commit() }
            throw IllegalStateException("Database restore rolled back atomically: ${dbErr.message}", dbErr)
          }
        safeIncoming.size to dbRestoredCount
      }

    suspend fun applyRollback(password: String): String =
      withContext(Dispatchers.IO) {
        val raw = EncryptedBackupCrypto.decrypt(rollbackFile.readFully(), password)
        val snapshot = EncryptedBackupV2Codec.decodeRollbackAny(raw)
        val pid = snapshot.profileId.ifBlank { UserProfileStore.getActiveId(context) }
        db.withTransaction {
          if (snapshot.restoreBookmarks) {
            val bDao = db.playbackBookmarkDao()
            bDao.deleteAllPlainForProfile(pid)
            snapshot.bookmarks.forEach { bm ->
              bDao.add(
                PlaybackBookmarkEntity(
                  mediaId = bm.mediaId,
                  positionMs = bm.positionMs,
                  title = bm.title,
                  createdAt = bm.createdAt,
                  profileId = pid,
                ),
              )
            }
          }
          if (snapshot.restorePlaylists) {
            val pDao = db.playlistDao()
            pDao.deleteLocalPlaylistsForProfile(pid)
            snapshot.playlists.forEach { pl ->
              val items =
                pl.items.map { item ->
                  PlaylistItemEntity(
                    playlistId = 0,
                    filePath = item.filePath,
                    fileName = item.fileName,
                    position = item.position,
                    addedAt = item.addedAt,
                    isFavorite = item.isFavorite,
                  )
                }
              pDao.insertPlaylistWithItems(
                PlaylistEntity(
                  name = pl.name,
                  createdAt = pl.createdAt,
                  updatedAt = pl.updatedAt,
                  isAudio = pl.isAudio,
                  profileId = pid,
                ),
                items,
              )
            }
          }
          if (snapshot.restoreWatchStates) {
            val wDao = db.videoDataDao()
            wDao.clearAllPlaybackStates(pid)
            snapshot.watchStates.forEach { ws ->
              wDao.upsert(
                PlaybackStateEntity(
                  mediaTitle = ws.mediaTitle,
                  lastPosition = ws.lastPosition,
                  playbackSpeed = 1.0,
                  sid = -1,
                  subDelay = 0,
                  subSpeed = 1.0,
                  aid = -1,
                  audioDelay = 0,
                  timeRemaining = ws.timeRemaining,
                  hasBeenWatched = ws.hasBeenWatched,
                  newLabelOverride = ws.newLabelOverride,
                  profileId = pid,
                ),
              )
            }
          }
        }
        val clearFiles = snapshot.affectedPrefFiles.filter { it in EncryptedBackupV2Codec.allowedPrefFiles }.toSet()
        val editors = prepareEditors(snapshot.preferences, undo = true, clearFiles = clearFiles)
        if (!editors.all { it.commit() }) error("Rollback write failed")
        rollbackFile.delete()
        val dbSummary = buildList {
          if (snapshot.restoreBookmarks) add("${snapshot.bookmarks.size} bookmarks")
          if (snapshot.restorePlaylists) add("${snapshot.playlists.size} playlists")
          if (snapshot.restoreWatchStates) add("${snapshot.watchStates.size} watch states")
        }.joinToString(", ")
        if (dbSummary.isBlank()) "${snapshot.preferences.size} settings"
        else "${snapshot.preferences.size} settings & $dbSummary"
      }

    val exportLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          val result =
            runCatching {
              val payload = buildExportPayload()
              require(
                payload.preferences.isNotEmpty() ||
                  payload.bookmarks.isNotEmpty() ||
                  payload.playlists.isNotEmpty() ||
                  payload.watchStates.isNotEmpty(),
              ) { "Select at least one non-empty category" }
              val blob =
                withContext(Dispatchers.IO) {
                  val bytes = EncryptedBackupV2Codec.encodeV2(payload)
                  val encrypted = EncryptedBackupCrypto.encrypt(bytes, passphrase)
                  require(encrypted.size <= MAX_BACKUP_BYTES) { "Backup exceeds 16 MiB" }
                  checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { it.write(encrypted) }
                  encrypted.size
                }
              Triple(blob, payload.preferences.size, Triple(payload.bookmarks.size, payload.playlists.size, payload.watchStates.size) to payload.redactedCount)
            }
          result.onSuccess { (bytes, prefsCount, meta) ->
            val (counts, redacted) = meta
            statusText = "Exported v2 backup (${formatBytes(bytes.toLong())}) · $prefsCount settings, ${counts.first} bookmarks, ${counts.second} playlists, ${counts.third} watch states, $redacted secrets redacted"
            AppToast.makeText(context, statusText, AppToast.LENGTH_SHORT).show()
          }.onFailure { err ->
            statusText = "Export failed: ${err.message}"
            AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
          }
        }
      }

    val importLauncher =
      rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
          val result =
            withContext(Dispatchers.IO) {
              runCatching {
                val blob = checkNotNull(context.contentResolver.openInputStream(uri)).use { it.readBackup() }
                val raw = EncryptedBackupCrypto.decrypt(blob, passphrase)
                val payload = EncryptedBackupV2Codec.decodeAny(raw)
                val summary = EncryptedBackupV2Codec.buildPreview(payload, collectRawPreferences(), blob.size)
                PendingRestore(payload, summary)
              }
            }
          result.onSuccess { preview ->
            pendingRestore = preview
            statusText = "Verified v${preview.summary.schemaVersion} backup · Review preview below before restoring"
          }.onFailure { err ->
            pendingRestore = null
            statusText = "Verification failed: ${err.message ?: "check passphrase and file"}"
            AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
          }
        }
      }

    Scaffold(
      containerColor = OndaliraControls.pageColor(),
      contentWindowInsets = settingsContentWindowInsets(),
      topBar = {
        SettingsTopAppBar(
          title = androidx.compose.ui.res.stringResource(io.github.abhimanyuraj8252.ondalira.R.string.ond_title_encrypted_backup),
          onBack = { backstack.popSafely() },
        )
      },
    ) { padding ->
      ProvideExpressivePreferenceLocals {
        val cs = MaterialTheme.colorScheme
        LazyColumn(
          contentPadding = settingsContentPadding(),
          modifier = Modifier.fillMaxSize().settingsScaffoldPadding(padding),
        ) {
          item {
            ToolHero(
              icon = Icons.RoundedFilled.Lock,
              title = "Encrypted Backup",
              summary = "Export settings into an AES-256 encrypted .ondbak vault — secrets stay out.",
              category = "Storage · Safety",
              accentKey = "backup lock",
              modifier = Modifier.padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            )
          }
          item {
            Surface(
              shape = RoundedCornerShape(18.dp),
              color = OndaliraSurface.cardColor(),
              border = BorderStroke(0.9.dp, cs.primary.copy(alpha = 0.4f)),
              modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 10.dp),
            ) {
              Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ENCRYPTED VAULT BACKUP v2", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.ExtraBold, color = cs.primary)
                Text(statusText, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                AppSecureTextField(
                  value = passphrase,
                  onValueChange = { passphrase = it },
                  modifier = Modifier.fillMaxWidth(),
                  placeholder = { Text("Enter passphrase (min 6 chars)", maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false) },
                  textObfuscationMode = if (showPassphrase) TextObfuscationMode.Visible else TextObfuscationMode.Hidden,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                  OutlinedButton(
                    onClick = { showPassphrase = !showPassphrase },
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text(if (showPassphrase) "Hide" else "Show") }
                  Button(
                    onClick = { exportLauncher.launch("ondalira-backup-v2.ondbak") },
                    enabled = passphrase.length >= 6 && selectedCategories.isNotEmpty(),
                    shape = RoundedCornerShape(50),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    modifier = Modifier.weight(1f),
                  ) { Text("Export .ondbak") }
                }
                OutlinedButton(
                  onClick = { importLauncher.launch(arrayOf("*/*")) },
                  enabled = passphrase.length >= 6,
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  modifier = Modifier.fillMaxWidth(),
                ) { Text("Inspect & Preview Backup File") }
              }
            }
          }

          if (pendingRestore != null) {
            item {
              val preview = pendingRestore!!
              val s = preview.summary
              Surface(
                shape = RoundedCornerShape(18.dp),
                color = OndaliraSurface.cardColor(elevated = true),
                border = BorderStroke(1.dp, cs.primary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth().padding(horizontal = SettingsLayout.horizontalMargin, vertical = 6.dp),
              ) {
                Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                  Text(
                    "Restore Preview (Schema v${s.schemaVersion})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = cs.primary,
                  )
                  Text(
                    "${s.totalEntries} settings · ${s.bookmarkCount} bookmarks · ${s.playlistCount} playlists · ${s.watchStateCount} watch states · ${formatBytes(s.estimatedBytes.toLong())} · ${s.conflictCount} conflicts · ${s.redactedCount} secrets stripped",
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = cs.onSurface,
                  )
                  s.categoryCounts.forEach { (cat, count) ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                      Text(
                        cat.label,
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                      )
                      Text(
                        "$count items",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = cs.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                  }
                  Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                  ) {
                    BackupRestoreMode.entries.forEach { mode ->
                      FilterChip(
                        colors = OndaliraControls.filterColors(),
                        shape = CircleShape,
                        selected = restoreMode == mode,
                        onClick = { restoreMode = mode },
                        label = { Text(mode.label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                      )
                    }
                    Spacer(Modifier.width(8.dp))
                  }
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = { pendingRestore = null }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(50)) {
                      Text("Cancel", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Button(
                      onClick = {
                        val target = preview.payload
                        val mode = restoreMode
                        scope.launch {
                          val res = runCatching { restoreMutex.withLock { commitRestore(target, passphrase, mode) } }
                          pendingRestore = null
                          hasRollback = rollbackFile.baseFile.exists()
                          statusText =
                            res.fold(
                              onSuccess = { (p, b) -> "Restored $p settings & $b library records (${mode.name.lowercase()}) · Full rollback saved" },
                              onFailure = { err -> "Restore failed: ${err.message}" },
                            )
                          AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
                        }
                      },
                      modifier = Modifier.weight(1f),
                      shape = RoundedCornerShape(50),
                      contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                      Text("Confirm Restore", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Categories to Export (${selectedCategories.size}/${BackupCategory.entries.size})") }

          item {
            PreferenceCard {
              Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BackupCategory.entries.forEach { cat ->
                  val checked = cat in selectedCategories
                  Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = if (checked) cs.primaryContainer.copy(alpha = 0.4f) else cs.surfaceContainerHigh,
                    border = BorderStroke(0.75.dp, if (checked) cs.primary.copy(alpha = 0.45f) else cs.outlineVariant.copy(alpha = 0.2f)),
                    modifier =
                      Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable {
                          selectedCategories = if (checked) selectedCategories - cat else selectedCategories + cat
                        },
                  ) {
                    Row(
                      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                      Text(cat.label, style = MaterialTheme.typography.bodyMedium)
                      if (checked) Icon(Icons.RoundedFilled.CheckCircle, null, Modifier.size(18.dp), tint = cs.primary)
                    }
                  }
                }
              }
            }
          }

          item { PreferenceSectionHeader(title = "Safety & Rollback", position = PreferenceSectionPosition.Last) }

          item {
            PreferenceCard {
              SwitchPreference(
                value = excludeSecrets,
                onValueChange = { excludeSecrets = it },
                title = { Text("Exclude Secrets, Locks & Grants") },
                summary = { Text("Strips API keys, passwords, cookies, tokens, screen-lock flags & active plugin grants") },
              )
              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
              ) {
                Button(
                  onClick = {
                    val password = passphrase
                    scope.launch {
                      val res = withContext(Dispatchers.IO) {
                        runCatching { restoreMutex.withLock { applyRollback(password) } }
                      }
                      hasRollback = rollbackFile.baseFile.exists()
                      statusText = res.fold({ "Rolled back $it" }, { "Rollback failed. Check the original passphrase." })
                      AppToast.makeText(context, statusText, AppToast.LENGTH_LONG).show()
                    }
                  },
                  enabled = hasRollback && passphrase.length >= 6,
                  shape = RoundedCornerShape(50),
                  contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                  colors = ButtonDefaults.buttonColors(containerColor = cs.secondary),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Text(if (hasRollback) "Rollback Last Restore" else "No Rollback Snapshot Yet")
                }
              }
            }
          }
        }
      }
    }
  }
}
