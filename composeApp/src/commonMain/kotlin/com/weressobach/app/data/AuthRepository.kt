package com.weressobach.app.data

import com.weressobach.app.model.AuthState
import com.weressobach.app.model.AuthUser
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Supabase email+password auth. Persists tokens in [PlatformPreferences] so
 * a session is recovered on next app start.
 *
 * Phase 5 initial implementation — Apple/Google Sign In will come later.
 */
class AuthRepository(
    private val preferences: PlatformPreferences,
    private val supabaseUrl: String,
    private val anonKey: String,
) {
    private val _state = MutableStateFlow<AuthState>(AuthState.Unknown)
    val state: StateFlow<AuthState> = _state.asStateFlow()

    private val client = HttpClient()
    private val json = Json { ignoreUnknownKeys = true }

    // ── Public API ────────────────────────────────────────────────────────

    /** Reads any persisted session from prefs and publishes the initial state. */
    fun loadPersistedSession() {
        val accessToken = preferences.getString(KEY_AUTH_ACCESS_TOKEN)
        val refreshToken = preferences.getString(KEY_AUTH_REFRESH_TOKEN)
        val userId = preferences.getString(KEY_AUTH_USER_ID)
        val email = preferences.getString(KEY_AUTH_USER_EMAIL)
        _state.value = if (
            !accessToken.isNullOrBlank() &&
            !refreshToken.isNullOrBlank() &&
            !userId.isNullOrBlank() &&
            !email.isNullOrBlank()
        ) {
            AuthState.Authenticated(
                user = AuthUser(id = userId, email = email),
                accessToken = accessToken,
                refreshToken = refreshToken,
            )
        } else {
            AuthState.Unauthenticated
        }
    }

    suspend fun signIn(email: String, password: String): Result<AuthUser> {
        if (supabaseUrl.isBlank()) {
            return Result.failure(Exception("Supabase not configured"))
        }
        return try {
            val response = client.post("$supabaseUrl/auth/v1/token?grant_type=password") {
                header("apikey", anonKey)
                contentType(ContentType.Application.Json)
                setBody(
                    """{"email":"${escape(email)}","password":"${escape(password)}"}"""
                )
            }
            handleAuthResponse(response)
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Sign in failed"))
        }
    }

    suspend fun signUp(email: String, password: String): Result<AuthUser> {
        if (supabaseUrl.isBlank()) {
            return Result.failure(Exception("Supabase not configured"))
        }
        return try {
            val response = client.post("$supabaseUrl/auth/v1/signup") {
                header("apikey", anonKey)
                contentType(ContentType.Application.Json)
                setBody(
                    """{"email":"${escape(email)}","password":"${escape(password)}"}"""
                )
            }
            handleAuthResponse(response)
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Sign up failed"))
        }
    }

    /**
     * Exchanges the persisted refresh_token for a new access_token. Returns
     * true on success. On failure, clears local session so the app prompts
     * for re-auth.
     */
    suspend fun refreshAccessToken(): Boolean {
        if (supabaseUrl.isBlank()) return false
        val refresh = (_state.value as? AuthState.Authenticated)?.refreshToken
            ?: preferences.getString(KEY_AUTH_REFRESH_TOKEN)
        if (refresh.isNullOrBlank()) return false
        return try {
            val response = client.post("$supabaseUrl/auth/v1/token?grant_type=refresh_token") {
                header("apikey", anonKey)
                contentType(ContentType.Application.Json)
                setBody("""{"refresh_token":"${escape(refresh)}"}""")
            }
            if (!response.status.isSuccess()) {
                clearPersistedSession()
                _state.value = AuthState.Unauthenticated
                return false
            }
            val body = response.bodyAsText()
            val obj = json.parseToJsonElement(body).jsonObject
            val accessToken = obj["access_token"]?.jsonPrimitive?.content
            val newRefresh = obj["refresh_token"]?.jsonPrimitive?.content ?: refresh
            val userObj = obj["user"]?.jsonObject
            val userId = userObj?.get("id")?.jsonPrimitive?.content
                ?: (_state.value as? AuthState.Authenticated)?.user?.id
            val userEmail = userObj?.get("email")?.jsonPrimitive?.content
                ?: (_state.value as? AuthState.Authenticated)?.user?.email
            if (accessToken.isNullOrBlank() || userId.isNullOrBlank() || userEmail.isNullOrBlank()) {
                return false
            }
            val user = AuthUser(id = userId, email = userEmail)
            persistSession(accessToken, newRefresh, user)
            _state.value = AuthState.Authenticated(user, accessToken, newRefresh)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Sends a password-reset email via Supabase `/auth/v1/recover`.
     *
     * Supabase intentionally returns 200 even for unknown emails (prevents
     * account enumeration) — so a success Result here means "the request was
     * accepted," not "the email definitely exists."
     */
    suspend fun sendPasswordReset(email: String): Result<Unit> {
        if (supabaseUrl.isBlank()) {
            return Result.failure(Exception("Supabase not configured"))
        }
        return try {
            val response = client.post("$supabaseUrl/auth/v1/recover") {
                header("apikey", anonKey)
                contentType(ContentType.Application.Json)
                setBody("""{"email":"${escape(email)}"}""")
            }
            if (response.status.isSuccess()) {
                Result.success(Unit)
            } else {
                val body = response.bodyAsText()
                Result.failure(Exception("Reset failed: ${response.status} $body"))
            }
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Reset failed"))
        }
    }

    /**
     * Deletes the current user's account permanently.
     *
     * Calls the `delete_my_account()` Supabase RPC which, as SECURITY DEFINER,
     * removes the user's trip_members rows and then their `auth.users` record.
     * On success, clears local session (same as [signOut]).
     *
     * Required by App Store Review Guideline 5.1.1(v).
     */
    suspend fun deleteAccount(): Result<Unit> {
        if (supabaseUrl.isBlank()) {
            return Result.failure(Exception("Supabase not configured"))
        }
        val token = currentAccessToken()
            ?: return Result.failure(Exception("Not signed in"))
        return try {
            val response = client.post("$supabaseUrl/rest/v1/rpc/delete_my_account") {
                header("apikey", anonKey)
                header("Authorization", "Bearer $token")
                contentType(ContentType.Application.Json)
                setBody("{}")
            }
            if (!response.status.isSuccess()) {
                val body = response.bodyAsText()
                return Result.failure(Exception("Delete failed: ${response.status} $body"))
            }
            // User record is gone; locally clear the session so the UI returns to AuthScreen.
            clearPersistedSession()
            _state.value = AuthState.Unauthenticated
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.message ?: "Delete account failed"))
        }
    }

    suspend fun signOut() {
        val token = currentAccessToken()
        if (token != null && supabaseUrl.isNotBlank()) {
            try {
                client.post("$supabaseUrl/auth/v1/logout") {
                    header("apikey", anonKey)
                    header("Authorization", "Bearer $token")
                }
            } catch (_: Exception) {
                // Ignore — we still clear local state.
            }
        }
        clearPersistedSession()
        _state.value = AuthState.Unauthenticated
    }

    /** Returns the current access token if authenticated, else null. */
    fun currentAccessToken(): String? =
        (_state.value as? AuthState.Authenticated)?.accessToken

    /** Returns the current user id if authenticated, else null. */
    fun currentUserId(): String? =
        (_state.value as? AuthState.Authenticated)?.user?.id

    /** Returns the current user email if authenticated, else null. */
    fun currentUserEmail(): String? =
        (_state.value as? AuthState.Authenticated)?.user?.email

    // ── Internals ─────────────────────────────────────────────────────────

    private suspend fun handleAuthResponse(response: HttpResponse): Result<AuthUser> {
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            val message = parseErrorMessage(body) ?: "HTTP ${response.status.value}"
            return Result.failure(Exception(message))
        }
        return try {
            val obj = json.parseToJsonElement(body).jsonObject
            val accessToken = obj["access_token"]?.jsonPrimitive?.content
            val refreshToken = obj["refresh_token"]?.jsonPrimitive?.content
            val userObj = obj["user"]?.jsonObject
            val userId = userObj?.get("id")?.jsonPrimitive?.content
            val userEmail = userObj?.get("email")?.jsonPrimitive?.content

            if (accessToken.isNullOrBlank() || userId.isNullOrBlank() || userEmail.isNullOrBlank()) {
                // Email-confirmation flow: signup succeeded but no session yet.
                val msg = "Check your email to confirm your account."
                return Result.failure(Exception(msg))
            }

            val user = AuthUser(id = userId, email = userEmail)
            persistSession(
                accessToken = accessToken,
                refreshToken = refreshToken ?: "",
                user = user,
            )
            _state.value = AuthState.Authenticated(
                user = user,
                accessToken = accessToken,
                refreshToken = refreshToken ?: "",
            )
            Result.success(user)
        } catch (e: Exception) {
            Result.failure(Exception("Unexpected response: ${e.message}"))
        }
    }

    private fun parseErrorMessage(body: String): String? {
        return try {
            val element = json.parseToJsonElement(body)
            val obj = element as? JsonObject ?: return null
            // Supabase uses a few different error fields depending on endpoint:
            // "error_description", "msg", "message", "error".
            obj["error_description"]?.jsonPrimitive?.content
                ?: obj["msg"]?.jsonPrimitive?.content
                ?: obj["message"]?.jsonPrimitive?.content
                ?: obj["error"]?.jsonPrimitive?.content
        } catch (_: Exception) {
            null
        }
    }

    private fun persistSession(accessToken: String, refreshToken: String, user: AuthUser) {
        preferences.putString(KEY_AUTH_ACCESS_TOKEN, accessToken)
        preferences.putString(KEY_AUTH_REFRESH_TOKEN, refreshToken)
        preferences.putString(KEY_AUTH_USER_ID, user.id)
        preferences.putString(KEY_AUTH_USER_EMAIL, user.email)
    }

    private fun clearPersistedSession() {
        preferences.remove(KEY_AUTH_ACCESS_TOKEN)
        preferences.remove(KEY_AUTH_REFRESH_TOKEN)
        preferences.remove(KEY_AUTH_USER_ID)
        preferences.remove(KEY_AUTH_USER_EMAIL)
    }

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\"", "\\\"")

    companion object {
        const val KEY_AUTH_ACCESS_TOKEN = "auth_access_token"
        const val KEY_AUTH_REFRESH_TOKEN = "auth_refresh_token"
        const val KEY_AUTH_USER_ID = "auth_user_id"
        const val KEY_AUTH_USER_EMAIL = "auth_user_email"
    }
}
