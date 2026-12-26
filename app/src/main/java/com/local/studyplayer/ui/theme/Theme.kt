package com.local.studyplayer.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object AppColors {
    val Background = Color(0xFF0E0E10)
    val PlayerCanvas = Color(0xFF101012)
    val PureBlack = Color(0xFF000000)
    val Surface = Color(0xFF18181C)
    val SurfaceElevated = Color(0xFF222228)
    val Divider = Color(0xFF25252B)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextTitleMuted = Color(0xFFB8B8C0)
    val TextSecondary = Color(0xFF9A9AA3)
    val TextTertiary = Color(0xFF6E6E78)
    val Accent = Color(0xFF6EA8FE)
    val SubtitleTag = Color(0xFF4ADE80)
    val FavoriteRed = Color(0xFFFF5A6E)
    val RecordingRed = Color(0xFFEF4444)
}

private val DarkColorScheme = darkColorScheme(
    primary = AppColors.TextPrimary,
    onPrimary = AppColors.Background,
    secondary = AppColors.Accent,
    onSecondary = AppColors.Background,
    background = AppColors.Background,
    onBackground = AppColors.TextPrimary,
    surface = AppColors.Surface,
    onSurface = AppColors.TextPrimary,
    surfaceVariant = AppColors.SurfaceElevated,
    onSurfaceVariant = AppColors.TextSecondary,
    outline = AppColors.Divider
)

@Composable
fun LocalStudyPlayerTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColorScheme,
        content = content
    )
}
