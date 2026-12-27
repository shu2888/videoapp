package com.local.studyplayer.data.media

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.coroutineContext

data class AudioChunk(
    val file: File,
    val mimeType: String,
    val startOffsetMs: Long,
    val durationMs: Long
)

/**
 * Extracts audio tracks from local Android video Uris into upload-ready chunks (< 18 MB each)
 * using built-in Android MediaExtractor/MediaMuxer (lossless fast path) with MediaCodec WAV
 * fallback for containers/codecs not accepted by MPEG-4 MediaMuxer.
 */
object AudioExtractor {

    const val DEFAULT_MAX_CHUNK_DURATION_MS = 8L * 60L * 1000L // 8 minutes for timestamped Whisper APIs
    private const val MAX_REMUX_BYTES_PER_CHUNK = 16L * 1024L * 1024L // 16 MB safety limit
    private const val MAX_WAV_PCM_BYTES_PER_CHUNK = 15 * 1024 * 1024 // ~7.8 min at 16kHz 16-bit mono
    private const val TARGET_WAV_SAMPLE_RATE = 16000

    suspend fun extractAudioChunks(
        context: Context,
        videoUri: Uri,
        maxChunkDurationMs: Long = DEFAULT_MAX_CHUNK_DURATION_MS,
        preferWav: Boolean = false,
        onStatus: (String) -> Unit = {}
    ): List<AudioChunk> = withContext(Dispatchers.IO) {
        val workDir = File(context.cacheDir, "ai_audio_chunks").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }
        val clampedDurationMs = maxChunkDurationMs.coerceIn(10_000L, DEFAULT_MAX_CHUNK_DURATION_MS)
        val maxDurationUs = clampedDurationMs * 1000L
        val maxWavPcmBytes = ((clampedDurationMs * TARGET_WAV_SAMPLE_RATE * 2L) / 1000L)
            .coerceIn(TARGET_WAV_SAMPLE_RATE * 2L * 10L, MAX_WAV_PCM_BYTES_PER_CHUNK.toLong())
            .toInt()

        if (!preferWav) {
            // Try fast lossless M4A remux first (takes < 1s for typical MP4/MOV/M4V)
            val fastResult = runCatching {
                onStatus("正在无损提取视频音轨...")
                extractLosslessM4aChunks(context, videoUri, workDir, maxDurationUs)
            }
            val fastChunks = fastResult.getOrNull()
            if (!fastChunks.isNullOrEmpty()) {
                return@withContext fastChunks
            }
            workDir.listFiles()?.forEach { it.delete() }
        }

        // Universal 16kHz mono WAV decode (preferred for SiliconFlow/SenseVoice & non-AAC tracks)
        onStatus("正在提取 16kHz 通用 WAV 音频...")
        val wavChunks = extractDecodedWavChunks(context, videoUri, workDir, maxWavPcmBytes)
        if (wavChunks.isEmpty()) {
            throw IllegalStateException("未能从该视频中提取到可用音轨")
        }
        wavChunks
    }

    fun cleanupChunks(chunks: List<AudioChunk>) {
        chunks.forEach { runCatching { it.file.delete() } }
    }

    private suspend fun extractLosslessM4aChunks(
        context: Context,
        videoUri: Uri,
        workDir: File,
        maxChunkDurationUs: Long
    ): List<AudioChunk> {
        val extractor = MediaExtractor()
        val chunks = mutableListOf<AudioChunk>()
        try {
            extractor.setDataSource(context, videoUri, null)
            val audioTrackIndex = findAudioTrackIndex(extractor)
                ?: throw IllegalStateException("该视频没有音轨")
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()

            // MPEG-4 MediaMuxer reliably accepts AAC (mp4a-latm) and AMR
            if (!mime.equals("audio/mp4a-latm", ignoreCase = true)) {
                throw UnsupportedOperationException("Codec $mime needs WAV decode fallback")
            }

            extractor.selectTrack(audioTrackIndex)
            val maxInputSize = runCatching {
                format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)
            }.getOrDefault(256 * 1024).coerceIn(64 * 1024, 1024 * 1024)

            val buffer = ByteBuffer.allocate(maxInputSize)
            val bufferInfo = MediaCodec.BufferInfo()

            var chunkIndex = 0
            var muxer: MediaMuxer? = null
            var muxerTrackIndex = -1
            var currentFile: File? = null
            var chunkStartUs = -1L
            var chunkLastUs = -1L
            var chunkBytes = 0L

            fun finishCurrentChunk() {
                muxer?.let { m ->
                    runCatching { m.stop() }
                    runCatching { m.release() }
                }
                muxer = null
                val file = currentFile
                if (file != null && file.exists() && file.length() > 0L && chunkStartUs >= 0L) {
                    val durMs = ((chunkLastUs - chunkStartUs).coerceAtLeast(100_000L)) / 1000L
                    chunks.add(
                        AudioChunk(
                            file = file,
                            mimeType = "audio/mp4",
                            startOffsetMs = (chunkStartUs / 1000L).coerceAtLeast(0L),
                            durationMs = durMs
                        )
                    )
                }
                currentFile = null
                chunkStartUs = -1L
                chunkLastUs = -1L
                chunkBytes = 0L
            }

            fun startNewChunk(sampleTimeUs: Long) {
                val outFile = File(workDir, "chunk_${chunkIndex++}.m4a")
                val m = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
                muxerTrackIndex = m.addTrack(format)
                m.start()
                muxer = m
                currentFile = outFile
                chunkStartUs = sampleTimeUs
                chunkLastUs = sampleTimeUs
                chunkBytes = 0L
            }

            while (true) {
                coroutineContext.ensureActive()
                buffer.clear()
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break

                val sampleTimeUs = extractor.sampleTime.coerceAtLeast(0L)
                if (muxer == null) {
                    startNewChunk(sampleTimeUs)
                } else if (sampleTimeUs - chunkStartUs >= maxChunkDurationUs ||
                    chunkBytes + sampleSize >= MAX_REMUX_BYTES_PER_CHUNK
                ) {
                    finishCurrentChunk()
                    startNewChunk(sampleTimeUs)
                }

                bufferInfo.offset = 0
                bufferInfo.size = sampleSize
                bufferInfo.presentationTimeUs = (sampleTimeUs - chunkStartUs).coerceAtLeast(0L)
                @Suppress("WrongConstant")
                bufferInfo.flags = extractor.sampleFlags

                muxer?.writeSampleData(muxerTrackIndex, buffer, bufferInfo)
                chunkLastUs = sampleTimeUs
                chunkBytes += sampleSize
                extractor.advance()
            }

            finishCurrentChunk()
            return chunks
        } catch (e: Exception) {
            cleanupChunks(chunks)
            throw e
        } finally {
            runCatching { extractor.release() }
        }
    }

    private suspend fun extractDecodedWavChunks(
        context: Context,
        videoUri: Uri,
        workDir: File,
        maxWavPcmBytesPerChunk: Int
    ): List<AudioChunk> {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        val chunks = mutableListOf<AudioChunk>()
        try {
            extractor.setDataSource(context, videoUri, null)
            val audioTrackIndex = findAudioTrackIndex(extractor)
                ?: throw IllegalStateException("该视频没有音轨")
            val format = extractor.getTrackFormat(audioTrackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME)
                ?: throw IllegalStateException("无法识别视频音频编码")

            extractor.selectTrack(audioTrackIndex)
            codec = MediaCodec.createDecoderByType(mime).apply {
                configure(format, null, null, 0)
                start()
            }

            var srcSampleRate = runCatching { format.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44100)
            var srcChannels = runCatching { format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(2)

            val bufferInfo = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var chunkIndex = 0
            var pcmAccumulator = ByteArrayOutputStream()
            var chunkStartMs = -1L
            var currentPtsMs = 0L

            fun flushWavChunk() {
                if (pcmAccumulator.size() == 0) return
                val pcmBytes = pcmAccumulator.toByteArray()
                val outFile = File(workDir, "chunk_${chunkIndex++}.wav")
                writeWavFile(outFile, pcmBytes, TARGET_WAV_SAMPLE_RATE, 1)
                val durationMs = (pcmBytes.size.toLong() * 1000L) / (TARGET_WAV_SAMPLE_RATE * 2L)
                chunks.add(
                    AudioChunk(
                        file = outFile,
                        mimeType = "audio/wav",
                        startOffsetMs = chunkStartMs.coerceAtLeast(0L),
                        durationMs = durationMs.coerceAtLeast(500L)
                    )
                )
                pcmAccumulator = ByteArrayOutputStream()
                chunkStartMs = -1L
            }

            while (!outputDone) {
                coroutineContext.ensureActive()

                if (!inputDone) {
                    val inIdx = codec.dequeueInputBuffer(10_000L)
                    if (inIdx >= 0) {
                        val inBuf = codec.getInputBuffer(inIdx)
                        if (inBuf != null) {
                            val size = extractor.readSampleData(inBuf, 0)
                            if (size < 0) {
                                codec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                val ptsUs = extractor.sampleTime.coerceAtLeast(0L)
                                codec.queueInputBuffer(inIdx, 0, size, ptsUs, 0)
                                extractor.advance()
                            }
                        }
                    }
                }

                val outIdx = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = codec.outputFormat
                        srcSampleRate = runCatching { outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) }
                            .getOrDefault(srcSampleRate)
                        srcChannels = runCatching { outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }
                            .getOrDefault(srcChannels)
                    }
                    outIdx >= 0 -> {
                        val outBuf = codec.getOutputBuffer(outIdx)
                        if (outBuf != null && bufferInfo.size > 0) {
                            currentPtsMs = (bufferInfo.presentationTimeUs / 1000L).coerceAtLeast(0L)
                            if (chunkStartMs < 0L) chunkStartMs = currentPtsMs

                            val raw = ByteArray(bufferInfo.size)
                            outBuf.position(bufferInfo.offset)
                            outBuf.limit(bufferInfo.offset + bufferInfo.size)
                            outBuf.get(raw)

                            val downsampled = downsamplePcm16To16kMono(raw, srcSampleRate, srcChannels)
                            if (pcmAccumulator.size() + downsampled.size >= maxWavPcmBytesPerChunk) {
                                flushWavChunk()
                                chunkStartMs = currentPtsMs
                            }
                            pcmAccumulator.write(downsampled)
                        }
                        codec.releaseOutputBuffer(outIdx, false)
                        if ((bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputDone = true
                        }
                    }
                }
            }

            flushWavChunk()
            return chunks
        } catch (e: Exception) {
            cleanupChunks(chunks)
            throw e
        } finally {
            runCatching { codec?.stop() }
            runCatching { codec?.release() }
            runCatching { extractor.release() }
        }
    }

    private fun findAudioTrackIndex(extractor: MediaExtractor): Int? {
        for (i in 0 until extractor.trackCount) {
            val fmt = extractor.getTrackFormat(i)
            val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
            if (mime.startsWith("audio/")) return i
        }
        return null
    }

    private fun downsamplePcm16To16kMono(
        pcmBytes: ByteArray,
        srcSampleRate: Int,
        srcChannels: Int
    ): ByteArray {
        val channels = srcChannels.coerceAtLeast(1)
        val totalSamples = pcmBytes.size / 2
        val totalFrames = totalSamples / channels
        if (totalFrames <= 0) return ByteArray(0)

        val srcBuf = ByteBuffer.wrap(pcmBytes).order(ByteOrder.LITTLE_ENDIAN)
        val mono = ShortArray(totalFrames)
        for (f in 0 until totalFrames) {
            var sum = 0
            for (c in 0 until channels) {
                sum += srcBuf.getShort((f * channels + c) * 2).toInt()
            }
            mono[f] = (sum / channels).coerceIn(-32768, 32767).toShort()
        }

        val ratio = srcSampleRate.toDouble() / TARGET_WAV_SAMPLE_RATE.toDouble()
        val outFrames = (totalFrames / ratio).toInt().coerceAtLeast(1)
        val out = ByteBuffer.allocate(outFrames * 2).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until outFrames) {
            val srcPos = (i * ratio).toInt().coerceIn(0, totalFrames - 1)
            out.putShort(mono[srcPos])
        }
        return out.array()
    }

    private fun writeWavFile(file: File, pcmData: ByteArray, sampleRate: Int, channels: Int) {
        val byteRate = sampleRate * channels * 2
        val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN).apply {
            put("RIFF".toByteArray(Charsets.US_ASCII))
            putInt(36 + pcmData.size)
            put("WAVE".toByteArray(Charsets.US_ASCII))
            put("fmt ".toByteArray(Charsets.US_ASCII))
            putInt(16) // PCM chunk size
            putShort(1) // AudioFormat = PCM
            putShort(channels.toShort())
            putInt(sampleRate)
            putInt(byteRate)
            putShort((channels * 2).toShort()) // BlockAlign
            putShort(16) // BitsPerSample
            put("data".toByteArray(Charsets.US_ASCII))
            putInt(pcmData.size)
        }.array()

        FileOutputStream(file).use { fos ->
            fos.write(header)
            fos.write(pcmData)
        }
    }
}
