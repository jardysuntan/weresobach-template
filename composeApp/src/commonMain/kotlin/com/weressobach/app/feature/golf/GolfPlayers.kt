package com.weressobach.app.feature.golf

import com.weressobach.app.model.AppConfig
import com.weressobach.app.model.GolfRound

/**
 * Find the golf-typed event matching a round (same venue + date + golf
 * type/category). Used by the RSVP→roster sync to know which event's
 * "going" toggles should additively persist a player onto the round's
 * playerIds.
 *
 * Reads are now strict: [GolfRound.playerIds] is the canonical roster, no
 * derived-union. That keeps a stray RSVP-off from yanking someone off the
 * scorecard and orphaning their golf_scores rows.
 */
fun matchingGolfEventFor(round: GolfRound, config: AppConfig) = config.events.firstOrNull { e ->
    e.venueId == round.venueId &&
        e.date == round.date &&
        (
            e.type?.equals("golf", ignoreCase = true) == true ||
                e.category?.equals("golf", ignoreCase = true) == true
        )
}

