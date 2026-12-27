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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
    var useSameEndpoint by remember { mutableStateOf(initialConfig.useSameEndpointForTranslation) }
    var chatBaseUrl by remember { mutableStateOf(initialConfig.chatBaseUrl) }
    var chatApiKey by remember { mutableStateOf(initialConfig.chatApiKey) }
    var chatModel by remember { mutableStateOf(initialConfig.chatModel) }
    var sourceLanguage by remember { mutableStateOf(initialConfig.sourceLanguage) }
    var showKeys by remember { mutableStateOf(false) }

    fun buildConfig(): AiApiConfig = AiApiConfig(
        asrBaseUrl = asrBaseUrl.trim().trimEnd('/'),
        asrApiKey = asrApiKey.trim(),
        asrModel = asrModel.trim(),
        useSameEndpointForTranslation = useSameEndpoint,
        chatBaseUrl = if (useSameEndpoint) asrBaseUrl.trim().trimEnd('/') else chatBaseUrl.trim().trimEnd('/'),
        chatApiKey = if (useSameEndpoint) asrApiKey.trim() else chatApiKey.trim(),
        chatModel = chatModel.trim(),
        sourceLanguage = sourceLanguage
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
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(AppColors.Surface)
                .border(1.dp, AppColors.Divider, RoundedCornerShape(18.dp))
                .padding(18.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "配置 OpenAI 兼容 AI 接口",
                color = AppColors.TextPrimary,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "用于本地视频语音识别 + 自动翻译中文并匹配双语字幕（Key 仅保存在手机本地，生成后永久缓存离线复用）。",
                color = AppColors.TextTertiary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )

            // Quick provider templates (fills URL + recommended models; user just pastes Key)
            Text(
                text = "填入常用服务商地址与默认模型",
                color = AppColors.TextSecondary,
                fontSize = 12.sp
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TemplateChip("Groq", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.groq.com/openai/v1"
                    asrModel = "whisper-large-v3-turbo"
                    chatModel = "llama-3.3-70b-versatile"
                }
                TemplateChip("硅基流动", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.siliconflow.cn/v1"
                    asrModel = "FunAudioLLM/SenseVoiceSmall"
                    chatModel = "Qwen/Qwen2.5-7B-Instruct"
                }
                TemplateChip("OpenAI", Modifier.weight(1f)) {
                    asrBaseUrl = "https://api.openai.com/v1"
                    asrModel = "whisper-1"
                    chatModel = "gpt-4o-mini"
                }
            }

            ConfigField(
                label = "接口地址 (Base URL)",
                value = asrBaseUrl,
                placeholder = "https://api.openai.com/v1",
                onValueChange = { asrBaseUrl = it }
            )

            ConfigField(
                label = "API Key",
                value = asrApiKey,
                placeholder = "sk-... 或 gsk_...",
                isSecret = !showKeys,
                onValueChange = { asrApiKey = it }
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

            ConfigField(
                label = "语音识别模型 (ASR / Whisper)",
                value = asrModel,
                placeholder = "whisper-large-v3-turbo / whisper-1",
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

            ConfigField(
                label = "中文翻译模型 (Chat Completions)",
                value = chatModel,
                placeholder = "gpt-4o-mini / deepseek-chat / llama-3.3-70b-versatile",
                onValueChange = { chatModel = it }
            )

            // Optional separate endpoint for translation (e.g. Groq Whisper + DeepSeek Chat)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(AppColors.Background)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "翻译复用同一地址与 Key",
                        color = AppColors.TextPrimary,
                        fontSize = 13.sp
                    )
                    Text(
                        text = "关闭后可单独配置翻译接口（如 Groq 识别 + DeepSeek 翻译）",
                        color = AppColors.TextTertiary,
                        fontSize = 11.sp
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Switch(
                    checked = useSameEndpoint,
                    onCheckedChange = { useSameEndpoint = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = AppColors.Background,
                        checkedTrackColor = AppColors.Accent
                    )
                )
            }

            if (!useSameEndpoint) {
                ConfigField(
                    label = "翻译接口地址 (Chat Base URL)",
                    value = chatBaseUrl,
                    placeholder = "https://api.deepseek.com/v1",
                    onValueChange = { chatBaseUrl = it }
                )
                ConfigField(
                    label = "翻译 API Key",
                    value = chatApiKey,
                    placeholder = "sk-...",
                    isSecret = !showKeys,
                    onValueChange = { chatApiKey = it }
                )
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
