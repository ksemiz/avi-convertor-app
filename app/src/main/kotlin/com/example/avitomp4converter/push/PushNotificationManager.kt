package com.example.avitomp4converter.push

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.avitomp4converter.MainActivity
import com.example.avitomp4converter.R
import com.example.avitomp4converter.data.AppPreferences
import com.example.avitomp4converter.update.GitHubUpdateManager
import com.google.firebase.FirebaseApp
import com.google.firebase.messaging.FirebaseMessaging

internal data class ResolvedPushMessage(
    val title: String,
    val body: String,
    val isUpdateTrigger: Boolean
)

/**
 * Handles Firebase Cloud Messaging (FCM) topic subscriptions, localized announcement
 * notifications, and instant update triggers pushed from the developer CLI.
 */
object PushNotificationManager {

    const val TOPIC_ALL_USERS = "all_users"
    const val PUSH_CHANNEL_ID = "avi_mp4_announcements_channel"
    const val PUSH_NOTIFICATION_ID = 3001

    internal fun resolvePayload(
        data: Map<String, String>,
        fallbackTitle: String?,
        fallbackBody: String?,
        isTurkish: Boolean
    ): ResolvedPushMessage? {
        val isUpdateTrigger = data["type"].equals("update", ignoreCase = true) ||
            data["action"].equals("check_update", ignoreCase = true)

        val title = if (isTurkish) {
            firstNonBlank(data["titleTr"], data["title"], fallbackTitle, data["titleEn"])
        } else {
            firstNonBlank(data["titleEn"], data["title"], fallbackTitle, data["titleTr"])
        }

        val body = if (isTurkish) {
            firstNonBlank(data["bodyTr"], data["body"], fallbackBody, data["bodyEn"])
        } else {
            firstNonBlank(data["bodyEn"], data["body"], fallbackBody, data["bodyTr"])
        }

        if (title.isBlank() && body.isBlank()) {
            return null
        }

        val finalTitle = title.ifBlank {
            if (isTurkish) "AVI MP4 Dönüştürücü" else "AVI to MP4 Converter"
        }

        return ResolvedPushMessage(
            title = finalTitle,
            body = body,
            isUpdateTrigger = isUpdateTrigger
        )
    }

    fun ensurePushChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channel = NotificationChannel(
                PUSH_CHANNEL_ID,
                context.getString(R.string.channel_announcements_name),
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = context.getString(R.string.channel_announcements_desc)
            }
            nm.createNotificationChannel(channel)
        }
    }

    fun initializeAndSubscribe(context: Context) {
        val appContext = context.applicationContext
        ensurePushChannel(appContext)

        // Safely skip Firebase initialization when google-services.json is not bundled yet.
        val hasFirebase = runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            FirebaseApp.getApps(appContext).isNotEmpty()
        }.getOrDefault(false)

        if (!hasFirebase) return

        runCatching {
            FirebaseMessaging.getInstance().subscribeToTopic(TOPIC_ALL_USERS)
        }
    }

    fun handleRemoteMessage(
        context: Context,
        fallbackTitle: String?,
        fallbackBody: String?,
        data: Map<String, String>
    ) {
        val appContext = context.applicationContext
        ensurePushChannel(appContext)

        val settings = AppPreferences.load(appContext)
        val isTurkish = settings.language.isTurkish()
        val resolved = resolvePayload(data, fallbackTitle, fallbackBody, isTurkish)

        if (resolved != null) {
            val launchIntent = Intent(appContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (resolved.isUpdateTrigger) {
                    action = GitHubUpdateManager.ACTION_INSTALL_READY_UPDATE
                }
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                PUSH_NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val builder = NotificationCompat.Builder(appContext, PUSH_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(resolved.title)
                .setContentText(resolved.body.ifBlank { resolved.title })
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (resolved.body.isNotBlank()) {
                builder.setStyle(NotificationCompat.BigTextStyle().bigText(resolved.body))
            }

            val nm = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            runCatching { nm.notify(PUSH_NOTIFICATION_ID, builder.build()) }
        }

        val shouldCheckUpdate = data["type"].equals("update", ignoreCase = true) ||
            data["action"].equals("check_update", ignoreCase = true)
        if (shouldCheckUpdate) {
            GitHubUpdateManager.checkForUpdates(appContext, manual = false)
        }
    }

    private fun firstNonBlank(vararg candidates: String?): String {
        return candidates.firstOrNull { !it.isNullOrBlank() }?.trim().orEmpty()
    }
}
