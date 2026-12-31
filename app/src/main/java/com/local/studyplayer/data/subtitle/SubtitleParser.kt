package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.SubtitleCue
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Offline parser for SRT, WebVTT, and ASS/SSA subtitles with:
 * - Automatic charset detection (UTF-8 BOM / UTF-16 / strict UTF-8 / GB18030 fallback)
 * - Smart bilingual line splitting (separates English/Latin and CJK lines cleanly)
 * - Merging two separate language subtitle files (e.g. .en.srt + .zh.srt) by time overlap
 */
object SubtitleParser {

    private val HTML_TAG_REGEX = Regex("<[^>]+>")
    private val ASS_OVERRIDE_REGEX = Regex("\\{[^}]*\\}")
    private val SRT_TIME_REGEX = Regex(
        """(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})\s*-->\s*(\d{1,2}):(\d{2}):(\d{2})[,.](\d{1,3})"""
    )
    private val VTT_SHORT_TIME_REGEX = Regex(
        """(\d{2}):(\d{2})\.(\d{1,3})\s*-->\s*(\d{2}):(\d{2})\.(\d{1,3})"""
    )
    private val CJK_REGEX = Regex("""[\u4E00-\u9FFF\u3400-\u4DBF\u3000-\u303F\uFF00-\uFFEF]""")
    private val LATIN_REGEX = Regex("""[A-Za-z]""")

    fun decodeBytes(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        // Check BOMs first
        if (bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() &&
            bytes[1] == 0xBB.toByte() &&
            bytes[2] == 0xBF.toByte()
        ) {
            return String(bytes, 3, bytes.size - 3, StandardCharsets.UTF_8)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16LE)
        }
        if (bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
            return String(bytes, 2, bytes.size - 2, StandardCharsets.UTF_16BE)
        }
        // Try strict UTF-8
        try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            return decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            // Common for Chinese Windows-generated .srt files
        }
        return try {
            String(bytes, Charset.forName("GB18030"))
        } catch (_: Exception) {
            String(bytes, StandardCharsets.UTF_8)
        }
    }

    fun parse(inputStream: InputStream, fileName: String): List<SubtitleCue> {
        val content = decodeBytes(inputStream.readBytes())
        return parseText(content, fileName)
    }

    fun parseText(rawContent: String, fileName: String = "subtitle.srt"): List<SubtitleCue> {
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val lower = fileName.lowercase()
        val rawCues = when {
            lower.endsWith(".ass") || lower.endsWith(".ssa") -> parseAss(normalized)
            lower.endsWith(".vtt") -> parseSrtOrVtt(normalized)
            normalized.contains("[Events]") && normalized.contains("Dialogue:") -> parseAss(normalized)
            else -> parseSrtOrVtt(normalized)
        }
        return rawCues
            .filter { it.primaryText.isNotBlank() || it.secondaryText.isNotBlank() }
            .sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })
            .mapIndexed { idx, cue -> cue.copy(index = idx) }
    }

    /**
     * Merges a primary subtitle track (usually English) with a secondary track (usually Chinese)
     * by matching overlapping timestamp intervals.
     */
    fun mergeTracks(
        primaryTrack: List<SubtitleCue>,
        secondaryTrack: List<SubtitleCue>
    ): List<SubtitleCue> {
        if (primaryTrack.isEmpty()) return secondaryTrack
        if (secondaryTrack.isEmpty()) return primaryTrack

        val usedSecondary = BooleanArray(secondaryTrack.size)
        val merged = mutableListOf<SubtitleCue>()

        for (p in primaryTrack) {
            val matchingSecondaryTexts = mutableListOf<String>()
            secondaryTrack.forEachIndexed { sIdx, s ->
                val overlapStart = maxOf(p.startMs, s.startMs)
                val overlapEnd = minOf(p.endMs, s.endMs)
                val overlap = overlapEnd - overlapStart
                val minDuration = minOf(p.endMs - p.startMs, s.endMs - s.startMs).coerceAtLeast(1L)
                // Overlap >= 25% of shorter cue or >= 250ms
                if (overlap > 0 && (overlap >= 250L || overlap * 4 >= minDuration)) {
                    usedSecondary[sIdx] = true
                    val text = s.rawText.trim()
                    if (text.isNotBlank() && text !in matchingSecondaryTexts) {
                        matchingSecondaryTexts.add(text)
                    }
                }
            }
            merged.add(
                SubtitleCue(
                    index = 0,
                    startMs = p.startMs,
                    endMs = p.endMs,
                    primaryText = p.rawText.trim(),
                    secondaryText = matchingSecondaryTexts.joinToString("\n"),
                    wordTimings = p.wordTimings
                )
            )
        }

        // Include any unmatched secondary cues so nothing is lost
        secondaryTrack.forEachIndexed { sIdx, s ->
            if (!usedSecondary[sIdx]) {
                merged.add(
                    SubtitleCue(
                        index = 0,
                        startMs = s.startMs,
                        endMs = s.endMs,
                        primaryText = "",
                        secondaryText = s.rawText.trim()
                    )
                )
            }
        }

        return merged
            .sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })
            .mapIndexed { idx, cue -> cue.copy(index = idx) }
    }

    /**
     * Splits a multi-line subtitle text block into (primary/English, secondary/Chinese).
     * Also used for live embedded subtitles received from Media3 Player.Listener.onCues.
     */
    fun splitBilingualLines(rawText: String): Pair<String, String> {
        val cleanedLines = rawText
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .replace(ASS_OVERRIDE_REGEX, "")
            .replace(HTML_TAG_REGEX, "")
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        if (cleanedLines.isEmpty()) return "" to ""
        if (cleanedLines.size == 1) {
            return cleanedLines.first() to ""
        }

        val cjkLines = mutableListOf<String>()
        val nonCjkLines = mutableListOf<String>()

        for (line in cleanedLines) {
            val cjkCount = CJK_REGEX.findAll(line).count()
            val latinCount = LATIN_REGEX.findAll(line).count()
            when {
                cjkCount > 0 && cjkCount >= latinCount / 2 -> cjkLines.add(line)
                cjkCount > 0 && latinCount == 0 -> cjkLines.add(line)
                else -> nonCjkLines.add(line)
            }
        }

        return when {
            nonCjkLines.isNotEmpty() && cjkLines.isNotEmpty() -> {
                nonCjkLines.joinToString("\n") to cjkLines.joinToString("\n")
            }
            nonCjkLines.isNotEmpty() -> {
                // All English/Latin lines — keep together in primary
                nonCjkLines.joinToString("\n") to ""
            }
            else -> {
                // All CJK lines — show in primary so it's prominently rendered
                cjkLines.joinToString("\n") to ""
            }
        }
    }

    /**
     * Finds the active cue index at [positionMs] with optional [offsetMs].
     * Uses binary search for O(log N) lookup during 100ms UI polling.
     */
    fun findActiveCueIndex(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (cues.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        var low = 0
        var high = cues.lastIndex
        var candidate = -1

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= adjusted) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }

        if (candidate == -1) return -1
        // Scan backwards slightly in case of overlapping cues
        for (i in candidate downTo maxOf(0, candidate - 4)) {
            val cue = cues[i]
            if (adjusted in cue.startMs..cue.endMs) {
                return i
            }
        }
        return -1
    }

    /**
     * Returns the nearest cue index at or before [positionMs], useful for prev/next sentence navigation.
     */
    fun findNearestCueIndex(cues: List<SubtitleCue>, positionMs: Long, offsetMs: Long = 0L): Int {
        if (cues.isEmpty()) return -1
        val active = findActiveCueIndex(cues, positionMs, offsetMs)
        if (active != -1) return active
        val adjusted = positionMs + offsetMs
        var low = 0
        var high = cues.lastIndex
        var lastBefore = 0
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= adjusted) {
                lastBefore = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return lastBefore
    }

    private fun parseSrtOrVtt(content: String): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        val blocks = content.split(Regex("\n\\s*\n"))

        for (block in blocks) {
            val lines = block.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
            if (lines.isEmpty()) continue
            val firstUpper = lines.first().trim().uppercase()
            if (firstUpper.startsWith("WEBVTT") || firstUpper.startsWith("NOTE") || firstUpper.startsWith("STYLE")) {
                continue
            }

            var timeLineIndex = -1
            var startMs = -1L
            var endMs = -1L

            for (i in lines.indices) {
                val line = lines[i]
                val longMatch = SRT_TIME_REGEX.find(line)
                if (longMatch != null) {
                    val g = longMatch.groupValues
                    startMs = toMillis(g[1].toLong(), g[2].toLong(), g[3].toLong(), parseFractionMs(g[4]))
                    endMs = toMillis(g[5].toLong(), g[6].toLong(), g[7].toLong(), parseFractionMs(g[8]))
                    timeLineIndex = i
                    break
                }
                val shortMatch = VTT_SHORT_TIME_REGEX.find(line)
                if (shortMatch != null) {
                    val g = shortMatch.groupValues
                    startMs = toMillis(0L, g[1].toLong(), g[2].toLong(), parseFractionMs(g[3]))
                    endMs = toMillis(0L, g[4].toLong(), g[5].toLong(), parseFractionMs(g[6]))
                    timeLineIndex = i
                    break
                }
            }

            if (timeLineIndex == -1 || endMs <= startMs) continue
            val textLines = lines.drop(timeLineIndex + 1)
            if (textLines.isEmpty()) continue

            val rawJoined = textLines.joinToString("\n")
            val (primary, secondary) = splitBilingualLines(rawJoined)
            val wordTimings = WordTimingEngine.parseVttInlineWordTimings(rawJoined, startMs, endMs)
            if (primary.isNotBlank() || secondary.isNotBlank()) {
                result.add(
                    SubtitleCue(
                        index = result.size,
                        startMs = startMs,
                        endMs = endMs,
                        primaryText = primary,
                        secondaryText = secondary,
                        wordTimings = wordTimings
                    )
                )
            }
        }
        return result
    }

    private fun parseAss(content: String): List<SubtitleCue> {
        val result = mutableListOf<SubtitleCue>()
        var inEvents = false
        var startCol = 1
        var endCol = 2
        var textCol = 9
        var formatColumns = 10

        content.lines().forEachIndexed { lineIdx, rawLine ->
            val line = rawLine.trim()
            if (line.startsWith("[") && line.endsWith("]")) {
                inEvents = line.equals("[Events]", ignoreCase = true)
                return@forEachIndexed
            }
            if (!inEvents) return@forEachIndexed

            if (line.startsWith("Format:", ignoreCase = true)) {
                val cols = line.substringAfter(":").split(",").map { it.trim().lowercase() }
                formatColumns = cols.size
                cols.indexOf("start").takeIf { it >= 0 }?.let { startCol = it }
                cols.indexOf("end").takeIf { it >= 0 }?.let { endCol = it }
                cols.indexOf("text").takeIf { it >= 0 }?.let { textCol = it }
                return@forEachIndexed
            }

            if (line.startsWith("Dialogue:", ignoreCase = true)) {
                val payload = line.substringAfter(":").trimStart()
                val parts = payload.split(",", limit = formatColumns)
                if (parts.size <= maxOf(startCol, endCol, textCol)) return@forEachIndexed

                val startMs = parseAssTime(parts[startCol].trim())
                val endMs = parseAssTime(parts[endCol].trim())
                if (startMs < 0 || endMs <= startMs) return@forEachIndexed

                val rawText = parts[textCol]
                val (primary, secondary) = splitBilingualLines(rawText)
                val wordTimings = WordTimingEngine.parseAssKaraokeWordTimings(rawText, startMs, endMs)
                if (primary.isNotBlank() || secondary.isNotBlank()) {
                    result.add(
                        SubtitleCue(
                            index = result.size,
                            startMs = startMs,
                            endMs = endMs,
                            primaryText = primary,
                            secondaryText = secondary,
                            wordTimings = wordTimings,
                            sourceLineNumber = lineIdx
                        )
                    )
                }
            }
        }
        return result
    }

    private data class AssDocumentContext(
        val hasBom: Boolean,
        val lineSep: String,
        val lines: MutableList<String>,
        val dialogues: List<AssDialogueMeta>
    )

    private data class AssDialogueMeta(
        val lineIdx: Int,
        val startMs: Long,
        val endMs: Long,
        val startCol: Int,
        val endCol: Int,
        val textCol: Int,
        val formatColumns: Int,
        val primary: String,
        val secondary: String
    )

    private fun parseAssContext(rawContent: String): AssDocumentContext {
        val hasBom = rawContent.startsWith("\uFEFF")
        val lineSep = if (rawContent.contains("\r\n")) "\r\n" else "\n"
        val normalized = rawContent
            .removePrefix("\uFEFF")
            .replace("\r\n", "\n")
            .replace("\r", "\n")
        val lines = normalized.split("\n").toMutableList()

        var inEvents = false
        var startCol = 1
        var endCol = 2
        var textCol = 9
        var formatColumns = 10
        val dialogues = mutableListOf<AssDialogueMeta>()

        lines.forEachIndexed { lineIdx, rawLine ->
            val trimmed = rawLine.trim()
            if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                inEvents = trimmed.equals("[Events]", ignoreCase = true)
                return@forEachIndexed
            }
            if (!inEvents) return@forEachIndexed

            if (trimmed.startsWith("Format:", ignoreCase = true)) {
                val cols = trimmed.substringAfter(":").split(",").map { it.trim().lowercase() }
                formatColumns = cols.size
                cols.indexOf("start").takeIf { it >= 0 }?.let { startCol = it }
                cols.indexOf("end").takeIf { it >= 0 }?.let { endCol = it }
                cols.indexOf("text").takeIf { it >= 0 }?.let { textCol = it }
                return@forEachIndexed
            }

            if (trimmed.startsWith("Dialogue:", ignoreCase = true)) {
                val payload = trimmed.substringAfter(":").trimStart()
                val parts = payload.split(",", limit = formatColumns)
                if (parts.size <= maxOf(startCol, endCol, textCol)) return@forEachIndexed
                val startMs = parseAssTime(parts[startCol].trim())
                val endMs = parseAssTime(parts[endCol].trim())
                if (startMs < 0 || endMs <= startMs) return@forEachIndexed
                val (p, s) = splitBilingualLines(parts[textCol])
                dialogues.add(
                    AssDialogueMeta(
                        lineIdx = lineIdx,
                        startMs = startMs,
                        endMs = endMs,
                        startCol = startCol,
                        endCol = endCol,
                        textCol = textCol,
                        formatColumns = formatColumns,
                        primary = p,
                        secondary = s
                    )
                )
            }
        }
        return AssDocumentContext(hasBom, lineSep, lines, dialogues)
    }

    private fun findAssDialogueMeta(
        dialogues: List<AssDialogueMeta>,
        targetCue: SubtitleCue,
        excludeLineIdx: Int = -1
    ): AssDialogueMeta? {
        val pool = dialogues.filter { it.lineIdx != excludeLineIdx }
        return pool.firstOrNull {
            targetCue.sourceLineNumber >= 0 &&
                it.lineIdx == targetCue.sourceLineNumber &&
                it.startMs == targetCue.startMs &&
                it.endMs == targetCue.endMs
        } ?: pool.firstOrNull {
            it.startMs == targetCue.startMs &&
                it.endMs == targetCue.endMs &&
                it.primary == targetCue.primaryText &&
                it.secondary == targetCue.secondaryText
        } ?: pool.firstOrNull {
            it.startMs == targetCue.startMs && it.endMs == targetCue.endMs
        }
    }

    private fun rewriteAssDialogueLine(
        originalLine: String,
        meta: AssDialogueMeta,
        newStartMs: Long,
        newEndMs: Long,
        newPrimary: String,
        newSecondary: String
    ): String? {
        val colonIdx = originalLine.indexOf(':')
        if (colonIdx < 0) return null

        val header = originalLine.substring(0, colonIdx + 1)
        val afterColon = originalLine.substring(colonIdx + 1)
        val leadingSpaces = afterColon.takeWhile { it == ' ' || it == '\t' }
        val payload = afterColon.substring(leadingSpaces.length)
        val parts = payload.split(",", limit = meta.formatColumns).toMutableList()
        if (parts.size <= maxOf(meta.startCol, meta.endCol, meta.textCol)) return null

        parts[meta.startCol] = formatAssTime(newStartMs)
        parts[meta.endCol] = formatAssTime(newEndMs)
        parts[meta.textCol] = buildUpdatedAssText(parts[meta.textCol], newPrimary, newSecondary)
        return header + leadingSpaces + parts.joinToString(",")
    }

    private fun rebuildAssContent(ctx: AssDocumentContext): String {
        val rebuilt = ctx.lines.joinToString(ctx.lineSep)
        return if (ctx.hasBom) "\uFEFF$rebuilt" else rebuilt
    }

    /**
     * Losslessly updates a single `Dialogue:` line's start/end time and text inside an ASS/SSA file
     * while preserving headers, styles, comments, line endings, BOM, and non-karaoke override tags.
     */
    fun updateAssDialogueLine(
        rawContent: String,
        targetCue: SubtitleCue,
        newPrimary: String,
        newSecondary: String,
        newStartMs: Long = targetCue.startMs,
        newEndMs: Long = targetCue.endMs
    ): String? {
        val ctx = parseAssContext(rawContent)
        val matched = findAssDialogueMeta(ctx.dialogues, targetCue) ?: return null
        val updatedLine = rewriteAssDialogueLine(
            originalLine = ctx.lines[matched.lineIdx],
            meta = matched,
            newStartMs = newStartMs,
            newEndMs = newEndMs,
            newPrimary = newPrimary,
            newSecondary = newSecondary
        ) ?: return null
        ctx.lines[matched.lineIdx] = updatedLine
        return rebuildAssContent(ctx)
    }

    /**
     * Losslessly deletes a single `Dialogue:` line from an ASS/SSA file.
     */
    fun deleteAssDialogueLine(
        rawContent: String,
        targetCue: SubtitleCue
    ): String? {
        val ctx = parseAssContext(rawContent)
        val matched = findAssDialogueMeta(ctx.dialogues, targetCue) ?: return null
        ctx.lines.removeAt(matched.lineIdx)
        return rebuildAssContent(ctx)
    }

    /**
     * Losslessly splits a single `Dialogue:` line into two consecutive `Dialogue:` lines
     * inheriting the exact same ASS style, layer, margins, and leading override tags.
     */
    fun splitAssDialogueLine(
        rawContent: String,
        targetCue: SubtitleCue,
        firstCue: SubtitleCue,
        secondCue: SubtitleCue
    ): String? {
        val ctx = parseAssContext(rawContent)
        val matched = findAssDialogueMeta(ctx.dialogues, targetCue) ?: return null
        val originalLine = ctx.lines[matched.lineIdx]
        val line1 = rewriteAssDialogueLine(
            originalLine = originalLine,
            meta = matched,
            newStartMs = firstCue.startMs,
            newEndMs = firstCue.endMs,
            newPrimary = firstCue.primaryText,
            newSecondary = firstCue.secondaryText
        ) ?: return null
        val line2 = rewriteAssDialogueLine(
            originalLine = originalLine,
            meta = matched,
            newStartMs = secondCue.startMs,
            newEndMs = secondCue.endMs,
            newPrimary = secondCue.primaryText,
            newSecondary = secondCue.secondaryText
        ) ?: return null
        ctx.lines[matched.lineIdx] = line1
        ctx.lines.add(matched.lineIdx + 1, line2)
        return rebuildAssContent(ctx)
    }

    /**
     * Losslessly merges two `Dialogue:` lines into one inside an ASS/SSA file.
     */
    fun mergeAssDialogueLines(
        rawContent: String,
        firstCue: SubtitleCue,
        secondCue: SubtitleCue,
        mergedCue: SubtitleCue
    ): String? {
        val ctx = parseAssContext(rawContent)
        val firstMeta = findAssDialogueMeta(ctx.dialogues, firstCue) ?: return null
        val secondMeta = findAssDialogueMeta(ctx.dialogues, secondCue, excludeLineIdx = firstMeta.lineIdx)
            ?: return null
        val updatedFirstLine = rewriteAssDialogueLine(
            originalLine = ctx.lines[firstMeta.lineIdx],
            meta = firstMeta,
            newStartMs = mergedCue.startMs,
            newEndMs = mergedCue.endMs,
            newPrimary = mergedCue.primaryText,
            newSecondary = mergedCue.secondaryText
        ) ?: return null
        ctx.lines[firstMeta.lineIdx] = updatedFirstLine
        ctx.lines.removeAt(secondMeta.lineIdx)
        return rebuildAssContent(ctx)
    }

    private fun buildUpdatedAssText(
        oldRawText: String,
        newPrimary: String,
        newSecondary: String
    ): String {
        val rawSegments = oldRawText.split(Regex("""\\[Nn]"""))
        val primaryStylePrefix = extractLeadingNonKaraokeTags(rawSegments.getOrNull(0).orEmpty())
        val secondaryStylePrefix = extractLeadingNonKaraokeTags(rawSegments.getOrNull(1).orEmpty())

        val cleanPrimary = newPrimary.trim().replace("\r\n", "\n").replace("\n", "\\N")
        val cleanSecondary = newSecondary.trim().replace("\r\n", "\n").replace("\n", "\\N")

        return when {
            cleanPrimary.isNotBlank() && cleanSecondary.isNotBlank() ->
                "$primaryStylePrefix$cleanPrimary\\N$secondaryStylePrefix$cleanSecondary"
            cleanPrimary.isNotBlank() ->
                "$primaryStylePrefix$cleanPrimary"
            else ->
                "$primaryStylePrefix$cleanSecondary"
        }
    }

    private fun extractLeadingNonKaraokeTags(segment: String): String {
        val leadingBlock = Regex("""^(\{[^}]*\})+""").find(segment)?.value ?: return ""
        // Drop karaoke timing tags ({\k..}, {\kf..}, {\ko..}) when text is edited so stale timings don't corrupt display
        if (Regex("""\{\\[kK][fo]?\d+""").containsMatchIn(leadingBlock)) {
            return ""
        }
        return leadingBlock
    }

    fun formatAssTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val totalCentis = (safe + 5L) / 10L
        val centis = totalCentis % 100L
        val totalSeconds = totalCentis / 100L
        val seconds = totalSeconds % 60L
        val totalMinutes = totalSeconds / 60L
        val minutes = totalMinutes % 60L
        val hours = totalMinutes / 60L
        return String.format(java.util.Locale.US, "%d:%02d:%02d.%02d", hours, minutes, seconds, centis)
    }

    private fun parseAssTime(text: String): Long {
        val match = Regex("""(\d+):(\d{2}):(\d{2})\.(\d{1,3})""").find(text) ?: return -1L
        val g = match.groupValues
        val frac = g[4]
        val ms = when (frac.length) {
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10 // ASS uses centiseconds
            else -> frac.take(3).toLong()
        }
        return toMillis(g[1].toLong(), g[2].toLong(), g[3].toLong(), ms)
    }

    private fun parseFractionMs(frac: String): Long {
        return when (frac.length) {
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
    }

    private fun toMillis(h: Long, m: Long, s: Long, ms: Long): Long {
        return ((h * 60 + m) * 60 + s) * 1000 + ms
    }

    fun toSrtString(cues: List<SubtitleCue>): String {
        val sb = StringBuilder()
        cues.forEachIndexed { idx, cue ->
            sb.append(idx + 1).append('\n')
            sb.append(formatSrtTime(cue.startMs))
                .append(" --> ")
                .append(formatSrtTime(cue.endMs))
                .append('\n')
            if (cue.primaryText.isNotBlank()) {
                sb.append(cue.primaryText.trim()).append('\n')
            }
            if (cue.secondaryText.isNotBlank()) {
                sb.append(cue.secondaryText.trim()).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    fun toVttString(cues: List<SubtitleCue>): String {
        val sb = StringBuilder("WEBVTT\n\n")
        cues.forEach { cue ->
            sb.append(formatVttTime(cue.startMs))
                .append(" --> ")
                .append(formatVttTime(cue.endMs))
                .append('\n')
            if (cue.primaryText.isNotBlank()) {
                sb.append(cue.primaryText.trim()).append('\n')
            }
            if (cue.secondaryText.isNotBlank()) {
                sb.append(cue.secondaryText.trim()).append('\n')
            }
            sb.append('\n')
        }
        return sb.toString()
    }

    private fun formatSrtTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d,%03d", hours, minutes, seconds, millis)
    }

    private fun formatVttTime(ms: Long): String {
        val safe = ms.coerceAtLeast(0L)
        val hours = safe / 3_600_000L
        val minutes = (safe % 3_600_000L) / 60_000L
        val seconds = (safe % 60_000L) / 1000L
        val millis = safe % 1000L
        return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", hours, minutes, seconds, millis)
    }
}
