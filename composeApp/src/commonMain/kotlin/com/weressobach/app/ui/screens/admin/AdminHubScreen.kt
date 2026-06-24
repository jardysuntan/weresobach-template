package com.weressobach.app.ui.screens.admin

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.model.AppConfig
import com.weressobach.app.ui.components.AppCard

@Composable
fun AdminHubScreen(
    config: AppConfig,
    onCrewEditor: () -> Unit,
    onGolfEditor: () -> Unit,
    onGamesEditor: () -> Unit,
    onOlympicsEditor: () -> Unit,
    onItineraryEditor: () -> Unit,
    onTripDetails: () -> Unit,
    onVenuesEditor: () -> Unit,
    onHousingEditor: () -> Unit,
    onAddToTrip: () -> Unit,
    onPointsColumns: (() -> Unit)? = null,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.width(8.dp))
            Column {
                Text(
                    text = "Trip Setup",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = config.tripMeta.name.ifBlank { "Your trip" },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "Configure who's coming, where you're playing, and what games you're running.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        SetupRow(
            icon = Icons.Rounded.AutoAwesome,
            title = "Add to trip with AI",
            subtitle = "Paste an Airbnb confirmation, IG handles, \"moved dinner to 8\" — anything",
            onClick = onAddToTrip,
        )

        SetupRow(
            icon = Icons.Rounded.Flag,
            title = "Trip details",
            subtitle = "Name, dates, codes, Olympics defaults",
            onClick = onTripDetails,
        )

        SetupRow(
            icon = Icons.Rounded.CalendarMonth,
            title = "Itinerary",
            subtitle = "${config.events.size} event${if (config.events.size == 1) "" else "s"}",
            onClick = onItineraryEditor,
        )

        SetupRow(
            icon = Icons.Rounded.Place,
            title = "Venues",
            subtitle = "${config.venues.size} venue${if (config.venues.size == 1) "" else "s"} — bars, dinners, hotels, golf",
            onClick = onVenuesEditor,
        )

        SetupRow(
            icon = Icons.Rounded.Hotel,
            title = "Housing",
            subtitle = "${config.housings.size} stay${if (config.housings.size == 1) "" else "s"} — rooms + occupants",
            onClick = onHousingEditor,
        )

        SetupRow(
            icon = Icons.Rounded.Groups,
            title = "Crew",
            subtitle = "${config.guests.size} member${if (config.guests.size == 1) "" else "s"}",
            onClick = onCrewEditor,
        )

        SetupRow(
            icon = Icons.Rounded.GolfCourse,
            title = "Golf",
            subtitle = "${config.venues.size} course${if (config.venues.size == 1) "" else "s"}  ·  ${config.golfRounds.size} round${if (config.golfRounds.size == 1) "" else "s"}",
            onClick = onGolfEditor,
        )

        SetupRow(
            icon = Icons.Rounded.Casino,
            title = "Olympics",
            subtitle = "${config.contests.size} game${if (config.contests.size == 1) "" else "s"}  ·  schedule, ordering, points",
            onClick = onOlympicsEditor,
        )

        SetupRow(
            icon = Icons.Rounded.HelpOutline,
            title = "Contest results",
            subtitle = "Pick winners for Olympics games as they finish",
            onClick = onGamesEditor,
        )

        if (onPointsColumns != null && config.tripMeta.pointsCounterEnabled) {
            val colCount = config.tripMeta.pointsColumns.size.takeIf { it > 0 } ?: 4
            SetupRow(
                icon = Icons.Rounded.Add,
                title = "Points Counter columns",
                subtitle = "$colCount column${if (colCount == 1) "" else "s"} — rename, reorder, add new",
                onClick = onPointsColumns,
            )
        }
    }
}

@Composable
private fun SetupRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    AppCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
