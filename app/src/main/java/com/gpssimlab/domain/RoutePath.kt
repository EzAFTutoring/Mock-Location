package com.gpssimlab.domain

/**
 * A polyline that can be sampled by distance travelled along it.
 * Cumulative segment lengths are precomputed so each lookup is O(log n).
 */
class RoutePath(input: List<LatLng>) {

    val points: List<LatLng> = input.fold(mutableListOf()) { acc, p ->
        if (acc.isEmpty() || acc.last() != p) acc.add(p)
        acc
    }

    private val cumulative = DoubleArray(points.size)

    val totalLength: Double

    init {
        require(points.isNotEmpty()) { "A route needs at least one point" }
        for (i in 1 until points.size) {
            cumulative[i] = cumulative[i - 1] + GeoMath.distanceMeters(points[i - 1], points[i])
        }
        totalLength = cumulative.last()
    }

    data class Position(val position: LatLng, val bearingDegrees: Double, val segmentIndex: Int)

    fun positionAt(distanceMeters: Double): Position {
        if (points.size == 1 || totalLength == 0.0) return Position(points.first(), 0.0, 0)
        val d = distanceMeters.coerceIn(0.0, totalLength)
        var idx = java.util.Arrays.binarySearch(cumulative, d)
        if (idx < 0) idx = -idx - 2
        idx = idx.coerceIn(0, points.size - 2)
        val segStart = cumulative[idx]
        val segLen = cumulative[idx + 1] - segStart
        val fraction = if (segLen > 0) (d - segStart) / segLen else 0.0
        val a = points[idx]
        val b = points[idx + 1]
        return Position(GeoMath.interpolate(a, b, fraction), GeoMath.bearingDegrees(a, b), idx)
    }
}
