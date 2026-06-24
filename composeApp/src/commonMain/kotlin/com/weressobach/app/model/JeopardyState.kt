package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Local-only Yangzi Jeopardy state. The host phone owns the board, question
 * bank, and live scoring. On finalize, top-N placements get awarded via
 * ContestResultsRepository (same path the bracket runner uses).
 */
@Serializable
data class JeopardyState(
    val contestId: String,
    val categories: List<JeopardyCategory> = emptyList(),
    val cells: List<JeopardyCell> = emptyList(),
    val players: List<JeopardyPlayer> = emptyList(),
    val finalized: Boolean = false,
)

@Serializable
data class JeopardyCategory(
    val id: String,
    val name: String,
)

@Serializable
data class JeopardyCell(
    val id: String,
    val categoryId: String,
    val value: Int,        // 100, 200, 300, 400, 500
    val question: String,  // shown to players
    val answer: String,    // host reveals
    val used: Boolean = false,
)

@Serializable
data class JeopardyPlayer(
    val guestId: String,
    val score: Int = 0,
)
