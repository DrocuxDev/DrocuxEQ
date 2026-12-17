package com.auraeq.dsp.audio.engine

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import com.auraeq.dsp.audio.model.EqBandSpec
import com.auraeq.dsp.audio.model.VisualizerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Motor FFT basado en android.media.audiofx.Visualizer.
 */
class AudioVisualizerManager(
    private val context: Context
) {
    private val lock = ReentrantLock()
    private val bufferLock = Any()

    private var visualizer: Visualizer? = null
    private var attachedSessionId: Int = INVALID_SESSION

    private val latestTargets = FloatArray(BAR_COUNT)
    private var scratchMagnitudes = FloatArray(0)
    private var lastFftTimestampNanos: Long = 0L

    private val _status = MutableStateFlow(VisualizerStatus.PAUSED)
    val status: StateFlow<VisualizerStatus> = _status.asStateFlow()

    fun updateConfiguration(
        isEnabledByUser: Boolean,
        isAppInForeground: Boolean,
        sessionId: Int?
    ) = lock.withLock {
        if (!isEnabledByUser) {
            releaseVisualizerLocked()
            clearTargets()
            _status.value = VisualizerStatus.OFF
            return
        }

        if (!isAppInForeground) {
            releaseVisualizerLocked()
            clearTargets()
            _status.value = VisualizerStatus.PAUSED
            return
        }

        if (!hasRecordAudioPermission()) {
            releaseVisualizerLocked()
            clearTargets()
            _status.value = VisualizerStatus.NEEDS_PERMISSION
            return
        }

        if (sessionId == null || sessionId < 0) {
            releaseVisualizerLocked()
            clearTargets()
            _status.value = VisualizerStatus.WAITING_SESSION
            return
        }

        if (visualizer != null && attachedSessionId == sessionId && _status.value == VisualizerStatus.ACTIVE) {
            return
        }

        attachVisualizerLocked(sessionId)
    }

    fun copyTargetLevels(destination: FloatArray) {
        synchronized(bufferLock) {
            val isStale = lastFftTimestampNanos == 0L ||
                (System.nanoTime() - lastFftTimestampNanos) > STALE_FFT_TIMEOUT_NANOS
            if (isStale) {
                latestTargets.fill(0f)
                destination.fill(0f)
                return
            }
            val count = min(destination.size, latestTargets.size)
            latestTargets.copyInto(destination, destinationOffset = 0, startIndex = 0, endIndex = count)
        }
    }

    fun release() = lock.withLock {
        releaseVisualizerLocked()
        clearTargets()
        _status.value = VisualizerStatus.PAUSED
    }

    fun hasRecordAudioPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

    private fun attachVisualizerLocked(sessionId: Int) {
        releaseVisualizerLocked()

        val result = runCatching {
            val sizeRange = Visualizer.getCaptureSizeRange()
            val captureSize = PREFERRED_CAPTURE_SIZE.coerceIn(sizeRange[0], sizeRange[1])
            val maxRateMhz = Visualizer.getMaxCaptureRate()

            Visualizer(sessionId).apply {
                enabled = false
                this.captureSize = captureSize
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft != null && fft.size >= 4) {
                                processFftFrame(fft, samplingRate)
                            }
                        }
                    },
                    maxRateMhz,
                    false,
                    true
                )
                enabled = true
            }
        }

        result.onSuccess { created ->
            visualizer = created
            attachedSessionId = sessionId
            _status.value = VisualizerStatus.ACTIVE
            Log.i(TAG, "Visualizer FFT activo en sessionId=$sessionId")
        }.onFailure { error ->
            releaseVisualizerLocked()
            clearTargets()
            _status.value = VisualizerStatus.UNAVAILABLE
            Log.w(TAG, "Visualizer no disponible en sessionId=$sessionId: ${error.message}")
        }
    }

    private fun releaseVisualizerLocked() {
        val current = visualizer
        visualizer = null
        attachedSessionId = INVALID_SESSION
        if (current != null) {
            runCatching { current.enabled = false }
            runCatching { current.setDataCaptureListener(null, 0, false, false) }
            runCatching { current.release() }
        }
    }

    private fun processFftFrame(fft: ByteArray, samplingRateMilliHz: Int) {
        val n = fft.size
        val binCount = n / 2
        if (binCount < 4) return

        if (scratchMagnitudes.size != binCount + 1) {
            scratchMagnitudes = FloatArray(binCount + 1)
        }

        scratchMagnitudes[0] = abs(fft[0].toFloat())
        for (k in 1 until binCount) {
            val re = fft[2 * k].toFloat()
            val im = fft[2 * k + 1].toFloat()
            scratchMagnitudes[k] = hypot(re, im)
        }
        scratchMagnitudes[binCount] = abs(fft[1].toFloat())

        val sampleRateHz = if (samplingRateMilliHz > 0) samplingRateMilliHz / 1000f else 48_000f
        val binWidthHz = sampleRateHz / n.toFloat()

        val minFreq = 36f
        val maxFreq = min(18_000f, sampleRateHz * 0.45f).coerceAtLeast(4_000f)
        val freqRatio = maxFreq / minFreq

        synchronized(bufferLock) {
            lastFftTimestampNanos = System.nanoTime()
            for (bar in 0 until BAR_COUNT) {
                val fLow = minFreq * freqRatio.pow(bar.toFloat() / BAR_COUNT)
                val fHigh = minFreq * freqRatio.pow((bar + 1).toFloat() / BAR_COUNT)

                val binLowF = (fLow / binWidthHz).coerceIn(1f, (binCount - 1).toFloat())
                val binHighF = (fHigh / binWidthHz).coerceIn(binLowF, binCount.toFloat())

                val rawEnergy = if (binHighF - binLowF < 1.25f) {
                    val center = (binLowF + binHighF) * 0.5f
                    val idx0 = floor(center).toInt().coerceIn(1, binCount - 1)
                    val idx1 = (idx0 + 1).coerceAtMost(binCount)
                    val frac = center - idx0
                    scratchMagnitudes[idx0] * (1f - frac) + scratchMagnitudes[idx1] * frac
                } else {
                    val startBin = floor(binLowF).toInt().coerceIn(1, binCount)
                    val endBin = ceil(binHighF).toInt().coerceIn(startBin, binCount)
                    var sumSq = 0f
                    var peak = 0f
                    val count = (endBin - startBin + 1).coerceAtLeast(1)
                    for (b in startBin..endBin) {
                        val m = scratchMagnitudes[b]
                        sumSq += m * m
                        if (m > peak) peak = m
                    }
                    val rms = sqrt(sumSq / count)
                    rms * 0.65f + peak * 0.35f
                }

                val normalized = if (rawEnergy < NOISE_FLOOR_MAG) {
                    0f
                } else {
                    val db = 20f * log10(rawEnergy)
                    val tiltCompensationDb = (bar.toFloat() / (BAR_COUNT - 1)) * 9.0f
                    val effectiveDb = db + tiltCompensationDb
                    ((effectiveDb - MIN_DB) / (MAX_DB - MIN_DB)).coerceIn(0f, 1f)
                }

                val prev = latestTargets[bar]
                latestTargets[bar] = if (normalized > prev) {
                    prev + (normalized - prev) * 0.72f
                } else {
                    prev + (normalized - prev) * 0.38f
                }
            }
        }
    }

    private fun clearTargets() {
        synchronized(bufferLock) {
            lastFftTimestampNanos = 0L
            latestTargets.fill(0f)
        }
    }

    companion object {
        private const val TAG = "AudioVisualizerManager"
        private const val INVALID_SESSION = -1
        private const val PREFERRED_CAPTURE_SIZE = 1024
        private const val NOISE_FLOOR_MAG = 0.75f
        private const val MIN_DB = 2.0f
        private const val MAX_DB = 44.0f
        private const val STALE_FFT_TIMEOUT_NANOS = 250_000_000L
        const val BAR_COUNT = EqBandSpec.BAND_COUNT
    }
}
