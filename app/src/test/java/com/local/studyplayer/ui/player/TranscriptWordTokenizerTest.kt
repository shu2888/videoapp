package com.local.studyplayer.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun parseHexColorOrNull_parsesValid6And8DigitHexAndRejectsInvalid() {
        assertEquals(0xFFFF5722L, parseHexColorOrNull("#FF5722"))
        assertEquals(0xFF2FE06FL, parseHexColorOrNull("2fe06f"))
        assertEquals(0xFF38BDF8L, parseHexColorOrNull("  #8038BDF8  "))
        assertNull(parseHexColorOrNull("#FFF"))
        assertNull(parseHexColorOrNull("#GGGGGG"))
        assertNull(parseHexColorOrNull(""))
    }

    @Test
    fun formatColorHex_outputsUppercaseSixDigitRgbHex() {
        assertEquals("#2FE06F", formatColorHex(0xFF2FE06FL))
        assertEquals("#FFD54F", formatColorHex(0xFFFFD54FL))
        assertEquals("#000000", formatColorHex(0xFF000000L))
    }

    @Test
    fun fullscreenWordColorPresets_areOpaqueAndUnique() {
        assertTrue(FULLSCREEN_WORD_COLOR_PRESETS.size >= 5)
        val uniqueColors = FULLSCREEN_WORD_COLOR_PRESETS.map { it.argb }.toSet()
        assertEquals(FULLSCREEN_WORD_COLOR_PRESETS.size, uniqueColors.size)
        FULLSCREEN_WORD_COLOR_PRESETS.forEach { preset ->
            assertEquals(0xFF000000L, preset.argb and 0xFF000000L)
        }
    }

    @Test
    fun subtitleSelectionBgPresets_areOpaqueAndUnique() {
        assertTrue(SUBTITLE_SELECTION_BG_PRESETS.size >= 5)
        val uniqueColors = SUBTITLE_SELECTION_BG_PRESETS.map { it.argb }.toSet()
        assertEquals(SUBTITLE_SELECTION_BG_PRESETS.size, uniqueColors.size)
        SUBTITLE_SELECTION_BG_PRESETS.forEach { preset ->
            assertEquals(0xFF000000L, preset.argb and 0xFF000000L)
        }
    }
}
