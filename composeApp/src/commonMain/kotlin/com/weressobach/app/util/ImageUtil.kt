package com.weressobach.app.util

import androidx.compose.ui.graphics.ImageBitmap
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

expect fun decodeBase64ToImageBitmap(base64: String): ImageBitmap?

@OptIn(ExperimentalEncodingApi::class)
fun encodeToBase64(bytes: ByteArray): String = Base64.encode(bytes)

@OptIn(ExperimentalEncodingApi::class)
fun decodeBase64(base64: String): ByteArray = Base64.decode(base64)
