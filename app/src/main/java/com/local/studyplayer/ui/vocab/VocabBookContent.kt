package com.local.studyplayer.ui.vocab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.media.PronunciationPlayer
import com.local.studyplayer.data.model.VocabWord
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.vocab.EbbinghausScheduler
import com.local.studyplayer.ui.theme.AppColors
import java.util.Locale

private val EbbinghausPurple = Color(0xFF9B7BFF)
private val EbbinghausAmber = Color(0xFFFBBF24)

/**
 * Full-screen Vocabulary Book page used when opened directly from inside the Player.
 */
@Composable
fun VocabStandaloneScreen(
    viewModel: VocabViewModel,
    onBack: () -> Unit,
    onStartReview: () -> Unit
) {
    BackHandler(onBack = onBack)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    tint = AppColors.TextPrimary
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "生词本 · 艾宾浩斯学习",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "按遗忘曲线科学安排复习节点",
                    color = AppColors.TextTertiary,
                    fontSize = 11.sp
                )
            }
        }

        VocabBookContent(
            viewModel = viewModel,
            onStartReview = onStartReview,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * Reusable Vocabulary Book & Ebbinghaus Forgetting Curve Dashboard.
 * Embedded both as a tab in LibraryScreen and in VocabStandaloneScreen.
 */
@Composable
fun VocabBookContent(
    viewModel: VocabViewModel,
    onStartReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    var showAddSheet by remember { mutableStateOf(false) }
    var editingWord by remember { mutableStateOf<VocabWord?>(null) }

    val pronunciationPlayer = remember(context) { PronunciationPlayer(context) }
    DisposableEffect(pronunciationPlayer) {
        onDispose { pronunciationPlayer.release() }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshClock()
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Ebbinghaus Forgetting Curve Dashboard Card
            item(key = "ebbinghaus_dashboard") {
                EbbinghausDashboardCard(
                    uiState = uiState,
                    onStartDueReview = {
                        if (viewModel.startDueReviewSession()) {
                            onStartReview()
                        }
                    },
                    onStartStudyAhead = {
                        if (viewModel.startStudyAheadSession()) {
                            onStartReview()
                        }
                    },
                    onAddWordClick = { showAddSheet = true }
                )
            }

            // 2. Search + Filter Row
            item(key = "vocab_controls") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = uiState.searchQuery,
                        onValueChange = viewModel::setSearchQuery,
                        placeholder = {
                            Text("搜索生词、释义或视频例句…", color = AppColors.TextTertiary, fontSize = 13.sp)
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Search,
                                contentDescription = null,
                                tint = AppColors.TextTertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Accent,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary,
                            cursorColor = AppColors.Accent,
                            focusedContainerColor = AppColors.Surface,
                            unfocusedContainerColor = AppColors.Surface
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        VocabFilter.entries.forEach { filter ->
                            val count = when (filter) {
                                VocabFilter.ALL -> uiState.words.size
                                VocabFilter.DUE -> uiState.dueCount
                                VocabFilter.LEARNING -> uiState.learningCount
                                VocabFilter.MASTERED -> uiState.masteredCount
                            }
                            val selected = uiState.filter == filter
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(if (selected) AppColors.TextPrimary else AppColors.Surface)
                                    .border(
                                        1.dp,
                                        if (selected) AppColors.TextPrimary else AppColors.Divider,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { viewModel.setFilter(filter) }
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${filter.label} ($count)",
                                    color = if (selected) AppColors.Background else AppColors.TextSecondary,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }

            // 3. Empty state or Word Cards
            val displayWords = uiState.filteredWords
            if (displayWords.isEmpty()) {
                item(key = "vocab_empty") {
                    VocabEmptyStateCard(
                        hasAnyWords = uiState.words.isNotEmpty(),
                        onAddWordClick = { showAddSheet = true }
                    )
                }
            } else {
                items(displayWords, key = { it.id }) { word ->
                    VocabWordCard(
                        word = word,
                        nowMs = uiState.nowMs,
                        onSpeak = {
                            val audioUrl = word.usAudioUrl.ifBlank {
                                word.ukAudioUrl.ifBlank {
                                    if (!BaiduTranslateClient.isPredominantlyChinese(word.word)) {
                                        BaiduTranslateClient.buildVoiceAudioUrl(word.word, accentType = 2)
                                    } else {
                                        null
                                    }
                                }
                            }
                            val locale = if (BaiduTranslateClient.isPredominantlyChinese(word.word)) {
                                Locale.SIMPLIFIED_CHINESE
                            } else {
                                Locale.US
                            }
                            pronunciationPlayer.play(word.word, audioUrl, locale)
                        },
                        onEdit = { editingWord = word },
                        onResetCurve = { viewModel.resetWordCurve(word.id) },
                        onDelete = { viewModel.deleteWord(word.id) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(32.dp)) }
        }

        // Floating toast status banner
        uiState.statusMessage?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 18.dp, start = 20.dp, end = 20.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color(0xEE1F242D))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 12.sp
                )
            }
        }
    }

    if (showAddSheet) {
        VocabEditBottomSheet(
            initialWord = null,
            isLookingUp = uiState.isLookingUpWord,
            onAutoLookup = viewModel::lookupDraftWord,
            onSave = { w, m, p, ctx, note ->
                viewModel.addManualWord(w, m, p, ctx, note)
                showAddSheet = false
            },
            onDismiss = { showAddSheet = false }
        )
    }

    editingWord?.let { target ->
        VocabEditBottomSheet(
            initialWord = target,
            isLookingUp = uiState.isLookingUpWord,
            onAutoLookup = viewModel::lookupDraftWord,
            onSave = { w, m, p, ctx, note ->
                viewModel.updateWord(target, w, m, p, ctx, note)
                editingWord = null
            },
            onDismiss = { editingWord = null }
        )
    }
}

@Composable
private fun EbbinghausDashboardCard(
    uiState: VocabUiState,
    onStartDueReview: () -> Unit,
    onStartStudyAhead: () -> Unit,
    onAddWordClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF1D1E28), AppColors.Surface)
                )
            )
            .border(1.dp, AppColors.Divider, RoundedCornerShape(16.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Title Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Timeline,
                contentDescription = null,
                tint = EbbinghausPurple,
                modifier = Modifier.size(19.dp)
            )
            Spacer(modifier = Modifier.width(7.dp))
            Text(
                text = "艾宾浩斯遗忘曲线",
                color = AppColors.TextPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f)
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppColors.SubtitleTag.copy(alpha = 0.14f))
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "今日已复习 ${uiState.todayReviewedCount} 次",
                    color = AppColors.SubtitleTag,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        // 4 KPI Stats
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DashboardStatTile(
                value = uiState.dueCount.toString(),
                label = "待复习",
                accent = if (uiState.dueCount > 0) AppColors.SubtitleTag else AppColors.TextSecondary,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                value = uiState.learningCount.toString(),
                label = "学习中",
                accent = AppColors.Accent,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                value = uiState.masteredCount.toString(),
                label = "已掌握",
                accent = EbbinghausPurple,
                modifier = Modifier.weight(1f)
            )
            DashboardStatTile(
                value = uiState.words.size.toString(),
                label = "总生词",
                accent = AppColors.TextPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        // Visual Ebbinghaus Curve + 8-stage distribution
        EbbinghausCurveChart(
            stageCounts = uiState.stageDistribution,
            modifier = Modifier.fillMaxWidth()
        )

        // Next review countdown hint when no words are immediately due
        if (uiState.dueCount == 0 && uiState.words.isNotEmpty()) {
            val nextMs = uiState.nextUpcomingReviewMs
            val countdown = if (nextMs != null) {
                "距离下一批艾宾浩斯复习还有 ${EbbinghausScheduler.formatDueCountdown(nextMs, uiState.nowMs)}"
            } else {
                "所有生词已完成当前阶段巩固"
            }
            Text(
                text = countdown,
                color = AppColors.TextSecondary,
                fontSize = 12.sp
            )
        }

        // Action CTA row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val hasDue = uiState.dueCount > 0
            val hasAny = uiState.words.isNotEmpty()
            Button(
                onClick = if (hasDue) onStartDueReview else onStartStudyAhead,
                enabled = hasAny,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (hasDue) EbbinghausPurple else AppColors.Accent,
                    contentColor = Color.White,
                    disabledContainerColor = AppColors.SurfaceElevated,
                    disabledContentColor = AppColors.TextTertiary
                ),
                shape = RoundedCornerShape(11.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = when {
                        hasDue -> "开始艾宾浩斯复习 (${uiState.dueCount})"
                        hasAny -> "提前巩固复习"
                        else -> "暂无生词可复习"
                    },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }

            if (hasDue && uiState.words.size > uiState.dueCount) {
                OutlinedButton(
                    onClick = onStartStudyAhead,
                    shape = RoundedCornerShape(11.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = "全部巩固",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp
                    )
                }
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(AppColors.SurfaceElevated)
                    .border(1.dp, AppColors.Divider, RoundedCornerShape(11.dp))
                    .clickable(onClick = onAddWordClick)
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Add,
                        contentDescription = "添加生词",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = "添加",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun DashboardStatTile(
    value: String,
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.Background.copy(alpha = 0.65f))
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = value,
            color = accent,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            color = AppColors.TextTertiary,
            fontSize = 11.sp
        )
    }
}

/**
 * Draws the classic Ebbinghaus forgetting/reinforcement curve across the 8 review intervals
 * (5m, 30m, 12h, 1d, 2d, 4d, 7d, 15d) with live word counts at each stage.
 */
@Composable
private fun EbbinghausCurveChart(
    stageCounts: IntArray,
    modifier: Modifier = Modifier
) {
    val nodeLabels = remember { listOf("新词", "5分", "30分", "12时", "1天", "2天", "4天", "7天", "15天") }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.Background.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
        ) {
            val w = size.width
            val h = size.height
            val padX = 14.dp.toPx()
            val topY = 8.dp.toPx()
            val bottomY = h - 10.dp.toPx()
            val usableW = (w - padX * 2f).coerceAtLeast(1f)
            val usableH = (bottomY - topY).coerceAtLeast(1f)

            // 55% target review threshold guide line
            val thresholdY = topY + usableH * 0.45f
            drawLine(
                color = Color.White.copy(alpha = 0.08f),
                start = Offset(padX, thresholdY),
                end = Offset(w - padX, thresholdY),
                strokeWidth = 1.dp.toPx()
            )

            // Unreviewed rapid forgetting dashed-like ghost curve
            val forgetPath = Path().apply {
                moveTo(padX, topY)
                cubicTo(
                    padX + usableW * 0.14f, bottomY - usableH * 0.06f,
                    padX + usableW * 0.35f, bottomY,
                    w - padX, bottomY
                )
            }
            drawPath(
                path = forgetPath,
                color = AppColors.RecordingRed.copy(alpha = 0.32f),
                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
            )

            // Ebbinghaus sawtooth reinforcement curves across the 8 intervals
            val stepCount = nodeLabels.size - 1
            val stepW = usableW / stepCount
            val curvePath = Path()
            for (i in 0 until stepCount) {
                val x0 = padX + i * stepW
                val x1 = padX + (i + 1) * stepW
                // As review stage increases, memory decays shallower before the next review point
                val dipFraction = (0.48f - i * 0.045f).coerceAtLeast(0.14f)
                val dipY = topY + usableH * dipFraction
                if (i == 0) {
                    curvePath.moveTo(x0, topY)
                }
                curvePath.quadraticTo(
                    x0 + stepW * 0.45f,
                    dipY + usableH * 0.08f,
                    x1,
                    dipY
                )
                // Vertical recall boost back toward 100% at each Ebbinghaus review node
                curvePath.lineTo(x1, topY + usableH * 0.03f)
            }
            drawPath(
                path = curvePath,
                color = EbbinghausPurple,
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Stage node dots (highlighted when user has words at that stage)
            for (i in nodeLabels.indices) {
                val x = padX + i * stepW
                val count = stageCounts.getOrElse(i) { 0 }
                val nodeY = if (i == 0) topY else topY + usableH * 0.03f
                val radius = if (count > 0) 4.2.dp.toPx() else 2.4.dp.toPx()
                val dotColor = when {
                    count > 0 && i == EbbinghausScheduler.MAX_STAGE -> AppColors.SubtitleTag
                    count > 0 -> AppColors.Accent
                    else -> AppColors.TextTertiary.copy(alpha = 0.6f)
                }
                drawCircle(color = dotColor, radius = radius, center = Offset(x, nodeY))
            }
        }

        // Stage interval labels + count badges
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            nodeLabels.forEachIndexed { idx, label ->
                val count = stageCounts.getOrElse(idx) { 0 }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = label,
                        color = if (count > 0) AppColors.TextPrimary else AppColors.TextTertiary,
                        fontSize = 9.sp,
                        fontWeight = if (count > 0) FontWeight.SemiBold else FontWeight.Normal
                    )
                    Text(
                        text = if (count > 0) "$count" else "·",
                        color = when {
                            count > 0 && idx == EbbinghausScheduler.MAX_STAGE -> AppColors.SubtitleTag
                            count > 0 -> AppColors.Accent
                            else -> AppColors.TextTertiary.copy(alpha = 0.45f)
                        },
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun VocabWordCard(
    word: VocabWord,
    nowMs: Long,
    onSpeak: () -> Unit,
    onEdit: () -> Unit,
    onResetCurve: () -> Unit,
    onDelete: () -> Unit
) {
    val isDue = EbbinghausScheduler.isDue(word, nowMs)
    val isMastered = EbbinghausScheduler.isMastered(word)
    val stageInfo = EbbinghausScheduler.stageInfo(word.stage)
    val retention = EbbinghausScheduler.computeRetentionPercent(word, nowMs)
    val countdownLabel = EbbinghausScheduler.formatDueCountdown(word.nextReviewAtMs, nowMs)
    val phonetic = word.usPhonetic.ifBlank { word.ukPhonetic }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Surface)
            .border(
                width = 1.dp,
                color = if (isDue) AppColors.SubtitleTag.copy(alpha = 0.35f) else AppColors.Divider,
                shape = RoundedCornerShape(14.dp)
            )
            .padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Row 1: Word + Phonetic + Speaker + Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = word.word,
                        color = AppColors.TextPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (phonetic.isNotBlank()) {
                        Text(
                            text = "/$phonetic/",
                            color = AppColors.TextSecondary,
                            fontSize = 12.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            IconButton(onClick = onSpeak, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = "发音",
                    tint = AppColors.Accent,
                    modifier = Modifier.size(18.dp)
                )
            }
            IconButton(onClick = onEdit, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = "编辑",
                    tint = AppColors.TextSecondary,
                    modifier = Modifier.size(17.dp)
                )
            }
            if (word.stage > 0) {
                IconButton(onClick = onResetCurve, modifier = Modifier.size(32.dp)) {
                    Icon(
                        imageVector = Icons.Outlined.Replay,
                        contentDescription = "重置曲线",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
            IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Outlined.DeleteOutline,
                    contentDescription = "删除",
                    tint = AppColors.TextTertiary,
                    modifier = Modifier.size(17.dp)
                )
            }
        }

        // Meaning
        val displayMeaning = word.meaning.ifBlank {
            word.partsOfSpeech.take(2).joinToString("；") {
                if (it.pos.isNotBlank()) "${it.pos} ${it.meaning}" else it.meaning
            }
        }
        if (displayMeaning.isNotBlank()) {
            Text(
                text = displayMeaning,
                color = AppColors.TextPrimary.copy(alpha = 0.92f),
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
        } else {
            Text(
                text = "暂无释义（点右上角编辑可补充）",
                color = AppColors.TextTertiary,
                fontSize = 12.sp
            )
        }

        // Video subtitle context quote
        if (word.contextPrimary.isNotBlank()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColors.Background.copy(alpha = 0.7f))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = word.contextPrimary,
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (word.contextSecondary.isNotBlank()) {
                    Text(
                        text = word.contextSecondary,
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (word.sourceVideoTitle.isNotBlank()) {
                    Text(
                        text = "来源：${word.sourceVideoTitle}",
                        color = AppColors.TextTertiary.copy(alpha = 0.8f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Ebbinghaus Stage & Memory Retention Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val stageColor = when {
                isMastered -> AppColors.SubtitleTag
                word.stage == 0 -> EbbinghausAmber
                else -> EbbinghausPurple
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(stageColor.copy(alpha = 0.16f))
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${stageInfo.title} · ${word.stage}/${EbbinghausScheduler.MAX_STAGE}",
                    color = stageColor,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        if (isDue) AppColors.SubtitleTag.copy(alpha = 0.16f) else AppColors.SurfaceElevated
                    )
                    .padding(horizontal = 7.dp, vertical = 2.dp)
            ) {
                Text(
                    text = countdownLabel,
                    color = if (isDue) AppColors.SubtitleTag else AppColors.TextSecondary,
                    fontSize = 10.sp,
                    fontWeight = if (isDue) FontWeight.SemiBold else FontWeight.Normal
                )
            }

            Spacer(modifier = Modifier.weight(1f))

            if (word.lastReviewedAtMs > 0L) {
                val barColor = when {
                    retention >= 70 -> AppColors.SubtitleTag
                    retention >= 45 -> EbbinghausAmber
                    else -> AppColors.RecordingRed
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = "记忆 $retention%",
                        color = AppColors.TextTertiary,
                        fontSize = 10.sp
                    )
                    Box(
                        modifier = Modifier
                            .width(42.dp)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(AppColors.SurfaceElevated)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(retention / 100f)
                                .height(5.dp)
                                .clip(CircleShape)
                                .background(barColor)
                        )
                    }
                }
            } else {
                Text(
                    text = "尚未复习",
                    color = AppColors.TextTertiary,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun VocabEmptyStateCard(
    hasAnyWords: Boolean,
    onAddWordClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 24.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Surface)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.AutoStories,
            contentDescription = null,
            tint = EbbinghausPurple,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = if (hasAnyWords) "当前筛选下暂无生词" else "生词本还是空的",
            color = AppColors.TextPrimary,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            text = if (hasAnyWords) {
                "切换上方筛选标签或清空搜索关键词查看全部生词。"
            } else {
                "播放视频暂停时，长按字幕选中单词点击「加入生词」，或在百度翻译结果卡片点击「加入生词」，即可自动进入艾宾浩斯遗忘曲线复习计划。"
            },
            color = AppColors.TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        if (!hasAnyWords) {
            Button(
                onClick = onAddWordClick,
                colors = ButtonDefaults.buttonColors(
                    containerColor = EbbinghausPurple,
                    contentColor = Color.White
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("手动添加第一个生词", fontSize = 13.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VocabEditBottomSheet(
    initialWord: VocabWord?,
    isLookingUp: Boolean,
    onAutoLookup: (query: String, onResult: (meaning: String, phonetic: String) -> Unit) -> Unit,
    onSave: (word: String, meaning: String, phonetic: String, contextPrimary: String, note: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var wordDraft by remember(initialWord?.id) { mutableStateOf(initialWord?.word.orEmpty()) }
    var meaningDraft by remember(initialWord?.id) { mutableStateOf(initialWord?.meaning.orEmpty()) }
    var phoneticDraft by remember(initialWord?.id) {
        mutableStateOf(initialWord?.usPhonetic?.ifBlank { initialWord.ukPhonetic }.orEmpty())
    }
    var contextDraft by remember(initialWord?.id) { mutableStateOf(initialWord?.contextPrimary.orEmpty()) }
    var noteDraft by remember(initialWord?.id) { mutableStateOf(initialWord?.note.orEmpty()) }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = EbbinghausPurple,
        unfocusedBorderColor = AppColors.Divider,
        focusedTextColor = AppColors.TextPrimary,
        unfocusedTextColor = AppColors.TextPrimary,
        focusedLabelColor = EbbinghausPurple,
        unfocusedLabelColor = AppColors.TextSecondary,
        focusedContainerColor = AppColors.Background,
        unfocusedContainerColor = AppColors.Background,
        cursorColor = EbbinghausPurple
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        contentColor = AppColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialWord == null) "添加生词" else "编辑生词",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(EbbinghausPurple.copy(alpha = 0.16f))
                        .clickable(enabled = !isLookingUp && wordDraft.isNotBlank()) {
                            onAutoLookup(wordDraft) { foundMeaning, foundPhonetic ->
                                if (foundMeaning.isNotBlank()) meaningDraft = foundMeaning
                                if (foundPhonetic.isNotBlank()) phoneticDraft = foundPhonetic
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    if (isLookingUp) {
                        CircularProgressIndicator(
                            color = EbbinghausPurple,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp)
                        )
                    } else {
                        Text(
                            text = "自动查词释义",
                            color = EbbinghausPurple,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            OutlinedTextField(
                value = wordDraft,
                onValueChange = { wordDraft = it },
                label = { Text("单词 / 短语", fontSize = 12.sp) },
                placeholder = { Text("例如：serendipity 或 take for granted", color = AppColors.TextTertiary, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = meaningDraft,
                onValueChange = { meaningDraft = it },
                label = { Text("中文释义", fontSize = 12.sp) },
                placeholder = { Text("留空保存后也会尝试自动查词补充", color = AppColors.TextTertiary, fontSize = 13.sp) },
                minLines = 2,
                maxLines = 4,
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = phoneticDraft,
                onValueChange = { phoneticDraft = it },
                label = { Text("音标（可选）", fontSize = 12.sp) },
                placeholder = { Text("例如：ˌserənˈdɪpəti", color = AppColors.TextTertiary, fontSize = 13.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = contextDraft,
                onValueChange = { contextDraft = it },
                label = { Text("例句语境（可选）", fontSize = 12.sp) },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = noteDraft,
                onValueChange = { noteDraft = it },
                label = { Text("学习笔记（可选）", fontSize = 12.sp) },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消", color = AppColors.TextPrimary, fontSize = 14.sp)
                }
                Button(
                    onClick = { onSave(wordDraft, meaningDraft, phoneticDraft, contextDraft, noteDraft) },
                    enabled = wordDraft.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = EbbinghausPurple,
                        contentColor = Color.White,
                        disabledContainerColor = AppColors.SurfaceElevated,
                        disabledContentColor = AppColors.TextTertiary
                    ),
                    shape = RoundedCornerShape(11.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("保存", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
