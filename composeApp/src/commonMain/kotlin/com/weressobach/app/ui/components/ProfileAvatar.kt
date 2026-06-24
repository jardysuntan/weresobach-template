package com.weressobach.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun ProfileAvatar(
    imageBitmap: ImageBitmap?,
    initials: String,
    size: Dp = 48.dp,
    onClick: (() -> Unit)? = null,
    emoji: String? = null,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondaryContainer, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) {
        when {
            !emoji.isNullOrBlank() -> {
                // Emoji avatars render as a single big glyph centered in the
                // circle. Font size scales with the avatar size so larger
                // crew tiles still feel proportional.
                Text(
                    text = emoji,
                    fontSize = androidx.compose.ui.unit.TextUnit(
                        size.value * 0.6f,
                        androidx.compose.ui.unit.TextUnitType.Sp,
                    ),
                )
            }
            imageBitmap != null -> {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Profile photo",
                    modifier = Modifier.size(size).clip(CircleShape),
                    contentScale = ContentScale.Crop
                )
            }
            else -> {
                Text(
                    text = initials,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

fun getInitials(name: String): String {
    val parts = name.trim().split(" ")
    return when {
        parts.size >= 2 -> "${parts.first().first()}${parts.last().first()}".uppercase()
        parts.size == 1 && parts[0].isNotEmpty() -> parts[0].first().uppercase().toString()
        else -> "?"
    }
}
