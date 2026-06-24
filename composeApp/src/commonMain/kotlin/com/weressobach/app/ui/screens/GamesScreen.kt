package com.weressobach.app.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalBar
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.feature.points.defaultSelectedDay
import com.weressobach.app.feature.points.enumerateTripDays
import com.weressobach.app.feature.points.guestTotal
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.PointsColumn
import com.weressobach.app.model.PointsCount
import com.weressobach.app.model.WeightEntry
import com.weressobach.app.platform.todayLocalIso
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.OlympicsLeaderboardCard
import com.weressobach.app.ui.theme.MedalBronze
import com.weressobach.app.ui.theme.MedalGold
import com.weressobach.app.ui.theme.MedalSilver
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.random.Random

/** Returns the trip's configured points-counter columns, or the wholesome
 *  defaults when the host hasn't customized them yet. */
private fun columnsFor(config: AppConfig): List<PointsColumn> =
    config.tripMeta.pointsColumns.ifEmpty { PointsColumn.DEFAULTS }

/** Display string for a single points-counter cell. Drops the decimal
 *  when it's a whole number; renders "1.5" / "2.5" etc. when fractional. */
private fun pointsCellDisplay(value: Double): String =
    if (value == value.toInt().toDouble()) "${value.toInt()}"
    else ((value * 10).toInt() / 10.0).toString()


private val MONTH_ABBR = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

/** "2026-05-28" → "May 28". Fallback returns the raw input. */
internal fun dayChipLabel(iso: String): String {
    if (iso.length != 10 || iso[4] != '-' || iso[7] != '-') return iso
    val m = iso.substring(5, 7).toIntOrNull() ?: return iso
    val d = iso.substring(8, 10).toIntOrNull() ?: return iso
    if (m !in 1..12) return iso
    return "${MONTH_ABBR[m - 1]} $d"
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun GamesScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    isOrganizer: Boolean = false,
    isViewer: Boolean = false,
    onRunBracket: ((Contest) -> Unit)? = null,
    onRunJeopardy: ((Contest) -> Unit)? = null,
    onRunTrivia: ((Contest) -> Unit)? = null,
    onJoinTrivia: ((Contest) -> Unit)? = null,
    onOpenOlympicsBuilder: (() -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val repository = remember { AppDependencies.configRepository }
    val guests = config.guests
    var showNewContest by remember { mutableStateOf(false) }
    var showAwardPoints by remember { mutableStateOf<Contest?>(null) }
    var showAwardPlaces by remember { mutableStateOf<Contest?>(null) }
    var showManageTeams by remember { mutableStateOf<Contest?>(null) }
    var showEditContest by remember { mutableStateOf<Contest?>(null) }
    // Drinks counter is collapsed by default — it's tall (one row per guest
    // + leaderboard) and most of the time the user is here to look at the
    // Olympics leaderboard / schedule, not increment shots.
    var pointsCounterExpanded by remember { mutableStateOf(false) }
    var showColumnsEditor by remember { mutableStateOf(false) }

    // Stable order — don't re-sort on every tap
    val stableGuests = remember(guests) { guests.sortedBy { it.name } }
    // Shared horizontal scroll state so header and all rows scroll together
    val sharedScrollState = rememberScrollState()

    // Live-trivia heads-up — when a host starts a session, every other
    // phone polling this tab sees a banner. Poll every 6s while the
    // screen is foregrounded; clean up when it leaves composition.
    val triviaRepo = remember { AppDependencies.triviaRepository }
    val tripId = remember { repository.getCurrentTripId() }
    val myGuestId = remember { repository.getOrCreateGuestId() }
    var liveTriviaContestId by remember { mutableStateOf<String?>(null) }
    var liveTriviaHostId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tripId, isViewer) {
        if (tripId == null || isViewer) return@LaunchedEffect
        while (true) {
            val res = triviaRepo.fetchActiveSessionForTrip(tripId)
            liveTriviaContestId = res.getOrNull()?.contestId
            liveTriviaHostId = res.getOrNull()?.hostGuestId
            kotlinx.coroutines.delay(6000)
        }
    }

    // Per-day drink leaderboard (migration 014). When `selectedDay` is null
    // the counter sums across days; when it's a YYYY-MM-DD the counter shows
    // and writes that day only. Default to today clamped to the trip range,
    // falling back to the trip start when the trip is in the future or has
    // no dates set.
    val tripDays = remember(config.tripMeta.startDate, config.tripMeta.endDate) {
        enumerateTripDays(config.tripMeta.startDate, config.tripMeta.endDate)
    }
    var selectedDay by remember(tripDays) {
        mutableStateOf(
            defaultSelectedDay(config.tripMeta.startDate, config.tripMeta.endDate)
        )
    }
    // Day that increments target. In per-day mode = the selection. In
    // "All days" mode we still need to attribute writes to a specific day so
    // the leaderboard stays fair — fall back to today clamped to range.
    val writeDay: String = selectedDay
        ?: defaultSelectedDay(config.tripMeta.startDate, config.tripMeta.endDate)
        ?: todayLocalIso()

    val activeContests = config.contests.filter { it.status == "active" }
    val completedContests = config.contests.filter { it.status == "completed" }
    val contestLeaderboard = guests.map { guest ->
        val totalPts = config.contests.sumOf { it.points[guest.id] ?: 0 }
        guest to totalPts
    }.filter { it.second > 0 }
        .sortedByDescending { it.second }

    val cardShape = MaterialTheme.shapes.medium
    val cardColor = MaterialTheme.colorScheme.surface

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 24.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        // Header
        item {
            Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 20.dp)) {
                Text(
                    text = "Games",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Olympics & contests",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // ── LIVE TRIVIA HEADS-UP ────────────────────────────────────
        // Shown to anyone OTHER than the host of the live session — the
        // host is already on their runner screen (or one back-tap away
        // from it), and routing them here would mis-drop them into the
        // Player view.
        liveTriviaContestId?.let { contestId ->
            val contest = config.contests.firstOrNull { it.id == contestId }
            val iAmHost = liveTriviaHostId == myGuestId
            if (contest != null && !iAmHost && onJoinTrivia != null) {
                item {
                    LiveTriviaBanner(
                        contestName = contest.title,
                        onJoin = { onJoinTrivia(contest) },
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        // Olympics surfaces are hidden from non-organizers when the creator
        // flipped the toggle in the Olympics builder. Replaced by a teaser
        // banner below so guests know there's a surprise coming.
        val olympicsHidden = config.tripMeta.olympicsHiddenForGuests && !isOrganizer

        // ── OLYMPICS LEADERBOARD — points across all games ──────────
        if (!olympicsHidden) {
            item {
                OlympicsLeaderboardCard(config)
                Spacer(Modifier.height(16.dp))
            }
        }

        // ── OLYMPICS BUILDER CTA (organizers only) ─────────────────
        // Quick path from the public Games tab into the host setup so the
        // organizer never has to dig through Trip Setup mid-party.
        if (isOrganizer && onOpenOlympicsBuilder != null) {
            item {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    OlympicsBuilderCta(
                        gameCount = config.contests.size,
                        onClick = onOpenOlympicsBuilder,
                    )
                    Spacer(Modifier.height(16.dp))
                }
            }
        }

        // ── HIDDEN-OLYMPICS TEASER (guests only when toggle is on) ─
        if (olympicsHidden) {
            item {
                HiddenOlympicsTeaser(
                    gameCount = config.contests.size,
                    revealDateIso = config.tripMeta.olympicsRevealDate,
                )
                Spacer(Modifier.height(16.dp))
            }
        }

        // ── DRINKS COUNTER (collapsible, default collapsed) ──────
        // Lives above Schedule so the user lands on it without scrolling,
        // but starts collapsed so it doesn't crowd out the Schedule /
        // Contests below. Tap the header card to expand the per-guest
        // grid + day chips + leaderboard.
        if (config.tripMeta.pointsCounterEnabled) {
        val pointsColumns = columnsFor(config)

        // Always-visible header. Collapsed = flashy "group total" banner
        // (medal pulse + colored border) to entice taps; expanded =
        // compact title row so the body below has room.
        item {
            // Trip-wide group total across all guests, all columns, all days.
            val groupTotal = remember(config.pointsCounts, stableGuests, pointsColumns) {
                stableGuests.sumOf { g ->
                    pointsColumns.sumOf { col ->
                        guestTotal(config.pointsCounts, g.id, col.key, null)
                    }
                }
            }

            if (!pointsCounterExpanded) {
                CollapsedDrinksBanner(
                    groupTotal = groupTotal,
                    onClick = { pointsCounterExpanded = true },
                )
            } else {
                AppCard(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    onClick = { pointsCounterExpanded = false },
                ) {
                    Row(
                        Modifier.padding(16.dp).fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = com.weressobach.app.branding.SingleTripLock.POINTS_COUNTER_LABEL,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        if (isOrganizer) {
                            IconButton(
                                onClick = { showColumnsEditor = true },
                                modifier = Modifier.size(32.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = "Edit columns",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Icon(
                            Icons.Outlined.ExpandMore,
                            contentDescription = "Collapse",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.rotate(180f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }

        if (pointsCounterExpanded) {
            // Subtitle + day chips + column header
            item {
                Surface(
                    color = cardColor,
                    shadowElevation = 2.dp,
                    shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 0.dp)) {
                        Text(
                            text = com.weressobach.app.branding.SingleTripLock.POINTS_COUNTER_SUBTITLE,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (tripDays.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                AppChip(
                                    label = "All days",
                                    selected = selectedDay == null,
                                    onClick = { selectedDay = null },
                                )
                                tripDays.forEachIndexed { idx, day ->
                                    AppChip(
                                        label = "Day ${idx + 1} · ${dayChipLabel(day)}",
                                        selected = selectedDay == day,
                                        onClick = { selectedDay = day },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        // Column header row
                        Row(Modifier.fillMaxWidth()) {
                            Box(
                                Modifier
                                    .width(80.dp)
                                    .height(36.dp)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                    .padding(horizontal = 6.dp),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                Text(
                                    "Name",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Row(Modifier.horizontalScroll(sharedScrollState)) {
                                pointsColumns.forEach { col ->
                                    Box(
                                        Modifier
                                            .width(72.dp)
                                            .height(36.dp)
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            col.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                        )
                                    }
                                }
                                Box(
                                    Modifier
                                        .width(56.dp)
                                        .height(36.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        "Total",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Per-guest rows
            itemsIndexed(stableGuests, key = { _, g -> "pc_${g.id}" }) { index, guest ->
                val isLast = index == stableGuests.lastIndex
                val shape = if (isLast) RoundedCornerShape(bottomStart = 16.dp, bottomEnd = 16.dp) else RoundedCornerShape(0.dp)

                Surface(
                    color = cardColor,
                    shadowElevation = 2.dp,
                    shape = shape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .then(if (isLast) Modifier.padding(bottom = 0.dp) else Modifier)
                ) {
                    Row(
                        Modifier.padding(horizontal = 16.dp)
                            .then(if (isLast) Modifier.padding(bottom = 16.dp) else Modifier)
                    ) {
                        Box(
                            Modifier
                                .width(80.dp)
                                .height(48.dp)
                                .background(cardColor)
                                .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                guest.name,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                        Row(Modifier.horizontalScroll(sharedScrollState)) {
                            pointsColumns.forEach { col ->
                                val count = guestTotal(config.pointsCounts, guest.id, col.key, selectedDay)
                                val targetDay = writeDay
                                // Drinks-lock toggle: when set, only organizers
                                // can tap +/-. Guards against accidental taps
                                // during the trip when the host wants
                                // centralized control of the score.
                                val locked = config.tripMeta.drinksCounterLocked && !isOrganizer
                                PointsCell(
                                    count = count,
                                    readOnly = isViewer || locked,
                                    onIncrement = {
                                        if (tripId == null) return@PointsCell
                                        scope.launch {
                                            repository.incrementPointsCount(
                                                tripId = tripId,
                                                playerId = guest.id,
                                                columnKey = col.key,
                                                dayDate = targetDay,
                                                delta = col.increment,
                                            )
                                        }
                                    },
                                    onDecrement = {
                                        if (tripId == null) return@PointsCell
                                        // Server clamps at 0 — no need to
                                        // gate locally on current value.
                                        scope.launch {
                                            repository.incrementPointsCount(
                                                tripId = tripId,
                                                playerId = guest.id,
                                                columnKey = col.key,
                                                dayDate = targetDay,
                                                delta = -col.increment,
                                            )
                                        }
                                    }
                                )
                            }
                            val total = pointsColumns.sumOf { col ->
                                guestTotal(config.pointsCounts, guest.id, col.key, selectedDay)
                            }
                            Box(
                                Modifier
                                    .width(56.dp)
                                    .height(48.dp)
                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.15f))
                                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    pointsCellDisplay(total),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Per-day leaderboard (only if anyone has scored).
            item {
                val leaderboard = guests.map { guest ->
                    val total = pointsColumns.sumOf { col ->
                        guestTotal(config.pointsCounts, guest.id, col.key, selectedDay)
                    }
                    guest to total
                }.filter { it.second > 0 }
                    .sortedByDescending { it.second }

                if (leaderboard.isNotEmpty()) {
                    Spacer(Modifier.height(20.dp))
                    AppCard(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Column(Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (selectedDay == null) "Points Leaderboard · All days"
                                           else "Points Leaderboard · ${dayChipLabel(selectedDay!!)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            leaderboard.forEachIndexed { index, (guest, total) ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val medal = when (index) {
                                        0 -> "#1"
                                        1 -> "#2"
                                        2 -> "#3"
                                        else -> "#${index + 1}"
                                    }
                                    Text(
                                        text = medal,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = when (index) {
                                            0 -> MedalGold
                                            1 -> MedalSilver
                                            2 -> MedalBronze
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.width(32.dp)
                                    )
                                    Text(
                                        text = guest.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = "${pointsCellDisplay(total)} pts",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
        } // end pointsCounterEnabled (above-schedule)

        // ── OLYMPICS — SCHEDULE + RUN A GAME ──────────────────────
        // Each contest gets a card showing its title, schedule (if any),
        // and a run/join button when the game type is launchable.
        //
        // Bracket / Jeopardy: organizer-only (those are single-device runners
        // for the host's phone). Trivia: everyone — players need to launch
        // into the player UI on their own phone to tap colored tiles.
        //
        // Hidden when the creator flipped the toggle (and the viewer isn't
        // an organizer) — the teaser above stands in instead.
        if (config.contests.isNotEmpty() && !olympicsHidden) {
            item {
                val sorted = com.weressobach.app.feature.games_admin.sortContests(config.contests)
                val mainSchedule = sorted.filter {
                    !com.weressobach.app.feature.games_admin.isOptionalContest(it, config.pointLadder)
                }
                val optionalSchedule = sorted.filter {
                    com.weressobach.app.feature.games_admin.isOptionalContest(it, config.pointLadder)
                }

                @Composable
                fun renderRow(contest: Contest) {
                    val canBracket = onRunBracket != null &&
                        com.weressobach.app.ui.screens.admin.bracketEligible(contest.gameType) &&
                        (isOrganizer || contest.bracketState != null)
                    val canJeopardy = isOrganizer && onRunJeopardy != null &&
                        com.weressobach.app.ui.screens.admin.jeopardyEligible(contest.gameType)
                    val canTrivia = onRunTrivia != null &&
                        com.weressobach.app.ui.screens.admin.triviaEligible(contest.gameType)
                    val contestTeams = config.contestTeams.filter { it.contestId == contest.id }
                    ScheduleGameRow(
                        contest = contest,
                        tripLadder = config.pointLadder,
                        teams = contestTeams,
                        guests = config.guests,
                        isOrganizer = isOrganizer,
                        onRunBracket = if (canBracket) {
                            { onRunBracket?.invoke(contest) }
                        } else null,
                        onRunJeopardy = if (canJeopardy) {
                            { onRunJeopardy?.invoke(contest) }
                        } else null,
                        onRunTrivia = if (canTrivia) {
                            { onRunTrivia?.invoke(contest) }
                        } else null,
                    )
                    Spacer(Modifier.height(8.dp))
                }

                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Spacer(Modifier.height(8.dp))
                    mainSchedule.forEach { renderRow(it) }

                    if (optionalSchedule.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Optional games",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        optionalSchedule.forEach { renderRow(it) }
                    }
                }
            }
        }

        // ── CONTESTS — ORGANIZER-ONLY ──────────────────────────
        // The Pick Winners / Custom Pts / Done / Manage Teams CTAs all
        // live in the Olympics editor now too — guests + viewers have no
        // edit actions here, so the whole section is pure noise for them.
        // The OlympicsLeaderboardCard at the top still gives everyone the
        // trip-wide standings.
        if (isOrganizer) {

        item {
            Column(Modifier.padding(horizontal = 20.dp).padding(top = 20.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Contests",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    if (!isViewer) {
                        OutlinedButton(
                            onClick = { showNewContest = true },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                Icons.Outlined.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("New", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        // Active contests
        if (activeContests.isNotEmpty()) {
            item {
                Column(
                    Modifier.padding(horizontal = 20.dp).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    activeContests.forEach { contest ->
                        ContestCard(
                            contest = contest,
                            guests = config.guests,
                            teams = config.contestTeams.filter { it.contestId == contest.id },
                            onAwardPoints = { showAwardPoints = contest },
                            onAwardPlaces = { showAwardPlaces = contest },
                            onManageTeams = { showManageTeams = contest },
                            onComplete = {
                                val updated = contest.copy(status = "completed")
                                scope.launch { repository.upsertContest(updated) }
                            },
                            onEdit = if (isOrganizer) {
                                { showEditContest = contest }
                            } else null,
                            readOnly = isViewer,
                        )
                    }
                }
            }
        }

        if (completedContests.isNotEmpty()) {
            item {
                Column(
                    Modifier.padding(horizontal = 20.dp).padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Completed",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    completedContests.forEach { contest ->
                        ContestCard(
                            contest = contest,
                            guests = config.guests,
                            teams = config.contestTeams.filter { it.contestId == contest.id },
                            onAwardPoints = { showAwardPoints = contest },
                            onAwardPlaces = { showAwardPlaces = contest },
                            onManageTeams = { showManageTeams = contest },
                            onComplete = null,
                            onReopen = {
                                val updated = contest.copy(status = "active")
                                scope.launch { repository.upsertContest(updated) }
                            },
                            onEdit = if (isOrganizer) {
                                { showEditContest = contest }
                            } else null,
                            readOnly = isViewer,
                        )
                    }
                }
            }
        }

        // Contest points leaderboard
        if (contestLeaderboard.isNotEmpty()) {
            item {
                AppCard(modifier = Modifier.padding(horizontal = 20.dp).padding(top = 12.dp)) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Outlined.EmojiEvents,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Contest Leaderboard",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        contestLeaderboard.forEachIndexed { index, (guest, pts) ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when (index) {
                                        0 -> MedalGold
                                        1 -> MedalSilver
                                        2 -> MedalBronze
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.width(32.dp)
                                )
                                Text(
                                    text = guest.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "$pts pts",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (config.contests.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 24.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "No contests yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Create one to get the competition going",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        } // end isOrganizer (Contests section)

        // ── YANGTZE WEIGHT CHALLENGE ──────────────────────────
        if (config.showWeightChallenge) {
            item {
                WeightChallengeSection(config = config, readOnly = isViewer)
            }
        }
    }

    // New Contest Dialog
    if (showNewContest) {
        NewContestDialog(
            onDismiss = { showNewContest = false },
            onCreate = { title, description, type ->
                val id = "contest_${Random.nextInt(100000, 999999)}"
                val contest = Contest(
                    id = id,
                    title = title,
                    description = description.ifBlank { null },
                    type = type,
                    createdAt = ""
                )
                scope.launch { repository.upsertContest(contest) }
                showNewContest = false
            }
        )
    }

    // Award Points Dialog (legacy free-points flow — kept for fine-grained adjustments)
    if (showAwardPoints != null) {
        AwardPointsDialog(
            contest = showAwardPoints!!,
            guests = config.guests,
            onDismiss = { showAwardPoints = null },
            onAward = { playerId, pts ->
                val contest = showAwardPoints!!
                val updatedPoints = contest.points.toMutableMap()
                updatedPoints[playerId] = (updatedPoints[playerId] ?: 0) + pts
                val updated = contest.copy(points = updatedPoints)
                scope.launch { repository.upsertContest(updated) }
                showAwardPoints = null
            }
        )
    }

    // Award Places Dialog (Olympics scoring — writes contest_results)
    showAwardPlaces?.let { contest ->
        com.weressobach.app.ui.screens.games.AwardPlacesDialog(
            repository = repository,
            config = config,
            contest = contest,
            onDismiss = { showAwardPlaces = null },
            onAwarded = { showAwardPlaces = null },
        )
    }

    // Manage Teams Dialog (team contests only)
    showManageTeams?.let { contest ->
        com.weressobach.app.ui.screens.games.ManageTeamsDialog(
            repository = repository,
            config = config,
            contest = contest,
            onDismiss = { showManageTeams = null },
        )
    }

    // Edit Contest Sheet — reuses the OlympicsBuilder's AddOrEditGameSheet
    // so the host gets the full editor (title, description, type, schedule
    // pickers, custom point ladder, team toggle) without leaving the
    // Games tab. The patched contest goes through repository.upsertContest
    // (same path Reopen / Complete use) so the local config + realtime
    // stay consistent.
    showEditContest?.let { contest ->
        com.weressobach.app.ui.screens.admin.AddOrEditGameSheet(
            initial = contest,
            tripLadder = config.pointLadder,
            tripGuestCount = config.guests.size,
            repository = repository,
            config = config,
            onDismiss = { showEditContest = null },
            onSave = { result ->
                val patched = contest.copy(
                    title = result.title,
                    description = result.description,
                    gameType = result.gameType,
                    topNAwarded = result.topNAwarded,
                    punishLast = result.punishLast,
                    isTeamGame = result.isTeamGame,
                    scheduledAt = result.scheduledAt,
                    pointLadder = result.customLadder,
                )
                scope.launch { repository.upsertContest(patched) }
                showEditContest = null
            },
        )
    }

    if (showColumnsEditor && tripId != null) {
        val tripAdminRepo = remember(repository) {
            com.weressobach.app.feature.trip_admin.TripAdminRepository(repository)
        }
        com.weressobach.app.ui.components.PointsColumnsEditorSheet(
            tripId = tripId,
            initial = config.tripMeta.pointsColumns,
            tripAdminRepo = tripAdminRepo,
            onDismiss = { showColumnsEditor = false },
            onSaved = { showColumnsEditor = false },
            initialLocked = config.tripMeta.drinksCounterLocked,
        )
    }
}

@Composable
private fun PointsCell(
    count: Double,
    onIncrement: () -> Unit,
    onDecrement: () -> Unit,
    readOnly: Boolean = false,
) {
    Row(
        modifier = Modifier
            .width(72.dp)
            .height(48.dp)
            .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (!readOnly) {
            // Disable the click at 0 so an exhausted cell doesn't soak up taps
            // and confuse the host. The icon stays visible (greyed out) so the
            // affordance is still obvious — it just can't go below zero.
            Box(
                Modifier
                    .size(20.dp)
                    .clickable(enabled = count > 0.0, onClick = onDecrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Remove,
                    contentDescription = "Remove",
                    modifier = Modifier.size(14.dp),
                    tint = if (count > 0.0) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
        Text(
            text = pointsCellDisplay(count),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.width(if (readOnly) 72.dp else 24.dp),
            textAlign = TextAlign.Center
        )
        if (!readOnly) {
            Box(
                Modifier
                    .size(20.dp)
                    .clickable(onClick = onIncrement),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Add,
                    contentDescription = "Add",
                    modifier = Modifier.size(14.dp),
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContestCard(
    contest: Contest,
    guests: List<com.weressobach.app.model.User>,
    teams: List<com.weressobach.app.model.ContestTeam>,
    onAwardPoints: () -> Unit,
    onAwardPlaces: () -> Unit,
    onManageTeams: () -> Unit,
    onComplete: (() -> Unit)?,
    onReopen: (() -> Unit)? = null,
    // Optional edit-pencil button to the right of the title. Opens the
    // full AddOrEditGameSheet (title, description, type, schedule, points,
    // team-game toggle) so organizers don't have to leave the Games tab
    // to rename a "Custom game (edit later)" once the details are known.
    onEdit: (() -> Unit)? = null,
    readOnly: Boolean = false,
) {
    val isActive = contest.status == "active"

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = contest.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (contest.description != null) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = contest.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (onEdit != null && !readOnly) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit contest",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isActive) MaterialTheme.colorScheme.tertiaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                ) {
                    Text(
                        text = if (isActive) contest.type.replaceFirstChar { it.uppercase() }
                        else "Done",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (isActive) MaterialTheme.colorScheme.onTertiaryContainer
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            // Points awarded so far
            if (contest.points.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    thickness = 0.5.dp
                )
                Spacer(Modifier.height(8.dp))
                contest.points.entries
                    .sortedByDescending { it.value }
                    .forEach { (playerId, pts) ->
                        val name = guests.firstOrNull { it.id == playerId }?.name ?: playerId
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "$pts pts",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
            }

            // Teams (team games only). Shown to all viewers so guests can
            // confirm which side they're on without opening Manage teams.
            if (contest.isTeamGame && teams.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                TeamsRow(teams = teams, guests = guests)
            }

            // Actions
            if (isActive && !readOnly) {
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = onAwardPlaces,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Pick Winners",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onAwardPoints,
                        shape = MaterialTheme.shapes.small,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                "Custom Pts",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        }
                    }
                    if (onComplete != null) {
                        OutlinedButton(
                            onClick = onComplete,
                            shape = MaterialTheme.shapes.small,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "Done",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
                if (contest.isTeamGame) {
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = onManageTeams,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Manage teams", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }

            // Reopen button for completed contests (so organizers can fix scoring)
            if (!isActive && !readOnly && onReopen != null) {
                Spacer(Modifier.height(10.dp))
                TextButton(
                    onClick = onReopen,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        Icons.Outlined.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text("Reopen to edit", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun NewContestDialog(
    onDismiss: () -> Unit,
    onCreate: (title: String, description: String, type: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("solo") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Contest") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(title) { title = "" } },
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    trailingIcon = { ClearTrailingIcon(description) { description = "" } },
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == "solo",
                        onClick = { type = "solo" },
                        label = { Text("Solo") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                    FilterChip(
                        selected = type == "team",
                        onClick = { type = "team" },
                        label = { Text("Team") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onCreate(title, description, type) },
                enabled = title.isNotBlank()
            ) {
                Text("Create")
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
private fun AwardPointsDialog(
    contest: Contest,
    guests: List<com.weressobach.app.model.User>,
    onDismiss: () -> Unit,
    onAward: (playerId: String, points: Int) -> Unit
) {
    var selectedPlayer by remember { mutableStateOf<String?>(null) }
    var pointsText by remember { mutableStateOf("1") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Award Points") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Select player:",
                    style = MaterialTheme.typography.labelLarge
                )
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    guests.forEach { guest ->
                        FilterChip(
                            selected = selectedPlayer == guest.id,
                            onClick = { selectedPlayer = guest.id },
                            label = {
                                Text(
                                    guest.name,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = pointsText,
                    onValueChange = { pointsText = it },
                    label = { Text("Points") },
                    singleLine = true,
                    modifier = Modifier.width(100.dp),
                    trailingIcon = { ClearTrailingIcon(pointsText) { pointsText = "" } },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pts = pointsText.toIntOrNull() ?: 0
                    if (selectedPlayer != null && pts > 0) {
                        onAward(selectedPlayer!!, pts)
                    }
                },
                enabled = selectedPlayer != null && (pointsText.toIntOrNull() ?: 0) > 0
            ) {
                Text("Award")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}


private const val YANGTZE_TARGET_OZ = 3915.0

private fun formatOz(value: Double): String {
    val whole = value.toLong()
    val frac = ((abs(value) - abs(whole.toDouble())) * 10 + 0.5).toLong() % 10
    return if (value < 0) "-${abs(whole)}.$frac" else "$whole.$frac"
}

@Composable
private fun WeightChallengeSection(config: AppConfig, readOnly: Boolean = false) {
    val scope = rememberCoroutineScope()
    val repository = remember { AppDependencies.configRepository }
    val guests = config.guests
    var showSubmitDialog by remember { mutableStateOf(false) }

    // Sort entries by closeness to target
    val rankedEntries = config.weightEntries
        .sortedBy { abs(it.weightOz - YANGTZE_TARGET_OZ) }

    Column(Modifier.padding(horizontal = 20.dp).padding(top = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = MedalGold,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Yangtze Weight Challenge",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Find an item closest to 3,915 oz -- the length of the Yangtze River in miles!",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))

        // Submit button — hidden for viewers.
        if (!readOnly) {
            OutlinedButton(
                onClick = { showSubmitDialog = true },
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Submit Your Item", style = MaterialTheme.typography.labelMedium)
            }
        }

        Spacer(Modifier.height(12.dp))

        // Leaderboard
        if (rankedEntries.isNotEmpty()) {
            AppCard {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = "Leaderboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Target: 3,915 oz",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))

                    rankedEntries.forEachIndexed { index, entry ->
                        val playerName = guests.firstOrNull { it.id == entry.playerId }?.name
                            ?: entry.playerId
                        val diff = entry.weightOz - YANGTZE_TARGET_OZ
                        val diffStr = if (diff >= 0) "+${formatOz(diff)}" else formatOz(diff)

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (index < 3) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    else MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)
                        ) {
                            Row(
                                Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "#${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when (index) {
                                        0 -> MedalGold
                                        1 -> MedalSilver
                                        2 -> MedalBronze
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.width(32.dp)
                                )
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = playerName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (index == 0) FontWeight.Bold else FontWeight.SemiBold
                                    )
                                    Text(
                                        text = entry.item,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = "${formatOz(entry.weightOz)} oz",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "$diffStr oz",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (abs(diff) < 100) MaterialTheme.colorScheme.primary
                                                else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Text(
                text = "No entries yet -- be the first to submit!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
    }

    if (showSubmitDialog) {
        WeightSubmitDialog(
            guests = guests,
            existingEntries = config.weightEntries,
            onDismiss = { showSubmitDialog = false },
            onSubmit = { playerId, item, weightOz ->
                val entry = WeightEntry(
                    id = "weight_$playerId",
                    playerId = playerId,
                    item = item,
                    weightOz = weightOz
                )
                scope.launch { repository.upsertWeightEntry(entry) }
                showSubmitDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeightSubmitDialog(
    guests: List<com.weressobach.app.model.User>,
    existingEntries: List<WeightEntry>,
    onDismiss: () -> Unit,
    onSubmit: (playerId: String, item: String, weightOz: Double) -> Unit
) {
    var selectedPlayer by remember { mutableStateOf<String?>(null) }
    var itemName by remember { mutableStateOf("") }
    var weightText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit Your Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Pick an item you think weighs closest to 3,915 oz!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Who are you?",
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    guests.forEach { guest ->
                        FilterChip(
                            selected = selectedPlayer == guest.id,
                            onClick = {
                                selectedPlayer = guest.id
                                val existing = existingEntries.firstOrNull { it.playerId == guest.id }
                                if (existing != null) {
                                    itemName = existing.item
                                    weightText = existing.weightOz.toString()
                                } else {
                                    itemName = ""
                                    weightText = ""
                                }
                            },
                            label = { Text(guest.name, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    }
                }
                OutlinedTextField(
                    value = itemName,
                    onValueChange = { itemName = it },
                    label = { Text("Item name") },
                    placeholder = { Text("e.g. a bowling ball") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(itemName) { itemName = "" } },
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { weightText = it },
                    label = { Text("Weight (oz)") },
                    placeholder = { Text("e.g. 3920.5") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(weightText) { weightText = "" } },
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val weight = weightText.toDoubleOrNull()
                    if (selectedPlayer != null && itemName.isNotBlank() && weight != null && weight > 0) {
                        onSubmit(selectedPlayer!!, itemName, weight)
                    }
                },
                enabled = selectedPlayer != null && itemName.isNotBlank() && (weightText.toDoubleOrNull() ?: 0.0) > 0
            ) {
                Text("Submit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Hero card on the Games tab that opens the Olympics builder. Shows the
 * primary CTA and a short subtitle. Visible only to organizers.
 */
@Composable
private fun OlympicsBuilderCta(gameCount: Int, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.EmojiEvents,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (gameCount == 0) "Set up your Olympics" else "Edit Olympics",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    if (gameCount == 0)
                        "Pick games, set the schedule, choose how points are awarded."
                    else
                        "Reorder, reschedule, or tweak points across all $gameCount games.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Per-contest row on the Games tab's Schedule list. Shows title, schedule
 * chip (if any), point preview, and the appropriate Run/Join action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleGameRow(
    contest: Contest,
    tripLadder: com.weressobach.app.model.PointLadder,
    teams: List<com.weressobach.app.model.ContestTeam>,
    guests: List<com.weressobach.app.model.User>,
    isOrganizer: Boolean,
    onRunBracket: (() -> Unit)?,
    onRunJeopardy: (() -> Unit)?,
    onRunTrivia: (() -> Unit)?,
) {
    val ladder = contest.pointLadder ?: tripLadder
    val firstPts = ladder.pointsFor(1)
    val pointsBreakdown = (1..contest.topNAwarded.coerceAtLeast(1)).joinToString(" · ") { p ->
        val ord = when (p) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${p}th" }
        "$ord ${ladder.pointsFor(p)}"
    }
    AppCard {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        contest.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        contest.scheduledAt?.takeIf { it.isNotBlank() }?.let { iso ->
                            ScheduleChip(
                                text = com.weressobach.app.ui.screens.admin.formatScheduleShort(iso),
                            )
                        }
                        Text(
                            pointsBreakdown,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                onRunBracket?.let {
                    OutlinedButton(onClick = it, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isOrganizer) "Bracket" else "View bracket",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
                onRunJeopardy?.let {
                    OutlinedButton(onClick = it, shape = MaterialTheme.shapes.small) {
                        Text("Jeopardy", style = MaterialTheme.typography.labelMedium)
                    }
                }
                onRunTrivia?.let {
                    OutlinedButton(onClick = it, shape = MaterialTheme.shapes.small) {
                        Text(
                            if (isOrganizer) "Host Trivia" else "Join Trivia",
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            if (contest.isTeamGame && teams.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                TeamsRow(teams = teams, guests = guests)
            }
        }
    }
}

/**
 * Compact horizontal list of team chips for a team-game contest. Each chip
 * shows the team's color dot, name, and member count. Tapping a chip is a
 * non-op today — this is just an at-a-glance "who's on which side" peek
 * surfaced on the public Games tab so guests don't have to dig into the
 * award/manage dialog to find their team.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeamsRow(
    teams: List<com.weressobach.app.model.ContestTeam>,
    guests: List<com.weressobach.app.model.User>,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        teams.forEach { team ->
            val swatch = com.weressobach.app.ui.theme.TeamColors.parse(team.color)
            val memberNames = team.memberIds.mapNotNull { id ->
                guests.firstOrNull { it.id == id }?.name
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (swatch != null) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(
                                    swatch,
                                    androidx.compose.foundation.shape.CircleShape,
                                ),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    Column {
                        Text(
                            text = team.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (memberNames.isNotEmpty()) {
                            Text(
                                text = memberNames.joinToString(", "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScheduleChip(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Filled.Schedule,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

@Composable
private fun LiveTriviaBanner(contestName: String, onJoin: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.tertiaryContainer,
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .clickable(onClick = onJoin)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "🎯 Trivia is live",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    text = contestName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
            Button(
                onClick = onJoin,
                shape = MaterialTheme.shapes.small,
            ) {
                Text("Join")
            }
        }
    }
}

/**
 * Replaces the Olympics leaderboard + schedule when the creator has
 * flipped the "Hide from guests" toggle. Just a colorful "stay tuned"
 * teaser — no game spoilers.
 *
 * `revealDateIso` = optional YYYY-MM-DD. Empty string → drop the date
 * from the copy entirely.
 */
@Composable
private fun HiddenOlympicsTeaser(
    gameCount: Int,
    revealDateIso: String,
) {
    val infinite = rememberInfiniteTransition(label = "teaser-pulse")
    val pulse = infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1300),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "teaser-pulse-scale",
    )
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.primaryContainer,
            MaterialTheme.colorScheme.tertiaryContainer,
        ),
    )
    val borderColor = MaterialTheme.colorScheme.primary

    val gameWord = if (gameCount == 1) "Game" else "Games"
    val dateLabel = formatRevealDateLong(revealDateIso)
    val subtitle = if (dateLabel.isNotBlank())
        "Hidden until $dateLabel — get ready"
    else
        "Hidden until reveal — get ready"

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(horizontal = 20.dp, vertical = 24.dp),
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally,
                   modifier = Modifier.fillMaxWidth()) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .scale(pulse.value)
                        .background(
                            color = MaterialTheme.colorScheme.primary,
                            shape = RoundedCornerShape(16.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.EmojiEvents,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "$gameCount $gameWord Hidden",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** ISO YYYY-MM-DD → "Friday May 29". Empty/invalid → empty string. */
private fun formatRevealDateLong(iso: String): String {
    if (iso.length != 10 || iso[4] != '-' || iso[7] != '-') return ""
    val y = iso.substring(0, 4).toIntOrNull() ?: return ""
    val m = iso.substring(5, 7).toIntOrNull() ?: return ""
    val d = iso.substring(8, 10).toIntOrNull() ?: return ""
    if (m !in 1..12 || d !in 1..31) return ""
    val months = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December",
    )
    // Zeller's congruence-ish: compute day-of-week. Using the simpler
    // Sakamoto's algorithm for clarity.
    val t = intArrayOf(0, 3, 2, 5, 0, 3, 5, 1, 4, 6, 2, 4)
    val yy = if (m < 3) y - 1 else y
    val dowIdx = (yy + yy / 4 - yy / 100 + yy / 400 + t[m - 1] + d) % 7
    val days = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    return "${days[dowIdx]} ${months[m - 1]} $d"
}

/**
 * The flashy collapsed-state banner for the drinks counter — gradient fill,
 * tertiary-colored border, group-total pill with a gentle pulse, and an
 * expand chevron. Tap to open the full counter.
 *
 * `groupTotal` = sum across all guests + columns + days. Zero is fine —
 * the banner still shows so the surface is discoverable.
 */
@Composable
private fun CollapsedDrinksBanner(
    groupTotal: Double,
    onClick: () -> Unit,
) {
    val infinite = rememberInfiniteTransition(label = "drinks-pulse")
    val pulse = infinite.animateFloat(
        initialValue = 1f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "drinks-pulse-scale",
    )

    val borderColor = MaterialTheme.colorScheme.tertiary
    val gradient = Brush.linearGradient(
        colors = listOf(
            MaterialTheme.colorScheme.tertiaryContainer,
            MaterialTheme.colorScheme.secondaryContainer,
        ),
    )

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 4.dp,
        border = androidx.compose.foundation.BorderStroke(1.5.dp, borderColor),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(gradient)
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .scale(pulse.value)
                        .background(
                            color = MaterialTheme.colorScheme.tertiary,
                            shape = RoundedCornerShape(12.dp),
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.LocalBar,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiary,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = com.weressobach.app.branding.SingleTripLock.POINTS_COUNTER_LABEL,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "Total drinks of the group: ${pointsCellDisplay(groupTotal)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                if (groupTotal > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = MedalGold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = pointsCellDisplay(groupTotal),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                            )
                        }
                    }
                }
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = "Expand",
                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
    }
}
