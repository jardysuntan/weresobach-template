package com.weressobach.app.feature.events_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.Event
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
 * CRUD on the `events` table. Manual fallback for itinerary entries that the
 * Doc import didn't pick up — e.g. a clubbing night that wasn't on the doc.
 *
 * Column naming matches the existing schema (camelCase, quoted): tripId,
 * startTime, endTime, venueId. tripId is NOT NULL — every INSERT must inject
 * it (see memory: weressobach-tripid-invariant).
 */
class EventsAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    suspend fun addEvent(
        tripId: String,
        title: String,
        date: String,
        startTime: String?,
        endTime: String?,
        venueId: String?,
        type: String?,
        description: String?,
        outfit: String?,
    ): Result<Event> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (title.isBlank()) return Result.failure(IllegalArgumentException("Title is required"))
        if (date.isBlank()) return Result.failure(IllegalArgumentException("Date is required"))

        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "title" to jsonStr(title.trim()),
            "date" to jsonStr(date.trim()),
            "startTime" to jsonNullableStr(startTime),
            "endTime" to jsonNullableStr(endTime),
            "venueId" to jsonNullableStr(venueId),
            "type" to jsonNullableStr(type),
            "description" to jsonNullableStr(description),
            "outfit" to jsonNullableStr(outfit),
            "anchor" to "false",
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/events") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val event = Event(
                    id = id,
                    title = title.trim(),
                    date = date.trim(),
                    startTime = startTime?.trim()?.ifBlank { null },
                    endTime = endTime?.trim()?.ifBlank { null },
                    venueId = venueId?.trim()?.ifBlank { null },
                    type = type?.trim()?.ifBlank { null },
                    description = description?.trim()?.ifBlank { null },
                    outfit = outfit?.trim()?.ifBlank { null },
                )
                refreshTrip(tripId)
                Result.success(event)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateEvent(event: Event): Result<Event> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        if (event.title.isBlank()) return Result.failure(IllegalArgumentException("Title is required"))
        if (event.date.isBlank()) return Result.failure(IllegalArgumentException("Date is required"))

        val body = buildJson(
            "title" to jsonStr(event.title.trim()),
            "date" to jsonStr(event.date.trim()),
            "startTime" to jsonNullableStr(event.startTime),
            "endTime" to jsonNullableStr(event.endTime),
            "venueId" to jsonNullableStr(event.venueId),
            "type" to jsonNullableStr(event.type),
            "description" to jsonNullableStr(event.description),
            "outfit" to jsonNullableStr(event.outfit),
        )
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/events?id=eq.${event.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val tid = configRepository.getCurrentTripId()
                if (tid != null) refreshTrip(tid)
                Result.success(event)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteEvent(eventId: String): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase URL not configured"))
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/events?id=eq.$eventId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                val tid = configRepository.getCurrentTripId()
                if (tid != null) refreshTrip(tid)
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun refreshTrip(tripId: String) {
        try {
            configRepository.loadTrip(tripId)
        } catch (_: Exception) {
        }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun jsonStr(s: String): String = "\"${esc(s)}\""

    private fun jsonNullableStr(s: String?): String {
        val trimmed = s?.trim()
        return if (trimmed.isNullOrEmpty()) "null" else "\"${esc(trimmed)}\""
    }

    private fun buildJson(vararg fields: Pair<String, String>): String =
        fields.joinToString(prefix = "{", postfix = "}") { (k, v) -> "\"$k\":$v" }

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
