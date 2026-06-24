package com.weressobach.app.platform

import kotlinx.browser.document
import org.w3c.dom.events.Event

// document.visibilityState isn't exposed on the Kotlin/Wasm Document binding
// yet — drop to a tiny JS helper. Returns true exactly when the page is in
// the foreground.
private fun documentIsVisible(): Boolean =
    js("document.visibilityState === 'visible'")

actual fun registerForegroundListener(callback: () -> Unit) {
    // visibilitychange fires on both background and foreground transitions.
    // We only want the foreground one, so check the property on each fire.
    document.addEventListener("visibilitychange", { _: Event ->
        if (documentIsVisible()) {
            callback()
        }
    })
}
