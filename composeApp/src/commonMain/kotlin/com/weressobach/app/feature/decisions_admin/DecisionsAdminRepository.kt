package com.weressobach.app.feature.decisions_admin

import com.weressobach.app.data.ConfigRepository
import com.weressobach.app.data.SupabaseConfig
import com.weressobach.app.model.Decision
import com.weressobach.app.model.DecisionStatus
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

class DecisionsAdminRepository(
    private val configRepository: ConfigRepository,
    private val supabase: SupabaseConfig = SupabaseConfig,
) {
    private val client = HttpClient()
    private val supabaseUrl: String get() = SupabaseConfig.URL
    private val anonKey: String get() = SupabaseConfig.ANON_KEY

    suspend fun addDecision(
        tripId: String,
        question: String,
        options: List<String>,
        ownerId: String?,
        deadline: String?,
        notes: String?,
    ): Result<Decision> {
        if (supabaseUrl.isBlank()) return Result.failure(IllegalStateException("Supabase not configured"))
        if (question.isBlank()) return Result.failure(IllegalArgumentException("Question is required"))
        val id = generateId()
        val body = buildJson(
            "id" to jsonStr(id),
            "tripId" to jsonStr(tripId),
            "question" to jsonStr(question.trim()),
            "options" to jsonArray(options),
            "deadline" to jsonNullableStr(deadline),
            "status" to jsonStr("open"),
            "ownerId" to jsonNullableStr(ownerId),
            "notes" to jsonNullableStr(notes),
        )
        return try {
            val resp = client.post("$supabaseUrl/rest/v1/decisions") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.loadTrip(tripId)
                Result.success(Decision(
                    id = id, question = question.trim(), options = options,
                    ownerId = ownerId, deadline = deadline, notes = notes,
                    status = DecisionStatus.OPEN,
                ))
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun updateDecision(d: Decision): Result<Unit> {
        val statusStr = when (d.status) {
            DecisionStatus.OPEN -> "open"
            DecisionStatus.SHORTLIST -> "shortlist"
            DecisionStatus.LOCKED -> "locked"
        }
        val body = buildJson(
            "question" to jsonStr(d.question.trim()),
            "options" to jsonArray(d.options),
            "deadline" to jsonNullableStr(d.deadline),
            "status" to jsonStr(statusStr),
            "ownerId" to jsonNullableStr(d.ownerId),
            "notes" to jsonNullableStr(d.notes),
            "finalSelection" to jsonNullableStr(d.finalSelection),
        )
        return try {
            val resp = client.patch("$supabaseUrl/rest/v1/decisions?id=eq.${d.id}") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    suspend fun deleteDecision(id: String): Result<Unit> {
        return try {
            val resp = client.delete("$supabaseUrl/rest/v1/decisions?id=eq.$id") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $anonKey")
            }
            if (resp.status.value in 200..299) {
                configRepository.getCurrentTripId()?.let { configRepository.loadTrip(it) }
                Result.success(Unit)
            } else Result.failure(RuntimeException("HTTP ${resp.status.value}: ${resp.bodyAsText().take(200)}"))
        } catch (e: Exception) { Result.failure(e) }
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n").replace("\r", "")
    private fun jsonStr(s: String) = "\"${esc(s)}\""
    private fun jsonNullableStr(s: String?): String {
        val t = s?.trim()
        return if (t.isNullOrEmpty()) "null" else "\"${esc(t)}\""
    }
    private fun jsonArray(xs: List<String>) = xs.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
    private fun buildJson(vararg fields: Pair<String, String>) =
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
            val a = "0123456789abcdef"[(v shr 4) and 0xF]; val b = "0123456789abcdef"[v and 0xF]
            "$a$b"
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }
}
