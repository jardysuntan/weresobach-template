package com.weressobach.app.feature.trivia

import com.weressobach.app.data.PlatformPreferences
import com.weressobach.app.model.TRIVIA_CHOICE_COUNT
import com.weressobach.app.model.TriviaChoice
import com.weressobach.app.model.TriviaQuestion
import com.weressobach.app.model.TriviaQuestionBank
import kotlinx.serialization.json.Json
import kotlin.random.Random

/**
 * Per-contest local persistence of the host's editable Kahoot-style
 * question bank. The bank is host-private — guests never see the
 * correctIdx in advance. Only the active session phase + prompts go
 * to Supabase.
 */
class TriviaLocalStore(private val prefs: PlatformPreferences) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun key(contestId: String) = "trivia_bank_$contestId"

    fun load(contestId: String): TriviaQuestionBank? {
        val raw = prefs.getString(key(contestId)) ?: return null
        if (raw.isBlank()) return null
        return try {
            json.decodeFromString(TriviaQuestionBank.serializer(), raw)
        } catch (_: Exception) {
            null
        }
    }

    fun save(bank: TriviaQuestionBank) {
        prefs.putString(key(bank.contestId), json.encodeToString(TriviaQuestionBank.serializer(), bank))
    }

    fun clear(contestId: String) {
        prefs.putString(key(contestId), "")
    }
}

// Start small — the host adds more from the editor as they go. Less daunting
// than seeing 10 empty rows at first, and the "+ Add question" affordance is
// right there if they want a longer game.
private const val DEFAULT_QUESTION_COUNT = 3
private const val DEFAULT_TIME_LIMIT_SEC = 20

/** Generate a fresh trivia bank with [DEFAULT_QUESTION_COUNT] blank questions. */
fun buildTriviaSkeleton(contestId: String, playerIds: List<String>): TriviaQuestionBank {
    val questions = (1..DEFAULT_QUESTION_COUNT).map { i ->
        TriviaQuestion(
            id = "tq_${i}_${randomShortId()}",
            prompt = "",
            choices = (0 until TRIVIA_CHOICE_COUNT).map { TriviaChoice(it, "") },
            correctIdx = 0,
            timeLimitSec = DEFAULT_TIME_LIMIT_SEC,
            doublePoints = false,
        )
    }
    return TriviaQuestionBank(
        contestId = contestId,
        questions = questions,
        playerIds = playerIds,
    )
}

internal fun randomShortId(): String {
    val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
    return (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
}
