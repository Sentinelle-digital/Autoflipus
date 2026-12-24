package com.sentinelledigital.autoflip.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.sentinelledigital.autoflip.data.alerts.FollowedAdvertSync
import com.sentinelledigital.autoflip.data.marketplace.FollowedListingTracker
import com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource
import com.sentinelledigital.autoflip.data.repository.AutoFlipRepository
import com.sentinelledigital.autoflip.data.repository.LocalAutoFlipDataSource
import com.sentinelledigital.autoflip.domain.engine.FollowedEventType
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEvent
import com.sentinelledigital.autoflip.notifications.OfferNotificationManager
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Schedules the daily re-check of the adverts followed in the stock. */
object FollowedListingsScheduler {
    private const val UNIQUE_WORK_NAME = "autoflip_followed_listings_check"

    fun sync(context: Context) {
        val workManager = WorkManager.getInstance(context.applicationContext)
        if (!FollowedListingTracker.isEnabled(context)) {
            workManager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<FollowedListingsWorker>(12, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        // KEEP: re-scheduling at every app start must not push the next run further away.
        workManager.enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
    }
}

class FollowedListingsWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        if (!FollowedListingTracker.isEnabled(applicationContext)) return Result.success()
        val (dataSource, userId) = resolveDataSource(applicationContext)
        val vehicles = runCatching { dataSource.observeVehicles(userId).first() }.getOrElse { return Result.retry() }
        // First what the server saw, so that the prices it found are in the stock too.
        runCatching { FollowedAdvertSync.refresh(applicationContext, vehicles) }
            .onSuccess { FollowedListingTracker.markDue(applicationContext, it) }
        val events = runCatching { FollowedListingTracker.run(applicationContext, dataSource, vehicles) }.getOrElse { return Result.retry() }
        notify(applicationContext, events)
        return Result.success()
    }

    companion object {
        /** Signed-in cloud stock when available, otherwise the local stock file. */
        fun resolveDataSource(context: Context): Pair<AutoFlipDataSource, String> {
            val user = runCatching { Firebase.auth.currentUser }.getOrNull()
            if (user != null) {
                val cloud = runCatching { AutoFlipRepository(context) as AutoFlipDataSource }.getOrNull()
                if (cloud != null) return cloud to user.uid
            }
            return LocalAutoFlipDataSource(context) to "local_open_user"
        }

        fun notify(context: Context, events: List<FollowedListingEvent>) {
            if (events.isEmpty()) return
            // Price drops and removals matter; a price going up is only logged in the stock.
            val important = FollowedAdvertSync.notToldByServer(context, events).filter { it.type != FollowedEventType.PRICE_UP }
            val top = important.firstOrNull() ?: return
            val dateLabel = SimpleDateFormat("dd/MM", Locale.FRANCE).format(Date())
            val title = when {
                important.size > 1 -> "${important.size} annonces suivies ont changé"
                top.type == FollowedEventType.PRICE_DROP -> "Baisse de prix sur une annonce suivie"
                top.type == FollowedEventType.REMOVED -> "Annonce suivie retirée"
                else -> "Annonce suivie de nouveau en ligne"
            }
            OfferNotificationManager.showNewOfferPopup(
                context = context,
                title = title,
                message = "${top.title} : ${top.message(dateLabel)}",
                listingUrl = top.url
            )
        }
    }
}
