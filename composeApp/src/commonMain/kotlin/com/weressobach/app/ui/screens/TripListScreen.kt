package com.weressobach.app.ui.screens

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
import androidx.compose.foundation.layout.size
import com.weressobach.app.ui.safeDrawingNoIme
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.model.TripSummary
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.util.DateUtil
import kotlinx.coroutines.launch

@Composable
fun TripListScreen(
    repository: ConfigRepository,
    onSelectTrip: (String) -> Unit,
    onCreateTrip: () -> Unit,
    onJoinTrip: () -> Unit,
    // Auth user id of the signed-in user. Used to gate the per-trip
    // "Delete trip" overflow menu — only the trip's creator
    // (`TripSummary.userId == currentUserId`) sees the option.
    currentUserId: String? = null,
    // Non-null when the user has a persisted Supabase auth session.
    // Renders a Sign Out item in the header overflow so they can get
    // back to AuthScreen without having to enter a trip first.
    onSignOut: (() -> Unit)? = null,
) {
    val trips by repository.myTrips.collectAsState()
    val isLoading by repository.isLoading.collectAsState()
    val scope = rememberCoroutineScope()
    var hasLoadedOnce by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<TripSummary?>(null) }
    var deleteInFlight by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        repository.loadMyTrips()
        hasLoadedOnce = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawingNoIme)
            .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "My Trips",
                style = MaterialTheme.typography.displayMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Box {
                IconButton(onClick = { menuExpanded = true }) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = "Add trip",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Create Trip") },
                        onClick = {
                            menuExpanded = false
                            onCreateTrip()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Join Trip") },
                        onClick = {
                            menuExpanded = false
                            onJoinTrip()
                        }
                    )
                    if (onSignOut != null) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Sign Out",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onSignOut()
                            }
                        )
                    }
                }
            }
        }

        when {
            !hasLoadedOnce && isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
            trips.isEmpty() -> {
                EmptyTripList(
                    onCreateTrip = onCreateTrip,
                    onJoinTrip = onJoinTrip,
                )
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    trips.forEach { trip ->
                        TripCard(
                            trip = trip,
                            isCreator = currentUserId != null && trip.userId == currentUserId,
                            onClick = { onSelectTrip(trip.id) },
                            onDelete = { pendingDelete = trip },
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            scope.launch { repository.loadMyTrips() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        Text("Refresh")
                    }
                }
            }
        }
    }

    pendingDelete?.let { target ->
        AlertDialog(
            onDismissRequest = { if (!deleteInFlight) pendingDelete = null },
            title = { Text("Delete \"${target.name}\"?") },
            text = {
                Column {
                    Text(
                        "This permanently removes the trip and ALL of its data — " +
                            "guests, itinerary, golf scores, contests, updates, " +
                            "housing, everything.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Other people invited to this trip will lose access. " +
                            "This cannot be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (deleteError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            deleteError!!,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !deleteInFlight,
                    onClick = {
                        deleteInFlight = true
                        deleteError = null
                        scope.launch {
                            val result = repository.deleteTrip(target.id)
                            deleteInFlight = false
                            result.onFailure { e ->
                                deleteError = e.message ?: "Delete failed"
                            }
                            if (result.isSuccess) {
                                pendingDelete = null
                            }
                        }
                    },
                ) {
                    Text(
                        if (deleteInFlight) "Deleting…" else "Delete forever",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !deleteInFlight,
                    onClick = { pendingDelete = null; deleteError = null },
                ) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun TripCard(
    trip: TripSummary,
    isCreator: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    var overflowOpen by remember { mutableStateOf(false) }
    AppCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 4.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
                Text(
                    text = trip.name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold
                )
                if (trip.tagline.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = trip.tagline,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (trip.startDate.isNotEmpty() && trip.endDate.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = DateUtil.formatDateRange(trip.startDate, trip.endDate),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                if (trip.location.isNotEmpty()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = trip.location,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            // Per-card overflow: only the trip's creator can see a Delete
            // option. Non-creators don't get the 3-dot icon at all, so the
            // card looks identical to a normal card for them.
            if (isCreator) {
                Box {
                    IconButton(onClick = { overflowOpen = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "Trip options",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = overflowOpen,
                        onDismissRequest = { overflowOpen = false },
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Delete trip",
                                    color = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                overflowOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyTripList(
    onCreateTrip: () -> Unit,
    onJoinTrip: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "No trips yet",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Create a new trip or join one with an invite code.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(32.dp))
        Button(
            onClick = onCreateTrip,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text("Create Trip")
        }
        Spacer(Modifier.height(12.dp))
        OutlinedButton(
            onClick = onJoinTrip,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text("Join Trip")
        }
    }
}
