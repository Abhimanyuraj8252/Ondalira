// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import android.content.Context
import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory

/** Enforces active profile boundaries on external ACTION_VIEW / ACTION_SEND playback requests. */
object ProfileIntentGuard {
  /**
   * Returns true if [resolvedPath] may be opened under [profile].
   * For Kids mode, local file paths fail closed when the allow-list is empty or when outside it.
   */
  fun isExternalPathAllowed(
    profile: AppUserProfile,
    resolvedPath: String,
    kidsAllowedFolders: Set<String>,
  ): Boolean {
    if (profile != AppUserProfile.KIDS) return true
    val isLocal = resolvedPath.startsWith("/") || resolvedPath.startsWith("file://")
    if (!isLocal) return kidsAllowedFolders.isNotEmpty() || resolvedPath.startsWith("https://", true) || resolvedPath.startsWith("http://", true)
    if (kidsAllowedFolders.isEmpty()) return false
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
