package com.weressobach.app.platform

import androidx.compose.runtime.Composable

@Composable
expect fun PlatformImagePicker(
    show: Boolean,
    onImageSelected: (ByteArray) -> Unit,
    onDismiss: () -> Unit
)
