package com.local.studyplayer.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test
    fun selectionToolbar_consumesActiveOrJustDismissedTap_andAllowsSeekAfterExplicitAction() {
        var nowMs = 1_000L
        val toolbar = SubtitleSelectionToolbar(clockMs = { nowMs })

        // Initially no selection -> tap should seek directly
        assertFalse(toolbar.consumeSelectionIfActiveOrJustDismissed())

        // Selection active -> tap consumes selection instead of seeking
        toolbar.showMenu(Rect.Zero, onCopyRequested = {}, onPasteRequested = null, onCutRequested = null, onSelectAllRequested = {})
        assertTrue(toolbar.consumeSelectionIfActiveOrJustDismissed())

        // Implicit hide (from SelectionContainer tap-to-release) within window -> consumes same tap
        toolbar.hide()
        nowMs += 30L
        assertTrue(toolbar.consumeSelectionIfActiveOrJustDismissed())
        // Subsequent tap should seek normally
        assertFalse(toolbar.consumeSelectionIfActiveOrJustDismissed())

        // Explicit hideAfterAction (from Copy / Translate / Cancel) -> next tap seeks immediately
        toolbar.showMenu(Rect.Zero, onCopyRequested = {}, onPasteRequested = null, onCutRequested = null, onSelectAllRequested = {})
        toolbar.hideAfterAction()
        nowMs += 10L
        assertFalse(toolbar.consumeSelectionIfActiveOrJustDismissed())
    }

    @Test
    fun computeSelectionToolbarOffset_placesDirectlyAboveSelectedTextAndClampsEdges() {
        val containerSize = IntSize(width = 1080, height = 2200)
        val toolbarSize = IntSize(width = 500, height = 100)

        // Centered selection in middle of screen -> centered above selection top
        val midOffset = computeSelectionToolbarOffset(
            anchorRectInRoot = Rect(left = 300f, top = 900f, right = 700f, bottom = 960f),
            containerOriginInRoot = Offset.Zero,
            containerSize = containerSize,
            toolbarSize = toolbarSize,
            topSafeInsetPx = 80,
            horizontalMarginPx = 24,
            gapAbovePx = 20,
            gapBelowPx = 60
        )
        assertEquals(IntOffset(250, 780), midOffset)

        // Near left edge -> clamps x to horizontalMarginPx
        val leftOffset = computeSelectionToolbarOffset(
            anchorRectInRoot = Rect(left = 10f, top = 900f, right = 90f, bottom = 960f),
            containerOriginInRoot = Offset.Zero,
            containerSize = containerSize,
            toolbarSize = toolbarSize,
            topSafeInsetPx = 80,
            horizontalMarginPx = 24,
            gapAbovePx = 20,
            gapBelowPx = 60
        )
        assertEquals(IntOffset(24, 780), leftOffset)

        // Near top edge with no room above -> falls back cleanly below selection
        val topOffset = computeSelectionToolbarOffset(
            anchorRectInRoot = Rect(left = 400f, top = 120f, right = 600f, bottom = 180f),
            containerOriginInRoot = Offset.Zero,
            containerSize = containerSize,
            toolbarSize = toolbarSize,
            topSafeInsetPx = 80,
            horizontalMarginPx = 24,
            gapAbovePx = 20,
            gapBelowPx = 60
        )
        assertEquals(IntOffset(250, 240), topOffset)
    }
}
