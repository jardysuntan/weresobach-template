package com.weressobach.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.model.AppConfig
import com.weressobach.app.util.DateUtil
import com.weressobach.app.model.Event
import com.weressobach.app.model.Venue
import com.weressobach.app.platform.PlatformMapView
import com.weressobach.app.ui.animation.StaggeredItem
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.EventCard
import kotlinx.coroutines.launch

private data class VenueCategory(
    val key: String,
    val label: String,
    val types: List<String>
)

private val venueCategories = listOf(
    VenueCategory("golf", "Golf", listOf("golf_course", "golf")),
    VenueCategory("housing", "Housing", listOf("hotel")),
    VenueCategory("dinner", "Dinner", listOf("restaurant")),
    VenueCategory("dayclub", "Dayclub", listOf("dayclub")),
    VenueCategory("club", "Club", listOf("nightclub", "nightlife")),
)

@Composable
fun ItineraryScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    onSettingsClick: (() -> Unit)? = null,
    onAddActivity: (() -> Unit)? = null,
    isViewer: Boolean = false,
    isOrganizer: Boolean = false,
) {
    val scope = rememberCoroutineScope()
    val repository = remember { com.weressobach.app.data.AppDependencies.configRepository }
    val eventsRepo = remember(repository) {
        com.weressobach.app.feature.events_admin.EventsAdminRepository(repository)
    }
    val venuesRepo = remember(repository) {
        com.weressobach.app.feature.venues_admin.VenuesAdminRepository(repository)
    }
    val bridgeClient = remember { com.weressobach.app.data.AppDependencies.bridgeClient }
    val tripId = remember(config) { repository.getCurrentTripId() }
    val proximity: Pair<Double, Double>? = remember(config.venues) {
        config.venues.lastOrNull { it.latitude != null && it.longitude != null }
            ?.let { it.latitude!! to it.longitude!! }
    }
    val onPickPlace: suspend (String, String?, Double?, Double?) -> String? =
        remember(venuesRepo, tripId) {
            { name, address, lat, lng ->
                if (tripId == null) null
                else venuesRepo.addVenue(
                    tripId = tripId, name = name, type = "venue",
                    address = address, latitude = lat, longitude = lng,
                    url = null, phone = null,
                ).getOrNull()?.id
            }
        }
    var editing: Event? by remember { mutableStateOf(null) }
    var editBusy by remember { mutableStateOf(false) }
    var editError: String? by remember { mutableStateOf(null) }
    val sortedDays: List<Pair<String, List<Event>>> = config.events
        .groupBy { it.date }
        .entries
        .sortedBy { it.key }
        .map { entry -> entry.key to entry.value }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 24.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        StaggeredItem(index = 0) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column {
                    Text(
                        text = "Itinerary",
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    if (config.tripMeta.startDate.isNotEmpty() && config.tripMeta.endDate.isNotEmpty()) {
                        Text(
                            text = DateUtil.formatDateRange(config.tripMeta.startDate, config.tripMeta.endDate),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onAddActivity != null && isOrganizer) {
                        IconButton(onClick = onAddActivity) {
                            Icon(
                                Icons.Outlined.AutoAwesome,
                                contentDescription = "Add activity",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    if (onSettingsClick != null) {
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
        }

        // Interactive map
        if (config.venues.isNotEmpty()) {
            StaggeredItem(index = 1) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        text = "Venues Map",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${config.venues.size} venues",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(300.dp)
                    ) {
                        PlatformMapView(
                            venues = config.venues,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        // Day-by-day events
        var itemIndex = 2
        sortedDays.forEach { (date, dayEvents) ->
            StaggeredItem(index = itemIndex) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = formatDayHeader(date),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
            itemIndex++

            dayEvents.forEach { event: Event ->
                StaggeredItem(index = itemIndex++) {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        val venue = config.venues.firstOrNull { v -> v.id == event.venueId }
                        val eventRsvps = config.rsvps.filter { r -> r.eventId == event.id }
                        EventCard(
                            event = event,
                            venue = venue,
                            rsvps = eventRsvps,
                            onEdit = if (isOrganizer) ({ editing = event }) else null,
                        )
                    }
                }
            }
        }

        if (config.events.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No events yet",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "The itinerary will be filled in soon",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Venue list by category
        if (config.venues.isNotEmpty()) {
            StaggeredItem(index = itemIndex++) {
                Column(Modifier.padding(horizontal = 20.dp)) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "All Venues",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            venueCategories.forEach { category ->
                val venuesInCategory = config.venues.filter { v ->
                    v.type in category.types
                }
                if (venuesInCategory.isNotEmpty()) {
                    StaggeredItem(index = itemIndex++) {
                        Column(Modifier.padding(horizontal = 20.dp)) {
                            Spacer(Modifier.height(4.dp))
                            VenueCategoryHeader(category.label, venuesInCategory.size)
                        }
                    }
                    venuesInCategory.forEach { venue: Venue ->
                        StaggeredItem(index = itemIndex++) {
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                ItineraryVenueCard(venue)
                            }
                        }
                    }
                }
            }
        }
    }

    // ── Edit dialog ────────────────────────────────────────────────────────
    // Reuses the same dialog the Admin Hub uses, with the place-autocomplete
    // field enabled so organizers can find a Google/Mapbox location while
    // editing the event in place.
    editing?.let { target ->
        com.weressobach.app.ui.screens.admin.EventDialog(
            title = "Edit event",
            initial = target,
            venues = config.venues.map { it.id to it.name },
            venueCoords = { id ->
                config.venues.firstOrNull { it.id == id }?.let { v ->
                    val lat = v.latitude
                    val lng = v.longitude
                    if (lat != null && lng != null) lat to lng else null
                }
            },
            busy = editBusy,
            bridgeClient = bridgeClient,
            onPickPlace = onPickPlace,
            proximityLat = proximity?.first,
            proximityLng = proximity?.second,
            onDismiss = { if (!editBusy) { editing = null; editError = null } },
            onSave = { fields ->
                editBusy = true
                editError = null
                scope.launch {
                    val result = eventsRepo.updateEvent(
                        target.copy(
                            title = fields.title,
                            date = fields.date,
                            startTime = fields.startTime,
                            endTime = fields.endTime,
                            venueId = fields.venueId,
                            type = fields.type,
                            description = fields.description,
                            outfit = fields.outfit,
                        )
                    )
                    editBusy = false
                    result.onFailure { editError = it.message ?: "Update failed" }
                    if (result.isSuccess) editing = null
                }
            },
        )
    }
}

@Composable
private fun VenueCategoryHeader(label: String, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
private fun ItineraryVenueCard(venue: Venue) {
    val uriHandler = LocalUriHandler.current

    AppCard {
        Column(Modifier.padding(16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = venue.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (venue.shortlisted) {
                        Icon(
                            Icons.Rounded.Star,
                            contentDescription = "Shortlisted",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (venue.selected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (venue.address != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = venue.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val statusLabel = when {
                    venue.selected -> "Selected"
                    venue.shortlisted -> "Shortlisted"
                    else -> ""
                }
                if (statusLabel.isNotBlank()) {
                    val statusColor = if (venue.selected) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                } else {
                    Spacer(Modifier.width(0.dp))
                }

                if (venue.latitude != null && venue.longitude != null) {
                    FilledTonalButton(
                        onClick = {
                            val mapsUrl = "https://www.google.com/maps/search/?api=1&query=${venue.latitude},${venue.longitude}"
                            try {
                                uriHandler.openUri(mapsUrl)
                            } catch (_: Exception) { }
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(
                            Icons.AutoMirrored.Outlined.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Open in Maps", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

private fun formatDayHeader(date: String): String = DateUtil.formatDayHeader(date)
