package com.weressobach.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.weressobach.app.feature.trip_admin.TripAdminRepository
import com.weressobach.app.model.PointsColumn
import kotlinx.coroutines.launch

/**
 * Bottom sheet for the trip's points-counter column configuration.
 * Lets the host:
 *   - Add a new column (Add row at the bottom)
 *   - Rename an existing column (tap a chip; opens an inline editor)
 *   - Toggle per-column increment between +1 and +0.5
 *   - Reorder columns (up/down arrows)
 *   - Delete a column (×)
 *
 * Saves the whole list via TripAdminRepository.patchPointsColumns and
 * closes on success. Discards by tapping outside or the Cancel button.
 *
 * When `initial` is empty, the editor seeds from PointsColumn.DEFAULTS so
 * the host sees the wholesome 4 (Water / Workout / Kudos / Miles) as a
 * starting point rather than an empty list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointsColumnsEditorSheet(
    tripId: String,
    initial: List<PointsColumn>,
    tripAdminRepo: TripAdminRepository,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    initialLocked: Boolean = false,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var columns by remember { mutableStateOf(initial.ifEmpty { PointsColumn.DEFAULTS }) }
    var locked by remember { mutableStateOf(initialLocked) }
    var newLabel by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Points Counter columns",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Text(
                "Track whatever moments your group cares about — water glasses, " +
                    "kudos, workouts, miles, anything. Each column has a label and " +
                    "an increment per tap (+1 or +0.5).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            columns.forEachIndexed { idx, col ->
                ColumnEditRow(
                    column = col,
                    isFirst = idx == 0,
                    isLast = idx == columns.lastIndex,
                    onLabelChange = { newL ->
                        columns = columns.toMutableList().also {
                            it[idx] = col.copy(label = newL)
                        }
                    },
                    onIncrementChange = { inc ->
                        columns = columns.toMutableList().also {
                            it[idx] = col.copy(increment = inc)
                        }
                    },
                    onMoveUp = {
                        if (idx > 0) {
                            columns = columns.toMutableList().also {
                                val tmp = it[idx - 1]; it[idx - 1] = it[idx]; it[idx] = tmp
                            }
                        }
                    },
                    onMoveDown = {
                        if (idx < columns.lastIndex) {
                            columns = columns.toMutableList().also {
                                val tmp = it[idx + 1]; it[idx + 1] = it[idx]; it[idx] = tmp
                            }
                        }
                    },
                    onDelete = {
                        columns = columns.filterIndexed { i, _ -> i != idx }
                    },
                )
            }

            Text(
                "Add a column",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newLabel,
                    onValueChange = { newLabel = it },
                    placeholder = { Text("e.g. Compliments") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = {
                        addColumn(newLabel) {
                            columns = columns + it; newLabel = ""
                        }
                    }),
                    trailingIcon = { ClearTrailingIcon(newLabel) { newLabel = "" } },
                )
                Button(
                    onClick = {
                        addColumn(newLabel) {
                            columns = columns + it; newLabel = ""
                        }
                    },
                    enabled = newLabel.isNotBlank(),
                    shape = MaterialTheme.shapes.small,
                ) { Text("Add") }
            }

            // ── Lock toggle ─────────────────────────────────────
            // Defensive guardrail for big trips — when ON, only
            // organizers can tap +/-. Attendees see disabled cells.
            // The atomic-increment RPC stays the source of truth; this
            // is a UX gate to prevent accidental taps.
            Surface(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Only organizers can edit",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            if (locked)
                                "Attendees see the counts but can't tap +/-."
                            else
                                "Anyone on the trip can tap +/-. Flip on if you want centralized control.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = locked,
                        enabled = !busy,
                        onCheckedChange = { locked = it },
                    )
                }
            }

            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.outlinedButtonColors(),
                    enabled = !busy,
                ) { Text("Cancel") }
                Button(
                    onClick = {
                        busy = true
                        error = null
                        scope.launch {
                            val colRes = tripAdminRepo.patchPointsColumns(tripId, columns)
                            val lockRes = if (locked != initialLocked) {
                                tripAdminRepo.patchTrip(
                                    tripId = tripId,
                                    drinksCounterLocked = locked,
                                )
                            } else Result.success(Unit)
                            busy = false
                            val firstErr = colRes.exceptionOrNull() ?: lockRes.exceptionOrNull()
                            if (firstErr == null) onSaved()
                            else error = firstErr.message ?: "Save failed"
                        }
                    },
                    enabled = !busy && columns.isNotEmpty(),
                    modifier = Modifier.weight(2f),
                ) {
                    if (busy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save")
                }
            }
        }
    }
}

private fun addColumn(label: String, emit: (PointsColumn) -> Unit) {
    val trimmed = label.trim()
    if (trimmed.isBlank()) return
    val key = trimmed.lowercase()
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
        .ifBlank { "col-${kotlin.random.Random.nextInt(1000, 9999)}" }
    emit(PointsColumn(key = key, label = trimmed, increment = 1.0))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColumnEditRow(
    column: PointsColumn,
    isFirst: Boolean,
    isLast: Boolean,
    onLabelChange: (String) -> Unit,
    onIncrementChange: (Double) -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onDelete: () -> Unit,
) {
    AppCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = column.label,
                    onValueChange = onLabelChange,
                    label = { Text("Label") },
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.weight(1f),
                    trailingIcon = { ClearTrailingIcon(column.label) { onLabelChange("") } },
                )
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Close,
                        contentDescription = "Remove column",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    "Increment per tap:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    val options = listOf(1.0 to "+1", 0.5 to "+0.5")
                    options.forEachIndexed { i, (value, lbl) ->
                        SegmentedButton(
                            selected = column.increment == value,
                            onClick = { onIncrementChange(value) },
                            shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                        ) { Text(lbl) }
                    }
                }
                IconButton(onClick = onMoveUp, enabled = !isFirst) {
                    Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                }
                IconButton(onClick = onMoveDown, enabled = !isLast) {
                    Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                }
            }
        }
    }
}
