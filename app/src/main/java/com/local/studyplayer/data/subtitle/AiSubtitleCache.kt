package com.local.studyplayer.data.subtitle

import android.content.Context
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.VideoItem
import com.local.studyplayer.data.model.WordTiming
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Local persistent cache and standard .srt serializer for AI-generated bilingual subtitles.
 * Keys by filename + file size so the same video hits cache whether opened via SAF or MediaStore.
 * Also persists exact Whisper word-level timestamps in a companion .words.json file when present.
 */
object AiSubtitleCache {

    private const val DIR_NAME = "ai_subtitles"

    fun toSrtString(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSrtTime(cue.startMs))
                .append(" --> ")
                .append(formatSrtTime(cue.endMs))
                .append('\n')
            if (cue.primaryText.isNotBlank()) {
                sb.append(cue.primaryText.trim()).append('\n')
            }
            if (cue.secondaryText.isNotBlank()) {
                sb.append(cue.secondaryText.trim()).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    fun save(context: Context, video: VideoItem, cues: List<SubtitleCue>): File {
        val dir = File(context.filesDir, DIR_NAME).apply { mkdirs() }
        val key = cacheKey(video)
        val file = File(dir, "$key.srt")
        file.writeText(toSrtString(cues), StandardCharsets.UTF_8)

        val wordsFile = File(dir, "$key.words.json")
        if (cues.any { it.wordTimings.isNotEmpty() }) {
            runCatching {
                val root = JSONArray()
                cues.forEach { cue ->
                    val arr = JSONArray()
                    cue.wordTimings.forEach { wt ->
                        arr.put(
                            JSONObject().apply {
                                put("w", wt.word)
                                put("s", wt.startMs)
                                put("e", wt.endMs)
                            }
                        )
                    }
                    root.put(arr)
                }
                wordsFile.writeText(root.toString(), StandardCharsets.UTF_8)
            }
        } else if (wordsFile.exists()) {
            wordsFile.delete()
        }
        return file
    }

    fun load(context: Context, video: VideoItem): List<SubtitleCue>? {
        val dir = File(context.filesDir, DIR_NAME)
        val key = cacheKey(video)
        val file = File(dir, "$key.srt")
        if (!file.exists() || file.length() == 0L) return null
        val parsed = runCatching {
            SubtitleParser.parseText(file.readText(StandardCharsets.UTF_8), file.name)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null

        val wordsFile = File(dir, "$key.words.json")
        if (!wordsFile.exists() || wordsFile.length() == 0L) return parsed

        val wordGroups = runCatching {
            val root = JSONArray(wordsFile.readText(StandardCharsets.UTF_8))
            buildList {
                for (i in 0 until root.length()) {
                    val cueArr = root.optJSONArray(i)
                    val list = mutableListOf<WordTiming>()
                    if (cueArr != null) {
                        for (j in 0 until cueArr.length()) {
                            val obj = cueArr.optJSONObject(j) ?: continue
                            val w = obj.optString("w")
                            val s = obj.optLong("s", -1L)
                            val e = obj.optLong("e", -1L)
                            if (w.isNotBlank() && s >= 0L && e >= s) {
                                list.add(WordTiming(w, s, e))
                            }
                        }
                    }
                    add(list)
                }
            }
        }.getOrNull() ?: return parsed

        if (wordGroups.size != parsed.size) return parsed
        return parsed.mapIndexed { idx, cue ->
            val wt = wordGroups[idx]
            if (wt.isNotEmpty()) cue.copy(wordTimings = wt) else cue
        }
    }

    private fun cacheKey(video: VideoItem): String {
        val raw = if (video.sizeBytes > 0L) {
            "${video.fileName.lowercase()}_${video.sizeBytes}"
        } else {
            video.id
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(StandardCharsets.UTF_8))
        return digest.take(12).joinToString("") { "%02x".format(it) }
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }
}
