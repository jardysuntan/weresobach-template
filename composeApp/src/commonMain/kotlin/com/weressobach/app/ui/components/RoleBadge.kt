package com.weressobach.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

enum class UserRoleKind { Organizer, Guest, Viewer }

private data class RoleStyle(
    val label: String,
    val icon: ImageVector,
    val container: Color,
    val content: Color,
)

@Composable
private fun styleFor(role: UserRoleKind): RoleStyle {
    val cs = MaterialTheme.colorScheme
    return when (role) {
        UserRoleKind.Organizer -> RoleStyle(
            "Organizer", Icons.Rounded.Star,
            container = cs.primaryContainer, content = cs.onPrimaryContainer,
        )
        UserRoleKind.Guest -> RoleStyle(
            "Guest", Icons.Rounded.Group,
            container = cs.secondaryContainer, content = cs.onSecondaryContainer,
        )
        UserRoleKind.Viewer -> RoleStyle(
            "Viewer", Icons.Outlined.Visibility,
            container = cs.surfaceVariant, content = cs.onSurfaceVariant,
        )
    }
}

/**
 * Small pill showing the viewer's role on this trip. Tapping it opens a
 * dialog listing what they can do.
 *
 * Used on Home (next to the settings gear) and Settings (as the first row).
 */
@Composable
fun RoleBadge(role: UserRoleKind, modifier: Modifier = Modifier) {
    var sheetOpen by remember { mutableStateOf(false) }
    val style = styleFor(role)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(style.container)
            .clickable { sheetOpen = true }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(
            style.icon,
            contentDescription = null,
            tint = style.content,
            modifier = Modifier.size(16.dp),
        )
        Text(
            style.label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = style.content,
        )
    }
    if (sheetOpen) {
        CapabilitiesDialog(role = role, onDismiss = { sheetOpen = false })
    }
}

@Composable
private fun CapabilitiesDialog(role: UserRoleKind, onDismiss: () -> Unit) {
    val style = styleFor(role)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(style.icon, contentDescription = null, tint = style.content,
                     modifier = Modifier.size(22.dp))
                Text("You're a${if (role == UserRoleKind.Organizer) "n" else ""} ${style.label}")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when (role) {
                    UserRoleKind.Organizer -> {
                        Text(
                            "You can edit everything on this trip.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        BulletList(
                            "Edit trip details, dates, location, tagline",
                            "Add or remove venues, events, housing",
                            "Run Olympics games — award places + adjust points",
                            "Manage golf rounds, tee boxes, scorecards",
                            "Edit crew (roles, avatars, RSVPs)",
                            "Share or revoke invite codes",
                            "Open the Admin Hub (gear icon → admin)",
                        )
                    }
                    UserRoleKind.Guest -> {
                        Text(
                            "You're on the trip — most edits are locked, " +
                                "but you can do plenty.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        BulletList(
                            "Set your own avatar + display name",
                            "RSVP to events on the itinerary",
                            "Share your location with the trip",
                            "Submit golf scores when you're in a round",
                            "Play trivia and Olympics games",
                            "View every screen + see realtime updates",
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Need to edit something? Ask the organizer.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    UserRoleKind.Viewer -> {
                        Text(
                            "You're following along read-only.",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        BulletList(
                            "See the full itinerary, golf, crew + housing",
                            "Watch the Olympics leaderboard live",
                            "No edits, no RSVPs, no scores",
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            "Ask the organizer for an invite code to join " +
                                "as a guest.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Got it") }
        },
    )
}

@Composable
private fun BulletList(vararg items: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp),
           modifier = Modifier.fillMaxWidth()) {
        for (item in items) {
            Row(verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("•", style = MaterialTheme.typography.bodyMedium)
                Text(item, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

/** Map the local role-pref strings to the enum the badge uses. */
fun roleKindFor(isOrganizer: Boolean, isViewer: Boolean): UserRoleKind = when {
    isOrganizer -> UserRoleKind.Organizer
    isViewer -> UserRoleKind.Viewer
    else -> UserRoleKind.Guest
}
