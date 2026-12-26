package com.local.studyplayer.ui.common

import java.util.Locale

object FormatUtils {

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return "00:00"
        val totalSeconds = ms / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
            bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
            bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
            else -> "$bytes B"
        }
    }

    fun formatSpeed(speed: Float): String {
        return if (speed % 1f == 0f) {
            String.format(Locale.US, "%.1fx", speed)
        } else {
            String.format(Locale.US, "%.2gx", speed)
        }
    }

    fun formatOffset(offsetMs: Long): String {
        if (offsetMs == 0L) return "0.0s"
        val sec = offsetMs / 1000.0
        val sign = if (sec > 0) "+" else ""
        return String.format(Locale.US, "%s%.1fs", sign, sec)
    }
}
