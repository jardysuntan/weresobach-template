package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Kahoot-style trivia game state. Host phone owns the question bank
 * (TriviaQuestionBank, stored locally) and drives the session phase
 * transitions. Live answers + phase broadcast flow through Supabase
 * (trivia_sessions + trivia_answers) so each guest can answer from
 * their own phone — this is the only game-runner state that isn't
 * purely local, because Kahoot requires per-device input.
 *
 * Scoring formula matches Kahoot exactly (see TriviaScoring.kt):
 *   - Correct: round(1000 * (1 - (responseTime / timeLimit) / 2))
 *   - Double-points question: multiplied by 2
 *   - Streak bonus: +100 for each consecutive correct (Kahoot caps at 500;
 *     we match), reset on miss.
 *   - Wrong or no answer: 0 points.
 */

const val TRIVIA_CHOICE_COUNT = 4
const val TRIVIA_MAX_POINTS_PER_Q = 1000
const val TRIVIA_DOUBLE_POINTS_MULT = 2
const val TRIVIA_STREAK_BONUS_STEP = 100
const val TRIVIA_STREAK_BONUS_CAP = 500

/** Session phase. Mirrors a real Kahoot flow. */
object TriviaPhase {
    const val LOBBY = "lobby"               // waiting for host to press Start
    const val INTRO = "intro"               // 3-sec "Get ready" countdown
    const val QUESTION = "question"         // accepting answers
    const val REVEAL = "reveal"             // showing correct answer + splits
    const val LEADERBOARD = "leaderboard"   // standings between questions
    const val FINAL = "final"               // final podium
}

@Serializable
data class TriviaChoice(
    val idx: Int,           // 0..3 — Kahoot's red/blue/yellow/green
    val text: String = "",
)

@Serializable
data class TriviaQuestion(
    val id: String,
    val prompt: String = "",
    val choices: List<TriviaChoice> = (0 until TRIVIA_CHOICE_COUNT).map { TriviaChoice(it) },
    /** Index into [choices] of the single correct answer. */
    val correctIdx: Int = 0,
    /** Seconds the player has to answer. Kahoot allows 5-240; default 20. */
    val timeLimitSec: Int = 20,
    /** Double-points question. 2x multiplier on the speed-based score. */
    val doublePoints: Boolean = false,
)

/** Host's editable question bank. Persisted via TriviaLocalStore per contest. */
@Serializable
data class TriviaQuestionBank(
    val contestId: String,
    val questions: List<TriviaQuestion> = emptyList(),
    /** GuestIds the host invited into this session. Empty until host picks. */
    val playerIds: List<String> = emptyList(),
)

/**
 * Active session row in Supabase `trivia_sessions`. One row per (contest, run).
 * Host updates phase + currentQuestionIdx as the game advances; players read
 * via realtime or short polling.
 */
@Serializable
data class TriviaSession(
    val id: String,
    val contestId: String,
    val tripId: String,
    val hostGuestId: String,
    /** -1 in lobby/final; 0..N-1 during play. */
    val currentQuestionIdx: Int = -1,
    val phase: String = TriviaPhase.LOBBY,
    /** Epoch ms when [phase] auto-advances (only set in INTRO/QUESTION). */
    val phaseDeadline: Long? = null,
    /** Epoch ms when the current QUESTION phase started — used by clients
     *  for response-time calc. Null outside QUESTION. */
    val questionStartedAt: Long? = null,
    val createdAt: Long = 0L,
    val finalized: Boolean = false,
    /** Guests who have opened TriviaPlayerScreen on this session and PATCHed
     *  themselves in (migration 015). Host's lobby panel renders checkmarks
     *  next to invited players when their id appears here. */
    val joinedPlayerIds: List<String> = emptyList(),
    /** Prompts + choices broadcast to every player so each phone shows the
     *  question itself (migration 016). NEVER includes correctIdx — that
     *  stays on the host's local TriviaQuestionBank. */
    val questionsPublic: List<TriviaQuestionPublic> = emptyList(),
)

/** Trivia question metadata broadcast to every player's phone so each
 *  device can render the question + reveal the correct answer in-screen.
 *  Includes [correctIdx] — players' UI hides it during QUESTION phase and
 *  only surfaces it after the host advances to REVEAL. This is honor-system
 *  privacy (a determined player could intercept the JSON), which is fine
 *  for a party trip app. */
@Serializable
data class TriviaQuestionPublic(
    val idx: Int,
    val prompt: String = "",
    val choices: List<String> = emptyList(),
    val doublePoints: Boolean = false,
    val correctIdx: Int = 0,
)

/** One guest's answer to one question. Row in Supabase `trivia_answers`.
 *  Unique on (sessionId, questionIdx, guestId) so guests can't re-answer. */
@Serializable
data class TriviaAnswer(
    val id: String,
    val sessionId: String,
    val contestId: String,
    val questionIdx: Int,
    val guestId: String,
    val choiceIdx: Int,
    val answeredAt: Long,
    val isCorrect: Boolean,
    val points: Int,
)

/** Aggregated leaderboard row computed locally from trivia_answers. */
data class TriviaScore(
    val guestId: String,
    val totalPoints: Int,
    val streak: Int,
    val correctCount: Int,
    val answeredCount: Int,
)
