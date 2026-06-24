package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class GolfRound(
    val id: String,
    val venueId: String,
    val date: String,
    val teeTime: String? = null,
    val playerIds: List<String> = emptyList(),
    val format: String? = null,
    val notes: String? = null,
    val dressCode: String? = null,
    val holeByHoleUrl: String? = null,
    val pairings: List<List<String>> = emptyList(),
    val checklist: List<String> = emptyList(),
    val courseRating: Double? = null,
    val slope: Int? = null,
    val playerTees: Map<String, String> = emptyMap(),
    val playerHandicaps: Map<String, Int> = emptyMap(),
    val gameMode: String = "stroke_play",
    val gameConfig: Map<String, String> = emptyMap(),
    // Per-hole shot log for scramble play: keys are hole numbers as strings
    // ("1".."18") to keep JSON object semantics. Empty for non-scramble.
    val scrambleShots: Map<String, List<ScrambleShot>> = emptyMap(),
)
