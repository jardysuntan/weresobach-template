package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Venue(
    val id: String,
    val name: String,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val type: String? = null,
    val url: String? = null,
    val phone: String? = null,
    val shortlisted: Boolean = false,
    val selected: Boolean = false,
    val holeByHoleUrl: String? = null,
)
