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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.rounded.BookmarkAdded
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.local.studyplayer.data.media.PronunciationPlayer
import com.local.studyplayer.data.model.VocabWord
import com.local.studyplayer.data.subtitle.BaiduTranslateClient
import com.local.studyplayer.data.subtitle.BaiduTranslateClient.ManualTranslationResult
import com.local.studyplayer.data.subtitle.BaiduTranslateClient.TranslationDirection
import com.local.studyplayer.ui.theme.AppColors
import java.util.Locale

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
    onSaveBaiduCredentials: (appId: String, secretKey: String) -> Unit,
    onCopyResult: (String) -> Unit,
    onAddToVocab: (ManualTranslationResult) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusManager = LocalFocusManager.current
    val clipboardManager = LocalClipboardManager.current

    val pronunciationPlayer = remember(context) { PronunciationPlayer(context) }
    DisposableEffect(pronunciationPlayer) {
        onDispose { pronunciationPlayer.release() }
    }

    val isConfigured = uiState.aiApiConfig.isBaiduTranslateConfigured
    var showBaiduConfig by remember { mutableStateOf(!isConfigured) }
    var draftAppId by remember(uiState.aiApiConfig.baiduAppId) {
        mutableStateOf(uiState.aiApiConfig.baiduAppId)
    }
    var draftSecret by remember(uiState.aiApiConfig.baiduSecretKey) {
        mutableStateOf(uiState.aiApiConfig.baiduSecretKey)
    }
    var showSecretPlain by remember { mutableStateOf(false) }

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
            // Header row: title + inline Baidu key config toggle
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
                    text = "百度翻译",
                    color = AppColors.TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (showBaiduConfig || !isConfigured) {
                                AppColors.Accent.copy(alpha = 0.16f)
                            } else {
                                AppColors.SurfaceElevated
                            }
                        )
                        .clickable { showBaiduConfig = !showBaiduConfig }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "配置百度翻译密钥",
                        tint = if (isConfigured) AppColors.TextSecondary else AppColors.Accent,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = when {
                            showBaiduConfig -> "收起配置"
                            isConfigured -> "修改密钥"
                            else -> "配置密钥"
                        },
                        color = if (isConfigured && !showBaiduConfig) AppColors.TextSecondary else AppColors.Accent,
                        fontSize = 11.sp
                    )
                }
            }

            // Inline Baidu Translate APP ID & Secret Key editor
            if (showBaiduConfig) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Background)
                        .border(1.dp, AppColors.Accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "百度翻译开放平台凭证（fanyi-api.baidu.com 通用文本翻译）",
                        color = AppColors.TextSecondary,
                        fontSize = 11.sp
                    )
                    OutlinedTextField(
                        value = draftAppId,
                        onValueChange = { draftAppId = it },
                        label = { Text("百度 APP ID", fontSize = 12.sp) },
                        placeholder = { Text("填入纯数字 APP ID", color = AppColors.TextTertiary, fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Accent,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary,
                            focusedLabelColor = AppColors.Accent,
                            unfocusedLabelColor = AppColors.TextSecondary,
                            focusedContainerColor = AppColors.Surface,
                            unfocusedContainerColor = AppColors.Surface,
                            cursorColor = AppColors.Accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = draftSecret,
                        onValueChange = { draftSecret = it },
                        label = { Text("百度密钥 (Secret Key)", fontSize = 12.sp) },
                        placeholder = { Text("填入百度翻译密钥", color = AppColors.TextTertiary, fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = if (showSecretPlain) VisualTransformation.None else PasswordVisualTransformation(),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = AppColors.Accent,
                            unfocusedBorderColor = AppColors.Divider,
                            focusedTextColor = AppColors.TextPrimary,
                            unfocusedTextColor = AppColors.TextPrimary,
                            focusedLabelColor = AppColors.Accent,
                            unfocusedLabelColor = AppColors.TextSecondary,
                            focusedContainerColor = AppColors.Surface,
                            unfocusedContainerColor = AppColors.Surface,
                            cursorColor = AppColors.Accent
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (showSecretPlain) "隐藏密钥明文" else "显示密钥明文",
                            color = AppColors.Accent,
                            fontSize = 12.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { showSecretPlain = !showSecretPlain }
                                .padding(horizontal = 4.dp, vertical = 2.dp)
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = {
                                focusManager.clearFocus()
                                onSaveBaiduCredentials(draftAppId.trim(), draftSecret.trim())
                                if (draftAppId.isNotBlank() && draftSecret.isNotBlank()) {
                                    showBaiduConfig = false
                                }
                            },
                            enabled = draftAppId.isNotBlank() && draftSecret.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = AppColors.Accent,
                                contentColor = Color.White,
                                disabledContainerColor = AppColors.SurfaceElevated,
                                disabledContentColor = AppColors.TextTertiary
                            ),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("保存百度密钥", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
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
                        if (isConfigured && uiState.manualTranslateInput.isNotBlank() && !uiState.isManualTranslating) {
                            onTranslate()
                        } else if (!isConfigured) {
                            showBaiduConfig = true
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
                        if (!isConfigured) {
                            showBaiduConfig = true
                        } else {
                            onTranslate()
                        }
                    },
                    enabled = !uiState.isManualTranslating &&
                        (uiState.manualTranslateInput.isNotBlank() || !isConfigured),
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
                            imageVector = Icons.Outlined.Translate,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(
                            text = if (isConfigured) "立即翻译" else "请先填百度密钥",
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

            // Translation result card (Baidu translation + phonetics/audio + word POS + bilingual examples)
            uiState.manualTranslationResult?.let { result ->
                val dict = result.dictionary
                val speakTarget = if (result.fromLang.equals("zh", ignoreCase = true) &&
                    result.toLang.equals("en", ignoreCase = true)
                ) {
                    result.translatedText
                } else {
                    result.sourceText
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AppColors.Background)
                        .border(1.dp, AppColors.Divider, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Top bar: source label + add to vocab + copy
                    val vocabCandidateKey = VocabWord.normalizeVocabKey(speakTarget)
                    val isAlreadyInVocab = vocabCandidateKey.isNotEmpty() && vocabCandidateKey in uiState.savedVocabKeys
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = result.details.ifBlank { "百度翻译结果" },
                            color = AppColors.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )

                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    if (isAlreadyInVocab) {
                                        AppColors.SubtitleTag.copy(alpha = 0.16f)
                                    } else {
                                        AppColors.Accent.copy(alpha = 0.16f)
                                    }
                                )
                                .clickable { onAddToVocab(result) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isAlreadyInVocab) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                                contentDescription = if (isAlreadyInVocab) "已在生词本" else "加入生词",
                                tint = if (isAlreadyInVocab) AppColors.SubtitleTag else AppColors.Accent,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isAlreadyInVocab) "已在生词本" else "加入生词",
                                color = if (isAlreadyInVocab) AppColors.SubtitleTag else AppColors.Accent,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }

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
                                text = "复制",
                                color = AppColors.TextSecondary,
                                fontSize = 11.sp
                            )
                        }
                    }

                    // Main Baidu translation text
                    Text(
                        text = result.translatedText,
                        color = Color.White,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        lineHeight = 25.sp
                    )

                    // Pronunciation pills (UK / US phonetics with 1-tap human voice + TTS fallback)
                    val hasUk = !dict?.ukPhonetic.isNullOrBlank()
                    val hasUs = !dict?.usPhonetic.isNullOrBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hasUk) {
                            PronunciationPill(
                                label = "英 /${dict!!.ukPhonetic}/",
                                onClick = {
                                    pronunciationPlayer.play(
                                        text = speakTarget,
                                        audioUrl = dict.ukAudioUrl.ifBlank {
                                            BaiduTranslateClient.buildVoiceAudioUrl(speakTarget, accentType = 1)
                                        },
                                        locale = Locale.UK
                                    )
                                }
                            )
                        }
                        if (hasUs) {
                            PronunciationPill(
                                label = "美 /${dict!!.usPhonetic}/",
                                onClick = {
                                    pronunciationPlayer.play(
                                        text = speakTarget,
                                        audioUrl = dict.usAudioUrl.ifBlank {
                                            BaiduTranslateClient.buildVoiceAudioUrl(speakTarget, accentType = 2)
                                        },
                                        locale = Locale.US
                                    )
                                }
                            )
                        }
                        if (!hasUk && !hasUs) {
                            PronunciationPill(
                                label = "朗读发音",
                                onClick = {
                                    val voiceUrl = if (speakTarget.length <= 160 && !BaiduTranslateClient.isPredominantlyChinese(speakTarget)) {
                                        BaiduTranslateClient.buildVoiceAudioUrl(speakTarget, accentType = 2)
                                    } else {
                                        null
                                    }
                                    val locale = if (BaiduTranslateClient.isPredominantlyChinese(speakTarget)) {
                                        Locale.SIMPLIFIED_CHINESE
                                    } else {
                                        Locale.US
                                    }
                                    pronunciationPlayer.play(
                                        text = speakTarget,
                                        audioUrl = voiceUrl,
                                        locale = locale
                                    )
                                }
                            )
                        }
                    }

                    // Word type / Part of speech section
                    if (dict != null && dict.partsOfSpeech.isNotEmpty()) {
                        HorizontalDivider(color = AppColors.Divider, thickness = 0.6.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "词性释义",
                                color = AppColors.TextTertiary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            dict.partsOfSpeech.forEach { item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    if (item.pos.isNotBlank()) {
                                        Text(
                                            text = item.pos,
                                            color = AppColors.Accent,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier
                                                .padding(top = 1.dp, end = 7.dp)
                                                .clip(RoundedCornerShape(5.dp))
                                                .background(AppColors.Accent.copy(alpha = 0.14f))
                                                .padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                    Text(
                                        text = item.meaning,
                                        color = AppColors.TextPrimary,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            if (dict.wordForms.isNotEmpty()) {
                                Text(
                                    text = dict.wordForms.joinToString(" · "),
                                    color = AppColors.TextTertiary,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    // Bilingual example sentences section
                    if (dict != null && dict.examples.isNotEmpty()) {
                        HorizontalDivider(color = AppColors.Divider, thickness = 0.6.dp)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "实用例句",
                                color = AppColors.TextTertiary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                            dict.examples.forEachIndexed { idx, ex ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AppColors.Surface.copy(alpha = 0.7f))
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${ex.original}",
                                            color = AppColors.TextPrimary,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp
                                        )
                                        if (ex.translation.isNotBlank()) {
                                            Text(
                                                text = ex.translation,
                                                color = AppColors.TextSecondary,
                                                fontSize = 12.sp,
                                                lineHeight = 18.sp
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .clickable {
                                                val speakSentence = if (BaiduTranslateClient.isPredominantlyChinese(ex.original) &&
                                                    ex.translation.isNotBlank() &&
                                                    !BaiduTranslateClient.isPredominantlyChinese(ex.translation)
                                                ) {
                                                    ex.translation
                                                } else {
                                                    ex.original
                                                }
                                                pronunciationPlayer.play(
                                                    text = speakSentence,
                                                    audioUrl = BaiduTranslateClient.buildVoiceAudioUrl(speakSentence, accentType = 2),
                                                    locale = Locale.US
                                                )
                                            }
                                            .padding(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                                            contentDescription = "朗读例句",
                                            tint = AppColors.Accent,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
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

@Composable
private fun PronunciationPill(
    label: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(AppColors.Surface)
            .border(1.dp, AppColors.Accent.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
            contentDescription = label,
            tint = AppColors.Accent,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = AppColors.TextPrimary,
            fontSize = 12.sp
        )
    }
}
