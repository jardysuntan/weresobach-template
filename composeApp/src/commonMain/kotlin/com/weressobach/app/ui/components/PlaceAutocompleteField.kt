package com.weressobach.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.BridgeClient
import kotlinx.coroutines.delay

/**
 * OutlinedTextField for any place-like field (trip-level location OR a
 * specific venue address), backed by the bridge's /api/v1/geocode-place
 * autocomplete. Debounces user input and shows up to 5 suggestions in a
 * dropdown. Tapping a suggestion fills [value] with the canonical address
 * and notifies [onPlaceSelected] (which can stash lat/lng).
 *
 * Pass [proximityLat]/[proximityLng] to bias suggestions toward a point
 * (e.g. the trip's main location), and [types] to switch from city-style
 * autocomplete (default) to venue/address search ("poi,address,place").
 *
 * Designed to fail open: if the bridge is unreachable or returns an error,
 * the field still works as plain text input.
 */
@Composable
fun PlaceAutocompleteField(
    value: String,
    onValueChange: (String) -> Unit,
    onPlaceSelected: (BridgeClient.PlaceSuggestion) -> Unit,
    bridgeClient: BridgeClient,
    label: String,
    modifier: Modifier = Modifier,
    debounceMs: Long = 350L,
    proximityLat: Double? = null,
    proximityLng: Double? = null,
    types: String? = null,
) {
    var suggestions by remember { mutableStateOf<List<BridgeClient.PlaceSuggestion>>(emptyList()) }
    var menuOpen by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    // Tracks the last value the user picked from the dropdown so we don't
    // immediately re-query on the same string and reopen the menu.
    var lastPickedValue by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(value) {
        // Skip queries when the field matches the suggestion the user just
        // accepted — otherwise the menu pops back open.
        if (lastPickedValue != null && value == lastPickedValue) {
            return@LaunchedEffect
        }
        if (value.trim().length < 2) {
            suggestions = emptyList()
            menuOpen = false
            loading = false
            return@LaunchedEffect
        }
        delay(debounceMs)
        loading = true
        val result = bridgeClient.geocodePlace(
            value.trim(),
            limit = 5,
            proximityLat = proximityLat,
            proximityLng = proximityLng,
            types = types,
        )
        loading = false
        result.onSuccess { list ->
            suggestions = list
            menuOpen = list.isNotEmpty()
        }.onFailure {
            // Silent — leave the dropdown closed, user keeps typing.
            suggestions = emptyList()
            menuOpen = false
        }
    }

    Box(modifier = modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                lastPickedValue = null
                onValueChange(it)
            },
            label = { Text(label) },
            singleLine = true,
            shape = MaterialTheme.shapes.small,
            modifier = Modifier.fillMaxWidth(),
            trailingIcon = {
                // Three-state trailing icon:
                //   loading   → spinner (priority over the others)
                //   non-empty → X clear button (so users can wipe an
                //               LLM-mistyped location in one tap instead
                //               of select-all-and-delete on phone)
                //   empty     → decorative pin (signals this is a place
                //               field, not just a text input)
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                } else if (value.isNotEmpty()) {
                    IconButton(onClick = {
                        lastPickedValue = null
                        onValueChange("")
                    }) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Clear",
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Icon(
                        Icons.Outlined.Place,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
        DropdownMenu(
            expanded = menuOpen && suggestions.isNotEmpty(),
            onDismissRequest = { menuOpen = false },
            // Stop the dropdown from grabbing focus away from the TextField,
            // which on iOS would dismiss the keyboard mid-typing.
            properties = androidx.compose.ui.window.PopupProperties(focusable = false),
        ) {
            suggestions.forEach { sug ->
                val display = sug.fullAddress.ifBlank { sug.name }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = sug.name.ifBlank { display.substringBefore(",") },
                                fontWeight = FontWeight.Medium,
                            )
                            if (sug.fullAddress.isNotBlank() && sug.fullAddress != sug.name) {
                                Text(
                                    text = sug.fullAddress,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    onClick = {
                        val resolved = sug.fullAddress.ifBlank { sug.name }
                        lastPickedValue = resolved
                        onValueChange(resolved)
                        onPlaceSelected(sug)
                        menuOpen = false
                    },
                )
            }
        }
    }
}
