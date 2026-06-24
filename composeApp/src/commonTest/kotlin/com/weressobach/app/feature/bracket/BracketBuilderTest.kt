package com.weressobach.app.feature.bracket

import com.weressobach.app.model.BracketMatch
import com.weressobach.app.model.BracketRound
import com.weressobach.app.model.BracketState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * End-to-end coverage for single-elim bracket construction + bye propagation.
 *
 * The key invariant: every real player must have a path to the final, even
 * when their round-0 opponent is a bye AND the parallel round-0 match is
 * an all-bye pair (no winner). The original implementation only resolved
 * byes at round 0, so 5- and 6-player brackets would orphan a semifinalist.
 */
class BracketBuilderTest {

    // ── 2 players: trivial 1-round bracket ──────────────────────────────
    @Test
    fun twoPlayers_singleFinal_noByes() {
        val s = buildBracket("c", listOf("A", "B"))
        assertEquals(1, s.rounds.size)
        val final = s.rounds[0].matches.single()
        assertEquals("A", final.playerA)
        assertEquals("B", final.playerB)
        assertNull(final.winnerId)
    }

    // ── 3 players: one round-0 bye, advance to final ────────────────────
    @Test
    fun threePlayers_oneByeInRound0_advancesToFinal() {
        val s = buildBracket("c", listOf("A", "B", "C"))
        // Round 0: 2 matches. M0: A vs B, M1: C vs bye → C auto-advances.
        val r0 = s.rounds[0].matches
        assertEquals(2, r0.size)
        assertEquals("A", r0[0].playerA)
        assertEquals("B", r0[0].playerB)
        assertNull(r0[0].winnerId)
        assertEquals("C", r0[1].playerA)
        assertNull(r0[1].playerB)
        assertEquals("C", r0[1].winnerId)

        // Round 1 final: C waits for the winner of M0.
        val final = s.rounds[1].matches.single()
        assertNull(final.playerA) // M0 winner unknown yet
        assertEquals("C", final.playerB)
        assertNull(final.winnerId)
    }

    // ── 4 players: clean bracket, no byes ───────────────────────────────
    @Test
    fun fourPlayers_cleanBracket() {
        val s = buildBracket("c", listOf("A", "B", "C", "D"))
        assertEquals(2, s.rounds.size)
        assertEquals(2, s.rounds[0].matches.size)
        assertEquals(1, s.rounds[1].matches.size)
        assertTrue(s.rounds[0].matches.all { it.winnerId == null })
        assertNull(s.rounds[1].matches.single().playerA)
        assertNull(s.rounds[1].matches.single().playerB)
    }

    // ── 5 players: the original bug ─────────────────────────────────────
    // Round 0 has an all-bye match (slots 6 & 7 are both empty). That match
    // produces no winner, which used to leave the bye-advancing semifinalist
    // with a phantom null opponent and no way to reach the final.
    @Test
    fun fivePlayers_byeSemifinalistAutoAdvancesToFinal() {
        val s = buildBracket("c", listOf("A", "B", "C", "D", "E"))
        assertEquals(3, s.rounds.size, "8-slot bracket → 3 rounds")

        val r0 = s.rounds[0].matches
        assertEquals(4, r0.size)
        assertEquals("A" to "B", r0[0].playerA to r0[0].playerB)
        assertEquals("C" to "D", r0[1].playerA to r0[1].playerB)
        // E gets a bye, the last match is all-bye.
        assertEquals("E", r0[2].playerA); assertNull(r0[2].playerB); assertEquals("E", r0[2].winnerId)
        assertNull(r0[3].playerA); assertNull(r0[3].playerB); assertNull(r0[3].winnerId)

        val semis = s.rounds[1].matches
        assertEquals(2, semis.size)
        // Semi 0 has no players yet (waiting on M0 and M1 winners).
        assertNull(semis[0].playerA); assertNull(semis[0].playerB); assertNull(semis[0].winnerId)
        // Semi 1: E walks in via the all-bye match.
        assertEquals("E", semis[1].playerA)
        assertNull(semis[1].playerB)
        assertEquals("E", semis[1].winnerId, "E must auto-advance to the final")

        val final = s.rounds[2].matches.single()
        assertNull(final.playerA, "waiting for the other semifinalist")
        assertEquals("E", final.playerB, "E is already in the final")
    }

    // ── 6 players: byes pad at the END, so the last match is all-bye ────
    // Layout: [A,B] [C,D] [E,F] [bye,bye] — three real round-0 games plus
    // one all-bye match. The winner of M2 walks straight into the final.
    @Test
    fun sixPlayers_lastMatchAllBye_M2WinnerWalksToFinal() {
        var s = buildBracket("c", listOf("A", "B", "C", "D", "E", "F"))
        val r0 = s.rounds[0].matches
        assertEquals("E", r0[2].playerA)
        assertEquals("F", r0[2].playerB)
        assertNull(r0[2].winnerId, "E vs F is a real match — no winner until played")
        assertNull(r0[3].playerA); assertNull(r0[3].playerB); assertNull(r0[3].winnerId)

        // Until M2 resolves, semi M1 stays empty.
        val initialSemiM1 = s.rounds[1].matches[1]
        assertNull(initialSemiM1.playerA); assertNull(initialSemiM1.playerB)
        assertNull(initialSemiM1.winnerId)

        // Pick the M2 winner; they must auto-advance to the final.
        s = s.pickWinner(0, 2, "E")
        val semiM1 = s.rounds[1].matches[1]
        assertEquals("E", semiM1.playerA)
        assertNull(semiM1.playerB)
        assertEquals("E", semiM1.winnerId, "winner of M2 walks past the all-bye match")
        assertEquals("E", s.rounds[2].matches.single().playerB)
    }

    // ── 7 players: three byes ───────────────────────────────────────────
    @Test
    fun sevenPlayers_threeByes() {
        val s = buildBracket("c", listOf("A", "B", "C", "D", "E", "F", "G"))
        val r0 = s.rounds[0].matches
        // Layout: [A,B] [C,D] [E,F] [G,bye] → G auto-advances.
        assertNull(r0[0].winnerId)
        assertNull(r0[1].winnerId)
        assertNull(r0[2].winnerId)
        assertEquals("G", r0[3].winnerId)
        // No all-bye matches, so no further auto-advance.
        assertTrue(s.rounds[1].matches.all { it.winnerId == null })
    }

    // ── 8 players: perfectly balanced ───────────────────────────────────
    @Test
    fun eightPlayers_noByesAtAll() {
        val s = buildBracket("c", listOf("A", "B", "C", "D", "E", "F", "G", "H"))
        assertEquals(3, s.rounds.size)
        assertTrue(s.rounds.flatMap { it.matches }.all { it.winnerId == null })
    }

    // ── Cascade with manual winner picks ────────────────────────────────
    @Test
    fun cascadePropagatesPickedWinnersForward() {
        // 4 players, pick both semifinal winners, verify final is populated.
        var s = buildBracket("c", listOf("A", "B", "C", "D"))
        s = s.pickWinner(roundIdx = 0, matchIdx = 0, winner = "B")
        s = s.pickWinner(roundIdx = 0, matchIdx = 1, winner = "C")
        val final = s.rounds[1].matches.single()
        assertEquals("B", final.playerA)
        assertEquals("C", final.playerB)
    }

    // ── Cascade clears stale downstream winners when a pick flips ───────
    @Test
    fun changingEarlyWinnerClearsDownstream() {
        var s = buildBracket("c", listOf("A", "B", "C", "D"))
        s = s.pickWinner(0, 0, "B")
        s = s.pickWinner(0, 1, "C")
        s = s.pickWinner(1, 0, "B")
        assertEquals("B", s.rounds[1].matches[0].winnerId)
        // Flip the round-0 M0 winner — final must no longer claim B as champion.
        s = s.pickWinner(0, 0, "A")
        val final = s.rounds[1].matches.single()
        assertEquals("A", final.playerA)
        assertNull(final.winnerId, "stale champion must be cleared")
    }

    // ── 5-player end-to-end: full tournament play through to a champion ─
    @Test
    fun fivePlayers_fullTournamentReachesChampion() {
        var s = buildBracket("c", listOf("A", "B", "C", "D", "E"))
        // Round 0: pick A and C (E already auto-advanced).
        s = s.pickWinner(0, 0, "A")
        s = s.pickWinner(0, 1, "C")
        // Semi 0: A vs C, pick A.
        val semi0 = s.rounds[1].matches[0]
        assertEquals("A", semi0.playerA); assertEquals("C", semi0.playerB)
        s = s.pickWinner(1, 0, "A")
        // Final should now be A vs E.
        val final = s.rounds[2].matches.single()
        assertEquals("A", final.playerA)
        assertEquals("E", final.playerB)
        s = s.pickWinner(2, 0, "E")
        assertEquals("E", s.rounds[2].matches.single().winnerId)
    }
}

/** Test helper that mirrors what the BracketRunner UI does when a winner is
 *  picked: update the winnerId on a specific match, then re-cascade. */
private fun BracketState.pickWinner(roundIdx: Int, matchIdx: Int, winner: String): BracketState {
    val newRounds = rounds.toMutableList()
    val r = newRounds[roundIdx]
    val newMatches = r.matches.toMutableList()
    newMatches[matchIdx] = newMatches[matchIdx].copy(winnerId = winner)
    newRounds[roundIdx] = r.copy(matches = newMatches)
    return copy(rounds = cascadeWinners(newRounds))
}
