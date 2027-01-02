package com.local.studyplayer.ui.player

import android.app.Application
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.local.studyplayer.StudyPlayerApp
import com.local.studyplayer.data.media.ShadowingRecorder
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.EmbeddedSubtitleTrack
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.data.model.VideoItem
import com.local.studyplayer.data.model.VocabExample
import com.local.studyplayer.data.model.VocabPosItem
import com.local.studyplayer.data.model.VocabWord
import com.local.studyplayer.data.model.WordTiming
import com.local.studyplayer.data.storage.SubtitleCueEdit
import com.local.studyplayer.data.storage.SubtitleFileMutation
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.subtitle.SentenceAnalysisCache
import com.local.studyplayer.data.subtitle.SentenceAnalysisClient
import com.local.studyplayer.data.subtitle.SentenceAnalysisResult
import com.local.studyplayer.data.subtitle.SubtitleParser
import com.local.studyplayer.data.subtitle.WordTimingEngine
import com.local.studyplayer.data.vocab.EbbinghausScheduler
import com.local.studyplayer.service.BackgroundPlaybackBridge
import com.local.studyplayer.service.BackgroundPlaybackService
import com.local.studyplayer.ui.common.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class ActiveStudyPanel {
    NONE,
    SENTENCE_STUDY,
    SHADOWING
}

data class PlayerUiState(
    val video: VideoItem? = null,
    val playlist: List<VideoItem> = emptyList(),
    val currentIndexInPlaylist: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 0L,
    val screenBrightness: Float = -1.0f,
    val backgroundPlaybackEnabled: Boolean = true,
    val isFavorite: Boolean = false,

    // Subtitles
    val externalCues: List<SubtitleCue> = emptyList(),
    val subtitleSourceLabel: String = "",
    val activeCueIndex: Int = -1,
    val lastValidCueIndex: Int = -1,
    val activeWordIndex: Int = -1,
    val wordFollowEnabled: Boolean = true,
    val playerDarkTheme: Boolean = false,
    val liveEmbeddedPrimary: String = "",
    val liveEmbeddedSecondary: String = "",
    val embeddedTracks: List<EmbeddedSubtitleTrack> = emptyList(),
    val subtitleDisplayMode: SubtitleDisplayMode = SubtitleDisplayMode.BILINGUAL,
    val fullscreenSubtitlePosition: Float = 0.72f,
    val fullscreenSubtitleBgAlpha: Float = 0.55f,
    val fullscreenWordHighlightColor: Long = 0xFF2FE06FL,
    val subtitleSelectionBgColor: Long = 0xFF38BDF8L,
    val subtitleOffsetMs: Long = 0L,
    val bookmarkedCueIndices: Set<Int> = emptySet(),

    // Baidu Translate credentials & panel state (triggered from subtitle text selection)
    val aiApiConfig: AiApiConfig = AiApiConfig(),
    val manualTranslateInput: String = "",
    val manualTranslateDirection: BaiduTranslateClient.TranslationDirection = BaiduTranslateClient.TranslationDirection.AUTO,
    val isManualTranslating: Boolean = false,
    val manualTranslationResult: BaiduTranslateClient.ManualTranslationResult? = null,
    val manualTranslateError: String? = null,
    val recentTranslations: List<BaiduTranslateClient.ManualTranslationResult> = emptyList(),

    // Sentence grammar analysis ("句子解析") state
    val analyzingCue: SubtitleCue? = null,
    val isAnalyzingSentence: Boolean = false,
    val sentenceAnalysisResult: SentenceAnalysisResult? = null,
    val sentenceAnalysisError: String? = null,

    // Vocabulary book live state
    val savedVocabKeys: Set<String> = emptySet(),
    val dueVocabCount: Int = 0,

    // Study modes
    val activePanel: ActiveStudyPanel = ActiveStudyPanel.NONE,
    val autoPauseAfterSentence: Boolean = false,
    val autoScrollTranscript: Boolean = true,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,

    // Shadowing state
    val isRecording: Boolean = false,
    val recordingElapsedMs: Long = 0L,
    val isPlayingShadowing: Boolean = false,
    val hasShadowingRecording: Boolean = false,

    // Transient feedback
    val statusMessage: String? = null
) {
    val activeExternalCue: SubtitleCue?
        get() = externalCues.getOrNull(activeCueIndex)

    val focusCueForStudy: SubtitleCue?
        get() = externalCues.getOrNull(activeCueIndex)
            ?: externalCues.getOrNull(lastValidCueIndex)
            ?: externalCues.firstOrNull()

    val hasExternalSubtitles: Boolean
        get() = externalCues.isNotEmpty()
}

@OptIn(UnstableApi::class)
class PlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as StudyPlayerApp
    private val repository = app.videoRepository
    private val prefs = app.preferencesStore
    private val vocabRepository = app.vocabRepository
    private val analysisCache = SentenceAnalysisCache(application)
    private val shadowingRecorder = ShadowingRecorder(application)

    val exoPlayer: ExoPlayer = run {
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(application)
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                volume = 1.0f
            }
    }

    private val _uiState = MutableStateFlow(
        PlayerUiState(
            subtitleDisplayMode = prefs.getSubtitleDisplayMode(),
            fullscreenSubtitlePosition = prefs.getFullscreenSubtitlePosition(),
            fullscreenSubtitleBgAlpha = prefs.getFullscreenSubtitleBgAlpha(),
            fullscreenWordHighlightColor = prefs.getFullscreenWordHighlightColor(),
            subtitleSelectionBgColor = prefs.getSubtitleSelectionBgColor(),
            screenBrightness = prefs.getScreenBrightness(),
            backgroundPlaybackEnabled = prefs.getBackgroundPlaybackEnabled(),
            wordFollowEnabled = prefs.getWordFollowEnabled(),
            playerDarkTheme = prefs.getPlayerDarkTheme(),
            aiApiConfig = prefs.getAiApiConfig()
        )
    )
    val uiState: StateFlow<PlayerUiState> = _uiState.asStateFlow()

    private var tickerJob: Job? = null
    private var recordingTimerJob: Job? = null
    private var messageClearJob: Job? = null
    private var manualTranslateJob: Job? = null
    private var sentenceAnalysisJob: Job? = null

    // Lightweight 1-cue cache so 40ms word-follow polling does zero allocations
    private var cachedWordCue: SubtitleCue? = null
    private var cachedWordTimings: List<WordTiming> = emptyList()

    // Single subtitle file URI & name if loaded from a writable SAF file (supports .ass/.ssa/.vtt/.srt sync)
    private var activeWritableSubtitleUri: Uri? = null
    private var activeWritableSubtitleName: String = ""

    // One-shot clip playback boundary (used by Replay / Prev / Next sentence & Shadowing "听原音")
    private var singleClipStartMs: Long = 0L
    private var singleClipEndMs: Long? = null
    private var singleClipCueIndex: Int = -1
    private var awaitingClipSeek: Boolean = false
    private var singleClipArmedAtMs: Long = 0L
    private var pinnedPausedCueIndex: Int = -1
    private var playRecordingAfterClip: Boolean = false
    private var lastAutoPausedCueIndex: Int = -1

    private val backgroundBridge = object : BackgroundPlaybackBridge {
        override fun getCurrentTitle(): String = _uiState.value.video?.title ?: "本地影听"
        override fun isCurrentlyPlaying(): Boolean = exoPlayer.isPlaying
        override fun onNotificationTogglePlayPause() {
            togglePlayPause()
        }
        override fun onNotificationRewind() {
            seekRelative(-5_000L)
        }
        override fun onNotificationStop() {
            persistCurrentPosition()
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            }
        }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _uiState.update { it.copy(isPlaying = isPlaying) }
            if (!isPlaying) {
                persistCurrentPosition()
            }
            syncBackgroundService(isPlaying = isPlaying)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L }
            _uiState.update {
                it.copy(
                    isBuffering = playbackState == Player.STATE_BUFFERING,
                    durationMs = dur ?: it.durationMs
                )
            }
        }

        override fun onCues(cueGroup: CueGroup) {
            if (_uiState.value.hasExternalSubtitles) return
            val combined = cueGroup.cues
                .mapNotNull { it.text?.toString()?.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n")
            if (combined.isBlank()) {
                _uiState.update { it.copy(liveEmbeddedPrimary = "", liveEmbeddedSecondary = "") }
            } else {
                val (primary, secondary) = SubtitleParser.splitBilingualLines(combined)
                _uiState.update {
                    it.copy(
                        liveEmbeddedPrimary = primary,
                        liveEmbeddedSecondary = secondary
                    )
                }
            }
        }

        override fun onTracksChanged(tracks: Tracks) {
            val embedded = mutableListOf<EmbeddedSubtitleTrack>()
            tracks.groups.forEachIndexed { groupIdx, group ->
                if (group.type == C.TRACK_TYPE_TEXT) {
                    for (trackIdx in 0 until group.length) {
                        val format = group.getTrackFormat(trackIdx)
                        val lang = format.language
                        val label = buildString {
                            if (!format.label.isNullOrBlank()) {
                                append(format.label)
                            } else if (!lang.isNullOrBlank()) {
                                append("内嵌字幕 (${lang.uppercase()})")
                            } else {
                                append("内嵌字幕 #${embedded.size + 1}")
                            }
                        }
                        embedded.add(
                            EmbeddedSubtitleTrack(
                                groupIndex = groupIdx,
                                trackIndex = trackIdx,
                                label = label,
                                language = lang,
                                isSelected = group.isTrackSelected(trackIdx)
                            )
                        )
                    }
                }
            }
            _uiState.update { state ->
                val label = if (state.externalCues.isEmpty() && embedded.isNotEmpty()) {
                    "内嵌字幕"
                } else {
                    state.subtitleSourceLabel
                }
                state.copy(embeddedTracks = embedded, subtitleSourceLabel = label)
            }
        }
    }

    init {
        BackgroundPlaybackService.activeBridge = backgroundBridge
        exoPlayer.addListener(playerListener)
        startPositionTicker()
        viewModelScope.launch {
            vocabRepository.words.collect { words ->
                val now = System.currentTimeMillis()
                val keys = words.mapTo(HashSet(words.size)) { it.normalizedKey }
                val dueCount = words.count { EbbinghausScheduler.isDue(it, now) }
                _uiState.update {
                    it.copy(
                        savedVocabKeys = keys,
                        dueVocabCount = dueCount
                    )
                }
            }
        }
    }

    fun openVideo(video: VideoItem, playlist: List<VideoItem>) {
        persistCurrentPosition()
        stopShadowingIfActive()
        singleClipEndMs = null
        singleClipCueIndex = -1
        awaitingClipSeek = false
        pinnedPausedCueIndex = -1
        playRecordingAfterClip = false
        lastAutoPausedCueIndex = -1

        val index = playlist.indexOfFirst { it.id == video.id }
        val isFav = video.id in prefs.getFavoriteVideoIds()
        val savedPos = prefs.getPlaybackPosition(video.id)
        val bookmarks = prefs.getBookmarkedCueIndices(video.id)

        _uiState.update {
            it.copy(
                video = video,
                playlist = playlist,
                currentIndexInPlaylist = index,
                isFavorite = isFav,
                currentPositionMs = savedPos,
                durationMs = video.durationMs,
                externalCues = emptyList(),
                subtitleSourceLabel = "",
                activeCueIndex = -1,
                lastValidCueIndex = -1,
                activeWordIndex = -1,
                liveEmbeddedPrimary = "",
                liveEmbeddedSecondary = "",
                embeddedTracks = emptyList(),
                subtitleOffsetMs = 0L,
                bookmarkedCueIndices = bookmarks,
                abLoopStartMs = null,
                abLoopEndMs = null,
                hasShadowingRecording = shadowingRecorder.hasRecording
            )
        }

        val mediaItem = MediaItem.fromUri(video.uri)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        if (savedPos > 2000L && (video.durationMs <= 0L || savedPos < video.durationMs - 3000L)) {
            exoPlayer.seekTo(savedPos)
        }
        exoPlayer.playWhenReady = true

        activeWritableSubtitleUri = null
        activeWritableSubtitleName = ""
        cachedWordCue = null
        cachedWordTimings = emptyList()

        // Auto-load matched sidecar subtitle in the same directory
        viewModelScope.launch {
            val attachment = video.matchedSubtitle
            if (attachment != null) {
                val rawCues = repository.loadSubtitleCues(attachment)
                if (rawCues.isNotEmpty() && _uiState.value.video?.id == video.id) {
                    val localEdited = repository.loadLocalEditedCues(video.id)
                    val cues = if (!localEdited.isNullOrEmpty()) {
                        localEdited
                    } else {
                        applySubtitleCueEdits(rawCues, prefs.getSubtitleCueEdits(video.id))
                    }
                    if (attachment.secondaryUri == null && isWritableSubtitleFormat(attachment.primaryName)) {
                        activeWritableSubtitleUri = attachment.primaryUri
                        activeWritableSubtitleName = attachment.primaryName
                    } else {
                        activeWritableSubtitleUri = null
                        activeWritableSubtitleName = ""
                    }
                    val label = if (attachment.secondaryName != null) "双外挂字幕" else attachment.primaryName
                    _uiState.update { it.copy(externalCues = cues, subtitleSourceLabel = label) }
                }
            }
        }
    }

    private fun isWritableSubtitleFormat(fileName: String): Boolean {
        val lower = fileName.lowercase()
        return lower.endsWith(".ass") ||
            lower.endsWith(".ssa") ||
            lower.endsWith(".srt") ||
            lower.endsWith(".vtt")
    }

    fun playNextInPlaylist() {
        val state = _uiState.value
        val nextIndex = state.currentIndexInPlaylist + 1
        if (nextIndex in state.playlist.indices) {
            openVideo(state.playlist[nextIndex], state.playlist)
        } else {
            showMessage("已经是本目录最后一个视频")
        }
    }

    fun playPreviousInPlaylist() {
        val state = _uiState.value
        val prevIndex = state.currentIndexInPlaylist - 1
        if (prevIndex in state.playlist.indices) {
            openVideo(state.playlist[prevIndex], state.playlist)
        } else {
            showMessage("已经是本目录第一个视频")
        }
    }

    fun loadExternalSubtitleUri(uri: Uri) {
        viewModelScope.launch {
            val (fileName, rawCues) = repository.loadSubtitleFromUri(uri)
            if (rawCues.isEmpty()) {
                showMessage("未解析到有效字幕内容（支持 .srt / .vtt / .ass）")
            } else {
                val videoId = _uiState.value.video?.id
                val cues = if (videoId != null) {
                    applySubtitleCueEdits(rawCues, prefs.getSubtitleCueEdits(videoId))
                } else {
                    rawCues
                }
                if (isWritableSubtitleFormat(fileName)) {
                    activeWritableSubtitleUri = uri
                    activeWritableSubtitleName = fileName
                } else {
                    activeWritableSubtitleUri = null
                    activeWritableSubtitleName = ""
                }
                cachedWordCue = null
                cachedWordTimings = emptyList()
                _uiState.update {
                    it.copy(
                        externalCues = cues,
                        subtitleSourceLabel = fileName,
                        subtitleOffsetMs = 0L,
                        liveEmbeddedPrimary = "",
                        liveEmbeddedSecondary = ""
                    )
                }
                showMessage("已加载字幕：${cues.size} 句")
            }
        }
    }

    fun pauseForSubtitleEdit() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    fun updateSubtitleCue(
        cueIndex: Int,
        newStartMs: Long,
        newEndMs: Long,
        newPrimary: String,
        newSecondary: String
    ) {
        val trimmedPrimary = newPrimary.trim()
        val trimmedSecondary = newSecondary.trim()
        if (trimmedPrimary.isBlank() && trimmedSecondary.isBlank()) {
            showMessage("字幕内容不能全部为空")
            return
        }
        val state = _uiState.value
        if (cueIndex !in state.externalCues.indices) return

        val safeStart = newStartMs.coerceAtLeast(0L)
        val safeEnd = newEndMs.coerceAtLeast(safeStart + 100L)
        val oldCue = state.externalCues[cueIndex]
        val needsTimingReset = oldCue.primaryText != trimmedPrimary ||
            oldCue.startMs != safeStart ||
            oldCue.endMs != safeEnd
        val updatedCue = oldCue.copy(
            startMs = safeStart,
            endMs = safeEnd,
            primaryText = trimmedPrimary,
            secondaryText = trimmedSecondary,
            wordTimings = if (needsTimingReset) emptyList() else oldCue.wordTimings
        )
        val updatedList = state.externalCues.toMutableList().apply {
            this[cueIndex] = updatedCue
        }

        commitSubtitleMutation(
            updatedList = updatedList,
            mutation = SubtitleFileMutation.Update(originalCue = oldCue, updatedCue = updatedCue),
            syncedMessage = "字幕已保存并同步至原文件",
            localMessage = "字幕已保存到本地"
        )
    }

    fun deleteSubtitleCue(cueIndex: Int) {
        val state = _uiState.value
        if (cueIndex !in state.externalCues.indices) return
        val deletedCue = state.externalCues[cueIndex]
        val deletedLine = deletedCue.sourceLineNumber

        val updatedList = state.externalCues
            .filterIndexed { idx, _ -> idx != cueIndex }
            .mapIndexed { newIdx, cue ->
                val adjustedLine = if (deletedLine >= 0 && cue.sourceLineNumber > deletedLine) {
                    cue.sourceLineNumber - 1
                } else {
                    cue.sourceLineNumber
                }
                cue.copy(index = newIdx, sourceLineNumber = adjustedLine)
            }

        commitSubtitleMutation(
            updatedList = updatedList,
            mutation = SubtitleFileMutation.Delete(deletedCue = deletedCue),
            syncedMessage = "已删除该条字幕并同步至原文件",
            localMessage = "已删除该条字幕"
        )
    }

    fun splitSubtitleCue(
        cueIndex: Int,
        draftStartMs: Long,
        draftEndMs: Long,
        draftPrimary: String,
        draftSecondary: String,
        primaryCursor: Int? = null,
        secondaryCursor: Int? = null
    ) {
        val state = _uiState.value
        if (cueIndex !in state.externalCues.indices) return
        val originalCue = state.externalCues[cueIndex]

        val safeStart = draftStartMs.coerceAtLeast(0L)
        val safeEnd = draftEndMs.coerceAtLeast(safeStart + 200L)
        val (p1, p2) = splitTextAtCursorOrMidpoint(draftPrimary.trim(), primaryCursor)
        val (s1, s2) = splitTextAtCursorOrMidpoint(draftSecondary.trim(), secondaryCursor)

        val totalLen = (p1.length + p2.length).coerceAtLeast(1)
        val ratio = (p1.length.toFloat() / totalLen.toFloat()).coerceIn(0.2f, 0.8f)
        val splitMs = (safeStart + ((safeEnd - safeStart) * ratio).toLong())
            .coerceIn(safeStart + 100L, safeEnd - 100L)

        val baseLine = originalCue.sourceLineNumber
        val firstCue = SubtitleCue(
            index = cueIndex,
            startMs = safeStart,
            endMs = splitMs,
            primaryText = p1,
            secondaryText = s1,
            wordTimings = emptyList(),
            sourceLineNumber = baseLine
        )
        val secondCue = SubtitleCue(
            index = cueIndex + 1,
            startMs = splitMs,
            endMs = safeEnd,
            primaryText = p2,
            secondaryText = s2,
            wordTimings = emptyList(),
            sourceLineNumber = if (baseLine >= 0) baseLine + 1 else -1
        )

        val updatedList = buildList(state.externalCues.size + 1) {
            state.externalCues.forEachIndexed { idx, cue ->
                if (idx == cueIndex) {
                    add(firstCue)
                    add(secondCue)
                } else {
                    val shiftedLine = if (baseLine >= 0 && cue.sourceLineNumber > baseLine) {
                        cue.sourceLineNumber + 1
                    } else {
                        cue.sourceLineNumber
                    }
                    add(cue.copy(sourceLineNumber = shiftedLine))
                }
            }
        }.mapIndexed { newIdx, cue -> cue.copy(index = newIdx) }

        commitSubtitleMutation(
            updatedList = updatedList,
            mutation = SubtitleFileMutation.Split(
                originalCue = originalCue,
                firstCue = firstCue,
                secondCue = secondCue
            ),
            syncedMessage = "已拆分为两条字幕并同步至原文件",
            localMessage = "已拆分为两条字幕"
        )
    }

    fun mergeSubtitleCueWithNext(
        cueIndex: Int,
        draftStartMs: Long,
        draftEndMs: Long,
        draftPrimary: String,
        draftSecondary: String
    ) {
        val state = _uiState.value
        if (cueIndex !in state.externalCues.indices || cueIndex + 1 !in state.externalCues.indices) {
            showMessage("已经是最后一条字幕，无法合并下一条")
            return
        }
        val firstOrig = state.externalCues[cueIndex]
        val secondOrig = state.externalCues[cueIndex + 1]
        val removedLine = secondOrig.sourceLineNumber

        val mergedStart = draftStartMs.coerceAtLeast(0L)
        val mergedEnd = maxOf(draftEndMs, secondOrig.endMs).coerceAtLeast(mergedStart + 100L)
        val mergedPrimary = joinMergedSubtitleLines(draftPrimary.trim(), secondOrig.primaryText.trim())
        val mergedSecondary = joinMergedSubtitleLines(draftSecondary.trim(), secondOrig.secondaryText.trim())

        val firstLineAdjusted = if (removedLine >= 0 && firstOrig.sourceLineNumber > removedLine) {
            firstOrig.sourceLineNumber - 1
        } else {
            firstOrig.sourceLineNumber
        }
        val mergedCue = SubtitleCue(
            index = cueIndex,
            startMs = mergedStart,
            endMs = mergedEnd,
            primaryText = mergedPrimary,
            secondaryText = mergedSecondary,
            wordTimings = emptyList(),
            sourceLineNumber = firstLineAdjusted
        )

        val updatedList = buildList(state.externalCues.size - 1) {
            state.externalCues.forEachIndexed { idx, cue ->
                when (idx) {
                    cueIndex -> add(mergedCue)
                    cueIndex + 1 -> Unit // merged into cueIndex
                    else -> {
                        val shiftedLine = if (removedLine >= 0 && cue.sourceLineNumber > removedLine) {
                            cue.sourceLineNumber - 1
                        } else {
                            cue.sourceLineNumber
                        }
                        add(cue.copy(sourceLineNumber = shiftedLine))
                    }
                }
            }
        }.mapIndexed { newIdx, cue -> cue.copy(index = newIdx) }

        commitSubtitleMutation(
            updatedList = updatedList,
            mutation = SubtitleFileMutation.MergeNext(
                firstCue = firstOrig,
                secondCue = secondOrig,
                mergedCue = mergedCue
            ),
            syncedMessage = "已合并下一条字幕并同步至原文件",
            localMessage = "已合并下一条字幕"
        )
    }

    private fun commitSubtitleMutation(
        updatedList: List<SubtitleCue>,
        mutation: SubtitleFileMutation,
        syncedMessage: String,
        localMessage: String
    ) {
        cachedWordCue = null
        cachedWordTimings = emptyList()
        pinnedPausedCueIndex = -1
        _uiState.update { current ->
            val clampedLastValid = current.lastValidCueIndex.coerceIn(-1, updatedList.lastIndex)
            val clampedActive = current.activeCueIndex.coerceIn(-1, updatedList.lastIndex)
            current.copy(
                externalCues = updatedList,
                activeCueIndex = clampedActive,
                lastValidCueIndex = clampedLastValid,
                activeWordIndex = -1
            )
        }

        val videoId = _uiState.value.video?.id
        val targetUri = activeWritableSubtitleUri
        val targetName = activeWritableSubtitleName
        viewModelScope.launch {
            if (videoId != null) {
                repository.saveLocalEditedCues(videoId, updatedList)
            }
            if (targetUri != null && targetName.isNotBlank()) {
                val synced = repository.writeSubtitleMutationToUri(
                    uri = targetUri,
                    fileName = targetName,
                    updatedCues = updatedList,
                    mutation = mutation
                )
                showMessage(if (synced) syncedMessage else localMessage)
            } else {
                showMessage(localMessage)
            }
        }
    }

    fun selectEmbeddedTrack(track: EmbeddedSubtitleTrack?) {
        val builder = exoPlayer.trackSelectionParameters.buildUpon()
        if (track == null) {
            builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            exoPlayer.trackSelectionParameters = builder.build()
            _uiState.update { it.copy(liveEmbeddedPrimary = "", liveEmbeddedSecondary = "") }
            showMessage("已关闭内嵌字幕轨")
            return
        }
        val group = exoPlayer.currentTracks.groups.getOrNull(track.groupIndex) ?: return
        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
        builder.setOverrideForType(
            TrackSelectionOverride(group.mediaTrackGroup, listOf(track.trackIndex))
        )
        exoPlayer.trackSelectionParameters = builder.build()
        activeWritableSubtitleUri = null
        activeWritableSubtitleName = ""
        // Clear external cues if user explicitly switches to an embedded track
        _uiState.update {
            it.copy(
                externalCues = emptyList(),
                subtitleSourceLabel = track.label,
                activeCueIndex = -1,
                lastValidCueIndex = -1
            )
        }
        showMessage("已切换至：${track.label}")
    }

    fun togglePlayPause() {
        stopShadowingPlaybackOnly()
        singleClipEndMs = null
        singleClipCueIndex = -1
        awaitingClipSeek = false
        pinnedPausedCueIndex = -1
        playRecordingAfterClip = false
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
            }
            exoPlayer.play()
        }
    }

    fun onAppBackgrounded() {
        persistCurrentPosition()
        stopShadowingIfActive()
        if (_uiState.value.backgroundPlaybackEnabled) {
            if (exoPlayer.isPlaying) {
                syncBackgroundService(isPlaying = true)
            }
        } else {
            if (exoPlayer.isPlaying) {
                exoPlayer.pause()
            }
            BackgroundPlaybackService.stop(app)
        }
    }

    fun stopForExitPlayer() {
        persistCurrentPosition()
        stopShadowingIfActive()
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
        BackgroundPlaybackService.stop(app)
    }

    fun setBackgroundPlaybackEnabled(enabled: Boolean) {
        prefs.saveBackgroundPlaybackEnabled(enabled)
        _uiState.update { it.copy(backgroundPlaybackEnabled = enabled) }
        if (enabled) {
            if (exoPlayer.isPlaying) {
                syncBackgroundService(isPlaying = true)
            }
            showMessage("已开启后台播放（切出或锁屏继续听音频）")
        } else {
            BackgroundPlaybackService.stop(app)
            showMessage("已关闭后台播放")
        }
    }

    private fun syncBackgroundService(isPlaying: Boolean) {
        val state = _uiState.value
        val video = state.video ?: return
        if (!state.backgroundPlaybackEnabled) {
            BackgroundPlaybackService.stop(app)
            return
        }
        if (isPlaying) {
            BackgroundPlaybackService.startOrUpdate(
                context = app,
                title = video.title,
                isPlaying = true
            )
        } else {
            // Only update notification as paused if foreground service is already active
            BackgroundPlaybackService.updateIfRunning(
                context = app,
                title = video.title,
                isPlaying = false
            )
        }
    }

    fun seekTo(positionMs: Long) {
        singleClipEndMs = null
        singleClipCueIndex = -1
        awaitingClipSeek = false
        pinnedPausedCueIndex = -1
        playRecordingAfterClip = false
        lastAutoPausedCueIndex = -1
        val clamped = positionMs.coerceIn(0L, _uiState.value.durationMs.coerceAtLeast(positionMs))
        exoPlayer.seekTo(clamped)
        _uiState.update { it.copy(currentPositionMs = clamped) }
    }

    fun seekRelative(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun restartCurrentSentenceOrVideo() {
        val cue = _uiState.value.focusCueForStudy
        if (cue != null) {
            playCueOnceAndPause(cue)
            showMessage("重播本句（播完自动暂停）")
        } else {
            seekTo(0L)
            exoPlayer.play()
            showMessage("从头播放")
        }
    }

    private fun playCueOnceAndPause(cue: SubtitleCue) {
        stopShadowingPlaybackOnly()
        playRecordingAfterClip = false
        lastAutoPausedCueIndex = -1
        val offset = _uiState.value.subtitleOffsetMs
        val startMs = (cue.startMs - offset).coerceAtLeast(0L)
        val endMs = (cue.endMs - offset).coerceAtLeast(startMs + 200L)
        singleClipStartMs = startMs
        singleClipEndMs = endMs
        singleClipCueIndex = cue.index
        awaitingClipSeek = true
        singleClipArmedAtMs = System.currentTimeMillis()
        pinnedPausedCueIndex = -1
        exoPlayer.seekTo(startMs)
        _uiState.update {
            it.copy(
                currentPositionMs = startMs,
                activeCueIndex = cue.index,
                lastValidCueIndex = cue.index
            )
        }
        exoPlayer.play()
    }

    fun seekToCue(cue: SubtitleCue, autoPlay: Boolean = true) {
        stopShadowingPlaybackOnly()
        singleClipEndMs = null
        singleClipCueIndex = -1
        awaitingClipSeek = false
        pinnedPausedCueIndex = -1
        playRecordingAfterClip = false
        lastAutoPausedCueIndex = -1
        val targetMs = (cue.startMs - _uiState.value.subtitleOffsetMs).coerceAtLeast(0L)
        exoPlayer.seekTo(targetMs)
        _uiState.update {
            it.copy(
                currentPositionMs = targetMs,
                activeCueIndex = cue.index,
                lastValidCueIndex = cue.index
            )
        }
        if (autoPlay) {
            exoPlayer.play()
        }
    }

    fun previousSentence() {
        val state = _uiState.value
        if (state.externalCues.isEmpty()) {
            seekRelative(-5_000L)
            return
        }
        val currentIdx = when {
            state.activeCueIndex in state.externalCues.indices -> state.activeCueIndex
            state.lastValidCueIndex in state.externalCues.indices -> state.lastValidCueIndex
            else -> SubtitleParser.findNearestCueIndex(
                state.externalCues,
                state.currentPositionMs,
                state.subtitleOffsetMs
            )
        }
        val targetIdx = (currentIdx - 1).coerceAtLeast(0)
        playCueOnceAndPause(state.externalCues[targetIdx])
    }

    fun nextSentence() {
        val state = _uiState.value
        if (state.externalCues.isEmpty()) {
            seekRelative(5_000L)
            return
        }
        val currentIdx = when {
            state.activeCueIndex in state.externalCues.indices -> state.activeCueIndex
            state.lastValidCueIndex in state.externalCues.indices -> state.lastValidCueIndex
            else -> SubtitleParser.findNearestCueIndex(
                state.externalCues,
                state.currentPositionMs,
                state.subtitleOffsetMs
            )
        }
        val targetIdx = (currentIdx + 1).coerceAtMost(state.externalCues.lastIndex)
        playCueOnceAndPause(state.externalCues[targetIdx])
    }

    fun replayCurrentSentence() {
        val cue = _uiState.value.focusCueForStudy
        if (cue != null) {
            playCueOnceAndPause(cue)
        } else {
            val now = exoPlayer.currentPosition.coerceAtLeast(0L)
            val start = (now - 3_000L).coerceAtLeast(0L)
            singleClipStartMs = start
            singleClipEndMs = now.coerceAtLeast(start + 500L)
            singleClipCueIndex = -1
            awaitingClipSeek = true
            singleClipArmedAtMs = System.currentTimeMillis()
            pinnedPausedCueIndex = -1
            exoPlayer.seekTo(start)
            exoPlayer.play()
        }
    }

    fun toggleAutoPauseAfterSentence() {
        val next = !_uiState.value.autoPauseAfterSentence
        lastAutoPausedCueIndex = -1
        _uiState.update { it.copy(autoPauseAfterSentence = next) }
        showMessage(if (next) "已开启句末自动暂停" else "已关闭句末自动暂停")
    }

    fun handleAbLoopTap() {
        val state = _uiState.value
        val start = state.abLoopStartMs
        val end = state.abLoopEndMs
        val now = exoPlayer.currentPosition.coerceAtLeast(0L)
        when {
            start == null -> {
                _uiState.update {
                    it.copy(
                        abLoopStartMs = now,
                        abLoopEndMs = null,
                        autoPauseAfterSentence = false
                    )
                }
                showMessage("已设 A 点 ${FormatUtils.formatDuration(now)}，再点一次设 B 点")
            }

            end == null -> {
                if (now > start + 300L) {
                    _uiState.update {
                        it.copy(
                            abLoopEndMs = now,
                            autoPauseAfterSentence = false
                        )
                    }
                    exoPlayer.seekTo(start)
                    exoPlayer.play()
                    showMessage("已开启 A-B 复读 (${FormatUtils.formatDuration(start)} - ${FormatUtils.formatDuration(now)})")
                } else {
                    _uiState.update { it.copy(abLoopStartMs = null, abLoopEndMs = null) }
                    showMessage("B 点需晚于 A 点，已重置")
                }
            }

            else -> {
                _uiState.update { it.copy(abLoopStartMs = null, abLoopEndMs = null) }
                showMessage("已关闭 A-B 复读")
            }
        }
    }

    fun toggleAutoScrollTranscript() {
        val next = !_uiState.value.autoScrollTranscript
        _uiState.update { it.copy(autoScrollTranscript = next) }
        showMessage(if (next) "已开启字幕自动跟随" else "已暂停字幕自动跟随")
    }

    fun setWordFollowEnabled(enabled: Boolean) {
        prefs.saveWordFollowEnabled(enabled)
        _uiState.update {
            it.copy(
                wordFollowEnabled = enabled,
                activeWordIndex = if (enabled) it.activeWordIndex else -1
            )
        }
        showMessage(if (enabled) "已开启逐词绿框跟随" else "已关闭逐词绿框跟随")
    }

    fun setPlayerDarkTheme(dark: Boolean) {
        prefs.savePlayerDarkTheme(dark)
        _uiState.update { it.copy(playerDarkTheme = dark) }
        showMessage(if (dark) "已切换深色精听主题" else "已切换浅色精听主题")
    }

    fun setFullscreenWordHighlightColor(argb: Long, label: String? = null) {
        val opaque = (argb and 0x00FFFFFFL) or 0xFF000000L
        prefs.saveFullscreenWordHighlightColor(opaque)
        _uiState.update { it.copy(fullscreenWordHighlightColor = opaque) }
        val desc = label ?: formatColorHex(opaque)
        showMessage("全屏逐词高亮色：$desc")
    }

    fun cycleFullscreenWordHighlightColor() {
        val current = _uiState.value.fullscreenWordHighlightColor
        val idx = FULLSCREEN_WORD_COLOR_PRESETS.indexOfFirst { it.argb == current }
        val next = FULLSCREEN_WORD_COLOR_PRESETS[(idx + 1) % FULLSCREEN_WORD_COLOR_PRESETS.size]
        setFullscreenWordHighlightColor(next.argb, next.name)
    }

    fun setSubtitleSelectionBgColor(argb: Long, label: String? = null) {
        val opaque = (argb and 0x00FFFFFFL) or 0xFF000000L
        prefs.saveSubtitleSelectionBgColor(opaque)
        _uiState.update { it.copy(subtitleSelectionBgColor = opaque) }
        val desc = label ?: formatColorHex(opaque)
        showMessage("字幕选中背景色：$desc")
    }

    private var lastVisibleSubtitleMode: SubtitleDisplayMode =
        prefs.getSubtitleDisplayMode().takeIf { it != SubtitleDisplayMode.HIDDEN }
            ?: SubtitleDisplayMode.BILINGUAL

    fun setSubtitleDisplayMode(mode: SubtitleDisplayMode) {
        if (mode != SubtitleDisplayMode.HIDDEN) {
            lastVisibleSubtitleMode = mode
        }
        prefs.saveSubtitleDisplayMode(mode)
        _uiState.update { it.copy(subtitleDisplayMode = mode) }
    }

    fun toggleSubtitlesVisible() {
        val current = _uiState.value.subtitleDisplayMode
        if (current == SubtitleDisplayMode.HIDDEN) {
            val target = lastVisibleSubtitleMode
            setSubtitleDisplayMode(target)
            showMessage("已显示字幕（${target.label}）")
        } else {
            lastVisibleSubtitleMode = current
            setSubtitleDisplayMode(SubtitleDisplayMode.HIDDEN)
            showMessage("已隐藏字幕")
        }
    }

    fun setFullscreenSubtitlePosition(position: Float) {
        val clamped = position.coerceIn(0.0f, 1.0f)
        prefs.saveFullscreenSubtitlePosition(clamped)
        _uiState.update { it.copy(fullscreenSubtitlePosition = clamped) }
    }

    fun cycleFullscreenSubtitlePosition() {
        val presets = listOf(
            "最顶部" to 0.0f,
            "偏上" to 0.22f,
            "避让原字幕" to 0.72f,
            "最底部" to 1.0f
        )
        val current = _uiState.value.fullscreenSubtitlePosition
        val next = presets.firstOrNull { (_, pos) -> pos > current + 0.05f } ?: presets.first()
        setFullscreenSubtitlePosition(next.second)
        showMessage("全屏字幕位置：${next.first} ${(next.second * 100).toInt()}%（也可直接上下拖动）")
    }

    fun setFullscreenSubtitleBgAlpha(alpha: Float) {
        val clamped = alpha.coerceIn(0.0f, 1.0f)
        prefs.saveFullscreenSubtitleBgAlpha(clamped)
        _uiState.update { it.copy(fullscreenSubtitleBgAlpha = clamped) }
    }

    fun cycleFullscreenSubtitleBgAlpha() {
        val presets = listOf(
            "全透明" to 0.0f,
            "淡黑 30%" to 0.30f,
            "半透 60%" to 0.60f,
            "深黑 90%" to 0.90f
        )
        val current = _uiState.value.fullscreenSubtitleBgAlpha
        val next = presets.firstOrNull { (_, a) -> a > current + 0.05f } ?: presets.first()
        setFullscreenSubtitleBgAlpha(next.second)
        showMessage("字幕背景：${next.first}")
    }

    fun setScreenBrightness(brightness: Float) {
        val normalized = if (brightness < 0f) -1.0f else brightness.coerceIn(0.05f, 1.0f)
        prefs.saveScreenBrightness(normalized)
        _uiState.update { it.copy(screenBrightness = normalized) }
    }

    fun cycleSubtitleDisplayMode() {
        val next = _uiState.value.subtitleDisplayMode.next()
        setSubtitleDisplayMode(next)
        showMessage("字幕模式：${next.label}")
    }

    fun adjustSubtitleOffset(deltaMs: Long) {
        _uiState.update { it.copy(subtitleOffsetMs = it.subtitleOffsetMs + deltaMs) }
    }

    fun resetSubtitleOffset() {
        _uiState.update { it.copy(subtitleOffsetMs = 0L) }
    }

    fun toggleFavorite() {
        val video = _uiState.value.video ?: return
        val nowFav = prefs.toggleFavoriteVideo(video.id)
        _uiState.update { it.copy(isFavorite = nowFav) }
        showMessage(if (nowFav) "已收藏该视频" else "已取消收藏")
    }

    fun toggleCueBookmark(cueIndex: Int) {
        val video = _uiState.value.video ?: return
        val updated = prefs.toggleBookmarkedCue(video.id, cueIndex)
        _uiState.update { it.copy(bookmarkedCueIndices = updated) }
    }

    fun toggleStudyPanel(panel: ActiveStudyPanel) {
        val next = if (_uiState.value.activePanel == panel) ActiveStudyPanel.NONE else panel
        if (next != ActiveStudyPanel.SHADOWING) {
            stopShadowingIfActive()
        }
        _uiState.update { it.copy(activePanel = next) }
    }

    // --- Baidu Translate controls (opened when translating selected subtitle text) ---

    fun saveBaiduTranslateCredentials(appId: String, secretKey: String) {
        val updated = _uiState.value.aiApiConfig.copy(
            baiduAppId = appId.trim(),
            baiduSecretKey = secretKey.trim()
        )
        prefs.saveAiApiConfig(updated)
        _uiState.update {
            it.copy(
                aiApiConfig = updated,
                manualTranslateError = null
            )
        }
        showMessage("百度翻译密钥已保存到本地")
    }

    fun updateManualTranslateInput(text: String) {
        _uiState.update { it.copy(manualTranslateInput = text, manualTranslateError = null) }
    }

    fun setManualTranslateDirection(direction: BaiduTranslateClient.TranslationDirection) {
        _uiState.update { it.copy(manualTranslateDirection = direction, manualTranslateError = null) }
    }

    fun fillManualTranslateWithCurrentSubtitle() {
        val state = _uiState.value
        val candidate = state.activeExternalCue?.primaryText?.takeIf { it.isNotBlank() }
            ?: state.focusCueForStudy?.primaryText?.takeIf { it.isNotBlank() }
            ?: state.liveEmbeddedPrimary.takeIf { it.isNotBlank() }
            ?: ""
        if (candidate.isNotBlank()) {
            _uiState.update {
                it.copy(
                    manualTranslateInput = candidate.trim(),
                    manualTranslateError = null
                )
            }
        }
    }

    fun clearManualTranslation() {
        manualTranslateJob?.cancel()
        manualTranslateJob = null
        _uiState.update {
            it.copy(
                manualTranslateInput = "",
                isManualTranslating = false,
                manualTranslationResult = null,
                manualTranslateError = null
            )
        }
    }

    fun selectRecentTranslation(item: BaiduTranslateClient.ManualTranslationResult) {
        manualTranslateJob?.cancel()
        manualTranslateJob = null
        _uiState.update {
            it.copy(
                manualTranslateInput = item.sourceText,
                manualTranslateDirection = item.direction,
                isManualTranslating = false,
                manualTranslationResult = item,
                manualTranslateError = null
            )
        }
    }

    /**
     * Populates the Baidu Translate sheet with selected subtitle text and immediately submits
     * translation if Baidu credentials are already configured.
     */
    fun translateSelectedSubtitleText(selectedText: String) {
        val trimmed = selectedText.trim()
        manualTranslateJob?.cancel()
        manualTranslateJob = null
        _uiState.update {
            it.copy(
                manualTranslateInput = trimmed,
                manualTranslateDirection = BaiduTranslateClient.TranslationDirection.AUTO,
                manualTranslationResult = null,
                manualTranslateError = null
            )
        }
        if (trimmed.isNotEmpty() && _uiState.value.aiApiConfig.isBaiduTranslateConfigured) {
            submitManualTranslation()
        }
    }

    fun submitManualTranslation() {
        val state = _uiState.value
        val input = state.manualTranslateInput.trim()
        if (input.isBlank()) {
            _uiState.update { it.copy(manualTranslateError = "请输入要翻译的单词或句子") }
            return
        }
        val config = state.aiApiConfig
        if (!config.isBaiduTranslateConfigured) {
            _uiState.update { it.copy(manualTranslateError = "请先填写并保存百度翻译 APP ID 和密钥") }
            return
        }

        val direction = state.manualTranslateDirection
        manualTranslateJob?.cancel()
        _uiState.update {
            it.copy(
                isManualTranslating = true,
                manualTranslateError = null
            )
        }

        manualTranslateJob = viewModelScope.launch {
            try {
                val result = BaiduTranslateClient.translateManualText(
                    text = input,
                    direction = direction,
                    config = config
                )
                _uiState.update { current ->
                    val updatedHistory = (listOf(result) + current.recentTranslations.filterNot {
                        it.sourceText.equals(result.sourceText, ignoreCase = true) && it.direction == result.direction
                    }).take(8)
                    current.copy(
                        isManualTranslating = false,
                        manualTranslationResult = result,
                        manualTranslateError = null,
                        recentTranslations = updatedHistory
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isManualTranslating = false,
                        manualTranslateError = e.message ?: "百度翻译失败，请检查网络或密钥配置"
                    )
                }
            }
        }
    }

    // --- Vocabulary Book (生词本) integration ---

    /**
     * Adds selected subtitle text directly to the vocabulary book with current subtitle context,
     * then asynchronously enriches meaning/phonetics/POS/examples in the background.
     */
    fun addSelectedTextToVocab(selectedText: String) {
        val clean = selectedText.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return

        val state = _uiState.value
        val contextCue = state.activeExternalCue ?: state.focusCueForStudy
        val contextPrimary = contextCue?.primaryText?.ifBlank { "" } ?: state.liveEmbeddedPrimary
        val contextSecondary = contextCue?.secondaryText?.ifBlank { "" } ?: state.liveEmbeddedSecondary
        val videoTitle = state.video?.title.orEmpty()
        val timestampMs = contextCue?.startMs ?: state.currentPositionMs

        val added = vocabRepository.addOrMergeWord(
            word = clean,
            contextPrimary = contextPrimary,
            contextSecondary = contextSecondary,
            sourceVideoTitle = videoTitle,
            sourceTimestampMs = timestampMs
        ) ?: return

        val preview = if (clean.length > 22) "${clean.take(22)}…" else clean
        showMessage(
            if (added.isNew) "已加入生词本：$preview" else "生词本已存在，已更新语境：$preview"
        )

        // Best-effort background enrichment (works with Baidu API or free dictionary lookup)
        if (added.word.meaning.isBlank() || added.word.ukPhonetic.isBlank()) {
            val config = state.aiApiConfig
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

    /**
     * Saves a Baidu Translate lookup result into the vocabulary book with full translation,
     * phonetics, audio URLs, part-of-speech meanings, example sentences, and video context.
     */
    fun addTranslationResultToVocab(result: BaiduTranslateClient.ManualTranslationResult) {
        val state = _uiState.value
        val isZhToEn = result.fromLang.equals("zh", ignoreCase = true) &&
            result.toLang.equals("en", ignoreCase = true)
        val term = (if (isZhToEn) result.translatedText else result.sourceText).trim()
        val meaning = (if (isZhToEn) result.sourceText else result.translatedText).trim()
        if (term.isEmpty()) return

        val dict = result.dictionary
        val contextCue = state.activeExternalCue ?: state.focusCueForStudy
        val contextPrimary = contextCue?.primaryText?.ifBlank { "" } ?: state.liveEmbeddedPrimary
        val contextSecondary = contextCue?.secondaryText?.ifBlank { "" } ?: state.liveEmbeddedSecondary

        val added = vocabRepository.addOrMergeWord(
            word = term,
            meaning = meaning,
            ukPhonetic = dict?.ukPhonetic.orEmpty(),
            usPhonetic = dict?.usPhonetic.orEmpty(),
            ukAudioUrl = dict?.ukAudioUrl.orEmpty(),
            usAudioUrl = dict?.usAudioUrl.orEmpty(),
            partsOfSpeech = dict?.partsOfSpeech?.map { VocabPosItem(it.pos, it.meaning) }.orEmpty(),
            examples = dict?.examples?.map { VocabExample(it.original, it.translation) }.orEmpty(),
            contextPrimary = contextPrimary,
            contextSecondary = contextSecondary,
            sourceVideoTitle = state.video?.title.orEmpty(),
            sourceTimestampMs = contextCue?.startMs ?: state.currentPositionMs
        ) ?: return

        val preview = if (term.length > 22) "${term.take(22)}…" else term
        showMessage(
            if (added.isNew) "已加入生词本：$preview" else "已更新生词释义：$preview"
        )
    }

    // --- Sentence Grammar Analysis ("句子解析") ---

    fun analyzeSubtitleCue(cue: SubtitleCue, forceRefresh: Boolean = false) {
        val sentence = cue.primaryText.trim()
        if (sentence.isEmpty()) {
            showMessage("该条字幕暂无可解析的英文内容")
            return
        }

        // Pause playback so the learner can read the grammar breakdown comfortably
        pauseForSubtitleEdit()
        sentenceAnalysisJob?.cancel()

        val config = _uiState.value.aiApiConfig
        val cached = if (!forceRefresh) analysisCache.get(sentence) else null
        // Use cache immediately if available (unless AI is now configured and cache was only local fallback)
        if (cached != null && (cached.isAiGenerated || !config.isLlmConfigured)) {
            val mergedResult = if (cached.translation.isBlank() && cue.secondaryText.isNotBlank()) {
                cached.copy(translation = cue.secondaryText.trim())
            } else {
                cached
            }
            _uiState.update {
                it.copy(
                    analyzingCue = cue,
                    isAnalyzingSentence = false,
                    sentenceAnalysisResult = mergedResult,
                    sentenceAnalysisError = null
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                analyzingCue = cue,
                isAnalyzingSentence = true,
                sentenceAnalysisResult = null,
                sentenceAnalysisError = null
            )
        }

        sentenceAnalysisJob = viewModelScope.launch {
            try {
                val result = SentenceAnalysisClient.analyzeSentence(
                    sentence = sentence,
                    existingTranslation = cue.secondaryText,
                    config = config
                )
                analysisCache.put(result)
                _uiState.update {
                    it.copy(
                        isAnalyzingSentence = false,
                        sentenceAnalysisResult = result,
                        sentenceAnalysisError = null
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isAnalyzingSentence = false,
                        sentenceAnalysisError = e.message ?: "句子解析失败，请检查网络或 AI 接口配置"
                    )
                }
            }
        }
    }

    fun reanalyzeCurrentSubtitleCue() {
        val cue = _uiState.value.analyzingCue ?: return
        analyzeSubtitleCue(cue, forceRefresh = true)
    }

    fun saveLlmApiConfig(baseUrl: String, apiKey: String, model: String) {
        val updated = _uiState.value.aiApiConfig.copy(
            llmBaseUrl = baseUrl.trim().ifBlank { AiApiConfig.DEFAULT_LLM_BASE_URL },
            llmApiKey = apiKey.trim(),
            llmModel = model.trim().ifBlank { AiApiConfig.DEFAULT_LLM_MODEL }
        )
        prefs.saveAiApiConfig(updated)
        _uiState.update { it.copy(aiApiConfig = updated) }
        showMessage(
            if (updated.isLlmConfigured) "已保存 AI 解析配置" else "已清除 AI Key，将使用本地基础解析"
        )
        _uiState.value.analyzingCue?.let { cue ->
            analyzeSubtitleCue(cue, forceRefresh = true)
        }
    }

    fun dismissSentenceAnalysis() {
        sentenceAnalysisJob?.cancel()
        sentenceAnalysisJob = null
        _uiState.update {
            it.copy(
                analyzingCue = null,
                isAnalyzingSentence = false,
                sentenceAnalysisError = null
            )
        }
    }

    // --- Shadowing (跟读复读) controls ---

    fun playOriginalCueForShadowing(playUserRecordingAfter: Boolean = false) {
        stopShadowingIfActive()
        val cue = _uiState.value.focusCueForStudy
        if (cue != null) {
            val start = (cue.startMs - _uiState.value.subtitleOffsetMs).coerceAtLeast(0L)
            val end = (cue.endMs - _uiState.value.subtitleOffsetMs).coerceAtLeast(start + 300L)
            singleClipStartMs = start
            singleClipEndMs = end
            singleClipCueIndex = cue.index
            awaitingClipSeek = true
            singleClipArmedAtMs = System.currentTimeMillis()
            playRecordingAfterClip = playUserRecordingAfter
            exoPlayer.seekTo(start)
            exoPlayer.play()
        } else {
            // Fallback: play last 4 seconds
            val now = exoPlayer.currentPosition
            val start = (now - 4000L).coerceAtLeast(0L)
            singleClipStartMs = start
            singleClipEndMs = now.coerceAtLeast(start + 2000L)
            singleClipCueIndex = -1
            awaitingClipSeek = true
            singleClipArmedAtMs = System.currentTimeMillis()
            playRecordingAfterClip = playUserRecordingAfter
            exoPlayer.seekTo(start)
            exoPlayer.play()
        }
    }

    fun startShadowingRecording() {
        singleClipEndMs = null
        awaitingClipSeek = false
        playRecordingAfterClip = false
        if (exoPlayer.isPlaying) exoPlayer.pause()

        val result = shadowingRecorder.startRecording()
        if (result.isFailure) {
            showMessage("启动录音失败：${result.exceptionOrNull()?.localizedMessage ?: "请检查麦克风权限"}")
            return
        }
        _uiState.update {
            it.copy(
                isRecording = true,
                recordingElapsedMs = 0L,
                isPlayingShadowing = false
            )
        }
        recordingTimerJob?.cancel()
        recordingTimerJob = viewModelScope.launch {
            val startedAt = System.currentTimeMillis()
            while (isActive) {
                delay(100L)
                _uiState.update { it.copy(recordingElapsedMs = System.currentTimeMillis() - startedAt) }
            }
        }
    }

    fun stopShadowingRecording() {
        recordingTimerJob?.cancel()
        recordingTimerJob = null
        val hasFile = shadowingRecorder.stopRecording()
        _uiState.update {
            it.copy(
                isRecording = false,
                hasShadowingRecording = hasFile
            )
        }
        if (hasFile) {
            showMessage("跟读录音已保存，可点击「听录音」或「对比」回放")
        }
    }

    fun playShadowingRecording() {
        if (_uiState.value.isRecording) stopShadowingRecording()
        if (exoPlayer.isPlaying) exoPlayer.pause()
        singleClipEndMs = null
        awaitingClipSeek = false
        playRecordingAfterClip = false

        val result = shadowingRecorder.playRecording {
            _uiState.update { it.copy(isPlayingShadowing = false) }
        }
        if (result.isFailure) {
            showMessage("请先点击「跟读录音」录下你的发音")
            return
        }
        _uiState.update { it.copy(isPlayingShadowing = true) }
    }

    fun stopShadowingPlaybackOnly() {
        if (_uiState.value.isPlayingShadowing) {
            shadowingRecorder.stopPlayback()
            _uiState.update { it.copy(isPlayingShadowing = false) }
        }
    }

    private fun stopShadowingIfActive() {
        if (_uiState.value.isRecording) {
            recordingTimerJob?.cancel()
            recordingTimerJob = null
            shadowingRecorder.stopRecording()
        }
        shadowingRecorder.stopPlayback()
        _uiState.update {
            it.copy(
                isRecording = false,
                isPlayingShadowing = false,
                hasShadowingRecording = shadowingRecorder.hasRecording
            )
        }
    }

    private fun startPositionTicker() {
        tickerJob?.cancel()
        tickerJob = viewModelScope.launch {
            while (isActive) {
                delay(40L)
                val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration.takeIf { it != C.TIME_UNSET && it > 0L }
                val state = _uiState.value

                // Check one-shot clip end (for Prev/Next sentence, Replay Current Sentence & Shadowing)
                val clipEnd = singleClipEndMs
                if (clipEnd != null && exoPlayer.isPlaying) {
                    if (awaitingClipSeek) {
                        val seekSettled = pos < clipEnd && pos >= (singleClipStartMs - 600L).coerceAtLeast(0L)
                        val seekTimedOut = System.currentTimeMillis() - singleClipArmedAtMs > 600L
                        if (seekSettled || seekTimedOut) {
                            awaitingClipSeek = false
                        }
                    }
                    if (!awaitingClipSeek && pos >= clipEnd) {
                        singleClipEndMs = null
                        awaitingClipSeek = false
                        exoPlayer.pause()
                        if (singleClipCueIndex >= 0) {
                            pinnedPausedCueIndex = singleClipCueIndex
                            singleClipCueIndex = -1
                        }
                        if (playRecordingAfterClip) {
                            playRecordingAfterClip = false
                            playShadowingRecording()
                        }
                    }
                }

                val cues = state.externalCues
                val activeIdx = if (cues.isNotEmpty()) {
                    when {
                        awaitingClipSeek && singleClipCueIndex in cues.indices -> singleClipCueIndex
                        !exoPlayer.isPlaying && pinnedPausedCueIndex in cues.indices -> pinnedPausedCueIndex
                        else -> SubtitleParser.findActiveCueIndex(cues, pos, state.subtitleOffsetMs)
                    }
                } else {
                    -1
                }

                // Compute currently spoken word index for live word-following highlight
                val activeWordIdx = if (state.wordFollowEnabled && activeIdx in cues.indices) {
                    val cue = cues[activeIdx]
                    val timings = if (cachedWordCue === cue) {
                        cachedWordTimings
                    } else {
                        WordTimingEngine.resolveWordTimings(cue).also {
                            cachedWordCue = cue
                            cachedWordTimings = it
                        }
                    }
                    WordTimingEngine.findActiveWordIndex(timings, pos, state.subtitleOffsetMs)
                } else {
                    -1
                }

                // Enforce A-B segment loop or auto-pause at cue end
                val abStart = state.abLoopStartMs
                val abEnd = state.abLoopEndMs
                if (abStart != null && abEnd != null && exoPlayer.isPlaying) {
                    if (pos >= abEnd) {
                        exoPlayer.seekTo(abStart)
                    }
                } else if (state.autoPauseAfterSentence && exoPlayer.isPlaying && cues.isNotEmpty()) {
                    val prevIdx = state.lastValidCueIndex
                    val prevCue = cues.getOrNull(prevIdx)
                    if (prevCue != null && prevIdx != lastAutoPausedCueIndex) {
                        val endBound = (prevCue.endMs - state.subtitleOffsetMs).coerceAtLeast(prevCue.startMs + 200L)
                        if (pos >= endBound) {
                            lastAutoPausedCueIndex = prevIdx
                            exoPlayer.pause()
                        }
                    }
                }

                _uiState.update { current ->
                    current.copy(
                        currentPositionMs = pos,
                        durationMs = dur ?: current.durationMs,
                        activeCueIndex = activeIdx,
                        lastValidCueIndex = if (activeIdx >= 0) activeIdx else current.lastValidCueIndex,
                        activeWordIndex = activeWordIdx
                    )
                }
            }
        }
    }

    private fun persistCurrentPosition() {
        val video = _uiState.value.video ?: return
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        if (pos > 0L) {
            prefs.savePlaybackPosition(video.id, pos)
        }
    }

    fun showMessage(msg: String) {
        _uiState.update { it.copy(statusMessage = msg) }
        messageClearJob?.cancel()
        messageClearJob = viewModelScope.launch {
            delay(2200L)
            _uiState.update { it.copy(statusMessage = null) }
        }
    }

    override fun onCleared() {
        persistCurrentPosition()
        tickerJob?.cancel()
        recordingTimerJob?.cancel()
        manualTranslateJob?.cancel()
        shadowingRecorder.release()
        if (BackgroundPlaybackService.activeBridge === backgroundBridge) {
            BackgroundPlaybackService.activeBridge = null
        }
        BackgroundPlaybackService.stop(app)
        exoPlayer.removeListener(playerListener)
        exoPlayer.release()
        super.onCleared()
    }
}

internal fun tokenizeSubtitleWords(text: String): List<String> {
    return text.trim()
        .split(Regex("\\s+"))
        .filter { it.isNotEmpty() }
}

internal fun cleanWordForLookup(rawToken: String): String {
    val trimmed = rawToken.trim()
    if (trimmed.isEmpty()) return ""
    val stripped = trimmed.trim { ch ->
        !(ch.isLetterOrDigit() || ch == '\'' || ch == '-' || ch == '’')
    }
    return stripped.ifBlank { trimmed }
}

data class WordHighlightColorPreset(
    val name: String,
    val argb: Long
)

internal val FULLSCREEN_WORD_COLOR_PRESETS: List<WordHighlightColorPreset> = listOf(
    WordHighlightColorPreset("翠绿", 0xFF2FE06FL),
    WordHighlightColorPreset("亮黄", 0xFFFFD54FL),
    WordHighlightColorPreset("天蓝", 0xFF38BDF8L),
    WordHighlightColorPreset("珊瑚橙", 0xFFFF8A4CL),
    WordHighlightColorPreset("樱花粉", 0xFFF472B6L),
    WordHighlightColorPreset("亮紫", 0xFFC084FCL),
    WordHighlightColorPreset("纯白", 0xFFFFFFFFL)
)

internal val SUBTITLE_SELECTION_BG_PRESETS: List<WordHighlightColorPreset> = listOf(
    WordHighlightColorPreset("天蓝", 0xFF38BDF8L),
    WordHighlightColorPreset("翠绿", 0xFF2FE06FL),
    WordHighlightColorPreset("亮黄", 0xFFFFD54FL),
    WordHighlightColorPreset("珊瑚橙", 0xFFFF8A4CL),
    WordHighlightColorPreset("樱花粉", 0xFFF472B6L),
    WordHighlightColorPreset("亮紫", 0xFFC084FCL),
    WordHighlightColorPreset("暖灰", 0xFF94A3B8L)
)

internal fun parseHexColorOrNull(input: String): Long? {
    val cleaned = input.trim().removePrefix("#").uppercase()
    val rgbHex = when (cleaned.length) {
        6 -> cleaned
        8 -> cleaned.substring(2) // ignore user alpha and keep opaque
        else -> return null
    }
    val rgb = rgbHex.toLongOrNull(16) ?: return null
    return 0xFF000000L or (rgb and 0x00FFFFFFL)
}

internal fun formatColorHex(argb: Long): String {
    return String.format("#%06X", argb and 0x00FFFFFFL)
}

internal fun applySubtitleCueEdits(
    cues: List<SubtitleCue>,
    edits: Map<Int, SubtitleCueEdit>
): List<SubtitleCue> {
    if (edits.isEmpty()) return cues
    return cues.map { cue ->
        val edit = edits[cue.index] ?: return@map cue
        val primaryChanged = cue.primaryText != edit.primaryText
        cue.copy(
            primaryText = edit.primaryText,
            secondaryText = edit.secondaryText,
            wordTimings = if (primaryChanged) emptyList() else cue.wordTimings
        )
    }
}

internal fun splitTextAtCursorOrMidpoint(text: String, cursor: Int?): Pair<String, String> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return "" to ""
    if (trimmed.length == 1) return trimmed to ""

    if (cursor != null && cursor in 1 until trimmed.length) {
        val left = trimmed.substring(0, cursor).trim()
        val right = trimmed.substring(cursor).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) {
            return left to right
        }
    }

    val mid = trimmed.length / 2
    val punctChars = setOf(',', '.', '?', '!', ';', '，', '。', '？', '！', '；', '、')

    // Prefer splitting right after punctuation near the middle
    val bestPunct = (1 until trimmed.lastIndex)
        .filter { trimmed[it] in punctChars }
        .minByOrNull { kotlin.math.abs(it - mid) }
    if (bestPunct != null && kotlin.math.abs(bestPunct - mid) <= (trimmed.length / 3).coerceAtLeast(3)) {
        val left = trimmed.substring(0, bestPunct + 1).trim()
        val right = trimmed.substring(bestPunct + 1).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) return left to right
    }

    // Next prefer splitting at whitespace near the middle (ideal for English)
    val bestSpace = (1 until trimmed.lastIndex)
        .filter { trimmed[it].isWhitespace() }
        .minByOrNull { kotlin.math.abs(it - mid) }
    if (bestSpace != null) {
        val left = trimmed.substring(0, bestSpace).trim()
        val right = trimmed.substring(bestSpace + 1).trim()
        if (left.isNotEmpty() && right.isNotEmpty()) return left to right
    }

    // Fallback: exact midpoint (ideal for continuous CJK without punctuation)
    return trimmed.substring(0, mid).trim() to trimmed.substring(mid).trim()
}

internal fun joinMergedSubtitleLines(first: String, second: String): String {
    val a = first.trim()
    val b = second.trim()
    if (a.isEmpty()) return b
    if (b.isEmpty()) return a
    val lastIsCjk = a.last().code in 0x3000..0x9FFF || a.last().code in 0xFF00..0xFFEF
    val firstIsCjk = b.first().code in 0x3000..0x9FFF || b.first().code in 0xFF00..0xFFEF
    return if (lastIsCjk && firstIsCjk) "$a$b" else "$a $b"
}
