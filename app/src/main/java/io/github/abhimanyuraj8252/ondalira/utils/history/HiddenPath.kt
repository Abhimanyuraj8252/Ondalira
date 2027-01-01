// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.utils.history

internal object HiddenPath {
  fun hasDotComponent(path: String): Boolean {
    if (path.isEmpty()) return false
    if (rawHasDotComponent(path)) return true
    if ('%' !in path) return false
    val decoded = decodePercentSafe(path)
    return decoded != path && rawHasDotComponent(decoded)
  }

  private fun rawHasDotComponent(path: String): Boolean =
    path.splitToSequence('/', '\\', ':').any { it.startsWith('.') && it != "." && it != ".." }

  /** Checks whether [path] points inside the app-private Secure Folder vault directory. */
  fun isSecureVaultPath(path: String): Boolean {
    if (path.isEmpty()) return false
    val normalized = decodePercentSafe(path).replace('\\', '/')
    return normalized.contains("/files/secure_media/", ignoreCase = true) ||
      normalized.endsWith("/files/secure_media", ignoreCase = true) ||
      normalized.startsWith("secure_media/", ignoreCase = true)
  }

  /** Strips `file://` without letting `#` truncate the filesystem path. */
  fun fileUriToPath(uriString: String): String {
    val withoutScheme =
      when {
        uriString.startsWith("file://localhost/", ignoreCase = true) -> uriString.substring("file://localhost".length)
        uriString.startsWith("file://", ignoreCase = true) -> uriString.substring("file://".length)
        uriString.startsWith("file:", ignoreCase = true) -> uriString.substring("file:".length)
        else -> uriString
      }
    return decodePercentSafe(withoutScheme)
  }

  internal fun decodePercentSafe(input: String): String {
    if ('%' !in input) return input
    val out = StringBuilder(input.length)
    var i = 0
    while (i < input.length) {
      val ch = input[i]
      if (ch == '%' && i + 2 < input.length) {
        val hi = input[i + 1].digitToIntOrNull(16)
        val lo = input[i + 2].digitToIntOrNull(16)
        if (hi != null && lo != null) {
          out.append(((hi shl 4) or lo).toChar())
          i += 3
          continue
        }
      }
      out.append(ch)
      i++
    }
    return out.toString()
  }
}
