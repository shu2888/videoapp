package com.local.studyplayer.ui.player

import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal data class TranscriptPalette(
    val canvasBg: Color,
    val activeCueBg: Color,
    val primaryGreen: Color,
    val wordBorderGreen: Color,
    val wordHighlightFill: Color,
    val primaryText: Color,
    val secondaryText: Color,
    val inactiveText: Color,
    val inactiveSecondaryText: Color,
    val iconInactive: Color,
    val iconDark: Color,
    val trackInactive: Color,
    val timeText: Color,
    val controlMain: Color,
    val surfaceSoft: Color,
    val chipBg: Color,
    val divider: Color
) {
    companion object {
        val Light = TranscriptPalette(
            canvasBg = Color(0xFFFFFFFF),
            activeCueBg = Color(0xFFEBFFF2),
            primaryGreen = Color(0xFF14C656),
            wordBorderGreen = Color(0xFF22C55E),
            wordHighlightFill = Color(0x1822C55E),
            primaryText = Color(0xFF1C2026),
            secondaryText = Color(0xFF606873),
            inactiveText = Color(0xFF23272E),
            inactiveSecondaryText = Color(0xFF8C94A0),
            iconInactive = Color(0xFFB5BCC6),
            iconDark = Color(0xFF4B525C),
            trackInactive = Color(0xFFE6EBEF),
            timeText = Color(0xFF7B838E),
            controlMain = Color(0xFF1A1D21),
            surfaceSoft = Color(0xFFF5F7F9),
            chipBg = Color(0xFFFFFFFF),
            divider = Color(0xFFECEFF3)
        )

        // Matches the dark-slate + deep forest-green card + crisp green word-box reference screenshot
        val Dark = TranscriptPalette(
            canvasBg = Color(0xFF2B2E36),
            activeCueBg = Color(0xFF27523A),
            primaryGreen = Color(0xFF24D164),
            wordBorderGreen = Color(0xFF2FE06F),
            wordHighlightFill = Color(0x302FE06F),
            primaryText = Color(0xFFFFFFFF),
            secondaryText = Color(0xFFB4C5BB),
            inactiveText = Color(0xFFD5D9E0),
            inactiveSecondaryText = Color(0xFF8B929E),
            iconInactive = Color(0xFF7D8593),
            iconDark = Color(0xFFC9CFD9),
            trackInactive = Color(0xFF424753),
            timeText = Color(0xFF9AA2B0),
            controlMain = Color(0xFFF2F4F7),
            surfaceSoft = Color(0xFF23262D),
            chipBg = Color(0xFF323640),
            divider = Color(0xFF3A3F4B)
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun TranscriptStudyPortraitLayout(
    viewModel: PlayerViewModel,
    uiState: PlayerUiState,
    displayPrimary: String,
    displaySecondary: String,
    showOverlay: Boolean,
    onToggleOverlay: () -> Unit,
    onBack: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenMore: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onPickSubtitle: () -> Unit,
    onGenerateAiSubtitles: () -> Unit,
    onToggleShadowingRecord: () -> Unit
) {
    val palette = if (uiState.playerDarkTheme) TranscriptPalette.Dark else TranscriptPalette.Light

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.canvasBg)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
        ) {
            // 1. Black status bar band seamlessly attached to the top of the 16:9 video
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black)
                    .statusBarsPadding()
            )

            // 2. Full-width 16:9 edge-to-edge video viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onToggleOverlay
                    )
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = viewModel.exoPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            subtitleView?.visibility = View.GONE
                        }
                    },
                    update = { playerView ->
                        if (playerView.player !== viewModel.exoPlayer) {
                            playerView.player = viewModel.exoPlayer
                        }
                        playerView.keepScreenOn = uiState.isPlaying
                        playerView.subtitleView?.visibility = View.GONE
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Always-visible subtle back chevron on top-left (matches reference screenshot)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 6.dp, top = 6.dp)
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.28f), Color.Transparent)
                            )
                        )
                        .clickable(onClick = onBack),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(30.dp)
                    )
                }

                // Minimal translucent quick actions on video when tapped or paused
                androidx.compose.animation.AnimatedVisibility(
                    visible = showOverlay || !uiState.isPlaying,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 8.dp, end = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            VideoMiniIconBadge(
                                icon = if (uiState.playerDarkTheme) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                                contentDescription = if (uiState.playerDarkTheme) "切换浅色主题" else "切换深色主题",
                                tint = Color.White,
                                onClick = { viewModel.setPlayerDarkTheme(!uiState.playerDarkTheme) }
                            )
                            VideoMiniIconBadge(
                                icon = if (uiState.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = "收藏",
                                tint = if (uiState.isFavorite) AppColors.FavoriteRed else Color.White,
                                onClick = viewModel::toggleFavorite
                            )
                            VideoMiniIconBadge(
                                icon = Icons.Outlined.Translate,
                                contentDescription = "百度翻译",
                                tint = Color.White,
                                onClick = onOpenTranslate
                            )
                            VideoMiniIconBadge(
                                icon = Icons.Rounded.Fullscreen,
                                contentDescription = "全屏播放",
                                tint = Color.White,
                                onClick = onToggleFullscreen
                            )
                        }
                    }
                }

                if (uiState.isBuffering) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.5.dp,
                        modifier = Modifier
                            .size(34.dp)
                            .align(Alignment.Center)
                    )
                }
            }

            // 3. Synced Scrolling Transcript Stream with Live Word-by-Word Green Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(palette.canvasBg)
            ) {
                SyncedTranscriptStage(
                    uiState = uiState,
                    palette = palette,
                    displayPrimary = displayPrimary,
                    displaySecondary = displaySecondary,
                    onCueClick = { cue, isActive ->
                        viewModel.clearSelectedWord()
                        if (isActive) {
                            viewModel.restartCurrentSentenceOrVideo()
                        } else {
                            viewModel.seekToCue(cue, autoPlay = true)
                        }
                    },
                    onWordClick = { cueIndex, tokenIndex, rawToken ->
                        viewModel.selectWordAndTranslate(cueIndex, tokenIndex, rawToken)
                        onOpenTranslate()
                    },
                    onPickSubtitle = onPickSubtitle,
                    onGenerateAiSubtitles = onGenerateAiSubtitles,
                    onCancelAiGeneration = viewModel::cancelAiSubtitleGeneration,
                    onRestoreSubtitles = viewModel::toggleSubtitlesVisible
                )
            }

            // 4. Optional Inline Study Panels (Sentence Study / Shadowing)
            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY) {
                val activeCueIdx = uiState.focusCueForStudy?.index ?: -1
                val isBookmarked = activeCueIdx in uiState.bookmarkedCueIndices
                ThemedSentenceStudyStrip(
                    uiState = uiState,
                    palette = palette,
                    isBookmarked = isBookmarked,
                    onPrevSentence = viewModel::previousSentence,
                    onReplaySentence = viewModel::restartCurrentSentenceOrVideo,
                    onToggleBookmark = {
                        if (activeCueIdx >= 0) viewModel.toggleCueBookmark(activeCueIdx)
                    },
                    onOpenTranslate = onOpenTranslate,
                    onOpenTranscript = onOpenTranscript,
                    onToggleAutoPause = viewModel::toggleAutoPauseAfterSentence,
                    onToggleAutoScroll = viewModel::toggleAutoScrollTranscript,
                    onToggleWordFollow = { viewModel.setWordFollowEnabled(!uiState.wordFollowEnabled) },
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SHADOWING) {
                ThemedShadowingStrip(
                    uiState = uiState,
                    palette = palette,
                    onPlayOriginal = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = false) },
                    onToggleRecord = onToggleShadowingRecord,
                    onPlayMine = viewModel::playShadowingRecording,
                    onCompareBoth = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = true) },
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            // 5. Screenshot-Exact 3-Row Bottom Control Dock
            ThemedBottomStudyDock(
                uiState = uiState,
                palette = palette,
                onCycleSleepTimer = viewModel::cycleSleepTimer,
                onAbLoopTap = viewModel::handleAbLoopTap,
                onToggleSentenceStudy = { viewModel.toggleStudyPanel(ActiveStudyPanel.SENTENCE_STUDY) },
                onToggleSubtitlesVisible = viewModel::toggleSubtitlesVisible,
                onCycleSpeed = viewModel::cyclePlaybackSpeed,
                onCycleSubtitleMode = viewModel::cycleSubtitleDisplayMode,
                onOpenMore = onOpenMore,
                onSeekTo = viewModel::seekTo,
                onToggleSingleLoop = viewModel::toggleSingleSentenceLoop,
                onPrevSentence = viewModel::previousSentence,
                onSeekBack5s = { viewModel.seekRelative(-5_000L) },
                onTogglePlayPause = viewModel::togglePlayPause,
                onNextSentence = viewModel::nextSentence,
                onSeekForward5s = { viewModel.seekRelative(5_000L) },
                onToggleShadowing = { viewModel.toggleStudyPanel(ActiveStudyPanel.SHADOWING) }
            )
        }

        // Transient status toast pill
        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp)
        ) {
            uiState.statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE01C2026))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoMiniIconBadge(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun SyncedTranscriptStage(
    uiState: PlayerUiState,
    palette: TranscriptPalette,
    displayPrimary: String,
    displaySecondary: String,
    onCueClick: (SubtitleCue, Boolean) -> Unit,
    onWordClick: (cueIndex: Int, tokenIndex: Int, rawToken: String) -> Unit,
    onPickSubtitle: () -> Unit,
    onGenerateAiSubtitles: () -> Unit,
    onCancelAiGeneration: () -> Unit,
    onRestoreSubtitles: () -> Unit
) {
    val listState = rememberLazyListState()
    val activeIdx = uiState.activeCueIndex.takeIf { it >= 0 } ?: uiState.lastValidCueIndex

    // Smoothly keep the currently spoken sentence anchored near the top just like the reference screenshot
    LaunchedEffect(activeIdx, uiState.autoScrollTranscript, uiState.externalCues.size) {
        if (uiState.autoScrollTranscript && activeIdx in uiState.externalCues.indices) {
            listState.animateScrollToItem(index = activeIdx, scrollOffset = 0)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.isGeneratingAiSubtitles) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.activeCueBg)
                    .border(1.dp, palette.primaryGreen.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = palette.primaryGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = uiState.aiGenerationStatus.ifBlank { "AI 正在生成双语字幕..." },
                    color = palette.primaryText,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "取消",
                    color = palette.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(palette.chipBg)
                        .border(1.dp, palette.divider, RoundedCornerShape(8.dp))
                        .clickable(onClick = onCancelAiGeneration)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        when {
            uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "字幕已隐藏（盲听模式）",
                            color = palette.secondaryText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "点击显示双语字幕",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(palette.primaryGreen)
                                .clickable(onClick = onRestoreSubtitles)
                                .padding(horizontal = 18.dp, vertical = 9.dp)
                        )
                    }
                }
            }

            uiState.externalCues.isNotEmpty() -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = uiState.externalCues,
                        key = { it.index }
                    ) { cue ->
                        val isActive = cue.index == activeIdx
                        val manualToken = if (uiState.selectedWordCueIndex == cue.index) {
                            uiState.selectedWordTokenIndex
                        } else {
                            -1
                        }
                        val spokenToken = if (isActive && uiState.activeCueIndex == cue.index && uiState.wordFollowEnabled) {
                            uiState.activeWordIndex
                        } else {
                            -1
                        }
                        // Manual lookup takes priority while viewing translation; otherwise live spoken word box tracks audio
                        val highlightedTokenIndex = if (manualToken >= 0) manualToken else spokenToken

                        TranscriptCueCard(
                            cue = cue,
                            isActive = isActive,
                            palette = palette,
                            mode = uiState.subtitleDisplayMode,
                            primarySizeSp = uiState.primarySubtitleSizeSp,
                            secondarySizeSp = uiState.secondarySubtitleSizeSp,
                            highlightedTokenIndex = highlightedTokenIndex,
                            onCardClick = { onCueClick(cue, isActive) },
                            onWordClick = { tokenIdx, token ->
                                onWordClick(cue.index, tokenIdx, token)
                            }
                        )
                    }
                }
            }

            displayPrimary.isNotBlank() || displaySecondary.isNotBlank() -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = 12.dp)
                ) {
                    val liveCue = SubtitleCue(
                        index = 0,
                        startMs = uiState.currentPositionMs,
                        endMs = uiState.currentPositionMs + 1000L,
                        primaryText = displayPrimary,
                        secondaryText = displaySecondary
                    )
                    TranscriptCueCard(
                        cue = liveCue,
                        isActive = true,
                        palette = palette,
                        mode = uiState.subtitleDisplayMode,
                        primarySizeSp = uiState.primarySubtitleSizeSp,
                        secondarySizeSp = uiState.secondarySubtitleSizeSp,
                        highlightedTokenIndex = if (uiState.selectedWordCueIndex == 0) {
                            uiState.selectedWordTokenIndex
                        } else {
                            -1
                        },
                        onCardClick = { onCueClick(liveCue, true) },
                        onWordClick = { tokenIdx, token ->
                            onWordClick(0, tokenIdx, token)
                        }
                    )
                }
            }

            !uiState.hasExternalSubtitles && uiState.embeddedTracks.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "当前视频未检测到同目录外挂字幕",
                            color = palette.secondaryText,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (!uiState.isGeneratingAiSubtitles) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(palette.primaryGreen)
                                    .clickable(onClick = onGenerateAiSubtitles)
                                    .padding(horizontal = 18.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(17.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "AI 语音识别翻译中文并匹配字幕",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .background(palette.surfaceSoft)
                                .border(1.dp, palette.divider, RoundedCornerShape(22.dp))
                                .clickable(onClick = onPickSubtitle)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = null,
                                tint = palette.primaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "手动加载字幕 (.srt / .vtt / .ass)",
                                color = palette.primaryText,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }

            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "等待台词出现…",
                        color = palette.inactiveSecondaryText,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TranscriptCueCard(
    cue: SubtitleCue,
    isActive: Boolean,
    palette: TranscriptPalette,
    mode: SubtitleDisplayMode,
    primarySizeSp: Float,
    secondarySizeSp: Float,
    highlightedTokenIndex: Int,
    onCardClick: () -> Unit,
    onWordClick: (tokenIndex: Int, rawToken: String) -> Unit
) {
    val showPrimary = when (mode) {
        SubtitleDisplayMode.BILINGUAL -> cue.primaryText.isNotBlank()
        SubtitleDisplayMode.ENGLISH_ONLY -> cue.primaryText.isNotBlank()
        SubtitleDisplayMode.CHINESE_ONLY -> cue.secondaryText.isBlank() && cue.primaryText.isNotBlank()
        SubtitleDisplayMode.HIDDEN -> false
    }
    val showSecondary = when (mode) {
        SubtitleDisplayMode.BILINGUAL -> cue.secondaryText.isNotBlank()
        SubtitleDisplayMode.CHINESE_ONLY -> cue.secondaryText.isNotBlank()
        SubtitleDisplayMode.ENGLISH_ONLY -> false
        SubtitleDisplayMode.HIDDEN -> false
    }

    val cardBg = if (isActive) palette.activeCueBg else Color.Transparent
    val primaryColor = if (isActive) palette.primaryText else palette.inactiveText
    val secondaryColor = if (isActive) palette.secondaryText else palette.inactiveSecondaryText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .clickable(onClick = onCardClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showPrimary) {
            val tokens = remember(cue.primaryText) { tokenizeSubtitleWords(cue.primaryText) }
            if (tokens.size > 1) {
                // Every token keeps identical fixed padding + 1.6dp border width so the live green box
                // moves smoothly from word to word with ZERO layout shift or reflow jitter.
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(0.5.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    tokens.forEachIndexed { tokenIdx, token ->
                        val isHighlighted = tokenIdx == highlightedTokenIndex
                        val borderColor = if (isHighlighted) palette.wordBorderGreen else Color.Transparent
                        val fillColor = if (isHighlighted) palette.wordHighlightFill else Color.Transparent

                        Text(
                            text = token,
                            color = primaryColor,
                            fontSize = primarySizeSp.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (primarySizeSp * 1.26f).sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = 1.6.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .background(fillColor)
                                .clickable { onWordClick(tokenIdx, token) }
                                .padding(horizontal = 3.5.dp, vertical = 1.dp)
                        )
                    }
                }
            } else {
                val singleHighlighted = highlightedTokenIndex == 0
                Text(
                    text = cue.primaryText,
                    color = primaryColor,
                    fontSize = primarySizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (primarySizeSp * 1.36f).sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            width = 1.6.dp,
                            color = if (singleHighlighted) palette.wordBorderGreen else Color.Transparent,
                            shape = RoundedCornerShape(6.dp)
                        )
                        .background(if (singleHighlighted) palette.wordHighlightFill else Color.Transparent)
                        .clickable { onWordClick(0, cue.primaryText) }
                        .padding(horizontal = 3.5.dp, vertical = 1.dp)
                )
            }
        }

        if (showSecondary) {
            Text(
                text = cue.secondaryText,
                color = secondaryColor,
                fontSize = secondarySizeSp.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = (secondarySizeSp * 1.48f).sp,
                modifier = Modifier.padding(horizontal = 3.5.dp)
            )
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ThemedBottomStudyDock(
    uiState: PlayerUiState,
    palette: TranscriptPalette,
    onCycleSleepTimer: () -> Unit,
    onAbLoopTap: () -> Unit,
    onToggleSentenceStudy: () -> Unit,
    onToggleSubtitlesVisible: () -> Unit,
    onCycleSpeed: () -> Unit,
    onCycleSubtitleMode: () -> Unit,
    onOpenMore: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onToggleSingleLoop: () -> Unit,
    onPrevSentence: () -> Unit,
    onSeekBack5s: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNextSentence: () -> Unit,
    onSeekForward5s: () -> Unit,
    onToggleShadowing: () -> Unit
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }
    val duration = uiState.durationMs.coerceAtLeast(1L)
    val shownMs = if (isDraggingSlider) (sliderPos * duration).toLong() else uiState.currentPositionMs

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.canvasBg)
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        // Row 1: 7-Icon Quick Study Toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarIconSlot(onClick = onCycleSleepTimer) {
                SleepTimerToolbarIcon(remainingSec = uiState.sleepTimerRemainingSec, palette = palette)
            }

            ToolbarIconSlot(onClick = onAbLoopTap) {
                AbLoopToolbarIcon(
                    hasA = uiState.abLoopStartMs != null,
                    hasB = uiState.abLoopEndMs != null,
                    palette = palette
                )
            }

            ToolbarIconSlot(onClick = onToggleSentenceStudy) {
                TranscriptFollowToolbarIcon(
                    active = uiState.autoScrollTranscript ||
                        uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY ||
                        uiState.autoPauseAfterSentence,
                    palette = palette
                )
            }

            ToolbarIconSlot(onClick = onToggleSubtitlesVisible) {
                SubtitleMaskToolbarIcon(
                    masked = uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN,
                    palette = palette
                )
            }

            ToolbarIconSlot(onClick = onCycleSpeed) {
                val speedNumber = if (uiState.playbackSpeed % 1f == 0f) {
                    String.format(Locale.US, "%.1f", uiState.playbackSpeed)
                } else {
                    String.format(Locale.US, "%.2f", uiState.playbackSpeed).trimEnd('0')
                }
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold)) {
                            append(speedNumber)
                        }
                        withStyle(SpanStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold)) {
                            append("x")
                        }
                    },
                    color = palette.primaryGreen
                )
            }

            ToolbarIconSlot(onClick = onCycleSubtitleMode) {
                BilingualToolbarIcon(mode = uiState.subtitleDisplayMode, palette = palette)
            }

            ToolbarIconSlot(onClick = onOpenMore) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多设置",
                    tint = palette.iconDark,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Row 2: Green Progress Slider + Timestamps directly below
        GreenStudySlider(
            value = if (isDraggingSlider) {
                sliderPos
            } else {
                (uiState.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
            },
            abStartFraction = uiState.abLoopStartMs?.let { (it.toFloat() / duration.toFloat()).coerceIn(0f, 1f) },
            abEndFraction = uiState.abLoopEndMs?.let { (it.toFloat() / duration.toFloat()).coerceIn(0f, 1f) },
            palette = palette,
            onValueChange = { fraction ->
                isDraggingSlider = true
                sliderPos = fraction
            },
            onValueChangeFinished = {
                isDraggingSlider = false
                onSeekTo((sliderPos * duration).toLong())
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = FormatUtils.formatDuration(shownMs),
                color = palette.timeText,
                fontSize = 12.sp
            )
            Text(
                text = FormatUtils.formatDuration(uiState.durationMs),
                color = palette.timeText,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Row 3: 5-Button Transport Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSingleLoop),
                contentAlignment = Alignment.Center
            ) {
                SingleSentenceLoopIcon(active = uiState.isSingleSentenceLoop, palette = palette)
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onPrevSentence,
                        onLongClick = onSeekBack5s
                    ),
                contentAlignment = Alignment.Center
            ) {
                CircularSentenceStepIcon(isNext = false, color = palette.controlMain)
            }

            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isPlaying) {
                    BoldPauseBarsIcon(color = palette.controlMain)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "播放",
                        tint = palette.controlMain,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = onNextSentence,
                        onLongClick = onSeekForward5s
                    ),
                contentAlignment = Alignment.Center
            ) {
                CircularSentenceStepIcon(isNext = true, color = palette.controlMain)
            }

            val micBg = when {
                uiState.isRecording -> AppColors.RecordingRed
                uiState.activePanel == ActiveStudyPanel.SHADOWING -> Color(0xFF0EA647)
                else -> palette.primaryGreen
            }
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(micBg)
                    .clickable(onClick = onToggleShadowing),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic,
                    contentDescription = "跟读录音",
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolbarIconSlot(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Box(
        modifier = Modifier
            .size(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        content()
    }
}

@Composable
private fun SleepTimerToolbarIcon(remainingSec: Int?, palette: TranscriptPalette) {
    val tint = if (remainingSec != null) palette.primaryGreen else palette.iconInactive
    if (remainingSec != null) {
        val mins = ((remainingSec + 59) / 60).coerceAtLeast(1)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
                imageVector = Icons.Outlined.Alarm,
                contentDescription = "定时暂停",
                tint = tint,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "${mins}m",
                color = tint,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 10.sp
            )
        }
    } else {
        Icon(
            imageVector = Icons.Outlined.Alarm,
            contentDescription = "定时暂停",
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun AbLoopToolbarIcon(hasA: Boolean, hasB: Boolean, palette: TranscriptPalette) {
    val tint = if (hasA || hasB) palette.primaryGreen else palette.iconInactive
    Box(
        modifier = Modifier.size(26.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "A",
            color = tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 2.dp, top = 1.dp)
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = tint,
                start = Offset(size.width * 0.56f, size.height * 0.28f),
                end = Offset(size.width * 0.80f, size.height * 0.34f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawLine(
                color = tint,
                start = Offset(size.width * 0.22f, size.height * 0.68f),
                end = Offset(size.width * 0.44f, size.height * 0.74f),
                strokeWidth = 1.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            if (hasA && !hasB) {
                drawCircle(
                    color = tint,
                    radius = 2.2.dp.toPx(),
                    center = Offset(size.width * 0.84f, size.height * 0.16f)
                )
            }
        }
        Text(
            text = "B",
            color = if (hasB) palette.primaryGreen else tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 2.dp, bottom = 1.dp)
        )
    }
}

@Composable
private fun TranscriptFollowToolbarIcon(active: Boolean, palette: TranscriptPalette) {
    val tint = if (active) palette.primaryGreen else palette.iconInactive
    Canvas(modifier = Modifier.size(22.dp)) {
        val sw = 1.8.dp.toPx()
        val inset = 2.dp.toPx()
        val w = size.width - inset * 2
        val h = size.height - inset * 2
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset + 1.dp.toPx()),
            size = Size(w, h - 2.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        val lineLeft = inset + 4.dp.toPx()
        val lineRight = size.width - inset - 4.dp.toPx()
        val y1 = size.height * 0.36f
        val y2 = size.height * 0.52f
        val y3 = size.height * 0.68f
        drawLine(tint, Offset(lineLeft, y1), Offset(lineRight, y1), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(lineLeft, y2), Offset(lineRight, y2), strokeWidth = sw, cap = StrokeCap.Round)
        drawLine(tint, Offset(lineLeft, y3), Offset(lineRight - 3.dp.toPx(), y3), strokeWidth = sw, cap = StrokeCap.Round)
    }
}

@Composable
private fun SubtitleMaskToolbarIcon(masked: Boolean, palette: TranscriptPalette) {
    val tint = if (masked) palette.primaryGreen else palette.iconInactive
    Canvas(modifier = Modifier.size(22.dp)) {
        val sw = 1.6.dp.toPx()
        val inset = 2.dp.toPx()
        val w = size.width - inset * 2
        val h = size.height - inset * 2
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset + 1.5.dp.toPx()),
            size = Size(w, h - 3.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        val topY = size.height * 0.56f
        val bottomY = size.height - inset - 2.5.dp.toPx()
        val step = 3.8.dp.toPx()
        var x = inset + 3.dp.toPx()
        while (x < size.width - inset - 2.dp.toPx()) {
            drawLine(
                color = tint,
                start = Offset(x, bottomY),
                end = Offset((x + 2.6.dp.toPx()).coerceAtMost(size.width - inset - 2.dp.toPx()), topY),
                strokeWidth = 1.3.dp.toPx(),
                cap = StrokeCap.Round
            )
            x += step
        }
    }
}

@Composable
private fun BilingualToolbarIcon(mode: SubtitleDisplayMode, palette: TranscriptPalette) {
    val active = mode != SubtitleDisplayMode.HIDDEN
    val tint = if (active) palette.primaryGreen else palette.iconInactive
    val topLabel = when (mode) {
        SubtitleDisplayMode.BILINGUAL -> "中"
        SubtitleDisplayMode.ENGLISH_ONLY -> "EN"
        SubtitleDisplayMode.CHINESE_ONLY -> "中"
        SubtitleDisplayMode.HIDDEN -> "关"
    }
    val bottomLabel = when (mode) {
        SubtitleDisplayMode.BILINGUAL -> "A"
        SubtitleDisplayMode.ENGLISH_ONLY -> "英"
        SubtitleDisplayMode.CHINESE_ONLY -> "文"
        SubtitleDisplayMode.HIDDEN -> "A"
    }
    Box(
        modifier = Modifier.size(25.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 1.4.dp.toPx()
            val m = 2.dp.toPx()
            val len = 5.dp.toPx()
            drawLine(tint, Offset(size.width - m - len, m), Offset(size.width - m, m), sw, StrokeCap.Round)
            drawLine(tint, Offset(size.width - m, m), Offset(size.width - m, m + len), sw, StrokeCap.Round)
            drawLine(tint, Offset(m, size.height - m - len), Offset(m, size.height - m), sw, StrokeCap.Round)
            drawLine(tint, Offset(m, size.height - m), Offset(m + len, size.height - m), sw, StrokeCap.Round)
        }
        Text(
            text = topLabel,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 11.sp,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 1.dp)
        )
        Text(
            text = bottomLabel,
            color = tint,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 11.sp,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 1.dp)
        )
    }
}

@Composable
private fun SingleSentenceLoopIcon(active: Boolean, palette: TranscriptPalette) {
    val tint = if (active) palette.primaryGreen else palette.iconInactive
    Box(
        modifier = Modifier.size(30.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sw = 1.6.dp.toPx()
            val top = 5.dp.toPx()
            val bottom = size.height - 5.dp.toPx()
            val left = 2.dp.toPx()
            val right = size.width - 2.dp.toPx()
            drawRoundRect(
                color = tint,
                topLeft = Offset(left, top),
                size = Size(right - left, bottom - top),
                cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                style = Stroke(width = sw)
            )
            val ax = right - 4.dp.toPx()
            drawLine(tint, Offset(ax - 2.5.dp.toPx(), top - 2.dp.toPx()), Offset(ax + 0.5.dp.toPx(), top), sw, StrokeCap.Round)
            drawLine(tint, Offset(ax - 2.5.dp.toPx(), top + 2.dp.toPx()), Offset(ax + 0.5.dp.toPx(), top), sw, StrokeCap.Round)
        }
        Text(
            text = "单句",
            color = tint,
            fontSize = 9.sp,
            fontWeight = FontWeight.Bold,
            lineHeight = 10.sp
        )
    }
}

@Composable
private fun CircularSentenceStepIcon(isNext: Boolean, color: Color) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val strokeWidth = 2.2.dp.toPx()
        val radius = size.minDimension / 2f - strokeWidth
        val center = Offset(size.width / 2f, size.height / 2f)
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        if (isNext) {
            drawArc(
                color = color,
                startAngle = -75f,
                sweepAngle = 295f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            val tipAngle = (-75.0) * PI / 180.0
            val tip = Offset(
                center.x + (radius * cos(tipAngle)).toFloat(),
                center.y + (radius * sin(tipAngle)).toFloat()
            )
            val path = Path().apply {
                moveTo(tip.x - 4.dp.toPx(), tip.y - 3.dp.toPx())
                lineTo(tip.x + 1.5.dp.toPx(), tip.y + 0.5.dp.toPx())
                lineTo(tip.x - 3.5.dp.toPx(), tip.y + 4.dp.toPx())
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else {
            drawArc(
                color = color,
                startAngle = -105f,
                sweepAngle = -295f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            val tipAngle = (-105.0) * PI / 180.0
            val tip = Offset(
                center.x + (radius * cos(tipAngle)).toFloat(),
                center.y + (radius * sin(tipAngle)).toFloat()
            )
            val path = Path().apply {
                moveTo(tip.x + 4.dp.toPx(), tip.y - 3.dp.toPx())
                lineTo(tip.x - 1.5.dp.toPx(), tip.y + 0.5.dp.toPx())
                lineTo(tip.x + 3.5.dp.toPx(), tip.y + 4.dp.toPx())
            }
            drawPath(
                path = path,
                color = color,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        drawCircle(
            color = color,
            radius = 2.8.dp.toPx(),
            center = center
        )
    }
}

@Composable
private fun BoldPauseBarsIcon(color: Color) {
    Canvas(modifier = Modifier.size(26.dp)) {
        val barWidth = 5.dp.toPx()
        val barHeight = 20.dp.toPx()
        val gap = 6.dp.toPx()
        val top = (size.height - barHeight) / 2f
        val left1 = (size.width - barWidth * 2f - gap) / 2f
        val left2 = left1 + barWidth + gap
        drawRoundRect(
            color = color,
            topLeft = Offset(left1, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx())
        )
        drawRoundRect(
            color = color,
            topLeft = Offset(left2, top),
            size = Size(barWidth, barHeight),
            cornerRadius = CornerRadius(1.8.dp.toPx(), 1.8.dp.toPx())
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GreenStudySlider(
    value: Float,
    abStartFraction: Float?,
    abEndFraction: Float?,
    palette: TranscriptPalette,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        thumb = {
            Box(
                modifier = Modifier
                    .size(13.dp)
                    .clip(CircleShape)
                    .background(palette.primaryGreen)
            )
        },
        track = { sliderState ->
            val range = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                .coerceAtLeast(0.0001f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / range).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(palette.trackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(palette.primaryGreen)
                )
                if (abStartFraction != null) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val ax = size.width * abStartFraction
                        drawCircle(
                            color = Color(0xFF0B8A3A),
                            radius = 2.6.dp.toPx(),
                            center = Offset(ax, size.height / 2f)
                        )
                        if (abEndFraction != null) {
                            val bx = size.width * abEndFraction
                            drawCircle(
                                color = Color(0xFF0B8A3A),
                                radius = 2.6.dp.toPx(),
                                center = Offset(bx, size.height / 2f)
                            )
                        }
                    }
                }
            }
        },
        modifier = modifier.height(24.dp)
    )
}

@Composable
private fun ThemedSentenceStudyStrip(
    uiState: PlayerUiState,
    palette: TranscriptPalette,
    isBookmarked: Boolean,
    onPrevSentence: () -> Unit,
    onReplaySentence: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenTranscript: () -> Unit,
    onToggleAutoPause: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onToggleWordFollow: () -> Unit,
    onClose: () -> Unit
) {
    val currentNum = (uiState.focusCueForStudy?.index ?: -1) + 1
    val totalNum = uiState.externalCues.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceSoft)
    ) {
        HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (totalNum > 0) "第 $currentNum/$totalNum 句" else "精听模式",
                    color = palette.secondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                ThemedMiniTogglePill(
                    label = "逐词绿框",
                    active = uiState.wordFollowEnabled,
                    palette = palette,
                    onClick = onToggleWordFollow
                )
                Spacer(modifier = Modifier.width(5.dp))
                ThemedMiniTogglePill(
                    label = "句末暂停",
                    active = uiState.autoPauseAfterSentence,
                    palette = palette,
                    onClick = onToggleAutoPause
                )
                Spacer(modifier = Modifier.width(5.dp))
                ThemedMiniTogglePill(
                    label = "跟随",
                    active = uiState.autoScrollTranscript,
                    palette = palette,
                    onClick = onToggleAutoScroll
                )
                Spacer(modifier = Modifier.width(5.dp))
                ThemedMiniTogglePill(
                    label = "台词本",
                    active = false,
                    palette = palette,
                    onClick = onOpenTranscript
                )
                Spacer(modifier = Modifier.width(2.dp))
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "收起",
                        tint = palette.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemedStudyActionButton(
                    icon = Icons.Rounded.SkipPrevious,
                    label = "上一句",
                    active = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onPrevSentence
                )
                ThemedStudyActionButton(
                    icon = Icons.Rounded.Replay,
                    label = "重播本句",
                    active = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onReplaySentence
                )
                ThemedStudyActionButton(
                    icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = if (isBookmarked) "已收藏句" else "收藏本句",
                    active = isBookmarked,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleBookmark
                )
                ThemedStudyActionButton(
                    icon = Icons.Outlined.Translate,
                    label = "百度翻译",
                    active = uiState.isManualTranslating,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTranslate
                )
            }
        }
    }
}

@Composable
private fun ThemedShadowingStrip(
    uiState: PlayerUiState,
    palette: TranscriptPalette,
    onPlayOriginal: () -> Unit,
    onToggleRecord: () -> Unit,
    onPlayMine: () -> Unit,
    onCompareBoth: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(palette.surfaceSoft)
    ) {
        HorizontalDivider(color = palette.divider, thickness = 0.8.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (uiState.isRecording) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(AppColors.RecordingRed)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "录音中 ${FormatUtils.formatDuration(uiState.recordingElapsedMs)}",
                        color = AppColors.RecordingRed,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Text(
                        text = "跟读复读 · 本地离线录音对比",
                        color = palette.secondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "收起",
                        tint = palette.secondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ThemedStudyActionButton(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "听原音",
                    active = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onPlayOriginal
                )
                ThemedStudyActionButton(
                    icon = if (uiState.isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic,
                    label = if (uiState.isRecording) "停止录音" else "跟读录音",
                    active = uiState.isRecording,
                    palette = palette,
                    activeColor = AppColors.RecordingRed,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleRecord
                )
                ThemedStudyActionButton(
                    icon = Icons.Rounded.GraphicEq,
                    label = if (uiState.isPlayingShadowing) "播放中" else "听录音",
                    active = uiState.isPlayingShadowing,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onPlayMine
                )
                ThemedStudyActionButton(
                    icon = Icons.Rounded.Replay,
                    label = "原音+跟读",
                    active = false,
                    palette = palette,
                    modifier = Modifier.weight(1f),
                    onClick = onCompareBoth
                )
            }
        }
    }
}

@Composable
private fun ThemedMiniTogglePill(
    label: String,
    active: Boolean,
    palette: TranscriptPalette,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (active) palette.primaryGreen else palette.secondaryText,
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) palette.activeCueBg else palette.chipBg)
            .border(
                width = 1.dp,
                color = if (active) palette.primaryGreen.copy(alpha = 0.55f) else palette.divider,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 4.dp)
    )
}

@Composable
private fun ThemedStudyActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    palette: TranscriptPalette,
    modifier: Modifier = Modifier,
    activeColor: Color = palette.primaryGreen,
    onClick: () -> Unit
) {
    val bg = if (active) activeColor.copy(alpha = 0.14f) else palette.chipBg
    val borderColor = if (active) activeColor.copy(alpha = 0.6f) else palette.divider
    val contentColor = if (active) activeColor else palette.primaryText
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = contentColor,
            modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
