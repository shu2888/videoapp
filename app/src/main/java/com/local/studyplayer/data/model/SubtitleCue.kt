package com.local.studyplayer.data.model

enum class SubtitleDisplayMode(val label: String) {
    BILINGUAL("中英双语"),
    ENGLISH_ONLY("仅英文"),
    CHINESE_ONLY("仅中文"),
    HIDDEN("隐藏字幕");

    fun next(): SubtitleDisplayMode {
        val entries = SubtitleDisplayMode.entries
        return entries[(ordinal + 1) % entries.size]
    }
}

data class WordTiming(
    val word: String,
    val startMs: Long,
    val endMs: Long
)

data class SubtitleCue(
    val index: Int,
    val startMs: Long,
    val endMs: Long,
    val primaryText: String,
    val secondaryText: String = "",
    val wordTimings: List<WordTiming> = emptyList(),
    val sourceLineNumber: Int = -1
) {
    val rawText: String
        get() = listOf(primaryText, secondaryText)
            .filter { it.isNotBlank() }
            .joinToString("\n")
}

data class EmbeddedSubtitleTrack(
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val isSelected: Boolean
)
