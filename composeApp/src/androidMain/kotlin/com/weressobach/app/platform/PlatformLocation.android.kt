package com.weressobach.app.platform

import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.content.Context
import android.os.Bundle
import androidx.core.app.ActivityCompat
import com.weressobach.app.data.AndroidContext

actual fun requestCurrentLocation(onResult: (Pair<Double, Double>?) -> Unit) {
    val context = AndroidContext.appContext
    val activity = AndroidContext.activity

    // Check permission
    if (ActivityCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION)
        != PackageManager.PERMISSION_GRANTED
    ) {
        // Request permission
        if (activity != null) {
            ActivityCompat.requestPermissions(
                activity,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                1002
            )
        }
        onResult(null)
        return
    }

    val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    // Try last known location first
    val lastKnown = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        ?: locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)

    if (lastKnown != null) {
        onResult(lastKnown.latitude to lastKnown.longitude)
        return
    }

    // Request a single update
    val provider = if (locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER))
        LocationManager.GPS_PROVIDER else LocationManager.NETWORK_PROVIDER

    try {
        locationManager.requestSingleUpdate(provider, object : LocationListener {
            override fun onLocationChanged(location: Location) {
                onResult(location.latitude to location.longitude)
            }
            override fun onProviderDisabled(provider: String) { onResult(null) }
            override fun onProviderEnabled(provider: String) {}
            @Deprecated("Deprecated in Java")
            override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
        }, null)
    } catch (_: Exception) {
        onResult(null)
    }
}
