package com.local.studyplayer.data.subtitle

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Local disk + memory LRU cache for sentence grammar analysis results so previously analyzed
 * subtitles open instantaneously without repeated API requests.
 */
class SentenceAnalysisCache(context: Context) {

    private val cacheFile = File(context.applicationContext.filesDir, "sentence_analysis_cache.json")
    private val lock = Any()
    private val memory = LinkedHashMap<String, SentenceAnalysisResult>(64, 0.75f, true)

    init {
        loadFromDisk()
    }

    fun get(sentence: String): SentenceAnalysisResult? {
        val key = normalizeKey(sentence)
        if (key.isEmpty()) return null
        synchronized(lock) {
            return memory[key]
        }
    }

    fun put(result: SentenceAnalysisResult) {
        val key = normalizeKey(result.sentence)
        if (key.isEmpty()) return
        synchronized(lock) {
            memory[key] = result
            while (memory.size > MAX_ENTRIES) {
                val eldestKey = memory.keys.firstOrNull() ?: break
                memory.remove(eldestKey)
            }
            persistLocked()
        }
    }

    private fun normalizeKey(sentence: String): String {
        return sentence.trim().replace(Regex("\\s+"), " ").lowercase()
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!cacheFile.exists()) return
            val raw = runCatching { cacheFile.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            if (raw.isBlank()) return
            runCatching {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val sentence = obj.optString("sentence", "").trim()
                    if (sentence.isEmpty()) continue
                    val structArr = obj.optJSONArray("structures") ?: continue
                    val structs = mutableListOf<SentenceStructureItem>()
                    for (j in 0 until structArr.length()) {
                        val s = structArr.optJSONObject(j) ?: continue
                        val seg = s.optString("segment", "").trim()
                        if (seg.isNotEmpty()) {
                            structs.add(
                                SentenceStructureItem(
                                    segment = seg,
                                    role = s.optString("role", ""),
                                    partOfSpeech = s.optString("partOfSpeech", ""),
                                    explanation = s.optString("explanation", "")
                                )
                            )
                        }
                    }
                    if (structs.isNotEmpty()) {
                        val item = SentenceAnalysisResult(
                            sentence = sentence,
                            translation = obj.optString("translation", ""),
                            structures = structs,
                            isAiGenerated = obj.optBoolean("isAiGenerated", false),
                            sourceLabel = obj.optString("sourceLabel", "")
                        )
                        memory[normalizeKey(sentence)] = item
                    }
                }
            }
        }
    }

    private fun persistLocked() {
        runCatching {
            val arr = JSONArray()
            memory.values.forEach { res ->
                val obj = JSONObject().apply {
                    put("sentence", res.sentence)
                    put("translation", res.translation)
                    put("isAiGenerated", res.isAiGenerated)
                    put("sourceLabel", res.sourceLabel)
                    val sArr = JSONArray()
                    res.structures.forEach { st ->
                        sArr.put(JSONObject().apply {
                            put("segment", st.segment)
                            put("role", st.role)
                            put("partOfSpeech", st.partOfSpeech)
                            put("explanation", st.explanation)
                        })
                    }
                    put("structures", sArr)
                }
                arr.put(obj)
            }
            val tmp = File(cacheFile.parentFile, "${cacheFile.name}.tmp")
            tmp.writeText(arr.toString(), Charsets.UTF_8)
            if (!tmp.renameTo(cacheFile)) {
                cacheFile.writeText(arr.toString(), Charsets.UTF_8)
                tmp.delete()
            }
        }
    }

    companion object {
        private const val MAX_ENTRIES = 200
    }
}
