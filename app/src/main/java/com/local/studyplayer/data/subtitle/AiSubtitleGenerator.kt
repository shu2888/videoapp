package com.local.studyplayer.data.subtitle

import android.content.Context
import android.net.Uri
import com.local.studyplayer.data.media.AudioChunk
import com.local.studyplayer.data.media.AudioExtractor
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.SubtitleCue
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
 * OpenAI-compatible AI pipeline:
 * 1. Extracts local video audio chunks (AudioExtractor)
 * 2. Transcribes each chunk via POST {asrBaseUrl}/audio/transcriptions (SRT / verbose_json / json fallback)
 * 3. Translates cues into idiomatic Simplified Chinese in batches via POST {chatBaseUrl}/chat/completions
 */
object AiSubtitleGenerator {

    private const val TRANSLATION_BATCH_SIZE = 25
    private const val CONNECT_TIMEOUT_MS = 25_000
    private const val READ_TIMEOUT_MS = 180_000
    private val CJK_CHAR_REGEX = Regex("""[\u4E00-\u9FFF]""")
    private val NUMBERED_LINE_REGEX = Regex("""^\s*(?:\[(\d+)]|(\d+)[.)、:：])\s*(.+)$""")

    suspend fun generateBilingualSubtitles(
        context: Context,
        videoUri: Uri,
        config: AiApiConfig,
        onProgress: (String) -> Unit
    ): List<SubtitleCue> = withContext(Dispatchers.IO) {
        require(config.isConfigured) { "请先配置 OpenAI 兼容接口地址、API Key 和模型名称" }

        val chunks = AudioExtractor.extractAudioChunks(context, videoUri, onStatus = onProgress)
        try {
            val transcribed = mutableListOf<SubtitleCue>()
            chunks.forEachIndexed { idx, chunk ->
                coroutineContext.ensureActive()
                val label = if (chunks.size > 1) "(${idx + 1}/${chunks.size})" else ""
                onProgress("正在识别语音$label...")
                val chunkCues = transcribeChunk(chunk, config)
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

    private suspend fun transcribeChunk(
        chunk: AudioChunk,
        config: AiApiConfig
    ): List<SubtitleCue> {
        val endpoint = normalizeEndpoint(config.asrBaseUrl, "audio/transcriptions")
        val formatsToTry = listOf("srt", "verbose_json", "json")
        var lastError: Exception? = null

        for (format in formatsToTry) {
            coroutineContext.ensureActive()
            try {
                val body = postMultipartAudio(
                    endpointUrl = endpoint,
                    apiKey = config.asrApiKey,
                    model = config.asrModel,
                    chunk = chunk,
                    responseFormat = format,
                    sourceLanguage = config.sourceLanguage
                )
                val parsed = parseTranscriptionResponse(
                    responseBody = body,
                    chunkStartOffsetMs = chunk.startOffsetMs,
                    chunkDurationMs = chunk.durationMs
                )
                if (parsed.isNotEmpty()) return parsed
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
        val result = cues.toMutableList()
        val endpoint = normalizeEndpoint(config.effectiveChatBaseUrl, "chat/completions")
        val total = cues.size

        var start = 0
        while (start < total) {
            coroutineContext.ensureActive()
            val end = minOf(start + TRANSLATION_BATCH_SIZE, total)
            onProgress("正在翻译中文字幕 ($end/$total)...")

            val batch = cues.subList(start, end)
            // Skip batch if every cue is already predominantly Chinese
            val needsTranslation = batch.any { !isPredominantlyChinese(it.primaryText) }
            if (needsTranslation) {
                val promptLines = batch.mapIndexed { idx, cue ->
                    "[${idx + 1}] ${cue.primaryText.replace("\n", " ").trim()}"
                }.joinToString("\n")

                val translatedMap = requestBatchTranslation(
                    endpointUrl = endpoint,
                    apiKey = config.effectiveChatApiKey,
                    model = config.chatModel,
                    numberedLines = promptLines,
                    expectedCount = batch.size
                )

                for (localIdx in batch.indices) {
                    val cue = batch[localIdx]
                    val zh = translatedMap[localIdx + 1]?.trim().orEmpty()
                    if (zh.isNotBlank() && zh != cue.primaryText.trim()) {
                        result[start + localIdx] = cue.copy(secondaryText = zh)
                    }
                }
            }
            start = end
        }
        return result
    }

    private fun requestBatchTranslation(
        endpointUrl: String,
        apiKey: String,
        model: String,
        numberedLines: String,
        expectedCount: Int
    ): Map<Int, String> {
        val systemPrompt =
            "You are a professional movie subtitle translator. Translate each numbered line into natural, concise Simplified Chinese suitable for video subtitles. Return ONLY the numbered translations in the exact format `[1] 中文翻译`, one line per item, with no explanations or extra text."

        val messages = JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", systemPrompt))
            put(JSONObject().put("role", "user").put("content", numberedLines))
        }
        val payload = JSONObject().apply {
            put("model", model)
            put("temperature", 0.2)
            put("messages", messages)
        }.toString()

        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }

        try {
            conn.outputStream.use { os ->
                os.write(payload.toByteArray(StandardCharsets.UTF_8))
            }
            val status = conn.responseCode
            val respText = readResponseStream(conn, status)
            if (status !in 200..299) {
                throw HttpApiException(status, "翻译接口错误 ($status): ${extractErrorMessage(respText)}")
            }
            val root = JSONObject(respText)
            val content = root.optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content")
                .orEmpty()
            return parseNumberedTranslations(content, expectedCount)
        } finally {
            conn.disconnect()
        }
    }

    private fun postMultipartAudio(
        endpointUrl: String,
        apiKey: String,
        model: String,
        chunk: AudioChunk,
        responseFormat: String,
        sourceLanguage: String
    ): String {
        val boundary = "----LocalStudyPlayerBoundary${System.currentTimeMillis()}"
        val crlf = "\r\n"
        val conn = (URL(endpointUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setChunkedStreamingMode(64 * 1024)
            setRequestProperty("Authorization", "Bearer $apiKey")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        }

        try {
            BufferedOutputStream(conn.outputStream, 64 * 1024).use { out ->
                fun writeFormField(name: String, value: String) {
                    val part = "--$boundary$crlf" +
                        "Content-Disposition: form-data; name=\"$name\"$crlf$crlf" +
                        "$value$crlf"
                    out.write(part.toByteArray(StandardCharsets.UTF_8))
                }

                writeFormField("model", model)
                writeFormField("response_format", responseFormat)
                if (sourceLanguage.isNotBlank() && !sourceLanguage.equals("auto", ignoreCase = true)) {
                    writeFormField("language", sourceLanguage)
                }

                val fileHeader = "--$boundary$crlf" +
                    "Content-Disposition: form-data; name=\"file\"; filename=\"${chunk.file.name}\"$crlf" +
                    "Content-Type: ${chunk.mimeType}$crlf$crlf"
                out.write(fileHeader.toByteArray(StandardCharsets.UTF_8))

                FileInputStream(chunk.file).use { fis ->
                    val buf = ByteArray(32 * 1024)
                    while (true) {
                        val read = fis.read(buf)
                        if (read <= 0) break
                        out.write(buf, 0, read)
                    }
                }
                out.write("$crlf--$boundary--$crlf".toByteArray(StandardCharsets.UTF_8))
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

        // Case 1: JSON response (verbose_json with segments OR plain json with text)
        if (trimmed.startsWith("{")) {
            val obj = runCatching { JSONObject(trimmed) }.getOrNull()
            if (obj != null) {
                val segments = obj.optJSONArray("segments")
                if (segments != null && segments.length() > 0) {
                    val cues = mutableListOf<SubtitleCue>()
                    for (i in 0 until segments.length()) {
                        val seg = segments.optJSONObject(i) ?: continue
                        val startSec = seg.optDouble("start", -1.0)
                        val endSec = seg.optDouble("end", -1.0)
                        val text = seg.optString("text", "").trim()
                        if (startSec >= 0.0 && endSec > startSec && text.isNotBlank()) {
                            cues.add(
                                SubtitleCue(
                                    index = cues.size,
                                    startMs = chunkStartOffsetMs + (startSec * 1000.0).toLong(),
                                    endMs = chunkStartOffsetMs + (endSec * 1000.0).toLong(),
                                    primaryText = text
                                )
                            )
                        }
                    }
                    if (cues.isNotEmpty()) return cues
                }

                // Fallback: plain text without timestamps -> split sentences proportionally across chunk duration
                val plainText = obj.optString("text", "").trim()
                if (plainText.isNotBlank()) {
                    return splitPlainTextIntoTimedCues(plainText, chunkStartOffsetMs, chunkDurationMs)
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

    internal fun parseNumberedTranslations(
        content: String,
        expectedCount: Int
    ): Map<Int, String> {
        val cleaned = content
            .replace("```text", "")
            .replace("```", "")
            .trim()
        val result = linkedMapOf<Int, String>()
        val nonEmptyLines = cleaned.lines().map { it.trim() }.filter { it.isNotEmpty() }

        for (line in nonEmptyLines) {
            val match = NUMBERED_LINE_REGEX.find(line)
            if (match != null) {
                val num = (match.groupValues[1].ifBlank { match.groupValues[2] }).toIntOrNull()
                val text = match.groupValues[3].trim()
                if (num != null && num in 1..expectedCount && text.isNotBlank()) {
                    result[num] = text
                }
            }
        }

        // Positional fallback if LLM omitted numbering but returned exact line count
        if (result.isEmpty() && nonEmptyLines.size == expectedCount) {
            nonEmptyLines.forEachIndexed { idx, line ->
                result[idx + 1] = line
            }
        }
        return result
    }

    internal fun normalizeEndpoint(baseUrl: String, path: String): String {
        val cleanBase = baseUrl.trim().trimEnd('/')
        val cleanPath = path.trimStart('/')
        return if (cleanBase.endsWith(cleanPath)) cleanBase else "$cleanBase/$cleanPath"
    }

    private fun splitPlainTextIntoTimedCues(
        text: String,
        chunkStartOffsetMs: Long,
        chunkDurationMs: Long
    ): List<SubtitleCue> {
        val sentences = text
            .split(Regex("(?<=[.!?。！？])\\s+"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (sentences.isEmpty()) return emptyList()

        val totalChars = sentences.sumOf { it.length }.coerceAtLeast(1)
        val safeDuration = chunkDurationMs.coerceAtLeast(sentences.size * 1500L)
        var cursorMs = chunkStartOffsetMs

        return sentences.mapIndexed { idx, sentence ->
            val shareMs = (safeDuration * sentence.length / totalChars).coerceAtLeast(1000L)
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

    private fun isPredominantlyChinese(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        val cjk = CJK_CHAR_REGEX.findAll(trimmed).count()
        return cjk >= 2 && cjk * 2 >= trimmed.length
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
