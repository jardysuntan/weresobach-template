package com.weressobach.app.data

import com.weressobach.app.config.BridgeConfig
import com.weressobach.app.model.ParsedGolfCandidate
import com.weressobach.app.model.ParsedGolfRound
import com.weressobach.app.model.ParsedGolfTee
import com.weressobach.app.model.ParsedTripData
import com.weressobach.app.model.ParsedVenue
import com.weressobach.app.util.encodeToBase64
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * Client for the discord-claude-bridge /api/v1/extract endpoint.
 *
 * Path-B (admin) direct call: reads URL + token from [BridgeConfig] which is
 * a gitignored local file the admin fills in once. Phase-2 will swap this
 * for a call to the Supabase Edge Function `parse-trip-doc` (see
 * supabase/functions/parse-trip-doc/README.md).
 */
class BridgeClient(private val client: HttpClient) {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        // coerceInputValues substitutes defaults for fields whose value is
        // present-but-wrong-type (e.g., null where a non-null default is
        // declared). Combined with the permissive Parsed* model below,
        // this makes Gemini's occasional missing/malformed fields a
        // non-event at the deserialization layer.
        coerceInputValues = true
        explicitNulls = false
    }

    /** Result of an extraction call. */
    sealed class ExtractResult {
        data class Success(
            val data: ParsedTripData,
            val provider: String,
            val model: String,
            val warnings: List<String>,
        ) : ExtractResult()

        data class Failure(val message: String) : ExtractResult()
    }

    /**
     * Snapshot of the trip the user is adding to. When non-null, the LLM is told
     * to reuse these ids rather than invent new slugs, so re-pasting info
     * ("Yangzi's ig is @foo") updates the existing row via upsert instead of
     * creating a duplicate.
     */
    data class ExistingContext(
        val guests: List<Pair<String, String>> = emptyList(), // id, name
        val venues: List<Pair<String, String>> = emptyList(), // id, name
    ) {
        fun isEmpty(): Boolean = guests.isEmpty() && venues.isEmpty()
    }

    /**
     * Extract structured trip data from a document using the configured LLM
     * via the bridge. Raw text only — caller is responsible for PDF/markdown
     * → text conversion.
     *
     * [existing] lets the caller hand the LLM a snapshot of the current trip so
     * re-pasting partial info (e.g. just instagram handles) matches existing
     * ids and upserts cleanly instead of creating duplicates.
     */
    suspend fun extractTripData(
        docText: String,
        existing: ExistingContext? = null,
        /** Trip's own location ("Las Vegas, NV"). Forwarded to /geocode-venues
         *  as a region hint so generic venue names don't pin to wrong-country
         *  branches. Falls back to the LLM-extracted trip_meta.destination. */
        tripLocation: String? = null,
        /** Per-user identifier for the bridge's daily extract cap (5/day
         *  per creator on top of the 100/day global cap). Should be the
         *  Supabase auth user id when signed in, else the device guest id.
         *  Null means only account + global caps apply. */
        creatorId: String? = null,
    ): ExtractResult {
        if (!BridgeConfig.isConfigured()) {
            return ExtractResult.Failure(
                "Bridge not configured. Copy BridgeConfig.template.kt to BridgeConfig.kt and fill in URL + TOKEN."
            )
        }
        val schema = buildTripSchema()
        val body = buildJsonObject {
            put("text", docText)
            put("json_schema", schema)
            put("temperature", 0.1)
            if (creatorId != null) put("creator_id", creatorId)
            val existingBlock = buildExistingBlock(existing)
            put(
                "system_prompt",
                listOfNotNull(
                    "You are extracting trip-planning data from a user-provided document (itinerary, group chat export, planning doc, confirmation email, chat blurb).",
                    "Output ONLY a JSON object matching the schema. No prose, no markdown fences.",
                    "",
                    existingBlock,
                    "General rules:",
                    "- Generate stable slug-style ids (lowercase, hyphens, no spaces) when not provided.",
                    "- Use consistent ids so event.venueId matches an actual venue.id you emit, housing.venueId matches, room.guestIds match guest.id, etc.",
                    "- Dates must be ISO 8601 (YYYY-MM-DD). Times HH:MM 24h.",
                    "- If a field is not present in the document, omit it (do NOT invent data).",
                    "- Be EXHAUSTIVE — the user will edit/remove rows in a review screen. Err toward over-capturing.",
                    "",
                    "Guests: nickname = any parenthetical or quoted alt name. role = bachelor/best-man/groomsman/officiant/etc. isGolfer=true only if the doc explicitly says they'll golf. handicap is a number if stated. EXCLUDE guests the doc flags as not attending (e.g. \"(not attending bach)\", \"(out)\", \"dropped\", \"unable to attend\", \"can't make it\") — do NOT emit a guest row for them. The doc is listing them for completeness; they shouldn't appear in the crew.",
                    "",
                    "trip_meta.destination is REQUIRED and MUST be a Mapbox-friendly \"City, ST\" or \"City, Country\" string (e.g. \"Las Vegas, NV\", \"Lexington, MA\", \"Tokyo, Japan\"). If the doc only says \"Vegas\" or \"the bachelor weekend\", infer the city + state from any venue/airport mention. NEVER leave destination blank — the geocoder uses it to bias every venue lookup, so a missing destination pins random venue names to wrong-country branches.",
                    "",
                    "Venues: include EVERY named place the doc mentions — restaurants, bars, golf courses, hotels/Airbnbs, clubs, attractions. type is one of restaurant, bar, golf, hotel, attraction. address should include the city/state when the doc gives it (\"Aria Resort, Las Vegas\" not just \"Aria Resort\"); omit address entirely if not present rather than emitting a partial street-only fragment that the geocoder would resolve to the wrong city. NO duplicates: if a club has multiple courses (e.g. Revere has Concord + Lexington), emit one venue per course (\"revere-concord\", \"revere-lexington\") and DO NOT also emit a generic \"revere-golf-club\". Every venue.id MUST be referenced by at least one event, housing, or golfRound — orphan venues will be dropped.",
                    "",
                    "REFERENTIAL INTEGRITY (critical): The reverse rule is just as strict. EVERY venueId you put on an event, housing, or golfRound MUST exist as a venues[].id you also emit in the same response. If the doc says \"golf TBD\" or \"dinner downtown\" without naming the actual place, DO NOT emit that golfRound / event — drop it. The user will add it via the review screen. An orphan venueId reference is worse than a missing entity, because the importer drops the row anyway and the user loses the information that the slot exists.",
                    "",
                    "Events: one row per scheduled activity with a date. EVERY day-mentioned activity becomes an event row — restaurants, bars, brunch, club nights, sports/recreation, recovery activities (e.g. IV drips, spa), arrival/departure days. RECALL > PRECISION — the user deletes the noise in review. Aim for ALL named activities, even ones without an explicit time. title is short. description captures supporting detail (the paragraph below the line item). outfit captures any dress-code note (\"all white\", \"country club smart\", \"costume\"). anchor=true for flagship moments the group must all attend (welcome dinner, main ceremony, Saturday night). category groups related events (\"Friday\", \"Golf\", \"Dinners\").",
                    "  Walkthrough: a doc table row \"Sat May 30 (afternoon) | Supercar / Go-kart @ Speed Vegas\" → one event with date=2026-05-30, title=\"Supercar / Go-kart\", venueId=\"speed-vegas\", category=\"Saturday\". A row \"Sun May 31 (1pm) | Din Tai Fung — reserved for 6\" → one event with date=2026-05-31, startTime=\"13:00\", title=\"Din Tai Fung\", venueId=\"din-tai-fung\". A row \"Sat May 30 (AM) | Mobile IV drips at Airbnb\" → one event with date=2026-05-30, title=\"Mobile IV drips\". DO NOT fold multiple rows into one event. DO emit golf-day rows as both an event AND a golfRounds entry — the event is for the daily timeline, the golfRound is for the scorecard.",
                    "  Scan: before you finish, count distinct dates the doc references. Your events should cover EACH of those dates with at least one row. If a date has no concrete activity, emit a placeholder (e.g. title=\"Recovery day\" or \"Travel day\").",
                    "",
                    "Housings: one row per lodging. EVERY housing.venueId MUST refer to a venue.id you also emit in the `venues` array (with type=\"hotel\" for hotels, \"hotel\" for Airbnbs / rentals too — the user can rename type later). If the doc says \"Henderson Airbnb\", emit BOTH a venue row {id:\"henderson-airbnb\", name:\"Henderson Airbnb\", type:\"hotel\"} AND a housing row {venueId:\"henderson-airbnb\", checkIn:..., checkOut:...}. Housings whose venueId doesn't match a venue WILL BE DROPPED on import. amenities = bulleted amenity list if given (pool, hot tub, kitchen). rooms = individual bedroom assignments if spelled out (\"Master: Jared + Albert, Room 2: Daniel\") — each room gets an id, a display name, optional bedType, and guestIds pointing at guest.id values.",
                    "",
                    "Decisions: things the group is still voting on (\"Friday dinner: Gibsons or Bavette's?\"). Put each option in the options list.",
                    "",
                    "Contests: any side competition mentioned — \"longest drive\", \"most pars\", \"best photo\", \"closest to pin\", \"beer pong tournament\". title + short description. type=\"team\" only if explicitly team-based, else \"solo\". DO NOT extract superlatives or RPS brackets here — those are separate fields.",
                    "",
                    "Superlatives: end-of-trip voting prompts (\"Best Dressed\", \"Most Likely to Order Champagne\", \"MVP\"). question = the prompt text. Extract every one the doc mentions.",
                    "",
                    "rpsTournaments: emit ONE shell record only if the doc mentions a rock-paper-scissors or similar single-elimination bracket. participants = guest.id list if the doc names them, else empty.",
                    "",
                    "golfRounds: one row per scheduled round of golf the doc describes. THIS IS THE HEADLINE FEATURE — be exhaustive and NEVER emit null for any field listed below. id = stable slug. venueId MUST match a venues[].id you also emit (the venue is the *course*, not the club — split multi-course clubs into one venue per course, e.g. \"Revere — Concord\" and \"Revere — Lexington\"). date = ISO. teeTime = the first group's tee time HH:MM 24h (REQUIRED — if the doc says only \"morning\" infer \"08:00\", \"afternoon\" → \"14:00\"). playerIds = ALL guests playing that round. pairings = list of groups where each group is a list of guest.id — REQUIRED, default to one group containing all playerIds if the doc doesn't split them. format = REQUIRED, default \"stroke play\" if doc says nothing. dressCode = REQUIRED, default \"Collared shirt, no denim\" (the universal Vegas-course default) if doc says nothing. notes = capture extra-tee-time details, twosome/foursome info, anything the user might want.",
                    "",
                    "  ⚠️ COUNT GOLF ROUNDS BEFORE EMITTING. A round is one course-block on one day. If a single day has both an AM and a PM session at different courses (\"Thu (AM): Revere — Concord ... Thu (PM): Revere — Lexington\"), that is TWO rounds — emit two golfRounds rows with different venueIds. If the doc summary line says \"Golf: Thu (2 rounds) + Fri (1 round)\", you MUST emit exactly 3 golfRounds rows.",
                ).joinToString("\n"),
            )
        }

        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/extract") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            val raw = resp.bodyAsText()
            if (resp.status.value !in 200..299) {
                return ExtractResult.Failure("Bridge HTTP ${resp.status.value}: ${raw.take(300)}")
            }
            val obj = json.parseToJsonElement(raw).jsonObject
            val errorFlag = obj["error"]?.jsonPrimitive?.content == "true" ||
                obj["error"]?.toString() == "true"
            if (errorFlag) {
                val msg = obj["error_message"]?.jsonPrimitive?.content ?: "unknown extractor error"
                return ExtractResult.Failure(msg)
            }
            val dataObj = obj["data"]
                ?: return ExtractResult.Failure("Bridge response missing 'data' field")
            val parsed = json.decodeFromJsonElement(ParsedTripData.serializer(), dataObj)
            val extraWarnings = mutableListOf<String>()
            // Enrich venues with lat/lng via Mapbox. A geocode failure shouldn't
            // block the extract — unresolved venues just land in review with a
            // "not_found" status badge.
            // Pass trip destination as region hint so generic venue names
            // ("Din Tai Fung") don't match a branch in another country.
            // Caller-supplied wins; falls back to LLM-extracted destination.
            val tripLocationHint = tripLocation?.takeIf { it.isNotBlank() }
                ?: parsed.trip_meta?.destination?.takeIf { it.isNotBlank() }
            val enrichedVenues = geocodeVenues(parsed.venues, extraWarnings, tripLocationHint)
            val (enrichedVenuesWithGolf, enrichedRounds, golfTees) =
                enrichGolfCourses(enrichedVenues, parsed.golfRounds, extraWarnings)
            // Housing date fallback: when the LLM extracted a stay without
            // explicit checkIn/checkOut (very common — "Henderson Airbnb"
            // with no date row), fill from trip_meta start/end so the row
            // satisfies the DB's NOT NULL constraint and the host has
            // *something* to edit from in the review screen.
            val tripStart = parsed.trip_meta?.startDate
            val tripEnd = parsed.trip_meta?.endDate
            val enrichedHousings = parsed.housings.map { h ->
                h.copy(
                    checkIn = h.checkIn.ifBlank { tripStart ?: "" },
                    checkOut = h.checkOut.ifBlank { tripEnd ?: "" },
                )
            }
            val enriched = parsed.copy(
                venues = enrichedVenuesWithGolf,
                housings = enrichedHousings,
                golfRounds = enrichedRounds,
                golfTees = golfTees,
            )
            val warnings = (obj["warnings"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                ?: emptyList()
            ExtractResult.Success(
                data = enriched,
                provider = obj["provider"]?.jsonPrimitive?.content ?: "unknown",
                model = obj["model"]?.jsonPrimitive?.content ?: "unknown",
                warnings = warnings + extraWarnings,
            )
        } catch (e: Exception) {
            ExtractResult.Failure("Network/parse error: ${e.message ?: e::class.simpleName}")
        }
    }

    /**
     * Batch-resolve each venue's name+address to lat/lng via the bridge's
     * /api/v1/geocode-venues endpoint. Returns venues unchanged on failure so
     * the import flow never gets blocked — a failed geocode just means the
     * venue lands in review with [ParsedVenue.geocodeStatus] null or "error".
     */
    private suspend fun geocodeVenues(
        venues: List<ParsedVenue>,
        warningsOut: MutableList<String>,
        tripLocation: String? = null,
    ): List<ParsedVenue> {
        if (venues.isEmpty()) return venues
        val bodyVenues = venues.map { v ->
            buildJsonObject {
                put("id", v.id)
                put("name", v.name)
                if (!v.address.isNullOrBlank()) put("address", v.address)
            }
        }
        val body = buildJsonObject {
            put("venues", kotlinx.serialization.json.JsonArray(bodyVenues))
            if (!tripLocation.isNullOrBlank()) put("trip_location", tripLocation)
        }
        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/geocode-venues") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            val raw = resp.bodyAsText()
            if (resp.status.value !in 200..299) {
                warningsOut.add("Geocoding skipped (HTTP ${resp.status.value}): ${raw.take(140)}")
                return venues
            }
            val arr = json.parseToJsonElement(raw).jsonObject["results"]
                as? kotlinx.serialization.json.JsonArray
                ?: return venues
            val byId = arr.mapNotNull { el ->
                val o = el.jsonObject
                val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                id to o
            }.toMap()
            venues.map { v ->
                val r = byId[v.id] ?: return@map v
                val status = r["status"]?.jsonPrimitive?.content
                v.copy(
                    latitude = r["latitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    longitude = r["longitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    canonicalAddress = r["canonical_address"]?.jsonPrimitive?.content,
                    placeId = r["place_id"]?.jsonPrimitive?.content,
                    geocodeStatus = status,
                )
            }
        } catch (e: Exception) {
            warningsOut.add("Geocoding skipped: ${e.message ?: e::class.simpleName}")
            venues
        }
    }

    /**
     * For every golf-tagged venue (or any venue referenced by a golfRound),
     * call /api/v1/golf-course-lookup to grab canonical course data + the par/SI
     * grid. Returns enriched venues (lat/lng/canonicalAddress backfilled when
     * Mapbox missed), enriched rounds (lookupStatus + canonicalCourseName +
     * candidates filled in), and a fresh list of ParsedGolfTee rows ready for
     * commit. Failures degrade silently — the round still commits, the
     * scorecard just falls back to legacy editable par mode.
     */
    private suspend fun enrichGolfCourses(
        venues: List<ParsedVenue>,
        rounds: List<ParsedGolfRound>,
        warningsOut: MutableList<String>,
    ): Triple<List<ParsedVenue>, List<ParsedGolfRound>, List<ParsedGolfTee>> {
        // Lookup-targets: every venue id referenced by a round, plus any venue
        // whose type contains "golf" (covers the case where a doc lists the
        // course but no scheduled round).
        val targetVenueIds = (rounds.map { it.venueId } +
            venues.filter { (it.type ?: "").contains("golf", ignoreCase = true) }
                  .map { it.id }).toSet()
        val targets = venues.filter { it.id in targetVenueIds }
        if (targets.isEmpty()) return Triple(venues, rounds, emptyList())

        val courseInputs = kotlinx.serialization.json.JsonArray(targets.map { v ->
            buildJsonObject {
                put("id", v.id)
                put("name", v.name)
                if (!v.canonicalAddress.isNullOrBlank()) {
                    // canonicalAddress carries city when Mapbox resolved it.
                    val city = v.canonicalAddress.substringAfter(",", "").trim()
                        .substringBefore(",")
                    if (city.isNotBlank()) put("city", city)
                }
            }
        })
        val body = buildJsonObject { put("courses", courseInputs) }

        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/golf-course-lookup") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (resp.status.value !in 200..299) {
                warningsOut.add("Golf lookup skipped (HTTP ${resp.status.value})")
                return Triple(venues, rounds, emptyList())
            }
            val raw = resp.bodyAsText()
            val results = json.parseToJsonElement(raw).jsonObject["results"]
                as? kotlinx.serialization.json.JsonArray
                ?: return Triple(venues, rounds, emptyList())
            val byId = results.associateBy { (it as JsonObject)["id"]?.jsonPrimitive?.content ?: "" }

            // Enrich venues
            val enrichedVenues = venues.map { v ->
                val r = byId[v.id] as? JsonObject ?: return@map v
                if (r["status"]?.jsonPrimitive?.content !in setOf("ok", "ambiguous")) return@map v
                v.copy(
                    name = r["canonical_name"]?.jsonPrimitive?.content ?: v.name,
                    address = r["address"]?.jsonPrimitive?.content ?: v.address,
                    latitude = v.latitude
                        ?: r["latitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    longitude = v.longitude
                        ?: r["longitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    canonicalAddress = v.canonicalAddress
                        ?: r["address"]?.jsonPrimitive?.content,
                    type = if ((v.type ?: "") == "golf") v.type else (v.type ?: "golf"),
                )
            }

            // Enrich rounds with lookupStatus + canonical name + candidates
            val enrichedRounds = rounds.map { round ->
                val r = byId[round.venueId] as? JsonObject ?: return@map round
                val status = r["status"]?.jsonPrimitive?.content
                val canonical = r["canonical_name"]?.jsonPrimitive?.content
                val cands = (r["candidates"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { c ->
                        val obj = c as? JsonObject ?: return@mapNotNull null
                        val cid = obj["course_id"]?.jsonPrimitive?.content?.toIntOrNull()
                            ?: return@mapNotNull null
                        ParsedGolfCandidate(
                            courseId = cid,
                            canonicalName = obj["canonical_name"]?.jsonPrimitive?.content
                                ?: "(unknown)",
                            city = obj["city"]?.jsonPrimitive?.content,
                            state = obj["state"]?.jsonPrimitive?.content,
                        )
                    } ?: emptyList()
                round.copy(
                    lookupStatus = status,
                    canonicalCourseName = canonical,
                    candidates = cands,
                )
            }

            // Build one tee row per (venue, tee color) so players can pick
            // their tee at scorecard time.
            val tees = mutableListOf<ParsedGolfTee>()
            val seenTeeIds = mutableSetOf<String>()
            for (v in targets) {
                val r = byId[v.id] as? JsonObject ?: continue
                if (r["status"]?.jsonPrimitive?.content !in setOf("ok", "ambiguous")) continue
                val teeList = r["tees"] as? kotlinx.serialization.json.JsonArray ?: continue
                for (teeRaw in teeList) {
                    val tee = teeRaw as? JsonObject ?: continue
                    val color = tee["tee_name"]?.jsonPrimitive?.content ?: "Default"
                    val pars = (tee["pars"] as? kotlinx.serialization.json.JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() } ?: continue
                    val sis = (tee["stroke_indices"] as? kotlinx.serialization.json.JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() } ?: continue
                    if (pars.size != 18 || sis.size != 18) continue
                    val teeId = "tee-${v.id}-${color.lowercase()}"
                    if (!seenTeeIds.add(teeId)) continue
                    tees.add(
                        ParsedGolfTee(
                            id = teeId,
                            venueId = v.id,
                            color = color,
                            courseRating = tee["course_rating"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                            slope = tee["slope"]?.jsonPrimitive?.content?.toIntOrNull(),
                            pars = pars,
                            strokeIndices = sis,
                        )
                    )
                }
            }

            // Surface ambiguity / not-found via warnings so review screen can
            // also flag them inline.
            byId.forEach { (id, raw) ->
                val r = raw as? JsonObject ?: return@forEach
                when (r["status"]?.jsonPrimitive?.content) {
                    "ambiguous" -> warningsOut.add("Golf lookup ambiguous for venue '$id' — pick a course in review.")
                    "not_found" -> warningsOut.add("Golf lookup found no match for venue '$id'.")
                    "error" -> warningsOut.add("Golf lookup error for venue '$id': ${r["message"]?.jsonPrimitive?.content?.take(120)}")
                }
            }

            Triple(enrichedVenues, enrichedRounds, tees)
        } catch (e: Exception) {
            warningsOut.add("Golf lookup skipped: ${e.message ?: e::class.simpleName}")
            Triple(venues, rounds, emptyList())
        }
    }

    /**
     * Fetch a Google Doc's plain-text content via the public export endpoint.
     * Works only if the doc is shared "Anyone with the link" (view). No auth is sent.
     * Returns Failure with a user-actionable message on HTTP 401/403 so the UI can
     * prompt the user to change sharing.
     */
    suspend fun fetchGoogleDocText(docUrl: String): Result<String> {
        val id = extractGoogleDocId(docUrl)
            ?: return Result.failure(IllegalArgumentException(
                "Couldn't find a Google Doc id in that URL. Paste the full docs.google.com/document/d/… link."
            ))
        val exportUrl = "https://docs.google.com/document/d/$id/export?format=txt"
        return try {
            val resp = client.get(exportUrl)
            val body = resp.bodyAsText()
            when {
                resp.status.value in 200..299 -> {
                    // Strip BOM if present
                    val text = if (body.isNotEmpty() && body[0] == '\uFEFF') body.substring(1) else body
                    if (text.isBlank()) Result.failure(IllegalStateException("Google Doc was empty."))
                    else Result.success(text)
                }
                resp.status.value in listOf(401, 403, 404) -> Result.failure(IllegalStateException(
                    "Can't read that Google Doc. Share it as \"Anyone with the link → Viewer\" and try again."
                ))
                else -> Result.failure(IllegalStateException("Google responded HTTP ${resp.status.value}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** A single Mapbox autocomplete hit for the trip-creation Location field. */
    data class PlaceSuggestion(
        val name: String,
        val fullAddress: String,
        val latitude: Double? = null,
        val longitude: Double? = null,
        val placeId: String? = null,
    )

    /**
     * Forward-geocode a free-text query to up to [limit] suggestions.
     * Defaults to city/region matches; pass [types] = "poi,address,place" to
     * search venues/streets, and [proximityLat]/[proximityLng] to bias toward
     * a point (e.g. the trip's main location). Returns an empty list when the
     * query is too short or the bridge is unconfigured; never throws so the
     * caller's UI can fail open to manual text entry.
     */
    suspend fun geocodePlace(
        query: String,
        limit: Int = 5,
        proximityLat: Double? = null,
        proximityLng: Double? = null,
        types: String? = null,
    ): Result<List<PlaceSuggestion>> {
        if (!BridgeConfig.isConfigured()) {
            return Result.success(emptyList())
        }
        val trimmed = query.trim()
        if (trimmed.length < 2) return Result.success(emptyList())
        val body = buildJsonObject {
            put("query", trimmed)
            put("limit", limit)
            if (proximityLat != null && proximityLng != null) {
                put("proximity_lat", proximityLat)
                put("proximity_lng", proximityLng)
            }
            if (!types.isNullOrBlank()) put("types", types)
        }
        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/geocode-place") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            val raw = resp.bodyAsText()
            if (resp.status.value !in 200..299) {
                return Result.failure(IllegalStateException(
                    "Geocode autocomplete failed (HTTP ${resp.status.value}): ${raw.take(120)}"
                ))
            }
            val arr = json.parseToJsonElement(raw).jsonObject["suggestions"]
                as? kotlinx.serialization.json.JsonArray
                ?: return Result.success(emptyList())
            val out = arr.mapNotNull { el ->
                val o = el.jsonObject
                PlaceSuggestion(
                    name = o["name"]?.jsonPrimitive?.content.orEmpty(),
                    fullAddress = o["full_address"]?.jsonPrimitive?.content.orEmpty(),
                    latitude = o["latitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    longitude = o["longitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    placeId = o["place_id"]?.jsonPrimitive?.content,
                )
            }
            Result.success(out)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Server-side extraction of .pdf / .docx to plain text via the bridge.
     * Use [fetchGoogleDocText] for Google Docs and decode .txt/.md client-side.
     */
    suspend fun extractDocText(
        filename: String,
        bytes: ByteArray,
        creatorId: String? = null,
    ): Result<String> {
        if (!BridgeConfig.isConfigured()) {
            return Result.failure(IllegalStateException(
                "Bridge not configured. Copy BridgeConfig.template.kt to BridgeConfig.kt and fill in URL + TOKEN."
            ))
        }
        if (bytes.size > 20 * 1024 * 1024) {
            return Result.failure(IllegalArgumentException("File too large (>20 MB)."))
        }
        val body = buildJsonObject {
            put("filename", filename)
            put("base64", encodeToBase64(bytes))
            if (creatorId != null) put("creator_id", creatorId)
        }
        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/extract-doc-text") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            val raw = resp.bodyAsText()
            if (resp.status.value !in 200..299) {
                return Result.failure(IllegalStateException(
                    "Extractor HTTP ${resp.status.value}: ${raw.take(300)}"
                ))
            }
            val obj = json.parseToJsonElement(raw).jsonObject
            val text = obj["text"]?.jsonPrimitive?.content
                ?: return Result.failure(IllegalStateException("Extractor response missing 'text'"))
            if (text.isBlank()) Result.failure(IllegalStateException("The file didn't contain any extractable text."))
            else Result.success(text)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Classify a pasted Airbnb / hotel listing blurb into structured housing
     * fields. Used by the Quick Add Housing sheet's ✨ Auto-fill affordance.
     */
    data class ClassifiedHousing(
        val type: String,        // hotel | airbnb | house | rental | other
        val name: String,        // listing name (may be blank)
        val notes: String,       // 1-3 sentence summary
        val amenities: List<String>,
        val checkIn: String,     // YYYY-MM-DD or blank
        val checkOut: String,    // YYYY-MM-DD or blank
    )

    suspend fun classifyHousing(text: String): Result<ClassifiedHousing> {
        if (!BridgeConfig.isConfigured()) {
            return Result.failure(IllegalStateException(
                "Bridge not configured. Copy BridgeConfig.template.kt to BridgeConfig.kt and fill in URL + TOKEN."
            ))
        }
        val body = buildJsonObject { put("text", text) }
        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/classify-housing") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            val raw = resp.bodyAsText()
            if (resp.status.value !in 200..299) {
                return Result.failure(IllegalStateException(
                    "Classifier HTTP ${resp.status.value}: ${raw.take(300)}"
                ))
            }
            val obj = json.parseToJsonElement(raw).jsonObject
            val amenities = (obj["amenities"] as? kotlinx.serialization.json.JsonArray)
                ?.mapNotNull { it.jsonPrimitive.content.takeIf { s -> s.isNotBlank() } }
                ?: emptyList()
            Result.success(
                ClassifiedHousing(
                    type = obj["type"]?.jsonPrimitive?.content ?: "other",
                    name = obj["name"]?.jsonPrimitive?.content ?: "",
                    notes = obj["notes"]?.jsonPrimitive?.content ?: "",
                    amenities = amenities,
                    checkIn = obj["checkIn"]?.jsonPrimitive?.content ?: "",
                    checkOut = obj["checkOut"]?.jsonPrimitive?.content ?: "",
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Canonical trip-doc JSON Schema. Mirrors `supabase/functions/parse-trip-doc/index.ts`. */
    private fun buildTripSchema(): JsonObject = buildJsonObject {
        put("type", "object")
        put("properties", buildJsonObject {
            put("trip_meta", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject {
                    put("name", simpleProp("string"))
                    put("startDate", simpleProp("string", "ISO 8601 date (YYYY-MM-DD)"))
                    put("endDate", simpleProp("string", "ISO 8601 date (YYYY-MM-DD)"))
                    put("destination", simpleProp("string"))
                    put("joinCode", simpleProp("string"))
                })
            })
            put("guests", arrayOfObject {
                put("id", simpleProp("string", "slug-style unique id, lowercase"))
                put("name", simpleProp("string"))
                put("nickname", simpleProp("string"))
                put("role", simpleProp("string"))
                put("instagram", simpleProp("string"))
                put("arrivalDate", simpleProp("string"))
                put("departureDate", simpleProp("string"))
                put("isGolfer", simpleProp("boolean"))
                put("handicap", simpleProp("number"))
            })
            put("venues", arrayOfObject {
                put("id", simpleProp("string"))
                put("name", simpleProp("string"))
                put("address", simpleProp("string"))
                put("type", simpleProp("string", "restaurant, bar, golf, hotel, attraction"))
                put("url", simpleProp("string"))
                put("phone", simpleProp("string"))
            })
            put("events", arrayOfObject {
                put("id", simpleProp("string"))
                put("title", simpleProp("string"))
                put("description", simpleProp("string"))
                put("date", simpleProp("string", "ISO 8601 date"))
                put("startTime", simpleProp("string", "HH:MM 24h"))
                put("endTime", simpleProp("string", "HH:MM 24h"))
                put("venueId", simpleProp("string", "must match venue.id"))
                put("type", simpleProp("string"))
                put("category", simpleProp("string"))
                put("outfit", simpleProp("string", "dress code / theme"))
                put("anchor", simpleProp("boolean", "true for flagship must-attend events"))
            })
            put("housings", arrayOfObject {
                put("id", simpleProp("string"))
                put("venueId", simpleProp("string"))
                put("type", simpleProp("string"))
                put("checkIn", simpleProp("string"))
                put("checkOut", simpleProp("string"))
                put("confirmationNumber", simpleProp("string"))
                put("notes", simpleProp("string"))
                put("amenities", buildJsonObject {
                    put("type", "array")
                    put("items", simpleProp("string"))
                })
                put("rooms", arrayOfObject {
                    put("id", simpleProp("string"))
                    put("name", simpleProp("string"))
                    put("bedType", simpleProp("string"))
                    put("guestIds", buildJsonObject {
                        put("type", "array")
                        put("items", simpleProp("string", "must match guest.id"))
                    })
                    put("notes", simpleProp("string"))
                })
            })
            put("decisions", arrayOfObject {
                put("id", simpleProp("string"))
                put("question", simpleProp("string"))
                put("options", buildJsonObject {
                    put("type", "array")
                    put("items", simpleProp("string"))
                })
                put("deadline", simpleProp("string"))
            })
            put("contests", arrayOfObject {
                put("id", simpleProp("string"))
                put("title", simpleProp("string"))
                put("description", simpleProp("string"))
                put("type", simpleProp("string", "solo or team"))
            })
            put("superlatives", arrayOfObject {
                put("id", simpleProp("string"))
                put("question", simpleProp("string"))
            })
            put("rpsTournaments", arrayOfObject {
                put("id", simpleProp("string"))
                put("participants", buildJsonObject {
                    put("type", "array")
                    put("items", simpleProp("string", "must match guest.id"))
                })
            })
            put("golfRounds", arrayOfObject {
                put("id", simpleProp("string", "stable slug like 'gr-revere-concord'"))
                put("venueId", simpleProp("string", "must match a venues[].id"))
                put("date", simpleProp("string", "ISO 8601 date"))
                put("teeTime", simpleProp("string", "first group tee time, HH:MM 24h"))
                put("format", simpleProp("string", "scramble, stroke play, best ball, etc."))
                put("notes", simpleProp("string"))
                put("dressCode", simpleProp("string"))
                put("playerIds", buildJsonObject {
                    put("type", "array")
                    put("items", simpleProp("string", "must match guest.id"))
                })
                put("pairings", buildJsonObject {
                    put("type", "array")
                    put("items", buildJsonObject {
                        put("type", "array")
                        put("items", simpleProp("string", "must match guest.id"))
                    })
                })
            })
        })
    }

    /**
     * Formats existing guests + venues into a system-prompt paragraph that
     * tells the LLM to reuse those ids. Returns null when the trip is empty
     * (first-time import) so the prompt stays minimal.
     */
    private fun buildExistingBlock(existing: ExistingContext?): String? {
        if (existing == null || existing.isEmpty()) return null
        val lines = mutableListOf<String>()
        lines += "EXISTING TRIP — this is an ADDITIVE update, not a fresh import."
        lines += "Reuse the ids below when the document mentions those guests or venues by name (even a loose nickname match). Only mint a new id for a genuinely new person or place."
        lines += "It is OK to emit a partial row for an existing entity (e.g. just id + name + the one new field). The commit step upserts — unmentioned fields are preserved."
        if (existing.guests.isNotEmpty()) {
            lines += "Existing guests: " + existing.guests.joinToString(", ") { (id, name) -> "$id=$name" }
        }
        if (existing.venues.isNotEmpty()) {
            lines += "Existing venues: " + existing.venues.joinToString(", ") { (id, name) -> "$id=$name" }
        }
        lines += ""
        return lines.joinToString("\n")
    }

    private fun simpleProp(type: String, description: String? = null): JsonObject = buildJsonObject {
        put("type", type)
        if (description != null) put("description", description)
    }

    private fun arrayOfObject(properties: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit): JsonObject =
        buildJsonObject {
            put("type", "array")
            put("items", buildJsonObject {
                put("type", "object")
                put("properties", buildJsonObject(properties))
            })
        }

    // ──────────────────────────────────────────────────────────────────────
    // Single-course lookup for the admin "Add course" flow.
    //
    // Wraps /api/v1/golf-course-lookup so the Golf editor can fetch canonical
    // course data + tees the same way the AI import path does. The shared
    // backend endpoint already does the search/ranking; this just unpacks
    // one result into a strongly-typed sealed class.
    // ──────────────────────────────────────────────────────────────────────

    data class GolfLookupTee(
        val color: String,
        val courseRating: Double?,
        val slope: Int?,
        val pars: List<Int>,
        val strokeIndices: List<Int>,
    )

    data class GolfLookupCandidate(
        val courseId: Int,
        val canonicalName: String,
        val city: String?,
        val state: String?,
    )

    sealed class GolfLookupResult {
        data class Found(
            val canonicalName: String,
            val address: String?,
            val latitude: Double?,
            val longitude: Double?,
            val tees: List<GolfLookupTee>,
            /** When the bridge marks the result `ambiguous` the best match is
             *  still returned but these alternatives are surfaced so the host
             *  can override before committing. Empty when the match was clean. */
            val alternatives: List<GolfLookupCandidate>,
        ) : GolfLookupResult()
        data class NotFound(val candidates: List<GolfLookupCandidate>) : GolfLookupResult()
        data class Error(val message: String) : GolfLookupResult()
    }

    suspend fun lookupGolfCourse(name: String, city: String?): GolfLookupResult {
        if (name.isBlank()) return GolfLookupResult.Error("Course name is required.")
        val coursePayload = buildJsonObject {
            put("id", "admin-lookup")
            put("name", name.trim())
            if (!city.isNullOrBlank()) put("city", city.trim())
        }
        val body = buildJsonObject {
            put("courses", kotlinx.serialization.json.JsonArray(listOf(coursePayload)))
        }
        return try {
            val resp = client.post("${BridgeConfig.URL}/api/v1/golf-course-lookup") {
                header("Authorization", "Bearer ${BridgeConfig.TOKEN}")
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
            if (resp.status.value !in 200..299) {
                return GolfLookupResult.Error("Lookup failed (HTTP ${resp.status.value}).")
            }
            val results = json.parseToJsonElement(resp.bodyAsText()).jsonObject["results"]
                as? kotlinx.serialization.json.JsonArray
                ?: return GolfLookupResult.Error("Bridge returned no results.")
            val first = results.firstOrNull() as? JsonObject
                ?: return GolfLookupResult.NotFound(emptyList())
            parseLookupResult(first)
        } catch (e: Exception) {
            GolfLookupResult.Error(e.message ?: "Lookup failed.")
        }
    }

    private fun parseLookupResult(obj: JsonObject): GolfLookupResult {
        val candidates = (obj["candidates"] as? kotlinx.serialization.json.JsonArray)
            ?.mapNotNull { c ->
                val co = c as? JsonObject ?: return@mapNotNull null
                val cid = co["course_id"]?.jsonPrimitive?.content?.toIntOrNull()
                    ?: return@mapNotNull null
                GolfLookupCandidate(
                    courseId = cid,
                    canonicalName = co["canonical_name"]?.jsonPrimitive?.content ?: "(unknown)",
                    city = co["city"]?.jsonPrimitive?.content,
                    state = co["state"]?.jsonPrimitive?.content,
                )
            } ?: emptyList()
        return when (obj["status"]?.jsonPrimitive?.content) {
            "ok", "ambiguous" -> {
                val tees = (obj["tees"] as? kotlinx.serialization.json.JsonArray)
                    ?.mapNotNull { t ->
                        val to = t as? JsonObject ?: return@mapNotNull null
                        val pars = (to["pars"] as? kotlinx.serialization.json.JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() } ?: return@mapNotNull null
                        val sis = (to["stroke_indices"] as? kotlinx.serialization.json.JsonArray)
                            ?.mapNotNull { it.jsonPrimitive.content.toIntOrNull() } ?: return@mapNotNull null
                        if (pars.size != 18 || sis.size != 18) return@mapNotNull null
                        GolfLookupTee(
                            color = to["tee_name"]?.jsonPrimitive?.content ?: "Default",
                            courseRating = to["course_rating"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                            slope = to["slope"]?.jsonPrimitive?.content?.toIntOrNull(),
                            pars = pars,
                            strokeIndices = sis,
                        )
                    } ?: emptyList()
                GolfLookupResult.Found(
                    canonicalName = obj["canonical_name"]?.jsonPrimitive?.content
                        ?: return GolfLookupResult.Error("Lookup returned no canonical name."),
                    address = obj["address"]?.jsonPrimitive?.content,
                    latitude = obj["latitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    longitude = obj["longitude"]?.jsonPrimitive?.content?.toDoubleOrNull(),
                    tees = tees,
                    alternatives = candidates,
                )
            }
            "not_found" -> GolfLookupResult.NotFound(candidates)
            "error" -> GolfLookupResult.Error(
                obj["message"]?.jsonPrimitive?.content ?: "Lookup error."
            )
            else -> GolfLookupResult.Error("Unknown status.")
        }
    }

    companion object {
        // Accepts any docs.google.com/document/d/<ID>/... or an edit link with /edit hash
        private val DOC_ID_REGEX = Regex("/document/d/([a-zA-Z0-9_-]{20,})")

        internal fun extractGoogleDocId(url: String): String? {
            val m = DOC_ID_REGEX.find(url) ?: return null
            return m.groupValues[1]
        }
    }
}
