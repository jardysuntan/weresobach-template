package com.weressobach.app.feature.venues_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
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
 * CRUD on `venues` for non-golf venue types — restaurants, nightclubs,
 * dayclubs, hotels. Golf venues stay in GolfAdminRepository (they're
 * tied to golf rounds + tees).
 *
 * Schema column names are camelCase quoted: tripId, latitude, longitude,
 * shortlisted, selected, holeByHoleUrl, etc.
 */
class VenuesAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    suspend fun addVenue(
        tripId: String,
        name: String,
        type: String,
        address: String?,
        latitude: Double?,
        longitude: Double?,
        url: String?,
        phone: String?,
        shortlisted: Boolean = false,
        selected: Boolean = false,
    ): Result<Venue> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Name is required"))

        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "name" to jsonStr(name.trim()),
            "type" to jsonStr(type),
            "address" to jsonNullableStr(address),
            "latitude" to (latitude?.toString() ?: "null"),
            "longitude" to (longitude?.toString() ?: "null"),
            "url" to jsonNullableStr(url),
            "phone" to jsonNullableStr(phone),
            "shortlisted" to "$shortlisted",
            "selected" to "$selected",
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
                configRepository.loadTrip(tripId)
                Result.success(
                    Venue(
                        id = id, name = name.trim(), type = type,
                        address = address?.trim()?.ifBlank { null },
                        latitude = latitude, longitude = longitude,
                        url = url?.trim()?.ifBlank { null },
                        phone = phone?.trim()?.ifBlank { null },
                        shortlisted = shortlisted, selected = selected,
                    )
                )
            } else {
                Result.failure(RuntimeException("Add failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateVenue(venue: Venue): Result<Venue> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (venue.name.isBlank()) return Result.failure(IllegalArgumentException("Name is required"))
        val body = buildJson(
            "name" to jsonStr(venue.name.trim()),
            "type" to jsonNullableStr(venue.type),
            "address" to jsonNullableStr(venue.address),
            "latitude" to (venue.latitude?.toString() ?: "null"),
            "longitude" to (venue.longitude?.toString() ?: "null"),
            "url" to jsonNullableStr(venue.url),
            "phone" to jsonNullableStr(venue.phone),
            "shortlisted" to "${venue.shortlisted}",
            "selected" to "${venue.selected}",
        )
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/venues?id=eq.${venue.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(venue)
            } else {
                Result.failure(RuntimeException("Update failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteVenue(venueId: String): Result<Unit> {
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/venues?id=eq.$venueId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("Delete failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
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
