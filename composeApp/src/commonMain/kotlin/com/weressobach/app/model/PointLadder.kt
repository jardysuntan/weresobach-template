package com.weressobach.app.model

import kotlinx.serialization.Serializable

/**
 * Olympics-style point ladder — up to 24 places, plus fallback for anyone
 * who finishes beyond the table.
 *
 * `places[0]` = points awarded for finishing 1st, `places[1]` = 2nd, etc.
 * Anything past `places.size` gets `beyond`. Last-place punishment is `last`
 * (negative number deducted from the offender's total).
 *
 * The default ladder is the smooth gradient used in Mario-Kart-style party
 * scoring: gold/silver/bronze on top, ties at 4-5, 6-7, etc. so close
 * finishers don't get penalized by tiny margins.
 */
@Serializable
data class PointLadder(
    val places: List<Int> = DEFAULT_PLACES,
    val beyond: Int = 1,
    val last: Int = -2,
) {
    /** Points for a 1-indexed `place`. Place == -1 means last-place punishment. */
    fun pointsFor(place: Int): Int = when {
        place < 0 -> last
        place < 1 -> 0
        place <= places.size -> places[place - 1]
        else -> beyond
    }

    /** Returns a new ladder with a different point value for the given 1-indexed place. */
    fun withPlace(place: Int, points: Int): PointLadder {
        if (place < 1) return this
        val next = places.toMutableList()
        while (next.size < place) next.add(beyond)
        next[place - 1] = points
        return copy(places = next)
    }

    companion object {
        /**
         * Smooth 24-place ladder.
         * 1st 15 / 2nd 12 / 3rd 10 / 4th-5th 9 / 6th-7th 8 / 8th-9th 7 /
         * 10th-12th 6 / 13th-15th 5 / 16th-18th 4 / 19th-21st 3 /
         * 22nd-23rd 2 / 24th 1.
         */
        val DEFAULT_PLACES = listOf(
            15, 12, 10, 9, 9, 8, 8, 7, 7, 6, 6, 6,
            5, 5, 5, 4, 4, 4, 3, 3, 3, 2, 2, 1,
        )

        /** Backwards-compat alias — older code references this name. */
        @Deprecated("Use DEFAULT_PLACES", ReplaceWith("DEFAULT_PLACES"))
        val MARIO_KART_DEFAULT = DEFAULT_PLACES

        val DEFAULT = PointLadder()

        /** Quick podium-only ladder (1st/2nd/3rd, everyone else = 0). */
        fun podium(first: Int, second: Int, third: Int): PointLadder =
            PointLadder(places = listOf(first, second, third), beyond = 0, last = 0)
    }
}
