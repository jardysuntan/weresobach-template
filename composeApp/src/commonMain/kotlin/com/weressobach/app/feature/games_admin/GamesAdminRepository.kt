package com.weressobach.app.feature.games_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.RpsMatch
import com.weressobach.app.model.RpsRound
import com.weressobach.app.model.RpsTournament
import com.weressobach.app.model.Superlative
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Repository for admin CRUD on the Games surface:
 *   - contests (trip-scoped)
 *   - superlatives (trip-scoped)
 *   - rps_tournaments (trip-scoped, single active bracket per trip)
 *   - trip-level drink-challenge toggle
 *
 * All writes use the anon key (matches existing permissive RLS on these tables).
 * After each mutation we call [ConfigRepository.loadTrip] so the in-memory
 * `config` StateFlow refreshes immediately; realtime websockets will also
 * push the update to other clients.
 */
class GamesAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val url: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    // ── Contests ───────────────────────────────────────────────────────────

    suspend fun addContest(
        tripId: String,
        name: String,
        description: String?,
        winnerId: String? = null,
        gameType: String = "custom",
        rules: String? = null,
        topNAwarded: Int = 3,
        punishLast: Boolean = false,
        isTeamGame: Boolean = false,
        scheduledAt: String? = null,
        orderIndex: Int? = null,
        pointLadder: com.weressobach.app.model.PointLadder? = null,
    ): Result<Contest> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Contest name is required"))

        // Default new contests to the bottom of the trip's existing order so
        // they don't collide with index 0.
        val resolvedOrder = orderIndex
            ?: (configRepository.config.value.contests
                .filter { it.id != "" }
                .maxOfOrNull { it.orderIndex }
                ?.let { it + 1 } ?: 0)

        val id = "contest_${Random.nextInt(100_000, 999_999)}"
        val contest = Contest(
            id = id,
            title = trimmed,
            description = description?.trim()?.takeIf { it.isNotEmpty() },
            winnerId = winnerId,
            status = "active",
            gameType = gameType,
            rules = rules?.trim()?.takeIf { it.isNotEmpty() },
            topNAwarded = topNAwarded,
            punishLast = punishLast,
            isTeamGame = isTeamGame,
            scheduledAt = scheduledAt,
            orderIndex = resolvedOrder,
            pointLadder = pointLadder,
        )
        val parts = mutableListOf<String>()
        parts += "\"id\":\"$id\""
        parts += "\"tripId\":\"$tripId\""
        parts += "\"title\":\"${escape(trimmed)}\""
        if (contest.description != null) parts += "\"description\":\"${escape(contest.description)}\""
        parts += "\"type\":\"${contest.type}\""
        parts += "\"status\":\"${contest.status}\""
        if (winnerId != null) parts += "\"winnerId\":\"$winnerId\""
        parts += "\"points\":{}"
        parts += "\"gameType\":\"${escape(gameType)}\""
        if (contest.rules != null) parts += "\"rules\":\"${escape(contest.rules)}\""
        parts += "\"topNAwarded\":$topNAwarded"
        parts += "\"punishLast\":$punishLast"
        parts += "\"isTeamGame\":$isTeamGame"
        if (scheduledAt != null) parts += "\"scheduledAt\":\"${escape(scheduledAt)}\""
        parts += "\"orderIndex\":$resolvedOrder"
        if (pointLadder != null) {
            parts += "\"pointLadder\":${json.encodeToString(com.weressobach.app.model.PointLadder.serializer(), pointLadder)}"
        }
        parts += "\"createdAt\":\"\""
        val payload = parts.joinToString(prefix = "{", postfix = "}", separator = ",")

        return try {
            val resp = client.post("$url/rest/v1/contests") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Add failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.loadTrip(tripId)
            Result.success(contest)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /**
     * One-tap seed for the bachelor-party Olympics game list. Inserts the
     * canonical contests with sensible defaults so the leaderboard works
     * immediately. Idempotency: callers should check `config.contests` for
     * an existing matching gameType before invoking — this method always
     * creates new rows.
     */
    suspend fun seedOlympicsContests(tripId: String): Result<List<Contest>> {
        // (title, description, gameType, rules, isTeam, punishLast, topN)
        val seeds: List<SeedContest> = listOf(
            SeedContest(
                title = "Yangzi Jeopardy",
                description = "Trivia about the groom's life. Categories revealed at game time.",
                gameType = "yangzi_jeopardy",
                rules = "Buzzer-style answers. Wrong answer = points off. Daily Doubles allowed.",
                isTeam = false,
                punishLast = false,
                topN = 3,
            ),
            SeedContest(
                title = "Pokémon TCG Pocket Battle",
                description = "11 packs each, 20-card decks, single elim bracket.",
                gameType = "custom",
                rules = "Open 11 packs each, build a 20-card deck with energy-zone rules (TCG Pocket). " +
                    "Single elimination bracket, best of 1.",
                isTeam = false,
                punishLast = false,
                topN = 3,
            ),
            SeedContest(
                title = "Team Game 1",
                description = "Pick a 2v2 or team-relay competition the group's into.",
                gameType = "team_custom",
                rules = "Host fills this in — set members via the team manager.",
                isTeam = true,
                punishLast = false,
                topN = 3,
            ),
            SeedContest(
                title = "Team Game 2",
                description = "Second team slot — rename or swap out via the Olympics builder.",
                gameType = "team_custom",
                rules = "Host fills this in.",
                isTeam = true,
                punishLast = false,
                topN = 3,
            ),
            SeedContest(
                title = "Olympics Events",
                description = "Catchall for relay races and ad-hoc competitions during the trip.",
                gameType = "olympics_event",
                rules = "Mixed events — record placements per heat into this contest's results.",
                isTeam = false,
                punishLast = true,
                topN = 5,
            ),
        )
        val created = mutableListOf<Contest>()
        val nextOrderStart = (configRepository.config.value.contests
            .maxOfOrNull { it.orderIndex } ?: -1) + 1
        // Default Top N to the trip size (clamped to [3, 24]) so every
        // crew member gets a placement when scoring — overrides the per-seed
        // top-3 defaults which only awarded podium.
        val tripTopN = configRepository.config.value.guests.size.coerceIn(3, 24)
        for ((i, s) in seeds.withIndex()) {
            val r = addContest(
                tripId = tripId,
                name = s.title,
                description = s.description,
                gameType = s.gameType,
                rules = s.rules,
                topNAwarded = tripTopN,
                punishLast = s.punishLast,
                isTeamGame = s.isTeam,
                orderIndex = nextOrderStart + i,
            )
            r.onSuccess { created.add(it) }
                .onFailure { return Result.failure(it) }
        }
        return Result.success(created)
    }

    private data class SeedContest(
        val title: String,
        val description: String,
        val gameType: String,
        val rules: String,
        val isTeam: Boolean,
        val punishLast: Boolean,
        val topN: Int,
    )

    suspend fun updateContest(contest: Contest): Result<Contest> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmed = contest.title.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Contest name is required"))

        val parts = mutableListOf<String>()
        parts += "\"title\":\"${escape(trimmed)}\""
        parts += if (contest.description.isNullOrBlank()) "\"description\":null"
                 else "\"description\":\"${escape(contest.description)}\""
        parts += if (contest.winnerId == null) "\"winnerId\":null" else "\"winnerId\":\"${contest.winnerId}\""
        parts += "\"status\":\"${contest.status}\""
        parts += "\"gameType\":\"${escape(contest.gameType)}\""
        parts += if (contest.rules.isNullOrBlank()) "\"rules\":null" else "\"rules\":\"${escape(contest.rules)}\""
        parts += "\"topNAwarded\":${contest.topNAwarded}"
        parts += "\"punishLast\":${contest.punishLast}"
        parts += "\"isTeamGame\":${contest.isTeamGame}"
        parts += if (contest.scheduledAt.isNullOrBlank()) "\"scheduledAt\":null"
                 else "\"scheduledAt\":\"${escape(contest.scheduledAt)}\""
        parts += "\"orderIndex\":${contest.orderIndex}"
        parts += if (contest.pointLadder == null) "\"pointLadder\":null"
                 else "\"pointLadder\":${json.encodeToString(com.weressobach.app.model.PointLadder.serializer(), contest.pointLadder)}"
        val patchBody = parts.joinToString(prefix = "{", postfix = "}", separator = ",")

        return try {
            val resp = client.patch("$url/rest/v1/contests?id=eq.${contest.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(patchBody)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Update failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(contest.copy(title = trimmed))
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun deleteContest(contestId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            // Ask PostgREST to return the deleted rows so we can detect the
            // "200 OK but matched 0 rows" silent-fail case (RLS, stale id).
            // Without this the default 204 No Content makes a no-op DELETE
            // look identical to a successful one.
            val resp = client.delete("$url/rest/v1/contests?id=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                header("Accept", "application/json")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Delete failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            val body = resp.bodyAsText().trim()
            if (body == "[]") {
                return Result.failure(RuntimeException("Delete matched no rows — RLS or stale id"))
            }
            // Optimistically prune the local cache so the UI updates this
            // frame instead of waiting on the loadTrip round-trip. loadTrip
            // is still useful to pick up cascade-deleted contest_results.
            configRepository.removeContestLocally(contestId)
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /**
     * Wipe a contest back to "never played": clears server bracketState,
     * winnerId, status → active, and deletes every contest_results row.
     *
     * bracketState is reset to an empty (non-null) BracketState rather than
     * null so the BracketRunnerScreen migration handoff (line ~102 — re-uploads
     * a stale local store when server is null) can't resurrect old picks from
     * another host's device.
     */
    suspend fun resetContest(contestId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val emptyBracket = com.weressobach.app.model.BracketState(
            contestId = contestId,
            players = emptyList(),
            rounds = emptyList(),
        )
        val bracketJson = json.encodeToString(com.weressobach.app.model.BracketState.serializer(), emptyBracket)
        val patchBody = "{\"bracketState\":$bracketJson,\"winnerId\":null,\"status\":\"active\"}"
        return try {
            val patchResp = client.patch("$url/rest/v1/contests?id=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(patchBody)
            }
            if (patchResp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Reset failed (${patchResp.status.value}): ${patchResp.bodyAsText().take(200)}"
                ))
            }
            val delResp = client.delete("$url/rest/v1/contest_results?contestId=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (delResp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Reset (clear results) failed (${delResp.status.value}): ${delResp.bodyAsText().take(200)}"
                ))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /**
     * PATCH only the schedule field. Null clears the schedule.
     * `iso` should be a UTC ISO-8601 timestamp (e.g. "2026-05-29T20:00:00Z").
     */
    suspend fun setSchedule(contestId: String, iso: String?): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val body = if (iso == null) "{\"scheduledAt\":null}"
                   else "{\"scheduledAt\":\"${escape(iso)}\"}"
        return patchContest(contestId, body)
    }

    /**
     * PATCH only the per-contest pointLadder. Null clears the override so
     * the contest inherits the trip's default again.
     */
    suspend fun setPointLadder(
        contestId: String,
        ladder: com.weressobach.app.model.PointLadder?,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val body = if (ladder == null) "{\"pointLadder\":null}"
                   else "{\"pointLadder\":${json.encodeToString(com.weressobach.app.model.PointLadder.serializer(), ladder)}}"
        return patchContest(contestId, body)
    }

    /**
     * Apply a batch of (contestId → orderIndex) pairs. Sends one PATCH per
     * pair sequentially — the typical reorder swap is just 2 rows so the
     * round-trip cost is negligible. Only refreshes the trip's config once
     * at the end.
     */
    suspend fun applyOrderChanges(
        changes: List<Pair<String, Int>>,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (changes.isEmpty()) return Result.success(Unit)
        return try {
            for ((cid, idx) in changes) {
                val resp = client.patch("$url/rest/v1/contests?id=eq.$cid") {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $anonKey")
                    contentType(ContentType.Application.Json)
                    setBody("{\"orderIndex\":$idx}")
                }
                if (resp.status.value !in 200..299) {
                    return Result.failure(RuntimeException(
                        "Reorder failed (${resp.status.value}): " +
                            resp.bodyAsText().take(200)
                    ))
                }
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /**
     * Trip-level point ladder PATCH — sets the default that all contests
     * inherit when their own pointLadder is null.
     */
    suspend fun setTripPointLadder(
        tripId: String,
        ladder: com.weressobach.app.model.PointLadder,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val body = "{\"pointLadder\":${json.encodeToString(com.weressobach.app.model.PointLadder.serializer(), ladder)}}"
        return try {
            val resp = client.patch("$url/rest/v1/trips?id=eq.$tripId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Trip ladder update failed (${resp.status.value}): " +
                        resp.bodyAsText().take(200)
                ))
            }
            configRepository.loadTrip(tripId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    private suspend fun patchContest(contestId: String, body: String): Result<Unit> {
        return try {
            val resp = client.patch("$url/rest/v1/contests?id=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Patch failed (${resp.status.value}): " +
                        resp.bodyAsText().take(200)
                ))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun setWinner(contestId: String, winnerId: String?): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val patchBody = if (winnerId == null) "{\"winnerId\":null,\"status\":\"active\"}"
                        else "{\"winnerId\":\"$winnerId\",\"status\":\"completed\"}"
        return try {
            val resp = client.patch("$url/rest/v1/contests?id=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(patchBody)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Winner update failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    // ── Superlatives ───────────────────────────────────────────────────────

    suspend fun addSuperlative(tripId: String, prompt: String): Result<Superlative> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Prompt is required"))

        val id = "sup_${Random.nextInt(100_000, 999_999)}"
        val payload = buildString {
            append("{")
            append("\"id\":\"$id\",")
            append("\"tripId\":\"$tripId\",")
            append("\"question\":\"${escape(trimmed)}\",")
            append("\"votingOpen\":false,")
            append("\"votes\":{}")
            append("}")
        }

        return try {
            val resp = client.post("$url/rest/v1/superlatives") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Add failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.loadTrip(tripId)
            Result.success(Superlative(id = id, question = trimmed, votingOpen = false))
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun updateSuperlative(superlative: Superlative): Result<Superlative> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmed = superlative.question.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Prompt is required"))

        val patchBody = """{"question":"${escape(trimmed)}","votingOpen":${superlative.votingOpen}}"""

        return try {
            val resp = client.patch("$url/rest/v1/superlatives?id=eq.${superlative.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(patchBody)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Update failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(superlative.copy(question = trimmed))
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun deleteSuperlative(superlativeId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val resp = client.delete("$url/rest/v1/superlatives?id=eq.$superlativeId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Delete failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun openVoting(superlativeId: String): Result<Unit> = toggleVoting(superlativeId, true)
    suspend fun closeVoting(superlativeId: String): Result<Unit> = toggleVoting(superlativeId, false)

    private suspend fun toggleVoting(superlativeId: String, open: Boolean): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val resp = client.patch("$url/rest/v1/superlatives?id=eq.$superlativeId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("""{"votingOpen":$open}""")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Voting toggle failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    // ── RPS bracket ────────────────────────────────────────────────────────

    /**
     * Seeds a new single-elimination bracket for [playerIds].
     * Shuffles, pairs, assigns byes if count is odd. Overwrites any existing
     * tournament for this trip.
     */
    suspend fun seedRpsBracket(tripId: String, playerIds: List<String>): Result<RpsTournament> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (playerIds.size < 2) return Result.failure(IllegalArgumentException("Need at least 2 players"))

        val shuffled = playerIds.shuffled()
        val matches = mutableListOf<RpsMatch>()
        var i = 0
        while (i < shuffled.size) {
            if (i + 1 < shuffled.size) {
                matches += RpsMatch(player1 = shuffled[i], player2 = shuffled[i + 1])
                i += 2
            } else {
                // Odd count → final player gets a bye
                matches += RpsMatch(player1 = shuffled[i], player2 = null, winner = shuffled[i])
                i += 1
            }
        }
        val tournament = RpsTournament(
            id = "rps_${Random.nextInt(100_000, 999_999)}",
            participants = shuffled,
            rounds = listOf(RpsRound(matches = matches)),
            status = "in_progress",
        )

        // Delete any existing tournament(s) for this trip first, then insert fresh.
        return try {
            client.delete("$url/rest/v1/rps_tournaments?tripId=eq.$tripId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }

            val participantsJson = json.encodeToString(tournament.participants)
            val roundsJson = json.encodeToString(tournament.rounds)
            val payload = buildString {
                append("{")
                append("\"id\":\"${tournament.id}\",")
                append("\"tripId\":\"$tripId\",")
                append("\"participants\":$participantsJson,")
                append("\"rounds\":$roundsJson,")
                append("\"status\":\"${tournament.status}\"")
                append("}")
            }
            val resp = client.post("$url/rest/v1/rps_tournaments") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Seed failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.loadTrip(tripId)
            Result.success(tournament)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    suspend fun resetRpsBracket(tournamentId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val resp = client.delete("$url/rest/v1/rps_tournaments?id=eq.$tournamentId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Reset failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    // ── Helpers ────────────────────────────────────────────────────────────

    private fun escape(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
}
