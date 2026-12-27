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
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
    onChangePrimarySubtitleSize: (Float) -> Unit,
    onChangeSecondarySubtitleSize: (Float) -> Unit,
    onSelectSubtitleSizePreset: (Float, Float) -> Unit,
    onChangeFullscreenSubtitlePosition: (Float) -> Unit,
    onToggleBackgroundPlayback: (Boolean) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onPickExternalSubtitle: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedSubtitleTrack?) -> Unit,
    onToggleFullscreen: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val speedOptions = listOf(0.5f, 0.75f, 0.85f, 1.0f, 1.25f, 1.5f, 2.0f)
    val volumeBoostOptions = listOf(1.0f, 1.5f, 2.0f, 3.0f, 4.0f)
    val sizePresets = listOf(
        Triple("小", 18f, 14f),
        Triple("标准", 23f, 17f),
        Triple("大", 27f, 20f),
        Triple("超大", 32f, 23f)
    )
    val positionPresets = listOf(
        "最顶部" to 0.0f,
        "偏上" to 0.22f,
        "避让" to 0.72f,
        "最底部" to 1.0f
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "播放与字幕设置",
                color = AppColors.TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold
            )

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

            // 2. Subtitle Font Size (presets + independent primary/secondary sliders)
            SectionBlock(
                title = "字幕文字大小 (主 ${uiState.primarySubtitleSizeSp.roundToInt()}sp / 译 ${uiState.secondarySubtitleSizeSp.roundToInt()}sp)"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sizePresets.forEach { (label, pSp, sSp) ->
                        val selected = kotlin.math.abs(uiState.primarySubtitleSizeSp - pSp) < 0.6f &&
                            kotlin.math.abs(uiState.secondarySubtitleSizeSp - sSp) < 0.6f
                        OptionChip(
                            label = label,
                            selected = selected,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelectSubtitleSizePreset(pSp, sSp) }
                        )
                    }
                }

                // Primary subtitle slider (English)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "主字幕",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = uiState.primarySubtitleSizeSp,
                        onValueChange = { onChangePrimarySubtitleSize(it.roundToInt().toFloat()) },
                        valueRange = 14f..36f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = AppColors.Accent,
                            inactiveTrackColor = AppColors.Divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${uiState.primarySubtitleSizeSp.roundToInt()}sp",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(36.dp)
                    )
                }

                // Secondary subtitle slider (Chinese)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "译文字",
                        color = AppColors.TextSecondary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = uiState.secondarySubtitleSizeSp,
                        onValueChange = { onChangeSecondarySubtitleSize(it.roundToInt().toFloat()) },
                        valueRange = 12f..28f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = AppColors.Accent,
                            inactiveTrackColor = AppColors.Divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "${uiState.secondarySubtitleSizeSp.roundToInt()}sp",
                        color = AppColors.TextPrimary,
                        fontSize = 12.sp,
                        modifier = Modifier.width(36.dp)
                    )
                }
            }

            // 3. Fullscreen Subtitle Vertical Position (avoids overlapping burned-in video subtitles)
            SectionBlock(
                title = "全屏翻译字幕位置 (${(uiState.fullscreenSubtitlePosition * 100).roundToInt()}% · 全屏也可直接上下拖动)"
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    positionPresets.forEach { (label, pos) ->
                        val selected = kotlin.math.abs(uiState.fullscreenSubtitlePosition - pos) < 0.04f
                        OptionChip(
                            label = label,
                            selected = selected,
                            modifier = Modifier.weight(1f),
                            onClick = { onChangeFullscreenSubtitlePosition(pos) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "顶部",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp,
                        modifier = Modifier.width(32.dp)
                    )
                    Slider(
                        value = uiState.fullscreenSubtitlePosition,
                        onValueChange = { onChangeFullscreenSubtitlePosition(it) },
                        valueRange = 0.0f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = AppColors.Accent,
                            inactiveTrackColor = AppColors.Divider
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "底部",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp,
                        modifier = Modifier.width(32.dp)
                    )
                }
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

            // 4. External Subtitle File Picker & Fullscreen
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
