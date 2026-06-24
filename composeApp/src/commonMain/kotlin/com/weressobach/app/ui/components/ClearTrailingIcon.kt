package com.weressobach.app.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Trailing-icon X-button for any OutlinedTextField. Renders only when [value]
 * is non-empty; tapping it calls [onClear] (typically `{ field = "" }`).
 *
 * Usage:
 *   OutlinedTextField(
 *       value = name,
 *       onValueChange = { name = it },
 *       trailingIcon = { ClearTrailingIcon(name) { name = "" } },
 *       ...
 *   )
 *
 * For fields that already need a different trailing icon (paste button,
 * spinner, dropdown arrow), use [ClearTrailingIconRow] which composes the X
 * alongside the existing content.
 */
@Composable
fun ClearTrailingIcon(value: String, onClear: () -> Unit) {
    if (value.isEmpty()) return
    IconButton(onClick = onClear) {
        Icon(
            Icons.Outlined.Close,
            contentDescription = "Clear",
            modifier = Modifier.size(18.dp),
        )
    }
}

/**
 * Like [ClearTrailingIcon] but lets the caller render an additional trailing
 * icon to the right of the X (e.g. a paste button or unit suffix).
 */
@Composable
fun ClearTrailingIconRow(
    value: String,
    onClear: () -> Unit,
    extra: @Composable () -> Unit,
) {
    Row {
        if (value.isNotEmpty()) {
            IconButton(onClick = onClear) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "Clear",
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        extra()
    }
}
