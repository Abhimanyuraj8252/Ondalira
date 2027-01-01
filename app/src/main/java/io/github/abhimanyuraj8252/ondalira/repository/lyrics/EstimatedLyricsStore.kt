/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.repository.lyrics

import io.github.abhimanyuraj8252.ondalira.domain.lyrics.SyncedLine
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.max

/**
 * Per-song saved copy of the *estimated* line timings the on-device
 * aligner produced for untimed embedded lyrics.
 *
 * Deliberately separate from [EditedLyricsStore]: an estimate is not a
 * user-chosen saved copy, so it must never win over the file's tags,
 * never block the online search for real synced lyrics, and never show
 * up as "Saved edits". It exists so the highlight/scroll keeps working
 * offline on every later play without re-decoding the whole audio file
 * into an onset envelope each cold load (the expensive part on low-end
 * phones). The entry is keyed by track and validated against a
 * fingerprint of the untimed text plus the track duration, so edited
 * tags or a different-length file at the same path recompute instead of
 * serving stale stamps. Every failure is a cache miss, never a crash:
 * the caller simply aligns again.
 *
 * Plain file IO (temp file + rename) rather than AtomicFile, so the
 * store is unit-testable off-device; rename within one directory is
 * atomic on Android's filesystems.
 */
internal class EstimatedLyricsStore(
  private val directory: File,
) {
  @Serializable
  private data class Entry(
    val mediaPath: String,
    val fingerprint: String,
    val durationMs: Long,
    val alignerVersion: Int,
    val envelopeUsed: Boolean,
    val lines: List<SyncedLine>,
  )

  private val json = Json { ignoreUnknownKeys = true }

  /**
   * Saved estimated lines for this track, or null on any mismatch.
   * [durationMs] 0 means "not known yet this load": the fingerprint
   * alone then decides, which still beats showing static text while
   * the player has not published a duration.
   */
  @Synchronized
  fun read(
    mediaPath: String,
    fingerprint: String,
    durationMs: Long,
    alignerVersion: Int,
  ): List<SyncedLine>? {
    if (mediaPath.isBlank() || fingerprint.isBlank()) return null
    val file = fileFor(mediaPath)
    if (!file.isFile) return null
    val entry =
      try {
        if (file.length() > MAX_ENTRY_BYTES) {
          file.delete()
          return null
        }
        json.decodeFromString<Entry>(file.readText(Charsets.UTF_8))
      } catch (_: Exception) {
        // Corrupt or half-written entry: drop it and let the caller
        // re-align. Estimated timing must never take playback down.
        file.delete()
        return null
      }
    if (entry.mediaPath != mediaPath ||
      entry.fingerprint != fingerprint ||
      entry.alignerVersion != alignerVersion ||
      !durationMatches(entry.durationMs, durationMs) ||
      !linesAreSane(entry.lines, entry.durationMs)
    ) {
      return null
    }
    file.setLastModified(System.currentTimeMillis())
    return entry.lines
  }

  /** Persists [lines]; false when they are not worth (or not safe) to save. Never throws. */
  @Synchronized
  fun write(
    mediaPath: String,
    fingerprint: String,
    durationMs: Long,
    alignerVersion: Int,
    envelopeUsed: Boolean,
    lines: List<SyncedLine>,
  ): Boolean {
    if (mediaPath.isBlank() || fingerprint.isBlank() || durationMs <= 0) return false
    if (!linesAreSane(lines, durationMs)) return false
    return try {
      val bytes =
        json
          .encodeToString(
            Entry(mediaPath, fingerprint, durationMs, alignerVersion, envelopeUsed, lines),
          ).toByteArray(Charsets.UTF_8)
      if (bytes.size > MAX_ENTRY_BYTES) return false
      if (!directory.isDirectory && !directory.mkdirs()) return false
      val target = fileFor(mediaPath)
      val temp = File(directory, target.name + ".tmp")
      temp.writeBytes(bytes)
      if (!temp.renameTo(target)) {
        // Some filesystems refuse to rename over an existing file.
        target.delete()
        if (!temp.renameTo(target)) {
          temp.delete()
          return false
        }
      }
      trim()
      true
    } catch (_: Exception) {
      false
    }
  }

  @Synchronized
  fun remove(mediaPath: String) {
    if (mediaPath.isBlank()) return
    fileFor(mediaPath).delete()
  }

  private fun fileFor(mediaPath: String): File {
    val key =
      MessageDigest
        .getInstance("SHA-256")
        .digest(mediaPath.toByteArray(Charsets.UTF_8))
        .joinToString("") { byte -> "%02x".format(byte) }
    return File(directory, "$key.json")
  }

  /** Oldest-first eviction so a big library cannot grow this without bound. */
  private fun trim() {
    val files =
      directory
        .listFiles { file -> file.isFile && file.extension == "json" }
        ?.sortedBy { it.lastModified() } ?: return
    var totalBytes = files.sumOf { it.length() }
    var count = files.size
    for (file in files) {
      if (totalBytes <= MAX_STORE_BYTES && count <= MAX_ENTRIES) break
      val size = file.length()
      if (file.delete()) {
        totalBytes -= size
        count--
      }
    }
  }

  companion object {
    private const val MAX_ENTRY_BYTES = 2 * 1024 * 1024
    private const val MAX_STORE_BYTES = 16L * 1024L * 1024L
    private const val MAX_ENTRIES = 512
    private const val MAX_LINES = 1_000

    // Fingerprint input caps: hashing a pathological tag (megabytes of
    // "lyrics") must stay cheap. The aligner itself only ever times the
    // first few hundred lines, so the head of the text identifies it.
    private const val MAX_FINGERPRINT_LINES = 2_000
    private const val MAX_FINGERPRINT_CHARS = 200_000

    /**
     * Stable identity of the untimed text the estimate was built from.
     * Whitespace-only differences keep the same fingerprint (the aligner
     * trims lines the same way), real text changes do not.
     */
    fun fingerprint(plainLines: List<String>): String {
      val digest = MessageDigest.getInstance("SHA-256")
      var chars = 0
      for ((index, raw) in plainLines.withIndex()) {
        if (index >= MAX_FINGERPRINT_LINES || chars >= MAX_FINGERPRINT_CHARS) break
        val line = raw.trim()
        chars += line.length
        digest.update(line.toByteArray(Charsets.UTF_8))
        digest.update(0)
      }
      return digest.digest().joinToString("") { byte -> "%02x".format(byte) }
    }

    /** Same recording, allowing player/metadata rounding of a second or two. */
    internal fun durationMatches(
      storedMs: Long,
      currentMs: Long,
    ): Boolean {
      if (storedMs <= 0) return false
      if (currentMs <= 0) return true
      return abs(storedMs - currentMs) <= max(2_000L, storedMs / 100)
    }

    /** Monotonic, in-duration, bounded — anything else is not served or saved. */
    internal fun linesAreSane(
      lines: List<SyncedLine>,
      durationMs: Long,
    ): Boolean {
      if (lines.size < 2 || lines.size > MAX_LINES || durationMs <= 0) return false
      var previous = -1
      for (line in lines) {
        if (line.line.isBlank()) return false
        if (line.time < previous || line.time < 0 || line.time > durationMs) return false
        previous = line.time
      }
      return true
    }
  }
}
