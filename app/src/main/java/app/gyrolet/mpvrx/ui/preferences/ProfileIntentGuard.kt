// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.ui.preferences

import android.content.Context
import app.gyrolet.mpvrx.utils.history.HiddenHistory

/** Enforces active profile boundaries on external ACTION_VIEW / ACTION_SEND playback requests. */
object ProfileIntentGuard {
  /**
   * Returns true if [resolvedPath] may be opened under [profile].
   * For Kids mode with an allow-list configured, local file paths outside the allow-list are blocked.
   */
  fun isExternalPathAllowed(
    profile: AppUserProfile,
    resolvedPath: String,
    kidsAllowedFolders: Set<String>,
  ): Boolean {
    if (profile != AppUserProfile.KIDS) return true
    if (kidsAllowedFolders.isEmpty()) return true
    val isLocal = resolvedPath.startsWith("/") || resolvedPath.startsWith("file://")
    if (!isLocal) return true
    val path = resolvedPath.removePrefix("file://")
    if (HiddenHistory.privateItem(path, path.substringAfterLast('/'))) return false
    return UserProfileStore.isPathAllowedForProfile(profile, path, kidsAllowedFolders)
  }

  fun isExternalPathAllowed(context: Context, resolvedPath: String): Boolean =
    isExternalPathAllowed(
      profile = UserProfileStore.getActive(context),
      resolvedPath = resolvedPath,
      kidsAllowedFolders = UserProfileStore.getKidsAllowedFolders(context),
    )
}
