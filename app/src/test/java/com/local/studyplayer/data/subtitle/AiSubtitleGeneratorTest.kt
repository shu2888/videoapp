package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Test

class AiSubtitleGeneratorTest {

    @Test
    fun parseTranscriptionResponse_shiftsSrtTimestampsByChunkOffset() {
        val srt = """
            1
            00:00:01,000 --> 00:00:03,500
            Welcome back everyone.
        """.trimIndent()

        val cues = AiSubtitleGenerator.parseTranscriptionResponse(
            responseBody = srt,
            chunkStartOffsetMs = 60_000L,
            chunkDurationMs = 10_000L
        )
        assertEquals(1, cues.size)
        assertEquals(61_000L, cues[0].startMs)
        assertEquals(63_500L, cues[0].endMs)
        assertEquals("Welcome back everyone.", cues[0].primaryText)
    }

    @Test
    fun parseTranscriptionResponse_parsesVerboseJsonSegments() {
        val json = """
            {
              "text": "Hello world. How are you?",
              "segments": [
                {"start": 0.5, "end": 2.0, "text": " Hello world. "},
                {"start": 2.2, "end": 4.1, "text": "How are you?"}
              ]
            }
        """.trimIndent()

        val cues = AiSubtitleGenerator.parseTranscriptionResponse(
            responseBody = json,
            chunkStartOffsetMs = 10_000L,
            chunkDurationMs = 5_000L
        )
        assertEquals(2, cues.size)
        assertEquals(10_500L, cues[0].startMs)
        assertEquals(12_000L, cues[0].endMs)
        assertEquals("Hello world.", cues[0].primaryText)
        assertEquals(12_200L, cues[1].startMs)
        assertEquals("How are you?", cues[1].primaryText)
    }

    @Test
    fun parseNumberedTranslations_handlesBracketsDotsAndColons() {
        val llmOutput = """
            [1] 打扰一下，你介意我坐这儿吗？
            2. 其他车厢都满了。
            3：没关系，请坐。
        """.trimIndent()

        val parsed = AiSubtitleGenerator.parseNumberedTranslations(llmOutput, expectedCount = 3)
        assertEquals(3, parsed.size)
        assertEquals("打扰一下，你介意我坐这儿吗？", parsed[1])
        assertEquals("其他车厢都满了。", parsed[2])
        assertEquals("没关系，请坐。", parsed[3])
    }

    @Test
    fun aiSubtitleCache_roundTripsBilingualSrtCleanly() {
        val cues = listOf(
            SubtitleCue(0, 1500L, 4200L, "Do you mind?", "你介意吗？"),
            SubtitleCue(1, 5000L, 7800L, "Not at all.", "一点也不介意。")
        )
        val srt = AiSubtitleCache.toSrtString(cues)
        val parsed = SubtitleParser.parseText(srt, "cached.srt")
        assertEquals(2, parsed.size)
        assertEquals("Do you mind?", parsed[0].primaryText)
        assertEquals("你介意吗？", parsed[0].secondaryText)
        assertEquals(5000L, parsed[1].startMs)
        assertEquals("一点也不介意。", parsed[1].secondaryText)
    }
}
