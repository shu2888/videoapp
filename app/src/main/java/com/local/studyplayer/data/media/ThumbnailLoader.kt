package com.local.studyplayer.data.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class VideoThumbnailInfo(
    val bitmap: Bitmap?,
    val durationMs: Long = 0L
)

class ThumbnailLoader(private val context: Context) {

    private val memoryCache = object : LruCache<String, VideoThumbnailInfo>(60) {}

    fun getCached(uri: Uri): VideoThumbnailInfo? = memoryCache.get(uri.toString())

    suspend fun load(uri: Uri, isMediaStore: Boolean): VideoThumbnailInfo =
        withContext(Dispatchers.IO) {
            val key = uri.toString()
            memoryCache.get(key)?.let { return@withContext it }

            var bitmap: Bitmap? = null
            var durationMs = 0L

            if (isMediaStore && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                bitmap = runCatching {
                    context.contentResolver.loadThumbnail(uri, Size(320, 180), null)
                }.getOrNull()
            }

            if (bitmap == null || !isMediaStore) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    durationMs = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull() ?: 0L
                    if (bitmap == null) {
                        val frameTimeUs = if (durationMs > 2000L) 1_000_000L else 0L
                        bitmap = retriever.getFrameAtTime(
                            frameTimeUs,
                            MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                        )?.let { scaleDown(it, 320, 180) }
                    }
                } catch (_: Exception) {
                    // Ignore unreadable/corrupt video headers gracefully
                } finally {
                    runCatching { retriever.release() }
                }
            }

            val info = VideoThumbnailInfo(bitmap = bitmap, durationMs = durationMs)
            memoryCache.put(key, info)
            info
        }

    private fun scaleDown(source: Bitmap, maxWidth: Int, maxHeight: Int): Bitmap {
        val ratio = minOf(
            maxWidth.toFloat() / source.width.coerceAtLeast(1),
            maxHeight.toFloat() / source.height.coerceAtLeast(1)
        )
        if (ratio >= 1f) return source
        val targetW = (source.width * ratio).toInt().coerceAtLeast(1)
        val targetH = (source.height * ratio).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(source, targetW, targetH, true)
        if (scaled != source) source.recycle()
        return scaled
    }
}
