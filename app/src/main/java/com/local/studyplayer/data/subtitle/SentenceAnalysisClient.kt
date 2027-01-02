package com.local.studyplayer.data.subtitle

import com.local.studyplayer.data.model.AiApiConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

data class SentenceStructureItem(
    val segment: String,
    val role: String,
    val partOfSpeech: String,
    val explanation: String
) {
    val roleTag: String
        get() = when {
            role.isNotBlank() && partOfSpeech.isNotBlank() -> "$role · $partOfSpeech"
            role.isNotBlank() -> role
            else -> partOfSpeech
        }
}

data class SentenceAnalysisResult(
    val sentence: String,
    val translation: String,
    val structures: List<SentenceStructureItem>,
    val isAiGenerated: Boolean,
    val sourceLabel: String = ""
)

/**
 * Analyzes an English subtitle sentence into structured grammatical components
 * (translation + clause/subject/predicate/object/modifier breakdown).
 *
 * Uses an OpenAI-compatible LLM endpoint (DeepSeek, SiliconFlow, relay APIs, etc.) when configured,
 * and provides a fast, offline rule-based syntax analyzer fallback when no AI key is set.
 */
object SentenceAnalysisClient {

    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 45_000

    private val SYSTEM_PROMPT = """
你是一位专业、严谨且讲解通俗易懂的英语语法精读老师。请对用户给出的英文句子进行精准翻译和逐块「句子结构」解析。

必须严格只返回合法 JSON，不要输出任何额外解释、前缀或 Markdown 以外的内容，JSON 格式如下：
{
  "translation": "自然流畅的中文翻译",
  "structures": [
    {
      "segment": "原句中的精确词块或从句（按原句从左到右顺序拆分，覆盖全句核心成分）",
      "role": "句子成分（如：时间状语从句、条件状语从句、主语、谓语、宾语、表语、定语、状语、补足语、插入语等）",
      "partOfSpeech": "词性或短语类型（如：从句、代词、动词短语、名词短语、形容词、不定式短语、介词短语、动名词短语、副词等）",
      "explanation": "简洁精准的中文语法与语义说明（点明搭配用法、修饰对象、逻辑主语或时态语态要点，1-2句话）"
    }
  ]
}

要求：
1. structures 按原句从左到右的语序拆分，通常 3 到 8 条，覆盖全句关键成分，不要遗漏核心短语或从句。
2. segment 必须使用原句中的英文原文。
3. 若用户同时提供了参考译文，可结合语境润色为最自然的中文翻译。
    """.trimIndent()

    suspend fun analyzeSentence(
        sentence: String,
        existingTranslation: String,
        config: AiApiConfig
    ): SentenceAnalysisResult = withContext(Dispatchers.IO) {
        val cleanSentence = sentence.trim().replace(Regex("\\s+"), " ")
        require(cleanSentence.isNotEmpty()) { "当前字幕内容为空，无法解析" }

        if (config.isLlmConfigured) {
            return@withContext requestLlmAnalysis(cleanSentence, existingTranslation.trim(), config)
        }

        // Offline / unconfigured fallback: use existing Chinese subtitle or Baidu Translate if configured
        var translation = existingTranslation.trim()
        if (translation.isBlank() && config.isBaiduTranslateConfigured) {
            translation = runCatching {
                BaiduTranslateClient.translateManualText(
                    text = cleanSentence,
                    direction = BaiduTranslateClient.TranslationDirection.TO_ZH,
                    config = config
                ).translatedText
            }.getOrDefault("")
        }
        analyzeLocally(cleanSentence, translation)
    }

    internal fun normalizeChatCompletionsUrl(rawBaseUrl: String): String {
        val trimmed = rawBaseUrl.trim().trimEnd('/')
        if (trimmed.isEmpty()) return "${AiApiConfig.DEFAULT_LLM_BASE_URL}/v1/chat/completions"
        val lower = trimmed.lowercase()
        return when {
            lower.endsWith("/chat/completions") -> trimmed
            lower.endsWith("/v1") -> "$trimmed/chat/completions"
            else -> "$trimmed/v1/chat/completions"
        }
    }

    private fun requestLlmAnalysis(
        sentence: String,
        existingTranslation: String,
        config: AiApiConfig
    ): SentenceAnalysisResult {
        val endpoint = normalizeChatCompletionsUrl(config.llmBaseUrl)
        val userPrompt = buildString {
            append("请解析下面这句英文：\n")
            append(sentence)
            if (existingTranslation.isNotBlank()) {
                append("\n\n参考中文字幕：")
                append(existingTranslation)
            }
        }

        val payload = JSONObject().apply {
            put("model", config.llmModel.trim())
            put("temperature", 0.2)
            val messages = JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "system")
                    put("content", SYSTEM_PROMPT)
                })
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", userPrompt)
                })
            }
            put("messages", messages)
        }

        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Authorization", "Bearer ${config.llmApiKey.trim()}")
        }

        try {
            OutputStreamWriter(conn.outputStream, StandardCharsets.UTF_8).use { writer ->
                writer.write(payload.toString())
            }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = if (stream != null) {
                BufferedReader(InputStreamReader(stream, StandardCharsets.UTF_8)).use { it.readText() }
            } else {
                ""
            }

            if (code !in 200..299) {
                val errMsg = runCatching {
                    JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
                }.getOrDefault("")
                throw IllegalStateException(
                    if (errMsg.isNotBlank()) "AI 解析请求失败 ($code)：$errMsg"
                    else "AI 解析请求失败 (HTTP $code)，请检查接口地址、模型名和 API Key"
                )
            }

            val root = JSONObject(body)
            val content = root
                .optJSONArray("choices")
                ?.optJSONObject(0)
                ?.optJSONObject("message")
                ?.optString("content", "")
                .orEmpty()
                .trim()

            if (content.isBlank()) {
                throw IllegalStateException("AI 未返回有效解析内容")
            }

            return parseLlmAnalysisJson(
                rawContent = content,
                sentence = sentence,
                fallbackTranslation = existingTranslation,
                modelName = config.llmModel.trim()
            )
        } finally {
            conn.disconnect()
        }
    }

    internal fun parseLlmAnalysisJson(
        rawContent: String,
        sentence: String,
        fallbackTranslation: String = "",
        modelName: String = ""
    ): SentenceAnalysisResult {
        val jsonText = extractJsonObject(rawContent)
            ?: throw IllegalStateException("AI 返回格式无法解析，请点击「重新解析」重试")

        val obj = JSONObject(jsonText)
        val translation = obj.optString("translation", "").trim()
            .ifBlank { fallbackTranslation.trim() }

        val arr = obj.optJSONArray("structures")
            ?: obj.optJSONArray("items")
            ?: obj.optJSONArray("analysis")
            ?: JSONArray()

        val structures = mutableListOf<SentenceStructureItem>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val segment = item.optString("segment", "")
                .ifBlank { item.optString("text", "") }
                .ifBlank { item.optString("phrase", "") }
                .trim()
            val role = item.optString("role", "")
                .ifBlank { item.optString("component", "") }
                .trim()
            val pos = item.optString("partOfSpeech", "")
                .ifBlank { item.optString("pos", "") }
                .ifBlank { item.optString("type", "") }
                .trim()
            val explanation = item.optString("explanation", "")
                .ifBlank { item.optString("detail", "") }
                .ifBlank { item.optString("note", "") }
                .trim()
            if (segment.isNotBlank() && (role.isNotBlank() || pos.isNotBlank() || explanation.isNotBlank())) {
                structures.add(
                    SentenceStructureItem(
                        segment = segment,
                        role = role,
                        partOfSpeech = pos,
                        explanation = explanation
                    )
                )
            }
        }

        if (structures.isEmpty()) {
            throw IllegalStateException("AI 未返回句子结构拆分条目，请重试")
        }

        return SentenceAnalysisResult(
            sentence = sentence,
            translation = translation,
            structures = structures,
            isAiGenerated = true,
            sourceLabel = if (modelName.isNotBlank()) "AI 深度解析 · $modelName" else "AI 深度解析"
        )
    }

    internal fun extractJsonObject(raw: String): String? {
        val stripped = raw
            .replace(Regex("^```(?:json)?\\s*", RegexOption.IGNORE_CASE), "")
            .replace(Regex("\\s*```$"), "")
            .trim()
        val start = stripped.indexOf('{')
        val end = stripped.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return stripped.substring(start, end + 1)
    }

    // --- Offline / Unconfigured Built-in Rule-Based English Syntax Analyzer ---

    private data class ClauseTrigger(
        val prefix: String,
        val role: String,
        val hint: String
    )

    private val CLAUSE_TRIGGERS = listOf(
        ClauseTrigger("the moment that", "时间状语从句", "the moment that 相当于 as soon as，引导时间状语从句；that 不作从句成分。"),
        ClauseTrigger("the moment", "时间状语从句", "the moment 相当于 as soon as，直接引导时间状语从句，表示“一……就……”。"),
        ClauseTrigger("as soon as", "时间状语从句", "as soon as 引导时间状语从句，强调前后动作紧接着发生。"),
        ClauseTrigger("even though", "让步状语从句", "even though 引导让步状语从句，表示“尽管、即使”。"),
        ClauseTrigger("even if", "让步状语从句", "even if 引导让步状语从句，表示假设性的让步关系。"),
        ClauseTrigger("in order that", "目的状语从句", "in order that 引导目的状语从句，说明主句动作的目的。"),
        ClauseTrigger("so that", "目的/结果状语从句", "so that 引导目的或结果状语从句。"),
        ClauseTrigger("as long as", "条件状语从句", "as long as 引导条件状语从句，表示“只要……”。"),
        ClauseTrigger("no matter", "让步状语从句", "no matter 引导让步状语从句，表示“无论……”。"),
        ClauseTrigger("although", "让步状语从句", "although 引导让步状语从句，表达转折语义。"),
        ClauseTrigger("though", "让步状语从句", "though 引导让步状语从句，表达转折让步关系。"),
        ClauseTrigger("because", "原因状语从句", "because 引导原因状语从句，说明主句动作发生的原因。"),
        ClauseTrigger("whenever", "时间状语从句", "whenever 引导时间状语从句，表示“每当……”。"),
        ClauseTrigger("while", "时间/对比状语从句", "while 引导时间状语从句（当……时）或对比关系（而……）。"),
        ClauseTrigger("when", "时间状语从句", "when 引导时间状语从句，交代主句动作发生的时间背景。"),
        ClauseTrigger("before", "时间状语从句", "before 引导时间状语从句，表示“在……之前”。"),
        ClauseTrigger("after", "时间状语从句", "after 引导时间状语从句，表示“在……之后”。"),
        ClauseTrigger("until", "时间状语从句", "until 引导时间状语从句，表示动作持续到某一时间点。"),
        ClauseTrigger("unless", "条件状语从句", "unless 相当于 if...not，引导条件状语从句，表示“除非……”。"),
        ClauseTrigger("since", "时间/原因状语从句", "since 引导时间状语从句（自从）或原因状语从句（既然）。"),
        ClauseTrigger("if", "条件状语从句", "if 引导条件状语从句，提出假设或前提条件。")
    )

    private val PHRASAL_VERBS = listOf(
        "come up with" to "固定短语动词，意为“想出、提出”，作主句谓语。",
        "look forward to" to "固定短语动词，意为“期待、盼望”，后接名词或动名词。",
        "put up with" to "固定短语动词，意为“忍受、容忍”，作谓语动词短语。",
        "get rid of" to "固定短语动词，意为“摆脱、除去”，作谓语动词短语。",
        "run out of" to "固定短语动词，意为“用完、耗尽”，作谓语动词短语。",
        "take care of" to "固定短语动词，意为“照顾、处理”，作谓语动词短语。",
        "take advantage of" to "固定短语动词，意为“利用”，作谓语动词短语。",
        "make use of" to "固定短语动词，意为“利用”，作谓语动词短语。",
        "pay attention to" to "固定短语动词，意为“注意、关注”，作谓语动词短语。",
        "get used to" to "固定短语，意为“习惯于”，后接名词或动名词。",
        "keep up with" to "固定短语动词，意为“跟上、保持同步”。",
        "catch up with" to "固定短语动词，意为“追上、赶上”。",
        "give up" to "固定短语动词，意为“放弃”，作谓语动词短语。",
        "figure out" to "固定短语动词，意为“弄清楚、想出办法”。",
        "find out" to "固定短语动词，意为“查明、发现真相”。",
        "turn out" to "固定短语动词，意为“结果是、证明是”。",
        "end up" to "固定短语动词，意为“最终成为、以……告终”。",
        "carry out" to "固定短语动词，意为“执行、实施”。",
        "work out" to "固定短语动词，意为“解决、算出、奏效”。",
        "pick up" to "固定短语动词，意为“捡起、学会、接人”。",
        "point out" to "固定短语动词，意为“指出、说明”。",
        "set up" to "固定短语动词，意为“建立、设置”。",
        "make up" to "固定短语动词，意为“组成、编造、弥补”。",
        "deal with" to "固定短语动词，意为“处理、应对”。",
        "depend on" to "固定短语动词，意为“取决于、依赖”。",
        "focus on" to "固定短语动词，意为“专注于、聚焦于”。",
        "lead to" to "固定短语动词，意为“导致、通向”。",
        "result in" to "固定短语动词，意为“导致、造成”。",
        "belong to" to "固定短语动词，意为“属于”。",
        "look for" to "固定短语动词，意为“寻找”。",
        "look after" to "固定短语动词，意为“照料、照顾”。",
        "go through" to "固定短语动词，意为“经历、仔细检查”。",
        "bring up" to "固定短语动词，意为“提出、养育”。",
        "give in" to "固定短语动词，意为“屈服、让步”。",
        "hold on" to "固定短语动词，意为“坚持、稍等”。",
        "break down" to "固定短语动词，意为“分解、发生故障、崩溃”。"
    )

    private val SUBJECT_PRONOUNS = setOf("i", "you", "he", "she", "it", "we", "they", "there")
    private val INDEFINITE_PRONOUNS = setOf(
        "something", "anything", "nothing", "everything",
        "someone", "anyone", "no one", "everyone",
        "somebody", "anybody", "nobody", "everybody"
    )
    private val MODAL_AND_AUX = setOf(
        "can", "cannot", "can't", "could", "couldn't",
        "will", "won't", "would", "wouldn't",
        "shall", "should", "shouldn't",
        "may", "might", "must", "mustn't",
        "do", "does", "did", "don't", "doesn't", "didn't",
        "have", "has", "had", "haven't", "hasn't", "hadn't",
        "am", "is", "are", "was", "were", "isn't", "aren't", "wasn't", "weren't"
    )
    private val PREPOSITIONS = setOf(
        "in", "on", "at", "for", "with", "by", "from", "about",
        "into", "onto", "over", "under", "between", "among",
        "through", "without", "during", "against", "across", "beyond", "of"
    )
    private val COMMON_ADJECTIVES = setOf(
        "new", "old", "good", "bad", "great", "important", "different", "better", "best",
        "big", "small", "long", "short", "high", "low", "true", "false", "real", "possible",
        "impossible", "hard", "easy", "simple", "complex", "interesting", "special", "else",
        "right", "wrong", "sure", "clear", "free", "full", "empty", "happy", "sad", "able",
        "ready", "likely", "necessary", "human", "insatiable", "beautiful", "strange", "certain"
    )
    private val DETERMINERS = setOf(
        "the", "a", "an", "this", "that", "these", "those",
        "my", "your", "his", "her", "its", "our", "their",
        "some", "any", "every", "each", "many", "much", "all", "no"
    )
    private val WH_CLAUSE_WORDS = setOf("how", "what", "why", "where", "who", "whom", "whose", "which", "whether")

    /**
     * Deterministic offline syntax breakdown so the "解析" button works immediately even without
     * configuring an AI key.
     */
    internal fun analyzeLocally(
        sentence: String,
        existingTranslation: String
    ): SentenceAnalysisResult {
        val clean = sentence.trim().replace(Regex("\\s+"), " ")
        val items = mutableListOf<SentenceStructureItem>()

        // 1. Check for leading subordinate clause separated by comma
        var mainPart = clean
        val commaIdx = clean.indexOf(',')
        if (commaIdx > 0) {
            val leftPart = clean.substring(0, commaIdx).trim()
            val rightPart = clean.substring(commaIdx + 1).trim()
            val lowerLeft = leftPart.lowercase()
            val matchedTrigger = CLAUSE_TRIGGERS.firstOrNull { trigger ->
                lowerLeft == trigger.prefix || lowerLeft.startsWith("${trigger.prefix} ")
            }
            if (matchedTrigger != null && rightPart.isNotBlank()) {
                items.add(
                    SentenceStructureItem(
                        segment = leftPart,
                        role = matchedTrigger.role,
                        partOfSpeech = "从句",
                        explanation = matchedTrigger.hint
                    )
                )
                mainPart = rightPart
            }
        }

        // 2. Analyze the main clause (or whole sentence) cleanly into grammatical chunks
        analyzeMainClauseLocally(mainPart.trimEnd('.', '!', '?'), items)

        if (items.isEmpty()) {
            items.add(
                SentenceStructureItem(
                    segment = clean,
                    role = "主句",
                    partOfSpeech = "完整句子",
                    explanation = "该句为完整表达；配置 AI 接口后可获取更细粒度的逐词语法与语义深度解析。"
                )
            )
        }

        return SentenceAnalysisResult(
            sentence = clean,
            translation = existingTranslation.trim(),
            structures = items,
            isAiGenerated = false,
            sourceLabel = "本地基础解析（可配置 AI 获取深度解析）"
        )
    }

    private fun analyzeMainClauseLocally(
        clause: String,
        out: MutableList<SentenceStructureItem>
    ) {
        val trimmed = clause.trim()
        if (trimmed.isEmpty()) return

        // Split off embedded wh-clause (e.g. "You cannot overestimate [how insatiable human desire is]")
        val rawTokens = trimmed.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (rawTokens.isEmpty()) return

        var i = 0
        var hasSubject = false
        var hasPredicate = false

        while (i < rawTokens.size) {
            val token = rawTokens[i]
            val cleanLower = token.trim(',', ';', ':', '"', '\'', '(', ')').lowercase()

            // A. Trailing subordinate / wh-clause after predicate
            if (hasPredicate && i >= 2) {
                val restJoined = rawTokens.subList(i, rawTokens.size).joinToString(" ")
                val restLower = restJoined.lowercase()
                val trailingTrigger = CLAUSE_TRIGGERS.firstOrNull { t ->
                    restLower == t.prefix || restLower.startsWith("${t.prefix} ")
                }
                if (trailingTrigger != null && rawTokens.size - i >= 3) {
                    out.add(
                        SentenceStructureItem(
                            segment = restJoined,
                            role = trailingTrigger.role,
                            partOfSpeech = "从句",
                            explanation = trailingTrigger.hint
                        )
                    )
                    break
                }
                if (cleanLower in WH_CLAUSE_WORDS && rawTokens.size - i >= 3) {
                    val roleLabel = if (cleanLower == "who" || cleanLower == "which") "定语/宾语从句" else "宾语从句"
                    out.add(
                        SentenceStructureItem(
                            segment = restJoined,
                            role = roleLabel,
                            partOfSpeech = "从句",
                            explanation = "由 $cleanLower 引导的从句，作前面动词或介词的宾语/补充说明，从句采用陈述语序。"
                        )
                    )
                    break
                }
            }

            // B. Subject detection at start of main clause
            if (!hasSubject) {
                if (cleanLower in SUBJECT_PRONOUNS) {
                    out.add(
                        SentenceStructureItem(
                            segment = token.trimEnd(',', ';'),
                            role = "主语",
                            partOfSpeech = "代词",
                            explanation = "主句主语，表示句子动作的发出者或陈述主体。"
                        )
                    )
                    hasSubject = true
                    i++
                    continue
                }
                // Determiner + noun phrase subject
                if (cleanLower in DETERMINERS) {
                    val start = i
                    i++
                    while (i < rawTokens.size && i - start < 4) {
                        val nextL = rawTokens[i].trim(',', ';').lowercase()
                        if (nextL in MODAL_AND_AUX || nextL in PREPOSITIONS || nextL == "to") break
                        i++
                        if (nextL !in COMMON_ADJECTIVES && nextL !in DETERMINERS) break
                    }
                    out.add(
                        SentenceStructureItem(
                            segment = rawTokens.subList(start, i).joinToString(" "),
                            role = "主语",
                            partOfSpeech = "名词短语",
                            explanation = "作主句主语，点明句子描述的核心对象。"
                        )
                    )
                    hasSubject = true
                    continue
                }
            }

            // C. Phrasal verb detection (check longest match first)
            if (!hasPredicate || i > 0) {
                val matchedPhrasal = PHRASAL_VERBS.firstOrNull { (pv, _) ->
                    val pvWords = pv.split(' ')
                    if (i + pvWords.size > rawTokens.size) {
                        false
                    } else {
                        pvWords.indices.all { offset ->
                            rawTokens[i + offset].trim(',', ';').lowercase() == pvWords[offset]
                        }
                    }
                }
                if (matchedPhrasal != null) {
                    val len = matchedPhrasal.first.split(' ').size
                    out.add(
                        SentenceStructureItem(
                            segment = rawTokens.subList(i, i + len).joinToString(" "),
                            role = "谓语",
                            partOfSpeech = "动词短语",
                            explanation = matchedPhrasal.second
                        )
                    )
                    hasPredicate = true
                    i += len
                    continue
                }
            }

            // D. Modal / auxiliary + main verb predicate
            if (hasSubject && !hasPredicate) {
                if (cleanLower in MODAL_AND_AUX) {
                    val start = i
                    i++
                    if (i < rawTokens.size && rawTokens[i].lowercase() == "not") i++
                    if (i < rawTokens.size) {
                        val nextL = rawTokens[i].lowercase()
                        if (nextL !in DETERMINERS && nextL !in INDEFINITE_PRONOUNS && nextL !in PREPOSITIONS) {
                            i++
                        }
                    }
                    val seg = rawTokens.subList(start, i).joinToString(" ")
                    val isNegative = seg.lowercase().contains("not") || seg.contains("n't") || seg.lowercase().contains("cannot")
                    out.add(
                        SentenceStructureItem(
                            segment = seg,
                            role = "谓语",
                            partOfSpeech = if (isNegative) "否定谓语动词" else "动词短语",
                            explanation = if (isNegative) {
                                "情态/助动词加否定形式构成主句谓语，表达否定或强调语气。"
                            } else {
                                "构成主句谓语部分，体现句子的时态、语态或情态含义。"
                            }
                        )
                    )
                    hasPredicate = true
                    continue
                } else {
                    out.add(
                        SentenceStructureItem(
                            segment = token.trimEnd(',', ';'),
                            role = "谓语",
                            partOfSpeech = "动词",
                            explanation = "主句核心谓语动词，表达主语发出的动作或状态。"
                        )
                    )
                    hasPredicate = true
                    i++
                    continue
                }
            }

            // E. Infinitive phrase: to + verb
            if (cleanLower == "to" && i + 1 < rawTokens.size) {
                val nextWord = rawTokens[i + 1].trim(',', ';')
                val seg = "$token $nextWord"
                val prevIsIndefinite = out.lastOrNull()?.partOfSpeech?.contains("代词") == true ||
                    out.lastOrNull()?.partOfSpeech?.contains("形容词") == true
                out.add(
                    SentenceStructureItem(
                        segment = seg,
                        role = if (prevIsIndefinite) "定语" else "状语/宾语",
                        partOfSpeech = "不定式短语",
                        explanation = if (prevIsIndefinite) {
                            "动词不定式作后置定语，修饰前面的名词或不定代词，补充说明动作目的或内容。"
                        } else {
                            "动词不定式短语，在句中表目的、结果或作动词宾语/补语。"
                        }
                    )
                )
                i += 2
                continue
            }

            // F. Indefinite pronoun + post-modifying adjective (e.g., "something" + "new")
            if (cleanLower in INDEFINITE_PRONOUNS) {
                out.add(
                    SentenceStructureItem(
                        segment = token.trimEnd(',', ';'),
                        role = "宾语",
                        partOfSpeech = "代词",
                        explanation = "不定代词作动词宾语；英语中形容词修饰不定代词时需放在其后面（后置定语）。"
                    )
                )
                i++
                if (i < rawTokens.size) {
                    val adjCandidate = rawTokens[i].trim(',', ';')
                    if (adjCandidate.lowercase() in COMMON_ADJECTIVES) {
                        out.add(
                            SentenceStructureItem(
                                segment = adjCandidate,
                                role = "定语",
                                partOfSpeech = "形容词",
                                explanation = "后置修饰前面的不定代词 ${token.trimEnd(',', ';')}，限定其特征或属性。"
                            )
                        )
                        i++
                    }
                }
                continue
            }

            // G. Prepositional phrase
            if (cleanLower in PREPOSITIONS && i + 1 < rawTokens.size) {
                val start = i
                i++
                while (i < rawTokens.size && i - start < 4) {
                    val nextL = rawTokens[i].trim(',', ';').lowercase()
                    if (nextL in PREPOSITIONS || nextL == "to" || nextL in WH_CLAUSE_WORDS) break
                    i++
                    if (nextL !in DETERMINERS && nextL !in COMMON_ADJECTIVES) break
                }
                out.add(
                    SentenceStructureItem(
                        segment = rawTokens.subList(start, i).joinToString(" "),
                        role = "状语/定语",
                        partOfSpeech = "介词短语",
                        explanation = "介词短语补充说明时间、地点、方式、范围或修饰前面的名词。"
                    )
                )
                continue
            }

            // H. Remaining object / noun phrase chunk
            val start = i
            i++
            while (i < rawTokens.size && i - start < 4) {
                val nextL = rawTokens[i].trim(',', ';').lowercase()
                if (nextL in PREPOSITIONS || nextL == "to" || nextL in WH_CLAUSE_WORDS) break
                i++
            }
            val chunk = rawTokens.subList(start, i).joinToString(" ")
            val isAdverb = chunk.lowercase().endsWith("ly") && !chunk.contains(' ')
            out.add(
                SentenceStructureItem(
                    segment = chunk,
                    role = when {
                        !hasSubject -> "主语"
                        isAdverb -> "状语"
                        else -> "宾语/表语"
                    },
                    partOfSpeech = when {
                        isAdverb -> "副词"
                        chunk.contains(' ') -> "名词短语"
                        else -> "名词/词块"
                    },
                    explanation = when {
                        !hasSubject -> "作主句主语成分。"
                        isAdverb -> "副词作状语，修饰动词或整个句子。"
                        else -> "承接谓语作宾语或表语，补充完整句意。"
                    }
                )
            )
            if (!hasSubject) hasSubject = true
        }
    }
}
