package com.weressobach.app.feature.trip_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType

/**
 * PATCH /rest/v1/trips for the trip-metadata editor (name, dates, codes,
 * weather, drink-challenge toggle, last-place punishment text).
 */
class TripAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    /** Patch a subset of fields on the trips row. Only non-null fields are sent. */
    suspend fun patchTrip(
        tripId: String,
        name: String? = null,
        tagline: String? = null,
        startDate: String? = null,
        endDate: String? = null,
        location: String? = null,
        joinCode: String? = null,
        organizerCode: String? = null,
        viewerCode: String? = null,
        showWeightChallenge: Boolean? = null,
        lastPlacePunishment: String? = null,
        olympicsHiddenForGuests: Boolean? = null,
        olympicsRevealDate: String? = null,
        drinksCounterLocked: Boolean? = null,
    ): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val parts = mutableListOf<String>()
        name?.let               { parts += "\"name\":${jsonStr(it)}" }
        tagline?.let            { parts += "\"tagline\":${jsonStr(it)}" }
        startDate?.let          { parts += "\"startDate\":${jsonStr(it)}" }
        endDate?.let            { parts += "\"endDate\":${jsonStr(it)}" }
        location?.let           { parts += "\"location\":${jsonStr(it)}" }
        joinCode?.let           { parts += "\"joinCode\":${jsonStr(it)}" }
        organizerCode?.let      { parts += "\"organizerCode\":${jsonStr(it)}" }
        viewerCode?.let         { parts += "\"viewerCode\":${jsonStr(it)}" }
        showWeightChallenge?.let    { parts += "\"showWeightChallenge\":$it" }
        lastPlacePunishment?.let { parts += "\"lastPlacePunishment\":${if (it.isBlank()) "null" else jsonStr(it)}" }
        olympicsHiddenForGuests?.let { parts += "\"olympicsHiddenForGuests\":$it" }
        olympicsRevealDate?.let { parts += "\"olympicsRevealDate\":${jsonStr(it)}" }
        drinksCounterLocked?.let { parts += "\"drinksCounterLocked\":$it" }

        if (parts.isEmpty()) return Result.success(Unit)
        val body = parts.joinToString(prefix = "{", postfix = "}", separator = ",")

        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/trips?id=eq.$tripId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.loadTrip(tripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("Patch failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Patch the per-trip points-counter column config (trips.pointsColumns
     * jsonb). Caller provides the full ordered list — this overwrites the
     * existing array entirely, which matches PostgREST jsonb semantics
     * (no merge — the new array replaces the old).
     */
    suspend fun patchPointsColumns(
        tripId: String,
        columns: List<com.weressobach.app.model.PointsColumn>,
    ): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val arr = columns.joinToString(prefix = "[", postfix = "]", separator = ",") { c ->
            buildString {
                append("{")
                append("\"key\":${jsonStr(c.key)},")
                append("\"label\":${jsonStr(c.label)},")
                append("\"increment\":${c.increment}")
                append("}")
            }
        }
        val body = "{\"pointsColumns\":$arr}"
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/trips?id=eq.$tripId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.loadTrip(tripId)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("Patch failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun jsonStr(s: String): String = "\"${esc(s)}\""
}
