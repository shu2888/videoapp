package com.local.studyplayer.data.subtitle

import android.content.Context
import android.net.Uri
import com.local.studyplayer.data.media.AudioChunk
import com.local.studyplayer.data.media.AudioExtractor
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.WordTiming
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.coroutines.coroutineContext

/**
 * Video speech-to-bilingual-subtitle pipeline:
 * 1. Extracts local video audio chunks (AudioExtractor)
 * 2. Transcribes each chunk via OpenAI-compatible POST {asrBaseUrl}/audio/transcriptions
 * 3. Translates cues into Simplified Chinese via Baidu Translate API (BaiduTranslateClient)
 */
object AiSubtitleGenerator {

    private const val CONNECT_TIMEOUT_MS = 25_000
    private const val READ_TIMEOUT_MS = 180_000
    private const val NON_TIMESTAMP_ASR_CHUNK_MS = 25_000L

    suspend fun generateBilingualSubtitles(
        context: Context,
        videoUri: Uri,
        config: AiApiConfig,
        onProgress: (String) -> Unit
    ): List<SubtitleCue> = withContext(Dispatchers.IO) {
        require(config.isAsrConfigured) { "请先配置语音识别接口地址、API Key 和模型名称" }
        require(config.isBaiduTranslateConfigured) { "请先配置百度翻译 APP ID 和密钥" }

        val nonTimestampAsr = isNonTimestampAsr(config)
        val chunks = AudioExtractor.extractAudioChunks(
            context = context,
            videoUri = videoUri,
            maxChunkDurationMs = if (nonTimestampAsr) NON_TIMESTAMP_ASR_CHUNK_MS else AudioExtractor.DEFAULT_MAX_CHUNK_DURATION_MS,
            preferWav = nonTimestampAsr,
            onStatus = onProgress
        )
        try {
            val transcribed = mutableListOf<SubtitleCue>()
            chunks.forEachIndexed { idx, chunk ->
                coroutineContext.ensureActive()
                val label = if (chunks.size > 1) "(${idx + 1}/${chunks.size})" else ""
                onProgress("正在识别语音$label...")
                val chunkCues = transcribeChunk(chunk, config, nonTimestampAsr)
                transcribed.addAll(chunkCues)
            }

            if (transcribed.isEmpty()) {
                throw IllegalStateException("语音识别未返回有效台词，请检查视频音量或模型配置")
            }

            val sorted = transcribed
                .sortedWith(compareBy<SubtitleCue> { it.startMs }.thenBy { it.endMs })
                .mapIndexed { idx, cue -> cue.copy(index = idx) }

            // Translate into Simplified Chinese in batches
            val bilingual = translateCuesInBatches(sorted, config, onProgress)
            bilingual
        } finally {
            AudioExtractor.cleanupChunks(chunks)
        }
    }

    internal fun isNonTimestampAsr(config: AiApiConfig): Boolean {
        val url = config.asrBaseUrl.lowercase()
        val model = config.asrModel.lowercase()
        if (model.contains("whisper")) return false
        return url.contains("siliconflow") ||
            model.contains("sensevoice") ||
            model.contains("telespeech") ||
            model.contains("qwen3-asr") ||
            model.contains("xingchen")
    }

    private suspend fun transcribeChunk(
        chunk: AudioChunk,
        config: AiApiConfig,
        nonTimestampAsr: Boolean
    ): List<SubtitleCue> {
        val endpoint = normalizeEndpoint(config.asrBaseUrl, "audio/transcriptions")
        val attempts: List<Pair<String?, Boolean>> = if (nonTimestampAsr) {
            listOf(null to false, "json" to false)
        } else {
            listOf(
                "verbose_json" to true,
                "verbose_json" to false,
                "srt" to false,
                "json" to false
            )
        }
        var lastError: Exception? = null

        for ((format, requestWordTimestamps) in attempts) {
            coroutineContext.ensureActive()
            try {
                val body = postMultipartAudio(
                    endpointUrl = endpoint,
                    apiKey = config.asrApiKey,
                    model = config.asrModel,
                    chunk = chunk,
                    responseFormat = format,
                    requestWordTimestamps = requestWordTimestamps,
                    sourceLanguage = config.sourceLanguage
                )
                return parseTranscriptionResponse(
                    responseBody = body,
                    chunkStartOffsetMs = chunk.startOffsetMs,
                    chunkDurationMs = chunk.durationMs
                )
            } catch (e: HttpApiException) {
                lastError = e
                // If 401/403/404, don't retry other response_formats — fail immediately with clear error
                if (e.code == 401 || e.code == 403 || e.code == 404) throw e
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IllegalStateException("语音识别请求失败")
    }

    private suspend fun translateCuesInBatches(
        cues: List<SubtitleCue>,
        config: AiApiConfig,
        onProgress: (String) -> Unit
    ): List<SubtitleCue> {
        val translatedLines = BaiduTranslateClient.translateLinesToChinese(
            lines = cues.map { it.primaryText },
            config = config,
            onProgress = { completed, total ->
                onProgress("百度翻译中文字幕 ($completed/$total)...")
            }
        )
        return cues.mapIndexed { idx, cue ->
            val zh = translatedLines.getOrNull(idx).orEmpty().trim()
            if (zh.isNotBlank() && zh != cue.primaryText.trim()) {
                cue.copy(secondaryText = zh)
            } else {
                cue
            }
        }
    }

    private fun postMultipartAudio(
        endpointUrl: String,
        apiKey: String,
        model: String,
        chunk: AudioChunk,
        responseFormat: String?,
        requestWordTimestamps: Boolean,
        sourceLanguage: String
    ): String {
        val boundary = "----LocalStudyPlayerBoundary${System.currentTimeMillis()}"
        val crlf = "\r\n"

        // Pre-build form header and trailer so we can send an exact Content-Length
        // (strict OpenAI-compatible gateways like SiliconFlow reject Transfer-Encoding: chunked with HTTP 500)
        val prefixBuilder = StringBuilder()
        fun appendFormField(name: String, value: String) {
            prefixBuilder.append("--").append(boundary).append(crlf)
            prefixBuilder.append("Content-Disposition: form-data; name=\"").append(name).append("\"").append(crlf).append(crlf)
            prefixBuilder.append(value).append(crlf)
        }

        appendFormField("model", model)
        if (!responseFormat.isNullOrBlank()) {
            appendFormField("response_format", responseFormat)
        }
        if (requestWordTimestamps && responseFormat == "verbose_json") {
            appendFormField("timestamp_granularities[]", "segment")
            appendFormField("timestamp_granularities[]", "word")
        }
        if (sourceLanguage.isNotBlank() && !sourceLanguage.equals("auto", ignoreCase = true)) {
            appendFormField("language", sourceLanguage)
        }
        prefixBuilder.append("--").append(boundary).append(crlf)
        prefixBuilder.append("Content-Disposition: form-data; name=\"file\"; filename=\"")
            .append(chunk.file.name).append("\"").append(crlf)
        prefixBuilder.append("Content-Type: ").append(chunk.mimeType).append(crlf).append(crlf)

        val prefixBytes = prefixBuilder.toString().toByteArray(StandardCharsets.UTF_8)
        val suffixBytes = "$crlf--$boundary--$crlf".toByteArray(StandardCharsets.UTF_8)
        val totalLength = prefixBytes.size.toLong() + chunk.file.length() + suffixBytes.size.toLong()

        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setFixedLengthStreamingMode(totalLength)
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }

        try {
            BufferedOutputStream(conn.outputStream, 64 * 1024).use { out ->
                out.write(prefixBytes)
                FileInputStream(chunk.file).use { fis ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = fis.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                }
                out.write(suffixBytes)
                out.flush()
            }

            val status = conn.responseCode
            val respText = readResponseStream(conn, status)
            if (status !in 200..299) {
                throw HttpApiException(status, "语音识别接口错误 ($status): ${extractErrorMessage(respText)}")
            }
            return respText
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseTranscriptionResponse(
        responseBody: String,
        chunkStartOffsetMs: Long,
        chunkDurationMs: Long
    ): List<SubtitleCue> {
        val trimmed = responseBody.trim()
        if (trimmed.isEmpty()) return emptyList()

        // Case 1: JSON response (verbose_json with segments + optional words OR plain json with text)
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            if (obj != null) {
                val allWords = parseWhisperWordsArray(obj.optJSONArray("words"), chunkStartOffsetMs)
                val segments = obj.optJSONArray("segments")
                if (segments != null && segments.length() > 0) {
                    val cues = mutableListOf<SubtitleCue>()
                    for (i in 0 until segments.length()) {
                        val seg = segments.optJSONObject(i) ?: continue
                        val startSec = seg.optDouble("start", -1.0)
                        val endSec = seg.optDouble("end", -1.0)
                        val text = seg.optString("text", "").trim()
                        if (startSec >= 0.0 && endSec > startSec && text.isNotBlank()) {
                            val cueStartMs = chunkStartOffsetMs + (startSec * 1000.0).toLong()
                            val cueEndMs = chunkStartOffsetMs + (endSec * 1000.0).toLong()
                            val segWords = parseWhisperWordsArray(seg.optJSONArray("words"), chunkStartOffsetMs)
                                .ifEmpty {
                                    allWords.filter { w ->
                                        val mid = (w.startMs + w.endMs) / 2L
                                        mid in (cueStartMs - 80L)..(cueEndMs + 80L)
                                    }
                                }
                            cues.add(
                                SubtitleCue(
                                    index = cues.size,
                                    startMs = cueStartMs,
                                    endMs = cueEndMs,
                                    primaryText = text,
                                    wordTimings = segWords
                                )
                            )
                        }
                    }
                    if (cues.isNotEmpty()) return cues
                }

                // Fallback: plain text without timestamps -> split sentences proportionally across chunk duration
                if (obj.has("text")) {
                    val plainText = obj.optString("text", "").trim()
                    return if (plainText.isBlank()) {
                        emptyList()
                    } else {
                        splitPlainTextIntoTimedCues(plainText, chunkStartOffsetMs, chunkDurationMs)
                    }
                }
            }
        }

        // Case 2: SRT or VTT text response
        val srtCues = SubtitleParser.parseText(trimmed, "asr.srt")
        if (srtCues.isNotEmpty()) {
            return srtCues.map { cue ->
                cue.copy(
                    startMs = cue.startMs + chunkStartOffsetMs,
                    endMs = cue.endMs + chunkStartOffsetMs
                )
            }
        }

        return splitPlainTextIntoTimedCues(trimmed, chunkStartOffsetMs, chunkDurationMs)
    }

    internal fun normalizeEndpoint(baseUrl: String, path: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = path.trimStart('/')
        if (cleanBase.endsWith(cleanPath)) return cleanBase

        // Auto-insert /v1 when user entered a bare host origin like https://api.siliconflow.cn
        val parsedPath = runCatching { java.net.URI(cleanBase).path }.getOrNull().orEmpty()
        return if (parsedPath.isBlank() || parsedPath == "/") {
            "$cleanBase/v1/$cleanPath"
        } else {
            "$cleanBase/$cleanPath"
        }
    }

    private fun splitPlainTextIntoTimedCues(
        text: String,
        chunkStartOffsetMs: Long,
        chunkDurationMs: Long
    ): List<SubtitleCue> {
        val rawSentences = text
            .split(Regex("(?<=[。！？!?])\\s*|(?<=\\.)\\s+|\\r?\\n+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }

        // Break overly long run-on sentences on commas/semicolons for readable subtitles
        val sentences = mutableListOf<String>()
        for (s in rawSentences) {
            if (s.length <= 85) {
                sentences.add(s)
            } else {
                val clauses = s.split(Regex("(?<=[,，;；])\\s*"))
                    .map { it.trim() }
                    .filter { it.isNotBlank() }
                if (clauses.size <= 1) {
                    sentences.add(s)
                } else {
                    val buf = StringBuilder()
                    for (clause in clauses) {
                        if (buf.isNotEmpty() && buf.length + clause.length > 75) {
                            sentences.add(buf.toString().trim())
                            buf.clear()
                        }
                        if (buf.isNotEmpty()) buf.append(' ')
                        buf.append(clause)
                    }
                    if (buf.isNotEmpty()) sentences.add(buf.toString().trim())
                }
            }
        }
        if (sentences.isEmpty()) return emptyList()

        val totalChars = sentences.sumOf { it.length }.coerceAtLeast(1)
        val safeDuration = chunkDurationMs.coerceAtLeast(sentences.size * 1200L)
        var cursorMs = chunkStartOffsetMs

        return sentences.mapIndexed { idx, sentence ->
            val shareMs = (safeDuration * sentence.length / totalChars).coerceAtLeast(900L)
            val endMs = if (idx == sentences.lastIndex) {
                maxOf(cursorMs + 800L, chunkStartOffsetMs + safeDuration)
            } else {
                cursorMs + shareMs
            }
            val cue = SubtitleCue(
                index = idx,
                startMs = cursorMs,
                endMs = endMs,
                primaryText = sentence
            )
            cursorMs = endMs
            cue
        }
    }

    private fun parseWhisperWordsArray(
        wordsArray: JSONArray?,
        chunkStartOffsetMs: Long
    ): List<WordTiming> {
        if (wordsArray == null || wordsArray.length() == 0) return emptyList()
        val result = ArrayList<WordTiming>(wordsArray.length())
        for (i in 0 until wordsArray.length()) {
            val wObj = wordsArray.optJSONObject(i) ?: continue
            val word = wObj.optString("word", "").trim()
            val startSec = wObj.optDouble("start", -1.0)
            val endSec = wObj.optDouble("end", -1.0)
            if (word.isNotBlank() && startSec >= 0.0 && endSec >= startSec) {
                val sMs = chunkStartOffsetMs + (startSec * 1000.0).toLong()
                val eMs = (chunkStartOffsetMs + (endSec * 1000.0).toLong()).coerceAtLeast(sMs + 30L)
                result.add(WordTiming(word = word, startMs = sMs, endMs = eMs))
            }
        }
        return result
    }

    private fun readResponseStream(conn: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) conn.inputStream else conn.errorStream
        return stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
    }

    private fun extractErrorMessage(respText: String): String {
        val trimmed = respText.trim()
        if (trimmed.isEmpty()) return "空响应"
        val jsonMsg = runCatching {
            val obj = JSONObject(trimmed)
            obj.optJSONObject("error")?.optString("message")
                ?.takeIf { it.isNotBlank() }
                ?: obj.optString("message").takeIf { it.isNotBlank() }
        }.getOrNull()
        return (jsonMsg ?: trimmed).take(160)
    }

    private class HttpApiException(val code: Int, message: String) : Exception(message)
}
