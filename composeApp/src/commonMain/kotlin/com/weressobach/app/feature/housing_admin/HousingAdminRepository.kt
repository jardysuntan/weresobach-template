package com.weressobach.app.feature.housing_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.Housing
import com.weressobach.app.model.Room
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
 * CRUD on `housings`. Rooms live as a JSONB array on the housing row, so
 * room changes are a PATCH on the parent housing.rooms field — no separate
 * table writes.
 */
class HousingAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    suspend fun addHousing(
        tripId: String,
        venueId: String,
        type: String?,
        checkIn: String,
        checkOut: String,
        confirmationNumber: String?,
        notes: String?,
        amenities: List<String>,
    ): Result<Housing> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (venueId.isBlank()) return Result.failure(IllegalArgumentException("Venue is required"))
        if (checkIn.isBlank() || checkOut.isBlank()) return Result.failure(IllegalArgumentException("Check-in and check-out dates are required"))

        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "venueId" to jsonStr(venueId),
            "type" to jsonNullableStr(type),
            "checkIn" to jsonStr(checkIn),
            "checkOut" to jsonStr(checkOut),
            "confirmationNumber" to jsonNullableStr(confirmationNumber),
            "notes" to jsonNullableStr(notes),
            "amenities" to jsonStringArray(amenities),
            "rooms" to "[]",
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/housings") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.loadTrip(tripId)
                Result.success(
                    Housing(
                        id = id, venueId = venueId, type = type,
                        checkIn = checkIn, checkOut = checkOut,
                        confirmationNumber = confirmationNumber,
                        notes = notes, amenities = amenities, rooms = emptyList(),
                    )
                )
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun updateHousing(housing: Housing): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val body = buildJson(
            "venueId" to jsonStr(housing.venueId),
            "type" to jsonNullableStr(housing.type),
            "checkIn" to jsonStr(housing.checkIn),
            "checkOut" to jsonStr(housing.checkOut),
            "confirmationNumber" to jsonNullableStr(housing.confirmationNumber),
            "notes" to jsonNullableStr(housing.notes),
            "amenities" to jsonStringArray(housing.amenities),
            "rooms" to roomsJsonArray(housing.rooms),
        )
        return patch("housings", housing.id, body)
    }

    suspend fun deleteHousing(id: String): Result<Unit> = del("housings", id)

    /** Replace the entire rooms array on a housing. Used by the rooms sub-editor. */
    suspend fun setRooms(housingId: String, rooms: List<Room>): Result<Unit> {
        val body = "{\"rooms\":${roomsJsonArray(rooms)}}"
        return patch("housings", housingId, body)
    }

    fun newRoomId(): String = generateId()

    private suspend fun patch(table: String, id: String, body: String): Result<Unit> {
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/$table?id=eq.$id") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                // return=representation gives us the updated row back so we
                // can detect the silent "0 rows matched" PostgREST quirk.
                // Without this a misconfigured RLS / wrong id returns 204 and
                // the client thinks the save succeeded.
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                val respBody = resp.bodyAsText()
                if (respBody.trim() == "[]") {
                    return Result.failure(RuntimeException(
                        "Save didn't match any row (id=$id may be wrong or blocked by RLS)"
                    ))
                }
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    private suspend fun del(table: String, id: String): Result<Unit> {
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/$table?id=eq.$id") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
    private fun jsonStr(s: String): String = "\"${esc(s)}\""
    private fun jsonNullableStr(s: String?): String {
        val t = s?.trim()
        return if (t.isNullOrEmpty()) "null" else "\"${esc(t)}\""
    }
    private fun jsonStringArray(xs: List<String>): String =
        xs.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
    private fun buildJson(vararg fields: Pair<String, String>): String =
        fields.joinToString(prefix = "{", postfix = "}") { (k, v) -> "\"$k\":$v" }

    private fun roomsJsonArray(rooms: List<Room>): String =
        rooms.joinToString(prefix = "[", postfix = "]") { r ->
            val parts = mutableListOf<String>()
            parts += "\"id\":\"${esc(r.id)}\""
            parts += "\"name\":\"${esc(r.name)}\""
            if (r.bedType != null) parts += "\"bedType\":\"${esc(r.bedType)}\""
            parts += "\"guestIds\":${jsonStringArray(r.guestIds)}"
            if (r.notes != null) parts += "\"notes\":\"${esc(r.notes)}\""
            parts.joinToString(prefix = "{", postfix = "}")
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
