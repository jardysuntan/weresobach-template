package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Local-only state for a single-elimination bracket attached to a contest.
 * Persisted via PlatformPreferences keyed by `bracket_<contestId>` — the host
 * who runs the game keeps the state on their phone. Final placements are
 * written to Supabase via ContestResultsRepository when the host hits
 * "Finalize."
 */
@Serializable
data class BracketState(
    val contestId: String,
    /** guestIds in seeding order — used for reseeding/reset. */
    val players: List<String> = emptyList(),
    val rounds: List<BracketRound> = emptyList(),
    val finalized: Boolean = false,
)

@Serializable
data class BracketRound(
    val roundIndex: Int,
    val matches: List<BracketMatch>,
)

@Serializable
data class BracketMatch(
    val matchIndex: Int,
    val playerA: String? = null,  // null = bye slot
    val playerB: String? = null,
    val winnerId: String? = null,
)
