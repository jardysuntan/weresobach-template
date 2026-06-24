package com.weressobach.app.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PostType {
    @SerialName("text") TEXT,
    @SerialName("bullet") BULLET,
    @SerialName("poll") POLL,
}

@Serializable
data class PollOption(
    val id: String,
    val label: String,
    val voterIds: List<String> = emptyList(),
)

@Serializable
data class Attachment(
    val id: String,
    val label: String,
    val url: String,
)

@Serializable
data class Reaction(
    val type: String, // "fire", "beer", "golf", "party"
    val userIds: List<String> = emptyList(),
)

@Serializable
data class Comment(
    val id: String,
    val authorId: String,
    val body: String,
    val timestamp: String,
)

@Serializable
data class UpdatePost(
    val id: String,
    val authorId: String,
    val title: String,
    val body: String,
    val timestamp: String,
    val pinned: Boolean = false,
    val type: PostType = PostType.TEXT,
    val bulletItems: List<String> = emptyList(),
    val pollOptions: List<PollOption> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val reactions: List<Reaction> = emptyList(),
    val comments: List<Comment> = emptyList(),
)
