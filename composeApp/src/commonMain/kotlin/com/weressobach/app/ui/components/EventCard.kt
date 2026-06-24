package com.weressobach.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Attractions
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.GolfCourse
import androidx.compose.material.icons.filled.Hotel
import androidx.compose.material.icons.filled.LocalBar
import androidx.compose.material.icons.filled.LocalHospital
import androidx.compose.material.icons.filled.Pool
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import com.weressobach.app.model.Event
import com.weressobach.app.model.RSVP
import com.weressobach.app.model.RSVPStatus
import com.weressobach.app.model.Venue

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EventCard(
    event: Event,
    venue: Venue?,
    rsvps: List<RSVP>,
    modifier: Modifier = Modifier,
    onEdit: (() -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200)
    )

    val goingCount = rsvps.count { it.status == RSVPStatus.GOING }
    val maybeCount = rsvps.count { it.status == RSVPStatus.MAYBE }

    AppCard(
        modifier = modifier,
        onClick = { expanded = !expanded }
    ) {
        Column(Modifier.padding(16.dp)) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Category badge — icon driven by venue.type with
                    // title-keyword fallback when no venue is attached, plus
                    // the title's first initial as a quick visual id.
                    EventTypeBadge(venue = venue, eventTitle = event.title)
                    Spacer(Modifier.width(10.dp))
                    if (event.anchor) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = "Anchor event",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Column {
                        Text(
                            text = event.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (event.startTime != null) {
                            Spacer(Modifier.height(2.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    Icons.Rounded.AccessTime,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = formatTimeRange(event.startTime, event.endTime),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (event.locked) {
                        LockIcon(locked = true, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    if (onEdit != null) {
                        // Edit pencil — sits to the LEFT of the chevron so it
                        // doesn't compete with the expand affordance. IconButton
                        // consumes the tap so the card's toggle-expand onClick
                        // doesn't fire on the same press.
                        IconButton(
                            onClick = onEdit,
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = "Edit event",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.width(2.dp))
                    }
                    Icon(
                        Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand",
                        modifier = Modifier
                            .size(24.dp)
                            .rotate(rotation),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Category + RSVP summary row
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (event.category != null) {
                    if (event.category == "TBD") {
                        TbdBadge()
                    } else {
                        AppChip(label = event.category)
                    }
                } else {
                    Spacer(Modifier.width(0.dp))
                }
                if (goingCount > 0) {
                    Text(
                        text = "$goingCount going" + if (maybeCount > 0) " / $maybeCount maybe" else "",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Expandable content
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(animationSpec = tween(250)),
                exit = shrinkVertically(animationSpec = tween(200))
            ) {
                Column(Modifier.padding(top = 12.dp)) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant,
                        thickness = 0.5.dp
                    )
                    Spacer(Modifier.height(12.dp))

                    // Description
                    if (event.description != null) {
                        Text(
                            text = event.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                    }

                    // Info rows
                    if (venue != null) {
                        InfoRow(
                            icon = Icons.Rounded.LocationOn,
                            text = venue.name + if (venue.address != null) " -- ${venue.address}" else ""
                        )
                    }

                    if (event.outfit != null) {
                        InfoRow(
                            icon = Icons.Rounded.Checkroom,
                            text = event.outfit
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // Action buttons
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Calendar", style = MaterialTheme.typography.labelMedium)
                        }
                        if (venue != null) {
                            FilledTonalButton(
                                onClick = { },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    Icons.Outlined.Map,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Maps", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Leading badge on every event card: a compact tile with a category
 * icon on top and the title's first initial below. The category is
 * inferred from the linked venue's type (golf / restaurant / hotel /
 * bar / attraction), falling back to title keywords for events that
 * have no venue (recovery day, flights, IV drips, etc.).
 *
 * Color-tinted background gives a passive at-a-glance category cue;
 * the initial makes adjacent same-category events distinguishable
 * without reading the full title.
 */
@Composable
private fun EventTypeBadge(venue: Venue?, eventTitle: String) {
    val titleLower = eventTitle.lowercase()
    val (icon, tint) = when (venue?.type?.lowercase()) {
        "golf" -> Icons.Filled.GolfCourse to Color(0xFF4A6741)
        "restaurant" -> Icons.Filled.Restaurant to Color(0xFFD97B47)
        "hotel" -> Icons.Filled.Hotel to Color(0xFF5B7BC9)
        "bar", "nightclub", "dayclub" -> Icons.Filled.LocalBar to Color(0xFF8E5BC9)
        "attraction" -> Icons.Filled.Attractions to Color(0xFFD15A8E)
        else -> {
            // No venue, or venue.type doesn't match — fall back to a
            // keyword scan of the title so events like "Recovery day"
            // and "Mobile IV drips" still get a sensible icon.
            when {
                "iv " in titleLower || "ivs" in titleLower ||
                    "iv drips" in titleLower -> Icons.Filled.LocalHospital to Color(0xFFD15A8E)
                "recovery" in titleLower -> Icons.Filled.SelfImprovement to Color(0xFF6B8E6E)
                "fly" in titleLower || "flight" in titleLower ||
                    "arrive" in titleLower -> Icons.Filled.Flight to Color(0xFF5B7BC9)
                "pool" in titleLower || "swim" in titleLower ->
                    Icons.Filled.Pool to Color(0xFF3D9DC9)
                "party" in titleLower || "olympics" in titleLower ||
                    "game" in titleLower -> Icons.Filled.Celebration to Color(0xFFC95B9D)
                "supercar" in titleLower || "go-kart" in titleLower ||
                    "kart" in titleLower -> Icons.Filled.DirectionsCar to Color(0xFF5B5BC9)
                else -> Icons.Filled.Event to Color(0xFF6B6B6B)
            }
        }
    }
    val initial = eventTitle.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(width = 40.dp, height = 40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(tint.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(1.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = initial,
                color = tint,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                lineHeight = 12.sp,
            )
        }
    }
}

@Composable
private fun InfoRow(icon: ImageVector, text: String) {
    Row(
        modifier = Modifier.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun TbdBadge() {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Text(
            text = "TBD",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}

private fun formatTimeRange(start: String?, end: String?): String {
    if (start == null) return ""
    val startFormatted = formatTime(start)
    val endFormatted = if (end != null) formatTime(end) else null
    return if (endFormatted != null) "$startFormatted - $endFormatted" else startFormatted
}

private fun formatTime(time: String): String {
    val parts = time.split(":")
    if (parts.size < 2) return time
    val hour = parts[0].toIntOrNull() ?: return time
    val minute = parts[1]
    val period = if (hour < 12) "AM" else "PM"
    val displayHour = when {
        hour == 0 -> 12
        hour > 12 -> hour - 12
        else -> hour
    }
    return if (minute == "00") "$displayHour $period" else "$displayHour:$minute $period"
}
