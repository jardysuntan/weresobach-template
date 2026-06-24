package com.weressobach.app.platform

actual fun registerForegroundListener(callback: () -> Unit) {
    // No-op on iOS — UIApplicationWillEnterForegroundNotification could be
    // wired here later, but the native iOS app doesn't currently exhibit
    // the suspended-JS / dead-WebSocket symptom the PWA does.
}
