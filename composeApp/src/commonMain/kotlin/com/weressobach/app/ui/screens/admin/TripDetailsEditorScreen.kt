package com.weressobach.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.trip_admin.TripAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.PlaceAutocompleteField
import com.weressobach.app.ui.safeDrawingNoIme
import kotlinx.coroutines.launch

@Composable
fun TripDetailsEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val tripRepo = remember(repository) { TripAdminRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }

    var name by remember(config) { mutableStateOf(config.tripMeta.name) }
    var tagline by remember(config) { mutableStateOf(config.tripMeta.tagline) }
    var startDate by remember(config) { mutableStateOf(config.tripMeta.startDate) }
    var endDate by remember(config) { mutableStateOf(config.tripMeta.endDate) }
    var location by remember(config) { mutableStateOf(config.tripMeta.location) }
    // Codes (join/organizer/viewer) are managed via HomeScreen's copy cards —
    // editing them from this screen was admin-only churn. We still pass the
    // current values through to patchTrip so saves don't accidentally clear
    // them server-side.
    val joinCode = config.joinCode
    val organizerCode = config.organizerCode
    val viewerCode = config.viewerCode

    var busy by remember { mutableStateOf(false) }
    var error: String? by remember { mutableStateOf(null) }
    var saved by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Trip details",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = "Edit trip name, dates, and location.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (tripId == null) {
            AppCard {
                Column(Modifier.padding(20.dp)) {
                    Text("No trip loaded", fontWeight = FontWeight.SemiBold)
                }
            }
            return@Column
        }

        SectionHeader("Identity")
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text("Trip name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { ClearTrailingIcon(name) { name = "" } },
        )
        OutlinedTextField(
            value = tagline,
            onValueChange = { tagline = it },
            label = { Text("Tagline (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = { ClearTrailingIcon(tagline) { tagline = "" } },
        )
        PlaceAutocompleteField(
            value = location,
            onValueChange = { location = it },
            onPlaceSelected = { /* lat/lng available; persist when schema lands */ },
            bridgeClient = AppDependencies.bridgeClient,
            label = "Location",
            // Trip-level location — same city/country scoping as the
            // create-trip flow so typing "Vegas" surfaces "Las Vegas, NV"
            // and skips state-name / POI / neighborhood matches.
            types = "place,locality,country",
        )

        SectionHeader("Dates")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = startDate,
                onValueChange = { startDate = it },
                label = { Text("Start (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = { ClearTrailingIcon(startDate) { startDate = "" } },
            )
            OutlinedTextField(
                value = endDate,
                onValueChange = { endDate = it },
                label = { Text("End (YYYY-MM-DD)") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                trailingIcon = { ClearTrailingIcon(endDate) { endDate = "" } },
            )
        }

        Spacer(Modifier.height(8.dp))
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (saved) Text("Saved", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = !busy,
                modifier = Modifier.weight(1f),
                onClick = {
                    busy = true; error = null; saved = false
                    scope.launch {
                        val res = tripRepo.patchTrip(
                            tripId = tripId,
                            name = name.trim(),
                            tagline = tagline.trim(),
                            startDate = startDate.trim(),
                            endDate = endDate.trim(),
                            location = location.trim(),
                            joinCode = joinCode.trim(),
                            organizerCode = organizerCode.trim(),
                            viewerCode = viewerCode.trim(),
                            showWeightChallenge = config.showWeightChallenge,
                            lastPlacePunishment = "",
                        )
                        busy = false
                        res.onSuccess { saved = true }.onFailure { error = it.message ?: "Save failed" }
                    }
                },
            ) {
                if (busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(16.dp).width(16.dp))
                else Text("Save")
            }
            TextButton(onClick = onBack, enabled = !busy) { Text("Cancel") }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Spacer(Modifier.height(4.dp))
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}
