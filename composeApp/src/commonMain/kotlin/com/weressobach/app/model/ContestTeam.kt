package com.weressobach.app.model

import kotlinx.serialization.Serializable

/** Team for a team contest. Only created when contest.isTeamGame == true. */
@Serializable
data class ContestTeam(
    val id: String,
    val contestId: String,
    val name: String,
    val color: String? = null,
    val memberIds: List<String> = emptyList(),
    val createdAt: String = "",
)
