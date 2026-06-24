package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * One row per (contestId, playerId) — written by the "Award places" flow.
 * For team games, every player on the team gets the same place + points,
 * tagged with the same teamId. For solo contests, teamId is null.
 *
 * `place`: 1-indexed podium position, or -1 for last-place punishment row.
 */
@Serializable
data class ContestResult(
    val id: String,
    val contestId: String,
    val playerId: String,
    val teamId: String? = null,
    val place: Int,
    val points: Int,
    val createdAt: String = "",
)
