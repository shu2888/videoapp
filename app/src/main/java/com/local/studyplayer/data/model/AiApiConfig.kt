package com.local.studyplayer.data.model

/**
 * Configuration for OpenAI-compatible speech recognition (ASR) and subtitle translation.
 * Stored strictly on-device in SharedPreferences.
 */
data class AiApiConfig(
    val asrBaseUrl: String = "https://api.groq.com/openai/v1",
    val asrApiKey: String = "",
    val asrModel: String = "whisper-large-v3-turbo",
    val useSameEndpointForTranslation: Boolean = true,
    val chatBaseUrl: String = "https://api.groq.com/openai/v1",
    val chatApiKey: String = "",
    val chatModel: String = "llama-3.3-70b-versatile",
    val sourceLanguage: String = "auto" // "auto", "en", "ja", "ko"
) {
    val effectiveChatBaseUrl: String
        get() = if (useSameEndpointForTranslation) asrBaseUrl else chatBaseUrl

    val effectiveChatApiKey: String
        get() = if (useSameEndpointForTranslation) asrApiKey else chatApiKey

    val isChatConfigured: Boolean
        get() = effectiveChatBaseUrl.isNotBlank() &&
            effectiveChatApiKey.isNotBlank() &&
            chatModel.isNotBlank()

    val isConfigured: Boolean
        get() = asrBaseUrl.isNotBlank() &&
            asrApiKey.isNotBlank() &&
            asrModel.isNotBlank() &&
            isChatConfigured
}
