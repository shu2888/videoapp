package com.local.studyplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.model.EmbeddedSubtitleTrack
import com.local.studyplayer.data.model.SubtitleDisplayMode
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreSettingsSheet(
    uiState: PlayerUiState,
    onSelectSubtitleMode: (SubtitleDisplayMode) -> Unit,
    onSelectVolumeBoost: (Float) -> Unit,
    onChangeScreenBrightness: (Float) -> Unit,
    onChangePrimarySubtitleSize: (Float) -> Unit,
    onChangeSecondarySubtitleSize: (Float) -> Unit,
    onChangeFullscreenSubtitlePosition: (Float) -> Unit,
    onChangeFullscreenSubtitleBgAlpha: (Float) -> Unit,
    onToggleBackgroundPlayback: (Boolean) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onGenerateAiSubtitles: () -> Unit,
    onOpenAiConfig: () -> Unit,
    onExportSrt: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedSubtitleTrack?) -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenTranslate: () -> Unit,
    onOpenTranscript: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWordFollow: (Boolean) -> Unit,
    onTogglePlayerDarkTheme: (Boolean) -> Unit,
    onPrevVideo: () -> Unit,
    onNextVideo: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speedOptions = listOf(0.5f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f, 2.0f)
    val volumeBoostOptions = listOf(1.0f, 1.5f, 2.0f, 3.0f, 4.0f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        contentColor = AppColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = uiState.video?.title?.ifBlank { "播放与字幕设置" } ?: "播放与字幕设置",
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2
            )

            // Quick utility row (Translate, Transcript, Fullscreen, Favorite)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickSheetAction(
                    icon = Icons.Outlined.Translate,
                    label = "百度翻译",
                    tint = AppColors.SubtitleTag,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenTranslate()
                    }
                )
                QuickSheetAction(
                    icon = Icons.AutoMirrored.Outlined.Article,
                    label = "台词本",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenTranscript()
                    }
                )
                QuickSheetAction(
                    icon = Icons.Outlined.Fullscreen,
                    label = "全屏播放",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onToggleFullscreen()
                    }
                )
                QuickSheetAction(
                    icon = if (uiState.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    label = if (uiState.isFavorite) "已收藏" else "收藏视频",
                    tint = if (uiState.isFavorite) AppColors.FavoriteRed else AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleFavorite
                )
            }

            if (uiState.playlist.size > 1) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickSheetAction(
                        icon = Icons.Rounded.SkipPrevious,
                        label = "上一个视频",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onPrevVideo()
                        }
                    )
                    QuickSheetAction(
                        icon = Icons.Rounded.SkipNext,
                        label = "下一个视频",
                        tint = AppColors.TextPrimary,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onNextVideo()
                        }
                    )
                }
            }

            // Live Word-Follow Green Box & Dark/Light Transcript Theme toggles
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.SurfaceElevated)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "逐词绿框跟随",
                            color = AppColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "读到哪个单词自动套绿框（支持 VTT/ASS/Whisper 词级时间及 SRT 智能估算）",
                            color = AppColors.TextTertiary,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = uiState.wordFollowEnabled,
                        onCheckedChange = onToggleWordFollow,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppColors.SubtitleTag
                        )
                    )
                }

                HorizontalDivider(color = AppColors.Divider, thickness = 0.8.dp)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "深色精听主题",
                            color = AppColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "切换深灰底 + 墨绿高亮卡片 / 纯白底 + 浅绿卡片",
                            color = AppColors.TextTertiary,
                            fontSize = 11.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Switch(
                        checked = uiState.playerDarkTheme,
                        onCheckedChange = onTogglePlayerDarkTheme,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AppColors.SubtitleTag
                        )
                    )
                }
            }

            // 1. Volume Boost (software PCM boost + soft limiter)
            SectionBlock(title = "音量增强 (${(uiState.volumeBoost * 100).toInt()}%)") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    volumeBoostOptions.forEach { boost ->
                        val selected = kotlin.math.abs(uiState.volumeBoost - boost) < 0.05f
                        OptionChip(
                            label = "${(boost * 100).toInt()}%",
                            selected = selected,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectVolumeBoost(boost) }
                        )
                    }
                }
            }

            // 2. Screen Brightness (+/- stepper + follow system reset)
            val isFollowSystem = uiState.screenBrightness < 0f
            val brightnessPct = if (isFollowSystem) 50 else (uiState.screenBrightness * 100).roundToInt()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFollowSystem) "屏幕亮度 (跟随系统)" else "屏幕亮度 ($brightnessPct%)",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    if (!isFollowSystem) {
                        Text(
                            text = "恢复跟随系统",
                            color = AppColors.Accent,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onChangeScreenBrightness(-1.0f) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                StepperRow(
                    label = "亮度调节",
                    valueText = if (isFollowSystem) "自动" else "$brightnessPct%",
                    canDecrease = isFollowSystem || brightnessPct > 5,
                    canIncrease = isFollowSystem || brightnessPct < 100,
                    onDecrease = {
                        val next = if (isFollowSystem) 45 else (brightnessPct - 5).coerceAtLeast(5)
                        onChangeScreenBrightness(next / 100f)
                    },
                    onIncrease = {
                        val next = if (isFollowSystem) 55 else (brightnessPct + 5).coerceAtMost(100)
                        onChangeScreenBrightness(next / 100f)
                    },
                    coarseDecreaseLabel = "-10%",
                    coarseIncreaseLabel = "+10%",
                    onCoarseDecrease = {
                        val next = if (isFollowSystem) 40 else (brightnessPct - 10).coerceAtLeast(5)
                        onChangeScreenBrightness(next / 100f)
                    },
                    onCoarseIncrease = {
                        val next = if (isFollowSystem) 60 else (brightnessPct + 10).coerceAtMost(100)
                        onChangeScreenBrightness(next / 100f)
                    }
                )
            }

            // 2. Subtitle Font Size (clean +/- steppers)
            SectionBlock(
                title = "字幕文字大小 (主 ${uiState.primarySubtitleSizeSp.roundToInt()}sp / 译 ${uiState.secondarySubtitleSizeSp.roundToInt()}sp)"
            ) {
                // Primary subtitle +/- stepper (14sp..36sp)
                StepperRow(
                    label = "主字幕",
                    valueText = "${uiState.primarySubtitleSizeSp.roundToInt()}sp",
                    canDecrease = uiState.primarySubtitleSizeSp > 14.5f,
                    canIncrease = uiState.primarySubtitleSizeSp < 35.5f,
                    onDecrease = { onChangePrimarySubtitleSize((uiState.primarySubtitleSizeSp.roundToInt() - 1).toFloat()) },
                    onIncrease = { onChangePrimarySubtitleSize((uiState.primarySubtitleSizeSp.roundToInt() + 1).toFloat()) }
                )

                // Secondary subtitle +/- stepper (12sp..28sp)
                StepperRow(
                    label = "译文字",
                    valueText = "${uiState.secondarySubtitleSizeSp.roundToInt()}sp",
                    canDecrease = uiState.secondarySubtitleSizeSp > 12.5f,
                    canIncrease = uiState.secondarySubtitleSizeSp < 27.5f,
                    onDecrease = { onChangeSecondarySubtitleSize((uiState.secondarySubtitleSizeSp.roundToInt() - 1).toFloat()) },
                    onIncrease = { onChangeSecondarySubtitleSize((uiState.secondarySubtitleSizeSp.roundToInt() + 1).toFloat()) }
                )
            }

            // 3. Fullscreen Subtitle Vertical Position (clean +/- stepper)
            SectionBlock(
                title = "全屏翻译字幕位置 (${(uiState.fullscreenSubtitlePosition * 100).roundToInt()}% · 全屏也可直接上下拖动)"
            ) {
                val posPct = (uiState.fullscreenSubtitlePosition * 100).roundToInt()
                StepperRow(
                    label = "位置微调",
                    valueText = "$posPct%",
                    canDecrease = posPct > 0,
                    canIncrease = posPct < 100,
                    onDecrease = { onChangeFullscreenSubtitlePosition(((posPct - 2).coerceAtLeast(0)) / 100f) },
                    onIncrease = { onChangeFullscreenSubtitlePosition(((posPct + 2).coerceAtMost(100)) / 100f) },
                    coarseDecreaseLabel = "-5%",
                    coarseIncreaseLabel = "+5%",
                    onCoarseDecrease = { onChangeFullscreenSubtitlePosition(((posPct - 5).coerceAtLeast(0)) / 100f) },
                    onCoarseIncrease = { onChangeFullscreenSubtitlePosition(((posPct + 5).coerceAtMost(100)) / 100f) }
                )
            }

            // 4. Fullscreen Subtitle Background Opacity (clean +/- stepper)
            SectionBlock(
                title = "全屏字幕背景不透明度 (${(uiState.fullscreenSubtitleBgAlpha * 100).roundToInt()}%)"
            ) {
                val alphaPct = (uiState.fullscreenSubtitleBgAlpha * 100).roundToInt()
                StepperRow(
                    label = "透明度调节",
                    valueText = "$alphaPct%",
                    canDecrease = alphaPct > 0,
                    canIncrease = alphaPct < 100,
                    onDecrease = { onChangeFullscreenSubtitleBgAlpha(((alphaPct - 5).coerceAtLeast(0)) / 100f) },
                    onIncrease = { onChangeFullscreenSubtitleBgAlpha(((alphaPct + 5).coerceAtMost(100)) / 100f) }
                )
            }

            // 4. Subtitle Display Mode
            SectionBlock(title = "字幕显示模式") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SubtitleDisplayMode.entries.forEach { mode ->
                        val selected = uiState.subtitleDisplayMode == mode
                        OptionChip(
                            label = mode.label,
                            selected = selected,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectSubtitleMode(mode) }
                        )
                    }
                }
            }

            // 3. Playback Speed
            SectionBlock(title = "播放倍速 (${FormatUtils.formatSpeed(uiState.playbackSpeed)})") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    speedOptions.forEach { spd ->
                        val selected = kotlin.math.abs(uiState.playbackSpeed - spd) < 0.01f
                        OptionChip(
                            label = FormatUtils.formatSpeed(spd),
                            selected = selected,
                            onClick = { onSelectSpeed(spd) }
                        )
                    }
                }
            }

            // 3. Subtitle Timing Offset (only relevant when external cues exist)
            if (uiState.hasExternalSubtitles) {
                SectionBlock(title = "字幕时间轴微调 (${FormatUtils.formatOffset(uiState.subtitleOffsetMs)})") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OptionChip(label = "-0.5s", selected = false, modifier = Modifier.weight(1f)) {
                            onAdjustOffset(-500L)
                        }
                        OptionChip(label = "-0.1s", selected = false, modifier = Modifier.weight(1f)) {
                            onAdjustOffset(-100L)
                        }
                        OptionChip(
                            label = "重置",
                            selected = uiState.subtitleOffsetMs == 0L,
                            modifier = Modifier.weight(1f)
                        ) {
                            onResetOffset()
                        }
                        OptionChip(label = "+0.1s", selected = false, modifier = Modifier.weight(1f)) {
                            onAdjustOffset(100L)
                        }
                        OptionChip(label = "+0.5s", selected = false, modifier = Modifier.weight(1f)) {
                            onAdjustOffset(500L)
                        }
                    }
                }
            }

            // Background playback toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(AppColors.Background)
                    .border(1.dp, AppColors.Divider, RoundedCornerShape(12.dp))
                    .clickable { onToggleBackgroundPlayback(!uiState.backgroundPlaybackEnabled) }
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "后台播放",
                        color = AppColors.TextPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = "锁屏或切换其他应用时继续播放音频（支持通知栏控制）",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Switch(
                    checked = uiState.backgroundPlaybackEnabled,
                    onCheckedChange = onToggleBackgroundPlayback,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AppColors.Background,
                        checkedTrackColor = AppColors.Accent,
                        uncheckedThumbColor = AppColors.TextSecondary,
                        uncheckedTrackColor = AppColors.SurfaceElevated
                    )
                )
            }

            HorizontalDivider(color = AppColors.Divider)

            // AI Speech Recognition & Baidu Subtitle Translation
            SectionBlock(title = "语音识别 + 百度翻译字幕") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ActionCardButton(
                        icon = Icons.Outlined.AutoAwesome,
                        title = if (uiState.isGeneratingAiSubtitles) "正在生成字幕..." else "AI 生成双语字幕",
                        subtitle = if (uiState.aiApiConfig.isConfigured) {
                            "${uiState.aiApiConfig.asrModel.substringAfterLast('/')} + 百度翻译"
                        } else {
                            "点击先配置接口"
                        },
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onGenerateAiSubtitles()
                        }
                    )
                    ActionCardButton(
                        icon = Icons.Outlined.Tune,
                        title = "配置识别与翻译",
                        subtitle = if (uiState.aiApiConfig.isBaiduTranslateConfigured) "百度翻译已配 · 点击修改" else "填百度 APP ID & 密钥",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onOpenAiConfig()
                        }
                    )
                }
            }

            // External Subtitle File Picker & Export / Fullscreen
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ActionCardButton(
                    icon = Icons.Outlined.FileOpen,
                    title = "手动选择字幕",
                    subtitle = ".srt / .vtt / .ass",
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onPickExternalSubtitle()
                    }
                )
                if (uiState.hasExternalSubtitles) {
                    ActionCardButton(
                        icon = Icons.Outlined.SaveAlt,
                        title = "导出 .srt 字幕",
                        subtitle = "保存当前 ${uiState.externalCues.size} 句",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onExportSrt()
                        }
                    )
                } else {
                    ActionCardButton(
                        icon = Icons.Outlined.Fullscreen,
                        title = "横屏全屏播放",
                        subtitle = "沉浸大屏观影",
                        modifier = Modifier.weight(1f),
                        onClick = {
                            onDismiss()
                            onToggleFullscreen()
                        }
                    )
                }
            }

            // 5. Embedded Subtitle Tracks (if video container includes any)
            if (uiState.embeddedTracks.isNotEmpty()) {
                SectionBlock(title = "视频内嵌字幕轨道") {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        uiState.embeddedTracks.forEach { track ->
                            val isSelected = !uiState.hasExternalSubtitles && track.isSelected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (isSelected) AppColors.SurfaceElevated else AppColors.Background)
                                    .clickable {
                                        onSelectEmbeddedTrack(track)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 14.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ClosedCaption,
                                    contentDescription = null,
                                    tint = if (isSelected) AppColors.Accent else AppColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = track.label,
                                    color = if (isSelected) AppColors.TextPrimary else AppColors.TextSecondary,
                                    fontSize = 14.sp,
                                    fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                if (isSelected) {
                                    Text(text = "当前", color = AppColors.Accent, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionBlock(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            text = title,
            color = AppColors.TextSecondary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
        content()
    }
}

@Composable
private fun OptionChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) AppColors.TextPrimary else AppColors.Background)
            .border(
                width = 1.dp,
                color = if (selected) AppColors.TextPrimary else AppColors.Divider,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (selected) AppColors.Background else AppColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun ActionCardButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(AppColors.Background)
            .border(1.dp, AppColors.Divider, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AppColors.TextPrimary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = title,
            color = AppColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            color = AppColors.TextTertiary,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun StepperRow(
    label: String,
    valueText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    coarseDecreaseLabel: String? = null,
    coarseIncreaseLabel: String? = null,
    onCoarseDecrease: (() -> Unit)? = null,
    onCoarseIncrease: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.Background)
            .border(1.dp, AppColors.Divider, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = AppColors.TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier.weight(1f)
        )

        if (coarseDecreaseLabel != null && onCoarseDecrease != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColors.SurfaceElevated)
                    .clickable(enabled = canDecrease, onClick = onCoarseDecrease)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = coarseDecreaseLabel,
                    color = if (canDecrease) AppColors.TextPrimary else AppColors.TextTertiary,
                    fontSize = 12.sp
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
        }

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(AppColors.SurfaceElevated)
                .clickable(enabled = canDecrease, onClick = onDecrease),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "减少",
                tint = if (canDecrease) AppColors.TextPrimary else AppColors.TextTertiary,
                modifier = Modifier.size(18.dp)
            )
        }

        Text(
            text = valueText,
            color = AppColors.TextPrimary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 12.dp)
        )

        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(AppColors.SurfaceElevated)
                .clickable(enabled = canIncrease, onClick = onIncrease),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "增加",
                tint = if (canIncrease) AppColors.TextPrimary else AppColors.TextTertiary,
                modifier = Modifier.size(18.dp)
            )
        }

        if (coarseIncreaseLabel != null && onCoarseIncrease != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(AppColors.SurfaceElevated)
                    .clickable(enabled = canIncrease, onClick = onCoarseIncrease)
                    .padding(horizontal = 8.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = coarseIncreaseLabel,
                    color = if (canIncrease) AppColors.TextPrimary else AppColors.TextTertiary,
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun QuickSheetAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(AppColors.SurfaceElevated)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            color = AppColors.TextPrimary,
            fontSize = 11.sp,
            maxLines = 1
        )
    }
}
