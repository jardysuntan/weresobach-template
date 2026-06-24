package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Photo(
    val id: String,
    val url: String,
    val uploadedBy: String? = null, // guestId
    val caption: String? = null,
    val createdAt: String = "",
)
