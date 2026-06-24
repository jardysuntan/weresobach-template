package com.weressobach.app.ui.screens.admin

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
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.weressobach.app.data.BridgeClient
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.golf_admin.GolfAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.GolfGameMode
import com.weressobach.app.model.GolfRound
import com.weressobach.app.model.User
import com.weressobach.app.model.Venue
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

/**
 * Admin screen for configuring golf: courses (venues), rounds, and pairings.
 * Three sections switchable via a segmented selector at the top.
 */
@Composable
fun GolfEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val adminRepo = remember(repository) { GolfAdminRepository(repository) }
    var section by remember { mutableStateOf(GolfSection.Courses) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Golf",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        SectionSelector(current = section, onSelect = { section = it })

        when (section) {
            GolfSection.Courses -> CoursesSection(
                config = config,
                adminRepo = adminRepo,
                repository = repository,
            )
            GolfSection.Rounds -> RoundsSection(
                config = config,
                adminRepo = adminRepo,
                repository = repository,
            )
            GolfSection.Pairings -> PairingsSection(
                config = config,
                adminRepo = adminRepo,
            )
        }
    }
}

private enum class GolfSection(val label: String) {
    Courses("Courses"),
    Rounds("Rounds"),
    Pairings("Pairings"),
}

@Composable
private fun SectionSelector(
    current: GolfSection,
    onSelect: (GolfSection) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GolfSection.entries.forEach { s ->
            val selected = s == current
            OutlinedButton(
                onClick = { onSelect(s) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.small,
                colors = if (selected) {
                    androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
                }
            ) {
                Text(s.label, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Courses section
// ═══════════════════════════════════════════════════════════════════════

@Composable
private fun CoursesSection(
    config: AppConfig,
    adminRepo: GolfAdminRepository,
    repository: ConfigRepository,
) {
    val scope = rememberCoroutineScope()
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Venue?>(null) }
    var confirmDelete by remember { mutableStateOf<Venue?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    // Only show actual golf courses — the Venues editor handles bars,
    // restaurants, hotels, etc. Mixing them in here was confusing.
    val courses = config.venues
        .filter { it.type == "golf" }
        .sortedBy { it.name }

    Button(
        onClick = { editing = null; showForm = true },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Add course")
    }

    if (courses.isEmpty()) {
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "No courses yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Add a course before scheduling rounds.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        courses.forEach { v ->
            AppCard(onClick = { editing = v; showForm = true }) {
                Column(Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Rounded.GolfCourse,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = v.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (!v.address.isNullOrBlank()) {
                                Text(
                                    text = v.address,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!v.holeByHoleUrl.isNullOrBlank()) {
                                Text(
                                    text = "Hole-by-hole: ${v.holeByHoleUrl}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { confirmDelete = v }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (errorMsg != null) {
        Text(
            text = errorMsg!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }

    if (showForm) {
        val tripLocation = config.tripMeta.location.takeIf { it.isNotBlank() }
        AddOrEditCourseDialog(
            initial = editing,
            tripLocationHint = tripLocation,
            bridgeClient = AppDependencies.bridgeClient,
            submitting = submitting,
            onDismiss = { if (!submitting) { showForm = false; editing = null; errorMsg = null } },
            onSaveLookup = { found, holeByHoleUrl ->
                submitting = true
                errorMsg = null
                scope.launch {
                    val tripId = repository.getCurrentTripId()
                    if (tripId == null) {
                        errorMsg = "No trip selected"
                        submitting = false
                        return@launch
                    }
                    val result = adminRepo.addCourseWithTees(
                        tripId = tripId,
                        canonicalName = found.canonicalName,
                        address = found.address,
                        latitude = found.latitude,
                        longitude = found.longitude,
                        holeByHoleUrl = holeByHoleUrl,
                        tees = found.tees.map { t ->
                            GolfAdminRepository.TeeUpsert(
                                color = t.color,
                                courseRating = t.courseRating,
                                slope = t.slope,
                                pars = t.pars,
                                strokeIndices = t.strokeIndices,
                            )
                        },
                    )
                    submitting = false
                    result.fold(
                        onSuccess = { showForm = false; editing = null },
                        onFailure = { errorMsg = it.message ?: "Failed to save course" },
                    )
                }
            },
            onSaveManual = { name, address, hbh ->
                submitting = true
                errorMsg = null
                scope.launch {
                    val tripId = repository.getCurrentTripId()
                    if (tripId == null) {
                        errorMsg = "No trip selected"
                        submitting = false
                        return@launch
                    }
                    val result = if (editing == null) {
                        adminRepo.addVenue(tripId, name, address, hbh)
                    } else {
                        adminRepo.updateVenue(
                            editing!!.copy(
                                name = name,
                                address = address?.ifBlank { null },
                                holeByHoleUrl = hbh?.ifBlank { null },
                            )
                        )
                    }
                    submitting = false
                    result.fold(
                        onSuccess = { showForm = false; editing = null },
                        onFailure = { errorMsg = it.message ?: "Failed to save course" },
                    )
                }
            },
        )
    }

    confirmDelete?.let { v ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete course?") },
            text = { Text("Remove \"${v.name}\"? Rounds pointing to this course will still exist but won't have a venue.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val result = adminRepo.deleteVenue(v.id)
                        result.onFailure { errorMsg = it.message ?: "Delete failed" }
                        confirmDelete = null
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            }
        )
    }
}

/**
 * Two-mode dialog:
 *
 *  - Add (initial == null): runs a course lookup against the bridge so the
 *    new venue gets canonical name, address, lat/lng, AND the par/SI grid
 *    that the scorecard needs. Falls back to a manual form if the lookup
 *    returns nothing.
 *  - Edit (initial != null): no lookup, just name/address/HBH URL — same
 *    fields the old single-step form supported. Re-running the lookup on
 *    edit would risk overwriting tees the host has been scoring against.
 */
@Composable
private fun AddOrEditCourseDialog(
    initial: Venue?,
    tripLocationHint: String?,
    bridgeClient: BridgeClient,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSaveLookup: (BridgeClient.GolfLookupResult.Found, holeByHoleUrl: String?) -> Unit,
    onSaveManual: (name: String, address: String?, holeByHoleUrl: String?) -> Unit,
) {
    if (initial != null) {
        EditCourseDialog(
            initial = initial,
            submitting = submitting,
            onDismiss = onDismiss,
            onSave = onSaveManual,
        )
        return
    }
    AddCourseDialog(
        tripLocationHint = tripLocationHint,
        bridgeClient = bridgeClient,
        submitting = submitting,
        onDismiss = onDismiss,
        onSaveLookup = onSaveLookup,
        onSaveManual = onSaveManual,
    )
}

@Composable
private fun AddCourseDialog(
    tripLocationHint: String?,
    bridgeClient: BridgeClient,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSaveLookup: (BridgeClient.GolfLookupResult.Found, holeByHoleUrl: String?) -> Unit,
    onSaveManual: (name: String, address: String?, holeByHoleUrl: String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var city by remember { mutableStateOf(tripLocationHint.orEmpty()) }
    var hbh by remember { mutableStateOf("") }
    var looking by remember { mutableStateOf(false) }
    var lookupResult by remember { mutableStateOf<BridgeClient.GolfLookupResult?>(null) }
    var manualMode by remember { mutableStateOf(false) }
    var manualAddress by remember { mutableStateOf("") }
    var localErr by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (manualMode) "Add course (manual)" else "Add course") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (!manualMode) {
                    Text(
                        "We'll look up tee data + par/SI from golfcourseapi.com " +
                            "so the scorecard works out of the box.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; localErr = null; lookupResult = null },
                    label = { Text("Course name") },
                    singleLine = true,
                    enabled = !looking && !submitting,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = {
                        ClearTrailingIcon(name) { name = ""; localErr = null; lookupResult = null }
                    },
                )
                if (!manualMode) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it; lookupResult = null },
                        label = { Text("City (optional, helps the lookup)") },
                        singleLine = true,
                        enabled = !looking && !submitting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = { ClearTrailingIcon(city) { city = ""; lookupResult = null } },
                    )
                }
                OutlinedTextField(
                    value = hbh,
                    onValueChange = { hbh = it },
                    label = { Text("Hole-by-hole URL (optional)") },
                    singleLine = true,
                    enabled = !looking && !submitting,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(hbh) { hbh = "" } },
                )
                if (manualMode) {
                    OutlinedTextField(
                        value = manualAddress,
                        onValueChange = { manualAddress = it },
                        label = { Text("Address (optional)") },
                        singleLine = true,
                        enabled = !submitting,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = { ClearTrailingIcon(manualAddress) { manualAddress = "" } },
                    )
                }

                if (looking) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Looking up tee data…", style = MaterialTheme.typography.bodySmall)
                    }
                }
                lookupResult?.let { r ->
                    when (r) {
                        is BridgeClient.GolfLookupResult.Found -> FoundPreview(r)
                        is BridgeClient.GolfLookupResult.NotFound -> Text(
                            "Couldn't find a match on golfcourseapi.com. " +
                                "Tap \"Save manually\" to add the course by name only " +
                                "(scorecard will use editable par mode).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                        is BridgeClient.GolfLookupResult.Error -> Text(
                            "Lookup failed: ${r.message}. You can still save manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }

                if (localErr != null) {
                    Text(
                        text = localErr!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            val found = lookupResult as? BridgeClient.GolfLookupResult.Found
            when {
                // Path A: lookup succeeded — Save with tees
                found != null -> TextButton(
                    enabled = !submitting,
                    onClick = { onSaveLookup(found, hbh.trim().ifBlank { null }) },
                ) {
                    if (submitting) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save course + ${found.tees.size} tee${if (found.tees.size == 1) "" else "s"}")
                }
                // Path B: manual mode — Save without tees
                manualMode -> TextButton(
                    enabled = !submitting && name.isNotBlank(),
                    onClick = {
                        if (name.isBlank()) localErr = "Course name required"
                        else onSaveManual(
                            name.trim(),
                            manualAddress.trim().ifBlank { null },
                            hbh.trim().ifBlank { null },
                        )
                    },
                ) {
                    if (submitting) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save manually")
                }
                // Path C: no lookup yet — run it
                else -> TextButton(
                    enabled = !looking && !submitting && name.isNotBlank(),
                    onClick = {
                        if (name.isBlank()) {
                            localErr = "Course name required"
                            return@TextButton
                        }
                        looking = true
                        localErr = null
                        scope.launch {
                            val res = bridgeClient.lookupGolfCourse(name.trim(), city.trim().ifBlank { null })
                            looking = false
                            lookupResult = res
                        }
                    },
                ) { Text("Look up") }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!manualMode && lookupResult !is BridgeClient.GolfLookupResult.Found) {
                    TextButton(
                        enabled = !looking && !submitting,
                        onClick = { manualMode = true; lookupResult = null },
                    ) { Text("Skip lookup") }
                }
                TextButton(enabled = !submitting, onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}

@Composable
private fun FoundPreview(found: BridgeClient.GolfLookupResult.Found) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(found.canonicalName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (!found.address.isNullOrBlank()) {
            Text(
                found.address,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (found.tees.isEmpty()) {
            Text(
                "No tee data returned — scorecard will use editable par mode.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            Text(
                "Tees: " + found.tees.joinToString(", ") { tee ->
                    val par = tee.pars.sum()
                    val slope = tee.slope?.let { " · slope $it" }.orEmpty()
                    "${tee.color} (par $par$slope)"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        if (found.alternatives.isNotEmpty()) {
            Text(
                "Other possible matches: " + found.alternatives.joinToString(", ") {
                    it.canonicalName + (it.city?.let { c -> " ($c)" } ?: "")
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EditCourseDialog(
    initial: Venue,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String?, holeByHoleUrl: String?) -> Unit,
) {
    var name by remember { mutableStateOf(initial.name) }
    var address by remember { mutableStateOf(initial.address.orEmpty()) }
    var hbh by remember { mutableStateOf(initial.holeByHoleUrl.orEmpty()) }
    var localErr by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit course") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; localErr = null },
                    label = { Text("Course name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(name) { name = ""; localErr = null } },
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(address) { address = "" } },
                )
                OutlinedTextField(
                    value = hbh,
                    onValueChange = { hbh = it },
                    label = { Text("Hole-by-hole URL (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(hbh) { hbh = "" } },
                )
                if (localErr != null) {
                    Text(
                        text = localErr!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = {
                    if (name.isBlank()) localErr = "Course name required"
                    else onSave(name.trim(), address.trim().ifBlank { null }, hbh.trim().ifBlank { null })
                }
            ) {
                if (submitting) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ═══════════════════════════════════════════════════════════════════════
// Rounds section
// ═══════════════════════════════════════════════════════════════════════

@Composable
private fun RoundsSection(
    config: AppConfig,
    adminRepo: GolfAdminRepository,
    repository: ConfigRepository,
) {
    val scope = rememberCoroutineScope()
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<GolfRound?>(null) }
    var confirmDelete by remember { mutableStateOf<GolfRound?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    val rounds = config.golfRounds.sortedBy { it.date + (it.teeTime ?: "") }

    if (config.venues.isEmpty()) {
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "Add a course first",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Switch to the Courses tab above and add at least one course before scheduling rounds.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    Button(
        onClick = { editing = null; showForm = true },
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text("Add round")
    }

    if (rounds.isEmpty()) {
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "No rounds scheduled",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    } else {
        rounds.forEachIndexed { idx, round ->
            val venue = config.venues.firstOrNull { it.id == round.venueId }
            AppCard(onClick = { editing = round; showForm = true }) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "Round ${idx + 1}: ${venue?.name ?: "(no course)"}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            val mode = GolfGameMode.parse(round.gameMode)
                            Text(
                                text = buildString {
                                    append(round.date)
                                    if (!round.teeTime.isNullOrBlank()) append(" • ${round.teeTime}")
                                    append(" • ${mode.label}")
                                    if (!round.format.isNullOrBlank() &&
                                        round.format.trim().lowercase() != mode.label.lowercase()) {
                                        append(" • ${round.format}")
                                    }
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (!round.dressCode.isNullOrBlank()) {
                                Text(
                                    text = "Dress: ${round.dressCode}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        IconButton(onClick = { confirmDelete = round }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete",
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (errorMsg != null) {
        Text(
            text = errorMsg!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium
        )
    }

    if (showForm) {
        RoundFormDialog(
            initial = editing,
            venues = config.venues,
            tripStartDate = config.tripMeta.startDate.ifBlank { "2026-05-27" },
            tripDefaultMode = GolfGameMode.parse(config.tripMeta.defaultGolfGameMode),
            submitting = submitting,
            onDismiss = { if (!submitting) { showForm = false; editing = null; errorMsg = null } },
            onSave = { venueId, date, teeTime, format, notes, dressCode, gameMode, gameConfig ->
                submitting = true
                errorMsg = null
                scope.launch {
                    val tripId = repository.getCurrentTripId()
                    if (tripId == null) {
                        errorMsg = "No trip selected"
                        submitting = false
                        return@launch
                    }
                    val result = if (editing == null) {
                        adminRepo.addRound(
                            tripId, venueId, date, teeTime, format, notes, dressCode,
                            gameMode = gameMode.storage,
                            gameConfig = gameConfig,
                        )
                    } else {
                        adminRepo.updateRound(
                            editing!!.copy(
                                venueId = venueId,
                                date = date,
                                teeTime = teeTime?.ifBlank { null },
                                format = format?.ifBlank { null },
                                notes = notes?.ifBlank { null },
                                dressCode = dressCode?.ifBlank { null },
                                gameMode = gameMode.storage,
                                gameConfig = gameConfig,
                            )
                        )
                    }
                    submitting = false
                    result.fold(
                        onSuccess = { showForm = false; editing = null },
                        onFailure = { errorMsg = it.message ?: "Failed to save round" },
                    )
                }
            },
        )
    }

    confirmDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            title = { Text("Delete round?") },
            text = { Text("Remove the round on ${r.date}?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        val result = adminRepo.deleteRound(r.id)
                        result.onFailure { errorMsg = it.message ?: "Delete failed" }
                        confirmDelete = null
                    }
                }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text("Cancel") }
            }
        )
    }
}

private val FORMATS = listOf("Scramble", "Stroke", "Match", "Best Ball")

@Composable
private fun RoundFormDialog(
    initial: GolfRound?,
    venues: List<Venue>,
    tripStartDate: String,
    tripDefaultMode: GolfGameMode,
    submitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        venueId: String,
        date: String,
        teeTime: String?,
        format: String?,
        notes: String?,
        dressCode: String?,
        gameMode: GolfGameMode,
        gameConfig: Map<String, String>,
    ) -> Unit,
) {
    val startParsed = remember(tripStartDate) { parseIso(tripStartDate) ?: Triple(5, 27, 2026) }
    val initialParsed = remember(initial) {
        initial?.date?.let { parseIso(it) } ?: startParsed
    }

    var venueId by remember { mutableStateOf(initial?.venueId ?: venues.firstOrNull()?.id ?: "") }
    var month by remember { mutableStateOf(initialParsed.first) }
    var day by remember { mutableStateOf(initialParsed.second) }
    var year by remember { mutableStateOf(initialParsed.third) }

    val initialTime = remember(initial) { parseTime(initial?.teeTime) ?: Triple(9, 0, "AM") }
    var hour by remember { mutableStateOf(initialTime.first) }
    var minute by remember { mutableStateOf(initialTime.second) }
    var meridiem by remember { mutableStateOf(initialTime.third) }

    // gameMode: when adding, seed from the trip's default; when editing,
    // honor whatever the round already has.
    var gameMode by remember(initial) {
        mutableStateOf(
            if (initial == null) tripDefaultMode
            else GolfGameMode.parse(initial.gameMode)
        )
    }
    var gameConfig by remember(initial) {
        mutableStateOf(initial?.gameConfig ?: emptyMap())
    }

    var format by remember { mutableStateOf(initial?.format.orEmpty()) }
    var notes by remember { mutableStateOf(initial?.notes.orEmpty()) }
    var dressCode by remember { mutableStateOf(initial?.dressCode.orEmpty()) }
    var localErr by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add round" else "Edit round") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // Course dropdown
                VenueDropdown(
                    venues = venues,
                    selectedId = venueId,
                    onSelect = { venueId = it },
                )

                // Date
                DateField(
                    label = "Date",
                    month = month, day = day, year = year,
                    onChange = { m, d, y -> month = m; day = d; year = y },
                )

                // Tee time
                TimeField(
                    label = "Tee time",
                    hour = hour, minute = minute, meridiem = meridiem,
                    onChange = { h, mi, me -> hour = h; minute = mi; meridiem = me },
                )

                // Game mode (structured) — drives scoring + per-mode fields below.
                GameModeDropdown(
                    current = gameMode,
                    onChange = { gameMode = it },
                )

                // Mode-specific tuning. Each mode renders its own inputs and
                // mutates the gameConfig map.
                GameModeConfigFields(
                    mode = gameMode,
                    config = gameConfig,
                    onChange = { gameConfig = it },
                )

                // Free-text format (legacy / human-readable). Stays useful as
                // a "shotgun start, alternate-shot Friday only" note.
                FormatDropdown(
                    current = format,
                    onChange = { format = it },
                )

                OutlinedTextField(
                    value = dressCode,
                    onValueChange = { dressCode = it },
                    label = { Text("Dress code (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(dressCode) { dressCode = "" } },
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(notes) { notes = "" } },
                )

                if (localErr != null) {
                    Text(
                        text = localErr!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !submitting,
                onClick = {
                    when {
                        venueId.isBlank() -> localErr = "Pick a course"
                        else -> {
                            val iso = toIso(month, day, year)
                            val time = to24h(hour, minute, meridiem)
                            onSave(
                                venueId,
                                iso,
                                time,
                                format.trim().ifBlank { null },
                                notes.trim().ifBlank { null },
                                dressCode.trim().ifBlank { null },
                                gameMode,
                                gameConfig.filterValues { it.isNotBlank() },
                            )
                        }
                    }
                }
            ) {
                if (submitting) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !submitting, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun GameModeDropdown(
    current: GolfGameMode,
    onChange: (GolfGameMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text(
            text = "Game mode",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedTextField(
                value = current.label,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true },
                shape = MaterialTheme.shapes.small,
                trailingIcon = {
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.clickable { expanded = true }
                    )
                },
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                GolfGameMode.entries.forEach { mode ->
                    DropdownMenuItem(
                        text = { Text(mode.label) },
                        onClick = {
                            onChange(mode)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

/**
 * Renders the mode-specific config rows. Stroke play and Vegas have nothing
 * to tune today; match play picks team vs individual; scramble has two CSV
 * fields for mulligans and must-use-shots.
 */
@Composable
private fun GameModeConfigFields(
    mode: GolfGameMode,
    config: Map<String, String>,
    onChange: (Map<String, String>) -> Unit,
) {
    when (mode) {
        GolfGameMode.STROKE_PLAY -> {
            Text(
                text = "Standard individual scoring — no extra setup.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        GolfGameMode.MATCH_PLAY -> {
            val teamFormat = config["teamFormat"] ?: "teams"
            Text(
                text = "Pairings (set on the Pairings tab) become the teams. " +
                       "Per-player stroke advantages live on each crew member's handicap.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("teams" to "Teams", "individual" to "Individual").forEach { (key, label) ->
                    val selected = key == teamFormat
                    OutlinedButton(
                        onClick = { onChange(config + ("teamFormat" to key)) },
                        modifier = Modifier.weight(1f),
                        shape = MaterialTheme.shapes.small,
                        colors = if (selected) {
                            androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            )
                        } else {
                            androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
                        }
                    ) { Text(label, style = MaterialTheme.typography.labelLarge) }
                }
            }
        }

        GolfGameMode.SCRAMBLE -> {
            Text(
                text = "Each group plays one ball from the best shot. " +
                       "Use the fields below to layer in handicapping rules.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = config["mulligansPerHole"].orEmpty(),
                onValueChange = { onChange(config + ("mulligansPerHole" to it)) },
                label = { Text("Mulligans per hole (CSV: playerId:count)") },
                placeholder = { Text("e.g. daniel-id:1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                trailingIcon = {
                    ClearTrailingIcon(config["mulligansPerHole"].orEmpty()) {
                        onChange(config + ("mulligansPerHole" to ""))
                    }
                },
            )
            OutlinedTextField(
                value = config["mustUseFromPlayers"].orEmpty(),
                onValueChange = { onChange(config + ("mustUseFromPlayers" to it)) },
                label = { Text("Must use N shots per hole from (CSV: playerId:N)") },
                placeholder = { Text("e.g. yc-id:1,julian-id:1") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                trailingIcon = {
                    ClearTrailingIcon(config["mustUseFromPlayers"].orEmpty()) {
                        onChange(config + ("mustUseFromPlayers" to ""))
                    }
                },
            )
        }

        GolfGameMode.FOUR_BALL -> {
            Text(
                text = "2v2 (a.k.a. best ball) — each player plays their own " +
                       "ball; the team's score per hole is the best of the two " +
                       "partners. Configure teams on the Pairings tab.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        GolfGameMode.ALTERNATE_SHOT -> {
            Text(
                text = "2v2 (a.k.a. foursomes) — one ball per team, partners " +
                       "alternate shots. Convention: whoever tees off on odd " +
                       "holes also putts on even holes. Configure teams on the " +
                       "Pairings tab.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        GolfGameMode.VEGAS -> {
            Text(
                text = "2v2 team game — pair scores form a 2-digit number (low " +
                       "first); team difference per hole is the point swing. " +
                       "Set the two teams on the Pairings tab.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VenueDropdown(
    venues: List<Venue>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = venues.firstOrNull { it.id == selectedId }

    Column {
        Text(
            text = "Course",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedTextField(
                value = selected?.name ?: "(pick a course)",
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true },
                shape = MaterialTheme.shapes.small,
                trailingIcon = {
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.clickable { expanded = true }
                    )
                },
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                venues.forEach { v ->
                    DropdownMenuItem(
                        text = { Text(v.name) },
                        onClick = {
                            onSelect(v.id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun FormatDropdown(
    current: String,
    onChange: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    Column {
        Text(
            text = "Format",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedTextField(
            value = current,
            onValueChange = onChange,
            singleLine = true,
            placeholder = { Text("Scramble / Stroke / Match / Best Ball") },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            trailingIcon = {
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.clickable { expanded = true }
                )
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            FORMATS.forEach { f ->
                DropdownMenuItem(
                    text = { Text(f) },
                    onClick = {
                        onChange(f)
                        expanded = false
                    },
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Pairings section
// ═══════════════════════════════════════════════════════════════════════

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PairingsSection(
    config: AppConfig,
    adminRepo: GolfAdminRepository,
) {
    val scope = rememberCoroutineScope()
    var selectedRoundId by remember(config.golfRounds) {
        mutableStateOf(config.golfRounds.firstOrNull()?.id ?: "")
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var successMsg by remember { mutableStateOf<String?>(null) }

    val rounds = config.golfRounds.sortedBy { it.date + (it.teeTime ?: "") }
    val selectedRound = rounds.firstOrNull { it.id == selectedRoundId }
    val golferGuests = config.guests.filter { it.isGolfer || it.handicap != null }
        .ifEmpty { config.guests }

    if (rounds.isEmpty()) {
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "Add a round first",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Switch to the Rounds tab to schedule at least one round.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }
    if (golferGuests.size < 2) {
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    text = "Need at least 2 crew members",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Have an admin add crew members before setting pairings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    // Round picker
    RoundPicker(
        rounds = rounds,
        venues = config.venues,
        selectedId = selectedRoundId,
        onSelect = { selectedRoundId = it },
    )

    if (selectedRound == null) return

    // Assignments map: guestId -> groupIndex (0..3) or null for unassigned.
    // Start from saved pairings on the round.
    val initialAssignments: Map<String, Int?> = remember(selectedRound.id, selectedRound.pairings) {
        val m = mutableMapOf<String, Int?>()
        golferGuests.forEach { g -> m[g.id] = null }
        selectedRound.pairings.forEachIndexed { groupIdx, group ->
            group.forEach { id -> m[id] = groupIdx }
        }
        m
    }
    var assignments by remember(selectedRound.id) { mutableStateOf(initialAssignments) }

    // Summary card
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "Current pairings",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            val groupsList = assignmentsToGroups(assignments)
            if (groupsList.isEmpty()) {
                Text(
                    text = "No one assigned yet — tap crew chips below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                groupsList.forEachIndexed { idx, ids ->
                    val names = ids.mapNotNull { id ->
                        golferGuests.firstOrNull { it.id == id }?.displayName()
                    }.joinToString(", ")
                    Text(
                        text = "Group ${idx + 1}: $names",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 2.dp),
                    )
                }
                val unassigned = assignments.filter { it.value == null }.keys
                    .mapNotNull { id -> golferGuests.firstOrNull { it.id == id }?.displayName() }
                if (unassigned.isNotEmpty()) {
                    Text(
                        text = "Unassigned: ${unassigned.joinToString(", ")}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    // Chip grid — tap to cycle
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "Tap a chip to cycle: Unassigned → Group 1 → 2 → 3 → 4",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                golferGuests.forEach { g ->
                    val group = assignments[g.id]
                    val label = when (group) {
                        null -> g.displayName()
                        else -> "${g.displayName()} • G${group + 1}"
                    }
                    AppChip(
                        label = label,
                        selected = group != null,
                        onClick = {
                            val next = when (group) {
                                null -> 0
                                3 -> null  // after Group 4, back to unassigned
                                else -> group + 1
                            }
                            assignments = assignments.toMutableMap().apply { put(g.id, next) }
                        },
                    )
                }
            }
        }
    }

    if (errorMsg != null) {
        Text(
            text = errorMsg!!,
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodyMedium,
        )
    }
    if (successMsg != null) {
        Text(
            text = successMsg!!,
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.bodyMedium,
        )
    }

    Button(
        onClick = {
            saving = true
            errorMsg = null
            successMsg = null
            scope.launch {
                val pairings = assignmentsToGroups(assignments)
                val result = adminRepo.setPairings(selectedRound.id, pairings)
                saving = false
                result.fold(
                    onSuccess = { successMsg = "Pairings saved" },
                    onFailure = { errorMsg = it.message ?: "Failed to save pairings" },
                )
            }
        },
        enabled = !saving,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.small,
    ) {
        if (saving) {
            CircularProgressIndicator(
                Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.onPrimary,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text("Save pairings")
    }
}

@Composable
private fun RoundPicker(
    rounds: List<GolfRound>,
    venues: List<Venue>,
    selectedId: String,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = rounds.firstOrNull { it.id == selectedId }
    val label = if (selected != null) {
        val venue = venues.firstOrNull { it.id == selected.venueId }
        "${venue?.name ?: "(no course)"} — ${selected.date}"
    } else "(pick a round)"

    Column {
        Text(
            text = "Round",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Box {
            OutlinedTextField(
                value = label,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = true },
                shape = MaterialTheme.shapes.small,
                trailingIcon = {
                    Icon(
                        Icons.Default.ArrowDropDown,
                        contentDescription = null,
                        modifier = Modifier.clickable { expanded = true }
                    )
                },
            )
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
            ) {
                rounds.forEachIndexed { idx, r ->
                    val venue = venues.firstOrNull { it.id == r.venueId }
                    DropdownMenuItem(
                        text = { Text("Round ${idx + 1}: ${venue?.name ?: "(no course)"} — ${r.date}") },
                        onClick = {
                            onSelect(r.id)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

private fun assignmentsToGroups(assignments: Map<String, Int?>): List<List<String>> {
    val byGroup = (0..3).map { idx ->
        assignments.filter { it.value == idx }.keys.toList()
    }
    // Trim trailing empty groups (don't save empty groups past the last non-empty).
    val lastNonEmpty = byGroup.indexOfLast { it.isNotEmpty() }
    return if (lastNonEmpty < 0) emptyList() else byGroup.take(lastNonEmpty + 1)
}

private fun User.displayName(): String = nickname ?: name

// ═══════════════════════════════════════════════════════════════════════
// Date + time pickers (common-code only, patterned after CreateTripScreen)
// ═══════════════════════════════════════════════════════════════════════

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)
private val MONTHS_SHORT = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
)

private fun daysInMonth(month: Int, year: Int): Int = when (month) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
    else -> 31
}

private fun toIso(month: Int, day: Int, year: Int): String {
    val mm = month.toString().padStart(2, '0')
    val dd = day.toString().padStart(2, '0')
    return "$year-$mm-$dd"
}

private fun parseIso(s: String?): Triple<Int, Int, Int>? {
    if (s.isNullOrBlank()) return null
    val parts = s.split("-")
    if (parts.size != 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    return Triple(m, d, y)
}

private fun formatDisplay(month: Int, day: Int, year: Int): String =
    "${MONTHS_SHORT[month - 1]} $day, $year"

private fun to24h(hour12: Int, minute: Int, meridiem: String): String {
    val h24 = when {
        meridiem == "AM" && hour12 == 12 -> 0
        meridiem == "PM" && hour12 == 12 -> 12
        meridiem == "PM" -> hour12 + 12
        else -> hour12
    }
    val hh = h24.toString().padStart(2, '0')
    val mm = minute.toString().padStart(2, '0')
    return "$hh:$mm"
}

private fun parseTime(time: String?): Triple<Int, Int, String>? {
    if (time.isNullOrBlank()) return null
    val parts = time.split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].take(2).toIntOrNull() ?: return null
    val meridiem = if (h >= 12) "PM" else "AM"
    val h12 = when {
        h == 0 -> 12
        h > 12 -> h - 12
        else -> h
    }
    return Triple(h12, m, meridiem)
}

@Composable
private fun DateField(
    label: String,
    month: Int,
    day: Int,
    year: Int,
    onChange: (month: Int, day: Int, year: Int) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showPicker = true },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Icon(
                Icons.Outlined.CalendarMonth,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatDisplay(month, day, year),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    if (showPicker) {
        DatePickerDialogImpl(
            initialMonth = month,
            initialDay = day,
            initialYear = year,
            onDismiss = { showPicker = false },
            onConfirm = { m, d, y ->
                onChange(m, d, y)
                showPicker = false
            },
        )
    }
}

@Composable
private fun DatePickerDialogImpl(
    initialMonth: Int,
    initialDay: Int,
    initialYear: Int,
    onDismiss: () -> Unit,
    onConfirm: (month: Int, day: Int, year: Int) -> Unit,
) {
    var m by remember { mutableStateOf(initialMonth) }
    var d by remember { mutableStateOf(initialDay) }
    var y by remember { mutableStateOf(initialYear) }

    val maxDay = daysInMonth(m, y)
    if (d > maxDay) d = maxDay

    val currentYear = 2026
    val years = (currentYear..currentYear + 4).toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = formatDisplay(m, d, y),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownPicker(
                        label = "Month",
                        options = MONTHS,
                        selectedIndex = m - 1,
                        onSelect = { m = it + 1 },
                        modifier = Modifier.weight(1.5f),
                    )
                    DropdownPicker(
                        label = "Day",
                        options = (1..maxDay).map { it.toString() },
                        selectedIndex = d - 1,
                        onSelect = { d = it + 1 },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "Year",
                        options = years.map { it.toString() },
                        selectedIndex = years.indexOf(y).coerceAtLeast(0),
                        onSelect = { y = years[it] },
                        modifier = Modifier.weight(1.2f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(m, d, y) }) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun TimeField(
    label: String,
    hour: Int,
    minute: Int,
    meridiem: String,
    onChange: (hour: Int, minute: Int, meridiem: String) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }

    val mm = minute.toString().padStart(2, '0')
    val display = "$hour:$mm $meridiem"

    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showPicker = true },
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text(
                text = display,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
            )
        }
    }

    if (showPicker) {
        TimePickerDialogImpl(
            initialHour = hour,
            initialMinute = minute,
            initialMeridiem = meridiem,
            onDismiss = { showPicker = false },
            onConfirm = { h, mi, me ->
                onChange(h, mi, me)
                showPicker = false
            },
        )
    }
}

@Composable
private fun TimePickerDialogImpl(
    initialHour: Int,
    initialMinute: Int,
    initialMeridiem: String,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int, meridiem: String) -> Unit,
) {
    var h by remember { mutableStateOf(initialHour) }
    var mi by remember { mutableStateOf(initialMinute) }
    var me by remember { mutableStateOf(initialMeridiem) }

    val hours = (1..12).toList()
    val minutes = listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55)
    val periods = listOf("AM", "PM")

    // Snap minute to nearest 5 if it's not in the list
    if (mi !in minutes) mi = minutes.minByOrNull { kotlin.math.abs(it - mi) } ?: 0

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select tee time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$h:${mi.toString().padStart(2, '0')} $me",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownPicker(
                        label = "Hour",
                        options = hours.map { it.toString() },
                        selectedIndex = hours.indexOf(h).coerceAtLeast(0),
                        onSelect = { h = hours[it] },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "Min",
                        options = minutes.map { it.toString().padStart(2, '0') },
                        selectedIndex = minutes.indexOf(mi).coerceAtLeast(0),
                        onSelect = { mi = minutes[it] },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "AM/PM",
                        options = periods,
                        selectedIndex = periods.indexOf(me).coerceAtLeast(0),
                        onSelect = { me = periods[it] },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(h, mi, me) }) { Text("Done") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun DropdownPicker(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        OutlinedTextField(
            value = options.getOrElse(selectedIndex) { "" },
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            trailingIcon = {
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.clickable { expanded = true }
                )
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { idx, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    },
                )
            }
        }
    }
}
