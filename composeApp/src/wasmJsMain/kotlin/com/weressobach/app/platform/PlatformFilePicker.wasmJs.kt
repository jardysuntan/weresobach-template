package com.weressobach.app.platform

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.weressobach.app.util.decodeBase64
import kotlin.js.JsAny
import kotlin.js.JsString

@JsFun(
    """
(acceptCsv, onResult, onCancel) => {
    const input = document.createElement('input');
    input.type = 'file';
    if (acceptCsv) input.accept = acceptCsv;
    input.onchange = (e) => {
        const file = e.target.files && e.target.files[0];
        if (!file) { onCancel(); return; }
        const reader = new FileReader();
        reader.onerror = () => onCancel();
        reader.onload = () => {
            const b64 = (reader.result || '').split(',')[1] || '';
            onResult(file.name, b64);
        };
        reader.readAsDataURL(file);
    };
    input.click();
}
""",
)
private external fun jsPickFile(
    acceptCsv: String,
    onResult: (JsString, JsString) -> Unit,
    onCancel: () -> Unit,
): JsAny?

@Composable
actual fun PlatformFilePicker(
    show: Boolean,
    mimeTypes: List<String>,
    onFilePicked: (PickedFile) -> Unit,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(show) {
        if (show) {
            jsPickFile(
                acceptCsv = mimeTypes.joinToString(","),
                onResult = { name, b64 ->
                    try {
                        onFilePicked(PickedFile(name.toString(), decodeBase64(b64.toString())))
                    } catch (_: Exception) {
                        onDismiss()
                    }
                },
                onCancel = { onDismiss() },
            )
        }
    }
}
