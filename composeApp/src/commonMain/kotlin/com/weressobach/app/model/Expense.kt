package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class Expense(
    val id: String,
    val description: String,
    val amount: Double,
    val paidBy: String, // guestId
    val splitAmong: List<String> = emptyList(), // guestIds (empty = split among all)
    val createdAt: String = "",
)
