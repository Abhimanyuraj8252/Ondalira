// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.history

import android.net.Uri
import io.github.abhimanyuraj8252.ondalira.preferences.FoldersPreferences
import io.github.abhimanyuraj8252.ondalira.utils.media.ScopedHiddenFolderScanner
import io.github.abhimanyuraj8252.ondalira.utils.storage.normalizeHiddenMarkerName
import org.koin.core.context.GlobalContext
import java.io.File

/** History and rankings stay public even when a user reveals private media. Run on IO. */
internal object HiddenHistory {
  private val DEFAULT_MARKERS = setOf(".nomedia")

  fun privateItem(
    path: String,
    fileName: String,
    markers: MutableMap<String, Boolean> = hashMapOf(),
    extraMarkers: Set<String> = emptySet(),
    excludedFolders: Set<String> = emptySet(),
  ): Boolean {
    if (HiddenPath.isSecureVaultPath(path)) return true
    if (path.startsWith("http://", true) || path.startsWith("https://", true)) return false
    if (HiddenPath.hasDotComponent(fileName) || HiddenPath.hasDotComponent(path)) return true

    val local =
      when {
        path.startsWith("/") -> HiddenPath.decodePercentSafe(path)
        path.startsWith("file:", true) -> HiddenPath.fileUriToPath(path)
        path.startsWith("content:", true) -> {
          val uri = runCatching { Uri.parse(path) }.getOrNull() ?: return false
          val rawPath = uri.path.orEmpty()
          if (HiddenPath.hasDotComponent(rawPath) || HiddenPath.hasDotComponent(path)) return true
          ScopedHiddenFolderScanner.localPathOf(uri) ?: RecentlyPlayedOps.localPathForKey(path)
        }
        else -> null
      } ?: return false

    if (HiddenPath.isSecureVaultPath(local) || HiddenPath.hasDotComponent(local)) return true
    if (!local.startsWith("/")) return false

    val effectiveExcluded = excludedFolders.ifEmpty { configuredExcludedFolders() }
    if (effectiveExcluded.isNotEmpty() && isInsideExcludedFolder(local, effectiveExcluded)) return true

    val effectiveMarkers = (DEFAULT_MARKERS + extraMarkers + configuredMarkerNames())
      .mapNotNull(::normalizeHiddenMarkerName)
      .toSet()

    var parent = File(local).parentFile
    while (parent != null && parent.parent != null) {
      val dir = parent
      val markerHit =
        markers.getOrPut(dir.path) {
          try {
            effectiveMarkers.any { marker -> File(dir, marker).isFile }
          } catch (_: SecurityException) {
            true
          }
        }
      if (markerHit) return true
      parent = dir.parentFile
    }
    return false
  }

  private fun configuredMarkerNames(): Set<String> =
    runCatching {
      GlobalContext.getOrNull()?.getOrNull<FoldersPreferences>()?.hiddenFolderMarkerNames?.get().orEmpty()
    }.getOrDefault(emptySet())

  private fun configuredExcludedFolders(): Set<String> =
    runCatching {
      val prefs = GlobalContext.getOrNull()?.getOrNull<FoldersPreferences>() ?: return@runCatching emptySet()
      prefs.blacklistedFolders.get() + prefs.blacklistedAudioFolders.get()
    }.getOrDefault(emptySet())

  internal fun isInsideExcludedFolder(
    localPath: String,
    excludedFolders: Set<String>,
  ): Boolean {
    val normalizedPath = localPath.replace('\\', '/').trimEnd('/').lowercase()
    return excludedFolders.any { raw ->
      val folder = raw.replace('\\', '/').trimEnd('/').lowercase()
      folder.isNotEmpty() && (normalizedPath == folder || normalizedPath.startsWith("$folder/"))
    }
  }
}
