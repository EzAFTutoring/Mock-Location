package com.gpssimlab.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RoutePathTest {

    // Roughly a 1.1 km "L": north, then east.
    private val a = LatLng(43.0, -79.0)
    private val b = LatLng(43.005, -79.0)
    private val c = LatLng(43.005, -78.993)

    @Test
    fun totalLength_isSumOfSegments() {
        val path = RoutePath(listOf(a, b, c))
        val expected = GeoMath.distanceMeters(a, b) + GeoMath.distanceMeters(b, c)
        assertEquals(expected, path.totalLength, 1e-6)
    }

    @Test
    fun positionAt_startAndEnd() {
        val path = RoutePath(listOf(a, b, c))
        assertEquals(a, path.positionAt(0.0).position)
        val end = path.positionAt(path.totalLength).position
        assertEquals(0.0, GeoMath.distanceMeters(end, c), 0.01)
    }

    @Test
    fun positionAt_clampsOutOfRange() {
        val path = RoutePath(listOf(a, b, c))
        assertEquals(a, path.positionAt(-100.0).position)
        assertEquals(0.0, GeoMath.distanceMeters(path.positionAt(1e9).position, c), 0.01)
    }

    @Test
    fun positionAt_reportsSegmentBearing() {
        val path = RoutePath(listOf(a, b, c))
        val firstLeg = GeoMath.distanceMeters(a, b)
        assertEquals(0.0, path.positionAt(firstLeg / 2).bearingDegrees, 0.5)
        assertEquals(90.0, path.positionAt(firstLeg + 10).bearingDegrees, 1.0)
        assertEquals(1, path.positionAt(firstLeg + 10).segmentIndex)
    }

    @Test
    fun positionAt_distanceAlongPathMatches() {
        val path = RoutePath(listOf(a, b, c))
        val firstLeg = GeoMath.distanceMeters(a, b)
        val p = path.positionAt(firstLeg + 200.0).position
        assertEquals(200.0, GeoMath.distanceMeters(b, p), 0.5)
    }

    @Test
    fun duplicatePoints_areCollapsed() {
        val path = RoutePath(listOf(a, a, b, b, c))
        assertEquals(3, path.points.size)
    }

    @Test
    fun singlePoint_isStationary() {
        val path = RoutePath(listOf(a))
        assertEquals(0.0, path.totalLength, 0.0)
        assertEquals(a, path.positionAt(50.0).position)
    }
}
