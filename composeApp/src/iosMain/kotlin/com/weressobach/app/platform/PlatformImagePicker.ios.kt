package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.NSData
import platform.PhotosUI.PHPickerConfiguration
import platform.PhotosUI.PHPickerFilter
import platform.PhotosUI.PHPickerResult
import platform.PhotosUI.PHPickerViewController
import platform.PhotosUI.PHPickerViewControllerDelegateProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UIGraphicsBeginImageContextWithOptions
import platform.UIKit.UIGraphicsEndImageContext
import platform.UIKit.UIGraphicsGetImageFromCurrentImageContext
import platform.UIKit.UIImage
import platform.UIKit.UIImageJPEGRepresentation
import platform.darwin.NSObject
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformImagePicker(
    show: Boolean,
    onImageSelected: (ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    val delegate = remember {
        object : NSObject(), PHPickerViewControllerDelegateProtocol {
            override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
                picker.dismissViewControllerAnimated(true, null)
                val result = didFinishPicking.firstOrNull() as? PHPickerResult
                if (result != null) {
                    result.itemProvider.loadDataRepresentationForTypeIdentifier(
                        "public.image"
                    ) { nsData, _ ->
                        if (nsData != null) {
                            val image = UIImage(data = nsData)
                            if (image != null) {
                                val resized = resizeImage(image, 256.0)
                                val jpegData = UIImageJPEGRepresentation(resized, 0.75)
                                if (jpegData != null) {
                                    val bytes = nsDataToByteArray(jpegData)
                                    onImageSelected(bytes)
                                    return@loadDataRepresentationForTypeIdentifier
                                }
                            }
                        }
                        onDismiss()
                    }
                } else {
                    onDismiss()
                }
            }
        }
    }

    LaunchedEffect(show) {
        if (show) {
            val config = PHPickerConfiguration()
            config.setSelectionLimit(1)
            config.setFilter(PHPickerFilter.imagesFilter)
            val picker = PHPickerViewController(configuration = config)
            picker.setDelegate(delegate)

            val rootVC = UIApplication.sharedApplication.keyWindow?.rootViewController
            rootVC?.presentViewController(picker, animated = true, completion = null)
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
private fun nsDataToByteArray(data: NSData): ByteArray {
    val size = data.length.toInt()
    val bytes = ByteArray(size)
    bytes.usePinned { pinned ->
        memcpy(pinned.addressOf(0), data.bytes, data.length)
    }
    return bytes
}

@OptIn(ExperimentalForeignApi::class)
private fun resizeImage(image: UIImage, maxSize: Double): UIImage {
    val width = image.size.useContents { this.width }
    val height = image.size.useContents { this.height }
    val ratio = minOf(maxSize / width, maxSize / height, 1.0)
    if (ratio >= 1.0) return image
    val newWidth = width * ratio
    val newHeight = height * ratio
    UIGraphicsBeginImageContextWithOptions(CGSizeMake(newWidth, newHeight), false, 1.0)
    image.drawInRect(CGRectMake(0.0, 0.0, newWidth, newHeight))
    val newImage = UIGraphicsGetImageFromCurrentImageContext()
    UIGraphicsEndImageContext()
    return newImage ?: image
}
