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
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FavoriteBorder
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

internal object PlayerLightColors {
    val CanvasBg = Color(0xFFFFFFFF)
    val ActiveCueBg = Color(0xFFEBFFF2)
    val PrimaryGreen = Color(0xFF14C656)
    val WordBorderGreen = Color(0xFF22C55E)
    val PrimaryText = Color(0xFF1C2026)
    val SecondaryText = Color(0xFF606873)
    val InactiveText = Color(0xFF23272E)
    val InactiveSecondaryText = Color(0xFF8C94A0)
    val IconInactive = Color(0xFFB5BCC6)
    val IconDark = Color(0xFF4B525C)
    val TrackInactive = Color(0xFFE6EBEF)
    val TimeText = Color(0xFF7B838E)
    val ControlDark = Color(0xFF1A1D21)
    val SurfaceSoft = Color(0xFFF5F7F9)
    val DividerLight = Color(0xFFECEFF3)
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
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(PlayerLightColors.CanvasBg)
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

            // 3. White Synced Scrolling Transcript Stream
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(PlayerLightColors.CanvasBg)
            ) {
                SyncedTranscriptStage(
                    uiState = uiState,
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

            // 4. Optional Light Inline Study Panels (Shadowing / Sentence Study)
            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY) {
                val activeCueIdx = uiState.focusCueForStudy?.index ?: -1
                val isBookmarked = activeCueIdx in uiState.bookmarkedCueIndices
                LightSentenceStudyStrip(
                    uiState = uiState,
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
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SHADOWING) {
                LightShadowingStrip(
                    uiState = uiState,
                    onPlayOriginal = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = false) },
                    onToggleRecord = onToggleShadowingRecord,
                    onPlayMine = viewModel::playShadowingRecording,
                    onCompareBoth = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = true) },
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            // 5. Screenshot-Exact 3-Row Bottom Control Dock
            LightBottomStudyDock(
                uiState = uiState,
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
                    .background(PlayerLightColors.ActiveCueBg)
                    .border(1.dp, PlayerLightColors.PrimaryGreen.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = PlayerLightColors.PrimaryGreen,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = uiState.aiGenerationStatus.ifBlank { "AI 正在生成双语字幕..." },
                    color = PlayerLightColors.PrimaryText,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "取消",
                    color = PlayerLightColors.SecondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .border(1.dp, PlayerLightColors.DividerLight, RoundedCornerShape(8.dp))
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
                            color = PlayerLightColors.SecondaryText,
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
                                .background(PlayerLightColors.PrimaryGreen)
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
                        TranscriptCueCard(
                            cue = cue,
                            isActive = isActive,
                            mode = uiState.subtitleDisplayMode,
                            primarySizeSp = uiState.primarySubtitleSizeSp,
                            secondarySizeSp = uiState.secondarySubtitleSizeSp,
                            selectedTokenIndex = if (uiState.selectedWordCueIndex == cue.index) {
                                uiState.selectedWordTokenIndex
                            } else {
                                -1
                            },
                            onCardClick = { onCueClick(cue, isActive) },
                            onWordClick = { tokenIdx, token ->
                                onWordClick(cue.index, tokenIdx, token)
                            }
                        )
                    }
                }
            }

            displayPrimary.isNotBlank() || displaySecondary.isNotBlank() -> {
                // Live embedded subtitle rendered inside the exact same mint-green card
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
                        mode = uiState.subtitleDisplayMode,
                        primarySizeSp = uiState.primarySubtitleSizeSp,
                        secondarySizeSp = uiState.secondarySubtitleSizeSp,
                        selectedTokenIndex = if (uiState.selectedWordCueIndex == 0) {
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
                            color = PlayerLightColors.SecondaryText,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        if (!uiState.isGeneratingAiSubtitles) {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(22.dp))
                                    .background(PlayerLightColors.PrimaryGreen)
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
                                .background(PlayerLightColors.SurfaceSoft)
                                .border(1.dp, PlayerLightColors.DividerLight, RoundedCornerShape(22.dp))
                                .clickable(onClick = onPickSubtitle)
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Subtitles,
                                contentDescription = null,
                                tint = PlayerLightColors.PrimaryText,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "手动加载字幕 (.srt / .vtt / .ass)",
                                color = PlayerLightColors.PrimaryText,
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
                        color = PlayerLightColors.InactiveSecondaryText,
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
    mode: SubtitleDisplayMode,
    primarySizeSp: Float,
    secondarySizeSp: Float,
    selectedTokenIndex: Int,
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

    val cardBg = if (isActive) PlayerLightColors.ActiveCueBg else Color.Transparent
    val primaryColor = if (isActive) PlayerLightColors.PrimaryText else PlayerLightColors.InactiveText
    val secondaryColor = if (isActive) PlayerLightColors.SecondaryText else PlayerLightColors.InactiveSecondaryText

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(cardBg)
            .clickable(onClick = onCardClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showPrimary) {
            val tokens = remember(cue.primaryText) { tokenizeSubtitleWords(cue.primaryText) }
            if (tokens.size > 1) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    tokens.forEachIndexed { tokenIdx, token ->
                        val isSelected = tokenIdx == selectedTokenIndex
                        val tokenMod = if (isSelected) {
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .border(
                                    width = 1.6.dp,
                                    color = PlayerLightColors.WordBorderGreen,
                                    shape = RoundedCornerShape(6.dp)
                                )
                                .background(PlayerLightColors.WordBorderGreen.copy(alpha = 0.08f))
                                .clickable { onWordClick(tokenIdx, token) }
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        } else {
                            Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .clickable { onWordClick(tokenIdx, token) }
                                .padding(horizontal = 0.5.dp, vertical = 1.dp)
                        }

                        Text(
                            text = token,
                            color = primaryColor,
                            fontSize = primarySizeSp.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = (primarySizeSp * 1.28f).sp,
                            modifier = tokenMod
                        )
                    }
                }
            } else {
                val singleSelected = selectedTokenIndex == 0
                Text(
                    text = cue.primaryText,
                    color = primaryColor,
                    fontSize = primarySizeSp.sp,
                    fontWeight = FontWeight.Bold,
                    lineHeight = (primarySizeSp * 1.36f).sp,
                    modifier = if (singleSelected) {
                        Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .border(1.6.dp, PlayerLightColors.WordBorderGreen, RoundedCornerShape(6.dp))
                            .clickable { onWordClick(0, cue.primaryText) }
                            .padding(horizontal = 4.dp, vertical = 2.dp)
                    } else {
                        Modifier.clickable { onWordClick(0, cue.primaryText) }
                    }
                )
            }
        }

        if (showSecondary) {
            Text(
                text = cue.secondaryText,
                color = secondaryColor,
                fontSize = secondarySizeSp.sp,
                fontWeight = FontWeight.Normal,
                lineHeight = (secondarySizeSp * 1.48f).sp
            )
        }
    }
}

@kotlin.OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LightBottomStudyDock(
    uiState: PlayerUiState,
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
            .background(PlayerLightColors.CanvasBg)
            .padding(top = 6.dp, bottom = 10.dp)
    ) {
        // Row 1: 7-Icon Quick Study Toolbar (exact match to screenshot)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. Sleep Timer (Alarm Clock)
            ToolbarIconSlot(onClick = onCycleSleepTimer) {
                SleepTimerToolbarIcon(remainingSec = uiState.sleepTimerRemainingSec)
            }

            // 2. A-B Loop
            ToolbarIconSlot(onClick = onAbLoopTap) {
                AbLoopToolbarIcon(
                    hasA = uiState.abLoopStartMs != null,
                    hasB = uiState.abLoopEndMs != null
                )
            }

            // 3. Sentence Study / Transcript Auto-Follow (Green loop-card icon)
            ToolbarIconSlot(onClick = onToggleSentenceStudy) {
                TranscriptFollowToolbarIcon(
                    active = uiState.autoScrollTranscript ||
                        uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY ||
                        uiState.autoPauseAfterSentence
                )
            }

            // 4. Mask / Hide Subtitles (Diagonal hatched box)
            ToolbarIconSlot(onClick = onToggleSubtitlesVisible) {
                SubtitleMaskToolbarIcon(
                    masked = uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN
                )
            }

            // 5. Playback Speed (1.0x)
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
                    color = PlayerLightColors.PrimaryGreen
                )
            }

            // 6. Bilingual / Subtitle Mode (中/A)
            ToolbarIconSlot(onClick = onCycleSubtitleMode) {
                BilingualToolbarIcon(mode = uiState.subtitleDisplayMode)
            }

            // 7. More Settings (⋮)
            ToolbarIconSlot(onClick = onOpenMore) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "更多设置",
                    tint = PlayerLightColors.IconDark,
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
                color = PlayerLightColors.TimeText,
                fontSize = 12.sp
            )
            Text(
                text = FormatUtils.formatDuration(uiState.durationMs),
                color = PlayerLightColors.TimeText,
                fontSize = 12.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Row 3: 5-Button Transport Row (单句 | 上一句 | 播放/暂停 | 下一句 | 绿色跟读麦克风)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 1. [单句] single-sentence loop badge
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleSingleLoop),
                contentAlignment = Alignment.Center
            ) {
                SingleSentenceLoopIcon(active = uiState.isSingleSentenceLoop)
            }

            // 2. Previous sentence (long-press: -5s)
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
                CircularSentenceStepIcon(isNext = false)
            }

            // 3. Bold Dark Play / Pause
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isPlaying) {
                    BoldPauseBarsIcon(color = PlayerLightColors.ControlDark)
                } else {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "播放",
                        tint = PlayerLightColors.ControlDark,
                        modifier = Modifier.size(38.dp)
                    )
                }
            }

            // 4. Next sentence (long-press: +5s)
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
                CircularSentenceStepIcon(isNext = true)
            }

            // 5. Vibrant Green Rounded-Square Microphone Button (Shadowing / Record)
            val micBg = when {
                uiState.isRecording -> AppColors.RecordingRed
                uiState.activePanel == ActiveStudyPanel.SHADOWING -> Color(0xFF0EA647)
                else -> PlayerLightColors.PrimaryGreen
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
private fun SleepTimerToolbarIcon(remainingSec: Int?) {
    val active = remainingSec != null
    val tint = if (active) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
    if (active && remainingSec != null) {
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
private fun AbLoopToolbarIcon(hasA: Boolean, hasB: Boolean) {
    val tint = if (hasA || hasB) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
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
            val stroke = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round)
            // Small curved arrows between A and B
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
            // Prevent unused warning on stroke
            if (false) drawRect(tint, style = stroke)
        }
        Text(
            text = "B",
            color = if (hasB) PlayerLightColors.PrimaryGreen else tint,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 2.dp, bottom = 1.dp)
        )
    }
}

@Composable
private fun TranscriptFollowToolbarIcon(active: Boolean) {
    val tint = if (active) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
    Canvas(modifier = Modifier.size(22.dp)) {
        val sw = 1.8.dp.toPx()
        val inset = 2.dp.toPx()
        val w = size.width - inset * 2
        val h = size.height - inset * 2
        // Outer rounded box with subtle loop notch
        drawRoundRect(
            color = tint,
            topLeft = Offset(inset, inset + 1.dp.toPx()),
            size = Size(w, h - 2.dp.toPx()),
            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx()),
            style = Stroke(width = sw)
        )
        // Three horizontal transcript bars inside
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
private fun SubtitleMaskToolbarIcon(masked: Boolean) {
    val tint = if (masked) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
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
        // Diagonal hatch stripes in lower half (classic mask/hide subtitle icon)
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
private fun BilingualToolbarIcon(mode: SubtitleDisplayMode) {
    val active = mode != SubtitleDisplayMode.HIDDEN
    val tint = if (active) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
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
            // Top-right & bottom-left corner brackets like screenshot's 中/A icon
            val m = 2.dp.toPx()
            val len = 5.dp.toPx()
            // Top-right corner
            drawLine(tint, Offset(size.width - m - len, m), Offset(size.width - m, m), sw, StrokeCap.Round)
            drawLine(tint, Offset(size.width - m, m), Offset(size.width - m, m + len), sw, StrokeCap.Round)
            // Bottom-left corner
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
private fun SingleSentenceLoopIcon(active: Boolean) {
    val tint = if (active) PlayerLightColors.PrimaryGreen else PlayerLightColors.IconInactive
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
            // Small top-right arrow tip indicating loop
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
private fun CircularSentenceStepIcon(isNext: Boolean) {
    val tint = PlayerLightColors.ControlDark
    Canvas(modifier = Modifier.size(28.dp)) {
        val strokeWidth = 2.2.dp.toPx()
        val radius = size.minDimension / 2f - strokeWidth
        val center = Offset(size.width / 2f, size.height / 2f)
        val topLeft = Offset(center.x - radius, center.y - radius)
        val arcSize = Size(radius * 2f, radius * 2f)

        // Draw ~300-degree circular arc matching the screenshot's prev/next circle-dot icons
        if (isNext) {
            drawArc(
                color = tint,
                startAngle = -75f,
                sweepAngle = 295f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Clockwise arrowhead near top-right (-75 deg -> tip at -55 deg)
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
                color = tint,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        } else {
            drawArc(
                color = tint,
                startAngle = -105f,
                sweepAngle = -295f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )
            // Counter-clockwise arrowhead near top-left (-105 deg)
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
                color = tint,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Solid center dot (matches screenshot)
        drawCircle(
            color = tint,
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
                    .background(PlayerLightColors.PrimaryGreen)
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
                    .background(PlayerLightColors.TrackInactive)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(PlayerLightColors.PrimaryGreen)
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
private fun LightSentenceStudyStrip(
    uiState: PlayerUiState,
    isBookmarked: Boolean,
    onPrevSentence: () -> Unit,
    onReplaySentence: () -> Unit,
    onToggleBookmark: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenTranscript: () -> Unit,
    onToggleAutoPause: () -> Unit,
    onToggleAutoScroll: () -> Unit,
    onClose: () -> Unit
) {
    val currentNum = (uiState.focusCueForStudy?.index ?: -1) + 1
    val totalNum = uiState.externalCues.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PlayerLightColors.SurfaceSoft)
    ) {
        HorizontalDivider(color = PlayerLightColors.DividerLight, thickness = 0.8.dp)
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
                    text = if (totalNum > 0) "精听 · 第 $currentNum/$totalNum 句" else "精听模式",
                    color = PlayerLightColors.SecondaryText,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
                LightMiniTogglePill(
                    label = "句末暂停",
                    active = uiState.autoPauseAfterSentence,
                    onClick = onToggleAutoPause
                )
                Spacer(modifier = Modifier.width(6.dp))
                LightMiniTogglePill(
                    label = "自动跟随",
                    active = uiState.autoScrollTranscript,
                    onClick = onToggleAutoScroll
                )
                Spacer(modifier = Modifier.width(6.dp))
                LightMiniTogglePill(
                    label = "台词本",
                    active = false,
                    onClick = onOpenTranscript
                )
                Spacer(modifier = Modifier.width(4.dp))
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "收起",
                        tint = PlayerLightColors.SecondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LightStudyActionButton(
                    icon = Icons.Rounded.SkipPrevious,
                    label = "上一句",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = onPrevSentence
                )
                LightStudyActionButton(
                    icon = Icons.Rounded.Replay,
                    label = "重播本句",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = onReplaySentence
                )
                LightStudyActionButton(
                    icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                    label = if (isBookmarked) "已收藏句" else "收藏本句",
                    active = isBookmarked,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleBookmark
                )
                LightStudyActionButton(
                    icon = Icons.Outlined.Translate,
                    label = "百度翻译",
                    active = uiState.isManualTranslating,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTranslate
                )
            }
        }
    }
}

@Composable
private fun LightShadowingStrip(
    uiState: PlayerUiState,
    onPlayOriginal: () -> Unit,
    onToggleRecord: () -> Unit,
    onPlayMine: () -> Unit,
    onCompareBoth: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(PlayerLightColors.SurfaceSoft)
    ) {
        HorizontalDivider(color = PlayerLightColors.DividerLight, thickness = 0.8.dp)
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
                        color = PlayerLightColors.SecondaryText,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "收起",
                        tint = PlayerLightColors.SecondaryText,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LightStudyActionButton(
                    icon = Icons.AutoMirrored.Rounded.VolumeUp,
                    label = "听原音",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = onPlayOriginal
                )
                LightStudyActionButton(
                    icon = if (uiState.isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic,
                    label = if (uiState.isRecording) "停止录音" else "跟读录音",
                    active = uiState.isRecording,
                    activeColor = AppColors.RecordingRed,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleRecord
                )
                LightStudyActionButton(
                    icon = Icons.Rounded.GraphicEq,
                    label = if (uiState.isPlayingShadowing) "播放中" else "听录音",
                    active = uiState.isPlayingShadowing,
                    modifier = Modifier.weight(1f),
                    onClick = onPlayMine
                )
                LightStudyActionButton(
                    icon = Icons.Rounded.Replay,
                    label = "原音+跟读",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = onCompareBoth
                )
            }
        }
    }
}

@Composable
private fun LightMiniTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (active) PlayerLightColors.PrimaryGreen else PlayerLightColors.SecondaryText,
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) PlayerLightColors.ActiveCueBg else Color.White)
            .border(
                width = 1.dp,
                color = if (active) PlayerLightColors.PrimaryGreen.copy(alpha = 0.55f) else PlayerLightColors.DividerLight,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

@Composable
private fun LightStudyActionButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    activeColor: Color = PlayerLightColors.PrimaryGreen,
    onClick: () -> Unit
) {
    val bg = if (active) activeColor.copy(alpha = 0.14f) else Color.White
    val borderColor = if (active) activeColor.copy(alpha = 0.6f) else PlayerLightColors.DividerLight
    val contentColor = if (active) activeColor else PlayerLightColors.PrimaryText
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
