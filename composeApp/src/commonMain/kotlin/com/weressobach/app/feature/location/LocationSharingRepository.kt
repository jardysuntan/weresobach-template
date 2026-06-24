package com.weressobach.app.feature.location

import com.weressobach.app.data.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/**
 * Foreground-only crew location sharing. Each device that opts in writes its
 * own row to `trip_member_locations` keyed by (tripId, userId), where userId
 * is the device's stable anon guest id from ConfigRepository.getOrCreateGuestId().
 *
 * No background updates — see memory/compose-ios-keyboard.md sibling memory for
 * why we deferred background. The crew screen pulls a fresh location on entry
 * and re-posts the device's own location at the same time.
 */
class LocationSharingRepository(
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    private val url: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    /**
     * Upsert this device's location for the given trip. DELETE-then-INSERT to
     * avoid needing to know the unique-constraint name for PostgREST upsert,
     * mirroring [com.weressobach.app.feature.crew.CrewRepository.setRsvp].
     */
    suspend fun postMyLocation(
        tripId: String,
        userId: String,
        displayName: String?,
        lat: Double,
        lng: Double,
        accuracy: Double? = null,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            client.delete("$url/rest/v1/trip_member_locations?tripId=eq.$tripId&userId=eq.$userId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            val name = displayName?.replace("\"", "\\\"")?.takeIf { it.isNotBlank() }
            val nameField = if (name != null) ""","displayName":"$name"""" else ""
            val accField = if (accuracy != null) ""","accuracy":$accuracy""" else ""
            val body = "{\"tripId\":\"$tripId\",\"userId\":\"$userId\"," +
                    "\"lat\":$lat,\"lng\":$lng$accField$nameField}"
            val resp = client.post("$url/rest/v1/trip_member_locations") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value !in 200..299) {
                val errBody = resp.bodyAsText().take(200)
                return Result.failure(RuntimeException(
                    "Location post failed (${resp.status.value}): $errBody"
                ))
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }

    /** Stop sharing — delete this device's row for the trip. Silent on failure. */
    suspend fun stopSharing(tripId: String, userId: String): Result<Unit> {
        if (url.isBlank()) return Result.success(Unit)
        return try {
            client.delete("$url/rest/v1/trip_member_locations?tripId=eq.$tripId&userId=eq.$userId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Fetch every crew member's last-known location for the given trip. */
    suspend fun fetchCrewLocations(tripId: String): Result<List<MemberLocation>> {
        if (url.isBlank()) return Result.success(emptyList())
        return try {
            val resp = client.get(
                "$url/rest/v1/trip_member_locations?tripId=eq.$tripId&order=updatedAt.desc"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                val errBody = resp.bodyAsText().take(200)
                return Result.failure(RuntimeException(
                    "Location fetch failed (${resp.status.value}): $errBody"
                ))
            }
            val body = resp.bodyAsText()
            val list = json.decodeFromString(
                ListSerializer(MemberLocation.serializer()), body
            )
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120) ?: "unknown"}"))
        }
    }
}
