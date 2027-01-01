/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.database.repository

/** Why a user-supplied playlist name cannot be used. */
enum class PlaylistNameError {
  BLANK,
  RESERVED,
  DUPLICATE,
}

/**
 * Single source of truth for user playlist names, shared by the data layer and every
 * create/rename dialog so the UI can never offer a name the repository would reject.
 *
 * "Favorites" is reserved: it names the protected per-media-type favorites playlist, and a
 * second playlist with that name would be undeletable and would swallow favorite marks.
 * Duplicates are judged case-insensitively within one media type, so an audio and a video
 * playlist may share a name but two song playlists may not.
 */
object PlaylistNamePolicy {
  const val MAX_LENGTH = 80

  /** Trims and collapses inner whitespace runs, then caps the length. */
  fun normalize(raw: String): String =
    raw.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH).trim()

  fun isReserved(name: String): Boolean =
    normalize(name).equals(PlaylistRepository.FAVORITES_PLAYLIST_NAME, ignoreCase = true)

  /**
   * Returns the first problem with [rawName], or null when it is usable.
   * [existingNames] are the names already taken in the same media type;
   * [currentName] is the playlist's own name when renaming, so keeping it stays valid.
   */
  fun validate(
    rawName: String,
    existingNames: Collection<String> = emptyList(),
    currentName: String? = null,
  ): PlaylistNameError? {
    val name = normalize(rawName)
    if (name.isEmpty()) return PlaylistNameError.BLANK
    if (isReserved(name)) return PlaylistNameError.RESERVED
    val current = currentName?.let(::normalize)
    val duplicate =
      existingNames.any { existing ->
        val normalizedExisting = normalize(existing)
        normalizedExisting.equals(name, ignoreCase = true) &&
          !normalizedExisting.equals(current.orEmpty(), ignoreCase = true)
      }
    return if (duplicate) PlaylistNameError.DUPLICATE else null
  }
}
