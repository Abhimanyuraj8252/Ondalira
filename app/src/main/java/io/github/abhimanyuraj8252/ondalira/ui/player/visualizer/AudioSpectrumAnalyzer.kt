/*
 * SPDX-License-Identifier: AGPL-3.0-or-later
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published
 * by the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */

package io.github.abhimanyuraj8252.ondalira.ui.player.visualizer

import android.media.audiofx.Visualizer
import kotlin.math.hypot
import kotlin.math.sqrt

/**
 * Audio spectrum analyzer for Ondalira using [android.media.audiofx.Visualizer], or [MpvPcmCapture]
 * where FongMi's mpv hands over the audio it decodes.
 *
 * Captures live time-domain PCM waveforms and frequency-domain FFT bytes from the output mix / session ID
 * to drive [AudioFeatures] for 60 FPS visualizer rendering. A [VocalTracker] follows sung or spoken
 * words in the same captures, so visualizers react to the voice as well as to the instruments.
 *
 * Callers must supply the shared [AudioFeatures] instance; the analyzer never owns a private one so
 * every renderer, seekbar and capture effect observes the same feature state.
 */
class AudioSpectrumAnalyzer(
  val features: AudioFeatures,
  private val context: android.content.Context? = null,
) {
  private var captureSource: AudioCaptureSource? = null
  private var closed = false
  private var lastBeatNanos = 0L
  private var sampleRate = 44100

  // Owned by the capture callback thread; a restart only requests a reset so the threads never share it.
  private val vocalTracker = VocalTracker()
  private var vocalSamples = FloatArray(0)

  @Volatile private var vocalResetPending = true

  private companion object {
    const val BEAT_DEBOUNCE_MS = 150L
    const val ENERGY_WAVEFORM_WEIGHT = 0.35f
    const val ENERGY_FFT_WEIGHT = 0.65f
  }

  @Synchronized
  fun start(audioSessionId: Int): Result<Unit> {
    if (closed) return Result.failure(IllegalStateException("The analyzer is closed"))
    stop(resetFeatures = false)
    return runCatching {
      features.markCaptureStarted()
      vocalResetPending = true
      analysisResetPending = true

      val source = if (MpvPcmCapture.isSupported) MpvPcmCapture() else VisualizerManager(audioSessionId, context)
      source.start(
        onWaveform = { waveBytes ->
          if (waveBytes.isNotEmpty()) {
            processWaveformData(waveBytes)
          }
        },
        onFFT = { fftBytes ->
          if (fftBytes.isNotEmpty()) {
            processFftData(fftBytes)
          }
        },
        // Sources report this value in milliHertz, as Android's Visualizer does, while band cutoffs use Hz.
        onSamplingRate = { rate -> sampleRate = (rate / 1000).coerceAtLeast(8_000) },
      )
      captureSource = source
    }
  }

  private val prevSpectrum = FloatArray(512)
  private var peakEnergyTracker = 0.25f
  private var rmsPeakTracker = 0.18f

  // Beat/onset detection state (capture thread only; reset via [analysisResetPending]).
  @Volatile private var analysisResetPending = true
  private var bassMean = 0.25f
  private var bassDeviation = 0.08f
  private var prevBassEnergy = 0f
  private var fluxMean = 0.01f
  private var beatEnvelope = 0f

  /**
   * Processes live time-domain waveform byte arrays.
   * Applies Hann windowing to RMS energy computation.
   * Energy is blended with FFT energy to avoid flickering from callback ordering.
   */
  fun processWaveformData(waveform: ByteArray) {
    if (waveform.isEmpty()) return
    val count = waveform.size.coerceAtMost(512)
    var sumSq = 0f
    val samples = FloatArray(count)
    val tau = (2.0 * Math.PI).toFloat()

    for (i in 0 until count) {
      val sample = ((waveform[i].toInt() and 0xFF) - 128) / 128f
      // Hann window to smooth boundary discontinuities
      val window = 0.5f * (1f - kotlin.math.cos(tau * i / (count - 1)))
      val windowedSample = sample * window
      samples[i] = sample
      sumSq += windowedSample * windowedSample
    }
    val rms = sqrt(sumSq / count)
    // Loudness against a SLOW peak (seconds): a quiet intro stays quiet and a drop
    // still lands hard, while a quietly mastered track adapts over a few seconds.
    // The old code divided by the FFT-magnitude tracker, a mismatched unit that
    // flattened dynamics further.
    rmsPeakTracker =
      if (rms > rmsPeakTracker) {
        rmsPeakTracker + (rms - rmsPeakTracker) * 0.10f
      } else {
        (rmsPeakTracker * 0.9985f).coerceAtLeast(0.05f)
      }
    val rmsBoosted = (rms / (rmsPeakTracker * 0.62f + 0.015f)).coerceIn(0f, 1f)
    features.loudness = features.loudness * 0.35f + rmsBoosted * 0.65f

    // Atomically swap the waveform array so renderers see a consistent snapshot
    features.waveform = samples

    trackVoice(waveform)

    // Blend waveform energy with FFT energy so they don't fight each other
    val currentFftEnergy = features.energy
    features.energy =
      if (currentFftEnergy > 0.01f) {
        (currentFftEnergy * ENERGY_FFT_WEIGHT + rmsBoosted * ENERGY_WAVEFORM_WEIGHT).coerceIn(0f, 1f)
      } else {
        rmsBoosted
      }
    features.active = true
    features.markCaptureReceived()
  }

  /** Follows the voice over the whole capture; the 512-sample display waveform is too short. */
  private fun trackVoice(waveform: ByteArray) {
    if (vocalResetPending) {
      vocalResetPending = false
      vocalTracker.reset()
    }
    if (vocalSamples.size != waveform.size) vocalSamples = FloatArray(waveform.size)
    for (i in waveform.indices) {
      vocalSamples[i] = ((waveform[i].toInt() and 0xFF) - 128) / 128f
    }
    vocalTracker.process(vocalSamples, vocalSamples.size, sampleRate, System.nanoTime())
    features.voice = vocalTracker.presence
    features.vocal = vocalTracker.level
    features.syllable = if (vocalTracker.syllable) 1f else 0f
    features.vocalTone = vocalTracker.tone
  }

  /**
   * Processes live FFT byte arrays.
   * Computes sub-bass, bass, low-mid, mid, high-mid, and treble bands with frequency-aware cutoffs,
   * 64 logarithmic spectrum bands, spectral flux for transient beat detection, and AGC.
   */
  fun processFftData(fft: ByteArray) {
    if (fft.size < 8) return
    if (analysisResetPending) {
      analysisResetPending = false
      prevSpectrum.fill(0f)
      peakEnergyTracker = 0.25f
      rmsPeakTracker = 0.18f
      bassMean = 0.25f
      bassDeviation = 0.08f
      prevBassEnergy = 0f
      fluxMean = 0.01f
      beatEnvelope = 0f
      lastBeatNanos = 0L
    }
    val captureSize = fft.size
    val halfSize = captureSize / 2
    val nyquist = sampleRate / 2f
    val binHz = nyquist / halfSize

    // Frequency-aware band cutoffs (Hz)
    val subBassCutoffBin = (60f / binHz).toInt().coerceIn(1, halfSize)
    val bassCutoffBin = (250f / binHz).toInt().coerceIn(subBassCutoffBin + 1, halfSize)
    val lowMidCutoffBin = (500f / binHz).toInt().coerceIn(bassCutoffBin + 1, halfSize)
    val midCutoffBin = (2000f / binHz).toInt().coerceIn(lowMidCutoffBin + 1, halfSize)
    val highMidCutoffBin = (6000f / binHz).toInt().coerceIn(midCutoffBin + 1, halfSize)

    var subBassSum = 0f
    var subBassCount = 0
    var bassSum = 0f
    var bassCount = 0
    var lowMidSum = 0f
    var lowMidCount = 0
    var midSum = 0f
    var midCount = 0
    var highMidSum = 0f
    var highMidCount = 0
    var trebleSum = 0f
    var trebleCount = 0

    var weightedFreqSum = 0f
    var magSum = 0f
    var spectralFlux = 0f
    var bassFlux = 0f

    val spectrumData = FloatArray(512)
    val logSpectrumData = FloatArray(64)
    val logBinCounts = IntArray(64)

    val minLogHz = 20f
    val maxLogHz = nyquist.coerceAtMost(20000f)
    val logRatio = kotlin.math.ln(maxLogHz / minLogHz)

    var k = 1
    while (k < halfSize && k < 512) {
      val realIndex = k * 2
      val imagIndex = realIndex + 1
      if (imagIndex >= captureSize) break

      val real = fft[realIndex].toInt().toFloat()
      val imaginary = fft[imagIndex].toInt().toFloat()
      val rawMag = hypot(real, imaginary) / 128f

      spectrumData[k] = rawMag

      // Spectral flux (positive difference from previous frame)
      val diff = rawMag - prevSpectrum[k]
      if (diff > 0f) {
        spectralFlux += diff
        // Kick/bass onsets live in the low bins; track them separately so a
        // bright hi-hat alone does not read as a beat.
        if (k < bassCutoffBin) bassFlux += diff
      }
      prevSpectrum[k] = rawMag

      val freqHz = k * binHz
      weightedFreqSum += freqHz * rawMag
      magSum += rawMag

      // Frequency band accumulation
      when {
        k < subBassCutoffBin -> {
          subBassSum += rawMag
          subBassCount++
        }
        k < bassCutoffBin -> {
          bassSum += rawMag
          bassCount++
        }
        k < lowMidCutoffBin -> {
          lowMidSum += rawMag
          lowMidCount++
        }
        k < midCutoffBin -> {
          midSum += rawMag
          midCount++
        }
        k < highMidCutoffBin -> {
          highMidSum += rawMag
          highMidCount++
        }
        else -> {
          trebleSum += rawMag
          trebleCount++
        }
      }

      // Logarithmic band mapping
      if (freqHz in minLogHz..maxLogHz) {
        val logIndex = ((kotlin.math.ln(freqHz / minLogHz) / logRatio) * 63.99f).toInt().coerceIn(0, 63)
        logSpectrumData[logIndex] += rawMag
        logBinCounts[logIndex]++
      }

      k++
    }

    // Averaging and AGC normalization for 64 logarithmic spectrum bands
    var frameMaxMag = 0.01f
    for (i in 0 until 64) {
      if (logBinCounts[i] > 0) {
        logSpectrumData[i] /= logBinCounts[i]
      }
      if (logSpectrumData[i] > frameMaxMag) {
        frameMaxMag = logSpectrumData[i]
      }
    }

    // Slow AGC (attack ~0.5 s, release ~30 s): adapts between tracks, never
    // within a phrase, so quiet parts stay quiet and drops stay loud. The old
    // fast tracker re-normalised every loud moment back to full scale.
    peakEnergyTracker =
      if (frameMaxMag > peakEnergyTracker) {
        peakEnergyTracker + (frameMaxMag - peakEnergyTracker) * 0.10f
      } else {
        (peakEnergyTracker * 0.9985f).coerceAtLeast(0.10f)
      }
    val agcScale = (1.0f / peakEnergyTracker).coerceAtMost(7f)

    for (i in 0 until 64) {
      logSpectrumData[i] = (logSpectrumData[i] * agcScale).coerceIn(0f, 1f)
    }
    for (i in spectrumData.indices) {
      spectrumData[i] = (spectrumData[i] * agcScale).coerceIn(0f, 1f)
    }

    features.spectrum = spectrumData
    features.logSpectrum = logSpectrumData

    val subBass = if (subBassCount > 0) (subBassSum / subBassCount * agcScale * 1.5f).coerceIn(0f, 1f) else 0f
    val bass = if (bassCount > 0) (bassSum / bassCount * agcScale * 1.4f).coerceIn(0f, 1f) else 0f
    val lowMid = if (lowMidCount > 0) (lowMidSum / lowMidCount * agcScale * 1.3f).coerceIn(0f, 1f) else 0f
    val mid = if (midCount > 0) (midSum / midCount * agcScale * 1.2f).coerceIn(0f, 1f) else 0f
    val highMid = if (highMidCount > 0) (highMidSum / highMidCount * agcScale * 1.1f).coerceIn(0f, 1f) else 0f
    val treble = if (trebleCount > 0) (trebleSum / trebleCount * agcScale * 1.0f).coerceIn(0f, 1f) else 0f

    val fftEnergy = (subBass * 0.25f + bass * 0.35f + lowMid * 0.15f + mid * 0.15f + treble * 0.10f).coerceIn(0f, 1f)

    val centroid =
      if (magSum > 0.001f) {
        (weightedFreqSum / magSum / nyquist).coerceIn(0f, 1f)
      } else {
        features.centroid
      }

    // Beat/onset detection: bass-band energy rising sharply above its own
    // recent average (kick), or a low-weighted spectral-flux spike (snare/
    // drop transient). Strength is graded by how far the hit overshoots, so
    // soft beats move the scene a little and drops move it a lot. Sustained
    // loud bass alone no longer retriggers (the old `subBass > 0.45` did).
    val bassEnergy = (subBass * 0.55f + bass * 0.45f).coerceIn(0f, 1f)
    val bassRise = bassEnergy - prevBassEnergy
    val fluxNorm = spectralFlux / halfSize.coerceAtLeast(1)
    val bassFluxNorm = bassFlux / bassCutoffBin.coerceAtLeast(1)
    val onsetFlux = bassFluxNorm * 1.6f + fluxNorm
    val bassThreshold = bassMean + maxOf(0.09f, bassDeviation * 1.35f)
    var beatStrength = 0f
    if (bassEnergy > bassThreshold && bassRise > 0.045f) {
      beatStrength =
        maxOf(beatStrength, ((bassEnergy - bassThreshold) / 0.32f + bassRise * 1.1f))
    }
    if (onsetFlux > fluxMean * 1.9f + 0.010f && bassEnergy > 0.20f && bassRise > 0.02f) {
      beatStrength =
        maxOf(beatStrength, (onsetFlux - fluxMean) / (fluxMean * 2.2f + 0.030f) * 0.8f)
    }
    beatStrength = beatStrength.coerceIn(0f, 1f)
    val now = System.nanoTime()
    val beatMs = (now - lastBeatNanos) / 1_000_000L
    val beatDetected = beatStrength > 0.22f && beatMs > BEAT_DEBOUNCE_MS
    if (beatDetected) {
      lastBeatNanos = now
      beatEnvelope = maxOf(beatEnvelope, 0.35f + 0.65f * beatStrength)
    }
    // Envelope decays ~150 ms so capped-fps renderers always see the hit.
    beatEnvelope *= 0.72f
    if (beatEnvelope < 0.01f) beatEnvelope = 0f
    // Trackers learn after detection, slowly, so hits raise the bar a little.
    bassDeviation = bassDeviation * 0.95f + kotlin.math.abs(bassEnergy - bassMean) * 0.05f
    bassMean = bassMean * 0.96f + bassEnergy * 0.04f
    fluxMean = fluxMean * 0.94f + onsetFlux * 0.06f
    prevBassEnergy = maxOf(bassEnergy, prevBassEnergy * 0.80f)

    features.subBass = features.subBass * 0.2f + subBass * 0.8f
    features.bass = features.bass * 0.2f + bass * 0.8f
    features.lowMid = features.lowMid * 0.2f + lowMid * 0.8f
    features.mid = features.mid * 0.2f + mid * 0.8f
    features.highMid = features.highMid * 0.2f + highMid * 0.8f
    features.treble = features.treble * 0.2f + treble * 0.8f
    // Normalised 0..1 flux (the old raw bin sum saturated every consumer).
    features.spectralFlux =
      features.spectralFlux * 0.3f + (onsetFlux * 5f).coerceIn(0f, 1f) * 0.7f
    features.centroid = features.centroid * 0.6f + centroid * 0.4f

    val currentWaveformEnergy = features.energy
    features.energy =
      if (currentWaveformEnergy > 0.01f) {
        (currentWaveformEnergy * ENERGY_WAVEFORM_WEIGHT + fftEnergy * ENERGY_FFT_WEIGHT).coerceIn(0f, 1f)
      } else {
        fftEnergy
      }

    features.beat = beatEnvelope
    features.active = true
    features.markCaptureReceived()
  }

  @Synchronized
  fun stop(resetFeatures: Boolean = true) {
    captureSource?.release()
    captureSource = null
    if (resetFeatures) {
      features.reset()
    } else {
      features.active = false
    }
  }

  /**
   * Stops capturing for good, keeping the features. A [start] still on its way from another thread
   * then fails instead of leaving a capture running that nothing stops.
   */
  @Synchronized
  fun close() {
    closed = true
    stop(resetFeatures = false)
  }
}

/**
 * Lightweight manager attached to AudioTrack session IDs or global session 0.
 */
class VisualizerManager(
  private val sessionId: Int,
  private val context: android.content.Context? = null,
) : AudioCaptureSource {
  private var visualizer: Visualizer? = null

  override fun start(
    onWaveform: (ByteArray) -> Unit,
    onFFT: (ByteArray) -> Unit,
    onSamplingRate: ((Int) -> Unit)?,
  ) {
    release()
    check(
      context?.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
        android.content.pm.PackageManager.PERMISSION_GRANTED,
    ) { "RECORD_AUDIO permission is required for the visualizer" }
    val v = Visualizer(sessionId)
    try {
      v.captureSize = Visualizer.getCaptureSizeRange()[1]
      // AS_PLAYED keeps true dynamics; NORMALIZED peak-normalised every capture
      // and erased the beat (quiet and loud arrived at the same level).
      v.scalingMode = Visualizer.SCALING_MODE_AS_PLAYED
      v.enabled = false
      v.setDataCaptureListener(
        object : Visualizer.OnDataCaptureListener {
          override fun onWaveFormDataCapture(
            visualizer: Visualizer?,
            waveform: ByteArray?,
            samplingRate: Int,
          ) {
            onSamplingRate?.invoke(samplingRate)
            waveform?.let(onWaveform)
          }

          override fun onFftDataCapture(
            visualizer: Visualizer?,
            fft: ByteArray?,
            samplingRate: Int,
          ) {
            onSamplingRate?.invoke(samplingRate)
            fft?.let(onFFT)
          }
        },
        Visualizer.getMaxCaptureRate(),
        true,
        true,
      )
      v.enabled = true
      visualizer = v
    } catch (error: Throwable) {
      val _ = runCatching { v.release() }
      throw error
    }
  }

  override fun release() {
    val _ =
      runCatching {
        visualizer?.enabled = false
        visualizer?.release()
      }
    visualizer = null
  }
}
