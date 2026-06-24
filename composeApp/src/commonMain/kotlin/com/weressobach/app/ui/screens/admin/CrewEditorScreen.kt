package com.weressobach.app.ui.screens.admin

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.crew.CrewRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.User
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

private val DEFAULT_ROLES = listOf("groom", "best man", "organizer", "attendee")

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun CrewEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val crewRepository = remember(repository) { CrewRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }

    var showAddDialog by remember { mutableStateOf(false) }
    var editing: User? by remember { mutableStateOf(null) }
    var deleting: User? by remember { mutableStateOf(null) }
    var errorMessage: String? by remember { mutableStateOf(null) }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawingNoIme,
        floatingActionButton = {
            if (tripId != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAddDialog = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add") },
                )
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Crew",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${config.guests.size} member${if (config.guests.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            errorMessage?.let { msg ->
                AppCard {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { errorMessage = null }) { Text("Dismiss") }
                    }
                }
            }

            if (tripId == null) {
                AppCard {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = "No trip loaded",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Open a trip from the trip list before editing the crew.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (config.guests.isEmpty()) {
                AppCard {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No crew yet",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap Add to start inviting.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                config.guests.forEach { user ->
                    CrewRow(
                        user = user,
                        enabled = !busy,
                        onEdit = { editing = user },
                        onDelete = { deleting = user },
                    )
                }
            }

            // Bottom spacer so FAB doesn't cover the last row.
            Spacer(Modifier.height(72.dp))
        }
    }

    // ── Add dialog ──────────────────────────────────────────────────────────
    if (showAddDialog && tripId != null) {
        CrewMemberDialog(
            title = "Add crew member",
            initial = null,
            busy = busy,
            golfEnabled = config.tripMeta.golfEnabled,
            onDismiss = { if (!busy) showAddDialog = false },
            onSave = { f ->
                busy = true
                errorMessage = null
                scope.launch {
                    val result = crewRepository.addGuest(
                        tripId = tripId, name = f.name, nickname = f.nickname, role = f.role,
                        instagram = f.instagram, arrivalDate = f.arrivalDate,
                        departureDate = f.departureDate, isGolfer = f.isGolfer,
                        isDayclub = f.isDayclub, isDinner = f.isDinner, isClub = f.isClub,
                        handicap = f.handicap,
                    )
                    busy = false
                    result.onFailure { e -> errorMessage = e.message ?: "Add failed" }
                    if (result.isSuccess) showAddDialog = false
                }
            },
        )
    }

    // ── Edit dialog ─────────────────────────────────────────────────────────
    editing?.let { target ->
        CrewMemberDialog(
            title = "Edit crew member",
            initial = target,
            busy = busy,
            golfEnabled = config.tripMeta.golfEnabled,
            onDismiss = { if (!busy) editing = null },
            onSave = { f ->
                busy = true
                errorMessage = null
                scope.launch {
                    val result = crewRepository.updateGuest(
                        target.copy(
                            name = f.name, nickname = f.nickname, role = f.role,
                            instagram = f.instagram, arrivalDate = f.arrivalDate,
                            departureDate = f.departureDate, isGolfer = f.isGolfer,
                            isDayclub = f.isDayclub, isDinner = f.isDinner, isClub = f.isClub,
                            handicap = f.handicap,
                        )
                    )
                    busy = false
                    result.onFailure { e -> errorMessage = e.message ?: "Update failed" }
                    if (result.isSuccess) editing = null
                }
            },
        )
    }

    // ── Delete confirmation ─────────────────────────────────────────────────
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text("Remove ${target.name}?") },
            text = {
                Text(
                    "This removes them from the crew. You can add them back later. " +
                        "Their RSVPs and linked data stay on record."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        errorMessage = null
                        scope.launch {
                            val result = crewRepository.deleteGuest(target.id)
                            busy = false
                            result.onFailure { e ->
                                errorMessage = e.message ?: "Delete failed"
                            }
                            deleting = null
                        }
                    }
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(
                    enabled = !busy,
                    onClick = { deleting = null }
                ) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun CrewRow(
    user: User,
    enabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    AppCard(onClick = if (enabled) onEdit else null) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = user.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!user.nickname.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "\"${user.nickname}\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (!user.role.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    RolePill(user.role)
                }
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Remove ${user.name}",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun RolePill(role: String) {
    val color = when {
        role.equals("groom", ignoreCase = true) -> MaterialTheme.colorScheme.secondary
        role.equals("organizer", ignoreCase = true) -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            text = role,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

internal data class CrewDialogFields(
    val name: String,
    val nickname: String?,
    val role: String?,
    val instagram: String?,
    val arrivalDate: String?,
    val departureDate: String?,
    val isGolfer: Boolean,
    val isDayclub: Boolean,
    val isDinner: Boolean,
    val isClub: Boolean,
    val handicap: Double?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrewMemberDialog(
    title: String,
    initial: User?,
    busy: Boolean,
    golfEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: (CrewDialogFields) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var nickname by remember { mutableStateOf(initial?.nickname ?: "") }
    // If the initial role matches a known preset, pre-select it; otherwise treat as custom free-text.
    val initialRole = initial?.role?.trim().orEmpty()
    val initialPreset = DEFAULT_ROLES.firstOrNull { it.equals(initialRole, ignoreCase = true) }
    var selectedRole by remember { mutableStateOf(initialPreset) }
    var customRole by remember {
        mutableStateOf(if (initialPreset == null) initialRole else "")
    }
    var instagram by remember { mutableStateOf(initial?.instagram ?: "") }
    var arrival by remember { mutableStateOf(initial?.arrivalDate ?: "") }
    var departure by remember { mutableStateOf(initial?.departureDate ?: "") }
    var isGolfer by remember { mutableStateOf(initial?.isGolfer ?: false) }
    var isDayclub by remember { mutableStateOf(initial?.isDayclub ?: true) }
    var isDinner by remember { mutableStateOf(initial?.isDinner ?: true) }
    var isClub by remember { mutableStateOf(initial?.isClub ?: true) }
    var handicapStr by remember { mutableStateOf(initial?.handicap?.toString() ?: "") }
    var nameError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        if (nameError != null) nameError = null
                    },
                    label = { Text("Name *") },
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(name) { name = ""; nameError = null } },
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(nickname) { nickname = "" } },
                )
                OutlinedTextField(
                    value = instagram,
                    onValueChange = { instagram = it },
                    label = { Text("Instagram handle") },
                    placeholder = { Text("@username") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(instagram) { instagram = "" } },
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = arrival,
                        onValueChange = { arrival = it },
                        label = { Text("Arrival") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(arrival) { arrival = "" } },
                    )
                    OutlinedTextField(
                        value = departure,
                        onValueChange = { departure = it },
                        label = { Text("Departure") },
                        placeholder = { Text("YYYY-MM-DD") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(departure) { departure = "" } },
                    )
                }

                Text(
                    text = "Role",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DEFAULT_ROLES.forEach { preset ->
                        FilterChip(
                            selected = selectedRole == preset,
                            onClick = {
                                selectedRole = if (selectedRole == preset) null else preset
                                if (selectedRole != null) customRole = ""
                            },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                OutlinedTextField(
                    value = customRole,
                    onValueChange = {
                        customRole = it
                        if (it.isNotBlank()) selectedRole = null
                    },
                    label = { Text("Custom role (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(customRole) { customRole = "" } },
                )

                Text(
                    text = "Activities",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Golf rows only show when the trip opted in at create time.
                if (golfEnabled) {
                    ActivityToggle("Golf", isGolfer) { isGolfer = it }
                }
                ActivityToggle("Dayclub", isDayclub) { isDayclub = it }
                ActivityToggle("Dinner", isDinner) { isDinner = it }
                ActivityToggle("Club", isClub) { isClub = it }

                if (golfEnabled && isGolfer) {
                    OutlinedTextField(
                        value = handicapStr,
                        onValueChange = { handicapStr = it },
                        label = { Text("Handicap (e.g. 12.4)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        trailingIcon = { ClearTrailingIcon(handicapStr) { handicapStr = "" } },
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isEmpty()) {
                        nameError = "Name is required"
                        return@Button
                    }
                    val role = customRole.trim().takeIf { it.isNotEmpty() } ?: selectedRole
                    val nick = nickname.trim().takeIf { it.isNotEmpty() }
                    onSave(
                        CrewDialogFields(
                            name = trimmed, nickname = nick, role = role,
                            instagram = instagram.trim().takeIf { it.isNotEmpty() },
                            arrivalDate = arrival.trim().takeIf { it.isNotEmpty() },
                            departureDate = departure.trim().takeIf { it.isNotEmpty() },
                            isGolfer = isGolfer, isDayclub = isDayclub,
                            isDinner = isDinner, isClub = isClub,
                            handicap = if (isGolfer) handicapStr.trim().toDoubleOrNull() else null,
                        )
                    )
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier
                            .height(16.dp)
                            .width(16.dp),
                    )
                } else {
                    Text(if (initial == null) "Add" else "Save")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ActivityToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}
