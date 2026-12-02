package com.example.avitomp4converter.service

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
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.avitomp4converter.MainActivity
import com.example.avitomp4converter.R
import com.example.avitomp4converter.engine.ConversionQueueManager
import com.example.avitomp4converter.i18n.AppStrings
import com.example.avitomp4converter.model.ItemStatus
import com.example.avitomp4converter.model.QueueState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class ConversionForegroundService : Service() {

    companion object {
        const val ACTION_START = "com.example.avitomp4converter.action.START"
        const val ACTION_CANCEL = "com.example.avitomp4converter.action.CANCEL"

        private const val PROGRESS_CHANNEL_ID = "avi_mp4_progress_channel"
        private const val COMPLETE_CHANNEL_ID = "avi_mp4_complete_channel"
        private const val FOREGROUND_NOTIFICATION_ID = 1001
        private const val COMPLETE_NOTIFICATION_ID = 1002
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastNotificationMs: Long = 0L

    override fun onCreate() {
        super.onCreate()
        ConversionQueueManager.initialize(this)
        ensureNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_CANCEL) {
            ConversionQueueManager.cancelQueue()
            stopSelfCleanly()
            return START_NOT_STICKY
        }

        val initialNotification = buildProgressNotification(ConversionQueueManager.state.value)
        startForegroundCompat(initialNotification)
        acquireWakeLock()

        if (observerJob == null) {
            observerJob = serviceScope.launch {
                ConversionQueueManager.state.collectLatest { state ->
                    if (state.isRunning) {
                        val now = System.currentTimeMillis()
                        if (now - lastNotificationMs >= 400L) {
                            lastNotificationMs = now
                            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            nm.notify(FOREGROUND_NOTIFICATION_ID, buildProgressNotification(state))
                        }
                    } else {
                        postCompletionNotificationIfNeeded(state)
                        stopSelfCleanly()
                    }
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= 35) {
            startForeground(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                FOREGROUND_NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(FOREGROUND_NOTIFICATION_ID, notification)
        }
    }

    private fun buildProgressNotification(state: QueueState): Notification {
        val strings = AppStrings.forLanguage(state.language)
        val active = state.activeItem
        val totalCount = state.items.size.coerceAtLeast(1)
        val finishedOrCurrentIdx = (state.completedCount + 1).coerceAtMost(totalCount)
        val percent = ((active?.progress ?: state.overallProgress) * 100f).toInt().coerceIn(0, 100)

        val title = if (active != null) {
            strings.notifConvertingTitle(finishedOrCurrentIdx, totalCount, active.displayName)
        } else {
            strings.notifPreparingTitle
        }

        val detailParts = buildList {
            add("$percent%")
            active?.strategyBadge?.let { add(it) }
            active?.speedText?.let { add(it) }
        }
        val subtitle = detailParts.joinToString(" • ")

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, ConversionForegroundService::class.java).apply {
                action = ACTION_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, PROGRESS_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setProgress(100, percent, active?.status == ItemStatus.ANALYZING)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, strings.notifCancelAction, cancelIntent)
            .build()
    }

    private fun postCompletionNotificationIfNeeded(state: QueueState) {
        val strings = AppStrings.forLanguage(state.language)
        val completed = state.items.count { it.status == ItemStatus.COMPLETED }
        val failed = state.items.count { it.status == ItemStatus.FAILED }
        if (completed == 0 && failed == 0) return

        val openIntent = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (failed == 0) {
            strings.notifCompleteTitle
        } else {
            strings.notifFinishedMixedTitle(completed, failed)
        }
        val body = if (completed > 0) {
            strings.notifSavedBody(completed, state.destination.folderDisplay)
        } else {
            strings.notifInspectBody
        }

        val notification = NotificationCompat.Builder(this, COMPLETE_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(openIntent)
            .build()

        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { nm.notify(COMPLETE_NOTIFICATION_ID, notification) }
    }

    private fun ensureNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val progressChannel = NotificationChannel(
                PROGRESS_CHANNEL_ID,
                getString(R.string.channel_progress_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.channel_progress_desc)
                setShowBadge(false)
            }
            val completeChannel = NotificationChannel(
                COMPLETE_CHANNEL_ID,
                getString(R.string.channel_complete_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = getString(R.string.channel_complete_desc)
            }
            nm.createNotificationChannel(progressChannel)
            nm.createNotificationChannel(completeChannel)
        }
    }

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "AVIToMP4Converter::BatchEncodingWakeLock"
        ).apply {
            setReferenceCounted(false)
            acquire(2 * 60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun stopSelfCleanly() {
        observerJob?.cancel()
        observerJob = null
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
