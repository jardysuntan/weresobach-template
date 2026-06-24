package com.weressobach.app.ui.screens.admin

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.housing_admin.HousingAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Housing
import com.weressobach.app.model.Room
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

private val HOUSING_TYPES = listOf("hotel", "airbnb", "house", "rental", "other")
private val BED_TYPES = listOf("king", "queen", "twin", "twin_pair", "bunk", "sofa")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun HousingEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { HousingAdminRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }

    var showAdd by remember { mutableStateOf(false) }
    var editing: Housing? by remember { mutableStateOf(null) }
    var managingRooms: Housing? by remember { mutableStateOf(null) }
    var deleting: Housing? by remember { mutableStateOf(null) }
    var error: String? by remember { mutableStateOf(null) }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawingNoIme,
        floatingActionButton = {
            if (tripId != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add") },
                )
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner)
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
                    Text("Housing", style = MaterialTheme.typography.displaySmall)
                    Text(
                        "${config.housings.size} stay${if (config.housings.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            error?.let {
                AppCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = { error = null }) { Text("Dismiss") }
                    }
                }
            }

            if (config.housings.isEmpty()) {
                AppCard {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No housing yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Tap Add to create a stay.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                config.housings.sortedBy { it.checkIn }.forEach { h ->
                    val venueName = config.venues.firstOrNull { it.id == h.venueId }?.name ?: "(no venue)"
                    HousingRow(
                        housing = h,
                        venueName = venueName,
                        enabled = !busy,
                        onEdit = { editing = h },
                        onManageRooms = { managingRooms = h },
                        onDelete = { deleting = h },
                    )
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    if (showAdd && tripId != null) {
        HousingDialog(
            title = "Add stay",
            initial = null,
            venues = config.venues.map { it.id to it.name },
            busy = busy,
            onDismiss = { if (!busy) showAdd = false },
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.addHousing(
                        tripId, f.venueId, f.type, f.checkIn, f.checkOut,
                        f.confirmationNumber, f.notes, f.amenities,
                    )
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Add failed" }
                    if (r.isSuccess) showAdd = false
                }
            },
        )
    }
    editing?.let { target ->
        HousingDialog(
            title = "Edit stay",
            initial = target,
            venues = config.venues.map { it.id to it.name },
            busy = busy,
            onDismiss = { if (!busy) editing = null },
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.updateHousing(
                        target.copy(
                            venueId = f.venueId, type = f.type,
                            checkIn = f.checkIn, checkOut = f.checkOut,
                            confirmationNumber = f.confirmationNumber,
                            notes = f.notes, amenities = f.amenities,
                        )
                    )
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Update failed" }
                    if (r.isSuccess) editing = null
                }
            },
        )
    }
    managingRooms?.let { target ->
        RoomsDialog(
            housing = target,
            guests = config.guests.map { it.id to it.name },
            busy = busy,
            onDismiss = { if (!busy) managingRooms = null },
            onSave = { rooms ->
                busy = true; error = null
                scope.launch {
                    val r = repo.setRooms(target.id, rooms)
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Save failed" }
                    if (r.isSuccess) managingRooms = null
                }
            },
            newRoomId = { repo.newRoomId() },
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text("Remove stay?") },
            text = { Text("This deletes the housing entry. This can't be undone.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        val r = repo.deleteHousing(target.id)
                        busy = false
                        r.onFailure { e -> error = e.message ?: "Delete failed" }
                        deleting = null
                    }
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun HousingRow(housing: Housing, venueName: String, enabled: Boolean, onEdit: () -> Unit, onManageRooms: () -> Unit, onDelete: () -> Unit) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(venueName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${housing.checkIn} → ${housing.checkOut} · ${housing.type ?: "stay"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${housing.rooms.size} room${if (housing.rooms.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onDelete, enabled = enabled) {
                    Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onEdit, enabled = enabled, modifier = Modifier.weight(1f)) { Text("Edit details") }
                TextButton(onClick = onManageRooms, enabled = enabled, modifier = Modifier.weight(1f)) { Text("Manage rooms") }
            }
        }
    }
}

internal data class HousingFields(
    val venueId: String,
    val type: String?,
    val checkIn: String,
    val checkOut: String,
    val confirmationNumber: String?,
    val notes: String?,
    val amenities: List<String>,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun HousingDialog(
    title: String,
    initial: Housing?,
    venues: List<Pair<String, String>>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (HousingFields) -> Unit,
) {
    var venueId by remember { mutableStateOf(initial?.venueId ?: venues.firstOrNull()?.first ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: "hotel") }
    var checkIn by remember { mutableStateOf(initial?.checkIn ?: "") }
    var checkOut by remember { mutableStateOf(initial?.checkOut ?: "") }
    var confirmation by remember { mutableStateOf(initial?.confirmationNumber ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var amenitiesText by remember { mutableStateOf(initial?.amenities?.joinToString(", ") ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Venue", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    venues.forEach { (id, name) ->
                        FilterChip(
                            selected = venueId == id,
                            onClick = { venueId = id },
                            label = { Text(name) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                Text("Type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    HOUSING_TYPES.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                // Tap-to-pick date wheels. Beats the old YYYY-MM-DD text
                // input which iOS Compose long-press-paste wasn't reliable
                // for, and made editing an LLM-misextracted date painful.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.weressobach.app.ui.components.IsoDateField(
                        label = "Check-in",
                        value = checkIn,
                        onChange = { checkIn = it },
                        modifier = Modifier.weight(1f),
                    )
                    com.weressobach.app.ui.components.IsoDateField(
                        label = "Check-out",
                        value = checkOut,
                        onChange = { checkOut = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                OutlinedTextField(
                    value = confirmation,
                    onValueChange = { confirmation = it },
                    label = { Text("Confirmation #") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(confirmation) { confirmation = "" } },
                )
                OutlinedTextField(
                    value = amenitiesText,
                    onValueChange = { amenitiesText = it },
                    label = { Text("Amenities (comma separated)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(amenitiesText) { amenitiesText = "" } },
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2, maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(notes) { notes = "" } },
                )
            }
        },
        confirmButton = {
            Button(enabled = !busy && venueId.isNotBlank() && checkIn.isNotBlank() && checkOut.isNotBlank(), onClick = {
                onSave(
                    HousingFields(
                        venueId = venueId, type = type,
                        checkIn = checkIn.trim(), checkOut = checkOut.trim(),
                        confirmationNumber = confirmation.trim().takeIf { it.isNotEmpty() },
                        notes = notes.trim().takeIf { it.isNotEmpty() },
                        amenities = amenitiesText.split(",").map { it.trim() }.filter { it.isNotEmpty() },
                    )
                )
            }) {
                if (busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(16.dp).width(16.dp))
                else Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomsDialog(
    housing: Housing,
    guests: List<Pair<String, String>>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (List<Room>) -> Unit,
    newRoomId: () -> String,
) {
    val rooms = remember { mutableStateListOf<Room>().apply { addAll(housing.rooms) } }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Rooms") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rooms.forEachIndexed { idx, room ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Room ${idx + 1}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                            TextButton(onClick = { rooms.removeAt(idx) }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                        }
                        OutlinedTextField(
                            value = room.name,
                            onValueChange = { rooms[idx] = room.copy(name = it) },
                            label = { Text("Name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                ClearTrailingIcon(room.name) { rooms[idx] = room.copy(name = "") }
                            },
                        )
                        Text("Bed", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            BED_TYPES.forEach { b ->
                                FilterChip(
                                    selected = room.bedType == b,
                                    onClick = { rooms[idx] = room.copy(bedType = if (room.bedType == b) null else b) },
                                    label = { Text(b) },
                                    colors = FilterChipDefaults.filterChipColors(),
                                )
                            }
                        }
                        Text("Occupants", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            guests.forEach { (id, name) ->
                                val on = room.guestIds.contains(id)
                                FilterChip(
                                    selected = on,
                                    onClick = {
                                        rooms[idx] = room.copy(
                                            guestIds = if (on) room.guestIds - id else room.guestIds + id
                                        )
                                    },
                                    label = { Text(name) },
                                    colors = FilterChipDefaults.filterChipColors(),
                                )
                            }
                        }
                    }
                }
                TextButton(onClick = {
                    rooms.add(Room(id = newRoomId(), name = "Room ${rooms.size + 1}"))
                }) { Text("+ Add room") }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = { onSave(rooms.toList()) }) {
                if (busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(16.dp).width(16.dp))
                else Text("Save")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}
