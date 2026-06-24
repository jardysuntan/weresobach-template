package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class TripMetadata(
    val name: String = "",
    val tagline: String = "",
    val startDate: String = "",      // ISO "2026-05-27"
    val endDate: String = "",        // ISO "2026-06-01"
    val location: String = "",
    val weatherSummary: String = "",
    val weatherTemp: String = "",
    val defaultGolfGameMode: String = "stroke_play",
    // Trip-level opt-ins. `golfEnabled` defaults to true so trips created
    // before migration 012 (which lacked the field) still show golf the
    // way they always did. `pointsCounterEnabled` defaults to FALSE — the
    // points counter is opt-in only. (Migration 018 renamed this from
    // drinkCounterEnabled as part of the App Store 4.3 pivot to a generic
    // points / kudos tracker.)
    val golfEnabled: Boolean = true,
    val pointsCounterEnabled: Boolean = false,
    /** Per-trip configurable points-counter columns. Empty = use the
     *  wholesome defaults defined in `PointsColumn.DEFAULTS`. The admin
     *  edits these via the points-counter setup sheet. */
    val pointsColumns: List<PointsColumn> = emptyList(),
    /** When TRUE, non-organizers see a teaser banner on the Games tab
     *  instead of the Olympics leaderboard + schedule. Lets the creator
     *  reveal the actual games list on game day. Default FALSE. */
    val olympicsHiddenForGuests: Boolean = false,
    /** Optional ISO date (YYYY-MM-DD) shown in the teaser banner:
     *  "N Games hidden until Friday May 29, get ready". Empty = no date
     *  rendered, banner just says "get ready". */
    val olympicsRevealDate: String = "",
    /** When TRUE, only organizers can tap +/- on the drinks counter.
     *  Lets the creator centralize control of the score during heated
     *  rounds (avoids accidental taps). Attendees still see the live
     *  counts. Default FALSE — anyone can edit. */
    val drinksCounterLocked: Boolean = false,
)
