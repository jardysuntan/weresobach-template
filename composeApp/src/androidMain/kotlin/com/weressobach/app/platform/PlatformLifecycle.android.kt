package com.weressobach.app.platform

actual fun registerForegroundListener(callback: () -> Unit) {
    // No-op on Android — Activity onResume / ProcessLifecycleOwner already
    // handle backgrounding. The native WebSocket layer also reconnects
    // more aggressively than the wasmJs Ktor implementation, so a manual
    // foreground nudge isn't needed here.
}
