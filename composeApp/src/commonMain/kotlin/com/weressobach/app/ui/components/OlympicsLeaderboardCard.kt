package com.weressobach.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.ContestResult
import com.weressobach.app.model.ContestTeam
import com.weressobach.app.model.User

/**
 * Trip-wide Olympics leaderboard. Aggregates `contestResults` by playerId
 * (or teamId in team mode) and renders a sorted ranking.
 *
 * Sibling to the Drink Counter at the top of the Games tab — they don't
 * combine into one number, but they live at the same visual level.
 */
@Composable
fun OlympicsLeaderboardCard(
    config: AppConfig,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(true) }
    var teamMode by remember { mutableStateOf(false) }
    // Player/team id whose breakdown is currently expanded inline. Tapping a
    // row toggles. Resets when switching between Individuals/Teams.
    var expandedRowId by remember { mutableStateOf<String?>(null) }

    val individualBoard = remember(config.contestResults, config.guests) {
        aggregateByPlayer(config.guests, config.contestResults)
    }
    val teamBoard = remember(config.contestResults, config.contestTeams) {
        aggregateByTeam(config.contestTeams, config.contestResults)
    }

    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 2.dp,
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(28.dp)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Olympics Leaderboard",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Points across every game",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { expanded = !expanded }) {
                    Icon(
                        if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column {
                    Spacer(Modifier.height(8.dp))

                    if (config.contestTeams.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = !teamMode,
                                onClick = {
                                    teamMode = false
                                    expandedRowId = null
                                },
                                label = { Text("Individuals") },
                                colors = FilterChipDefaults.filterChipColors(),
                            )
                            FilterChip(
                                selected = teamMode,
                                onClick = {
                                    teamMode = true
                                    expandedRowId = null
                                },
                                label = { Text("Teams") },
                                colors = FilterChipDefaults.filterChipColors(),
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    val rows = if (teamMode) teamBoard else individualBoard
                    if (rows.isEmpty()) {
                        Text(
                            text = "No points yet. Award places on a contest to start the board.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        rows.forEachIndexed { idx, row ->
                            val isOpen = expandedRowId == row.id
                            LeaderboardRow(
                                rank = idx + 1,
                                label = row.label,
                                points = row.points,
                                color = row.color,
                                isOpen = isOpen,
                                onClick = {
                                    expandedRowId = if (isOpen) null else row.id
                                },
                            )
                            AnimatedVisibility(visible = isOpen) {
                                BreakdownDetail(
                                    rowId = row.id,
                                    teamMode = teamMode,
                                    config = config,
                                )
                            }
                            if (idx < rows.size - 1) {
                                Spacer(Modifier.height(2.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardRow(
    rank: Int,
    label: String,
    points: Int,
    color: Color?,
    isOpen: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val medalColor = when (rank) {
        1 -> Color(0xFFFFD54F)  // gold
        2 -> Color(0xFFB0BEC5)  // silver
        3 -> Color(0xFFCD7F32)  // bronze
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .background(medalColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = if (rank <= 3) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        if (color != null) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(color, CircleShape)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                Icons.AutoMirrored.Rounded.TrendingUp,
                contentDescription = null,
                tint = if (points >= 0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "$points pts",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (points >= 0)
                    MaterialTheme.colorScheme.onSurface
                else
                    MaterialTheme.colorScheme.error,
            )
            if (onClick != null) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    if (isOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isOpen) "Hide breakdown" else "Show breakdown",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

/**
 * Inline breakdown shown when a leaderboard row is tapped. Lists each contest
 * the player/team scored in — game title, place medal, points awarded.
 * Indented to read as a child of the row above.
 */
@Composable
private fun BreakdownDetail(
    rowId: String,
    teamMode: Boolean,
    config: AppConfig,
) {
    val rows = remember(rowId, teamMode, config.contestResults, config.contests) {
        config.contestResults
            .filter { r -> if (teamMode) r.teamId == rowId else r.playerId == rowId }
            .mapNotNull { r ->
                val contest = config.contests.firstOrNull { it.id == r.contestId }
                    ?: return@mapNotNull null
                Triple(contest, r.place, r.points)
            }
            // Highest points first so the biggest wins read first.
            .sortedByDescending { it.third }
    }
    if (rows.isEmpty()) return
    Column(
        Modifier
            .fillMaxWidth()
            // Indent so the sub-list reads as nested under the row above.
            .padding(start = 40.dp, top = 2.dp, bottom = 6.dp, end = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        rows.forEach { (contest, place, points) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlaceBadge(place)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = contest.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = if (points >= 0) "+$points" else "$points",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (points >= 0)
                        MaterialTheme.colorScheme.tertiary
                    else
                        MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

/**
 * Small podium-style badge for a finishing place. Matches the medal colors
 * used on the main leaderboard's rank circles so the breakdown feels like a
 * continuation of the row. Renders place number inside; "—" for last-place
 * punishment row.
 */
@Composable
private fun PlaceBadge(place: Int) {
    val (bg, label) = when (place) {
        1 -> Color(0xFFFFD54F) to "1"
        2 -> Color(0xFFB0BEC5) to "2"
        3 -> Color(0xFFCD7F32) to "3"
        -1 -> MaterialTheme.colorScheme.error to "—"
        else -> MaterialTheme.colorScheme.surfaceVariant to place.toString()
    }
    Box(
        modifier = Modifier.size(20.dp).background(bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = if (place in 1..3) Color(0xFF1A1A1A) else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private data class BoardRow(
    val id: String,
    val label: String,
    val points: Int,
    val color: Color? = null,
)

private fun aggregateByPlayer(
    guests: List<User>,
    results: List<ContestResult>,
): List<BoardRow> {
    val totals = mutableMapOf<String, Int>()
    for (r in results) {
        totals[r.playerId] = (totals[r.playerId] ?: 0) + r.points
    }
    return totals.mapNotNull { (id, pts) ->
        val name = guests.firstOrNull { it.id == id }?.name ?: return@mapNotNull null
        BoardRow(id = id, label = name, points = pts)
    }.sortedByDescending { it.points }
}

private fun aggregateByTeam(
    teams: List<ContestTeam>,
    results: List<ContestResult>,
): List<BoardRow> {
    val totals = mutableMapOf<String, Int>()
    for (r in results) {
        val tid = r.teamId ?: continue
        totals[tid] = (totals[tid] ?: 0) + r.points
    }
    return totals.mapNotNull { (id, pts) ->
        val team = teams.firstOrNull { it.id == id } ?: return@mapNotNull null
        BoardRow(
            id = id,
            label = team.name,
            points = pts,
            color = parseHexColor(team.color),
        )
    }.sortedByDescending { it.points }
}

private fun parseHexColor(hex: String?): Color? {
    if (hex.isNullOrBlank()) return null
    val s = hex.trim().removePrefix("#")
    if (s.length != 6) return null
    return try {
        val r = s.substring(0, 2).toInt(16)
        val g = s.substring(2, 4).toInt(16)
        val b = s.substring(4, 6).toInt(16)
        Color(red = r, green = g, blue = b)
    } catch (_: Exception) { null }
}
