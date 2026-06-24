package com.weressobach.app.model

/**
 * Per-round golf game mode. Persisted as a TEXT column on golf_rounds and
 * as defaultGolfGameMode on trips. Held as a [String] in [GolfRound] /
 * [TripMetadata] so an unknown server value won't crash deserialization —
 * use [parse] to convert to the enum and fall back to [STROKE_PLAY].
 *
 * Per-mode tuning lives in [GolfRound.gameConfig] (free-form Map<String,
 * String>). Conventions per mode below. Keep values as strings — joins,
 * CSVs, and numbers are all encoded as text for portability.
 *
 * ## STROKE_PLAY (default)
 *   Plain individual scoring. No extra config.
 *
 * ## MATCH_PLAY
 *   Hole-by-hole win/loss/halve. Teams come from `golf_rounds.pairings`
 *   (the existing groups). Stroke advantages (e.g. "Yangzi gets 3 strokes")
 *   ride on the existing `playerHandicaps` map.
 *   Config keys:
 *     - "teamFormat" → "individual" | "teams" (default "teams")
 *
 * ## SCRAMBLE
 *   Each group picks the best shot; one score per group per hole.
 *   Config keys:
 *     - "mulligansPerHole"     → CSV of `playerId:count` (e.g. "abc123:1")
 *     - "mustUseFromPlayers"   → CSV of `playerId:countPerHole`
 *                                ("must use 1 of YC's or Julian's shots")
 *
 * ## VEGAS
 *   2v2 team game; pair scores form a 2-digit number, low-first.
 *   Difference between teams = points won. Teams come from pairings.
 */
enum class GolfGameMode(val storage: String, val label: String, val short: String) {
    STROKE_PLAY("stroke_play", "Stroke play", "Stroke"),
    MATCH_PLAY("match_play", "Match play", "Match"),
    SCRAMBLE("scramble", "Scramble", "Scramble"),
    FOUR_BALL("four_ball", "Four-ball", "4-ball"),
    ALTERNATE_SHOT("alternate_shot", "Alternate shot", "Alt shot"),
    VEGAS("vegas", "Vegas", "Vegas");

    /**
     * True if the mode records a single team score per hole (one ball, one
     * shared score). The scorecard collapses per-player columns into per-team
     * columns, with the team's anchor playerId carrying the row in
     * golf_scores. Members of the pairing read back the same score.
     */
    val isTeamScoring: Boolean
        get() = this == SCRAMBLE || this == ALTERNATE_SHOT || this == VEGAS

    /**
     * True if individual scores stay AND a derived team-best row is shown.
     * Four-ball (best ball) is the only mode where each player plays their
     * own ball but the team's hole score is the min of the partners.
     */
    val isBestBallStyle: Boolean
        get() = this == FOUR_BALL

    /** Any team-aware mode (collapsed or best-ball). Convenient for UI gating. */
    val hasTeams: Boolean
        get() = isTeamScoring || isBestBallStyle

    companion object {
        // Common free-text aliases the importer / older rounds may produce.
        // Anything not matched here falls back to STROKE_PLAY.
        private val ALIASES: Map<String, GolfGameMode> = mapOf(
            "stroke" to STROKE_PLAY,
            "strokeplay" to STROKE_PLAY,
            "match" to MATCH_PLAY,
            "matchplay" to MATCH_PLAY,
            "scramble" to SCRAMBLE,
            "vegas" to VEGAS,
            // Four-ball is the international name; "best ball" is the common
            // American synonym — both should resolve here.
            "fourball" to FOUR_BALL,
            "4ball" to FOUR_BALL,
            "bestball" to FOUR_BALL,
            // Alternate shot ≡ foursomes (international name).
            "alternateshot" to ALTERNATE_SHOT,
            "altshot" to ALTERNATE_SHOT,
            "foursomes" to ALTERNATE_SHOT,
        )

        /** Resolve a server string into an enum, falling back to STROKE_PLAY. */
        fun parse(s: String?): GolfGameMode {
            if (s.isNullOrBlank()) return STROKE_PLAY
            val k = s.trim().lowercase().replace(' ', '_').replace('-', '_')
            entries.firstOrNull { it.storage == k }?.let { return it }
            // Strip underscores and try the alias table (handles "match",
            // "matchplay", "match_play" with one entry per mode).
            return ALIASES[k.replace("_", "")] ?: STROKE_PLAY
        }

        /** Canonical storage value (lowercase snake_case). */
        fun storageOf(s: String?): String = parse(s).storage
    }
}
