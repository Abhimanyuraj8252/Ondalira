/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.TtmlLyrics
import io.github.abhimanyuraj8252.ondalira.data.lyrics.providers.lyricsFromSynced
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.Lyrics
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsSourceType
import io.github.abhimanyuraj8252.ondalira.domain.lyrics.LyricsTiming
import io.github.abhimanyuraj8252.ondalira.ui.player.PlaybackSession
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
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

  /** Decoded local file path for [mediaPath], or null for content/other URIs. */
  internal fun localFilePath(mediaPath: String): String? {
    val uri = Uri.parse(mediaPath)
    return when (uri.scheme?.lowercase()) {
      null, "" -> mediaPath
      // Uri.path percent-decodes: stripping "file://" by hand left %20 in
      // the path, the file "did not exist", and SYLT was never read.
      "file" -> uri.path
      else -> null
    }
  }

  private fun findLyricsTextsDirectlyFromMedia(
    context: Context,
    mediaPath: String,
  ): List<String> {
    return runCatching {
      val cleanPath = localFilePath(mediaPath)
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
    val buffered =
      if (inputStream is java.io.BufferedInputStream) {
        inputStream
      } else {
        java.io.BufferedInputStream(inputStream, 64 * 1024)
      }
    buffered.mark(16)
    val magic = ByteArray(12)
    val read = buffered.read(magic)
    buffered.reset()
    if (read < 4) return emptyList()
    return when {
      magic[0] == 'I'.code.toByte() &&
        magic[1] == 'D'.code.toByte() &&
        magic[2] == '3'.code.toByte() -> {
        // Some FLAC/M4A files carry an ID3 tag in front of the container;
        // the container's own lyrics must not be hidden behind it.
        val id3Texts = extractLyricsTextsFromId3Stream(buffered)
        buffered.mark(16)
        val next = ByteArray(8)
        val nextRead = buffered.read(next)
        buffered.reset()
        val containerTexts =
          when {
            nextRead >= 4 &&
              next[0] == 'f'.code.toByte() &&
              next[1] == 'L'.code.toByte() &&
              next[2] == 'a'.code.toByte() &&
              next[3] == 'C'.code.toByte() -> extractLyricsTextsFromFlac(buffered)
            nextRead >= 8 &&
              next[4] == 'f'.code.toByte() &&
              next[5] == 't'.code.toByte() &&
              next[6] == 'y'.code.toByte() &&
              next[7] == 'p'.code.toByte() -> extractLyricsTextsFromMp4(buffered)
            else -> emptyList()
          }
        id3Texts + containerTexts
      }
      magic[0] == 'f'.code.toByte() &&
        magic[1] == 'L'.code.toByte() &&
        magic[2] == 'a'.code.toByte() &&
        magic[3] == 'C'.code.toByte() -> extractLyricsTextsFromFlac(buffered)
      // MP4/M4A: box size (4 bytes) then "ftyp".
      read >= 8 &&
        magic[4] == 'f'.code.toByte() &&
        magic[5] == 't'.code.toByte() &&
        magic[6] == 'y'.code.toByte() &&
        magic[7] == 'p'.code.toByte() -> extractLyricsTextsFromMp4(buffered)
      else -> emptyList()
    }
  }

  private fun extractLyricsTextsFromId3Stream(inputStream: java.io.InputStream): List<String> {
    val header = ByteArray(10)
    if (inputStream.read(header) < 10) return emptyList()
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

  private val VORBIS_LYRICS_KEYS =
    setOf(
      "LYRICS",
      "SYNCEDLYRICS",
      "SYNCED LYRICS",
      "UNSYNCEDLYRICS",
      "UNSYNCED LYRICS",
      "LYRICS_SYNCED",
    )

  /** Lyrics values from a Vorbis comment block body (FLAC metadata block 4). */
  internal fun lyricsTextsFromVorbisComment(data: ByteArray): List<String> {
    fun u32le(offset: Int): Long =
      (data[offset].toLong() and 0xFF) or
        ((data[offset + 1].toLong() and 0xFF) shl 8) or
        ((data[offset + 2].toLong() and 0xFF) shl 16) or
        ((data[offset + 3].toLong() and 0xFF) shl 24)
    var pos = 0
    if (pos + 4 > data.size) return emptyList()
    val vendorLength = u32le(pos)
    pos += 4
    if (vendorLength < 0 || pos + vendorLength + 4 > data.size) return emptyList()
    pos += vendorLength.toInt()
    val count = u32le(pos)
    pos += 4
    if (count < 0 || count > 10_000) return emptyList()
    val texts = mutableListOf<String>()
    repeat(count.toInt()) {
      if (pos + 4 > data.size) return texts
      val length = u32le(pos)
      pos += 4
      if (length < 0 || pos + length > data.size) return texts
      val entry = String(data, pos, length.toInt(), Charsets.UTF_8)
      pos += length.toInt()
      val equals = entry.indexOf('=')
      if (equals > 0 && entry.substring(0, equals).uppercase() in VORBIS_LYRICS_KEYS) {
        entry.substring(equals + 1).takeIf { it.isNotBlank() }?.let { texts += it }
      }
    }
    return texts
  }

  /** FLAC: walk metadata blocks to the Vorbis comment (type 4). */
  internal fun extractLyricsTextsFromFlac(inputStream: java.io.InputStream): List<String> {
    val magic = ByteArray(4)
    if (inputStream.read(magic) < 4) return emptyList()
    while (true) {
      val blockHeader = ByteArray(4)
      if (readFully(inputStream, blockHeader) < 4) return emptyList()
      val isLast = (blockHeader[0].toInt() and 0x80) != 0
      val blockType = blockHeader[0].toInt() and 0x7F
      val blockLength =
        ((blockHeader[1].toInt() and 0xFF) shl 16) or
          ((blockHeader[2].toInt() and 0xFF) shl 8) or
          (blockHeader[3].toInt() and 0xFF)
      if (blockType == 4) {
        if (blockLength <= 0 || blockLength > 10 * 1024 * 1024) return emptyList()
        val block = ByteArray(blockLength)
        if (readFully(inputStream, block) < blockLength) return emptyList()
        return lyricsTextsFromVorbisComment(block)
      }
      if (!skipFully(inputStream, blockLength.toLong())) return emptyList()
      if (isLast) return emptyList()
    }
  }

  /**
   * MP4/M4A: walk boxes to moov/udta/meta/ilst and read the \u00A9lyr item
   * (plus ---- freeform items named for lyrics). Box payloads that are not
   * containers are skipped, never loaded, so a leading mdat costs a seek.
   */
  internal fun extractLyricsTextsFromMp4(inputStream: java.io.InputStream): List<String> {
    val texts = mutableListOf<String>()
    walkMp4Boxes(inputStream, Long.MAX_VALUE, depth = 0, texts = texts, inIlst = false)
    return texts
  }

  private fun walkMp4Boxes(
    inputStream: java.io.InputStream,
    parentRemaining: Long,
    depth: Int,
    texts: MutableList<String>,
    inIlst: Boolean,
  ) {
    if (depth > 8) {
      skipFully(inputStream, parentRemaining)
      return
    }
    var remaining = parentRemaining
    var boxes = 0
    while (remaining > 8 && boxes++ < 512) {
      val header = ByteArray(8)
      if (readFully(inputStream, header) < 8) return
      remaining -= 8
      val size32 =
        ((header[0].toLong() and 0xFF) shl 24) or
          ((header[1].toLong() and 0xFF) shl 16) or
          ((header[2].toLong() and 0xFF) shl 8) or
          (header[3].toLong() and 0xFF)
      val type = String(header, 4, 4, Charsets.ISO_8859_1)
      var payloadSize =
        when (size32) {
          1L -> {
            val large = ByteArray(8)
            if (readFully(inputStream, large) < 8) return
            remaining -= 8
            var value = 0L
            for (byte in large) value = (value shl 8) or (byte.toLong() and 0xFF)
            value - 16
          }
          0L -> remaining
          else -> size32 - 8
        }
      if (payloadSize < 0) return
      if (remaining != Long.MAX_VALUE) payloadSize = minOf(payloadSize, remaining)
      remaining -= payloadSize

      when {
        type in MP4_CONTAINER_BOXES ->
          walkMp4Boxes(inputStream, payloadSize, depth + 1, texts, inIlst = type == "ilst")
        type == "meta" -> {
          // meta carries 4 bytes of version/flags before its child boxes.
          if (payloadSize < 4 || !skipFully(inputStream, 4)) return
          walkMp4Boxes(inputStream, payloadSize - 4, depth + 1, texts, inIlst = false)
        }
        inIlst && (type == "\u00A9lyr" || type == "----") -> {
          if (payloadSize > 10 * 1024 * 1024) {
            if (!skipFully(inputStream, payloadSize)) return
          } else {
            val item = ByteArray(payloadSize.toInt())
            if (readFully(inputStream, item) < item.size) return
            lyricsTextFromIlstItem(type, item)?.let { texts += it }
          }
        }
        else -> if (!skipFully(inputStream, payloadSize)) return
      }
      if (texts.isNotEmpty() && depth == 0 && type == "moov") return
    }
    if (remaining in 1 until Long.MAX_VALUE) skipFully(inputStream, remaining)
  }

  private val MP4_CONTAINER_BOXES = setOf("moov", "udta", "trak", "mdia", "ilst")

  /** The text of one ilst item: its `data` atom, UTF-8 (type indicator 1). */
  private fun lyricsTextFromIlstItem(itemType: String, item: ByteArray): String? {
    var pos = 0
    var freeformName: String? = null
    var dataText: String? = null
    while (pos + 8 <= item.size) {
      val size =
        ((item[pos].toLong() and 0xFF) shl 24) or
          ((item[pos + 1].toLong() and 0xFF) shl 16) or
          ((item[pos + 2].toLong() and 0xFF) shl 8) or
          (item[pos + 3].toLong() and 0xFF)
      if (size < 8 || pos + size > item.size) break
      val type = String(item, pos + 4, 4, Charsets.ISO_8859_1)
      val payloadStart = pos + 8
      val payloadEnd = (pos + size).toInt()
      when (type) {
        "data" -> {
          // type indicator (4) + locale (4), then the text itself.
          if (payloadEnd - payloadStart > 8) {
            dataText =
              String(item, payloadStart + 8, payloadEnd - payloadStart - 8, Charsets.UTF_8)
                .trim { it.code == 0 }
                .trim()
          }
        }
        "name" -> {
          // version/flags (4), then the freeform name.
          if (payloadEnd - payloadStart > 4) {
            freeformName =
              String(item, payloadStart + 4, payloadEnd - payloadStart - 4, Charsets.UTF_8)
                .trim { it.code == 0 }
                .trim()
          }
        }
      }
      pos += size.toInt()
    }
    val text = dataText?.takeIf { it.isNotBlank() } ?: return null
    if (itemType == "----") {
      val name = freeformName?.uppercase() ?: return null
      if ("LYRIC" !in name) return null
    }
    return text
  }

  private fun readFully(inputStream: java.io.InputStream, buffer: ByteArray): Int {
    var read = 0
    while (read < buffer.size) {
      val count = inputStream.read(buffer, read, buffer.size - read)
      if (count == -1) break
      read += count
    }
    return read
  }

  private fun skipFully(inputStream: java.io.InputStream, bytes: Long): Boolean {
    var remaining = bytes
    val scratch = ByteArray(8192)
    while (remaining > 0) {
      val skipped = inputStream.skip(remaining)
      if (skipped > 0) {
        remaining -= skipped
      } else {
        val count = inputStream.read(scratch, 0, minOf(scratch.size.toLong(), remaining).toInt())
        if (count == -1) return false
        remaining -= count
      }
    }
    return true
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
    // Unsynchronisation (FF 00 standing for FF) is how many taggers write
    // SYLT/USLT; skipping such tags lost the only synced source. v2.3 applies
    // it to the whole tag (frame sizes count the decoded bytes), v2.4 to
    // each frame (the stored size counts the encoded bytes), so decode at
    // the matching level below.
    val globalUnsync = (tagFlags and 0x80) != 0
    val data =
      if (globalUnsync && majorVersion != 4) deUnsynchronise(tagData) else tagData
    val tagSize = data.size
    val texts = mutableListOf<String>()
    var offset = 0
    if ((tagFlags and 0x40) != 0) {
      if (majorVersion == 4 && offset + 4 <= tagSize) {
        val extSize =
          ((data[offset].toInt() and 0x7F) shl 21) or
            ((data[offset + 1].toInt() and 0x7F) shl 14) or
            ((data[offset + 2].toInt() and 0x7F) shl 7) or
            (data[offset + 3].toInt() and 0x7F)
        offset += extSize
      } else if (majorVersion == 3 && offset + 4 <= tagSize) {
        val extSize =
          ((data[offset].toInt() and 0xFF) shl 24) or
            ((data[offset + 1].toInt() and 0xFF) shl 16) or
            ((data[offset + 2].toInt() and 0xFF) shl 8) or
            (data[offset + 3].toInt() and 0xFF)
        offset += extSize + 4
      }
    }

    val headerLen = if (majorVersion == 2) 6 else 10
    while (offset + headerLen <= tagSize) {
      val frameId = String(data, offset, if (majorVersion == 2) 3 else 4, Charsets.ISO_8859_1)
      if (frameId.all { it.code == 0 }) break
      val frameSize =
        when (majorVersion) {
          2 ->
            ((data[offset + 3].toInt() and 0xFF) shl 16) or
              ((data[offset + 4].toInt() and 0xFF) shl 8) or
              (data[offset + 5].toInt() and 0xFF)
          4 ->
            ((data[offset + 4].toInt() and 0x7F) shl 21) or
              ((data[offset + 5].toInt() and 0x7F) shl 14) or
              ((data[offset + 6].toInt() and 0x7F) shl 7) or
              (data[offset + 7].toInt() and 0x7F)
          else ->
            ((data[offset + 4].toInt() and 0xFF) shl 24) or
              ((data[offset + 5].toInt() and 0xFF) shl 16) or
              ((data[offset + 6].toInt() and 0xFF) shl 8) or
              (data[offset + 7].toInt() and 0xFF)
        }
      val frameStart = offset + headerLen
      val frameEnd = frameStart + frameSize
      if (frameSize <= 0 || frameEnd > tagSize) break
      // Skip compressed/encrypted frames instead of misparsing them.
      val frameFlags =
        if (majorVersion == 2) {
          0
        } else {
          ((data[offset + 8].toInt() and 0xFF) shl 8) or (data[offset + 9].toInt() and 0xFF)
        }
      val unreadable =
        when (majorVersion) {
          3 -> (frameFlags and 0x00C0) != 0
          4 -> (frameFlags and 0x000C) != 0
          else -> false
        }
      if (!unreadable) {
        // v2.4 unsynchronisation is per frame (flag 0x0002, or the tag-wide
        // flag meaning every frame); decode just this frame's bytes.
        val frameUnsync =
          majorVersion == 4 && (globalUnsync || (frameFlags and 0x0002) != 0)
        val frameData =
          if (frameUnsync) deUnsynchronise(data.copyOfRange(frameStart, frameEnd)) else data
        val bodyStart = if (frameUnsync) 0 else frameStart
        val bodyEnd = if (frameUnsync) frameData.size else frameEnd
        when (frameId) {
          "USLT", "ULT" ->
            readUsltText(frameData, bodyStart, bodyEnd)
              ?.takeIf { it.isNotBlank() }
              ?.let { texts += it }
          "SYLT", "SLT" ->
            readSyltAsLrc(frameData, bodyStart, bodyEnd)
              ?.takeIf { it.isNotBlank() }
              ?.let { texts += it }
        }
      }
      offset = frameEnd
    }
    return texts
  }

  /** ID3 unsynchronisation decode: every FF 00 pair stands for a single FF. */
  internal fun deUnsynchronise(data: ByteArray): ByteArray {
    if (data.none { it == 0xFF.toByte() }) return data
    val out = java.io.ByteArrayOutputStream(data.size)
    var i = 0
    while (i < data.size) {
      out.write(data[i].toInt())
      if (data[i] == 0xFF.toByte() && i + 1 < data.size && data[i + 1] == 0.toByte()) {
        i++
      }
      i++
    }
    return out.toByteArray()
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
      val cleanPath = localFilePath(mediaPath) ?: return null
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
  private val LOCAL_LYRICS_EXTENSION_PRIORITY = listOf("ttml", "dfxp", "xml", "elrc", "lrc")

  private const val MAX_LOCAL_LYRICS_BYTES = 5L * 1024 * 1024
}
