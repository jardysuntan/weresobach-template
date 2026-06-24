package com.weressobach.app.model

/**
 * Derived team for a team-mode golf round. NOT a persisted entity — teams
 * come straight from [GolfRound.pairings] (one team per pairing group), with
 * name + color sidecars stored in [GolfRound.gameConfig] under
 * `team_<index>_name` / `team_<index>_color` keys.
 *
 * The team's score row in `golf_scores` lives under [anchorId] — chosen as
 * the first member of the pairing. All teammates read back the same value.
 * Caveat: if the host reshuffles pairings mid-round, scores attached to the
 * old anchor stay where they are; the new anchor's slot starts empty. The
 * Quick Edit dialog warns about this.
 */
data class GolfTeam(
    val index: Int,
    val memberIds: List<String>,
    val name: String,
    val colorHex: String?,
) {
    val anchorId: String get() = memberIds.firstOrNull().orEmpty()

    companion object {
        fun nameKey(index: Int): String = "team_${index}_name"
        fun colorKey(index: Int): String = "team_${index}_color"

        /** Materialize the teams for [round]. Empty pairings produce no teams. */
        fun forRound(round: GolfRound): List<GolfTeam> =
            round.pairings.mapIndexed { idx, ids ->
                val name = round.gameConfig[nameKey(idx)]
                    ?.takeIf { it.isNotBlank() }
                    ?: defaultName(idx)
                val color = round.gameConfig[colorKey(idx)]?.takeIf { it.isNotBlank() }
                GolfTeam(index = idx, memberIds = ids, name = name, colorHex = color)
            }.filter { it.memberIds.isNotEmpty() }

        fun defaultName(index: Int): String = "Team ${index + 1}"
    }
}
