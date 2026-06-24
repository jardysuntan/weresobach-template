package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.weressobach.app.util.decodeBase64
import kotlin.js.JsAny
import kotlin.js.JsString
import kotlin.js.toJsString

@JsFun("""
(onResult, onCancel) => {
    const input = document.createElement('input');
    input.type = 'file';
    input.accept = 'image/*';
    input.onchange = (e) => {
        const file = e.target.files[0];
        if (!file) { onCancel(); return; }
        const reader = new FileReader();
        reader.onload = () => {
            const img = new Image();
            img.onload = () => {
                const maxSize = 256;
                let w = img.width, h = img.height;
                const ratio = Math.min(maxSize / w, maxSize / h, 1);
                w = Math.round(w * ratio);
                h = Math.round(h * ratio);
                const canvas = document.createElement('canvas');
                canvas.width = w;
                canvas.height = h;
                const ctx = canvas.getContext('2d');
                ctx.drawImage(img, 0, 0, w, h);
                canvas.toBlob((blob) => {
                    const r2 = new FileReader();
                    r2.onload = () => {
                        const base64 = r2.result.split(',')[1];
                        onResult(base64);
                    };
                    r2.readAsDataURL(blob);
                }, 'image/jpeg', 0.75);
            };
            img.src = reader.result;
        };
        reader.readAsDataURL(file);
    };
    input.click();
}
""")
private external fun jsPickImage(onResult: (JsString) -> Unit, onCancel: () -> Unit): JsAny?

@Composable
actual fun PlatformImagePicker(
    show: Boolean,
    onImageSelected: (ByteArray) -> Unit,
    onDismiss: () -> Unit
) {
    LaunchedEffect(show) {
        if (show) {
            jsPickImage(
                onResult = { base64Js ->
                    try {
                        val bytes = decodeBase64(base64Js.toString())
                        onImageSelected(bytes)
                    } catch (_: Exception) {
                        onDismiss()
                    }
                },
                onCancel = { onDismiss() }
            )
        }
    }
}
