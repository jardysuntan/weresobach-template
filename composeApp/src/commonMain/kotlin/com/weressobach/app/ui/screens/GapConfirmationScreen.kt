package com.weressobach.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.model.ParsedGuest
import com.weressobach.app.model.ParsedTripData
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.util.titleizeSlug

/**
 * Last-mile UX before commit. Scans the parsed payload for fields that would
 * leave a UI screen blank (missing handicap on a golfer in a round, missing
 * round format/dressCode/teeTime, missing venue lat/lng). Lets the user fix
 * each gap inline or accept the synthetic default.
 *
 * Why this exists: per project convention "no blanks anywhere on golf
 * surfaces" — see the bachelor-party feature spec. The committer also
 * applies safe defaults, but this screen is the user's chance to
 * substitute real values before commit so the live trip doesn't ship with
 * placeholder strings ("Collared shirt, no denim") if the user has the
 * actual info handy.
 */
@Composable
fun GapConfirmationScreen(
    parsed: ParsedTripData,
    onBack: () -> Unit,
    onCommit: (ParsedTripData) -> Unit,
) {
    // Mutable state mirrors the parsed payload — edits update this and we
    // hand the patched copy to the committer.
    val handicapEdits = remember {
        mutableStateMapOf<String, Double>().apply {
            for (g in parsed.guests) {
                g.handicap?.let { put(g.id, it) }
            }
        }
    }
    val skippedHandicaps = remember { mutableStateMapOf<String, Boolean>() }
    var committing by remember { mutableStateOf(false) }

    val golferIdsInRounds: Set<String> = parsed.golfRounds
        .flatMap { it.playerIds }
        .toSet()
    val golfersNeedingHandicaps: List<ParsedGuest> = parsed.guests.filter {
        it.id in golferIdsInRounds && handicapEdits[it.id] == null && skippedHandicaps[it.id] != true
    }

    // Round-level gaps — fields the committer also defaults, but we surface
    // for visibility.
    val roundGaps = parsed.golfRounds.mapNotNull { r ->
        val missing = mutableListOf<String>()
        if (r.format.isNullOrBlank()) missing.add("format")
        if (r.dressCode.isNullOrBlank()) missing.add("dressCode")
        if (r.teeTime.isNullOrBlank()) missing.add("teeTime")
        if (r.pairings.isEmpty()) missing.add("pairings")
        if (missing.isEmpty()) null else (r to missing)
    }

    // Venue-level gaps
    val venueGaps = parsed.venues.filter {
        it.latitude == null || it.longitude == null
    }

    val totalGaps = golfersNeedingHandicaps.size + roundGaps.size + venueGaps.size
    val allClear = totalGaps == 0

    Box(modifier = Modifier.fillMaxSize()) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Text(
                "Last-mile checks",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }

        if (allClear) {
            AppCard {
                Row(
                    Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            "Everything checks out.",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "No blank fields detected. Ready to commit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            AppCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "$totalGaps detail${if (totalGaps != 1) "s" else ""} to confirm",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Anything you skip will use a sensible default. You can edit it later in admin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        if (golfersNeedingHandicaps.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GapSectionHeader("Golf handicaps (${golfersNeedingHandicaps.size})")
                if (golfersNeedingHandicaps.size > 1) {
                    val toSkip = golfersNeedingHandicaps.map { it.id }
                    OutlinedButton(onClick = {
                        toSkip.forEach { skippedHandicaps[it] = true }
                    }) { Text("Skip all") }
                }
            }
            Text(
                "Set each golfer's handicap so the scorecard's net-score column works on day one. Tap Skip if you'll set it later.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            golfersNeedingHandicaps.forEach { g ->
                HandicapRow(
                    guest = g,
                    selected = handicapEdits[g.id],
                    onSelect = { handicapEdits[g.id] = it },
                    onSkip = { skippedHandicaps[g.id] = true },
                )
            }
        }

        if (roundGaps.isNotEmpty()) {
            GapSectionHeader("Round details")
            roundGaps.forEach { (round, missing) ->
                AppCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.GolfCourse,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                round.canonicalCourseName ?: round.venueId.titleizeSlug(),
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Text(
                            "Will use defaults for: ${missing.joinToString(", ")}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "Defaults: format → \"stroke play\", dressCode → \"Collared shirt, no denim\", teeTime → \"08:00\", pairings → one group of all players. Edit in admin to override.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (venueGaps.isNotEmpty()) {
            GapSectionHeader("Venue locations (${venueGaps.size})")
            Text(
                "These venues didn't get coordinates from the geocoder, so their map pins will be missing until you set an address.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            venueGaps.forEach { v ->
                AppCard {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(v.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                v.address ?: "(no address)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedButton(onClick = onBack, enabled = !committing) { Text("Back") }
            Button(
                enabled = !committing,
                onClick = {
                    // Build a patched ParsedTripData with handicap edits applied
                    // to the relevant guests; everything else is unchanged and
                    // the committer's synthetic defaults handle the rest.
                    val patchedGuests = parsed.guests.map { g ->
                        val edit = handicapEdits[g.id]
                        if (edit != null && edit != g.handicap) g.copy(handicap = edit) else g
                    }
                    committing = true
                    onCommit(parsed.copy(guests = patchedGuests))
                },
            ) {
                Text(if (allClear) "Save and create my trip app" else "Save with defaults")
            }
        }
    }

    if (committing) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                tonalElevation = 4.dp,
                color = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.5.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Building your trip app…",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
    }
}

@Composable
private fun GapSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
    )
}

@Composable
private fun HandicapRow(
    guest: ParsedGuest,
    selected: Double?,
    onSelect: (Double) -> Unit,
    onSkip: () -> Unit,
) {
    var wholeOpen by remember { mutableStateOf(false) }
    var decOpen by remember { mutableStateOf(false) }
    val whole = selected?.toInt()
    val decimal = selected?.let { ((it - (it.toInt())) * 10).toInt() }

    AppCard {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(Modifier.weight(1f)) {
                Text(guest.name, fontWeight = FontWeight.SemiBold)
                guest.role?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Handicap whole.decimal pickers
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier
                ) {
                    Box(
                        Modifier
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                            .clickable { wholeOpen = true }
                    ) {
                        Text(
                            text = whole?.toString() ?: "—",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        DropdownMenu(expanded = wholeOpen, onDismissRequest = { wholeOpen = false }) {
                            (0..36).forEach { w ->
                                DropdownMenuItem(
                                    text = { Text("$w") },
                                    onClick = {
                                        onSelect(w + (decimal ?: 0) / 10.0)
                                        wholeOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                Text(".", fontWeight = FontWeight.Bold)
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                ) {
                    Box(
                        Modifier
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                            .clickable { decOpen = true }
                    ) {
                        Text(
                            text = decimal?.toString() ?: "—",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        DropdownMenu(expanded = decOpen, onDismissRequest = { decOpen = false }) {
                            (0..9).forEach { d ->
                                DropdownMenuItem(
                                    text = { Text(".$d") },
                                    onClick = {
                                        onSelect((whole ?: 0) + d / 10.0)
                                        decOpen = false
                                    },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                OutlinedButton(
                    onClick = onSkip,
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                ) {
                    Text("Skip", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

