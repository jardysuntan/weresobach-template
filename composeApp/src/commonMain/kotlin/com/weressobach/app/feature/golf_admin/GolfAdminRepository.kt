package com.weressobach.app.feature.golf_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.GolfRound
import com.weressobach.app.model.Venue
import com.weressobach.app.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlin.random.Random

/**
 * Repository for Golf Editor mutations — venues (courses), rounds, and pairings.
 *
 * Writes go straight to Supabase REST. After each mutation we trigger
 * [ConfigRepository.loadTrip] so the in-memory [AppConfig] refreshes
 * immediately (the realtime subscription will also pick changes up, but we
 * don't want to wait for that on the admin's own device).
 *
 * Column naming follows the existing schema (camelCase, quoted):
 * venues.tripId, golf_rounds.venueId / teeTime / dressCode / holeByHoleUrl,
 * etc. — see supabase/migrations/001_multi_tenant.sql.
 */
class GolfAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {

    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    // ── Venues (golf courses) ─────────────────────────────────────────────

    suspend fun addVenue(
        tripId: String,
        name: String,
        address: String?,
        holeByHoleUrl: String?,
    ): Result<Venue> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Course name is required"))

        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "name" to jsonStr(name.trim()),
            "address" to jsonNullableStr(address),
            "holeByHoleUrl" to jsonNullableStr(holeByHoleUrl),
            "type" to jsonStr("golf"),
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/venues") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val venue = Venue(
                    id = id,
                    name = name.trim(),
                    address = address?.trim()?.ifBlank { null },
                    holeByHoleUrl = holeByHoleUrl?.trim()?.ifBlank { null },
                    type = "golf",
                )
                refreshTrip(tripId)
                Result.success(venue)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateVenue(venue: Venue): Result<Venue> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (venue.name.isBlank()) return Result.failure(IllegalArgumentException("Course name is required"))

        val body = buildJson(
            "name" to jsonStr(venue.name.trim()),
            "address" to jsonNullableStr(venue.address),
            "holeByHoleUrl" to jsonNullableStr(venue.holeByHoleUrl),
        )
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/venues?id=eq.${venue.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(venue)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Adds a course with full canonical metadata (latitude/longitude/canonical
     * address) plus one row per tee box in the `golf_tees` table. Mirrors the
     * AI-import path so manually-added courses get the same scorecard data as
     * the ones the LLM pipeline pulls from golfcourseapi.com.
     *
     * On tee-write failures we keep the course (already saved) and surface the
     * error — the host can still pick the course in a round, the scorecard
     * just falls back to legacy editable-par mode for those tees.
     */
    suspend fun addCourseWithTees(
        tripId: String,
        canonicalName: String,
        address: String?,
        latitude: Double?,
        longitude: Double?,
        holeByHoleUrl: String?,
        tees: List<TeeUpsert>,
    ): Result<Venue> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (canonicalName.isBlank()) return Result.failure(IllegalArgumentException("Course name is required"))

        val venueId = generateId()
        val venueFields = mutableListOf(
            "id" to jsonStr(venueId),
            "tripId" to jsonStr(tripId),
            "name" to jsonStr(canonicalName.trim()),
            "address" to jsonNullableStr(address),
            "holeByHoleUrl" to jsonNullableStr(holeByHoleUrl),
            "type" to jsonStr("golf"),
        )
        if (latitude != null) venueFields.add("latitude" to latitude.toString())
        if (longitude != null) venueFields.add("longitude" to longitude.toString())
        if (!address.isNullOrBlank()) {
            venueFields.add("canonicalAddress" to jsonStr(address))
        }
        val body = buildJson(*venueFields.toTypedArray())

        return try {
            val resp = client.post("$supabaseUrl/rest/v1/venues") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(
                    RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}")
                )
            }
            // Tees second. Each row keys on a deterministic id so re-saving
            // the same course is idempotent (Prefer merge-duplicates upserts).
            val teeErrors = mutableListOf<String>()
            tees.forEach { t ->
                val teeRes = postTee(tripId, venueId, t)
                teeRes.onFailure { teeErrors.add(it.message ?: "tee save failed") }
            }
            val venue = Venue(
                id = venueId,
                name = canonicalName.trim(),
                address = address?.trim()?.ifBlank { null },
                holeByHoleUrl = holeByHoleUrl?.trim()?.ifBlank { null },
                latitude = latitude,
                longitude = longitude,
                type = "golf",
            )
            refreshTrip(tripId)
            if (teeErrors.isNotEmpty()) {
                Result.failure(RuntimeException(
                    "Course saved but tee data partially failed: ${teeErrors.first()}"
                ))
            } else {
                Result.success(venue)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    data class TeeUpsert(
        val color: String,
        val courseRating: Double?,
        val slope: Int?,
        val pars: List<Int>,
        val strokeIndices: List<Int>,
    )

    private suspend fun postTee(tripId: String, venueId: String, t: TeeUpsert): Result<Unit> {
        val teeId = "tee-$venueId-${t.color.lowercase()}"
        val parFields = t.pars.mapIndexed { i, p -> "par${i + 1}" to p.toString() }
        val siFields = t.strokeIndices.mapIndexed { i, s -> "si${i + 1}" to s.toString() }
        val fields = mutableListOf(
            "id" to jsonStr(teeId),
            "tripId" to jsonStr(tripId),
            "venueId" to jsonStr(venueId),
            "color" to jsonStr(t.color),
        )
        t.courseRating?.let { fields.add("courseRating" to it.toString()) }
        t.slope?.let { fields.add("slope" to it.toString()) }
        fields.addAll(parFields)
        fields.addAll(siFields)
        val body = buildJson(*fields.toTypedArray())
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/golf_tees") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(120)}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteVenue(venueId: String): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/venues?id=eq.$venueId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Rounds ────────────────────────────────────────────────────────────

    suspend fun addRound(
        tripId: String,
        venueId: String,
        date: String,
        teeTime: String?,
        format: String?,
        notes: String?,
        dressCode: String?,
        gameMode: String = "stroke_play",
        gameConfig: Map<String, String> = emptyMap(),
    ): Result<GolfRound> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (venueId.isBlank()) return Result.failure(IllegalArgumentException("Course is required"))
        if (date.isBlank()) return Result.failure(IllegalArgumentException("Date is required"))

        val id = generateId()

        // If the selected venue has a hole-by-hole URL set, copy it onto the
        // round so GolfScreen.kt's existing reader keeps working.
        val venueHbH = configRepository.config.value.venues
            .firstOrNull { it.id == venueId }?.holeByHoleUrl

        // Only emit gameMode / gameConfig when non-default so this build
        // still works against a DB without migration 008 — column defaults
        // (gameMode='stroke_play', gameConfig='{}') cover the omitted case.
        val baseFields = mutableListOf(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "venueId" to jsonStr(venueId),
            "date" to jsonStr(date),
            "teeTime" to jsonNullableStr(teeTime),
            "format" to jsonNullableStr(format),
            "notes" to jsonNullableStr(notes),
            "dressCode" to jsonNullableStr(dressCode),
            "holeByHoleUrl" to jsonNullableStr(venueHbH),
            "pairings" to "[]",
            "playerIds" to "[]",
        )
        if (gameMode != "stroke_play") {
            baseFields.add("gameMode" to jsonStr(gameMode))
        }
        if (gameConfig.isNotEmpty()) {
            baseFields.add("gameConfig" to gameConfigJson(gameConfig))
        }
        val body = buildJson(*baseFields.toTypedArray())
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/golf_rounds") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val round = GolfRound(
                    id = id,
                    venueId = venueId,
                    date = date,
                    teeTime = teeTime?.ifBlank { null },
                    format = format?.ifBlank { null },
                    notes = notes?.ifBlank { null },
                    dressCode = dressCode?.ifBlank { null },
                    holeByHoleUrl = venueHbH,
                    gameMode = gameMode,
                    gameConfig = gameConfig,
                )
                refreshTrip(tripId)
                Result.success(round)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRound(round: GolfRound): Result<GolfRound> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        val fields = mutableListOf(
            "venueId" to jsonStr(round.venueId),
            "date" to jsonStr(round.date),
            "teeTime" to jsonNullableStr(round.teeTime),
            "format" to jsonNullableStr(round.format),
            "notes" to jsonNullableStr(round.notes),
            "dressCode" to jsonNullableStr(round.dressCode),
            "holeByHoleUrl" to jsonNullableStr(round.holeByHoleUrl),
        )
        // Same migration-safe pattern as addRound — only PATCH the new
        // columns when they're non-default.
        if (round.gameMode != "stroke_play") {
            fields.add("gameMode" to jsonStr(round.gameMode))
        }
        if (round.gameConfig.isNotEmpty()) {
            fields.add("gameConfig" to gameConfigJson(round.gameConfig))
        }
        val body = buildJson(*fields.toTypedArray())
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/golf_rounds?id=eq.${round.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(round)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRound(roundId: String): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/golf_rounds?id=eq.$roundId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Single-PATCH update for the host-facing quick-edit dialog on GolfScreen.
     * Updates gameMode, notes, pairings, and additively-unions playerIds so
     * newly-paired players show up on the round without a separate Crew step.
     *
     * Stays additive on playerIds per the data-sync invariant (never remove
     * via this path — would orphan scores).
     */
    suspend fun quickUpdateRound(
        round: GolfRound,
        gameMode: String,
        notes: String?,
        pairings: List<List<String>>,
        gameConfig: Map<String, String> = round.gameConfig,
    ): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        val newPlayers = pairings.flatten().distinct()
        val mergedPlayerIds = (round.playerIds + newPlayers).distinct()

        val playerIdsJson = mergedPlayerIds.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
        val pairingsJson = pairings.joinToString(prefix = "[", postfix = "]") { group ->
            group.joinToString(prefix = "[", postfix = "]") { id -> "\"${esc(id)}\"" }
        }
        // gameMode column has a default so omitting on stroke_play also works,
        // but PATCH should be explicit — the user just chose this value.
        val fields = mutableListOf(
            "notes" to jsonNullableStr(notes),
            "pairings" to pairingsJson,
            "playerIds" to playerIdsJson,
            "gameMode" to jsonStr(gameMode),
            "gameConfig" to gameConfigJson(gameConfig),
        )
        val body = buildJson(*fields.toTypedArray())
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/golf_rounds?id=eq.${round.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Trip-level golf settings ──────────────────────────────────────────

    /**
     * Sets `trips.defaultGolfGameMode` — the starting value used when the
     * admin editor opens "Add round" with no mode picked yet, and (TODO)
     * what the importer falls back to when a parsed round has no format.
     */
    suspend fun setDefaultGolfGameMode(tripId: String, mode: String): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        val body = """{"defaultGolfGameMode":"${esc(mode)}"}"""
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/trips?id=eq.$tripId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                refreshTrip(tripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Pairings ──────────────────────────────────────────────────────────

    /**
     * Writes [pairings] (list of groups, each group = list of guest ids) to
     * `golf_rounds.pairings` as a JSONB array-of-arrays.
     */
    suspend fun setPairings(roundId: String, pairings: List<List<String>>): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        val pairingsJson = pairings.joinToString(prefix = "[", postfix = "]") { group ->
            group.joinToString(prefix = "[", postfix = "]") { id -> "\"${esc(id)}\"" }
        }
        val body = "{\"pairings\":$pairingsJson}"
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/golf_rounds?id=eq.$roundId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Additive add: include [playerId] in `golf_rounds.playerIds` (and
     * append to the trailing pairing if needed) without touching anything
     * else. No-op if the player is already present. Used by the
     * RSVP→roster sync so a "going" toggle in the Crew dialog persists
     * the player on the round and survives later RSVP changes.
     *
     * Intentionally one-way: there's no `removePlayerFromRound` companion.
     * Removals require an explicit admin edit so a stray RSVP-off can't
     * orphan someone's golf scores.
     */
    suspend fun addPlayerToRound(round: GolfRound, playerId: String): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (playerId in round.playerIds) return Result.success(Unit)
        val newPlayerIds = round.playerIds + playerId
        // Drop the new player into the last existing group, or start a
        // fresh "extras" group if the round had no pairings yet.
        val newPairings = if (round.pairings.isEmpty()) {
            listOf(newPlayerIds)
        } else {
            val mutable = round.pairings.toMutableList()
            val last = mutable.last()
            if (playerId in last) mutable.toList()
            else {
                mutable[mutable.size - 1] = last + playerId
                mutable.toList()
            }
        }
        val playerIdsJson = newPlayerIds.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
        val pairingsJson = newPairings.joinToString(prefix = "[", postfix = "]") { group ->
            group.joinToString(prefix = "[", postfix = "]") { id -> "\"${esc(id)}\"" }
        }
        val body = """{"playerIds":$playerIdsJson,"pairings":$pairingsJson}"""
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/golf_rounds?id=eq.${round.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val currentTripId = configRepository.getCurrentTripId()
                if (currentTripId != null) refreshTrip(currentTripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Helpers ───────────────────────────────────────────────────────────

    private suspend fun refreshTrip(tripId: String) {
        try {
            configRepository.loadTrip(tripId)
        } catch (_: Exception) {
            // best-effort; realtime will eventually catch up
        }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")

    private fun jsonStr(s: String): String = "\"${esc(s)}\""

    private fun jsonNullableStr(s: String?): String {
        val trimmed = s?.trim()
        return if (trimmed.isNullOrEmpty()) "null" else "\"${esc(trimmed)}\""
    }

    private fun buildJson(vararg fields: Pair<String, String>): String =
        fields.joinToString(prefix = "{", postfix = "}") { (k, v) -> "\"$k\":$v" }

    /** Encode a Map<String,String> as a flat JSON object literal. */
    private fun gameConfigJson(cfg: Map<String, String>): String {
        if (cfg.isEmpty()) return "{}"
        return cfg.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
            "\"${esc(k)}\":\"${esc(v)}\""
        }
    }

    private fun generateId(): String {
        val millis = currentTimeMillis()
        val bytes = ByteArray(16)
        for (i in 0 until 8) bytes[i] = ((millis shr (i * 8)) and 0xFF).toByte()
        for (i in 8 until 16) bytes[i] = Random.nextInt(0, 256).toByte()
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") {
            val v = it.toInt() and 0xFF
            val a = "0123456789abcdef"[(v shr 4) and 0xF]
            val b = "0123456789abcdef"[v and 0xF]
            "$a$b"
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }
}
