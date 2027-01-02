package com.local.studyplayer.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SentenceAnalysisClientTest {

    @Test
    fun normalizeChatCompletionsUrlHandlesCommonVariants() {
        assertEquals(
            "https://api.deepseek.com/v1/chat/completions",
            SentenceAnalysisClient.normalizeChatCompletionsUrl("https://api.deepseek.com")
        )
        assertEquals(
            "https://api.siliconflow.cn/v1/chat/completions",
            SentenceAnalysisClient.normalizeChatCompletionsUrl("https://api.siliconflow.cn/v1/")
        )
        assertEquals(
            "https://relay.example.com/v1/chat/completions",
            SentenceAnalysisClient.normalizeChatCompletionsUrl("https://relay.example.com/v1/chat/completions")
        )
    }

    @Test
    fun parseLlmAnalysisJsonHandlesMarkdownFencedJson() {
        val raw = """
            ```json
            {
              "translation": "一旦我们拥有某样东西，马上就会想出新的渴求之物。",
              "structures": [
                {
                  "segment": "The moment that we have something",
                  "role": "时间状语从句",
                  "partOfSpeech": "从句",
                  "explanation": "the moment that 相当于 as soon as，引导时间状语从句。"
                },
                {
                  "segment": "we",
                  "role": "主语",
                  "partOfSpeech": "代词",
                  "explanation": "主句主语。"
                },
                {
                  "segment": "come up with",
                  "role": "谓语",
                  "partOfSpeech": "动词短语",
                  "explanation": "固定短语动词，作主句谓语。"
                }
              ]
            }
            ```
        """.trimIndent()

        val result = SentenceAnalysisClient.parseLlmAnalysisJson(
            rawContent = raw,
            sentence = "The moment that we have something, we come up with something new to want.",
            modelName = "deepseek-chat"
        )

        assertTrue(result.isAiGenerated)
        assertEquals("一旦我们拥有某样东西，马上就会想出新的渴求之物。", result.translation)
        assertEquals(3, result.structures.size)
        assertEquals("The moment that we have something", result.structures[0].segment)
        assertEquals("时间状语从句 · 从句", result.structures[0].roleTag)
        assertEquals("come up with", result.structures[2].segment)
        assertEquals("谓语 · 动词短语", result.structures[2].roleTag)
    }

    @Test
    fun analyzeLocallyBreaksDownReferenceSentenceCleanly() {
        val sentence = "The moment that we have something, we come up with something new to want."
        val result = SentenceAnalysisClient.analyzeLocally(
            sentence = sentence,
            existingTranslation = "一旦我们拥有某样东西，马上就会想出新的渴求之物。"
        )

        assertFalse(result.isAiGenerated)
        assertEquals("一旦我们拥有某样东西，马上就会想出新的渴求之物。", result.translation)
        val segments = result.structures.map { it.segment }
        assertEquals(
            listOf(
                "The moment that we have something",
                "we",
                "come up with",
                "something",
                "new",
                "to want"
            ),
            segments
        )
        assertEquals("时间状语从句 · 从句", result.structures[0].roleTag)
        assertEquals("主语 · 代词", result.structures[1].roleTag)
        assertEquals("谓语 · 动词短语", result.structures[2].roleTag)
        assertEquals("宾语 · 代词", result.structures[3].roleTag)
        assertEquals("定语 · 形容词", result.structures[4].roleTag)
        assertEquals("定语 · 不定式短语", result.structures[5].roleTag)
    }

    @Test
    fun analyzeLocallyDetectsWhClauseAndNegativeModal() {
        val sentence = "You cannot overestimate how insatiable human desire is."
        val result = SentenceAnalysisClient.analyzeLocally(sentence, "")

        assertTrue(result.structures.any { it.segment == "You" && it.role == "主语" })
        assertTrue(result.structures.any { it.segment == "cannot overestimate" && it.role == "谓语" })
        assertTrue(
            result.structures.any {
                it.segment == "how insatiable human desire is" && it.partOfSpeech == "从句"
            }
        )
    }
}
