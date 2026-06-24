package com.weressobach.app.feature.games_admin

import com.weressobach.app.model.Contest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ContestOrderingTest {

    private fun c(id: String, idx: Int): Contest =
        Contest(id = id, title = id, orderIndex = idx, createdAt = "")

    // ── sortContests ─────────────────────────────────────────────────────────

    @Test
    fun sortAscendingByOrderIndex() {
        val list = listOf(c("c", 2), c("a", 0), c("b", 1))
        assertEquals(listOf("a", "b", "c"), sortContests(list).map { it.id })
    }

    @Test
    fun ordinalTiesBrokenByCreatedAtThenId() {
        // All three share orderIndex=0 (pre-migration state). Stable
        // ordering must fall back to createdAt then id so the UI doesn't
        // shuffle on every render.
        val list = listOf(
            Contest(id = "z", title = "z", orderIndex = 0, createdAt = "2026-05-01"),
            Contest(id = "a", title = "a", orderIndex = 0, createdAt = "2026-05-02"),
            Contest(id = "m", title = "m", orderIndex = 0, createdAt = "2026-05-01"),
        )
        // createdAt asc, then id asc within same createdAt
        assertEquals(listOf("m", "z", "a"), sortContests(list).map { it.id })
    }

    // ── moveUp ───────────────────────────────────────────────────────────────

    @Test
    fun moveUpSwapsNeighbors() {
        val list = listOf(c("a", 0), c("b", 1), c("c", 2))
        val changes = moveUp(list, "c").toMap()
        // c moves to index 1, b drops to 2; a is untouched
        assertEquals(1, changes["c"])
        assertEquals(2, changes["b"])
        assertEquals(2, changes.size)
    }

    @Test
    fun moveUpAtTopIsNoOp() {
        val list = listOf(c("a", 0), c("b", 1))
        assertTrue(moveUp(list, "a").isEmpty())
    }

    @Test
    fun moveUpUnknownIdIsNoOp() {
        val list = listOf(c("a", 0), c("b", 1))
        assertTrue(moveUp(list, "ghost").isEmpty())
    }

    // ── moveDown ─────────────────────────────────────────────────────────────

    @Test
    fun moveDownSwapsNeighbors() {
        val list = listOf(c("a", 0), c("b", 1), c("c", 2))
        val changes = moveDown(list, "a").toMap()
        // a moves to index 1, b moves to index 0
        assertEquals(1, changes["a"])
        assertEquals(0, changes["b"])
    }

    @Test
    fun moveDownAtBottomIsNoOp() {
        val list = listOf(c("a", 0), c("b", 1))
        assertTrue(moveDown(list, "b").isEmpty())
    }

    // ── rebalance ────────────────────────────────────────────────────────────

    @Test
    fun rebalanceFixesDuplicateZeros() {
        // Pre-migration data — every contest has orderIndex=0. Tie-break by
        // createdAt then id, then emit fresh indices for the rows whose index
        // doesn't already match its sorted position.
        val list = listOf(
            Contest(id = "alpha", title = "alpha", orderIndex = 0, createdAt = "2026-05-03"),
            Contest(id = "beta",  title = "beta",  orderIndex = 0, createdAt = "2026-05-01"),
            Contest(id = "gamma", title = "gamma", orderIndex = 0, createdAt = "2026-05-02"),
        )
        // Sorted order: beta(5/1) → gamma(5/2) → alpha(5/3).
        // beta is already at index 0, so only gamma + alpha need PATCHing.
        val changes = rebalance(list).toMap()
        assertEquals(2, changes.size)
        assertEquals(1, changes["gamma"])
        assertEquals(2, changes["alpha"])
    }

    @Test
    fun rebalanceSkipsAlreadyCorrect() {
        val list = listOf(c("a", 0), c("b", 1), c("c", 2))
        assertTrue(rebalance(list).isEmpty())
    }
}
