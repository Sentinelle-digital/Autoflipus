package com.sentinelledigital.autoflip.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.sentinelledigital.autoflip.domain.engine.NearMe
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** Starting point of "Près de moi", kept on this phone only. */
object NearMeStore {
    const val PREF_NAME = "autoflip_near_me"
    const val MY_POSITION = "Ma position"
    private const val LOCATION_WAIT_MS = 12_000L

    private val state = MutableStateFlow<NearMe?>(null)
    private var loaded = false

    @Synchronized
    fun observe(context: Context): StateFlow<NearMe?> {
        if (!loaded) {
            loaded = true
            state.value = read(context)
        }
        return state.asStateFlow()
    }

    fun save(context: Context, nearMe: NearMe?) {
        loaded = true
        prefs(context).edit().apply {
            clear()
            if (nearMe != null) {
                putString("label", nearMe.label)
                putString("lat", nearMe.latitude.toString())
                putString("lon", nearMe.longitude.toString())
                putInt("radius", nearMe.radiusKm)
            }
        }.apply()
        state.value = nearMe
    }

    /** The saved values were erased by the sign-out. */
    fun forget() {
        state.value = null
    }

    private fun read(context: Context): NearMe? {
        val prefs = prefs(context)
        return NearMe(
            label = prefs.getString("label", null) ?: return null,
            latitude = prefs.getString("lat", null)?.toDoubleOrNull() ?: return null,
            longitude = prefs.getString("lon", null)?.toDoubleOrNull() ?: return null,
            radiusKm = prefs.getInt("radius", NearMe.DEFAULT_RADIUS_KM)
        )
    }

    fun hasLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    /** Reads the approximate position once, rounded to about a kilometre. Null when Android has none. */
    @SuppressLint("MissingPermission")
    suspend fun locateOnce(context: Context): Pair<Double, Double>? {
        if (!hasLocationPermission(context)) return null
        val manager = context.getSystemService(LocationManager::class.java) ?: return null
        val providers = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
            add(LocationManager.NETWORK_PROVIDER)
        }.filter { runCatching { manager.isProviderEnabled(it) }.getOrDefault(false) }
        val found = providers.firstNotNullOfOrNull { provider ->
            withTimeoutOrNull(LOCATION_WAIT_MS) { current(context, manager, provider) }
                ?: runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
        } ?: return null
        return round(found.latitude) to round(found.longitude)
    }

    @SuppressLint("MissingPermission")
    private suspend fun current(context: Context, manager: LocationManager, provider: String): Location? =
        suspendCancellableCoroutine { waiting ->
            val signal = CancellationSignal()
            waiting.invokeOnCancellation { signal.cancel() }
            runCatching {
                LocationManagerCompat.getCurrentLocation(
                    manager, provider, signal, ContextCompat.getMainExecutor(context)
                ) { if (waiting.isActive) waiting.resume(it) }
            }.onFailure { if (waiting.isActive) waiting.resume(null) }
        }

    private fun round(value: Double) = (value * 100).roundToInt() / 100.0

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
}
