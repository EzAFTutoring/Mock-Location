package com.gpssimlab.sim

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.location.provider.ProviderProperties
import android.os.SystemClock
import android.util.Log
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.gpssimlab.domain.LatLng
import com.gpssimlab.domain.SimulationSettings
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Feeds simulated fixes into Android through the two supported, documented channels:
 *
 *  1. LocationManager test providers (addTestProvider / setTestProviderLocation) for "gps" and,
 *     optionally, "network". Apps using LocationManager directly receive these.
 *  2. Google Play services' FusedLocationProviderClient.setMockMode / setMockLocation, so apps that use
 *     the fused provider (most modern apps) receive the same position.
 *
 * Both channels require this app to be the selected mock location app. Android marks every location
 * delivered this way as mock (Location.isMock() == true on API 31+). Nothing here tries to change that.
 */
class MockLocationEngine(private val context: Context) {

    private val locationManager = context.getSystemService(LocationManager::class.java)
    private val fused: FusedLocationProviderClient = LocationServices.getFusedLocationProviderClient(context)

    private val activeProviders = mutableListOf<String>()
    private var fusedMockEnabled = false

    /** Non-fatal problems (e.g. Play services missing) to surface in the UI. */
    var warning: String? = null
        private set

    /**
     * Registers the test providers. Throws [SecurityException] if this app is not the selected
     * mock location app, which is the most common setup problem.
     */
    @SuppressLint("MissingPermission")
    suspend fun start(settings: SimulationSettings) {
        stopProvidersQuietly()
        warning = null

        val providers = buildList {
            add(LocationManager.GPS_PROVIDER)
            if (settings.mockNetworkProvider) add(LocationManager.NETWORK_PROVIDER)
        }

        for (name in providers) {
            // Removing first clears any stale provider left behind by a crash.
            runCatching { locationManager.removeTestProvider(name) }
            locationManager.addTestProvider(name, propertiesFor(name))
            locationManager.setTestProviderEnabled(name, true)
            activeProviders += name
        }

        if (settings.useFusedProvider) {
            try {
                withTimeoutOrNull(5_000) { fused.setMockMode(true).await() }
                fusedMockEnabled = true
            } catch (e: SecurityException) {
                throw e
            } catch (e: Exception) {
                warning = "Fused provider mock mode unavailable (${e.javaClass.simpleName}). " +
                    "LocationManager providers are still simulated."
                Log.w(TAG, "setMockMode failed", e)
            }
        }
    }

    /** Pushes one fix to every active channel. Call on each tick, including while paused, to hold the position. */
    @SuppressLint("MissingPermission")
    fun push(position: LatLng, settings: SimulationSettings, bearing: Float, speedMps: Float) {
        for (name in activeProviders) {
            locationManager.setTestProviderLocation(name, buildLocation(name, position, settings, bearing, speedMps))
        }
        if (fusedMockEnabled) {
            fused.setMockLocation(buildLocation("fused", position, settings, bearing, speedMps))
                .addOnFailureListener { e -> Log.w(TAG, "setMockLocation failed", e) }
        }
    }

    /** Removes providers so the device returns to real positioning. Safe to call more than once. */
    @SuppressLint("MissingPermission")
    fun stop() {
        stopProvidersQuietly()
        if (fusedMockEnabled) {
            fused.setMockMode(false).addOnFailureListener { e -> Log.w(TAG, "setMockMode(false) failed", e) }
            fusedMockEnabled = false
        }
    }

    private fun stopProvidersQuietly() {
        for (name in activeProviders) {
            runCatching { locationManager.setTestProviderEnabled(name, false) }
            runCatching { locationManager.removeTestProvider(name) }
        }
        activeProviders.clear()
    }

    private fun propertiesFor(provider: String): ProviderProperties {
        val gps = provider == LocationManager.GPS_PROVIDER
        return ProviderProperties.Builder()
            .setHasNetworkRequirement(!gps)
            .setHasSatelliteRequirement(gps)
            .setHasCellRequirement(false)
            .setHasMonetaryCost(false)
            .setHasAltitudeSupport(true)
            .setHasSpeedSupport(true)
            .setHasBearingSupport(true)
            .setPowerUsage(if (gps) ProviderProperties.POWER_USAGE_HIGH else ProviderProperties.POWER_USAGE_LOW)
            .setAccuracy(if (gps) ProviderProperties.ACCURACY_FINE else ProviderProperties.ACCURACY_COARSE)
            .build()
    }

    private fun buildLocation(
        provider: String,
        p: LatLng,
        s: SimulationSettings,
        bearing: Float,
        speedMps: Float,
    ): Location = Location(provider).apply {
        latitude = p.latitude
        longitude = p.longitude
        altitude = s.altitudeMeters
        // Network fixes are naturally coarser; reflect that so consumers behave realistically.
        accuracy = if (provider == LocationManager.NETWORK_PROVIDER) maxOf(s.accuracyMeters * 4f, 20f) else s.accuracyMeters
        verticalAccuracyMeters = s.accuracyMeters * 1.5f
        this.bearing = ((bearing % 360f) + 360f) % 360f
        bearingAccuracyDegrees = 5f
        speed = speedMps
        speedAccuracyMetersPerSecond = 0.5f
        time = System.currentTimeMillis()
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        elapsedRealtimeUncertaintyNanos = 1_000_000.0
    }

    private companion object {
        const val TAG = "MockLocationEngine"
    }
}
