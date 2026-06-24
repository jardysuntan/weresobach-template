package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * One row per (guest, columnKey, dayDate) on the trip's points counter.
 * Renamed from DrinkCount on 2026-05-21 as part of the App Store 4.3
 * pivot — table is now `points_counts` and the second key is the
 * configurable [columnKey] (formerly drinkType: shot / beer / …).
 *
 * dayDate is YYYY-MM-DD when the row was scoped to a specific trip day,
 * or null for legacy rows from before migration 014. The leaderboard
 * aggregates by dayDate when one is selected and sums across all rows
 * for the "All days" view.
 *
 * Id format mirrors the scoping: `${guestId}_${columnKey}_${dayDate}` for
 * day-scoped rows so PostgREST merge-duplicates upserts target the right
 * row when increments race across devices.
 */
@Serializable
data class PointsCount(
    val id: String,
    val playerId: String,
    val columnKey: String,
    val count: Double = 0.0,
    val dayDate: String? = null,
)

/**
 * One configurable column on the trip's points counter. The host
 * customizes the list via the admin sheet — they choose what to track
 * (water, kudos, miles, workouts, …) and how big each tap is.
 *
 * `key` is the persisted identifier (slug-style). `label` is the visible
 * column header. `increment` is what one tap of the row adds — clients
 * expose a Plus button (and an upward 0.5 "tick" when `increment=0.5`).
 */
@Serializable
data class PointsColumn(
    val key: String,
    val label: String,
    val increment: Double = 1.0,
) {
    companion object {
        /** Wholesome defaults for trips that haven't customized their
         *  counter. Used by the client when `tripMeta.pointsColumns` is
         *  empty so brand-new trips immediately have something useful. */
        val DEFAULTS: List<PointsColumn> = listOf(
            PointsColumn("water",   "Water glass",  increment = 1.0),
            PointsColumn("workout", "Workout",      increment = 1.0),
            PointsColumn("kudos",   "Kudos given",  increment = 1.0),
            PointsColumn("miles",   "Miles",        increment = 1.0),
        )
    }
}
