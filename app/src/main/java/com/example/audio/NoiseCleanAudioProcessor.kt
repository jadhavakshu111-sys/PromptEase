package com.example.audio

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs

/**
 * Media3 AudioProcessor implementing a 3-stage speech cleanup chain:
 * 1) 85 Hz first-order High-Pass Filter (removes rumble/AC hum)
 * 2) Smooth RMS-based Noise Gate (attenuates background hiss during pauses)
 * 3) Soft-knee Dynamic Range Compressor (evens out vocal volume)
 */
@OptIn(UnstableApi::class)
class NoiseCleanAudioProcessor : BaseAudioProcessor() {

    private var hpfAlpha: Float = 0.96f
    private var prevIn: FloatArray = FloatArray(2)
    private var prevOut: FloatArray = FloatArray(2)
    private var envelope: Float = 0f
    private var gateGain: Float = 1f

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val sampleRate = inputAudioFormat.sampleRate.coerceAtLeast(8000)
        val dt = 1.0 / sampleRate
        val rc = 1.0 / (2.0 * PI * 85.0)
        hpfAlpha = (rc / (rc + dt)).toFloat()
        val ch = inputAudioFormat.channelCount.coerceAtLeast(1)
        prevIn = FloatArray(ch)
        prevOut = FloatArray(ch)
        envelope = 0f
        gateGain = 1f
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val outputBuffer = replaceOutputBuffer(remaining)
        val channels = inputAudioFormat.channelCount.coerceAtLeast(1)
        val sampleCount = remaining / 2

        val gateThreshold = 0.022f // ~ -33 dBFS
        val compThreshold = 0.22f  // ~ -13 dBFS
        val compRatio = 3.0f
        val makeupGain = 1.25f

        var chIdx = 0
        for (i in 0 until sampleCount) {
            val rawShort = inputBuffer.short
            val x = rawShort / 32768f

            // Stage 1: High-Pass Filter
            val hp = hpfAlpha * (prevOut[chIdx] + x - prevIn[chIdx])
            prevIn[chIdx] = x
            prevOut[chIdx] = hp

            // Stage 2: Envelope follower + Noise Gate
            val absVal = abs(hp)
            envelope = if (absVal > envelope) {
                0.85f * envelope + 0.15f * absVal
            } else {
                0.9992f * envelope + 0.0008f * absVal
            }
            val targetGate = if (envelope >= gateThreshold) 1.0f else 0.12f
            gateGain = if (targetGate > gateGain) {
                0.90f * gateGain + 0.10f * targetGate
            } else {
                0.996f * gateGain + 0.004f * targetGate
            }
            val gated = hp * gateGain

            // Stage 3: Soft Compressor + Makeup Gain
            val mag = abs(gated)
            val compressedMag = if (mag > compThreshold) {
                compThreshold + (mag - compThreshold) / compRatio
            } else {
                mag
            }
            val scale = if (mag > 1e-6f) (compressedMag / mag) * makeupGain else makeupGain
            val outSample = (gated * scale).coerceIn(-0.98f, 0.98f)
            outputBuffer.putShort((outSample * 32767f).toInt().toShort())

            chIdx = (chIdx + 1) % channels
        }
        outputBuffer.flip()
    }

    override fun onReset() {
        prevIn.fill(0f)
        prevOut.fill(0f)
        envelope = 0f
        gateGain = 1f
    }
}
