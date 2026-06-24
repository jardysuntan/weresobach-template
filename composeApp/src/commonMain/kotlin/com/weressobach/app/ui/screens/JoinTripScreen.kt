package com.weressobach.app.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.model.TripSummary
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.util.DateUtil
import kotlinx.coroutines.launch

@Composable
fun JoinTripScreen(
    repository: ConfigRepository,
    onJoined: (tripId: String, role: String) -> Unit,
    onBack: () -> Unit,
) {
    var code by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<TripSummary?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var looking by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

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
            Text(
                text = "Join Trip",
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground
            )
        }

        AppCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = "Enter invite code",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = {
                        code = it.uppercase().trim()
                        error = null
                        found = null
                    },
                    placeholder = { Text("INVITE CODE") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.small,
                    isError = error != null,
                    trailingIcon = { ClearTrailingIcon(code) { code = ""; error = null; found = null } },
                )
                Button(
                    onClick = {
                        if (code.isBlank()) {
                            error = "Enter a code first"
                            return@Button
                        }
                        looking = true
                        error = null
                        found = null
                        scope.launch {
                            val result = repository.findTripByJoinCode(code)
                            looking = false
                            if (result != null) {
                                found = result
                            } else {
                                error = "No trip found with that code"
                            }
                        }
                    },
                    enabled = !looking,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                ) {
                    if (looking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Look up")
                }
            }
        }

        if (error != null) {
            Text(
                text = error!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium
            )
        }

        val trip = found
        if (trip != null) {
            AppCard {
                Column(Modifier.padding(20.dp)) {
                    Text(
                        text = trip.name,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (trip.startDate.isNotEmpty() && trip.endDate.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = DateUtil.formatDateRange(trip.startDate, trip.endDate),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    if (trip.location.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = trip.location,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(16.dp))

                    val asOrganizer = code.equals(trip.organizerCode, ignoreCase = true)
                        && trip.organizerCode.isNotBlank()
                    val asViewer = code.equals(trip.viewerCode, ignoreCase = true)
                        && trip.viewerCode.isNotBlank()

                    Button(
                        onClick = {
                            joining = true
                            scope.launch {
                                // Viewers are anonymous: skip the trip_members
                                // insert. Organizers/attendees get a row via
                                // joinTrip(asOrganizer=...).
                                val ok = if (asViewer) {
                                    true
                                } else {
                                    repository.joinTrip(
                                        tripId = trip.id,
                                        guestId = repository.getOrCreateGuestId(),
                                        asOrganizer = asOrganizer,
                                    )
                                }
                                joining = false
                                if (ok) {
                                    val role = when {
                                        asOrganizer -> "organizer"
                                        asViewer -> "viewer"
                                        else -> "attendee"
                                    }
                                    onJoined(trip.id, role)
                                } else {
                                    error = "Join failed. Try again."
                                }
                            }
                        },
                        enabled = !joining,
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.small,
                    ) {
                        if (joining) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(Modifier.width(8.dp))
                        }
                        Text(
                            when {
                                asOrganizer -> "Join as organizer"
                                asViewer -> "Join as viewer (read-only)"
                                else -> "Join as attendee"
                            }
                        )
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
        ) {
            Text("Cancel")
        }
    }
}
