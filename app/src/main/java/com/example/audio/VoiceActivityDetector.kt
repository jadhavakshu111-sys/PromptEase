package com.example.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Monitors microphone audio levels using Android AudioRecord to drive
 * Voice Mode teleprompter scrolling with a 1.5-second silence hold.
 */
class VoiceActivityDetector {
    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    private var monitorJob: Job? = null
    @Volatile
    private var sensitivityThreshold: Float = 0.25f

    fun setSensitivity(value: Float) {
        // Higher sensitivity slider (0..1) -> lower threshold needed to trigger speech
        sensitivityThreshold = (1f - value.coerceIn(0.05f, 0.95f)) * 0.35f + 0.02f
    }

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope, initialSensitivity: Float) {
        stop()
        setSensitivity(initialSensitivity)
        _errorMessage.value = null

        monitorJob = scope.launch(Dispatchers.IO) {
            val sampleRate = 16000
            val minBuffer = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            ).coerceAtLeast(2048)

            var recorder: AudioRecord? = null
            try {
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.VOICE_RECOGNITION,
                    sampleRate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    minBuffer,
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    _errorMessage.value = "Microphone unavailable on this device. Using auto-scroll."
                    return@launch
                }
                recorder.startRecording()
                val buffer = ShortArray(minBuffer / 2)
                var lastVoiceTimestamp = 0L

                while (currentCoroutineContext().isActive) {
                    val read = recorder.read(buffer, 0, buffer.size)
                    if (read > 0) {
                        var sumSquares = 0.0
                        for (i in 0 until read) {
                            val sample = buffer[i] / 32768.0
                            sumSquares += sample * sample
                        }
                        val rms = sqrt(sumSquares / read).toFloat()
                        val normalized = (rms * 4.5f).coerceIn(0f, 1f)
                        _micLevel.value = normalized

                        val now = System.currentTimeMillis()
                        if (normalized >= sensitivityThreshold) {
                            lastVoiceTimestamp = now
                            _isSpeaking.value = true
                        } else if (now - lastVoiceTimestamp > 1500L) {
                            _isSpeaking.value = false
                        }
                    } else {
                        delay(30)
                    }
                }
            } catch (e: SecurityException) {
                _errorMessage.value = "Microphone permission denied. Falling back to normal auto-scroll."
            } catch (e: Exception) {
                _errorMessage.value = "Voice mode unavailable (${e.localizedMessage ?: "mic busy"})."
            } finally {
                _micLevel.value = 0f
                _isSpeaking.value = false
                runCatching {
                    if (recorder?.recordingState == AudioRecord.RECORDSTATE_RECORDING) {
                        recorder.stop()
                    }
                    recorder?.release()
                }
            }
        }
    }

    fun stop() {
        monitorJob?.cancel()
        monitorJob = null
        _micLevel.value = 0f
        _isSpeaking.value = false
    }
}
