package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class GolfScore(
    val id: String,
    val roundId: String,
    val playerId: String,
    val hole: Int,
    val par: Int = 4,
    val score: Int? = null,
    val holeIndex: Int? = null,
)
