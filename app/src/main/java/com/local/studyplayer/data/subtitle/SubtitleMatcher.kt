package com.local.studyplayer.data.subtitle

import android.net.Uri
import com.local.studyplayer.data.model.SubtitleAttachment
import com.local.studyplayer.data.model.SubtitleSourceType

data class SiblingFile(
    val name: String,
    val uri: Uri
)

/**
 * Matches sidecar subtitle files in the same directory as a video.
 * Supports:
 * - Exact match: video.mp4 -> video.srt / video.vtt / video.ass
 * - Dual language files: video.en.srt + video.zh.srt (or .eng/.chs/.cht/.cn/.zh-cn/.en-us)
 * - Bilingual tagged files: video.bilingual.srt / video.zh-en.srt / video.双语.srt
 */
object SubtitleMatcher {

    val SUPPORTED_SUBTITLE_EXTENSIONS = setOf("srt", "vtt", "ass", "ssa")

    private val EN_TOKENS = setOf("en", "eng", "english", "en-us", "en-gb", "en_us", "en_gb")
    private val ZH_TOKENS = setOf(
        "zh", "chs", "cht", "cn", "chi", "zho", "chinese",
        "zh-cn", "zh-tw", "zh-hans", "zh-hant", "zh_cn", "zh_tw", "sc", "tc", "中文", "简中", "繁中"
    )
    private val BILINGUAL_TOKENS = setOf(
        "bilingual", "bi", "dual", "en-zh", "zh-en", "chs-eng", "eng-chs",
        "chs&eng", "eng&chs", "双语", "中英", "中英双语"
    )

    fun isSubtitleFile(fileName: String): Boolean {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in SUPPORTED_SUBTITLE_EXTENSIONS
    }

    fun matchForVideo(videoFileName: String, siblingFiles: List<SiblingFile>): SubtitleAttachment? {
        val videoBase = videoFileName.substringBeforeLast('.').lowercase()
        if (videoBase.isBlank()) return null

        val candidates = siblingFiles.filter { file ->
            if (!isSubtitleFile(file.name)) return@filter false
            val subBase = file.name.substringBeforeLast('.').lowercase()
            subBase == videoBase ||
                subBase.startsWith("$videoBase.") ||
                subBase.startsWith("${videoBase}_") ||
                subBase.startsWith("$videoBase-") ||
                subBase.startsWith("$videoBase ")
        }

        if (candidates.isEmpty()) return null

        var exactMatch: SiblingFile? = null
        var bilingualMatch: SiblingFile? = null
        var englishMatch: SiblingFile? = null
        var chineseMatch: SiblingFile? = null

        for (file in candidates) {
            val subBase = file.name.substringBeforeLast('.').lowercase()
            if (subBase == videoBase) {
                exactMatch = pickPreferredFormat(exactMatch, file)
                continue
            }
            val suffix = subBase.removePrefix(videoBase).trimStart('.', '_', '-', ' ')
            val tokens = suffix.split('.', '_', '-', ' ').filter { it.isNotBlank() }

            when {
                suffix in BILINGUAL_TOKENS || tokens.any { it in BILINGUAL_TOKENS } -> {
                    bilingualMatch = pickPreferredFormat(bilingualMatch, file)
                }
                tokens.any { it in EN_TOKENS } && tokens.any { it in ZH_TOKENS } -> {
                    bilingualMatch = pickPreferredFormat(bilingualMatch, file)
                }
                suffix in EN_TOKENS || tokens.any { it in EN_TOKENS } -> {
                    englishMatch = pickPreferredFormat(englishMatch, file)
                }
                suffix in ZH_TOKENS || tokens.any { it in ZH_TOKENS } -> {
                    chineseMatch = pickPreferredFormat(chineseMatch, file)
                }
            }
        }

        // Priority 1: Explicit bilingual file
        if (bilingualMatch != null) {
            return SubtitleAttachment(
                primaryUri = bilingualMatch.uri,
                primaryName = bilingualMatch.name,
                sourceType = SubtitleSourceType.EXTERNAL_BILINGUAL
            )
        }

        // Priority 2: Separate EN + ZH files -> merge both!
        if (englishMatch != null && chineseMatch != null) {
            return SubtitleAttachment(
                primaryUri = englishMatch.uri,
                primaryName = englishMatch.name,
                secondaryUri = chineseMatch.uri,
                secondaryName = chineseMatch.name,
                sourceType = SubtitleSourceType.EXTERNAL_DUAL_FILES
            )
        }

        // Priority 3: Exact basename match (often contains bilingual lines inside a single .srt)
        if (exactMatch != null) {
            return SubtitleAttachment(
                primaryUri = exactMatch.uri,
                primaryName = exactMatch.name,
                sourceType = SubtitleSourceType.EXTERNAL_BILINGUAL
            )
        }

        // Priority 4: Single language match or first matching candidate
        val fallback = englishMatch ?: chineseMatch ?: candidates.first()
        return SubtitleAttachment(
            primaryUri = fallback.uri,
            primaryName = fallback.name,
            sourceType = SubtitleSourceType.EXTERNAL_SINGLE
        )
    }

    private fun pickPreferredFormat(current: SiblingFile?, candidate: SiblingFile): SiblingFile {
        if (current == null) return candidate
        return if (formatRank(candidate.name) < formatRank(current.name)) candidate else current
    }

    private fun formatRank(name: String): Int = when (name.substringAfterLast('.', "").lowercase()) {
        "srt" -> 0
        "vtt" -> 1
        "ass" -> 2
        else -> 3
    }
}
