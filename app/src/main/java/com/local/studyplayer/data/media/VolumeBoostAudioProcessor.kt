package com.local.studyplayer.data.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.sign
import kotlin.math.tanh

/**
 * Real-time Media3 PCM AudioProcessor that boosts audio loudness up to 400%
 * with soft-knee limiting so dialogue is loud and clear on phone speakers
 * without harsh digital clipping, independent of OEM AudioEffect restrictions.
 */
@UnstableApi
class VolumeBoostAudioProcessor(
    initialGain: Float = DEFAULT_GAIN
) : BaseAudioProcessor() {

    @Volatile
    var gainFactor: Float = initialGain.coerceIn(MIN_GAIN, MAX_GAIN)
        set(value) {
            field = value.coerceIn(MIN_GAIN, MAX_GAIN)
        }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            else -> AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val position = inputBuffer.position()
        val limit = inputBuffer.limit()
        val size = limit - position
        if (size <= 0) return

        val outputBuffer = replaceOutputBuffer(size)
        val gain = gainFactor

        if (gain <= 1.001f) {
            // Fast passthrough copy when boost is 100%
            outputBuffer.put(inputBuffer)
            outputBuffer.flip()
            return
        }

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                var i = position
                while (i + 1 < limit) {
                    val sample = inputBuffer.getShort(i).toFloat() / 32768f
                    val boosted = softLimit(sample * gain)
                    val outShort = (boosted * 32767f).toInt().coerceIn(-32768, 32767).toShort()
                    outputBuffer.putShort(outShort)
                    i += 2
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                var i = position
                while (i + 3 < limit) {
                    val sample = inputBuffer.getFloat(i)
                    val boosted = softLimit(sample * gain)
                    outputBuffer.putFloat(boosted)
                    i += 4
                }
            }
            else -> {
                outputBuffer.put(inputBuffer)
            }
        }

        inputBuffer.position(limit)
        outputBuffer.flip()
    }

    companion object {
        const val MIN_GAIN = 1.0f
        const val DEFAULT_GAIN = 2.0f
        const val MAX_GAIN = 4.0f

        private const val KNEE = 0.72f
        private const val HEADROOM = 1.0f - KNEE

        /**
         * Linear below [KNEE] for transparent dialogue gain, then smooth tanh soft-limiting
         * up to +/- 1.0 to avoid harsh clipping distortion at 200%-400% boost.
         */
        internal fun softLimit(x: Float): Float {
            val ax = abs(x)
            if (ax <= KNEE) return x
            val compressed = KNEE + HEADROOM * tanh(((ax - KNEE) / HEADROOM).toDouble()).toFloat()
            return sign(x) * compressed.coerceAtMost(0.999f)
        }
    }
}
