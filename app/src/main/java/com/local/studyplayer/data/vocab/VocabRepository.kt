package com.local.studyplayer.data.vocab

import android.content.Context
import com.local.studyplayer.data.model.VocabExample
import com.local.studyplayer.data.model.VocabPosItem
import com.local.studyplayer.data.model.VocabWord
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.util.UUID

data class VocabStoreSnapshot(
    val words: List<VocabWord> = emptyList(),
    val reviewedDateIso: String = "",
    val todayReviewedCount: Int = 0
)

/**
 * Pure JSON serializer/deserializer for [VocabWord] list and daily review stats.
 */
object VocabJsonCodec {

    fun encode(snapshot: VocabStoreSnapshot): String {
        val root = JSONObject().apply {
            put("version", 1)
            put("reviewedDateIso", snapshot.reviewedDateIso)
            put("todayReviewedCount", snapshot.todayReviewedCount)
            val wordsArray = JSONArray()
            snapshot.words.forEach { w ->
                wordsArray.put(encodeWord(w))
            }
            put("words", wordsArray)
        }
        return root.toString()
    }

    fun decode(rawJson: String): VocabStoreSnapshot {
        if (rawJson.isBlank()) return VocabStoreSnapshot()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return VocabStoreSnapshot()
        val reviewedDateIso = root.optString("reviewedDateIso", "")
        val todayReviewedCount = root.optInt("todayReviewedCount", 0).coerceAtLeast(0)
        val arr = root.optJSONArray("words") ?: JSONArray()
        val words = ArrayList<VocabWord>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            decodeWord(obj)?.let { words.add(it) }
        }
        return VocabStoreSnapshot(
            words = words,
            reviewedDateIso = reviewedDateIso,
            todayReviewedCount = todayReviewedCount
        )
    }

    private fun encodeWord(w: VocabWord): JSONObject {
        return JSONObject().apply {
            put("id", w.id)
            put("word", w.word)
            put("meaning", w.meaning)
            put("ukPhonetic", w.ukPhonetic)
            put("usPhonetic", w.usPhonetic)
            put("ukAudioUrl", w.ukAudioUrl)
            put("usAudioUrl", w.usAudioUrl)
            put("contextPrimary", w.contextPrimary)
            put("contextSecondary", w.contextSecondary)
            put("sourceVideoTitle", w.sourceVideoTitle)
            put("sourceTimestampMs", w.sourceTimestampMs)
            put("note", w.note)
            put("stage", w.stage)
            put("createdAtMs", w.createdAtMs)
            put("lastReviewedAtMs", w.lastReviewedAtMs)
            put("nextReviewAtMs", w.nextReviewAtMs)
            put("reviewCount", w.reviewCount)
            put("lapseCount", w.lapseCount)
            put("consecutiveCorrect", w.consecutiveCorrect)

            val posArray = JSONArray()
            w.partsOfSpeech.forEach { item ->
                posArray.put(JSONObject().apply {
                    put("pos", item.pos)
                    put("meaning", item.meaning)
                })
            }
            put("partsOfSpeech", posArray)

            val exArray = JSONArray()
            w.examples.forEach { ex ->
                exArray.put(JSONObject().apply {
                    put("original", ex.original)
                    put("translation", ex.translation)
                })
            }
            put("examples", exArray)
        }
    }

    private fun decodeWord(obj: JSONObject): VocabWord? {
        val word = obj.optString("word", "").trim()
        if (word.isEmpty()) return null
        val id = obj.optString("id", "").ifBlank { UUID.randomUUID().toString() }
        val createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis())

        val posList = mutableListOf<VocabPosItem>()
        val posArr = obj.optJSONArray("partsOfSpeech")
        if (posArr != null) {
            for (i in 0 until posArr.length()) {
                val p = posArr.optJSONObject(i) ?: continue
                val pos = p.optString("pos", "")
                val meaning = p.optString("meaning", "")
                if (pos.isNotBlank() || meaning.isNotBlank()) {
                    posList.add(VocabPosItem(pos, meaning))
                }
            }
        }

        val examples = mutableListOf<VocabExample>()
        val exArr = obj.optJSONArray("examples")
        if (exArr != null) {
            for (i in 0 until exArr.length()) {
                val e = exArr.optJSONObject(i) ?: continue
                val orig = e.optString("original", "")
                val trans = e.optString("translation", "")
                if (orig.isNotBlank()) {
                    examples.add(VocabExample(orig, trans))
                }
            }
        }

        return VocabWord(
            id = id,
            word = word,
            meaning = obj.optString("meaning", ""),
            ukPhonetic = obj.optString("ukPhonetic", ""),
            usPhonetic = obj.optString("usPhonetic", ""),
            ukAudioUrl = obj.optString("ukAudioUrl", ""),
            usAudioUrl = obj.optString("usAudioUrl", ""),
            partsOfSpeech = posList,
            examples = examples,
            contextPrimary = obj.optString("contextPrimary", ""),
            contextSecondary = obj.optString("contextSecondary", ""),
            sourceVideoTitle = obj.optString("sourceVideoTitle", ""),
            sourceTimestampMs = obj.optLong("sourceTimestampMs", -1L),
            note = obj.optString("note", ""),
            stage = obj.optInt("stage", 0).coerceIn(0, EbbinghausScheduler.MAX_STAGE),
            createdAtMs = createdAtMs,
            lastReviewedAtMs = obj.optLong("lastReviewedAtMs", 0L),
            nextReviewAtMs = obj.optLong("nextReviewAtMs", createdAtMs),
            reviewCount = obj.optInt("reviewCount", 0).coerceAtLeast(0),
            lapseCount = obj.optInt("lapseCount", 0).coerceAtLeast(0),
            consecutiveCorrect = obj.optInt("consecutiveCorrect", 0).coerceAtLeast(0)
        )
    }
}

data class AddVocabResult(
    val word: VocabWord,
    val isNew: Boolean
)

/**
 * Local persistent vocabulary repository backed by atomic JSON file storage under app filesDir.
 * Shared across PlayerScreen, LibraryScreen, and Vocab/Ebbinghaus Review screens.
 */
class VocabRepository(context: Context) {

    private val storeFile = File(context.applicationContext.filesDir, "vocab_book.json")
    private val lock = Any()

    private val _words = MutableStateFlow<List<VocabWord>>(emptyList())
    val words: StateFlow<List<VocabWord>> = _words.asStateFlow()

    private val _todayReviewedCount = MutableStateFlow(0)
    val todayReviewedCount: StateFlow<Int> = _todayReviewedCount.asStateFlow()

    private var reviewedDateIso: String = currentDateIso()

    init {
        loadFromDisk()
    }

    fun containsWord(rawWord: String): Boolean {
        val key = VocabWord.normalizeVocabKey(rawWord)
        if (key.isEmpty()) return false
        return _words.value.any { it.normalizedKey == key }
    }

    fun findByWord(rawWord: String): VocabWord? {
        val key = VocabWord.normalizeVocabKey(rawWord)
        if (key.isEmpty()) return null
        return _words.value.firstOrNull { it.normalizedKey == key }
    }

    fun addOrMergeWord(
        word: String,
        meaning: String = "",
        ukPhonetic: String = "",
        usPhonetic: String = "",
        ukAudioUrl: String = "",
        usAudioUrl: String = "",
        partsOfSpeech: List<VocabPosItem> = emptyList(),
        examples: List<VocabExample> = emptyList(),
        contextPrimary: String = "",
        contextSecondary: String = "",
        sourceVideoTitle: String = "",
        sourceTimestampMs: Long = -1L,
        note: String = "",
        nowMs: Long = System.currentTimeMillis()
    ): AddVocabResult? {
        val cleanWord = word.trim().replace(Regex("\\s+"), " ")
        if (cleanWord.isEmpty()) return null
        val key = VocabWord.normalizeVocabKey(cleanWord)

        synchronized(lock) {
            val current = _words.value.toMutableList()
            val existingIdx = current.indexOfFirst { it.normalizedKey == key }
            if (existingIdx >= 0) {
                val existing = current[existingIdx]
                val merged = existing.copy(
                    meaning = meaning.trim().ifBlank { existing.meaning },
                    ukPhonetic = ukPhonetic.trim().ifBlank { existing.ukPhonetic },
                    usPhonetic = usPhonetic.trim().ifBlank { existing.usPhonetic },
                    ukAudioUrl = ukAudioUrl.trim().ifBlank { existing.ukAudioUrl },
                    usAudioUrl = usAudioUrl.trim().ifBlank { existing.usAudioUrl },
                    partsOfSpeech = partsOfSpeech.ifEmpty { existing.partsOfSpeech },
                    examples = examples.ifEmpty { existing.examples },
                    contextPrimary = contextPrimary.trim().ifBlank { existing.contextPrimary },
                    contextSecondary = contextSecondary.trim().ifBlank { existing.contextSecondary },
                    sourceVideoTitle = sourceVideoTitle.trim().ifBlank { existing.sourceVideoTitle },
                    sourceTimestampMs = if (sourceTimestampMs >= 0L) sourceTimestampMs else existing.sourceTimestampMs,
                    note = note.trim().ifBlank { existing.note }
                )
                current[existingIdx] = merged
                commitLocked(current)
                return AddVocabResult(merged, isNew = false)
            }

            val created = VocabWord(
                id = UUID.randomUUID().toString(),
                word = cleanWord,
                meaning = meaning.trim(),
                ukPhonetic = ukPhonetic.trim(),
                usPhonetic = usPhonetic.trim(),
                ukAudioUrl = ukAudioUrl.trim(),
                usAudioUrl = usAudioUrl.trim(),
                partsOfSpeech = partsOfSpeech,
                examples = examples,
                contextPrimary = contextPrimary.trim(),
                contextSecondary = contextSecondary.trim(),
                sourceVideoTitle = sourceVideoTitle.trim(),
                sourceTimestampMs = sourceTimestampMs,
                note = note.trim(),
                stage = 0,
                createdAtMs = nowMs,
                lastReviewedAtMs = 0L,
                nextReviewAtMs = nowMs
            )
            current.add(0, created)
            commitLocked(current)
            return AddVocabResult(created, isNew = true)
        }
    }

    /**
     * Fills only empty/blank dictionary metadata fields after async background lookup,
     * preserving any user-edited content and SRS progress.
     */
    fun enrichEmptyFields(
        wordId: String,
        meaning: String = "",
        ukPhonetic: String = "",
        usPhonetic: String = "",
        ukAudioUrl: String = "",
        usAudioUrl: String = "",
        partsOfSpeech: List<VocabPosItem> = emptyList(),
        examples: List<VocabExample> = emptyList()
    ) {
        synchronized(lock) {
            val current = _words.value.toMutableList()
            val idx = current.indexOfFirst { it.id == wordId }
            if (idx < 0) return
            val w = current[idx]
            val updated = w.copy(
                meaning = w.meaning.ifBlank { meaning.trim() },
                ukPhonetic = w.ukPhonetic.ifBlank { ukPhonetic.trim() },
                usPhonetic = w.usPhonetic.ifBlank { usPhonetic.trim() },
                ukAudioUrl = w.ukAudioUrl.ifBlank { ukAudioUrl.trim() },
                usAudioUrl = w.usAudioUrl.ifBlank { usAudioUrl.trim() },
                partsOfSpeech = w.partsOfSpeech.ifEmpty { partsOfSpeech },
                examples = w.examples.ifEmpty { examples }
            )
            if (updated != w) {
                current[idx] = updated
                commitLocked(current)
            }
        }
    }

    fun updateWord(updated: VocabWord) {
        synchronized(lock) {
            val current = _words.value.toMutableList()
            val idx = current.indexOfFirst { it.id == updated.id }
            if (idx >= 0) {
                current[idx] = updated
                commitLocked(current)
            }
        }
    }

    fun deleteWord(wordId: String) {
        synchronized(lock) {
            val current = _words.value.filterNot { it.id == wordId }
            if (current.size != _words.value.size) {
                commitLocked(current)
            }
        }
    }

    fun recordReview(
        wordId: String,
        rating: ReviewRating,
        nowMs: Long = System.currentTimeMillis()
    ): VocabWord? {
        synchronized(lock) {
            val current = _words.value.toMutableList()
            val idx = current.indexOfFirst { it.id == wordId }
            if (idx < 0) return null
            val next = EbbinghausScheduler.scheduleNext(current[idx], rating, nowMs)
            current[idx] = next
            val today = currentDateIso()
            val newTodayCount = if (reviewedDateIso == today) _todayReviewedCount.value + 1 else 1
            reviewedDateIso = today
            _todayReviewedCount.value = newTodayCount
            commitLocked(current)
            return next
        }
    }

    fun resetWordCurve(wordId: String, nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            val current = _words.value.toMutableList()
            val idx = current.indexOfFirst { it.id == wordId }
            if (idx < 0) return
            current[idx] = EbbinghausScheduler.resetProgress(current[idx], nowMs)
            commitLocked(current)
        }
    }

    fun refreshDailyCounter() {
        synchronized(lock) {
            val today = currentDateIso()
            if (reviewedDateIso != today) {
                reviewedDateIso = today
                _todayReviewedCount.value = 0
                persistLocked(_words.value)
            }
        }
    }

    private fun loadFromDisk() {
        synchronized(lock) {
            if (!storeFile.exists()) return
            val text = runCatching { storeFile.readText(Charsets.UTF_8) }.getOrNull().orEmpty()
            val snapshot = VocabJsonCodec.decode(text)
            val today = currentDateIso()
            reviewedDateIso = today
            _todayReviewedCount.value = if (snapshot.reviewedDateIso == today) snapshot.todayReviewedCount else 0
            _words.value = snapshot.words
        }
    }

    private fun commitLocked(updatedWords: List<VocabWord>) {
        _words.value = updatedWords
        persistLocked(updatedWords)
    }

    private fun persistLocked(wordsToSave: List<VocabWord>) {
        runCatching {
            val snapshot = VocabStoreSnapshot(
                words = wordsToSave,
                reviewedDateIso = reviewedDateIso,
                todayReviewedCount = _todayReviewedCount.value
            )
            val encoded = VocabJsonCodec.encode(snapshot)
            val tmpFile = File(storeFile.parentFile, "${storeFile.name}.tmp")
            tmpFile.writeText(encoded, Charsets.UTF_8)
            if (!tmpFile.renameTo(storeFile)) {
                storeFile.writeText(encoded, Charsets.UTF_8)
                tmpFile.delete()
            }
        }
    }

    private fun currentDateIso(): String {
        return runCatching { LocalDate.now().toString() }.getOrDefault("")
    }
}
