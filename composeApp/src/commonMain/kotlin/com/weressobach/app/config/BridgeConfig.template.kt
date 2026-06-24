package com.weressobach.app.config

/**
 * Template for BridgeConfig.kt (gitignored sibling).
 *
 * First-time setup:
 *   1. Copy this file to BridgeConfig.kt in the same directory:
 *      cp BridgeConfig.template.kt BridgeConfig.kt
 *   2. Fill in URL + TOKEN with your bridge endpoint and admin API key.
 *   3. Make sure BridgeConfig.kt is listed in .gitignore (it is by default).
 *
 * This is the Path-B admin config: the KMP client calls the bridge directly
 * using your admin token. Phase-2 Path-A (Edge Function + per-user BYO keys)
 * replaces this with a Supabase Edge Function call; see
 * `supabase/functions/parse-trip-doc/README.md`.
 */
object BridgeConfigTemplate {
    const val URL = "https://your-bridge.example.com"   // no trailing slash
    const val TOKEN = "sk_live_REPLACE_ME"
}
