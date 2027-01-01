/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package io.github.abhimanyuraj8252.ondalira.utils.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import io.github.abhimanyuraj8252.ondalira.utils.logging.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Vocal-band onset envelope of a local audio file, for [LyricsAligner].
 *
 * The file is decoded once with the platform codec (hardware where present),
 * downmixed, pushed through a cheap 300 Hz–3.4 kHz band-pass (where a singing
 * voice carries most energy and bass/drums carry least), and reduced to one
 * onset-strength value per [FRAME_MS]: how much the band energy rose against
 * the previous frames. A whole song becomes a few thousand floats; decoding
 * is the only real cost and it is capped by duration and wall time, after
 * which the aligner simply falls back to proportional timing. Nothing here
 * is a speech model and nothing leaves the device.
 */
internal object LyricsAudioEnvelope {
  private const val TAG = "LyricsAudioEnvelope"
  const val FRAME_MS = 50L
  private const val MAX_DURATION_MS = 12L * 60L * 1000L
  private const val MAX_WALL_MS = 15_000L
  private const val CODEC_TIMEOUT_US = 10_000L

  class Envelope(
    val novelty: FloatArray,
    val frameMs: Long,
    val durationMs: Long,
  )

  /** Null when the file cannot be decoded quickly enough to be worth it. */
  suspend fun read(context: Context, mediaPath: String): Envelope? =
    withContext(Dispatchers.IO) {
      try {
        decode(context, mediaPath)
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        Log.d(TAG, "Envelope decode failed: ${failure.message}")
        null
      }
    }

  private suspend fun decode(context: Context, mediaPath: String): Envelope? {
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      val uri = Uri.parse(mediaPath)
      when (uri.scheme?.lowercase()) {
        null, "" -> extractor.setDataSource(mediaPath)
        "file" -> extractor.setDataSource(uri.path ?: return null)
        "content", "android.resource" -> extractor.setDataSource(context, uri, null)
        else -> return null
      }
      var trackIndex = -1
      var trackFormat: MediaFormat? = null
      for (i in 0 until extractor.trackCount) {
        val format = extractor.getTrackFormat(i)
        if (format.getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true) {
          trackIndex = i
          trackFormat = format
          break
        }
      }
      val format = trackFormat ?: return null
      val durationMs =
        if (format.containsKey(MediaFormat.KEY_DURATION)) {
          format.getLong(MediaFormat.KEY_DURATION) / 1000L
        } else {
          0L
        }
      if (durationMs > MAX_DURATION_MS) return null
      extractor.selectTrack(trackIndex)

      val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(format, null, null, 0)
      codec.start()

      val bandPass = BandPass(sampleRate = 44_100)
      var sampleRate = 44_100
      var channels = 1
      var floatPcm = false
      var frameSamples = sampleRate * FRAME_MS.toInt() / 1000
      var frameEnergy = 0.0
      var frameCount = 0
      val energies = ArrayList<Float>(8192)
      val deadline = System.currentTimeMillis() + MAX_WALL_MS
      var inputDone = false
      var outputDone = false
      val info = MediaCodec.BufferInfo()

      while (!outputDone) {
        currentCoroutineContext().ensureActive()
        if (System.currentTimeMillis() > deadline) return null
        if (!inputDone) {
          val inputIndex = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
          if (inputIndex >= 0) {
            val buffer = codec.getInputBuffer(inputIndex) ?: return null
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
              codec.queueInputBuffer(
                inputIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM,
              )
              inputDone = true
            } else {
              codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
        }
        when (val outputIndex = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)) {
          MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val outFormat = codec.outputFormat
            sampleRate = outFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            channels =
              if (outFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                outFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1)
              } else {
                1
              }
            floatPcm =
              outFormat.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                outFormat.getInteger(MediaFormat.KEY_PCM_ENCODING) ==
                  AudioFormat.ENCODING_PCM_FLOAT
            frameSamples = max(1, sampleRate * FRAME_MS.toInt() / 1000)
            bandPass.reset(sampleRate)
          }
          else -> {
            if (outputIndex >= 0) {
              val buffer = codec.getOutputBuffer(outputIndex)
              if (buffer != null && info.size > 0) {
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                buffer.order(ByteOrder.nativeOrder())
                val bytesPerSample = if (floatPcm) 4 else 2
                val frames = info.size / (bytesPerSample * channels)
                for (frame in 0 until frames) {
                  var mono = 0.0
                  for (channel in 0 until channels) {
                    mono +=
                      if (floatPcm) {
                        buffer.float.toDouble()
                      } else {
                        buffer.short.toDouble() / Short.MAX_VALUE
                      }
                  }
                  val filtered = bandPass.process(mono / channels)
                  frameEnergy += filtered * filtered
                  if (++frameCount >= frameSamples) {
                    energies += sqrt(frameEnergy / frameCount).toFloat()
                    frameEnergy = 0.0
                    frameCount = 0
                  }
                }
              }
              codec.releaseOutputBuffer(outputIndex, false)
              if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                outputDone = true
              }
            }
          }
        }
      }
      if (frameCount > 0) energies += sqrt(frameEnergy / frameCount).toFloat()
      if (energies.size < 8) return null

      // Onset strength: rise over the quietest of the last few frames, so a
      // voice entering after a dip counts more than steady loud backing.
      val novelty = FloatArray(energies.size)
      for (i in energies.indices) {
        var floor = energies[i]
        for (back in 1..3) {
          if (i - back >= 0) floor = minOf(floor, energies[i - back])
        }
        novelty[i] = max(0f, energies[i] - floor)
      }
      val decodedDurationMs = energies.size * FRAME_MS
      return Envelope(
        novelty = novelty,
        frameMs = FRAME_MS,
        durationMs = if (durationMs > 0) durationMs else decodedDurationMs,
      )
    } finally {
      try { codec?.stop() } catch (_: Exception) { }
      try { codec?.release() } catch (_: Exception) { }
      try { extractor.release() } catch (_: Exception) { }
    }
  }

  /** Two RBJ biquads: 300 Hz high-pass into 3.4 kHz low-pass. */
  private class BandPass(sampleRate: Int) {
    private var hp: Biquad = Biquad.highPass(sampleRate, 300.0)
    private var lp: Biquad = Biquad.lowPass(sampleRate, 3_400.0)

    fun reset(sampleRate: Int) {
      hp = Biquad.highPass(sampleRate, 300.0)
      lp = Biquad.lowPass(sampleRate, 3_400.0)
    }

    fun process(sample: Double): Double = lp.process(hp.process(sample))
  }

  private class Biquad(
    private val b0: Double,
    private val b1: Double,
    private val b2: Double,
    private val a1: Double,
    private val a2: Double,
  ) {
    private var x1 = 0.0
    private var x2 = 0.0
    private var y1 = 0.0
    private var y2 = 0.0

    fun process(x: Double): Double {
      val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
      x2 = x1
      x1 = x
      y2 = y1
      y1 = y
      return y
    }

    companion object {
      private const val Q = 0.7071

      fun lowPass(sampleRate: Int, cutoffHz: Double): Biquad {
        val w = 2.0 * PI * cutoffHz / sampleRate
        val alpha = sin(w) / (2.0 * Q)
        val cosW = cos(w)
        val a0 = 1.0 + alpha
        return Biquad(
          b0 = (1.0 - cosW) / 2.0 / a0,
          b1 = (1.0 - cosW) / a0,
          b2 = (1.0 - cosW) / 2.0 / a0,
          a1 = -2.0 * cosW / a0,
          a2 = (1.0 - alpha) / a0,
        )
      }

      fun highPass(sampleRate: Int, cutoffHz: Double): Biquad {
        val w = 2.0 * PI * cutoffHz / sampleRate
        val alpha = sin(w) / (2.0 * Q)
        val cosW = cos(w)
        val a0 = 1.0 + alpha
        return Biquad(
          b0 = (1.0 + cosW) / 2.0 / a0,
          b1 = -(1.0 + cosW) / a0,
          b2 = (1.0 + cosW) / 2.0 / a0,
          a1 = -2.0 * cosW / a0,
          a2 = (1.0 - alpha) / a0,
        )
      }
    }
  }
}
