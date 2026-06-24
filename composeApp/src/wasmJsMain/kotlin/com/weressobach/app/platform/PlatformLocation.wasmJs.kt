package com.weressobach.app.platform

import kotlin.js.JsAny
import kotlin.js.JsNumber

@JsFun("""(onSuccess, onError) => {
    if (navigator.geolocation) {
        navigator.geolocation.getCurrentPosition(
            (pos) => { onSuccess(pos.coords.latitude, pos.coords.longitude); },
            (err) => { onError(); }
        );
    } else {
        onError();
    }
}""")
private external fun jsGetCurrentPosition(
    onSuccess: (JsNumber, JsNumber) -> Unit,
    onError: () -> Unit
): JsAny?

actual fun requestCurrentLocation(onResult: (Pair<Double, Double>?) -> Unit) {
    jsGetCurrentPosition(
        onSuccess = { lat, lng ->
            onResult(lat.toDouble() to lng.toDouble())
        },
        onError = {
            onResult(null)
        }
    )
}
