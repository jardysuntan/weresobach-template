package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class RpsMatch(
    val player1: String,
    val player2: String? = null, // null = bye
    val winner: String? = null,
)

@Serializable
data class RpsRound(
    val matches: List<RpsMatch>,
)

@Serializable
data class RpsTournament(
    val id: String = "rps_1",
    val participants: List<String> = emptyList(),
    val rounds: List<RpsRound> = emptyList(),
    val status: String = "not_started", // not_started, in_progress, completed
    val champion: String? = null,
    val runnerUp: String? = null,
    val thirdPlace: String? = null,
)
