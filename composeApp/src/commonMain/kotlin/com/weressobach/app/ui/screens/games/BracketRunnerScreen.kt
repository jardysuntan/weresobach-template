package com.weressobach.app.ui.screens.games

import androidx.compose.foundation.ExperimentalFoundationApi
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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.weressobach.app.feature.bracket.BracketLocalStore
import com.weressobach.app.feature.bracket.buildBracket
import com.weressobach.app.feature.bracket.cascadeWinners
import com.weressobach.app.feature.contests.ContestResultsRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.BracketMatch
import com.weressobach.app.model.BracketState
import com.weressobach.app.model.Contest
import com.weressobach.app.model.ContestTeam
import com.weressobach.app.ui.components.AppCard
import kotlinx.coroutines.launch

/**
 * Single-elimination bracket runner used by Smash Bros, Beer Die, Pokémon
 * TCG Pocket — any contest where a host wants to seed a bracket, advance
 * winners round-by-round, and finalize with auto-awarded 1st/2nd places.
 *
 * State is local-only (PlatformPreferences) — the host's phone owns the
 * bracket. Final placements get written to Supabase via
 * ContestResultsRepository when the host hits "Finalize."
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun BracketRunnerScreen(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onBack: () -> Unit,
    readOnly: Boolean = false,
) {
    val store = remember { BracketLocalStore(AppDependencies.preferences) }
    val resultsRepo = remember(repository) { ContestResultsRepository(repository) }
    val scope = rememberCoroutineScope()

    // Server-synced bracket state lives on contests.bracketState. Realtime
    // (contests is in SupabaseRealtime.watchedTables) reloads the trip
    // config when any contest row changes, so the `contest` param naturally
    // refreshes when another client (or this client) pushes an update. We
    // keep a local mirror as offline fallback + to avoid flicker between
    // pick and PATCH round-trip.
    var state by remember(contest.id) {
        mutableStateOf(contest.bracketState ?: store.load(contest.id))
    }
    // When the server pushes a new bracketState (other client picked a
    // winner, or our own PATCH echoed back), pull it into local state.
    LaunchedEffect(contest.id, contest.bracketState) {
        contest.bracketState?.let { state = it }
    }
    // Migration handoff: brackets created before bracketState existed on the
    // contests row live only in the organizer's localStorage. On first open
    // after this build ships, push the local state up so non-organizer
    // viewers can see it. Organizer-only; read-only viewers shouldn't write.
    LaunchedEffect(contest.id) {
        val local = state
        if (!readOnly && local != null && contest.bracketState == null) {
            repository.upsertContest(contest.copy(bracketState = local))
        }
    }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmFinalize by remember { mutableStateOf(false) }

    // For team contests, bracket entries are teamIds; otherwise guestIds.
    val contestTeams = remember(config.contestTeams, contest.id) {
        config.contestTeams.filter { it.contestId == contest.id }
    }
    fun nameOf(id: String?): String {
        if (id == null) return "—"
        return if (contest.isTeamGame) {
            contestTeams.firstOrNull { it.id == id }?.name ?: "—"
        } else {
            config.guests.firstOrNull { it.id == id }?.name ?: "—"
        }
    }

    fun update(next: BracketState) {
        state = next
        store.save(next)
        // Sync to server so other clients see the update via realtime.
        // Read-only viewers never call update(), so this only fires for
        // the organizer.
        scope.launch {
            repository.upsertContest(contest.copy(bracketState = next))
        }
    }

    fun pickWinner(roundIdx: Int, matchIdx: Int, winnerId: String) {
        val s = state ?: return
        val rounds = s.rounds.map { r -> r.copy(matches = r.matches.toMutableList()) }.toMutableList()
        val match = rounds[roundIdx].matches[matchIdx]
        val updated = match.copy(winnerId = winnerId)
        rounds[roundIdx] = rounds[roundIdx].copy(
            matches = rounds[roundIdx].matches.toMutableList().also { it[matchIdx] = updated }
        )
        update(s.copy(rounds = cascadeWinners(rounds)))
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Bracket",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!readOnly && state != null && !(state?.finalized ?: false)) {
                IconButton(onClick = { confirmReset = true }) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset bracket")
                }
            }
        }

        if (!contest.rules.isNullOrBlank()) {
            AppCard {
                Column(Modifier.padding(16.dp)) {
                    Text("Rules", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(4.dp))
                    Text(contest.rules ?: "", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        error?.let { msg ->
            AppCard {
                Row(
                    Modifier.fillMaxWidth().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(msg, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { error = null }) { Text("Dismiss") }
                }
            }
        }

        val current = state
        if (current == null || current.players.isEmpty()) {
            if (readOnly) {
                AppCard {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "The organizer hasn't started this bracket yet. Check back once they've seeded teams.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                SeedingPanel(
                    config = config,
                    contest = contest,
                    onStart = { selected ->
                        if (selected.size < 2) {
                            error = "Pick at least 2 ${if (contest.isTeamGame) "teams" else "players"} to start a bracket."
                        } else {
                            update(buildBracket(contest.id, selected))
                        }
                    },
                )
            }
        } else {
            BracketBody(
                state = current,
                nameOf = ::nameOf,
                onPick = if (readOnly) { _, _, _ -> } else ::pickWinner,
                onFinalize = { confirmFinalize = true },
                saving = saving,
                readOnly = readOnly,
            )
        }
    }

    if (confirmReset && state != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset bracket?") },
            text = { Text("Clears all matches and lets you re-seed players. Final placements (if any) stay in the leaderboard until you finalize again.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    store.clear(contest.id)
                    state = null
                }) { Text("Reset") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text("Cancel") }
            },
        )
    }

    if (confirmFinalize) {
        val s = state
        val winnerId = s?.rounds?.lastOrNull()?.matches?.firstOrNull()?.winnerId
        val finalMatch = s?.rounds?.lastOrNull()?.matches?.firstOrNull()
        val runnerUpId = if (winnerId != null && finalMatch != null) {
            if (finalMatch.playerA == winnerId) finalMatch.playerB else finalMatch.playerA
        } else null
        // Single-elim has no 3rd-place playoff, so the two semifinal losers
        // tie for 3rd. Both get place=3 points from the ladder.
        val semifinalLosers: List<String> = if (s != null && s.rounds.size >= 2) {
            val semiRound = s.rounds[s.rounds.size - 2]
            semiRound.matches.mapNotNull { m ->
                val w = m.winnerId ?: return@mapNotNull null
                if (m.playerA != null && m.playerA != w) m.playerA
                else if (m.playerB != null && m.playerB != w) m.playerB
                else null
            }
        } else emptyList()

        AlertDialog(
            onDismissRequest = { confirmFinalize = false },
            title = { Text("Finalize bracket?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (winnerId == null) {
                        Text("The final match doesn't have a winner yet — pick one before finalizing.")
                    } else {
                        Text("🥇 1st — ${nameOf(winnerId)}", fontWeight = FontWeight.SemiBold)
                        Text("🥈 2nd — ${nameOf(runnerUpId)}", fontWeight = FontWeight.SemiBold)
                        semifinalLosers.forEach { id ->
                            Text("🥉 3rd — ${nameOf(id)}", fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            if (semifinalLosers.size > 1)
                                "Awards 1st/2nd/3rd (tied) via the trip's point ladder."
                            else
                                "Awards 1st/2nd/3rd via the trip's point ladder.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = winnerId != null && !saving,
                    onClick = {
                        confirmFinalize = false
                        val tripId = repository.getCurrentTripId() ?: return@TextButton
                        val placements = buildList {
                            winnerId?.let { add(1 to it) }
                            runnerUpId?.let { add(2 to it) }
                            semifinalLosers.forEach { add(3 to it) }
                        }
                        val ladder = contest.pointLadder ?: config.pointLadder
                        scope.launch {
                            saving = true
                            val r = if (contest.isTeamGame) {
                                resultsRepo.awardTeam(
                                    tripId = tripId,
                                    contest = contest,
                                    teams = contestTeams,
                                    teamPlacements = placements,
                                    ladder = ladder,
                                )
                            } else {
                                resultsRepo.awardSolo(
                                    tripId = tripId,
                                    contest = contest,
                                    placements = placements,
                                    ladder = ladder,
                                )
                            }
                            saving = false
                            r.onSuccess {
                                update((state ?: return@onSuccess).copy(finalized = true))
                            }.onFailure { error = "Award failed: ${it.message ?: "unknown"}" }
                        }
                    },
                ) { Text("Finalize") }
            },
            dismissButton = {
                TextButton(onClick = { confirmFinalize = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeedingPanel(
    config: AppConfig,
    contest: Contest,
    onStart: (List<String>) -> Unit,
) {
    val selected = remember(contest.id) { mutableStateOf(setOf<String>()) }
    val teams = remember(config.contestTeams, contest.id) {
        config.contestTeams.filter { it.contestId == contest.id }
    }
    val isTeams = contest.isTeamGame
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(if (isTeams) "Pick teams" else "Pick players", fontWeight = FontWeight.SemiBold)
            Text(
                if (isTeams)
                    "Order in the chip list = seeding order. Bracket auto-generates with byes if the count isn't a power of 2."
                else
                    "Order in the chip list = seeding order. Bracket auto-generates with byes if the count isn't a power of 2.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (isTeams && teams.isEmpty()) {
                Text(
                    "No teams set up yet. Go back to the contest card and tap \"Manage teams\" first.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            } else {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (isTeams) {
                        teams.forEach { team ->
                            val isSel = team.id in selected.value
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    selected.value = if (isSel) selected.value - team.id else selected.value + team.id
                                },
                                label = { Text(team.name) },
                            )
                        }
                    } else {
                        config.guests.forEach { g ->
                            val isSel = g.id in selected.value
                            FilterChip(
                                selected = isSel,
                                onClick = {
                                    selected.value = if (isSel) selected.value - g.id else selected.value + g.id
                                },
                                label = { Text(g.name) },
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Button(
                enabled = selected.value.isNotEmpty(),
                onClick = {
                    val ordered = if (isTeams) {
                        teams.map { it.id }.filter { it in selected.value }
                    } else {
                        config.guests.map { it.id }.filter { it in selected.value }
                    }
                    onStart(ordered)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Start bracket (${selected.value.size})") }
        }
    }
}

@Composable
private fun BracketBody(
    state: BracketState,
    nameOf: (String?) -> String,
    onPick: (roundIdx: Int, matchIdx: Int, winnerId: String) -> Unit,
    onFinalize: () -> Unit,
    saving: Boolean,
    readOnly: Boolean = false,
) {
    state.rounds.forEachIndexed { rIdx, round ->
        val label = roundLabel(rIdx, state.rounds.size)
        Text(label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        round.matches.forEachIndexed { mIdx, match ->
            MatchCard(
                match = match,
                nameOf = nameOf,
                enabled = !readOnly && !state.finalized && match.playerA != null && match.playerB != null,
                onPickA = { match.playerA?.let { onPick(rIdx, mIdx, it) } },
                onPickB = { match.playerB?.let { onPick(rIdx, mIdx, it) } },
            )
        }
    }
    if (state.finalized) {
        Text(
            "✓ Finalized — placements awarded.",
            color = MaterialTheme.colorScheme.tertiary,
            fontWeight = FontWeight.SemiBold,
        )
    } else if (!readOnly) {
        Button(
            onClick = onFinalize,
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (saving) "Awarding…" else "Finalize & award")
        }
    }
}

@Composable
private fun MatchCard(
    match: BracketMatch,
    nameOf: (String?) -> String,
    enabled: Boolean,
    onPickA: () -> Unit,
    onPickB: () -> Unit,
) {
    AppCard {
        Column(Modifier.padding(12.dp)) {
            PlayerSlot(
                name = nameOf(match.playerA),
                isWinner = match.winnerId != null && match.winnerId == match.playerA,
                isLoser = match.winnerId != null && match.winnerId != match.playerA,
                enabled = enabled,
                onClick = onPickA,
            )
            Spacer(Modifier.height(6.dp))
            Text("vs", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(6.dp))
            PlayerSlot(
                name = nameOf(match.playerB),
                isWinner = match.winnerId != null && match.winnerId == match.playerB,
                isLoser = match.winnerId != null && match.winnerId != match.playerB,
                enabled = enabled,
                onClick = onPickB,
            )
        }
    }
}

@Composable
private fun PlayerSlot(
    name: String,
    isWinner: Boolean,
    isLoser: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val container = when {
        isWinner -> MaterialTheme.colorScheme.tertiaryContainer
        isLoser -> MaterialTheme.colorScheme.surfaceVariant
        else -> MaterialTheme.colorScheme.surface
    }
    val labelColor = when {
        isWinner -> MaterialTheme.colorScheme.onTertiaryContainer
        isLoser -> MaterialTheme.colorScheme.onSurfaceVariant
        else -> MaterialTheme.colorScheme.onSurface
    }
    Box(
        Modifier.fillMaxWidth(),
    ) {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (isWinner) {
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = labelColor,
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = name,
                fontWeight = if (isWinner) FontWeight.SemiBold else FontWeight.Normal,
                color = labelColor,
            )
        }
        // Container color hint via a subtle background — Material3 OutlinedButton
        // doesn't expose a container color cleanly, so we lean on text color
        // and the trophy icon to communicate winner. (Compose-iOS workaround.)
        @Suppress("UNUSED_EXPRESSION") container
    }
}

private fun roundLabel(idx: Int, total: Int): String = when (idx) {
    total - 1 -> "Final"
    total - 2 -> "Semifinals"
    total - 3 -> "Quarterfinals"
    0 -> "Round 1"
    else -> "Round ${idx + 1}"
}
