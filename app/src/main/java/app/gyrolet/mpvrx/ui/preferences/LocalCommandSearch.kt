// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import app.gyrolet.mpvrx.database.MpvRxDatabase
import app.gyrolet.mpvrx.ui.player.PlaybackIdentity
import app.gyrolet.mpvrx.utils.history.HiddenHistory
import java.io.File
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class CommandHit(val path: String, val label: String, val seconds: Double? = null)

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
    db: MpvRxDatabase,
    query: String,
    folders: Set<String>,
    activeProfile: AppUserProfile = AppUserProfile.DEFAULT,
    kidsAllowedFolders: Set<String> = emptySet(),
  ): List<CommandHit> {
    val hits = mutableListOf<CommandHit>()
    val markers = hashMapOf<String, Boolean>()
    val bookmarks = db.playbackBookmarkDao().searchTitles(query).groupBy { it.mediaId }
    var remaining = 8L * 1024 * 1024
    var offset = 0
    while (hits.size < 30) {
      val page = db.videoMetadataDao().searchPage(offset)
      if (page.isEmpty()) break
      offset += page.size
      for (path in page) {
        currentCoroutineContext().ensureActive()
        if (!UserProfileStore.isPathAllowedForProfile(activeProfile, path, kidsAllowedFolders)) continue
        val file = File(path)
        val byPath = path.contains(query, ignoreCase = true)
        val parentPath = file.parent
        val subtitles = parentPath != null && parentPath in folders && remaining > 0
        val matches = if (bookmarks.isEmpty()) null else bookmarks[PlaybackIdentity.forLocalPath(path)]
        if ((!byPath && !subtitles && matches == null) || !visible(path, markers)) continue
        if (byPath) hits += CommandHit(path, file.name)
        matches?.forEach { hits += CommandHit(path, it.title, it.positionMs / 1000.0) }
        if (subtitles) {
          for (sidecar in matchingSidecars(file)) {
            if (!visible(sidecar.path, markers)) continue
            val size = sidecar.length()
            if (size !in 1L..minOf(remaining, 1024L * 1024)) continue
            remaining -= size
            val result = runCatching { sidecar.useLines { dialogue(it, query) } }.getOrNull() ?: continue
            hits += CommandHit(path, result.second, result.first)
            if (hits.size >= 30) break
          }
        }
        if (hits.size >= 30) break
      }
    }
    return hits.take(30)
  }
}
