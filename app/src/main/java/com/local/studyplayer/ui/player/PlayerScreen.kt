package com.local.studyplayer.ui.player

import android.Manifest
import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SubtitlesOff
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

    var showControlsOverlay by remember { mutableStateOf(true) }
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showAiConfigDialog by remember { mutableStateOf(false) }
    var showTranslateSheet by remember { mutableStateOf(false) }
    var isFullscreen by remember { mutableStateOf(false) }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadExternalSubtitleUri(uri)
        }
    }

    val exportSrtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri ->
        if (uri != null) {
            viewModel.exportCurrentSubtitlesToUri(uri)
        }
    }

    val triggerAiGeneration: () -> Unit = {
        if (uiState.aiApiConfig.isConfigured) {
            viewModel.generateAiSubtitles()
        } else {
            showAiConfigDialog = true
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startShadowingRecording()
        } else {
            viewModel.showMessage("需要麦克风权限才能使用跟读录音")
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { /* Service still works even if user declines notification */ }

    // Request notification permission once on Android 13+ so lock-screen/status-bar background controls show up
    LaunchedEffect(uiState.backgroundPlaybackEnabled) {
        if (uiState.backgroundPlaybackEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    // Keep screen awake whenever video is actively playing; allow sleep when paused or exited
    DisposableEffect(uiState.isPlaying, activity) {
        val window = activity?.window
        if (uiState.isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Apply custom screen brightness while in player; restore system brightness on exit
    DisposableEffect(uiState.screenBrightness, activity) {
        val window = activity?.window
        if (window != null) {
            val params = window.attributes
            params.screenBrightness = if (uiState.screenBrightness < 0f) {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            } else {
                uiState.screenBrightness.coerceIn(0.05f, 1.0f)
            }
            window.attributes = params
        }
        onDispose {
            if (window != null) {
                val params = window.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = params
            }
        }
    }

    // Auto-hide video overlay controls after 3 seconds while playing
    LaunchedEffect(showControlsOverlay, uiState.isPlaying) {
        if (showControlsOverlay && uiState.isPlaying) {
            delay(3200L)
            showControlsOverlay = false
        }
    }

    // Support background playback when app moves to background or screen is manually locked
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                viewModel.onAppBackgrounded()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Manage orientation & immersive system bars for fullscreen mode
    DisposableEffect(isFullscreen) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            if (isFullscreen && activity != null) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                activity.window?.let { win ->
                    WindowCompat.getInsetsController(win, win.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
        }
    }

    BackHandler {
        when {
            isFullscreen -> isFullscreen = false
            uiState.activePanel != ActiveStudyPanel.NONE -> viewModel.toggleStudyPanel(ActiveStudyPanel.NONE)
            else -> {
                viewModel.stopForExitPlayer()
                onBack()
            }
        }
    }

    // Determine currently displayed primary & secondary bilingual lines
    val (displayPrimary, displaySecondary) = resolveSubtitleTexts(uiState)

    if (isFullscreen) {
        FullscreenPlayerLayout(
            viewModel = viewModel,
            uiState = uiState,
            displayPrimary = displayPrimary,
            displaySecondary = displaySecondary,
            showOverlay = showControlsOverlay,
            onToggleOverlay = { showControlsOverlay = !showControlsOverlay },
            onExitFullscreen = { isFullscreen = false }
        )
    } else {
        PortraitStudyPlayerLayout(
            viewModel = viewModel,
            uiState = uiState,
            displayPrimary = displayPrimary,
            displaySecondary = displaySecondary,
            showOverlay = showControlsOverlay,
            onToggleOverlay = { showControlsOverlay = !showControlsOverlay },
            onBack = {
                viewModel.stopForExitPlayer()
                onBack()
            },
            onOpenTranscript = { showTranscriptSheet = true },
            onOpenTranslate = { showTranslateSheet = true },
            onOpenMore = { showMoreSheet = true },
            onToggleFullscreen = { isFullscreen = true },
            onPickSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
            onGenerateAiSubtitles = triggerAiGeneration,
            onToggleShadowingRecord = {
                if (uiState.isRecording) {
                    viewModel.stopShadowingRecording()
                } else {
                    val granted = ContextCompat.checkSelfPermission(
                        context,
                        Manifest.permission.RECORD_AUDIO
                    ) == PackageManager.PERMISSION_GRANTED
                    if (granted) {
                        viewModel.startShadowingRecording()
                    } else {
                        audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                }
            }
        )
    }

    if (showTranscriptSheet) {
        TranscriptSheet(
            cues = uiState.externalCues,
            activeCueIndex = uiState.activeCueIndex.takeIf { it >= 0 } ?: uiState.lastValidCueIndex,
            bookmarkedIndices = uiState.bookmarkedCueIndices,
            onSelectCue = { cue -> viewModel.seekToCue(cue, autoPlay = true) },
            onToggleBookmark = viewModel::toggleCueBookmark,
            onPickSubtitleFile = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
            onDismiss = { showTranscriptSheet = false }
        )
    }

    if (showTranslateSheet) {
        val currentSubtitleForFill = uiState.activeExternalCue?.primaryText?.takeIf { it.isNotBlank() }
            ?: uiState.focusCueForStudy?.primaryText?.takeIf { it.isNotBlank() }
            ?: uiState.liveEmbeddedPrimary
        TranslateSheet(
            uiState = uiState,
            currentSubtitleText = currentSubtitleForFill,
            onInputChange = viewModel::updateManualTranslateInput,
            onSelectDirection = viewModel::setManualTranslateDirection,
            onFillCurrentSubtitle = viewModel::fillManualTranslateWithCurrentSubtitle,
            onClear = viewModel::clearManualTranslation,
            onTranslate = viewModel::submitManualTranslation,
            onSelectRecent = viewModel::selectRecentTranslation,
            onSaveBaiduCredentials = viewModel::saveBaiduTranslateCredentials,
            onCopyResult = { viewModel.showMessage("已复制译文") },
            onDismiss = { showTranslateSheet = false }
        )
    }

    if (showMoreSheet) {
        MoreSettingsSheet(
            uiState = uiState,
            onSelectSubtitleMode = viewModel::setSubtitleDisplayMode,
            onSelectVolumeBoost = viewModel::setVolumeBoost,
            onChangeScreenBrightness = viewModel::setScreenBrightness,
            onChangePrimarySubtitleSize = viewModel::setPrimarySubtitleSizeSp,
            onChangeSecondarySubtitleSize = viewModel::setSecondarySubtitleSizeSp,
            onChangeFullscreenSubtitlePosition = viewModel::setFullscreenSubtitlePosition,
            onChangeFullscreenSubtitleBgAlpha = viewModel::setFullscreenSubtitleBgAlpha,
            onToggleBackgroundPlayback = viewModel::setBackgroundPlaybackEnabled,
            onSelectSpeed = viewModel::setPlaybackSpeed,
            onAdjustOffset = viewModel::adjustSubtitleOffset,
            onResetOffset = viewModel::resetSubtitleOffset,
            onGenerateAiSubtitles = triggerAiGeneration,
            onOpenAiConfig = { showAiConfigDialog = true },
            onExportSrt = {
                val baseName = uiState.video?.title?.ifBlank { "subtitle" } ?: "subtitle"
                exportSrtLauncher.launch("$baseName.srt")
            },
            onPickExternalSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
            onSelectEmbeddedTrack = viewModel::selectEmbeddedTrack,
            onToggleFullscreen = { isFullscreen = true },
            onDismiss = { showMoreSheet = false }
        )
    }

    if (showAiConfigDialog) {
        AiConfigDialog(
            initialConfig = uiState.aiApiConfig,
            onSave = { config ->
                viewModel.saveAiApiConfig(config)
                showAiConfigDialog = false
            },
            onSaveAndGenerate = { config ->
                viewModel.saveAiApiConfig(config)
                showAiConfigDialog = false
                viewModel.generateAiSubtitles()
            },
            onDismiss = { showAiConfigDialog = false }
        )
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun PortraitStudyPlayerLayout(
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
    val video = uiState.video

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.PlayerCanvas)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // 1. Minimal Top Bar (Back on left, Favorite + Replay on right — matches screenshot)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "返回",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Favorite video heart
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { viewModel.toggleFavorite() }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (uiState.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = "收藏",
                        tint = if (uiState.isFavorite) AppColors.FavoriteRed else AppColors.TextPrimary,
                        modifier = Modifier.size(23.dp)
                    )
                    if (uiState.bookmarkedCueIndices.isNotEmpty()) {
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "${uiState.bookmarkedCueIndices.size}",
                            color = AppColors.TextSecondary,
                            fontSize = 13.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.width(4.dp))

                // Settings button (swapped with bottom Replay button)
                IconButton(onClick = onOpenMore) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "设置",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            // 2. Upper Video Title & Metadata Block (matches reference screenshot proportion)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = 18.dp, bottom = 18.dp)
            ) {
                Text(
                    text = video?.title ?: "本地视频",
                    color = AppColors.TextTitleMuted,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 29.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(10.dp))

                val metaParts = buildList {
                    if (uiState.externalCues.isNotEmpty()) {
                        add("${uiState.externalCues.size}句台词")
                    } else if (uiState.embeddedTracks.isNotEmpty()) {
                        add("内嵌字幕")
                    }
                    if (!video?.folderName.isNullOrBlank()) {
                        add(video!!.folderName)
                    }
                    if (uiState.durationMs > 0L) {
                        add(FormatUtils.formatDuration(uiState.durationMs))
                    }
                    if (uiState.playbackSpeed != 1.0f) {
                        add(FormatUtils.formatSpeed(uiState.playbackSpeed))
                    }
                    add(uiState.subtitleDisplayMode.label)
                }

                Text(
                    text = metaParts.joinToString(" · "),
                    color = AppColors.TextTertiary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // 3. Full-Width 16:9 Pure Black Video Viewport (100% unobstructed in portrait mode)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .background(AppColors.PureBlack)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = viewModel::togglePlayPause
                    )
            ) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            player = viewModel.exoPlayer
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                            setShutterBackgroundColor(android.graphics.Color.BLACK)
                            // Suppress on-video ExoPlayer caption box so bilingual subtitles render cleanly below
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

            // 4. Lower Bilingual Synced Subtitle Stage (anchored right below the video bottom)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        viewModel.togglePlayPause()
                    }
                    .padding(horizontal = 22.dp)
                    .padding(top = 18.dp, bottom = 8.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                BilingualSubtitleStage(
                    uiState = uiState,
                    primaryText = displayPrimary,
                    secondaryText = displaySecondary,
                    onPickSubtitle = onPickSubtitle,
                    onGenerateAiSubtitles = onGenerateAiSubtitles,
                    onCancelAiGeneration = viewModel::cancelAiSubtitleGeneration,
                    onRestoreSubtitles = viewModel::toggleSubtitlesVisible
                )
            }

            // 5. Bottom Playback Controls Dock (placed below subtitles so video is never covered)
            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.NONE) {
                PortraitBottomPlaybackControls(
                    uiState = uiState,
                    onTogglePlayPause = viewModel::togglePlayPause,
                    onSeekRelative = viewModel::seekRelative,
                    onPrevSentence = viewModel::previousSentence,
                    onNextSentence = viewModel::nextSentence,
                    onSeekTo = viewModel::seekTo,
                    onPrevVideo = viewModel::playPreviousInPlaylist,
                    onNextVideo = viewModel::playNextInPlaylist,
                    onToggleFullscreen = onToggleFullscreen,
                    onCycleSubtitleMode = viewModel::cycleSubtitleDisplayMode,
                    onToggleSubtitlesVisible = viewModel::toggleSubtitlesVisible,
                    onCycleVolumeBoost = viewModel::cycleVolumeBoost
                )
            }

            // 6. Optional Inline Study Control Strip (Sentence Study / Shadowing)
            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY) {
                SentenceStudyControlBar(
                    uiState = uiState,
                    onPrevSentence = viewModel::previousSentence,
                    onReplaySentence = viewModel::replayCurrentSentence,
                    onToggleLoop = viewModel::toggleSingleSentenceLoop,
                    onNextSentence = viewModel::nextSentence,
                    onToggleAutoPause = viewModel::toggleAutoPauseAfterSentence,
                    onToggleSlowSpeed = {
                        val next = if (uiState.playbackSpeed < 0.9f) 1.0f else 0.75f
                        viewModel.setPlaybackSpeed(next)
                    },
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            AnimatedVisibility(visible = uiState.activePanel == ActiveStudyPanel.SHADOWING) {
                ShadowingControlBar(
                    uiState = uiState,
                    onPlayOriginal = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = false) },
                    onToggleRecord = onToggleShadowingRecord,
                    onPlayMine = viewModel::playShadowingRecording,
                    onCompareBoth = { viewModel.playOriginalCueForShadowing(playUserRecordingAfter = true) },
                    onClose = { viewModel.toggleStudyPanel(ActiveStudyPanel.NONE) }
                )
            }

            // 7. Bottom 5-Action Bar (台词本 / 逐句精听 / 跟读复读 / 翻译 / 重播本句)
            HorizontalDivider(color = AppColors.Divider, thickness = 0.8.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AppColors.PlayerCanvas)
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BottomStudyButton(
                    icon = Icons.AutoMirrored.Outlined.Article,
                    label = "台词本",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTranscript
                )
                BottomStudyButton(
                    icon = Icons.Outlined.Headphones,
                    label = "逐句精听",
                    active = uiState.activePanel == ActiveStudyPanel.SENTENCE_STUDY || uiState.isSingleSentenceLoop,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.toggleStudyPanel(ActiveStudyPanel.SENTENCE_STUDY) }
                )
                BottomStudyButton(
                    icon = Icons.Outlined.Mic,
                    label = "跟读复读",
                    active = uiState.activePanel == ActiveStudyPanel.SHADOWING || uiState.isRecording,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.toggleStudyPanel(ActiveStudyPanel.SHADOWING) }
                )
                BottomStudyButton(
                    icon = Icons.Outlined.Translate,
                    label = "翻译",
                    active = uiState.isManualTranslating,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenTranslate
                )
                BottomStudyButton(
                    icon = Icons.Rounded.Replay,
                    label = "重播本句",
                    active = false,
                    modifier = Modifier.weight(1f),
                    onClick = { viewModel.restartCurrentSentenceOrVideo() }
                )
            }
        }

        // Transient status toast pill
        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp)
        ) {
            uiState.statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE6222228))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = msg,
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BilingualSubtitleStage(
    uiState: PlayerUiState,
    primaryText: String,
    secondaryText: String,
    onPickSubtitle: () -> Unit,
    onGenerateAiSubtitles: () -> Unit,
    onCancelAiGeneration: () -> Unit,
    onRestoreSubtitles: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxWidth()
    ) {
        if (uiState.isGeneratingAiSubtitles) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Surface)
                    .border(1.dp, AppColors.Accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    color = AppColors.Accent,
                    strokeWidth = 2.dp,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = uiState.aiGenerationStatus.ifBlank { "AI 正在生成双语字幕..." },
                    color = AppColors.TextPrimary,
                    fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "取消",
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppColors.SurfaceElevated)
                        .clickable(onClick = onCancelAiGeneration)
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        when {
            uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "字幕已隐藏",
                        color = AppColors.TextTertiary,
                        fontSize = 14.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "点击恢复双语字幕",
                        color = AppColors.Accent,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable(onClick = onRestoreSubtitles)
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }

            primaryText.isNotBlank() || secondaryText.isNotBlank() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Top,
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(vertical = 2.dp)
                ) {
                    if (primaryText.isNotBlank()) {
                        val primarySize = uiState.primarySubtitleSizeSp
                        Text(
                            text = primaryText,
                            color = Color.White,
                            fontSize = primarySize.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            lineHeight = (primarySize * 1.38f).sp
                        )
                    }
                    if (secondaryText.isNotBlank()) {
                        if (primaryText.isNotBlank()) {
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                        val secondarySize = uiState.secondarySubtitleSizeSp
                        Text(
                            text = secondaryText,
                            color = AppColors.TextSecondary,
                            fontSize = secondarySize.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            lineHeight = (secondarySize * 1.44f).sp
                        )
                    }
                }
            }

            !uiState.hasExternalSubtitles && uiState.embeddedTracks.isEmpty() -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "当前视频未检测到同目录外挂字幕",
                        color = AppColors.TextTertiary,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    if (!uiState.isGeneratingAiSubtitles) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(AppColors.Accent.copy(alpha = 0.16f))
                                .border(1.dp, AppColors.Accent.copy(alpha = 0.6f), RoundedCornerShape(20.dp))
                                .clickable(onClick = onGenerateAiSubtitles)
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                tint = AppColors.Accent,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "AI 语音识别翻译中文并匹配字幕",
                                color = AppColors.Accent,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(AppColors.Surface)
                            .border(1.dp, AppColors.Divider, RoundedCornerShape(20.dp))
                            .clickable(onClick = onPickSubtitle)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Subtitles,
                            contentDescription = null,
                            tint = AppColors.TextPrimary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "手动加载字幕 (.srt / .vtt / .ass)",
                            color = AppColors.TextPrimary,
                            fontSize = 13.sp
                        )
                    }
                }
            }

            else -> {
                // Between dialogue lines — keep calm dark breathing room just like screenshot
                val hint = if (uiState.isSingleSentenceLoop) "单句循环中..." else "…"
                Text(
                    text = hint,
                    color = AppColors.TextTertiary.copy(alpha = 0.5f),
                    fontSize = 16.sp
                )
            }
        }
    }
}

@Composable
private fun PortraitBottomPlaybackControls(
    uiState: PlayerUiState,
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (Long) -> Unit,
    onPrevSentence: () -> Unit,
    onNextSentence: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCycleSubtitleMode: () -> Unit,
    onToggleSubtitlesVisible: () -> Unit,
    onCycleVolumeBoost: () -> Unit
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }
    val duration = uiState.durationMs.coerceAtLeast(1L)
    val shownMs = if (isDraggingSlider) (sliderPos * duration).toLong() else uiState.currentPositionMs
    val isSubtitleHidden = uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.PlayerCanvas)
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Quick utility pills (volume boost, hide/show subtitle, subtitle mode) + prev/next & fullscreen
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "音量 ${(uiState.volumeBoost * 100).toInt()}%",
                color = if (uiState.volumeBoost > 1.05f) AppColors.SubtitleTag else AppColors.TextSecondary,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(AppColors.Surface)
                    .clickable(onClick = onCycleVolumeBoost)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Dedicated 1-tap Hide / Show Subtitle button
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(if (isSubtitleHidden) AppColors.Accent.copy(alpha = 0.18f) else AppColors.Surface)
                    .clickable(onClick = onToggleSubtitlesVisible)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isSubtitleHidden) Icons.Outlined.Subtitles else Icons.Outlined.SubtitlesOff,
                    contentDescription = if (isSubtitleHidden) "显示字幕" else "隐藏字幕",
                    tint = if (isSubtitleHidden) AppColors.Accent else AppColors.TextSecondary,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isSubtitleHidden) "显示字幕" else "隐藏字幕",
                    color = if (isSubtitleHidden) AppColors.Accent else AppColors.TextSecondary,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            if (!isSubtitleHidden) {
                Text(
                    text = uiState.subtitleDisplayMode.label,
                    color = AppColors.TextSecondary,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(7.dp))
                        .background(AppColors.Surface)
                        .clickable(onClick = onCycleSubtitleMode)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (uiState.playlist.size > 1) {
                IconButton(onClick = onPrevVideo, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "上一个视频",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(onClick = onNextVideo, modifier = Modifier.size(30.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "下一个视频",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(30.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "全屏播放",
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Row 2: Sleek slim progress bar with timestamps
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = FormatUtils.formatDuration(shownMs),
                color = AppColors.TextSecondary,
                fontSize = 11.sp
            )

            SlimPlayerSlider(
                value = if (isDraggingSlider) {
                    sliderPos
                } else {
                    (uiState.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                },
                onValueChange = { fraction ->
                    isDraggingSlider = true
                    sliderPos = fraction
                },
                onValueChangeFinished = {
                    isDraggingSlider = false
                    onSeekTo((sliderPos * duration).toLong())
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            )

            Text(
                text = FormatUtils.formatDuration(uiState.durationMs),
                color = AppColors.TextTertiary,
                fontSize = 11.sp
            )
        }

        // Row 3: 5-button transport row (上一句 | -5秒 | 播放/暂停 | +5秒 | 下一句)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            TransportActionButton(
                icon = Icons.Rounded.SkipPrevious,
                label = "上一句",
                onClick = onPrevSentence
            )

            TransportActionButton(
                icon = Icons.Rounded.Replay5,
                label = "-5秒",
                onClick = { onSeekRelative(-5_000L) }
            )

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(AppColors.SurfaceElevated)
                    .border(1.dp, AppColors.Divider, CircleShape)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (uiState.isPlaying) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }

            TransportActionButton(
                icon = Icons.Rounded.Forward5,
                label = "+5秒",
                onClick = { onSeekRelative(5_000L) }
            )

            TransportActionButton(
                icon = Icons.Rounded.SkipNext,
                label = "下一句",
                onClick = onNextSentence
            )
        }
    }
}

@Composable
private fun TransportActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = AppColors.TextPrimary,
            modifier = Modifier.size(24.dp)
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = AppColors.TextTertiary,
            fontSize = 10.sp
        )
    }
}

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SlimPlayerSlider(
    value: Float,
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
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(Color.White)
            )
        },
        track = { sliderState ->
            val range = (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                .coerceAtLeast(0.0001f)
            val fraction = ((sliderState.value - sliderState.valueRange.start) / range).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.22f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .height(3.5.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White)
                )
            }
        },
        modifier = modifier.height(26.dp)
    )
}

@Composable
private fun VideoControlsOverlay(
    uiState: PlayerUiState,
    isFullscreen: Boolean,
    onTogglePlayPause: () -> Unit,
    onSeekRelative: (Long) -> Unit,
    onSeekTo: (Long) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onCycleSubtitleMode: () -> Unit,
    onToggleSubtitlesVisible: () -> Unit,
    onCycleVolumeBoost: () -> Unit,
    onCycleSubtitlePosition: () -> Unit,
    onCycleSubtitleBgAlpha: () -> Unit
) {
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderPos by remember { mutableFloatStateOf(0f) }
    val duration = uiState.durationMs.coerceAtLeast(1L)
    val isSubtitleHidden = uiState.subtitleDisplayMode == SubtitleDisplayMode.HIDDEN

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.42f))
    ) {
        // Top row inside video overlay
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.End
        ) {
            if (uiState.playlist.size > 1) {
                IconButton(onClick = onPrevVideo, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "上一个视频",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                IconButton(onClick = onNextVideo, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "下一个视频",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Dedicated 1-tap Hide / Show Subtitle button in fullscreen
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isSubtitleHidden) AppColors.Accent.copy(alpha = 0.28f) else Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onToggleSubtitlesVisible)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = if (isSubtitleHidden) Icons.Outlined.Subtitles else Icons.Outlined.SubtitlesOff,
                    contentDescription = if (isSubtitleHidden) "显示字幕" else "隐藏字幕",
                    tint = if (isSubtitleHidden) AppColors.Accent else Color.White,
                    modifier = Modifier.size(13.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (isSubtitleHidden) "显示字幕" else "隐藏字幕",
                    color = if (isSubtitleHidden) AppColors.Accent else Color.White,
                    fontSize = 11.sp
                )
            }

            Spacer(modifier = Modifier.width(6.dp))

            // Quick fullscreen subtitle background opacity pill
            val bgPct = (uiState.fullscreenSubtitleBgAlpha * 100).toInt()
            Text(
                text = if (bgPct == 0) "无背景" else "背景 $bgPct%",
                color = Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onCycleSubtitleBgAlpha)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Quick fullscreen subtitle position pill
            Text(
                text = "位置 ${(uiState.fullscreenSubtitlePosition * 100).toInt()}%",
                color = AppColors.Accent,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onCycleSubtitlePosition)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            Spacer(modifier = Modifier.width(6.dp))

            // Quick volume boost pill
            Text(
                text = "音量 ${(uiState.volumeBoost * 100).toInt()}%",
                color = if (uiState.volumeBoost > 1.05f) AppColors.SubtitleTag else Color.White,
                fontSize = 11.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .clickable(onClick = onCycleVolumeBoost)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )

            if (!isSubtitleHidden) {
                Spacer(modifier = Modifier.width(6.dp))

                // Quick subtitle mode pill
                Text(
                    text = uiState.subtitleDisplayMode.label,
                    color = Color.White,
                    fontSize = 11.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable(onClick = onCycleSubtitleMode)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        // Center playback buttons: -5s | Play/Pause | +5s
        Row(
            modifier = Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(26.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { onSeekRelative(-5_000L) }) {
                Icon(
                    imageVector = Icons.Rounded.Replay5,
                    contentDescription = "后退5秒",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (uiState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (uiState.isPlaying) "暂停" else "播放",
                    tint = Color.White,
                    modifier = Modifier.size(34.dp)
                )
            }

            IconButton(onClick = { onSeekRelative(5_000L) }) {
                Icon(
                    imageVector = Icons.Rounded.Forward5,
                    contentDescription = "快进5秒",
                    tint = Color.White,
                    modifier = Modifier.size(30.dp)
                )
            }
        }

        // Bottom seek bar + time + fullscreen button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val shownMs = if (isDraggingSlider) (sliderPos * duration).toLong() else uiState.currentPositionMs
            Text(
                text = FormatUtils.formatDuration(shownMs),
                color = Color.White,
                fontSize = 11.sp
            )

            SlimPlayerSlider(
                value = if (isDraggingSlider) {
                    sliderPos
                } else {
                    (uiState.currentPositionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                },
                onValueChange = { fraction ->
                    isDraggingSlider = true
                    sliderPos = fraction
                },
                onValueChangeFinished = {
                    isDraggingSlider = false
                    onSeekTo((sliderPos * duration).toLong())
                },
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp)
            )

            Text(
                text = FormatUtils.formatDuration(uiState.durationMs),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp
            )

            IconButton(onClick = onToggleFullscreen, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                    contentDescription = if (isFullscreen) "退出全屏" else "全屏",
                    tint = Color.White,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun SentenceStudyControlBar(
    uiState: PlayerUiState,
    onPrevSentence: () -> Unit,
    onReplaySentence: () -> Unit,
    onToggleLoop: () -> Unit,
    onNextSentence: () -> Unit,
    onToggleAutoPause: () -> Unit,
    onToggleSlowSpeed: () -> Unit,
    onClose: () -> Unit
) {
    val currentNum = (uiState.focusCueForStudy?.index ?: -1) + 1
    val totalNum = uiState.externalCues.size

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppColors.Surface)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (totalNum > 0) "逐句精听 · 第 $currentNum / $totalNum 句" else "逐句精听（无字幕时 ±5 秒）",
                color = AppColors.TextSecondary,
                fontSize = 12.sp,
                modifier = Modifier.weight(1f)
            )
            MiniTogglePill(
                label = "句末暂停",
                active = uiState.autoPauseAfterSentence,
                onClick = onToggleAutoPause
            )
            Spacer(modifier = Modifier.width(6.dp))
            MiniTogglePill(
                label = if (uiState.playbackSpeed < 0.9f) "0.75x中" else "0.75x慢速",
                active = uiState.playbackSpeed < 0.9f,
                onClick = onToggleSlowSpeed
            )
            Spacer(modifier = Modifier.width(4.dp))
            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "收起",
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudyBarButton(
                icon = Icons.Rounded.SkipPrevious,
                label = "上一句",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onPrevSentence
            )
            StudyBarButton(
                icon = Icons.Rounded.Replay,
                label = "重播本句",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onReplaySentence
            )
            StudyBarButton(
                icon = Icons.Rounded.RepeatOne,
                label = if (uiState.isSingleSentenceLoop) "循环中" else "单句循环",
                active = uiState.isSingleSentenceLoop,
                modifier = Modifier.weight(1f),
                onClick = onToggleLoop
            )
            StudyBarButton(
                icon = Icons.Rounded.SkipNext,
                label = "下一句",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onNextSentence
            )
        }
    }
}

@Composable
private fun ShadowingControlBar(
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
            .background(AppColors.Surface)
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
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.weight(1f)
                )
            }

            IconButton(onClick = onClose, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "收起",
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudyBarButton(
                icon = Icons.AutoMirrored.Rounded.VolumeUp,
                label = "听原音",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onPlayOriginal
            )
            StudyBarButton(
                icon = if (uiState.isRecording) Icons.Rounded.Stop else Icons.Outlined.Mic,
                label = if (uiState.isRecording) "停止录音" else "跟读录音",
                active = uiState.isRecording,
                activeColor = AppColors.RecordingRed,
                modifier = Modifier.weight(1f),
                onClick = onToggleRecord
            )
            StudyBarButton(
                icon = Icons.Rounded.GraphicEq,
                label = if (uiState.isPlayingShadowing) "播放中" else "听录音",
                active = uiState.isPlayingShadowing,
                modifier = Modifier.weight(1f),
                onClick = onPlayMine
            )
            StudyBarButton(
                icon = Icons.Rounded.Replay,
                label = "原音+跟读",
                active = false,
                modifier = Modifier.weight(1f),
                onClick = onCompareBoth
            )
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenPlayerLayout(
    viewModel: PlayerViewModel,
    uiState: PlayerUiState,
    displayPrimary: String,
    displaySecondary: String,
    showOverlay: Boolean,
    onToggleOverlay: () -> Unit,
    onExitFullscreen: () -> Unit
) {
    var containerHeightPx by remember { mutableFloatStateOf(1f) }
    var isDraggingSubtitle by remember { mutableStateOf(false) }
    val latestSubtitlePos by rememberUpdatedState(uiState.fullscreenSubtitlePosition)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.PureBlack)
            .onSizeChanged { size ->
                containerHeightPx = size.height.toFloat().coerceAtLeast(1f)
            }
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
            update = { pv ->
                if (pv.player !== viewModel.exoPlayer) pv.player = viewModel.exoPlayer
                pv.keepScreenOn = uiState.isPlaying
                pv.subtitleView?.visibility = View.GONE
            },
            modifier = Modifier.fillMaxSize()
        )

        // Overlay translated subtitles at user-customized vertical position (0% top edge .. 100% bottom edge, draggable)
        if (uiState.subtitleDisplayMode != SubtitleDisplayMode.HIDDEN &&
            (displayPrimary.isNotBlank() || displaySecondary.isNotBlank())
        ) {
            val verticalBias = (uiState.fullscreenSubtitlePosition * 2f - 1f).coerceIn(-1.0f, 1.0f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(BiasAlignment(horizontalBias = 0f, verticalBias = verticalBias))
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragStart = { isDraggingSubtitle = true },
                            onDragEnd = { isDraggingSubtitle = false },
                            onDragCancel = { isDraggingSubtitle = false },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                val delta = dragAmount / containerHeightPx
                                viewModel.setFullscreenSubtitlePosition(latestSubtitlePos + delta)
                            }
                        )
                    }
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Color.Black.copy(
                            alpha = if (isDraggingSubtitle) {
                                maxOf(uiState.fullscreenSubtitleBgAlpha, 0.45f)
                            } else {
                                uiState.fullscreenSubtitleBgAlpha
                            }
                        )
                    )
                    .border(
                        width = if (isDraggingSubtitle) 1.5.dp else 0.dp,
                        color = if (isDraggingSubtitle) AppColors.Accent else Color.Transparent,
                        shape = RoundedCornerShape(10.dp)
                    )
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                val textShadow = remember {
                    Shadow(
                        color = Color.Black.copy(alpha = 0.88f),
                        offset = Offset(1.5f, 1.5f),
                        blurRadius = 4f
                    )
                }
                if (isDraggingSubtitle) {
                    Text(
                        text = "上下拖动调整字幕位置 · ${(uiState.fullscreenSubtitlePosition * 100).toInt()}%",
                        color = AppColors.Accent,
                        fontSize = 11.sp,
                        modifier = Modifier.padding(bottom = 4.dp)
                    )
                }
                if (displayPrimary.isNotBlank()) {
                    val fsPrimary = (uiState.primarySubtitleSizeSp * 0.85f).coerceIn(13f, 32f)
                    Text(
                        text = displayPrimary,
                        color = Color.White,
                        fontSize = fsPrimary.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        lineHeight = (fsPrimary * 1.35f).sp,
                        style = TextStyle(shadow = textShadow)
                    )
                }
                if (displaySecondary.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    val fsSecondary = (uiState.secondarySubtitleSizeSp * 0.88f).coerceIn(11f, 26f)
                    Text(
                        text = displaySecondary,
                        color = Color(0xFFE0E0E8),
                        fontSize = fsSecondary.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = (fsSecondary * 1.38f).sp,
                        style = TextStyle(shadow = textShadow)
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showOverlay,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize()
        ) {
            VideoControlsOverlay(
                uiState = uiState,
                isFullscreen = true,
                onTogglePlayPause = viewModel::togglePlayPause,
                onSeekRelative = viewModel::seekRelative,
                onSeekTo = viewModel::seekTo,
                onPrevVideo = viewModel::playPreviousInPlaylist,
                onNextVideo = viewModel::playNextInPlaylist,
                onToggleFullscreen = onExitFullscreen,
                onCycleSubtitleMode = viewModel::cycleSubtitleDisplayMode,
                onToggleSubtitlesVisible = viewModel::toggleSubtitlesVisible,
                onCycleVolumeBoost = viewModel::cycleVolumeBoost,
                onCycleSubtitlePosition = viewModel::cycleFullscreenSubtitlePosition,
                onCycleSubtitleBgAlpha = viewModel::cycleFullscreenSubtitleBgAlpha
            )
        }

        // Transient status toast in fullscreen
        AnimatedVisibility(
            visible = uiState.statusMessage != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 46.dp)
        ) {
            uiState.statusMessage?.let { msg ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xE6222228))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = msg,
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
private fun BottomStudyButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tint = if (active) AppColors.Accent else AppColors.TextPrimary
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(23.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = if (active) AppColors.Accent else AppColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun StudyBarButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color = AppColors.Accent,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) activeColor.copy(alpha = 0.18f) else AppColors.SurfaceElevated)
            .border(
                width = 1.dp,
                color = if (active) activeColor else Color.Transparent,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (active) activeColor else AppColors.TextPrimary,
            modifier = Modifier.size(19.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            color = if (active) activeColor else AppColors.TextSecondary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun MiniTogglePill(
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = if (active) AppColors.Background else AppColors.TextSecondary,
        fontSize = 11.sp,
        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) AppColors.TextPrimary else AppColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    )
}

private fun resolveSubtitleTexts(uiState: PlayerUiState): Pair<String, String> {
    val rawPrimary: String
    val rawSecondary: String
    if (uiState.hasExternalSubtitles) {
        val cue = uiState.activeExternalCue
        rawPrimary = cue?.primaryText.orEmpty()
        rawSecondary = cue?.secondaryText.orEmpty()
    } else {
        rawPrimary = uiState.liveEmbeddedPrimary
        rawSecondary = uiState.liveEmbeddedSecondary
    }

    return when (uiState.subtitleDisplayMode) {
        SubtitleDisplayMode.BILINGUAL -> rawPrimary to rawSecondary
        SubtitleDisplayMode.ENGLISH_ONLY -> rawPrimary to ""
        SubtitleDisplayMode.CHINESE_ONLY -> {
            if (rawSecondary.isNotBlank()) "" to rawSecondary else rawPrimary to ""
        }
        SubtitleDisplayMode.HIDDEN -> "" to ""
    }
}
