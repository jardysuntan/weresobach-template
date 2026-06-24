package com.weressobach.app.ui.screens.games

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.contests.ContestResultsRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.ContestTeam
import com.weressobach.app.model.PointLadder
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.theme.TeamColors
import kotlinx.coroutines.launch

/**
 * "Award places" — the Olympics scoring entry point on each contest card.
 *
 * For solo contests: one slot per place 1..topNAwarded (+ optional last
 * slot if punishLast). Each slot has a chip-row to pick a guest.
 *
 * For team contests: same, but slots pick from this contest's teams. Team
 * setup happens in a separate dialog before this runs.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AwardPlacesDialog(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onDismiss: () -> Unit,
    onAwarded: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resultsRepo = remember(repository) { ContestResultsRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }
    val ladder = remember(contest, config.pointLadder) {
        contest.pointLadder ?: config.pointLadder
    }
    val teams = remember(contest, config.contestTeams) {
        config.contestTeams.filter { it.contestId == contest.id }
    }

    // One slot per place in [1..topN]. Last-place penalty was removed from the
    // UI — even contests with a legacy punishLast=true value just show the
    // top-N podium now.
    val slotPlaces = remember(contest) {
        (1..contest.topNAwarded).toList()
    }
    val selections = remember(contest) {
        mutableStateListOf<String?>().apply {
            repeat(slotPlaces.size) { add(null) }
        }
    }

    var busy by remember { mutableStateOf(false) }
    var error: String? by remember { mutableStateOf(null) }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = {
            Column {
                Text("Award places")
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (contest.isTeamGame && teams.isEmpty()) {
                    Text(
                        text = "This is a team game but no teams are set up yet. Tap \"Manage teams\" on the contest card first.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    return@Column
                }

                Text(
                    text = "Pick the ${if (contest.isTeamGame) "team" else "player"} for each place. Points come from this game's point ladder.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                slotPlaces.forEachIndexed { idx, place ->
                    val pts = ladder.pointsFor(place)
                    val placeLabel = if (place == -1) "Last place" else placeLabel(place)
                    Column {
                        Row {
                            Text(
                                text = placeLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "${if (pts >= 0) "+" else ""}$pts pts",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (pts >= 0)
                                    MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (contest.isTeamGame) {
                                teams.forEach { team ->
                                    FilterChip(
                                        selected = selections[idx] == team.id,
                                        onClick = {
                                            selections[idx] = if (selections[idx] == team.id) null else team.id
                                        },
                                        label = { Text(team.name) },
                                        colors = FilterChipDefaults.filterChipColors(),
                                    )
                                }
                            } else {
                                config.guests.forEach { guest ->
                                    FilterChip(
                                        selected = selections[idx] == guest.id,
                                        onClick = {
                                            selections[idx] = if (selections[idx] == guest.id) null else guest.id
                                        },
                                        label = { Text(guest.name) },
                                        colors = FilterChipDefaults.filterChipColors(),
                                    )
                                }
                            }
                        }
                    }
                }

                error?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && tripId != null,
                onClick = {
                    val tid = tripId ?: return@Button
                    val placements = slotPlaces.zip(selections).mapNotNull { (p, sel) ->
                        if (sel == null) null else p to sel
                    }
                    if (placements.isEmpty()) {
                        error = "Pick at least one place."
                        return@Button
                    }
                    busy = true
                    error = null
                    scope.launch {
                        val res = if (contest.isTeamGame) {
                            resultsRepo.awardTeam(tid, contest, teams, placements, ladder)
                        } else {
                            resultsRepo.awardSolo(tid, contest, placements, ladder)
                        }
                        busy = false
                        res.onFailure { e -> error = e.message ?: "Award failed" }
                        if (res.isSuccess) onAwarded()
                    }
                },
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        modifier = Modifier.height(16.dp).width(16.dp),
                    )
                } else {
                    Text("Award")
                }
            }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Manage-teams dialog for a team contest. Add/remove teams, assign crew
 * to each. Always called *before* AwardPlacesDialog for team games.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ManageTeamsDialog(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val resultsRepo = remember(repository) { ContestResultsRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }
    val teams = remember(contest, config.contestTeams) {
        config.contestTeams.filter { it.contestId == contest.id }
    }

    var newName by remember { mutableStateOf("") }
    var newColor by remember { mutableStateOf("") }
    val newMembers = remember { mutableStateListOf<String>() }
    // Auto-derive the team name from selected members' first names until the
    // host types their own. Cleared back to true after each team add.
    var userEditedName by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error: String? by remember { mutableStateOf(null) }

    // Every guest already on a team in this contest is "claimed" and shouldn't
    // appear in the new-team chip row. Memoized off the same trigger that
    // refreshes the teams list so it stays in sync with realtime.
    val assignedIds = remember(teams) {
        teams.flatMap { it.memberIds }.toSet()
    }
    val unassignedGuests = remember(config.guests, assignedIds) {
        config.guests.filter { it.id !in assignedIds }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Teams — ${contest.title}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (teams.isNotEmpty()) {
                    Text(
                        "Existing teams",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    teams.forEach { team ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                val teamColor = TeamColors.parse(team.color)
                                if (teamColor != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .background(teamColor),
                                    )
                                    Spacer(Modifier.width(8.dp))
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "${team.name}  · ${team.memberIds.size} member${if (team.memberIds.size == 1) "" else "s"}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    val memberNames = team.memberIds.mapNotNull { id ->
                                        config.guests.firstOrNull { it.id == id }?.name
                                    }
                                    if (memberNames.isNotEmpty()) {
                                        Text(
                                            text = memberNames.joinToString(", "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                TextButton(
                                    enabled = !busy,
                                    onClick = {
                                        busy = true
                                        scope.launch {
                                            val res = resultsRepo.deleteTeam(team.id)
                                            busy = false
                                            res.onFailure { error = it.message ?: "Delete failed" }
                                        }
                                    }
                                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }

                Text(
                    "New team",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                OutlinedTextField(
                    value = newName,
                    onValueChange = {
                        newName = it
                        userEditedName = true
                    },
                    label = { Text("Team name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        ClearTrailingIcon(newName) {
                            newName = ""
                            userEditedName = false
                        }
                    },
                )
                Text(
                    text = "Team color",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TeamColors.PALETTE.forEach { hex ->
                        val selected = newColor.equals(hex, ignoreCase = true)
                        val swatch = TeamColors.parse(hex) ?: Color.Gray
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (selected) 3.dp else 0.dp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    shape = CircleShape,
                                )
                                .clickable {
                                    newColor = if (selected) "" else hex
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Icon(
                                    Icons.Filled.Check,
                                    contentDescription = "Selected",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
                Text(
                    text = if (unassignedGuests.isEmpty())
                        "Members — everyone is already on a team"
                    else
                        "Members (${unassignedGuests.size} unassigned)",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (unassignedGuests.isEmpty()) {
                    Text(
                        text = "Delete a team above to free up its members.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        unassignedGuests.forEach { g ->
                            FilterChip(
                                selected = newMembers.contains(g.id),
                                onClick = {
                                    if (newMembers.contains(g.id)) newMembers.remove(g.id)
                                    else newMembers.add(g.id)
                                    if (!userEditedName) {
                                        newName = autoTeamName(newMembers, config.guests)
                                    }
                                },
                                label = { Text(g.name) },
                                colors = FilterChipDefaults.filterChipColors(),
                            )
                        }
                    }
                }
                error?.let { msg ->
                    Text(msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !busy && tripId != null && newName.isNotBlank() && newMembers.isNotEmpty(),
                onClick = {
                    val tid = tripId ?: return@Button
                    // Guard against the race where someone gets added to a
                    // team via realtime after the host already picked them
                    // here — we don't want to double-assign.
                    val safeMembers = newMembers.toList().filter { it !in assignedIds }
                    if (safeMembers.isEmpty()) {
                        error = "Pick at least one unassigned member."
                        return@Button
                    }
                    busy = true
                    error = null
                    scope.launch {
                        val res = resultsRepo.createTeam(
                            tripId = tid,
                            contestId = contest.id,
                            name = newName,
                            color = newColor.ifBlank { null },
                            memberIds = safeMembers,
                        )
                        busy = false
                        res.onFailure { error = it.message ?: "Create failed" }
                        if (res.isSuccess) {
                            newName = ""
                            newColor = ""
                            newMembers.clear()
                            userEditedName = false
                        }
                    }
                }
            ) { Text("Add team") }
        },
        dismissButton = {
            TextButton(enabled = !busy, onClick = onDismiss) { Text("Done") }
        }
    )
}

private fun autoTeamName(
    memberIds: List<String>,
    guests: List<com.weressobach.app.model.User>,
): String {
    val firstNames = memberIds.mapNotNull { id ->
        guests.firstOrNull { it.id == id }?.name?.trim()?.split(" ")?.firstOrNull()
    }
    return when {
        firstNames.isEmpty() -> ""
        firstNames.size <= 3 -> firstNames.joinToString(" + ")
        else -> firstNames.take(3).joinToString(" + ") + " +${firstNames.size - 3}"
    }
}

private fun placeLabel(place: Int): String = when (place) {
    1 -> "1st"
    2 -> "2nd"
    3 -> "3rd"
    21 -> "21st"
    22 -> "22nd"
    23 -> "23rd"
    else -> "${place}th"
}
