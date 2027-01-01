/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.util.AtomicFile
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * How a per-song saved lyrics copy came to exist. Persisted beside the
 * lyrics so the UI can badge it honestly ("Saved edits" vs "Imported"
 * vs a synced copy saved from online) and so restore-original knows
 * there is a saved copy to remove, whichever flow created it.
 */
enum class SavedLyricsOrigin {
  /** Saved from the lyrics editor / Tap-to-Sync. */
  EDITED,

  /** Timestamped lyrics the user imported (file or pasted text). */
  IMPORTED,

  /** Synced lyrics fetched online and saved for this song (offline use). */
  AUTO_SYNCED,
  ;

  companion object {
    /** Unknown/absent values (older saves) read as [EDITED]. */
    fun fromName(name: String?): SavedLyricsOrigin =
      entries.firstOrNull { it.name == name } ?: EDITED
  }
}

internal class EditedLyricsStore(
  private val directory: File,
) {
  @Serializable
  private data class Entry(
    val mediaPath: String,
    val lyrics: Lyrics,
    /** [SavedLyricsOrigin] name; absent in saves from older builds. */
    val origin: String = SavedLyricsOrigin.EDITED.name,
  )

  private val json = Json { ignoreUnknownKeys = true }

  @Synchronized
  fun contains(mediaPath: String): Boolean {
    val file = fileFor(mediaPath)
    return file.exists() || File("${file.path}.bak").exists()
  }

  @Synchronized
  fun read(mediaPath: String): Lyrics? = readWithOrigin(mediaPath)?.first

  /**
   * The saved lyrics plus how they got here, or null when this song has
   * no saved copy. Imported lyrics come back as
   * [LyricsSourceType.IMPORTED] in memory; the stored JSON always keeps
   * LOCAL (see [write]) so older builds can still decode the file.
   */
  @Synchronized
  fun readWithOrigin(mediaPath: String): Pair<Lyrics, SavedLyricsOrigin>? {
    val file = fileFor(mediaPath)
    if (!file.exists() && !File("${file.path}.bak").exists()) return null
    val entry =
      try {
        AtomicFile(file).openRead().use { input ->
          if (input.channel.size() > MAX_ENTRY_BYTES) throw IOException("Saved lyrics exceed the size limit.")
          json.decodeFromString<Entry>(input.readBytes().toString(Charsets.UTF_8))
        }
      } catch (error: SerializationException) {
        throw IOException("Saved lyrics could not be decoded.", error)
      }
    if (entry.mediaPath != mediaPath || !entry.lyrics.isValid()) {
      throw IOException("Saved lyrics do not match this track or contain no lyric text.")
    }
    val origin = SavedLyricsOrigin.fromName(entry.origin)
    val lyrics =
      entry.lyrics.copy(
        areFromRemote = false,
        sourceType =
          if (origin == SavedLyricsOrigin.IMPORTED) {
            LyricsSourceType.IMPORTED
          } else {
            LyricsSourceType.LOCAL
          },
      )
    return lyrics to origin
  }

  @Synchronized
  fun write(
    mediaPath: String,
    lyrics: Lyrics,
    origin: SavedLyricsOrigin = SavedLyricsOrigin.EDITED,
  ) {
    require(lyrics.isValid()) { "Edited lyrics must contain lyric text." }
    // Stored sourceType stays LOCAL for every origin: the origin field
    // carries the distinction, and JSON written here remains decodable
    // by builds that predate LyricsSourceType.IMPORTED.
    val entry =
      Entry(
        mediaPath,
        lyrics.copy(areFromRemote = false, sourceType = LyricsSourceType.LOCAL),
        origin.name,
      )
    val bytes =
      try {
        json.encodeToString(entry).toByteArray(Charsets.UTF_8)
      } catch (error: SerializationException) {
        throw IOException("Edited lyrics could not be encoded.", error)
      }
    if (bytes.size > MAX_ENTRY_BYTES) throw IOException("Edited lyrics exceed the size limit.")
    if (!directory.isDirectory &&
      !directory.mkdirs()
    ) {
      throw IOException("The edited lyrics directory could not be created.")
    }

    val file = AtomicFile(fileFor(mediaPath))
    val output = file.startWrite()
    try {
      output.write(bytes)
      file.finishWrite(output)
    } catch (error: IOException) {
      file.failWrite(output)
      throw error
    }
  }

  @Synchronized
  fun remove(mediaPath: String) {
    val file = fileFor(mediaPath)
    AtomicFile(file).delete()
    if (file.exists() || File("${file.path}.bak").exists() || File("${file.path}.new").exists()) {
      throw IOException("Saved lyric edits could not be removed.")
    }
  }

  private fun fileFor(mediaPath: String): File {
    require(mediaPath.isNotBlank()) { "Edited lyrics must belong to a track." }
    val key =
      MessageDigest
        .getInstance("SHA-256")
        .digest(mediaPath.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return File(directory, "$key.json")
  }

  private companion object {
    const val MAX_ENTRY_BYTES = 2 * 1024 * 1024
  }
}
