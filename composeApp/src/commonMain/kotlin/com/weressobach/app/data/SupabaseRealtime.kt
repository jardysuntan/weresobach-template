package com.weressobach.app.data

import io.ktor.client.HttpClient
import io.ktor.client.plugins.websocket.WebSockets
import io.ktor.client.plugins.websocket.webSocket
import io.ktor.websocket.Frame
import io.ktor.websocket.readText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

class SupabaseRealtime(
    private val supabaseUrl: String,
    private val anonKey: String,
    private val onChangeDetected: suspend () -> Unit
) {
    private val json = Json { ignoreUnknownKeys = true }
    private var job: Job? = null
    private var refCounter = 0

    private val _status = MutableStateFlow("idle")
    val status: StateFlow<String> = _status.asStateFlow()

    private val watchedTables = listOf(
        "points_counts", "contests", "golf_scores", "golf_tees",
        "events", "venues", "guests", "rsvps", "updates",
        "decisions", "housings", "golf_rounds", "app_meta"
    )

    fun start(scope: CoroutineScope) {
        stop()
        job = scope.launch {
            while (isActive) {
                try {
                    _status.value = "connecting..."
                    connectAndListen()
                } catch (e: Exception) {
                    _status.value = "error: ${e.message?.take(80)}"
                }
                if (isActive) {
                    _status.value = "reconnecting in 5s..."
                    delay(5000)
                }
            }
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _status.value = "stopped"
    }

    private suspend fun connectAndListen() {
        val wsClient = HttpClient {
            install(WebSockets)
        }

        val host = supabaseUrl
            .removePrefix("https://")
            .removePrefix("http://")
            .trimEnd('/')
        val wsUrl = "wss://$host/realtime/v1/websocket?apikey=$anonKey&vsn=1.0.0"

        wsClient.webSocket(wsUrl) {
            _status.value = "connected, joining..."

            // Join a single channel with all table subscriptions
            val ref = (++refCounter).toString()
            val pgChanges = watchedTables.joinToString(",") { table ->
                """{"event":"*","schema":"public","table":"$table"}"""
            }
            val joinMsg = """{"topic":"realtime:db-changes","event":"phx_join","payload":{"config":{"broadcast":{"self":false},"presence":{"key":""},"postgres_changes":[$pgChanges]},"access_token":"$anonKey"},"ref":"$ref"}"""
            send(Frame.Text(joinMsg))

            // Heartbeat every 30s
            val heartbeatJob = launch {
                while (isActive) {
                    delay(30_000)
                    val hbRef = (++refCounter).toString()
                    send(Frame.Text("""{"topic":"phoenix","event":"heartbeat","payload":{},"ref":"$hbRef"}"""))
                }
            }

            var changeCount = 0

            try {
                for (frame in incoming) {
                    if (frame is Frame.Text) {
                        val text = frame.readText()
                        try {
                            val msg = json.decodeFromString<JsonObject>(text)
                            val event = msg["event"]?.jsonPrimitive?.content ?: continue

                            when (event) {
                                "phx_reply" -> {
                                    // Check if join succeeded
                                    val payload = msg["payload"]?.toString() ?: ""
                                    if (payload.contains("\"ok\"")) {
                                        _status.value = "live ($changeCount changes)"
                                    } else {
                                        _status.value = "join failed: ${payload.take(60)}"
                                    }
                                }
                                "postgres_changes" -> {
                                    changeCount++
                                    _status.value = "live ($changeCount changes)"
                                    onChangeDetected()
                                }
                            }
                        } catch (_: Exception) {
                            // Malformed message
                        }
                    }
                }
            } finally {
                heartbeatJob.cancel()
            }
        }

        wsClient.close()
    }
}
