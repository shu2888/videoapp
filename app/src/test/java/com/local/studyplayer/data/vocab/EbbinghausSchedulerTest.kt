package com.local.studyplayer.data.vocab

import com.local.studyplayer.data.model.VocabExample
import com.local.studyplayer.data.model.VocabPosItem
import com.local.studyplayer.data.model.VocabWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EbbinghausSchedulerTest {

    private val minuteMs = 60_000L
    private val hourMs = 60L * minuteMs
    private val dayMs = 24L * hourMs

    private fun sampleWord(
        id: String = "w1",
        word: String = "serendipity",
        stage: Int = 0,
        createdAtMs: Long = 1_000_000L,
        lastReviewedAtMs: Long = 0L,
        nextReviewAtMs: Long = createdAtMs
    ) = VocabWord(
        id = id,
        word = word,
        meaning = "意外发现珍奇事物的运气",
        stage = stage,
        createdAtMs = createdAtMs,
        lastReviewedAtMs = lastReviewedAtMs,
        nextReviewAtMs = nextReviewAtMs
    )

    @Test
    fun goodRatingProgressesThroughAllEightEbbinghausIntervals() {
        val expectedIntervals = listOf(
            5L * minuteMs,
            30L * minuteMs,
            12L * hourMs,
            1L * dayMs,
            2L * dayMs,
            4L * dayMs,
            7L * dayMs,
            15L * dayMs
        )

        var now = 10_000_000L
        var word = sampleWord(createdAtMs = now)
        assertTrue(EbbinghausScheduler.isDue(word, now))
        assertFalse(EbbinghausScheduler.isMastered(word))

        expectedIntervals.forEachIndexed { idx, expectedInterval ->
            val next = EbbinghausScheduler.scheduleNext(word, ReviewRating.GOOD, now)
            assertEquals(idx + 1, next.stage)
            assertEquals(now, next.lastReviewedAtMs)
            assertEquals(now + expectedInterval, next.nextReviewAtMs)
            assertEquals(idx + 1, next.reviewCount)
            assertEquals(idx + 1, next.consecutiveCorrect)
            word = next
            now = next.nextReviewAtMs
        }

        assertTrue(EbbinghausScheduler.isMastered(word))
        // Subsequent review after mastered schedules 30 days out
        val postMastered = EbbinghausScheduler.scheduleNext(word, ReviewRating.GOOD, now)
        assertEquals(EbbinghausScheduler.MAX_STAGE, postMastered.stage)
        assertEquals(now + 30L * dayMs, postMastered.nextReviewAtMs)
    }

    @Test
    fun forgotRatingResetsToStageOneAndIncrementsLapseCount() {
        val now = 20_000_000L
        val word = sampleWord(stage = 5, createdAtMs = 1_000L, lastReviewedAtMs = 10_000_000L)
        val afterForgot = EbbinghausScheduler.scheduleNext(word, ReviewRating.FORGOT, now)

        assertEquals(1, afterForgot.stage)
        assertEquals(now + 5L * minuteMs, afterForgot.nextReviewAtMs)
        assertEquals(1, afterForgot.lapseCount)
        assertEquals(0, afterForgot.consecutiveCorrect)
        assertEquals(1, afterForgot.reviewCount)
    }

    @Test
    fun hardRatingKeepsStageWithHalvedReinforcementInterval() {
        val now = 30_000_000L
        val stage4Word = sampleWord(stage = 4, createdAtMs = 1_000L)
        val afterHard = EbbinghausScheduler.scheduleNext(stage4Word, ReviewRating.HARD, now)

        assertEquals(4, afterHard.stage)
        // Stage 4 interval is 1 day -> half is 12 hours
        assertEquals(now + 12L * hourMs, afterHard.nextReviewAtMs)
        assertEquals(0, afterHard.consecutiveCorrect)
        assertEquals(0, afterHard.lapseCount)
    }

    @Test
    fun retentionDecaysAlongEbbinghausCurve() {
        val start = 100_000_000L
        val fresh = sampleWord(stage = 0, createdAtMs = start)
        assertEquals(0, EbbinghausScheduler.computeRetentionPercent(fresh, start))

        val stage3 = EbbinghausScheduler.scheduleNext(
            sampleWord(stage = 2, createdAtMs = start),
            ReviewRating.GOOD,
            start
        )
        // Immediately after review -> 100%
        assertEquals(100, EbbinghausScheduler.computeRetentionPercent(stage3, start))
        // Right at scheduled review time (12h later) -> ~55%
        val atDue = EbbinghausScheduler.computeRetentionPercent(stage3, stage3.nextReviewAtMs)
        assertTrue("Expected retention near 55% at due point, got $atDue", atDue in 53..57)
        // Way overdue (36h later) -> much lower than 55%
        val overdue = EbbinghausScheduler.computeRetentionPercent(stage3, start + 36L * hourMs)
        assertTrue("Expected retention < 30% when heavily overdue, got $overdue", overdue < 30)
    }

    @Test
    fun dueQueueOrdersMostOverdueFirst() {
        val now = 50_000_000L
        val futureWord = sampleWord(id = "future", word = "future", stage = 2, nextReviewAtMs = now + hourMs)
        val justDue = sampleWord(id = "justDue", word = "justDue", stage = 1, nextReviewAtMs = now - minuteMs)
        val veryOverdue = sampleWord(id = "veryOverdue", word = "veryOverdue", stage = 3, nextReviewAtMs = now - dayMs)

        val queue = EbbinghausScheduler.buildDueQueue(listOf(futureWord, justDue, veryOverdue), now)
        assertEquals(listOf("veryOverdue", "justDue"), queue.map { it.id })
    }

    @Test
    fun vocabJsonCodecRoundTripsFullMetadataAndReviewStats() {
        val original = VocabStoreSnapshot(
            words = listOf(
                VocabWord(
                    id = "abc-123",
                    word = "eloquent",
                    meaning = "雄辩的；有说服力的",
                    ukPhonetic = "ˈeləkwənt",
                    usPhonetic = "ˈeləkwənt",
                    ukAudioUrl = "https://example.com/uk.mp3",
                    usAudioUrl = "https://example.com/us.mp3",
                    partsOfSpeech = listOf(VocabPosItem("adj.", "雄辩的，流利的")),
                    examples = listOf(VocabExample("She gave an eloquent speech.", "她发表了精彩的演讲。")),
                    contextPrimary = "He was surprisingly eloquent.",
                    contextSecondary = "他出乎意料地能言善辩。",
                    sourceVideoTitle = "TED Talk 01",
                    sourceTimestampMs = 45_200L,
                    note = "重点词汇",
                    stage = 3,
                    createdAtMs = 1_000L,
                    lastReviewedAtMs = 2_000L,
                    nextReviewAtMs = 3_000L,
                    reviewCount = 4,
                    lapseCount = 1,
                    consecutiveCorrect = 2
                )
            ),
            reviewedDateIso = "2026-12-31",
            todayReviewedCount = 7
        )

        val encoded = VocabJsonCodec.encode(original)
        val decoded = VocabJsonCodec.decode(encoded)

        assertEquals(original.reviewedDateIso, decoded.reviewedDateIso)
        assertEquals(original.todayReviewedCount, decoded.todayReviewedCount)
        assertEquals(1, decoded.words.size)
        assertEquals(original.words.first(), decoded.words.first())
    }
}
