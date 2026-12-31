package com.local.studyplayer.ui.vocab

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.local.studyplayer.StudyPlayerApp
import com.local.studyplayer.data.model.VocabExample
import com.local.studyplayer.data.model.VocabPosItem
import com.local.studyplayer.data.model.VocabWord
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.vocab.EbbinghausScheduler
import com.local.studyplayer.data.vocab.ReviewRating
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class VocabFilter(val label: String) {
    ALL("全部"),
    DUE("待复习"),
    LEARNING("学习中"),
    MASTERED("已掌握")
}

data class ReviewSessionState(
    val isActive: Boolean = false,
    val isStudyAhead: Boolean = false,
    val queue: List<VocabWord> = emptyList(),
    val isAnswerRevealed: Boolean = false,
    val showContextHint: Boolean = false,
    val autoPronounce: Boolean = true,
    val initialTotalCount: Int = 0,
    val completedCount: Int = 0,
    val rememberedCount: Int = 0,
    val forgotCount: Int = 0,
    val newlyMasteredCount: Int = 0,
    val isFinished: Boolean = false
) {
    val currentCard: VocabWord?
        get() = queue.firstOrNull()
}

data class VocabUiState(
    val words: List<VocabWord> = emptyList(),
    val todayReviewedCount: Int = 0,
    val nowMs: Long = System.currentTimeMillis(),
    val filter: VocabFilter = VocabFilter.ALL,
    val searchQuery: String = "",
    val reviewSession: ReviewSessionState = ReviewSessionState(),
    val isLookingUpWord: Boolean = false,
    val statusMessage: String? = null
) {
    val dueWords: List<VocabWord>
        get() = EbbinghausScheduler.buildDueQueue(words, nowMs)

    val dueCount: Int
        get() = words.count { EbbinghausScheduler.isDue(it, nowMs) }

    val masteredCount: Int
        get() = words.count { EbbinghausScheduler.isMastered(it) }

    val learningCount: Int
        get() = words.count { !EbbinghausScheduler.isMastered(it) }

    val nextUpcomingReviewMs: Long?
        get() = words
            .filter { !EbbinghausScheduler.isDue(it, nowMs) }
            .minOfOrNull { it.nextReviewAtMs }

    val stageDistribution: IntArray
        get() {
            val counts = IntArray(EbbinghausScheduler.MAX_STAGE + 1)
            words.forEach { w ->
                val idx = w.stage.coerceIn(0, EbbinghausScheduler.MAX_STAGE)
                counts[idx]++
            }
            return counts
        }

    val filteredWords: List<VocabWord>
        get() {
            val byFilter = when (filter) {
                VocabFilter.ALL -> words
                VocabFilter.DUE -> words.filter { EbbinghausScheduler.isDue(it, nowMs) }
                VocabFilter.LEARNING -> words.filter { !EbbinghausScheduler.isMastered(it) }
                VocabFilter.MASTERED -> words.filter { EbbinghausScheduler.isMastered(it) }
            }
            val q = searchQuery.trim()
            val matched = if (q.isEmpty()) {
                byFilter
            } else {
                byFilter.filter { w ->
                    w.word.contains(q, ignoreCase = true) ||
                        w.meaning.contains(q, ignoreCase = true) ||
                        w.contextPrimary.contains(q, ignoreCase = true) ||
                        w.note.contains(q, ignoreCase = true)
                }
            }
            return if (filter == VocabFilter.DUE) {
                EbbinghausScheduler.buildDueQueue(matched, nowMs)
            } else {
                matched
            }
        }
}

class VocabViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudyPlayerApp
    private val vocabRepository = app.vocabRepository
    private val prefs = app.preferencesStore

    private val _uiState = MutableStateFlow(VocabUiState())
    val uiState: StateFlow<VocabUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                vocabRepository.words,
                vocabRepository.todayReviewedCount
            ) { words, todayCount ->
                words to todayCount
            }.collect { (words, todayCount) ->
                _uiState.update {
                    it.copy(
                        words = words,
                        todayReviewedCount = todayCount,
                        nowMs = System.currentTimeMillis()
                    )
                }
            }
        }

        // Refresh countdowns & due counts gently every 30 seconds while app is active
        viewModelScope.launch {
            while (isActive) {
                delay(30_000L)
                vocabRepository.refreshDailyCounter()
                _uiState.update { it.copy(nowMs = System.currentTimeMillis()) }
            }
        }
    }

    fun refreshClock() {
        vocabRepository.refreshDailyCounter()
        _uiState.update { it.copy(nowMs = System.currentTimeMillis()) }
    }

    fun setFilter(filter: VocabFilter) {
        _uiState.update { it.copy(filter = filter, nowMs = System.currentTimeMillis()) }
    }

    fun setSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun addManualWord(
        word: String,
        meaning: String,
        phonetic: String,
        contextPrimary: String,
        note: String
    ) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        val added = vocabRepository.addOrMergeWord(
            word = clean,
            meaning = meaning.trim(),
            usPhonetic = phonetic.trim(),
            contextPrimary = contextPrimary.trim(),
            note = note.trim()
        ) ?: return

        showBriefStatus(if (added.isNew) "已加入生词本：${added.word.word}" else "已更新生词：${added.word.word}")

        if (added.word.meaning.isBlank() || (added.word.ukPhonetic.isBlank() && added.word.usPhonetic.isBlank())) {
            val config = prefs.getAiApiConfig()
            viewModelScope.launch {
                val enriched = BaiduTranslateClient.lookupWordEnrichment(clean, config) ?: return@launch
                val dict = enriched.dictionary
                vocabRepository.enrichEmptyFields(
                    wordId = added.word.id,
                    meaning = enriched.meaning,
                    ukPhonetic = dict?.ukPhonetic.orEmpty(),
                    usPhonetic = dict?.usPhonetic.orEmpty(),
                    ukAudioUrl = dict?.ukAudioUrl.orEmpty(),
                    usAudioUrl = dict?.usAudioUrl.orEmpty(),
                    partsOfSpeech = dict?.partsOfSpeech?.map { VocabPosItem(it.pos, it.meaning) }.orEmpty(),
                    examples = dict?.examples?.map { VocabExample(it.original, it.translation) }.orEmpty()
                )
            }
        }
    }

    fun updateWord(
        existing: VocabWord,
        word: String,
        meaning: String,
        phonetic: String,
        contextPrimary: String,
        note: String
    ) {
        val clean = word.trim()
        if (clean.isEmpty()) return
        vocabRepository.updateWord(
            existing.copy(
                word = clean,
                meaning = meaning.trim(),
                usPhonetic = phonetic.trim(),
                contextPrimary = contextPrimary.trim(),
                note = note.trim()
            )
        )
        showBriefStatus("已保存修改：$clean")
    }

    fun lookupDraftWord(
        query: String,
        onResult: (meaning: String, phonetic: String) -> Unit
    ) {
        val clean = query.trim()
        if (clean.isEmpty()) return
        val config = prefs.getAiApiConfig()
        _uiState.update { it.copy(isLookingUpWord = true) }
        viewModelScope.launch {
            val enriched = BaiduTranslateClient.lookupWordEnrichment(clean, config)
            _uiState.update { it.copy(isLookingUpWord = false) }
            if (enriched != null) {
                val phonetic = enriched.dictionary?.usPhonetic?.ifBlank {
                    enriched.dictionary.ukPhonetic
                }.orEmpty()
                onResult(enriched.meaning, phonetic)
            } else {
                showBriefStatus("未查到释义，可手动输入")
            }
        }
    }

    fun deleteWord(wordId: String) {
        vocabRepository.deleteWord(wordId)
        showBriefStatus("已删除生词")
    }

    fun resetWordCurve(wordId: String) {
        vocabRepository.resetWordCurve(wordId)
        showBriefStatus("已重置艾宾浩斯曲线，待重新学习")
    }

    // --- Ebbinghaus Forgetting Curve Review Session ---

    fun startDueReviewSession(): Boolean {
        val now = System.currentTimeMillis()
        val due = EbbinghausScheduler.buildDueQueue(vocabRepository.words.value, now)
        if (due.isEmpty()) {
            showBriefStatus("当前没有到期生词，可点击「提前巩固」进行强化")
            return false
        }
        _uiState.update { state ->
            state.copy(
                nowMs = now,
                reviewSession = ReviewSessionState(
                    isActive = true,
                    isStudyAhead = false,
                    queue = due,
                    isAnswerRevealed = false,
                    showContextHint = false,
                    autoPronounce = state.reviewSession.autoPronounce,
                    initialTotalCount = due.size,
                    completedCount = 0,
                    rememberedCount = 0,
                    forgotCount = 0,
                    newlyMasteredCount = 0,
                    isFinished = false
                )
            )
        }
        return true
    }

    fun startStudyAheadSession(): Boolean {
        val now = System.currentTimeMillis()
        val ordered = EbbinghausScheduler.buildStudyAheadQueue(vocabRepository.words.value, now).take(20)
        if (ordered.isEmpty()) {
            showBriefStatus("生词本还是空的，先在视频字幕中长按加入生词吧")
            return false
        }
        _uiState.update { state ->
            state.copy(
                nowMs = now,
                reviewSession = ReviewSessionState(
                    isActive = true,
                    isStudyAhead = true,
                    queue = ordered,
                    isAnswerRevealed = false,
                    showContextHint = false,
                    autoPronounce = state.reviewSession.autoPronounce,
                    initialTotalCount = ordered.size,
                    completedCount = 0,
                    rememberedCount = 0,
                    forgotCount = 0,
                    newlyMasteredCount = 0,
                    isFinished = false
                )
            )
        }
        return true
    }

    fun revealAnswer() {
        _uiState.update { state ->
            state.copy(
                reviewSession = state.reviewSession.copy(isAnswerRevealed = true)
            )
        }
    }

    fun toggleContextHint() {
        _uiState.update { state ->
            state.copy(
                reviewSession = state.reviewSession.copy(
                    showContextHint = !state.reviewSession.showContextHint
                )
            )
        }
    }

    fun toggleAutoPronounce() {
        _uiState.update { state ->
            state.copy(
                reviewSession = state.reviewSession.copy(
                    autoPronounce = !state.reviewSession.autoPronounce
                )
            )
        }
    }

    fun submitReviewRating(rating: ReviewRating) {
        val session = _uiState.value.reviewSession
        val current = session.currentCard ?: return
        val wasMastered = EbbinghausScheduler.isMastered(current)
        val now = System.currentTimeMillis()

        val updated = vocabRepository.recordReview(current.id, rating, now) ?: current
        val remaining = session.queue.drop(1).toMutableList()

        // Active recall: when the learner forgets a word, re-insert it shortly later in the same session
        val nextCompleted: Int
        val nextRemembered: Int
        val nextForgot: Int
        val nextNewlyMastered: Int

        if (rating == ReviewRating.FORGOT) {
            val insertIndex = minOf(2, remaining.size)
            remaining.add(insertIndex, updated)
            nextCompleted = session.completedCount
            nextRemembered = session.rememberedCount
            nextForgot = session.forgotCount + 1
            nextNewlyMastered = session.newlyMasteredCount
        } else {
            nextCompleted = session.completedCount + 1
            nextRemembered = session.rememberedCount + if (rating == ReviewRating.GOOD) 1 else 0
            nextForgot = session.forgotCount
            nextNewlyMastered = session.newlyMasteredCount +
                if (!wasMastered && EbbinghausScheduler.isMastered(updated)) 1 else 0
        }

        val finished = remaining.isEmpty()
        _uiState.update { state ->
            state.copy(
                nowMs = now,
                reviewSession = session.copy(
                    queue = remaining,
                    isAnswerRevealed = false,
                    showContextHint = false,
                    completedCount = nextCompleted,
                    rememberedCount = nextRemembered,
                    forgotCount = nextForgot,
                    newlyMasteredCount = nextNewlyMastered,
                    isFinished = finished
                )
            )
        }
    }

    fun exitReviewSession() {
        _uiState.update { state ->
            state.copy(
                nowMs = System.currentTimeMillis(),
                reviewSession = ReviewSessionState(autoPronounce = state.reviewSession.autoPronounce)
            )
        }
    }

    private fun showBriefStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
        viewModelScope.launch {
            delay(2_400L)
            _uiState.update { current ->
                if (current.statusMessage == message) current.copy(statusMessage = null) else current
            }
        }
    }
}
