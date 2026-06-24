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
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import com.weressobach.app.feature.games_admin.GamesAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.RpsTournament
import com.weressobach.app.model.Superlative
import com.weressobach.app.model.User
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

/**
 * Admin editor for the Games tab:
 *   1. Contests — add / edit / delete, pick a winner from the crew
 *   2. Superlatives — add / edit / delete prompts, open/close voting per prompt
 *   3. RPS bracket — multi-select crew, generate single-elim bracket, reset
 *   4. Drink Challenges — trip-level toggle for the 16-challenge weekend pack
 *
 * Every action hits the live Supabase via [GamesAdminRepository] and calls
 * `ConfigRepository.loadTrip` to refresh the in-memory StateFlow.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun GamesEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
    onRunBracket: (Contest) -> Unit,
    onRunJeopardy: (Contest) -> Unit,
    onRunTrivia: (Contest) -> Unit,
) {
    val tripId = remember(config) { repository.getCurrentTripId() }
    if (tripId == null) {
        NoTripSelected(onBack)
        return
    }
    GamesEditorScreenBody(
        repository = repository,
        config = config,
        tripId = tripId,
        onBack = onBack,
        onRunBracket = onRunBracket,
        onRunJeopardy = onRunJeopardy,
        onRunTrivia = onRunTrivia,
    )
}

/** Game types that should show a "Run bracket" entry point. Public so the
 *  Games-tab can use the same eligibility test. */
fun bracketEligible(gameType: String): Boolean = gameType in setOf(
    "smash_bros", "team_custom", "popsicle_relay", "custom",
)

fun jeopardyEligible(gameType: String): Boolean = gameType == "yangzi_jeopardy"

fun triviaEligible(gameType: String): Boolean = gameType == "kahoot_trivia"

@Composable
private fun NoTripSelected(onBack: () -> Unit) {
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
                text = "Games",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text(
                    "Select a trip first",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Games are scoped to a specific trip. Pick one from the trip list.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
private fun GamesEditorScreenBody(
    repository: ConfigRepository,
    config: AppConfig,
    tripId: String,
    onBack: () -> Unit,
    onRunBracket: (Contest) -> Unit,
    onRunJeopardy: (Contest) -> Unit,
    onRunTrivia: (Contest) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val gamesRepository = remember(repository) { GamesAdminRepository(repository) }

    var errorMessage: String? by remember { mutableStateOf(null) }
    var busy by remember { mutableStateOf(false) }

    // Dialog state
    var showAddContest by remember { mutableStateOf(false) }
    var editContest: Contest? by remember { mutableStateOf(null) }
    var deleteContest: Contest? by remember { mutableStateOf(null) }
    var pickWinnerFor: Contest? by remember { mutableStateOf(null) }

    var confirmSeedOlympics by remember { mutableStateOf(false) }

    fun <T> runAction(action: suspend () -> Result<T>, onSuccess: (T) -> Unit = {}) {
        scope.launch {
            busy = true
            val res = action()
            busy = false
            res.onSuccess(onSuccess).onFailure { errorMessage = it.message ?: "Error" }
        }
    }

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
                text = "Games",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        errorMessage?.let { msg ->
            AppCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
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

        // ── 1. Contests ──────────────────────────────────────────────────
        SectionHeader(
            icon = Icons.Filled.EmojiEvents,
            title = "Contests",
            subtitle = "Head-to-head competitions. Pick a winner when done.",
            actionLabel = "Add",
            onAction = { showAddContest = true },
            enabled = !busy
        )

        // One-tap seed for the bachelor-party Olympics game list. Always
        // available — confirmation dialog warns about duplicates.
        OutlinedButton(
            onClick = { confirmSeedOlympics = true },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Seed Olympics defaults (Trivia, Jeopardy, team games, …)")
        }

        if (config.contests.isEmpty()) {
            EmptyHint("No contests yet. Add one or seed the Olympics defaults.")
        } else {
            config.contests.forEach { contest ->
                ContestRow(
                    contest = contest,
                    guests = config.guests,
                    onEdit = { editContest = contest },
                    onDelete = { deleteContest = contest },
                    onPickWinner = { pickWinnerFor = contest },
                    onClearWinner = {
                        runAction({ gamesRepository.setWinner(contest.id, null) })
                    },
                    onRunBracket = if (bracketEligible(contest.gameType)) {
                        { onRunBracket(contest) }
                    } else null,
                    onRunJeopardy = if (jeopardyEligible(contest.gameType)) {
                        { onRunJeopardy(contest) }
                    } else null,
                    onRunTrivia = if (triviaEligible(contest.gameType)) {
                        { onRunTrivia(contest) }
                    } else null,
                )
            }
        }

        Spacer(Modifier.height(40.dp))
    }

    // ── Dialogs ──────────────────────────────────────────────────────────

    if (showAddContest) {
        ContestEditDialog(
            initial = null,
            guests = config.guests,
            onDismiss = { showAddContest = false },
            onSave = { f ->
                showAddContest = false
                runAction({
                    gamesRepository.addContest(
                        tripId, f.name, f.description, f.winnerId,
                        gameType = f.gameType, rules = f.rules,
                        topNAwarded = f.topNAwarded, punishLast = f.punishLast,
                        isTeamGame = f.isTeamGame,
                    )
                })
            }
        )
    }
    editContest?.let { c ->
        ContestEditDialog(
            initial = c,
            guests = config.guests,
            onDismiss = { editContest = null },
            onSave = { f ->
                editContest = null
                runAction({
                    gamesRepository.updateContest(
                        c.copy(
                            title = f.name,
                            description = f.description,
                            winnerId = f.winnerId,
                            status = if (f.winnerId != null) "completed" else "active",
                            gameType = f.gameType,
                            rules = f.rules,
                            topNAwarded = f.topNAwarded,
                            punishLast = f.punishLast,
                            isTeamGame = f.isTeamGame,
                        )
                    )
                })
            }
        )
    }
    deleteContest?.let { c ->
        ConfirmDeleteDialog(
            title = "Delete contest?",
            message = "Remove \"${c.title}\" from this trip. This can't be undone.",
            onDismiss = { deleteContest = null },
            onConfirm = {
                deleteContest = null
                runAction({ gamesRepository.deleteContest(c.id) })
            }
        )
    }
    pickWinnerFor?.let { c ->
        PickWinnerDialog(
            contest = c,
            guests = config.guests,
            onDismiss = { pickWinnerFor = null },
            onPick = { winnerId ->
                pickWinnerFor = null
                runAction({ gamesRepository.setWinner(c.id, winnerId) })
            }
        )
    }

    if (confirmSeedOlympics) {
        val existingCount = config.contests.size
        AlertDialog(
            onDismissRequest = { confirmSeedOlympics = false },
            title = { Text("Seed Olympics defaults?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Adds the default Olympics card stack: Trivia, " +
                            "Yangzi Jeopardy, Pokémon TCG Pocket, two team-game " +
                            "slots you can rename, plus a catchall \"Olympics " +
                            "Events\" row.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (existingCount > 0) {
                        Text(
                            "You already have $existingCount contest(s). " +
                                "These will be added on top — delete duplicates after.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmSeedOlympics = false
                    runAction(
                        action = { gamesRepository.seedOlympicsContests(tripId) },
                        onSuccess = { created ->
                            errorMessage = "Seeded ${created.size} Olympics contests."
                        },
                    )
                }) { Text("Seed") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSeedOlympics = false }) { Text("Cancel") }
            },
        )
    }
}

// ── Reusable bits ──────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    enabled: Boolean = true,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (actionLabel != null && onAction != null) {
            OutlinedButton(
                onClick = onAction,
                enabled = enabled,
                shape = MaterialTheme.shapes.small
            ) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text(actionLabel, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun EmptyHint(msg: String) {
    AppCard {
        Text(
            text = msg,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
private fun ContestRow(
    contest: Contest,
    guests: List<User>,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPickWinner: () -> Unit,
    onClearWinner: () -> Unit,
    onRunBracket: (() -> Unit)? = null,
    onRunJeopardy: (() -> Unit)? = null,
    onRunTrivia: (() -> Unit)? = null,
) {
    val winnerName = contest.winnerId?.let { id -> guests.firstOrNull { it.id == id }?.name }

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = contest.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    contest.description?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (winnerName != null) {
                    Icon(
                        Icons.Filled.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Winner: $winnerName",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onClearWinner) {
                        Text("Clear", style = MaterialTheme.typography.labelMedium)
                    }
                } else {
                    Text(
                        text = "No winner yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = onPickWinner,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text("Pick winner", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (onRunBracket != null || onRunJeopardy != null || onRunTrivia != null) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    onRunBracket?.let {
                        OutlinedButton(
                            onClick = it,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("Run bracket", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    onRunJeopardy?.let {
                        OutlinedButton(
                            onClick = it,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("Run Jeopardy", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    onRunTrivia?.let {
                        OutlinedButton(
                            onClick = it,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text("Run Trivia", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SuperlativeRow(
    superlative: Superlative,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onToggleVoting: (Boolean) -> Unit,
) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = superlative.question,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit) {
                    Icon(Icons.Filled.Refresh, contentDescription = "Edit", modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = if (superlative.votingOpen) "Voting open" else "Voting closed",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (superlative.votingOpen)
                            MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${superlative.votes.size} vote${if (superlative.votes.size == 1) "" else "s"} in",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AppSwitch(
                    checked = superlative.votingOpen,
                    onCheckedChange = onToggleVoting
                )
            }
        }
    }
}

@Composable
private fun RpsBracketCard(
    tournament: RpsTournament?,
    guests: List<User>,
    onGenerate: () -> Unit,
    onReset: () -> Unit,
    enabled: Boolean,
) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            if (tournament == null) {
                Text(
                    text = "No bracket yet",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Pick who's in and generate a single-elimination bracket. Uneven counts get one bye in round 1.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onGenerate,
                    enabled = enabled && guests.size >= 2,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Generate bracket")
                }
                if (guests.size < 2) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Need at least 2 crew members.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            } else {
                val lastRound = tournament.rounds.lastOrNull()
                val roundNumber = tournament.rounds.size
                Text(
                    text = "Active bracket",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${tournament.participants.size} player${if (tournament.participants.size == 1) "" else "s"} · Round $roundNumber · ${tournament.status}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                if (lastRound != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 0.5.dp)
                    Spacer(Modifier.height(8.dp))
                    lastRound.matches.forEachIndexed { idx, match ->
                        val p1 = guests.firstOrNull { it.id == match.player1 }?.name ?: match.player1
                        val p2 = match.player2?.let { id -> guests.firstOrNull { it.id == id }?.name ?: id }
                        val winner = match.winner?.let { id -> guests.firstOrNull { it.id == id }?.name ?: id }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${idx + 1}.",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp)
                            )
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (p2 == null) "$p1 (bye)" else "$p1  vs  $p2",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                if (winner != null) {
                                    Text(
                                        text = "Winner: $winner",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.tertiary
                                    )
                                }
                            }
                        }
                    }
                }
                tournament.champion?.let { id ->
                    val champName = guests.firstOrNull { it.id == id }?.name ?: id
                    Spacer(Modifier.height(8.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Filled.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Champion: $champName",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onGenerate,
                        enabled = enabled,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Casino, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Re-seed")
                    }
                    OutlinedButton(
                        onClick = onReset,
                        enabled = enabled,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Reset")
                    }
                }
            }
        }
    }
}

// ── Dialogs ────────────────────────────────────────────────────────────────

@OptIn(ExperimentalLayoutApi::class)
internal data class ContestEditFields(
    val name: String,
    val description: String?,
    val winnerId: String?,
    val gameType: String,
    val rules: String?,
    val topNAwarded: Int,
    val punishLast: Boolean,
    val isTeamGame: Boolean,
)

// Legacy game-type picker for the older ContestEditDialog. New surfaces
// should use GameTypes.ALL — this hardcoded list is kept only for the
// ContestEditDialog which a small number of admin flows still surface.
// smash_bros + popsicle_relay dropped per host request (May 2026).
private val GAME_TYPE_OPTIONS = listOf(
    "kahoot_trivia" to "Trivia",
    "yangzi_jeopardy" to "Yangzi Jeopardy",
    "team_custom" to "Team game (custom)",
    "golf_scramble" to "Golf — Scramble",
    "golf_wolf" to "Golf — Wolf",
    "golf_skins" to "Golf — Skins",
    "olympics_event" to "Generic event",
    "custom" to "Custom game (edit later)",
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContestEditDialog(
    initial: Contest?,
    guests: List<User>,
    onDismiss: () -> Unit,
    onSave: (ContestEditFields) -> Unit,
) {
    var name by remember { mutableStateOf(initial?.title ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var winnerId by remember { mutableStateOf(initial?.winnerId) }
    var gameType by remember { mutableStateOf(initial?.gameType ?: "custom") }
    var rules by remember { mutableStateOf(initial?.rules ?: "") }
    var topN by remember { mutableStateOf((initial?.topNAwarded ?: 3).toString()) }
    var punishLast by remember { mutableStateOf(initial?.punishLast ?: false) }
    var isTeam by remember { mutableStateOf(initial?.isTeamGame ?: false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add contest" else "Edit contest") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(name) { name = "" } },
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    trailingIcon = { ClearTrailingIcon(description) { description = "" } },
                )

                Text(text = "Game type", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GAME_TYPE_OPTIONS.forEach { (key, label) ->
                        FilterChip(
                            selected = gameType == key,
                            onClick = { gameType = key },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }

                OutlinedTextField(
                    value = rules,
                    onValueChange = { rules = it },
                    label = { Text("Rules (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2, maxLines = 5,
                    trailingIcon = { ClearTrailingIcon(rules) { rules = "" } },
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Team game", modifier = Modifier.weight(1f))
                    AppSwitch(checked = isTeam, onCheckedChange = { isTeam = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Punish last place (-2 pts)", modifier = Modifier.weight(1f))
                    AppSwitch(checked = punishLast, onCheckedChange = { punishLast = it })
                }
                OutlinedTextField(
                    value = topN,
                    onValueChange = { topN = it.filter { c -> c.isDigit() }.take(2) },
                    label = { Text("Top N awarded") },
                    placeholder = { Text("3") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(topN) { topN = "" } },
                )

                Text(
                    text = "Winner (legacy free-points flow)",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = winnerId == null,
                        onClick = { winnerId = null },
                        label = { Text("None", style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                    guests.forEach { g ->
                        FilterChip(
                            selected = winnerId == g.id,
                            onClick = { winnerId = g.id },
                            label = { Text(g.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim()
                    if (trimmed.isNotEmpty()) {
                        onSave(
                            ContestEditFields(
                                name = trimmed,
                                description = description.trim().takeIf { it.isNotEmpty() },
                                winnerId = winnerId,
                                gameType = gameType,
                                rules = rules.trim().takeIf { it.isNotEmpty() },
                                topNAwarded = topN.toIntOrNull()?.coerceIn(1, 24) ?: 3,
                                punishLast = punishLast,
                                isTeamGame = isTeam,
                            )
                        )
                    }
                },
                enabled = name.trim().isNotEmpty()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PickWinnerDialog(
    contest: Contest,
    guests: List<User>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var selected by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick winner") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    guests.forEach { g ->
                        FilterChip(
                            selected = selected == g.id,
                            onClick = { selected = g.id },
                            label = { Text(g.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selected?.let(onPick) },
                enabled = selected != null
            ) { Text("Set winner") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun SuperlativeEditDialog(
    initial: Superlative?,
    onDismiss: () -> Unit,
    onSave: (prompt: String) -> Unit,
) {
    var prompt by remember { mutableStateOf(initial?.question ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Add superlative" else "Edit superlative") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "A voting prompt for the crew to answer about each other.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Prompt") },
                    placeholder = { Text("e.g. Most likely to skip the next morning") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    trailingIcon = { ClearTrailingIcon(prompt) { prompt = "" } },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = prompt.trim()
                    if (trimmed.isNotEmpty()) onSave(trimmed)
                },
                enabled = prompt.trim().isNotEmpty()
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeedBracketDialog(
    guests: List<User>,
    onDismiss: () -> Unit,
    onSeed: (List<String>) -> Unit,
) {
    val selectedIds = remember { mutableStateOf(guests.map { it.id }.toSet()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Generate RPS bracket") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Tap to toggle. Players are shuffled before pairing.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    guests.forEach { g ->
                        val isSelected = g.id in selectedIds.value
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selectedIds.value = if (isSelected)
                                    selectedIds.value - g.id
                                else
                                    selectedIds.value + g.id
                            },
                            label = { Text(g.name, style = MaterialTheme.typography.labelSmall) },
                            leadingIcon = if (isSelected) {
                                { Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(14.dp)) }
                            } else null,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
                Text(
                    text = "${selectedIds.value.size} player${if (selectedIds.value.size == 1) "" else "s"} selected",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val ids = guests.map { it.id }.filter { it in selectedIds.value }
                    if (ids.size >= 2) onSeed(ids)
                },
                enabled = selectedIds.value.size >= 2
            ) { Text("Generate") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) { Text("Delete") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
