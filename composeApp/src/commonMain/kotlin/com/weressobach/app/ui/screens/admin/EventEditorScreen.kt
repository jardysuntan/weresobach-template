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
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Surface
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.events_admin.EventsAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Event
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

private val EVENT_TYPES = listOf("dinner", "club", "activity", "golf", "transport", "breakfast", "lunch")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun EventEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val eventsRepo = remember(repository) { EventsAdminRepository(repository) }
    val venuesRepo = remember(repository) {
        com.weressobach.app.feature.venues_admin.VenuesAdminRepository(repository)
    }
    val bridgeClient = remember { com.weressobach.app.data.AppDependencies.bridgeClient }
    val tripId = remember(config) { repository.getCurrentTripId() }

    // Bias the place autocomplete toward the trip's main location, if any
    // venue has lat/lng. Picks the most recently-added geocoded venue as
    // the seed; falls back to no proximity if none.
    val proximity: Pair<Double, Double>? = remember(config.venues) {
        config.venues.lastOrNull { it.latitude != null && it.longitude != null }
            ?.let { it.latitude!! to it.longitude!! }
    }

    // Suspend lambda the dialog uses to create a venue when a place
    // suggestion is picked. Returns the new venue id (or null on failure).
    val onPickPlace: suspend (String, String?, Double?, Double?) -> String? =
        remember(venuesRepo, tripId) {
            { name, address, lat, lng ->
                if (tripId == null) null
                else venuesRepo.addVenue(
                    tripId = tripId, name = name, type = "venue",
                    address = address, latitude = lat, longitude = lng,
                    url = null, phone = null,
                ).getOrNull()?.id
            }
        }

    var showAddDialog by remember { mutableStateOf(false) }
    var editing: Event? by remember { mutableStateOf(null) }
    var deleting: Event? by remember { mutableStateOf(null) }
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
                        text = "Itinerary",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${config.events.size} event${if (config.events.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Text(
                text = "Add anything the AI import missed — clubbing nights, dinners, last-minute changes.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            errorMessage?.let { msg ->
                AppCard {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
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
                            text = "Open a trip from the trip list before editing the itinerary.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else if (config.events.isEmpty()) {
                AppCard {
                    Column(
                        Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "No events yet",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Tap Add to create your first event.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                config.events
                    .sortedWith(compareBy({ it.date }, { it.startTime ?: "" }))
                    .forEach { event ->
                        EventRow(
                            event = event,
                            venueName = config.venues.firstOrNull { it.id == event.venueId }?.name,
                            enabled = !busy,
                            onEdit = { editing = event },
                            onDelete = { deleting = event },
                        )
                    }
            }

            Spacer(Modifier.height(72.dp))
        }
    }

    if (showAddDialog && tripId != null) {
        EventDialog(
            title = "Add event",
            initial = null,
            venues = config.venues.map { it.id to it.name },
            venueCoords = { id ->
                config.venues.firstOrNull { it.id == id }?.let { v ->
                    val lat = v.latitude
                    val lng = v.longitude
                    if (lat != null && lng != null) lat to lng else null
                }
            },
            busy = busy,
            bridgeClient = bridgeClient,
            onPickPlace = onPickPlace,
            proximityLat = proximity?.first,
            proximityLng = proximity?.second,
            onDismiss = { if (!busy) showAddDialog = false },
            onSave = { fields ->
                busy = true
                errorMessage = null
                scope.launch {
                    val result = eventsRepo.addEvent(
                        tripId = tripId,
                        title = fields.title,
                        date = fields.date,
                        startTime = fields.startTime,
                        endTime = fields.endTime,
                        venueId = fields.venueId,
                        type = fields.type,
                        description = fields.description,
                        outfit = fields.outfit,
                    )
                    busy = false
                    result.onFailure { e -> errorMessage = e.message ?: "Add failed" }
                    if (result.isSuccess) showAddDialog = false
                }
            },
        )
    }

    editing?.let { target ->
        EventDialog(
            title = "Edit event",
            initial = target,
            venues = config.venues.map { it.id to it.name },
            venueCoords = { id ->
                config.venues.firstOrNull { it.id == id }?.let { v ->
                    val lat = v.latitude
                    val lng = v.longitude
                    if (lat != null && lng != null) lat to lng else null
                }
            },
            busy = busy,
            bridgeClient = bridgeClient,
            onPickPlace = onPickPlace,
            proximityLat = proximity?.first,
            proximityLng = proximity?.second,
            onDismiss = { if (!busy) editing = null },
            onSave = { fields ->
                busy = true
                errorMessage = null
                scope.launch {
                    val result = eventsRepo.updateEvent(
                        target.copy(
                            title = fields.title,
                            date = fields.date,
                            startTime = fields.startTime,
                            endTime = fields.endTime,
                            venueId = fields.venueId,
                            type = fields.type,
                            description = fields.description,
                            outfit = fields.outfit,
                        )
                    )
                    busy = false
                    result.onFailure { e -> errorMessage = e.message ?: "Update failed" }
                    if (result.isSuccess) editing = null
                }
            },
        )
    }

    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text("Remove ${target.title}?") },
            text = { Text("This deletes the event from the itinerary. This cannot be undone.") },
            confirmButton = {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        busy = true
                        errorMessage = null
                        scope.launch {
                            val result = eventsRepo.deleteEvent(target.id)
                            busy = false
                            result.onFailure { e -> errorMessage = e.message ?: "Delete failed" }
                            deleting = null
                        }
                    }
                ) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EventRow(
    event: Event,
    venueName: String?,
    enabled: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    AppCard(onClick = if (enabled) onEdit else null) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = event.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(2.dp))
                val whenStr = buildString {
                    append(event.date)
                    if (!event.startTime.isNullOrBlank()) append(" • ${event.startTime}")
                    if (!event.endTime.isNullOrBlank()) append("–${event.endTime}")
                }
                Text(
                    text = whenStr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!venueName.isNullOrBlank()) {
                    Text(
                        text = venueName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = "Remove ${event.title}",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

internal data class EventDialogFields(
    val title: String,
    val date: String,
    val startTime: String?,
    val endTime: String?,
    val venueId: String?,
    val type: String?,
    val description: String?,
    val outfit: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EventDialog(
    title: String,
    initial: Event?,
    venues: List<Pair<String, String>>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (EventDialogFields) -> Unit,
    // Optional place-search add-on. When non-null, the dialog renders a
    // "Search for a place" field beneath the venue chip list. Picking a
    // suggestion calls `onPickPlace` (typically a VenuesAdminRepository
    // addVenue + return its id), then the dialog auto-selects that venue.
    bridgeClient: com.weressobach.app.data.BridgeClient? = null,
    onPickPlace: (suspend (name: String, address: String?, lat: Double?, lng: Double?) -> String?)? = null,
    proximityLat: Double? = null,
    proximityLng: Double? = null,
    // Optional venue-coord lookup. Used to surface a red warning when the
    // selected venue is far from the trip location — LLM-driven imports
    // sometimes geocode to the wrong city (Carbone → Vegas not NYC), and
    // a wrong pin pollutes the map. The default no-op lookup means the
    // warning never shows for callers that don't wire this up.
    venueCoords: (venueId: String) -> Pair<Double, Double>? = { null },
) {
    var titleField by remember { mutableStateOf(initial?.title ?: "") }
    var date by remember { mutableStateOf(initial?.date ?: "") }
    var startTime by remember { mutableStateOf(initial?.startTime ?: "") }
    var endTime by remember { mutableStateOf(initial?.endTime ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var outfit by remember { mutableStateOf(initial?.outfit ?: "") }
    var selectedVenueId by remember { mutableStateOf(initial?.venueId) }
    var selectedType by remember { mutableStateOf(initial?.type) }
    var titleError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = titleField,
                    onValueChange = { titleField = it; if (titleError != null) titleError = null },
                    label = { Text("Title *") },
                    placeholder = { Text("e.g. Clubbing at Hakkasan") },
                    isError = titleError != null,
                    supportingText = titleError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(titleField) { titleField = ""; titleError = null } },
                )
                OutlinedTextField(
                    value = date,
                    onValueChange = { date = it; if (dateError != null) dateError = null },
                    label = { Text("Date * (YYYY-MM-DD)") },
                    placeholder = { Text("2026-05-27") },
                    isError = dateError != null,
                    supportingText = dateError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(date) { date = ""; dateError = null } },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = { startTime = it },
                        label = { Text("Start") },
                        placeholder = { Text("23:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(startTime) { startTime = "" } },
                    )
                    OutlinedTextField(
                        value = endTime,
                        onValueChange = { endTime = it },
                        label = { Text("End") },
                        placeholder = { Text("02:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(endTime) { endTime = "" } },
                    )
                }

                Text(
                    text = "Type",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    EVENT_TYPES.forEach { preset ->
                        FilterChip(
                            selected = selectedType == preset,
                            onClick = {
                                selectedType = if (selectedType == preset) null else preset
                            },
                            label = { Text(preset) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }

                if (venues.isNotEmpty()) {
                    Text(
                        text = "Venue",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        FilterChip(
                            selected = selectedVenueId == null,
                            onClick = { selectedVenueId = null },
                            label = { Text("none") },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                        venues.forEach { (id, name) ->
                            FilterChip(
                                selected = selectedVenueId == id,
                                onClick = {
                                    selectedVenueId = if (selectedVenueId == id) null else id
                                },
                                label = { Text(name) },
                                colors = FilterChipDefaults.filterChipColors(),
                            )
                        }
                    }

                    // Distance warning — if the selected venue's coords are
                    // far from the trip anchor, surface a red banner with a
                    // one-tap action to clear the venue. Threshold is 50 km
                    // (matches the ReviewImportScreen rule of thumb for
                    // "this venue probably geocoded into the wrong city").
                    val vid = selectedVenueId
                    if (vid != null && proximityLat != null && proximityLng != null) {
                        val coords = venueCoords(vid)
                        if (coords != null) {
                            val km = com.weressobach.app.util.haversineKm(
                                proximityLat, proximityLng, coords.first, coords.second,
                            )
                            if (km > 50.0) {
                                FarVenueWarning(
                                    km = km,
                                    onClear = { selectedVenueId = null },
                                )
                            }
                        }
                    }
                }

                // Optional Mapbox-backed place autocomplete. Picking a
                // suggestion creates a new venue (via onPickPlace) and
                // selects it as the event's venueId.
                if (bridgeClient != null && onPickPlace != null) {
                    val dialogScope = rememberCoroutineScope()
                    var placeQuery by remember { mutableStateOf("") }
                    var creatingVenue by remember { mutableStateOf(false) }
                    Text(
                        text = if (venues.isEmpty()) "Location" else "Or search a new place",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    com.weressobach.app.ui.components.PlaceAutocompleteField(
                        value = placeQuery,
                        onValueChange = { placeQuery = it },
                        onPlaceSelected = { sug ->
                            creatingVenue = true
                            dialogScope.launch {
                                val newId = onPickPlace(
                                    sug.name.ifBlank { sug.fullAddress },
                                    sug.fullAddress.ifBlank { null },
                                    sug.latitude,
                                    sug.longitude,
                                )
                                creatingVenue = false
                                if (newId != null) {
                                    selectedVenueId = newId
                                    placeQuery = ""
                                }
                            }
                        },
                        bridgeClient = bridgeClient,
                        label = "Search Google / Mapbox",
                        proximityLat = proximityLat,
                        proximityLng = proximityLng,
                        types = "poi,address,place",
                    )
                    if (creatingVenue) {
                        Text(
                            text = "Adding venue\u2026",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                OutlinedTextField(
                    value = outfit,
                    onValueChange = { outfit = it },
                    label = { Text("Dress code / outfit (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(outfit) { outfit = "" } },
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(description) { description = "" } },
                )
            }
        },
        confirmButton = {
            Button(
                enabled = !busy,
                onClick = {
                    val tt = titleField.trim()
                    val dt = date.trim()
                    if (tt.isEmpty()) { titleError = "Title is required"; return@Button }
                    if (dt.isEmpty()) { dateError = "Date is required"; return@Button }
                    if (!isValidIsoDate(dt)) { dateError = "Use YYYY-MM-DD"; return@Button }
                    onSave(
                        EventDialogFields(
                            title = tt,
                            date = dt,
                            startTime = startTime.trim().takeIf { it.isNotEmpty() },
                            endTime = endTime.trim().takeIf { it.isNotEmpty() },
                            venueId = selectedVenueId,
                            type = selectedType,
                            description = description.trim().takeIf { it.isNotEmpty() },
                            outfit = outfit.trim().takeIf { it.isNotEmpty() },
                        )
                    )
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(16.dp).width(16.dp),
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
private fun FarVenueWarning(km: Double, onClear: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.size(18.dp).padding(top = 1.dp),
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "This venue is ${com.weressobach.app.util.formatKmRough(km)} from your trip location.",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Text(
                        text = "The address probably geocoded into the wrong city. " +
                            "Clear the venue to keep this event off the map.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
            TextButton(
                onClick = onClear,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    Icons.Filled.Delete,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "Remove venue from this event",
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

private fun isValidIsoDate(s: String): Boolean {
    if (s.length != 10) return false
    if (s[4] != '-' || s[7] != '-') return false
    val y = s.substring(0, 4).toIntOrNull() ?: return false
    val m = s.substring(5, 7).toIntOrNull() ?: return false
    val d = s.substring(8, 10).toIntOrNull() ?: return false
    return y in 2000..2100 && m in 1..12 && d in 1..31
}
