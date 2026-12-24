package com.sentinelledigital.autoflip.data.marketplace

import android.content.Context
import com.sentinelledigital.autoflip.data.repository.AutoFlipDataSource
import com.sentinelledigital.autoflip.domain.engine.FollowedEventType
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEngine
import com.sentinelledigital.autoflip.domain.engine.FollowedListingEvent
import com.sentinelledigital.autoflip.domain.engine.FollowedListingState
import com.sentinelledigital.autoflip.domain.engine.ListingDedupEngine
import com.sentinelledigital.autoflip.domain.model.CrmStatus
import com.sentinelledigital.autoflip.domain.model.NoteType
import com.sentinelledigital.autoflip.domain.model.Vehicle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Re-opens the adverts of stock vehicles not bought yet, once a day: price drops and removed
 * adverts are written in the vehicle reminder, logged as a note and returned for notification.
 */
object FollowedListingTracker {
    private const val PREF_NAME = "autoflip_followed_listings"
    private const val KEY_STATES = "states_v1"
    private const val KEY_ENABLED = "enabled"
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = MapSerializer(String.serializer(), FollowedListingState.serializer())

    /** Stages where the advert still matters (before the purchase). */
    private val trackedStatuses = setOf(CrmStatus.TO_CONTACT, CrmStatus.VISIT_PLANNED, CrmStatus.NEGOTIATING)

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun loadStates(context: Context): Map<String, FollowedListingState> {
        val raw = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).getString(KEY_STATES, null) ?: return emptyMap()
        return runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyMap())
    }

    private fun saveStates(context: Context, states: Map<String, FollowedListingState>) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE).edit()
            .putString(KEY_STATES, json.encodeToString(serializer, states)).apply()
    }

    /** The next [run] checks these adverts again, even if they were checked today. */
    fun markDue(context: Context, urls: Set<String>) {
        if (urls.isEmpty()) return
        val keys = urls.map(ListingDedupEngine::canonicalUrl).toSet()
        saveStates(context, loadStates(context).mapValues { (key, state) ->
            if (key in keys) state.copy(lastCheckedAtMs = 0L) else state
        })
    }

    fun trackable(vehicles: List<Vehicle>): List<Vehicle> = vehicles.filter {
        it.listingUrl.startsWith("http") && it.statusEnum in trackedStatuses
    }

    /**
     * Checks the due adverts of [vehicles]. With [force], every tracked advert is checked now
     * (manual button). Returns the events found.
     */
    suspend fun run(
        context: Context,
        dataSource: AutoFlipDataSource,
        vehicles: List<Vehicle>,
        nowMs: Long = System.currentTimeMillis(),
        force: Boolean = false
    ): List<FollowedListingEvent> {
        val states = loadStates(context).toMutableMap()
        val candidates = trackable(vehicles)
        val activeKeys = candidates.map { ListingDedupEngine.canonicalUrl(it.listingUrl) }.toSet()
        // Forget adverts no longer followed (bought, sold, deleted vehicles).
        states.keys.retainAll(activeKeys)
        val due = candidates.filter { force || FollowedListingEngine.isDue(states[ListingDedupEngine.canonicalUrl(it.listingUrl)], nowMs) }
            .sortedBy { states[ListingDedupEngine.canonicalUrl(it.listingUrl)]?.lastCheckedAtMs ?: 0L }
            .take(FollowedListingEngine.MAX_CHECKS_PER_RUN)
        val events = mutableListOf<FollowedListingEvent>()
        val dateLabel = SimpleDateFormat("dd/MM", Locale.FRANCE).format(Date(nowMs))
        for (vehicle in due) {
            val key = ListingDedupEngine.canonicalUrl(vehicle.listingUrl)
            val (code, html) = withContext(Dispatchers.IO) { LiveMarketplaceFetcher.fetchPageForCheck(vehicle.listingUrl) }
            val check = FollowedListingEngine.analyze(code, html)
            val (state, event) = FollowedListingEngine.evaluate(
                vehicleId = vehicle.id, title = vehicle.displayTitle, url = vehicle.listingUrl,
                currentAskingPrice = vehicle.askingPrice, previous = states[key], check = check, nowMs = nowMs
            )
            states[key] = state.copy(url = key)
            if (event != null) {
                events += event
                record(dataSource, vehicle, event, dateLabel)
            }
        }
        saveStates(context, states)
        return events
    }

    private suspend fun record(dataSource: AutoFlipDataSource, vehicle: Vehicle, event: FollowedListingEvent, dateLabel: String) {
        val message = event.message(dateLabel)
        try {
            val updates = buildMap<String, Any> {
                put("reminderText", message.take(160))
                // The stock keeps the advert's current price; the old one stays in the note.
                if (event.type == FollowedEventType.PRICE_DROP || event.type == FollowedEventType.PRICE_UP ||
                    (event.type == FollowedEventType.BACK_ONLINE && event.newPrice > 0)
                ) put("askingPrice", event.newPrice)
            }
            dataSource.updateVehicleFields(vehicle.id, updates)
            dataSource.addNote(vehicle.id, NoteType.NOTE, "Suivi de l'annonce : $message")
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (_: Throwable) {
            // The event is still notified; the stock update is retried on the next change.
        }
    }
}
