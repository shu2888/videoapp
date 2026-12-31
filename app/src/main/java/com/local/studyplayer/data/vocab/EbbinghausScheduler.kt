package com.local.studyplayer.data.vocab

import com.local.studyplayer.data.model.VocabWord
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

enum class ReviewRating(val label: String) {
    FORGOT("忘记"),
    HARD("模糊"),
    GOOD("记得")
}

data class EbbinghausStage(
    val stage: Int,
    val title: String,
    val shortIntervalLabel: String,
    val intervalMs: Long
)

/**
 * Pure Ebbinghaus forgetting-curve scheduler implementing the classic 8-node review cycle:
 * 5 min -> 30 min -> 12 h -> 1 d -> 2 d -> 4 d -> 7 d -> 15 d (Mastered).
 */
object EbbinghausScheduler {

    private const val MINUTE_MS = 60_000L
    private const val HOUR_MS = 60L * MINUTE_MS
    private const val DAY_MS = 24L * HOUR_MS

    /** Retention threshold targeted at each scheduled Ebbinghaus review point (~55%). */
    private const val TARGET_DUE_RETENTION = 0.55
    private val DECAY_DENOMINATOR = -ln(TARGET_DUE_RETENTION)

    val STAGES: List<EbbinghausStage> = listOf(
        EbbinghausStage(0, "待初学", "立即", 0L),
        EbbinghausStage(1, "第1轮", "5分钟", 5L * MINUTE_MS),
        EbbinghausStage(2, "第2轮", "30分钟", 30L * MINUTE_MS),
        EbbinghausStage(3, "第3轮", "12小时", 12L * HOUR_MS),
        EbbinghausStage(4, "第4轮", "1天", 1L * DAY_MS),
        EbbinghausStage(5, "第5轮", "2天", 2L * DAY_MS),
        EbbinghausStage(6, "第6轮", "4天", 4L * DAY_MS),
        EbbinghausStage(7, "第7轮", "7天", 7L * DAY_MS),
        EbbinghausStage(8, "已掌握", "15天", 15L * DAY_MS)
    )

    const val MAX_STAGE: Int = 8
    private const val POST_MASTERED_INTERVAL_MS: Long = 30L * DAY_MS
    private const val MIN_HARD_INTERVAL_MS: Long = 10L * MINUTE_MS

    fun stageInfo(stage: Int): EbbinghausStage {
        return STAGES[stage.coerceIn(0, MAX_STAGE)]
    }

    fun isDue(word: VocabWord, nowMs: Long = System.currentTimeMillis()): Boolean {
        return word.nextReviewAtMs <= nowMs
    }

    fun isMastered(word: VocabWord): Boolean {
        return word.stage >= MAX_STAGE
    }

    /**
     * Computes the next interval in milliseconds for a given current stage and user rating,
     * used both for scheduling and for displaying exact next-review previews on rating buttons.
     */
    fun previewNextIntervalMs(currentStage: Int, rating: ReviewRating): Long {
        val clamped = currentStage.coerceIn(0, MAX_STAGE)
        return when (rating) {
            ReviewRating.FORGOT -> STAGES[1].intervalMs
            ReviewRating.HARD -> {
                val stayStage = clamped.coerceAtLeast(1)
                if (stayStage <= 1) {
                    MIN_HARD_INTERVAL_MS
                } else {
                    (STAGES[stayStage].intervalMs / 2L).coerceAtLeast(MIN_HARD_INTERVAL_MS)
                }
            }
            ReviewRating.GOOD -> {
                if (clamped >= MAX_STAGE) {
                    POST_MASTERED_INTERVAL_MS
                } else {
                    STAGES[clamped + 1].intervalMs
                }
            }
        }
    }

    /**
     * Advances or resets a [VocabWord] according to the Ebbinghaus forgetting-curve rating.
     */
    fun scheduleNext(
        word: VocabWord,
        rating: ReviewRating,
        nowMs: Long = System.currentTimeMillis()
    ): VocabWord {
        val currentStage = word.stage.coerceIn(0, MAX_STAGE)
        val intervalMs = previewNextIntervalMs(currentStage, rating)

        return when (rating) {
            ReviewRating.FORGOT -> word.copy(
                stage = 1,
                lastReviewedAtMs = nowMs,
                nextReviewAtMs = nowMs + intervalMs,
                reviewCount = word.reviewCount + 1,
                lapseCount = word.lapseCount + 1,
                consecutiveCorrect = 0
            )
            ReviewRating.HARD -> word.copy(
                stage = currentStage.coerceAtLeast(1),
                lastReviewedAtMs = nowMs,
                nextReviewAtMs = nowMs + intervalMs,
                reviewCount = word.reviewCount + 1,
                consecutiveCorrect = 0
            )
            ReviewRating.GOOD -> word.copy(
                stage = (currentStage + 1).coerceAtMost(MAX_STAGE),
                lastReviewedAtMs = nowMs,
                nextReviewAtMs = nowMs + intervalMs,
                reviewCount = word.reviewCount + 1,
                consecutiveCorrect = word.consecutiveCorrect + 1
            )
        }
    }

    /**
     * Resets a word back to Stage 0 (immediately due for fresh Ebbinghaus learning).
     */
    fun resetProgress(
        word: VocabWord,
        nowMs: Long = System.currentTimeMillis()
    ): VocabWord {
        return word.copy(
            stage = 0,
            lastReviewedAtMs = 0L,
            nextReviewAtMs = nowMs,
            consecutiveCorrect = 0
        )
    }

    /**
     * Estimates current memory retention percentage (0..100) using Ebbinghaus exponential decay:
     * R(t) = exp(-t / S), calibrated so retention reaches ~55% at the scheduled review point.
     */
    fun computeRetentionPercent(
        word: VocabWord,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        if (word.stage <= 0 && word.lastReviewedAtMs <= 0L) return 0
        val anchorMs = if (word.lastReviewedAtMs > 0L) word.lastReviewedAtMs else word.createdAtMs
        val elapsedMs = (nowMs - anchorMs).coerceAtLeast(0L)
        val plannedIntervalMs = (word.nextReviewAtMs - anchorMs)
            .coerceAtLeast(STAGES[1].intervalMs)
        val stabilityMs = plannedIntervalMs.toDouble() / DECAY_DENOMINATOR
        val retention = exp(-elapsedMs.toDouble() / stabilityMs)
        return (retention * 100.0).roundToInt().coerceIn(5, 100)
    }

    /**
     * Returns all words currently due for Ebbinghaus review, sorted by urgency
     * (most overdue / earliest scheduled first, then lower stage).
     */
    fun buildDueQueue(
        words: List<VocabWord>,
        nowMs: Long = System.currentTimeMillis()
    ): List<VocabWord> {
        return words
            .filter { isDue(it, nowMs) }
            .sortedWith(
                compareBy<VocabWord> { it.nextReviewAtMs }
                    .thenBy { it.stage }
                    .thenBy { it.createdAtMs }
            )
    }

    /**
     * Returns an ordered study queue for proactive study-ahead sessions:
     * due words first, then remaining words sorted by lowest retention & soonest review.
     */
    fun buildStudyAheadQueue(
        words: List<VocabWord>,
        nowMs: Long = System.currentTimeMillis()
    ): List<VocabWord> {
        return words.sortedWith(
            compareByDescending<VocabWord> { isDue(it, nowMs) }
                .thenBy { computeRetentionPercent(it, nowMs) }
                .thenBy { it.nextReviewAtMs }
        )
    }

    fun formatIntervalShort(intervalMs: Long): String {
        if (intervalMs <= 0L) return "立即"
        val minutes = (intervalMs / MINUTE_MS).coerceAtLeast(1L)
        return when {
            minutes < 60L -> "${minutes}分钟"
            minutes < 24L * 60L -> {
                val hours = minutes / 60L
                val remMin = minutes % 60L
                if (remMin == 0L) "${hours}小时" else "${hours}小时${remMin}分"
            }
            else -> {
                val days = (intervalMs + (HOUR_MS * 12L)) / DAY_MS
                "${days}天"
            }
        }
    }

    fun formatDueCountdown(
        nextReviewAtMs: Long,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val diff = nextReviewAtMs - nowMs
        if (diff <= 0L) return "待复习"
        val minutes = ((diff + MINUTE_MS - 1L) / MINUTE_MS).coerceAtLeast(1L)
        return when {
            minutes < 60L -> "${minutes}分钟后"
            minutes < 24L * 60L -> {
                val hours = minutes / 60L
                "${hours}小时后"
            }
            else -> {
                val days = (diff + DAY_MS - 1L) / DAY_MS
                "${days}天后"
            }
        }
    }
}
