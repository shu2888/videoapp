package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.SubtitleCue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WordTimingEngineTest {

    @Test
    fun parseVttInlineWordTimings_extractsExactWordTimestamps() {
        val raw = "Yes, <00:00:01.200><c>I</c> <00:00:01.400><c>am</c> <00:00:01.650><c>meeting</c> <00:00:02.150><c>my</c> <00:00:02.350><c>sister.</c>"
        val timings = WordTimingEngine.parseVttInlineWordTimings(raw, cueStartMs = 1000L, cueEndMs = 2900L)

        assertEquals(6, timings.size)
        assertEquals("Yes,", timings[0].word)
        assertEquals(1000L, timings[0].startMs)
        assertEquals(1200L, timings[0].endMs)
        assertEquals("meeting", timings[3].word)
        assertEquals(1650L, timings[3].startMs)
        assertEquals(2150L, timings[3].endMs)

        // Check live active word lookup
        assertEquals(0, WordTimingEngine.findActiveWordIndex(timings, 1050L))
        assertEquals(1, WordTimingEngine.findActiveWordIndex(timings, 1250L))
        assertEquals(3, WordTimingEngine.findActiveWordIndex(timings, 1800L))
        assertEquals(5, WordTimingEngine.findActiveWordIndex(timings, 2800L))
    }

    @Test
    fun parseAssKaraokeWordTimings_extractsCentisecondKaraokeDurations() {
        val raw = """{\k40}Yes, {\kf20}I {\k20}am {\k50}meeting"""
        val timings = WordTimingEngine.parseAssKaraokeWordTimings(raw, cueStartMs = 2000L, cueEndMs = 3300L)

        assertEquals(4, timings.size)
        assertEquals("Yes,", timings[0].word)
        assertEquals(2000L, timings[0].startMs)
        assertEquals(2400L, timings[0].endMs)
        assertEquals("meeting", timings[3].word)
        assertEquals(2800L, timings[3].startMs)
        assertEquals(3300L, timings[3].endMs)
    }

    @Test
    fun estimateWordTimings_weightsLongerContentWordsOverFunctionWords() {
        val sentence = "Yes, I am meeting my sister for dinner."
        val timings = WordTimingEngine.estimateWordTimings(sentence, startMs = 1000L, endMs = 4200L)

        assertEquals(8, timings.size)
        assertEquals(1000L, timings.first().startMs)
        assertEquals(4200L, timings.last().endMs)

        val amDur = timings[2].endMs - timings[2].startMs
        val meetingDur = timings[3].endMs - timings[3].startMs
        assertTrue("Expected 'meeting' ($meetingDur ms) to last longer than 'am' ($amDur ms)", meetingDur > amDur)

        // Monotonic progression across all words
        for (i in 1 until timings.size) {
            assertTrue(timings[i].startMs >= timings[i - 1].startMs)
            assertTrue(timings[i].endMs > timings[i].startMs)
        }
    }

    @Test
    fun subtitleParser_extractsVttWordTimingsAutomatically() {
        val vtt = """
            WEBVTT

            00:00:01.000 --> 00:00:03.000
            Yes, <00:00:01.300><c>I</c> <00:00:01.550><c>am</c> <00:00:01.800><c>meeting</c>
            是的，我要去见面
        """.trimIndent()

        val cues = SubtitleParser.parseText(vtt, "sample.vtt")
        assertEquals(1, cues.size)
        assertEquals("Yes, I am meeting", cues[0].primaryText)
        assertEquals("是的，我要去见面", cues[0].secondaryText)
        assertEquals(4, cues[0].wordTimings.size)
        assertEquals(1800L, cues[0].wordTimings[3].startMs)
    }

    @Test
    fun whisperVerboseJson_attachesExactWordTimingsToSegments() {
        val json = """
            {
              "segments": [
                {"start": 1.0, "end": 3.0, "text": "Yes, I am meeting"}
              ],
              "words": [
                {"word": "Yes,", "start": 1.0, "end": 1.35},
                {"word": "I", "start": 1.35, "end": 1.55},
                {"word": "am", "start": 1.55, "end": 1.80},
                {"word": "meeting", "start": 1.80, "end": 2.90}
              ]
            }
        """.trimIndent()

        val cues = AiSubtitleGenerator.parseTranscriptionResponse(json, chunkStartOffsetMs = 10_000L, chunkDurationMs = 5_000L)
        assertEquals(1, cues.size)
        val resolved = WordTimingEngine.resolveWordTimings(cues[0])
        assertEquals(4, resolved.size)
        assertEquals(11_800L, resolved[3].startMs)
        assertEquals(3, WordTimingEngine.findActiveWordIndex(resolved, 12_100L))
    }

    @Test
    fun resolveWordTimings_fallsBackCleanlyForPlainSrtCue() {
        val cue = SubtitleCue(
            index = 0,
            startMs = 5000L,
            endMs = 7000L,
            primaryText = "Oh, that's so nice.",
            secondaryText = "哦，那太好了。"
        )
        val timings = WordTimingEngine.resolveWordTimings(cue)
        assertEquals(4, timings.size)
        assertEquals(0, WordTimingEngine.findActiveWordIndex(timings, 5050L))
        assertEquals(3, WordTimingEngine.findActiveWordIndex(timings, 6950L))
    }
}
