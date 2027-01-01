// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.database.OndaliraDatabase
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackIdentity
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal enum class CommandHitKind {
  FILE,
  BOOKMARK,
  SUBTITLE,
  EMBEDDED_SUB,
  COLLECTION,
  SCENE_NOTE,
  SETTING,
}

internal data class CommandHit(
  val path: String,
  val label: String,
  val seconds: Double? = null,
  val kind: CommandHitKind = CommandHitKind.FILE,
  val detail: String = "",
)

/**
 * Incremental, cancellation-aware, privacy-filtered local index supporting per-folder removal.
 */
internal object CommandSearchIndex {
  private val indexedByFolder = ConcurrentHashMap<String, List<CommandHit>>()

  fun removeFolder(folderPath: String) {
    val norm = folderPath.replace('\\', '/').trimEnd('/')
    indexedByFolder.keys.removeIf { key ->
      val k = key.replace('\\', '/').trimEnd('/')
      k == norm || k.startsWith("$norm/")
    }
  }

  fun clear() {
    indexedByFolder.clear()
  }

  fun indexedFolderCount(): Int = indexedByFolder.size

  suspend fun indexFolder(
    folderPath: String,
    files: List<File>,
    activeProfile: AppUserProfile,
    kidsAllowedFolders: Set<String>,
  ): Int {
    val markers = hashMapOf<String, Boolean>()
    val entries = mutableListOf<CommandHit>()
    for (file in files) {
      currentCoroutineContext().ensureActive()
      val path = file.path
      if (!UserProfileStore.isPathAllowedForProfile(activeProfile, path, kidsAllowedFolders)) continue
      if (HiddenHistory.privateItem(path, file.name, markers)) continue
      entries += CommandHit(path = path, label = file.name, kind = CommandHitKind.FILE, detail = folderPath)
    }
    indexedByFolder[folderPath] = entries
    return entries.size
  }

  fun query(
    query: String,
    activeProfile: AppUserProfile,
    kidsAllowedFolders: Set<String>,
  ): List<CommandHit> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    val markers = hashMapOf<String, Boolean>()
    return indexedByFolder.values
      .asSequence()
      .flatten()
      .filter { hit ->
        UserProfileStore.isPathAllowedForProfile(activeProfile, hit.path, kidsAllowedFolders) &&
          !HiddenHistory.privateItem(hit.path, File(hit.path).name, markers) &&
          (hit.label.lowercase().contains(q) || hit.path.lowercase().contains(q))
      }
      .take(20)
      .toList()
  }
}

internal object LocalCommandSearch {
  private val cue = Regex("""^(?:(\d+):)?(\d{2}):(\d{2})[,.](\d{3})\s+-->""")
  private val sidecarExtensions = setOf("srt", "vtt")

  fun dialogue(lines: Sequence<String>, query: String): Pair<Double, String>? {
    var at: Double? = null
    for (line in lines) {
      if (line.isBlank()) { at = null; continue }
      val match = cue.find(line.trim())
      if (match != null) {
        val (hour, minute, second, ms) = match.destructured
        at = (hour.toIntOrNull() ?: 0) * 3600.0 + minute.toInt() * 60 + second.toInt() + ms.toInt() / 1000.0
      } else if (at != null && line.contains(query, ignoreCase = true)) {
        return at to line.trim().take(100)
      }
    }
    return null
  }

  /**
   * Matches exact-basename sidecars (`ep.srt`, `ep.vtt`) AND language-suffixed sidecars
   * (`ep.en.srt`, `ep.hi.srt`, `ep.ja.vtt`, etc.), bounded to 6 files per media item.
   */
  fun matchingSidecars(videoFile: File): List<File> {
    val parent = videoFile.parentFile ?: return emptyList()
    val base = videoFile.nameWithoutExtension
    val entries = parent.listFiles() ?: return emptyList()
    return entries
      .asSequence()
      .filter { candidate ->
        if (!candidate.isFile) return@filter false
        val ext = candidate.extension.lowercase()
        if (ext !in sidecarExtensions) return@filter false
        val nameNoExt = candidate.nameWithoutExtension
        nameNoExt.equals(base, ignoreCase = true) ||
          (nameNoExt.startsWith("$base.", ignoreCase = true) && nameNoExt.length <= base.length + 12)
      }
      .sortedBy { it.name.lowercase() }
      .take(6)
      .toList()
  }

  fun searchSceneNotes(notes: List<SceneNoteEntry>, query: String): List<SceneNoteEntry> {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return emptyList()
    return notes.filter {
      it.mediaTitle.lowercase().contains(q) ||
        it.caption.lowercase().contains(q) ||
        it.note.lowercase().contains(q) ||
        it.tag.lowercase().contains(q)
    }.take(20)
  }

  fun visible(path: String, markers: MutableMap<String, Boolean> = hashMapOf()): Boolean {
    val file = File(path)
    return file.isAbsolute && file.isFile && file.canRead() &&
      !HiddenHistory.privateItem(path, file.name, markers) &&
      runCatching { file.canonicalPath == path }.getOrDefault(false)
  }

  suspend fun find(
    db: OndaliraDatabase,
    query: String,
    folders: Set<String>,
    activeProfile: AppUserProfile = AppUserProfile.DEFAULT,
    kidsAllowedFolders: Set<String> = emptySet(),
    sceneNotes: List<SceneNoteEntry> = emptyList(),
    settingsCatalog: List<CommandHit> = emptyList(),
  ): List<CommandHit> {
    val hits = mutableListOf<CommandHit>()
    val markers = hashMapOf<String, Boolean>()
    val q = query.trim()
    if (q.isEmpty()) return emptyList()

    // 0. App settings/actions matching query (always safe across profiles).
    settingsCatalog
      .filter { it.label.contains(q, ignoreCase = true) || it.detail.contains(q, ignoreCase = true) }
      .take(5)
      .forEach { hits += it.copy(kind = CommandHitKind.SETTING) }

    // 1. Profile-scoped bookmarks
    val bookmarks = db.playbackBookmarkDao().searchTitles(q, activeProfile.id).groupBy { it.mediaId }

    // 2. Collection / Playlist names scoped to active profile
    val _ =
      runCatching {
        db.playlistDao().getAllPlaylists(activeProfile.id).filter { pl ->
          pl.name.contains(q, ignoreCase = true)
        }.take(5).forEach { pl ->
          hits += CommandHit(
            path = "",
            label = pl.name,
            kind = CommandHitKind.COLLECTION,
            detail = if (pl.isAudio) "Audio collection" else "Video collection",
          )
        }
      }

    // 3. Scene notes matching query (privacy-checked)
    searchSceneNotes(sceneNotes, q).take(5).forEach { note ->
      val pathCandidate = note.mediaTitle
      val looksLocal = pathCandidate.startsWith("/") || pathCandidate.startsWith("file:")
      if (!looksLocal || (UserProfileStore.isPathAllowedForProfile(activeProfile, pathCandidate, kidsAllowedFolders) && !HiddenHistory.privateItem(pathCandidate, File(pathCandidate).name, markers))) {
        hits += CommandHit(
          path = if (looksLocal) pathCandidate else "",
          label = note.note.ifBlank { note.caption.ifBlank { note.mediaTitle } }.take(80),
          seconds = note.timestampMs / 1000.0,
          kind = CommandHitKind.SCENE_NOTE,
          detail = note.tag.ifBlank { "Scene note" },
        )
      }
    }

    // 4. Incremental folder index hits
    hits += CommandSearchIndex.query(q, activeProfile, kidsAllowedFolders).take(8)

    // 5. Cached metadata paths + embedded subtitle codecs + bookmarks + sidecar dialogue
    var remaining = 8L * 1024 * 1024
    var offset = 0
    while (hits.size < 30) {
      currentCoroutineContext().ensureActive()
      val page = db.videoMetadataDao().searchPage(offset)
      if (page.isEmpty()) break
      offset += page.size
      val metaByPath = runCatching { db.videoMetadataDao().getMetadataBatch(page).associateBy { it.path } }.getOrDefault(emptyMap())
      for (path in page) {
        currentCoroutineContext().ensureActive()
        if (!UserProfileStore.isPathAllowedForProfile(activeProfile, path, kidsAllowedFolders)) continue
        val file = File(path)
        val meta = metaByPath[path]
        val byPath = path.contains(q, ignoreCase = true)
        val byEmbeddedSub = meta != null && meta.hasEmbeddedSubtitles && (
          meta.subtitleCodec.contains(q, ignoreCase = true) ||
            (q.equals("sub", true) || q.equals("subtitle", true) || q.equals("embedded", true))
          )
        val parentPath = file.parent
        val subtitles = parentPath != null && parentPath in folders && remaining > 0
        val matches = if (bookmarks.isEmpty()) null else bookmarks[PlaybackIdentity.forLocalPath(path)]
        if ((!byPath && !byEmbeddedSub && !subtitles && matches == null) || !visible(path, markers)) continue
        if (byPath && hits.none { it.path == path && it.kind == CommandHitKind.FILE }) {
          hits += CommandHit(path, file.name, kind = CommandHitKind.FILE)
        }
        if (byEmbeddedSub) {
          hits += CommandHit(path, "${file.name} · embedded ${meta.subtitleCodec.ifBlank { "sub" }}", kind = CommandHitKind.EMBEDDED_SUB)
        }
        matches?.forEach { hits += CommandHit(path, it.title, it.positionMs / 1000.0, kind = CommandHitKind.BOOKMARK) }
        if (subtitles) {
          for (sidecar in matchingSidecars(file)) {
            if (!visible(sidecar.path, markers)) continue
            val size = sidecar.length()
            if (size !in 1L..minOf(remaining, 1024L * 1024)) continue
            remaining -= size
            val result = runCatching { sidecar.useLines { dialogue(it, q) } }.getOrNull() ?: continue
            hits += CommandHit(path, result.second, result.first, kind = CommandHitKind.SUBTITLE, detail = sidecar.name)
            if (hits.size >= 30) break
          }
        }
        if (hits.size >= 30) break
      }
    }
    return hits.take(30)
  }
}
