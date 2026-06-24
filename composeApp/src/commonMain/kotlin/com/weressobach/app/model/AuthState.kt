package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class AuthUser(
    val id: String,
    val email: String,
)

sealed class AuthState {
    /** Initial, before we've checked storage. */
    object Unknown : AuthState()

    /** No token / token expired. */
    object Unauthenticated : AuthState()

    data class Authenticated(
        val user: AuthUser,
        val accessToken: String,
        val refreshToken: String,
    ) : AuthState()
}
