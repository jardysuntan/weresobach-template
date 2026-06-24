package com.weressobach.app.data

import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.Contest
import com.weressobach.app.model.PointsCount
import com.weressobach.app.model.GolfScore
import com.weressobach.app.model.ScrambleShot
import com.weressobach.app.model.TripSummary
import com.weressobach.app.model.WeightEntry
import io.ktor.client.HttpClient
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.patch
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import com.weressobach.app.platform.currentTimeMillis
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlin.random.Random

/** Result of a createTrip call: contains either a trip id on success or an error message. */
data class CreateTripResult(val id: String? = null, val error: String? = null)

class ConfigRepository(
    private val preferences: PlatformPreferences,
    private val authRepository: AuthRepository? = null,
) {

    private val json = Json {
        ignoreUnknownKeys = true
        // Coerce JSON `null` to the field's default for non-nullable fields
        // (e.g. organizerCode comes back as null from the trips table).
        coerceInputValues = true
    }

    /** Upsert-side encoder: emits default values explicitly. Without this,
     *  Kotlinx omits fields at their default (e.g. `score: Int? = null` or
     *  `count: Int = 0`), which makes a PostgREST merge-duplicates no-op
     *  for those columns — i.e. clearing a golf score or zeroing a drink
     *  count silently fails. Only used for narrow rows whose schema is
     *  stable; broader models still go through `json` so additive columns
     *  stay defensively omitted until migrations land. */
    private val jsonForUpsert = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        encodeDefaults = true
    }
    private val client = HttpClient()

    /**
     * Authorization header value: prefer the signed-in user's access token
     * when available, otherwise fall back to the anon key.
     */
    private fun authHeader(): String =
        authRepository?.currentAccessToken()?.let { "Bearer $it" }
            ?: "Bearer $SUPABASE_ANON_KEY"

    /**
     * Starts empty — the TripListScreen is shown first. A trip must be
     * explicitly selected before any real data loads.
     */
    private val _config = MutableStateFlow(EMPTY_CONFIG)
    val config: StateFlow<AppConfig> = _config.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    // ── Multi-trip state ──────────────────────────────────────────────────

    private val _myTrips = MutableStateFlow<List<TripSummary>>(emptyList())
    val myTrips: StateFlow<List<TripSummary>> = _myTrips.asStateFlow()

    /** The currently-selected trip, persisted to preferences. Null = trip list. */
    fun getCurrentTripId(): String? = preferences.getString(KEY_CURRENT_TRIP_ID)

    fun setCurrentTripId(tripId: String?) {
        if (tripId == null) {
            preferences.remove(KEY_CURRENT_TRIP_ID)
        } else {
            preferences.putString(KEY_CURRENT_TRIP_ID, tripId)
        }
    }

    /**
     * Returns the stable anonymous guest id for this install. Generated on
     * first access and persisted to preferences. Replaced by real auth in
     * Phase 5.
     */
    fun getOrCreateGuestId(): String {
        preferences.getString(KEY_GUEST_ID)?.let { return it }
        val id = generateGuestId()
        preferences.putString(KEY_GUEST_ID, id)
        return id
    }

    /** Adopt an existing guest's id as this device's identity. Used by the
     *  trivia lobby's "play as <name>" picker so a joiner can claim one of
     *  the trip's pre-existing crew rows instead of creating a duplicate. */
    fun setGuestId(guestId: String) {
        preferences.putString(KEY_GUEST_ID, guestId)
    }

    private fun generateGuestId(): String {
        // Pseudo-UUID (RFC4122 v4 shape) — sufficient as an anon identifier
        // until real auth lands. Uses millis + random for entropy.
        val millis = currentTimeMillis()
        val bytes = ByteArray(16)
        for (i in 0 until 8) bytes[i] = ((millis shr (i * 8)) and 0xFF).toByte()
        for (i in 8 until 16) bytes[i] = Random.nextInt(0, 256).toByte()
        // Set version (4) and variant bits
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        val hex = bytes.joinToString("") {
            val v = it.toInt() and 0xFF
            val a = "0123456789abcdef"[(v shr 4) and 0xF]
            val b = "0123456789abcdef"[v and 0xF]
            "$a$b"
        }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private val realtime = SupabaseRealtime(
        supabaseUrl = SUPABASE_URL,
        anonKey = SUPABASE_ANON_KEY,
        onChangeDetected = { refreshFromSupabase() }
    )

    /** Captured at startRealtime() time so onForeground() can restart the
     *  WebSocket without the caller having to thread a fresh scope. */
    private var realtimeScope: CoroutineScope? = null

    /** Start listening for live database changes via WebSocket */
    fun startRealtime(scope: CoroutineScope) {
        if (SUPABASE_URL.isNotBlank()) {
            realtimeScope = scope
            realtime.start(scope)
            // Forward realtime status to debug
            scope.launch {
                realtime.status.collect { _debugStatus.value = it }
            }
        }
    }

    /** Stop the WebSocket connection */
    fun stopRealtime() {
        realtime.stop()
    }

    /**
     * Called when the PWA returns to the foreground after a background
     * window (visibilitychange → "visible"). On iOS PWA standalone mode
     * JS execution is suspended while the tab is hidden, so the realtime
     * WebSocket dies silently and the in-coroutine 5s reconnect doesn't
     * fire until something nudges the page. Two-step recovery:
     *   1. Refetch trip config immediately — user sees fresh data NOW,
     *      no waiting for the realtime layer to come back.
     *   2. Bounce the realtime connection — the old socket may still
     *      look "open" from the client's POV but the server has long
     *      since dropped the channel. Stop + start forces a clean
     *      handshake instead of waiting for the next heartbeat to fail.
     */
    suspend fun onForeground() {
        if (SUPABASE_URL.isBlank()) return
        refreshFromSupabase()
        val scope = realtimeScope
        if (scope != null) {
            realtime.stop()
            realtime.start(scope)
        }
    }

    /** Debug: WebSocket connection status + refresh info */
    private val _debugStatus = MutableStateFlow("")
    val realtimeStatus: StateFlow<String> = _debugStatus

    fun getConfigUrl(): String {
        return preferences.getString(KEY_CONFIG_URL) ?: ""
    }

    fun setConfigUrl(url: String) {
        preferences.putString(KEY_CONFIG_URL, url)
    }

    private var refreshCount = 0

    /** Called by WebSocket — only fetches from Supabase, keeps current data on failure */
    private suspend fun refreshFromSupabase() {
        if (SUPABASE_URL.isBlank()) return
        refreshCount++
        _debugStatus.value = "${realtime.status.value} | refresh #$refreshCount..."

        val tripId = getCurrentTripId()
        val rpcName: String
        val rpcBody: String
        if (tripId != null) {
            rpcName = "get_trip_config"
            rpcBody = """{"p_trip_id":"$tripId"}"""
        } else {
            rpcName = "get_app_config"
            rpcBody = "{}"
        }

        try {
            val response = client.post("$SUPABASE_URL/rest/v1/rpc/$rpcName") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Cache-Control", "no-cache, no-store")
                contentType(ContentType.Application.Json)
                setBody(rpcBody)
            }
            val body = response.bodyAsText()
            val parsed = validateAndParse(body)
            if (parsed != null) {
                val oldPoints = _config.value.pointsCounts.sumOf { it.count }
                _config.value = parsed
                val newPoints = parsed.pointsCounts.sumOf { it.count }
                preferences.putString(KEY_CACHED_CONFIG, body)
                _debugStatus.value = "${realtime.status.value} | #$refreshCount ok pts:$oldPoints->$newPoints"
            } else {
                _debugStatus.value = "${realtime.status.value} | #$refreshCount parse failed (${body.take(40)})"
            }
        } catch (e: Exception) {
            _debugStatus.value = "${realtime.status.value} | #$refreshCount err: ${e.message?.take(40)}"
        }
    }

    suspend fun loadConfig() {
        _isLoading.value = true
        _error.value = null

        // Multi-trip path: if a trip is selected, load just that trip.
        val tripId = getCurrentTripId()
        if (tripId != null && SUPABASE_URL.isNotBlank()) {
            try {
                loadTrip(tripId)
                _isLoading.value = false
                return
            } catch (_: Exception) {
                // fall through to legacy path
            }
        }

        // Legacy path (no current trip): try get_app_config, config URL, cache.
        if (SUPABASE_URL.isNotBlank()) {
            try {
                val response = client.post("$SUPABASE_URL/rest/v1/rpc/get_app_config") {
                    header("apikey", SUPABASE_ANON_KEY)
                    header("Authorization", authHeader())
                    header("Cache-Control", "no-cache, no-store")
                    contentType(ContentType.Application.Json)
                    setBody("{}")
                }
                val body = response.bodyAsText()
                val parsed = validateAndParse(body)
                if (parsed != null) {
                    _config.value = parsed
                    preferences.putString(KEY_CACHED_CONFIG, body)
                    _isLoading.value = false
                    return
                }
            } catch (_: Exception) {
                // Fall through to config URL or demo
            }
        }

        // 2. Fall back to manual config URL (legacy / other apps)
        val url = getConfigUrl()
        if (url.isNotBlank()) {
            try {
                val response = client.get(url)
                val body = response.bodyAsText()
                val parsed = validateAndParse(body)
                if (parsed != null) {
                    _config.value = parsed
                    preferences.putString(KEY_CACHED_CONFIG, body)
                    _isLoading.value = false
                    return
                } else {
                    _error.value = "Invalid config format"
                }
            } catch (e: Exception) {
                _error.value = "Fetch failed: ${e.message}"
            }
        }

        // 3. Fall back to cache (do NOT fall back to DemoData on initial load)
        loadCachedIfAvailable()
        _isLoading.value = false
    }

    // ── Multi-trip RPC methods ────────────────────────────────────────────

    /** Returns the list of trips the current (anon) user belongs to. */
    suspend fun loadMyTrips(): List<TripSummary> {
        if (SUPABASE_URL.isBlank()) {
            _myTrips.value = emptyList()
            return emptyList()
        }
        return try {
            val authUserId = authRepository?.currentUserId()
            val rpcBody = if (authUserId != null) {
                """{"p_user_id":"$authUserId"}"""
            } else {
                val guestId = getOrCreateGuestId()
                """{"p_guest_id":"$guestId"}"""
            }
            suspend fun doPost() = client.post("$SUPABASE_URL/rest/v1/rpc/get_my_trips") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Cache-Control", "no-cache, no-store")
                contentType(ContentType.Application.Json)
                setBody(rpcBody)
            }
            var response = doPost()
            if (response.status.value == 401 && authRepository?.refreshAccessToken() == true) {
                response = doPost()
            }
            val body = response.bodyAsText()
            val trips = parseTripSummaryList(body)
            _myTrips.value = trips
            trips
        } catch (_: Exception) {
            _myTrips.value = emptyList()
            emptyList()
        }
    }

    /**
     * Loads a specific trip's config by ID via `get_trip_config` RPC.
     * Updates [config] StateFlow on success.
     */
    suspend fun loadTrip(tripId: String) {
        if (SUPABASE_URL.isBlank()) return
        _isLoading.value = true
        _error.value = null
        try {
            val response = client.post("$SUPABASE_URL/rest/v1/rpc/get_trip_config") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Cache-Control", "no-cache, no-store")
                contentType(ContentType.Application.Json)
                setBody("""{"p_trip_id":"$tripId"}""")
            }
            val body = response.bodyAsText()
            val parsed = validateAndParse(body)
            if (parsed != null) {
                _config.value = parsed
                preferences.putString(KEY_CACHED_CONFIG, body)
            } else {
                _error.value = "Trip config invalid"
            }
        } catch (e: Exception) {
            _error.value = "Load trip failed: ${e.message}"
        } finally {
            _isLoading.value = false
        }
    }

    /**
     * Creates a new empty trip via POST to `/rest/v1/trips`.
     * Returns the new trip's id, or null on failure.
     */
    /**
     * Generate a short, memorable invite code from the trip name.
     * E.g. "Yangzi He's so Bach" → "BACH2A4K9X" (4-letter prefix + 6 random alnum).
     * Used for joinCode, organizerCode (in-app generation), and viewerCode.
     */
    fun generateInviteCode(name: String): String {
        val letters = name.uppercase().filter { it.isLetter() }
        val prefix = if (letters.length >= 4) letters.take(4) else letters.padEnd(4, 'X')
        // Use 6 random alphanumeric chars for better uniqueness
        val chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"
        val suffix = (1..6).map { chars[Random.nextInt(chars.length)] }.joinToString("")
        return "$prefix$suffix"
    }

    suspend fun createTrip(
        name: String,
        tagline: String = "",
        startDate: String,
        endDate: String,
        location: String = "",
        defaultGolfGameMode: String = "stroke_play",
        golfEnabled: Boolean = true,
        pointsCounterEnabled: Boolean = false,
    ): CreateTripResult {
        if (SUPABASE_URL.isBlank()) return CreateTripResult(error = "Supabase URL not configured")
        return try {
            val authUserId = authRepository?.currentUserId()
            val joinCode = generateInviteCode(name)
            val viewerCode = generateInviteCode(name)
            val stringPayload = buildJsonString {
                put("name", name)
                put("tagline", tagline)
                put("startDate", startDate)
                put("endDate", endDate)
                put("location", location)
                put("joinCode", joinCode)
                put("viewerCode", viewerCode)
                // Only emit when non-default so this build still works
                // against a DB that hasn't applied migration 008 yet —
                // the DB default kicks in for the omitted-field case.
                if (defaultGolfGameMode != "stroke_play") {
                    put("defaultGolfGameMode", defaultGolfGameMode)
                }
                if (authUserId != null) put("userId", authUserId)
            }
            // Splice in the boolean defensive-emissions from migration 012
            // without converting buildJsonString to a typed builder.
            //   - golfEnabled: DB default TRUE → only emit `false`
            //   - pointsCounterEnabled: DB default is FALSE (the column was
            //     renamed from drinkCounterEnabled in migration 018 as part
            //     of the App Store 4.3 pivot). Always emit explicit value.
            val booleanFragments = buildList {
                if (!golfEnabled) add("\"golfEnabled\":false")
                add("\"pointsCounterEnabled\":$pointsCounterEnabled")
            }
            val payload = if (booleanFragments.isEmpty()) stringPayload
            else stringPayload.removeSuffix("}") + booleanFragments.joinToString(
                prefix = if (stringPayload == "{}") "" else ",",
                postfix = "}",
                separator = ",",
            )
            suspend fun doPost() = client.post("$SUPABASE_URL/rest/v1/trips") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Prefer", "return=representation")
                contentType(ContentType.Application.Json)
                setBody(payload)
            }
            var response = doPost()
            if (response.status.value == 401 && authRepository?.refreshAccessToken() == true) {
                response = doPost()
            }
            val body = response.bodyAsText()
            val status = response.status.value
            if (status !in 200..299) {
                // Try to extract Supabase error message
                val msg = try {
                    val obj = json.parseToJsonElement(body).jsonObject
                    obj["message"]?.jsonPrimitive?.content ?: body.take(200)
                } catch (_: Exception) {
                    body.take(200)
                }
                println("[createTrip] HTTP $status — $msg")
                return CreateTripResult(error = "Server error ($status): $msg")
            }
            val first = json.parseToJsonElement(body).jsonArray.firstOrNull()?.jsonObject
            val id = first?.get("id")?.jsonPrimitive?.content
            if (id != null) {
                CreateTripResult(id = id)
            } else {
                println("[createTrip] No id in response: ${body.take(200)}")
                CreateTripResult(error = "Trip created but no ID returned")
            }
        } catch (e: Exception) {
            println("[createTrip] Exception: ${e.message}")
            CreateTripResult(error = "Network error: ${e.message?.take(100)}")
        }
    }

    /**
     * Deletes a trip. The DB has ON DELETE CASCADE on every trip-scoped
     * child table (guests, events, golf_rounds, golf_scores, drink_counts,
     * contests, …), so a single DELETE on `trips` wipes the whole subtree.
     *
     * Client-side gating only — the host MUST be the trip's creator
     * (`trips.userId == auth.uid()`) before this is invoked. RLS on trips
     * is currently "anon write", so this gate is enforced in the UI.
     *
     * After a successful delete, the local `myTrips` flow is refreshed
     * and `currentConfig` is cleared if it was pointing at the deleted
     * trip, so any in-flight screens get a fresh empty state.
     */
    suspend fun deleteTrip(tripId: String): Result<Unit> {
        if (SUPABASE_URL.isBlank()) {
            return Result.failure(IllegalStateException("Supabase URL not configured"))
        }
        return try {
            val response = client.delete(
                "$SUPABASE_URL/rest/v1/trips?id=eq.$tripId"
            ) {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Prefer", "return=representation")
            }
            val status = response.status.value
            if (status !in 200..299) {
                val body = response.bodyAsText().take(200)
                Result.failure(RuntimeException("HTTP $status: $body"))
            } else {
                // Drop the deleted trip from the local list immediately so
                // the UI doesn't briefly re-show it before the next reload.
                _myTrips.value = _myTrips.value.filterNot { it.id == tripId }
                if (getCurrentTripId() == tripId) {
                    clearConfig()
                    setCurrentTripId(null)
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(RuntimeException("Network error: ${e.message?.take(120)}"))
        }
    }

    /** Looks up a trip by its join code. Returns null if none found. */
    suspend fun findTripByJoinCode(joinCode: String): TripSummary? {
        if (SUPABASE_URL.isBlank()) return null
        return try {
            val response = client.post("$SUPABASE_URL/rest/v1/rpc/get_trip_by_join_code") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Cache-Control", "no-cache, no-store")
                contentType(ContentType.Application.Json)
                setBody("""{"p_join_code":"$joinCode"}""")
            }
            val body = response.bodyAsText()
            val element = json.parseToJsonElement(body)
            // RPC returns either null or a JSON object
            val obj = (element as? JsonObject) ?: return null
            parseTripSummary(obj)
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Adds the current user as a member of a trip. Populates `userId` with
     * the authenticated Supabase user id if available, and always stores
     * the [guestId] for backward compat with the anon path.
     */
    suspend fun joinTrip(
        tripId: String,
        guestId: String,
        asOrganizer: Boolean = false,
        displayName: String? = null,
    ): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            val role = if (asOrganizer) "organizer" else "attendee"
            val authUserId = authRepository?.currentUserId()
            val authEmail = authRepository?.currentUserEmail()
            val memberBody = if (authUserId != null) {
                """{"tripId":"$tripId","guestId":"$guestId","userId":"$authUserId","role":"$role"}"""
            } else {
                """{"tripId":"$tripId","guestId":"$guestId","role":"$role"}"""
            }
            client.post("$SUPABASE_URL/rest/v1/trip_members") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                contentType(ContentType.Application.Json)
                setBody(memberBody)
            }
            // Intentionally NOT inserting a guests row here.
            // Crew membership is sourced from the imported trip doc — joining
            // the trip just records membership in trip_members. Auto-creating a
            // guest from the auth account polluted Crew with placeholder rows
            // (e.g. "test", "guest-a1b2") that conflicted with the real doc.

            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Returns the current authenticated user's role on this trip as recorded
     * in trip_members ("organizer" / "attendee" / null). Falls back to checking
     * trips.userId (creator) when no trip_members row exists yet — covers the
     * window between createTrip and the trip_members insert.
     *
     * Used to sync the local KEY_USER_ROLE pref with the server's truth when
     * entering a trip from the trip list (or any flow that didn't go through
     * JoinTripScreen) so existing members aren't stuck in guest-mode UI.
     */
    suspend fun fetchMyRoleForTrip(tripId: String): String? {
        if (SUPABASE_URL.isBlank()) return null
        val authUserId = authRepository?.currentUserId() ?: return null
        return try {
            // 1) trip_members lookup
            val membersResp = client.get(
                "$SUPABASE_URL/rest/v1/trip_members?tripId=eq.$tripId&userId=eq.$authUserId&select=role"
            ) {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
            }
            if (membersResp.status.value in 200..299) {
                val arr = json.parseToJsonElement(membersResp.bodyAsText()) as? JsonArray
                val role = arr?.firstOrNull()?.let { it as? JsonObject }
                    ?.get("role")?.jsonPrimitive?.content
                if (role != null) return role
            }
            // 2) trips.userId fallback — the creator is always the organizer
            // regardless of whether trip_members was populated yet.
            val tripsResp = client.get(
                "$SUPABASE_URL/rest/v1/trips?id=eq.$tripId&select=userId"
            ) {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
            }
            if (tripsResp.status.value in 200..299) {
                val arr = json.parseToJsonElement(tripsResp.bodyAsText()) as? JsonArray
                val creatorId = arr?.firstOrNull()?.let { it as? JsonObject }
                    ?.get("userId")?.jsonPrimitive?.content
                if (creatorId == authUserId) return "organizer"
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun parseTripSummaryList(raw: String): List<TripSummary> {
        return try {
            val element = json.parseToJsonElement(raw)
            val arr = element as? JsonArray ?: return emptyList()
            arr.mapNotNull { (it as? JsonObject)?.let(::parseTripSummary) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun parseTripSummary(obj: JsonObject): TripSummary? {
        val id = obj["id"]?.jsonPrimitive?.content ?: return null
        val name = obj["name"]?.jsonPrimitive?.content ?: return null
        return TripSummary(
            id = id,
            name = name,
            tagline = obj["tagline"]?.jsonPrimitive?.content ?: "",
            startDate = obj["startDate"]?.jsonPrimitive?.content ?: "",
            endDate = obj["endDate"]?.jsonPrimitive?.content ?: "",
            location = obj["location"]?.jsonPrimitive?.content ?: "",
            joinCode = obj["joinCode"]?.jsonPrimitive?.content ?: "",
            organizerCode = obj["organizerCode"]?.jsonPrimitive?.content ?: "",
            viewerCode = obj["viewerCode"]?.jsonPrimitive?.content ?: "",
            userId = obj["userId"]?.jsonPrimitive?.contentOrNull,
        )
    }

    /** Tiny helper: build a simple flat JSON string object from string pairs. */
    private fun buildJsonString(block: MutableMap<String, String>.() -> Unit): String {
        val m = linkedMapOf<String, String>()
        m.block()
        return m.entries.joinToString(prefix = "{", postfix = "}") { (k, v) ->
            "\"$k\":\"${v.replace("\\", "\\\\").replace("\"", "\\\"")}\""
        }
    }

    private fun loadCachedIfAvailable() {
        // If we already have real data loaded, don't overwrite
        val current = _config.value
        if (current.version > 0 && current.lastUpdated.isNotBlank()) {
            return
        }
        val cached = preferences.getString(KEY_CACHED_CONFIG)
        if (cached != null) {
            val parsed = validateAndParse(cached)
            if (parsed != null) {
                _config.value = parsed
                return
            }
        }
        // Leave as EMPTY_CONFIG — TripListScreen handles the empty state
    }

    fun resetToDemo() {
        preferences.remove(KEY_CACHED_CONFIG)
        preferences.remove(KEY_CONFIG_URL)
        _config.value = DemoData.config
        _error.value = null
    }

    /** Clears the in-memory config (used when returning to the trip list). */
    fun clearConfig() {
        _config.value = EMPTY_CONFIG
        _error.value = null
    }

    private fun validateAndParse(raw: String): AppConfig? {
        return try {
            val config = json.decodeFromString<AppConfig>(raw)
            if (config.version > 0 && config.lastUpdated.isNotBlank()) config else null
        } catch (e: Exception) {
            println("ConfigRepository.validateAndParse: decode failed — ${e::class.simpleName}: ${e.message}")
            null
        }
    }

    /** Inject `"tripId": "<currentTripId>"` into a serialized flat JSON object if a trip is active. */
    private fun withTripId(body: String): String {
        val tripId = getCurrentTripId() ?: return body
        if (!body.startsWith("{")) return body
        // If already has tripId, leave alone
        if (body.contains("\"tripId\"")) return body
        // Insert tripId just after the opening brace
        val inner = body.substring(1)
        return if (inner.startsWith("}")) {
            "{\"tripId\":\"$tripId\"}"
        } else {
            "{\"tripId\":\"$tripId\",$inner"
        }
    }

    suspend fun upsertGolfScore(score: GolfScore): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            // Use the defaults-emitting encoder so clearing a score (score=null)
            // actually flips the column instead of being elided.
            val body = withTripId(jsonForUpsert.encodeToString(score))
            client.post("$SUPABASE_URL/rest/v1/golf_scores") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            // Update local config with the new score
            val current = _config.value
            val updated = current.golfScores.toMutableList()
            val existingIdx = updated.indexOfFirst {
                it.roundId == score.roundId && it.playerId == score.playerId && it.hole == score.hole
            }
            if (existingIdx >= 0) updated[existingIdx] = score else updated.add(score)
            _config.value = current.copy(golfScores = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Atomically increment (or decrement) a points-counter cell via the
     * `increment_points_count` Postgres RPC. The RPC takes a row-level
     * lock so concurrent calls from N phones can never lose updates
     * (the previous read-modify-write path silently dropped increments
     * — see migration 020 for the full reasoning).
     *
     * Belt-and-suspenders:
     *   - Server clamps `count` at 0 (negative deltas can't go below 0)
     *   - Table-level CHECK constraint catches any bypass
     *   - Client retries on network failure (3 attempts with backoff)
     *   - Optimistic local update so the UI updates immediately; the
     *     realtime echo will reconcile if the server settled on a
     *     different value (e.g. someone else also tapped).
     *
     * Returns the new server-side count, or null on irrecoverable
     * failure (3 retries exhausted).
     */
    suspend fun incrementPointsCount(
        tripId: String,
        playerId: String,
        columnKey: String,
        dayDate: String,
        delta: Double,
    ): Double? {
        if (SUPABASE_URL.isBlank()) return null
        val rowId = "${playerId}_${columnKey}_${dayDate}"

        // Optimistic local update — the UI sees the change immediately;
        // realtime echo will overwrite with the authoritative value once
        // the round-trip completes.
        run {
            val current = _config.value
            val rows = current.pointsCounts.toMutableList()
            val idx = rows.indexOfFirst { it.id == rowId }
            val prev = rows.getOrNull(idx)?.count ?: 0.0
            val nextLocal = (prev + delta).coerceAtLeast(0.0)
            val nextRow = PointsCount(
                id = rowId,
                playerId = playerId,
                columnKey = columnKey,
                count = nextLocal,
                dayDate = dayDate,
            )
            if (idx >= 0) rows[idx] = nextRow else rows.add(nextRow)
            _config.value = current.copy(pointsCounts = rows)
        }

        val body = """{"p_trip_id":"$tripId","p_player_id":"$playerId","p_column_key":"$columnKey","p_day_date":"$dayDate","p_delta":$delta}"""
        // 3 attempts with 200/400/800ms backoff. Anything beyond that is
        // a sustained outage and the realtime layer will reconcile when
        // the network recovers.
        var lastError: Throwable? = null
        repeat(3) { attempt ->
            try {
                val resp = client.post("$SUPABASE_URL/rest/v1/rpc/increment_points_count") {
                    header("apikey", SUPABASE_ANON_KEY)
                    header("Authorization", authHeader())
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
                if (resp.status.value in 200..299) {
                    // Body is the bare number returned by the RPC.
                    val text = resp.bodyAsText().trim()
                    return text.toDoubleOrNull()
                }
                // 4xx is permanent (FK violation, bad input) — don't retry.
                if (resp.status.value in 400..499) {
                    lastError = RuntimeException("RPC ${resp.status.value}: ${resp.bodyAsText().take(160)}")
                    return@repeat
                }
                lastError = RuntimeException("RPC ${resp.status.value}")
            } catch (e: Exception) {
                lastError = e
            }
            kotlinx.coroutines.delay(200L * (1 shl attempt))
        }
        println("incrementPointsCount giving up after retries: ${lastError?.message}")
        return null
    }

    /**
     * Remove a contest from the in-memory config StateFlow. Used by
     * GamesAdminRepository.deleteContest right after the server DELETE
     * succeeds so the UI updates immediately instead of waiting on the
     * loadTrip refresh round-trip (and so realtime races can't briefly
     * bring the row back before loadTrip lands).
     */
    fun removeContestLocally(contestId: String) {
        val current = _config.value
        val updated = current.contests.filterNot { it.id == contestId }
        if (updated.size != current.contests.size) {
            _config.value = current.copy(contests = updated)
        }
    }

    suspend fun upsertContest(contest: Contest): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            // Use jsonForUpsert so default-valued fields (status="active",
            // topNAwarded=3, etc.) are emitted explicitly. Without this, the
            // "Reopen to edit" PATCH that sets status back to "active" is a
            // silent no-op — kotlinx omits the field, PostgREST doesn't
            // update the column, and realtime pulls the row back as
            // "completed" a second later.
            val body = withTripId(jsonForUpsert.encodeToString(contest))
            client.post("$SUPABASE_URL/rest/v1/contests") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val current = _config.value
            val updated = current.contests.toMutableList()
            val idx = updated.indexOfFirst { it.id == contest.id }
            if (idx >= 0) updated[idx] = contest else updated.add(contest)
            _config.value = current.copy(contests = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updatePlayerTees(roundId: String, playerTees: Map<String, String>): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            client.patch("$SUPABASE_URL/rest/v1/golf_rounds?id=eq.$roundId") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                contentType(ContentType.Application.Json)
                setBody("""{"playerTees": ${json.encodeToString(playerTees)}}""")
            }
            // Update local config
            val current = _config.value
            val updated = current.golfRounds.map { round ->
                if (round.id == roundId) round.copy(playerTees = playerTees) else round
            }
            _config.value = current.copy(golfRounds = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun upsertWeightEntry(entry: WeightEntry): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            val body = withTripId(json.encodeToString(entry))
            client.post("$SUPABASE_URL/rest/v1/weight_entries") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                header("Prefer", "resolution=merge-duplicates")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val current = _config.value
            val updated = current.weightEntries.toMutableList()
            val idx = updated.indexOfFirst { it.playerId == entry.playerId }
            if (idx >= 0) updated[idx] = entry else updated.add(entry)
            _config.value = current.copy(weightEntries = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updateGuestHandicap(guestId: String, handicap: Double): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            client.patch("$SUPABASE_URL/rest/v1/guests?id=eq.$guestId") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                contentType(ContentType.Application.Json)
                setBody("""{"handicap": $handicap}""")
            }
            val current = _config.value
            val updated = current.guests.map { guest ->
                if (guest.id == guestId) guest.copy(handicap = handicap) else guest
            }
            _config.value = current.copy(guests = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Overwrites `golf_rounds.scrambleShots` for [roundId] with [shots]
     * (hole-number-as-string → ordered list of shot picks). Used by the
     * scorecard's scramble shot tracker. Local config is updated immediately;
     * the realtime channel will push the same change to other players' apps.
     */
    suspend fun setScrambleShots(
        roundId: String,
        shots: Map<String, List<ScrambleShot>>,
    ): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            val body = """{"scrambleShots": ${json.encodeToString(shots)}}"""
            client.patch("$SUPABASE_URL/rest/v1/golf_rounds?id=eq.$roundId") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val current = _config.value
            val updated = current.golfRounds.map { round ->
                if (round.id == roundId) round.copy(scrambleShots = shots) else round
            }
            _config.value = current.copy(golfRounds = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun updatePlayerHandicaps(roundId: String, playerHandicaps: Map<String, Int>): Boolean {
        if (SUPABASE_URL.isBlank()) return false
        return try {
            client.patch("$SUPABASE_URL/rest/v1/golf_rounds?id=eq.$roundId") {
                header("apikey", SUPABASE_ANON_KEY)
                header("Authorization", authHeader())
                contentType(ContentType.Application.Json)
                setBody("""{"playerHandicaps": ${json.encodeToString(playerHandicaps)}}""")
            }
            val current = _config.value
            val updated = current.golfRounds.map { round ->
                if (round.id == roundId) round.copy(playerHandicaps = playerHandicaps) else round
            }
            _config.value = current.copy(golfRounds = updated)
            true
        } catch (_: Exception) {
            false
        }
    }

    companion object {
        private const val KEY_CONFIG_URL = "config_url"
        private const val KEY_CACHED_CONFIG = "cached_config"
        const val KEY_CURRENT_TRIP_ID = "current_trip_id"
        const val KEY_GUEST_ID = "guest_id"

        private val EMPTY_CONFIG = AppConfig(version = 0, lastUpdated = "")

        private val SUPABASE_URL = SupabaseConfig.URL
        private val SUPABASE_ANON_KEY = SupabaseConfig.ANON_KEY
    }
}
