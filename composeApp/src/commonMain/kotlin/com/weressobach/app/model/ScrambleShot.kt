package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * A single shot taken on a scramble hole. The ordered list of these per hole
 * (held in [GolfRound.scrambleShots]) is the breadcrumb of whose drive,
 * approach, chip, and putt the team kept.
 *
 * The label is free-form so groups can decide their own convention — common
 * values: "drive", "approach", "chip", "putt". Empty = unlabeled.
 *
 * Stored as a JSONB column on golf_rounds (see migration 009). Live edits
 * flow through `ConfigRepository.setScrambleShots`, which PATCHes the whole
 * round JSON and lets the realtime channel propagate to other players.
 */
@Serializable
data class ScrambleShot(
    val playerId: String,
    val label: String = "",
)
