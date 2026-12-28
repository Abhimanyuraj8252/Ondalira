// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.history

import android.net.Uri
import app.gyrolet.mpvrx.utils.media.ScopedHiddenFolderScanner
import java.io.File

/** History is public even when a user temporarily reveals private media. Run on IO. */
internal object HiddenHistory {
  fun privateItem(path: String, fileName: String, markers: MutableMap<String, Boolean> = hashMapOf()): Boolean {
    if (path.startsWith("http://", true) || path.startsWith("https://", true)) return false
    if (HiddenPath.hasDotComponent(fileName) || HiddenPath.hasDotComponent(path)) return true
    val local = when {
      path.startsWith("/") -> path
      path.startsWith("file:", true) -> Uri.parse(path).path
      path.startsWith("content:", true) -> {
        val uri = Uri.parse(path)
        if (HiddenPath.hasDotComponent(uri.path.orEmpty().replace(':', '/'))) return true
        ScopedHiddenFolderScanner.localPathOf(uri) ?: RecentlyPlayedOps.localPathForKey(path)
      }
      else -> null
    } ?: return false
    if (HiddenPath.hasDotComponent(local)) return true
    if (!local.startsWith("/")) return false
    var parent = File(local).parentFile
    while (parent != null && parent.parent != null) {
      val dir = parent
      if (markers.getOrPut(dir.path) {
          try { File(dir, ".nomedia").isFile } catch (_: SecurityException) { true }
        }) return true
      parent = dir.parentFile
    }
    return false
  }
}
