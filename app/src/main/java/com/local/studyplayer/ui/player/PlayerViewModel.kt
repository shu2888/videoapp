package com.local.studyplayer.ui.player

import android.app.Application
import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import com.local.studyplayer.StudyPlayerApp
import com.local.studyplayer.data.media.ShadowingRecorder
import com.local.studyplayer.data.media.VolumeBoostAudioProcessor
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.model.EmbeddedSubtitleTrack
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.data.model.VideoItem
import com.local.studyplayer.data.model.WordTiming
import com.local.studyplayer.data.subtitle.AiSubtitleCache
import com.local.studyplayer.data.subtitle.AiSubtitleGenerator
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.subtitle.SubtitleParser
import com.local.studyplayer.data.subtitle.WordTimingEngine
import com.local.studyplayer.service.BackgroundPlaybackBridge
import com.local.studyplayer.service.BackgroundPlaybackService
import com.local.studyplayer.ui.common.FormatUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.charset.StandardCharsets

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
    val playbackSpeed: Float = 1.0f,
    val volumeBoost: Float = VolumeBoostAudioProcessor.DEFAULT_GAIN,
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
    val primarySubtitleSizeSp: Float = 23f,
    val secondarySubtitleSizeSp: Float = 17f,
    val fullscreenSubtitlePosition: Float = 0.72f,
    val fullscreenSubtitleBgAlpha: Float = 0.55f,
    val subtitleOffsetMs: Long = 0L,
    val bookmarkedCueIndices: Set<Int> = emptySet(),

    // AI Speech-to-Subtitle & Baidu Translate state
    val aiApiConfig: AiApiConfig = AiApiConfig(),
    val isGeneratingAiSubtitles: Boolean = false,
    val aiGenerationStatus: String = "",

    // Manual word/sentence translation panel state (Baidu Translate API)
    val manualTranslateInput: String = "",
    val manualTranslateDirection: BaiduTranslateClient.TranslationDirection = BaiduTranslateClient.TranslationDirection.AUTO,
    val isManualTranslating: Boolean = false,
    val manualTranslationResult: BaiduTranslateClient.ManualTranslationResult? = null,
    val manualTranslateError: String? = null,
    val recentTranslations: List<BaiduTranslateClient.ManualTranslationResult> = emptyList(),

    // Study modes
    val activePanel: ActiveStudyPanel = ActiveStudyPanel.NONE,
    val isSingleSentenceLoop: Boolean = false,
    val autoPauseAfterSentence: Boolean = false,
    val autoScrollTranscript: Boolean = true,
    val abLoopStartMs: Long? = null,
    val abLoopEndMs: Long? = null,
    val sleepTimerRemainingSec: Int? = null,

    // Tapped word highlight in scrolling transcript
    val selectedWordCueIndex: Int = -1,
    val selectedWordTokenIndex: Int = -1,
    val selectedWordText: String = "",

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
    private val shadowingRecorder = ShadowingRecorder(application)

    private val initialVolumeBoost = prefs.getVolumeBoost()
    private val volumeBoostProcessor = VolumeBoostAudioProcessor(initialGain = initialVolumeBoost)
    private var loudnessEnhancer: LoudnessEnhancer? = null

    val exoPlayer: ExoPlayer = run {
        val renderersFactory = object : DefaultRenderersFactory(application) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setAudioProcessors(arrayOf(volumeBoostProcessor))
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .build()
            }
        }
        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        ExoPlayer.Builder(application, renderersFactory)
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
            primarySubtitleSizeSp = prefs.getPrimarySubtitleSizeSp(),
            secondarySubtitleSizeSp = prefs.getSecondarySubtitleSizeSp(),
            fullscreenSubtitlePosition = prefs.getFullscreenSubtitlePosition(),
            fullscreenSubtitleBgAlpha = prefs.getFullscreenSubtitleBgAlpha(),
            playbackSpeed = prefs.getPlaybackSpeed(),
            volumeBoost = initialVolumeBoost,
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
    private var aiSubtitleJob: Job? = null
    private var manualTranslateJob: Job? = null
    private var sleepTimerJob: Job? = null

    // Lightweight 1-cue cache so 40ms word-follow polling does zero allocations
    private var cachedWordCue: SubtitleCue? = null
    private var cachedWordTimings: List<WordTiming> = emptyList()

    // One-shot clip playback boundary (used by Replay Current Sentence & Shadowing "听原音")
    private var singleClipEndMs: Long? = null
    private var singleClipCueIndex: Int = -1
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
        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            attachLoudnessEnhancer(audioSessionId)
        }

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
            if (playbackState == Player.STATE_ENDED) {
                val state = _uiState.value
                if (state.isSingleSentenceLoop && state.focusCueForStudy != null) {
                    seekToCue(state.focusCueForStudy!!, autoPlay = true)
                }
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
        exoPlayer.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
        attachLoudnessEnhancer(exoPlayer.audioSessionId)
        startPositionTicker()
    }

    fun openVideo(video: VideoItem, playlist: List<VideoItem>) {
        persistCurrentPosition()
        stopShadowingIfActive()
        aiSubtitleJob?.cancel()
        aiSubtitleJob = null
        singleClipEndMs = null
        singleClipCueIndex = -1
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
                liveEmbeddedPrimary = "",
                liveEmbeddedSecondary = "",
                embeddedTracks = emptyList(),
                subtitleOffsetMs = 0L,
                bookmarkedCueIndices = bookmarks,
                isSingleSentenceLoop = false,
                abLoopStartMs = null,
                abLoopEndMs = null,
                selectedWordCueIndex = -1,
                selectedWordTokenIndex = -1,
                selectedWordText = "",
                isGeneratingAiSubtitles = false,
                aiGenerationStatus = "",
                hasShadowingRecording = shadowingRecorder.hasRecording
            )
        }

        val mediaItem = MediaItem.fromUri(video.uri)
        exoPlayer.setMediaItem(mediaItem)
        exoPlayer.prepare()
        if (savedPos > 2000L && (video.durationMs <= 0L || savedPos < video.durationMs - 3000L)) {
            exoPlayer.seekTo(savedPos)
        }
        exoPlayer.playbackParameters = PlaybackParameters(_uiState.value.playbackSpeed)
        exoPlayer.playWhenReady = true

        // Auto-load matched sidecar subtitle first; otherwise fall back to cached AI bilingual subtitle
        viewModelScope.launch {
            val attachment = video.matchedSubtitle
            if (attachment != null) {
                val cues = repository.loadSubtitleCues(attachment)
                if (cues.isNotEmpty() && _uiState.value.video?.id == video.id) {
                    val label = if (attachment.secondaryName != null) "双外挂字幕" else attachment.primaryName
                    _uiState.update { it.copy(externalCues = cues, subtitleSourceLabel = label) }
                    return@launch
                }
            }
            val cached = withContext(Dispatchers.IO) { AiSubtitleCache.load(app, video) }
            if (!cached.isNullOrEmpty() && _uiState.value.video?.id == video.id) {
                _uiState.update {
                    it.copy(
                        externalCues = cached,
                        subtitleSourceLabel = "AI 双语缓存"
                    )
                }
            }
        }
    }

    fun saveAiApiConfig(config: AiApiConfig) {
        prefs.saveAiApiConfig(config)
        val saved = prefs.getAiApiConfig()
        _uiState.update { it.copy(aiApiConfig = saved) }
        showMessage("AI 接口配置已保存")
    }

    fun generateAiSubtitles() {
        val video = _uiState.value.video ?: return
        val config = _uiState.value.aiApiConfig
        if (!config.isConfigured) {
            showMessage("请先在设置中配置 OpenAI 兼容接口和 API Key")
            return
        }

        aiSubtitleJob?.cancel()
        aiSubtitleJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isGeneratingAiSubtitles = true,
                    aiGenerationStatus = "准备提取音频..."
                )
            }
            try {
                val cues = AiSubtitleGenerator.generateBilingualSubtitles(
                    context = app,
                    videoUri = video.uri,
                    config = config,
                    onProgress = { status ->
                        _uiState.update { it.copy(aiGenerationStatus = status) }
                    }
                )
                withContext(Dispatchers.IO) {
                    AiSubtitleCache.save(app, video, cues)
                }
                if (_uiState.value.video?.id == video.id) {
                    val mode = if (_uiState.value.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN) {
                        SubtitleDisplayMode.BILINGUAL
                    } else {
                        _uiState.value.subtitleDisplayMode
                    }
                    _uiState.update {
                        it.copy(
                            externalCues = cues,
                            subtitleSourceLabel = "AI 双语字幕",
                            subtitleOffsetMs = 0L,
                            liveEmbeddedPrimary = "",
                            liveEmbeddedSecondary = "",
                            subtitleDisplayMode = mode,
                            isGeneratingAiSubtitles = false,
                            aiGenerationStatus = ""
                        )
                    }
                    showMessage("AI 已生成并匹配 ${cues.size} 句双语字幕（已本地缓存）")
                }
            } catch (_: CancellationException) {
                _uiState.update {
                    it.copy(isGeneratingAiSubtitles = false, aiGenerationStatus = "")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isGeneratingAiSubtitles = false, aiGenerationStatus = "")
                }
                showMessage("AI 生成失败：${e.localizedMessage ?: "请检查网络和接口配置"}")
            }
        }
    }

    fun cancelAiSubtitleGeneration() {
        aiSubtitleJob?.cancel()
        aiSubtitleJob = null
        _uiState.update { it.copy(isGeneratingAiSubtitles = false, aiGenerationStatus = "") }
        showMessage("已取消 AI 字幕生成")
    }

    fun exportCurrentSubtitlesToUri(targetUri: Uri) {
        val cues = _uiState.value.externalCues
        if (cues.isEmpty()) {
            showMessage("当前没有可导出的字幕")
            return
        }
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val srt = AiSubtitleCache.toSrtString(cues)
                    app.contentResolver.openOutputStream(targetUri)?.use { os ->
                        os.write(srt.toByteArray(StandardCharsets.UTF_8))
                        os.flush()
                    } ?: error("无法打开写入目标文件")
                }
            }
            if (result.isSuccess) {
                showMessage("字幕已导出为 .srt（共 ${cues.size} 句）")
            } else {
                showMessage("导出失败：${result.exceptionOrNull()?.localizedMessage ?: "未知错误"}")
            }
        }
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
            val (fileName, cues) = repository.loadSubtitleFromUri(uri)
            if (cues.isEmpty()) {
                showMessage("未解析到有效字幕内容（支持 .srt / .vtt / .ass）")
            } else {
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
            showMessage(if (_uiState.value.isSingleSentenceLoop) "重播当前句" else "重播本句（播完自动暂停）")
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
        singleClipEndMs = if (_uiState.value.isSingleSentenceLoop) null else endMs
        singleClipCueIndex = cue.index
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
        val currentIdx = if (state.activeCueIndex >= 0) {
            state.activeCueIndex
        } else {
            SubtitleParser.findNearestCueIndex(state.externalCues, state.currentPositionMs, state.subtitleOffsetMs)
        }
        val targetIdx = (currentIdx - 1).coerceAtLeast(0)
        seekToCue(state.externalCues[targetIdx], autoPlay = true)
    }

    fun nextSentence() {
        val state = _uiState.value
        if (state.externalCues.isEmpty()) {
            seekRelative(5_000L)
            return
        }
        val currentIdx = if (state.activeCueIndex >= 0) {
            state.activeCueIndex
        } else {
            SubtitleParser.findNearestCueIndex(state.externalCues, state.currentPositionMs, state.subtitleOffsetMs)
        }
        val targetIdx = (currentIdx + 1).coerceAtMost(state.externalCues.lastIndex)
        seekToCue(state.externalCues[targetIdx], autoPlay = true)
    }

    fun replayCurrentSentence() {
        val cue = _uiState.value.focusCueForStudy
        if (cue != null) {
            playCueOnceAndPause(cue)
        } else {
            val now = exoPlayer.currentPosition.coerceAtLeast(0L)
            val start = (now - 3_000L).coerceAtLeast(0L)
            singleClipEndMs = now.coerceAtLeast(start + 500L)
            singleClipCueIndex = -1
            pinnedPausedCueIndex = -1
            exoPlayer.seekTo(start)
            exoPlayer.play()
        }
    }

    fun toggleSingleSentenceLoop() {
        val next = !_uiState.value.isSingleSentenceLoop
        _uiState.update {
            it.copy(
                isSingleSentenceLoop = next,
                autoPauseAfterSentence = if (next) false else it.autoPauseAfterSentence,
                abLoopStartMs = if (next) null else it.abLoopStartMs,
                abLoopEndMs = if (next) null else it.abLoopEndMs
            )
        }
        if (next) {
            val cue = _uiState.value.focusCueForStudy
            if (cue != null) {
                seekToCue(cue, autoPlay = true)
                showMessage("已开启单句循环")
            } else {
                showMessage("需加载外挂字幕后才能单句循环")
                _uiState.update { it.copy(isSingleSentenceLoop = false) }
            }
        } else {
            showMessage("已关闭单句循环")
        }
    }

    fun toggleAutoPauseAfterSentence() {
        val next = !_uiState.value.autoPauseAfterSentence
        lastAutoPausedCueIndex = -1
        _uiState.update {
            it.copy(
                autoPauseAfterSentence = next,
                isSingleSentenceLoop = if (next) false else it.isSingleSentenceLoop
            )
        }
        showMessage(if (next) "已开启句末自动暂停" else "已关闭句末自动暂停")
    }

    fun setPlaybackSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        exoPlayer.playbackParameters = PlaybackParameters(clamped)
        prefs.savePlaybackSpeed(clamped)
        _uiState.update { it.copy(playbackSpeed = clamped) }
    }

    fun cyclePlaybackSpeed() {
        val presets = listOf(0.5f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f, 2.0f)
        val current = _uiState.value.playbackSpeed
        val next = presets.firstOrNull { it > current + 0.03f } ?: presets.first()
        setPlaybackSpeed(next)
        showMessage("播放倍速：${FormatUtils.formatSpeed(next)}")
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
                        isSingleSentenceLoop = false,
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
                            isSingleSentenceLoop = false,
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

    fun cycleSleepTimer() {
        val currentSec = _uiState.value.sleepTimerRemainingSec
        val nextMinutes = when {
            currentSec == null -> 10
            currentSec <= 10 * 60 -> 20
            currentSec <= 20 * 60 -> 30
            currentSec <= 30 * 60 -> 60
            else -> null
        }
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (nextMinutes == null) {
            _uiState.update { it.copy(sleepTimerRemainingSec = null) }
            showMessage("已关闭定时暂停")
            return
        }
        val totalSec = nextMinutes * 60
        _uiState.update { it.copy(sleepTimerRemainingSec = totalSec) }
        showMessage("已开启定时暂停：$nextMinutes 分钟后自动暂停")
        sleepTimerJob = viewModelScope.launch {
            var remaining = totalSec
            while (isActive && remaining > 0) {
                delay(1000L)
                remaining -= 1
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (isActive) {
                _uiState.update { it.copy(sleepTimerRemainingSec = null) }
                if (exoPlayer.isPlaying) {
                    exoPlayer.pause()
                }
                showMessage("定时时间到，已自动暂停播放")
            }
        }
    }

    fun toggleAutoScrollTranscript() {
        val next = !_uiState.value.autoScrollTranscript
        _uiState.update { it.copy(autoScrollTranscript = next) }
        showMessage(if (next) "已开启字幕自动跟随" else "已暂停字幕自动跟随")
    }

    fun selectWordAndTranslate(cueIndex: Int, tokenIndex: Int, rawToken: String) {
        val cleaned = cleanWordForLookup(rawToken)
        if (cleaned.isBlank()) return
        _uiState.update {
            it.copy(
                selectedWordCueIndex = cueIndex,
                selectedWordTokenIndex = tokenIndex,
                selectedWordText = cleaned,
                manualTranslateInput = cleaned,
                manualTranslateError = null
            )
        }
        if (_uiState.value.aiApiConfig.isBaiduTranslateConfigured) {
            submitManualTranslation()
        }
    }

    fun clearSelectedWord() {
        if (_uiState.value.selectedWordCueIndex != -1) {
            _uiState.update {
                it.copy(
                    selectedWordCueIndex = -1,
                    selectedWordTokenIndex = -1,
                    selectedWordText = ""
                )
            }
        }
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

    fun setVolumeBoost(boost: Float) {
        val clamped = boost.coerceIn(VolumeBoostAudioProcessor.MIN_GAIN, VolumeBoostAudioProcessor.MAX_GAIN)
        volumeBoostProcessor.gainFactor = clamped
        exoPlayer.volume = 1.0f
        applyLoudnessGain(clamped)
        prefs.saveVolumeBoost(clamped)
        _uiState.update { it.copy(volumeBoost = clamped) }
        showMessage("音量增强：${(clamped * 100).toInt()}%")
    }

    fun cycleVolumeBoost() {
        val levels = listOf(1.0f, 1.5f, 2.0f, 3.0f, 4.0f)
        val current = _uiState.value.volumeBoost
        val next = levels.firstOrNull { it > current + 0.05f } ?: levels.first()
        setVolumeBoost(next)
    }

    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId <= 0) return
        releaseLoudnessEnhancer()
        runCatching {
            val enhancer = LoudnessEnhancer(audioSessionId)
            loudnessEnhancer = enhancer
            applyLoudnessGain(_uiState.value.volumeBoost)
        }
    }

    private fun applyLoudnessGain(boost: Float) {
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            // Extra gentle hardware loudness assist on top of PCM gain
            val targetGainMb = when {
                boost >= 3.9f -> 900
                boost >= 2.9f -> 650
                boost >= 1.9f -> 400
                boost >= 1.4f -> 200
                else -> 0
            }
            enhancer.setTargetGain(targetGainMb)
            enhancer.enabled = targetGainMb > 0
        }
    }

    private fun releaseLoudnessEnhancer() {
        loudnessEnhancer?.let { enhancer ->
            runCatching { enhancer.enabled = false }
            runCatching { enhancer.release() }
        }
        loudnessEnhancer = null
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

    fun setPrimarySubtitleSizeSp(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(14f, 36f)
        prefs.savePrimarySubtitleSizeSp(clamped)
        _uiState.update { it.copy(primarySubtitleSizeSp = clamped) }
    }

    fun setSecondarySubtitleSizeSp(sizeSp: Float) {
        val clamped = sizeSp.coerceIn(12f, 28f)
        prefs.saveSecondarySubtitleSizeSp(clamped)
        _uiState.update { it.copy(secondarySubtitleSizeSp = clamped) }
    }

    fun applySubtitleSizePreset(primarySp: Float, secondarySp: Float) {
        val clampedPrimary = primarySp.coerceIn(14f, 36f)
        val clampedSecondary = secondarySp.coerceIn(12f, 28f)
        prefs.savePrimarySubtitleSizeSp(clampedPrimary)
        prefs.saveSecondarySubtitleSizeSp(clampedSecondary)
        _uiState.update {
            it.copy(
                primarySubtitleSizeSp = clampedPrimary,
                secondarySubtitleSizeSp = clampedSecondary
            )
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

    // --- Manual Word/Sentence Translation controls (Baidu Translate API) ---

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

    // --- Shadowing (跟读复读) controls ---

    fun playOriginalCueForShadowing(playUserRecordingAfter: Boolean = false) {
        stopShadowingIfActive()
        val cue = _uiState.value.focusCueForStudy
        if (cue != null) {
            val start = (cue.startMs - _uiState.value.subtitleOffsetMs).coerceAtLeast(0L)
            val end = (cue.endMs - _uiState.value.subtitleOffsetMs).coerceAtLeast(start + 300L)
            singleClipEndMs = end
            playRecordingAfterClip = playUserRecordingAfter
            exoPlayer.seekTo(start)
            exoPlayer.play()
        } else {
            // Fallback: play last 4 seconds
            val now = exoPlayer.currentPosition
            val start = (now - 4000L).coerceAtLeast(0L)
            singleClipEndMs = now.coerceAtLeast(start + 2000L)
            playRecordingAfterClip = playUserRecordingAfter
            exoPlayer.seekTo(start)
            exoPlayer.play()
        }
    }

    fun startShadowingRecording() {
        singleClipEndMs = null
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

                // Check one-shot clip end (for Replay Current Sentence & Shadowing original clip playback)
                val clipEnd = singleClipEndMs
                if (clipEnd != null && exoPlayer.isPlaying && pos >= clipEnd) {
                    singleClipEndMs = null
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

                val cues = state.externalCues
                val activeIdx = if (cues.isNotEmpty()) {
                    if (!exoPlayer.isPlaying && pinnedPausedCueIndex in cues.indices) {
                        pinnedPausedCueIndex
                    } else {
                        SubtitleParser.findActiveCueIndex(cues, pos, state.subtitleOffsetMs)
                    }
                } else {
                    -1
                }

                // Compute currently spoken word index for live green-box word following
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

                // Enforce A-B segment loop, single sentence loop, or auto-pause at cue end
                val abStart = state.abLoopStartMs
                val abEnd = state.abLoopEndMs
                if (abStart != null && abEnd != null && exoPlayer.isPlaying) {
                    if (pos >= abEnd) {
                        exoPlayer.seekTo(abStart)
                    }
                } else if (state.isSingleSentenceLoop && exoPlayer.isPlaying && cues.isNotEmpty()) {
                    val loopCue = state.focusCueForStudy
                    if (loopCue != null) {
                        val endBound = (loopCue.endMs - state.subtitleOffsetMs).coerceAtLeast(loopCue.startMs + 200L)
                        if (pos >= endBound) {
                            val startBound = (loopCue.startMs - state.subtitleOffsetMs).coerceAtLeast(0L)
                            exoPlayer.seekTo(startBound)
                        }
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

                val shouldClearStaleManualWord = exoPlayer.isPlaying &&
                    state.selectedWordCueIndex >= 0 &&
                    activeIdx >= 0 &&
                    activeIdx != state.selectedWordCueIndex

                _uiState.update { current ->
                    current.copy(
                        currentPositionMs = pos,
                        durationMs = dur ?: current.durationMs,
                        activeCueIndex = activeIdx,
                        lastValidCueIndex = if (activeIdx >= 0) activeIdx else current.lastValidCueIndex,
                        activeWordIndex = activeWordIdx,
                        selectedWordCueIndex = if (shouldClearStaleManualWord) -1 else current.selectedWordCueIndex,
                        selectedWordTokenIndex = if (shouldClearStaleManualWord) -1 else current.selectedWordTokenIndex,
                        selectedWordText = if (shouldClearStaleManualWord) "" else current.selectedWordText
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
        aiSubtitleJob?.cancel()
        manualTranslateJob?.cancel()
        sleepTimerJob?.cancel()
        shadowingRecorder.release()
        releaseLoudnessEnhancer()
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
