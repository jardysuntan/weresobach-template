package com.weressobach.app.feature.contests

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.ContestResult
import com.weressobach.app.model.ContestTeam
import com.weressobach.app.model.PointLadder
import com.weressobach.app.platform.currentTimeMillis
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlin.random.Random

/**
 * Writes Olympics scoring rows to `contest_results` and `contest_teams`.
 *
 * The "award places" flow:
 *   - Solo: caller passes `placements` = list of (place, playerId) pairs.
 *           One row per pair, points computed from the contest's pointLadder
 *           (or the trip default if null).
 *   - Team: caller passes `teamPlacements` = list of (place, teamId).
 *           Every memberId on each team gets a row with that place + points.
 *
 * Last-place punishment is signalled by `place == -1`; ladder.last (typically
 * negative) determines the deducted points.
 */
class ContestResultsRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    // ── Awarding ─────────────────────────────────────────────────────────────

    /**
     * Solo award. `placements` = ordered list of (place, playerId) pairs.
     * Wipes any prior contest_results for this contest, then writes new rows.
     * Returns Result.success if all writes succeed.
     */
    suspend fun awardSolo(
        tripId: String,
        contest: Contest,
        placements: List<Pair<Int, String>>,
        ladder: PointLadder,
    ): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        // Wipe prior rows so re-awards aren't duplicated.
        clearResults(contest.id).onFailure { return Result.failure(it) }

        for ((place, playerId) in placements) {
            val pts = ladder.pointsFor(place)
            val r = writeResult(
                tripId = tripId,
                contestId = contest.id,
                playerId = playerId,
                teamId = null,
                place = place,
                points = pts,
            )
            r.onFailure { return Result.failure(it) }
        }
        configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
        return Result.success(Unit)
    }

    /**
     * Team award. `teamPlacements` = ordered list of (place, teamId).
     * Each team's `memberIds` get a row with the team's place + points.
     */
    suspend fun awardTeam(
        tripId: String,
        contest: Contest,
        teams: List<ContestTeam>,
        teamPlacements: List<Pair<Int, String>>,
        ladder: PointLadder,
    ): Result<Unit> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        clearResults(contest.id).onFailure { return Result.failure(it) }

        for ((place, teamId) in teamPlacements) {
            val team = teams.firstOrNull { it.id == teamId }
                ?: return Result.failure(IllegalArgumentException("Team $teamId not found"))
            val pts = ladder.pointsFor(place)
            for (memberId in team.memberIds) {
                val r = writeResult(
                    tripId = tripId,
                    contestId = contest.id,
                    playerId = memberId,
                    teamId = teamId,
                    place = place,
                    points = pts,
                )
                r.onFailure { return Result.failure(it) }
            }
        }
        configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
        return Result.success(Unit)
    }

    /** Wipes all contest_results rows for a contest. */
    suspend fun clearResults(contestId: String): Result<Unit> {
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/contest_results?contestId=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException("Clear failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Teams ────────────────────────────────────────────────────────────────

    suspend fun createTeam(
        tripId: String,
        contestId: String,
        name: String,
        color: String?,
        memberIds: List<String>,
    ): Result<ContestTeam> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (name.isBlank()) return Result.failure(IllegalArgumentException("Team name is required"))
        val id = generateId()
        val membersJson = memberIds.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "contestId" to jsonStr(contestId),
            "name" to jsonStr(name.trim()),
            "color" to jsonNullableStr(color),
            "memberIds" to membersJson,
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/contest_teams") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(
                    ContestTeam(
                        id = id,
                        contestId = contestId,
                        name = name.trim(),
                        color = color,
                        memberIds = memberIds,
                    )
                )
            } else {
                Result.failure(RuntimeException(humanize(
                    action = "Create team",
                    status = resp.status.value,
                    body = resp.bodyAsText(),
                    tripId = tripId,
                    contestId = contestId,
                )))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/contest_teams?id=eq.$teamId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else {
                Result.failure(RuntimeException("Delete team failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Internals ────────────────────────────────────────────────────────────

    private suspend fun writeResult(
        tripId: String,
        contestId: String,
        playerId: String,
        teamId: String?,
        place: Int,
        points: Int,
    ): Result<Unit> {
        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "contestId" to jsonStr(contestId),
            "playerId" to jsonStr(playerId),
            "teamId" to (teamId?.let { jsonStr(it) } ?: "null"),
            "place" to "$place",
            "points" to "$points",
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/contest_results") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException("Write result failed: ${resp.status.value} ${resp.bodyAsText().take(200)}"))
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

    /**
     * Friendly error from a PostgREST failure body. Pulls out the FK column +
     * missing value when it's a 23503 ("foreign key violation") so a 409 with
     * a wall of JSON becomes something actionable like:
     *   "Save failed: contest_xyz no longer exists — refresh the trip"
     */
    private fun humanize(
        action: String,
        status: Int,
        body: String,
        tripId: String?,
        contestId: String?,
    ): String {
        // Try to find a Postgres FK message like:
        //   "Key (contestId)=(contest_123456) is not present in table \"contests\"."
        val fkRegex = Regex("""Key \(([^)]+)\)=\(([^)]+)\) is not present in table""")
        val m = fkRegex.find(body)
        if (m != null) {
            val column = m.groupValues[1]
            val value = m.groupValues[2]
            return "$action failed: $column $value no longer exists. " +
                   "Pull to refresh and try again."
        }
        // Fall through with truncated raw body for any other error class.
        return "$action failed (HTTP $status): ${body.take(280)}"
    }
}
