package com.weressobach.app.platform

/** Request the device's current location. Calls [onResult] with (lat, lng) or null on failure/denial. */
expect fun requestCurrentLocation(onResult: (Pair<Double, Double>?) -> Unit)
