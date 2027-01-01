/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import android.app.ActivityManager
import android.content.Context
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.AlignmentMemorySnapshot

/**
 * Reads the free-memory snapshot [io.github.abhimanyuraj8252.ondalira.domain.lyrics.AlignmentMemoryGuard]
 * decides on. Any failure reports "no memory", so alignment stays off
 * (and Tap-to-Sync stays available) instead of risking an OOM kill.
 */
object LyricsAlignmentMemoryProbe {
  fun snapshot(context: Context): AlignmentMemorySnapshot =
    runCatching {
      val manager =
        context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
          ?: return@runCatching AlignmentMemorySnapshot(availableBytes = 0L, lowMemory = true)
      val info = ActivityManager.MemoryInfo()
      manager.getMemoryInfo(info)
      AlignmentMemorySnapshot(availableBytes = info.availMem, lowMemory = info.lowMemory)
    }.getOrElse {
      AlignmentMemorySnapshot(availableBytes = 0L, lowMemory = true)
    }
}
