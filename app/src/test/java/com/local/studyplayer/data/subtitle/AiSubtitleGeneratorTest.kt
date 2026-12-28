package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
    fun parseTranscriptionResponse_returnsEmptyForSilentJsonAndSplitsCjkSentences() {
        val silent = AiSubtitleGenerator.parseTranscriptionResponse(
            responseBody = """{"text": "   "}""",
            chunkStartOffsetMs = 0L,
            chunkDurationMs = 25_000L
        )
        assertTrue(silent.isEmpty())

        val cjk = AiSubtitleGenerator.parseTranscriptionResponse(
            responseBody = """{"text": "你好，欢迎回来。今天我们来学习英语！准备好了吗？"}""",
            chunkStartOffsetMs = 25_000L,
            chunkDurationMs = 15_000L
        )
        assertEquals(3, cjk.size)
        assertEquals("你好，欢迎回来。", cjk[0].primaryText)
        assertEquals("今天我们来学习英语！", cjk[1].primaryText)
        assertEquals("准备好了吗？", cjk[2].primaryText)
        assertEquals(25_000L, cjk[0].startMs)
    }

    @Test
    fun normalizeEndpoint_autoInsertsV1ForBareHostsOnly() {
        assertEquals(
            "https://api.siliconflow.cn/v1/audio/transcriptions",
            AiSubtitleGenerator.normalizeEndpoint("https://api.siliconflow.cn", "audio/transcriptions")
        )
        assertEquals(
            "https://api.siliconflow.cn/v1/audio/transcriptions",
            AiSubtitleGenerator.normalizeEndpoint("https://api.siliconflow.cn/v1/", "audio/transcriptions")
        )
        assertEquals(
            "https://api.groq.com/openai/v1/audio/transcriptions",
            AiSubtitleGenerator.normalizeEndpoint("https://api.groq.com/openai/v1", "audio/transcriptions")
        )
        assertEquals(
            "https://open.bigmodel.cn/api/paas/v4/chat/completions",
            AiSubtitleGenerator.normalizeEndpoint("https://open.bigmodel.cn/api/paas/v4", "chat/completions")
        )
    }

    @Test
    fun isNonTimestampAsr_distinguishesSiliconFlowFromWhisper() {
        assertTrue(
            AiSubtitleGenerator.isNonTimestampAsr(
                AiApiConfig(
                    asrBaseUrl = "https://api.siliconflow.cn/v1",
                    asrModel = "FunAudioLLM/SenseVoiceSmall"
                )
            )
        )
        assertFalse(
            AiSubtitleGenerator.isNonTimestampAsr(
                AiApiConfig(
                    asrBaseUrl = "https://api.groq.com/openai/v1",
                    asrModel = "whisper-large-v3-turbo"
                )
            )
        )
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

    @Test
    fun parseManualTranslationResponse_handlesJsonThinkTagsAndPlainFallback() {
        val fencedWithThink = """
            <think>analyzing word</think>
            ```json
            {"translation": "顽强的；坚持不懈的", "details": "adj. /təˈneɪʃəs/\n例句：She is tenacious in her pursuit of truth."}
            ```
        """.trimIndent()
        val (t1, d1) = AiSubtitleGenerator.parseManualTranslationResponse(fencedWithThink)
        assertEquals("顽强的；坚持不懈的", t1)
        assertTrue(d1.contains("təˈneɪʃəs"))

        val plain = "这很有道理。\nmake sense：有道理，讲得通"
        val (t2, d2) = AiSubtitleGenerator.parseManualTranslationResponse(plain)
        assertEquals("这很有道理。", t2)
        assertEquals("make sense：有道理，讲得通", d2)
    }

    @Test
    fun aiApiConfig_isChatConfiguredWorksWithoutAsr() {
        val chatOnly = AiApiConfig(
            asrBaseUrl = "",
            asrApiKey = "",
            asrModel = "",
            useSameEndpointForTranslation = false,
            chatBaseUrl = "https://maas-api.antdigital.com/v1",
            chatApiKey = "sk-test",
            chatModel = "deepseek-flash"
        )
        assertTrue(chatOnly.isChatConfigured)
        assertFalse(chatOnly.isConfigured)
    }
}
