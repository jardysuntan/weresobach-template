package com.weressobach.app.feature.trivia

import com.weressobach.app.model.TRIVIA_DOUBLE_POINTS_MULT
import com.weressobach.app.model.TRIVIA_MAX_POINTS_PER_Q
import com.weressobach.app.model.TRIVIA_STREAK_BONUS_CAP
import com.weressobach.app.model.TRIVIA_STREAK_BONUS_STEP
import com.weressobach.app.model.TriviaAnswer
import com.weressobach.app.model.TriviaQuestion
import com.weressobach.app.model.TriviaScore
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Kahoot's exact scoring formula. From the official "How are points
 * calculated in Kahoot!" docs:
 *
 *     score = round(1000 * (1 - (responseTime / timeLimit) / 2))
 *
 * - At t=0 (instant answer): 1000 points
 * - At t=timeLimit (last possible moment): 500 points
 * - Wrong or no answer: 0 points
 * - Double-points questions: ×2 multiplier on the speed score
 * - Streak bonus (added on top): +100 per consecutive correct, capped at +500
 */
fun kahootScore(
    isCorrect: Boolean,
    responseTimeMs: Long,
    timeLimitSec: Int,
    doublePoints: Boolean,
): Int {
    if (!isCorrect) return 0
    if (timeLimitSec <= 0) return 0
    val limitMs = timeLimitSec * 1000L
    // Clamp responseTime to [0, limitMs] so out-of-range never produces negatives.
    val tClamped = max(0L, min(responseTimeMs, limitMs))
    val ratio = tClamped.toDouble() / limitMs.toDouble()
    val base = TRIVIA_MAX_POINTS_PER_Q * (1.0 - ratio / 2.0)
    val rounded = base.roundToInt()
    return if (doublePoints) rounded * TRIVIA_DOUBLE_POINTS_MULT else rounded
}

/**
 * Streak bonus for the Nth consecutive correct.
 *
 * Matches Kahoot's published tiers:
 *   1 correct (i.e. first hit, no chain): 0
 *   2 correct in a row: +100
 *   3 in a row: +200
 *   4 in a row: +300
 *   5 in a row: +400
 *   6+ in a row: +500 (capped)
 */
fun streakBonus(consecutiveCorrect: Int): Int {
    if (consecutiveCorrect < 2) return 0
    val raw = (consecutiveCorrect - 1) * TRIVIA_STREAK_BONUS_STEP
    return min(raw, TRIVIA_STREAK_BONUS_CAP)
}

/**
 * Replay every recorded answer per player in question-index order and
 * rebuild the leaderboard. Pure function — no I/O. The host calls this
 * after each new batch of answer rows comes in.
 *
 * @param answers all rows for this session (any order).
 * @param questions the question bank in display order.
 * @param playerIds all participating guests, even if they haven't answered.
 */
fun computeLeaderboard(
    answers: List<TriviaAnswer>,
    questions: List<TriviaQuestion>,
    playerIds: List<String>,
): List<TriviaScore> {
    val byPlayer = answers.groupBy { it.guestId }
    return playerIds.map { gid ->
        val rows = byPlayer[gid].orEmpty().sortedBy { it.questionIdx }
        var total = 0
        var streak = 0
        var correctCount = 0
        for (row in rows) {
            if (row.isCorrect) {
                streak += 1
                correctCount += 1
                total += row.points + streakBonus(streak)
            } else {
                streak = 0
                total += row.points  // typically 0, but trust the stored value
            }
        }
        TriviaScore(
            guestId = gid,
            totalPoints = total,
            streak = streak,
            correctCount = correctCount,
            answeredCount = rows.size,
        )
    }.sortedByDescending { it.totalPoints }
}

/** Convenience used by both player and host. */
fun isAnswerCorrect(question: TriviaQuestion, choiceIdx: Int): Boolean =
    choiceIdx == question.correctIdx
