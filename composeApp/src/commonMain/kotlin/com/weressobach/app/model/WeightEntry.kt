package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class WeightEntry(
    val id: String,
    val playerId: String,
    val item: String,
    val weightOz: Double,
)
