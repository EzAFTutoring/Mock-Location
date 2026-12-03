package com.gpssimlab.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.gpssimlab.domain.MovementMode
import com.gpssimlab.domain.SimulationSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val snapToRoadsByDefault: Boolean = false,
    val onboardingDismissed: Boolean = false,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val mode = stringPreferencesKey("mode")
        val speed = doublePreferencesKey("speed_kmh")
        val altitude = doublePreferencesKey("altitude_m")
        val accuracy = floatPreferencesKey("accuracy_m")
        val followBearing = booleanPreferencesKey("follow_bearing")
        val fixedBearing = floatPreferencesKey("fixed_bearing")
        val interval = longPreferencesKey("interval_ms")
        val loop = booleanPreferencesKey("loop_route")
        val noise = booleanPreferencesKey("gps_noise")
        val mockNetwork = booleanPreferencesKey("mock_network")
        val useFused = booleanPreferencesKey("use_fused")

        val theme = stringPreferencesKey("theme")
        val dynamicColor = booleanPreferencesKey("dynamic_color")
        val snap = booleanPreferencesKey("snap_default")
        val onboarding = booleanPreferencesKey("onboarding_dismissed")

        val lastSession = stringPreferencesKey("last_session")
    }

    private val prefs: Flow<Preferences> = context.dataStore.data.catch { e ->
        if (e is IOException) emit(emptyPreferences()) else throw e
    }

    val simulationSettings: Flow<SimulationSettings> = prefs.map { p ->
        val d = SimulationSettings()
        val mode = MovementMode.fromName(p[Keys.mode])
        SimulationSettings(
            mode = mode,
            speedKmh = (p[Keys.speed] ?: mode.defaultSpeedKmh).coerceIn(mode.minSpeedKmh, mode.maxSpeedKmh),
            altitudeMeters = p[Keys.altitude] ?: d.altitudeMeters,
            accuracyMeters = p[Keys.accuracy] ?: d.accuracyMeters,
            followRouteBearing = p[Keys.followBearing] ?: d.followRouteBearing,
            fixedBearingDegrees = p[Keys.fixedBearing] ?: d.fixedBearingDegrees,
            updateIntervalMs = p[Keys.interval] ?: d.updateIntervalMs,
            loopRoute = p[Keys.loop] ?: d.loopRoute,
            gpsNoise = p[Keys.noise] ?: d.gpsNoise,
            mockNetworkProvider = p[Keys.mockNetwork] ?: d.mockNetworkProvider,
            useFusedProvider = p[Keys.useFused] ?: d.useFusedProvider,
        )
    }

    val appPreferences: Flow<AppPreferences> = prefs.map { p ->
        AppPreferences(
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.theme] ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
            dynamicColor = p[Keys.dynamicColor] ?: false,
            snapToRoadsByDefault = p[Keys.snap] ?: false,
            onboardingDismissed = p[Keys.onboarding] ?: false,
        )
    }

    suspend fun updateSimulation(transform: (SimulationSettings) -> SimulationSettings) {
        val current = simulationSettings.first()
        val s = transform(current)
        context.dataStore.edit { p ->
            p[Keys.mode] = s.mode.name
            p[Keys.speed] = s.speedKmh
            p[Keys.altitude] = s.altitudeMeters
            p[Keys.accuracy] = s.accuracyMeters
            p[Keys.followBearing] = s.followRouteBearing
            p[Keys.fixedBearing] = s.fixedBearingDegrees
            p[Keys.interval] = s.updateIntervalMs
            p[Keys.loop] = s.loopRoute
            p[Keys.noise] = s.gpsNoise
            p[Keys.mockNetwork] = s.mockNetworkProvider
            p[Keys.useFused] = s.useFusedProvider
        }
    }

    suspend fun updateApp(transform: (AppPreferences) -> AppPreferences) {
        val a = transform(appPreferences.first())
        context.dataStore.edit { p ->
            p[Keys.theme] = a.themeMode.name
            p[Keys.dynamicColor] = a.dynamicColor
            p[Keys.snap] = a.snapToRoadsByDefault
            p[Keys.onboarding] = a.onboardingDismissed
        }
    }

    suspend fun lastSession(): String? = prefs.first()[Keys.lastSession]

    suspend fun setLastSession(json: String?) {
        context.dataStore.edit { p ->
            if (json == null) p.remove(Keys.lastSession) else p[Keys.lastSession] = json
        }
    }
}
