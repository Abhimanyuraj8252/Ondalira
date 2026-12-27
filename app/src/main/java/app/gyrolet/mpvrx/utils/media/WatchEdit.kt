// SPDX-License-Identifier: AGPL-3.0-or-later
package app.gyrolet.mpvrx.utils.media

import app.gyrolet.mpvrx.database.entities.PlaybackStateEntity

enum class WatchEdit {
  CLEAR, RESTORE, WATCHED, UNWATCHED;

  fun applyTo(key: String, duration: Int, previous: PlaybackStateEntity?): PlaybackStateEntity {
    val state = previous ?: PlaybackStateEntity(
      mediaTitle = key, lastPosition = 0, playbackSpeed = 1.0, sid = -1,
      subDelay = 0, subSpeed = 1.0, aid = -1, audioDelay = 0, timeRemaining = duration.coerceAtLeast(0),
    )
    return when (this) {
      CLEAR -> state.copy(newLabelOverride = false)
      RESTORE -> state.copy(newLabelOverride = true, hasBeenWatched = false)
      WATCHED -> state.copy(newLabelOverride = false, hasBeenWatched = true)
      UNWATCHED -> state.copy(hasBeenWatched = false, lastPosition = 0,
        timeRemaining = duration.takeIf { it > 0 } ?: (state.lastPosition + state.timeRemaining))
    }
  }
}

class WatchUndo {
  private val records = mutableMapOf<String, Pair<PlaybackStateEntity?, PlaybackStateEntity>>()
  val keys get() = records.keys.toSet()

  fun record(key: String, old: PlaybackStateEntity?, updated: PlaybackStateEntity) {
    records[key] = old to updated
  }

  fun restore(key: String, current: PlaybackStateEntity?): PlaybackStateEntity? {
    val (old, expected) = records.getValue(key)
    check(current == expected) // Abort the whole transaction if playback advanced after this edit.
    return old
  }
}
