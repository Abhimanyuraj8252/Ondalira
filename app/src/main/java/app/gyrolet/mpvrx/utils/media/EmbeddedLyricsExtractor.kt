/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package app.gyrolet.mpvrx.utils.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import app.gyrolet.mpvrx.data.lyrics.providers.TtmlLyrics
import app.gyrolet.mpvrx.data.lyrics.providers.lyricsFromSynced
import app.gyrolet.mpvrx.domain.lyrics.Lyrics
import app.gyrolet.mpvrx.domain.lyrics.LyricsSourceType
import app.gyrolet.mpvrx.domain.lyrics.LyricsTiming
import app.gyrolet.mpvrx.ui.player.PlaybackSession
import app.gyrolet.mpvrx.utils.logging.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File

object EmbeddedLyricsExtractor {
  private const val TAG = "EmbeddedLyricsExtractor"

  suspend fun extractEmbeddedLyrics(
    context: Context,
    mediaPath: String?,
  ): Lyrics? =
    withContext(Dispatchers.IO) {
      if (mediaPath.isNullOrBlank()) return@withContext null
      currentCoroutineContext().ensureActive()
      val sourceUri = Uri.parse(mediaPath)
      val scheme = sourceUri.scheme
      val isLocalSource =
        scheme.isNullOrBlank() ||
          scheme.equals("file", ignoreCase = true) ||
          scheme.equals("content", ignoreCase = true) ||
          scheme.equals("android.resource", ignoreCase = true)

      // Every source contributes candidates and the best timing grade wins. The old
      // first-valid-wins chain let plain unsynced text (sidecar or USLT) hide synced
      // embedded lyrics, so the UI never highlighted or auto-scrolled.
      val candidates = mutableListOf<Lyrics>()
      if (isLocalSource) {
        findLocalLyricsFile(mediaPath)?.takeIf { it.isValid() }?.let { candidates += it }
      }
      candidates +=
        findLyricsTextsInMpvMetadata().mapNotNull { parseLyricsText(it, LyricsSourceType.EMBEDDED) }

      fun bestSoFar(): Lyrics? = rankLyricsCandidates(candidates)
      if (bestSoFar()?.timing() == LyricsTiming.WORD) return@withContext bestSoFar()
      if (!isLocalSource) return@withContext bestSoFar()
      currentCoroutineContext().ensureActive()

      // Direct ID3 parse runs whenever nothing line-synced was found yet: tag libraries
      // can collapse USLT+SYLT into one plain metadata value, and SYLT only exists here.
      if ((bestSoFar()?.timing() ?: LyricsTiming.PLAIN) < LyricsTiming.LINE) {
        candidates +=
          findLyricsTextsDirectlyFromMedia(context, mediaPath)
            .mapNotNull { parseLyricsText(it, LyricsSourceType.EMBEDDED) }
      }
      if ((bestSoFar()?.timing() ?: LyricsTiming.PLAIN) < LyricsTiming.LINE) {
        currentCoroutineContext().ensureActive()
        runCatching {
          val retriever = MediaMetadataRetriever()
          val rawLyrics =
            try {
              when {
                scheme.isNullOrBlank() -> retriever.setDataSource(mediaPath)
                scheme.equals("file", ignoreCase = true) -> retriever.setDataSource(sourceUri.path)
                else -> retriever.setDataSource(context, sourceUri)
              }
              // Key 1000 represents METADATA_KEY_LYRICS in vendor MediaMetadataRetriever extensions
              retriever.extractMetadata(1000)
            } finally {
              retriever.release()
            }
          if (!rawLyrics.isNullOrBlank()) {
            parseLyricsText(rawLyrics, LyricsSourceType.EMBEDDED)?.let { candidates += it }
          }
        }.onFailure {
          Log.d(TAG, "MediaMetadataRetriever lyrics extraction failed: ${it.message}")
        }
      }

      bestSoFar()?.also {
        Log.d(TAG, "Embedded lyrics winner: timing=${it.timing()} source=${it.sourceType}")
      }
    }

  /** Best candidate by timing grade, then by number of synced lines. */
  internal fun rankLyricsCandidates(candidates: List<Lyrics>): Lyrics? =
    candidates
      .filter { it.isValid() }
      .maxWithOrNull(
        compareBy<Lyrics> { it.timing() }
          .thenBy { it.synced.orEmpty().count { line -> line.line.isNotBlank() } },
      )

  /** Parses raw candidate texts and returns the best-ranked lyrics. */
  internal fun bestLyricsFromTexts(texts: List<String>): Lyrics? =
    rankLyricsCandidates(texts.mapNotNull { parseLyricsText(it, LyricsSourceType.EMBEDDED) })

  private fun findLyricsTextsInMpvMetadata(): List<String> {
    val texts = linkedSetOf<String>()
    // Dynamic scan through all MPV metadata entries: collect every lyrics-ish value,
    // ranking decides later which one is actually synced.
    val count = PlaybackSession.getPropertyInt("metadata/list/count") ?: 0
    for (i in 0 until count) {
      val key = PlaybackSession.getPropertyString("metadata/list/$i/key") ?: continue
      val keyLower = key.lowercase()
      if (
        keyLower.startsWith("lyrics") ||
        keyLower.contains("unsynced") ||
        keyLower.contains("synced") ||
        keyLower in setOf("uslt", "sylt", "ult", "©lyr", "clyr")
      ) {
        PlaybackSession.getPropertyString("metadata/list/$i/value")
          ?.takeIf { it.isNotBlank() }
          ?.let { texts += it }
      }
    }

    // Direct lookup for common FFmpeg ID3/Vorbis/MP4/ASF metadata tags, synced first.
    val candidateKeys =
      listOf(
        "SYNCEDLYRICS",
        "SYNCED LYRICS",
        "syncedlyrics",
        "synced_lyrics",
        "LYRICS_SYNCED",
        "WM/Lyrics_Synchronised",
        "SYLT",
        "lyrics-eng",
        "lyrics-und",
        "lyrics-xxx",
        "lyrics-",
        "LYRICS",
        "lyrics",
        "Lyrics",
        "LYRICS_TEXT",
        "UNSYNCED LYRICS",
        "UNSYNCEDLYRICS",
        "unsyncedlyrics",
        "unsynced_lyrics",
        "USLT",
        "ULT",
        "©lyr",
        "clyr",
      )
    candidateKeys.forEach { key ->
      PlaybackSession.getPropertyString("metadata/by-key/$key")
        ?.takeIf { it.isNotBlank() }
        ?.let { texts += it }
    }
    return texts.toList()
  }

  private fun findLyricsTextsDirectlyFromMedia(
    context: Context,
    mediaPath: String,
  ): List<String> {
    return runCatching {
      val cleanPath =
        when {
          mediaPath.startsWith("file://") -> mediaPath.removePrefix("file://")
          mediaPath.startsWith("content://") -> null
          else -> mediaPath
        }
      val inputStream =
        if (cleanPath != null) {
          val file = File(cleanPath)
          if (!file.exists() || !file.canRead()) return emptyList()
          file.inputStream()
        } else {
          context.contentResolver.openInputStream(Uri.parse(mediaPath))
        }
      inputStream?.use { extractLyricsTextsFromStream(it) } ?: emptyList()
    }.getOrDefault(emptyList())
  }

  private fun extractLyricsTextsFromStream(inputStream: java.io.InputStream): List<String> {
    val header = ByteArray(10)
    if (inputStream.read(header) < 10) return emptyList()
    if (header[0] != 'I'.code.toByte() ||
      header[1] != 'D'.code.toByte() ||
      header[2] != '3'.code.toByte()
    ) {
      return emptyList()
    }
    val tagSize =
      ((header[6].toInt() and 0x7F) shl 21) or
        ((header[7].toInt() and 0x7F) shl 14) or
        ((header[8].toInt() and 0x7F) shl 7) or
        (header[9].toInt() and 0x7F)
    if (tagSize <= 0 || tagSize > 10 * 1024 * 1024) return emptyList()
    val tagData = ByteArray(tagSize)
    var bytesRead = 0
    while (bytesRead < tagSize) {
      val count = inputStream.read(tagData, bytesRead, tagSize - bytesRead)
      if (count == -1) break
      bytesRead += count
    }
    if (bytesRead < tagSize) return emptyList()
    return extractLyricsTextsFromId3Tag(
      majorVersion = header[3].toInt() and 0xFF,
      tagFlags = header[5].toInt() and 0xFF,
      tagData = tagData,
    )
  }

  /**
   * Collects every lyrics candidate in an ID3v2 tag body: all USLT/ULT texts and all
   * SYLT/SLT frames converted to enhanced LRC. Ranking happens in the caller, so a
   * plain USLT can no longer hide a synced SYLT in the same file.
   */
  internal fun extractLyricsTextsFromId3Tag(
    majorVersion: Int,
    tagFlags: Int,
    tagData: ByteArray,
  ): List<String> {
    // Unsynchronisation rewrites byte sequences across the whole tag; parsing it as-is
    // would misread frame sizes, so such tags are left to mpv/retriever candidates.
    if ((tagFlags and 0x80) != 0) return emptyList()
    val tagSize = tagData.size
    val texts = mutableListOf<String>()
    var offset = 0
    if ((tagFlags and 0x40) != 0) {
      if (majorVersion == 4 && offset + 4 <= tagSize) {
        val extSize =
          ((tagData[offset].toInt() and 0x7F) shl 21) or
            ((tagData[offset + 1].toInt() and 0x7F) shl 14) or
            ((tagData[offset + 2].toInt() and 0x7F) shl 7) or
            (tagData[offset + 3].toInt() and 0x7F)
        offset += extSize
      } else if (majorVersion == 3 && offset + 4 <= tagSize) {
        val extSize =
          ((tagData[offset].toInt() and 0xFF) shl 24) or
            ((tagData[offset + 1].toInt() and 0xFF) shl 16) or
            ((tagData[offset + 2].toInt() and 0xFF) shl 8) or
            (tagData[offset + 3].toInt() and 0xFF)
        offset += extSize + 4
      }
    }

    val headerLen = if (majorVersion == 2) 6 else 10
    while (offset + headerLen <= tagSize) {
      val frameId = String(tagData, offset, if (majorVersion == 2) 3 else 4, Charsets.ISO_8859_1)
      if (frameId.all { it.code == 0 }) break
      val frameSize =
        when (majorVersion) {
          2 ->
            ((tagData[offset + 3].toInt() and 0xFF) shl 16) or
              ((tagData[offset + 4].toInt() and 0xFF) shl 8) or
              (tagData[offset + 5].toInt() and 0xFF)
          4 ->
            ((tagData[offset + 4].toInt() and 0x7F) shl 21) or
              ((tagData[offset + 5].toInt() and 0x7F) shl 14) or
              ((tagData[offset + 6].toInt() and 0x7F) shl 7) or
              (tagData[offset + 7].toInt() and 0x7F)
          else ->
            ((tagData[offset + 4].toInt() and 0xFF) shl 24) or
              ((tagData[offset + 5].toInt() and 0xFF) shl 16) or
              ((tagData[offset + 6].toInt() and 0xFF) shl 8) or
              (tagData[offset + 7].toInt() and 0xFF)
        }
      val frameStart = offset + headerLen
      val frameEnd = frameStart + frameSize
      if (frameSize <= 0 || frameEnd > tagSize) break
      // Skip compressed/encrypted frames instead of misparsing them.
      val frameFlags =
        if (majorVersion == 2) {
          0
        } else {
          ((tagData[offset + 8].toInt() and 0xFF) shl 8) or (tagData[offset + 9].toInt() and 0xFF)
        }
      val unreadable =
        when (majorVersion) {
          3 -> (frameFlags and 0x00C0) != 0
          4 -> (frameFlags and 0x000C) != 0
          else -> false
        }
      if (!unreadable) {
        when (frameId) {
          "USLT", "ULT" ->
            readUsltText(tagData, frameStart, frameEnd)
              ?.takeIf { it.isNotBlank() }
              ?.let { texts += it }
          "SYLT", "SLT" ->
            readSyltAsLrc(tagData, frameStart, frameEnd)
              ?.takeIf { it.isNotBlank() }
              ?.let { texts += it }
        }
      }
      offset = frameEnd
    }
    return texts
  }

  private fun charsetFor(encodingByte: Int): Pair<java.nio.charset.Charset, Int> =
    when (encodingByte) {
      1 -> Pair(Charsets.UTF_16, 2)
      2 -> Pair(Charsets.UTF_16BE, 2)
      3 -> Pair(Charsets.UTF_8, 1)
      else -> Pair(Charsets.ISO_8859_1, 1)
    }

  /** Offset just past the null-terminated string starting at [from], or -1. */
  private fun skipTerminated(
    data: ByteArray,
    from: Int,
    frameEnd: Int,
    nullTermSize: Int,
  ): Int {
    var pos = from
    while (pos < frameEnd) {
      if (nullTermSize == 2) {
        if (pos + 1 < frameEnd && data[pos] == 0.toByte() && data[pos + 1] == 0.toByte()) {
          return pos + 2
        }
        pos += 2
      } else {
        if (data[pos] == 0.toByte()) return pos + 1
        pos += 1
      }
    }
    return -1
  }

  private fun readUsltText(
    data: ByteArray,
    frameStart: Int,
    frameEnd: Int,
  ): String? {
    if (frameEnd - frameStart < 5) return null
    val (charset, nullTermSize) = charsetFor(data[frameStart].toInt() and 0xFF)
    val contentOffset = skipTerminated(data, frameStart + 4, frameEnd, nullTermSize)
    if (contentOffset < 0 || contentOffset >= frameEnd) return null
    return String(data, contentOffset, frameEnd - contentOffset, charset)
      .trim()
      .trim { it.code == 0 }
  }

  /**
   * Parses one SYLT/SLT frame into enhanced LRC text. Only millisecond timestamps
   * (format 2) and lyric-like content types (0 other, 1 lyrics, 2 transcription) are
   * accepted; MPEG-frame timestamps cannot be converted without a sample rate.
   */
  internal fun readSyltAsLrc(
    data: ByteArray,
    frameStart: Int,
    frameEnd: Int,
  ): String? {
    // encoding(1) + language(3) + timestamp format(1) + content type(1) + descriptor
    if (frameEnd - frameStart < 7) return null
    val (charset, nullTermSize) = charsetFor(data[frameStart].toInt() and 0xFF)
    val timestampFormat = data[frameStart + 4].toInt() and 0xFF
    val contentType = data[frameStart + 5].toInt() and 0xFF
    if (timestampFormat != 2 || contentType !in 0..2) return null
    var pos = skipTerminated(data, frameStart + 6, frameEnd, nullTermSize)
    if (pos < 0) return null

    val fragments = mutableListOf<Pair<Long, String>>()
    while (pos < frameEnd) {
      val textEnd = skipTerminated(data, pos, frameEnd, nullTermSize)
      if (textEnd < 0) break
      val text = String(data, pos, textEnd - nullTermSize - pos, charset)
      if (textEnd + 4 > frameEnd) break
      val timeMs =
        ((data[textEnd].toLong() and 0xFF) shl 24) or
          ((data[textEnd + 1].toLong() and 0xFF) shl 16) or
          ((data[textEnd + 2].toLong() and 0xFF) shl 8) or
          (data[textEnd + 3].toLong() and 0xFF)
      fragments += timeMs to text
      pos = textEnd + 4
    }
    if (fragments.none { it.second.isNotBlank() }) return null

    // Group fragments into lines on embedded newlines and empty-text markers,
    // keeping each fragment's stamp as an enhanced-LRC word tag.
    fun stamp(ms: Long): String {
      val totalSeconds = ms / 1000
      return "%02d:%02d.%02d".format(totalSeconds / 60, totalSeconds % 60, (ms % 1000) / 10)
    }
    val lines = mutableListOf<String>()
    var current = StringBuilder()
    var currentStartMs: Long? = null
    fun flush() {
      val start = currentStartMs
      if (start != null && current.isNotBlank()) {
        lines += "[${stamp(start)}]$current"
      }
      current = StringBuilder()
      currentStartMs = null
    }
    for ((timeMs, text) in fragments.sortedBy { it.first }) {
      val parts = text.split('\n')
      parts.forEachIndexed { index, part ->
        if (index > 0) flush()
        if (part.isEmpty()) {
          if (index == 0) flush()
          return@forEachIndexed
        }
        if (currentStartMs == null) currentStartMs = timeMs
        current.append("<${stamp(timeMs)}>").append(part)
      }
    }
    flush()
    return lines.takeIf { it.isNotEmpty() }?.joinToString("\n")
  }

  /**
   * Reads lyrics text in whichever shape it arrives: TTML (word-timed spans, as downloaded
   * from Apple Music by other players) goes through the TTML parser the online providers
   * use, everything else through the LRC/plain reader. A TTML blob in an `USLT` tag used
   * to render as raw XML lines; now it renders as synced lyrics like any sidecar.
   */
  internal fun parseLyricsText(content: String, sourceType: LyricsSourceType): Lyrics? {
    if (TtmlLyrics.looksLike(content)) {
      val lines = TtmlLyrics.parse(content) ?: return null
      val songwriters = TtmlLyrics.parseSongwriters(content).takeIf { it.isNotEmpty() }
      return lyricsFromSynced(lines, sourceType = sourceType, areFromRemote = false)
        ?.copy(songwriters = songwriters)
    }
    return LyricsUtils.parseLyrics(content, sourceType = sourceType).takeIf { it.isValid() }
  }

  /**
   * Finds a lyrics sidecar next to the audio file: `<name>.ttml` (word-synced, the format
   * other music players download), `.dfxp`/`.xml` TTML, or `<name>.lrc`, including
   * language-suffixed variants (`<name>.en.ttml`). When several sidecars exist the one
   * with the best timing grade wins, so a word-timed TTML beats a line-only LRC (#1129).
   */
  private fun findLocalLyricsFile(mediaPath: String): Lyrics? {
    return try {
      val cleanPath = mediaPath.removePrefix("file://")
      val audioFile = File(cleanPath)
      if (!audioFile.exists()) return null

      val parentDir = audioFile.parentFile ?: return null
      val nameWithoutExt = audioFile.nameWithoutExtension

      val candidates =
        parentDir
          .listFiles()
          .orEmpty()
          .filter { file ->
            file.isFile &&
              file.canRead() &&
              file.length() in 1..MAX_LOCAL_LYRICS_BYTES &&
              file.extension.lowercase() in LOCAL_LYRICS_EXTENSION_PRIORITY &&
              file.nameWithoutExtension.matchesLyricsBase(nameWithoutExt)
          }
          .sortedWith(
            compareBy<File>(
              { !it.nameWithoutExtension.equals(nameWithoutExt, ignoreCase = true) },
              { LOCAL_LYRICS_EXTENSION_PRIORITY.indexOf(it.extension.lowercase()) },
              { it.name.lowercase() },
            )
          )
      if (candidates.isEmpty()) return null

      var best: Lyrics? = null
      var bestFile: File? = null
      for (file in candidates) {
        val content = file.readText()
        if (content.isBlank()) continue
        // A .ttml/.dfxp/.xml sidecar only counts as lyrics when it really holds TTML;
        // anything else in those containers is some other program's data file.
        if (file.extension.lowercase() != "lrc" && !TtmlLyrics.looksLike(content)) continue
        val parsed = parseLyricsText(content, LyricsSourceType.LOCAL) ?: continue
        if (best == null || parsed.timing() > best.timing()) {
          best = parsed
          bestFile = file
          // Candidates are priority-ordered; the first word-timed hit is the best available.
          if (parsed.timing() == LyricsTiming.WORD) break
        }
      }
      if (best != null) {
        Log.d(TAG, "Local lyrics sidecar ${bestFile?.name} for: $mediaPath")
      }
      best
    } catch (e: Exception) {
      Log.d(TAG, "Error checking local lyrics file: ${e.message}")
      null
    }
  }

  /**
   * Whether a sidecar's base name belongs to this media file: the exact base name, a
   * single-token language suffix (`Song.en`, `Song.en-US`), or a space-separated label
   * (`Song English`). A dotted suffix with more dots is not claimed, so `my.song.ttml`
   * is never taken for the lyrics of `my.mp3`.
   */
  private fun String.matchesLyricsBase(base: String): Boolean {
    if (equals(base, ignoreCase = true)) return true
    if (!startsWith(base, ignoreCase = true)) return false
    val suffix = substring(base.length)
    return when (suffix.firstOrNull()) {
      '.' -> suffix.substring(1).none { it == '.' }
      ' ' -> suffix.length > 1
      else -> false
    }
  }

  /** Sidecar extensions in preference order; TTML first because it carries word timings. */
  private val LOCAL_LYRICS_EXTENSION_PRIORITY = listOf("ttml", "dfxp", "xml", "lrc")

  private const val MAX_LOCAL_LYRICS_BYTES = 5L * 1024 * 1024
}
