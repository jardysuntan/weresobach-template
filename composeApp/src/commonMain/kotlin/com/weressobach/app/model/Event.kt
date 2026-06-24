package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Event(
    val id: String,
    val title: String,
    val description: String? = null,
    val date: String,
    val startTime: String? = null,
    val endTime: String? = null,
    val venueId: String? = null,
    val type: String? = null,
    val outfit: String? = null,
    val anchor: Boolean = false,
    val locked: Boolean = false,
    val category: String? = null
)
