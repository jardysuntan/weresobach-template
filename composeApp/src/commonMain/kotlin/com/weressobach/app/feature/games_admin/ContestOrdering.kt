package com.weressobach.app.feature.games_admin

import com.weressobach.app.model.Contest
import com.weressobach.app.model.PointLadder

/**
 * Pure helpers for the Olympics-builder reorder UI. Kept separate from the
 * repository so they can be unit-tested without an HTTP client.
 *
 * Contract: the builder lets the host shove a contest up or down one slot,
 * and we re-emit the full list with fresh orderIndex values so the PATCH
 * payload stays simple — one row per contest, one new index each.
 */

/** Sort by orderIndex ascending; ties broken by createdAt to keep stable. */
fun sortContests(contests: List<Contest>): List<Contest> =
    contests.sortedWith(compareBy({ it.orderIndex }, { it.createdAt }, { it.id }))

/**
 * A contest counts as "Optional" (rendered under a separate section header,
 * below the main games) when its effective 1st-place ladder is < 5 pts.
 * Inferred rather than stored on a column — keeps the Filler tier
 * (Yangzi's 3/2/1 ladder) auto-grouped without a schema migration.
 *
 * Falls back to the trip ladder when the contest doesn't override.
 */
fun isOptionalContest(contest: Contest, tripLadder: PointLadder): Boolean {
    val effective = contest.pointLadder ?: tripLadder
    return effective.pointsFor(1) < 5
}

/**
 * Move [contestId] up one slot in display order. Returns a list of
 * (contestId → newOrderIndex) pairs the caller PATCHes — only includes
 * the rows whose index actually changed (typically 2: the moved row and
 * its neighbor). No-op if already at the top or not found.
 */
fun moveUp(contests: List<Contest>, contestId: String): List<Pair<String, Int>> {
    val sorted = sortContests(contests)
    val idx = sorted.indexOfFirst { it.id == contestId }
    if (idx <= 0) return emptyList()
    return swapAndReindex(sorted, idx, idx - 1)
}

/** Mirror of [moveUp] for the other direction. */
fun moveDown(contests: List<Contest>, contestId: String): List<Pair<String, Int>> {
    val sorted = sortContests(contests)
    val idx = sorted.indexOfFirst { it.id == contestId }
    if (idx < 0 || idx >= sorted.lastIndex) return emptyList()
    return swapAndReindex(sorted, idx, idx + 1)
}

/**
 * Rebalance every orderIndex to its position in the sorted list. Useful when
 * the trip has gaps or duplicates (older data from pre-migration-011 clients
 * could leave everything at 0). Returns one (id → index) pair per row that
 * needs a new index.
 */
fun rebalance(contests: List<Contest>): List<Pair<String, Int>> {
    val sorted = sortContests(contests)
    return sorted.mapIndexedNotNull { i, c ->
        if (c.orderIndex == i) null else c.id to i
    }
}

private fun swapAndReindex(
    sorted: List<Contest>,
    a: Int,
    b: Int,
): List<Pair<String, Int>> {
    val mutable = sorted.toMutableList()
    val tmp = mutable[a]
    mutable[a] = mutable[b]
    mutable[b] = tmp
    // Re-emit only the two rows that changed slot; keeping everyone else's
    // orderIndex stable means fewer PATCH round-trips.
    return listOf(
        mutable[a].id to a,
        mutable[b].id to b,
    )
}
