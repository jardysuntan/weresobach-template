package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class User(
    val id: String,
    val name: String,
    val nickname: String? = null,
    val role: String? = null,
    val avatar: String? = null,
    val instagram: String? = null,
    val arrivalDate: String? = null,
    val departureDate: String? = null,
    val isGolfer: Boolean = false,
    val isDayclub: Boolean = true,
    val isDinner: Boolean = true,
    val isClub: Boolean = true,
    val handicap: Double? = null
)
