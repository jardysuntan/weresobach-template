package com.weressobach.app.feature.crew

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.User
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
 * Repository for CRUD operations on the `guests` table, scoped by trip_id.
 *
 * Mirrors the REST/anon-key patterns used in [ConfigRepository]. After any
 * mutation we call [ConfigRepository.loadTrip] so the in-memory `config.guests`
 * refreshes immediately (in addition to the realtime websocket push).
 *
 * The guests table uses the anon key for inserts (see ConfigRepository.joinTrip —
 * authenticated JWT silently fails on INSERT due to the existing RLS policy).
 */
class CrewRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()

    private val url: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    /** Create a new guest. Name is required; everything else optional. */
    suspend fun addGuest(
        tripId: String,
        name: String,
        nickname: String?,
        role: String?,
        instagram: String? = null,
        arrivalDate: String? = null,
        departureDate: String? = null,
        isGolfer: Boolean = false,
        isDayclub: Boolean = true,
        isDinner: Boolean = true,
        isClub: Boolean = true,
        handicap: Double? = null,
    ): Result<User> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmedName = name.trim()
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("Name is required"))

        val id = generateGuestId()
        // Determine next orderIndex (append to end, based on current in-memory guests).
        val existing = configRepository.config.value.guests
        val nextOrder = existing.size

        val payload = buildGuestJson(
            id = id,
            tripId = tripId,
            name = trimmedName,
            nickname = nickname?.trim()?.takeIf { it.isNotEmpty() },
            role = role?.trim()?.takeIf { it.isNotEmpty() },
            instagram = instagram?.trim()?.takeIf { it.isNotEmpty() },
            arrivalDate = arrivalDate?.trim()?.takeIf { it.isNotEmpty() },
            departureDate = departureDate?.trim()?.takeIf { it.isNotEmpty() },
            isGolfer = isGolfer,
            isDayclub = isDayclub,
            isDinner = isDinner,
            isClub = isClub,
            handicap = handicap,
            orderIndex = nextOrder,
        )

        return try {
            val resp = client.post("$url/rest/v1/guests") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            if (resp.status.value !in 200..299) {
                val body = resp.bodyAsText().take(200)
                return Result.failure(RuntimeException("Add failed (${resp.status.value}): $body"))
            }
            // Optimistic local reload so UI reflects immediately.
            configRepository.loadTrip(tripId)
            val created = User(
                id = id,
                name = trimmedName,
                nickname = nickname?.trim()?.takeIf { it.isNotEmpty() },
                role = role?.trim()?.takeIf { it.isNotEmpty() },
                instagram = instagram?.trim()?.takeIf { it.isNotEmpty() },
                arrivalDate = arrivalDate?.trim()?.takeIf { it.isNotEmpty() },
                departureDate = departureDate?.trim()?.takeIf { it.isNotEmpty() },
                isGolfer = isGolfer,
                isDayclub = isDayclub,
                isDinner = isDinner,
                isClub = isClub,
                handicap = handicap,
            )
            Result.success(created)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    /** Update name / nickname / role on an existing guest. */
    suspend fun updateGuest(guest: User): Result<User> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmedName = guest.name.trim()
        if (trimmedName.isEmpty()) return Result.failure(IllegalArgumentException("Name is required"))

        val patchBody = buildPatchJson(
            name = trimmedName,
            nickname = guest.nickname?.trim()?.takeIf { it.isNotEmpty() },
            role = guest.role?.trim()?.takeIf { it.isNotEmpty() },
            instagram = guest.instagram?.trim()?.takeIf { it.isNotEmpty() },
            arrivalDate = guest.arrivalDate?.trim()?.takeIf { it.isNotEmpty() },
            departureDate = guest.departureDate?.trim()?.takeIf { it.isNotEmpty() },
            isGolfer = guest.isGolfer,
            isDayclub = guest.isDayclub,
            isDinner = guest.isDinner,
            isClub = guest.isClub,
            handicap = guest.handicap,
        )

        return try {
            val resp = client.patch("$url/rest/v1/guests?id=eq.${guest.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(patchBody)
            }
            if (resp.status.value !in 200..299) {
                val body = resp.bodyAsText().take(200)
                return Result.failure(RuntimeException("Update failed (${resp.status.value}): $body"))
            }
            val currentTripId = configRepository.getCurrentTripId()
            if (currentTripId != null) configRepository.loadTrip(currentTripId)
            Result.success(guest.copy(name = trimmedName))
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    /**
     * Set / clear a user's RSVP for an event. Going=true upserts a `going`
     * row; going=false deletes any existing row. DELETE-then-INSERT avoids
     * needing to know the unique-constraint name for PostgREST upsert.
     */
    suspend fun setRsvp(
        tripId: String,
        userId: String,
        eventId: String,
        going: Boolean,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            client.delete("$url/rest/v1/rsvps?userId=eq.$userId&eventId=eq.$eventId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (going) {
                val body = """{"tripId":"$tripId","userId":"$userId","eventId":"$eventId","status":"going"}"""
                val resp = client.post("$url/rest/v1/rsvps") {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $anonKey")
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                if (resp.status.value !in 200..299) {
                    val errBody = resp.bodyAsText().take(200)
                    return Result.failure(RuntimeException("RSVP failed (${resp.status.value}): $errBody"))
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    /** Permanently delete a guest row. */
    suspend fun deleteGuest(guestId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val resp = client.delete("$url/rest/v1/guests?id=eq.$guestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                val body = resp.bodyAsText().take(200)
                return Result.failure(RuntimeException("Delete failed (${resp.status.value}): $body"))
            }
            val currentTripId = configRepository.getCurrentTripId()
            if (currentTripId != null) configRepository.loadTrip(currentTripId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    /**
     * Persist a new order by writing `orderIndex` on each guest row.
     * [ordered] is the list of guest ids in the desired display order.
     */
    suspend fun reorderGuests(tripId: String, ordered: List<String>): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            ordered.forEachIndexed { idx, id ->
                val resp = client.patch("$url/rest/v1/guests?id=eq.$id") {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $anonKey")
                    contentType(ContentType.Application.Json)
                    setBody("""{"orderIndex":$idx}""")
                }
                if (resp.status.value !in 200..299) {
                    val body = resp.bodyAsText().take(200)
                    return Result.failure(RuntimeException("Reorder failed at $id (${resp.status.value}): $body"))
                }
            }
            configRepository.loadTrip(tripId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private fun buildGuestJson(
        id: String,
        tripId: String,
        name: String,
        nickname: String?,
        role: String?,
        instagram: String?,
        arrivalDate: String?,
        departureDate: String?,
        isGolfer: Boolean,
        isDayclub: Boolean,
        isDinner: Boolean,
        isClub: Boolean,
        handicap: Double?,
        orderIndex: Int,
    ): String {
        val parts = mutableListOf<String>()
        parts += "\"id\":\"$id\""
        parts += "\"tripId\":\"$tripId\""
        parts += "\"name\":\"${escape(name)}\""
        if (nickname != null)      parts += "\"nickname\":\"${escape(nickname)}\""
        if (role != null)          parts += "\"role\":\"${escape(role)}\""
        if (instagram != null)     parts += "\"instagram\":\"${escape(instagram)}\""
        if (arrivalDate != null)   parts += "\"arrivalDate\":\"${escape(arrivalDate)}\""
        if (departureDate != null) parts += "\"departureDate\":\"${escape(departureDate)}\""
        parts += "\"isGolfer\":$isGolfer"
        parts += "\"isDayclub\":$isDayclub"
        parts += "\"isDinner\":$isDinner"
        parts += "\"isClub\":$isClub"
        if (handicap != null) parts += "\"handicap\":$handicap"
        parts += "\"orderIndex\":$orderIndex"
        return parts.joinToString(prefix = "{", postfix = "}", separator = ",")
    }

    private fun buildPatchJson(
        name: String,
        nickname: String?,
        role: String?,
        instagram: String?,
        arrivalDate: String?,
        departureDate: String?,
        isGolfer: Boolean,
        isDayclub: Boolean,
        isDinner: Boolean,
        isClub: Boolean,
        handicap: Double?,
    ): String {
        val parts = mutableListOf<String>()
        parts += "\"name\":\"${escape(name)}\""
        parts += if (nickname != null) "\"nickname\":\"${escape(nickname)}\"" else "\"nickname\":null"
        parts += if (role != null) "\"role\":\"${escape(role)}\"" else "\"role\":null"
        parts += if (instagram != null) "\"instagram\":\"${escape(instagram)}\"" else "\"instagram\":null"
        parts += if (arrivalDate != null) "\"arrivalDate\":\"${escape(arrivalDate)}\"" else "\"arrivalDate\":null"
        parts += if (departureDate != null) "\"departureDate\":\"${escape(departureDate)}\"" else "\"departureDate\":null"
        parts += "\"isGolfer\":$isGolfer"
        parts += "\"isDayclub\":$isDayclub"
        parts += "\"isDinner\":$isDinner"
        parts += "\"isClub\":$isClub"
        parts += if (handicap != null) "\"handicap\":$handicap" else "\"handicap\":null"
        return parts.joinToString(prefix = "{", postfix = "}", separator = ",")
    }

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    /** Same UUID-v4 shape as ConfigRepository.generateGuestId — duplicated so we don't need to widen its visibility. */
    private fun generateGuestId(): String {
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
