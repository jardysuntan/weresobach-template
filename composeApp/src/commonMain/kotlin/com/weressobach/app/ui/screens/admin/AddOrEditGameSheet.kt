package com.weressobach.app.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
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
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.IsoDateField
import com.weressobach.app.ui.components.IsoTimeField
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.GameTypes
import com.weressobach.app.model.PointLadder

/**
 * Shape returned from the AddOrEditGame sheet. The OlympicsBuilder turns this
 * into either an addContest or updateContest call.
 *
 * `customLadder` is null when the host wants this game to inherit the trip's
 * default. If it's non-null, it overrides the trip ladder for this game only.
 */
data class GameEditResult(
    val title: String,
    val description: String?,
    val gameType: String,
    val scheduledAt: String?,
    val topNAwarded: Int,
    val punishLast: Boolean,
    val isTeamGame: Boolean,
    val customLadder: PointLadder?,
)

/**
 * Guided sheet to create or edit a game. Keeps a tight surface area:
 *   1. Pick game type (chip grid)
 *   2. Name + optional description
 *   3. Optional schedule (date + time picked as plain text input — KMP-safe)
 *   4. Points config: inherit trip default OR set custom 1st/2nd/3rd
 *   5. Top N awarded slots
 *   6. Toggles: team game (with one-line explainer), penalize last place
 *
 * The whole sheet is one ModalBottomSheet so the host can scan everything
 * at once on a phone. Save is disabled until the title is non-empty.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun AddOrEditGameSheet(
    initial: Contest?,
    tripLadder: PointLadder,
    tripGuestCount: Int,
    onDismiss: () -> Unit,
    onSave: (GameEditResult) -> Unit,
    // Optional repo + config so the host can open Manage Teams inline
    // when editing an existing team game. Null for the "add new" flow
    // (teams need a persisted contestId to attach to).
    repository: ConfigRepository? = null,
    config: AppConfig? = null,
) {
    var showManageTeams by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // When adding a brand new game, default Top N to the trip size so
    // every crew member gets a placement slot — "everyone gets a point"
    // matches the smooth-gradient point ladder. Capped at 24 to match the
    // ladder's max table size; falls back to 3 if guest list is empty.
    val defaultTopN = tripGuestCount.coerceIn(3, 24)

    // Form state
    var title by remember { mutableStateOf(initial?.title ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    // Default to kahoot_trivia for new games — broadest-appeal game type
    // that doesn't presume a specific bachelor-party activity. Hosts can
    // tap any other chip to switch.
    var gameType by remember { mutableStateOf(initial?.gameType ?: "kahoot_trivia") }
    var scheduledAt by remember { mutableStateOf(initial?.scheduledAt ?: "") }
    var topN by remember { mutableStateOf((initial?.topNAwarded ?: defaultTopN).toString()) }
    var punishLast by remember { mutableStateOf(initial?.punishLast ?: false) }
    var isTeamGame by remember {
        mutableStateOf(
            initial?.isTeamGame
                ?: (GameTypes.BY_KEY[gameType]?.defaultTeam ?: false)
        )
    }
    var useCustomLadder by remember { mutableStateOf(initial?.pointLadder != null) }
    // Full ladder (1st through 24th + beyond + last-place) — edited via the
    // shared PointLadderEditorSheet so hosts can customize every placement,
    // not just the top three. Seeded from the existing custom ladder or the
    // trip's default ladder.
    var customLadder by remember {
        mutableStateOf(initial?.pointLadder ?: tripLadder)
    }
    var showLadderEditor by remember { mutableStateOf(false) }

    val effectiveLadder: PointLadder = if (useCustomLadder) customLadder else tripLadder

    val canSave = title.isNotBlank()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            // Header
            Text(
                text = if (initial == null) "Add a game" else "Edit game",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )

            // ── 1. Game type chips ────────────────────────────────────
            SheetSection(label = "Type") {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val gameCatalog = GameTypes.ALL
                    gameCatalog.forEach { opt ->
                        val selected = gameType == opt.key
                        FilterChip(
                            selected = selected,
                            onClick = {
                                gameType = opt.key
                                // Auto-suggest the team default when switching
                                // to a game type that's naturally team-based,
                                // but only if the user hasn't manually flipped
                                // it (we use the initial-load value as a proxy).
                                if (initial == null) {
                                    isTeamGame = opt.defaultTeam
                                }
                            },
                            label = { Text(opt.label) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                GameTypes.BY_KEY[gameType]?.hint?.let { hint ->
                    Text(
                        hint,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // ── 2. Name + description ─────────────────────────────────
            // Trailing clear-X on both fields — host can wipe a pre-seeded
            // "Custom game (edit later)" title or a stale description in
            // one tap, instead of long-pressing to select-all-then-delete.
            SheetSection(label = "Name") {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    singleLine = true,
                    placeholder = { Text("e.g. Saturday trivia night") },
                    trailingIcon = {
                        if (title.isNotEmpty()) {
                            IconButton(onClick = { title = "" }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Clear title",
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = { Text("Optional notes — rules, format, prize") },
                    minLines = 2,
                    maxLines = 4,
                    trailingIcon = {
                        if (description.isNotEmpty()) {
                            IconButton(onClick = { description = "" }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Clear description",
                                )
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // ── 3. Schedule ───────────────────────────────────────────
            SheetSection(label = "When", icon = Icons.Filled.Schedule) {
                ScheduleInput(
                    value = scheduledAt,
                    onChange = { scheduledAt = it },
                )
            }

            // ── 4. Points ─────────────────────────────────────────────
            SheetSection(label = "Points") {
                Text(
                    if (useCustomLadder)
                        "This game uses its own podium."
                    else
                        "Using the trip default (${tripLadder.pointsFor(1)} / " +
                            "${tripLadder.pointsFor(2)} / ${tripLadder.pointsFor(3)} pts).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Custom points for this game",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    AppSwitch(
                        checked = useCustomLadder,
                        onCheckedChange = { useCustomLadder = it },
                    )
                }
                AnimatedVisibility(visible = useCustomLadder) {
                    OutlinedButton(
                        onClick = { showLadderEditor = true },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("Edit point ladder (all 24 places)")
                    }
                }
                LadderPreviewRow(ladder = effectiveLadder)
            }

            // ── 5. Awarded places + last-place ───────────────────────
            SheetSection(label = "Awards") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = topN,
                        onValueChange = { topN = it.filter(Char::isDigit).take(2) },
                        label = { Text("Top N places") },
                        singleLine = true,
                        modifier = Modifier.width(140.dp),
                        trailingIcon = { ClearTrailingIcon(topN) { topN = "" } },
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "How many finishers get points. Defaults to $defaultTopN — everyone in the trip gets a placement.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            // ── 6. Team-game toggle + explainer ───────────────────────
            SheetSection(label = "Format") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Filled.Groups,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                "Team game",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            "Every player on the placing team earns the points.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    AppSwitch(
                        checked = isTeamGame,
                        onCheckedChange = { isTeamGame = it },
                    )
                }
                AnimatedVisibility(visible = isTeamGame) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val teamCount = if (initial != null && config != null) {
                            config.contestTeams.count { it.contestId == initial.id }
                        } else 0
                        if (initial != null && repository != null && config != null) {
                            // Saved contest — let the host configure teams
                            // directly without leaving the editor.
                            OutlinedButton(
                                onClick = { showManageTeams = true },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                            ) {
                                Icon(
                                    Icons.Filled.Groups,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (teamCount == 0) "Set up teams"
                                    else "Manage teams ($teamCount)",
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            InfoCallout(
                                "Every player on the placing team gets the points when you award the game."
                            )
                        } else {
                            // New contest — teams need a persisted contestId
                            // first, so prompt the host to save then re-open.
                            InfoCallout(
                                "Save the game first, then re-open it to set up teams."
                            )
                        }
                    }
                }
            }

            // ── Footer actions ────────────────────────────────────────
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Cancel") }
                Button(
                    enabled = canSave,
                    onClick = {
                        val cleanedTopN = topN.toIntOrNull()?.coerceIn(1, 24) ?: defaultTopN
                        onSave(
                            GameEditResult(
                                title = title.trim(),
                                description = description.trim().ifBlank { null },
                                gameType = gameType,
                                scheduledAt = scheduledAt.trim().ifBlank { null },
                                topNAwarded = cleanedTopN,
                                punishLast = punishLast,
                                isTeamGame = isTeamGame,
                                customLadder = if (useCustomLadder) effectiveLadder else null,
                            )
                        )
                    },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Text(if (initial == null) "Add game" else "Save")
                }
            }
        }
    }

    // Full point-ladder editor — opened when the host taps "Edit point
    // ladder" inside the Points section. Mutates the local `customLadder`
    // state; the result is only persisted when the host taps Save on the
    // outer sheet (and only if useCustomLadder is on).
    if (showLadderEditor) {
        PointLadderEditorSheet(
            initial = customLadder,
            title = "Custom point ladder",
            subtitle = "Set the points awarded to each placement for this game only. " +
                "Trip default isn't affected.",
            onDismiss = { showLadderEditor = false },
            onSave = { ladder ->
                customLadder = ladder
                showLadderEditor = false
            },
        )
    }

    // Team-setup dialog opened from the inline button above. Reuses the
    // same component the Games tab + Award flow share so behavior stays
    // consistent (color palette, unassigned-guest pool, delete-to-free).
    if (showManageTeams && initial != null && repository != null && config != null) {
        com.weressobach.app.ui.screens.games.ManageTeamsDialog(
            repository = repository,
            config = config,
            contest = initial,
            onDismiss = { showManageTeams = false },
        )
    }
}

// ── Sheet building blocks ────────────────────────────────────────────────────

@Composable
private fun SheetSection(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(6.dp))
            }
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

@Composable
private fun InfoCallout(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                Icons.Outlined.Info,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(16.dp).padding(top = 2.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
    }
}

/**
 * Schedule input. Uses the project's IsoDateField + IsoTimeField — tap-to-pick
 * dialogs with dropdowns, no manual text entry. Storage stays
 * `YYYY-MM-DDTHH:MM` so [formatScheduleShort] can still parse it back out.
 */
@Composable
private fun ScheduleInput(value: String, onChange: (String) -> Unit) {
    val (initialDate, initialTime) = remember(value) {
        val re = Regex("""(\d{4}-\d{2}-\d{2})(?:T(\d{2}:\d{2}))?""")
        val m = re.find(value)
        if (m != null) (m.groupValues[1] to m.groupValues[2])
        else ("" to "")
    }
    var date by remember(value) { mutableStateOf(initialDate) }
    var time by remember(value) { mutableStateOf(initialTime) }

    fun emit() {
        val out = when {
            date.isEmpty() -> ""
            time.isEmpty() -> date
            else -> "${date}T${time}"
        }
        onChange(out)
    }

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IsoDateField(
            label = "Date",
            value = date,
            onChange = { date = it; emit() },
            modifier = Modifier.weight(1.4f),
        )
        IsoTimeField(
            label = "Time",
            value = time,
            onChange = { time = it; emit() },
            modifier = Modifier.weight(1f),
        )
    }
    if (date.isNotBlank() || time.isNotBlank()) {
        TextButton(
            onClick = { date = ""; time = ""; emit() },
        ) { Text("Clear schedule", style = MaterialTheme.typography.labelMedium) }
    }
}

@Composable
private fun LadderPreviewRow(ladder: PointLadder) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "1st = ${ladder.pointsFor(1)}  ·  " +
                    "2nd = ${ladder.pointsFor(2)}  ·  " +
                    "3rd = ${ladder.pointsFor(3)} pts",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
