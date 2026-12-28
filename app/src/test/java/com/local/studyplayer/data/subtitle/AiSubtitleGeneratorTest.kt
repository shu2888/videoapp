package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
    fun baiduTranslate_computeSignMatchesOfficialBaiduVector() {
        // Official Baidu Translate API documentation test vector
        val sign = BaiduTranslateClient.computeSign(
            appId = "2015063000000001",
            query = "apple",
            salt = "1435660288",
            secretKey = "12345678"
        )
        assertEquals("f89f9594663708c1605f3d736d01d2d4", sign)
    }

    @Test
    fun baiduTranslate_parsesMultiLineResultAndRateLimitRetry() {
        val okJson = """
            {
              "from": "en",
              "to": "zh",
              "trans_result": [
                {"src": "Do you mind?", "dst": "你介意吗？"},
                {"src": "Not at all.", "dst": "一点也不介意。"}
              ]
            }
        """.trimIndent()
        val parsed = BaiduTranslateClient.parseResponseOrThrow(okJson)!!
        assertEquals("en", parsed.fromLang)
        assertEquals("zh", parsed.toLang)
        assertEquals(2, parsed.pairs.size)
        assertEquals("你介意吗？", parsed.pairs[0].second)
        assertEquals("一点也不介意。", parsed.pairs[1].second)

        val rateLimited = """{"error_code": "54003", "error_msg": "Invalid Access Limit"}"""
        assertNull(BaiduTranslateClient.parseResponseOrThrow(rateLimited))
    }

    @Test
    fun aiApiConfig_isBaiduTranslateConfiguredWorksIndependentlyOfAsr() {
        val baiduOnly = AiApiConfig(
            asrBaseUrl = "",
            asrApiKey = "",
            asrModel = "",
            baiduAppId = "202612280001",
            baiduSecretKey = "secret123"
        )
        assertTrue(baiduOnly.isBaiduTranslateConfigured)
        assertFalse(baiduOnly.isConfigured)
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
    fun dictionaryParser_extractsPhoneticsPosAndBilingualExamples() {
        val youdaoJson = """
            {
              "ec": {
                "word": {
                  "ukphone": "təˈneɪʃəs",
                  "usphone": "təˈneɪʃəs",
                  "ukspeech": "tenacious&type=1",
                  "usspeech": "tenacious&type=2",
                  "trs": [
                    {"pos": "adj.", "tran": "顽强的，坚韧不拔的"}
                  ],
                  "wfs": [
                    {"wf": {"name": "比较级", "value": "more tenacious"}}
                  ]
                }
              },
              "blng_sents_part": {
                "sentence-pair": [
                  {
                    "sentence": "She's a tenacious woman. She never gives up.",
                    "sentence-translation": "她是个坚毅的人，从不放弃。"
                  }
                ]
              }
            }
        """.trimIndent()
        val extra = BaiduTranslateClient.parseYoudaoDictionaryJson(youdaoJson, "tenacious")!!
        assertEquals("təˈneɪʃəs", extra.ukPhonetic)
        assertEquals("təˈneɪʃəs", extra.usPhonetic)
        assertTrue(extra.usAudioUrl.contains("dictvoice"))
        assertEquals(1, extra.partsOfSpeech.size)
        assertEquals("adj.", extra.partsOfSpeech[0].pos)
        assertEquals("顽强的，坚韧不拔的", extra.partsOfSpeech[0].meaning)
        assertEquals(1, extra.examples.size)
        assertEquals("她是个坚毅的人，从不放弃。", extra.examples[0].translation)

        val freeDictJson = """
            [{
              "word": "run",
              "phonetic": "/rʌn/",
              "meanings": [
                {
                  "partOfSpeech": "verb",
                  "definitions": [
                    {"definition": "Move at a speed faster than a walk.", "example": "He can run very fast."}
                  ]
                }
              ]
            }]
        """.trimIndent()
        val fallback = BaiduTranslateClient.parseFreeDictionaryJson(freeDictJson)!!
        assertEquals("rʌn", fallback.usPhonetic)
        assertEquals("v.", fallback.partsOfSpeech[0].pos)
        assertEquals("He can run very fast.", fallback.examples[0].original)
    }
}
