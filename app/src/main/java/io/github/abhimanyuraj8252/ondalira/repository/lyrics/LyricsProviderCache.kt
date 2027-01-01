/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import android.util.AtomicFile
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsProvider
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

/**
 * Saved online answers, one file per track+provider, so a synced copy
 * fetched once keeps highlighting offline on every later play.
 *
 * [directory] is permanent app storage (filesDir): the cache directory
 * Android may purge under storage pressure is exactly where an offline
 * copy must not live. [legacyDirectory] is that old cache-dir location,
 * read as a fallback (and cleaned up per provider on rewrite) so copies
 * saved by older builds survive the move.
 */
internal class LyricsProviderCache(
  private val directory: File,
  private val legacyDirectory: File? = null,
) {
  @Serializable
  private data class Entry(
    val mediaPath: String,
    val provider: String,
    val lyrics: Lyrics,
  )

  private val json = Json { ignoreUnknownKeys = true }

  @Synchronized
  fun remove(mediaPath: String) {
    val key = trackKey(mediaPath)
    LyricsProvider.entries.forEach { provider ->
      AtomicFile(File(directory, "${key}_${provider.name}.json")).delete()
      legacyDirectory?.let { AtomicFile(File(it, "${key}_${provider.name}.json")).delete() }
    }
  }

  /** Drops one provider's saved answer, e.g. one that fails the length sanity check. */
  @Synchronized
  fun remove(
    mediaPath: String,
    provider: LyricsProvider,
  ) {
    if (mediaPath.isBlank()) return
    AtomicFile(File(directory, "${trackKey(mediaPath)}_${provider.name}.json")).delete()
    legacyDirectory?.let {
      AtomicFile(File(it, "${trackKey(mediaPath)}_${provider.name}.json")).delete()
    }
  }

  @Synchronized
  fun read(mediaPath: String): Map<LyricsProvider, Lyrics> {
    if (mediaPath.isBlank()) return emptyMap()
    val trackKey = trackKey(mediaPath)
    return buildMap {
      LyricsProvider.available.forEach { provider ->
        val name = "${trackKey}_${provider.name}.json"
        // Permanent copy wins; the legacy cache-dir copy is the
        // fallback for tracks saved before the move.
        val lyrics =
          readEntry(File(directory, name), mediaPath, provider)
            ?: legacyDirectory?.let { readEntry(File(it, name), mediaPath, provider) }
        if (lyrics != null) put(provider, lyrics)
      }
    }
  }

  /** One saved answer from [file], or null (dropping a corrupt/mismatched file). */
  private fun readEntry(
    file: File,
    mediaPath: String,
    provider: LyricsProvider,
  ): Lyrics? {
    if (!file.exists() && !File("${file.path}.bak").exists()) return null
    val atomicFile = AtomicFile(file)
    return try {
      val entry =
        atomicFile.openRead().use { input ->
          require(input.channel.size() <= MAX_ENTRY_BYTES)
          json.decodeFromString<Entry>(input.readBytes().toString(Charsets.UTF_8))
        }
      if (entry.mediaPath == mediaPath && entry.provider == provider.name && entry.lyrics.isValid()) {
        file.setLastModified(System.currentTimeMillis())
        entry.lyrics
      } else {
        atomicFile.delete()
        null
      }
    } catch (error: Exception) {
      Log.w(TAG, "Unable to read saved provider lyrics", error)
      atomicFile.delete()
      null
    }
  }

  @Synchronized
  fun write(
    mediaPath: String,
    provider: LyricsProvider,
    lyrics: Lyrics,
  ) {
    if (mediaPath.isBlank() || !lyrics.isValid()) return
    try {
      val bytes = json.encodeToString(Entry(mediaPath, provider.name, lyrics)).toByteArray(Charsets.UTF_8)
      if (bytes.size > MAX_ENTRY_BYTES) return
      if (!directory.isDirectory && !directory.mkdirs()) return
      val file = AtomicFile(File(directory, "${trackKey(mediaPath)}_${provider.name}.json"))
      val output = file.startWrite()
      try {
        output.write(bytes)
        file.finishWrite(output)
      } catch (error: Exception) {
        file.failWrite(output)
        throw error
      }
      // The permanent copy now exists; the purgeable legacy twin goes.
      legacyDirectory?.let {
        AtomicFile(File(it, "${trackKey(mediaPath)}_${provider.name}.json")).delete()
      }
      trim()
    } catch (error: Exception) {
      Log.w(TAG, "Unable to save provider lyrics", error)
    }
  }

  private fun trackKey(mediaPath: String): String =
    MessageDigest
      .getInstance("SHA-256")
      .digest(mediaPath.toByteArray(Charsets.UTF_8))
      .joinToString("") { byte -> "%02x".format(byte) }

  private fun trim() {
    val files =
      directory
        .listFiles { file -> file.isFile && file.extension == "json" }
        ?.sortedBy { it.lastModified() } ?: return
    var totalBytes = files.sumOf { it.length() }
    var count = files.size
    for (file in files) {
      if (totalBytes <= MAX_CACHE_BYTES && count <= MAX_ENTRIES) break
      val size = file.length()
      if (file.delete()) {
        totalBytes -= size
        count--
      }
    }
  }

  private companion object {
    const val TAG = "LyricsProviderCache"
    const val MAX_ENTRY_BYTES = 2 * 1024 * 1024
    const val MAX_CACHE_BYTES = 16L * 1024L * 1024L
    const val MAX_ENTRIES = 512
  }
}
