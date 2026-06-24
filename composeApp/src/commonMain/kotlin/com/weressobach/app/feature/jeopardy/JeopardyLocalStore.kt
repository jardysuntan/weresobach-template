package com.weressobach.app.feature.jeopardy

import com.weressobach.app.data.PlatformPreferences
import com.weressobach.app.model.JeopardyCategory
import com.weressobach.app.model.JeopardyCell
import com.weressobach.app.model.JeopardyPlayer
import com.weressobach.app.model.JeopardyState
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Per-contest Jeopardy persistence (local-only, host phone owns it).
 * Final placements get pushed to Supabase via ContestResultsRepository.
 */
class JeopardyLocalStore(private val prefs: PlatformPreferences) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun key(contestId: String) = "jeopardy_$contestId"

    fun load(contestId: String): JeopardyState? {
        val raw = prefs.getString(key(contestId)) ?: return null
        if (raw.isBlank()) return null
        return try {
            json.decodeFromString(JeopardyState.serializer(), raw)
        } catch (_: Exception) {
            null
        }
    }

    fun save(state: JeopardyState) {
        prefs.putString(key(state.contestId), json.encodeToString(state))
    }

    fun clear(contestId: String) {
        prefs.putString(key(contestId), "")
    }
}

private val DEFAULT_VALUES = listOf(100, 200, 300, 400, 500)
private const val DEFAULT_CATEGORY_COUNT = 5

/**
 * Build a fresh question-bank skeleton: [DEFAULT_CATEGORY_COUNT] categories ×
 * [DEFAULT_VALUES.size] cells. Caller fills in category names + cell
 * questions/answers via the editor.
 */
fun buildJeopardySkeleton(contestId: String, playerIds: List<String>): JeopardyState {
    val cats = (1..DEFAULT_CATEGORY_COUNT).map { i ->
        JeopardyCategory(id = "cat_$i", name = "Category $i")
    }
    val cells = cats.flatMap { c ->
        DEFAULT_VALUES.map { v ->
            JeopardyCell(
                id = "${c.id}_$v",
                categoryId = c.id,
                value = v,
                question = "",
                answer = "",
            )
        }
    }
    val players = playerIds.map { JeopardyPlayer(guestId = it) }
    return JeopardyState(contestId = contestId, categories = cats, cells = cells, players = players)
}
