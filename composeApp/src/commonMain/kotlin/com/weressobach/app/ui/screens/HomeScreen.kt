package com.weressobach.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.weressobach.app.model.AppConfig
import com.weressobach.app.util.DateUtil
import com.weressobach.app.model.Event
import com.weressobach.app.ui.animation.StaggeredItem
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.RoleBadge
import com.weressobach.app.ui.components.roleKindFor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    onSettingsClick: () -> Unit,
    onViewItinerary: () -> Unit,
    isOrganizer: Boolean = false,
    isViewer: Boolean = false,
    onEditTagline: ((String) -> Unit)? = null,
) {
    val meta = config.tripMeta
    val days = if (meta.startDate.isNotEmpty() && meta.endDate.isNotEmpty()) {
        DateUtil.generateDayList(meta.startDate, meta.endDate)
    } else emptyList()

    val nextEvent = config.events.firstOrNull()
    var taglineDialogOpen by remember { mutableStateOf(false) }
    val canEditTagline = isOrganizer && onEditTagline != null

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 24.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 20.dp,
                end = 20.dp
            ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Hero header
        StaggeredItem(index = 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = meta.name.ifEmpty { "My Trip" },
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    if (meta.startDate.isNotEmpty() && meta.endDate.isNotEmpty()) {
                        Text(
                            text = DateUtil.formatDateRange(meta.startDate, meta.endDate),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    when {
                        meta.tagline.isNotEmpty() -> {
                            Spacer(Modifier.height(2.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = if (canEditTagline)
                                    Modifier.clickable { taglineDialogOpen = true }
                                else Modifier,
                            ) {
                                Text(
                                    text = meta.tagline,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (canEditTagline) {
                                    Spacer(Modifier.width(6.dp))
                                    Icon(
                                        Icons.Outlined.Edit,
                                        contentDescription = "Edit tagline",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                        canEditTagline -> {
                            Spacer(Modifier.height(2.dp))
                            TextButton(
                                onClick = { taglineDialogOpen = true },
                                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp),
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "Add tagline",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RoleBadge(role = roleKindFor(isOrganizer, isViewer))
                    IconButton(onClick = onSettingsClick) {
                        Icon(
                            Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Invite code is intentionally NOT shown on Home for the yangzi
        // build — joining is URL-based (the PWA auto-joins on visit), so
        // the manual code is redundant noise here. It's still surfaced in
        // the Manage Organizers sheet for the creator to share alongside
        // an organizer invite ("sign up + re-join via {code}").
        if (!isViewer && config.viewerCode.isNotBlank()) {
            StaggeredItem(index = 1) {
                ViewerLinkCard(viewerCode = config.viewerCode)
            }
        }

        // Next Up card
        if (nextEvent != null) {
            StaggeredItem(index = 2) {
                NextUpCard(event = nextEvent, config = config)
            }
        }

        // Horizontal timeline
        StaggeredItem(index = 3) {
            Column {
                Text(
                    text = "The Week",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    days.forEach { (day, date, fullDate) ->
                        val eventCount = config.events.count { it.date == fullDate }
                        DayPill(day = day, date = date, eventCount = eventCount)
                    }
                }
            }
        }

        // Quick stats chips
        StaggeredItem(index = 4) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val golfCount = config.golfRounds.size
                // Count anything a guest would call "a meal":
                //   - event.type is a meal keyword (dinner / lunch / etc.)
                //   - OR event.category is "Food"
                //   - OR the event's venue is typed "restaurant" (covers
                //     imported events the LLM didn't tag but linked to a
                //     restaurant venue)
                // All comparisons case-insensitive so imports that
                // capitalize values still register.
                val mealTypes = setOf("dinner", "meal", "breakfast", "lunch", "brunch")
                val restaurantVenueIds = config.venues
                    .filter { it.type?.trim()?.lowercase() == "restaurant" }
                    .map { it.id }
                    .toSet()
                val mealCount = config.events.count { event ->
                    val type = event.type?.trim()?.lowercase()
                    val category = event.category?.trim()?.lowercase()
                    type in mealTypes
                        || category == "food"
                        || event.venueId in restaurantVenueIds
                }
                AppChip(label = "$golfCount Rounds", icon = Icons.Rounded.GolfCourse)
                AppChip(label = "$mealCount Meals", icon = Icons.Rounded.Restaurant)
                AppChip(label = "${config.guests.size} Crew")
            }
        }

        // Weather card — only render when we actually have something to show.
        // The old "Location TBD" placeholder violated the "no blanks" rule
        // for newly-imported trips that haven't filled the location yet.
        val hasLocationOrWeather = meta.location.isNotEmpty() ||
            meta.weatherTemp.isNotEmpty() || meta.weatherSummary.isNotEmpty()
        if (hasLocationOrWeather) {
            StaggeredItem(index = 5) {
                AppCard {
                    Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Rounded.WbSunny,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column {
                            if (meta.location.isNotEmpty()) {
                                Text(
                                    text = meta.location,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            val weatherText = buildString {
                                if (meta.weatherTemp.isNotEmpty()) append(meta.weatherTemp)
                                if (meta.weatherTemp.isNotEmpty() && meta.weatherSummary.isNotEmpty()) append(" / ")
                                if (meta.weatherSummary.isNotEmpty()) append(meta.weatherSummary)
                            }
                            if (weatherText.isNotEmpty()) {
                                Text(
                                    text = weatherText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // CTAs
        StaggeredItem(index = 6) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onViewItinerary,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(
                        Icons.Outlined.CalendarMonth,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("View Itinerary")
                    Spacer(Modifier.weight(1f))
                    Icon(
                        Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }

    if (taglineDialogOpen && onEditTagline != null) {
        TaglineEditDialog(
            current = meta.tagline,
            onDismiss = { taglineDialogOpen = false },
            onSave = { value ->
                taglineDialogOpen = false
                onEditTagline(value)
            },
        )
    }
}

@Composable
private fun TaglineEditDialog(
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    var text by remember(current) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (current.isEmpty()) "Add tagline" else "Edit tagline") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Tagline") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                trailingIcon = { ClearTrailingIcon(text) { text = "" } },
            )
        },
        confirmButton = {
            TextButton(onClick = { onSave(text.trim()) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun NextUpCard(event: Event, config: AppConfig) {
    val venue = config.venues.firstOrNull { it.id == event.venueId }

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Next Up",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (event.startTime != null) {
                Spacer(Modifier.height(4.dp))
                val dayLabel = dayOfWeekLabel(event.date)
                Text(
                    text = "$dayLabel at ${formatTime12(event.startTime)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (venue != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = venue.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayPill(day: String, date: String, eventCount: Int) {
    AppCard(modifier = Modifier.width(72.dp)) {
        Column(
            Modifier.padding(vertical = 12.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = day,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = date,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(eventCount.coerceAtMost(4)) {
                    Box(
                        Modifier
                            .size(5.dp)
                            .background(
                                MaterialTheme.colorScheme.secondary,
                                CircleShape
                            )
                    )
                }
            }
        }
    }
}

private fun dayOfWeekLabel(date: String): String {
    val day = date.substringAfterLast("-").toIntOrNull() ?: return ""
    return when (day) {
        26 -> "Tuesday"
        27 -> "Wednesday"
        28 -> "Thursday"
        29 -> "Friday"
        30 -> "Saturday"
        31 -> "Sunday"
        else -> ""
    }
}

private fun formatTime12(time: String): String {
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

/**
 * One-tap share card for the read-only web viewer. Hides the raw code — what
 * the host actually needs to send is a clickable link, not a string of
 * characters their friends would have to retype on weresobach-viewer.pages.dev.
 */
@Composable
private fun ViewerLinkCard(viewerCode: String) {
    val clipboard = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }
    val url = "https://weresobach-viewer.pages.dev/t/$viewerCode"

    AppCard {
        Row(
            Modifier.padding(16.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Viewer Link",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (copied) "Link copied!" else "Send this to anyone — they'll see crew, golf, and Olympics live in a browser. No app install needed.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (copied) MaterialTheme.colorScheme.secondary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            OutlinedButton(
                onClick = {
                    clipboard.setText(AnnotatedString(url))
                    copied = true
                },
                shape = MaterialTheme.shapes.small,
            ) {
                Icon(
                    Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Copy link")
            }
        }
    }
}

