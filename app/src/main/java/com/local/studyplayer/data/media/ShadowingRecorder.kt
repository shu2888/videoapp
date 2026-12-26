package com.local.studyplayer.data.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

/**
 * Local offline audio recorder and playback helper for sentence shadowing (跟读复读).
 * Saves temporary recording to app cache dir so no extra storage permission is required.
 */
class ShadowingRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var mediaPlayer: MediaPlayer? = null
    private var lastFile: File? = null

    val hasRecording: Boolean
        get() = lastFile?.exists() == true && (lastFile?.length() ?: 0L) > 0L

    fun startRecording(): Result<Unit> {
        stopPlayback()
        stopRecordingInternal()
        return runCatching {
            val outFile = File(context.cacheDir, "shadowing_latest.m4a")
            if (outFile.exists()) outFile.delete()
            val mr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
            mr.setAudioSource(MediaRecorder.AudioSource.MIC)
            mr.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mr.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mr.setAudioSamplingRate(44100)
            mr.setAudioEncodingBitRate(128000)
            mr.setOutputFile(outFile.absolutePath)
            mr.prepare()
            mr.start()
            recorder = mr
            lastFile = outFile
        }.onFailure {
            stopRecordingInternal()
        }
    }

    fun stopRecording(): Boolean {
        stopRecordingInternal()
        return hasRecording
    }

    fun playRecording(onCompleted: () -> Unit): Result<Unit> {
        val file = lastFile
        if (file == null || !file.exists() || file.length() == 0L) {
            return Result.failure(IllegalStateException("尚未录制跟读音频"))
        }
        stopPlayback()
        return runCatching {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                setVolume(1.0f, 1.0f)
                setDataSource(file.absolutePath)
                setOnCompletionListener {
                    stopPlayback()
                    onCompleted()
                }
                setOnErrorListener { _, _, _ ->
                    stopPlayback()
                    onCompleted()
                    true
                }
                prepare()
                start()
            }
            mediaPlayer = mp
        }.onFailure {
            stopPlayback()
        }
    }

    fun stopPlayback() {
        mediaPlayer?.let { mp ->
            runCatching {
                if (mp.isPlaying) mp.stop()
            }
            runCatching { mp.release() }
        }
        mediaPlayer = null
    }

    fun release() {
        stopRecordingInternal()
        stopPlayback()
    }

    private fun stopRecordingInternal() {
        recorder?.let { mr ->
            runCatching { mr.stop() }
            runCatching { mr.reset() }
            runCatching { mr.release() }
        }
        recorder = null
    }
}
