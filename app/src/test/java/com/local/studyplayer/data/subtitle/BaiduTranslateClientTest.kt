package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BaiduTranslateClientTest {

    @Test
    fun baiduTranslate_computeSignMatchesOfficialBaiduVector() {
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
    fun aiApiConfig_tracksBaiduCredentialsCleanly() {
        val configured = AiApiConfig(
            baiduAppId = "202612280001",
            baiduSecretKey = "secret123"
        )
        assertTrue(configured.isBaiduTranslateConfigured)
        assertFalse(AiApiConfig().isBaiduTranslateConfigured)
    }

    @Test
    fun subtitleParser_toSrtStringRoundTripsBilingualSrtCleanly() {
        val cues = listOf(
            SubtitleCue(0, 1500L, 4200L, "Do you mind?", "你介意吗？"),
            SubtitleCue(1, 5000L, 7800L, "Not at all.", "一点也不介意。")
        )
        val srt = SubtitleParser.toSrtString(cues)
        val parsed = SubtitleParser.parseText(srt, "exported.srt")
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
