package com.weressobach.app.data

import com.weressobach.app.feature.location.LocationSharingRepository
import com.weressobach.app.feature.trivia.TriviaRepository
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout

object AppDependencies {
    val preferences: PlatformPreferences by lazy { createPlatformPreferences() }
    val authRepository: AuthRepository by lazy {
        AuthRepository(
            preferences = preferences,
            supabaseUrl = SupabaseConfig.URL,
            anonKey = SupabaseConfig.ANON_KEY,
        )
    }
    val configRepository: ConfigRepository by lazy {
        ConfigRepository(preferences, authRepository)
    }

    // Shared HTTP client for the import flow (BridgeClient + ImportCommitter).
    // Distinct from ConfigRepository's internal client to avoid coupling.
    //
    // The bridge's /api/v1/extract call can take 15-30s under Gemini
    // free-tier 429 backoffs + long-doc chunking. The default Ktor Darwin
    // socket timeout (30s) was firing mid-retry, surfacing as
    // "Socket timeout has expired" on the client. 120s gives generous
    // headroom for the worst-case extract path.
    private val importHttp: HttpClient by lazy {
        HttpClient {
            install(HttpTimeout) {
                requestTimeoutMillis = 120_000
                connectTimeoutMillis = 20_000
                socketTimeoutMillis = 120_000
            }
        }
    }
    val bridgeClient: BridgeClient by lazy { BridgeClient(importHttp) }
    val importCommitter: ImportCommitter by lazy { ImportCommitter(importHttp) }

    val locationSharingRepository: LocationSharingRepository by lazy {
        LocationSharingRepository()
    }
    val triviaRepository: TriviaRepository by lazy { TriviaRepository() }
}
