package com.weressobach.app.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.CLLocation
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusDenied
import platform.CoreLocation.kCLAuthorizationStatusRestricted
import platform.CoreLocation.kCLLocationAccuracyHundredMeters
import platform.Foundation.NSError
import platform.darwin.NSObject

// Retained at module level so they survive until the callback fires
private var retainedManager: CLLocationManager? = null
private var retainedDelegate: NSObject? = null

@OptIn(ExperimentalForeignApi::class)
actual fun requestCurrentLocation(onResult: (Pair<Double, Double>?) -> Unit) {
    val manager = CLLocationManager()
    manager.desiredAccuracy = kCLLocationAccuracyHundredMeters

    val delegate = object : NSObject(), CLLocationManagerDelegateProtocol {
        override fun locationManager(manager: CLLocationManager, didUpdateLocations: List<*>) {
            val location = didUpdateLocations.lastOrNull() as? CLLocation
            if (location != null) {
                val coords = location.coordinate.useContents { latitude to longitude }
                onResult(coords)
            } else {
                onResult(null)
            }
            manager.stopUpdatingLocation()
            // Release retained references
            retainedManager = null
            retainedDelegate = null
        }

        override fun locationManager(manager: CLLocationManager, didFailWithError: NSError) {
            onResult(null)
            retainedManager = null
            retainedDelegate = null
        }

        override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
            val status = manager.authorizationStatus
            when (status) {
                kCLAuthorizationStatusAuthorizedWhenInUse,
                kCLAuthorizationStatusAuthorizedAlways -> {
                    manager.startUpdatingLocation()
                }
                kCLAuthorizationStatusDenied,
                kCLAuthorizationStatusRestricted -> {
                    onResult(null)
                    retainedManager = null
                    retainedDelegate = null
                }
            }
        }
    }

    // Retain references so they don't get garbage collected
    retainedManager = manager
    retainedDelegate = delegate

    manager.delegate = delegate

    val status = manager.authorizationStatus
    if (status == kCLAuthorizationStatusAuthorizedWhenInUse ||
        status == kCLAuthorizationStatusAuthorizedAlways
    ) {
        manager.startUpdatingLocation()
    } else {
        manager.requestWhenInUseAuthorization()
    }
}
