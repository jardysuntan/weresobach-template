package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class AppConfig(
    val version: Int,
    val lastUpdated: String,
    val guests: List<User> = emptyList(),
    val events: List<Event> = emptyList(),
    val venues: List<Venue> = emptyList(),
    val decisions: List<Decision> = emptyList(),
    val golfRounds: List<GolfRound> = emptyList(),
    val housings: List<Housing> = emptyList(),
    val updates: List<UpdatePost> = emptyList(),
    val rsvps: List<RSVP> = emptyList(),
    val golfScores: List<GolfScore> = emptyList(),
    val golfTees: List<GolfTee> = emptyList(),
    val pointsCounts: List<PointsCount> = emptyList(),
    val contests: List<Contest> = emptyList(),
    val weightEntries: List<WeightEntry> = emptyList(),
    val superlatives: List<Superlative> = emptyList(),
    val rpsTournaments: List<RpsTournament> = emptyList(),
    val contestTeams: List<ContestTeam> = emptyList(),
    val contestResults: List<ContestResult> = emptyList(),
    val joinCode: String = "",
    val organizerCode: String = "",
    val viewerCode: String = "",
    val showWeightChallenge: Boolean = false,
    /** Trip-default point ladder; per-contest overrides live on Contest.pointLadder. */
    val pointLadder: PointLadder = PointLadder.DEFAULT,
    val lastPlacePunishment: String? = null,
    val tripMeta: TripMetadata = TripMetadata(),
)
