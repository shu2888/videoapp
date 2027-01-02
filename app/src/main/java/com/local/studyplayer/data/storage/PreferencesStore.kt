package com.local.studyplayer.data.storage

import android.content.Context
import android.content.SharedPreferences
import com.local.studyplayer.data.model.SavedSafFolder
import com.local.studyplayer.data.model.SubtitleDisplayMode
import org.json.JSONArray
import org.json.JSONObject

class PreferencesStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSavedSafFolders(): List<SavedSafFolder> {
        val raw = prefs.getString(KEY_SAF_FOLDERS, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val uri = obj.optString("uri")
                    val name = obj.optString("name")
                    val addedAt = obj.optLong("addedAt", 0L)
                    if (uri.isNotBlank()) {
                        add(SavedSafFolder(uriString = uri, displayName = name.ifBlank { "本地目录" }, addedAtMs = addedAt))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun addSafFolder(folder: SavedSafFolder) {
        val existing = getSavedSafFolders().filterNot { it.uriString == folder.uriString }
        saveSafFolders(listOf(folder) + existing)
    }

    fun removeSafFolder(uriString: String) {
        val updated = getSavedSafFolders().filterNot { it.uriString == uriString }
        saveSafFolders(updated)
    }

    private fun saveSafFolders(folders: List<SavedSafFolder>) {
        val arr = JSONArray()
        folders.forEach { folder ->
            arr.put(
                JSONObject().apply {
                    put("uri", folder.uriString)
                    put("name", folder.displayName)
                    put("addedAt", folder.addedAtMs)
                }
            )
        }
        prefs.edit().putString(KEY_SAF_FOLDERS, arr.toString()).apply()
    }

    fun getFavoriteVideoIds(): Set<String> {
        return prefs.getStringSet(KEY_FAVORITE_VIDEOS, emptySet())?.toSet() ?: emptySet()
    }

    fun toggleFavoriteVideo(videoId: String): Boolean {
        val current = getFavoriteVideoIds().toMutableSet()
        val nowFavorite = if (videoId in current) {
            current.remove(videoId)
            false
        } else {
            current.add(videoId)
            true
        }
        prefs.edit().putStringSet(KEY_FAVORITE_VIDEOS, current).apply()
        return nowFavorite
    }

    fun getPlaybackPosition(videoId: String): Long {
        return prefs.getLong("$KEY_POS_PREFIX${videoId.hashCode()}", 0L)
    }

    fun savePlaybackPosition(videoId: String, positionMs: Long) {
        prefs.edit().putLong("$KEY_POS_PREFIX${videoId.hashCode()}", positionMs.coerceAtLeast(0L)).apply()
    }

    fun getBookmarkedCueIndices(videoId: String): Set<Int> {
        val raw = prefs.getStringSet("$KEY_BOOKMARK_CUES_PREFIX${videoId.hashCode()}", emptySet())
            ?: return emptySet()
        return raw.mapNotNull { it.toIntOrNull() }.toSet()
    }

    fun toggleBookmarkedCue(videoId: String, cueIndex: Int): Set<Int> {
        val current = getBookmarkedCueIndices(videoId).toMutableSet()
        if (cueIndex in current) current.remove(cueIndex) else current.add(cueIndex)
        prefs.edit()
            .putStringSet(
                "$KEY_BOOKMARK_CUES_PREFIX${videoId.hashCode()}",
                current.map { it.toString() }.toSet()
            )
            .apply()
        return current
    }

    fun getSubtitleDisplayMode(): SubtitleDisplayMode {
        val name = prefs.getString(KEY_SUBTITLE_MODE, SubtitleDisplayMode.BILINGUAL.name)
        return SubtitleDisplayMode.entries.firstOrNull { it.name == name } ?: SubtitleDisplayMode.BILINGUAL
    }

    fun saveSubtitleDisplayMode(mode: SubtitleDisplayMode) {
        prefs.edit().putString(KEY_SUBTITLE_MODE, mode.name).apply()
    }

    fun getFullscreenSubtitlePosition(): Float {
        return prefs.getFloat(KEY_FULLSCREEN_SUB_POS, DEFAULT_FULLSCREEN_SUB_POS).coerceIn(0.0f, 1.0f)
    }

    fun saveFullscreenSubtitlePosition(position: Float) {
        prefs.edit().putFloat(KEY_FULLSCREEN_SUB_POS, position.coerceIn(0.0f, 1.0f)).apply()
    }

    fun getBackgroundPlaybackEnabled(): Boolean {
        return prefs.getBoolean(KEY_BACKGROUND_PLAYBACK, true)
    }

    fun saveBackgroundPlaybackEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BACKGROUND_PLAYBACK, enabled).apply()
    }

    fun getFullscreenSubtitleBgAlpha(): Float {
        return prefs.getFloat(KEY_FULLSCREEN_SUB_BG_ALPHA, DEFAULT_FULLSCREEN_SUB_BG_ALPHA).coerceIn(0.0f, 1.0f)
    }

    fun saveFullscreenSubtitleBgAlpha(alpha: Float) {
        prefs.edit().putFloat(KEY_FULLSCREEN_SUB_BG_ALPHA, alpha.coerceIn(0.0f, 1.0f)).apply()
    }

    /** -1f means follow system brightness; otherwise 0.05f..1.0f */
    fun getScreenBrightness(): Float {
        val raw = prefs.getFloat(KEY_SCREEN_BRIGHTNESS, BRIGHTNESS_FOLLOW_SYSTEM)
        return if (raw < 0f) BRIGHTNESS_FOLLOW_SYSTEM else raw.coerceIn(0.05f, 1.0f)
    }

    fun saveScreenBrightness(brightness: Float) {
        val value = if (brightness < 0f) BRIGHTNESS_FOLLOW_SYSTEM else brightness.coerceIn(0.05f, 1.0f)
        prefs.edit().putFloat(KEY_SCREEN_BRIGHTNESS, value).apply()
    }

    fun getAiApiConfig(): com.local.studyplayer.data.model.AiApiConfig {
        val raw = prefs.getString(KEY_AI_API_CONFIG, null)
            ?: return com.local.studyplayer.data.model.AiApiConfig()
        return try {
            val obj = JSONObject(raw)
            com.local.studyplayer.data.model.AiApiConfig(
                baiduAppId = obj.optString("baiduAppId", ""),
                baiduSecretKey = obj.optString("baiduSecretKey", ""),
                llmBaseUrl = obj.optString(
                    "llmBaseUrl",
                    com.local.studyplayer.data.model.AiApiConfig.DEFAULT_LLM_BASE_URL
                ).ifBlank { com.local.studyplayer.data.model.AiApiConfig.DEFAULT_LLM_BASE_URL },
                llmApiKey = obj.optString("llmApiKey", ""),
                llmModel = obj.optString(
                    "llmModel",
                    com.local.studyplayer.data.model.AiApiConfig.DEFAULT_LLM_MODEL
                ).ifBlank { com.local.studyplayer.data.model.AiApiConfig.DEFAULT_LLM_MODEL }
            )
        } catch (_: Exception) {
            com.local.studyplayer.data.model.AiApiConfig()
        }
    }

    fun saveAiApiConfig(config: com.local.studyplayer.data.model.AiApiConfig) {
        val obj = JSONObject().apply {
            put("baiduAppId", config.baiduAppId.trim())
            put("baiduSecretKey", config.baiduSecretKey.trim())
            put("llmBaseUrl", config.llmBaseUrl.trim())
            put("llmApiKey", config.llmApiKey.trim())
            put("llmModel", config.llmModel.trim())
        }
        prefs.edit().putString(KEY_AI_API_CONFIG, obj.toString()).apply()
    }

    fun getWordFollowEnabled(): Boolean {
        return prefs.getBoolean(KEY_WORD_FOLLOW, true)
    }

    fun saveWordFollowEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WORD_FOLLOW, enabled).apply()
    }

    fun getPlayerDarkTheme(): Boolean {
        return prefs.getBoolean(KEY_PLAYER_DARK_THEME, false)
    }

    fun savePlayerDarkTheme(dark: Boolean) {
        prefs.edit().putBoolean(KEY_PLAYER_DARK_THEME, dark).apply()
    }

    fun getFullscreenWordHighlightColor(): Long {
        return prefs.getLong(KEY_FULLSCREEN_WORD_COLOR, DEFAULT_FULLSCREEN_WORD_COLOR)
    }

    fun saveFullscreenWordHighlightColor(argb: Long) {
        prefs.edit().putLong(KEY_FULLSCREEN_WORD_COLOR, argb).apply()
    }

    fun getSubtitleSelectionBgColor(): Long {
        return prefs.getLong(KEY_SUBTITLE_SELECTION_BG_COLOR, DEFAULT_SUBTITLE_SELECTION_BG_COLOR)
    }

    fun saveSubtitleSelectionBgColor(argb: Long) {
        prefs.edit().putLong(KEY_SUBTITLE_SELECTION_BG_COLOR, argb).apply()
    }

    fun getSubtitleCueEdits(videoId: String): Map<Int, SubtitleCueEdit> {
        val raw = prefs.getString("$KEY_SUBTITLE_EDITS_PREFIX${videoId.hashCode()}", null)
            ?: return emptyMap()
        return decodeSubtitleCueEdits(raw)
    }

    fun saveSubtitleCueEdit(
        videoId: String,
        cueIndex: Int,
        primaryText: String,
        secondaryText: String
    ) {
        val current = getSubtitleCueEdits(videoId).toMutableMap()
        current[cueIndex] = SubtitleCueEdit(primaryText = primaryText, secondaryText = secondaryText)
        prefs.edit()
            .putString("$KEY_SUBTITLE_EDITS_PREFIX${videoId.hashCode()}", encodeSubtitleCueEdits(current))
            .apply()
    }

    companion object {
        const val DEFAULT_FULLSCREEN_SUB_POS = 0.72f
        const val DEFAULT_FULLSCREEN_SUB_BG_ALPHA = 0.55f
        const val DEFAULT_FULLSCREEN_WORD_COLOR = 0xFF2FE06FL
        const val DEFAULT_SUBTITLE_SELECTION_BG_COLOR = 0xFF38BDF8L
        const val BRIGHTNESS_FOLLOW_SYSTEM = -1.0f

        private const val PREFS_NAME = "local_study_player_prefs"
        private const val KEY_SAF_FOLDERS = "saf_folders"
        private const val KEY_FAVORITE_VIDEOS = "favorite_videos"
        private const val KEY_POS_PREFIX = "pos_"
        private const val KEY_BOOKMARK_CUES_PREFIX = "cues_"
        private const val KEY_SUBTITLE_EDITS_PREFIX = "sub_edits_"
        private const val KEY_SUBTITLE_MODE = "subtitle_mode"
        private const val KEY_FULLSCREEN_SUB_POS = "fullscreen_sub_pos"
        private const val KEY_FULLSCREEN_SUB_BG_ALPHA = "fullscreen_sub_bg_alpha"
        private const val KEY_BACKGROUND_PLAYBACK = "background_playback_enabled"
        private const val KEY_SCREEN_BRIGHTNESS = "screen_brightness"
        private const val KEY_AI_API_CONFIG = "ai_api_config"
        private const val KEY_WORD_FOLLOW = "word_follow_enabled"
        private const val KEY_PLAYER_DARK_THEME = "player_dark_theme"
        private const val KEY_FULLSCREEN_WORD_COLOR = "fullscreen_word_highlight_color"
        private const val KEY_SUBTITLE_SELECTION_BG_COLOR = "subtitle_selection_bg_color"

        internal fun encodeSubtitleCueEdits(edits: Map<Int, SubtitleCueEdit>): String {
            val root = JSONObject()
            edits.forEach { (index, edit) ->
                val item = JSONObject().apply {
                    put("p", edit.primaryText)
                    put("s", edit.secondaryText)
                }
                root.put(index.toString(), item)
            }
            return root.toString()
        }

        internal fun decodeSubtitleCueEdits(raw: String): Map<Int, SubtitleCueEdit> {
            return try {
                val root = JSONObject(raw)
                val map = linkedMapOf<Int, SubtitleCueEdit>()
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val index = key.toIntOrNull() ?: continue
                    val obj = root.optJSONObject(key) ?: continue
                    map[index] = SubtitleCueEdit(
                        primaryText = obj.optString("p", ""),
                        secondaryText = obj.optString("s", "")
                    )
                }
                map
            } catch (_: Exception) {
                emptyMap()
            }
        }
    }
}

data class SubtitleCueEdit(
    val primaryText: String,
    val secondaryText: String
)
