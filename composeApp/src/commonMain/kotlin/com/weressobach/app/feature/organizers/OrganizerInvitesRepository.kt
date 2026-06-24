package com.weressobach.app.feature.organizers

import com.weressobach.app.data.AuthRepository
import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Manages the per-trip email allowlist for organizer access.
 *
 * Mental model: the creator explicitly types in the emails of people who
 * should get organizer access. When one of those people signs in with that
 * email and lands on the trip, [applyInviteIfMatching] auto-promotes them
 * by PATCHing their `trip_members.role` to 'organizer' (and tagging
 * `guests.role` if a matching guest row exists for their userId).
 *
 * Signing in alone does NOT grant access. Joining alone does NOT grant
 * access. The combination of "your email is on the allowlist" + "you've
 * signed in" + "your trip_members row has a userId" is what unlocks it.
 *
 * RLS is permissive (`anon write`) for now, matching the rest of the
 * tables. Tighten later if abuse becomes a real concern.
 */
class OrganizerInvitesRepository(
    private val configRepository: ConfigRepository,
    private val authRepository: AuthRepository,
) {
    private val client = HttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private val url: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    /** Returns the set of invited emails (lowercase) for the given trip. */
    suspend fun listInvites(tripId: String): Result<List<String>> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val resp = client.get(
                "$url/rest/v1/trip_organizer_invites?tripId=eq.$tripId&select=email&order=invitedAt.desc"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "List invites failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"
                ))
            }
            val arr = json.parseToJsonElement(resp.bodyAsText()) as? JsonArray
            val emails = arr?.mapNotNull {
                (it as? JsonObject)?.get("email")?.jsonPrimitive?.content
            }.orEmpty()
            Result.success(emails)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /** Adds an email to the allowlist. Lowercases before insert; UNIQUE
     *  constraint on (tripId, email) silently no-ops duplicates. */
    suspend fun addInvite(tripId: String, email: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val cleaned = email.trim().lowercase()
        if (cleaned.isEmpty() || !cleaned.contains("@")) {
            return Result.failure(IllegalArgumentException("Not a valid email"))
        }
        val invitedBy = authRepository.currentUserId()
        val invitedByJson = if (invitedBy == null) "null" else "\"$invitedBy\""
        val body = "{\"tripId\":\"$tripId\",\"email\":\"${esc(cleaned)}\"," +
                   "\"invitedBy\":$invitedByJson}"
        return try {
            val resp = client.post("$url/rest/v1/trip_organizer_invites") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=ignore-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            // 201 Created, 200 OK, or 409 (duplicate) are all fine.
            if (resp.status.value in 200..299 || resp.status.value == 409) {
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException(
                    "Add invite failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"
                ))
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /** Removes an email from the allowlist. Does NOT demote anyone who
     *  was already promoted — call demoteByEmail separately if you also
     *  want to revoke their current organizer role. */
    suspend fun removeInvite(tripId: String, email: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val cleaned = email.trim().lowercase()
        return try {
            val resp = client.delete(
                "$url/rest/v1/trip_organizer_invites?tripId=eq.$tripId&email=eq.${esc(cleaned)}"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException(
                "Remove invite failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"
            ))
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /**
     * If the currently-authed user's email is on the invite allowlist for
     * [tripId], promotes them to organizer by:
     *   1. PATCHing their `trip_members.role` = 'organizer' (matched by
     *      userId + tripId — the row must already exist from the join flow).
     *   2. Tagging the linked `guests.role` with "organizer" so the inline
     *      badge updates (best-effort — skipped silently if no guest row
     *      is linked via trip_members.guestId yet).
     *
     * Returns true if a promotion happened. Idempotent: re-running after
     * the user is already organizer no-ops at the PATCH level.
     */
    suspend fun applyInviteIfMatching(tripId: String): Result<Boolean> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val userEmail = authRepository.currentUserEmail()?.lowercase()
            ?: return Result.success(false)
        val userId = authRepository.currentUserId()
            ?: return Result.success(false)

        // 0) Link the device's existing anon trip_members row(s) to this
        //    auth user. Without this, an invitee who auto-joined via the
        //    PWA URL (so their row has guestId but userId=NULL) and then
        //    just signed up would never get matched in step 2 below —
        //    requiring a manual "re-join with the trip code" step we want
        //    to avoid. Only patches rows where userId IS NULL so we don't
        //    stomp on rows already claimed by a different auth user.
        val guestId = configRepository.getOrCreateGuestId()
        if (guestId.isNotBlank()) {
            runCatching {
                client.patch(
                    "$url/rest/v1/trip_members?tripId=eq.$tripId" +
                        "&guestId=eq.$guestId&userId=is.null"
                ) {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $anonKey")
                    contentType(ContentType.Application.Json)
                    setBody("{\"userId\":\"$userId\"}")
                }
            }
        }

        return try {
            // 1) Is this email on the allowlist for this trip?
            val invitesResp = client.get(
                "$url/rest/v1/trip_organizer_invites?tripId=eq.$tripId&email=eq.${esc(userEmail)}&select=email"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (invitesResp.status.value !in 200..299) {
                return Result.success(false)
            }
            val arr = json.parseToJsonElement(invitesResp.bodyAsText()) as? JsonArray
            if (arr.isNullOrEmpty()) return Result.success(false)

            // 2) PATCH trip_members.role for this user on this trip.
            val membersResp = client.patch(
                "$url/rest/v1/trip_members?tripId=eq.$tripId&userId=eq.$userId&select=guestId"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody("{\"role\":\"organizer\"}")
            }
            if (membersResp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Auto-promote failed (${membersResp.status.value}): ${membersResp.bodyAsText().take(200)}"
                ))
            }

            // 3) Best-effort: tag the linked guests.role so the badge shows.
            val membersArr = json.parseToJsonElement(membersResp.bodyAsText()) as? JsonArray
            val guestId = membersArr?.firstOrNull()?.jsonObject
                ?.get("guestId")?.jsonPrimitive?.content
            if (guestId != null) {
                tagGuestRoleOrganizer(guestId)
            }
            Result.success(true)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    // ── internals ────────────────────────────────────────────────────────

    /** Adds "organizer" to the guest's existing role CSV (preserving tags
     *  like "best man"). Silent no-op on failure. */
    private suspend fun tagGuestRoleOrganizer(guestId: String) {
        try {
            val getResp = client.get(
                "$url/rest/v1/guests?id=eq.$guestId&select=role"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (getResp.status.value !in 200..299) return
            val arr = json.parseToJsonElement(getResp.bodyAsText()) as? JsonArray
            val current = arr?.firstOrNull()?.jsonObject
                ?.get("role")?.jsonPrimitive?.content
            val tags = current.orEmpty()
                .split(",").map { it.trim() }.filter { it.isNotEmpty() }
            if (tags.any { it.equals("organizer", ignoreCase = true) }) return
            val next = (tags + "organizer").joinToString(", ")
            client.patch("$url/rest/v1/guests?id=eq.$guestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("{\"role\":\"${esc(next)}\"}")
            }
        } catch (_: Exception) {
            // Best-effort tag — don't fail the promote on this.
        }
    }

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"")
}
