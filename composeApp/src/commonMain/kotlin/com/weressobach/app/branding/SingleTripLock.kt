package com.weressobach.app.branding

/**
 * Branch-specific build lock that pins this build to a single trip.
 *
 * When [JOIN_CODE] is non-null, the app:
 *   - skips the Auth + TripList + JoinTrip landing screens entirely
 *   - auto-joins the trip silently on first launch (as a guest)
 *   - jumps straight into TripDetail
 *
 * On the `main` branch this is null so the generic multi-trip platform
 * is unaffected. The `yangzi` branch sets it to the Yangzi trip's join
 * code so `yangzihesobach.pages.dev` opens directly into that trip.
 *
 * Keep this file Yangzi-only logic for now — when we audit `git diff
 * main..yangzi` later, this is one of the things we'll consider lifting
 * to `main` as a configurable "single-tenant mode" feature.
 */
object SingleTripLock {
    /**
     * Set on the yangzi branch only; null on main.
     *
     * Plain `val` (not `const val`) because Kotlin only permits `const val`
     * for non-nullable primitives + String, and the null sentinel here is
     * the simplest way to express "no lock on this build."
     */
    val JOIN_CODE: String? = "YANGAVWL86"

    // ── Branch-only UI string overrides ──────────────────────────────────
    // App Store 4.3 compliance removed drink terminology from main (see
    // GameType.kt + PointsCount.kt comments). The yangzi PWA bypasses the
    // App Store entirely, so it's safe — and on-theme — to bring drink
    // labels back here. Keep new overrides in this file so the eventual
    // audit-and-lift back into main is one place to read.

    /** Header for the per-trip tap counter on the Games tab. */
    const val POINTS_COUNTER_LABEL: String = "Drinks Counter"

    /** Subtitle under [POINTS_COUNTER_LABEL]. */
    const val POINTS_COUNTER_SUBTITLE: String =
        "Tap + to track drinks. Everyone sees the leaderboard."
}
