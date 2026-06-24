package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Confession(
    val id: String,
    val text: String,
    val reactions: Map<String, Int> = emptyMap(), // emoji -> count
    val createdAt: String = "",
)
