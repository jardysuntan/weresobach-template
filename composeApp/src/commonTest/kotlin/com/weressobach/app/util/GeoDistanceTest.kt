package com.weressobach.app.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

// Reference distances cross-checked against the Vincenty/sphere calculators
// on movable-type.co.uk. Haversine is accurate to within ~0.5% for the kind
// of distances we care about (city-to-city), so we use loose ± tolerances.

class GeoDistanceTest {

    @Test
    fun zeroDistanceForSamePoint() {
        val km = haversineKm(36.1716, -115.1391, 36.1716, -115.1391)
        assertTrue(km < 0.001, "expected ~0 km, got $km")
    }

    @Test
    fun vegasToHooverDamIsUnderThreshold() {
        // Las Vegas Strip ↔ Hoover Dam ≈ 40 km. A legitimate side trip — must
        // not trip the 200 km warning.
        val km = haversineKm(36.1716, -115.1391, 36.0161, -114.7377)
        assertTrue(km in 30.0..50.0, "expected ~40 km, got $km")
        assertTrue(km < FAR_THRESHOLD_KM, "Hoover Dam must not be flagged")
    }

    @Test
    fun vegasToBangkokIsFlagged() {
        // Las Vegas ↔ Bangkok ≈ 13,000 km — the Din-Tai-Fung-Bangkok case
        // that motivated this whole feature. Must trip the warning hard.
        val km = haversineKm(36.1716, -115.1391, 13.7563, 100.5018)
        assertTrue(km in 12_000.0..14_000.0, "expected ~13,000 km, got $km")
        assertTrue(km > FAR_THRESHOLD_KM, "Bangkok must be flagged")
    }

    @Test
    fun vegasToLosAngelesIsFlagged() {
        // LA is ≈ 370 km from Vegas. Still flagged at 200 km threshold —
        // confirms the threshold is strict enough to catch cross-region.
        val km = haversineKm(36.1716, -115.1391, 34.0522, -118.2437)
        assertTrue(km in 350.0..400.0, "expected ~370 km, got $km")
        assertTrue(km > FAR_THRESHOLD_KM, "LA must be flagged at 200 km cutoff")
    }

    @Test
    fun antipodalPointsApproachHalfCircumference() {
        // (0,0) ↔ (0,180) on the equator is half the Earth's circumference.
        // Earth circumference ≈ 40,075 km, so this should be ~20,038 km.
        val km = haversineKm(0.0, 0.0, 0.0, 180.0)
        assertTrue(km in 20_000.0..20_100.0, "expected ~20,038 km, got $km")
    }

    @Test
    fun formatKmRoughBuckets() {
        assertEquals("3 km", formatKmRough(3.2))
        assertEquals("40 km", formatKmRough(38.0))
        assertEquals("370 km", formatKmRough(370.4))
        assertEquals("13000 km", formatKmRough(13_000.0))
    }
}

// Mirror of the threshold in ReviewImportScreen.kt. If you change one,
// change both.
private const val FAR_THRESHOLD_KM = 200.0
