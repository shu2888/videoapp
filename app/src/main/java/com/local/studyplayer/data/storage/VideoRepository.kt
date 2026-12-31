package com.local.studyplayer.data.storage

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.local.studyplayer.data.model.FolderEntry
import com.local.studyplayer.data.model.SubtitleAttachment
import com.local.studyplayer.data.model.SubtitleCue
import com.local.studyplayer.data.model.VideoItem
import com.local.studyplayer.data.subtitle.SiblingFile
import com.local.studyplayer.data.subtitle.SubtitleMatcher
import com.local.studyplayer.data.subtitle.SubtitleParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SafDirectoryListing(
    val folderName: String,
    val subfolders: List<FolderEntry>,
    val videos: List<VideoItem>
)

data class MediaStoreScanResult(
    val folders: List<FolderEntry>,
    val videosByFolderId: Map<String, List<VideoItem>>,
    val allVideos: List<VideoItem>
)

class VideoRepository(private val context: Context) {

    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "webm", "avi", "m4v", "ts", "m2ts", "3gp", "flv", "wmv"
    )

    fun resolveTreeDisplayName(treeUri: Uri): String {
        val docFile = DocumentFile.fromTreeUri(context, treeUri)
        val name = docFile?.name
        if (!name.isNullOrBlank()) return name
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull()
        return docId?.substringAfterLast(':')?.substringAfterLast('/')?.ifBlank { "手机目录" } ?: "手机目录"
    }

    /**
     * Lists child subfolders and video files inside a SAF tree directory using a single
     * ContentResolver query for high speed, and automatically matches sibling subtitle files.
     */
    suspend fun listSafDirectory(
        treeUri: Uri,
        parentDocumentId: String? = null,
        folderDisplayName: String = ""
    ): SafDirectoryListing = withContext(Dispatchers.IO) {
        val targetDocId = parentDocumentId ?: DocumentsContract.getTreeDocumentId(treeUri)
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, targetDocId)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )

        val subfolders = mutableListOf<FolderEntry>()
        val rawVideos = mutableListOf<RawSafDoc>()
        val siblingSubtitles = mutableListOf<SiblingFile>()

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
            val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
            val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

            while (cursor.moveToNext()) {
                val docId = if (idCol >= 0) cursor.getString(idCol) else continue
                val name = if (nameCol >= 0) cursor.getString(nameCol) ?: continue else continue
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol) ?: "" else ""
                val size = if (sizeCol >= 0 && !cursor.isNull(sizeCol)) cursor.getLong(sizeCol) else 0L
                val lastMod = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L

                if (name.startsWith(".")) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                when {
                    mime == DocumentsContract.Document.MIME_TYPE_DIR -> {
                        subfolders.add(
                            FolderEntry(
                                id = docId,
                                name = name,
                                path = docId,
                                uri = docUri,
                                isSafSubfolder = true
                            )
                        )
                    }
                    isVideoFile(name, mime) -> {
                        rawVideos.add(
                            RawSafDoc(
                                docId = docId,
                                uri = docUri,
                                name = name,
                                mime = mime.ifBlank { "video/*" },
                                size = size,
                                lastModified = lastMod
                            )
                        )
                    }
                    SubtitleMatcher.isSubtitleFile(name) -> {
                        siblingSubtitles.add(SiblingFile(name = name, uri = docUri))
                    }
                }
            }
        }

        val resolvedFolderName = folderDisplayName.ifBlank { resolveTreeDisplayName(treeUri) }

        val videos = rawVideos
            .sortedBy { it.name.lowercase() }
            .map { raw ->
                val matched = SubtitleMatcher.matchForVideo(raw.name, siblingSubtitles)
                VideoItem(
                    id = raw.uri.toString(),
                    uri = raw.uri,
                    title = raw.name.substringBeforeLast('.').ifBlank { raw.name },
                    fileName = raw.name,
                    folderName = resolvedFolderName,
                    folderPath = targetDocId,
                    durationMs = 0L,
                    sizeBytes = raw.size,
                    lastModifiedMs = raw.lastModified,
                    mimeType = raw.mime,
                    isFromSaf = true,
                    matchedSubtitle = matched
                )
            }

        SafDirectoryListing(
            folderName = resolvedFolderName,
            subfolders = subfolders.sortedBy { it.name.lowercase() },
            videos = videos
        )
    }

    /**
     * Scans device videos via MediaStore and groups them by phone directory (bucket / relative path).
     */
    suspend fun scanMediaStoreVideos(): MediaStoreScanResult = withContext(Dispatchers.IO) {
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = buildList {
            add(MediaStore.Video.Media._ID)
            add(MediaStore.Video.Media.DISPLAY_NAME)
            add(MediaStore.Video.Media.TITLE)
            add(MediaStore.Video.Media.DURATION)
            add(MediaStore.Video.Media.SIZE)
            add(MediaStore.Video.Media.DATE_MODIFIED)
            add(MediaStore.Video.Media.MIME_TYPE)
            add(MediaStore.Video.Media.BUCKET_ID)
            add(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                add(MediaStore.Video.Media.RELATIVE_PATH)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
        val videosByFolder = linkedMapOf<String, MutableList<VideoItem>>()
        val folderMeta = linkedMapOf<String, Pair<String, String>>() // id -> (name, path)
        val allVideos = mutableListOf<VideoItem>()

        context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
            val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
            val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
            val mimeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
            val bucketIdCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            val bucketNameCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val fileName = cursor.getString(nameCol) ?: continue
                val duration = cursor.getLong(durationCol)
                val size = cursor.getLong(sizeCol)
                val dateMod = cursor.getLong(dateCol) * 1000L
                val mime = cursor.getString(mimeCol) ?: "video/*"
                val bucketId = if (bucketIdCol >= 0) cursor.getString(bucketIdCol) ?: "root" else "root"
                val bucketName = if (bucketNameCol >= 0) cursor.getString(bucketNameCol) ?: "手机内存" else "手机内存"
                val relPath = if (relPathCol >= 0) cursor.getString(relPathCol) ?: "$bucketName/" else "$bucketName/"

                val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val item = VideoItem(
                    id = contentUri.toString(),
                    uri = contentUri,
                    title = fileName.substringBeforeLast('.').ifBlank { fileName },
                    fileName = fileName,
                    folderName = bucketName,
                    folderPath = relPath.trimEnd('/'),
                    durationMs = duration,
                    sizeBytes = size,
                    lastModifiedMs = dateMod,
                    mimeType = mime,
                    isFromSaf = false,
                    matchedSubtitle = null
                )

                allVideos.add(item)
                videosByFolder.getOrPut(bucketId) { mutableListOf() }.add(item)
                folderMeta.putIfAbsent(bucketId, bucketName to relPath.trimEnd('/'))
            }
        }

        val folders = videosByFolder.map { (bucketId, list) ->
            val (name, path) = folderMeta[bucketId] ?: (bucketId to bucketId)
            FolderEntry(
                id = bucketId,
                name = name,
                path = path,
                videoCount = list.size
            )
        }.sortedByDescending { it.videoCount }

        MediaStoreScanResult(
            folders = folders,
            videosByFolderId = videosByFolder,
            allVideos = allVideos
        )
    }

    /**
     * Parses external subtitle attachment (single bilingual file OR dual EN+ZH files merged).
     */
    suspend fun loadSubtitleCues(attachment: SubtitleAttachment): List<SubtitleCue> =
        withContext(Dispatchers.IO) {
            val primaryCues = readSingleSubtitleUri(attachment.primaryUri, attachment.primaryName)
            val secondaryUri = attachment.secondaryUri
            val secondaryName = attachment.secondaryName
            if (secondaryUri != null && !secondaryName.isNullOrBlank()) {
                val secondaryCues = readSingleSubtitleUri(secondaryUri, secondaryName)
                SubtitleParser.mergeTracks(primaryCues, secondaryCues)
            } else {
                primaryCues
            }
        }

    suspend fun loadSubtitleFromUri(uri: Uri): Pair<String, List<SubtitleCue>> =
        withContext(Dispatchers.IO) {
            val fileName = DocumentFile.fromSingleUri(context, uri)?.name
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "subtitle.srt"
            val cues = readSingleSubtitleUri(uri, fileName)
            fileName to cues
        }

    /**
     * Attempts to write an edited/deleted/split/merged subtitle mutation back to a writable SAF
     * subtitle document (supports lossless `.ass`/`.ssa`, `.vtt`, and `.srt`).
     */
    suspend fun writeSubtitleMutationToUri(
        uri: Uri,
        fileName: String,
        updatedCues: List<SubtitleCue>,
        mutation: SubtitleFileMutation
    ): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val lower = fileName.lowercase()
            val outputContent: String = when {
                lower.endsWith(".ass") || lower.endsWith(".ssa") -> {
                    val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@runCatching false
                    val rawText = SubtitleParser.decodeBytes(rawBytes)
                    when (mutation) {
                        is SubtitleFileMutation.Update -> SubtitleParser.updateAssDialogueLine(
                            rawContent = rawText,
                            targetCue = mutation.originalCue,
                            newPrimary = mutation.updatedCue.primaryText,
                            newSecondary = mutation.updatedCue.secondaryText,
                            newStartMs = mutation.updatedCue.startMs,
                            newEndMs = mutation.updatedCue.endMs
                        )
                        is SubtitleFileMutation.Delete -> SubtitleParser.deleteAssDialogueLine(
                            rawContent = rawText,
                            targetCue = mutation.deletedCue
                        )
                        is SubtitleFileMutation.Split -> SubtitleParser.splitAssDialogueLine(
                            rawContent = rawText,
                            targetCue = mutation.originalCue,
                            firstCue = mutation.firstCue,
                            secondCue = mutation.secondCue
                        )
                        is SubtitleFileMutation.MergeNext -> SubtitleParser.mergeAssDialogueLines(
                            rawContent = rawText,
                            firstCue = mutation.firstCue,
                            secondCue = mutation.secondCue,
                            mergedCue = mutation.mergedCue
                        )
                    } ?: return@runCatching false
                }
                lower.endsWith(".vtt") -> SubtitleParser.toVttString(updatedCues)
                else -> SubtitleParser.toSrtString(updatedCues)
            }

            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(outputContent.toByteArray(Charsets.UTF_8))
                out.flush()
                true
            } ?: false
        }.getOrDefault(false)
    }

    /**
     * Persists a full edited cue list locally per video so edits, timing changes, deletes,
     * splits, and merges always persist across restarts even on read-only storage.
     */
    suspend fun saveLocalEditedCues(videoId: String, cues: List<SubtitleCue>) =
        withContext(Dispatchers.IO) {
            runCatching {
                val dir = java.io.File(context.filesDir, "edited_subtitles").apply { mkdirs() }
                val file = java.io.File(dir, "${videoId.hashCode()}.json")
                file.writeText(encodeEditedCuesJson(cues), Charsets.UTF_8)
            }
        }

    suspend fun loadLocalEditedCues(videoId: String): List<SubtitleCue>? =
        withContext(Dispatchers.IO) {
            runCatching {
                val file = java.io.File(java.io.File(context.filesDir, "edited_subtitles"), "${videoId.hashCode()}.json")
                if (!file.exists()) return@runCatching null
                decodeEditedCuesJson(file.readText(Charsets.UTF_8))
            }.getOrNull()
        }

    private fun readSingleSubtitleUri(uri: Uri, fileName: String): List<SubtitleCue> {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                SubtitleParser.parse(stream, fileName)
            } ?: emptyList()
        }.getOrDefault(emptyList())
    }

    private fun isVideoFile(name: String, mimeType: String): Boolean {
        if (mimeType.startsWith("video/", ignoreCase = true)) return true
        val ext = name.substringAfterLast('.', "").lowercase()
        return ext in videoExtensions
    }

    private data class RawSafDoc(
        val docId: String,
        val uri: Uri,
        val name: String,
        val mime: String,
        val size: Long,
        val lastModified: Long
    )
}

sealed interface SubtitleFileMutation {
    data class Update(val originalCue: SubtitleCue, val updatedCue: SubtitleCue) : SubtitleFileMutation
    data class Delete(val deletedCue: SubtitleCue) : SubtitleFileMutation
    data class Split(
        val originalCue: SubtitleCue,
        val firstCue: SubtitleCue,
        val secondCue: SubtitleCue
    ) : SubtitleFileMutation
    data class MergeNext(
        val firstCue: SubtitleCue,
        val secondCue: SubtitleCue,
        val mergedCue: SubtitleCue
    ) : SubtitleFileMutation
}

internal fun encodeEditedCuesJson(cues: List<SubtitleCue>): String {
    val arr = org.json.JSONArray()
    cues.forEach { cue ->
        arr.put(
            org.json.JSONObject().apply {
                put("s", cue.startMs)
                put("e", cue.endMs)
                put("p", cue.primaryText)
                put("t", cue.secondaryText)
                put("l", cue.sourceLineNumber)
            }
        )
    }
    return arr.toString()
}

internal fun decodeEditedCuesJson(raw: String): List<SubtitleCue> {
    val arr = org.json.JSONArray(raw)
    val result = ArrayList<SubtitleCue>(arr.length())
    for (i in 0 until arr.length()) {
        val obj = arr.optJSONObject(i) ?: continue
        val start = obj.optLong("s", 0L)
        val end = obj.optLong("e", start + 100L)
        result.add(
            SubtitleCue(
                index = result.size,
                startMs = start,
                endMs = end.coerceAtLeast(start + 100L),
                primaryText = obj.optString("p", ""),
                secondaryText = obj.optString("t", ""),
                sourceLineNumber = obj.optInt("l", -1)
            )
        )
    }
    return result
}
