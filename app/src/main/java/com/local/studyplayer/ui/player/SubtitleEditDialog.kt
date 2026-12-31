package com.local.studyplayer.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.model.SubtitleCue
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
internal fun SubtitleEditDialog(
    cue: SubtitleCue,
    canMergeNext: Boolean,
    isDarkTheme: Boolean,
    onSave: (startMs: Long, endMs: Long, primaryText: String, secondaryText: String) -> Unit,
    onDelete: () -> Unit,
    onSplit: (
        startMs: Long,
        endMs: Long,
        primaryText: String,
        secondaryText: String,
        primaryCursor: Int?,
        secondaryCursor: Int?
    ) -> Unit,
    onMergeNext: (startMs: Long, endMs: Long, primaryText: String, secondaryText: String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var startMs by remember(cue.index, cue.startMs) { mutableLongStateOf(cue.startMs.coerceAtLeast(0L)) }
    var endMs by remember(cue.index, cue.endMs) {
        mutableLongStateOf(cue.endMs.coerceAtLeast(cue.startMs + 100L))
    }
    var primaryValue by remember(cue.index, cue.primaryText) {
        mutableStateOf(TextFieldValue(cue.primaryText, TextRange(cue.primaryText.length)))
    }
    var secondaryValue by remember(cue.index, cue.secondaryText) {
        mutableStateOf(TextFieldValue(cue.secondaryText, TextRange(cue.secondaryText.length)))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Palette closely matching the crisp lavender/purple mockup in light mode, plus clean dark mode
    val sheetBg = if (isDarkTheme) Color(0xFF1F222A) else Color(0xFFF9F8FC)
    val inputBg = if (isDarkTheme) Color(0xFF282C36) else Color(0xFFFFFFFF)
    val primaryTextColor = if (isDarkTheme) Color(0xFFF2F4F8) else Color(0xFF2B2D36)
    val secondaryTextColor = if (isDarkTheme) Color(0xFFD2D7E2) else Color(0xFF4A4E5A)
    val timeTextColor = if (isDarkTheme) Color(0xFFE6EAF2) else Color(0xFF4B5060)
    val arrowColor = if (isDarkTheme) Color(0xFF676D7E) else Color(0xFFC8CCD8)
    val borderUnfocused = if (isDarkTheme) Color(0xFF3A3F4D) else Color(0xFFE1E4EE)
    val accentPurple = if (isDarkTheme) Color(0xFF8B63D6) else Color(0xFF6D3FB5)
    val accentPurpleText = if (isDarkTheme) Color(0xFFB794F6) else Color(0xFF6D3FB5)
    val deleteRed = if (isDarkTheme) Color(0xFFFF6B6B) else Color(0xFFE03E3E)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        containerColor = sheetBg,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Row 1: Start Time (- 00:04.0 +)  ->  End Time (- 00:05.8 +)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Start
            ) {
                TimeStepperGroup(
                    timeMs = startMs,
                    accentColor = accentPurpleText,
                    timeTextColor = timeTextColor,
                    onAdjust = { delta ->
                        val next = (startMs + delta).coerceIn(0L, (endMs - 100L).coerceAtLeast(0L))
                        startMs = next
                    }
                )

                Text(
                    text = "→",
                    color = arrowColor,
                    fontSize = 14.sp,
                    modifier = Modifier.padding(horizontal = 10.dp)
                )

                TimeStepperGroup(
                    timeMs = endMs,
                    accentColor = accentPurpleText,
                    timeTextColor = timeTextColor,
                    onAdjust = { delta ->
                        val next = (endMs + delta).coerceAtLeast(startMs + 100L)
                        endMs = next
                    }
                )
            }

            // Row 2: Primary Subtitle Input (English / 原文)
            OutlinedTextField(
                value = primaryValue,
                onValueChange = {
                    primaryValue = it
                    errorMsg = null
                },
                minLines = 1,
                maxLines = 4,
                placeholder = {
                    Text(
                        text = "主字幕（英文 / 原文）",
                        color = arrowColor,
                        fontSize = 14.sp
                    )
                },
                textStyle = TextStyle(
                    color = secondaryTextColor,
                    fontSize = 15.sp,
                    lineHeight = 21.sp
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentPurple,
                    unfocusedBorderColor = borderUnfocused,
                    focusedContainerColor = inputBg,
                    unfocusedContainerColor = inputBg,
                    cursorColor = accentPurple
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Row 3: Secondary Subtitle Input (Chinese / 译文)
            OutlinedTextField(
                value = secondaryValue,
                onValueChange = {
                    secondaryValue = it
                    errorMsg = null
                },
                minLines = 1,
                maxLines = 4,
                placeholder = {
                    Text(
                        text = "副字幕（中文 / 译文，可留空）",
                        color = arrowColor,
                        fontSize = 14.sp
                    )
                },
                textStyle = TextStyle(
                    color = primaryTextColor,
                    fontSize = 15.sp,
                    lineHeight = 21.sp
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentPurple,
                    unfocusedBorderColor = borderUnfocused,
                    focusedContainerColor = inputBg,
                    unfocusedContainerColor = inputBg,
                    cursorColor = accentPurple
                ),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = deleteRed,
                    fontSize = 12.sp
                )
            }

            // Row 4: 3 Action Links (删除 | 拆分 | 合并下一条)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDelete)
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "删除",
                        color = deleteRed,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable {
                            val p = primaryValue.text.trim()
                            val s = secondaryValue.text.trim()
                            if (p.length < 2 && s.length < 2) {
                                errorMsg = "内容过短，无法拆分"
                            } else {
                                onSplit(
                                    startMs,
                                    endMs,
                                    primaryValue.text,
                                    secondaryValue.text,
                                    primaryValue.selection.start.takeIf { it in 1 until primaryValue.text.length },
                                    secondaryValue.selection.start.takeIf { it in 1 until secondaryValue.text.length }
                                )
                            }
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "拆分",
                        color = accentPurpleText,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = canMergeNext) {
                            onMergeNext(
                                startMs,
                                endMs,
                                primaryValue.text,
                                secondaryValue.text
                            )
                        }
                        .padding(vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "合并下一条",
                        color = if (canMergeNext) accentPurpleText else accentPurpleText.copy(alpha = 0.35f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            // Row 5: Bottom Outlined "取消" + Filled Purple "保存"
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isDarkTheme) Color.Transparent else Color.White)
                        .border(1.2.dp, accentPurple, RoundedCornerShape(12.dp))
                        .clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "取消",
                        color = accentPurpleText,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentPurple)
                        .clickable {
                            val p = primaryValue.text.trim()
                            val s = secondaryValue.text.trim()
                            if (p.isBlank() && s.isBlank()) {
                                errorMsg = "主字幕和副字幕不能全部为空"
                            } else {
                                onSave(startMs, endMs, p, s)
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "保存",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TimeStepperGroup(
    timeMs: Long,
    accentColor: Color,
    timeTextColor: Color,
    onAdjust: (deltaMs: Long) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .combinedClickable(
                    onClick = { onAdjust(-100L) },
                    onLongClick = { onAdjust(-500L) }
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "−",
                color = accentColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.width(2.dp))

        Text(
            text = formatEditorTimeTenths(timeMs),
            color = timeTextColor,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium
        )

        Spacer(modifier = Modifier.width(2.dp))

        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .combinedClickable(
                    onClick = { onAdjust(100L) },
                    onLongClick = { onAdjust(500L) }
                )
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "+",
                color = accentColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

internal fun formatEditorTimeTenths(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalTenths = (safe + 50L) / 100L
    val tenths = totalTenths % 10L
    val totalSeconds = totalTenths / 10L
    val seconds = totalSeconds % 60L
    val totalMinutes = totalSeconds / 60L
    val minutes = totalMinutes % 60L
    val hours = totalMinutes / 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d.%d", hours, minutes, seconds, tenths)
    } else {
        String.format(Locale.US, "%02d:%02d.%d", minutes, seconds, tenths)
    }
}
