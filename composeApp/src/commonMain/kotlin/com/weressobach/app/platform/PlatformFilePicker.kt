package com.weressobach.app.platform

import androidx.compose.runtime.Composable

data class PickedFile(val fileName: String, val bytes: ByteArray) {
    override fun equals(other: Any?): Boolean =
        other is PickedFile && fileName == other.fileName && bytes.contentEquals(other.bytes)
    override fun hashCode(): Int = 31 * fileName.hashCode() + bytes.contentHashCode()
}

@Composable
expect fun PlatformFilePicker(
    show: Boolean,
    mimeTypes: List<String>,
    onFilePicked: (PickedFile) -> Unit,
    onDismiss: () -> Unit,
)
