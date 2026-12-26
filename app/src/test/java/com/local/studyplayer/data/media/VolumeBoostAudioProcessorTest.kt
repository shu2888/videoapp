package com.local.studyplayer.data.media

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class VolumeBoostAudioProcessorTest {

    @Test
    fun pcm16Bit_boostsQuietDialogueAndPreventsClippingOverflow() {
        val processor = VolumeBoostAudioProcessor(initialGain = 3.0f)
        val format = AudioFormat(48000, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()

        // Samples: quiet dialogue (+2000, -2000) and loud peak (+28000, -28000)
        val input = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder()).apply {
            putShort(2000)
            putShort(-2000)
            putShort(28000)
            putShort(-28000)
            flip()
        }

        processor.queueInput(input)
        val output = processor.output
        assertEquals(8, output.remaining())

        val s0 = output.getShort().toInt()
        val s1 = output.getShort().toInt()
        val s2 = output.getShort().toInt()
        val s3 = output.getShort().toInt()

        // Quiet sample should be ~3x louder (~6000)
        assertTrue("Expected boosted quiet sample ~6000, got $s0", s0 in 5900..6100)
        assertTrue("Expected boosted quiet sample ~-6000, got $s1", s1 in -6100..-5900)

        // Loud peak must stay safely within int16 bounds without wrap-around
        assertTrue("Expected soft-limited positive peak > 28000, got $s2", s2 in 28001..32767)
        assertTrue("Expected soft-limited negative peak < -28000, got $s3", s3 in -32768..-28001)
    }

    @Test
    fun passthroughAt100Percent_preservesSamplesExactly() {
        val processor = VolumeBoostAudioProcessor(initialGain = 1.0f)
        processor.configure(AudioFormat(44100, 1, C.ENCODING_PCM_16BIT))
        processor.flush()

        val input = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder()).apply {
            putShort(1234)
            putShort(-5678)
            flip()
        }

        processor.queueInput(input)
        val output = processor.output
        assertEquals(1234.toShort(), output.getShort())
        assertEquals((-5678).toShort(), output.getShort())
    }
}
