/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.domain.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

@UnstableApi
internal object YtdlpMediaMerger {
  private val MP4_COMPATIBLE_VIDEO = setOf("video/avc", "video/hevc", "video/mp4v-es", "video/av01")
  private val MP4_COMPATIBLE_AUDIO = setOf("audio/mp4a-latm", "audio/mp4", "audio/ac3", "audio/eac3")

  fun isStreamCopyCompatible(videoMime: String?, audioMime: String?): Boolean =
    videoMime?.lowercase() in MP4_COMPATIBLE_VIDEO && audioMime?.lowercase() in MP4_COMPATIBLE_AUDIO

  suspend fun merge(
    context: Context,
    candidates: List<File>,
    outputFile: File,
  ): File {
    val inputs = withContext(Dispatchers.IO) { findInputs(candidates) }
    val stagingFile = File(outputFile.parentFile, "${outputFile.name}.merging")

    // Prefer lossless stream-copy muxing (no transcoding) whenever source codecs are MP4-compatible (T-15).
    val streamCopied =
      withContext(Dispatchers.IO) {
        if (isStreamCopyCompatible(inputs.videoMime, inputs.audioMime)) {
          runCatching { streamCopyMux(inputs.video, inputs.audio, stagingFile) }
            .onSuccess { publish(stagingFile, outputFile) }
            .onFailure { stagingFile.delete() }
            .isSuccess
        } else {
          false
        }
      }
    if (streamCopied) return outputFile

    return withContext(Dispatchers.Main.immediate) {
      suspendCancellableCoroutine { continuation ->
        stagingFile.delete()
        val videoItem =
          EditedMediaItem
            .Builder(MediaItem.fromUri(Uri.fromFile(inputs.video)))
            .setRemoveAudio(true)
            .build()
        val audioItem =
          EditedMediaItem
            .Builder(MediaItem.fromUri(Uri.fromFile(inputs.audio)))
            .setRemoveVideo(true)
            .build()
        val composition =
          Composition
            .Builder(
              EditedMediaItemSequence.withVideoFrom(listOf(videoItem)),
              EditedMediaItemSequence.withAudioFrom(listOf(audioItem)),
            ).build()

        lateinit var transformer: Transformer
        transformer =
          Transformer
            .Builder(context.applicationContext)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .addListener(
              object : Transformer.Listener {
                override fun onCompleted(
                  composition: Composition,
                  exportResult: ExportResult,
                ) {
                  CoroutineScope(continuation.context).launch(Dispatchers.IO) {
                    runCatching { publish(stagingFile, outputFile) }
                      .onSuccess { published ->
                        if (continuation.isActive) continuation.resume(published)
                      }.onFailure { error ->
                        stagingFile.delete()
                        if (continuation.isActive) continuation.resumeWithException(error)
                      }
                  }
                }

                override fun onError(
                  composition: Composition,
                  exportResult: ExportResult,
                  exportException: ExportException,
                ) {
                  stagingFile.delete()
                  if (continuation.isActive) continuation.resumeWithException(exportException)
                }
              },
            ).build()

        continuation.invokeOnCancellation {
          Handler(Looper.getMainLooper()).post {
            transformer.cancel()
            stagingFile.delete()
          }
        }
        runCatching { transformer.start(composition, stagingFile.absolutePath) }
          .onFailure { error ->
            stagingFile.delete()
            if (continuation.isActive) continuation.resumeWithException(error)
          }
      }
    }
  }

  private fun findInputs(candidates: List<File>): MergeInputs {
    val inspected =
      candidates
        .asSequence()
        .filter { it.isFile && it.length() > 0L }
        .mapNotNull(::inspect)
        .toList()
    val video =
      inspected.firstOrNull { it.hasVideo && !it.hasAudio } ?: inspected.firstOrNull { it.hasVideo }
        ?: throw IllegalStateException("Downloaded video stream was not found")
    val audio =
      inspected.firstOrNull { it.file != video.file && it.hasAudio && !it.hasVideo }
        ?: inspected.firstOrNull { it.file != video.file && it.hasAudio }
        ?: throw IllegalStateException("Downloaded audio stream was not found")
    return MergeInputs(video.file, audio.file, video.videoMime, audio.audioMime)
  }

  private fun streamCopyMux(
    videoFile: File,
    audioFile: File,
    stagingFile: File,
  ) {
    stagingFile.delete()
    val videoExtractor = MediaExtractor()
    val audioExtractor = MediaExtractor()
    var muxer: MediaMuxer? = null
    try {
      videoExtractor.setDataSource(videoFile.absolutePath)
      audioExtractor.setDataSource(audioFile.absolutePath)
      val vTrack = (0 until videoExtractor.trackCount).firstOrNull {
        videoExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true
      } ?: error("No video track")
      val aTrack = (0 until audioExtractor.trackCount).firstOrNull {
        audioExtractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
      } ?: error("No audio track")
      videoExtractor.selectTrack(vTrack)
      audioExtractor.selectTrack(aTrack)
      val activeMuxer = MediaMuxer(stagingFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
      muxer = activeMuxer
      val muxVideo = activeMuxer.addTrack(videoExtractor.getTrackFormat(vTrack))
      val muxAudio = activeMuxer.addTrack(audioExtractor.getTrackFormat(aTrack))
      activeMuxer.start()
      val buffer = ByteBuffer.allocate(1024 * 1024)
      val info = MediaCodec.BufferInfo()
      fun copyTrack(extractor: MediaExtractor, outTrack: Int) {
        while (true) {
          val size = extractor.readSampleData(buffer, 0)
          if (size < 0) break
          info.offset = 0
          info.size = size
          info.presentationTimeUs = extractor.sampleTime.coerceAtLeast(0L)
          val sampleFlags = extractor.sampleFlags
          info.flags =
            (if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC) != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0) or
              (if ((sampleFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME) != 0) MediaCodec.BUFFER_FLAG_PARTIAL_FRAME else 0)
          activeMuxer.writeSampleData(outTrack, buffer, info)
          extractor.advance()
        }
      }
      copyTrack(videoExtractor, muxVideo)
      copyTrack(audioExtractor, muxAudio)
      activeMuxer.stop()
      activeMuxer.release()
      muxer = null
    } finally {
      val _ = runCatching { muxer?.release() }
      videoExtractor.release()
      audioExtractor.release()
    }
  }

  private fun inspect(file: File): InspectedFile? =
    runCatching {
      val extractor = MediaExtractor()
      try {
        extractor.setDataSource(file.absolutePath)
        var hasVideo = false
        var hasAudio = false
        var videoMime: String? = null
        var audioMime: String? = null
        repeat(extractor.trackCount) { index ->
          val mime = extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)
          when {
            mime?.startsWith("video/") == true -> {
              hasVideo = true
              if (videoMime == null) videoMime = mime
            }
            mime?.startsWith("audio/") == true -> {
              hasAudio = true
              if (audioMime == null) audioMime = mime
            }
          }
        }
        InspectedFile(file, hasVideo, hasAudio, videoMime, audioMime).takeIf { it.hasVideo || it.hasAudio }
      } finally {
        extractor.release()
      }
    }.getOrNull()

  private fun publish(
    stagingFile: File,
    outputFile: File,
  ): File {
    check(stagingFile.isFile && stagingFile.length() > 0L) { "Media merge produced no output" }
    outputFile.parentFile?.mkdirs()
    DownloadOutputReservations.publish(stagingFile, outputFile)
    check(outputFile.isFile && outputFile.length() > 0L) { "Could not finalize merged download" }
    return outputFile
  }

  private data class InspectedFile(
    val file: File,
    val hasVideo: Boolean,
    val hasAudio: Boolean,
    val videoMime: String?,
    val audioMime: String?,
  )

  private data class MergeInputs(
    val video: File,
    val audio: File,
    val videoMime: String?,
    val audioMime: String?,
  )
}
