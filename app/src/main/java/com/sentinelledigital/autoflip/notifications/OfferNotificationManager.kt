package com.sentinelledigital.autoflip.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.sentinelledigital.autoflip.MainActivity
import com.sentinelledigital.autoflip.R
import com.sentinelledigital.autoflip.domain.engine.AlertEvent
import com.sentinelledigital.autoflip.domain.engine.AlertType

object OfferNotificationManager {

    const val CHANNEL_ID = "autoflip_live_offers_high"
    private const val CHANNEL_NAME = "Nouvelles offres Flipus (Pop-up)"
    private const val CHANNEL_DESC = "Alertes temps réel dès qu'une nouvelle voiture ou utilitaire apparaît"

    const val ALERTS_CHANNEL_ID = "autoflip_saved_search_alerts"
    private const val ALERTS_CHANNEL_NAME = "Alertes recherches sauvegardées"
    private const val ALERTS_CHANNEL_DESC = "Nouvelles annonces, baisses de prix, opportunités sous le marché et budget cible"
    private const val ALERTS_GROUP = "autoflip_saved_search_alerts_group"
    private const val ALERTS_SUMMARY_ID = 0x5A1E

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun ensureAlertsChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(ALERTS_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    ALERTS_CHANNEL_ID,
                    ALERTS_CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = ALERTS_CHANNEL_DESC
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    /**
     * Posts Android notifications for saved-search alerts.
     * Each alert uses a stable ID (so the same alert never duplicates), grouped under one
     * summary when several arrive together. Returns the number of alerts posted.
     */
    fun showSavedSearchAlerts(context: Context, events: List<AlertEvent>): Int {
        if (events.isEmpty() || !hasNotificationPermission(context)) return 0
        ensureAlertsChannel(context)
        val manager = NotificationManagerCompat.from(context)
        val visible = events.take(6)
        var posted = 0
        visible.forEach { event ->
            runCatching {
                manager.notify(alertNotificationId(event), buildSavedSearchNotification(context, event))
                posted += 1
            }
        }
        if (events.size > 1) {
            runCatching {
                val style = NotificationCompat.InboxStyle()
                events.take(5).forEach { ev ->
                    style.addLine("${ev.listingTitle.take(40)} — ${ev.types.firstOrNull()?.label.orEmpty()}")
                }
                if (events.size > 5) style.setSummaryText("+${events.size - 5} autre(s)")
                val summaryText = events.take(2).joinToString(" • ") { it.types.firstOrNull()?.label ?: "Alerte" }
                val summary = NotificationCompat.Builder(context, ALERTS_CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notif_flipus)
                    .setContentTitle("${events.size} alertes sur vos recherches sauvegardées")
                    .setContentText(summaryText)
                    .setStyle(style)
                    .setPriority(NotificationCompat.PRIORITY_HIGH)
                    .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
                    .setGroup(ALERTS_GROUP)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .setOnlyAlertOnce(true)
                    .setContentIntent(appPendingIntent(context, ALERTS_SUMMARY_ID))
                    .build()
                manager.notify(ALERTS_SUMMARY_ID, summary)
            }
        }
        return posted
    }

    fun alertNotificationId(event: AlertEvent): Int =
        (event.id.hashCode() and 0x7FFFFFF) + 1000

    /**
     * Posts a backend FCM alert (server rule matched a new listing).
     * Uses a stable id per eventId so redeliveries replace the same notification.
     */
    fun showServerAlert(
        context: Context,
        title: String,
        message: String,
        listingUrl: String = "",
        eventId: String = ""
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureAlertsChannel(context)
        val notificationId = if (eventId.isNotBlank()) {
            (eventId.hashCode() and 0x7FFFFFF) + 2000
        } else {
            (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
        }
        val builder = NotificationCompat.Builder(context, ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_flipus)
            .setContentTitle(title.take(90))
            .setContentText(message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(600)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setGroup(ALERTS_GROUP)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(appPendingIntent(context, notificationId))
        addOpenListingAction(builder, context, listingUrl, notificationId + 1)
        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }

    private fun buildSavedSearchNotification(context: Context, event: AlertEvent): android.app.Notification {
        val id = alertNotificationId(event)
        val typeLabel = event.types.joinToString(" + ") { it.label }
        val title = "$typeLabel — ${event.listingTitle}"
        val details = buildString {
            append(event.message)
            append(" Recherche : ${event.searchName}.")
            if (event.sourcePlatform.isNotBlank()) append(" Source : ${event.sourcePlatform}.")
            append(" Estimation indicative, à vérifier sur l'annonce.")
        }
        val builder = NotificationCompat.Builder(context, ALERTS_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_flipus)
            .setContentTitle(title.take(90))
            .setContentText(event.message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(details.take(600)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setGroup(ALERTS_GROUP)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(appPendingIntent(context, id))
        addOpenListingAction(builder, context, event.listingUrl, id + 1)
        return builder.build()
    }

    private fun addOpenListingAction(
        builder: NotificationCompat.Builder,
        context: Context,
        listingUrl: String,
        requestCode: Int
    ) {
        if (!listingUrl.startsWith("http")) return
        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(listingUrl)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val webPendingIntent = PendingIntent.getActivity(
            context,
            requestCode,
            webIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        builder.addAction(R.drawable.ic_notif_flipus, "Ouvrir l'annonce", webPendingIntent)
    }

    private fun appPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                    enableLights(true)
                    setShowBadge(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun showNewOfferPopup(
        context: Context,
        title: String,
        message: String,
        listingUrl: String = "",
        notificationId: Int = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
    ): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notif_flipus)
            .setContentTitle(title.take(90))
            .setContentText(message.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(message.take(400)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setAutoCancel(true)
            .setContentIntent(contentPendingIntent)

        if (listingUrl.startsWith("http")) {
            val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(listingUrl))
            val webPendingIntent = PendingIntent.getActivity(
                context,
                notificationId + 1,
                webIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                R.drawable.ic_notif_flipus,
                "Ouvrir l'annonce",
                webPendingIntent
            )
        }

        return runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, builder.build())
            true
        }.getOrDefault(false)
    }
}
