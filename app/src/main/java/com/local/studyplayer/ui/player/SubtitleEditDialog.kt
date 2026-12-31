package com.local.studyplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.ui.common.FormatUtils
import com.local.studyplayer.ui.theme.AppColors

@Composable
internal fun SubtitleEditDialog(
    cue: SubtitleCue,
    onSave: (newPrimary: String, newSecondary: String) -> Unit,
    onDismiss: () -> Unit
) {
    var primaryText by remember(cue.index, cue.primaryText) { mutableStateOf(cue.primaryText) }
    var secondaryText by remember(cue.index, cue.secondaryText) { mutableStateOf(cue.secondaryText) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(AppColors.Surface)
                .border(1.dp, AppColors.Divider, RoundedCornerShape(16.dp))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "修改字幕 · 第 ${cue.index + 1} 句",
                    color = AppColors.TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${FormatUtils.formatDuration(cue.startMs)} - ${FormatUtils.formatDuration(cue.endMs)}",
                    color = AppColors.TextTertiary,
                    fontSize = 11.sp
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "主字幕（英文 / 原文）",
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = primaryText,
                    onValueChange = {
                        primaryText = it
                        errorMsg = null
                    },
                    minLines = 2,
                    maxLines = 4,
                    placeholder = {
                        Text(
                            text = "输入主字幕内容",
                            color = AppColors.TextTertiary,
                            fontSize = 13.sp
                        )
                    },
                    textStyle = TextStyle(
                        color = AppColors.TextPrimary,
                        fontSize = 14.sp,
                        lineHeight = 20.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.SubtitleTag,
                        unfocusedBorderColor = AppColors.Divider,
                        focusedContainerColor = AppColors.Background,
                        unfocusedContainerColor = AppColors.Background,
                        cursorColor = AppColors.SubtitleTag
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "副字幕（中文 / 译文）",
                    color = AppColors.TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = secondaryText,
                    onValueChange = {
                        secondaryText = it
                        errorMsg = null
                    },
                    minLines = 2,
                    maxLines = 4,
                    placeholder = {
                        Text(
                            text = "输入中文译文（可留空）",
                            color = AppColors.TextTertiary,
                            fontSize = 13.sp
                        )
                    },
                    textStyle = TextStyle(
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AppColors.SubtitleTag,
                        unfocusedBorderColor = AppColors.Divider,
                        focusedContainerColor = AppColors.Background,
                        unfocusedContainerColor = AppColors.Background,
                        cursorColor = AppColors.SubtitleTag
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    color = Color(0xFFFF6B6B),
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColors.SurfaceElevated)
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "取消",
                        color = AppColors.TextSecondary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Spacer(modifier = Modifier.width(10.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColors.SubtitleTag)
                        .clickable {
                            val p = primaryText.trim()
                            val s = secondaryText.trim()
                            if (p.isBlank() && s.isBlank()) {
                                errorMsg = "主字幕和副字幕不能全部为空"
                            } else {
                                onSave(p, s)
                            }
                        }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "保存修改",
                        color = Color.Black,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
