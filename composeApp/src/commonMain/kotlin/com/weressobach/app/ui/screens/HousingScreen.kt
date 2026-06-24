package com.weressobach.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.OpenInNew
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KingBed
import androidx.compose.material.icons.rounded.MeetingRoom
import androidx.compose.material.icons.rounded.Nightlight
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Place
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.feature.housing_admin.HousingAdminRepository
import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Housing
import com.weressobach.app.model.Room
import com.weressobach.app.model.User
import com.weressobach.app.model.Venue
import com.weressobach.app.ui.animation.StaggeredItem
import com.weressobach.app.ui.components.AppCard
import com.weressobach.app.ui.components.AppChip
import kotlinx.coroutines.launch

@Composable
fun HousingScreen(
    config: AppConfig,
    contentPadding: PaddingValues,
    repository: ConfigRepository? = null,
    isOrganizer: Boolean = false,
) {
    // Order by check-in date so the property the crew rolls into first
    // sits at the top. ISO date strings (YYYY-MM-DD) sort lexicographically
    // correctly; id is the stable tiebreaker.
    val housings = remember(config.housings) {
        config.housings.sortedWith(compareBy({ it.checkIn }, { it.id }))
    }
    val scope = rememberCoroutineScope()
    val housingRepo = remember(repository) {
        repository?.let { HousingAdminRepository(it) }
    }
    // Edit dialog state — only used when isOrganizer && repository != null.
    var editing by remember { mutableStateOf<Housing?>(null) }
    var editBusy by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }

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
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        StaggeredItem(index = 0) {
            Column {
                Text(
                    text = "Housing",
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "${housings.size} ${if (housings.size == 1) "property" else "properties"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (housings.isEmpty()) {
            StaggeredItem(index = 1) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Spacer(Modifier.height(32.dp))
                    Text(
                        text = "No housing confirmed",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Housing details will appear here when booked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        housings.forEachIndexed { index, housing ->
            StaggeredItem(index = index + 1) {
                val venue = config.venues.firstOrNull { it.id == housing.venueId }
                HousingCard(
                    housing = housing,
                    venue = venue,
                    guests = config.guests,
                    onEdit = if (isOrganizer && housingRepo != null) {
                        { editing = housing }
                    } else null,
                )
            }
        }
    }

    editing?.let { target ->
        if (repository != null) {
            // Reuse the same rich sheet the + button opens — includes the
            // Airbnb paste-and-auto-fill flow, so the host can edit by
            // pasting a fresh listing if details changed.
            com.weressobach.app.ui.components.HousingEditSheet(
                housing = target,
                config = config,
                repository = repository,
                onDismiss = { editing = null; editError = null },
                onSuccess = { editing = null },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HousingCard(
    housing: Housing,
    venue: Venue?,
    guests: List<User>,
    onEdit: (() -> Unit)? = null,
) {
    val uriHandler = LocalUriHandler.current
    var expanded by remember { mutableStateOf(false) }
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = tween(200)
    )

    val propertyName = venue?.name?.takeIf { it.isNotBlank() }
        ?: run {
            com.weressobach.app.util.MissingFieldReporter.report(
                "venue", venue?.id, "name",
            )
            null
        }
    val typeLabel = when (housing.type) {
        "hotel" -> "Hotel"
        "airbnb" -> "Airbnb"
        "house" -> "House"
        else -> housing.type?.takeIf { it.isNotBlank() }?.replaceFirstChar { it.uppercase() }
            ?: run {
                com.weressobach.app.util.MissingFieldReporter.report(
                    "housing", housing.id, "type",
                )
                null
            }
    }

    AppCard(onClick = { expanded = !expanded }) {
        Column(Modifier.padding(16.dp)) {
            // Header
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Hotel,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column {
                        if (propertyName != null) {
                            Text(
                                text = propertyName,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        if (typeLabel != null) {
                            Text(
                                text = typeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                // Organizer-only edit pencil. Sits between the title block
                // and the expand chevron so it never overlaps the property
                // name. Stops tap propagation by wrapping in IconButton —
                // tapping the card itself still toggles expand/collapse.
                if (onEdit != null) {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit housing",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Icon(
                    Icons.Outlined.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    modifier = Modifier.size(24.dp).rotate(rotation),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(Modifier.height(10.dp))

            // Check-in / check-out chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppChip(
                    label = "In: ${formatDateShort(housing.checkIn)}",
                    icon = Icons.Rounded.CalendarToday
                )
                AppChip(
                    label = "Out: ${formatDateShort(housing.checkOut)}",
                    icon = Icons.Rounded.CalendarToday
                )
                if (housing.rooms.isNotEmpty()) {
                    AppChip(
                        label = "${housing.rooms.size} ${if (housing.rooms.size == 1) "room" else "rooms"}",
                        icon = Icons.Rounded.MeetingRoom
                    )
                }
            }

            // Expanded details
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

                    // Amenity pills — inside the expanded section so the
                    // collapsed view stays compact (just name + dates).
                    // Auto-fill on the edit sheet pushes the LLM-extracted
                    // list into here as a comma-separated string, which
                    // splits back into the per-item list this renders.
                    if (housing.amenities.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            housing.amenities.forEach { amenity ->
                                AppChip(label = amenity)
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                    }

                    // Confirmation number
                    if (housing.confirmationNumber != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.ConfirmationNumber,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Confirmation: ${housing.confirmationNumber}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Address + Copy + Open in Maps
                    if (venue?.address != null) {
                        val clipboard = LocalClipboardManager.current
                        var addressCopied by remember(venue.address) { mutableStateOf(false) }
                        LaunchedEffect(addressCopied) {
                            if (addressCopied) {
                                delay(1500)
                                addressCopied = false
                            }
                        }
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Rounded.Place,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = venue.address,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(venue.address))
                                    addressCopied = true
                                },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    if (addressCopied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (addressCopied) "Copied" else "Copy address",
                                    tint = if (addressCopied) MaterialTheme.colorScheme.primary
                                           else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (venue.latitude != null && venue.longitude != null) {
                            Spacer(Modifier.height(8.dp))
                            FilledTonalButton(
                                onClick = {
                                    val mapsUrl =
                                        "https://www.google.com/maps/search/?api=1&query=${venue.latitude},${venue.longitude}"
                                    try {
                                        uriHandler.openUri(mapsUrl)
                                    } catch (_: Exception) {
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    Icons.Outlined.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    "Open in Maps",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }

                    // Amenities moved up to the always-visible row above
                    // the expanded block.

                    // Room arrangements
                    if (housing.rooms.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 0.5.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionHeader("Room Arrangements")
                        Spacer(Modifier.height(8.dp))
                        housing.rooms.forEach { room ->
                            RoomCard(room = room, guests = guests)
                            Spacer(Modifier.height(8.dp))
                        }
                    }

                    // Night-by-night occupancy
                    val nights = generateNights(housing.checkIn, housing.checkOut)
                    if (nights.isNotEmpty() && guests.isNotEmpty()) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 0.5.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionHeader("Night-by-Night")
                        Spacer(Modifier.height(6.dp))
                        nights.forEach { night ->
                            NightRow(
                                date = night,
                                housing = housing,
                                guests = guests
                            )
                        }
                    }

                    // Notes — rendered with section-heading detection so a
                    // pasted Airbnb listing reads like the original (bolded
                    // section names like "Registration Details", "House
                    // rules", "The space", etc. + body text below).
                    if (housing.notes != null) {
                        Spacer(Modifier.height(4.dp))
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant,
                            thickness = 0.5.dp
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp).padding(top = 2.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(8.dp))
                            NotesRenderer(
                                text = housing.notes,
                                excludedAmenities = housing.amenities,
                            )
                        }
                    }
                }
            }
        }
    }
}

// Matches:
//   - https://… and http://… anywhere
//   - www.…  bare URLs
//   - bare domain-style URLs with a path: airbnb.com/foo, guide.ruebarue.com/bar
// The path requirement on the third alternative is what stops us from
// matching ordinary "Vegas." or "word.com" sentence endings.
private val URL_REGEX = Regex(
    """(?:https?://\S+|www\.\S+|\b[a-zA-Z0-9][a-zA-Z0-9-]*(?:\.[a-zA-Z0-9-]+)+/\S+)""",
    RegexOption.IGNORE_CASE,
)

// Trim trailing punctuation we don't want absorbed into the link target —
// sentence-final dots, commas, closing brackets, stray quotes.
private fun trimUrlTrail(s: String): String {
    var end = s.length
    while (end > 0 && s[end - 1] in ".,;:)]}>!?\"'") end--
    return s.substring(0, end)
}

/**
 * Wraps any URLs found in [text] with [LinkAnnotation.Url] so the Text
 * composable renders them as tappable links (primary-color + underlined)
 * that open in the platform browser via the default link interaction.
 * Plain text without URLs returns unchanged.
 */
@Composable
private fun annotateUrls(text: String): AnnotatedString {
    val linkStyle = SpanStyle(
        color = MaterialTheme.colorScheme.primary,
        textDecoration = TextDecoration.Underline,
    )
    return buildAnnotatedString {
        var lastEnd = 0
        URL_REGEX.findAll(text).forEach { match ->
            val matchStart = match.range.first
            if (matchStart > lastEnd) append(text.substring(lastEnd, matchStart))
            val raw = match.value
            val cleaned = trimUrlTrail(raw)
            // Bare domains (airbnb.com/foo) need a scheme so openUri works
            // across platforms — default to https.
            val href = if (cleaned.startsWith("http", ignoreCase = true)) cleaned
                       else "https://$cleaned"
            withLink(
                LinkAnnotation.Url(
                    url = href,
                    styles = TextLinkStyles(style = linkStyle),
                )
            ) {
                append(cleaned)
            }
            // Restore any punctuation we trimmed off — it belongs to the
            // surrounding sentence, not the URL.
            val trimmedTail = raw.substring(cleaned.length)
            if (trimmedTail.isNotEmpty()) append(trimmedTail)
            lastEnd = match.range.last + 1
        }
        if (lastEnd < text.length) append(text.substring(lastEnd))
    }
}

/**
 * Renders a pasted Airbnb / hotel description as a sectioned block:
 *   - Splits on blank lines to find paragraphs.
 *   - For each paragraph, if the FIRST line looks like a section heading
 *     (short, no trailing period, followed by body text), renders it bold;
 *     the rest of the paragraph renders as a body-small block beneath.
 *   - Otherwise the paragraph renders as plain body-small text, with
 *     internal newlines preserved.
 *
 * Heading heuristic is intentionally conservative — we'd rather render a
 * heading as plain text than make a real sentence look like a heading.
 */
@Composable
private fun NotesRenderer(
    text: String,
    // Skip rendering any paragraph that's an amenity-list section when
    // those amenities are already shown as pills above. Hides the
    // duplicate "What this place offers / Scenic views / Pool view …"
    // block for housing rows that were saved before write-time dedupe
    // landed.
    excludedAmenities: List<String> = emptyList(),
) {
    // Normalize CRLF, then split into paragraphs on blank lines.
    val paragraphs = text
        .replace("\r\n", "\n")
        .split(Regex("\n{2,}"))
        .map { it.trim('\n', ' ') }
        .filter { it.isNotBlank() }

    val amenitySectionHeaders = setOf(
        "what this place offers",
        "amenities",
        "features",
        "what's included",
        "what is included",
        "inclusions",
    )
    val hasPills = excludedAmenities.isNotEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        paragraphs.forEach paragraph@{ para ->
            val lines = para.lines()
            val firstLine = lines.first()
            val firstLower = firstLine.trim().lowercase()
            // Skip the whole paragraph if its heading matches a known
            // amenity-section name and we already have pills rendering
            // those items above.
            if (hasPills) {
                val isAmenityHeader = amenitySectionHeaders.any {
                    firstLower == it ||
                        firstLower.startsWith("$it ") ||
                        firstLower.startsWith("$it:")
                }
                if (isAmenityHeader) return@paragraph
            }
            val rest = lines.drop(1).joinToString("\n").trim()
            val looksLikeHeading = rest.isNotEmpty() &&
                firstLine.length in 1..60 &&
                !firstLine.endsWith(".") &&
                !firstLine.endsWith("!") &&
                !firstLine.endsWith("?") &&
                // Avoid treating a 1-line continuation as a heading.
                !firstLine.endsWith(",") &&
                // Heuristic for sentence-y openings to skip ("are kindly
                // asked …", "Once you're approved …"). Headings tend to
                // start with capital and have a noun-phrase shape; we
                // approximate by requiring no leading lowercase-then-space.
                firstLine.first().isUpperCase()

            if (looksLikeHeading) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = annotateUrls(firstLine),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = annotateUrls(rest),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            } else {
                Text(
                    text = annotateUrls(para),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun RoomCard(room: Room, guests: List<User>) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.KingBed,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = room.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (room.bedType != null) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = room.bedType,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            if (room.guestIds.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.People,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    val names = room.guestIds.mapNotNull { gid ->
                        guests.firstOrNull { it.id == gid }
                    }.joinToString(", ") { g ->
                        g.nickname?.let { "${g.name} ($it)" } ?: g.name
                    }
                    Text(
                        text = names,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (room.notes != null) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = room.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun NightRow(date: String, housing: Housing, guests: List<User>) {
    val allGuestIds = housing.rooms.flatMap { it.guestIds }.toSet()
    val presentGuests = guests.filter { guest ->
        val guestId = guest.id
        if (guestId !in allGuestIds) return@filter false
        val arrival = guest.arrivalDate ?: return@filter false
        val departure = guest.departureDate ?: return@filter false
        // Guest stays the night if they've arrived by this date and depart after this date
        date >= arrival && date < departure
    }

    val dayLabel = dayOfWeekShort(date)
    val dateLabel = date.substringAfterLast("-").let { "May $it" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.Top
    ) {
        Row(
            modifier = Modifier.width(90.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Nightlight,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "$dayLabel $dateLabel",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(Modifier.width(8.dp))
        if (presentGuests.isEmpty()) {
            Text(
                text = "--",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                text = presentGuests.joinToString(", ") { it.name },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

private fun formatDateShort(date: String): String {
    val day = date.substringAfterLast("-").toIntOrNull() ?: return date
    val month = date.substring(5, 7).toIntOrNull() ?: return date
    val monthName = when (month) {
        1 -> "Jan"; 2 -> "Feb"; 3 -> "Mar"; 4 -> "Apr"
        5 -> "May"; 6 -> "Jun"; 7 -> "Jul"; 8 -> "Aug"
        9 -> "Sep"; 10 -> "Oct"; 11 -> "Nov"; 12 -> "Dec"
        else -> return date
    }
    return "$monthName $day"
}

private fun dayOfWeekShort(date: String): String {
    val day = date.substringAfterLast("-").toIntOrNull() ?: return ""
    return when (day) {
        26 -> "Tue"
        27 -> "Wed"
        28 -> "Thu"
        29 -> "Fri"
        30 -> "Sat"
        31 -> "Sun"
        else -> ""
    }
}

/**
 * Generate a list of night dates from checkIn (inclusive) to checkOut (exclusive).
 * Each date represents the night starting that evening.
 */
private fun generateNights(checkIn: String, checkOut: String): List<String> {
    val startDay = checkIn.substringAfterLast("-").toIntOrNull() ?: return emptyList()
    val endDay = checkOut.substringAfterLast("-").toIntOrNull() ?: return emptyList()
    val prefix = checkIn.substringBeforeLast("-")
    return (startDay until endDay).map { day ->
        "$prefix-${day.toString().padStart(2, '0')}"
    }
}
