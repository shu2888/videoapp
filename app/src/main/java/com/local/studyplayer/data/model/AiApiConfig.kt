package com.local.studyplayer.data.model

/**
 * Configuration for speech recognition (OpenAI-compatible ASR) and Baidu Translate API.
 * Stored strictly on-device in SharedPreferences.
 */
data class AiApiConfig(
    val asrBaseUrl: String = "https://api.siliconflow.cn/v1",
    val asrApiKey: String = "",
    val asrModel: String = "FunAudioLLM/SenseVoiceSmall",
    val sourceLanguage: String = "auto", // "auto", "en", "ja", "ko"
    val baiduAppId: String = "",
    val baiduSecretKey: String = ""
) {
    val isBaiduTranslateConfigured: Boolean
        get() = baiduAppId.isNotBlank() && baiduSecretKey.isNotBlank()

    val isAsrConfigured: Boolean
        get() = asrBaseUrl.isNotBlank() &&
            asrApiKey.isNotBlank() &&
            asrModel.isNotBlank()

    val isConfigured: Boolean
        get() = isAsrConfigured && isBaiduTranslateConfigured
}
