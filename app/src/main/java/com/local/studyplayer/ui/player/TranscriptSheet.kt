package com.local.studyplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranscriptSheet(
    cues: List<SubtitleCue>,
    activeCueIndex: Int,
    bookmarkedIndices: Set<Int>,
    onSelectCue: (SubtitleCue) -> Unit,
    onToggleBookmark: (Int) -> Unit,
    onPickSubtitleFile: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var onlyBookmarked by remember { mutableStateOf(false) }

    val displayedCues = remember(cues, onlyBookmarked, bookmarkedIndices) {
        if (onlyBookmarked) cues.filter { it.index in bookmarkedIndices } else cues
    }

    val listState = rememberLazyListState()

    LaunchedEffect(activeCueIndex, onlyBookmarked) {
        if (!onlyBookmarked && activeCueIndex in displayedCues.indices) {
            listState.scrollToItem((activeCueIndex - 2).coerceAtLeast(0))
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AppColors.Surface,
        contentColor = AppColors.TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.75f)
        ) {
            // Sheet Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "台词本",
                        color = AppColors.TextPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "共 ${cues.size} 句 · 点击任意台词直接跳转",
                        color = AppColors.TextTertiary,
                        fontSize = 12.sp
                    )
                }

                // Filter toggle: 全部 / 收藏句
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColors.Background)
                        .padding(3.dp)
                ) {
                    FilterPill(
                        label = "全部",
                        selected = !onlyBookmarked,
                        onClick = { onlyBookmarked = false }
                    )
                    FilterPill(
                        label = "收藏 (${bookmarkedIndices.size})",
                        selected = onlyBookmarked,
                        onClick = { onlyBookmarked = true }
                    )
                }
            }

            HorizontalDivider(color = AppColors.Divider, modifier = Modifier.padding(top = 8.dp))

            if (cues.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "当前未加载外挂字幕文件",
                            color = AppColors.TextPrimary,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "导入本地 .srt / .vtt / .ass 字幕后即可查看完整台词本、逐句跳转和收藏例句。",
                            color = AppColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 19.sp
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = {
                                onDismiss()
                                onPickSubtitleFile()
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.TextPrimary,
                                contentColor = AppColors.Background
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("导入字幕文件", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            } else if (displayedCues.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "还没有收藏的句子，点击台词右侧书签即可收藏",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(displayedCues, key = { it.index }) { cue ->
                        val isActive = cue.index == activeCueIndex
                        val isBookmarked = cue.index in bookmarkedIndices
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (isActive) AppColors.SurfaceElevated else Color.Transparent
                                )
                                .clickable {
                                    onSelectCue(cue)
                                    onDismiss()
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = FormatUtils.formatDuration(cue.startMs),
                                color = if (isActive) AppColors.Accent else AppColors.TextTertiary,
                                fontSize = 11.sp,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.padding(top = 3.dp, end = 10.dp)
                            )

                            Column(modifier = Modifier.weight(1f)) {
                                if (cue.primaryText.isNotBlank()) {
                                    Text(
                                        text = cue.primaryText,
                                        color = if (isActive) Color.White else AppColors.TextPrimary,
                                        fontSize = 15.sp,
                                        fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                        lineHeight = 21.sp
                                    )
                                }
                                if (cue.secondaryText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = cue.secondaryText,
                                        color = if (isActive) AppColors.TextTitleMuted else AppColors.TextSecondary,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }

                            IconButton(
                                onClick = { onToggleBookmark(cue.index) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (isBookmarked) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                    contentDescription = "收藏台词",
                                    tint = if (isBookmarked) AppColors.Accent else AppColors.TextTertiary,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(20.dp)) }
                }
            }
        }
    }
}

@Composable
private fun FilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) AppColors.SurfaceElevated else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(
            text = label,
            color = if (selected) AppColors.TextPrimary else AppColors.TextSecondary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
        )
    }
}
