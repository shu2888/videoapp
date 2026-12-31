package com.local.studyplayer.data.model

data class VocabPosItem(
    val pos: String,
    val meaning: String
)

data class VocabExample(
    val original: String,
    val translation: String
)

/**
 * A collected vocabulary word/phrase with optional video subtitle context and
 * Ebbinghaus forgetting-curve spaced-repetition state.
 */
data class VocabWord(
    val id: String,
    val word: String,
    val meaning: String = "",
    val ukPhonetic: String = "",
    val usPhonetic: String = "",
    val ukAudioUrl: String = "",
    val usAudioUrl: String = "",
    val partsOfSpeech: List<VocabPosItem> = emptyList(),
    val examples: List<VocabExample> = emptyList(),
    val contextPrimary: String = "",
    val contextSecondary: String = "",
    val sourceVideoTitle: String = "",
    val sourceTimestampMs: Long = -1L,
    val note: String = "",
    // Ebbinghaus forgetting curve SRS fields
    val stage: Int = 0,
    val createdAtMs: Long = System.currentTimeMillis(),
    val lastReviewedAtMs: Long = 0L,
    val nextReviewAtMs: Long = createdAtMs,
    val reviewCount: Int = 0,
    val lapseCount: Int = 0,
    val consecutiveCorrect: Int = 0
) {
    val normalizedKey: String
        get() = normalizeVocabKey(word)

    companion object {
        fun normalizeVocabKey(raw: String): String {
            return raw.trim()
                .replace(Regex("\\s+"), " ")
                .lowercase()
        }
    }
}
