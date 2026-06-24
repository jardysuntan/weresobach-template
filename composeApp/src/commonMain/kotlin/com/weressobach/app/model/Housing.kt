package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Housing(
    val id: String,
    val venueId: String,
    val type: String? = null,
    val checkIn: String,
    val checkOut: String,
    val confirmationNumber: String? = null,
    val notes: String? = null,
    val amenities: List<String> = emptyList(),
    val rooms: List<Room> = emptyList(),
)

@Serializable
data class Room(
    val id: String,
    val name: String,
    val bedType: String? = null,
    val guestIds: List<String> = emptyList(),
    val notes: String? = null,
)
