package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

@Composable
actual fun rememberHapticFeedback(): () -> Unit {
    return remember { {} }
}
