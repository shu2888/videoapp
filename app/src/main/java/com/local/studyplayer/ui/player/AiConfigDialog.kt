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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.local.studyplayer.data.model.AiApiConfig
import com.local.studyplayer.ui.theme.AppColors

@Composable
fun AiConfigDialog(
    initialConfig: AiApiConfig,
    onSave: (AiApiConfig) -> Unit,
    onSaveAndGenerate: (AiApiConfig) -> Unit,
    onDismiss: () -> Unit
) {
    var asrBaseUrl by remember { mutableStateOf(initialConfig.asrBaseUrl) }
    var asrApiKey by remember { mutableStateOf(initialConfig.asrApiKey) }
    var asrModel by remember { mutableStateOf(initialConfig.asrModel) }
    var sourceLanguage by remember { mutableStateOf(initialConfig.sourceLanguage) }
    var baiduAppId by remember { mutableStateOf(initialConfig.baiduAppId) }
    var baiduSecretKey by remember { mutableStateOf(initialConfig.baiduSecretKey) }
    var showKeys by remember { mutableStateOf(false) }

    fun buildConfig(): AiApiConfig = AiApiConfig(
        asrBaseUrl = asrBaseUrl.trim().trimEnd('/'),
        asrApiKey = asrApiKey.trim(),
        asrModel = asrModel.trim(),
        sourceLanguage = sourceLanguage,
        baiduAppId = baiduAppId.trim(),
        baiduSecretKey = baiduSecretKey.trim()
    )

    val languageOptions = listOf(
        "auto" to "自动",
        "en" to "英语",
        "ja" to "日语",
        "ko" to "韩语"
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 650.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AppColors.Surface)
                .border(1.dp, AppColors.Divider, RoundedCornerShape(18.dp))
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "语音识别与百度翻译配置",
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "视频语音转文字使用下方 ASR 接口，中英文翻译统一使用百度翻译开放平台（密钥仅保存在手机本地）。",
                color = AppColors.TextTertiary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            // Section 1: Baidu Translate API (used for both manual translation and subtitle translation)
            Text(
                text = "一、百度翻译接口（词句翻译 & 字幕翻译）",
                color = AppColors.Accent,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "在 fanyi-api.baidu.com 开通「通用文本翻译」（个人实名认证每月 100 万字符免费）",
                color = AppColors.TextTertiary,
                fontSize = 11.sp
            )

            ConfigField(
                label = "百度翻译 APP ID",
                value = baiduAppId,
                placeholder = "例如：20261228001234567",
                onValueChange = { baiduAppId = it }
            )

            ConfigField(
                label = "百度翻译密钥 (Secret Key)",
                value = baiduSecretKey,
                placeholder = "填入百度翻译控制台的密钥",
                isSecret = !showKeys,
                onValueChange = { baiduSecretKey = it }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showKeys) "隐藏密钥明文" else "显示密钥明文",
                    color = AppColors.Accent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { showKeys = !showKeys }
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                )
            }

            HorizontalDivider(color = AppColors.Divider, thickness = 0.8.dp)

            // Section 2: Speech Recognition (ASR) for video speech-to-subtitle
            Text(
                text = "二、视频语音识别接口（仅 AI 识别视频字幕时需要）",
                color = AppColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TemplateChip("硅基流动", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.siliconflow.cn/v1"
                    asrModel = "FunAudioLLM/SenseVoiceSmall"
                }
                TemplateChip("Groq", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.groq.com/openai/v1"
                    asrModel = "whisper-large-v3-turbo"
                }
                TemplateChip("OpenAI", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.openai.com/v1"
                    asrModel = "whisper-1"
                }
            }

            ConfigField(
                label = "语音识别接口地址 (ASR Base URL)",
                value = asrBaseUrl,
                placeholder = "https://api.siliconflow.cn/v1",
                onValueChange = { asrBaseUrl = it }
            )

            ConfigField(
                label = "语音识别 API Key",
                value = asrApiKey,
                placeholder = "sk-... / pk-... / gsk_...",
                isSecret = !showKeys,
                onValueChange = { asrApiKey = it }
            )

            ConfigField(
                label = "语音识别模型 (ASR / Whisper)",
                value = asrModel,
                placeholder = "FunAudioLLM/SenseVoiceSmall / whisper-1",
                onValueChange = { asrModel = it }
            )

            // Source speech language hint
            Text(
                text = "视频原音语言（指定语言可提高识别准确率）",
                color = AppColors.TextSecondary,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                languageOptions.forEach { (code, label) ->
                    val selected = sourceLanguage == code
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) AppColors.TextPrimary else AppColors.Background)
                            .border(
                                1.dp,
                                if (selected) AppColors.TextPrimary else AppColors.Divider,
                                RoundedCornerShape(8.dp)
                            )
                            .clickable { sourceLanguage = code }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (selected) AppColors.Background else AppColors.TextPrimary,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            val draft = buildConfig()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("取消", color = AppColors.TextSecondary, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = { onSave(draft) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("仅保存", color = AppColors.TextPrimary, fontSize = 13.sp)
                }
                Button(
                    onClick = { onSaveAndGenerate(draft) },
                    enabled = draft.isConfigured,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppColors.Accent,
                        contentColor = AppColors.Background
                    ),
                    modifier = Modifier.weight(1.35f)
                ) {
                    Text("保存并生成", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun TemplateChip(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(AppColors.Background)
            .border(1.dp, AppColors.Divider, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 7.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = AppColors.TextPrimary,
            fontSize = 12.sp
        )
    }
}

@Composable
private fun ConfigField(
    label: String,
    value: String,
    placeholder: String,
    isSecret: Boolean = false,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label, fontSize = 12.sp) },
        placeholder = { Text(placeholder, color = AppColors.TextTertiary, fontSize = 12.sp) },
        singleLine = true,
        visualTransformation = if (isSecret) PasswordVisualTransformation() else VisualTransformation.None,
        shape = RoundedCornerShape(10.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = AppColors.Accent,
            unfocusedBorderColor = AppColors.Divider,
            focusedTextColor = AppColors.TextPrimary,
            unfocusedTextColor = AppColors.TextPrimary,
            focusedLabelColor = AppColors.Accent,
            unfocusedLabelColor = AppColors.TextSecondary,
            focusedContainerColor = AppColors.Background,
            unfocusedContainerColor = AppColors.Background,
            cursorColor = AppColors.Accent
        ),
        modifier = Modifier.fillMaxWidth()
    )
}
