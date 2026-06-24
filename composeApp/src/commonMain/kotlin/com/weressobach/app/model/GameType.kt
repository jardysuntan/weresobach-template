package com.weressobach.app.model

/**
 * Canonical catalog of game types the Olympics builder + Contest editor
 * surface as chips. The string keys are persisted to Supabase
 * (contests.gameType), so changing a key requires a migration.
 *
 * Ordering here drives the chip order in the picker; keep the "most
 * common at the top" rule. `custom` always lives at the end.
 *
 * Note: no built-in drinking-game types live here anymore (removed
 * 2026-05-21 after App Store 4.3 round-2 feedback). Hosts who want
 * one create a "Custom team game" with whatever title they like — the
 * app no longer ships named drinking-game chips.
 */
data class GameTypeOption(
    val key: String,
    val label: String,
    /** One-line subtitle that gives the host context. Optional. */
    val hint: String? = null,
    /** Defaults to false; flip to true for game types that are naturally
     *  team-based so the Add-a-game sheet pre-checks "Team game?". */
    val defaultTeam: Boolean = false,
)

object GameTypes {
    /** The first entry is what shows up as the default chip selection on
     *  every Add-a-Game surface (Olympics picker, AddOrEditGameSheet,
     *  QuickAddSheets). Kahoot-style trivia leads because it's the most
     *  broadly inclusive game type — everyone can play, no console
     *  required, runs on any phone — and it doesn't presume a specific
     *  bachelor-party demographic. */
    val ALL: List<GameTypeOption> = listOf(
        GameTypeOption("kahoot_trivia",   "Trivia (Kahoot-style)",
            hint = "Live multi-device questions with a timer."),
        GameTypeOption("yangzi_jeopardy", "Jeopardy",
            hint = "Trivia about the guest of honor."),
        GameTypeOption("team_custom",     "Team game (custom)",
            hint = "2v2 / team relay / anything you can name. You set the title, rules, and members.",
            defaultTeam = true),
        GameTypeOption("golf_stroke_play","Golf — Stroke play",
            hint = "Lowest total strokes wins."),
        GameTypeOption("golf_scramble",   "Golf — Scramble",
            hint = "Per-team best ball.", defaultTeam = true),
        GameTypeOption("golf_wolf",       "Golf — Wolf",
            hint = "Per-hole tee-shot picker."),
        GameTypeOption("golf_skins",      "Golf — Skins",
            hint = "Lowest hole wins the pot."),
        GameTypeOption("olympics_event",  "Generic event",
            hint = "Ad-hoc relay, heat, or contest that doesn't fit a specific game above."),
        GameTypeOption("custom",          "Custom game (edit later)",
            hint = "Pick this when you'll figure out the details closer to the date. " +
                "Describe it in the rules field once it's locked in."),
    )

    val BY_KEY: Map<String, GameTypeOption> = ALL.associateBy { it.key }

    fun labelOf(key: String): String =
        BY_KEY[key]?.label ?: key.replace('_', ' ').replaceFirstChar { it.uppercase() }
}
