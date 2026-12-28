package com.local.studyplayer.ui.player

import org.junit.Assert.assertEquals
import org.junit.Test

class TranscriptWordTokenizerTest {

    @Test
    fun tokenizeSubtitleWords_preservesPunctuationTokensForGreenBoxSelection() {
        val sentence = "Where being loud is mistaken for being confident and happy, where everyone has something to say, but nobody listens."
        val tokens = tokenizeSubtitleWords(sentence)

        assertEquals(19, tokens.size)
        assertEquals("Where", tokens.first())
        assertEquals("happy,", tokens[9])
        assertEquals("listens.", tokens.last())
    }

    @Test
    fun cleanWordForLookup_stripsOuterPunctuationWhileKeepingApostrophesAndHyphens() {
        assertEquals("listens", cleanWordForLookup("listens."))
        assertEquals("happy", cleanWordForLookup("happy,"))
        assertEquals("don't", cleanWordForLookup("\"don't\""))
        assertEquals("open-plan", cleanWordForLookup("(open-plan),"))
        assertEquals("world", cleanWordForLookup("world?!"))
        assertEquals("", cleanWordForLookup("   "))
    }
}
