package com.weressobach.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.Divider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.GolfGameMode
import com.weressobach.app.model.GolfRound
import com.weressobach.app.model.GolfScore
import com.weressobach.app.model.GolfTeam
import com.weressobach.app.model.GolfTee
import com.weressobach.app.model.ScrambleShot
import com.weressobach.app.model.User
import com.weressobach.app.ui.theme.TeamColors
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import kotlinx.coroutines.launch

/**
 * Read-only row appended to the scorecard table. Used for four-ball's
 * "team best" — score per hole is the min of [deriveFromIds]' actual scores,
 * computed on the fly. Stored nowhere; mirrors realtime when underlying
 * scores change.
 */
private data class DerivedRow(
    val id: String,
    val label: String,
    val colorHex: String?,
    val deriveFromIds: List<String>,
)

private fun derivedScoreAt(
    row: DerivedRow,
    hole: Int,
    scoreState: Map<String, Int?>,
): Int? {
    val vals = row.deriveFromIds.mapNotNull { id -> scoreState["${id}_$hole"] }
    return vals.minOrNull()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GolfScorecardScreen(
    config: AppConfig,
    round: GolfRound,
    courseName: String,
    isViewer: Boolean = false,
    isOrganizer: Boolean = false,
    currentUserId: String? = null,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val repository = remember { AppDependencies.configRepository }
    val prefs = remember { AppDependencies.preferences }

    val roundScores = config.golfScores.filter { it.roundId == round.id }
    // round.playerIds is canonical: RSVPing additively persists into it via
    // GolfAdminRepository.addPlayerToRound, but un-RSVPing never removes.
    // Stable scorecard, no orphaned scores.
    val players = round.playerIds.mapNotNull { pid ->
        config.guests.firstOrNull { it.id == pid }
    }

    // Game-mode-aware scorecard columns.
    //   - Stroke / match play: one column per real player. No teams.
    //   - Scramble / Alt-shot / Vegas (isTeamScoring): collapse pairings into
    //     one column per team; score writes go to the team's anchor player.
    //   - Four-ball (isBestBallStyle): keep one column per player AND append
    //     a derived "team best" row underneath (min of partner scores per
    //     hole, read-only).
    val mode = GolfGameMode.parse(round.gameMode)
    val teams = remember(round.pairings, round.gameConfig, mode) {
        if (mode.hasTeams) GolfTeam.forRound(round) else emptyList()
    }
    // Virtual users for team columns — id = anchor playerId so score writes
    // and reads still go through the existing per-player keyed scoreState.
    val teamAsPlayers = remember(teams, players) {
        teams.mapNotNull { team ->
            val anchorPlayer = players.firstOrNull { it.id == team.anchorId }
            if (anchorPlayer == null) null
            else anchorPlayer.copy(name = team.name)
        }
    }
    // Effective list rendered in the scorecard table. For team-scoring modes
    // we render teams; otherwise we render the real players.
    val effectivePlayers = if (mode.isTeamScoring && teamAsPlayers.isNotEmpty())
        teamAsPlayers else players

    // Per-column color tint (header dot). Populated only when teams matter.
    val playerColors: Map<String, String?> = remember(teams, mode) {
        if (mode.hasTeams) teams.associate { it.anchorId to it.colorHex } else emptyMap()
    }

    // Editability rule:
    //   - Viewer:   never (read-only mode)
    //   - Everyone else (organizer + attendee): edit any row.
    //
    // We used to gate attendees to their own row, but that required each
    // crew member to claim a `guests` row matching their per-device
    // guestId — which doesn't happen on the locked PWA (visitors are
    // brand-new anon members with no claimed row) and is friction even
    // on native. Trip groups are trusted; the realtime audit trail in
    // the DB is enough recourse if someone misuses it.
    fun canEditPlayer(playerId: String): Boolean = !isViewer

    // Derived rows: team-best per pairing for four-ball. Read-only.
    val derivedRows: List<DerivedRow> = remember(mode, teams) {
        if (mode.isBestBallStyle) {
            teams.map { team ->
                DerivedRow(
                    id = "team_${team.index}_best",
                    label = "${team.name} best",
                    colorHex = team.colorHex,
                    deriveFromIds = team.memberIds,
                )
            }
        } else emptyList()
    }

    // Available tees for this venue
    val venueTees = config.golfTees.filter { it.venueId == round.venueId }

    // Score mode: gross vs net
    var showNet by remember { mutableStateOf(false) }

    // Player setup accordion (default open; user can collapse once tees/handicaps set)
    var setupExpanded by remember { mutableStateOf(true) }

    // Player tee selections (playerId -> teeId)
    val playerTeeState = remember {
        mutableStateMapOf<String, String>().apply {
            putAll(round.playerTees)
        }
    }

    // Player handicaps (per-guest, synced via Supabase)
    val handicapState = remember {
        mutableStateMapOf<String, Double>().apply {
            for (player in players) {
                player.handicap?.let { put(player.id, it) }
            }
        }
    }

    // scores[playerId_hole] = score value
    val scoreState = remember {
        mutableStateMapOf<String, Int?>().apply {
            for (player in players) {
                for (hole in 1..18) {
                    val existing = config.golfScores.firstOrNull {
                        it.roundId == round.id && it.playerId == player.id && it.hole == hole
                    }
                    put("${player.id}_$hole", existing?.score)
                }
            }
        }
    }

    // Sync scores from config (websocket updates) into local state
    LaunchedEffect(roundScores) {
        for (player in players) {
            for (hole in 1..18) {
                val key = "${player.id}_$hole"
                val dbScore = roundScores.firstOrNull {
                    it.playerId == player.id && it.hole == hole
                }?.score
                if (dbScore != scoreState[key]) {
                    scoreState[key] = dbScore
                }
            }
        }
    }

    // Sync playerTees from config updates
    LaunchedEffect(round.playerTees) {
        for ((pid, tid) in round.playerTees) {
            if (playerTeeState[pid] != tid) {
                playerTeeState[pid] = tid
            }
        }
    }

    // Sync handicaps from config updates (per-guest)
    LaunchedEffect(players.map { it.handicap }) {
        for (player in players) {
            val hcp = player.handicap
            if (hcp != null && handicapState[player.id] != hcp) {
                handicapState[player.id] = hcp
            }
        }
    }

    // Resolve tee for a player
    fun teeForPlayer(playerId: String): GolfTee? {
        val teeId = playerTeeState[playerId] ?: return venueTees.firstOrNull()
        return venueTees.firstOrNull { it.id == teeId } ?: venueTees.firstOrNull()
    }

    // Primary tee for display (most commonly selected, or first available)
    val primaryTee = remember(playerTeeState.toMap(), venueTees) {
        if (venueTees.isEmpty()) null
        else {
            val teeCounts = playerTeeState.values.groupingBy { it }.eachCount()
            val mostCommonId = teeCounts.maxByOrNull { it.value }?.key
            venueTees.firstOrNull { it.id == mostCommonId } ?: venueTees.first()
        }
    }

    // Calculate strokes received per hole for a given handicap using a tee's SI
    fun strokesOnHole(tee: GolfTee?, handicap: Int, hole: Int): Int {
        val si = tee?.siForHole(hole) ?: return 0
        if (handicap <= 0) return 0
        val fullRounds = handicap / 18
        val remainder = handicap % 18
        return fullRounds + if (si <= remainder) 1 else 0
    }

    fun saveScore(playerId: String, hole: Int, score: Int?) {
        if (!canEditPlayer(playerId)) return
        val tee = teeForPlayer(playerId)
        val par = tee?.parForHole(hole) ?: 4
        val si = tee?.siForHole(hole)
        val id = "${round.id}_${playerId}_$hole"
        val golfScore = GolfScore(
            id = id,
            roundId = round.id,
            playerId = playerId,
            hole = hole,
            par = par,
            score = score,
            holeIndex = si,
        )
        scope.launch { repository.upsertGolfScore(golfScore) }
    }

    fun savePlayerTee(playerId: String, teeId: String) {
        if (!canEditPlayer(playerId)) return
        playerTeeState[playerId] = teeId
        scope.launch {
            repository.updatePlayerTees(round.id, playerTeeState.toMap())
        }
    }

    fun saveHandicap(playerId: String, hcp: Double) {
        if (!canEditPlayer(playerId)) return
        handicapState[playerId] = hcp
        scope.launch {
            repository.updateGuestHandicap(playerId, hcp)
        }
    }

    // Fallback: if no tees exist, use legacy editable par/SI
    val useLegacyMode = venueTees.isEmpty()

    // Legacy mode state (only used when no tees exist)
    val legacyParState = remember {
        mutableStateMapOf<Int, Int>().apply {
            for (hole in 1..18) {
                val existing = config.golfScores.firstOrNull {
                    it.roundId == round.id && it.hole == hole
                }
                put(hole, existing?.par ?: 4)
            }
        }
    }
    val legacyHoleIndexState = remember {
        mutableStateMapOf<Int, Int?>().apply {
            for (hole in 1..18) {
                val existing = config.golfScores.firstOrNull {
                    it.roundId == round.id && it.hole == hole
                }
                put(hole, existing?.holeIndex)
            }
        }
    }

    fun legacySaveScore(playerId: String, hole: Int, score: Int?) {
        if (!canEditPlayer(playerId)) return
        val par = legacyParState[hole] ?: 4
        val hi = legacyHoleIndexState[hole]
        val id = "${round.id}_${playerId}_$hole"
        val golfScore = GolfScore(
            id = id, roundId = round.id, playerId = playerId,
            hole = hole, par = par, score = score, holeIndex = hi,
        )
        scope.launch { repository.upsertGolfScore(golfScore) }
    }

    fun legacySavePar(hole: Int, par: Int) {
        // Par/SI are course-wide and affect every player's row — keep
        // organizer-only even in legacy (no-tees) mode.
        if (!isOrganizer) return
        for (player in players) {
            val score = scoreState["${player.id}_$hole"]
            val hi = legacyHoleIndexState[hole]
            val id = "${round.id}_${player.id}_$hole"
            val golfScore = GolfScore(
                id = id, roundId = round.id, playerId = player.id,
                hole = hole, par = par, score = score, holeIndex = hi,
            )
            scope.launch { repository.upsertGolfScore(golfScore) }
        }
    }

    fun legacySaveHoleIndex(hole: Int, holeIndex: Int?) {
        // Course-wide — organizer-only (see legacySavePar).
        if (!isOrganizer) return
        for (player in players) {
            val score = scoreState["${player.id}_$hole"]
            val par = legacyParState[hole] ?: 4
            val id = "${round.id}_${player.id}_$hole"
            val golfScore = GolfScore(
                id = id, roundId = round.id, playerId = player.id,
                hole = hole, par = par, score = score, holeIndex = holeIndex,
            )
            scope.launch { repository.upsertGolfScore(golfScore) }
        }
    }

    fun legacyStrokesOnHole(handicap: Int, hole: Int): Int {
        val si = legacyHoleIndexState[hole] ?: return 0
        if (handicap <= 0) return 0
        val fullRounds = handicap / 18
        val remainder = handicap % 18
        return fullRounds + if (si <= remainder) 1 else 0
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawingNoIme,
        topBar = {
            TopAppBar(
                title = {
                    val mode = GolfGameMode.parse(round.gameMode)
                    Column {
                        Text(
                            text = courseName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Scorecard • ${mode.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
        ) {
            // Tee selection + handicap per player
            if (venueTees.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { setupExpanded = !setupExpanded }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Player Setup",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                    Icon(
                        imageVector = if (setupExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (setupExpanded) "Collapse player setup" else "Expand player setup",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (setupExpanded) {
                Spacer(Modifier.height(8.dp))
                players.forEach { player ->
                    val selectedTee = teeForPlayer(player.id)
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                    ) {
                        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(
                                text = player.name,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // Tee color chips
                                venueTees.forEach { tee ->
                                    val isSelected = selectedTee?.id == tee.id
                                    FilterChip(
                                        selected = isSelected,
                                        onClick = { savePlayerTee(player.id, tee.id) },
                                        label = {
                                            Text(
                                                tee.color,
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                                        )
                                    )
                                }
                                Spacer(Modifier.weight(1f))
                                // Handicap dropdown
                                HandicapDropdown(
                                    value = handicapState[player.id],
                                    onSelect = { saveHandicap(player.id, it) }
                                )
                            }
                            // Show course rating + slope for selected tee
                            if (selectedTee != null) {
                                val cr = selectedTee.courseRating?.let { "CR: $it" } ?: ""
                                val sl = selectedTee.slope?.let { "Slope: $it" } ?: ""
                                val info = listOf(cr, sl).filter { it.isNotEmpty() }.joinToString("  /  ")
                                if (info.isNotEmpty()) {
                                    Text(
                                        text = info,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                }
            } else {
                // Legacy mode: manual course rating / slope / handicap
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    var crText by remember {
                        mutableStateOf(prefs.getString("golf_cr_${round.id}") ?: "")
                    }
                    var slopeText by remember {
                        mutableStateOf(prefs.getString("golf_slope_${round.id}") ?: "")
                    }
                    OutlinedTextField(
                        value = crText,
                        onValueChange = { crText = it; prefs.putString("golf_cr_${round.id}", it) },
                        label = { Text("Course Rating", style = MaterialTheme.typography.labelSmall) },
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = {
                            ClearTrailingIcon(crText) {
                                crText = ""; prefs.putString("golf_cr_${round.id}", "")
                            }
                        },
                    )
                    OutlinedTextField(
                        value = slopeText,
                        onValueChange = { slopeText = it; prefs.putString("golf_slope_${round.id}", it) },
                        label = { Text("Slope", style = MaterialTheme.typography.labelSmall) },
                        textStyle = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        shape = MaterialTheme.shapes.small,
                        trailingIcon = {
                            ClearTrailingIcon(slopeText) {
                                slopeText = ""; prefs.putString("golf_slope_${round.id}", "")
                            }
                        },
                    )
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Player Handicaps",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(4.dp))
                players.forEach { player ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f)
                        )
                        HandicapDropdown(
                            value = handicapState[player.id],
                            onSelect = { saveHandicap(player.id, it) }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // Gross / Net toggle
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !showNet,
                    onClick = { showNet = false },
                    label = { Text("Gross", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
                FilterChip(
                    selected = showNet,
                    onClick = { showNet = true },
                    label = { Text("Net", style = MaterialTheme.typography.labelMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            }

            Spacer(Modifier.height(12.dp))

            // Summary row
            val totalPar = if (primaryTee != null) {
                primaryTee.totalPar()
            } else {
                (1..18).sumOf { legacyParState[it] ?: 4 }
            }
            Text(
                text = "Par $totalPar  --  18 holes",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            // Compute one width for the whole leftmost column so it stays
            // uniform across Hole/SI/Par + every player/team row. Sized so
            // the longest name fits across two wrapped lines of labelSmall
            // (~6dp/char) with a little padding. Bounded so single-name
            // trips don't get an awkwardly wide blank column and team-name
            // power users don't push the table off-screen.
            val nameColWidth: Dp = run {
                val candidates = buildList {
                    effectivePlayers.forEach { add(it.name.length) }
                    if (showNet) effectivePlayers.forEach { add(it.name.length + 4) }
                    derivedRows.forEach { add(it.label.length) }
                }
                val longest = candidates.maxOrNull() ?: 0
                // chars / 2 lines * char-width + horizontal padding
                ((longest * 6 / 2) + 14).coerceIn(60, 160).dp
            }

            // Scorecard table
            Row(Modifier.horizontalScroll(rememberScrollState())) {
                // Fixed left column: labels (uniform width from nameColWidth)
                Column {
                    HeaderCell("Hole", isHeader = true, widthDp = nameColWidth)
                    HeaderCell("SI", isHeader = true, widthDp = nameColWidth)
                    HeaderCell("Par", isHeader = true, widthDp = nameColWidth)
                    effectivePlayers.forEach { player ->
                        HeaderCell(
                            player.name,
                            isHeader = true,
                            isPlayer = true,
                            colorHex = playerColors[player.id],
                            widthDp = nameColWidth,
                            maxLines = 2,
                        )
                    }
                    if (showNet) {
                        effectivePlayers.forEach { player ->
                            HeaderCell(
                                "${player.name} Net",
                                isHeader = true,
                                isPlayer = true,
                                colorHex = playerColors[player.id],
                                widthDp = nameColWidth,
                                maxLines = 2,
                            )
                        }
                    }
                    derivedRows.forEach { row ->
                        HeaderCell(
                            row.label,
                            isHeader = true,
                            isPlayer = true,
                            colorHex = row.colorHex,
                            widthDp = nameColWidth,
                            maxLines = 2,
                        )
                    }
                }

                // Hole columns: Front 9
                (1..9).forEach { hole ->
                    HoleColumn(
                        hole = hole,
                        primaryTee = primaryTee,
                        players = effectivePlayers,
                        derivedRows = derivedRows,
                        scoreState = scoreState,
                        handicapState = handicapState,
                        showNet = showNet,
                        useLegacyMode = useLegacyMode,
                        legacyPar = legacyParState[hole] ?: 4,
                        legacyHoleIndex = legacyHoleIndexState[hole],
                        teeForPlayer = { teeForPlayer(it) },
                        strokesOnHole = { tee, hcp, h -> strokesOnHole(tee, hcp, h) },
                        legacyStrokesOnHole = { hcp, h -> legacyStrokesOnHole(hcp, h) },
                        onParChange = if (useLegacyMode && isOrganizer) { newPar ->
                            legacyParState[hole] = newPar
                            legacySavePar(hole, newPar)
                        } else null,
                        onHoleIndexChange = if (useLegacyMode && isOrganizer) { newSI ->
                            legacyHoleIndexState[hole] = newSI
                            legacySaveHoleIndex(hole, newSI)
                        } else null,
                        onScoreChange = { playerId, score ->
                            if (!canEditPlayer(playerId)) return@HoleColumn
                            scoreState["${playerId}_$hole"] = score
                            if (useLegacyMode) legacySaveScore(playerId, hole, score)
                            else saveScore(playerId, hole, score)
                        }
                    )
                }

                // OUT total
                TotalColumn(
                    label = "OUT",
                    holes = 1..9,
                    primaryTee = primaryTee,
                    players = effectivePlayers,
                    derivedRows = derivedRows,
                    scoreState = scoreState,
                    handicapState = handicapState,
                    showNet = showNet,
                    useLegacyMode = useLegacyMode,
                    legacyParState = legacyParState,
                    teeForPlayer = { teeForPlayer(it) },
                    strokesOnHole = { tee, hcp, h -> strokesOnHole(tee, hcp, h) },
                    legacyStrokesOnHole = { hcp, h -> legacyStrokesOnHole(hcp, h) }
                )

                // Back 9
                (10..18).forEach { hole ->
                    HoleColumn(
                        hole = hole,
                        primaryTee = primaryTee,
                        players = effectivePlayers,
                        derivedRows = derivedRows,
                        scoreState = scoreState,
                        handicapState = handicapState,
                        showNet = showNet,
                        useLegacyMode = useLegacyMode,
                        legacyPar = legacyParState[hole] ?: 4,
                        legacyHoleIndex = legacyHoleIndexState[hole],
                        teeForPlayer = { teeForPlayer(it) },
                        strokesOnHole = { tee, hcp, h -> strokesOnHole(tee, hcp, h) },
                        legacyStrokesOnHole = { hcp, h -> legacyStrokesOnHole(hcp, h) },
                        onParChange = if (useLegacyMode && isOrganizer) { newPar ->
                            legacyParState[hole] = newPar
                            legacySavePar(hole, newPar)
                        } else null,
                        onHoleIndexChange = if (useLegacyMode && isOrganizer) { newSI ->
                            legacyHoleIndexState[hole] = newSI
                            legacySaveHoleIndex(hole, newSI)
                        } else null,
                        onScoreChange = { playerId, score ->
                            if (!canEditPlayer(playerId)) return@HoleColumn
                            scoreState["${playerId}_$hole"] = score
                            if (useLegacyMode) legacySaveScore(playerId, hole, score)
                            else saveScore(playerId, hole, score)
                        }
                    )
                }

                // IN total
                TotalColumn(
                    label = "IN",
                    holes = 10..18,
                    primaryTee = primaryTee,
                    players = effectivePlayers,
                    derivedRows = derivedRows,
                    scoreState = scoreState,
                    handicapState = handicapState,
                    showNet = showNet,
                    useLegacyMode = useLegacyMode,
                    legacyParState = legacyParState,
                    teeForPlayer = { teeForPlayer(it) },
                    strokesOnHole = { tee, hcp, h -> strokesOnHole(tee, hcp, h) },
                    legacyStrokesOnHole = { hcp, h -> legacyStrokesOnHole(hcp, h) }
                )

                // TOT
                TotalColumn(
                    label = "TOT",
                    holes = 1..18,
                    primaryTee = primaryTee,
                    players = effectivePlayers,
                    derivedRows = derivedRows,
                    scoreState = scoreState,
                    handicapState = handicapState,
                    showNet = showNet,
                    useLegacyMode = useLegacyMode,
                    legacyParState = legacyParState,
                    teeForPlayer = { teeForPlayer(it) },
                    strokesOnHole = { tee, hcp, h -> strokesOnHole(tee, hcp, h) },
                    legacyStrokesOnHole = { hcp, h -> legacyStrokesOnHole(hcp, h) }
                )
            }

            Spacer(Modifier.height(24.dp))

            // Per-player (or per-team) summary cards. In team-scoring modes
            // `effectivePlayers` is the team-anchor virtual users so the
            // existing per-row logic naturally collapses into per-team.
            Text(
                text = "Summary",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(8.dp))
            effectivePlayers.forEach { player ->
                val playerTee = teeForPlayer(player.id)
                val hcp = handicapState[player.id]?.toInt() ?: 0
                val playedHoles = (1..18).filter { scoreState["${player.id}_$it"] != null }
                val holesPlayed = playedHoles.size

                val totalScore = playedHoles.sumOf { scoreState["${player.id}_$it"] ?: 0 }
                val totalParPlayed = playedHoles.sumOf { hole ->
                    if (useLegacyMode) legacyParState[hole] ?: 4
                    else playerTee?.parForHole(hole) ?: 4
                }
                val diff = if (holesPlayed > 0) totalScore - totalParPlayed else 0
                val diffLabel = formatDiff(diff, holesPlayed)

                // Net
                val totalStrokes = playedHoles.sumOf { hole ->
                    if (useLegacyMode) legacyStrokesOnHole(hcp, hole)
                    else strokesOnHole(playerTee, hcp, hole)
                }
                val netTotal = totalScore - totalStrokes
                val netDiff = if (holesPlayed > 0) netTotal - totalParPlayed else 0
                val netDiffLabel = formatDiff(netDiff, holesPlayed)

                // Tee info
                val teeLabel = if (!useLegacyMode && playerTee != null) playerTee.color else null

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                val subtitles = mutableListOf<String>()
                                if (teeLabel != null) subtitles.add(teeLabel)
                                val hcpDisplay = handicapState[player.id]
                                if (hcpDisplay != null && hcpDisplay > 0) {
                                    val hcpStr = if (hcpDisplay % 1.0 == 0.0) "${hcpDisplay.toInt()}" else "$hcpDisplay"
                                    subtitles.add("HCP: $hcpStr")
                                }
                                if (subtitles.isNotEmpty()) {
                                    Text(
                                        text = subtitles.joinToString("  /  "),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                SummaryColumn("Gross",
                                    if (holesPlayed > 0) "$totalScore" else "--")
                                SummaryColumn("vs Par", diffLabel,
                                    color = diffColor(diff, holesPlayed))
                                if (hcp > 0) {
                                    SummaryColumn("Net",
                                        if (holesPlayed > 0) "$netTotal" else "--",
                                        color = MaterialTheme.colorScheme.tertiary)
                                    SummaryColumn("Net vs Par", netDiffLabel,
                                        color = diffColor(netDiff, holesPlayed))
                                }
                                SummaryColumn("Holes", "$holesPlayed")
                            }
                        }
                    }
                }
            }

            // Derived-row (team best) summaries — four-ball only. Mirrors
            // the per-player summary card but the score is the min of the
            // partners' holes.
            derivedRows.forEach { row ->
                val swatch = TeamColors.parse(row.colorHex)
                val playedHoles = (1..18).filter { hole ->
                    derivedScoreAt(row, hole, scoreState) != null
                }
                val holesPlayed = playedHoles.size
                val totalScore = playedHoles.sumOf { hole ->
                    derivedScoreAt(row, hole, scoreState) ?: 0
                }
                val totalParPlayed = playedHoles.sumOf { hole ->
                    if (useLegacyMode) legacyParState[hole] ?: 4
                    else primaryTee?.parForHole(hole) ?: 4
                }
                val diff = if (holesPlayed > 0) totalScore - totalParPlayed else 0
                val diffLabel = formatDiff(diff, holesPlayed)
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (swatch != null) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                text = row.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            SummaryColumn("Gross",
                                if (holesPlayed > 0) "$totalScore" else "--")
                            SummaryColumn("vs Par", diffLabel,
                                color = diffColor(diff, holesPlayed))
                            SummaryColumn("Holes", "$holesPlayed")
                        }
                    }
                }
            }

            // Scramble shot tracker — only for scramble rounds. Records whose
            // shot the group kept at each segment of the hole, sectioned by
            // team so each pairing has its own progression to read at a
            // glance.
            if (GolfGameMode.parse(round.gameMode) == GolfGameMode.SCRAMBLE) {
                Spacer(Modifier.height(24.dp))
                ScrambleShotsPanel(
                    round = round,
                    players = players,
                    teams = teams,
                    isViewer = isViewer,
                    onChange = { updated ->
                        scope.launch { repository.setScrambleShots(round.id, updated) }
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryColumn(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = color
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun diffColor(diff: Int, holesPlayed: Int): androidx.compose.ui.graphics.Color {
    return when {
        holesPlayed == 0 -> MaterialTheme.colorScheme.onSurface
        diff < 0 -> MaterialTheme.colorScheme.primary
        diff > 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.secondary
    }
}

private fun formatDiff(diff: Int, holesPlayed: Int): String = when {
    holesPlayed == 0 -> "--"
    diff > 0 -> "+$diff"
    diff == 0 -> "E"
    else -> "$diff"
}

@Composable
private fun HeaderCell(
    text: String,
    isHeader: Boolean = false,
    isPlayer: Boolean = false,
    colorHex: String? = null,
    // Override the default 60.dp width so callers can widen the whole
    // leftmost column when long player/team names need more room.
    widthDp: Dp = 60.dp,
    // 2 for player/team rows so longer names wrap instead of clipping mid-
    // word; cell height (44dp) easily fits two labelSmall lines.
    maxLines: Int = 1,
) {
    val tint = TeamColors.parse(colorHex)
    Box(
        modifier = Modifier
            .size(width = widthDp, height = 44.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .background(
                when {
                    tint != null -> tint.copy(alpha = 0.18f)
                    isPlayer -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
            )
            .padding(horizontal = 4.dp),
        contentAlignment = if (isPlayer) Alignment.CenterStart else Alignment.Center
    ) {
        if (isPlayer && tint != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(tint),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = maxLines,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (!isPlayer) FontWeight.Bold else FontWeight.Medium,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
                textAlign = if (isPlayer) TextAlign.Start else TextAlign.Center
            )
        }
    }
}

@Composable
private fun HoleColumn(
    hole: Int,
    primaryTee: GolfTee?,
    players: List<com.weressobach.app.model.User>,
    derivedRows: List<DerivedRow>,
    scoreState: Map<String, Int?>,
    handicapState: Map<String, Double>,
    showNet: Boolean,
    useLegacyMode: Boolean,
    legacyPar: Int,
    legacyHoleIndex: Int?,
    teeForPlayer: (String) -> GolfTee?,
    strokesOnHole: (GolfTee?, Int, Int) -> Int,
    legacyStrokesOnHole: (Int, Int) -> Int,
    onParChange: ((Int) -> Unit)?,
    onHoleIndexChange: ((Int?) -> Unit)?,
    onScoreChange: (playerId: String, score: Int?) -> Unit
) {
    val displayPar = primaryTee?.parForHole(hole) ?: legacyPar
    val displaySI = primaryTee?.siForHole(hole) ?: legacyHoleIndex

    Column {
        // Hole number
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 44.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "$hole",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
        }

        // Stroke Index
        if (useLegacyMode && onHoleIndexChange != null) {
            ScoreDropdown(
                value = legacyHoleIndex,
                options = (1..18).toList(),
                backgroundColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f),
                onSelect = { onHoleIndexChange(it) }
            )
        } else {
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = displaySI?.toString() ?: "--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (displaySI != null) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }

        // Par
        if (useLegacyMode && onParChange != null) {
            ScoreDropdown(
                value = legacyPar,
                options = (2..6).toList(),
                backgroundColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f),
                onSelect = onParChange
            )
        } else {
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$displayPar",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Player scores (gross)
        players.forEach { player ->
            val score = scoreState["${player.id}_$hole"]
            val playerPar = if (useLegacyMode) legacyPar
            else teeForPlayer(player.id)?.parForHole(hole) ?: displayPar
            val scoreBg = scoreColor(score, playerPar)
            val scoreFg = scoreTextColor(score, playerPar)
            ScoreDropdown(
                value = score,
                options = (1..10).toList(),
                backgroundColor = scoreBg,
                onSelect = { onScoreChange(player.id, it) },
                onClear = { onScoreChange(player.id, null) },
                textColor = scoreFg,
            )
        }

        // Net scores (if toggled)
        if (showNet) {
            players.forEach { player ->
                val score = scoreState["${player.id}_$hole"]
                val hcp = handicapState[player.id]?.toInt() ?: 0
                val playerTee = teeForPlayer(player.id)
                val strokes = if (useLegacyMode) legacyStrokesOnHole(hcp, hole)
                else strokesOnHole(playerTee, hcp, hole)
                val netScore = score?.let { it - strokes }
                val playerPar = if (useLegacyMode) legacyPar
                else playerTee?.parForHole(hole) ?: displayPar
                val netBg = scoreColor(netScore, playerPar)
                val netFg = scoreTextColor(netScore, playerPar)
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 44.dp)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        .background(netBg),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = netScore?.toString() ?: "--",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (netScore != null) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                netScore == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                netFg != null -> netFg
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                        )
                        if (strokes > 0 && score != null) {
                            Text(
                                text = "(-$strokes)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                }
            }
        }

        // Derived rows (team-best for four-ball). Read-only.
        derivedRows.forEach { row ->
            val derived = derivedScoreAt(row, hole, scoreState)
            val tint = TeamColors.parse(row.colorHex)
            val cellBg = tint?.copy(alpha = 0.18f)
                ?: MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f)
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(cellBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = derived?.toString() ?: "--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (derived != null) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun scoreColor(
    score: Int?,
    par: Int
): androidx.compose.ui.graphics.Color {
    // Birdies + eagles use red tint (traditional golf scorecard convention —
    // a red number ringed for under-par). Bogeys + double use a neutral grey
    // tint so under-par really pops.
    return when {
        score == null -> MaterialTheme.colorScheme.surface
        score <= par - 2 -> BirdieColor.copy(alpha = 0.28f)
        score == par - 1 -> BirdieColor.copy(alpha = 0.14f)
        score == par -> MaterialTheme.colorScheme.surface
        score == par + 1 -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
        else -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.16f)
    }
}

private val BirdieColor = androidx.compose.ui.graphics.Color(0xFFE53935)

/** Foreground (number) color for the score cell. Returns red for under-par
 *  (birdie / eagle) and null to use the screen's onSurface default. */
private fun scoreTextColor(
    score: Int?,
    par: Int,
): androidx.compose.ui.graphics.Color? {
    if (score == null) return null
    return if (score < par) BirdieColor else null
}

@Composable
private fun ScoreDropdown(
    value: Int?,
    options: List<Int>,
    backgroundColor: androidx.compose.ui.graphics.Color,
    onSelect: (Int) -> Unit,
    onClear: (() -> Unit)? = null,
    textColor: androidx.compose.ui.graphics.Color? = null,
) {
    var expanded by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .size(width = 44.dp, height = 44.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
            .background(backgroundColor)
            .clickable { expanded = true },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = value?.toString() ?: "--",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (value != null) FontWeight.SemiBold else FontWeight.Normal,
            color = when {
                value == null -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                textColor != null -> textColor
                else -> MaterialTheme.colorScheme.onSurface
            }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            if (onClear != null && value != null) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Clear",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    },
                    onClick = {
                        onClear()
                        expanded = false
                    },
                )
                Divider()
            }
            options.forEach { option ->
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "$option",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (option == value) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun HandicapDropdown(
    value: Double?,
    onSelect: (Double) -> Unit
) {
    val wholeValue = value?.toInt() ?: 0
    val decimalValue = value?.let { ((it - wholeValue) * 10).toInt() } ?: 0
    var wholeExpanded by remember { mutableStateOf(false) }
    var decimalExpanded by remember { mutableStateOf(false) }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = "HCP",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        // Whole number part
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.clickable { wholeExpanded = true }
        ) {
            Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text(
                    text = if (value != null) "$wholeValue" else "--",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                DropdownMenu(
                    expanded = wholeExpanded,
                    onDismissRequest = { wholeExpanded = false }
                ) {
                    (0..36).forEach { w ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "$w",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (w == wholeValue) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelect(w + decimalValue / 10.0)
                                wholeExpanded = false
                            }
                        )
                    }
                }
            }
        }
        Text(
            text = ".",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Bold
        )
        // Decimal part
        Surface(
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.clickable { decimalExpanded = true }
        ) {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
                Text(
                    text = if (value != null) "$decimalValue" else "-",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.SemiBold
                )
                DropdownMenu(
                    expanded = decimalExpanded,
                    onDismissRequest = { decimalExpanded = false }
                ) {
                    (0..9).forEach { d ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = ".$d",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (d == decimalValue) FontWeight.Bold else FontWeight.Normal
                                )
                            },
                            onClick = {
                                onSelect(wholeValue + d / 10.0)
                                decimalExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TotalColumn(
    label: String,
    holes: IntRange,
    primaryTee: GolfTee?,
    players: List<com.weressobach.app.model.User>,
    derivedRows: List<DerivedRow>,
    scoreState: Map<String, Int?>,
    handicapState: Map<String, Double>,
    showNet: Boolean,
    useLegacyMode: Boolean,
    legacyParState: Map<Int, Int>,
    teeForPlayer: (String) -> GolfTee?,
    strokesOnHole: (GolfTee?, Int, Int) -> Int,
    legacyStrokesOnHole: (Int, Int) -> Int
) {
    Column {
        // Label
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 44.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
        }

        // SI placeholder
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 44.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.2f))
        )

        // Par total
        val parTotal = holes.sumOf { hole ->
            primaryTee?.parForHole(hole) ?: legacyParState[hole] ?: 4
        }
        Box(
            modifier = Modifier
                .size(width = 44.dp, height = 44.dp)
                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.3f)),
            contentAlignment = Alignment.Center
        ) {
            Text("$parTotal", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }

        // Player gross totals
        players.forEach { player ->
            val scores = holes.mapNotNull { hole -> scoreState["${player.id}_$hole"] }
            val total = scores.sum()
            val hasScores = scores.isNotEmpty()
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (hasScores) "$total" else "--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Player net totals
        if (showNet) {
            players.forEach { player ->
                val hcp = handicapState[player.id]?.toInt() ?: 0
                val playerTee = teeForPlayer(player.id)
                val playedHoles = holes.filter { scoreState["${player.id}_$it"] != null }
                val hasScores = playedHoles.isNotEmpty()
                val netTotal = playedHoles.sumOf { hole ->
                    val gross = scoreState["${player.id}_$hole"] ?: 0
                    val strokes = if (useLegacyMode) legacyStrokesOnHole(hcp, hole)
                    else strokesOnHole(playerTee, hcp, hole)
                    gross - strokes
                }
                Box(
                    modifier = Modifier
                        .size(width = 44.dp, height = 44.dp)
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        .background(MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (hasScores) "$netTotal" else "--",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }

        // Derived-row totals (team best per pairing — four-ball).
        derivedRows.forEach { row ->
            val tint = TeamColors.parse(row.colorHex)
            val cellBg = tint?.copy(alpha = 0.18f)
                ?: MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.15f)
            val played = holes.filter { hole -> derivedScoreAt(row, hole, scoreState) != null }
            val hasScores = played.isNotEmpty()
            val sum = played.sumOf { hole -> derivedScoreAt(row, hole, scoreState) ?: 0 }
            Box(
                modifier = Modifier
                    .size(width = 44.dp, height = 44.dp)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .background(cellBg),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (hasScores) "$sum" else "--",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════
// Scramble shot tracker
// ═══════════════════════════════════════════════════════════════════════

/**
 * Per-hole log of whose shot the team kept. Reads from [GolfRound.scrambleShots]
 * and pushes mutations through [onChange]; realtime then mirrors the JSONB
 * column back into every player's app.
 */
@Composable
private fun ScrambleShotsPanel(
    round: GolfRound,
    players: List<User>,
    teams: List<GolfTeam>,
    isViewer: Boolean,
    onChange: (Map<String, List<ScrambleShot>>) -> Unit,
) {
    // (hole, teamIndex) — teamIndex == -1 means "Unassigned" (catch-all
    // for shots whose playerId isn't on any pairing).
    var adding by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // (hole, shot index inside the hole's shot list)
    var editing by remember { mutableStateOf<Pair<Int, Int>?>(null) }

    Text(
        text = "Shots used per hole",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
    )
    Spacer(Modifier.height(4.dp))
    Text(
        text = if (teams.isEmpty())
            "Tap + to record whose drive/approach/putt the team kept."
        else
            "Each team's shots are in their own row in order — drive, approach, putt.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(8.dp))

    val shotsByHole = round.scrambleShots
    // Stable team-of lookup so per-team filtering doesn't iterate pairings on every chip.
    val teamForPlayer: Map<String, Int> = remember(teams) {
        teams.flatMap { t -> t.memberIds.map { id -> id to t.index } }.toMap()
    }

    for (hole in 1..18) {
        val key = hole.toString()
        // (originalIndex, shot) — original index lets the editor dialog
        // remove from the same canonical list regardless of the team
        // section the chip rendered under.
        val shots = shotsByHole[key].orEmpty().withIndex().toList()

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
        ) {
            Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                // Hole label
                Text(
                    text = "Hole $hole",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.height(6.dp))

                if (teams.isEmpty()) {
                    // No pairings yet — fall back to flat single-row UI so the
                    // host can still log shots before assigning teams.
                    ShotChipRow(
                        shots = shots,
                        players = players,
                        isViewer = isViewer,
                        onEdit = { idx -> editing = hole to idx },
                        onAdd = { adding = hole to -1 },
                    )
                } else {
                    teams.forEach { team ->
                        val teamShots = shots.filter { (_, shot) ->
                            teamForPlayer[shot.playerId] == team.index
                        }
                        ShotTeamSection(
                            team = team,
                            shots = teamShots,
                            players = players,
                            isViewer = isViewer,
                            onEdit = { idx -> editing = hole to idx },
                            onAdd = { adding = hole to team.index },
                        )
                    }
                    val orphanShots = shots.filter { (_, shot) ->
                        shot.playerId !in teamForPlayer
                    }
                    if (orphanShots.isNotEmpty()) {
                        ShotOrphanSection(
                            shots = orphanShots,
                            players = players,
                            isViewer = isViewer,
                            onEdit = { idx -> editing = hole to idx },
                        )
                    }
                }
            }
        }
    }

    adding?.let { (hole, teamIndex) ->
        // Filter player picker to the team being added to. teamIndex == -1
        // (fallback flat UI) shows all players.
        val pickerPlayers = if (teamIndex < 0) players
        else {
            val team = teams.firstOrNull { it.index == teamIndex }
            val memberIds = team?.memberIds.orEmpty().toSet()
            players.filter { it.id in memberIds }
        }
        AddShotDialog(
            players = pickerPlayers.ifEmpty { players },
            onDismiss = { adding = null },
            onConfirm = { playerId, label ->
                val key = hole.toString()
                val existing = shotsByHole[key].orEmpty()
                val updated = shotsByHole.toMutableMap().apply {
                    put(key, existing + ScrambleShot(playerId, label))
                }
                onChange(updated)
                adding = null
            },
        )
    }

    editing?.let { (hole, idx) ->
        val key = hole.toString()
        val current = shotsByHole[key]?.getOrNull(idx)
        if (current == null) {
            editing = null
        } else {
            AlertDialog(
                onDismissRequest = { editing = null },
                title = { Text("Remove shot?") },
                text = {
                    val pname = players.firstOrNull { it.id == current.playerId }
                        ?.let { it.nickname ?: it.name } ?: "?"
                    val label = if (current.label.isBlank()) pname else "$pname · ${current.label}"
                    Text("Remove $label from hole $hole?")
                },
                confirmButton = {
                    TextButton(onClick = {
                        val existing = shotsByHole[key].orEmpty().toMutableList()
                        if (idx in existing.indices) existing.removeAt(idx)
                        val updated = shotsByHole.toMutableMap().apply {
                            if (existing.isEmpty()) remove(key) else put(key, existing.toList())
                        }
                        onChange(updated)
                        editing = null
                    }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = { editing = null }) { Text("Cancel") }
                },
            )
        }
    }
}

/**
 * One row of shot chips for a team within a hole. Header = colored dot +
 * team name; chips show "{player} · {label}" and tap-to-remove.
 */
@Composable
private fun ShotTeamSection(
    team: GolfTeam,
    shots: List<IndexedValue<ScrambleShot>>,
    players: List<User>,
    isViewer: Boolean,
    onEdit: (originalIndex: Int) -> Unit,
    onAdd: () -> Unit,
) {
    val tint = TeamColors.parse(team.colorHex)
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.width(110.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (tint != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(tint),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = team.name,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (shots.isEmpty()) {
                Text(
                    text = "—",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                shots.forEach { (origIdx, shot) ->
                    val pname = players.firstOrNull { it.id == shot.playerId }
                        ?.let { it.nickname ?: it.name } ?: "?"
                    val chipLabel = if (shot.label.isBlank()) pname else "$pname · ${shot.label}"
                    FilterChip(
                        selected = false,
                        onClick = { if (!isViewer) onEdit(origIdx) },
                        label = {
                            Text(chipLabel, style = MaterialTheme.typography.labelSmall)
                        },
                    )
                }
            }
            if (!isViewer) {
                IconButton(
                    onClick = onAdd,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        Icons.Filled.Add,
                        contentDescription = "Add shot for ${team.name}",
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
    }
}

/**
 * Catch-all row for shots whose playerId isn't on any pairing. Read-only +
 * tap-to-remove — host should re-add via the right team after fixing the
 * pairings.
 */
@Composable
private fun ShotOrphanSection(
    shots: List<IndexedValue<ScrambleShot>>,
    players: List<User>,
    isViewer: Boolean,
    onEdit: (originalIndex: Int) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "Unassigned",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(110.dp),
        )
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            shots.forEach { (origIdx, shot) ->
                val pname = players.firstOrNull { it.id == shot.playerId }
                    ?.let { it.nickname ?: it.name } ?: "?"
                val chipLabel = if (shot.label.isBlank()) pname else "$pname · ${shot.label}"
                FilterChip(
                    selected = false,
                    onClick = { if (!isViewer) onEdit(origIdx) },
                    label = {
                        Text(chipLabel, style = MaterialTheme.typography.labelSmall)
                    },
                )
            }
        }
    }
}

/**
 * Flat single-row of chips, no team header. Used as a fallback when the
 * round has no pairings configured.
 */
@Composable
private fun ShotChipRow(
    shots: List<IndexedValue<ScrambleShot>>,
    players: List<User>,
    isViewer: Boolean,
    onEdit: (originalIndex: Int) -> Unit,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (shots.isEmpty()) {
            Text(
                text = "—",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            shots.forEach { (origIdx, shot) ->
                val pname = players.firstOrNull { it.id == shot.playerId }
                    ?.let { it.nickname ?: it.name } ?: "?"
                val chipLabel = if (shot.label.isBlank()) pname else "$pname · ${shot.label}"
                FilterChip(
                    selected = false,
                    onClick = { if (!isViewer) onEdit(origIdx) },
                    label = {
                        Text(chipLabel, style = MaterialTheme.typography.labelSmall)
                    },
                )
            }
        }
        if (!isViewer) {
            IconButton(
                onClick = onAdd,
                modifier = Modifier.size(32.dp),
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Add shot",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private val SHOT_LABELS = listOf("drive", "approach", "chip", "putt", "")

@Composable
private fun AddShotDialog(
    players: List<User>,
    onDismiss: () -> Unit,
    onConfirm: (playerId: String, label: String) -> Unit,
) {
    var playerId by remember { mutableStateOf(players.firstOrNull()?.id ?: "") }
    var label by remember { mutableStateOf("drive") }
    var playerExpanded by remember { mutableStateOf(false) }
    var labelExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add shot") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column {
                    Text(
                        text = "Player",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    val selectedName = players.firstOrNull { it.id == playerId }
                        ?.let { it.nickname ?: it.name } ?: "(pick player)"
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable { playerExpanded = true },
                        ) {
                            Text(
                                text = selectedName,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        DropdownMenu(
                            expanded = playerExpanded,
                            onDismissRequest = { playerExpanded = false },
                        ) {
                            players.forEach { p ->
                                DropdownMenuItem(
                                    text = { Text(p.nickname ?: p.name) },
                                    onClick = {
                                        playerId = p.id
                                        playerExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
                Column {
                    Text(
                        text = "Label (optional)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth().clickable { labelExpanded = true },
                        ) {
                            Text(
                                text = label.ifBlank { "(no label)" },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        DropdownMenu(
                            expanded = labelExpanded,
                            onDismissRequest = { labelExpanded = false },
                        ) {
                            SHOT_LABELS.forEach { l ->
                                DropdownMenuItem(
                                    text = { Text(l.ifBlank { "(no label)" }) },
                                    onClick = {
                                        label = l
                                        labelExpanded = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = playerId.isNotBlank(),
                onClick = { onConfirm(playerId, label) },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
