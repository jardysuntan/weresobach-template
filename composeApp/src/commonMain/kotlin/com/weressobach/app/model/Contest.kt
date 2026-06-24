package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Contest(
    val id: String,
    val title: String,
    val description: String? = null,
    val type: String = "solo",
    val status: String = "active",
    val createdBy: String? = null,
    val winnerId: String? = null,
    val points: Map<String, Int> = emptyMap(),
    val createdAt: String = "",
    // Olympics scoring (migration 005). gameType picks a built-in chip; see
    // model/GameType.kt for the canonical catalog.
    val gameType: String = "custom",
    val rules: String? = null,
    val topNAwarded: Int = 3,
    val punishLast: Boolean = false,
    /** Per-contest override of trip pointLadder; null = inherit from trip. */
    val pointLadder: PointLadder? = null,
    /** Optional prize text per place — keys "1","2","3","last". */
    val prizes: Map<String, String> = emptyMap(),
    val isTeamGame: Boolean = false,
    // ── migration 011: schedule + ordering ────────────────────────────────
    /** ISO-8601 UTC timestamp when the game is scheduled to run. Null = TBD.
     *  Surfaced + edited by the Olympics builder. */
    val scheduledAt: String? = null,
    /** Trip-scoped running order, 0-indexed. Lower number runs first. The
     *  Olympics builder shuffles this via PATCH when the host reorders. */
    val orderIndex: Int = 0,
    /** Persisted single-elimination bracket state. Null until the organizer
     *  seeds + starts a bracket. Synced via the realtime websocket on
     *  contests so non-organizers can view live progress. */
    val bracketState: BracketState? = null,
)
