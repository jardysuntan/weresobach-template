package com.weressobach.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.StickyNote2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.feature.golf_admin.GolfAdminRepository
import com.weressobach.app.util.DateUtil
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.GolfGameMode
import com.weressobach.app.model.GolfRound
import com.weressobach.app.model.GolfTeam
import com.weressobach.app.model.User
import com.weressobach.app.ui.theme.TeamColors
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip
import com.weressobach.app.ui.animation.StaggeredItem
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

@Composable
fun GolfScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    isOrganizer: Boolean = false,
    onOpenHoleByHole: (url: String, title: String) -> Unit,
    onOpenScorecard: (roundId: String) -> Unit
) {
    val rounds = config.golfRounds.sortedBy { it.date }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 24.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 20.dp,
                end = 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        StaggeredItem(index = 0) {
            Column {
                Text(
                    text = "Golf",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                val golfDays = rounds.mapNotNull { round ->
                    val event = config.events.firstOrNull { it.id == round.id }
                    event?.date?.let { DateUtil.dayOfWeek(it) }
                }.distinct().joinToString(" & ")
                Text(
                    text = "${rounds.size} rounds" + if (golfDays.isNotEmpty()) " | $golfDays" else "",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (rounds.isEmpty()) {
            StaggeredItem(index = 1) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = "No rounds scheduled",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Golf rounds will appear here when confirmed",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        rounds.forEachIndexed { index, round ->
            StaggeredItem(index = index + 1) {
                val venue = config.venues.firstOrNull { v -> v.id == round.venueId }
                // Defensive: only happens if a round survives without its
                // venue (corrupt edit). Friendlier than the old "TBD".
                val courseName = venue?.name?.takeIf { it.isNotBlank() }
                    ?: "Course details pending"
                GolfRoundCard(
                    round = round,
                    roundNumber = index + 1,
                    courseName = courseName,
                    guests = config.guests,
                    isOrganizer = isOrganizer,
                    onOpenHoleByHole = onOpenHoleByHole,
                    onOpenScorecard = { onOpenScorecard(round.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GolfRoundCard(
    round: GolfRound,
    roundNumber: Int,
    courseName: String,
    guests: List<User>,
    isOrganizer: Boolean,
    onOpenHoleByHole: (url: String, title: String) -> Unit,
    onOpenScorecard: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200)
    )

    // formatDayHeader gives "Wednesday, May 27" — split into the day-of-week
    // half (already shown elsewhere) and the month-day half so the card stays
    // compact on narrow screens. Replaces an old hardcoded "May" prefix that
    // broke for any month outside May.
    val fullHeader = DateUtil.formatDayHeader(round.date)  // "Wednesday, May 27"
    val dayLabel = fullHeader.substringBefore(", ")        // "Wednesday"
    val dateLabel = fullHeader.substringAfter(", ")        // "May 27"

    val gameMode = GolfGameMode.parse(round.gameMode)

    AppCard(onClick = { expanded = !expanded }) {
        Column(Modifier.padding(16.dp)) {
            // Header
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.GolfCourse,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "Round $roundNumber",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "$dayLabel, $dateLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (isOrganizer) {
                    IconButton(onClick = { showEdit = true }) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit round",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.size(24.dp).rotate(rotation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            // Course + tee time + game mode + format
            Text(
                text = courseName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (round.teeTime != null) {
                    AppChip(
                        label = "Tee: ${formatTime12(round.teeTime)}",
                        icon = Icons.Rounded.AccessTime
                    )
                }
                AppChip(
                    label = gameMode.label,
                    icon = Icons.Rounded.GolfCourse
                )
                // Only show free-text "format" when it adds info beyond gameMode.
                if (round.format != null &&
                    round.format.trim().lowercase() != gameMode.label.lowercase()) {
                    AppChip(label = round.format.replaceFirstChar { it.uppercase() })
                }
            }

            // Expandable details
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(250)),
                exit = shrinkVertically(animationSpec = tween(200))
            ) {
                Column(Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 0.5.dp
                    )
                    Spacer(Modifier.height(12.dp))

                    // Rules / notes
                    if (round.notes != null) {
                        SectionLabel("Rules & notes", Icons.Outlined.Info)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = round.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 22.dp, bottom = 8.dp)
                        )
                    }

                    // Dress code
                    if (round.dressCode != null) {
                        InfoRow(Icons.Rounded.Checkroom, round.dressCode)
                        Spacer(Modifier.height(12.dp))
                    }

                    // Pairings — defensive fallback: if pairings empty but
                    // players exist, render a single "Group 1" with everyone.
                    // Cards edited in admin can land here with an empty list.
                    val effectivePairings = if (round.pairings.isNotEmpty()) round.pairings
                        else if (round.playerIds.isNotEmpty()) listOf(round.playerIds)
                        else emptyList()
                    if (effectivePairings.isNotEmpty()) {
                        SectionLabel("Pairings", Icons.Rounded.Groups)
                        Spacer(Modifier.height(6.dp))
                        effectivePairings.forEachIndexed { groupIdx, group ->
                            val names = group.mapNotNull { pid ->
                                guests.firstOrNull { g -> g.id == pid }
                            }.joinToString(", ") { g ->
                                // Only render the parenthetical when nickname
                                // is meaningfully different from name. Empty
                                // strings or duplicates of the name produce
                                // ugly trailing "()" artifacts otherwise.
                                val nick = g.nickname?.takeIf {
                                    it.isNotBlank() && !it.equals(g.name, ignoreCase = true)
                                }
                                if (nick != null) "${g.name} ($nick)" else g.name
                            }
                            Text(
                                text = "Group ${groupIdx + 1}: $names",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp, bottom = 4.dp)
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Creator-only "Edit round" — duplicates the small pencil
                    // in the header so the affordance is obvious from inside
                    // the expanded card too.
                    if (isOrganizer) {
                        Spacer(Modifier.height(4.dp))
                        androidx.compose.material3.OutlinedButton(
                            onClick = { showEdit = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Edit game mode, partners & rules")
                        }
                    }

                    // Open Scorecard button
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = onOpenScorecard,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            Icons.Rounded.StickyNote2,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Scorecard")
                    }

                    // Open Hole-by-Hole button
                    if (round.holeByHoleUrl != null) {
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                onOpenHoleByHole(
                                    round.holeByHoleUrl,
                                    "Round $roundNumber -- $courseName"
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                Icons.Outlined.OpenInBrowser,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Open Hole-by-Hole")
                        }
                    }
                }
            }
        }
    }

    if (showEdit) {
        RoundQuickEditDialog(
            round = round,
            courseName = courseName,
            guests = guests,
            onDismiss = { showEdit = false },
        )
    }
}

/**
 * Creator-only quick-edit dialog launched from the round card. Lets the host
 * change three things in one place: game mode, playing partners (pairings),
 * and a rules note. Heavier edits (date/time/course) still go through the
 * full admin editor.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoundQuickEditDialog(
    round: GolfRound,
    courseName: String,
    guests: List<User>,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val adminRepo = remember { GolfAdminRepository(AppDependencies.configRepository) }

    var gameMode by remember(round.id) { mutableStateOf(GolfGameMode.parse(round.gameMode)) }
    var rulesNote by remember(round.id) { mutableStateOf(round.notes.orEmpty()) }

    // Per-pairing team metadata (name + color). Lives in gameConfig under
    // `team_<idx>_name` / `team_<idx>_color` keys — no schema change needed.
    // We hydrate from existing config and merge back on save.
    val teamNames = remember(round.id, round.gameConfig) {
        mutableStateMapOf<Int, String>().apply {
            (0..3).forEach { idx ->
                val v = round.gameConfig[GolfTeam.nameKey(idx)]
                if (!v.isNullOrBlank()) put(idx, v)
            }
        }
    }
    val teamColors = remember(round.id, round.gameConfig) {
        mutableStateMapOf<Int, String>().apply {
            (0..3).forEach { idx ->
                val v = round.gameConfig[GolfTeam.colorKey(idx)]
                if (!v.isNullOrBlank()) put(idx, v)
            }
        }
    }

    // Pairings → assignment map (guestId → groupIndex 0..3, or null).
    // Only show users who are already on the round or flagged as golfers, but
    // if neither set is populated, fall back to all guests so the host can
    // build pairings from scratch.
    val golferGuests = remember(guests, round) {
        val onRound = guests.filter { it.id in round.playerIds }
        val likelyGolfers = guests.filter { it.isGolfer || it.handicap != null }
        when {
            onRound.isNotEmpty() -> onRound + likelyGolfers.filter { it !in onRound }
            likelyGolfers.isNotEmpty() -> likelyGolfers
            else -> guests
        }
    }
    val initialAssignments = remember(round.id, round.pairings) {
        val m = mutableMapOf<String, Int?>()
        golferGuests.forEach { g -> m[g.id] = null }
        round.pairings.forEachIndexed { idx, group ->
            group.forEach { id -> m[id] = idx }
        }
        m
    }
    var assignments by remember(round.id) { mutableStateOf<Map<String, Int?>>(initialAssignments) }
    var modeMenuOpen by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = {
            Column {
                Text("Edit round", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = courseName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Game mode
                Column {
                    Text(
                        text = "Game mode",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(6.dp))
                    Box {
                        OutlinedTextField(
                            value = gameMode.label,
                            onValueChange = {},
                            readOnly = true,
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { modeMenuOpen = true },
                            shape = MaterialTheme.shapes.small,
                            trailingIcon = {
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    modifier = Modifier.clickable { modeMenuOpen = true }
                                )
                            },
                        )
                        DropdownMenu(
                            expanded = modeMenuOpen,
                            onDismissRequest = { modeMenuOpen = false },
                        ) {
                            GolfGameMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text(mode.label) },
                                    onClick = {
                                        gameMode = mode
                                        modeMenuOpen = false
                                    },
                                )
                            }
                        }
                    }
                }

                // Playing partners — tap to cycle Unassigned → G1 → G2 → G3 → G4
                Column {
                    Text(
                        text = "Playing partners",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Tap a name to cycle group: G1 → G2 → G3 → G4 → off",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    if (golferGuests.isEmpty()) {
                        Text(
                            text = "No crew yet — add crew before assigning groups.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            golferGuests.forEach { g ->
                                val group = assignments[g.id]
                                val label = when (group) {
                                    null -> displayName(g)
                                    else -> "${displayName(g)} • G${group + 1}"
                                }
                                AppChip(
                                    label = label,
                                    selected = group != null,
                                    onClick = {
                                        val next = when (group) {
                                            null -> 0
                                            3 -> null
                                            else -> group + 1
                                        }
                                        assignments = assignments.toMutableMap().apply {
                                            put(g.id, next)
                                        }
                                    },
                                )
                            }
                        }
                    }
                }

                // Teams — only relevant when the game mode is team-aware.
                // For Scramble/Alt-shot/Vegas the scorecard collapses to one
                // column per team. For Four-ball each team also gets a
                // "team best" derived row. Either way, give the host a
                // place to name + color each pairing.
                if (gameMode.hasTeams) {
                    val activeGroups = (0..3).filter { idx ->
                        assignments.values.any { it == idx }
                    }
                    Column {
                        Text(
                            text = "Teams",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = if (gameMode.isTeamScoring)
                                "One score per team per hole. Each team shows as its own column on the scorecard."
                            else
                                "Each player still plays their own ball; the team's hole score is the min of partners.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (activeGroups.isEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "Assign crew to a group above to start naming teams.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Spacer(Modifier.height(10.dp))
                            activeGroups.forEach { idx ->
                                TeamConfigRow(
                                    index = idx,
                                    name = teamNames[idx] ?: "",
                                    onNameChange = { v ->
                                        if (v.isBlank()) teamNames.remove(idx)
                                        else teamNames[idx] = v
                                    },
                                    color = teamColors[idx],
                                    onColorChange = { hex ->
                                        if (hex == null) teamColors.remove(idx)
                                        else teamColors[idx] = hex
                                    },
                                    memberNames = assignments
                                        .filter { it.value == idx }
                                        .keys
                                        .mapNotNull { id -> guests.firstOrNull { it.id == id }?.name },
                                )
                                if (idx != activeGroups.last()) {
                                    Spacer(Modifier.height(10.dp))
                                }
                            }
                        }
                    }
                }

                // Rules note
                Column {
                    Text(
                        text = "Rules & notes",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Wagers, mulligan policy, dress code, anything the group needs to know.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = rulesNote,
                        onValueChange = { rulesNote = it },
                        placeholder = { Text("e.g. $20 skins, 1 mulligan/9, no gimmes inside the leather") },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = { ClearTrailingIcon(rulesNote) { rulesNote = "" } },
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving,
                onClick = {
                    saving = true
                    errorMsg = null
                    scope.launch {
                        val newPairings = assignmentsToGroups(assignments)
                        val newNotes = rulesNote.trim().ifBlank { null }
                        // Merge team metadata into gameConfig. Strip stale
                        // team_*_{name,color} entries for groups that no
                        // longer exist, then layer in the user's picks.
                        val baseConfig = round.gameConfig.filterKeys { k ->
                            !k.startsWith("team_")
                        }.toMutableMap()
                        if (gameMode.hasTeams) {
                            teamNames.forEach { (idx, name) ->
                                if (name.isNotBlank() && newPairings.getOrNull(idx)?.isNotEmpty() == true) {
                                    baseConfig[GolfTeam.nameKey(idx)] = name
                                }
                            }
                            teamColors.forEach { (idx, hex) ->
                                if (hex.isNotBlank() && newPairings.getOrNull(idx)?.isNotEmpty() == true) {
                                    baseConfig[GolfTeam.colorKey(idx)] = hex
                                }
                            }
                        }
                        val result = adminRepo.quickUpdateRound(
                            round = round,
                            gameMode = gameMode.storage,
                            notes = newNotes,
                            pairings = newPairings,
                            gameConfig = baseConfig,
                        )
                        saving = false
                        result.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { errorMsg = it.message ?: "Failed to save" },
                        )
                    }
                }
            ) {
                if (saving) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                }
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

private fun displayName(u: User): String = u.nickname?.takeIf {
    it.isNotBlank() && !it.equals(u.name, ignoreCase = true)
}?.let { "${u.name} ($it)" } ?: u.name

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamConfigRow(
    index: Int,
    name: String,
    onNameChange: (String) -> Unit,
    color: String?,
    onColorChange: (String?) -> Unit,
    memberNames: List<String>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Group ${index + 1}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = memberNames.joinToString(", "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            placeholder = { Text(GolfTeam.defaultName(index)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            trailingIcon = { ClearTrailingIcon(name) { onNameChange("") } },
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            TeamColors.PALETTE.forEach { hex ->
                val selected = color.equals(hex, ignoreCase = true)
                val swatch = TeamColors.parse(hex) ?: return@forEach
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(
                            width = if (selected) 2.5.dp else 0.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                        )
                        .clickable {
                            onColorChange(if (selected) null else hex)
                        },
                )
            }
        }
    }
}

private fun assignmentsToGroups(assignments: Map<String, Int?>): List<List<String>> {
    val byGroup = (0..3).map { idx ->
        assignments.filter { it.value == idx }.keys.toList()
    }
    val lastNonEmpty = byGroup.indexOfLast { it.isNotEmpty() }
    return if (lastNonEmpty < 0) emptyList() else byGroup.take(lastNonEmpty + 1)
}

@Composable
private fun SectionLabel(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun InfoRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String
) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp).padding(top = 2.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private fun dayOfWeekFromDate(date: String): String = DateUtil.dayOfWeekFull(date)

private fun formatTime12(time: String): String {
    val parts = time.split(":")
    if (parts.size < 2) return time
    val hour = parts[0].toIntOrNull() ?: return time
    val minute = parts[1]
    val period = if (hour < 12) "AM" else "PM"
    val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return if (minute == "00") "$displayHour $period" else "$displayHour:$minute $period"
}
