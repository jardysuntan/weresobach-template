package com.weressobach.app

import androidx.compose.ui.window.ComposeUIViewController
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.setUnhandledExceptionHook
import platform.Foundation.NSLog

/**
 * Logs the exception class + message + Kotlin stack to NSLog so the
 * sim log captures it. Without this, Kotlin/Native writes to stderr,
 * which Apple's os_log filters out — and we end up with EXC_CRASH +
 * SIGABRT in the crash report but no message.
 *
 * `NSLog` prefixes with timestamp + process; show up in
 * `xcrun simctl spawn <udid> log show --predicate 'processImagePath
 * CONTAINS "iosApp"' --debug`.
 */
@OptIn(ExperimentalNativeApi::class)
private fun installCrashLogger() {
    setUnhandledExceptionHook { ex ->
        val msg = buildString {
            append("[WSB-UNCAUGHT] ")
            append(ex::class.simpleName ?: "Throwable")
            append(": ")
            append(ex.message ?: "<no message>")
            append("\n")
            append(ex.stackTraceToString())
        }
        NSLog(msg)
        // Re-throw so the default abort still fires (preserves the
        // crash report we already see in DiagnosticReports).
        throw ex
    }
}

fun MainViewController() = ComposeUIViewController {
    installCrashLogger()
    App()
}
