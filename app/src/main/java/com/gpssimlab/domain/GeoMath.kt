package com.gpssimlab.domain

import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Plain latitude/longitude pair (WGS84 degrees). Kept free of Android/osmdroid types so it is unit-testable. */
data class LatLng(val latitude: Double, val longitude: Double) {
    init {
        require(latitude in -90.0..90.0) { "Latitude must be between -90 and 90" }
        require(longitude in -180.0..180.0) { "Longitude must be between -180 and 180" }
    }

    fun format(decimals: Int = 6): String =
        "%.${decimals}f, %.${decimals}f".format(java.util.Locale.US, latitude, longitude)
}

/** Spherical-earth helpers. Accurate to well under 0.5% for the distances a simulator deals with. */
object GeoMath {
    const val EARTH_RADIUS_M = 6_371_008.8

    fun distanceMeters(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val h = sin(dLat / 2).let { it * it } + cos(lat1) * cos(lat2) * sin(dLon / 2).let { it * it }
        return 2 * EARTH_RADIUS_M * asin(sqrt(h.coerceIn(0.0, 1.0)))
    }

    /** Initial bearing from [a] to [b], 0..360 degrees clockwise from true north. */
    fun bearingDegrees(a: LatLng, b: LatLng): Double {
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /** Great-circle interpolation between two points; [fraction] in 0..1. */
    fun interpolate(a: LatLng, b: LatLng, fraction: Double): LatLng {
        val f = fraction.coerceIn(0.0, 1.0)
        if (f == 0.0) return a
        if (f == 1.0) return b
        val d = distanceMeters(a, b) / EARTH_RADIUS_M
        if (d < 1e-12) return a
        val lat1 = Math.toRadians(a.latitude)
        val lon1 = Math.toRadians(a.longitude)
        val lat2 = Math.toRadians(b.latitude)
        val lon2 = Math.toRadians(b.longitude)
        val sinD = sin(d)
        val wa = sin((1 - f) * d) / sinD
        val wb = sin(f * d) / sinD
        val x = wa * cos(lat1) * cos(lon1) + wb * cos(lat2) * cos(lon2)
        val y = wa * cos(lat1) * sin(lon1) + wb * cos(lat2) * sin(lon2)
        val z = wa * sin(lat1) + wb * sin(lat2)
        val lat = Math.toDegrees(atan2(z, sqrt(x * x + y * y)))
        val lon = Math.toDegrees(atan2(y, x))
        return LatLng(lat.coerceIn(-90.0, 90.0), normalizeLongitude(lon))
    }

    /** Point reached by travelling [distanceMeters] from [origin] on [bearingDegrees]. */
    fun offset(origin: LatLng, distanceMeters: Double, bearingDegrees: Double): LatLng {
        val d = distanceMeters / EARTH_RADIUS_M
        val brng = Math.toRadians(bearingDegrees)
        val lat1 = Math.toRadians(origin.latitude)
        val lon1 = Math.toRadians(origin.longitude)
        val lat2 = asin(sin(lat1) * cos(d) + cos(lat1) * sin(d) * cos(brng))
        val lon2 = lon1 + atan2(sin(brng) * sin(d) * cos(lat1), cos(d) - sin(lat1) * sin(lat2))
        return LatLng(Math.toDegrees(lat2).coerceIn(-90.0, 90.0), normalizeLongitude(Math.toDegrees(lon2)))
    }

    fun pathLength(points: List<LatLng>): Double =
        points.zipWithNext().sumOf { (a, b) -> distanceMeters(a, b) }

    fun normalizeLongitude(lon: Double): Double {
        var l = (lon + 180.0) % 360.0
        if (l < 0) l += 360.0
        return l - 180.0
    }
}
