package com.weressobach.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.games_admin.GamesAdminRepository
import com.weressobach.app.model.GameTypes
import com.weressobach.app.model.GolfGameMode
import com.weressobach.app.model.ParsedTripMeta
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.PlaceAutocompleteField
import kotlinx.coroutines.launch

private fun parseIsoToParts(iso: String?): Triple<Int, Int, Int>? {
    if (iso.isNullOrBlank()) return null
    val parts = iso.split("-")
    if (parts.size < 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    return Triple(y, m, d)
}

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

private fun formatDisplay(month: Int, day: Int, year: Int): String =
    "${MONTHS_SHORT[month - 1]} $day, $year"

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
        DatePickerDialog(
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
private fun DatePickerDialog(
    initialMonth: Int,
    initialDay: Int,
    initialYear: Int,
    onDismiss: () -> Unit,
    onConfirm: (month: Int, day: Int, year: Int) -> Unit,
) {
    var m by remember { mutableStateOf(initialMonth) }
    var d by remember { mutableStateOf(initialDay) }
    var y by remember { mutableStateOf(initialYear) }

    // Clamp day if month/year makes it invalid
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
            TextButton(onClick = { onConfirm(m, d, y) }) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateTripScreen(
    repository: ConfigRepository,
    /** (tripId, _, _) — second + third args are legacy "addMeAsGuest"
     *  / "yourName" plumbing that this screen no longer collects (crew
     *  is managed exclusively from the Crew tab). Kept in the signature
     *  for the parent's existing wiring; always passed as `false, ""`. */
    onCreated: (String, Boolean, String) -> Unit,
    onBack: () -> Unit,
    prefill: ParsedTripMeta? = null,
) {
    val startParts = parseIsoToParts(prefill?.startDate)
    val endParts = parseIsoToParts(prefill?.endDate)
    var name by remember { mutableStateOf(prefill?.name.orEmpty()) }
    var startMonth by remember { mutableStateOf(startParts?.second ?: 5) }
    var startDay by remember { mutableStateOf(startParts?.third ?: 27) }
    var startYear by remember { mutableStateOf(startParts?.first ?: 2026) }
    var endMonth by remember { mutableStateOf(endParts?.second ?: 6) }
    var endDay by remember { mutableStateOf(endParts?.third ?: 1) }
    var endYear by remember { mutableStateOf(endParts?.first ?: 2026) }
    var location by remember { mutableStateOf(prefill?.destination.orEmpty()) }
    // Golf opt-in for the trip. Off by default — most trips don't play golf
    // and showing the dropdown to every host is noise. Flipping it on reveals
    // the default-mode picker and unlocks the Golf tab / handicap setup
    // downstream. Persisted via TripMetadata.golfEnabled.
    var golfEnabled by remember { mutableStateOf(false) }
    var defaultGolfGameMode by remember { mutableStateOf(GolfGameMode.STROKE_PLAY) }
    // Points counter opt-in. Generic per-person counter the host can
    // customize (water glasses, kudos, workouts, miles, …). Off by
    // default so a fast-path trip doesn't grow extra UI it doesn't need.
    var pointsCounterEnabled by remember { mutableStateOf(false) }
    // Olympics opt-in. Off by default — fast path stays fast. When on, the
    // host can pre-pick games here OR fill them in later via the Olympics
    // builder on the Games tab. We seed the chosen ones right after create
    // so the leaderboard is immediately functional.
    var olympicsEnabled by remember { mutableStateOf(false) }
    var olympicsPicks by remember { mutableStateOf(listOf<String>()) }
    var error by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val isPrefilled = prefill != null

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
                text = if (isPrefilled) "Confirm trip details" else "Create Trip",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        if (isPrefilled) {
            Text(
                text = "We pulled these out of your doc — tweak anything that's off, then create.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("Trip name") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    trailingIcon = { ClearTrailingIcon(name) { name = ""; error = null } },
                )
                // "Your name" field used to live here, paired with the
                // since-removed Add-me toggle. Both gone — the creator
                // manages their own crew row from the Crew tab.

                DateField(
                    label = "Start date",
                    month = startMonth,
                    day = startDay,
                    year = startYear,
                    onChange = { m, d, y ->
                        startMonth = m; startDay = d; startYear = y; error = null
                    },
                )

                DateField(
                    label = "End date",
                    month = endMonth,
                    day = endDay,
                    year = endYear,
                    onChange = { m, d, y ->
                        endMonth = m; endDay = d; endYear = y; error = null
                    },
                )

                PlaceAutocompleteField(
                    value = location,
                    onValueChange = { location = it },
                    onPlaceSelected = { /* lat/lng available; persist when schema lands */ },
                    bridgeClient = AppDependencies.bridgeClient,
                    label = "Location (optional)",
                    // Trip-level location field — restrict to cities, towns,
                    // and countries so typing "Vegas" surfaces "Las Vegas, NV"
                    // and not random POIs / neighborhoods / state names.
                    types = "place,locality,country",
                )

                // Golf opt-in. When the toggle is off the default-mode picker
                // stays hidden — fewer choices for trips that aren't playing.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Going golfing?",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Turn on to set up rounds, tees, and per-player " +
                                "handicaps.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = golfEnabled,
                        onCheckedChange = { golfEnabled = it },
                    )
                }
                if (golfEnabled) {
                    // Default golf game mode — sets the seed value for "Add
                    // round" in the Golf admin editor. Picked here so trips
                    // with a regular game (e.g. always scramble) don't have
                    // to set it per round.
                    Column {
                        Text(
                            text = "Default golf game mode",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(4.dp))
                        DropdownPicker(
                            label = "Mode",
                            options = GolfGameMode.entries.map { it.label },
                            selectedIndex = GolfGameMode.entries.indexOf(defaultGolfGameMode),
                            onSelect = { defaultGolfGameMode = GolfGameMode.entries[it] },
                        )
                        Text(
                            text = "Applies to new rounds. Each round can still be overridden.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                // Drink counter opt-in. Off by default, and enabling it
                // requires a confirmation dialog — App Store reviewer
                // flagged the app as a "drinking game" when the counter
                // shipped on by default, so we make the feature explicitly
                // opt-in with a discouragement notice.
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Enable Points Counter?",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Track moments worth celebrating — kudos, " +
                                "hydration, workouts, miles, whatever your " +
                                "group cares about. Columns are fully " +
                                "customizable. Off by default.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = pointsCounterEnabled,
                        onCheckedChange = { pointsCounterEnabled = it },
                    )
                }


                // (The "Add me to the guest list" toggle used to live here.
                // Removed 2026-05-21 — crew is now managed exclusively from
                // the Crew tab once the trip exists, so we don't add a
                // creator-as-guest row at trip-creation time.)
            }
        }

        // ── Olympics opt-in ──────────────────────────────────────────────
        // Two-line CTA that explains what the toggle does; flipping it on
        // reveals a chip grid with the canonical game catalog. Picks here
        // get seeded immediately after the trip is created; the host can
        // still reorder, schedule, and tweak points from the Games tab.
        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Run an Olympics?",
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "Track points across multiple games with a shared " +
                                "leaderboard. You can add more games later.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = olympicsEnabled,
                        onCheckedChange = { olympicsEnabled = it },
                    )
                }
                if (olympicsEnabled) {
                    Text(
                        "Pick the games you want to include. Tap a chip " +
                            "again to add another instance of the same game.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OlympicsPickerChips(
                        picked = olympicsPicks,
                        onAdd = { key -> olympicsPicks = olympicsPicks + key },
                        onRemove = { key ->
                            val idx = olympicsPicks.indexOfLast { it == key }
                            olympicsPicks = if (idx < 0) olympicsPicks
                            else olympicsPicks.toMutableList().also { it.removeAt(idx) }
                        },
                    )
                    Text(
                        "${olympicsPicks.size} selected · default scoring 15/12/10/9… points " +
                            "(editable later).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (error != null) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        Button(
            onClick = {
                val isoStart = toIso(startMonth, startDay, startYear)
                val isoEnd = toIso(endMonth, endDay, endYear)
                when {
                    name.isBlank() -> error = "Trip name is required"
                    isoEnd <= isoStart -> error = "End date must be after start date"
                    else -> {
                        submitting = true
                        scope.launch {
                            val result = repository.createTrip(
                                name = name.trim(),
                                tagline = "",
                                startDate = isoStart,
                                endDate = isoEnd,
                                location = location.trim(),
                                defaultGolfGameMode = defaultGolfGameMode.storage,
                                golfEnabled = golfEnabled,
                                pointsCounterEnabled = pointsCounterEnabled,
                            )
                            if (result.id != null) {
                                repository.joinTrip(
                                    tripId = result.id,
                                    guestId = repository.getOrCreateGuestId(),
                                    asOrganizer = true,
                                    displayName = null,
                                )
                                // Seed Olympics picks before handing off. We
                                // run these sequentially so each contest gets
                                // a clean orderIndex (0, 1, 2 …).
                                if (olympicsEnabled && olympicsPicks.isNotEmpty()) {
                                    val gamesRepo = GamesAdminRepository(repository)
                                    // Each entry in `olympicsPicks` is its
                                    // own contest, so duplicate picks become
                                    // separate cards in the Olympics builder.
                                    // orderIndex follows tap order.
                                    for ((idx, key) in olympicsPicks.withIndex()) {
                                        val opt = GameTypes.BY_KEY[key] ?: continue
                                        val dupSuffix = run {
                                            val dupes = olympicsPicks.subList(0, idx)
                                                .count { it == key }
                                            if (dupes == 0) "" else " #${dupes + 1}"
                                        }
                                        gamesRepo.addContest(
                                            tripId = result.id,
                                            name = opt.label + dupSuffix,
                                            description = opt.hint,
                                            gameType = opt.key,
                                            rules = null,
                                            topNAwarded = 3,
                                            punishLast = false,
                                            isTeamGame = opt.defaultTeam,
                                            orderIndex = idx,
                                        )
                                    }
                                }
                                submitting = false
                                onCreated(result.id, false, "")
                            } else {
                                submitting = false
                                error = result.error ?: "Failed to create trip."
                            }
                        }
                    }
                }
            },
            enabled = !submitting,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            if (submitting) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(Modifier.width(8.dp))
            }
            Text("Create")
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text("Cancel")
        }
    }
}

/**
 * Chip grid picker for the Olympics opt-in. Each chip shows a count if the
 * host added the same game multiple times. Tap the chip to add another, tap
 * the little ✕ on the right of a counted chip to remove one.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OlympicsPickerChips(
    picked: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    val counts = picked.groupingBy { it }.eachCount()
    // "Generic event" stays out of trip-creation — it's noise here since
    // hosts can add ad-hoc events from the Games tab once the trip exists.
    // "Custom game (edit later)" is kept IN so hosts can drop a placeholder
    // game now and fill in the name/rules closer to the date.
    val pickerOptions = GameTypes.ALL.filterNot { it.key == "olympics_event" }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        pickerOptions.forEach { opt ->
            val count = counts[opt.key] ?: 0
            GameTypeStepperChip(
                label = opt.label,
                count = count,
                onIncrement = { onAdd(opt.key) },
                onDecrement = { onRemove(opt.key) },
            )
        }
    }
}

/**
 * Pill that doubles as a +/- stepper for the Olympics picker.
 *
 *   count == 0  →  "+ Label"            tap anywhere = +1
 *   count >= 1  →  "[−] Label ×N [+]"   leading − = -1, trailing + = +1
 *
 * Filled-tonal when picked, outlined when zero — same selected/unselected
 * feel as the prior FilterChip but with explicit +/- targets so users
 * never have to hunt a tiny ✕.
 */
@Composable
private fun GameTypeStepperChip(
    label: String,
    count: Int,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val picked = count > 0
    val container = if (picked) cs.secondaryContainer else cs.surface
    val content = if (picked) cs.onSecondaryContainer else cs.onSurface
    val borderColor = if (picked) cs.secondary else cs.outline

    Row(
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(50))
            .background(container)
            .border(1.dp, borderColor, RoundedCornerShape(50)),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picked) {
            // Minus zone — distinct tap target, no ✕ icon.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onDecrement)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("−",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = content)
            }
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(borderColor.copy(alpha = 0.4f)),
            )
        }
        // Label (tapping it also increments — keeps the original "tap to add"
        // muscle memory from the prior chip-based design).
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .clickable(onClick = onIncrement)
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (count > 1) "$label ×$count" else label,
                style = MaterialTheme.typography.labelLarge,
                color = content,
            )
        }
        if (picked) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(1.dp)
                    .background(borderColor.copy(alpha = 0.4f)),
            )
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onIncrement)
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("+",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = content)
            }
        } else {
            // Unselected state — the "+" still needs to be its own
            // clickable tap target so hosts can add the game by tapping
            // either the label OR the plus glyph. Without this, the +
            // looks pressable but does nothing.
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .clickable(onClick = onIncrement)
                    .padding(end = 12.dp, start = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("+",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = content)
            }
        }
    }
}
