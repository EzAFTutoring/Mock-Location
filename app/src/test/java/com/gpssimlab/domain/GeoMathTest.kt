package com.gpssimlab.domain

import com.gpssimlab.data.GeocodingRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoMathTest {

    private val toronto = LatLng(43.6532, -79.3832)
    private val montreal = LatLng(45.5019, -73.5674)

    @Test
    fun distance_torontoToMontreal_isAbout504km() {
        val d = GeoMath.distanceMeters(toronto, montreal)
        assertEquals(504_000.0, d, 3_000.0)
    }

    @Test
    fun distance_samePoint_isZero() {
        assertEquals(0.0, GeoMath.distanceMeters(toronto, toronto), 1e-6)
    }

    @Test
    fun bearing_dueNorthAndEast() {
        assertEquals(0.0, GeoMath.bearingDegrees(LatLng(0.0, 0.0), LatLng(1.0, 0.0)), 1e-6)
        assertEquals(90.0, GeoMath.bearingDegrees(LatLng(0.0, 0.0), LatLng(0.0, 1.0)), 1e-6)
        assertEquals(180.0, GeoMath.bearingDegrees(LatLng(1.0, 0.0), LatLng(0.0, 0.0)), 1e-6)
        assertEquals(270.0, GeoMath.bearingDegrees(LatLng(0.0, 1.0), LatLng(0.0, 0.0)), 1e-6)
    }

    @Test
    fun interpolate_midpointIsHalfway() {
        val mid = GeoMath.interpolate(toronto, montreal, 0.5)
        val total = GeoMath.distanceMeters(toronto, montreal)
        assertEquals(total / 2, GeoMath.distanceMeters(toronto, mid), 50.0)
        assertEquals(total / 2, GeoMath.distanceMeters(mid, montreal), 50.0)
    }

    @Test
    fun offset_thenDistance_roundTrips() {
        val p = GeoMath.offset(toronto, 1_000.0, 45.0)
        assertEquals(1_000.0, GeoMath.distanceMeters(toronto, p), 0.5)
        assertEquals(45.0, GeoMath.bearingDegrees(toronto, p), 0.1)
    }

    @Test
    fun normalizeLongitude_wraps() {
        assertEquals(-170.0, GeoMath.normalizeLongitude(190.0), 1e-9)
        assertEquals(170.0, GeoMath.normalizeLongitude(-190.0), 1e-9)
        assertEquals(0.0, GeoMath.normalizeLongitude(360.0), 1e-9)
    }

    @Test
    fun parseCoordinates_acceptsCommonFormats() {
        assertNotNull(GeocodingRepository.parseCoordinates("43.6532, -79.3832"))
        assertNotNull(GeocodingRepository.parseCoordinates("43.6532 -79.3832"))
        assertNotNull(GeocodingRepository.parseCoordinates("  -33.86;151.21 "))
        assertNull(GeocodingRepository.parseCoordinates("Toronto"))
        assertNull(GeocodingRepository.parseCoordinates("95, 10"))
        assertNull(GeocodingRepository.parseCoordinates("10, 200"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun latLng_rejectsOutOfRange() {
        LatLng(91.0, 0.0)
    }

    @Test
    fun formatters_distance() {
        assertEquals("850 m", Formatters.distance(850.0))
        assertTrue(Formatters.distance(1500.0).endsWith("km"))
    }
}
