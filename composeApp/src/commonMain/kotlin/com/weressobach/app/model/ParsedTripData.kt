package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Shape of the `parsed` field returned by the bridge's /api/v1/extract
 * endpoint for the trip-doc schema. All fields optional so the LLM can emit
 * partials.
 *
 * Lenient-by-default: every field is either nullable or has a safe default,
 * including the historically-"required" ones (id, name, title, question,
 * etc.). kotlinx-serialization with `coerceInputValues = true` lets Gemini
 * occasionally omit a field without throwing — we just see an empty string
 * downstream, which the ImportCommitter filters out before it hits the DB.
 *
 * This is what makes the import "self-healing" at the deserialization
 * layer: a malformed LLM payload no longer kills the whole import; bad
 * rows just get dropped, good rows survive.
 */
@Serializable
data class ParsedTripData(
    val trip_meta: ParsedTripMeta? = null,
    val guests: List<ParsedGuest> = emptyList(),
    val venues: List<ParsedVenue> = emptyList(),
    val events: List<ParsedEvent> = emptyList(),
    val housings: List<ParsedHousing> = emptyList(),
    val decisions: List<ParsedDecision> = emptyList(),
    val contests: List<ParsedContest> = emptyList(),
    val superlatives: List<ParsedSuperlative> = emptyList(),
    val rpsTournaments: List<ParsedRpsTournament> = emptyList(),
    val golfRounds: List<ParsedGolfRound> = emptyList(),
    /** Tees resolved by the bridge's /golf-course-lookup. One entry per
     *  unique venueId from extracted golfRounds. Empty when lookup failed
     *  or the LLM didn't extract any rounds. */
    val golfTees: List<ParsedGolfTee> = emptyList(),
)

@Serializable
data class ParsedTripMeta(
    val name: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val destination: String? = null,
    val joinCode: String? = null,
)

@Serializable
data class ParsedGuest(
    val id: String = "",
    val name: String = "",
    val nickname: String? = null,
    val role: String? = null,
    val instagram: String? = null,
    val arrivalDate: String? = null,
    val departureDate: String? = null,
    val isGolfer: Boolean? = null,
    val handicap: Double? = null,
)

@Serializable
data class ParsedVenue(
    val id: String = "",
    val name: String = "",
    val address: String? = null,
    val type: String? = null,
    val url: String? = null,
    val phone: String? = null,
    // Geocoding fields — populated by the bridge's /geocode-venues step after
    // the LLM extract. `geocodeStatus` is one of "ok" | "not_found" | "error" |
    // "skipped" | null (null = not attempted yet).
    val latitude: Double? = null,
    val longitude: Double? = null,
    val canonicalAddress: String? = null,
    val placeId: String? = null,
    val geocodeStatus: String? = null,
)

@Serializable
data class ParsedEvent(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    val date: String = "",
    val startTime: String? = null,
    val endTime: String? = null,
    val venueId: String? = null,
    val type: String? = null,
    val category: String? = null,
    /** Dress code / outfit theme, e.g. "all white", "black tie". */
    val outfit: String? = null,
    /** True for must-attend flagship moments (welcome dinner, main ceremony). */
    val anchor: Boolean? = null,
)

@Serializable
data class ParsedHousing(
    val id: String = "",
    val venueId: String = "",
    val type: String? = null,
    val checkIn: String = "",
    val checkOut: String = "",
    val confirmationNumber: String? = null,
    val notes: String? = null,
    val amenities: List<String> = emptyList(),
    val rooms: List<ParsedRoom> = emptyList(),
)

@Serializable
data class ParsedRoom(
    val id: String = "",
    val name: String = "",
    val bedType: String? = null,
    val guestIds: List<String> = emptyList(),
    val notes: String? = null,
)

@Serializable
data class ParsedDecision(
    val id: String = "",
    val question: String = "",
    val options: List<String> = emptyList(),
    val deadline: String? = null,
)

/**
 * Side-contest run over the trip (longest drive, most pars, etc.).
 * Maps to supabase `contests` table. Committer fills type="solo", status="active",
 * empty points map, blank createdAt — organizer sets createdBy + finalizes later.
 */
@Serializable
data class ParsedContest(
    val id: String = "",
    val title: String = "",
    val description: String? = null,
    /** "solo" | "team" — default solo if unspecified. */
    val type: String? = null,
)

/**
 * Superlative voting prompt ("Best Dressed", "Most Likely to …").
 * Committer writes votingOpen=false, empty votes — organizer opens voting later.
 */
@Serializable
data class ParsedSuperlative(
    val id: String = "",
    val question: String = "",
)

/**
 * Shell RPS tournament record. Doc mention is usually "we'll run an RPS bracket";
 * we seed participants as an empty list (or all guests — organizer edits) and
 * status="not_started".
 */
@Serializable
data class ParsedRpsTournament(
    val id: String = "",
    /** Guest IDs the doc names as participants. Empty = all guests (organizer decides). */
    val participants: List<String> = emptyList(),
)

/**
 * One scheduled round of golf extracted from the doc. Maps to supabase
 * `golf_rounds`. The committer fills checklist=[], pairings=[playerIds], and
 * uses the first tee resolved by the lookup as the default `playerTees`.
 */
@Serializable
data class ParsedGolfRound(
    val id: String = "",
    /** The id of the venue we'll bind this round to. The LLM emits a stable
     *  slug like "revere-concord" matching ParsedVenue.id. */
    val venueId: String = "",
    val date: String = "",
    /** First-group tee time, HH:MM 24h. Additional groups with later tee
     *  times go in `notes` until we promote them to first-class data. */
    val teeTime: String? = null,
    /** Display-only format string e.g. "scramble", "stroke play", "best ball". */
    val format: String? = null,
    val notes: String? = null,
    val dressCode: String? = null,
    /** Guest ids playing this round (across all groups). Subset of the trip
     *  guest list. */
    val playerIds: List<String> = emptyList(),
    /** Optional sub-grouping when the doc spells out who tees off together.
     *  Each inner list is one group of guest ids. */
    val pairings: List<List<String>> = emptyList(),
    /** Optional canonical course name from golfcourseapi when the bridge
     *  resolved it. Lets review screen show "matched to: Revere — Concord". */
    val canonicalCourseName: String? = null,
    /** "ok" | "ambiguous" | "not_found" | "error" | null (not attempted). */
    val lookupStatus: String? = null,
    /** When `lookupStatus == "ambiguous"`, top-3 candidate clubs the user can
     *  pick between in the review screen. */
    val candidates: List<ParsedGolfCandidate> = emptyList(),
)

@Serializable
data class ParsedGolfCandidate(
    val courseId: Int = 0,
    val canonicalName: String = "",
    val city: String? = null,
    val state: String? = null,
)

/**
 * One playable tee box for a course, hydrated from golfcourseapi.com.
 * Committer writes one row to `golf_tees`. par1..par18 + si1..si18 are
 * unwrapped into the schema's flat columns at commit time.
 */
@Serializable
data class ParsedGolfTee(
    val id: String = "",
    /** Matches ParsedGolfRound.venueId / ParsedVenue.id. */
    val venueId: String = "",
    val color: String = "",
    val courseRating: Double? = null,
    val slope: Int? = null,
    /** Length 18, in hole order. */
    val pars: List<Int> = emptyList(),
    /** Length 18, in hole order. Stroke index — golf API calls this "handicap". */
    val strokeIndices: List<Int> = emptyList(),
)
