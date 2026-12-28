package com.local.studyplayer.data.media

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.speech.tts.TextToSpeech
import java.util.Locale

/**
 * Lightweight audio pronunciation player for words and example sentences.
 * Plays human audio URL via MediaPlayer when available, with seamless Android TextToSpeech fallback.
 */
class PronunciationPlayer(context: Context) {

    private val appContext = context.applicationContext
    private var mediaPlayer: MediaPlayer? = null
    private var tts: TextToSpeech? = null
    private var ttsReady: Boolean = false
    private var pendingTtsText: Pair<String, Locale>? = null

    init {
        tts = TextToSpeech(appContext) { status ->
            ttsReady = (status == TextToSpeech.SUCCESS)
            if (ttsReady) {
                pendingTtsText?.let { (text, locale) ->
                    pendingTtsText = null
                    speakWithTts(text, locale)
                }
            }
        }
    }

    fun play(
        text: String,
        audioUrl: String? = null,
        locale: Locale = Locale.US
    ) {
        val cleanText = text.trim()
        if (cleanText.isEmpty()) return
        stopCurrentMedia()

        if (!audioUrl.isNullOrBlank()) {
            try {
                val mp = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                    setDataSource(audioUrl)
                    setOnPreparedListener { it.start() }
                    setOnCompletionListener { releasePlayer(it) }
                    setOnErrorListener { player, _, _ ->
                        releasePlayer(player)
                        speakWithTts(cleanText, locale)
                        true
                    }
                    prepareAsync()
                }
                mediaPlayer = mp
                return
            } catch (_: Exception) {
                stopCurrentMedia()
            }
        }

        speakWithTts(cleanText, locale)
    }

    private fun speakWithTts(text: String, locale: Locale) {
        val engine = tts ?: return
        if (!ttsReady) {
            pendingTtsText = text to locale
            return
        }
        runCatching {
            val langResult = engine.setLanguage(locale)
            if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                engine.setLanguage(Locale.US)
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "pron_${System.currentTimeMillis()}")
        }
    }

    private fun stopCurrentMedia() {
        mediaPlayer?.let { releasePlayer(it) }
        mediaPlayer = null
        runCatching { tts?.stop() }
    }

    private fun releasePlayer(mp: MediaPlayer) {
        runCatching {
            if (mp.isPlaying) mp.stop()
            mp.reset()
            mp.release()
        }
        if (mediaPlayer === mp) {
            mediaPlayer = null
        }
    }

    fun release() {
        stopCurrentMedia()
        runCatching { tts?.shutdown() }
        tts = null
        ttsReady = false
        pendingTtsText = null
    }
}
