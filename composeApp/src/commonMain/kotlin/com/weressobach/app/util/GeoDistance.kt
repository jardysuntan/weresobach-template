package com.weressobach.app.util

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

private const val EARTH_RADIUS_KM = 6371.0

private fun Double.toRad(): Double = this * (PI / 180.0)

// Haversine. Returns the great-circle distance in km between two lat/lng pairs.
fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
    val dLat = (lat2 - lat1).toRad()
    val dLng = (lng2 - lng1).toRad()
    val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1.toRad()) * cos(lat2.toRad()) *
            sin(dLng / 2) * sin(dLng / 2)
    val c = 2 * atan2(sqrt(a), sqrt(1 - a))
    return EARTH_RADIUS_KM * c
}

// "12 km", "850 km" — coarse rounding for UI labels.
fun formatKmRough(km: Double): String = when {
    km < 10 -> "${km.roundToInt()} km"
    km < 1000 -> "${(km / 5).roundToInt() * 5} km"
    else -> "${(km / 100).roundToInt() * 100} km"
}
