package com.sentinelledigital.autoflip.notifications

import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.sentinelledigital.autoflip.data.alerts.ServerAlertSync

/**
 * Receives AutoFlip backend alerts (FCM HTTP v1) and posts them on the saved-search
 * notification channel. Background notification messages are also displayed by the FCM SDK
 * through the default channel declared in AndroidManifest.xml.
 */
class AutoFlipMessagingService : FirebaseMessagingService() {

    override fun onMessageReceived(message: RemoteMessage) {
        val data = message.data
        val notification = message.notification
        val title = notification?.title?.takeIf { it.isNotBlank() }
            ?: data["title"]?.takeIf { it.isNotBlank() }
            ?: "Nouvelle annonce AutoFlip"
        val body = notification?.body?.takeIf { it.isNotBlank() }
            ?: data["body"]?.takeIf { it.isNotBlank() }
            ?: data["message"].orEmpty()
        val listingUrl = data["url"] ?: data["listingUrl"].orEmpty()
        val eventId = data["eventId"] ?: data["alertId"].orEmpty()

        OfferNotificationManager.showServerAlert(
            context = applicationContext,
            title = title,
            message = body,
            listingUrl = listingUrl,
            eventId = eventId
        )
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onNewToken(token: String) {
        super.onNewToken(token)
        ServerAlertSync.onTokenRefreshed(applicationContext, token)
    }
}
