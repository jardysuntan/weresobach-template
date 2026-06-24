package com.weressobach.app.ui.screens.admin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.model.PointLadder
import com.weressobach.app.ui.components.ClearTrailingIcon

/**
 * Edits the trip-default point ladder. The full ladder is 24 places; the
 * sheet starts collapsed to just the top 5 + last-place fields (the most
 * common edits) and exposes "Show all 24 places" to drill in.
 *
 * Save emits a PointLadder ready to PATCH onto the trip row.
 *
 * Design: the top of the sheet shows the live podium preview so the host
 * can see their changes before saving.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointLadderEditorSheet(
    initial: PointLadder,
    title: String,
    subtitle: String,
    onDismiss: () -> Unit,
    onSave: (PointLadder) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    // Working copy of the place values as Strings (Compose-friendly).
    val places = remember(initial) {
        mutableStateListOf<String>().apply {
            // Always 24 slots in the editor — the model already coerces shorter
            // lists; this gives the host stable input rows.
            for (i in 0 until 24) {
                val v = if (i < initial.places.size) initial.places[i]
                        else initial.beyond
                add(v.toString())
            }
        }
    }
    var lastVal by remember(initial) { mutableStateOf(initial.last.toString()) }
    var beyondVal by remember(initial) { mutableStateOf(initial.beyond.toString()) }
    var showAll by remember { mutableStateOf(false) }

    fun toLadder(): PointLadder {
        val parsed = places.map { it.toIntOrNull() ?: 0 }
        // Trim trailing slots that match `beyond` so the model stays compact.
        val beyond = beyondVal.toIntOrNull() ?: initial.beyond
        var lastNonBeyond = parsed.size - 1
        while (lastNonBeyond > 0 && parsed[lastNonBeyond] == beyond) {
            lastNonBeyond -= 1
        }
        val trimmed = parsed.take(lastNonBeyond + 1)
        return PointLadder(
            places = trimmed,
            beyond = beyond,
            last = lastVal.toIntOrNull() ?: initial.last,
        )
    }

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
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Top 5 places — always visible
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "PODIUM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                PlaceField(
                    place = 1, color = Color(0xFFFFD54F),
                    value = places[0], onChange = { places[0] = it.filter(Char::isDigit).take(3) },
                )
                PlaceField(
                    place = 2, color = Color(0xFFB0BEC5),
                    value = places[1], onChange = { places[1] = it.filter(Char::isDigit).take(3) },
                )
                PlaceField(
                    place = 3, color = Color(0xFFCD7F32),
                    value = places[2], onChange = { places[2] = it.filter(Char::isDigit).take(3) },
                )
            }

            // Expandable: all 24
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(
                        if (showAll) "Hide places 4-24" else "Show all 24 places",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                AnimatedVisibility(visible = showAll) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (i in 3 until 24) {
                            PlaceField(
                                place = i + 1,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                value = places[i],
                                onChange = { places[i] = it.filter(Char::isDigit).take(3) },
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = beyondVal,
                                onValueChange = { beyondVal = it.filter(Char::isDigit).take(3) },
                                label = { Text("Beyond 24th") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                trailingIcon = { ClearTrailingIcon(beyondVal) { beyondVal = "" } },
                            )
                        }
                    }
                }
            }

            // Reset to default
            OutlinedButton(
                onClick = {
                    val def = PointLadder.DEFAULT
                    for (i in 0 until 24) {
                        places[i] = if (i < def.places.size) def.places[i].toString()
                                    else def.beyond.toString()
                    }
                    beyondVal = def.beyond.toString()
                    lastVal = def.last.toString()
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(
                    Icons.Filled.RestartAlt,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text("Reset to recommended (15 / 12 / 10 …)")
            }

            // Footer
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Cancel") }
                Button(
                    onClick = { onSave(toLadder()) },
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) { Text("Save") }
            }
        }
    }
}

@Composable
private fun PlaceField(
    place: Int,
    color: Color,
    value: String,
    onChange: (String) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .background(color, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$place",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (place <= 3) Color(0xFF1A1A1A)
                        else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(if (place == 1) "Points" else "") },
            singleLine = true,
            modifier = Modifier.width(120.dp),
            trailingIcon = { ClearTrailingIcon(value) { onChange("") } },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "pts",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
