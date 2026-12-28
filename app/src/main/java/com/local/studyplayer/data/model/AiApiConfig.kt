package com.local.studyplayer.data.model

/**
 * Local on-device credentials for Baidu Translate API (used by manual word/sentence lookup).
 */
data class AiApiConfig(
    val baiduAppId: String = "",
    val baiduSecretKey: String = ""
) {
    val isBaiduTranslateConfigured: Boolean
        get() = baiduAppId.isNotBlank() && baiduSecretKey.isNotBlank()
}
