package com.weressobach.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp

/**
 * Curated emoji presets for avatars — animals, party gear, drinks, vibes.
 * Skipping branded characters (Pokémon / Mario) on purpose since shipping
 * licensed art is a non-starter; emoji land in a similar tonal place.
 */
private val PRESET_EMOJI_AVATARS = listOf(
    "🦊", "🐯", "🐶", "🐱", "🐻", "🐼", "🐵", "🐲",
    "🦁", "🐸", "🦄", "🐝", "🦋", "🐢", "🐙", "🦖",
    "🍺", "🍷", "🍸", "🥃", "🥂", "🍹", "🥤", "🧃",
    "🎈", "🎉", "🎊", "🎁", "🎂", "🪩", "🎤", "🪅",
    "⚡", "🔥", "💎", "🌟", "🌈", "☀️", "🌙", "⭐",
    "🏌️", "🏃", "🏈", "⚽", "🎮", "🎲", "🎯", "🏆",
)

/**
 * Bottom-half-of-screen dialog for picking an avatar. Returns one of:
 *   - onPickEmoji("🦊")  — caller stores as "emoji:🦊"
 *   - onPickUpload()      — caller opens platform image picker
 *   - onClear()           — caller clears the saved avatar (back to initials)
 *   - onDismiss()         — no change
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AvatarChooserDialog(
    hasAvatar: Boolean,
    onPickEmoji: (String) -> Unit,
    onPickUpload: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Avatar") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    "Pick an emoji or upload a photo. Tap any glyph to set it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    PRESET_EMOJI_AVATARS.forEach { glyph ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.secondaryContainer)
                                .clickable { onPickEmoji(glyph) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = glyph,
                                fontSize = TextUnit(28f, TextUnitType.Sp),
                            )
                        }
                    }
                }
                OutlinedButton(
                    onClick = onPickUpload,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Upload your own photo")
                }
                if (hasAvatar) {
                    OutlinedButton(
                        onClick = onClear,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Reset to initials",
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
