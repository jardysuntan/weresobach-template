package com.weressobach.app.feature.trivia

import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.TriviaAnswer
import com.weressobach.app.model.TriviaPhase
import com.weressobach.app.model.TriviaSession
import com.weressobach.app.platform.currentTimeMillis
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
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Reads/writes `trivia_sessions` and `trivia_answers`. The host owns one
 * session row per contest; the host PATCHes phase/currentQuestionIdx, and
 * guests POST one row per answered question. Both sides poll on a short
 * interval (`fetchSession` + `fetchAnswers`) — realtime would be nicer but
 * the existing SupabaseRealtime channel is already coupled to a fixed list
 * of trip tables, and polling at 500ms is plenty for a party game.
 */
class TriviaRepository(
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val url: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    // ── Sessions ─────────────────────────────────────────────────────────────

    /**
     * Host-only. Creates (or replaces) the session row for a contest. Clearing
     * the previous session also wipes its trivia_answers via cascade.
     */
    suspend fun createSession(
        tripId: String,
        contestId: String,
        hostGuestId: String,
    ): Result<TriviaSession> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        // Wipe any previous session for this contest so we always have at
        // most one active. CASCADE deletes its trivia_answers.
        try {
            client.delete("$url/rest/v1/trivia_sessions?contestId=eq.$contestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
        } catch (_: Exception) { /* ignore */ }
        val id = generateId()
        val now = currentTimeMillis()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "contestId" to jsonStr(contestId),
            "hostGuestId" to jsonStr(hostGuestId),
            "currentQuestionIdx" to "-1",
            "phase" to jsonStr(TriviaPhase.LOBBY),
            "createdAt" to "$now",
        )
        return try {
            val resp = client.post("$url/rest/v1/trivia_sessions") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value !in 200..299) {
                Result.failure(RuntimeException("Create session failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            } else {
                Result.success(
                    TriviaSession(
                        id = id, contestId = contestId, tripId = tripId,
                        hostGuestId = hostGuestId, phase = TriviaPhase.LOBBY,
                        currentQuestionIdx = -1, createdAt = now,
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Fetch the most recent session for a contest (or null). */
    suspend fun fetchSession(contestId: String): Result<TriviaSession?> {
        if (url.isBlank()) return Result.success(null)
        return try {
            val resp = client.get(
                "$url/rest/v1/trivia_sessions?contestId=eq.$contestId&order=createdAt.desc&limit=1"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Fetch session failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            val list = json.decodeFromString(
                ListSerializer(TriviaSession.serializer()), resp.bodyAsText()
            )
            Result.success(list.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only: push a snapshot of every question (prompts + choices +
     * correctIdx + doublePoints) to the session row (migration 016) so
     * each player's phone can render the question itself AND show the
     * correct answer during the REVEAL phase. CorrectIdx is honor-system
     * privacy — UI hides it during QUESTION phase, which is acceptable
     * for a party trip app. Called on lobby open and on every edit-save.
     */
    suspend fun setQuestionsPublic(
        sessionId: String,
        bank: com.weressobach.app.model.TriviaQuestionBank,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        // Build the JSONB array manually to keep correctIdx out at the bytes
        // level — never serialize the full TriviaQuestion which has it.
        val arr = bank.questions.mapIndexed { idx, q ->
            val choicesJson = q.choices
                .sortedBy { it.idx }
                .joinToString(",", "[", "]") { "\"${esc(it.text)}\"" }
            "{\"idx\":$idx,\"prompt\":\"${esc(q.prompt)}\"," +
                "\"choices\":$choicesJson," +
                "\"doublePoints\":${if (q.doublePoints) "true" else "false"}," +
                "\"correctIdx\":${q.correctIdx}}"
        }.joinToString(",", "[", "]")
        return try {
            val resp = client.patch("$url/rest/v1/trivia_sessions?id=eq.$sessionId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("{\"questionsPublic\":$arr}")
            }
            if (resp.status.value !in 200..299) {
                Result.failure(RuntimeException("Broadcast PATCH failed (${resp.status.value})"))
            } else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Player-side: optionally update the guest's display name before joining.
     * Lets the joiner type a Kahoot-style nickname so they show up correctly
     * on the host's roster even if they hadn't been pre-invited.
     */
    suspend fun setGuestName(guestId: String, name: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("Name required"))
        return try {
            val resp = client.patch("$url/rest/v1/guests?id=eq.$guestId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("{\"name\":\"${esc(trimmed)}\"}")
            }
            if (resp.status.value !in 200..299) {
                Result.failure(RuntimeException("Name PATCH failed (${resp.status.value})"))
            } else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Player-side: additively register this guest as "joined" on the session.
     * Read-modify-write because PostgREST has no built-in JSONB array-append;
     * the host's lobby polls the row and re-renders. Idempotent — re-joining
     * is a no-op.
     */
    suspend fun joinSession(sessionId: String, guestId: String): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        return try {
            val getResp = client.get(
                "$url/rest/v1/trivia_sessions?id=eq.$sessionId&select=joinedPlayerIds"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (getResp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Join lookup failed (${getResp.status.value})"))
            }
            val raw = getResp.bodyAsText()
            // Tiny ad-hoc parser — the payload is a 1-element array of
            // `{ "joinedPlayerIds": [...] }`. Avoid pulling a full JSON tree
            // dep for this one field.
            val list = parseJoinedPlayerIds(raw)
            if (guestId in list) return Result.success(Unit)
            val merged = list + guestId
            val newJson = merged.joinToString(",", "[", "]") { "\"${esc(it)}\"" }
            val patchResp = client.patch(
                "$url/rest/v1/trivia_sessions?id=eq.$sessionId"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody("{\"joinedPlayerIds\":$newJson}")
            }
            if (patchResp.status.value !in 200..299) {
                Result.failure(RuntimeException("Join PATCH failed (${patchResp.status.value})"))
            } else Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Trip-scoped poll for the most recent unfinished session. Used by the
     * Games tab to show a "Trivia is live — Join" banner so guests don't
     * have to be told over text that the game started.
     *
     * "Unfinished" = `finalized = false` AND phase != FINAL. Returns null
     * when there's nothing live so the banner can stay hidden.
     */
    suspend fun fetchActiveSessionForTrip(tripId: String): Result<TriviaSession?> {
        if (url.isBlank()) return Result.success(null)
        return try {
            val resp = client.get(
                "$url/rest/v1/trivia_sessions" +
                    "?tripId=eq.$tripId" +
                    "&finalized=eq.false" +
                    "&phase=neq.final" +
                    "&order=createdAt.desc&limit=1"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException(
                    "Active-session poll failed (${resp.status.value})"
                ))
            }
            val list = json.decodeFromString(
                ListSerializer(TriviaSession.serializer()), resp.bodyAsText()
            )
            Result.success(list.firstOrNull())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only. Update phase/currentQuestionIdx/phaseDeadline/questionStartedAt.
     * Pass null for fields you don't want to change.
     */
    suspend fun updateSession(
        sessionId: String,
        phase: String? = null,
        currentQuestionIdx: Int? = null,
        phaseDeadline: Long? = null,
        questionStartedAt: Long? = null,
        clearDeadline: Boolean = false,
        clearQuestionStartedAt: Boolean = false,
        finalized: Boolean? = null,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val fields = mutableListOf<Pair<String, String>>()
        phase?.let { fields += "phase" to jsonStr(it) }
        currentQuestionIdx?.let { fields += "currentQuestionIdx" to "$it" }
        if (clearDeadline) fields += "phaseDeadline" to "null"
        else phaseDeadline?.let { fields += "phaseDeadline" to "$it" }
        if (clearQuestionStartedAt) fields += "questionStartedAt" to "null"
        else questionStartedAt?.let { fields += "questionStartedAt" to "$it" }
        finalized?.let { fields += "finalized" to if (it) "true" else "false" }
        if (fields.isEmpty()) return Result.success(Unit)
        val body = buildJson(*fields.toTypedArray())
        return try {
            val resp = client.patch("$url/rest/v1/trivia_sessions?id=eq.$sessionId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException("Update session failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Host-only. Delete the session and (via cascade) its answers. */
    suspend fun deleteSession(sessionId: String): Result<Unit> {
        if (url.isBlank()) return Result.success(Unit)
        return try {
            client.delete("$url/rest/v1/trivia_sessions?id=eq.$sessionId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── Answers ──────────────────────────────────────────────────────────────

    /**
     * Guest-side. POST one answer. Server's UNIQUE constraint on
     * (sessionId, questionIdx, guestId) rejects re-submissions.
     */
    suspend fun submitAnswer(
        sessionId: String,
        contestId: String,
        questionIdx: Int,
        guestId: String,
        choiceIdx: Int,
        answeredAt: Long,
        isCorrect: Boolean,
        points: Int,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "sessionId" to jsonStr(sessionId),
            "contestId" to jsonStr(contestId),
            "questionIdx" to "$questionIdx",
            "guestId" to jsonStr(guestId),
            "choiceIdx" to "$choiceIdx",
            "answeredAt" to "$answeredAt",
            "isCorrect" to if (isCorrect) "true" else "false",
            "points" to "$points",
        )
        return try {
            val resp = client.post("$url/rest/v1/trivia_answers") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else {
                // 409 = already answered. Don't treat as an error — guests
                // may double-tap; still surface other failures.
                val txt = resp.bodyAsText().take(200)
                if (resp.status.value == 409 || txt.contains("duplicate")) Result.success(Unit)
                else Result.failure(RuntimeException("Submit answer failed (${resp.status.value}): $txt"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Host-only. After reveal, the host re-judges each player's choice using
     * the local question bank (which holds the correct index) and PATCHes
     * the answer row with the real `isCorrect` + `points`. This is what
     * lets players see accurate scores on their own phones.
     */
    suspend fun rejudgeAnswer(
        answerId: String,
        isCorrect: Boolean,
        points: Int,
    ): Result<Unit> {
        if (url.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        val body = buildJson(
            "isCorrect" to if (isCorrect) "true" else "false",
            "points" to "$points",
        )
        return try {
            val resp = client.patch("$url/rest/v1/trivia_answers?id=eq.$answerId") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) Result.success(Unit)
            else Result.failure(RuntimeException("Rejudge failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Fetch all answers for a session (host uses this to render leaderboard). */
    suspend fun fetchAnswers(sessionId: String): Result<List<TriviaAnswer>> {
        if (url.isBlank()) return Result.success(emptyList())
        return try {
            val resp = client.get(
                "$url/rest/v1/trivia_answers?sessionId=eq.$sessionId&order=answeredAt.asc"
            ) {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value !in 200..299) {
                return Result.failure(RuntimeException("Fetch answers failed (${resp.status.value}): ${resp.bodyAsText().take(200)}"))
            }
            val list = json.decodeFromString(
                ListSerializer(TriviaAnswer.serializer()), resp.bodyAsText()
            )
            Result.success(list)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ── JSON helpers ─────────────────────────────────────────────────────────

    private fun esc(s: String): String =
        s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")

    private fun jsonStr(s: String): String = "\"${esc(s)}\""

    private fun buildJson(vararg fields: Pair<String, String>): String =
        fields.joinToString(prefix = "{", postfix = "}") { (k, v) -> "\"$k\":$v" }

    /** Extracts the joinedPlayerIds array from a PostgREST list response.
     *  The body looks like `[{"joinedPlayerIds":["a","b"]}]` — we don't want
     *  to pay for a full JSON parser when we already string-build elsewhere. */
    private fun parseJoinedPlayerIds(raw: String): List<String> {
        val arrStart = raw.indexOf("\"joinedPlayerIds\"")
        if (arrStart < 0) return emptyList()
        val open = raw.indexOf('[', arrStart)
        val close = raw.indexOf(']', open)
        if (open < 0 || close < 0) return emptyList()
        val inner = raw.substring(open + 1, close).trim()
        if (inner.isEmpty()) return emptyList()
        return inner.split(',').mapNotNull { part ->
            val t = part.trim()
            if (t.length < 2 || !t.startsWith("\"") || !t.endsWith("\"")) null
            else t.substring(1, t.length - 1)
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
