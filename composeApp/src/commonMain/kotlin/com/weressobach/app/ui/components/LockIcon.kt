package com.weressobach.app.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun LockIcon(
    locked: Boolean = true,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant
) {
    Icon(
        imageVector = if (locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
        contentDescription = if (locked) "Locked" else "Unlocked",
        modifier = modifier.size(20.dp),
        tint = tint
    )
}
