package com.weressobach.app.data

/**
 * Shared Supabase project credentials used by both [ConfigRepository] and
 * [AuthRepository]. Kept in one place so we don't duplicate the URL/key.
 *
 * ┌──────────────────────────────────────────────────────────────────────┐
 * │  SETUP REQUIRED — these are PLACEHOLDERS.                              │
 * │                                                                        │
 * │  Create your own Supabase project (https://supabase.com), then paste  │
 * │  its Project URL and `anon` public key below. The `anon` key is meant │
 * │  to ship in client apps; your Row Level Security policies (see         │
 * │  /supabase/migrations) are what actually protect the data. NEVER put   │
 * │  the `service_role` key in this file.                                  │
 * └──────────────────────────────────────────────────────────────────────┘
 */
object SupabaseConfig {
    const val URL: String = "https://YOUR_PROJECT.supabase.co"
    const val ANON_KEY: String = "YOUR_SUPABASE_ANON_KEY"
}
