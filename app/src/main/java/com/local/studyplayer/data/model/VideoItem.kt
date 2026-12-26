package com.local.studyplayer.data.model

import android.net.Uri

enum class SubtitleSourceType {
    NONE,
    EXTERNAL_BILINGUAL,
    EXTERNAL_DUAL_FILES,
    EXTERNAL_SINGLE,
    EMBEDDED
}

data class SubtitleAttachment(
    val primaryUri: Uri,
    val primaryName: String,
    val secondaryUri: Uri? = null,
    val secondaryName: String? = null,
    val sourceType: SubtitleSourceType = SubtitleSourceType.EXTERNAL_SINGLE
)

data class VideoItem(
    val id: String,
    val uri: Uri,
    val title: String,
    val fileName: String,
    val folderName: String,
    val folderPath: String,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val lastModifiedMs: Long = 0L,
    val mimeType: String = "video/*",
    val isFromSaf: Boolean = false,
    val matchedSubtitle: SubtitleAttachment? = null
)

data class FolderEntry(
    val id: String,
    val name: String,
    val path: String,
    val uri: Uri? = null,
    val videoCount: Int = 0,
    val isSafRoot: Boolean = false,
    val isSafSubfolder: Boolean = false
)

data class SavedSafFolder(
    val uriString: String,
    val displayName: String,
    val addedAtMs: Long = System.currentTimeMillis()
)
