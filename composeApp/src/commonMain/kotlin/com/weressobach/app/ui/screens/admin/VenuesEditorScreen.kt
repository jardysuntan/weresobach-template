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
import androidx.compose.material3.Switch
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
import com.weressobach.app.feature.venues_admin.VenuesAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Venue
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

private val VENUE_TYPES = listOf("restaurant", "nightclub", "dayclub", "hotel", "bar", "activity", "other")

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun VenuesEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { VenuesAdminRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }

    var showAdd by remember { mutableStateOf(false) }
    var editing: Venue? by remember { mutableStateOf(null) }
    var deleting: Venue? by remember { mutableStateOf(null) }
    var error: String? by remember { mutableStateOf(null) }
    var busy by remember { mutableStateOf(false) }

    // Filter to non-golf venues — golf venues belong to the Golf editor.
    val nonGolfVenues = config.venues.filter { it.type !in listOf("golf", "golf_course") }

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
                    Text("Venues", style = MaterialTheme.typography.displaySmall)
                    Text(
                        "${nonGolfVenues.size} venue${if (nonGolfVenues.size == 1) "" else "s"} (golf editor handles courses)",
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

            if (nonGolfVenues.isEmpty()) {
                AppCard {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No venues yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Tap Add to create your first.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                nonGolfVenues
                    .sortedBy { (it.type ?: "zzz") + it.name }
                    .forEach { v ->
                        VenueRow(
                            venue = v,
                            enabled = !busy,
                            onEdit = { editing = v },
                            onDelete = { deleting = v },
                        )
                    }
            }

            Spacer(Modifier.height(72.dp))
        }
    }

    if (showAdd && tripId != null) {
        VenueDialog(
            title = "Add venue",
            initial = null,
            busy = busy,
            onDismiss = { if (!busy) showAdd = false },
            tripLocation = config.tripMeta.location,
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.addVenue(
                        tripId = tripId, name = f.name, type = f.type,
                        address = f.address, latitude = f.latitude, longitude = f.longitude,
                        url = f.url, phone = f.phone,
                        shortlisted = f.shortlisted, selected = f.selected,
                    )
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Add failed" }
                    if (r.isSuccess) showAdd = false
                }
            },
        )
    }
    editing?.let { target ->
        VenueDialog(
            title = "Edit venue",
            initial = target,
            busy = busy,
            onDismiss = { if (!busy) editing = null },
            tripLocation = config.tripMeta.location,
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.updateVenue(
                        target.copy(
                            name = f.name, type = f.type,
                            address = f.address, latitude = f.latitude, longitude = f.longitude,
                            url = f.url, phone = f.phone,
                            shortlisted = f.shortlisted, selected = f.selected,
                        )
                    )
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Update failed" }
                    if (r.isSuccess) editing = null
                }
            },
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text("Remove ${target.name}?") },
            text = { Text("This deletes the venue. Linked events will keep working but lose the venue association.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        val r = repo.deleteVenue(target.id)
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
private fun VenueRow(venue: Venue, enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppCard(onClick = if (enabled) onEdit else null) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(venue.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = listOfNotNull(venue.type, venue.address).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (venue.shortlisted || venue.selected) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = listOfNotNull(
                            "Shortlisted".takeIf { venue.shortlisted },
                            "Selected".takeIf { venue.selected },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private data class VenueDialogFields(
    val name: String,
    val type: String,
    val address: String?,
    val latitude: Double?,
    val longitude: Double?,
    val url: String?,
    val phone: String?,
    val shortlisted: Boolean,
    val selected: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VenueDialog(
    title: String,
    initial: Venue?,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (VenueDialogFields) -> Unit,
    /** Trip's main location ("Las Vegas, NV"). Biases the autocomplete so
     *  "Carbone" prefers the Vegas branch over the NYC one. Null = no bias. */
    tripLocation: String? = null,
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var type by remember { mutableStateOf(initial?.type ?: "restaurant") }
    var address by remember { mutableStateOf(initial?.address ?: "") }
    var latStr by remember { mutableStateOf(initial?.latitude?.toString() ?: "") }
    var lngStr by remember { mutableStateOf(initial?.longitude?.toString() ?: "") }
    var url by remember { mutableStateOf(initial?.url ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var shortlisted by remember { mutableStateOf(initial?.shortlisted ?: false) }
    var selected by remember { mutableStateOf(initial?.selected ?: false) }
    var nameError: String? by remember { mutableStateOf(null) }

    // Pre-seeded search query: venue name + trip city. The user tweaks it
    // to whatever the place is actually called and gets a Mapbox dropdown
    // back — picking a suggestion fills address / lat / lng in one tap.
    val searchSeed = listOfNotNull(
        initial?.name?.takeIf { it.isNotBlank() },
        tripLocation?.takeIf { it.isNotBlank() },
    ).joinToString(", ")
    var mapsSearch by remember { mutableStateOf(searchSeed) }
    val bridgeClient = remember { com.weressobach.app.data.AppDependencies.bridgeClient }
    // Bias the autocomplete toward the trip's center. We don't have an
    // exact trip lat/lng, so use the latest geocoded venue from the trip
    // as a proximity hint when present — keeps "Carbone" picking the
    // Vegas branch instead of NYC even before the user types more.
    val proximity = remember(initial) {
        if (initial?.latitude != null && initial.longitude != null)
            initial.latitude to initial.longitude
        else null
    }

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
                    onValueChange = { name = it; if (nameError != null) nameError = null },
                    label = { Text("Name *") },
                    isError = nameError != null,
                    supportingText = nameError?.let { { Text(it) } },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(name) { name = ""; nameError = null } },
                )
                Text("Type", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    VENUE_TYPES.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                // Mapbox-backed search. Picking a suggestion fills the
                // address + lat/lng below in one tap. The text fields stay
                // editable for manual overrides.
                com.weressobach.app.ui.components.PlaceAutocompleteField(
                    value = mapsSearch,
                    onValueChange = { mapsSearch = it },
                    onPlaceSelected = { suggestion ->
                        // Prefer the full POI address; fall back to the
                        // suggestion's name for places that don't have
                        // a street address (e.g., neighborhoods).
                        if (suggestion.fullAddress.isNotBlank()) {
                            address = suggestion.fullAddress
                        }
                        if (suggestion.latitude != null) latStr = suggestion.latitude.toString()
                        if (suggestion.longitude != null) lngStr = suggestion.longitude.toString()
                        // If the venue name is blank, adopt the picked
                        // suggestion's name — saves a tap when adding a
                        // brand-new venue via search.
                        if (name.isBlank() && suggestion.name.isNotBlank()) {
                            name = suggestion.name
                            if (nameError != null) nameError = null
                        }
                        mapsSearch = suggestion.fullAddress.ifBlank { suggestion.name }
                    },
                    bridgeClient = bridgeClient,
                    label = "Find on Maps",
                    proximityLat = proximity?.first,
                    proximityLng = proximity?.second,
                    types = "poi,address,place",
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(address) { address = "" } },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latStr,
                        onValueChange = { latStr = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(latStr) { latStr = "" } },
                    )
                    OutlinedTextField(
                        value = lngStr,
                        onValueChange = { lngStr = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        trailingIcon = { ClearTrailingIcon(lngStr) { lngStr = "" } },
                    )
                }
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website / URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(url) { url = "" } },
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Phone") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(phone) { phone = "" } },
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Shortlisted", modifier = Modifier.weight(1f))
                    AppSwitch(checked = shortlisted, onCheckedChange = { shortlisted = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Selected", modifier = Modifier.weight(1f))
                    AppSwitch(checked = selected, onCheckedChange = { selected = it })
                }
            }
        },
        confirmButton = {
            Button(enabled = !busy, onClick = {
                val n = name.trim()
                if (n.isEmpty()) { nameError = "Name is required"; return@Button }
                onSave(
                    VenueDialogFields(
                        name = n, type = type,
                        address = address.trim().takeIf { it.isNotEmpty() },
                        latitude = latStr.trim().toDoubleOrNull(),
                        longitude = lngStr.trim().toDoubleOrNull(),
                        url = url.trim().takeIf { it.isNotEmpty() },
                        phone = phone.trim().takeIf { it.isNotEmpty() },
                        shortlisted = shortlisted,
                        selected = selected,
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
