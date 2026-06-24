package com.weressobach.app.platform

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import java.io.ByteArrayOutputStream

@Composable
actual fun PlatformImagePicker(
    show: Boolean,
    onImageSelected: (ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                val bitmap = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                if (bitmap != null) {
                    val scaled = scaleBitmap(bitmap, 256)
                    val baos = ByteArrayOutputStream()
                    scaled.compress(Bitmap.CompressFormat.JPEG, 75, baos)
                    onImageSelected(baos.toByteArray())
                } else {
                    onDismiss()
                }
            } catch (_: Exception) {
                onDismiss()
            }
        } else {
            onDismiss()
        }
    }

    LaunchedEffect(show) {
        if (show) {
            launcher.launch("image/*")
        }
    }
}

private fun scaleBitmap(bitmap: Bitmap, maxSize: Int): Bitmap {
    val ratio = minOf(maxSize.toFloat() / bitmap.width, maxSize.toFloat() / bitmap.height, 1f)
    if (ratio >= 1f) return bitmap
    val width = (bitmap.width * ratio).toInt()
    val height = (bitmap.height * ratio).toInt()
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
}
