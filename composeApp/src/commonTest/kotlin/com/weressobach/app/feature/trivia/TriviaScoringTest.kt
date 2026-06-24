package com.weressobach.app.feature.trivia

import com.weressobach.app.model.TRIVIA_STREAK_BONUS_CAP
import com.weressobach.app.model.TRIVIA_STREAK_BONUS_STEP
import com.weressobach.app.model.TriviaAnswer
import com.weressobach.app.model.TriviaChoice
import com.weressobach.app.model.TriviaQuestion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Validates the Kahoot scoring formula exactly:
 *
 *   score = round(1000 * (1 - (responseTime / timeLimit) / 2))
 *
 * Boundary cases:
 *   - t=0:         1000 pts
 *   - t=½ limit:   750 pts
 *   - t=full:      500 pts
 *   - wrong:       0
 *   - no answer:   0
 *   - double pts:  ×2
 *   - streak:      +100 per consecutive correct, capped at +500
 */
class TriviaScoringTest {

    @Test
    fun fullPointsAtInstantAnswer() {
        val s = kahootScore(
            isCorrect = true,
            responseTimeMs = 0L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(1000, s)
    }

    @Test
    fun halfwayThroughGivesThreeQuarters() {
        // t = limit/2 → 1000 * (1 - 0.25) = 750
        val s = kahootScore(
            isCorrect = true,
            responseTimeMs = 10_000L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(750, s)
    }

    @Test
    fun lastPossibleMomentGivesHalf() {
        // t = limit → 1000 * (1 - 0.5) = 500
        val s = kahootScore(
            isCorrect = true,
            responseTimeMs = 20_000L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(500, s)
    }

    @Test
    fun wrongAnswerScoresZeroEvenInstant() {
        val s = kahootScore(
            isCorrect = false,
            responseTimeMs = 0L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(0, s)
    }

    @Test
    fun overTimeClampsToFullLimit() {
        // Response captured slightly after the deadline shouldn't dip below
        // 500 pts (server clamps; we do too).
        val s = kahootScore(
            isCorrect = true,
            responseTimeMs = 999_999L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(500, s)
    }

    @Test
    fun negativeResponseTimeClampsToZero() {
        // Defensive: clock skew could push responseTime negative if
        // questionStartedAt > answeredAt. Score must stay at 1000.
        val s = kahootScore(
            isCorrect = true,
            responseTimeMs = -500L,
            timeLimitSec = 20,
            doublePoints = false,
        )
        assertEquals(1000, s)
    }

    @Test
    fun doublePointsMultipliesByTwo() {
        val normal = kahootScore(true, 5_000L, 10, doublePoints = false)
        val double = kahootScore(true, 5_000L, 10, doublePoints = true)
        assertEquals(normal * 2, double)
    }

    @Test
    fun zeroTimeLimitScoresZero() {
        // Defensive: shouldn't crash on degenerate timeLimit=0.
        assertEquals(0, kahootScore(true, 100L, 0, false))
    }

    // ── streak bonus ─────────────────────────────────────────────────────────

    @Test
    fun streakStartsAtSecondConsecutiveCorrect() {
        // Kahoot tiers: first correct gives no bonus, second gives +100,
        // third +200, etc.
        assertEquals(0, streakBonus(0))
        assertEquals(0, streakBonus(1))
        assertEquals(TRIVIA_STREAK_BONUS_STEP, streakBonus(2))
        assertEquals(TRIVIA_STREAK_BONUS_STEP * 2, streakBonus(3))
    }

    @Test
    fun streakCapsAtMax() {
        val cap = TRIVIA_STREAK_BONUS_CAP
        // (6-1)*100 = 500 → first hit at cap
        assertEquals(cap, streakBonus(6))
        assertEquals(cap, streakBonus(10))
        assertEquals(cap, streakBonus(99))
    }

    // ── leaderboard integration ──────────────────────────────────────────────

    @Test
    fun leaderboardSumsPointsAndStreakBonus() {
        val q1 = TriviaQuestion(id = "q1", correctIdx = 0, timeLimitSec = 20,
            choices = (0..3).map { TriviaChoice(it, "c$it") })
        val q2 = TriviaQuestion(id = "q2", correctIdx = 1, timeLimitSec = 20,
            choices = (0..3).map { TriviaChoice(it, "c$it") })
        val q3 = TriviaQuestion(id = "q3", correctIdx = 2, timeLimitSec = 20,
            choices = (0..3).map { TriviaChoice(it, "c$it") })

        // Alice: 3-for-3, instant on each.
        // Bob: only Q1 right, very slow.
        val answers = listOf(
            TriviaAnswer("a1", "s", "c", 0, "alice", 0, 0L, true, 1000),
            TriviaAnswer("a2", "s", "c", 1, "alice", 1, 0L, true, 1000),
            TriviaAnswer("a3", "s", "c", 2, "alice", 2, 0L, true, 1000),
            TriviaAnswer("b1", "s", "c", 0, "bob",   0, 0L, true, 500),
            TriviaAnswer("b2", "s", "c", 1, "bob",   0, 0L, false, 0),  // wrong
            TriviaAnswer("b3", "s", "c", 2, "bob",   2, 0L, true, 1000),
        )

        val board = computeLeaderboard(answers, listOf(q1, q2, q3), listOf("alice", "bob"))
        val alice = board.first { it.guestId == "alice" }
        val bob = board.first { it.guestId == "bob" }

        // Alice: Q1 = 1000 + 0 (streak=1), Q2 = 1000 + 100 (streak=2),
        //        Q3 = 1000 + 200 (streak=3). Total = 3300, streak 3.
        assertEquals(3300, alice.totalPoints)
        assertEquals(3, alice.streak)
        // Bob: Q1 = 500 + 0 (streak=1), Q2 wrong (0, streak resets),
        //      Q3 = 1000 + 0 (streak=1 again). Total = 1500, streak 1.
        assertEquals(1500, bob.totalPoints)
        assertEquals(1, bob.streak)

        // Alice should be ranked first.
        assertEquals("alice", board.first().guestId)
    }

    @Test
    fun leaderboardIncludesPlayersWhoNeverAnswered() {
        val q = TriviaQuestion(id = "q1", correctIdx = 0, timeLimitSec = 20)
        val board = computeLeaderboard(emptyList(), listOf(q), listOf("alice", "bob"))
        assertEquals(2, board.size)
        assertTrue(board.all { it.totalPoints == 0 && it.answeredCount == 0 })
    }
}
