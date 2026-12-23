package com.sentinelledigital.autoflip.data.catalog

import android.content.Context
import android.util.Log
import com.sentinelledigital.autoflip.domain.catalog.VehicleCatalog

/** Reads assets/vehicle_catalog.json once per process (activity or background worker). */
object VehicleCatalogLoader {
    private const val ASSET = "vehicle_catalog.json"
    private val lock = Any()

    fun ensureLoaded(context: Context) {
        if (VehicleCatalog.isLoaded) return
        synchronized(lock) {
            if (VehicleCatalog.isLoaded) return
            runCatching {
                context.applicationContext.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.mapCatching(VehicleCatalog::load)
                .onFailure { Log.w("VehicleCatalog", "catalogue not loaded: ${it.message}") }
        }
    }

    /** Loads off the main thread; the picker shows a short wait if opened before it ends. */
    fun preload(context: Context) {
        val app = context.applicationContext
        Thread({ ensureLoaded(app) }, "vehicle-catalog").start()
    }
}
