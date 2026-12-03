package com.gpssimlab.domain

enum class MovementMode(
    val label: String,
    val defaultSpeedKmh: Double,
    val minSpeedKmh: Double,
    val maxSpeedKmh: Double,
) {
    WALKING("Walk", 5.0, 1.0, 12.0),
    CYCLING("Cycle", 18.0, 5.0, 50.0),
    DRIVING("Drive", 50.0, 10.0, 200.0);

    companion object {
        fun fromName(name: String?): MovementMode = entries.firstOrNull { it.name == name } ?: WALKING
    }
}

/** User-tunable parameters for the simulated fix. Read live by the service on every tick. */
data class SimulationSettings(
    val mode: MovementMode = MovementMode.WALKING,
    val speedKmh: Double = MovementMode.WALKING.defaultSpeedKmh,
    val altitudeMeters: Double = 80.0,
    val accuracyMeters: Float = 5f,
    val followRouteBearing: Boolean = true,
    val fixedBearingDegrees: Float = 0f,
    val updateIntervalMs: Long = 1000L,
    val loopRoute: Boolean = false,
    val gpsNoise: Boolean = false,
    val mockNetworkProvider: Boolean = true,
    val useFusedProvider: Boolean = true,
) {
    val speedMps: Double get() = speedKmh / 3.6
}

/** What is being simulated. */
sealed interface SimulationTarget {
    val label: String

    data class Point(val position: LatLng, override val label: String) : SimulationTarget
    data class Route(val path: List<LatLng>, override val label: String) : SimulationTarget
}

enum class SimulationStatus { IDLE, STARTING, RUNNING, PAUSED, ARRIVED }

data class SimulationState(
    val status: SimulationStatus = SimulationStatus.IDLE,
    val target: SimulationTarget? = null,
    val current: LatLng? = null,
    val bearingDegrees: Float = 0f,
    val speedMps: Double = 0.0,
    val distanceTravelledMeters: Double = 0.0,
    val totalDistanceMeters: Double = 0.0,
    val lastError: String? = null,
    val warning: String? = null,
    val startedAtMillis: Long = 0L,
) {
    val isActive: Boolean get() = status != SimulationStatus.IDLE
    val progress: Float
        get() = if (totalDistanceMeters > 0) (distanceTravelledMeters / totalDistanceMeters).toFloat().coerceIn(0f, 1f) else 0f
}

data class SavedLocation(
    val id: Long,
    val name: String,
    val position: LatLng,
    val note: String?,
    val createdAt: Long,
)

data class SavedRoute(
    val id: Long,
    val name: String,
    val waypoints: List<LatLng>,
    val path: List<LatLng>,
    val mode: MovementMode,
    val distanceMeters: Double,
    val createdAt: Long,
) {
    val snappedToRoads: Boolean get() = path.size != waypoints.size || path != waypoints
}

data class SearchResult(
    val title: String,
    val subtitle: String?,
    val position: LatLng,
    val isCoordinate: Boolean = false,
)
