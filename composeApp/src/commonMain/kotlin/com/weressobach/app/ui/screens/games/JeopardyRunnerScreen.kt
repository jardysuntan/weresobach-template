package com.weressobach.app.ui.screens.games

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
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.contests.ContestResultsRepository
import com.weressobach.app.feature.jeopardy.JeopardyLocalStore
import com.weressobach.app.feature.jeopardy.buildJeopardySkeleton
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.JeopardyCategory
import com.weressobach.app.model.JeopardyCell
import com.weressobach.app.model.JeopardyPlayer
import com.weressobach.app.model.JeopardyState
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JeopardyRunnerScreen(
    repository: ConfigRepository,
    config: AppConfig,
    contest: Contest,
    onBack: () -> Unit,
) {
    val store = remember { JeopardyLocalStore(AppDependencies.preferences) }
    val resultsRepo = remember(repository) { ContestResultsRepository(repository) }
    val scope = rememberCoroutineScope()

    var state by remember(contest.id) { mutableStateOf(store.load(contest.id)) }
    var error by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var pickedCellId by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }
    var confirmFinalize by remember { mutableStateOf(false) }

    fun nameOf(guestId: String): String =
        config.guests.firstOrNull { it.id == guestId }?.name ?: "—"

    fun update(next: JeopardyState) {
        state = next
        store.save(next)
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
                    text = "Yangzi Jeopardy",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state != null) {
                IconButton(onClick = { editorOpen = true }) {
                    Icon(Icons.Outlined.Edit, contentDescription = "Edit questions")
                }
                IconButton(onClick = { confirmReset = true }) {
                    Icon(Icons.Outlined.RestartAlt, contentDescription = "Reset")
                }
            }
        }

        error?.let { msg ->
            AppCard {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(msg, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = { error = null }) { Text("Dismiss") }
                }
            }
        }

        val current = state
        if (current == null) {
            JeopardySetupPanel(
                config = config,
                onStart = { selected ->
                    if (selected.size < 2) {
                        error = "Pick at least 2 players."
                    } else {
                        update(buildJeopardySkeleton(contest.id, selected))
                        editorOpen = true
                    }
                },
            )
        } else {
            ScoresRow(state = current, nameOf = ::nameOf)
            JeopardyBoard(
                state = current,
                onCellTap = { cellId -> pickedCellId = cellId },
            )
            val unused = current.cells.count { !it.used }
            if (!current.finalized) {
                Button(
                    onClick = { confirmFinalize = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Filled.EmojiEvents, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (unused == 0) "Finalize & award (board complete)"
                        else "Finalize early (${unused} cells left)"
                    )
                }
            } else {
                Text("✓ Finalized — placements awarded.",
                    color = MaterialTheme.colorScheme.tertiary,
                    fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (editorOpen && state != null) {
        JeopardyEditorDialog(
            initial = state!!,
            onDismiss = { editorOpen = false },
            onSave = { updated ->
                update(updated)
                editorOpen = false
            },
        )
    }

    pickedCellId?.let { cid ->
        val s = state ?: return@let
        val cell = s.cells.firstOrNull { it.id == cid } ?: return@let
        val cat = s.categories.firstOrNull { it.id == cell.categoryId }
        JeopardyAnswerDialog(
            cell = cell,
            categoryName = cat?.name ?: "—",
            players = s.players,
            nameOf = ::nameOf,
            onDismiss = { pickedCellId = null },
            onResolve = { winnerGuestId, deltaSign ->
                val delta = deltaSign * cell.value
                val updatedPlayers = s.players.map { p ->
                    if (winnerGuestId != null && p.guestId == winnerGuestId)
                        p.copy(score = p.score + delta)
                    else p
                }
                val updatedCells = s.cells.map {
                    if (it.id == cell.id) it.copy(used = true) else it
                }
                update(s.copy(players = updatedPlayers, cells = updatedCells))
                pickedCellId = null
            },
        )
    }

    if (confirmReset && state != null) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset Jeopardy?") },
            text = { Text("Wipes the question bank and scores. Final placements (if awarded) stay until you re-finalize.") },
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
        val sorted = s?.players?.sortedByDescending { it.score }.orEmpty()
        AlertDialog(
            onDismissRequest = { confirmFinalize = false },
            title = { Text("Finalize Jeopardy?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Awards top ${contest.topNAwarded} via the trip's point ladder.")
                    Spacer(Modifier.height(4.dp))
                    sorted.take(contest.topNAwarded).forEachIndexed { idx, p ->
                        val medal = when (idx) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${idx + 1}." }
                        Text("$medal ${nameOf(p.guestId)} — ${p.score} pts")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !saving && sorted.isNotEmpty(),
                    onClick = {
                        confirmFinalize = false
                        val tripId = repository.getCurrentTripId() ?: return@TextButton
                        val placements = sorted.take(contest.topNAwarded)
                            .mapIndexed { i, p -> (i + 1) to p.guestId }
                        val ladder = contest.pointLadder ?: config.pointLadder
                        scope.launch {
                            saving = true
                            val r = resultsRepo.awardSolo(tripId, contest, placements, ladder)
                            saving = false
                            r.onSuccess {
                                update((state ?: return@onSuccess).copy(finalized = true))
                            }.onFailure {
                                error = "Award failed: ${it.message ?: "unknown"}"
                            }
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
private fun JeopardySetupPanel(
    config: AppConfig,
    onStart: (List<String>) -> Unit,
) {
    val selected = remember { mutableStateOf(setOf<String>()) }
    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pick players", fontWeight = FontWeight.SemiBold)
            Text(
                "5 categories × 5 cells (100/200/300/400/500). You'll fill in questions next.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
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
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val ordered = config.guests.map { it.id }.filter { it in selected.value }
                    onStart(ordered)
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Build question bank (${selected.value.size} players)") }
        }
    }
}

@Composable
private fun ScoresRow(state: JeopardyState, nameOf: (String) -> String) {
    AppCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Scores", fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.titleSmall)
            state.players.sortedByDescending { it.score }.forEach { p ->
                Row {
                    Text(nameOf(p.guestId), modifier = Modifier.weight(1f))
                    Text(
                        "${p.score}",
                        fontWeight = FontWeight.SemiBold,
                        color = if (p.score >= 0) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

@Composable
private fun JeopardyBoard(
    state: JeopardyState,
    onCellTap: (cellId: String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        // Header row of category names
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            state.categories.forEach { c ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = c.name.ifBlank { "—" },
                        color = MaterialTheme.colorScheme.onPrimary,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                }
            }
        }
        // Value rows: each row = one value tier across all categories
        val values = state.cells.map { it.value }.distinct().sorted()
        values.forEach { v ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                state.categories.forEach { c ->
                    val cell = state.cells.firstOrNull { it.categoryId == c.id && it.value == v }
                    val used = cell?.used == true
                    val container = when {
                        cell == null -> MaterialTheme.colorScheme.surfaceVariant
                        used -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.secondaryContainer
                    }
                    val labelColor = when {
                        used -> MaterialTheme.colorScheme.onSurfaceVariant
                        else -> MaterialTheme.colorScheme.onSecondaryContainer
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(72.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(container)
                            .let {
                                if (cell != null && !used)
                                    it.clickable { onCellTap(cell.id) }
                                else it
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = if (used) "✓" else (cell?.value?.toString() ?: "—"),
                            color = labelColor,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JeopardyAnswerDialog(
    cell: JeopardyCell,
    categoryName: String,
    players: List<JeopardyPlayer>,
    nameOf: (String) -> String,
    onDismiss: () -> Unit,
    onResolve: (winnerGuestId: String?, deltaSign: Int) -> Unit,
) {
    var revealed by remember(cell.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("$categoryName — ${cell.value}")
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    cell.question.ifBlank { "(no question entered)" },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                if (revealed) {
                    Text(
                        "Answer: ${cell.answer.ifBlank { "(blank)" }}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
                Spacer(Modifier.height(4.dp))
                if (!revealed) {
                    OutlinedButton(
                        onClick = { revealed = true },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Reveal answer") }
                } else {
                    Text("Who got it?", fontWeight = FontWeight.SemiBold)
                    players.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(nameOf(p.guestId), modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyLarge)
                            OutlinedButton(onClick = { onResolve(p.guestId, 1) }) {
                                Text("+${cell.value}", style = MaterialTheme.typography.labelMedium)
                            }
                            OutlinedButton(onClick = { onResolve(p.guestId, -1) }) {
                                Text("−${cell.value}", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    OutlinedButton(
                        onClick = { onResolve(null, 0) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("No one — burn the cell") }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun JeopardyEditorDialog(
    initial: JeopardyState,
    onDismiss: () -> Unit,
    onSave: (JeopardyState) -> Unit,
) {
    var working by remember(initial) { mutableStateOf(initial) }

    fun updateCategory(catId: String, newName: String) {
        working = working.copy(categories = working.categories.map { c ->
            if (c.id == catId) c.copy(name = newName) else c
        })
    }
    fun updateCell(cellId: String, newQ: String? = null, newA: String? = null) {
        working = working.copy(cells = working.cells.map { c ->
            if (c.id == cellId) c.copy(
                question = newQ ?: c.question,
                answer = newA ?: c.answer,
            ) else c
        })
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit question bank") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                working.categories.forEach { cat ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = cat.name,
                            onValueChange = { updateCategory(cat.id, it) },
                            label = { Text("Category") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = {
                                ClearTrailingIcon(cat.name) { updateCategory(cat.id, "") }
                            },
                        )
                        working.cells
                            .filter { it.categoryId == cat.id }
                            .sortedBy { it.value }
                            .forEach { cell ->
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant,
                                            RoundedCornerShape(8.dp))
                                        .padding(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        "${cell.value}",
                                        fontWeight = FontWeight.SemiBold,
                                        style = MaterialTheme.typography.labelLarge,
                                    )
                                    OutlinedTextField(
                                        value = cell.question,
                                        onValueChange = { updateCell(cell.id, newQ = it) },
                                        label = { Text("Question") },
                                        modifier = Modifier.fillMaxWidth(),
                                        trailingIcon = {
                                            ClearTrailingIcon(cell.question) {
                                                updateCell(cell.id, newQ = "")
                                            }
                                        },
                                    )
                                    OutlinedTextField(
                                        value = cell.answer,
                                        onValueChange = { updateCell(cell.id, newA = it) },
                                        label = { Text("Answer") },
                                        modifier = Modifier.fillMaxWidth(),
                                        trailingIcon = {
                                            ClearTrailingIcon(cell.answer) {
                                                updateCell(cell.id, newA = "")
                                            }
                                        },
                                    )
                                }
                            }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(working) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}
