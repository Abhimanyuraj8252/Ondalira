// SPDX-License-Identifier: AGPL-3.0-or-later
package io.github.abhimanyuraj8252.ondalira.domain.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.Locale

enum class SubtitleFormat(val label: String, val extension: String) {
  SRT("SubRip (.srt)", "srt"),
  VTT("WebVTT (.vtt)", "vtt"),
  LRC("Synced Lyrics (.lrc)", "lrc"),
  ASS("SubStation Alpha (.ass)", "ass"),
}

data class SubtitleCue(
  val startMs: Long,
  val endMs: Long,
  val text: String,
)

enum class CompressionPreset(
  val label: String,
  val videoBitrateKbps: Int,
  val audioBitrateKbps: Int,
  val description: String,
) {
  WHATSAPP("Compact 480p", 900, 96, "Smallest shareable MP4 (~7 MB/min)"),
  BALANCED("Balanced 720p", 2200, 128, "Crisp mobile playback (~17 MB/min)"),
  HIGH("High 1080p", 4800, 192, "Near-source quality (~37 MB/min)"),
  AUDIO_ONLY("Audio M4A", 0, 160, "Audio stream only (~1.2 MB/min)"),
}

object LocalMediaStudioEngine {

  fun estimateOutputBytes(durationMs: Long, preset: CompressionPreset): Long {
    if (durationMs <= 0L) return 0L
    val totalKbps = (preset.videoBitrateKbps + preset.audioBitrateKbps).coerceAtLeast(1)
    return (durationMs / 1000.0 * totalKbps * 1000.0 / 8.0).toLong()
  }

  fun formatTimestampSrt(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val h = safe / 3_600_000L
    val m = (safe % 3_600_000L) / 60_000L
    val s = (safe % 60_000L) / 1000L
    val millis = safe % 1000L
    return String.format(Locale.US, "%02d:%02d:%02d,%03d", h, m, s, millis)
  }

  fun formatTimestampVtt(ms: Long): String = formatTimestampSrt(ms).replace(',', '.')

  fun formatTimestampLrc(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val m = safe / 60_000L
    val s = (safe % 60_000L) / 1000L
    val cs = (safe % 1000L) / 10L
    return String.format(Locale.US, "%02d:%02d.%02d", m, s, cs)
  }

  fun formatTimestampAss(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val h = safe / 3_600_000L
    val m = (safe % 3_600_000L) / 60_000L
    val s = (safe % 60_000L) / 1000L
    val cs = (safe % 1000L) / 10L
    return String.format(Locale.US, "%d:%02d:%02d.%02d", h, m, s, cs)
  }

  fun parseTimestampMs(raw: String): Long? {
    val clean = raw.trim().replace(',', '.')
    val parts = clean.split(':')
    return try {
      when (parts.size) {
        3 -> {
          val h = parts[0].toLong()
          val m = parts[1].toLong()
          val secParts = parts[2].split('.')
          val s = secParts[0].toLong()
          val frac = secParts.getOrNull(1)?.padEnd(3, '0')?.take(3)?.toLong() ?: 0L
          h * 3_600_000L + m * 60_000L + s * 1000L + frac
        }
        2 -> {
          val m = parts[0].toLong()
          val secParts = parts[1].split('.')
          val s = secParts[0].toLong()
          val fracRaw = secParts.getOrNull(1).orEmpty()
          val frac =
            when (fracRaw.length) {
              0 -> 0L
              1 -> fracRaw.toLong() * 100L
              2 -> fracRaw.toLong() * 10L
              else -> fracRaw.take(3).toLong()
            }
          m * 60_000L + s * 1000L + frac
        }
        else -> null
      }
    } catch (_: NumberFormatException) {
      null
    }
  }

  fun parseCues(input: String, format: SubtitleFormat): List<SubtitleCue> {
    val normalized = input.replace("\r\n", "\n").replace('\r', '\n').trim()
    if (normalized.isEmpty()) return emptyList()
    return when (format) {
      SubtitleFormat.SRT, SubtitleFormat.VTT -> parseSrtOrVtt(normalized)
      SubtitleFormat.LRC -> parseLrc(normalized)
      SubtitleFormat.ASS -> parseAss(normalized)
    }
  }

  private fun parseSrtOrVtt(text: String): List<SubtitleCue> {
    val blocks = text.removePrefix("WEBVTT").trim().split(Regex("\n\\s*\n"))
    val cues = mutableListOf<SubtitleCue>()
    for (block in blocks) {
      val lines = block.lines().map { it.trim() }.filter { it.isNotEmpty() }
      val timeLineIdx = lines.indexOfFirst { "-->" in it }
      if (timeLineIdx < 0) continue
      val arrowParts = lines[timeLineIdx].split("-->")
      if (arrowParts.size < 2) continue
      val start = parseTimestampMs(arrowParts[0].trim().substringBefore(' ')) ?: continue
      val end = parseTimestampMs(arrowParts[1].trim().substringBefore(' ')) ?: continue
      val body = lines.drop(timeLineIdx + 1).joinToString("\n").trim()
      if (body.isNotEmpty() && end >= start) {
        cues.add(SubtitleCue(start, end, body))
      }
    }
    return cues
  }

  private fun parseLrc(text: String): List<SubtitleCue> {
    val regex = Regex("""\[(\d{1,3}:\d{2}(?:\.\d{1,3})?)\](.*)""")
    val raw = mutableListOf<Pair<Long, String>>()
    for (line in text.lines()) {
      val match = regex.matchEntire(line.trim()) ?: continue
      val ms = parseTimestampMs(match.groupValues[1]) ?: continue
      val lyric = match.groupValues[2].trim()
      if (lyric.isNotEmpty()) raw.add(ms to lyric)
    }
    return raw.mapIndexed { idx, (start, lyric) ->
      val nextStart = raw.getOrNull(idx + 1)?.first ?: (start + 3500L)
      SubtitleCue(start, maxOf(start + 500L, nextStart - 50L), lyric)
    }
  }

  private fun parseAss(text: String): List<SubtitleCue> {
    val cues = mutableListOf<SubtitleCue>()
    for (line in text.lines()) {
      val trimmed = line.trim()
      if (!trimmed.startsWith("Dialogue:", ignoreCase = true)) continue
      val payload = trimmed.substringAfter(":").trim()
      val cols = payload.split(",", limit = 10)
      if (cols.size < 10) continue
      val start = parseTimestampMs(cols[1]) ?: continue
      val end = parseTimestampMs(cols[2]) ?: continue
      val body = cols[9].replace("\\N", "\n").replace("\\n", "\n").replace(Regex("""\{[^}]*\}"""), "").trim()
      if (body.isNotEmpty() && end >= start) {
        cues.add(SubtitleCue(start, end, body))
      }
    }
    return cues
  }

  fun convertSubtitles(input: String, from: SubtitleFormat, to: SubtitleFormat): String {
    val cues = parseCues(input, from)
    if (cues.isEmpty()) return ""
    return when (to) {
      SubtitleFormat.SRT ->
        cues.mapIndexed { index, cue ->
          "${index + 1}\n${formatTimestampSrt(cue.startMs)} --> ${formatTimestampSrt(cue.endMs)}\n${cue.text}"
        }.joinToString("\n\n") + "\n"
      SubtitleFormat.VTT ->
        "WEBVTT\n\n" +
          cues.joinToString("\n\n") { cue ->
            "${formatTimestampVtt(cue.startMs)} --> ${formatTimestampVtt(cue.endMs)}\n${cue.text}"
          } + "\n"
      SubtitleFormat.LRC ->
        cues.joinToString("\n") { cue ->
          "[${formatTimestampLrc(cue.startMs)}]${cue.text.replace('\n', ' ')}"
        } + "\n"
      SubtitleFormat.ASS ->
        buildString {
          appendLine("[Script Info]")
          appendLine("ScriptType: v4.00+")
          appendLine("Title: Exported by Ondalira")
          appendLine()
          appendLine("[Events]")
          appendLine("Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text")
          cues.forEach { cue ->
            val safeBody = cue.text.replace("\n", "\\N")
            appendLine("Dialogue: 0,${formatTimestampAss(cue.startMs)},${formatTimestampAss(cue.endMs)},Default,,0,0,0,,$safeBody")
          }
        }
    }
  }

  /**
   * Losslessly trims or remuxes a media URI into MP4/M4A using Android's native MediaExtractor + MediaMuxer.
   * Source file is never modified; writes to a temp file first and moves atomically on completion.
   */
  fun trimOrRemux(
    context: Context,
    sourceUri: Uri,
    outputFile: File,
    startMs: Long,
    endMs: Long,
    audioOnly: Boolean,
  ): Result<File> =
    runCatching {
      val extractor = MediaExtractor()
      val tempFile = File(outputFile.parentFile ?: context.cacheDir, ".tmp_${outputFile.name}")
      var muxer: MediaMuxer? = null
      try {
        extractor.setDataSource(context, sourceUri, null)
        val trackMap = mutableMapOf<Int, Int>()
        muxer = MediaMuxer(tempFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        for (i in 0 until extractor.trackCount) {
          val format = extractor.getTrackFormat(i)
          val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
          val accept =
            if (audioOnly) {
              mime.startsWith("audio/")
            } else {
              mime.startsWith("video/") || mime.startsWith("audio/")
            }
          if (accept) {
            extractor.selectTrack(i)
            trackMap[i] = muxer.addTrack(format)
          }
        }
        check(trackMap.isNotEmpty()) { "No compatible MP4/M4A tracks found in source" }
        muxer.start()

        val startUs = startMs.coerceAtLeast(0L) * 1000L
        val endUs = if (endMs > startMs) endMs * 1000L else Long.MAX_VALUE
        if (startUs > 0L) {
          extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        }

        val buffer = ByteBuffer.allocate(1024 * 1024)
        val bufferInfo = MediaCodec.BufferInfo()
        while (true) {
          val sampleSize = extractor.readSampleData(buffer, 0)
          if (sampleSize < 0) break
          val sampleTime = extractor.sampleTime
          if (sampleTime > endUs) break
          val trackIndex = extractor.sampleTrackIndex
          val muxerTrack = trackMap[trackIndex]
          if (muxerTrack != null) {
            bufferInfo.offset = 0
            bufferInfo.size = sampleSize
            bufferInfo.presentationTimeUs = (sampleTime - startUs).coerceAtLeast(0L)
            val sampleFlags = extractor.sampleFlags
            bufferInfo.flags =
              (if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0) or
                (if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) MediaCodec.BUFFER_FLAG_PARTIAL_FRAME else 0)
            muxer.writeSampleData(muxerTrack, buffer, bufferInfo)
          }
          extractor.advance()
        }
        muxer.stop()
        muxer.release()
        muxer = null
        if (outputFile.exists()) outputFile.delete()
        check(tempFile.renameTo(outputFile)) { "Failed to publish output file" }
        outputFile
      } finally {
        try {
          muxer?.release()
        } catch (_: Exception) {
        }
        extractor.release()
        if (tempFile.exists()) tempFile.delete()
      }
    }

  /**
   * Generates a tiled contact sheet PNG with timestamp overlays using MediaMetadataRetriever.
   */
  fun generateContactSheet(
    context: Context,
    sourceUri: Uri,
    outputFile: File,
    columns: Int = 3,
    rows: Int = 3,
  ): Result<File> =
    runCatching {
      val retriever = MediaMetadataRetriever()
      try {
        retriever.setDataSource(context, sourceUri)
        val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        check(durationMs > 0L) { "Unable to read video duration" }
        val cellW = 360
        val cellH = 202
        val gap = 12
        val headerH = 56
        val totalW = columns * cellW + (columns + 1) * gap
        val totalH = headerH + rows * cellH + (rows + 1) * gap
        val sheet = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        canvas.drawColor(Color.rgb(18, 16, 20))

        val titlePaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 24f
            isFakeBoldText = true
          }
        val stampPaint =
          Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
          }
        val bgPaint =
          Paint().apply {
            color = Color.argb(170, 0, 0, 0)
          }

        canvas.drawText("Ondalira Contact Sheet · ${formatTimestampLrc(durationMs)}", gap.toFloat(), 36f, titlePaint)
        val count = columns * rows
        for (idx in 0 until count) {
          val r = idx / columns
          val c = idx % columns
          val x = gap + c * (cellW + gap)
          val y = headerH + gap + r * (cellH + gap)
          val sampleMs = ((idx + 1).toDouble() / (count + 1) * durationMs).toLong()
          val frame = retriever.getFrameAtTime(sampleMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
          if (frame != null) {
            val scaled = Bitmap.createScaledBitmap(frame, cellW, cellH, true)
            canvas.drawBitmap(scaled, x.toFloat(), y.toFloat(), null)
            if (scaled !== frame) scaled.recycle()
            frame.recycle()
          }
          val label = formatTimestampSrt(sampleMs).substringBefore(',')
          canvas.drawRect(x + 8f, y + cellH - 32f, x + 112f, y + cellH - 6f, bgPaint)
          canvas.drawText(label, x + 14f, y + cellH - 12f, stampPaint)
        }
        FileOutputStream(outputFile).use { out ->
          sheet.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        sheet.recycle()
        outputFile
      } finally {
        retriever.release()
      }
    }

  /**
   * Transcodes a media URI using Media3 Transformer targeting the selected [CompressionPreset]
   * bitrate and resolution cap (or audio-only M4A when [CompressionPreset.AUDIO_ONLY] is chosen).
   */
  @androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
  suspend fun compressMedia(
    context: Context,
    sourceUri: Uri,
    outputFile: File,
    preset: CompressionPreset,
  ): Result<File> =
    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Main.immediate) {
      runCatching {
        kotlinx.coroutines.suspendCancellableCoroutine<File> { continuation ->
          val tempFile = File(outputFile.parentFile ?: context.cacheDir, ".tmp_enc_${outputFile.name}")
          tempFile.delete()
          val builder =
            androidx.media3.transformer.EditedMediaItem.Builder(
              androidx.media3.common.MediaItem.fromUri(sourceUri),
            )
          if (preset == CompressionPreset.AUDIO_ONLY) {
            builder.setRemoveVideo(true)
          } else {
            val targetHeight =
              when (preset) {
                CompressionPreset.WHATSAPP -> 480
                CompressionPreset.BALANCED -> 720
                CompressionPreset.HIGH -> 1080
                CompressionPreset.AUDIO_ONLY -> 0
              }
            builder.setEffects(
              androidx.media3.transformer.Effects(
                emptyList(),
                listOf(androidx.media3.effect.Presentation.createForHeight(targetHeight)),
              ),
            )
          }
          val encoderFactory =
            androidx.media3.transformer.DefaultEncoderFactory.Builder(context.applicationContext)
              .setRequestedVideoEncoderSettings(
                androidx.media3.transformer.VideoEncoderSettings.Builder()
                  .setBitrate((preset.videoBitrateKbps.coerceAtLeast(100)) * 1000)
                  .build(),
              )
              .setRequestedAudioEncoderSettings(
                androidx.media3.transformer.AudioEncoderSettings.Builder()
                  .setBitrate((preset.audioBitrateKbps.coerceAtLeast(64)) * 1000)
                  .build(),
              )
              .build()
          lateinit var transformer: androidx.media3.transformer.Transformer
          transformer =
            androidx.media3.transformer.Transformer.Builder(context.applicationContext)
              .setEncoderFactory(encoderFactory)
              .apply {
                if (preset != CompressionPreset.AUDIO_ONLY) {
                  setVideoMimeType(androidx.media3.common.MimeTypes.VIDEO_H264)
                }
                setAudioMimeType(androidx.media3.common.MimeTypes.AUDIO_AAC)
              }
              .addListener(
                object : androidx.media3.transformer.Transformer.Listener {
                  override fun onCompleted(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: androidx.media3.transformer.ExportResult,
                  ) {
                    if (outputFile.exists()) outputFile.delete()
                    val ok = tempFile.renameTo(outputFile)
                    if (ok && continuation.isActive) {
                      continuation.resumeWith(Result.success(outputFile))
                    } else if (continuation.isActive) {
                      tempFile.delete()
                      continuation.resumeWith(Result.failure(IllegalStateException("Failed to publish encoded file")))
                    }
                  }

                  override fun onError(
                    composition: androidx.media3.transformer.Composition,
                    exportResult: androidx.media3.transformer.ExportResult,
                    exportException: androidx.media3.transformer.ExportException,
                  ) {
                    tempFile.delete()
                    if (continuation.isActive) continuation.resumeWith(Result.failure(exportException))
                  }
                },
              )
              .build()
          continuation.invokeOnCancellation {
            android.os.Handler(android.os.Looper.getMainLooper()).post {
              transformer.cancel()
              tempFile.delete()
            }
          }
          transformer.start(builder.build(), tempFile.absolutePath)
        }
      }
    }
}
