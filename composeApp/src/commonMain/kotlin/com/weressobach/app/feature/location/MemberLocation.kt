package com.weressobach.app.feature.location

import kotlinx.serialization.Serializable

@Serializable
data class MemberLocation(
    val tripId: String,
    val userId: String,
    val lat: Double,
    val lng: Double,
    val accuracy: Double? = null,
    val displayName: String? = null,
    // ISO-8601 timestamp from Supabase. Parsed by ago-helpers; kept as string
    // so we don't need to pull in a kotlinx-datetime dependency.
    val updatedAt: String,
)
