package com.gpssimlab.research

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Everything a normal app can learn about a fix, captured for the Research screen. */
data class LocationSample(
    val source: String,
    val provider: String?,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float?,
    val altitude: Double?,
    val speed: Float?,
    val bearing: Float?,
    /** Location.isMock(), API 31+. The authoritative flag. */
    val isMock: Boolean,
    /** Deprecated Location.isFromMockProvider(); same value, kept for comparison with older apps. */
    val isFromMockProviderLegacy: Boolean,
    val timeMillis: Long,
    val ageMillis: Long,
    val extrasKeys: List<String>,
    val receivedAt: Long = System.currentTimeMillis(),
)

/**
 * Subscribes to the same APIs third-party apps use, so you can watch exactly what they receive:
 *  - LocationManager "gps", "network" and "fused" (the platform fused provider, API 31+)
 *  - Google Play services FusedLocationProviderClient
 */
class LocationProbe(context: Context) {

    private val appContext = context.applicationContext
    private val lm = appContext.getSystemService(LocationManager::class.java)

    val platformSources: List<String> = listOf(
        LocationManager.GPS_PROVIDER,
        LocationManager.NETWORK_PROVIDER,
        LocationManager.FUSED_PROVIDER,
    )

    fun providerSummary(): List<Pair<String, Boolean>> =
        runCatching { lm.allProviders.map { it to lm.isProviderEnabled(it) } }.getOrDefault(emptyList())

    @SuppressLint("MissingPermission")
    fun observePlatform(provider: String): Flow<LocationSample> = callbackFlow {
        val listener = LocationListener { loc -> trySend(loc.toSample("LocationManager · $provider")) }
        try {
            if (provider !in lm.allProviders) {
                close(IllegalStateException("Provider \"$provider\" not present on this device"))
                return@callbackFlow
            }
            lm.getLastKnownLocation(provider)?.let { trySend(it.toSample("LocationManager · $provider (last known)")) }
            lm.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
        } catch (e: SecurityException) {
            close(e)
            return@callbackFlow
        }
        awaitClose { lm.removeUpdates(listener) }
    }

    @SuppressLint("MissingPermission")
    fun observePlayServicesFused(): Flow<LocationSample> = callbackFlow {
        val client = LocationServices.getFusedLocationProviderClient(appContext)
        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { trySend(it.toSample("Play services · Fused")) }
            }
        }
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, 1000L)
            .setMinUpdateIntervalMillis(500L)
            .build()
        try {
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { e -> close(e) }
        } catch (e: SecurityException) {
            close(e)
            return@callbackFlow
        }
        awaitClose { client.removeLocationUpdates(callback) }
    }

    private fun Location.toSample(source: String): LocationSample {
        val ageNanos = SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos
        @Suppress("DEPRECATION")
        val legacy = isFromMockProvider
        return LocationSample(
            source = source,
            provider = provider,
            latitude = latitude,
            longitude = longitude,
            accuracy = if (hasAccuracy()) accuracy else null,
            altitude = if (hasAltitude()) altitude else null,
            speed = if (hasSpeed()) speed else null,
            bearing = if (hasBearing()) bearing else null,
            isMock = isMock,
            isFromMockProviderLegacy = legacy,
            timeMillis = time,
            ageMillis = ageNanos / 1_000_000,
            extrasKeys = extras?.keySet()?.sorted() ?: emptyList(),
        )
    }
}
