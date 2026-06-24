package com.weressobach.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.RoleBadge
import com.weressobach.app.ui.components.UserRoleKind
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    repository: ConfigRepository,
    onBack: () -> Unit,
    onLeaveTrip: (() -> Unit)? = null,
    onSignOut: (() -> Unit)? = null,
    onImportTripDoc: (() -> Unit)? = null,
    onTripSetup: (() -> Unit)? = null,
    onDeleteAccount: (suspend () -> Result<Unit>)? = null,
    // Trip-scoped destructive action. Passed in by App.kt ONLY when the
    // signed-in user is the trip's creator — non-creators never see it.
    // Returns a Result so the row can surface delete errors inline.
    onDeleteTrip: (suspend () -> Result<Unit>)? = null,
    userRole: String? = null,
    onSetUserRole: ((String) -> Unit)? = null,
    // Path to AuthScreen for an unauthenticated user already inside a trip
    // (e.g. an auto-joined guest on a single-trip-locked build who needs
    // to elevate to organizer by signing in as the trip creator). When
    // null, no Sign In row is rendered.
    onSignIn: (() -> Unit)? = null,
    // Anonymous viewers/attendees never signed in; the "Back to My Trips" /
    // "Sign Out" / "Delete Account" rows don't apply to them. When false,
    // the leave row collapses to a single "Back to main screen" entry.
    isAuthenticated: Boolean = true,
    // Creator-only entry to the email-allowlist sheet. Non-null only when
    // the signed-in user is the trip's creator — mirrors the onDeleteTrip
    // gate exactly. Surfaced as a "Manage Organizers" SettingsRow.
    canManageOrganizers: Boolean = false,
) {
    val config by repository.config.collectAsState()
    val scope = rememberCoroutineScope()
    var showDeleteDialog by remember { mutableStateOf(false) }
    var deleteInFlight by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var showDeleteTripDialog by remember { mutableStateOf(false) }
    var deleteTripInFlight by remember { mutableStateOf(false) }
    var deleteTripError by remember { mutableStateOf<String?>(null) }
    var showOrganizerInvites by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            val roleKind = when (userRole) {
                "organizer" -> UserRoleKind.Organizer
                "viewer" -> UserRoleKind.Viewer
                else -> UserRoleKind.Guest
            }
            RoleBadge(role = roleKind)
        }

        Spacer(Modifier.height(4.dp))

        AppCard {
            Column {
                if (onTripSetup != null) {
                    SettingsRow(
                        label = "Trip Setup",
                        sublabel = "Itinerary · Crew · Golf · Games",
                        onClick = onTripSetup,
                    )
                    SettingsRowDivider()
                }
                if (onImportTripDoc != null) {
                    SettingsRow(
                        label = "Import trip doc",
                        sublabel = "Paste a Google Doc or upload a PDF",
                        onClick = onImportTripDoc,
                    )
                    SettingsRowDivider()
                }
                if (onLeaveTrip != null) {
                    SettingsRow(
                        label = if (isAuthenticated) "Back to My Trips"
                                else "Back to main screen",
                        onClick = onLeaveTrip,
                    )
                    SettingsRowDivider()
                }
                if (canManageOrganizers) {
                    if (config.joinCode.isNotBlank()) {
                        JoinCodeRow(code = config.joinCode)
                        SettingsRowDivider()
                    }
                    SettingsRow(
                        label = "Manage Organizers",
                        sublabel = "Give organizer access to specific people by " +
                            "email — they must sign up + re-join via the trip code.",
                        onClick = { showOrganizerInvites = true },
                    )
                    SettingsRowDivider()
                }
                if (onDeleteTrip != null) {
                    SettingsRow(
                        label = "Delete Trip",
                        sublabel = "Permanently removes the trip and all its data. " +
                            "Only the trip creator can do this.",
                        onClick = { showDeleteTripDialog = true },
                        destructive = true,
                    )
                    SettingsRowDivider()
                }
                // Hide "Sign In" when the local userRole pref already says
                // "organizer" — the device is operating with full local
                // access, so the row reads as inconsistent with the "Your
                // role: Creator" line below it. Users who actually need to
                // re-authenticate (e.g. RLS write rejected) can still sign
                // in via Settings → Back to main screen → Auth.
                if (onSignIn != null && !isAuthenticated && userRole != "organizer") {
                    SettingsRow(
                        label = "Sign In",
                        sublabel = "Sign in as the trip creator to unlock " +
                            "organizer edits on this device.",
                        onClick = onSignIn,
                    )
                    if (onSignOut != null || onDeleteAccount != null) SettingsRowDivider()
                }
                if (onSignOut != null) {
                    SettingsRow(
                        label = "Sign Out",
                        onClick = onSignOut,
                    )
                    if (onDeleteAccount != null) SettingsRowDivider()
                }
                if (onDeleteAccount != null) {
                    SettingsRow(
                        label = "Delete Account",
                        onClick = { showDeleteDialog = true },
                        destructive = true,
                    )
                }
            }
        }

        if (deleteError != null) {
            Text(
                text = deleteError!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        if (userRole != null && onSetUserRole != null) {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Trip role",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp),
            )
            val creator = config.guests.firstOrNull {
                it.role?.equals("organizer", ignoreCase = true) == true
            }
            val isCreator = userRole.equals("organizer", ignoreCase = true)
            AppCard {
                Column {
                    if (creator != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Trip creator",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = creator.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SettingsRowDivider()
                    } else if (isCreator) {
                        // Creator didn't add themselves to the crew roster — still
                        // show that they have creator status so the affordance
                        // doesn't feel hidden.
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Trip creator",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "You created this trip — full admin access.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        SettingsRowDivider()
                    }
                    val currentRole = userRole ?: "attendee"
                    val currentLabel = when (currentRole) {
                        "organizer" -> "Creator (full access)"
                        "viewer" -> "Viewer (read-only)"
                        else -> "Attendee"
                    }
                    val sublabel = when (currentRole) {
                        "organizer" -> "Edit pencils visible on every tab."
                        "viewer" -> "Read-only access — no edit affordances."
                        else -> "Standard trip-member access."
                    }
                    // Read-only display — role is server-controlled (set when
                    // the creator joins via organizer code) and auto-promoted
                    // by App.kt's LaunchedEffect when server confirms. Users
                    // can't manually flip it from the client.
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Your role: $currentLabel",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = sublabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        Text(
            text = "Current trip data",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp),
        )
        AppCard {
            Column(Modifier.padding(16.dp)) {
                ConfigRow("Version", config.version.toString())
                ConfigRow("Updated", com.weressobach.app.util.DateUtil
                    .formatUpdatedTimestamp(config.lastUpdated))
                ConfigRow("Guests", config.guests.size.toString())
                ConfigRow("Events", config.events.size.toString())
                ConfigRow("Venues", config.venues.size.toString())
                ConfigRow("Golf Rounds", config.golfRounds.size.toString())
            }
        }
    }

    if (showDeleteDialog && onDeleteAccount != null) {
        AlertDialog(
            onDismissRequest = { if (!deleteInFlight) showDeleteDialog = false },
            title = { Text("Delete account?") },
            text = {
                Text(
                    "This permanently removes your account and your membership in every trip. " +
                            "Content you created (guests, rounds, contests) stays on trips you've joined so " +
                            "other members don't lose it. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleteError = null
                        deleteInFlight = true
                        scope.launch {
                            val res = onDeleteAccount()
                            deleteInFlight = false
                            res.onFailure {
                                deleteError = it.message ?: "Delete failed"
                                showDeleteDialog = false
                            }
                        }
                    },
                    enabled = !deleteInFlight,
                ) {
                    if (deleteInFlight) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteDialog = false },
                    enabled = !deleteInFlight,
                ) { Text("Cancel") }
            },
        )
    }

    if (showDeleteTripDialog && onDeleteTrip != null) {
        AlertDialog(
            onDismissRequest = { if (!deleteTripInFlight) showDeleteTripDialog = false },
            title = { Text("Delete \"${config.tripMeta.name}\"?") },
            text = {
                Column {
                    Text(
                        "This permanently removes the trip and ALL of its data — " +
                            "guests, itinerary, golf scores, contests, updates, " +
                            "housing, everything.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Everyone else invited to this trip will lose access. " +
                            "This cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (deleteTripError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            deleteTripError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteTripInFlight,
                    onClick = {
                        deleteTripError = null
                        deleteTripInFlight = true
                        scope.launch {
                            val result = onDeleteTrip()
                            deleteTripInFlight = false
                            result.onFailure { e ->
                                deleteTripError = e.message ?: "Delete failed"
                            }
                            if (result.isSuccess) {
                                showDeleteTripDialog = false
                                // App.kt's onDeleteTrip handler navigates
                                // back to the trip list on success.
                            }
                        }
                    },
                ) {
                    if (deleteTripInFlight) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        if (deleteTripInFlight) "Deleting…" else "Delete forever",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deleteTripInFlight,
                    onClick = {
                        showDeleteTripDialog = false
                        deleteTripError = null
                    },
                ) { Text("Cancel") }
            },
        )
    }

    if (showOrganizerInvites) {
        val tid = remember { repository.getCurrentTripId() }
        if (tid != null) {
            com.weressobach.app.ui.screens.admin.ManageOrganizersSheet(
                tripId = tid,
                onDismiss = { showOrganizerInvites = false },
            )
        } else {
            // Should never happen if canManageOrganizers gate is honored, but
            // close the sheet defensively rather than render an empty state.
            showOrganizerInvites = false
        }
    }
}

@Composable
private fun SettingsRow(
    label: String,
    onClick: () -> Unit,
    sublabel: String? = null,
    destructive: Boolean = false,
) {
    val labelColor = if (destructive) MaterialTheme.colorScheme.error
                     else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = labelColor,
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Trip join-code row with an inline copy button. Lives in the same
 * organizer-only stack as Manage Organizers so the creator has the code
 * handy when telling someone "sign up + re-join with this".
 */
@Composable
private fun JoinCodeRow(code: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "Trip join code",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = code,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary,
                letterSpacing = 2.sp,
            )
            if (copied) {
                Text(
                    text = "Copied",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
        }
        OutlinedButton(
            onClick = {
                clipboard.setText(AnnotatedString(code))
                copied = true
            },
            shape = MaterialTheme.shapes.small,
        ) {
            Icon(
                Icons.Rounded.ContentCopy,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text("Copy")
        }
    }
}

@Composable
private fun SettingsRowDivider() {
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun ConfigRow(label: String, value: String) {
    Row(Modifier.padding(vertical = 2.dp)) {
        Text(
            text = "$label: ",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
