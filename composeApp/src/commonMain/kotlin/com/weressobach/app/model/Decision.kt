package com.weressobach.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class DecisionStatus {
    @SerialName("open") OPEN,
    @SerialName("shortlist") SHORTLIST,
    @SerialName("locked") LOCKED,
}

@Serializable
data class Decision(
    val id: String,
    val question: String,
    val options: List<String>,
    val deadline: String? = null,
    val status: DecisionStatus = DecisionStatus.OPEN,
    val ownerId: String? = null,
    val notes: String? = null,
    val finalSelection: String? = null,
)
