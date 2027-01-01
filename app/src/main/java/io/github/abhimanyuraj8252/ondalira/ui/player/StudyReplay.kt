// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.ui.player

import io.github.abhimanyuraj8252.ondalira.ui.preferences.StudyModeConfig
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

internal fun studySpeeds(config: StudyModeConfig, normal: Double): List<Double> {
  require(normal.isFinite() && normal > 0 && config.speedRamp.isFinite())
  val count = config.repeatCount.coerceIn(1, 10)
  val start = config.speedRamp.toDouble().coerceIn(.5, 1.25)
  return List(count) { index ->
    if (index == count - 1) normal else start + (normal - start) * index / (count - 1)
  }
}

/** User-triggered only. Never restart a paused session or seek across a file change. */
internal suspend fun replayCurrentSubtitle(config: StudyModeConfig): Boolean {
  val player = PlaybackSession
  val generation = player.state.value.activeGeneration
  fun sameMedia() = player.state.value.activeGeneration == generation
  val start = player.getPropertyDouble("sub-start") ?: return false
  val end = player.getPropertyDouble("sub-end") ?: return false
  val normal = player.getPropertyDouble("speed") ?: return false
  if (!start.isFinite() || start < 0 || end - start !in 0.15..60.0 ||
    player.getPropertyBoolean("pause") != false || player.getPropertyBoolean("seekable") != true) return false
  var applied = normal
  try {
    for ((index, speed) in studySpeeds(config, normal).withIndex()) {
      if (!sameMedia() || player.getPropertyBoolean("pause") != false) return false
      if (index > 0 && config.pauseGapMs > 0) {
        player.setPropertyBoolean("pause", true)
        try {
          delay(config.pauseGapMs.coerceAtMost(3000).toLong())
        } finally {
          if (sameMedia() && player.getPropertyBoolean("pause") == true &&
            abs((player.getPropertyDouble("time-pos") ?: -1.0) - end) < .5) {
            player.setPropertyBoolean("pause", false)
          }
        }
        if (!sameMedia() || player.getPropertyBoolean("pause") != false) return false
      }
      applied = speed
      player.setPropertyDouble("speed", speed)
      player.command("seek", start.toString(), "absolute+exact")
      if (index == config.repeatCount.coerceIn(1, 10) - 1) return true
      val reachedEnd = withTimeoutOrNull(150000L) {
        delay(80)
        while (sameMedia() && player.getPropertyBoolean("pause") == false) {
          val time = player.getPropertyDouble("time-pos") ?: break
          if (time !in (start - .5)..(end + .35)) break
          if (time >= end - .025) return@withTimeoutOrNull true
          delay(30)
        }
        false
      }
      if (reachedEnd != true) return false
    }
    return true
  } finally {
    if (sameMedia() && abs((player.getPropertyDouble("speed") ?: -1.0) - applied) < .001) {
      player.setPropertyDouble("speed", normal)
    }
  }
}
