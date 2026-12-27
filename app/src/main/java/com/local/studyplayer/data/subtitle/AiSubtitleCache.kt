package com.local.studyplayer.data.subtitle

import android.content.Context
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.VideoItem
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.Locale

/**
 * Local persistent cache and standard .srt serializer for AI-generated bilingual subtitles.
 * Keys by filename + file size so the same video hits cache whether opened via SAF or MediaStore.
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
        val file = File(dir, "${cacheKey(video)}.srt")
        file.writeText(toSrtString(cues), StandardCharsets.UTF_8)
        return file
    }

    fun load(context: Context, video: VideoItem): List<SubtitleCue>? {
        val file = File(File(context.filesDir, DIR_NAME), "${cacheKey(video)}.srt")
        if (!file.exists() || file.length() == 0L) return null
        val parsed = runCatching {
            SubtitleParser.parseText(file.readText(StandardCharsets.UTF_8), file.name)
        }.getOrNull()
        return parsed?.takeIf { it.isNotEmpty() }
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
