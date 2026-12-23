package com.museai.assistant.voice

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Local low-power wake-word monitor using AudioRecord (16 kHz PCM mono) + adaptive RMS VAD.
 *
 * Emits audio RMS levels for real-time waveform visualization and triggers [onWakeTriggered]
 * when a speech burst matching the configured sensitivity occurs.
 *
 * Plug-in point: feed the `shortArray` frames inside the loop directly into Vosk
 * (`Recognizer.acceptWaveForm`) or Picovoice Porcupine (`porcupine.process`) for exact
 * offline "Hey Muse" keyword spotting with zero cloud audio upload.
 */
class WakeWordEngine(
    private val onWakeTriggered: () -> Unit
) {
    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private var recordJob: Job? = null
    private var audioRecord: AudioRecord? = null

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, sensitivity: Float = 0.65f) {
        if (_isRunning.value) return
        val sampleRate = 16_000
        val minBuf = AudioRecord.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        if (minBuf <= 0) return

        val bufferSize = maxOf(minBuf, sampleRate / 5 * 2)
        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_RECOGNITION,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                bufferSize
            )
        }.getOrNull() ?: return

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            recorder.release()
            return
        }

        audioRecord = recorder
        recorder.startRecording()
        _isRunning.value = true

        // Higher sensitivity lowers trigger RMS threshold
        val rmsThreshold = (1f - sensitivity.coerceIn(0.1f, 0.95f)) * 0.22f + 0.04f

        recordJob = scope.launch(Dispatchers.IO) {
            val frame = ShortArray(1024)
            var noiseFloor = 0.015f
            var activeFrames = 0
            var lastTriggerMs = 0L

            try {
                while (isActive && _isRunning.value) {
                    val read = recorder.read(frame, 0, frame.size)
                    if (read <= 0) continue

                    var sumSq = 0.0
                    var zeroCrossings = 0
                    for (i in 0 until read) {
                        val norm = frame[i] / 32768.0
                        sumSq += norm * norm
                        if (i > 0 && ((frame[i] >= 0) != (frame[i - 1] >= 0))) {
                            zeroCrossings++
                        }
                    }
                    val rms = sqrt(sumSq / read).toFloat()
                    val zcr = zeroCrossings.toFloat() / read
                    _audioLevel.value = (rms * 5f).coerceIn(0f, 1f)

                    if (rms < noiseFloor * 1.5f) {
                        noiseFloor = noiseFloor * 0.97f + rms * 0.03f
                    }

                    val speechLike = rms > maxOf(rmsThreshold, noiseFloor * 3.8f) && zcr in 0.03f..0.45f
                    if (speechLike) {
                        activeFrames++
                        val now = System.currentTimeMillis()
                        if (activeFrames >= 5 && now - lastTriggerMs > 3000L) {
                            lastTriggerMs = now
                            activeFrames = 0
                            onWakeTriggered()
                        }
                    } else if (activeFrames > 0) {
                        activeFrames--
                    }
                }
            } finally {
                stopInternal()
            }
        }
    }

    fun stop() {
        _isRunning.value = false
        recordJob?.cancel()
        recordJob = null
        stopInternal()
    }

    private fun stopInternal() {
        _audioLevel.value = 0f
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
    }
}
