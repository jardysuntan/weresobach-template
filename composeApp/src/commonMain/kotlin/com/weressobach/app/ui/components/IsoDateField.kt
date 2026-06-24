package com.weressobach.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val MONTHS = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)
private val MONTHS_SHORT = listOf(
    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
)

private fun isLeap(y: Int) = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
private fun daysInMonth(m: Int, y: Int): Int = when (m) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeap(y)) 29 else 28
    else -> 31
}

private fun toIso(y: Int, m: Int, d: Int): String =
    "$y-${m.toString().padStart(2, '0')}-${d.toString().padStart(2, '0')}"

private data class YMD(val year: Int, val month: Int, val day: Int)

private fun parseIso(value: String): YMD? {
    val parts = value.split("-")
    if (parts.size < 3) return null
    val y = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    val d = parts[2].toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    return YMD(y, m, d)
}

private fun formatNicely(value: String): String {
    val parsed = parseIso(value) ?: return value
    return "${MONTHS_SHORT[parsed.month - 1]} ${parsed.day}, ${parsed.year}"
}

/**
 * Reusable ISO date input. [value] is "" or "YYYY-MM-DD"; [onChange] receives
 * the new ISO string. Tapping the button opens a month/day/year picker dialog.
 *
 * Use this instead of a freeform OutlinedTextField with a YYYY-MM-DD
 * placeholder — easier to fill on phone, no parse errors, no typos.
 */
@Composable
fun IsoDateField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    yearRange: IntRange = 2026..2030,
) {
    var showPicker by remember { mutableStateOf(false) }
    val parsed = parseIso(value)

    // OutlinedTextField (read-only) for layout — wraps cleanly to a single
    // line with proper label positioning. Beats OutlinedButton, which
    // line-wrapped "May 27, 2026" into 3 lines in narrow side-by-side cols.
    //
    // The catch: `readOnly = true` makes the TextField swallow tap gestures
    // (its internal focus handler eats the event) so a plain
    // `Modifier.clickable { … }` on the outside never fires. Workaround:
    // wrap in a Box and overlay a transparent matchParentSize() click
    // catcher *over* the field. That layer is on top of the TextField in
    // z-order so it grabs the tap before the TextField's gesture detector.
    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = if (value.isBlank()) "" else formatNicely(value),
            onValueChange = {},
            label = { Text(label) },
            placeholder = { Text("Pick") },
            readOnly = true,
            singleLine = true,
            leadingIcon = {
                Icon(
                    Icons.Outlined.CalendarMonth,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
            },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { showPicker = true },
        )
    }

    if (showPicker) {
        IsoDatePickerDialog(
            initialMonth = parsed?.month ?: 5,
            initialDay = parsed?.day ?: 27,
            initialYear = parsed?.year ?: yearRange.first,
            yearRange = yearRange,
            allowClear = value.isNotBlank(),
            onDismiss = { showPicker = false },
            onConfirm = { m, d, y ->
                onChange(toIso(y, m, d))
                showPicker = false
            },
            onClear = {
                onChange("")
                showPicker = false
            },
        )
    }
}

@Composable
private fun IsoDatePickerDialog(
    initialMonth: Int,
    initialDay: Int,
    initialYear: Int,
    yearRange: IntRange,
    allowClear: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (month: Int, day: Int, year: Int) -> Unit,
    onClear: () -> Unit,
) {
    var m by remember { mutableStateOf(initialMonth) }
    var d by remember { mutableStateOf(initialDay) }
    var y by remember { mutableStateOf(initialYear.coerceIn(yearRange)) }

    val maxDay = daysInMonth(m, y)
    if (d > maxDay) d = maxDay

    val years = yearRange.toList()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select date") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "${MONTHS_SHORT[m - 1]} $d, $y",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                // Stack vertically so each dropdown gets full dialog width —
                // the previous Row of three was too narrow on phone-width
                // dialogs (Day/Year were truncating their values).
                DropdownPicker(
                    label = "Month",
                    options = MONTHS,
                    selectedIndex = m - 1,
                    onSelect = { m = it + 1 },
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownPicker(
                        label = "Day",
                        options = (1..maxDay).map { it.toString() },
                        selectedIndex = d - 1,
                        onSelect = { d = it + 1 },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "Year",
                        options = years.map { it.toString() },
                        selectedIndex = years.indexOf(y).coerceAtLeast(0),
                        onSelect = { y = years[it] },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(m, d, y) }) { Text("Done") }
        },
        dismissButton = {
            Row {
                if (allowClear) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

// ── Time field ──────────────────────────────────────────────────────────────
// Storage format: 24-hour "HH:MM" or "" for unset. UI displays 12-hour AM/PM
// for readability ("8:30 PM" beats "20:30" for the host's at-a-glance scan).

private fun parseHHMM(value: String): Pair<Int, Int>? {
    val parts = value.split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    if (h !in 0..23 || m !in 0..59) return null
    return h to m
}

private fun toHHMM(h: Int, m: Int): String =
    "${h.toString().padStart(2, '0')}:${m.toString().padStart(2, '0')}"

private fun format12Hour(value: String): String {
    val (h24, m) = parseHHMM(value) ?: return value
    val period = if (h24 < 12) "AM" else "PM"
    val h12 = when {
        h24 == 0 -> 12
        h24 > 12 -> h24 - 12
        else -> h24
    }
    return "$h12:${m.toString().padStart(2, '0')} $period"
}

/**
 * Reusable HH:MM time input. [value] is "" or "HH:MM" (24-hour); [onChange]
 * receives the new 24-hour string. Tapping the button opens an
 * hour/minute/AM-PM picker dialog.
 */
@Composable
fun IsoTimeField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    val parsed = parseHHMM(value)

    OutlinedTextField(
        value = if (value.isBlank()) "" else format12Hour(value),
        onValueChange = {},
        label = { Text(label) },
        placeholder = { Text("Pick") },
        readOnly = true,
        singleLine = true,
        leadingIcon = {
            Icon(
                Icons.Outlined.Schedule,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
        shape = MaterialTheme.shapes.small,
        modifier = modifier
            .fillMaxWidth()
            .clickable { showPicker = true },
    )

    if (showPicker) {
        IsoTimePickerDialog(
            initial24h = parsed?.first ?: 20,
            initialMinute = parsed?.second ?: 0,
            allowClear = value.isNotBlank(),
            onDismiss = { showPicker = false },
            onConfirm = { h24, m ->
                onChange(toHHMM(h24, m))
                showPicker = false
            },
            onClear = {
                onChange("")
                showPicker = false
            },
        )
    }
}

@Composable
private fun IsoTimePickerDialog(
    initial24h: Int,
    initialMinute: Int,
    allowClear: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (hour24: Int, minute: Int) -> Unit,
    onClear: () -> Unit,
) {
    // Convert incoming 24-hour to 12-hour state for the dropdowns.
    var h12 by remember {
        mutableStateOf(when {
            initial24h == 0 -> 12
            initial24h > 12 -> initial24h - 12
            else -> initial24h
        })
    }
    var period by remember { mutableStateOf(if (initial24h < 12) "AM" else "PM") }
    val minutes = listOf(0, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55)
    var m by remember {
        mutableStateOf(
            minutes.minByOrNull { kotlin.math.abs(it - initialMinute) } ?: 0
        )
    }

    val hours12 = (1..12).toList()
    val periods = listOf("AM", "PM")

    fun toH24(): Int = when {
        period == "AM" && h12 == 12 -> 0
        period == "AM"               -> h12
        period == "PM" && h12 == 12 -> 12
        else                         -> h12 + 12
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select time") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "$h12:${m.toString().padStart(2, '0')} $period",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DropdownPicker(
                        label = "Hour",
                        options = hours12.map { it.toString() },
                        selectedIndex = hours12.indexOf(h12).coerceAtLeast(0),
                        onSelect = { h12 = hours12[it] },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "Min",
                        options = minutes.map { it.toString().padStart(2, '0') },
                        selectedIndex = minutes.indexOf(m).coerceAtLeast(0),
                        onSelect = { m = minutes[it] },
                        modifier = Modifier.weight(1f),
                    )
                    DropdownPicker(
                        label = "AM/PM",
                        options = periods,
                        selectedIndex = periods.indexOf(period).coerceAtLeast(0),
                        onSelect = { period = periods[it] },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(toH24(), m) }) { Text("Done") }
        },
        dismissButton = {
            Row {
                if (allowClear) {
                    TextButton(onClick = onClear) { Text("Clear") }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
}

@Composable
private fun DropdownPicker(
    label: String,
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedTextField(
            value = options.getOrElse(selectedIndex) { "" },
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label, style = MaterialTheme.typography.labelSmall) },
            shape = MaterialTheme.shapes.small,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true },
            trailingIcon = {
                Icon(
                    Icons.Default.ArrowDropDown,
                    contentDescription = null,
                    modifier = Modifier.clickable { expanded = true },
                )
            },
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEachIndexed { idx, option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(idx)
                        expanded = false
                    },
                )
            }
        }
    }
}
