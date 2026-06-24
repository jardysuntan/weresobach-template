package com.weressobach.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.rounded.GolfCourse
import androidx.compose.material.icons.rounded.NightlightRound
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.weressobach.app.data.AppDependencies
import com.weressobach.app.data.InstagramFetcher
import com.weressobach.app.feature.crew.CrewRepository
import com.weressobach.app.feature.location.LOCATION_STALE_AFTER_MS
import com.weressobach.app.feature.location.MemberLocation
import com.weressobach.app.feature.location.formatLastSeen
import com.weressobach.app.feature.location.parseSupabaseIsoToMillis
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.User
import com.weressobach.app.platform.PlatformImagePicker
import com.weressobach.app.platform.currentTimeMillis
import com.weressobach.app.platform.requestCurrentLocation
import com.weressobach.app.ui.animation.StaggeredItem
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import com.weressobach.app.ui.components.AppSwitch
import com.weressobach.app.ui.components.ClearTrailingIcon
import com.weressobach.app.ui.components.ProfileAvatar
import com.weressobach.app.ui.components.getInitials
import com.weressobach.app.util.DateUtil
import com.weressobach.app.util.decodeBase64ToImageBitmap
import com.weressobach.app.util.encodeToBase64
import com.weressobach.app.util.formatKmRough
import com.weressobach.app.util.haversineKm
import kotlinx.coroutines.launch

private const val KEY_LOCATION_SHARE_PREFIX = "location_share_"
private const val KEY_LOCATION_DISPLAY_NAME = "location_display_name"

@Composable
fun CrewScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    isViewer: Boolean = false,
    isOrganizer: Boolean = false,
    currentUserId: String? = null,
) {
    // When the trip didn't opt into golf, collapse everyone into a single
    // "Crew" section so we don't carve out an empty Golfers header.
    val golfEnabled = config.tripMeta.golfEnabled
    val golfers = if (golfEnabled) config.guests.filter { it.isGolfer } else emptyList()
    val nonGolfers = if (golfEnabled) config.guests.filter { !it.isGolfer } else config.guests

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
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        StaggeredItem(index = 0) {
            Column {
                Text(
                    text = "Crew",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${config.guests.size} guests",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Share-my-location feature removed pre-1.0 — caused permissions /
        // staleness churn that wasn't worth shipping. Will revisit post-launch
        // once the core trip-organizer flow is rock solid.

        if (golfEnabled) {
            // Golfers section
            StaggeredItem(index = 1) {
                Column {
                    Spacer(Modifier.height(4.dp))
                    SectionHeader("Golfers", "${golfers.size}", dateRangeFor(golfers))
                }
            }
            golfers.forEachIndexed { i, user ->
                StaggeredItem(index = 2 + i) {
                    CrewCard(
                        user = user,
                        config = config,
                        isViewer = isViewer,
                        isOrganizer = isOrganizer,
                        currentUserId = currentUserId,
                    )
                }
            }

            StaggeredItem(index = 2 + golfers.size) {
                Column {
                    Spacer(Modifier.height(8.dp))
                    SectionHeader("Party Crew", "${nonGolfers.size}", dateRangeFor(nonGolfers))
                }
            }
        }
        nonGolfers.forEachIndexed { i, user ->
            StaggeredItem(index = 3 + golfers.size + i) {
                CrewCard(
                    user = user,
                    config = config,
                    isViewer = isViewer,
                    isOrganizer = isOrganizer,
                    currentUserId = currentUserId,
                )
            }
        }
    }
}

@Composable
private fun LocationSharingSection() {
    val repo = remember { AppDependencies.locationSharingRepository }
    val configRepo = remember { AppDependencies.configRepository }
    val prefs = remember { AppDependencies.preferences }
    val scope = rememberCoroutineScope()

    val tripId = remember { configRepo.getCurrentTripId() } ?: return
    val myUserId = remember { configRepo.getOrCreateGuestId() }
    val shareKey = remember(tripId) { "$KEY_LOCATION_SHARE_PREFIX$tripId" }

    var sharing by remember(tripId) {
        mutableStateOf(prefs.getString(shareKey) == "true")
    }
    var displayName by remember(tripId) {
        mutableStateOf(prefs.getString(KEY_LOCATION_DISPLAY_NAME).orEmpty())
    }
    var myLat by remember(tripId) { mutableStateOf<Double?>(null) }
    var myLng by remember(tripId) { mutableStateOf<Double?>(null) }
    var crew by remember(tripId) { mutableStateOf<List<MemberLocation>>(emptyList()) }
    var statusMsg by remember(tripId) { mutableStateOf<String?>(null) }

    suspend fun refreshCrew() {
        repo.fetchCrewLocations(tripId).onSuccess { rows ->
            // Drop rows older than the stale cutoff so the UI never shows
            // someone's "last seen 8 hours ago" pin sitting around all day.
            val now = currentTimeMillis()
            crew = rows.filter { row ->
                val t = parseSupabaseIsoToMillis(row.updatedAt) ?: return@filter false
                now - t <= LOCATION_STALE_AFTER_MS
            }
        }
    }

    fun captureAndPost() {
        statusMsg = "Getting your location…"
        requestCurrentLocation { coords ->
            if (coords == null) {
                statusMsg = "Couldn't get location. Check permissions."
                return@requestCurrentLocation
            }
            val (lat, lng) = coords
            myLat = lat
            myLng = lng
            val name = displayName.trim().ifBlank { null }
            scope.launch {
                val r = repo.postMyLocation(tripId, myUserId, name, lat, lng)
                if (r.isSuccess) {
                    statusMsg = "Sharing — others on this trip can see you."
                    refreshCrew()
                } else {
                    statusMsg = "Couldn't post location: ${r.exceptionOrNull()?.message}"
                }
            }
        }
    }

    LaunchedEffect(tripId) {
        refreshCrew()
        if (sharing) captureAndPost()
    }

    AppCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Share my location",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Only people on this trip can see it. Updates each time " +
                            "you open this tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AppSwitch(
                    checked = sharing,
                    onCheckedChange = { on ->
                        sharing = on
                        prefs.putString(shareKey, on.toString())
                        if (on) {
                            captureAndPost()
                        } else {
                            statusMsg = "Sharing off."
                            myLat = null
                            myLng = null
                            scope.launch {
                                repo.stopSharing(tripId, myUserId)
                                refreshCrew()
                            }
                        }
                    },
                )
            }

            if (sharing) {
                OutlinedTextField(
                    value = displayName,
                    onValueChange = {
                        displayName = it
                        prefs.putString(KEY_LOCATION_DISPLAY_NAME, it)
                    },
                    label = { Text("Your name on the map") },
                    placeholder = { Text("e.g. Yangzi") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        ClearTrailingIcon(displayName) {
                            displayName = ""
                            prefs.putString(KEY_LOCATION_DISPLAY_NAME, "")
                        }
                    },
                )
            }

            statusMsg?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (crew.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    "Crew on the map (${crew.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                crew.forEach { row -> CrewLocationRow(row, myLat, myLng) }
            }
        }
    }
}

@Composable
private fun CrewLocationRow(row: MemberLocation, viewerLat: Double?, viewerLng: Double?) {
    val updatedMillis = remember(row.updatedAt) { parseSupabaseIsoToMillis(row.updatedAt) }
    val lastSeen = remember(updatedMillis) {
        updatedMillis?.let { formatLastSeen(it) }
    } ?: return  // stale row, skip
    val distance = if (viewerLat != null && viewerLng != null) {
        val km = haversineKm(viewerLat, viewerLng, row.lat, row.lng)
        formatKmRough(km) + " away"
    } else null
    val handler = LocalUriHandler.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable {
                // Open the system Maps app at the dropped pin. iOS opens
                // Apple Maps; Android opens Google Maps (geo: scheme falls
                // back to a chooser).
                handler.openUri("https://maps.apple.com/?ll=${row.lat},${row.lng}&q=${row.displayName.orEmpty()}")
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                row.displayName?.takeIf { it.isNotBlank() } ?: "Someone (${row.userId.take(6)})",
                fontWeight = FontWeight.Medium,
            )
            Text(
                listOfNotNull(distance, lastSeen).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            "Open in Maps",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SectionHeader(title: String, count: String, dates: String) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(Modifier.width(8.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Text(
                    text = count,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Text(
            text = dates,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CrewCard(
    user: User,
    config: AppConfig,
    isViewer: Boolean = false,
    isOrganizer: Boolean = false,
    currentUserId: String? = null,
) {
    // Anyone except viewers can edit any crew profile. We used to gate
    // attendees to their own row, but that required them to first claim a
    // guests row matching their per-device guestId — friction that doesn't
    // work for the locked PWA (visitors are brand-new anon members with
    // nothing claimed) and didn't add real protection on a trusted-group app.
    val canEdit = !isViewer
    val prefs = remember { AppDependencies.preferences }
    val uriHandler = LocalUriHandler.current
    var showImagePicker by remember { mutableStateOf(false) }
    var showAvatarChooser by remember { mutableStateOf(false) }
    var showEdit by remember { mutableStateOf(false) }

    // Avatar state — prefs value is either:
    //   - "emoji:🦊"            → render the glyph
    //   - raw base64 (legacy)   → decode to bitmap
    //   - null/empty            → fall back to initials
    var avatarRaw by remember(user.id) {
        mutableStateOf(prefs.getString("avatar_${user.id}"))
    }
    val avatarEmoji = avatarRaw?.takeIf { it.startsWith("emoji:") }?.removePrefix("emoji:")
    val avatarBase64 = avatarRaw?.takeUnless { it.startsWith("emoji:") }
    val avatarBitmap = remember(avatarBase64) {
        avatarBase64?.takeIf { it.isNotBlank() }?.let { decodeBase64ToImageBitmap(it) }
    }

    // TODO: re-enable IG profile pic fetching once we have a reliable backend proxy
    // Instagram blocks direct scraping, causing hangs even with timeouts.
    // For now, users can set avatars manually via the image picker.

    // Activity indicators -- driven by data
    val activities = mapOf(
        "Golf" to user.isGolfer,
        "Dayclub" to user.isDayclub,
        "Dinner" to user.isDinner,
        "Club" to user.isClub,
    )

    val rsvpCount = config.rsvps.count { it.userId == user.id }
    val goingCount = config.rsvps.count {
        it.userId == user.id && it.status == com.weressobach.app.model.RSVPStatus.GOING
    }

    val arrivalLabel = formatArrivalWindow(user.arrivalDate, user.departureDate)

    AppCard(onClick = if (canEdit) ({ showEdit = true }) else null) {
        Column(Modifier.padding(16.dp)) {
            // Avatar + Name + role
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    ProfileAvatar(
                        imageBitmap = avatarBitmap,
                        initials = getInitials(user.name),
                        emoji = avatarEmoji,
                        size = 48.dp,
                        onClick = { showAvatarChooser = true },
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = user.name,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (arrivalLabel.isNotBlank()) {
                            Text(
                                text = arrivalLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        // IG label — only renders when set; otherwise hidden
                        // and reported to MissingFieldReporter.
                        val ig = user.instagram?.takeIf { it.isNotBlank() }
                        if (ig != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.clickable {
                                    uriHandler.openUri("https://instagram.com/$ig")
                                }
                            ) {
                                Text(
                                    text = "IG:",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "@$ig",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        } else {
                            com.weressobach.app.util.MissingFieldReporter.report(
                                "user", user.id, "instagram",
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    splitRoles(user.role).forEach { tag ->
                        RoleBadge(tag)
                    }
                    // Visual cue that the whole card is tappable. The card's
                    // onClick already opens the editor — the pencil is purely
                    // an affordance so attendees notice the edit is there.
                    if (canEdit) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit profile",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }

            // RSVP summary
            if (rsvpCount > 0) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "$goingCount / $rsvpCount events going",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Activity indicators (read-only)
            Spacer(Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppChip(label = "Golf", icon = Icons.Rounded.GolfCourse, selected = activities["Golf"] == true)
                AppChip(label = "Dayclub", icon = Icons.Rounded.WbSunny, selected = activities["Dayclub"] == true)
                AppChip(label = "Dinner", icon = Icons.Rounded.Restaurant, selected = activities["Dinner"] == true)
                AppChip(label = "Club", icon = Icons.Rounded.NightlightRound, selected = activities["Club"] == true)
            }
        }
    }

    PlatformImagePicker(
        show = showImagePicker,
        onImageSelected = { bytes ->
            val base64 = encodeToBase64(bytes)
            prefs.putString("avatar_${user.id}", base64)
            avatarRaw = base64
            showImagePicker = false
        },
        onDismiss = { showImagePicker = false }
    )

    if (showAvatarChooser) {
        com.weressobach.app.ui.components.AvatarChooserDialog(
            hasAvatar = !avatarRaw.isNullOrBlank(),
            onPickEmoji = { glyph ->
                val v = "emoji:$glyph"
                prefs.putString("avatar_${user.id}", v)
                avatarRaw = v
                showAvatarChooser = false
            },
            onPickUpload = {
                showAvatarChooser = false
                showImagePicker = true
            },
            onClear = {
                prefs.putString("avatar_${user.id}", "")
                avatarRaw = null
                showAvatarChooser = false
            },
            onDismiss = { showAvatarChooser = false },
        )
    }

    if (showEdit) {
        EditCrewMemberDialog(
            user = user,
            config = config,
            isOrganizer = isOrganizer,
            onDismiss = { showEdit = false },
        )
    }
}

/**
 * Split a guest's role string into individual tags. Treats role as a CSV so
 * a single guest can have multiple tags (e.g. "best man, organizer") without
 * a schema migration. Trims whitespace and drops empties.
 */
internal fun splitRoles(raw: String?): List<String> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw.split(",").map { it.trim() }.filter { it.isNotEmpty() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditCrewMemberDialog(
    user: User,
    config: AppConfig,
    isOrganizer: Boolean = false,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val crewRepo = remember { CrewRepository(AppDependencies.configRepository) }
    val tripId = remember(config) {
        AppDependencies.configRepository.getCurrentTripId()
    }
    val sortedEvents = remember(config.events) {
        config.events.sortedWith(compareBy({ it.date }, { it.startTime ?: "" }))
    }
    val initialGoingEvents = remember(config.rsvps, user.id) {
        config.rsvps.filter {
            it.userId == user.id && it.status == com.weressobach.app.model.RSVPStatus.GOING
        }.map { it.eventId }.toSet()
    }
    var goingEvents by remember(user.id, config.rsvps) { mutableStateOf(initialGoingEvents) }
    var name by remember { mutableStateOf(user.name) }
    var nickname by remember { mutableStateOf(user.nickname ?: "") }
    // Role/tag editing was removed from this dialog — tags are now
    // assigned centrally (creator-side admin actions) rather than freely
    // editable per-person. The existing user.role is preserved untouched
    // on save.
    var instagram by remember { mutableStateOf(user.instagram ?: "") }
    var arrival by remember { mutableStateOf(user.arrivalDate ?: "") }
    var departure by remember { mutableStateOf(user.departureDate ?: "") }
    var handicapText by remember { mutableStateOf(user.handicap?.toString() ?: "") }
    var isGolfer by remember { mutableStateOf(user.isGolfer) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var showRemoveConfirm by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit profile") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(name) { name = "" } },
                )
                OutlinedTextField(
                    value = nickname,
                    onValueChange = { nickname = it },
                    label = { Text("Nickname (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(nickname) { nickname = "" } },
                )
                OutlinedTextField(
                    value = instagram,
                    onValueChange = { instagram = it.removePrefix("@") },
                    label = { Text("Instagram") },
                    prefix = { Text("@") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    trailingIcon = { ClearTrailingIcon(instagram) { instagram = "" } },
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    com.weressobach.app.ui.components.IsoDateField(
                        label = "Arrival",
                        value = arrival,
                        onChange = { arrival = it },
                        modifier = Modifier.weight(1f),
                    )
                    com.weressobach.app.ui.components.IsoDateField(
                        label = "Departure",
                        value = departure,
                        onChange = { departure = it },
                        modifier = Modifier.weight(1f),
                    )
                }
                // Only surface the golf toggle + handicap field when the
                // trip is actually golfing — keeps profile editing focused
                // for the rest.
                if (config.tripMeta.golfEnabled) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppSwitch(checked = isGolfer, onCheckedChange = { isGolfer = it })
                        Spacer(Modifier.width(8.dp))
                        Text("Golfer")
                    }
                    if (isGolfer) {
                        OutlinedTextField(
                            value = handicapText,
                            onValueChange = { handicapText = it },
                            label = { Text("Handicap") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            trailingIcon = { ClearTrailingIcon(handicapText) { handicapText = "" } },
                        )
                    }
                }
                Text(
                    text = "RSVP to events",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sortedEvents.isEmpty()) {
                    Text(
                        "No events on this trip yet. Add some via the Itinerary tab.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    sortedEvents.forEach { event ->
                        val isGoing = event.id in goingEvents
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    goingEvents = if (isGoing) goingEvents - event.id
                                                  else goingEvents + event.id
                                },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AppSwitch(
                                checked = isGoing,
                                onCheckedChange = { checked ->
                                    goingEvents = if (checked) goingEvents + event.id
                                                  else goingEvents - event.id
                                },
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    event.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                                val timeStr = event.startTime?.takeIf { it.isNotBlank() }
                                Text(
                                    text = listOfNotNull(event.date, timeStr).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
                // "Remove from trip" is an admin action — surfaced only to
                // organizers. Attendees editing their own profile use
                // Settings → Leave Trip instead.
                if (isOrganizer) {
                    Spacer(Modifier.height(4.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    TextButton(
                        onClick = { showRemoveConfirm = true },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error,
                        ),
                    ) {
                        Icon(
                            Icons.Outlined.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Remove from trip")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && name.isNotBlank(),
                onClick = {
                    scope.launch {
                        saving = true
                        error = null
                        // Role/tag is preserved as-is — this dialog no longer
                        // edits it (tags are admin-controlled now).
                        // Keep legacy isDayclub/isDinner/isClub bools as they
                        // were — schema still has them and other surfaces
                        // (CrewCard activity chips) still read them. Real
                        // attendance now comes from the rsvps table.
                        val patched = user.copy(
                            name = name.trim(),
                            nickname = nickname.trim().ifBlank { null },
                            instagram = instagram.trim().ifBlank { null },
                            arrivalDate = arrival.trim().ifBlank { null },
                            departureDate = departure.trim().ifBlank { null },
                            isGolfer = isGolfer,
                            handicap = if (isGolfer) handicapText.trim().toDoubleOrNull() else null,
                        )
                        // Diff RSVPs and write only the changes — avoids
                        // pointless DELETE/INSERTs on rows that didn't move.
                        val tid = tripId
                        var rsvpError: String? = null
                        if (tid != null) {
                            val toAdd = goingEvents - initialGoingEvents
                            val toRemove = initialGoingEvents - goingEvents
                            val golfRepo = com.weressobach.app.feature.golf_admin
                                .GolfAdminRepository(AppDependencies.configRepository)
                            for (eid in toAdd) {
                                val r = crewRepo.setRsvp(tid, user.id, eid, going = true)
                                r.onFailure { rsvpError = it.message ?: "RSVP failed" }
                                if (rsvpError != null) break
                                // Additive: if this event matches a golf
                                // round, persist the player on the round so
                                // the scorecard stays stable even if RSVP
                                // is later toggled off.
                                val event = config.events.firstOrNull { it.id == eid }
                                if (event != null) {
                                    val round = config.golfRounds.firstOrNull { gr ->
                                        gr.venueId == event.venueId &&
                                            gr.date == event.date &&
                                            (
                                                event.type?.equals("golf", ignoreCase = true) == true ||
                                                    event.category?.equals("golf", ignoreCase = true) == true
                                            )
                                    }
                                    if (round != null) {
                                        golfRepo.addPlayerToRound(round, user.id)
                                    }
                                }
                            }
                            if (rsvpError == null) {
                                for (eid in toRemove) {
                                    // RSVP-off only flips the rsvps row.
                                    // Intentionally do NOT remove from
                                    // golf_rounds.playerIds — that requires
                                    // an explicit admin edit, otherwise a
                                    // stray un-toggle could orphan the
                                    // user's golf_scores rows.
                                    val r = crewRepo.setRsvp(tid, user.id, eid, going = false)
                                    r.onFailure { rsvpError = it.message ?: "RSVP failed" }
                                    if (rsvpError != null) break
                                }
                            }
                        }
                        if (rsvpError != null) {
                            saving = false
                            error = rsvpError
                            return@launch
                        }
                        val res = crewRepo.updateGuest(patched)
                        saving = false
                        res.fold(
                            onSuccess = { onDismiss() },
                            onFailure = { error = it.message ?: "Save failed" },
                        )
                    }
                },
            ) { Text(if (saving) "Saving…" else "Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
        },
    )

    if (showRemoveConfirm) {
        AlertDialog(
            onDismissRequest = { if (!saving) showRemoveConfirm = false },
            title = { Text("Remove ${user.name.ifBlank { "guest" }}?") },
            text = {
                Text(
                    "Deletes them from the trip's crew list. RSVPs, golf scores, " +
                        "and event assignments tied to this person may be lost. " +
                        "You can re-add them manually later."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !saving,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                    onClick = {
                        scope.launch {
                            saving = true
                            error = null
                            val res = crewRepo.deleteGuest(user.id)
                            saving = false
                            res.fold(
                                onSuccess = {
                                    showRemoveConfirm = false
                                    onDismiss()
                                },
                                onFailure = {
                                    error = it.message ?: "Remove failed"
                                    showRemoveConfirm = false
                                },
                            )
                        }
                    },
                ) { Text(if (saving) "Removing…" else "Remove") }
            },
            dismissButton = {
                TextButton(
                    enabled = !saving,
                    onClick = { showRemoveConfirm = false },
                ) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun RoleBadge(role: String) {
    val color = when {
        role.equals("groom", ignoreCase = true) -> MaterialTheme.colorScheme.secondary
        role.equals("Organizer", ignoreCase = true) -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.tertiary
    }
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.15f),
    ) {
        Text(
            text = role,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}


private fun formatArrivalWindow(arrival: String?, departure: String?): String {
    if (arrival.isNullOrBlank()) return ""
    val arrLabel = try { DateUtil.dayOfWeek(arrival) + " " + arrival.substringAfterLast("-").trimStart('0') } catch (_: Exception) { "" }
    val depLabel = if (!departure.isNullOrBlank()) {
        try { DateUtil.dayOfWeek(departure) + " " + departure.substringAfterLast("-").trimStart('0') } catch (_: Exception) { "" }
    } else ""
    return if (depLabel.isNotBlank() && arrLabel.isNotBlank()) "$arrLabel to $depLabel"
           else if (arrLabel.isNotBlank()) arrLabel
           else ""
}

/** Get the group's collective date range from arrival/departure data. */
private fun dateRangeFor(users: List<User>): String {
    val arrivals = users.mapNotNull { it.arrivalDate?.takeIf { d -> d.isNotBlank() } }
    val departures = users.mapNotNull { it.departureDate?.takeIf { d -> d.isNotBlank() } }
    if (arrivals.isEmpty()) return ""
    val earliestArr = arrivals.min()
    val latestDep = departures.maxOrNull() ?: earliestArr
    val arrDay = try { DateUtil.dayOfWeek(earliestArr) } catch (_: Exception) { "" }
    val depDay = try { DateUtil.dayOfWeek(latestDep) } catch (_: Exception) { "" }
    return if (arrDay.isNotBlank() && depDay.isNotBlank()) "$arrDay to $depDay" else ""
}
