package com.local.studyplayer.ui.vocab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.media.PronunciationPlayer
import com.local.studyplayer.data.model.VocabWord
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.vocab.EbbinghausScheduler
import com.local.studyplayer.data.vocab.ReviewRating
import com.local.studyplayer.ui.theme.AppColors
import java.util.Locale

private val ReviewPurple = Color(0xFF9B7BFF)
private val ReviewAmber = Color(0xFFFBBF24)
private val ReviewGreen = Color(0xFF34D399)
private val ReviewRed = Color(0xFFF87171)

/**
 * Full-screen interactive Ebbinghaus Forgetting Curve flashcard review session.
 */
@Composable
fun EbbinghausReviewScreen(
    viewModel: VocabViewModel,
    onExit: () -> Unit
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val session = uiState.reviewSession
    val card = session.currentCard

    val pronunciationPlayer = remember(context) { PronunciationPlayer(context) }
    DisposableEffect(pronunciationPlayer) {
        onDispose { pronunciationPlayer.release() }
    }

    BackHandler {
        viewModel.exitReviewSession()
        onExit()
    }

    // Auto-pronounce each new card when shown if enabled
    LaunchedEffect(card?.id, session.completedCount, session.forgotCount, session.autoPronounce) {
        if (card != null && session.autoPronounce && !session.isFinished) {
            speakVocabWord(pronunciationPlayer, card, accentType = 2)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // Top Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = {
                    viewModel.exitReviewSession()
                    onExit()
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "退出复习",
                    tint = AppColors.TextPrimary
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = if (session.isStudyAhead) "艾宾浩斯 · 强化巩固" else "艾宾浩斯遗忘曲线复习",
                    color = AppColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (!session.isFinished && session.initialTotalCount > 0) {
                    Text(
                        text = "已完成 ${session.completedCount} / ${session.initialTotalCount} · 剩余 ${session.queue.size}",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp
                    )
                }
            }

            IconButton(onClick = viewModel::toggleAutoPronounce) {
                Icon(
                    imageVector = if (session.autoPronounce) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (session.autoPronounce) "关闭自动发音" else "开启自动发音",
                    tint = if (session.autoPronounce) AppColors.Accent else AppColors.TextTertiary
                )
            }
        }

        // Session Progress Bar
        val progress = if (session.initialTotalCount > 0) {
            (session.completedCount.toFloat() / session.initialTotalCount.toFloat()).coerceIn(0f, 1f)
        } else {
            1f
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .height(4.dp)
                .clip(CircleShape)
                .background(AppColors.SurfaceElevated)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(if (session.isFinished) 1f else progress)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(ReviewPurple)
            )
        }

        if (session.isFinished || card == null) {
            ReviewCompletionContent(
                session = session,
                nextReviewMs = uiState.nextUpcomingReviewMs,
                nowMs = uiState.nowMs,
                onBackToBook = {
                    viewModel.exitReviewSession()
                    onExit()
                },
                onStudyMore = {
                    viewModel.startStudyAheadSession()
                }
            )
        } else {
            // Active Flashcard Area
            val stageInfo = EbbinghausScheduler.stageInfo(card.stage)
            val retention = EbbinghausScheduler.computeRetentionPercent(card, uiState.nowMs)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 18.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Main Card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(AppColors.Surface)
                        .border(1.dp, AppColors.Divider, RoundedCornerShape(18.dp))
                        .padding(horizontal = 18.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Stage + Retention header pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(ReviewPurple.copy(alpha = 0.16f))
                                .padding(horizontal = 9.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = "艾宾浩斯 ${stageInfo.title} (${card.stage}/${EbbinghausScheduler.MAX_STAGE})",
                                color = ReviewPurple,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        if (card.lastReviewedAtMs > 0L) {
                            Text(
                                text = "当前记忆度 $retention%",
                                color = if (retention >= 55) AppColors.TextSecondary else ReviewAmber,
                                fontSize = 11.sp
                            )
                        } else {
                            Text(
                                text = "首次学习",
                                color = ReviewAmber,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Big Target Word
                    Text(
                        text = card.word,
                        color = Color.White,
                        fontSize = if (card.word.length > 22) 22.sp else 30.sp,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        lineHeight = if (card.word.length > 22) 30.sp else 38.sp
                    )

                    // Pronunciation Pills (UK / US / Speak)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val hasUk = card.ukPhonetic.isNotBlank()
                        val hasUs = card.usPhonetic.isNotBlank()
                        if (hasUk) {
                            ReviewAudioPill(
                                label = "英 /${card.ukPhonetic}/",
                                onClick = { speakVocabWord(pronunciationPlayer, card, accentType = 1) }
                            )
                        }
                        if (hasUs) {
                            ReviewAudioPill(
                                label = "美 /${card.usPhonetic}/",
                                onClick = { speakVocabWord(pronunciationPlayer, card, accentType = 2) }
                            )
                        }
                        if (!hasUk && !hasUs) {
                            ReviewAudioPill(
                                label = "点击朗读发音",
                                onClick = { speakVocabWord(pronunciationPlayer, card, accentType = 2) }
                            )
                        }
                    }

                    // Before reveal: optional context hint toggle
                    if (!session.isAnswerRevealed && card.contextPrimary.isNotBlank()) {
                        if (session.showContextHint) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(AppColors.Background)
                                    .padding(12.dp)
                            ) {
                                Text(
                                    text = highlightTargetWord(card.contextPrimary, card.word),
                                    color = AppColors.TextSecondary,
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AppColors.Background)
                                    .border(1.dp, AppColors.Divider, RoundedCornerShape(14.dp))
                                    .clickable(onClick = viewModel::toggleContextHint)
                                    .padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lightbulb,
                                    contentDescription = null,
                                    tint = ReviewAmber,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(5.dp))
                                Text(
                                    text = "查看原视频语境提示",
                                    color = AppColors.TextSecondary,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }

                    // Revealed Answer Section
                    AnimatedVisibility(
                        visible = session.isAnswerRevealed,
                        enter = fadeIn()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            HorizontalDivider(color = AppColors.Divider, thickness = 0.8.dp)

                            // Main Chinese meaning
                            val mainMeaning = card.meaning.ifBlank {
                                card.partsOfSpeech.joinToString("；") {
                                    if (it.pos.isNotBlank()) "${it.pos} ${it.meaning}" else it.meaning
                                }
                            }
                            Text(
                                text = mainMeaning.ifBlank { "（该词暂未填写中文释义，可在生词本编辑补充）" },
                                color = if (mainMeaning.isNotBlank()) Color.White else AppColors.TextTertiary,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 26.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth()
                            )

                            // Parts of speech breakdown
                            if (card.partsOfSpeech.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                    card.partsOfSpeech.forEach { item ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            if (item.pos.isNotBlank()) {
                                                Text(
                                                    text = item.pos,
                                                    color = AppColors.Accent,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    modifier = Modifier
                                                        .padding(end = 7.dp, top = 1.dp)
                                                        .clip(RoundedCornerShape(5.dp))
                                                        .background(AppColors.Accent.copy(alpha = 0.14f))
                                                        .padding(horizontal = 6.dp, vertical = 1.dp)
                                                )
                                            }
                                            Text(
                                                text = item.meaning,
                                                color = AppColors.TextPrimary,
                                                fontSize = 13.sp,
                                                lineHeight = 19.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                    }
                                }
                            }

                            // Original Video Subtitle Context
                            if (card.contextPrimary.isNotBlank()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AppColors.Background)
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = if (card.sourceVideoTitle.isNotBlank()) {
                                            "原视频语境 · ${card.sourceVideoTitle}"
                                        } else {
                                            "原视频语境"
                                        },
                                        color = AppColors.TextTertiary,
                                        fontSize = 11.sp
                                    )
                                    Text(
                                        text = highlightTargetWord(card.contextPrimary, card.word),
                                        color = AppColors.TextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 20.sp
                                    )
                                    if (card.contextSecondary.isNotBlank()) {
                                        Text(
                                            text = card.contextSecondary,
                                            color = AppColors.TextSecondary,
                                            fontSize = 12.sp,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }

                            // Extra Dictionary Examples
                            if (card.examples.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "拓展例句",
                                        color = AppColors.TextTertiary,
                                        fontSize = 11.sp
                                    )
                                    card.examples.take(2).forEach { ex ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(9.dp))
                                                .background(AppColors.Background.copy(alpha = 0.7f))
                                                .padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Column(
                                                modifier = Modifier.weight(1f),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Text(
                                                    text = ex.original,
                                                    color = AppColors.TextPrimary,
                                                    fontSize = 12.sp,
                                                    lineHeight = 18.sp
                                                )
                                                if (ex.translation.isNotBlank()) {
                                                    Text(
                                                        text = ex.translation,
                                                        color = AppColors.TextSecondary,
                                                        fontSize = 11.sp,
                                                        lineHeight = 16.sp
                                                    )
                                                }
                                            }
                                            IconButton(
                                                onClick = {
                                                    pronunciationPlayer.play(
                                                        text = ex.original,
                                                        audioUrl = BaiduTranslateClient.buildVoiceAudioUrl(ex.original, accentType = 2),
                                                        locale = Locale.US
                                                    )
                                                },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                                    contentDescription = "朗读例句",
                                                    tint = AppColors.Accent,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            if (card.note.isNotBlank()) {
                                Text(
                                    text = "笔记：${card.note}",
                                    color = ReviewAmber,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // Bottom Action Bar: either Reveal CTA or 3 Ebbinghaus Rating Buttons
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                if (!session.isAnswerRevealed) {
                    Button(
                        onClick = viewModel::revealAnswer,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ReviewPurple,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Text(
                            text = "显示释义",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                } else {
                    val forgotPreview = EbbinghausScheduler.formatIntervalShort(
                        EbbinghausScheduler.previewNextIntervalMs(card.stage, ReviewRating.FORGOT)
                    )
                    val hardPreview = EbbinghausScheduler.formatIntervalShort(
                        EbbinghausScheduler.previewNextIntervalMs(card.stage, ReviewRating.HARD)
                    )
                    val goodPreview = EbbinghausScheduler.formatIntervalShort(
                        EbbinghausScheduler.previewNextIntervalMs(card.stage, ReviewRating.GOOD)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        EbbinghausRatingButton(
                            title = "忘记",
                            subtitle = "${forgotPreview}后重现",
                            accent = ReviewRed,
                            onClick = { viewModel.submitReviewRating(ReviewRating.FORGOT) },
                            modifier = Modifier.weight(1f)
                        )
                        EbbinghausRatingButton(
                            title = "模糊",
                            subtitle = "${hardPreview}后巩固",
                            accent = ReviewAmber,
                            onClick = { viewModel.submitReviewRating(ReviewRating.HARD) },
                            modifier = Modifier.weight(1f)
                        )
                        EbbinghausRatingButton(
                            title = "记得",
                            subtitle = if (card.stage + 1 >= EbbinghausScheduler.MAX_STAGE) {
                                "已掌握 · ${goodPreview}后"
                            } else {
                                "${goodPreview}后复习"
                            },
                            accent = ReviewGreen,
                            onClick = { viewModel.submitReviewRating(ReviewRating.GOOD) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewAudioPill(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(AppColors.Background)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = label,
            tint = AppColors.Accent,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = AppColors.TextPrimary,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun EbbinghausRatingButton(
    title: String,
    subtitle: String,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = title,
            color = accent,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = subtitle,
            color = AppColors.TextSecondary,
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ReviewCompletionContent(
    session: ReviewSessionState,
    nextReviewMs: Long?,
    nowMs: Long,
    onBackToBook: () -> Unit,
    onStudyMore: () -> Unit
) {
    val totalActions = (session.completedCount + session.forgotCount).coerceAtLeast(1)
    val recallRate = ((session.rememberedCount * 100) / totalActions).coerceIn(0, 100)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = ReviewGreen,
            modifier = Modifier.size(64.dp)
        )
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = "本轮艾宾浩斯复习完成！",
            color = Color.White,
            fontSize = 21.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (nextReviewMs != null) {
                "系统已按遗忘曲线排好下轮计划，下次复习：${EbbinghausScheduler.formatDueCountdown(nextReviewMs, nowMs)}"
            } else {
                "记忆曲线已更新，坚持每日巩固效果更佳！"
            },
            color = AppColors.TextSecondary,
            fontSize = 13.sp,
            textAlign = TextAlign.Center,
            lineHeight = 20.sp
        )

        Spacer(modifier = Modifier.height(22.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(AppColors.Surface)
                .border(1.dp, AppColors.Divider, RoundedCornerShape(14.dp))
                .padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            CompletionMetric("${session.completedCount}", "完成词数", AppColors.TextPrimary)
            CompletionMetric("$recallRate%", "初次记得率", ReviewGreen)
            CompletionMetric("${session.newlyMasteredCount}", "新掌握", ReviewPurple)
        }

        Spacer(modifier = Modifier.height(24.dp))

        Button(
            onClick = onBackToBook,
            colors = ButtonDefaults.buttonColors(
                containerColor = ReviewPurple,
                contentColor = Color.White
            ),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
        ) {
            Text("返回生词本", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedButton(
            onClick = onStudyMore,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
        ) {
            Text("再巩固一轮", color = AppColors.TextPrimary, fontSize = 14.sp)
        }
    }
}

@Composable
private fun CompletionMetric(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(3.dp))
        Text(text = label, color = AppColors.TextTertiary, fontSize = 11.sp)
    }
}

private fun speakVocabWord(
    player: PronunciationPlayer,
    word: VocabWord,
    accentType: Int
) {
    val preferredUrl = if (accentType == 1) word.ukAudioUrl else word.usAudioUrl
    val fallbackUrl = if (!BaiduTranslateClient.isPredominantlyChinese(word.word)) {
        BaiduTranslateClient.buildVoiceAudioUrl(word.word, accentType = accentType)
    } else {
        null
    }
    val locale = when {
        BaiduTranslateClient.isPredominantlyChinese(word.word) -> Locale.SIMPLIFIED_CHINESE
        accentType == 1 -> Locale.UK
        else -> Locale.US
    }
    player.play(
        text = word.word,
        audioUrl = preferredUrl.ifBlank { fallbackUrl },
        locale = locale
    )
}

private fun highlightTargetWord(sentence: String, target: String) = buildAnnotatedString {
    val cleanTarget = target.trim()
    if (cleanTarget.isEmpty()) {
        append(sentence)
        return@buildAnnotatedString
    }
    val lowerSentence = sentence.lowercase()
    val lowerTarget = cleanTarget.lowercase()
    var cursor = 0
    while (cursor < sentence.length) {
        val idx = lowerSentence.indexOf(lowerTarget, startIndex = cursor)
        if (idx < 0) {
            append(sentence.substring(cursor))
            break
        }
        if (idx > cursor) {
            append(sentence.substring(cursor, idx))
        }
        withStyle(
            SpanStyle(
                color = ReviewPurple,
                fontWeight = FontWeight.Bold,
                background = ReviewPurple.copy(alpha = 0.16f)
            )
        ) {
            append(sentence.substring(idx, idx + cleanTarget.length))
        }
        cursor = idx + cleanTarget.length
    }
}
