package com.lunaria.musicplayer.player

import android.media.audiofx.Visualizer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.pow
import kotlin.math.sqrt
import kotlin.math.tanh

enum class VisualizerStyle(
    val id: String,
    val title: String,
    val description: String
) {
    LED_SPECTRUM(
        id = "led_spectrum",
        title = "Neon LED Spectrum",
        description = "Segmented rainbow LED blocks with neon floor reflection"
    ),
    AURORA_WAVE(
        id = "aurora_wave",
        title = "Liquid Aurora Wave",
        description = "Flowing cyan, purple & magenta Bezier wave ribbons"
    ),
    CYBER_PULSE(
        id = "cyber_pulse",
        title = "Cyber Pulse",
        description = "Sleek neon pulse bars with gravity peak-hold dots"
    );

    companion object {
        fun fromId(id: String?): VisualizerStyle =
            entries.firstOrNull { it.id == id } ?: LED_SPECTRUM
    }
}

/**
 * Manages the Android Visualizer API, capturing Fast Fourier Transform (FFT) frequency bands
 * and outputting normalized float magnitudes at ~60fps for reactive UI visualization.
 */
object VisualizerManager {

    private const val TAG = "VisualizerManager"
    const val NUM_BARS = 36
    const val MAX_BAR_HEIGHT_RATIO = 0.82f
    private const val MIN_RUNNING_PEAK = 28f

    private var visualizer: Visualizer? = null
    private var currentSessionId: Int = 0
    private var isPlayingActive: Boolean = false
    private var hasRecordPermission: Boolean = false
    private var activeSamplingRateHz: Int = 44100
    private var runningPeak: Float = 45f

    private val smoothedMagnitudes = FloatArray(NUM_BARS) { 0.04f }
    private val _magnitudes = MutableStateFlow<List<Float>>(List(NUM_BARS) { 0.04f })
    val magnitudes: StateFlow<List<Float>> = _magnitudes.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.Default + Job())
    private var decayJob: Job? = null

    init {
        startDecayLoop()
    }

    /**
     * Attaches visualizer to the audioSessionId with permission check.
     * Completely independent of Equalizer/AudioFx state.
     */
    fun attachToAudioSession(
        audioSessionId: Int,
        hasPermission: Boolean,
        forceReattach: Boolean = false
    ) {
        hasRecordPermission = hasPermission
        if (!hasPermission || audioSessionId <= 0) {
            release()
            return
        }

        if (!forceReattach && audioSessionId == currentSessionId && visualizer != null) {
            try {
                visualizer?.enabled = isPlayingActive
            } catch (e: Exception) {
                Log.w(TAG, "Error syncing visualizer enabled state: ${e.message}")
            }
            return
        }

        release()
        currentSessionId = audioSessionId

        try {
            val captureSizeRange = Visualizer.getCaptureSizeRange()
            val captureSize = captureSizeRange[1].coerceAtMost(512)

            visualizer = Visualizer(audioSessionId).apply {
                enabled = false
                this.captureSize = captureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            visualizer: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) {
                            // Waveform unused, using FFT for frequency bars
                        }

                        override fun onFftDataCapture(
                            visualizer: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (samplingRate > 0) {
                                activeSamplingRateHz = if (samplingRate > 100000) samplingRate / 1000 else samplingRate
                            }
                            if (fft != null && isPlayingActive) {
                                processFftData(fft)
                            }
                        }
                    },
                    Visualizer.getMaxCaptureRate(),
                    false,
                    true
                )
                enabled = isPlayingActive
            }
            Log.d(TAG, "Visualizer attached to session $audioSessionId (size $captureSize, sampleRate $activeSamplingRateHz, active=$isPlayingActive)")
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing Visualizer: ${e.message}", e)
        }
    }

    /**
     * Toggles visualizer capture state based on playback state to preserve battery.
     */
    fun setPlaybackActive(isPlaying: Boolean) {
        isPlayingActive = isPlaying
        try {
            visualizer?.enabled = isPlaying && hasRecordPermission
        } catch (e: Exception) {
            Log.w(TAG, "Error toggling visualizer enabled: ${e.message}")
        }
    }

    fun updatePermission(hasPermission: Boolean) {
        hasRecordPermission = hasPermission
        if (currentSessionId > 0 && hasPermission && visualizer == null) {
            attachToAudioSession(currentSessionId, true)
        } else if (!hasPermission) {
            release()
        }
    }

    /**
     * Processes raw FFT bytes into NUM_BARS musically-spaced frequency bands
     * using logarithmic frequency binning, Dynamic Auto-Gain Control (AGC),
     * soft-knee tanh compression, and an 82% visual headroom cap.
     */
    private fun processFftData(fft: ByteArray) {
        val n = fft.size
        if (n < 4) return

        val totalBins = (n / 2) - 1
        if (totalBins <= 1) return

        val binWidthHz = activeSamplingRateHz.toDouble() / n.toDouble()
        val minFreq = 35.0
        val maxFreq = 14000.0.coerceAtMost((activeSamplingRateHz / 2.0) - 200.0)

        val rawBands = FloatArray(NUM_BARS)
        var framePeak = 0f

        for (i in 0 until NUM_BARS) {
            val t0 = i.toDouble() / NUM_BARS
            val t1 = (i + 1).toDouble() / NUM_BARS

            // Logarithmic frequency bounds across the audible spectrum (35Hz - 14kHz)
            val fStart = minFreq * (maxFreq / minFreq).pow(t0)
            val fEnd = minFreq * (maxFreq / minFreq).pow(t1)

            val kStart = (fStart / binWidthHz).toInt().coerceIn(1, totalBins)
            val kEnd = ceil(fEnd / binWidthHz).toInt().coerceIn(kStart + 1, totalBins + 1)

            var peakMagnitude = 0.0
            for (k in kStart until kEnd) {
                val real = fft[2 * k].toDouble()
                val imag = fft[2 * k + 1].toDouble()
                val mag = sqrt(real * real + imag * imag)
                if (mag > peakMagnitude) {
                    peakMagnitude = mag
                }
            }

            // Gentle sub-linear curve + moderate high-frequency loudness compensation
            val compressed = peakMagnitude.pow(0.78).toFloat()
            val progress = i.toFloat() / (NUM_BARS - 1).toFloat()
            val compensation = 1.0f + 2.4f * progress.toDouble().pow(1.25).toFloat()
            val rawValue = compressed * compensation
            rawBands[i] = rawValue
            if (rawValue > framePeak) {
                framePeak = rawValue
            }
        }

        // Dynamic Auto-Gain Control: fast attack on loud sections, slow decay on quiet passages
        runningPeak = if (framePeak > runningPeak) {
            (runningPeak * 0.55f + framePeak * 0.45f).coerceAtLeast(MIN_RUNNING_PEAK)
        } else {
            (runningPeak * 0.985f).coerceAtLeast(MIN_RUNNING_PEAK)
        }

        val newMagnitudes = FloatArray(NUM_BARS)
        val safePeak = runningPeak.coerceAtLeast(MIN_RUNNING_PEAK)

        for (i in 0 until NUM_BARS) {
            // Normalize relative to rolling peak and apply soft-knee tanh compression
            val normalized = (rawBands[i] / safePeak).coerceAtLeast(0f)
            val softKnee = tanh((normalized * 1.4f).toDouble()).toFloat()

            // Enforce 82% maximum height ceiling (preserving ~18% visual headroom at the top)
            val target = (softKnee * MAX_BAR_HEIGHT_RATIO).coerceIn(0.03f, MAX_BAR_HEIGHT_RATIO)

            // Fast attack for punchy transient beats, smooth decay fall-off
            val current = smoothedMagnitudes[i]
            smoothedMagnitudes[i] = if (target >= current) {
                current * 0.14f + target * 0.86f
            } else {
                current * 0.76f + target * 0.24f
            }
            newMagnitudes[i] = smoothedMagnitudes[i]
        }

        _magnitudes.value = newMagnitudes.toList()
    }

    /**
     * Gravity decay loop to smoothly return bars to floor when audio fades or pauses.
     */
    private fun startDecayLoop() {
        decayJob?.cancel()
        decayJob = scope.launch {
            while (isActive) {
                if (!isPlayingActive) {
                    runningPeak = (runningPeak * 0.96f).coerceAtLeast(MIN_RUNNING_PEAK)
                    var allSettled = true
                    for (i in 0 until NUM_BARS) {
                        if (smoothedMagnitudes[i] > 0.04f) {
                            smoothedMagnitudes[i] = (smoothedMagnitudes[i] * 0.85f).coerceAtLeast(0.03f)
                            allSettled = false
                        }
                    }
                    if (!allSettled) {
                        _magnitudes.value = smoothedMagnitudes.toList()
                    }
                }
                delay(33) // ~30 fps decay tick
            }
        }
    }

    fun release() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (e: Exception) {
            Log.w(TAG, "Error releasing visualizer: ${e.message}")
        }
        visualizer = null
        currentSessionId = 0
    }
}

