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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.subtitle.AiSubtitleGenerator.ManualTranslationResult
import com.local.studyplayer.data.subtitle.AiSubtitleGenerator.TranslationDirection
import com.local.studyplayer.ui.theme.AppColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TranslateSheet(
    uiState: PlayerUiState,
    currentSubtitleText: String,
    onInputChange: (String) -> Unit,
    onSelectDirection: (TranslationDirection) -> Unit,
    onFillCurrentSubtitle: () -> Unit,
    onClear: () -> Unit,
    onTranslate: () -> Unit,
    onSelectRecent: (ManualTranslationResult) -> Unit,
    onOpenAiConfig: () -> Unit,
    onCopyResult: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current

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
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row: title + model badge / config shortcut
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Outlined.Translate,
                    contentDescription = null,
                    tint = AppColors.Accent,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "词句翻译",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(AppColors.SurfaceElevated)
                        .clickable {
                            onDismiss()
                            onOpenAiConfig()
                        }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "配置翻译接口",
                        tint = AppColors.TextSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (uiState.aiApiConfig.isChatConfigured) {
                            uiState.aiApiConfig.chatModel.substringAfterLast('/')
                        } else {
                            "配置接口"
                        },
                        color = if (uiState.aiApiConfig.isChatConfigured) AppColors.TextSecondary else AppColors.Accent,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Direction toggle row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TranslationDirection.entries.forEach { dir ->
                    val selected = uiState.manualTranslateDirection == dir
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(9.dp))
                            .background(if (selected) AppColors.TextPrimary else AppColors.Background)
                            .border(
                                1.dp,
                                if (selected) AppColors.TextPrimary else AppColors.Divider,
                                RoundedCornerShape(9.dp)
                            )
                            .clickable { onSelectDirection(dir) }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = dir.label,
                            color = if (selected) AppColors.Background else AppColors.TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            // Input box for manual word / sentence entry
            OutlinedTextField(
                value = uiState.manualTranslateInput,
                onValueChange = onInputChange,
                placeholder = {
                    Text(
                        text = "手工输入单词、短语或句子进行翻译…",
                        color = AppColors.TextTertiary,
                        fontSize = 13.sp
                    )
                },
                minLines = 2,
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(
                    onDone = {
                        focusManager.clearFocus()
                        if (uiState.manualTranslateInput.isNotBlank() && !uiState.isManualTranslating) {
                            onTranslate()
                        }
                    }
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = AppColors.TextPrimary,
                    unfocusedTextColor = AppColors.TextPrimary,
                    focusedBorderColor = AppColors.Accent,
                    unfocusedBorderColor = AppColors.Divider,
                    cursorColor = AppColors.Accent,
                    focusedContainerColor = AppColors.Background,
                    unfocusedContainerColor = AppColors.Background
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )

            // Action row: quick-fill current subtitle + clear + Translate CTA
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (currentSubtitleText.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(AppColors.Background)
                            .border(1.dp, AppColors.Divider, RoundedCornerShape(9.dp))
                            .clickable(onClick = onFillCurrentSubtitle)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Subtitles,
                            contentDescription = null,
                            tint = AppColors.TextSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = "填入当前句",
                            color = AppColors.TextSecondary,
                            fontSize = 12.sp
                        )
                    }
                }

                if (uiState.manualTranslateInput.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(AppColors.Background)
                            .border(1.dp, AppColors.Divider, RoundedCornerShape(9.dp))
                            .clickable(onClick = onClear)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "清空",
                            tint = AppColors.TextTertiary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(3.dp))
                        Text(
                            text = "清空",
                            color = AppColors.TextTertiary,
                            fontSize = 12.sp
                        )
                    }
                }

                Spacer(modifier = Modifier.weight(1f))

                Button(
                    onClick = {
                        focusManager.clearFocus()
                        if (!uiState.aiApiConfig.isChatConfigured) {
                            onDismiss()
                            onOpenAiConfig()
                        } else {
                            onTranslate()
                        }
                    },
                    enabled = !uiState.isManualTranslating &&
                        (uiState.manualTranslateInput.isNotBlank() || !uiState.aiApiConfig.isChatConfigured),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Accent,
                        contentColor = Color.White,
                        disabledContainerColor = AppColors.SurfaceElevated,
                        disabledContentColor = AppColors.TextTertiary
                    ),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    if (uiState.isManualTranslating) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = "翻译中…", fontSize = 13.sp)
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (uiState.aiApiConfig.isChatConfigured) "立即翻译" else "先配置 AI 接口",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            // Error notice
            if (!uiState.manualTranslateError.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(AppColors.RecordingRed.copy(alpha = 0.14f))
                        .border(1.dp, AppColors.RecordingRed.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = uiState.manualTranslateError,
                        color = Color(0xFFFFB4B4),
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }

            // Translation result card
            uiState.manualTranslationResult?.let { result ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Background)
                        .border(1.dp, AppColors.Divider, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "翻译结果",
                            color = AppColors.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(AppColors.Surface)
                                .clickable {
                                    clipboardManager.setText(AnnotatedString(result.translatedText))
                                    onCopyResult(result.translatedText)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ContentCopy,
                                contentDescription = "复制译文",
                                tint = AppColors.TextSecondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "复制译文",
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    Text(
                        text = result.translatedText,
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 24.sp
                    )

                    if (result.details.isNotBlank()) {
                        HorizontalDivider(color = AppColors.Divider, thickness = 0.6.dp)
                        Text(
                            text = result.details,
                            color = AppColors.TextSecondary,
                            fontSize = 13.sp,
                            lineHeight = 20.sp
                        )
                    }
                }
            }

            // Recent lookup chips for instant recall while watching
            if (uiState.recentTranslations.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "最近查询",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        uiState.recentTranslations.forEach { item ->
                            Text(
                                text = item.sourceText.take(18) + if (item.sourceText.length > 18) "…" else "",
                                color = AppColors.TextSecondary,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(AppColors.Background)
                                    .border(1.dp, AppColors.Divider, RoundedCornerShape(14.dp))
                                    .clickable { onSelectRecent(item) }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
