package com.weressobach.app.platform

/**
 * Fires [callback] every time the app returns to the foreground from a
 * backgrounded state. On the web (PWA) this maps to
 * `document.visibilitychange` → `visibilityState == "visible"`.
 *
 * Solves a specific iOS-PWA-standalone failure: when the user adds the
 * site to home screen and backgrounds the app, JavaScript execution is
 * suspended, the realtime WebSocket dies silently, and the in-coroutine
 * 5s reconnect loop doesn't fire until the user does something to nudge
 * the page. Without an explicit foreground hook, the user sees stale
 * data on re-open and has to pull-to-refresh.
 *
 * On native platforms this is currently a no-op — Android Activity
 * lifecycle + iOS UIApplication notifications handle this elsewhere,
 * and the native WebSocket layer reconnects more aggressively.
 *
 * Implementations should be idempotent at the system level: a single
 * call registers one listener; subsequent calls of the same [callback]
 * may stack but the [callback] should also be idempotent (e.g. wrap
 * a single suspend onForeground invocation).
 */
expect fun registerForegroundListener(callback: () -> Unit)
