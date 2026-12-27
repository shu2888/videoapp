package com.local.studyplayer.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.local.studyplayer.MainActivity
import com.local.studyplayer.R

interface BackgroundPlaybackBridge {
    fun getCurrentTitle(): String
    fun isCurrentlyPlaying(): Boolean
    fun onNotificationTogglePlayPause()
    fun onNotificationRewind()
    fun onNotificationStop()
}

/**
 * Foreground mediaPlayback service that keeps ExoPlayer audio running cleanly
 * when the user switches apps or locks the screen on Android 8–15+.
 */
class BackgroundPlaybackService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                activeBridge?.onNotificationTogglePlayPause()
                updateForegroundNotification()
                return START_NOT_STICKY
            }
            ACTION_REWIND -> {
                activeBridge?.onNotificationRewind()
                updateForegroundNotification()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                activeBridge?.onNotificationStop()
                stopForegroundCompat()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_UPDATE, ACTION_START, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?: activeBridge?.getCurrentTitle()
                    ?: "本地影听"
                val isPlaying = intent?.getBooleanExtra(EXTRA_IS_PLAYING, activeBridge?.isCurrentlyPlaying() ?: true)
                    ?: (activeBridge?.isCurrentlyPlaying() ?: true)
                startAsForeground(title = title, isPlaying = isPlaying)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopForegroundCompat()
        super.onDestroy()
    }

    private fun updateForegroundNotification() {
        val bridge = activeBridge
        if (bridge == null) {
            stopForegroundCompat()
            stopSelf()
            return
        }
        startAsForeground(
            title = bridge.getCurrentTitle(),
            isPlaying = bridge.isCurrentlyPlaying()
        )
    }

    private fun startAsForeground(title: String, isPlaying: Boolean) {
        val notification = buildNotification(title = title, isPlaying = isPlaying)
        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        } else {
            0
        }
        runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }
    }

    private fun stopForegroundCompat() {
        runCatching {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val rewindPendingIntent = actionPendingIntent(ACTION_REWIND, 1)
        val togglePendingIntent = actionPendingIntent(ACTION_TOGGLE_PLAY_PAUSE, 2)
        val stopPendingIntent = actionPendingIntent(ACTION_STOP, 3)

        val playPauseLabel = if (isPlaying) "暂停" else "播放"
        val playPauseIcon = if (isPlaying) {
            android.R.drawable.ic_media_pause
        } else {
            android.R.drawable.ic_media_play
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title.ifBlank { "本地影听" })
            .setContentText(if (isPlaying) "后台播放中 · 点击返回播放器" else "已暂停 · 点击继续播放")
            .setContentIntent(contentPendingIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .addAction(android.R.drawable.ic_media_rew, "-5秒", rewindPendingIntent)
            .addAction(playPauseIcon, playPauseLabel, togglePendingIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "停止", stopPendingIntent)
            .build()
    }

    private fun actionPendingIntent(action: String, requestCode: Int): PendingIntent {
        val intent = Intent(this, BackgroundPlaybackService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "后台播放控制",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "在锁屏和后台切出时保持音频播放并显示控制按钮"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "local_study_player_playback"
        private const val NOTIFICATION_ID = 1001

        private const val ACTION_START = "com.local.studyplayer.action.START"
        private const val ACTION_UPDATE = "com.local.studyplayer.action.UPDATE"
        private const val ACTION_TOGGLE_PLAY_PAUSE = "com.local.studyplayer.action.TOGGLE"
        private const val ACTION_REWIND = "com.local.studyplayer.action.REWIND"
        private const val ACTION_STOP = "com.local.studyplayer.action.STOP"

        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_IS_PLAYING = "extra_is_playing"

        @Volatile
        var activeBridge: BackgroundPlaybackBridge? = null

        @Volatile
        private var isServiceStarted: Boolean = false

        fun startOrUpdate(context: Context, title: String, isPlaying: Boolean) {
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, BackgroundPlaybackService::class.java).apply {
                action = if (isServiceStarted) ACTION_UPDATE else ACTION_START
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            runCatching {
                ContextCompat.startForegroundService(appCtx, intent)
                isServiceStarted = true
            }
        }

        fun updateIfRunning(context: Context, title: String, isPlaying: Boolean) {
            if (!isServiceStarted) return
            startOrUpdate(context, title, isPlaying)
        }

        fun stop(context: Context) {
            if (!isServiceStarted) return
            val appCtx = context.applicationContext
            runCatching {
                appCtx.stopService(Intent(appCtx, BackgroundPlaybackService::class.java))
            }
            isServiceStarted = false
        }
    }
}
