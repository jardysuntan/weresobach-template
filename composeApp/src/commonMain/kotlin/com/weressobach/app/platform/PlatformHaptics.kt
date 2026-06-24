package com.weressobach.app.platform

import androidx.compose.runtime.Composable

@Composable
expect fun rememberHapticFeedback(): () -> Unit
