package com.local.studyplayer.data.subtitle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class SubtitleParserTest {

    @Test
    fun parseBilingualSrt_splitsEnglishAndChineseCleanly() {
        val srt = """
            1
            00:00:01,500 --> 00:00:05,200
            Excuse me, do you mind?
            Everywhere else is full.
            打扰一下，你介意我坐在这儿吗？其他车厢都满了。

            2
            00:00:06,000 --> 00:00:08,800
            <i>Not at all.</i>
            一点也不介意。
        """.trimIndent()

        val cues = SubtitleParser.parseText(srt, "harry_potter.srt")
        assertEquals(2, cues.size)

        assertEquals(1500L, cues[0].startMs)
        assertEquals(5200L, cues[0].endMs)
        assertEquals("Excuse me, do you mind?\nEverywhere else is full.", cues[0].primaryText)
        assertEquals("打扰一下，你介意我坐在这儿吗？其他车厢都满了。", cues[0].secondaryText)

        assertEquals("Not at all.", cues[1].primaryText)
        assertEquals("一点也不介意。", cues[1].secondaryText)
    }

    @Test
    fun parseVtt_supportsShortTimestamps() {
        val vtt = """
            WEBVTT

            00:02.100 --> 00:04.900
            Hello there!
            你好呀！
        """.trimIndent()

        val cues = SubtitleParser.parseText(vtt, "sample.vtt")
        assertEquals(1, cues.size)
        assertEquals(2100L, cues[0].startMs)
        assertEquals(4900L, cues[0].endMs)
        assertEquals("Hello there!", cues[0].primaryText)
        assertEquals("你好呀！", cues[0].secondaryText)
    }

    @Test
    fun parseAss_stripsOverrideTagsAndSplitsLines() {
        val ass = """
            [Script Info]
            Title: Test

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:10.50,0:00:14.25,Default,,0,0,0,,{\an8}Welcome to Hogwarts!\N欢迎来到霍格沃茨！
        """.trimIndent()

        val cues = SubtitleParser.parseText(ass, "clip.ass")
        assertEquals(1, cues.size)
        assertEquals(10500L, cues[0].startMs)
        assertEquals(14250L, cues[0].endMs)
        assertEquals("Welcome to Hogwarts!", cues[0].primaryText)
        assertEquals("欢迎来到霍格沃茨！", cues[0].secondaryText)
    }

    @Test
    fun mergeTracks_combinesSeparateEnAndZhFiles() {
        val en = SubtitleParser.parseText(
            """
            1
            00:00:01,000 --> 00:00:04,000
            I'm Ron, by the way.
            """.trimIndent(),
            "clip.en.srt"
        )
        val zh = SubtitleParser.parseText(
            """
            1
            00:00:01,100 --> 00:00:03,900
            顺便说一下，我是罗恩。
            """.trimIndent(),
            "clip.zh.srt"
        )

        val merged = SubtitleParser.mergeTracks(en, zh)
        assertEquals(1, merged.size)
        assertEquals("I'm Ron, by the way.", merged[0].primaryText)
        assertEquals("顺便说一下，我是罗恩。", merged[0].secondaryText)
    }

    @Test
    fun findActiveCueIndex_respectsOffset() {
        val srt = """
            1
            00:00:02,000 --> 00:00:04,000
            First line

            2
            00:00:06,000 --> 00:00:08,000
            Second line
        """.trimIndent()
        val cues = SubtitleParser.parseText(srt, "test.srt")

        assertEquals(-1, SubtitleParser.findActiveCueIndex(cues, 1500L))
        assertEquals(0, SubtitleParser.findActiveCueIndex(cues, 2500L))
        assertEquals(-1, SubtitleParser.findActiveCueIndex(cues, 5000L))
        assertEquals(1, SubtitleParser.findActiveCueIndex(cues, 6500L))
        // With +1000ms offset, position 5500ms resolves to 6500ms -> cue 1
        assertEquals(1, SubtitleParser.findActiveCueIndex(cues, 5500L, offsetMs = 1000L))
    }

    @Test
    fun decodeBytes_fallsBackToGb18030ForChineseSrt() {
        val original = "打扰一下，你介意我坐在这儿吗？"
        val gbBytes = original.toByteArray(Charset.forName("GB18030"))
        val decoded = SubtitleParser.decodeBytes(gbBytes)
        assertTrue(decoded.contains("打扰一下"))
        assertEquals(original, decoded)
    }

    @Test
    fun updateAssDialogueLine_preservesHeadersStylesAndOverrideTags() {
        val ass = """
            [Script Info]
            Title: Slow English Story
            ScriptType: v4.00+

            [V4+ Styles]
            Format: Name, Fontname, Fontsize
            Style: Default,Arial,20

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:04.20,Default,,0,0,0,,{\an2}Hello world!\N{\fs16}旧中文
            Dialogue: 0,0:00:05.00,0:00:08.00,Default,,0,0,0,,{\k40}Second {\k50}line\N第二句
        """.trimIndent()

        val cues = SubtitleParser.parseText(ass, "story.ass")
        assertEquals(2, cues.size)

        // Edit cue 0 (bilingual with non-karaoke style tags)
        val edited1 = SubtitleParser.updateAssDialogueLine(
            rawContent = ass,
            targetCue = cues[0],
            newPrimary = "Hello everyone, welcome!",
            newSecondary = "大家好，欢迎！"
        )!!
        assertTrue(edited1.contains("[Script Info]"))
        assertTrue(edited1.contains("Style: Default,Arial,20"))
        assertTrue(
            edited1.contains(
                "Dialogue: 0,0:00:01.00,0:00:04.20,Default,,0,0,0,,{\\an2}Hello everyone, welcome!\\N{\\fs16}大家好，欢迎！"
            )
        )
        // Cue 1 untouched
        assertTrue(edited1.contains("Dialogue: 0,0:00:05.00,0:00:08.00,Default,,0,0,0,,{\\k40}Second {\\k50}line\\N第二句"))

        // Re-parse verifies clean round-trip
        val reparsed = SubtitleParser.parseText(edited1, "story.ass")
        assertEquals("Hello everyone, welcome!", reparsed[0].primaryText)
        assertEquals("大家好，欢迎！", reparsed[0].secondaryText)

        // Edit cue 1 (had karaoke tags -> replaced cleanly without broken {\k..} prefix)
        val edited2 = SubtitleParser.updateAssDialogueLine(
            rawContent = edited1,
            targetCue = reparsed[1],
            newPrimary = "Updated second line",
            newSecondary = "更新后的第二句"
        )!!
        assertTrue(
            edited2.contains(
                "Dialogue: 0,0:00:05.00,0:00:08.00,Default,,0,0,0,,Updated second line\\N更新后的第二句"
            )
        )
    }

    @Test
    fun updateAssDialogueLine_disambiguatesSameTimestampDialoguesBySourceLine() {
        val ass = """
            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:01.00,0:00:04.00,EN,,0,0,0,,Original English
            Dialogue: 0,0:00:01.00,0:00:04.00,ZH,,0,0,0,,原始中文
        """.trimIndent()

        val cues = SubtitleParser.parseText(ass, "dual.ass")
        assertEquals(2, cues.size)

        val edited = SubtitleParser.updateAssDialogueLine(
            rawContent = ass,
            targetCue = cues[1],
            newPrimary = "修改后的中文",
            newSecondary = ""
        )!!
        assertTrue(edited.contains("Dialogue: 0,0:00:01.00,0:00:04.00,EN,,0,0,0,,Original English"))
        assertTrue(edited.contains("Dialogue: 0,0:00:01.00,0:00:04.00,ZH,,0,0,0,,修改后的中文"))
    }

    @Test
    fun assOperations_updateTimeDeleteSplitAndMerge_preserveStylesAndHeaders() {
        val ass = """
            [Script Info]
            Title: Cafe

            [Events]
            Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
            Dialogue: 0,0:00:04.00,0:00:05.80,Default,,0,0,0,,{\an2}Hi, what can I get for you today?\N嗨，今天有什么可以帮您的吗？
            Dialogue: 0,0:00:06.00,0:00:08.50,Default,,0,0,0,,I'd like a latte, please.\N我想要一杯拿铁。
        """.trimIndent()

        val cues = SubtitleParser.parseText(ass, "cafe.ass")
        assertEquals(2, cues.size)

        // 1. Update start & end timestamps + text
        val updatedTime = SubtitleParser.updateAssDialogueLine(
            rawContent = ass,
            targetCue = cues[0],
            newPrimary = "Hi, what can I get you?",
            newSecondary = "嗨，请问您想点什么？",
            newStartMs = 3_900L,
            newEndMs = 5_900L
        )!!
        assertTrue(
            updatedTime.contains(
                "Dialogue: 0,0:00:03.90,0:00:05.90,Default,,0,0,0,,{\\an2}Hi, what can I get you?\\N嗨，请问您想点什么？"
            )
        )

        // 2. Split cue 0 into two lines preserving style & override tag
        val firstHalf = cues[0].copy(endMs = 4_900L, primaryText = "Hi,", secondaryText = "嗨，")
        val secondHalf = cues[0].copy(startMs = 4_900L, primaryText = "what can I get for you today?", secondaryText = "今天有什么可以帮您的吗？")
        val splitAss = SubtitleParser.splitAssDialogueLine(ass, cues[0], firstHalf, secondHalf)!!
        val splitCues = SubtitleParser.parseText(splitAss, "cafe.ass")
        assertEquals(3, splitCues.size)
        assertEquals(4_900L, splitCues[0].endMs)
        assertEquals("Hi,", splitCues[0].primaryText)
        assertEquals(4_900L, splitCues[1].startMs)
        assertEquals("what can I get for you today?", splitCues[1].primaryText)

        // 3. Merge cue 0 + cue 1 into one line
        val mergedCue = cues[0].copy(
            endMs = cues[1].endMs,
            primaryText = "Hi, what can I get for you today? I'd like a latte, please.",
            secondaryText = "嗨，今天有什么可以帮您的吗？我想要一杯拿铁。"
        )
        val mergedAss = SubtitleParser.mergeAssDialogueLines(ass, cues[0], cues[1], mergedCue)!!
        val mergedCues = SubtitleParser.parseText(mergedAss, "cafe.ass")
        assertEquals(1, mergedCues.size)
        assertEquals(4_000L, mergedCues[0].startMs)
        assertEquals(8_500L, mergedCues[0].endMs)
        assertEquals("Hi, what can I get for you today? I'd like a latte, please.", mergedCues[0].primaryText)

        // 4. Delete cue 0
        val deletedAss = SubtitleParser.deleteAssDialogueLine(ass, cues[0])!!
        val deletedCues = SubtitleParser.parseText(deletedAss, "cafe.ass")
        assertEquals(1, deletedCues.size)
        assertEquals("I'd like a latte, please.", deletedCues[0].primaryText)
    }
}
