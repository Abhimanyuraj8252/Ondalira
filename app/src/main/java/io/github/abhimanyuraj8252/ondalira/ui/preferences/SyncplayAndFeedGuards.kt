// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.preferences

import io.github.abhimanyuraj8252.ondalira.utils.history.HiddenHistory
import java.io.File
import kotlin.math.abs

data class EditionCheckResult(
  val mismatched: Boolean,
  val deltaSeconds: Long,
  val warning: String?,
)

object SyncplayGuards {
  /** Flags duration differences suggesting different cuts/editions before force-seeking. */
  fun checkEditionMismatch(
    localDurationSec: Long,
    remoteDurationSec: Long,
    toleranceSec: Long = 5L,
  ): EditionCheckResult {
    if (localDurationSec <= 0L || remoteDurationSec <= 0L) {
      return EditionCheckResult(mismatched = false, deltaSeconds = 0L, warning = null)
    }
    val delta = abs(localDurationSec - remoteDurationSec)
    val mismatched = delta > toleranceSec
    val warning =
      if (mismatched) {
        "Edition mismatch: local (${localDurationSec}s) vs room (${remoteDurationSec}s) differ by ${delta}s"
      } else {
        null
      }
    return EditionCheckResult(mismatched = mismatched, deltaSeconds = delta, warning = warning)
  }

  /** Prevents repeated seek loops once disconnected from room state. */
  fun shouldFallbackToLocal(connected: Boolean, consecutiveTimeouts: Int): Boolean =
    !connected || consecutiveTimeouts >= 3
}

object ShortVideoPolicy {
  /** Filters short-video feed clips through HiddenHistory, excluded folders, and Kids allow-list. */
  fun filterAllowedClips(
    paths: List<String>,
    profile: AppUserProfile,
    kidsAllowedFolders: Set<String>,
    excludedFolders: Set<String> = emptySet(),
  ): List<String> {
    val markers = hashMapOf<String, Boolean>()
    val normalizedExcluded = excludedFolders.map { it.replace('\\', '/').trimEnd('/').lowercase() }.filter { it.isNotEmpty() }
    return paths.filter { path ->
      val normalized = path.replace('\\', '/').lowercase()
      if (normalizedExcluded.any { normalized.startsWith("$it/") || normalized == it }) return@filter false
      if (HiddenHistory.privateItem(path, File(path).name, markers)) return@filter false
      UserProfileStore.isPathAllowedForProfile(profile, path, kidsAllowedFolders)
    }
  }
}
