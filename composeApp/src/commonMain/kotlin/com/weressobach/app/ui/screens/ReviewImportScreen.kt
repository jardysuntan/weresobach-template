package com.weressobach.app.ui.screens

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
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ImportCommitter
import com.weressobach.app.model.ParsedContest
import com.weressobach.app.model.ParsedEvent
import com.weressobach.app.model.ParsedGolfRound
import com.weressobach.app.model.ParsedGolfTee
import com.weressobach.app.model.ParsedGuest
import com.weressobach.app.model.ParsedHousing
import com.weressobach.app.model.ParsedSuperlative
import com.weressobach.app.model.ParsedTripData
import com.weressobach.app.model.ParsedVenue
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.util.formatKmRough
import com.weressobach.app.util.haversineKm
import com.weressobach.app.util.titleizeSlug

// Distance beyond which a venue is flagged as "looks far from the trip's main
// location." 200km cleanly catches cross-country / cross-region geocoder
// mistakes without yelling at legitimate side trips (Hoover Dam from Vegas
// is ~50km).
private const val FAR_THRESHOLD_KM = 200.0

private sealed class EditTarget {
    data class GuestT(val item: ParsedGuest) : EditTarget()
    data class VenueT(val item: ParsedVenue) : EditTarget()
    data class EventT(val item: ParsedEvent) : EditTarget()
    data class HousingT(val item: ParsedHousing) : EditTarget()
    data class GolfRoundT(val item: ParsedGolfRound) : EditTarget()
    data class GolfTeeT(val item: ParsedGolfTee) : EditTarget()
    data class ContestT(val item: ParsedContest) : EditTarget()
    data class SuperlativeT(val item: ParsedSuperlative) : EditTarget()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReviewImportScreen(
    parsed: ParsedTripData,
    providerInfo: String,
    warnings: List<String>,
    @Suppress("UNUSED_PARAMETER") tripId: String,
    @Suppress("UNUSED_PARAMETER") committer: ImportCommitter,
    onBack: () -> Unit,
    onContinueToCommit: (filteredParsed: ParsedTripData) -> Unit,
    tripLocation: String? = null,
) {
    // Mutable copies of every list so per-row edits stick across recompositions
    // without mutating the immutable `parsed` payload from the bridge.
    var guests by remember(parsed) { mutableStateOf(parsed.guests) }
    var venues by remember(parsed) { mutableStateOf(parsed.venues) }
    var events by remember(parsed) { mutableStateOf(parsed.events) }
    var housings by remember(parsed) { mutableStateOf(parsed.housings) }
    var contests by remember(parsed) { mutableStateOf(parsed.contests) }
    var superlatives by remember(parsed) { mutableStateOf(parsed.superlatives) }
    var golfRounds by remember(parsed) { mutableStateOf(parsed.golfRounds) }
    var golfTees by remember(parsed) { mutableStateOf(parsed.golfTees) }

    val included = remember { mutableStateMapOf<String, Boolean>() }
    fun key(table: String, id: String) = "$table:$id"
    fun isIncluded(table: String, id: String): Boolean = included[key(table, id)] ?: true
    fun setIncluded(table: String, id: String, value: Boolean) { included[key(table, id)] = value }

    var editing by remember { mutableStateOf<EditTarget?>(null) }

    // Geocode the trip's main location once so we can flag any venue whose
    // coords are wildly far away (Vegas trip but Din-Tai-Fung-Bangkok matched
    // in Asia, etc). Failure-silent: if the bridge is down or the location
    // string doesn't resolve, we skip the warning rather than blocking the
    // import flow.
    var tripCoords by remember(tripLocation) { mutableStateOf<Pair<Double, Double>?>(null) }
    LaunchedEffect(tripLocation) {
        val q = tripLocation?.trim().orEmpty()
        if (q.isBlank()) return@LaunchedEffect
        val result = AppDependencies.bridgeClient.geocodePlace(q, limit = 1)
        result.getOrNull()?.firstOrNull()?.let { hit ->
            val lat = hit.latitude
            val lng = hit.longitude
            if (lat != null && lng != null) tripCoords = lat to lng
        }
    }

    // Set of venue IDs whose distance from the trip's main location exceeds
    // FAR_THRESHOLD_KM, plus a per-venue distance-km map for the UI.
    val farVenueDistanceKm by remember {
        derivedStateOf {
            val coords = tripCoords ?: return@derivedStateOf emptyMap<String, Double>()
            venues.mapNotNull { v ->
                val lat = v.latitude
                val lng = v.longitude
                if (lat == null || lng == null) return@mapNotNull null
                val km = haversineKm(coords.first, coords.second, lat, lng)
                if (km > FAR_THRESHOLD_KM) v.id to km else null
            }.toMap()
        }
    }
    val farVenueIds: Set<String> = farVenueDistanceKm.keys

    fun venueLabel(venueId: String?): String? {
        if (venueId.isNullOrBlank()) return null
        val v = venues.firstOrNull { it.id == venueId }
        return v?.name ?: venueId.titleizeSlug()
    }

    fun farWarningFor(venueId: String?): String? {
        if (venueId.isNullOrBlank()) return null
        val km = farVenueDistanceKm[venueId] ?: return null
        val loc = tripLocation?.takeIf { it.isNotBlank() } ?: return "Far from trip location"
        return "${formatKmRough(km)} from $loc — looks wrong?"
    }

    var pendingFarConfirm by remember { mutableStateOf<ParsedTripData?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Review extracted data",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        Text(
            "Tap any row to edit. Uncheck to skip on commit.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Source: $providerInfo",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (warnings.isNotEmpty()) {
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Warnings (${warnings.size})", fontWeight = FontWeight.SemiBold)
                    warnings.forEach { w ->
                        Text("• $w", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }

        if (farVenueIds.isNotEmpty()) {
            // Loud red banner — the LLM importer mis-geocodes venues into
            // the wrong city or country often enough that this needs to be
            // impossible to miss before the host hits Commit. Listing the
            // venue names + per-row red-line gives the host a punch list.
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(22.dp).padding(top = 2.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${farVenueIds.size} venue(s) look far from " +
                                (tripLocation ?: "the trip's main location"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                        Text(
                            "The geocoder may have picked the wrong city or country. " +
                                "Tap the trash icon on each red row below to clear its " +
                                "coords, edit the address, or uncheck to skip before " +
                                "committing — otherwise these venues will show up in the " +
                                "wrong place on the map.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                        )
                    }
                }
            }
        }

        parsed.trip_meta?.let { meta ->
            SectionHeader("Trip metadata (not committed — edit via trip settings)")
            AppCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Name: ${meta.name ?: "—"}")
                    Text("Dates: ${meta.startDate ?: "—"} → ${meta.endDate ?: "—"}")
                    Text("Destination: ${meta.destination ?: "—"}")
                }
            }
        }

        SectionHeader("Guests (${guests.size})")
        guests.forEach { g ->
            EditableRow(
                checked = isIncluded("guests", g.id),
                onToggle = { setIncluded("guests", g.id, it) },
                onEdit = { editing = EditTarget.GuestT(g) },
                title = g.name,
                pills = listOfNotNull(
                    g.role?.takeIf { it.isNotBlank() },
                    g.nickname?.takeIf { it.isNotBlank() }?.let { "\"$it\"" },
                    g.instagram?.takeIf { it.isNotBlank() }?.let { "@$it" },
                    if (g.isGolfer == true) "⛳ Golfer" else null,
                    g.handicap?.let { "HCP $it" },
                ),
            )
        }

        SectionHeader("Venues (${venues.size})")
        venues.forEach { v ->
            val displayAddress = v.canonicalAddress ?: v.address
            val geocodeTag = when (v.geocodeStatus) {
                "ok" -> "✓ geocoded"
                "not_found" -> "⚠︎ not found"
                "error" -> "⚠︎ geocode failed"
                else -> null
            }
            val hasAddress = !v.address.isNullOrBlank() ||
                !v.canonicalAddress.isNullOrBlank() ||
                v.latitude != null
            EditableRow(
                checked = isIncluded("venues", v.id),
                onToggle = { setIncluded("venues", v.id, it) },
                onEdit = { editing = EditTarget.VenueT(v) },
                title = v.name,
                subtitle = displayAddress,
                pills = listOfNotNull(
                    v.type?.takeIf { it.isNotBlank() },
                    geocodeTag,
                ),
                warning = farWarningFor(v.id),
                // Trash icon clears the address + pin in one tap. Use when
                // the geocoder picked the wrong place and you'd rather strip
                // it than fight the autocomplete in the editor. Edit still
                // surfaces the full Maps-search field (PlaceAutocompleteField).
                onClearAddress = if (hasAddress) {
                    {
                        venues = venues.map {
                            if (it.id != v.id) it else it.copy(
                                address = null,
                                canonicalAddress = null,
                                latitude = null,
                                longitude = null,
                                placeId = null,
                                geocodeStatus = null,
                            )
                        }
                    }
                } else null,
            )
        }

        SectionHeader("Events (${events.size})")
        events.forEach { e ->
            EditableRow(
                checked = isIncluded("events", e.id),
                onToggle = { setIncluded("events", e.id, it) },
                onEdit = { editing = EditTarget.EventT(e) },
                title = e.title,
                subtitle = e.date,
                pills = listOfNotNull(
                    e.startTime?.takeIf { it.isNotBlank() },
                    e.category?.takeIf { it.isNotBlank() },
                    e.outfit?.takeIf { it.isNotBlank() }?.let { "👔 $it" },
                    if (e.anchor == true) "★ Anchor" else null,
                    venueLabel(e.venueId)?.let { "@$it" },
                ),
                warning = farWarningFor(e.venueId),
                // Unlinks the event from its venue without removing the
                // venue itself (which may still anchor other events).
                onClearAddress = if (!e.venueId.isNullOrBlank()) {
                    {
                        events = events.map {
                            if (it.id != e.id) it else it.copy(venueId = null)
                        }
                    }
                } else null,
                clearAddressLabel = "Unlink venue",
            )
        }

        SectionHeader("Housings (${housings.size})")
        housings.forEach { h ->
            EditableRow(
                checked = isIncluded("housings", h.id),
                onToggle = { setIncluded("housings", h.id, it) },
                onEdit = { editing = EditTarget.HousingT(h) },
                title = "${h.type ?: "Stay"} @ ${venueLabel(h.venueId) ?: "—"}",
                subtitle = "${h.checkIn} → ${h.checkOut}",
                pills = buildList {
                    h.amenities.forEach { add(it) }
                    if (h.rooms.isNotEmpty()) add("${h.rooms.size} room(s)")
                },
                warning = farWarningFor(h.venueId),
            )
        }

        if (contests.isNotEmpty()) {
            SectionHeader("Contests (${contests.size})")
            contests.forEach { c ->
                EditableRow(
                    checked = isIncluded("contests", c.id),
                    onToggle = { setIncluded("contests", c.id, it) },
                    onEdit = { editing = EditTarget.ContestT(c) },
                    title = c.title,
                    subtitle = c.description?.takeIf { it.isNotBlank() },
                    pills = listOfNotNull(
                        c.type?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercaseChar() },
                    ),
                )
            }
        }

        if (superlatives.isNotEmpty()) {
            SectionHeader("Superlatives (${superlatives.size})")
            superlatives.forEach { s ->
                EditableRow(
                    checked = isIncluded("superlatives", s.id),
                    onToggle = { setIncluded("superlatives", s.id, it) },
                    onEdit = { editing = EditTarget.SuperlativeT(s) },
                    title = s.question,
                    pills = emptyList(),
                )
            }
        }

        if (parsed.rpsTournaments.isNotEmpty()) {
            SectionHeader("RPS tournaments (${parsed.rpsTournaments.size})")
            parsed.rpsTournaments.forEach { r ->
                EditableRow(
                    checked = isIncluded("rps_tournaments", r.id),
                    onToggle = { setIncluded("rps_tournaments", r.id, it) },
                    onEdit = null,
                    title = r.id,
                    subtitle = if (r.participants.isEmpty()) "(participants set later)"
                    else "${r.participants.size} players",
                    pills = emptyList(),
                )
            }
        }

        if (golfRounds.isNotEmpty()) {
            SectionHeader("Golf rounds (${golfRounds.size})")
            golfRounds.forEach { r ->
                val courseLabel = r.canonicalCourseName
                    ?: venueLabel(r.venueId)
                    ?: r.venueId.titleizeSlug()
                val matchSuffix = when (r.lookupStatus) {
                    "ambiguous" -> "Multiple matches — confirm in admin"
                    "not_found" -> "No API match"
                    "error" -> "API error"
                    else -> null
                }
                EditableRow(
                    checked = isIncluded("golf_rounds", r.id),
                    onToggle = { setIncluded("golf_rounds", r.id, it) },
                    onEdit = { editing = EditTarget.GolfRoundT(r) },
                    title = courseLabel,
                    subtitle = r.date,
                    pills = listOfNotNull(
                        r.teeTime?.takeIf { it.isNotBlank() }?.let { "Tee time $it" },
                        "${r.playerIds.size} players",
                        if (r.pairings.isNotEmpty()) "${r.pairings.size} groups" else null,
                        r.format?.takeIf { it.isNotBlank() },
                        matchSuffix,
                    ),
                )
            }
        }

        if (golfTees.isNotEmpty()) {
            SectionHeader("Golf tees (${golfTees.size})")
            golfTees.forEach { t ->
                val parTotal = t.pars.sum()
                EditableRow(
                    checked = isIncluded("golf_tees", t.id),
                    onToggle = { setIncluded("golf_tees", t.id, it) },
                    onEdit = { editing = EditTarget.GolfTeeT(t) },
                    title = "${t.color} — ${venueLabel(t.venueId) ?: t.venueId.titleizeSlug()}",
                    pills = listOfNotNull(
                        if (parTotal > 0) "Par $parTotal" else null,
                        t.courseRating?.let { "CR $it" },
                        t.slope?.let { "Slope $it" },
                    ),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = {
                    val filtered = parsed.copy(
                        guests = guests.filter { isIncluded("guests", it.id) },
                        venues = venues.filter { isIncluded("venues", it.id) },
                        events = events.filter { isIncluded("events", it.id) },
                        housings = housings.filter { isIncluded("housings", it.id) },
                        contests = contests.filter { isIncluded("contests", it.id) },
                        superlatives = superlatives.filter { isIncluded("superlatives", it.id) },
                        rpsTournaments = parsed.rpsTournaments.filter {
                            isIncluded("rps_tournaments", it.id)
                        },
                        golfRounds = golfRounds.filter { isIncluded("golf_rounds", it.id) },
                        golfTees = golfTees.filter { isIncluded("golf_tees", it.id) },
                    )
                    val stillFar = filtered.venues.count { it.id in farVenueIds }
                    if (stillFar > 0) {
                        pendingFarConfirm = filtered
                    } else {
                        onContinueToCommit(filtered)
                    }
                },
            ) {
                Text("Continue")
            }
        }
    }

    pendingFarConfirm?.let { filtered ->
        val stillFarVenues = filtered.venues.filter { it.id in farVenueIds }
        AlertDialog(
            onDismissRequest = { pendingFarConfirm = null },
            title = {
                Text("${stillFarVenues.size} venue(s) look far from " +
                    (tripLocation ?: "the trip's main location"))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "These venues are still included for commit. The geocoder " +
                            "may have picked the wrong location.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    stillFarVenues.take(5).forEach { v ->
                        val km = farVenueDistanceKm[v.id]?.let { formatKmRough(it) } ?: "?"
                        Text(
                            "• ${v.name} — $km away",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                    if (stillFarVenues.size > 5) {
                        Text(
                            "…and ${stillFarVenues.size - 5} more.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val toCommit = pendingFarConfirm
                    pendingFarConfirm = null
                    if (toCommit != null) onContinueToCommit(toCommit)
                }) { Text("Commit anyway") }
            },
            dismissButton = {
                TextButton(onClick = { pendingFarConfirm = null }) { Text("Go back & fix") }
            },
        )
    }

    val target = editing
    if (target != null) {
        when (target) {
            is EditTarget.GuestT -> GuestEditDialog(target.item,
                onSave = { updated ->
                    guests = guests.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.VenueT -> VenueEditDialog(target.item,
                tripCoords = tripCoords,
                onSave = { updated ->
                    venues = venues.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.EventT -> EventEditDialog(target.item, venues,
                onSave = { updated ->
                    events = events.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.HousingT -> HousingEditDialog(target.item, venues,
                onSave = { updated ->
                    housings = housings.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.GolfRoundT -> GolfRoundEditDialog(target.item, venues,
                onSave = { updated ->
                    golfRounds = golfRounds.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.GolfTeeT -> GolfTeeEditDialog(target.item,
                onSave = { updated ->
                    golfTees = golfTees.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.ContestT -> ContestEditDialog(target.item,
                onSave = { updated ->
                    contests = contests.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
            is EditTarget.SuperlativeT -> SuperlativeEditDialog(target.item,
                onSave = { updated ->
                    superlatives = superlatives.map { if (it.id == updated.id) updated else it }
                    editing = null
                },
                onDismiss = { editing = null })
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 8.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditableRow(
    checked: Boolean,
    onToggle: (Boolean) -> Unit,
    onEdit: (() -> Unit)?,
    title: String,
    subtitle: String? = null,
    pills: List<String>,
    warning: String? = null,
    /** Tap to clear the row's address/pin (or unlink its venue). When null,
     *  the trash icon is hidden. */
    onClearAddress: (() -> Unit)? = null,
    /** Label for the clear button's accessibility / tooltip. */
    clearAddressLabel: String = "Clear address",
) {
    AppCard(
        modifier = if (onEdit != null) Modifier.clickable(onClick = onEdit) else Modifier
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = onToggle)
            Column(Modifier.weight(1f).padding(end = 4.dp)) {
                Text(title, fontWeight = FontWeight.Medium)
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!warning.isNullOrBlank()) {
                    Text(
                        "⚠ $warning",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                if (pills.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        pills.forEach { p -> AppChip(label = p) }
                    }
                }
            }
            if (onClearAddress != null) {
                IconButton(onClick = onClearAddress) {
                    Icon(
                        Icons.Outlined.LocationOff,
                        contentDescription = clearAddressLabel,
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            if (onEdit != null) {
                IconButton(onClick = onEdit) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit",
                        modifier = Modifier.size(18.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ─── Edit dialogs ────────────────────────────────────────────────────────────

@Composable
private fun EditDialogScaffold(
    title: String,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
    canSave: Boolean = true,
    body: @Composable () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { body() }
        },
        confirmButton = { TextButton(onClick = onSave, enabled = canSave) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun GuestEditDialog(
    item: ParsedGuest,
    onSave: (ParsedGuest) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember(item) { mutableStateOf(item.name) }
    var nickname by remember(item) { mutableStateOf(item.nickname.orEmpty()) }
    var role by remember(item) { mutableStateOf(item.role.orEmpty()) }
    var instagram by remember(item) { mutableStateOf(item.instagram.orEmpty()) }
    var isGolfer by remember(item) { mutableStateOf(item.isGolfer == true) }
    var handicap by remember(item) { mutableStateOf(item.handicap?.toString().orEmpty()) }

    EditDialogScaffold(
        title = "Edit guest",
        canSave = name.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                name = name.trim(),
                nickname = nickname.trim().ifBlank { null },
                role = role.trim().ifBlank { null },
                instagram = instagram.trim().ifBlank { null },
                isGolfer = if (isGolfer) true else item.isGolfer.takeIf { it == false },
                handicap = handicap.toDoubleOrNull(),
            ))
        },
    ) {
        SimpleField("Name", name) { name = it }
        SimpleField("Nickname", nickname) { nickname = it }
        SimpleField("Role", role) { role = it }
        SimpleField("Instagram", instagram) { instagram = it }
        ToggleField("Golfer", isGolfer) { isGolfer = it }
        SimpleField("Handicap", handicap) { handicap = it }
    }
}

@Composable
private fun VenueEditDialog(
    item: ParsedVenue,
    tripCoords: Pair<Double, Double>?,
    onSave: (ParsedVenue) -> Unit,
    onDismiss: () -> Unit,
) {
    // Prefill with the canonical (geocoded) address if Mapbox returned one —
    // that's what the row displays, so the user expects to see the same
    // value when they tap Edit. Falling back to the raw LLM-extracted address.
    val displayAddress = item.canonicalAddress ?: item.address.orEmpty()
    var name by remember(item) { mutableStateOf(item.name) }
    var address by remember(item) { mutableStateOf(displayAddress) }
    var type by remember(item) { mutableStateOf(item.type.orEmpty()) }
    var url by remember(item) { mutableStateOf(item.url.orEmpty()) }
    var phone by remember(item) { mutableStateOf(item.phone.orEmpty()) }
    var clearMapPin by remember(item) { mutableStateOf(false) }
    // Coords/canonical pulled from the autocomplete suggestion when the user
    // picks one. Null means "keep whatever the import already had unless the
    // user types a custom address."
    var pickedLat by remember(item) { mutableStateOf<Double?>(null) }
    var pickedLng by remember(item) { mutableStateOf<Double?>(null) }
    var pickedCanonical by remember(item) { mutableStateOf<String?>(null) }
    var pickedPlaceId by remember(item) { mutableStateOf<String?>(null) }

    EditDialogScaffold(
        title = "Edit venue",
        canSave = name.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            // Three cases:
            //  1. User picked a suggestion → use its lat/lng/canonical/placeId.
            //  2. User toggled "remove pin" or typed a custom address that
            //     no longer matches the original canonical → drop geocode.
            //  3. Address unchanged from original canonical → keep existing.
            val typedAddress = address.trim()
            val matchesPicked = pickedCanonical != null && typedAddress == pickedCanonical
            val matchesOriginal = item.canonicalAddress != null &&
                typedAddress == item.canonicalAddress
            val keepPicked = matchesPicked && !clearMapPin
            val keepOriginal = matchesOriginal && !clearMapPin && !keepPicked
            val finalLat = when {
                keepPicked -> pickedLat
                keepOriginal -> item.latitude
                else -> null
            }
            val finalLng = when {
                keepPicked -> pickedLng
                keepOriginal -> item.longitude
                else -> null
            }
            val finalCanonical = when {
                keepPicked -> pickedCanonical
                keepOriginal -> item.canonicalAddress
                else -> null
            }
            val finalPlaceId = when {
                keepPicked -> pickedPlaceId
                keepOriginal -> item.placeId
                else -> null
            }
            val finalStatus = when {
                keepPicked -> "ok"
                keepOriginal -> item.geocodeStatus
                else -> null
            }
            onSave(item.copy(
                name = name.trim(),
                address = typedAddress.ifBlank { null },
                type = type.trim().ifBlank { null },
                url = url.trim().ifBlank { null },
                phone = phone.trim().ifBlank { null },
                latitude = finalLat,
                longitude = finalLng,
                canonicalAddress = finalCanonical,
                placeId = finalPlaceId,
                geocodeStatus = finalStatus,
            ))
        },
    ) {
        SimpleField("Name", name) { name = it }
        com.weressobach.app.ui.components.PlaceAutocompleteField(
            value = address,
            onValueChange = {
                address = it
                // Typing manually invalidates any previously picked suggestion
                // so the save path treats this as a custom address.
                if (pickedCanonical != null && it.trim() != pickedCanonical) {
                    pickedLat = null
                    pickedLng = null
                    pickedCanonical = null
                    pickedPlaceId = null
                }
            },
            onPlaceSelected = { sug ->
                pickedLat = sug.latitude
                pickedLng = sug.longitude
                pickedCanonical = sug.fullAddress.ifBlank { sug.name }
                pickedPlaceId = sug.placeId
                clearMapPin = false
            },
            bridgeClient = AppDependencies.bridgeClient,
            label = if (tripCoords != null) "Address (near trip)" else "Address",
            proximityLat = tripCoords?.first,
            proximityLng = tripCoords?.second,
            types = "poi,address,place",
        )
        if (item.canonicalAddress != null || pickedCanonical != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Remove map pin",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        "Use when none of the suggestions are right.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppSwitch(checked =clearMapPin, onCheckedChange = { clearMapPin = it })
            }
        }
        SimpleField("Type", type) { type = it }
        SimpleField("URL", url) { url = it }
        SimpleField("Phone", phone) { phone = it }
    }
}

@Composable
private fun EventEditDialog(
    item: ParsedEvent,
    venues: List<ParsedVenue>,
    onSave: (ParsedEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(item) { mutableStateOf(item.title) }
    var date by remember(item) { mutableStateOf(item.date) }
    var startTime by remember(item) { mutableStateOf(item.startTime.orEmpty()) }
    var endTime by remember(item) { mutableStateOf(item.endTime.orEmpty()) }
    var category by remember(item) { mutableStateOf(item.category.orEmpty()) }
    var outfit by remember(item) { mutableStateOf(item.outfit.orEmpty()) }
    var anchor by remember(item) { mutableStateOf(item.anchor == true) }
    var venueId by remember(item) { mutableStateOf(item.venueId) }

    EditDialogScaffold(
        title = "Edit event",
        canSave = title.isNotBlank() && date.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                title = title.trim(),
                date = date.trim(),
                startTime = startTime.trim().ifBlank { null },
                endTime = endTime.trim().ifBlank { null },
                category = category.trim().ifBlank { null },
                outfit = outfit.trim().ifBlank { null },
                anchor = if (anchor) true else null,
                venueId = venueId?.takeIf { it.isNotBlank() },
            ))
        },
    ) {
        SimpleField("Title", title) { title = it }
        SimpleField("Date (YYYY-MM-DD)", date) { date = it }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { SimpleField("Start (HH:MM)", startTime) { startTime = it } }
            Box(Modifier.weight(1f)) { SimpleField("End (HH:MM)", endTime) { endTime = it } }
        }
        SimpleField("Category", category) { category = it }
        SimpleField("Outfit", outfit) { outfit = it }
        ToggleField("Anchor event", anchor) { anchor = it }
        VenuePicker(venues = venues, selected = venueId) { venueId = it }
    }
}

@Composable
private fun HousingEditDialog(
    item: ParsedHousing,
    venues: List<ParsedVenue>,
    onSave: (ParsedHousing) -> Unit,
    onDismiss: () -> Unit,
) {
    var type by remember(item) { mutableStateOf(item.type.orEmpty()) }
    var venueId by remember(item) { mutableStateOf(item.venueId) }
    var checkIn by remember(item) { mutableStateOf(item.checkIn) }
    var checkOut by remember(item) { mutableStateOf(item.checkOut) }
    var amenities by remember(item) { mutableStateOf(item.amenities.joinToString(", ")) }

    EditDialogScaffold(
        title = "Edit housing",
        canSave = checkIn.isNotBlank() && checkOut.isNotBlank() && venueId.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                type = type.trim().ifBlank { null },
                venueId = venueId.trim(),
                checkIn = checkIn.trim(),
                checkOut = checkOut.trim(),
                amenities = amenities.split(",").map { it.trim() }.filter { it.isNotEmpty() },
            ))
        },
    ) {
        SimpleField("Type (e.g. Airbnb)", type) { type = it }
        VenuePicker(venues = venues, selected = venueId) { venueId = it ?: "" }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { SimpleField("Check in", checkIn) { checkIn = it } }
            Box(Modifier.weight(1f)) { SimpleField("Check out", checkOut) { checkOut = it } }
        }
        SimpleField("Amenities (comma-separated)", amenities) { amenities = it }
    }
}

@Composable
private fun GolfRoundEditDialog(
    item: ParsedGolfRound,
    venues: List<ParsedVenue>,
    onSave: (ParsedGolfRound) -> Unit,
    onDismiss: () -> Unit,
) {
    var date by remember(item) { mutableStateOf(item.date) }
    var teeTime by remember(item) { mutableStateOf(item.teeTime.orEmpty()) }
    var format by remember(item) { mutableStateOf(item.format.orEmpty()) }
    var dressCode by remember(item) { mutableStateOf(item.dressCode.orEmpty()) }
    var venueId by remember(item) { mutableStateOf(item.venueId) }
    var notes by remember(item) { mutableStateOf(item.notes.orEmpty()) }

    EditDialogScaffold(
        title = "Edit golf round",
        canSave = date.isNotBlank() && venueId.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                date = date.trim(),
                teeTime = teeTime.trim().ifBlank { null },
                format = format.trim().ifBlank { null },
                dressCode = dressCode.trim().ifBlank { null },
                venueId = venueId.trim(),
                notes = notes.trim().ifBlank { null },
            ))
        },
    ) {
        VenuePicker(venues = venues, selected = venueId) { venueId = it ?: "" }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f)) { SimpleField("Date (YYYY-MM-DD)", date) { date = it } }
            Box(Modifier.weight(1f)) { SimpleField("Tee time (HH:MM)", teeTime) { teeTime = it } }
        }
        SimpleField("Format (scramble, stroke play…)", format) { format = it }
        SimpleField("Dress code", dressCode) { dressCode = it }
        SimpleField("Notes", notes) { notes = it }
    }
}

@Composable
private fun GolfTeeEditDialog(
    item: ParsedGolfTee,
    onSave: (ParsedGolfTee) -> Unit,
    onDismiss: () -> Unit,
) {
    var color by remember(item) { mutableStateOf(item.color) }
    var courseRating by remember(item) { mutableStateOf(item.courseRating?.toString().orEmpty()) }
    var slope by remember(item) { mutableStateOf(item.slope?.toString().orEmpty()) }

    EditDialogScaffold(
        title = "Edit tee",
        canSave = color.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                color = color.trim(),
                courseRating = courseRating.toDoubleOrNull(),
                slope = slope.toIntOrNull(),
            ))
        },
    ) {
        SimpleField("Color", color) { color = it }
        SimpleField("Course rating", courseRating) { courseRating = it }
        SimpleField("Slope", slope) { slope = it }
        Text(
            "Edit per-hole pars and stroke indices in admin → Golf editor.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ContestEditDialog(
    item: ParsedContest,
    onSave: (ParsedContest) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by remember(item) { mutableStateOf(item.title) }
    var description by remember(item) { mutableStateOf(item.description.orEmpty()) }
    var type by remember(item) { mutableStateOf(item.type.orEmpty()) }

    EditDialogScaffold(
        title = "Edit contest",
        canSave = title.isNotBlank(),
        onDismiss = onDismiss,
        onSave = {
            onSave(item.copy(
                title = title.trim(),
                description = description.trim().ifBlank { null },
                type = type.trim().ifBlank { null },
            ))
        },
    ) {
        SimpleField("Title", title) { title = it }
        SimpleField("Description", description) { description = it }
        SimpleField("Type (solo|team)", type) { type = it }
    }
}

@Composable
private fun SuperlativeEditDialog(
    item: ParsedSuperlative,
    onSave: (ParsedSuperlative) -> Unit,
    onDismiss: () -> Unit,
) {
    var question by remember(item) { mutableStateOf(item.question) }
    EditDialogScaffold(
        title = "Edit superlative",
        canSave = question.isNotBlank(),
        onDismiss = onDismiss,
        onSave = { onSave(item.copy(question = question.trim())) },
    ) {
        SimpleField("Question", question) { question = it }
    }
}

// ─── Field helpers ───────────────────────────────────────────────────────────

@Composable
private fun SimpleField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        trailingIcon = { ClearTrailingIcon(value) { onChange("") } },
    )
}

@Composable
private fun ToggleField(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun VenuePicker(
    venues: List<ParsedVenue>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val current = venues.firstOrNull { it.id == selected }
    val display = current?.name
        ?: selected?.takeIf { it.isNotBlank() }?.titleizeSlug()
        ?: "(none)"
    Box(Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = display,
            onValueChange = {},
            label = { Text("Venue") },
            readOnly = true,
            singleLine = true,
            modifier = Modifier.fillMaxWidth().clickable { expanded = true },
            trailingIcon = {
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.clickable { expanded = true },
                )
            },
        )
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("(none)") },
                onClick = { onSelect(null); expanded = false },
            )
            venues.forEach { v ->
                DropdownMenuItem(
                    text = { Text(v.name) },
                    onClick = { onSelect(v.id); expanded = false },
                )
            }
        }
    }
}
