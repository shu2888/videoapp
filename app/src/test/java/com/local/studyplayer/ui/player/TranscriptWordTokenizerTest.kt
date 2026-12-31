package com.local.studyplayer.ui.player

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.WordTiming
import com.local.studyplayer.data.storage.PreferencesStore
import com.local.studyplayer.data.storage.SubtitleCueEdit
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

    @Test
    fun subtitleCueEdits_roundTripJsonAndApplyCleanly() {
        val originalEdits = mapOf(
            0 to SubtitleCueEdit(primaryText = "Hello world!", secondaryText = "你好，世界！"),
            2 to SubtitleCueEdit(primaryText = "Line three", secondaryText = "")
        )
        val encoded = PreferencesStore.encodeSubtitleCueEdits(originalEdits)
        val decoded = PreferencesStore.decodeSubtitleCueEdits(encoded)
        assertEquals(originalEdits, decoded)

        val cues = listOf(
            SubtitleCue(
                index = 0,
                startMs = 0L,
                endMs = 2000L,
                primaryText = "Hello word",
                secondaryText = "旧译文",
                wordTimings = listOf(WordTiming("Hello", 0L, 1000L), WordTiming("word", 1000L, 2000L))
            ),
            SubtitleCue(
                index = 1,
                startMs = 2000L,
                endMs = 4000L,
                primaryText = "Unchanged",
                secondaryText = "保持不变",
                wordTimings = listOf(WordTiming("Unchanged", 2000L, 4000L))
            ),
            SubtitleCue(
                index = 2,
                startMs = 4000L,
                endMs = 6000L,
                primaryText = "Line three",
                secondaryText = "第三行",
                wordTimings = listOf(WordTiming("Line", 4000L, 5000L), WordTiming("three", 5000L, 6000L))
            )
        )

        val updated = applySubtitleCueEdits(cues, decoded)
        // Cue 0: primary changed -> text updated & stale wordTimings cleared for fresh estimation
        assertEquals("Hello world!", updated[0].primaryText)
        assertEquals("你好，世界！", updated[0].secondaryText)
        assertTrue(updated[0].wordTimings.isEmpty())
        // Cue 1: untouched
        assertEquals(cues[1], updated[1])
        // Cue 2: only secondary changed -> existing wordTimings preserved
        assertEquals("Line three", updated[2].primaryText)
        assertEquals("", updated[2].secondaryText)
        assertEquals(2, updated[2].wordTimings.size)
    }

    @Test
    fun subtitleEditorHelpers_splitMergeAndFormatTenthsCleanly() {
        assertEquals("00:04.0", formatEditorTimeTenths(4_000L))
        assertEquals("00:05.8", formatEditorTimeTenths(5_800L))
        assertEquals("1:02:03.5", formatEditorTimeTenths(3_723_500L))

        // Cursor-based split
        val (cLeft, cRight) = splitTextAtCursorOrMidpoint("Hi, what can I get for you today?", cursor = 14)
        assertEquals("Hi, what can I", cLeft)
        assertEquals("get for you today?", cRight)

        // Automatic midpoint split on English sentence & Chinese punctuation
        val (zhLeft, zhRight) = splitTextAtCursorOrMidpoint("嗨，今天有什么可以帮您的吗？", cursor = null)
        assertTrue(zhLeft.isNotEmpty() && zhRight.isNotEmpty())
        assertEquals("嗨，今天有什么可以帮您的吗？", zhLeft + zhRight)

        // Smart merge spacing: space for English, seamless join for CJK
        assertEquals("Hello world! How are you?", joinMergedSubtitleLines("Hello world!", "How are you?"))
        assertEquals("你好世界，今天怎么样？", joinMergedSubtitleLines("你好世界，", "今天怎么样？"))
    }
}
