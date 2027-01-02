package com.local.studyplayer.ui.player

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.data.subtitle.SentenceAnalysisResult
import com.local.studyplayer.data.subtitle.SentenceStructureItem

private data class AnalysisSheetPalette(
    val sheetBg: Color,
    val cardBg: Color,
    val titleText: Color,
    val bodyText: Color,
    val mutedText: Color,
    val divider: Color,
    val accentBlue: Color,
    val errorBg: Color,
    val errorText: Color
)

private fun analysisSheetPalette(isDark: Boolean): AnalysisSheetPalette {
    return if (isDark) {
        AnalysisSheetPalette(
            sheetBg = Color(0xFF18181C),
            cardBg = Color(0xFF212228),
            titleText = Color(0xFFF5F5F7),
            bodyText = Color(0xFFE5E7EB),
            mutedText = Color(0xFF9CA3AF),
            divider = Color(0xFF2A2C34),
            accentBlue = Color(0xFF3B82F6),
            errorBg = Color(0x33EF4444),
            errorText = Color(0xFFFCA5A5)
        )
    } else {
        AnalysisSheetPalette(
            sheetBg = Color(0xFFFFFFFF),
            cardBg = Color(0xFFF6F7F9),
            titleText = Color(0xFF181A1F),
            bodyText = Color(0xFF2B2F36),
            mutedText = Color(0xFF68707C),
            divider = Color(0xFFECEEF2),
            accentBlue = Color(0xFF2563EB),
            errorBg = Color(0x18EF4444),
            errorText = Color(0xFFDC2626)
        )
    }
}

/**
 * Bottom sheet displaying grammatical sentence analysis ("句子解析") matching the reference mockup:
 * centered title + close button, bold English sentence + Chinese translation, divider,
 * "| 句子结构" header, and blue-bulleted component breakdown list, plus an optional inline
 * OpenAI-compatible AI API configuration panel (DeepSeek / SiliconFlow / relay).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentenceAnalysisSheet(
    sentence: String,
    fallbackTranslation: String,
    isLoading: Boolean,
    result: SentenceAnalysisResult?,
    errorMessage: String?,
    aiConfig: AiApiConfig,
    isDarkTheme: Boolean,
    onReanalyze: () -> Unit,
    onSaveLlmConfig: (baseUrl: String, apiKey: String, model: String) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = remember(isDarkTheme) { analysisSheetPalette(isDarkTheme) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current

    var showAiConfig by remember { mutableStateOf(false) }
    var draftBaseUrl by remember(aiConfig.llmBaseUrl) { mutableStateOf(aiConfig.llmBaseUrl) }
    var draftApiKey by remember(aiConfig.llmApiKey) { mutableStateOf(aiConfig.llmApiKey) }
    var draftModel by remember(aiConfig.llmModel) { mutableStateOf(aiConfig.llmModel) }
    var showKeyPlain by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = null,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = palette.sheetBg,
        contentColor = palette.titleText
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .padding(top = 14.dp)
        ) {
            // Top bar: left AI config pill | centered "句子解析" | right X close button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (showAiConfig || aiConfig.isLlmConfigured) {
                                palette.accentBlue.copy(alpha = 0.12f)
                            } else {
                                palette.cardBg
                            }
                        )
                        .clickable { showAiConfig = !showAiConfig }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (aiConfig.isLlmConfigured) Icons.Outlined.AutoAwesome else Icons.Outlined.Settings,
                        contentDescription = "AI 解析配置",
                        tint = if (showAiConfig || aiConfig.isLlmConfigured) palette.accentBlue else palette.mutedText,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (showAiConfig) "收起" else if (aiConfig.isLlmConfigured) "AI已配" else "AI配置",
                        color = if (showAiConfig || aiConfig.isLlmConfigured) palette.accentBlue else palette.mutedText,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text(
                    text = "句子解析",
                    color = palette.titleText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "关闭",
                        tint = palette.mutedText,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Scrollable body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Optional inline OpenAI-compatible AI config panel
                AnimatedVisibility(visible = showAiConfig) {
                    val fieldColors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.accentBlue,
                        unfocusedBorderColor = palette.divider,
                        focusedTextColor = palette.titleText,
                        unfocusedTextColor = palette.titleText,
                        focusedLabelColor = palette.accentBlue,
                        unfocusedLabelColor = palette.mutedText,
                        focusedContainerColor = palette.sheetBg,
                        unfocusedContainerColor = palette.sheetBg,
                        cursorColor = palette.accentBlue
                    )

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.cardBg)
                            .border(1.dp, palette.divider, RoundedCornerShape(14.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "配置 AI 语法解析接口（支持 DeepSeek / 硅基流动 / OpenAI 兼容中转站）",
                            color = palette.mutedText,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )

                        // Quick presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LlmPresetChip("DeepSeek", palette) {
                                draftBaseUrl = "https://api.deepseek.com"
                                draftModel = "deepseek-chat"
                            }
                            LlmPresetChip("硅基流动 DeepSeek", palette) {
                                draftBaseUrl = "https://api.siliconflow.cn/v1"
                                draftModel = "deepseek-ai/DeepSeek-V3"
                            }
                            LlmPresetChip("OpenAI", palette) {
                                draftBaseUrl = "https://api.openai.com/v1"
                                draftModel = "gpt-4o-mini"
                            }
                        }

                        OutlinedTextField(
                            value = draftBaseUrl,
                            onValueChange = { draftBaseUrl = it },
                            label = { Text("接口地址 (Base URL)", fontSize = 12.sp) },
                            placeholder = { Text("https://api.deepseek.com", color = palette.mutedText, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = draftModel,
                            onValueChange = { draftModel = it },
                            label = { Text("模型名称 (Model)", fontSize = 12.sp) },
                            placeholder = { Text("deepseek-chat", color = palette.mutedText, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = draftApiKey,
                            onValueChange = { draftApiKey = it },
                            label = { Text("API Key", fontSize = 12.sp) },
                            placeholder = { Text("sk-...", color = palette.mutedText, fontSize = 12.sp) },
                            singleLine = true,
                            visualTransformation = if (showKeyPlain) VisualTransformation.None else PasswordVisualTransformation(),
                            shape = RoundedCornerShape(10.dp),
                            colors = fieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (showKeyPlain) "隐藏 Key" else "显示 Key",
                                color = palette.accentBlue,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable { showKeyPlain = !showKeyPlain }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                            Spacer(modifier = Modifier.weight(1f))
                            Button(
                                onClick = {
                                    focusManager.clearFocus()
                                    onSaveLlmConfig(draftBaseUrl.trim(), draftApiKey.trim(), draftModel.trim())
                                    showAiConfig = false
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = palette.accentBlue,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(9.dp)
                            ) {
                                Text("保存并解析", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }

                // Original English sentence (bold) + Chinese translation (muted)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = result?.sentence?.ifBlank { sentence } ?: sentence,
                        color = palette.titleText,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 26.sp
                    )

                    val displayTranslation = result?.translation?.ifBlank { fallbackTranslation }
                        ?: fallbackTranslation
                    if (displayTranslation.isNotBlank()) {
                        Text(
                            text = displayTranslation,
                            color = palette.mutedText,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Normal,
                            lineHeight = 23.sp
                        )
                    }
                }

                HorizontalDivider(color = palette.divider, thickness = 0.8.dp)

                // Section Header: "| 句子结构" + Re-analyze button
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .width(3.dp)
                            .height(17.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(palette.accentBlue)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "句子结构",
                        color = palette.titleText,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )

                    if (!isLoading) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(onClick = onReanalyze)
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "重新解析",
                                tint = palette.mutedText,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = "重新解析",
                                color = palette.mutedText,
                                fontSize = 12.sp
                            )
                        }
                    }
                }

                // Loading / Error / Structure breakdown list
                when {
                    isLoading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(
                                color = palette.accentBlue,
                                strokeWidth = 2.2.dp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = if (aiConfig.isLlmConfigured) "正在调用 AI 深度解析句子结构…" else "正在解析句子结构…",
                                color = palette.mutedText,
                                fontSize = 14.sp
                            )
                        }
                    }

                    !errorMessage.isNullOrBlank() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.errorBg)
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = errorMessage,
                                color = palette.errorText,
                                fontSize = 13.sp,
                                lineHeight = 19.sp
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "重试",
                                    color = palette.accentBlue,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable(onClick = onReanalyze)
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                                Text(
                                    text = "检查 AI 配置",
                                    color = palette.mutedText,
                                    fontSize = 13.sp,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable { showAiConfig = true }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    result != null -> {
                        Column(verticalArrangement = Arrangement.spacedBy(15.dp)) {
                            result.structures.forEach { item ->
                                SentenceStructureBulletRow(item = item, palette = palette)
                            }
                        }

                        // Subtle source footer (when using offline fallback, invite optional AI setup)
                        if (!result.isAiGenerated) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(palette.cardBg)
                                    .clickable { showAiConfig = true }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.AutoAwesome,
                                    contentDescription = null,
                                    tint = palette.accentBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "当前为本地基础解析，点击配置 AI 接口（如 DeepSeek）可获得更精准长难句深度拆解",
                                    color = palette.mutedText,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        } else if (result.sourceLabel.isNotBlank()) {
                            Text(
                                text = result.sourceLabel,
                                color = palette.mutedText.copy(alpha = 0.72f),
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SentenceStructureBulletRow(
    item: SentenceStructureItem,
    palette: AnalysisSheetPalette
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 9.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(palette.accentBlue)
        )
        Spacer(modifier = Modifier.width(10.dp))

        val richLine = remember(item, palette.titleText, palette.mutedText) {
            buildAnnotatedString {
                withStyle(
                    SpanStyle(
                        color = palette.titleText,
                        fontWeight = FontWeight.Bold
                    )
                ) {
                    append(item.segment)
                    append("：")
                }
                val tag = item.roleTag
                if (tag.isNotBlank()) {
                    withStyle(
                        SpanStyle(
                            color = palette.mutedText,
                            fontWeight = FontWeight.Normal
                        )
                    ) {
                        append(tag)
                    }
                    if (item.explanation.isNotBlank()) {
                        append("  ")
                    }
                }
                if (item.explanation.isNotBlank()) {
                    withStyle(
                        SpanStyle(
                            color = palette.mutedText,
                            fontWeight = FontWeight.Normal
                        )
                    ) {
                        append(item.explanation)
                    }
                }
            }
        }

        Text(
            text = richLine,
            fontSize = 15.sp,
            lineHeight = 24.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun LlmPresetChip(
    label: String,
    palette: AnalysisSheetPalette,
    onClick: () -> Unit
) {
    Text(
        text = label,
        color = palette.accentBlue,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(palette.accentBlue.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}
