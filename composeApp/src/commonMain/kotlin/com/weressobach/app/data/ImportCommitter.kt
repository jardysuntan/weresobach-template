package com.weressobach.app.data

import com.weressobach.app.model.GolfGameMode
import com.weressobach.app.model.ParsedContest
import com.weressobach.app.model.ParsedGolfRound
import com.weressobach.app.model.ParsedGolfTee
import com.weressobach.app.model.ParsedGuest
import com.weressobach.app.model.ParsedVenue
import com.weressobach.app.model.ParsedEvent
import com.weressobach.app.model.ParsedHousing
import com.weressobach.app.model.ParsedRoom
import com.weressobach.app.model.ParsedRpsTournament
import com.weressobach.app.model.ParsedSuperlative
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * Writes user-approved rows from the import-review screen to Supabase.
 * Uses anon-key upsert semantics matching the patterns in [ConfigRepository].
 *
 * Each table write is independent: returns per-table counts so the review UI
 * can report "12 guests added, 8 venues added, 1 event failed".
 */
class ImportCommitter(private val client: HttpClient) {

    data class Report(
        val guests: TableResult = TableResult(),
        val venues: TableResult = TableResult(),
        val events: TableResult = TableResult(),
        val housings: TableResult = TableResult(),
        val contests: TableResult = TableResult(),
        val superlatives: TableResult = TableResult(),
        val rpsTournaments: TableResult = TableResult(),
        val golfRounds: TableResult = TableResult(),
        val golfTees: TableResult = TableResult(),
    ) {
        fun total(): Int = guests.succeeded + venues.succeeded + events.succeeded +
            housings.succeeded + contests.succeeded + superlatives.succeeded +
            rpsTournaments.succeeded + golfRounds.succeeded + golfTees.succeeded
        fun errors(): List<String> = guests.errors + venues.errors + events.errors +
            housings.errors + contests.errors + superlatives.errors + rpsTournaments.errors +
            golfRounds.errors + golfTees.errors
    }

    data class TableResult(val succeeded: Int = 0, val errors: List<String> = emptyList())

    private val supabaseUrl = SupabaseConfig.URL
    private val anonKey = SupabaseConfig.ANON_KEY

    suspend fun commit(
        tripId: String,
        guests: List<ParsedGuest>,
        venues: List<ParsedVenue>,
        events: List<ParsedEvent>,
        housings: List<ParsedHousing>,
        contests: List<ParsedContest> = emptyList(),
        superlatives: List<ParsedSuperlative> = emptyList(),
        rpsTournaments: List<ParsedRpsTournament> = emptyList(),
        golfRounds: List<ParsedGolfRound> = emptyList(),
        golfTees: List<ParsedGolfTee> = emptyList(),
    ): Report {
        // Order matters: venues must exist before events/housings/golf_rounds
        // reference them; golf_tees also FK on venue.

        // Per-trip ID scoping. The Supabase schema uses GLOBAL primary keys
        // for venues/guests/events/etc — `id text primary key` with no per-
        // trip uniqueness. The LLM happily emits the same slug ("reflection-
        // bay") for every doc it sees, which collides across trips and
        // silently merges into the wrong tripId via Prefer: merge-duplicates.
        // Result: round commit succeeds (it references reflection-bay), but
        // the venue row for THIS trip never appears, and the round renders
        // "Course details pending" because no venue with this tripId exists.
        // Fix: prefix every emitted id with a 8-char chunk of the tripId.
        // FK references in the same payload are rewritten to match.
        val tripPrefix = tripId.take(8)
        fun scoped(rawId: String?): String? =
            if (rawId.isNullOrBlank()) rawId else "$tripPrefix:$rawId"

        // Self-healing filter pass: drop rows the LLM emitted without
        // their essential fields (Gemini occasionally omits a title /
        // question / date). Parsed* models default these to "" so the
        // deserializer survives — we drop the empties here so they
        // never hit the DB as half-rows. The user sees a clean trip
        // instead of a serialization error.
        val cleanVenuesIn = venues.filter { it.name.isNotBlank() }
        val cleanGuestsIn = guests.filter { it.name.isNotBlank() }
        val cleanEventsIn = events.filter { it.title.isNotBlank() && it.date.isNotBlank() }
        // Housings: only require a venueId. checkIn/checkOut often missing
        // when the doc just says "Henderson Airbnb" without spelling out
        // dates — we'd rather show the housing row with blank dates (host
        // edits in review) than drop it entirely.
        val cleanHousingsIn = housings.filter { it.venueId.isNotBlank() }
        val cleanContestsIn = contests.filter { it.title.isNotBlank() }
        val cleanSuperlativesIn = superlatives.filter { it.question.isNotBlank() }
        val cleanGolfRoundsIn = golfRounds.filter { it.venueId.isNotBlank() && it.date.isNotBlank() }
        val cleanGolfTeesIn = golfTees.filter { it.venueId.isNotBlank() && it.color.isNotBlank() }

        val scopedVenues = cleanVenuesIn.map { v -> v.copy(id = scoped(v.id) ?: v.id) }
        val scopedGuests = cleanGuestsIn.map { g -> g.copy(id = scoped(g.id) ?: g.id) }
        val scopedEvents = cleanEventsIn.map { e -> e.copy(
            id = scoped(e.id) ?: e.id,
            venueId = scoped(e.venueId),
        ) }
        val scopedHousings = cleanHousingsIn.map { h -> h.copy(
            id = scoped(h.id) ?: h.id,
            venueId = scoped(h.venueId) ?: h.venueId,
            rooms = h.rooms.map { r -> r.copy(
                id = scoped(r.id) ?: r.id,
                guestIds = r.guestIds.mapNotNull { scoped(it) },
            ) },
        ) }
        val scopedContests = cleanContestsIn.map { c -> c.copy(id = scoped(c.id) ?: c.id) }
        val scopedSuperlatives = cleanSuperlativesIn.map { s -> s.copy(id = scoped(s.id) ?: s.id) }
        val scopedRps = rpsTournaments.map { r -> r.copy(
            id = scoped(r.id) ?: r.id,
            participants = r.participants.mapNotNull { scoped(it) },
        ) }
        val scopedGolfRounds = cleanGolfRoundsIn.map { r -> r.copy(
            id = scoped(r.id) ?: r.id,
            venueId = scoped(r.venueId) ?: r.venueId,
            playerIds = r.playerIds.mapNotNull { scoped(it) },
            pairings = r.pairings.map { g -> g.mapNotNull { scoped(it) } },
        ) }
        val scopedGolfTees = cleanGolfTeesIn.map { t -> t.copy(
            id = scoped(t.id) ?: t.id,
            venueId = scoped(t.venueId) ?: t.venueId,
        ) }

        // Defensive filter: drop rows whose FK references didn't survive
        // scoping (e.g. an event pointing at a venue we didn't emit at all).
        val guestIds: Set<String> = scopedGuests.map { it.id }.toSet()
        val cleanEvents = scopedEvents.filter {
            it.venueId.isNullOrBlank() || it.venueId in scopedVenues.map { v -> v.id }.toSet()
        }
        // Housing rescue: instead of silently dropping a housing whose
        // venueId doesn't match (Gemini sometimes hallucinates a hotel
        // venueId without also emitting the venue), auto-emit a
        // placeholder venue so the housing survives. The user can
        // rename / address-correct via the Venues editor.
        val initialVenueIds = scopedVenues.map { it.id }.toSet()
        val orphanHousings = scopedHousings.filter {
            it.venueId.isNotBlank() && it.venueId !in initialVenueIds
        }
        val rescuedVenues = orphanHousings.map { h ->
            com.weressobach.app.model.ParsedVenue(
                id = h.venueId,
                name = h.venueId
                    .replace("-", " ")
                    .replace("_", " ")
                    .split(" ")
                    .joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
                    .ifBlank { "Housing" },
                type = "hotel",
                address = null,
            )
        }.distinctBy { it.id }
        val mergedVenues = scopedVenues + rescuedVenues
        val venueIds: Set<String> = mergedVenues.map { it.id }.toSet()
        // After the rescue, every housing.venueId either matches an
        // original venue or a freshly-minted placeholder. The filter
        // is now belt-and-suspenders for genuinely-empty venueIds.
        val cleanHousings = scopedHousings.filter { it.venueId.isNotBlank() && it.venueId in venueIds }
        val cleanGolfRounds = scopedGolfRounds.filter { it.venueId in venueIds }
            .map { r ->
                val cleanPlayers = r.playerIds.filter { it in guestIds }
                val cleanPairings = r.pairings
                    .map { group -> group.filter { it in guestIds } }
                    .filter { it.isNotEmpty() }
                r.copy(
                    playerIds = cleanPlayers,
                    // Synthetic defaults — UI never renders null in these slots,
                    // so we'd rather show a friendly placeholder than a blank.
                    pairings = if (cleanPairings.isEmpty() && cleanPlayers.isNotEmpty())
                        listOf(cleanPlayers) else cleanPairings,
                    teeTime = r.teeTime?.takeIf { it.isNotBlank() } ?: "08:00",
                    format = r.format?.takeIf { it.isNotBlank() } ?: "stroke play",
                    dressCode = r.dressCode?.takeIf { it.isNotBlank() } ?: "Collared shirt, no denim",
                )
            }
        val cleanGolfTees = scopedGolfTees.filter { it.venueId in venueIds }

        val venueResult = postEach("venues", mergedVenues) { venueJson(tripId, it) }
        val guestResult = postEach("guests", scopedGuests) { guestJson(tripId, it) }
        val eventResult = postEach("events", cleanEvents) { eventJson(tripId, it) }
        val housingResult = postEach("housings", cleanHousings) { housingJson(tripId, it) }
        val contestResult = postEach("contests", scopedContests) { contestJson(tripId, it) }
        val superlativeResult = postEach("superlatives", scopedSuperlatives) { superlativeJson(tripId, it) }
        val rpsResult = postEach("rps_tournaments", scopedRps) { rpsJson(tripId, it) }
        val golfRoundResult = postEach("golf_rounds", cleanGolfRounds) { golfRoundJson(tripId, it) }
        val golfTeeResult = postEach("golf_tees", cleanGolfTees) { golfTeeJson(tripId, it) }
        return Report(
            guests = guestResult,
            venues = venueResult,
            events = eventResult,
            housings = housingResult,
            contests = contestResult,
            superlatives = superlativeResult,
            rpsTournaments = rpsResult,
            golfRounds = golfRoundResult,
            golfTees = golfTeeResult,
        )
    }

    private suspend fun <T> postEach(table: String, items: List<T>, toJson: (T) -> String): TableResult {
        if (items.isEmpty()) return TableResult()
        var ok = 0
        val errs = mutableListOf<String>()
        for (item in items) {
            try {
                val resp = client.post("$supabaseUrl/rest/v1/$table") {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $anonKey")
                    header("Prefer", "resolution=merge-duplicates")
                    contentType(ContentType.Application.Json)
                    setBody(toJson(item))
                }
                if (resp.status.value in 200..299) ok++
                else errs.add("$table ${resp.status.value}: ${resp.bodyAsText().take(120)}")
            } catch (e: Exception) {
                errs.add("$table exception: ${e.message ?: e::class.simpleName}")
            }
        }
        return TableResult(ok, errs)
    }

    private suspend fun patchTripFlag(tripId: String, column: String, value: Boolean) {
        try {
            client.patch("$supabaseUrl/rest/v1/trips?id=eq.${esc(tripId)}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("{\"$column\":$value}")
            }
        } catch (_: Exception) {
            // Best-effort — a stuck flag is easy for the organizer to fix in the Games editor.
        }
    }

    // ── JSON builders (keyed to supabase/schema.sql column names) ───────────

    private fun esc(s: String?): String = (s ?: "").replace("\\", "\\\\").replace("\"", "\\\"")
    private fun strField(name: String, value: String?): String? =
        if (value == null || value.isBlank()) null else "\"$name\":\"${esc(value)}\""
    private fun numField(name: String, value: Double?): String? =
        if (value == null) null else "\"$name\":$value"
    private fun boolField(name: String, value: Boolean?): String? =
        if (value == null) null else "\"$name\":$value"

    private fun obj(vararg pieces: String?): String =
        "{" + pieces.filterNotNull().joinToString(",") + "}"

    private fun jsonStringArray(values: List<String>): String =
        values.joinToString(",", "[", "]") { "\"${esc(it)}\"" }

    private fun roomJson(r: ParsedRoom): String = obj(
        "\"id\":\"${esc(r.id)}\"",
        "\"name\":\"${esc(r.name)}\"",
        strField("bedType", r.bedType),
        "\"guestIds\":${jsonStringArray(r.guestIds)}",
        strField("notes", r.notes),
    )

    private fun guestJson(tripId: String, g: ParsedGuest): String = obj(
        "\"id\":\"${esc(g.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"name\":\"${esc(g.name)}\"",
        strField("nickname", g.nickname),
        strField("role", g.role),
        strField("instagram", g.instagram),
        strField("arrivalDate", g.arrivalDate),
        strField("departureDate", g.departureDate),
        boolField("isGolfer", g.isGolfer),
        numField("handicap", g.handicap),
    )

    private fun venueJson(tripId: String, v: ParsedVenue): String = obj(
        "\"id\":\"${esc(v.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"name\":\"${esc(v.name)}\"",
        // Prefer Mapbox's canonical address over whatever the LLM emitted —
        // the user edits it in review if they disagree.
        strField("address", v.canonicalAddress ?: v.address),
        strField("type", v.type),
        strField("url", v.url),
        strField("phone", v.phone),
        numField("latitude", v.latitude),
        numField("longitude", v.longitude),
    )

    private fun eventJson(tripId: String, e: ParsedEvent): String = obj(
        "\"id\":\"${esc(e.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"title\":\"${esc(e.title)}\"",
        "\"date\":\"${esc(e.date)}\"",
        strField("description", e.description),
        strField("startTime", e.startTime),
        strField("endTime", e.endTime),
        strField("venueId", e.venueId),
        strField("type", e.type),
        strField("category", e.category),
        strField("outfit", e.outfit),
        boolField("anchor", e.anchor),
    )

    private fun housingJson(tripId: String, h: ParsedHousing): String = obj(
        "\"id\":\"${esc(h.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"venueId\":\"${esc(h.venueId)}\"",
        "\"checkIn\":\"${esc(h.checkIn)}\"",
        "\"checkOut\":\"${esc(h.checkOut)}\"",
        strField("type", h.type),
        strField("confirmationNumber", h.confirmationNumber),
        strField("notes", h.notes),
        if (h.amenities.isEmpty()) null else "\"amenities\":${jsonStringArray(h.amenities)}",
        if (h.rooms.isEmpty()) null
        else "\"rooms\":[${h.rooms.joinToString(",") { roomJson(it) }}]",
    )

    private fun contestJson(tripId: String, c: ParsedContest): String = obj(
        "\"id\":\"${esc(c.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"title\":\"${esc(c.title)}\"",
        strField("description", c.description),
        "\"type\":\"${esc(c.type?.takeIf { it == "team" } ?: "solo")}\"",
        "\"status\":\"active\"",
        "\"points\":{}",
        "\"createdAt\":\"\"",
    )

    private fun superlativeJson(tripId: String, s: ParsedSuperlative): String = obj(
        "\"id\":\"${esc(s.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"question\":\"${esc(s.question)}\"",
        "\"votingOpen\":false",
        "\"votes\":{}",
    )

    private fun rpsJson(tripId: String, r: ParsedRpsTournament): String = obj(
        "\"id\":\"${esc(r.id)}\"",
        "\"tripId\":\"${esc(tripId)}\"",
        "\"participants\":${jsonStringArray(r.participants)}",
        "\"rounds\":[]",
        "\"status\":\"not_started\"",
    )

    private fun golfRoundJson(tripId: String, r: ParsedGolfRound): String {
        // pairings: list of lists of guest ids — JSON-encode as nested array.
        val pairingsJson = if (r.pairings.isEmpty()) "[]"
        else "[" + r.pairings.joinToString(",") { jsonStringArray(it) } + "]"
        // Derive gameMode from the free-text format ("Scramble" → "scramble").
        // Only emit when non-default so import still works against a DB
        // without migration 008 — the DB default fills stroke_play in.
        val gameMode = GolfGameMode.parse(r.format).storage
        val pieces = mutableListOf(
            "\"id\":\"${esc(r.id)}\"",
            "\"tripId\":\"${esc(tripId)}\"",
            "\"venueId\":\"${esc(r.venueId)}\"",
            "\"date\":\"${esc(r.date)}\"",
            strField("teeTime", r.teeTime),
            "\"playerIds\":${jsonStringArray(r.playerIds)}",
            strField("format", r.format),
            strField("notes", r.notes),
            strField("dressCode", r.dressCode),
            "\"pairings\":$pairingsJson",
            "\"checklist\":[]",
        )
        if (gameMode != "stroke_play") {
            pieces.add("\"gameMode\":\"$gameMode\"")
        }
        return obj(*pieces.toTypedArray())
    }

    private fun golfTeeJson(tripId: String, t: ParsedGolfTee): String {
        // Schema flattens 18 holes into par1..par18 + si1..si18 columns.
        val parFields = t.pars.mapIndexed { i, p -> "\"par${i + 1}\":$p" }
        val siFields = t.strokeIndices.mapIndexed { i, s -> "\"si${i + 1}\":$s" }
        val pieces = mutableListOf(
            "\"id\":\"${esc(t.id)}\"",
            "\"tripId\":\"${esc(tripId)}\"",
            "\"venueId\":\"${esc(t.venueId)}\"",
            "\"color\":\"${esc(t.color)}\"",
        )
        t.courseRating?.let { pieces.add("\"courseRating\":$it") }
        t.slope?.let { pieces.add("\"slope\":$it") }
        pieces.addAll(parFields)
        pieces.addAll(siFields)
        return obj(*pieces.toTypedArray())
    }
}
