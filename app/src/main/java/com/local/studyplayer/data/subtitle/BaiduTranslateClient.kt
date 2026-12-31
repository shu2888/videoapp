package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.AiApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

/**
 * Native client for Baidu Translate Open Platform General Text Translation API:
 * POST https://fanyi-api.baidu.com/api/trans/vip/translate
 * Auth: appid + query + salt + secretKey -> lowercase 32-char MD5 sign.
 *
 * Also enriches manual word/phrase lookups in parallel with phonetics, audio URLs,
 * part-of-speech definitions, and bilingual example sentences.
 */
object BaiduTranslateClient {

    private const val ENDPOINT = "https://fanyi-api.baidu.com/api/trans/vip/translate"
    private const val YOUDAO_DICT_ENDPOINT = "https://dict.youdao.com/jsonapi_s?doctype=json&jsonversion=4&q="
    private const val YOUDAO_VOICE_BASE = "https://dict.youdao.com/dictvoice?audio="
    private const val FREE_DICT_ENDPOINT = "https://api.dictionaryapi.dev/api/v2/entries/en/"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 30_000
    private const val DICT_TIMEOUT_MS = 6_000
    private const val MAX_BATCH_LINES = 25
    private const val MAX_BATCH_UTF8_BYTES = 1800
    private val CJK_CHAR_REGEX = Regex("""[\u4E00-\u9FFF]""")

    enum class TranslationDirection(val label: String) {
        AUTO("自动互译"),
        TO_ZH("译为中文"),
        TO_EN("译为英文")
    }

    data class WordPartOfSpeech(
        val pos: String,
        val meaning: String
    )

    data class ExampleSentence(
        val original: String,
        val translation: String
    )

    data class DictionaryExtra(
        val ukPhonetic: String = "",
        val usPhonetic: String = "",
        val ukAudioUrl: String = "",
        val usAudioUrl: String = "",
        val partsOfSpeech: List<WordPartOfSpeech> = emptyList(),
        val wordForms: List<String> = emptyList(),
        val examples: List<ExampleSentence> = emptyList()
    ) {
        val hasAnyContent: Boolean
            get() = ukPhonetic.isNotBlank() ||
                usPhonetic.isNotBlank() ||
                partsOfSpeech.isNotEmpty() ||
                examples.isNotEmpty()
    }

    data class ManualTranslationResult(
        val sourceText: String,
        val direction: TranslationDirection,
        val translatedText: String,
        val details: String = "",
        val fromLang: String = "auto",
        val toLang: String = "zh",
        val dictionary: DictionaryExtra? = null
    )

    suspend fun translateManualText(
        text: String,
        direction: TranslationDirection,
        config: AiApiConfig
    ): ManualTranslationResult = withContext(Dispatchers.IO) {
        val cleanInput = text.trim()
        require(cleanInput.isNotBlank()) { "请输入要翻译的单词或句子" }
        require(config.isBaiduTranslateConfigured) { "请先配置百度翻译 APP ID 和密钥" }

        val targetLang = when (direction) {
            TranslationDirection.AUTO -> if (isPredominantlyChinese(cleanInput)) "en" else "zh"
            TranslationDirection.TO_ZH -> "zh"
            TranslationDirection.TO_EN -> "en"
        }

        coroutineScope {
            val baiduDeferred = async {
                requestWithRateLimitRetry(
                    query = cleanInput,
                    from = "auto",
                    to = targetLang,
                    appId = config.baiduAppId.trim(),
                    secretKey = config.baiduSecretKey.trim()
                )
            }

            // Enrich words / short phrases with phonetics, part-of-speech, and bilingual examples in parallel
            val shouldFetchDict = cleanInput.length <= 48 && !cleanInput.contains('\n')
            val dictDeferred = async {
                if (shouldFetchDict) runCatching { fetchDictionaryExtra(cleanInput) }.getOrNull() else null
            }

            val response = baiduDeferred.await()
            val translated = response.pairs.joinToString("\n") { it.second }.trim()
            if (translated.isBlank()) {
                throw IllegalStateException("百度翻译未返回有效译文")
            }

            var dictExtra = dictDeferred.await()
            // If user entered a Chinese word and translated to English, look up the English word for phonetics/POS/examples
            if ((dictExtra == null || (!dictExtra.hasAnyContent || dictExtra.partsOfSpeech.isEmpty())) &&
                response.toLang.equals("en", ignoreCase = true) &&
                translated.length <= 36 &&
                !translated.contains('\n')
            ) {
                val enExtra = runCatching { fetchDictionaryExtra(translated) }.getOrNull()
                if (enExtra != null && enExtra.hasAnyContent) {
                    dictExtra = mergeDictionaryExtras(primary = enExtra, secondary = dictExtra)
                }
            }

            val detailLabel = "百度翻译 · ${languageDisplayName(response.fromLang)} → ${languageDisplayName(response.toLang)}"
            ManualTranslationResult(
                sourceText = cleanInput,
                direction = direction,
                translatedText = translated,
                details = detailLabel,
                fromLang = response.fromLang,
                toLang = response.toLang,
                dictionary = dictExtra?.takeIf { it.hasAnyContent }
            )
        }
    }

    data class WordEnrichmentResult(
        val meaning: String = "",
        val dictionary: DictionaryExtra? = null
    )

    /**
     * Best-effort lookup to enrich a newly added vocabulary word with Chinese translation,
     * phonetics, part of speech, and example sentences. Works even without Baidu credentials
     * by falling back to dictionary APIs.
     */
    suspend fun lookupWordEnrichment(
        text: String,
        config: AiApiConfig
    ): WordEnrichmentResult? = withContext(Dispatchers.IO) {
        val clean = text.trim()
        if (clean.isEmpty()) return@withContext null

        if (config.isBaiduTranslateConfigured) {
            val translated = runCatching {
                translateManualText(clean, TranslationDirection.AUTO, config)
            }.getOrNull()
            if (translated != null) {
                return@withContext WordEnrichmentResult(
                    meaning = translated.translatedText,
                    dictionary = translated.dictionary
                )
            }
        }

        val dict = if (clean.length <= 48 && !clean.contains('\n')) {
            runCatching { fetchDictionaryExtra(clean) }.getOrNull()
        } else {
            null
        }
        if (dict == null || !dict.hasAnyContent) return@withContext null

        val primaryMeaning = dict.partsOfSpeech
            .take(2)
            .joinToString("；") { item ->
                if (item.pos.isNotBlank()) "${item.pos} ${item.meaning}" else item.meaning
            }
            .trim()

        WordEnrichmentResult(
            meaning = primaryMeaning,
            dictionary = dict
        )
    }

    /**
     * Translates a list of subtitle lines into Simplified Chinese in batches using Baidu's
     * native newline-delimited multi-line translation support.
     */
    suspend fun translateLinesToChinese(
        lines: List<String>,
        config: AiApiConfig,
        onProgress: (completed: Int, total: Int) -> Unit = { _, _ -> }
    ): List<String> = withContext(Dispatchers.IO) {
        require(config.isBaiduTranslateConfigured) { "请先配置百度翻译 APP ID 和密钥" }
        if (lines.isEmpty()) return@withContext emptyList()

        val result = MutableList(lines.size) { "" }
        val pendingIndices = lines.indices.filter { idx ->
            val t = lines[idx].trim()
            t.isNotBlank() && !isPredominantlyChinese(t)
        }
        val total = lines.size
        var completed = 0

        var cursor = 0
        while (cursor < pendingIndices.size) {
            coroutineContext.ensureActive()

            val batchIndices = mutableListOf<Int>()
            val batchTexts = mutableListOf<String>()
            var batchBytes = 0

            while (cursor < pendingIndices.size && batchIndices.size < MAX_BATCH_LINES) {
                val idx = pendingIndices[cursor]
                // Flatten any embedded newline so every input line maps 1-to-1 to a trans_result item
                val sanitized = lines[idx].replace(Regex("\\r?\\n+"), " ").trim()
                val byteLen = sanitized.toByteArray(StandardCharsets.UTF_8).size + 1
                if (batchIndices.isNotEmpty() && batchBytes + byteLen > MAX_BATCH_UTF8_BYTES) {
                    break
                }
                batchIndices.add(idx)
                batchTexts.add(sanitized)
                batchBytes += byteLen
                cursor++
            }

            val joinedQuery = batchTexts.joinToString("\n")
            val response = requestWithRateLimitRetry(
                query = joinedQuery,
                from = "auto",
                to = "zh",
                appId = config.baiduAppId.trim(),
                secretKey = config.baiduSecretKey.trim()
            )

            // Map trans_result items back 1-to-1 to batchIndices
            for (i in batchIndices.indices) {
                val dst = response.pairs.getOrNull(i)?.second?.trim().orEmpty()
                if (dst.isNotBlank() && dst != batchTexts[i]) {
                    result[batchIndices[i]] = dst
                }
            }

            completed = (batchIndices.lastOrNull()?.plus(1) ?: total).coerceAtMost(total)
            onProgress(completed, total)

            // Gentle pacing between batches for standard/advanced QPS limits
            if (cursor < pendingIndices.size) {
                delay(150L)
            }
        }

        onProgress(total, total)
        result
    }

    private fun fetchDictionaryExtra(query: String): DictionaryExtra? {
        val encoded = URLEncoder.encode(query, "UTF-8")
        // 1. Fast domestic dictionary source (phonetics, POS, word forms, bilingual examples, voice URLs)
        val youdao = runCatching {
            val body = httpGetText("$YOUDAO_DICT_ENDPOINT$encoded", DICT_TIMEOUT_MS)
            parseYoudaoDictionaryJson(body, query)
        }.getOrNull()

        if (youdao != null && youdao.hasAnyContent && (youdao.partsOfSpeech.isNotEmpty() || youdao.examples.isNotEmpty())) {
            return youdao
        }

        // 2. Fallback to Free Dictionary API for English single words
        val isSingleAsciiWord = query.matches(Regex("^[A-Za-z][A-Za-z'-]{0,30}$"))
        if (isSingleAsciiWord) {
            val freeDict = runCatching {
                val body = httpGetText("$FREE_DICT_ENDPOINT$encoded", DICT_TIMEOUT_MS)
                parseFreeDictionaryJson(body)
            }.getOrNull()
            if (freeDict != null && freeDict.hasAnyContent) {
                return mergeDictionaryExtras(primary = youdao, secondary = freeDict)
            }
        }

        return youdao
    }

    private fun mergeDictionaryExtras(
        primary: DictionaryExtra?,
        secondary: DictionaryExtra?
    ): DictionaryExtra? {
        if (primary == null) return secondary
        if (secondary == null) return primary
        return DictionaryExtra(
            ukPhonetic = primary.ukPhonetic.ifBlank { secondary.ukPhonetic },
            usPhonetic = primary.usPhonetic.ifBlank { secondary.usPhonetic },
            ukAudioUrl = primary.ukAudioUrl.ifBlank { secondary.ukAudioUrl },
            usAudioUrl = primary.usAudioUrl.ifBlank { secondary.usAudioUrl },
            partsOfSpeech = primary.partsOfSpeech.ifEmpty { secondary.partsOfSpeech },
            wordForms = primary.wordForms.ifEmpty { secondary.wordForms },
            examples = primary.examples.ifEmpty { secondary.examples }
        )
    }

    internal fun parseYoudaoDictionaryJson(rawJson: String, query: String): DictionaryExtra? {
        val root = runCatching { JSONObject(rawJson.trim()) }.getOrNull() ?: return null

        val ecObj = root.optJSONObject("ec")
        val ecWord: JSONObject? = ecObj?.optJSONObject("word")
            ?: ecObj?.optJSONArray("word")?.optJSONObject(0)
        val simpleWord: JSONObject? = root.optJSONObject("simple")
            ?.optJSONArray("word")
            ?.optJSONObject(0)

        val ukPhone = ecWord?.optString("ukphone", "").orEmpty()
            .ifBlank { simpleWord?.optString("ukphone", "").orEmpty() }
            .trim()
        val usPhone = ecWord?.optString("usphone", "").orEmpty()
            .ifBlank { simpleWord?.optString("usphone", "").orEmpty() }
            .trim()

        val ukSpeechParam = ecWord?.optString("ukspeech", "").orEmpty()
            .ifBlank { simpleWord?.optString("ukspeech", "").orEmpty() }
            .trim()
        val usSpeechParam = ecWord?.optString("usspeech", "").orEmpty()
            .ifBlank { simpleWord?.optString("usspeech", "").orEmpty() }
            .trim()

        val encodedQuery = URLEncoder.encode(query, "UTF-8")
        val ukAudio = when {
            ukSpeechParam.isNotBlank() -> "$YOUDAO_VOICE_BASE$ukSpeechParam"
            ukPhone.isNotBlank() -> "$YOUDAO_VOICE_BASE$encodedQuery&type=1"
            else -> ""
        }
        val usAudio = when {
            usSpeechParam.isNotBlank() -> "$YOUDAO_VOICE_BASE$usSpeechParam"
            usPhone.isNotBlank() -> "$YOUDAO_VOICE_BASE$encodedQuery&type=2"
            else -> ""
        }

        // Parse part-of-speech list (ec.word.trs)
        val posList = mutableListOf<WordPartOfSpeech>()
        val trsArr = ecWord?.optJSONArray("trs")
        if (trsArr != null) {
            for (i in 0 until trsArr.length()) {
                val item = trsArr.optJSONObject(i) ?: continue
                val pos = item.optString("pos", "").trim()
                val tran = item.optString("tran", "").trim()
                if (tran.isNotBlank()) {
                    posList.add(WordPartOfSpeech(pos = pos, meaning = tran))
                } else {
                    // Alternate nested structure: tr[0].l.i[0]
                    val nested = item.optJSONArray("tr")
                        ?.optJSONObject(0)
                        ?.optJSONObject("l")
                        ?.optJSONArray("i")
                        ?.optString(0, "")
                        .orEmpty()
                        .trim()
                    if (nested.isNotBlank()) {
                        val match = Regex("^([a-zA-Z]+\\.)\\s*(.+)$").find(nested)
                        if (match != null) {
                            posList.add(WordPartOfSpeech(match.groupValues[1], match.groupValues[2].trim()))
                        } else {
                            posList.add(WordPartOfSpeech("", nested))
                        }
                    }
                }
            }
        }

        // Parse word forms (e.g. 复数、过去式、比较级)
        val forms = mutableListOf<String>()
        val wfsArr = ecWord?.optJSONArray("wfs")
        if (wfsArr != null) {
            for (i in 0 until wfsArr.length()) {
                val wf = wfsArr.optJSONObject(i)?.optJSONObject("wf") ?: continue
                val name = wf.optString("name", "").trim()
                val value = wf.optString("value", "").trim()
                if (name.isNotBlank() && value.isNotBlank()) {
                    forms.add("$name: $value")
                }
            }
        }

        // Parse bilingual example sentences (blng_sents_part.sentence-pair)
        val examples = mutableListOf<ExampleSentence>()
        val sentArr = root.optJSONObject("blng_sents_part")?.optJSONArray("sentence-pair")
        if (sentArr != null) {
            val candidates = mutableListOf<ExampleSentence>()
            for (i in 0 until sentArr.length()) {
                val pair = sentArr.optJSONObject(i) ?: continue
                val orig = pair.optString("sentence", "").trim()
                val trans = pair.optString("sentence-translation", "").trim()
                if (orig.isNotBlank() && trans.isNotBlank()) {
                    candidates.add(ExampleSentence(orig, trans))
                }
            }
            // Prefer concise, natural example sentences first
            val sorted = candidates.sortedBy { if (it.original.length in 18..110) 0 else 1 }
            examples.addAll(sorted.take(3))
        }

        return DictionaryExtra(
            ukPhonetic = ukPhone,
            usPhonetic = usPhone,
            ukAudioUrl = ukAudio,
            usAudioUrl = usAudio,
            partsOfSpeech = posList.take(5),
            wordForms = forms.take(5),
            examples = examples
        )
    }

    internal fun parseFreeDictionaryJson(rawJson: String): DictionaryExtra? {
        val arr = runCatching { JSONArray(rawJson.trim()) }.getOrNull() ?: return null
        val entry = arr.optJSONObject(0) ?: return null

        var phonetic = entry.optString("phonetic", "").trim().trim('/')
        var audioUrl = ""
        val phoneticsArr = entry.optJSONArray("phonetics")
        if (phoneticsArr != null) {
            for (i in 0 until phoneticsArr.length()) {
                val p = phoneticsArr.optJSONObject(i) ?: continue
                if (phonetic.isBlank()) {
                    phonetic = p.optString("text", "").trim().trim('/')
                }
                if (audioUrl.isBlank()) {
                    audioUrl = p.optString("audio", "").trim()
                }
            }
        }

        val posList = mutableListOf<WordPartOfSpeech>()
        val examples = mutableListOf<ExampleSentence>()
        val meaningsArr = entry.optJSONArray("meanings")
        if (meaningsArr != null) {
            for (i in 0 until meaningsArr.length()) {
                val m = meaningsArr.optJSONObject(i) ?: continue
                val pos = abbreviatePos(m.optString("partOfSpeech", "").trim())
                val defs = m.optJSONArray("definitions") ?: continue
                val firstDef = defs.optJSONObject(0)?.optString("definition", "").orEmpty().trim()
                if (firstDef.isNotBlank()) {
                    posList.add(WordPartOfSpeech(pos = pos, meaning = firstDef))
                }
                for (j in 0 until defs.length()) {
                    val ex = defs.optJSONObject(j)?.optString("example", "").orEmpty().trim()
                    if (ex.isNotBlank() && examples.size < 3) {
                        examples.add(ExampleSentence(original = ex, translation = ""))
                    }
                }
            }
        }

        return DictionaryExtra(
            ukPhonetic = phonetic,
            usPhonetic = phonetic,
            ukAudioUrl = audioUrl,
            usAudioUrl = audioUrl,
            partsOfSpeech = posList.take(5),
            examples = examples
        )
    }

    private fun abbreviatePos(raw: String): String = when (raw.lowercase()) {
        "noun" -> "n."
        "verb" -> "v."
        "adjective" -> "adj."
        "adverb" -> "adv."
        "pronoun" -> "pron."
        "preposition" -> "prep."
        "conjunction" -> "conj."
        "interjection" -> "interj."
        else -> raw
    }

    private fun httpGetText(url: String, timeoutMs: Int): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "Mozilla/5.0")
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val status = conn.responseCode
            if (status !in 200..299) {
                throw IllegalStateException("HTTP $status")
            }
            conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    internal data class ParsedBaiduResponse(
        val fromLang: String,
        val toLang: String,
        val pairs: List<Pair<String, String>>
    )

    private suspend fun requestWithRateLimitRetry(
        query: String,
        from: String,
        to: String,
        appId: String,
        secretKey: String
    ): ParsedBaiduResponse {
        var attempt = 0
        while (true) {
            coroutineContext.ensureActive()
            val salt = "${System.currentTimeMillis()}$attempt"
            val sign = computeSign(appId, query, salt, secretKey)
            val rawBody = postTranslateForm(
                query = query,
                from = from,
                to = to,
                appId = appId,
                salt = salt,
                sign = sign
            )
            val parsed = parseResponseOrThrow(rawBody)
            if (parsed != null) return parsed

            // null means retryable QPS rate limit (54003)
            attempt++
            if (attempt > 2) {
                throw IllegalStateException("百度翻译请求频率受限 (54003)，请稍后再试或在百度后台完成个人认证提升 QPS")
            }
            delay(1150L)
        }
    }

    private fun postTranslateForm(
        query: String,
        from: String,
        to: String,
        appId: String,
        salt: String,
        sign: String
    ): String {
        fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")
        val formBody = buildString {
            append("q=").append(enc(query))
            append("&from=").append(enc(from))
            append("&to=").append(enc(to))
            append("&appid=").append(enc(appId))
            append("&salt=").append(enc(salt))
            append("&sign=").append(enc(sign))
        }.toByteArray(StandardCharsets.UTF_8)

        val conn = (URL(ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setFixedLengthStreamingMode(formBody.size)
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            setRequestProperty("Accept", "application/json")
        }

        try {
            conn.outputStream.use { it.write(formBody) }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(StandardCharsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (status !in 200..299) {
                throw IllegalStateException("百度翻译网络错误 ($status): ${text.take(120)}")
            }
            return text
        } finally {
            conn.disconnect()
        }
    }

    /**
     * Parses a Baidu Translate JSON response.
     * Returns null specifically when Baidu returns error_code "54003" (rate limit) so caller can retry.
     */
    internal fun parseResponseOrThrow(responseBody: String): ParsedBaiduResponse? {
        val obj = runCatching { JSONObject(responseBody.trim()) }.getOrNull()
            ?: throw IllegalStateException("百度翻译返回格式异常")

        val errorCode = obj.optString("error_code", "").trim()
        if (errorCode.isNotEmpty() && errorCode != "52000") {
            if (errorCode == "54003") return null
            val rawMsg = obj.optString("error_msg", "").trim()
            throw IllegalStateException(friendlyErrorMessage(errorCode, rawMsg))
        }

        val fromLang = obj.optString("from", "auto")
        val toLang = obj.optString("to", "zh")
        val arr = obj.optJSONArray("trans_result")
            ?: throw IllegalStateException("百度翻译未返回 trans_result")

        val pairs = mutableListOf<Pair<String, String>>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val src = item.optString("src", "")
            val dst = item.optString("dst", "")
            pairs.add(src to dst)
        }
        return ParsedBaiduResponse(fromLang = fromLang, toLang = toLang, pairs = pairs)
    }

    internal fun computeSign(appId: String, query: String, salt: String, secretKey: String): String {
        val raw = "$appId$query$salt$secretKey"
        val digest = MessageDigest.getInstance("MD5").digest(raw.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    internal fun friendlyErrorMessage(code: String, rawMsg: String): String {
        return when (code) {
            "52001" -> "百度翻译请求超时，请重试"
            "52002" -> "百度翻译系统繁忙，请稍后重试"
            "52003" -> "百度翻译未授权，请检查 APP ID 是否正确且已开通「通用文本翻译」"
            "54000" -> "缺少必填参数，请检查输入内容"
            "54001" -> "百度翻译签名错误，请检查密钥 (Secret Key) 是否填写正确（注意不要带空格）"
            "54003" -> "访问频率受限，请稍后再试"
            "54004" -> "百度翻译账户余额不足或本月免费额度已用完"
            "54005" -> "单次翻译文本过长，请缩短后重试"
            "58000" -> "客户端 IP 受限，请在百度翻译控制台关闭 IP 白名单限制"
            "58001" -> "不支持当前翻译语言方向"
            "58002" -> "百度翻译服务当前已关闭，请在控制台开启"
            "90107" -> "百度开发者认证未通过或未生效"
            else -> if (rawMsg.isNotBlank()) "百度翻译错误 ($code): $rawMsg" else "百度翻译错误 ($code)"
        }
    }

    internal fun isPredominantlyChinese(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return true
        val cjk = CJK_CHAR_REGEX.findAll(trimmed).count()
        return cjk >= 2 && cjk * 2 >= trimmed.length
    }

    fun buildVoiceAudioUrl(text: String, accentType: Int = 2): String {
        val encoded = URLEncoder.encode(text.trim(), "UTF-8")
        return "$YOUDAO_VOICE_BASE$encoded&type=$accentType"
    }

    private fun languageDisplayName(code: String): String = when (code.lowercase()) {
        "zh" -> "中文"
        "en" -> "英语"
        "jp" -> "日语"
        "kor" -> "韩语"
        "fra" -> "法语"
        "de" -> "德语"
        "spa" -> "西班牙语"
        "ru" -> "俄语"
        "yue" -> "粤语"
        "cht" -> "繁体中文"
        "auto" -> "自动检测"
        else -> code.uppercase()
    }
}
