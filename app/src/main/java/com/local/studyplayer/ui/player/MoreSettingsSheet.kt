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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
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
    onChangeScreenBrightness: (Float) -> Unit,
    onChangeFullscreenSubtitlePosition: (Float) -> Unit,
    onChangeFullscreenSubtitleBgAlpha: (Float) -> Unit,
    onToggleBackgroundPlayback: (Boolean) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onSelectEmbeddedTrack: (EmbeddedSubtitleTrack?) -> Unit,
    onToggleFullscreen: () -> Unit,
    onOpenTranscript: () -> Unit,
    onOpenVocabBook: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleWordFollow: (Boolean) -> Unit,
    onChangeFullscreenWordHighlightColor: (Long, String?) -> Unit,
    onChangeSubtitleSelectionBgColor: (Long, String?) -> Unit,
    onTogglePlayerDarkTheme: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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

            // Quick utility row (Transcript, Vocab Book, Fullscreen, Favorite)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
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
                    icon = Icons.Outlined.AutoStories,
                    label = if (uiState.dueVocabCount > 0) "生词(${uiState.dueVocabCount})" else "生词本",
                    tint = if (uiState.dueVocabCount > 0) AppColors.SubtitleTag else AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenVocabBook()
                    }
                )
                QuickSheetAction(
                    icon = Icons.Outlined.Fullscreen,
                    label = "全屏",
                    tint = AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onToggleFullscreen()
                    }
                )
                QuickSheetAction(
                    icon = if (uiState.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    label = if (uiState.isFavorite) "已收藏" else "收藏",
                    tint = if (uiState.isFavorite) AppColors.FavoriteRed else AppColors.TextPrimary,
                    modifier = Modifier.weight(1f),
                    onClick = onToggleFavorite
                )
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
                            text = "逐词跟随高亮",
                            color = AppColors.TextPrimary,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "竖屏逐词绿框，全屏逐词彩色加粗（支持 VTT/ASS 及 SRT 估算）",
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

            // Fullscreen Word-by-Word Highlight Color Picker (presets + custom #RRGGBB hex)
            FullscreenWordColorSection(
                selectedColorArgb = uiState.fullscreenWordHighlightColor,
                onSelectColor = onChangeFullscreenWordHighlightColor
            )

            // Subtitle Selection Highlight Background Color Picker (used when long-pressing paused subtitles)
            SubtitleSelectionBgColorSection(
                selectedColorArgb = uiState.subtitleSelectionBgColor,
                isDarkTheme = uiState.playerDarkTheme,
                onSelectColor = onChangeSubtitleSelectionBgColor
            )

            // 1. Screen Brightness (+/- stepper + follow system reset)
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

            // 2. Fullscreen Subtitle Vertical Position (clean +/- stepper)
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

            // 3. Fullscreen Subtitle Background Opacity (clean +/- stepper)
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

            // 5. Embedded Subtitle Tracks (if video container includes any)
            if (uiState.embeddedTracks.isNotEmpty()) {
                HorizontalDivider(color = AppColors.Divider)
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

@Composable
private fun FullscreenWordColorSection(
    selectedColorArgb: Long,
    onSelectColor: (Long, String?) -> Unit
) {
    val previewColor = Color(selectedColorArgb)
    CustomColorPickerSection(
        titlePrefix = "全屏逐词高亮颜色",
        presets = FULLSCREEN_WORD_COLOR_PRESETS,
        placeholderHex = "#2FE06F",
        selectedColorArgb = selectedColorArgb,
        onSelectColor = onSelectColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xE0111318))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val sampleText = remember(selectedColorArgb) {
                buildAnnotatedString {
                    append("Yes, I am ")
                    withStyle(
                        SpanStyle(
                            color = previewColor,
                            fontWeight = FontWeight.ExtraBold
                        )
                    ) {
                        append("meeting")
                    }
                    append(" my sister.")
                }
            }
            Text(
                text = sampleText,
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Normal
            )
        }
    }
}

@Composable
private fun SubtitleSelectionBgColorSection(
    selectedColorArgb: Long,
    isDarkTheme: Boolean,
    onSelectColor: (Long, String?) -> Unit
) {
    val selectionBg = Color(selectedColorArgb).copy(alpha = 0.42f)
    val cardBg = if (isDarkTheme) Color(0xFF27523A) else Color(0xFFEBFFF2)
    val textColor = if (isDarkTheme) Color.White else Color(0xFF1C2026)

    CustomColorPickerSection(
        titlePrefix = "字幕选中区域背景色",
        presets = SUBTITLE_SELECTION_BG_PRESETS,
        placeholderHex = "#38BDF8",
        selectedColorArgb = selectedColorArgb,
        onSelectColor = onSelectColor
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(cardBg)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val sampleText = remember(selectedColorArgb, isDarkTheme) {
                buildAnnotatedString {
                    append("暂停长按可选中 ")
                    withStyle(
                        SpanStyle(
                            background = selectionBg,
                            fontWeight = FontWeight.Bold
                        )
                    ) {
                        append("confident and happy")
                    }
                    append(" 进行复制或翻译")
                }
            }
            Text(
                text = sampleText,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun CustomColorPickerSection(
    titlePrefix: String,
    presets: List<WordHighlightColorPreset>,
    placeholderHex: String,
    selectedColorArgb: Long,
    onSelectColor: (Long, String?) -> Unit,
    previewContent: @Composable () -> Unit
) {
    val activePresetName = presets.firstOrNull { it.argb == selectedColorArgb }?.name
    val currentHex = formatColorHex(selectedColorArgb)
    var hexInput by remember(selectedColorArgb) { mutableStateOf(currentHex) }
    var hexError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedColorArgb) {
        hexInput = formatColorHex(selectedColorArgb)
        hexError = null
    }

    val previewColor = Color(selectedColorArgb)
    val parsedDraftArgb = parseHexColorOrNull(hexInput)

    SectionBlock(
        title = "$titlePrefix (${activePresetName ?: "自定义"} $currentHex)"
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(AppColors.Background)
                .border(1.dp, AppColors.Divider, RoundedCornerShape(12.dp))
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            previewContent()

            // Preset circular color swatches
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                presets.forEach { preset ->
                    val isSelected = preset.argb == selectedColorArgb
                    val swatchColor = Color(preset.argb)
                    val checkTint = if (swatchColor.luminance() > 0.55f) Color(0xFF111318) else Color.White

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onSelectColor(preset.argb, preset.name) }
                            .padding(horizontal = 3.dp, vertical = 2.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(swatchColor)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = preset.name,
                                    tint = checkTint,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = preset.name,
                            color = if (isSelected) AppColors.TextPrimary else AppColors.TextTertiary,
                            fontSize = 10.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            maxLines = 1
                        )
                    }
                }
            }

            // Custom #RRGGBB hex color input row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(if (parsedDraftArgb != null) Color(parsedDraftArgb) else previewColor)
                        .border(1.dp, Color.White.copy(alpha = 0.35f), CircleShape)
                )

                OutlinedTextField(
                    value = hexInput,
                    onValueChange = { next ->
                        if (next.length <= 9) {
                            hexInput = next.uppercase()
                            hexError = null
                        }
                    },
                    singleLine = true,
                    placeholder = {
                        Text(
                            text = placeholderHex,
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp
                        )
                    },
                    textStyle = TextStyle(
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.Accent,
                        unfocusedBorderColor = AppColors.Divider,
                        focusedContainerColor = AppColors.SurfaceElevated,
                        unfocusedContainerColor = AppColors.SurfaceElevated,
                        cursorColor = AppColors.Accent
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                )

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (parsedDraftArgb != null) AppColors.Accent else AppColors.SurfaceElevated)
                        .clickable {
                            val parsed = parseHexColorOrNull(hexInput)
                            if (parsed != null) {
                                hexError = null
                                onSelectColor(parsed, null)
                            } else {
                                hexError = "请输入 6 位十六进制色值，例如 #FF5722"
                            }
                        }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "应用",
                        color = if (parsedDraftArgb != null) Color.Black else AppColors.TextTertiary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (hexError != null) {
                Text(
                    text = hexError!!,
                    color = Color(0xFFFF6B6B),
                    fontSize = 11.sp
                )
            }
        }
    }
}
