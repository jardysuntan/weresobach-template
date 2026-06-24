package com.weressobach.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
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
import com.weressobach.app.feature.crew.CrewRepository
import com.weressobach.app.feature.events_admin.EventsAdminRepository
import com.weressobach.app.feature.games_admin.GamesAdminRepository
import com.weressobach.app.feature.golf_admin.GolfAdminRepository
import com.weressobach.app.feature.housing_admin.HousingAdminRepository
import com.weressobach.app.model.Housing
import com.weressobach.app.feature.venues_admin.VenuesAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.User
import com.weressobach.app.model.Venue
import kotlinx.coroutines.launch

/**
 * QuickAddTarget — what the FAB is offering to add right now. The host
 * (App.kt) drives a single ModalBottomSheet via this discriminator so the
 * sheet body matches the active tab.
 */
sealed class QuickAddTarget {
    object Event : QuickAddTarget()
    object Guest : QuickAddTarget()
    object Contest : QuickAddTarget()
    object GolfRound : QuickAddTarget()
    object Housing : QuickAddTarget()
}

/**
 * Single host for all quick-add sheets. App.kt owns the `target` state and
 * passes everything else through. Closing the sheet sets target back to null.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuickAddSheetHost(
    target: QuickAddTarget?,
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    if (target == null) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                // Make the sheet body scrollable so a long paste (Airbnb
                // listing, golf notes, game rules) can't push the
                // Cancel/Submit buttons below the visible area — the host
                // can always swipe to reach them.
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            when (target) {
                QuickAddTarget.Event -> AddEventSheetBody(
                    config = config, repository = repository,
                    onDismiss = onDismiss, onSuccess = onSuccess,
                )
                QuickAddTarget.Guest -> AddGuestSheetBody(
                    config = config, repository = repository,
                    onDismiss = onDismiss, onSuccess = onSuccess,
                )
                QuickAddTarget.Contest -> AddContestSheetBody(
                    config = config, repository = repository,
                    onDismiss = onDismiss, onSuccess = onSuccess,
                )
                QuickAddTarget.GolfRound -> AddGolfRoundSheetBody(
                    config = config, repository = repository,
                    onDismiss = onDismiss, onSuccess = onSuccess,
                )
                QuickAddTarget.Housing -> AddHousingSheetBody(
                    config = config, repository = repository,
                    onDismiss = onDismiss, onSuccess = onSuccess,
                )
            }
        }
    }
}

// ── Helpers ─────────────────────────────────────────────────────────────────

@Composable
private fun SheetHeader(title: String, subtitle: String? = null) {
    Column(Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        if (subtitle != null) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun SubmitRow(
    submitLabel: String = "Add",
    enabled: Boolean,
    loading: Boolean,
    error: String?,
    onCancel: () -> Unit,
    onSubmit: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        if (error != null) {
            Text(
                text = error,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = onCancel,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.outlinedButtonColors(),
                enabled = !loading,
            ) { Text("Cancel") }
            Button(
                onClick = onSubmit,
                modifier = Modifier.weight(2f),
                enabled = enabled && !loading,
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(submitLabel)
            }
        }
    }
}

@Composable
private fun DropdownPicker(
    label: String,
    value: String,
    options: List<String>,
    onSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            trailingIcon = {
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.clickable { expanded = true },
                )
            },
            enabled = false,
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.fillMaxWidth(0.9f),
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelected(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun PlainTextField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    placeholder: String? = null,
    singleLine: Boolean = true,
    minLines: Int = 1,
    // Cap multi-line growth so a long paste (Airbnb listing, hotel notes,
    // game rules) doesn't expand the field off-screen and bury the
    // Cancel/Submit buttons. Internal text still scrolls.
    maxLines: Int = if (singleLine) 1 else 6,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = singleLine,
        minLines = minLines,
        maxLines = maxLines,
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 12.dp),
        trailingIcon = { ClearTrailingIcon(value) { onChange("") } },
    )
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        AppSwitch(checked = checked, onCheckedChange = onChange)
    }
}

private fun todayIso(): String {
    // Naive — works for our use case (user picks from a date picker IRL but
    // we accept ISO YYYY-MM-DD typed input). We don't have kotlinx-datetime
    // wired into commonMain, so let the user type the date.
    return ""
}

// ── 1. Event ────────────────────────────────────────────────────────────────

private val EVENT_TYPES = listOf(
    "dinner", "nightlife", "activity", "travel", "free", "other",
)

private val EVENT_TYPE_LABELS = mapOf(
    "dinner" to "Dinner", "nightlife" to "Nightlife", "activity" to "Activity",
    "travel" to "Travel", "free" to "Free time", "other" to "Other",
)

@Composable
private fun AddEventSheetBody(
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { EventsAdminRepository(repository) }

    var title by remember { mutableStateOf("") }
    var typeKey by remember { mutableStateOf("dinner") }
    var date by remember { mutableStateOf(config.tripMeta.startDate) }
    var startTime by remember { mutableStateOf("19:00") }
    var endTime by remember { mutableStateOf("") }
    var venueId by remember { mutableStateOf<String?>(null) }
    var outfit by remember { mutableStateOf("") }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val typeLabel = EVENT_TYPE_LABELS[typeKey] ?: typeKey
    val canSubmit = title.isNotBlank() && date.isNotBlank()

    SheetHeader("Add to itinerary", "Dinner, activity, travel — anything for the day.")

    PlainTextField("Title", title, { title = it }, placeholder = "Welcome dinner")
    DropdownPicker(
        label = "Type",
        value = typeLabel,
        options = EVENT_TYPES.map { EVENT_TYPE_LABELS[it] ?: it },
        onSelected = { sel ->
            typeKey = EVENT_TYPE_LABELS.entries.firstOrNull { it.value == sel }?.key ?: "other"
            // Auto-default start time per type
            startTime = when (typeKey) {
                "dinner" -> "19:00"
                "nightlife" -> "21:00"
                "travel" -> "09:00"
                else -> "12:00"
            }
        },
    )
    PlainTextField("Date (YYYY-MM-DD)", date, { date = it }, placeholder = "2026-05-27")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f)) {
            PlainTextField("Start (HH:MM)", startTime, { startTime = it }, placeholder = "19:00")
        }
        Box(Modifier.weight(1f)) {
            PlainTextField("End (HH:MM)", endTime, { endTime = it }, placeholder = "22:00")
        }
    }
    VenuePicker(
        config = config,
        selected = venueId,
        onSelected = { venueId = it },
        types = null, // any venue
    )
    PlainTextField("Outfit (optional)", outfit, { outfit = it }, placeholder = "Smart casual")

    SubmitRow(
        enabled = canSubmit,
        loading = loading,
        error = error,
        onCancel = onDismiss,
        onSubmit = {
            val tripId = repository.getCurrentTripId() ?: return@SubmitRow
            scope.launch {
                loading = true
                error = null
                val res = repo.addEvent(
                    tripId = tripId,
                    title = title.trim(),
                    date = date.trim(),
                    startTime = startTime.trim().ifBlank { null },
                    endTime = endTime.trim().ifBlank { null },
                    venueId = venueId,
                    type = typeKey,
                    description = null,
                    outfit = outfit.trim().ifBlank { null },
                )
                loading = false
                res.fold(
                    onSuccess = {
                        onSuccess("Added \"${title.trim()}\" to itinerary")
                        onDismiss()
                    },
                    onFailure = { error = it.message ?: "Could not add event" },
                )
            }
        },
    )
}

// ── 2. Guest ────────────────────────────────────────────────────────────────

private val GUEST_ROLES = listOf("Groom", "Best Man", "Groomsman", "Guest")

@Composable
private fun AddGuestSheetBody(
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { CrewRepository(repository) }

    var name by remember { mutableStateOf("") }
    var nickname by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("Guest") }
    var instagram by remember { mutableStateOf("") }
    var isGolfer by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val canSubmit = name.isNotBlank()

    SheetHeader("Add a guest", "Just a name + role to start. They can fill in the rest.")

    PlainTextField("Name", name, { name = it }, placeholder = "Jordan Smith")
    PlainTextField("Nickname (optional)", nickname, { nickname = it })
    DropdownPicker(
        label = "Role",
        value = role,
        options = GUEST_ROLES,
        onSelected = { role = it },
    )
    PlainTextField(
        "Instagram (optional, no @)",
        instagram,
        { instagram = it.removePrefix("@") },
        placeholder = "jordansmith",
    )
    ToggleRow("Playing golf?", isGolfer, { isGolfer = it })

    SubmitRow(
        enabled = canSubmit,
        loading = loading,
        error = error,
        onCancel = onDismiss,
        onSubmit = {
            val tripId = repository.getCurrentTripId() ?: return@SubmitRow
            scope.launch {
                loading = true
                error = null
                val res = repo.addGuest(
                    tripId = tripId,
                    name = name.trim(),
                    nickname = nickname.trim().ifBlank { null },
                    role = role.lowercase().replace(" ", "_"),
                    instagram = instagram.trim().ifBlank { null },
                    isGolfer = isGolfer,
                )
                loading = false
                res.fold(
                    onSuccess = {
                        onSuccess("Added ${name.trim()} to crew")
                        onDismiss()
                    },
                    onFailure = { error = it.message ?: "Could not add guest" },
                )
            }
        },
    )
}

// ── 3. Contest ──────────────────────────────────────────────────────────────

@Composable
private fun AddContestSheetBody(
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { GamesAdminRepository(repository) }

    var name by remember { mutableStateOf("") }
    var gameType by remember { mutableStateOf("kahoot_trivia") }
    var description by remember { mutableStateOf("") }
    var topN by remember { mutableStateOf("3") }
    var punishLast by remember { mutableStateOf(false) }
    var isTeam by remember { mutableStateOf(false) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val canSubmit = name.isNotBlank()

    SheetHeader("Add a game", "Add it to the Olympics — schedule + points are editable from the Olympics builder.")

    PlainTextField("Game name", name, { name = it }, placeholder = "e.g. Trivia night 1")
    val gameCatalog = com.weressobach.app.model.GameTypes.ALL
    DropdownPicker(
        label = "Game type",
        value = com.weressobach.app.model.GameTypes.labelOf(gameType),
        options = gameCatalog.map { it.label },
        onSelected = { sel ->
            gameType = gameCatalog
                .firstOrNull { it.label == sel }?.key ?: "custom"
            // Sync the team-game default for known types.
            isTeam = com.weressobach.app.model.GameTypes.BY_KEY[gameType]?.defaultTeam ?: isTeam
        },
    )
    PlainTextField(
        "Description (optional)",
        description,
        { description = it },
        placeholder = "8-race grand prix",
        singleLine = false,
        minLines = 2,
    )
    PlainTextField("Top N awarded points", topN, { topN = it.filter { c -> c.isDigit() } })
    ToggleRow("Team game?", isTeam, { isTeam = it })

    SubmitRow(
        enabled = canSubmit,
        loading = loading,
        error = error,
        onCancel = onDismiss,
        onSubmit = {
            val tripId = repository.getCurrentTripId() ?: return@SubmitRow
            scope.launch {
                loading = true
                error = null
                val res = repo.addContest(
                    tripId = tripId,
                    name = name.trim(),
                    description = description.trim().ifBlank { null },
                    gameType = gameType,
                    topNAwarded = topN.toIntOrNull() ?: 3,
                    punishLast = punishLast,
                    isTeamGame = isTeam,
                )
                loading = false
                res.fold(
                    onSuccess = {
                        onSuccess("Added \"${name.trim()}\" to games")
                        onDismiss()
                    },
                    onFailure = { error = it.message ?: "Could not add contest" },
                )
            }
        },
    )
}

// ── 4. Golf round ───────────────────────────────────────────────────────────

private val GOLF_FORMATS = listOf("Stroke play", "Match play", "Scramble", "Best ball")

@Composable
private fun AddGolfRoundSheetBody(
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { GolfAdminRepository(repository) }

    val courseVenues = config.venues.filter { it.type == "golf" || it.type == "golf_course" }
    var venueId by remember(courseVenues) {
        mutableStateOf(courseVenues.firstOrNull()?.id)
    }
    var date by remember { mutableStateOf(config.tripMeta.startDate) }
    var teeTime by remember { mutableStateOf("08:00") }
    var format by remember { mutableStateOf("Stroke play") }
    var selectedPlayers by remember { mutableStateOf(emptySet<String>()) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val canSubmit = venueId != null && date.isNotBlank() && teeTime.isNotBlank()

    SheetHeader("Add a golf round", "Pick the course, set the tee time, choose who's playing.")

    if (courseVenues.isEmpty()) {
        Text(
            "No golf courses set up yet. Add one in Trip Setup → Golf first.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    } else {
        DropdownPicker(
            label = "Course",
            value = courseVenues.firstOrNull { it.id == venueId }?.name ?: "Select course",
            options = courseVenues.map { it.name },
            onSelected = { sel ->
                venueId = courseVenues.firstOrNull { it.name == sel }?.id
            },
        )
    }
    PlainTextField("Date (YYYY-MM-DD)", date, { date = it }, placeholder = "2026-05-28")
    PlainTextField("Tee time (HH:MM)", teeTime, { teeTime = it }, placeholder = "08:00")
    DropdownPicker(
        label = "Format",
        value = format,
        options = GOLF_FORMATS,
        onSelected = { format = it },
    )

    if (config.guests.isNotEmpty()) {
        Text(
            "Players",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
        )
        Column(
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // Wrap chips into rows of 3 to avoid horizontal overflow on small screens.
            config.guests.filter { it.isGolfer }.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { guest ->
                        FilterChip(
                            selected = selectedPlayers.contains(guest.id),
                            onClick = {
                                selectedPlayers = if (selectedPlayers.contains(guest.id))
                                    selectedPlayers - guest.id
                                else selectedPlayers + guest.id
                            },
                            label = { Text(guest.nickname ?: guest.name) },
                        )
                    }
                }
            }
            if (config.guests.none { it.isGolfer }) {
                Text(
                    "No golfers in your crew yet. Toggle 'Playing golf?' on a guest first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    SubmitRow(
        enabled = canSubmit,
        loading = loading,
        error = error,
        onCancel = onDismiss,
        onSubmit = {
            val tripId = repository.getCurrentTripId() ?: return@SubmitRow
            val v = venueId ?: return@SubmitRow
            scope.launch {
                loading = true
                error = null
                val res = repo.addRound(
                    tripId = tripId,
                    venueId = v,
                    date = date.trim(),
                    teeTime = teeTime.trim(),
                    format = format,
                    notes = null,
                    dressCode = null,
                )
                res.fold(
                    onSuccess = { round ->
                        // Apply pairings as a separate call if the user picked
                        // any players. We default to a single foursome
                        // (everyone-together); the Golf editor lets them
                        // re-pair later.
                        if (selectedPlayers.isNotEmpty()) {
                            repo.setPairings(round.id, listOf(selectedPlayers.toList()))
                        }
                        loading = false
                        val courseName = courseVenues.firstOrNull { it.id == v }?.name ?: "round"
                        onSuccess("Added round at $courseName")
                        onDismiss()
                    },
                    onFailure = {
                        loading = false
                        error = it.message ?: "Could not add round"
                    },
                )
            }
        },
    )
}

// ── 5. Housing ──────────────────────────────────────────────────────────────

private val HOUSING_TYPES = listOf("Hotel", "Airbnb", "House")

/**
 * Edit-existing-housing sheet. Same UI as the "+ Add housing" quick-add
 * (Airbnb paste + auto-fill, venue picker, type, dates, confirmation,
 * amenities, notes) — opens directly from the per-card edit pencil on
 * HousingScreen. Reuses [AddHousingSheetBody] under the hood with the
 * existing Housing row passed as `initial`.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HousingEditSheet(
    housing: Housing,
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The ModalBottomSheet handles ime + navigation insets natively; adding
    // our own imePadding on top causes double-padding jank when the keyboard
    // opens (the form jumps).
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
        ) {
            AddHousingSheetBody(
                config = config,
                repository = repository,
                onDismiss = onDismiss,
                onSuccess = onSuccess,
                initial = housing,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AddHousingSheetBody(
    config: AppConfig,
    repository: ConfigRepository,
    onDismiss: () -> Unit,
    onSuccess: (String) -> Unit,
    // When non-null, the sheet renders as "Edit housing" with all fields
    // prefilled from the existing row. Save calls updateHousing instead
    // of addHousing. The Airbnb paste-and-classify flow still works in
    // edit mode — host can re-classify if they got an updated listing.
    initial: com.weressobach.app.model.Housing? = null,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { HousingAdminRepository(repository) }
    val venuesRepo = remember(repository) { VenuesAdminRepository(repository) }
    val bridgeClient = remember { com.weressobach.app.data.AppDependencies.bridgeClient }

    // Housing-eligible venues = anything not golf-typed.
    val candidateVenues = config.venues.filter { it.type != "golf" && it.type != "golf_course" }
    var venueId by remember(candidateVenues) {
        mutableStateOf(initial?.venueId ?: candidateVenues.firstOrNull()?.id)
    }
    var newVenueName by remember { mutableStateOf("") }
    var typeLabel by remember {
        mutableStateOf(
            when (initial?.type?.lowercase()) {
                "hotel" -> "Hotel"
                "airbnb" -> "Airbnb"
                "house", "rental" -> "House"
                null -> "Hotel"
                else -> "Hotel"
            }
        )
    }
    var checkIn by remember { mutableStateOf(initial?.checkIn ?: config.tripMeta.startDate) }
    var checkOut by remember { mutableStateOf(initial?.checkOut ?: config.tripMeta.endDate) }
    var confirmation by remember { mutableStateOf(initial?.confirmationNumber ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    // Chip-based list — clearer than comma-separated typing, and the keyboard
    // doesn't have to stay open while the user reviews what they've added.
    var amenities by remember {
        mutableStateOf<List<String>>(initial?.amenities ?: emptyList())
    }

    var pasteText by remember { mutableStateOf("") }
    var classifying by remember { mutableStateOf(false) }
    var classifyError by remember { mutableStateOf<String?>(null) }

    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val canSubmit = (venueId != null || newVenueName.isNotBlank()) &&
                    checkIn.isNotBlank() && checkOut.isNotBlank()

    val isEdit = initial != null
    SheetHeader(
        if (isEdit) "Edit housing" else "Add housing",
        "Hotel, Airbnb, or house — link to a venue and set dates.",
    )

    // ── ✨ Auto-fill from a pasted Airbnb / hotel listing ───────────
    // Wording note: explicit "copy details from the site" because pasting
    // just an Airbnb URL won't work — the LLM doesn't fetch web pages,
    // it parses the text the host hands it.
    PlainTextField(
        label = "Copy listing details from the site (optional)",
        value = pasteText,
        onChange = { pasteText = it },
        placeholder = "Paste the description + amenities here, then tap Auto-fill. " +
            "A URL alone won't work — copy the page text from Airbnb / hotel site.",
        singleLine = false,
        minLines = 3,
    )
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Button(
            enabled = pasteText.isNotBlank() && !classifying,
            onClick = {
                scope.launch {
                    classifying = true
                    classifyError = null
                    // Pre-process the paste: pull out the amenity section
                    // into a structured list AND strip those lines from
                    // the notes text so we don't end up with the same
                    // "Scenic views / Pool view / …" content showing both
                    // as pills AND in the notes block on the housing card.
                    val rawPaste = pasteText.trim()
                    val parsed = extractAmenitiesFromPaste(rawPaste)
                    notes = parsed.textWithoutAmenities
                    val res = bridgeClient.classifyHousing(rawPaste)
                    classifying = false
                    val localAmenities = parsed.amenities
                    res.fold(
                        onSuccess = { c ->
                            if (c.name.isNotBlank() && newVenueName.isBlank() && venueId == null) {
                                newVenueName = c.name
                            }
                            val mapped = when (c.type.lowercase()) {
                                "hotel" -> "Hotel"
                                "airbnb" -> "Airbnb"
                                "house", "rental" -> "House"
                                else -> typeLabel
                            }
                            typeLabel = mapped
                            if (c.checkIn.isNotBlank()) checkIn = c.checkIn
                            if (c.checkOut.isNotBlank()) checkOut = c.checkOut
                            // c.notes from the LLM is typically a short
                            // summary; we prefer the raw paste above so
                            // we DON'T overwrite with the summary here.
                            val merged = (c.amenities + localAmenities)
                                .map { it.trim() }
                                .filter { it.isNotEmpty() }
                                .distinct()
                            if (merged.isNotEmpty()) {
                                val existing = amenities.map { it.lowercase() }.toSet()
                                amenities = amenities + merged.filter {
                                    it.lowercase() !in existing
                                }
                            }
                        },
                        onFailure = {
                            // LLM unreachable / errored — fall back to the
                            // client-side amenity scrape alone. Raw paste
                            // is already saved into notes by the line
                            // above, so the description is never lost.
                            if (localAmenities.isNotEmpty()) {
                                val existing = amenities.map { it.lowercase() }.toSet()
                                amenities = amenities + localAmenities.filter {
                                    it.lowercase() !in existing
                                }
                                classifyError =
                                    "Saved paste to notes + amenities — type/dates need a manual check"
                            } else {
                                classifyError =
                                    "Saved paste to notes — auto-fill couldn't extract structured fields"
                            }
                        },
                    )
                }
            },
        ) {
            if (classifying) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary,
                )
                Spacer(Modifier.width(8.dp))
                Text("Auto-filling…")
            } else {
                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Auto-fill")
            }
        }
        classifyError?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (candidateVenues.isNotEmpty()) {
        DropdownPicker(
            label = "Venue",
            value = candidateVenues.firstOrNull { it.id == venueId }?.name ?: "Pick one",
            options = candidateVenues.map { it.name } + "+ Add a new venue",
            onSelected = { sel ->
                if (sel == "+ Add a new venue") {
                    venueId = null
                } else {
                    venueId = candidateVenues.firstOrNull { it.name == sel }?.id
                    newVenueName = ""
                }
            },
        )
    }
    if (venueId == null) {
        PlainTextField(
            "New venue name",
            newVenueName,
            { newVenueName = it },
            placeholder = "Aria, Las Vegas",
        )
    }
    SectionLabel("Type")
    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        HOUSING_TYPES.forEachIndexed { index, label ->
            SegmentedButton(
                selected = typeLabel == label,
                onClick = { typeLabel = label },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = HOUSING_TYPES.size),
                colors = SegmentedButtonDefaults.colors(),
            ) { Text(label) }
        }
    }
    SectionLabel("Dates")
    Row(
        Modifier.fillMaxWidth().padding(bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IsoDateField(
            label = "Check-in",
            value = checkIn,
            onChange = { checkIn = it },
            modifier = Modifier.weight(1f),
        )
        IsoDateField(
            label = "Check-out",
            value = checkOut,
            onChange = { checkOut = it },
            modifier = Modifier.weight(1f),
        )
    }
    PlainTextField(
        "Confirmation # (optional)",
        confirmation,
        { confirmation = it },
    )
    PlainTextField(
        label = "Notes (optional)",
        value = notes,
        onChange = { notes = it },
        singleLine = false,
        minLines = 2,
    )
    SectionLabel("Amenities")
    AmenityChipsInput(
        items = amenities,
        onAdd = { v ->
            val t = v.trim()
            if (t.isNotEmpty() && amenities.none { it.equals(t, ignoreCase = true) }) {
                amenities = amenities + t
            }
        },
        onRemove = { v -> amenities = amenities.filterNot { it == v } },
    )

    SubmitRow(
        submitLabel = if (isEdit) "Save" else "Add",
        enabled = canSubmit,
        loading = loading,
        error = error,
        onCancel = onDismiss,
        onSubmit = {
            val tripId = repository.getCurrentTripId() ?: return@SubmitRow
            scope.launch {
                loading = true
                error = null
                // Step 1: ensure we have a venueId — create a venue if user typed
                // a fresh name.
                var resolvedVenueId = venueId
                if (resolvedVenueId == null && newVenueName.isNotBlank()) {
                    val typeKey = when (typeLabel.lowercase()) {
                        "hotel" -> "hotel"; "airbnb" -> "airbnb"; "house" -> "house"
                        else -> "hotel"
                    }
                    val vRes = venuesRepo.addVenue(
                        tripId = tripId,
                        name = newVenueName.trim(),
                        type = typeKey,
                        address = null,
                        latitude = null,
                        longitude = null,
                        url = null,
                        phone = null,
                        shortlisted = false,
                        selected = true,
                    )
                    vRes.fold(
                        onSuccess = { resolvedVenueId = it.id },
                        onFailure = {
                            loading = false
                            error = it.message ?: "Could not create venue"
                            return@launch
                        },
                    )
                }
                val v = resolvedVenueId
                if (v == null) {
                    loading = false
                    error = "Pick or name a venue"
                    return@launch
                }
                val cleanAmenities = amenities.map { it.trim() }.filter { it.isNotEmpty() }
                val res = if (initial != null) {
                    repo.updateHousing(
                        initial.copy(
                            venueId = v,
                            type = typeLabel.lowercase(),
                            checkIn = checkIn.trim(),
                            checkOut = checkOut.trim(),
                            confirmationNumber = confirmation.trim().ifBlank { null },
                            notes = notes.trim().ifBlank { null },
                            amenities = cleanAmenities,
                        )
                    ).map { Unit }
                } else {
                    repo.addHousing(
                        tripId = tripId,
                        venueId = v,
                        type = typeLabel.lowercase(),
                        checkIn = checkIn.trim(),
                        checkOut = checkOut.trim(),
                        confirmationNumber = confirmation.trim().ifBlank { null },
                        notes = notes.trim().ifBlank { null },
                        amenities = cleanAmenities,
                    ).map { Unit }
                }
                loading = false
                res.fold(
                    onSuccess = {
                        onSuccess(if (initial != null) "Updated housing" else "Added housing")
                        onDismiss()
                    },
                    onFailure = {
                        error = it.message ?: if (initial != null)
                            "Could not update housing"
                        else
                            "Could not add housing"
                    },
                )
            }
        },
    )
}

private data class PasteParse(
    val amenities: List<String>,
    /** The paste text with the detected amenity section (header + items)
     *  stripped out, so the host's notes don't duplicate the pills. */
    val textWithoutAmenities: String,
)

/**
 * Best-effort client-side amenity extraction from a pasted Airbnb / hotel
 * listing. Used as a fallback (and supplement) to the bridge LLM, which
 * tends to miss Airbnb amenities because the listing buries them under a
 * "What this place offers" header instead of returning a comma list.
 *
 * Heuristic:
 *   1. Find a known section header ("What this place offers", "Amenities",
 *      "Features", "What's included", "Inclusions").
 *   2. Read the lines below it.
 *   3. Stop when we hit a known end-of-section marker (Where you'll be,
 *      Reviews, House rules, etc.) OR a "Show all amenities" footer.
 *   4. Skip lines that are clearly not amenities (descriptions >50 chars,
 *      "Unavailable:" markers, empty lines).
 *
 * Returns the same paste back if no recognizable section is found.
 */
private fun extractAmenitiesFromPaste(text: String): PasteParse {
    val startHeaders = listOf(
        "what this place offers",
        "amenities",
        "features",
        "what's included",
        "what is included",
        "inclusions",
    )
    val endMarkers = listOf(
        "where you'll be",
        "where you’ll be",
        "reviews",
        "house rules",
        "things to know",
        "cancellation",
        "show all amenities",
        "show all",
        "self check-in",
        "health & safety",
        "health and safety",
        "report this listing",
        "things to do",
    )

    val normalized = text.replace("\r\n", "\n")
    val lines = normalized.split("\n")
    val startIdx = lines.indexOfFirst { line ->
        val l = line.trim().lowercase()
        startHeaders.any { l == it || l.startsWith("$it ") || l.startsWith("$it:") }
    }
    if (startIdx < 0 || startIdx >= lines.size - 1) {
        return PasteParse(amenities = emptyList(), textWithoutAmenities = text)
    }

    val out = mutableListOf<String>()
    var consecutiveBlanks = 0
    var endIdx = lines.size  // exclusive
    for (i in (startIdx + 1) until lines.size) {
        val raw = lines[i]
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) {
            consecutiveBlanks += 1
            // Two blank lines in a row almost always means we left the
            // amenity section.
            if (consecutiveBlanks >= 2) {
                endIdx = i
                break
            }
            continue
        }
        consecutiveBlanks = 0
        val lower = trimmed.lowercase()
        if (endMarkers.any { lower == it || lower.startsWith("$it ") }) {
            endIdx = i
            break
        }
        if (lower.startsWith("unavailable") || lower.startsWith("not included")) continue
        if (trimmed.length > 60) continue
        if (trimmed.endsWith(".") || trimmed.endsWith("!") || trimmed.endsWith("?")) continue
        if (Regex("""^show all.*amenities""", RegexOption.IGNORE_CASE).matches(trimmed)) {
            endIdx = i
            break
        }
        out += trimmed
    }

    // Rebuild the paste without the amenity section (header + collected
    // lines). The cut spans [startIdx, endIdx). Trim trailing blank
    // lines so the seam doesn't leave a weird gap.
    val cleaned = (lines.subList(0, startIdx) + lines.subList(endIdx.coerceAtMost(lines.size), lines.size))
        .joinToString("\n")
        .replace(Regex("\n{3,}"), "\n\n")
        .trim()

    return PasteParse(
        amenities = out.distinct().take(40),
        textWithoutAmenities = cleaned,
    )
}

// ── Venue picker (shared) ───────────────────────────────────────────────────

@Composable
private fun VenuePicker(
    config: AppConfig,
    selected: String?,
    onSelected: (String?) -> Unit,
    types: List<String>?,
) {
    val candidates = if (types == null) config.venues
                     else config.venues.filter { it.type in types }
    if (candidates.isEmpty()) return

    val labels = listOf("None") + candidates.map { it.name }
    val currentLabel = candidates.firstOrNull { it.id == selected }?.name ?: "None"

    DropdownPicker(
        label = "Venue (optional)",
        value = currentLabel,
        options = labels,
        onSelected = { sel ->
            onSelected(
                if (sel == "None") null
                else candidates.firstOrNull { it.name == sel }?.id,
            )
        },
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
    )
}

/**
 * Chip-pill amenity entry: tap a chip's × to remove, type into the trailing
 * field + tap return (or +) to add. Replaces the older comma-separated text
 * field which was painful to edit on mobile (cursor positioning + selection
 * inside long strings on iOS was particularly janky).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun AmenityChipsInput(
    items: List<String>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var pending by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }

    Column(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        if (items.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
            ) {
                items.forEach { amenity ->
                    InputChip(
                        selected = false,
                        onClick = { onRemove(amenity) },
                        label = { Text(amenity) },
                        trailingIcon = {
                            Icon(
                                Icons.Outlined.Close,
                                contentDescription = "Remove $amenity",
                                modifier = Modifier.size(16.dp),
                            )
                        },
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            OutlinedTextField(
                value = pending,
                onValueChange = { pending = it },
                placeholder = { Text("Add an amenity (Pool, WiFi…)") },
                singleLine = true,
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.weight(1f).focusRequester(focusRequester),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    if (pending.isNotBlank()) {
                        onAdd(pending)
                        pending = ""
                    }
                }),
                trailingIcon = { ClearTrailingIcon(pending) { pending = "" } },
            )
            Button(
                onClick = {
                    if (pending.isNotBlank()) {
                        onAdd(pending)
                        pending = ""
                    }
                },
                enabled = pending.isNotBlank(),
                shape = MaterialTheme.shapes.small,
            ) { Text("Add") }
        }
    }
}
