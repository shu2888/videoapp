package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.WordTiming
import kotlin.math.roundToLong

/**
 * Word-level synchronization engine powering the live green highlight box on the currently spoken word.
 *
 * Priority order:
 * 1. Exact word timestamps parsed from WebVTT inline `<HH:MM:SS.mmm>` tags, ASS `{\k..}` karaoke tags,
 *    or Whisper `verbose_json` word timestamps.
 * 2. Smart syllable + function-word + punctuation-pause weighted estimation for standard `.srt` cues.
 */
object WordTimingEngine {

    private val VTT_INLINE_TS_REGEX = Regex("""<(\d{1,2}:)?(\d{2}):(\d{2})\.(\d{1,3})>""")
    private val HTML_TAG_REGEX = Regex("""<[^>]+>""")
    private val ASS_KARAOKE_REGEX = Regex("""\{\\[kK][fo]?(\d+)[^}]*\}""")
    private val ASS_OTHER_TAG_REGEX = Regex("""\{[^}]*\}""")
    private val VOWEL_GROUP_REGEX = Regex("""[aeiouy]+""", RegexOption.IGNORE_CASE)

    private val SHORT_FUNCTION_WORDS = setOf(
        "a", "an", "the", "to", "of", "in", "on", "at", "by", "for", "as",
        "is", "am", "are", "was", "be", "i", "it", "he", "we", "me", "my",
        "or", "so", "if", "do", "up", "no", "of"
    )

    fun tokenizeWords(text: String): List<String> {
        return text.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
    }

    /**
     * Returns exact inclusive character index ranges (`start..last`) for each whitespace-delimited
     * token in [text], matching [tokenizeWords] 1-to-1 for bounding-box rendering in a single Text.
     */
    fun findWordCharRanges(text: String): List<IntRange> {
        val ranges = mutableListOf<IntRange>()
        var i = 0
        val len = text.length
        while (i < len) {
            while (i < len && text[i].isWhitespace()) i++
            if (i >= len) break
            val start = i
            while (i < len && !text[i].isWhitespace()) i++
            ranges.add(start until i)
        }
        return ranges
    }

    /**
     * Parses WebVTT inline word timestamps like:
     * `Yes, <00:00:01.200><c>I</c> <00:00:01.420><c>am</c> <00:00:01.700><c>meeting</c>`
     * Returns empty list if no inline timestamps are present.
     */
    fun parseVttInlineWordTimings(
        rawText: String,
        cueStartMs: Long,
        cueEndMs: Long
    ): List<WordTiming> {
        val timedSource = rawText.lines()
            .filter { VTT_INLINE_TS_REGEX.containsMatchIn(it) }
            .joinToString(" ")
        if (timedSource.isBlank()) return emptyList()

        val matches = VTT_INLINE_TS_REGEX.findAll(timedSource).toList()
        if (matches.isEmpty()) return emptyList()

        data class TimedChunk(val text: String, val startMs: Long, val endMs: Long)
        val chunks = mutableListOf<TimedChunk>()

        var cursorPos = 0
        var chunkStart = cueStartMs

        for (match in matches) {
            val tsMs = parseVttTagMillis(match)
            val before = timedSource.substring(cursorPos, match.range.first)
                .replace(HTML_TAG_REGEX, "")
                .trim()
            if (before.isNotEmpty()) {
                val safeEnd = tsMs.coerceIn(chunkStart + 20L, cueEndMs.coerceAtLeast(chunkStart + 20L))
                chunks.add(TimedChunk(before, chunkStart, safeEnd))
            }
            chunkStart = tsMs.coerceIn(cueStartMs, cueEndMs)
            cursorPos = match.range.last + 1
        }

        val tail = timedSource.substring(cursorPos)
            .replace(HTML_TAG_REGEX, "")
            .trim()
        if (tail.isNotEmpty()) {
            chunks.add(TimedChunk(tail, chunkStart, cueEndMs.coerceAtLeast(chunkStart + 20L)))
        }

        val words = mutableListOf<WordTiming>()
        for (chunk in chunks) {
            val tokens = tokenizeWords(chunk.text)
            if (tokens.size == 1) {
                words.add(WordTiming(tokens[0], chunk.startMs, chunk.endMs))
            } else if (tokens.size > 1) {
                words.addAll(estimateWordTimings(chunk.text, chunk.startMs, chunk.endMs))
            }
        }
        return words
    }

    /**
     * Parses ASS/SSA karaoke tags like `{\k45}Yes, {\kf30}I {\k25}am {\k55}meeting`.
     * ASS karaoke durations are in centiseconds (`value * 10L` ms).
     */
    fun parseAssKaraokeWordTimings(
        rawText: String,
        cueStartMs: Long,
        cueEndMs: Long
    ): List<WordTiming> {
        val timedSource = rawText
            .replace("\\N", "\n")
            .replace("\\n", "\n")
            .lines()
            .filter { ASS_KARAOKE_REGEX.containsMatchIn(it) }
            .joinToString(" ")
        if (timedSource.isBlank()) return emptyList()

        val matches = ASS_KARAOKE_REGEX.findAll(timedSource).toList()
        if (matches.isEmpty()) return emptyList()

        val words = mutableListOf<WordTiming>()
        var cursorMs = cueStartMs

        for (i in matches.indices) {
            val match = matches[i]
            val durMs = (match.groupValues[1].toLongOrNull() ?: 0L) * 10L
            val segStartIdx = match.range.last + 1
            val segEndIdx = if (i + 1 < matches.size) matches[i + 1].range.first else timedSource.length
            val segText = timedSource.substring(segStartIdx, segEndIdx)
                .replace(ASS_OTHER_TAG_REGEX, "")
                .trim()
            val segEndMs = (cursorMs + durMs.coerceAtLeast(40L)).coerceAtMost(cueEndMs.coerceAtLeast(cursorMs + 40L))

            if (segText.isNotEmpty()) {
                val tokens = tokenizeWords(segText)
                if (tokens.size == 1) {
                    words.add(WordTiming(tokens[0], cursorMs, segEndMs))
                } else if (tokens.size > 1) {
                    words.addAll(estimateWordTimings(segText, cursorMs, segEndMs))
                }
            }
            cursorMs = segEndMs
        }
        return words
    }

    /**
     * Estimates natural word-level timestamps across [startMs, endMs] using:
     * - English syllable count + character length weighting
     * - Reduced weight for short unstressed function words (a, the, to, am, in...)
     * - Natural trailing pause weight after commas / semicolons / sentence punctuation
     */
    fun estimateWordTimings(
        primaryText: String,
        startMs: Long,
        endMs: Long
    ): List<WordTiming> {
        val tokens = tokenizeWords(primaryText)
        if (tokens.isEmpty()) return emptyList()

        val safeStart = startMs.coerceAtLeast(0L)
        val safeDuration = (endMs - safeStart).coerceAtLeast(tokens.size * 40L)

        if (tokens.size == 1) {
            return listOf(WordTiming(tokens[0], safeStart, safeStart + safeDuration))
        }

        val speechWeights = DoubleArray(tokens.size)
        val pauseWeights = DoubleArray(tokens.size)

        for (i in tokens.indices) {
            val token = tokens[i]
            val cleaned = token.trim { ch -> !(ch.isLetterOrDigit() || ch == '\'' || ch == '-' || ch == '’') }
            val lower = cleaned.lowercase()

            val syllables = countEnglishSyllables(cleaned).toDouble()
            val lengthBonus = cleaned.length.coerceAtMost(14) * 0.14
            var weight = (0.55 + syllables * 0.72 + lengthBonus).coerceAtLeast(0.65)

            if (lower in SHORT_FUNCTION_WORDS) {
                weight *= 0.76
            }
            speechWeights[i] = weight

            // Add pause weight after punctuation (except very last word where tail already finishes cue)
            if (i < tokens.lastIndex) {
                pauseWeights[i] = when {
                    token.endsWith(".") || token.endsWith("?") || token.endsWith("!") ||
                        token.endsWith("。") || token.endsWith("？") || token.endsWith("！") -> 0.85
                    token.endsWith(",") || token.endsWith(";") || token.endsWith(":") ||
                        token.endsWith("，") || token.endsWith("；") || token.endsWith("—") -> 0.45
                    else -> 0.0
                }
            }
        }

        val totalWeight = (speechWeights.sum() + pauseWeights.sum()).coerceAtLeast(0.001)
        val timings = ArrayList<WordTiming>(tokens.size)
        var accWeight = 0.0

        for (i in tokens.indices) {
            val wStart = safeStart + ((accWeight / totalWeight) * safeDuration).roundToLong()
            accWeight += speechWeights[i] + pauseWeights[i]
            val wEnd = if (i == tokens.lastIndex) {
                safeStart + safeDuration
            } else {
                (safeStart + ((accWeight / totalWeight) * safeDuration).roundToLong())
                    .coerceAtLeast(wStart + 25L)
            }
            timings.add(WordTiming(tokens[i], wStart, wEnd))
        }

        return timings
    }

    /**
     * Resolves word timings for a cue: prefers exact parsed timings when aligned with the cue's words,
     * otherwise falls back seamlessly to syllable-weighted estimation.
     */
    fun resolveWordTimings(cue: SubtitleCue): List<WordTiming> {
        val tokens = tokenizeWords(cue.primaryText)
        if (tokens.isEmpty()) return emptyList()
        if (cue.wordTimings.size == tokens.size) {
            return cue.wordTimings
        }
        if (cue.wordTimings.isNotEmpty()) {
            // Map exact word timestamps onto tokenized display words by proportional index alignment
            return alignExternalWordTimingsToTokens(tokens, cue.wordTimings, cue.startMs, cue.endMs)
        }
        return estimateWordTimings(cue.primaryText, cue.startMs, cue.endMs)
    }

    /**
     * Binary-searches the active word index at [positionMs] (adjusted by [offsetMs]).
     * Clamps cleanly within [0, lastIndex] so the green word box moves continuously without blinking out.
     */
    fun findActiveWordIndex(
        timings: List<WordTiming>,
        positionMs: Long,
        offsetMs: Long = 0L
    ): Int {
        if (timings.isEmpty()) return -1
        val adjusted = positionMs + offsetMs
        if (adjusted <= timings.first().startMs) return 0
        if (adjusted >= timings.last().endMs) return timings.lastIndex

        var low = 0
        var high = timings.lastIndex
        var candidate = 0

        while (low <= high) {
            val mid = (low + high) ushr 1
            if (timings[mid].startMs <= adjusted) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        return candidate.coerceIn(0, timings.lastIndex)
    }

    internal fun countEnglishSyllables(word: String): Int {
        val clean = word.lowercase().filter { it in 'a'..'z' }
        if (clean.isEmpty()) return 1
        if (clean.length <= 3) return 1

        var count = VOWEL_GROUP_REGEX.findAll(clean).count()
        if (clean.endsWith("e") && !clean.endsWith("le") && count > 1) {
            count -= 1
        }
        if (clean.endsWith("ed") && clean.length > 4 &&
            !clean.endsWith("ted") && !clean.endsWith("ded") && count > 1
        ) {
            count -= 1
        }
        return count.coerceAtLeast(1)
    }

    private fun alignExternalWordTimingsToTokens(
        tokens: List<String>,
        external: List<WordTiming>,
        cueStartMs: Long,
        cueEndMs: Long
    ): List<WordTiming> {
        if (tokens.isEmpty()) return emptyList()
        if (external.isEmpty()) return estimateWordTimings(tokens.joinToString(" "), cueStartMs, cueEndMs)

        val result = ArrayList<WordTiming>(tokens.size)
        val extLast = external.lastIndex
        for (i in tokens.indices) {
            val mappedIdx = if (tokens.size == 1) {
                0
            } else {
                ((i.toDouble() / tokens.lastIndex.toDouble()) * extLast).roundToLong().toInt().coerceIn(0, extLast)
            }
            val src = external[mappedIdx]
            result.add(WordTiming(tokens[i], src.startMs, src.endMs))
        }
        return result
    }

    private fun parseVttTagMillis(match: MatchResult): Long {
        val hStr = match.groupValues[1].trimEnd(':')
        val h = hStr.toLongOrNull() ?: 0L
        val m = match.groupValues[2].toLongOrNull() ?: 0L
        val s = match.groupValues[3].toLongOrNull() ?: 0L
        val frac = match.groupValues[4]
        val ms = when (frac.length) {
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return ((h * 60 + m) * 60 + s) * 1000 + ms
    }
}
