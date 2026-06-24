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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import com.weressobach.app.ui.safeDrawingNoIme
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
import com.weressobach.app.feature.decisions_admin.DecisionsAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Decision
import com.weressobach.app.model.DecisionStatus
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun DecisionsEditorScreen(
    repository: ConfigRepository,
    config: AppConfig,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val repo = remember(repository) { DecisionsAdminRepository(repository) }
    val tripId = remember(config) { repository.getCurrentTripId() }

    var showAdd by remember { mutableStateOf(false) }
    var editing: Decision? by remember { mutableStateOf(null) }
    var deleting: Decision? by remember { mutableStateOf(null) }
    var error: String? by remember { mutableStateOf(null) }
    var busy by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawingNoIme,
        floatingActionButton = {
            if (tripId != null) {
                ExtendedFloatingActionButton(
                    onClick = { showAdd = true },
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text("Add") },
                )
            }
        }
    ) { inner ->
        Column(
            modifier = Modifier.fillMaxSize().padding(inner)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(8.dp))
                Column {
                    Text("Decisions", style = MaterialTheme.typography.displaySmall)
                    Text(
                        "${config.decisions.size} decision${if (config.decisions.size == 1) "" else "s"}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            error?.let {
                AppCard {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                        TextButton(onClick = { error = null }) { Text("Dismiss") }
                    }
                }
            }

            if (config.decisions.isEmpty()) {
                AppCard {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No decisions yet", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(6.dp))
                        Text("Tap Add to start a vote.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                config.decisions.forEach { d ->
                    DecisionRow(
                        decision = d,
                        ownerName = config.guests.firstOrNull { it.id == d.ownerId }?.name,
                        enabled = !busy,
                        onEdit = { editing = d },
                        onDelete = { deleting = d },
                    )
                }
            }
            Spacer(Modifier.height(72.dp))
        }
    }

    if (showAdd && tripId != null) {
        DecisionDialog(
            title = "Add decision",
            initial = null,
            guests = config.guests.map { it.id to it.name },
            busy = busy,
            onDismiss = { if (!busy) showAdd = false },
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.addDecision(tripId, f.question, f.options, f.ownerId, f.deadline, f.notes)
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Add failed" }
                    if (r.isSuccess) showAdd = false
                }
            },
        )
    }
    editing?.let { target ->
        DecisionDialog(
            title = "Edit decision",
            initial = target,
            guests = config.guests.map { it.id to it.name },
            busy = busy,
            onDismiss = { if (!busy) editing = null },
            onSave = { f ->
                busy = true; error = null
                scope.launch {
                    val r = repo.updateDecision(
                        target.copy(
                            question = f.question, options = f.options,
                            ownerId = f.ownerId, deadline = f.deadline,
                            notes = f.notes, status = f.status,
                            finalSelection = f.finalSelection,
                        )
                    )
                    busy = false
                    r.onFailure { e -> error = e.message ?: "Update failed" }
                    if (r.isSuccess) editing = null
                }
            },
        )
    }
    deleting?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!busy) deleting = null },
            title = { Text("Remove decision?") },
            text = { Text("\"${target.question}\" — this can't be undone.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true; error = null
                    scope.launch {
                        val r = repo.deleteDecision(target.id)
                        busy = false
                        r.onFailure { e -> error = e.message ?: "Delete failed" }
                        deleting = null
                    }
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { deleting = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun DecisionRow(decision: Decision, ownerName: String?, enabled: Boolean, onEdit: () -> Unit, onDelete: () -> Unit) {
    AppCard(onClick = if (enabled) onEdit else null) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(decision.question, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "${decision.status.name.lowercase()} · ${decision.options.size} option${if (decision.options.size == 1) "" else "s"}" +
                        (if (ownerName != null) " · ${ownerName}" else ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (decision.finalSelection != null) {
                    Text(
                        text = "Final: ${decision.finalSelection}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
            IconButton(onClick = onDelete, enabled = enabled) {
                Icon(Icons.Filled.Delete, contentDescription = "Remove", tint = MaterialTheme.colorScheme.error)
            }
        }
    }
}

private data class DecisionFields(
    val question: String,
    val options: List<String>,
    val ownerId: String?,
    val deadline: String?,
    val notes: String?,
    val status: DecisionStatus,
    val finalSelection: String?,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DecisionDialog(
    title: String,
    initial: Decision?,
    guests: List<Pair<String, String>>,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (DecisionFields) -> Unit,
) {
    var question by remember { mutableStateOf(initial?.question ?: "") }
    var optionsText by remember { mutableStateOf(initial?.options?.joinToString("\n") ?: "") }
    var ownerId by remember { mutableStateOf(initial?.ownerId) }
    var deadline by remember { mutableStateOf(initial?.deadline ?: "") }
    var notes by remember { mutableStateOf(initial?.notes ?: "") }
    var status by remember { mutableStateOf(initial?.status ?: DecisionStatus.OPEN) }
    var finalSelection by remember { mutableStateOf(initial?.finalSelection ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = question,
                    onValueChange = { question = it },
                    label = { Text("Question") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(question) { question = "" } },
                )
                OutlinedTextField(
                    value = optionsText,
                    onValueChange = { optionsText = it },
                    label = { Text("Options (one per line)") },
                    minLines = 3, maxLines = 6,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(optionsText) { optionsText = "" } },
                )
                Text("Status", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DecisionStatus.entries.forEach { s ->
                        FilterChip(
                            selected = status == s,
                            onClick = { status = s },
                            label = { Text(s.name.lowercase()) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                Text("Owner", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = ownerId == null,
                        onClick = { ownerId = null },
                        label = { Text("None") },
                        colors = FilterChipDefaults.filterChipColors(),
                    )
                    guests.forEach { (id, name) ->
                        FilterChip(
                            selected = ownerId == id,
                            onClick = { ownerId = if (ownerId == id) null else id },
                            label = { Text(name) },
                            colors = FilterChipDefaults.filterChipColors(),
                        )
                    }
                }
                OutlinedTextField(
                    value = deadline,
                    onValueChange = { deadline = it },
                    label = { Text("Deadline (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(deadline) { deadline = "" } },
                )
                OutlinedTextField(
                    value = finalSelection,
                    onValueChange = { finalSelection = it },
                    label = { Text("Final selection (when locked)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(finalSelection) { finalSelection = "" } },
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    minLines = 2, maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(notes) { notes = "" } },
                )
            }
        },
        confirmButton = {
            Button(enabled = !busy && question.isNotBlank(), onClick = {
                val opts = optionsText.split("\n").map { it.trim() }.filter { it.isNotEmpty() }
                onSave(DecisionFields(
                    question = question.trim(), options = opts,
                    ownerId = ownerId,
                    deadline = deadline.trim().takeIf { it.isNotEmpty() },
                    notes = notes.trim().takeIf { it.isNotEmpty() },
                    status = status,
                    finalSelection = finalSelection.trim().takeIf { it.isNotEmpty() },
                ))
            }) {
                if (busy) CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.height(16.dp).width(16.dp))
                else Text(if (initial == null) "Add" else "Save")
            }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Cancel") } }
    )
}
