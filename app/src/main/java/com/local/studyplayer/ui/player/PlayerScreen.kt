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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.SubtitlesOff
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalTextToolbar
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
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
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.data.subtitle.WordTimingEngine
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    viewModel: PlayerViewModel,
    onBack: () -> Unit,
    onOpenVocabBook: () -> Unit
) {
    val context = LocalContext.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsState()

    var showControlsOverlay by remember { mutableStateOf(false) }
    var showTranscriptSheet by remember { mutableStateOf(false) }
    var showMoreSheet by remember { mutableStateOf(false) }
    var showTranslateSheet by remember { mutableStateOf(false) }
    var editingCue by remember { mutableStateOf<SubtitleCue?>(null) }
    var isFullscreen by remember { mutableStateOf(false) }

    val systemClipboard = LocalClipboardManager.current
    val focusManager = LocalFocusManager.current
    val clipboardProxy = remember(systemClipboard) { SelectionCaptureClipboardManager(systemClipboard) }
    val selectionToolbar = remember { SubtitleSelectionToolbar() }
    var selectionClearVersion by remember { mutableIntStateOf(0) }
    val clearActiveSubtitleSelection: () -> Unit = {
        focusManager.clearFocus(force = true)
        selectionToolbar.hideAfterAction()
        selectionClearVersion += 1
    }
    val selectionColors = remember(uiState.subtitleSelectionBgColor) {
        val accent = Color(uiState.subtitleSelectionBgColor)
        TextSelectionColors(
            handleColor = accent,
            backgroundColor = accent.copy(alpha = 0.42f)
        )
    }

    LaunchedEffect(uiState.isPlaying, isFullscreen) {
        if (uiState.isPlaying) {
            selectionToolbar.hideAfterAction()
        }
    }

    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.loadExternalSubtitleUri(uri)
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

    // Manage orientation & system bar icon contrast (black status bar + light/dark bottom dock in portrait)
    DisposableEffect(isFullscreen, uiState.playerDarkTheme) {
        val window = activity?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = !uiState.playerDarkTheme
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose {
            activity?.window?.let { win ->
                val controller = WindowCompat.getInsetsController(win, win.decorView)
                controller.isAppearanceLightStatusBars = false
                controller.isAppearanceLightNavigationBars = false
                if (isFullscreen) {
                    activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    controller.show(WindowInsetsCompat.Type.systemBars())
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

    val density = LocalDensity.current
    val statusBarTopPx = if (isFullscreen) 0 else WindowInsets.statusBars.getTop(density)
    var rootOriginInRoot by remember { mutableStateOf(Offset.Zero) }
    var rootSizePx by remember { mutableStateOf(IntSize.Zero) }

    CompositionLocalProvider(
        LocalTextToolbar provides selectionToolbar,
        LocalClipboardManager provides clipboardProxy,
        LocalTextSelectionColors provides selectionColors
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .onGloballyPositioned { coords ->
                    rootOriginInRoot = coords.positionInRoot()
                    rootSizePx = coords.size
                }
        ) {
            if (isFullscreen) {
                FullscreenPlayerLayout(
                    viewModel = viewModel,
                    uiState = uiState,
                    displayPrimary = displayPrimary,
                    displaySecondary = displaySecondary,
                    showOverlay = showControlsOverlay,
                    selectionToolbar = selectionToolbar,
                    selectionClearVersion = selectionClearVersion,
                    onClearSelection = clearActiveSubtitleSelection,
                    onToggleOverlay = { showControlsOverlay = !showControlsOverlay },
                    onExitFullscreen = { isFullscreen = false }
                )
            } else {
                TranscriptStudyPortraitLayout(
                    viewModel = viewModel,
                    uiState = uiState,
                    displayPrimary = displayPrimary,
                    displaySecondary = displaySecondary,
                    showOverlay = showControlsOverlay,
                    selectionToolbar = selectionToolbar,
                    selectionClearVersion = selectionClearVersion,
                    onClearSelection = clearActiveSubtitleSelection,
                    onToggleOverlay = { showControlsOverlay = !showControlsOverlay },
                    onBack = {
                        viewModel.stopForExitPlayer()
                        onBack()
                    },
                    onOpenMore = { showMoreSheet = true },
                    onToggleFullscreen = { isFullscreen = true },
                    onPickSubtitle = { subtitlePickerLauncher.launch(arrayOf("*/*")) },
                    onEditCue = { cue ->
                        viewModel.pauseForSubtitleEdit()
                        editingCue = cue
                    },
                    onAnalyzeCue = { cue ->
                        viewModel.analyzeSubtitleCue(cue)
                    },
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

            // Floating selection toolbar anchored directly above the selected text: 复制 | 全选 | 翻译 | 加入生词
            SubtitleSelectionTopActionBar(
                toolbar = selectionToolbar,
                clipboardProxy = clipboardProxy,
                containerOriginInRoot = rootOriginInRoot,
                containerSize = rootSizePx,
                topSafeInsetPx = statusBarTopPx,
                onCopied = { viewModel.showMessage("已复制选中字幕") },
                onAlreadyAllSelected = { viewModel.showMessage("已全选当前字幕") },
                onTranslateSelected = { selectedText ->
                    viewModel.translateSelectedSubtitleText(selectedText)
                    showTranslateSheet = true
                },
                onAddToVocabSelected = { selectedText ->
                    viewModel.addSelectedTextToVocab(selectedText)
                },
                modifier = Modifier.align(Alignment.TopStart)
            )
        }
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
            onAddToVocab = viewModel::addTranslationResultToVocab,
            onDismiss = { showTranslateSheet = false }
        )
    }

    if (showMoreSheet) {
        MoreSettingsSheet(
            uiState = uiState,
            onSelectSubtitleMode = viewModel::setSubtitleDisplayMode,
            onChangeScreenBrightness = viewModel::setScreenBrightness,
            onChangeFullscreenSubtitlePosition = viewModel::setFullscreenSubtitlePosition,
            onChangeFullscreenSubtitleBgAlpha = viewModel::setFullscreenSubtitleBgAlpha,
            onToggleBackgroundPlayback = viewModel::setBackgroundPlaybackEnabled,
            onAdjustOffset = viewModel::adjustSubtitleOffset,
            onResetOffset = viewModel::resetSubtitleOffset,
            onSelectEmbeddedTrack = viewModel::selectEmbeddedTrack,
            onToggleFullscreen = { isFullscreen = true },
            onOpenTranscript = { showTranscriptSheet = true },
            onOpenVocabBook = onOpenVocabBook,
            onToggleFavorite = viewModel::toggleFavorite,
            onToggleWordFollow = viewModel::setWordFollowEnabled,
            onChangeFullscreenWordHighlightColor = viewModel::setFullscreenWordHighlightColor,
            onChangeSubtitleSelectionBgColor = viewModel::setSubtitleSelectionBgColor,
            onTogglePlayerDarkTheme = viewModel::setPlayerDarkTheme,
            onDismiss = { showMoreSheet = false }
        )
    }

    uiState.analyzingCue?.let { cue ->
        SentenceAnalysisSheet(
            sentence = cue.primaryText,
            fallbackTranslation = cue.secondaryText,
            isLoading = uiState.isAnalyzingSentence,
            result = uiState.sentenceAnalysisResult,
            errorMessage = uiState.sentenceAnalysisError,
            aiConfig = uiState.aiApiConfig,
            isDarkTheme = uiState.playerDarkTheme,
            onReanalyze = viewModel::reanalyzeCurrentSubtitleCue,
            onSaveLlmConfig = viewModel::saveLlmApiConfig,
            onDismiss = viewModel::dismissSentenceAnalysis
        )
    }

    editingCue?.let { cue ->
        val canMergeNext = cue.index + 1 in uiState.externalCues.indices
        SubtitleEditDialog(
            cue = cue,
            canMergeNext = canMergeNext,
            isDarkTheme = uiState.playerDarkTheme,
            onSave = { newStart, newEnd, newPrimary, newSecondary ->
                viewModel.updateSubtitleCue(cue.index, newStart, newEnd, newPrimary, newSecondary)
                editingCue = null
            },
            onDelete = {
                viewModel.deleteSubtitleCue(cue.index)
                editingCue = null
            },
            onSplit = { startMs, endMs, primaryText, secondaryText, primaryCursor, secondaryCursor ->
                viewModel.splitSubtitleCue(
                    cueIndex = cue.index,
                    draftStartMs = startMs,
                    draftEndMs = endMs,
                    draftPrimary = primaryText,
                    draftSecondary = secondaryText,
                    primaryCursor = primaryCursor,
                    secondaryCursor = secondaryCursor
                )
                editingCue = null
            },
            onMergeNext = { startMs, endMs, primaryText, secondaryText ->
                viewModel.mergeSubtitleCueWithNext(
                    cueIndex = cue.index,
                    draftStartMs = startMs,
                    draftEndMs = endMs,
                    draftPrimary = primaryText,
                    draftSecondary = secondaryText
                )
                editingCue = null
            },
            onDismiss = { editingCue = null }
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
    onCycleSubtitlePosition: () -> Unit,
    onCycleSubtitleBgAlpha: () -> Unit,
    onCycleWordHighlightColor: () -> Unit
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

            if (!isSubtitleHidden && uiState.wordFollowEnabled) {
                Spacer(modifier = Modifier.width(6.dp))

                // Quick fullscreen word highlight color cycler pill
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.6f))
                        .clickable(onClick = onCycleWordHighlightColor)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(Color(uiState.fullscreenWordHighlightColor))
                            .border(0.8.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "词色",
                        color = Color.White,
                        fontSize = 11.sp
                    )
                }
            }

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

@OptIn(UnstableApi::class)
@Composable
private fun FullscreenPlayerLayout(
    viewModel: PlayerViewModel,
    uiState: PlayerUiState,
    displayPrimary: String,
    displaySecondary: String,
    showOverlay: Boolean,
    selectionToolbar: SubtitleSelectionToolbar,
    selectionClearVersion: Int,
    onClearSelection: () -> Unit,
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
                onClick = {
                    if (selectionToolbar.consumeSelectionIfActiveOrJustDismissed()) {
                        onClearSelection()
                    } else {
                        onToggleOverlay()
                    }
                }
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

        // Overlay translated subtitles at user-customized vertical position (0% top edge .. 100% bottom edge)
        if (uiState.subtitleDisplayMode != SubtitleDisplayMode.HIDDEN &&
            (displayPrimary.isNotBlank() || displaySecondary.isNotBlank())
        ) {
            val verticalBias = (uiState.fullscreenSubtitlePosition * 2f - 1f).coerceIn(-1.0f, 1.0f)
            val dragModifier = if (uiState.isPlaying) {
                Modifier.pointerInput(Unit) {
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
            } else {
                Modifier
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .align(BiasAlignment(horizontalBias = 0f, verticalBias = verticalBias))
                    .padding(horizontal = 24.dp, vertical = 2.dp)
                    .then(dragModifier)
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

                val subtitleLinesContent: @Composable () -> Unit = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (displayPrimary.isNotBlank()) {
                            val wordRanges = remember(displayPrimary) {
                                WordTimingEngine.findWordCharRanges(displayPrimary)
                            }
                            val activeWordRange = if (
                                uiState.wordFollowEnabled &&
                                uiState.hasExternalSubtitles &&
                                uiState.activeCueIndex >= 0
                            ) {
                                wordRanges.getOrNull(uiState.activeWordIndex)
                            } else {
                                null
                            }
                            val highlightColor = Color(uiState.fullscreenWordHighlightColor)
                            val annotatedPrimary = remember(
                                displayPrimary,
                                activeWordRange,
                                uiState.fullscreenWordHighlightColor
                            ) {
                                buildAnnotatedString {
                                    append(displayPrimary)
                                    if (activeWordRange != null &&
                                        activeWordRange.first >= 0 &&
                                        activeWordRange.last < displayPrimary.length
                                    ) {
                                        addStyle(
                                            style = SpanStyle(
                                                color = highlightColor,
                                                fontWeight = FontWeight.ExtraBold
                                            ),
                                            start = activeWordRange.first,
                                            end = activeWordRange.last + 1
                                        )
                                    }
                                }
                            }
                            Text(
                                text = annotatedPrimary,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                lineHeight = 19.sp,
                                style = TextStyle(shadow = textShadow)
                            )
                        }
                        if (displaySecondary.isNotBlank()) {
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = displaySecondary,
                                color = Color(0xFFE0E0E8),
                                fontSize = 12.sp,
                                textAlign = TextAlign.Center,
                                lineHeight = 17.sp,
                                style = TextStyle(shadow = textShadow)
                            )
                        }
                    }
                }

                if (!uiState.isPlaying) {
                    key(selectionClearVersion) {
                        SelectionContainer {
                            subtitleLinesContent()
                        }
                    }
                } else {
                    subtitleLinesContent()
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
                onCycleSubtitlePosition = viewModel::cycleFullscreenSubtitlePosition,
                onCycleSubtitleBgAlpha = viewModel::cycleFullscreenSubtitleBgAlpha,
                onCycleWordHighlightColor = viewModel::cycleFullscreenWordHighlightColor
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
