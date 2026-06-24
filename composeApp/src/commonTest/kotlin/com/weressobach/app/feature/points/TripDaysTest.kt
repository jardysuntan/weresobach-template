package com.weressobach.app.feature.points

import com.weressobach.app.model.PointsCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Validates trip-day enumeration + the per-day / cross-day aggregation that
 * the points counter relies on (migration 014 originally for drinks, 018
 * carried over to points_counts). The fairness invariant: a row tagged
 * with one day should never bleed into another day's total, AND the
 * "All days" view should sum across them including legacy untagged rows.
 */
class TripDaysTest {

    @Test
    fun enumerateTripDays_threeDayTrip() {
        val days = enumerateTripDays("2026-05-27", "2026-05-29")
        assertEquals(listOf("2026-05-27", "2026-05-28", "2026-05-29"), days)
    }

    @Test
    fun enumerateTripDays_singleDay() {
        val days = enumerateTripDays("2026-05-27", "2026-05-27")
        assertEquals(listOf("2026-05-27"), days)
    }

    @Test
    fun enumerateTripDays_crossesMonth() {
        val days = enumerateTripDays("2026-04-30", "2026-05-02")
        assertEquals(listOf("2026-04-30", "2026-05-01", "2026-05-02"), days)
    }

    @Test
    fun enumerateTripDays_crossesLeapDay() {
        val days = enumerateTripDays("2024-02-28", "2024-03-01")
        assertEquals(listOf("2024-02-28", "2024-02-29", "2024-03-01"), days)
    }

    @Test
    fun enumerateTripDays_endBeforeStartReturnsEmpty() {
        val days = enumerateTripDays("2026-05-29", "2026-05-27")
        assertTrue(days.isEmpty())
    }

    @Test
    fun enumerateTripDays_malformedReturnsEmpty() {
        assertTrue(enumerateTripDays("", "").isEmpty())
        assertTrue(enumerateTripDays("not-a-date", "2026-05-01").isEmpty())
    }

    // ── Aggregation ─────────────────────────────────────────────────────

    private fun row(guest: String, col: String, day: String?, count: Double) =
        PointsCount(
            id = "${guest}_${col}_${day ?: "untagged"}",
            playerId = guest,
            columnKey = col,
            count = count,
            dayDate = day,
        )

    @Test
    fun guestTotal_perDay_onlyCountsThatDay() {
        val counts = listOf(
            row("alice", "water", "2026-05-27", 3.0),
            row("alice", "water", "2026-05-28", 5.0),
            row("bob",   "water", "2026-05-27", 7.0),
        )
        assertEquals(3.0, guestTotal(counts, "alice", "water", "2026-05-27"))
        assertEquals(5.0, guestTotal(counts, "alice", "water", "2026-05-28"))
        assertEquals(0.0, guestTotal(counts, "alice", "water", "2026-05-29"))
    }

    @Test
    fun guestTotal_allDays_sumsAcrossEverything() {
        val counts = listOf(
            row("alice", "water",  "2026-05-27", 3.0),
            row("alice", "water",  "2026-05-28", 5.0),
            row("alice", "water",  "2026-05-29", 1.0),
            row("alice", "kudos",  "2026-05-27", 100.0), // wrong column
        )
        // null day = "All days" view — sums every dayDate for the pair
        assertEquals(9.0, guestTotal(counts, "alice", "water", null))
    }

    @Test
    fun guestTotal_allDays_includesLegacyUntaggedRows() {
        // Pre-migration rows have dayDate=null. The "All days" view must
        // include them so historical data isn't hidden.
        val counts = listOf(
            row("alice", "water", null, 4.0),         // legacy
            row("alice", "water", "2026-05-27", 2.0), // post-migration
        )
        assertEquals(6.0, guestTotal(counts, "alice", "water", null))
    }

    @Test
    fun guestTotal_perDay_excludesLegacyUntaggedRows() {
        // Per-day view should NOT pull in legacy untagged rows (we don't
        // know which day they belong to — surfacing them under one specific
        // day would be misleading).
        val counts = listOf(
            row("alice", "water", null, 99.0),
            row("alice", "water", "2026-05-27", 2.0),
        )
        assertEquals(2.0, guestTotal(counts, "alice", "water", "2026-05-27"))
    }

    @Test
    fun guestTotal_fractionalCounts() {
        // PointsCount.count is Double so half-step increments (0.5) work
        // natively without the old shot-tick hack.
        val counts = listOf(
            row("alice", "miles", "2026-05-27", 1.5),
            row("alice", "miles", "2026-05-28", 0.5),
        )
        assertEquals(2.0, guestTotal(counts, "alice", "miles", null))
    }

    @Test
    fun guestTotal_zeroWhenNothingMatches() {
        val counts = listOf(row("alice", "water", "2026-05-27", 3.0))
        assertEquals(0.0, guestTotal(counts, "bob",   "water", "2026-05-27"))
        assertEquals(0.0, guestTotal(counts, "alice", "kudos", "2026-05-27"))
    }
}
