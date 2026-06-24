package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Superlative(
    val id: String,
    val question: String,
    val votingOpen: Boolean = false,
    val votes: Map<String, String> = emptyMap(), // voterId -> votedForId
)
