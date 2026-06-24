package com.weressobach.app.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.bracket.BracketLocalStore
import com.weressobach.app.feature.games_admin.GamesAdminRepository
import com.weressobach.app.feature.games_admin.isOptionalContest
import com.weressobach.app.feature.games_admin.moveDown
import com.weressobach.app.feature.games_admin.moveUp
import com.weressobach.app.feature.games_admin.sortContests
import com.weressobach.app.feature.trip_admin.TripAdminRepository
import com.weressobach.app.ui.components.IsoDateField
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.GameTypeOption
import com.weressobach.app.model.GameTypes
import com.weressobach.app.model.PointLadder
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.safeDrawingNoIme
import kotlinx.coroutines.launch

/**
 * Single-source-of-truth host setup for the trip's Olympics-style competition.
 *
 * Three stacked sections:
 *   1. Header — title + summary stat (X games · Y points up for grabs).
 *   2. Trip-default point ladder — what a 1st/2nd/3rd finish earns by default.
 *      Tapping "Customize…" opens an inline editor for the top 5 places.
 *   3. Games list — each game is a card with title, schedule, point preview,
 *      reorder arrows, and an inline editor sheet. "+ Add a game" sits at the
 *      bottom in a sticky-feeling outlined button.
 *
 * The screen never exits the parent admin flow on its own — it just mutates
 * Supabase via [GamesAdminRepository] and lets the StateFlow refresh propagate
 * back through `config`.
 *
 * Design intent: clean, calm, scannable. Material 3 components only.
 * Touch targets ≥ 44dp. No emoji in user-facing copy (per CLAUDE.md).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun OlympicsBuilderScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val tripId = remember(config) { repository.getCurrentTripId() }
    if (tripId == null) {
        OlympicsBuilderNoTripState(onBack = onBack)
        return
    }
    val scope = rememberCoroutineScope()
    val gamesRepo = remember(repository) { GamesAdminRepository(repository) }
    val tripAdminRepo = remember(repository) { TripAdminRepository(repository) }

    val sortedContests by remember(config.contests) {
        derivedStateOf { sortContests(config.contests) }
    }
    val tripLadder = config.pointLadder
    val mainGames = remember(sortedContests, tripLadder) {
        sortedContests.filter { !isOptionalContest(it, tripLadder) }
    }
    val optionalGames = remember(sortedContests, tripLadder) {
        sortedContests.filter { isOptionalContest(it, tripLadder) }
    }

    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var editorTarget by remember { mutableStateOf<Contest?>(null) }
    var showAddSheet by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Contest?>(null) }
    var resetTarget by remember { mutableStateOf<Contest?>(null) }
    var confirmResetAll by remember { mutableStateOf(false) }
    var confirmSeedDefaults by remember { mutableStateOf(false) }
    // Per-contest scoring dialogs — mirror what the Games-tab Contests
    // section offers so organizers can score from the editor without
    // bouncing back to the tab.
    var awardPlacesTarget by remember { mutableStateOf<Contest?>(null) }
    var awardPointsTarget by remember { mutableStateOf<Contest?>(null) }
    var manageTeamsTarget by remember { mutableStateOf<Contest?>(null) }
    val bracketStore = remember { BracketLocalStore(AppDependencies.preferences) }

    val playedContestIds = remember(config.contestResults, config.contests) {
        val withResults = config.contestResults.map { it.contestId }.toSet()
        val withBracket = config.contests
            .filter { it.bracketState != null && it.bracketState.rounds.isNotEmpty() }
            .map { it.id }
            .toSet()
        withResults + withBracket
    }
    val anyPlayed = playedContestIds.isNotEmpty()

    fun guarded(action: suspend () -> Result<*>) {
        scope.launch {
            busy = true
            val r = action()
            busy = false
            r.onFailure { error = it.message ?: "Something went wrong" }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopBar(onBack = onBack)
        HeroSummary(contests = sortedContests, ladder = tripLadder)

        error?.let { msg ->
            ErrorBanner(msg = msg, onDismiss = { error = null })
        }

        // ── Visibility toggle (hide from guests until reveal date) ────
        VisibilityToggleCard(
            hidden = config.tripMeta.olympicsHiddenForGuests,
            revealDate = config.tripMeta.olympicsRevealDate,
            enabled = !busy,
            onToggleHidden = { newValue ->
                guarded {
                    tripAdminRepo.patchTrip(
                        tripId = tripId,
                        olympicsHiddenForGuests = newValue,
                    )
                }
            },
            onRevealDateChange = { newDate ->
                guarded {
                    tripAdminRepo.patchTrip(
                        tripId = tripId,
                        olympicsRevealDate = newDate,
                    )
                }
            },
        )

        // ── Games list ────────────────────────────────────────────────
        SectionHeader("Games", "Drag the arrows to reorder.")

        if (sortedContests.isEmpty()) {
            EmptyGamesState(
                onAdd = { showAddSheet = true },
                onSeedDefaults = { confirmSeedDefaults = true },
            )
        } else {
            // Main games (>= 5-pt 1st place)
            mainGames.forEach { contest ->
                val globalIdx = sortedContests.indexOf(contest)
                GameCard(
                    contest = contest,
                    isFirst = globalIdx == 0,
                    isLast = globalIdx == sortedContests.lastIndex,
                    tripLadder = tripLadder,
                    enabled = !busy,
                    onMoveUp = {
                        val changes = moveUp(sortedContests, contest.id)
                        if (changes.isNotEmpty()) guarded { gamesRepo.applyOrderChanges(changes) }
                    },
                    onMoveDown = {
                        val changes = moveDown(sortedContests, contest.id)
                        if (changes.isNotEmpty()) guarded { gamesRepo.applyOrderChanges(changes) }
                    },
                    onEdit = { editorTarget = contest },
                    onDelete = { deleteTarget = contest },
                    canReset = contest.id in playedContestIds,
                    onReset = { resetTarget = contest },
                    onAwardPlaces = { awardPlacesTarget = contest },
                    onAwardPoints = { awardPointsTarget = contest },
                    onComplete = {
                        guarded { gamesRepo.updateContest(contest.copy(status = "completed")) }
                    },
                    onReopen = {
                        guarded { gamesRepo.updateContest(contest.copy(status = "active")) }
                    },
                    onManageTeams = { manageTeamsTarget = contest },
                )
            }

            // Optional games (< 5-pt 1st place — typically the Filler tier)
            if (optionalGames.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                SectionHeader(
                    "Optional games",
                    "Lower-stakes fillers — fold them in if you have time.",
                )
                optionalGames.forEach { contest ->
                    val globalIdx = sortedContests.indexOf(contest)
                    GameCard(
                        contest = contest,
                        isFirst = globalIdx == 0,
                        isLast = globalIdx == sortedContests.lastIndex,
                        tripLadder = tripLadder,
                        enabled = !busy,
                        onMoveUp = {
                            val changes = moveUp(sortedContests, contest.id)
                            if (changes.isNotEmpty()) guarded { gamesRepo.applyOrderChanges(changes) }
                        },
                        onMoveDown = {
                            val changes = moveDown(sortedContests, contest.id)
                            if (changes.isNotEmpty()) guarded { gamesRepo.applyOrderChanges(changes) }
                        },
                        onEdit = { editorTarget = contest },
                        onDelete = { deleteTarget = contest },
                        canReset = contest.id in playedContestIds,
                        onReset = { resetTarget = contest },
                        onAwardPlaces = { awardPlacesTarget = contest },
                        onAwardPoints = { awardPointsTarget = contest },
                        onComplete = {
                            guarded { gamesRepo.updateContest(contest.copy(status = "completed")) }
                        },
                        onReopen = {
                            guarded { gamesRepo.updateContest(contest.copy(status = "active")) }
                        },
                        onManageTeams = { manageTeamsTarget = contest },
                    )
                }
            }
        }

        // ── Danger zone: reset the whole Olympics ─────────────────────
        if (anyPlayed) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { confirmResetAll = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(12.dp),
                enabled = !busy,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Reset entire Olympics", style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold)
            }
        }

        // ── Bottom add CTA ────────────────────────────────────────────
        Spacer(Modifier.height(4.dp))
        OutlinedButton(
            onClick = { showAddSheet = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
            shape = RoundedCornerShape(14.dp),
            enabled = !busy,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Add a game", style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold)
        }
        if (sortedContests.isEmpty()) {
            TextButton(
                onClick = { confirmSeedDefaults = true },
                enabled = !busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("…or seed the bachelor-party defaults",
                    style = MaterialTheme.typography.labelLarge)
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    // ── Sheets + dialogs ──────────────────────────────────────────────

    if (showAddSheet) {
        AddOrEditGameSheet(
            initial = null,
            tripLadder = tripLadder,
            tripGuestCount = config.guests.size,
            config = config,
            onDismiss = { showAddSheet = false },
            onSave = { result ->
                showAddSheet = false
                guarded {
                    gamesRepo.addContest(
                        tripId = tripId,
                        name = result.title,
                        description = result.description,
                        gameType = result.gameType,
                        rules = null,
                        topNAwarded = result.topNAwarded,
                        punishLast = result.punishLast,
                        isTeamGame = result.isTeamGame,
                        scheduledAt = result.scheduledAt,
                        pointLadder = result.customLadder,
                    )
                }
            },
        )
    }

    editorTarget?.let { c ->
        AddOrEditGameSheet(
            initial = c,
            tripLadder = tripLadder,
            tripGuestCount = config.guests.size,
            config = config,
            onDismiss = { editorTarget = null },
            onSave = { result ->
                editorTarget = null
                val patched = c.copy(
                    title = result.title,
                    description = result.description,
                    gameType = result.gameType,
                    topNAwarded = result.topNAwarded,
                    punishLast = result.punishLast,
                    isTeamGame = result.isTeamGame,
                    scheduledAt = result.scheduledAt,
                    pointLadder = result.customLadder,
                )
                guarded { gamesRepo.updateContest(patched) }
            },
            repository = repository,
        )
    }

    deleteTarget?.let { c ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove \"${c.title}\"?") },
            text = { Text("Removes it from the Olympics. Any awarded points stay on the leaderboard until you re-award.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = c.id
                    deleteTarget = null
                    guarded { gamesRepo.deleteContest(id) }
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteTarget = null }) { Text("Cancel") }
            },
        )
    }

    resetTarget?.let { c ->
        AlertDialog(
            onDismissRequest = { resetTarget = null },
            title = { Text("Reset \"${c.title}\"?") },
            text = { Text("Clears the bracket and removes every point awarded for this game. The game itself stays on the schedule.") },
            confirmButton = {
                TextButton(onClick = {
                    val id = c.id
                    resetTarget = null
                    bracketStore.clear(id)
                    guarded { gamesRepo.resetContest(id) }
                }) { Text("Reset", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { resetTarget = null }) { Text("Cancel") }
            },
        )
    }

    if (confirmResetAll) {
        val playedCount = playedContestIds.size
        AlertDialog(
            onDismissRequest = { confirmResetAll = false },
            title = { Text("Reset entire Olympics?") },
            text = {
                Text(
                    "Clears brackets and wipes every point awarded across all " +
                    "$playedCount played game${if (playedCount == 1) "" else "s"}. " +
                    "The games themselves stay on the schedule. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val ids = playedContestIds.toList()
                    confirmResetAll = false
                    ids.forEach { bracketStore.clear(it) }
                    guarded {
                        var lastErr: Throwable? = null
                        for (id in ids) {
                            gamesRepo.resetContest(id).onFailure { lastErr = it }
                        }
                        if (lastErr != null) Result.failure<Unit>(lastErr!!)
                        else Result.success(Unit)
                    }
                }) { Text("Reset all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmResetAll = false }) { Text("Cancel") }
            },
        )
    }

    // ── Scoring dialogs (reused from Games tab) ───────────────────────
    awardPlacesTarget?.let { contest ->
        com.weressobach.app.ui.screens.games.AwardPlacesDialog(
            repository = repository,
            config = config,
            contest = contest,
            onDismiss = { awardPlacesTarget = null },
            onAwarded = { awardPlacesTarget = null },
        )
    }

    awardPointsTarget?.let { contest ->
        AwardPointsDialogInline(
            contest = contest,
            guests = config.guests,
            onDismiss = { awardPointsTarget = null },
            onAward = { playerId, pts ->
                val updatedPoints = contest.points.toMutableMap()
                updatedPoints[playerId] = (updatedPoints[playerId] ?: 0) + pts
                val updated = contest.copy(points = updatedPoints)
                awardPointsTarget = null
                scope.launch { repository.upsertContest(updated) }
            },
        )
    }

    manageTeamsTarget?.let { contest ->
        com.weressobach.app.ui.screens.games.ManageTeamsDialog(
            repository = repository,
            config = config,
            contest = contest,
            onDismiss = { manageTeamsTarget = null },
        )
    }

    if (confirmSeedDefaults) {
        AlertDialog(
            onDismissRequest = { confirmSeedDefaults = false },
            title = { Text("Seed 9 default games?") },
            text = { Text("Adds Jeopardy, Pokémon TCG Battle, two team-game slots you can rename, and a catchall Olympics events row. You can rename, reorder, or delete any of them after.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSeedDefaults = false
                    guarded { gamesRepo.seedOlympicsContests(tripId) }
                }) { Text("Seed defaults") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSeedDefaults = false }) { Text("Cancel") }
            },
        )
    }
}

// ── Header / hero / sections ─────────────────────────────────────────────────

@Composable
private fun TopBar(onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Spacer(Modifier.width(8.dp))
        Text(
            "Olympics",
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

@Composable
private fun HeroSummary(contests: List<Contest>, ladder: PointLadder) {
    val gameCount = contests.size
    val totalUpForGrabs = remember(contests, ladder) {
        contests.sumOf { c ->
            val l = c.pointLadder ?: ladder
            (1..c.topNAwarded).sumOf { l.pointsFor(it) }
        }
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Filled.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "Trip Olympics",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row {
                StatBlock(
                    value = "$gameCount",
                    label = if (gameCount == 1) "game" else "games",
                    onPrimary = true,
                )
                Spacer(Modifier.width(24.dp))
                StatBlock(
                    value = "$totalUpForGrabs",
                    label = "points up for grabs",
                    onPrimary = true,
                )
            }
        }
    }
}

@Composable
private fun StatBlock(value: String, label: String, onPrimary: Boolean = false) {
    Column {
        Text(
            value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = if (onPrimary) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = if (onPrimary)
                MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SectionHeader(title: String, subtitle: String? = null) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun ErrorBanner(msg: String, onDismiss: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                msg,
                modifier = Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            TextButton(onClick = onDismiss) {
                Text("Dismiss", color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

// ── Empty-state ──────────────────────────────────────────────────────────────

@Composable
private fun EmptyGamesState(
    onAdd: () -> Unit,
    onSeedDefaults: () -> Unit,
) {
    AppCard {
        Column(
            Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(40.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                "No games yet",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "Add your first event, or seed a starter set of party classics.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Add a game")
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSeedDefaults,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Seed default games") }
        }
    }
}

// ── Game card ────────────────────────────────────────────────────────────────

@Composable
private fun GameCard(
    contest: Contest,
    isFirst: Boolean,
    isLast: Boolean,
    tripLadder: PointLadder,
    enabled: Boolean,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    canReset: Boolean = false,
    onReset: () -> Unit = {},
    onAwardPlaces: () -> Unit = {},
    onAwardPoints: () -> Unit = {},
    onComplete: () -> Unit = {},
    onReopen: () -> Unit = {},
    onManageTeams: () -> Unit = {},
) {
    val ladder = contest.pointLadder ?: tripLadder
    val isActive = contest.status != "completed"
    AppCard {
        Column(Modifier.fillMaxWidth()) {
            // ── Admin row: reorder + title/meta + edit/reset/delete ──
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    IconButton(
                        onClick = onMoveUp,
                        enabled = enabled && !isFirst,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.ArrowUpward,
                            contentDescription = "Move up",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    IconButton(
                        onClick = onMoveDown,
                        enabled = enabled && !isLast,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Filled.ArrowDownward,
                            contentDescription = "Move down",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(4.dp))

                Column(
                    Modifier
                        .weight(1f)
                        .clickable(enabled = enabled) { onEdit() },
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            contest.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (!isActive) {
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                            ) {
                                Text(
                                    "Done",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    MetaRow(contest = contest, ladder = ladder)
                }

                IconButton(
                    onClick = onEdit,
                    enabled = enabled,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = "Edit",
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (canReset) {
                    IconButton(
                        onClick = onReset,
                        enabled = enabled,
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            Icons.Filled.Refresh,
                            contentDescription = "Reset",
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    enabled = enabled,
                    modifier = Modifier.size(40.dp),
                ) {
                    Icon(
                        Icons.Filled.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            // ── Scoring row: Pick Winners / Custom Pts / Done | Reopen ──
            if (isActive) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(
                        onClick = onAwardPlaces,
                        enabled = enabled,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 6.dp, vertical = 8.dp,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            Icons.Filled.EmojiEvents,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            "Pick Winners",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onAwardPoints,
                        enabled = enabled,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 6.dp, vertical = 8.dp,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            "Custom Pts",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                    OutlinedButton(
                        onClick = onComplete,
                        enabled = enabled,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(
                            horizontal = 6.dp, vertical = 8.dp,
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            "Done",
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1,
                        )
                    }
                }
                if (contest.isTeamGame) {
                    TextButton(
                        onClick = onManageTeams,
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    ) {
                        Icon(
                            Icons.Filled.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Manage teams", style = MaterialTheme.typography.labelMedium)
                    }
                }
            } else {
                TextButton(
                    onClick = onReopen,
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reopen to edit", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaRow(contest: Contest, ladder: com.weressobach.app.model.PointLadder) {
    val parts = mutableListOf<MetaPiece>()
    parts.add(MetaPiece(GameTypes.labelOf(contest.gameType), null))
    contest.scheduledAt?.takeIf { it.isNotBlank() }?.let {
        parts.add(MetaPiece(formatScheduleShort(it), Icons.Filled.Schedule))
    }
    if (contest.isTeamGame) {
        parts.add(MetaPiece("Team game", Icons.Filled.Groups))
    }
    val breakdown = (1..contest.topNAwarded.coerceAtLeast(1)).joinToString(" · ") { p ->
        val ord = when (p) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${p}th" }
        "$ord ${ladder.pointsFor(p)}"
    }
    parts.add(MetaPiece(breakdown, Icons.Filled.EmojiEvents))

    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        parts.forEach { piece ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (piece.icon != null) {
                    Icon(
                        piece.icon,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(3.dp))
                }
                Text(
                    piece.text,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class MetaPiece(val text: String, val icon: androidx.compose.ui.graphics.vector.ImageVector?)

// ── No-trip state ────────────────────────────────────────────────────────────

@Composable
private fun OlympicsBuilderNoTripState(onBack: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        TopBar(onBack = onBack)
        AppCard {
            Column(Modifier.padding(20.dp)) {
                Text("Select a trip first", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    "The Olympics builder is scoped to a single trip.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ── Visibility toggle (hide Olympics from guests until reveal date) ────────

/**
 * Creator-facing toggle that hides the Olympics surfaces (leaderboard +
 * schedule + contests) from guests on the Games tab. Lets the creator
 * show off the app pre-trip without spoiling the game list, then flip the
 * toggle off on game day to reveal everything.
 *
 * The reveal-date field is purely cosmetic — the toggle is the actual
 * gate. The date just personalizes the teaser banner copy on the guest
 * side ("…until Friday May 29, get ready").
 */
@Composable
private fun VisibilityToggleCard(
    hidden: Boolean,
    revealDate: String,
    enabled: Boolean,
    onToggleHidden: (Boolean) -> Unit,
    onRevealDateChange: (String) -> Unit,
) {
    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Hide Olympics from guests",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        if (hidden)
                            "Guests see a teaser banner instead of the games list."
                        else
                            "Guests see the leaderboard + game schedule.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = hidden,
                    enabled = enabled,
                    onCheckedChange = onToggleHidden,
                )
            }
            if (hidden) {
                Spacer(Modifier.height(12.dp))
                IsoDateField(
                    label = "Reveal date (shown in teaser)",
                    value = revealDate,
                    onChange = onRevealDateChange,
                )
            }
        }
    }
}

// ── Custom-points dialog (legacy fine-grained adjustments) ──────────────────
// Mirror of GamesScreen's private AwardPointsDialog. Kept here so the
// Olympics editor has the same scoring surface without exposing the
// GamesScreen-internal version. Small enough that the inline copy is
// cheaper than a refactor-to-share.

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AwardPointsDialogInline(
    contest: Contest,
    guests: List<com.weressobach.app.model.User>,
    onDismiss: () -> Unit,
    onAward: (playerId: String, points: Int) -> Unit,
) {
    var selectedPlayer by remember { mutableStateOf<String?>(null) }
    var pointsText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Award Points") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(contest.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                Text("Select player:", style = MaterialTheme.typography.labelLarge)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    guests.forEach { guest ->
                        FilterChip(
                            selected = selectedPlayer == guest.id,
                            onClick = { selectedPlayer = guest.id },
                            label = { Text(guest.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            ),
                        )
                    }
                }
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = it },
                    label = { Text("Points") },
                    singleLine = true,
                    modifier = Modifier.width(100.dp),
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pts = pointsText.toIntOrNull() ?: 0
                    if (selectedPlayer != null && pts > 0) onAward(selectedPlayer!!, pts)
                },
                enabled = selectedPlayer != null && (pointsText.toIntOrNull() ?: 0) > 0,
            ) { Text("Award") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

// ── Schedule formatting helper (pure, used here + games tab) ────────────────

/**
 * Display-format an ISO-8601 string for the meta row. Falls back to the raw
 * string if it's unparseable so the UI never disappears the field.
 */
internal fun formatScheduleShort(iso: String): String {
    // Lightweight parse — we know the picker always writes
    // YYYY-MM-DDTHH:MM (optionally with seconds/timezone). If the format
    // ever drifts, render the raw value so the host knows something is set.
    val re = Regex("""(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})""")
    val m = re.find(iso) ?: return iso
    val (_, mo, d, h, mi) = m.destructured
    val month = when (mo) {
        "01" -> "Jan"; "02" -> "Feb"; "03" -> "Mar"; "04" -> "Apr"
        "05" -> "May"; "06" -> "Jun"; "07" -> "Jul"; "08" -> "Aug"
        "09" -> "Sep"; "10" -> "Oct"; "11" -> "Nov"; "12" -> "Dec"
        else -> mo
    }
    val hour = h.toIntOrNull() ?: return iso
    val ampm = if (hour < 12) "AM" else "PM"
    val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    val minPart = if (mi == "00") "" else ":$mi"
    return "$month ${d.trimStart('0')} · $displayHour$minPart $ampm"
}
