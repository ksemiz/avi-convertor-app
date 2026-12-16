package com.example.avitomp4converter.push

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * Receives high-priority FCM pushes immediately even when the app has been closed for days.
 */
class AppFirebaseMessagingService : FirebaseMessagingService() {

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        PushNotificationManager.initializeAndSubscribe(applicationContext)
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        PushNotificationManager.handleRemoteMessage(
            context = applicationContext,
            fallbackTitle = message.notification?.title,
            fallbackBody = message.notification?.body,
            data = message.data
        )
    }
}
