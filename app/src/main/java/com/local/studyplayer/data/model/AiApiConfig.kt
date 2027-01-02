package com.local.studyplayer.data.model

/**
 * Local on-device credentials for Baidu Translate API and OpenAI-compatible LLM API
 * (used by sentence grammar analysis).
 */
data class AiApiConfig(
    val baiduAppId: String = "",
    val baiduSecretKey: String = "",
    val llmBaseUrl: String = DEFAULT_LLM_BASE_URL,
    val llmApiKey: String = "",
    val llmModel: String = DEFAULT_LLM_MODEL
) {
    val isBaiduTranslateConfigured: Boolean
        get() = baiduAppId.isNotBlank() && baiduSecretKey.isNotBlank()

    val isLlmConfigured: Boolean
        get() = llmBaseUrl.isNotBlank() && llmApiKey.isNotBlank() && llmModel.isNotBlank()

    companion object {
        const val DEFAULT_LLM_BASE_URL = "https://api.deepseek.com"
        const val DEFAULT_LLM_MODEL = "deepseek-chat"
    }
}
