package com.weressobach.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RSVP(
    val userId: String,
    val eventId: String,
    val status: RSVPStatus = RSVPStatus.PENDING
)

@Serializable
enum class RSVPStatus {
    @SerialName("going") GOING,
    @SerialName("maybe") MAYBE,
    @SerialName("not_going") NOT_GOING,
    @SerialName("pending") PENDING
}
