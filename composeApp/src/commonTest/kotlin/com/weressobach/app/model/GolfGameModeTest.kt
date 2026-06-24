package com.weressobach.app.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Tests for the per-round `gameMode` + `gameConfig` plumbing.
 *
 * `gameMode` is held as a String on [GolfRound] so the server can roll out
 * future modes without crashing older clients — [GolfGameMode.parse] always
 * resolves to a known enum, defaulting to STROKE_PLAY on unknown values.
 */
class GolfGameModeTest {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    // ── parse ────────────────────────────────────────────────────────────

    @Test
    fun parseExactStorage() {
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("stroke_play"))
        assertEquals(GolfGameMode.MATCH_PLAY, GolfGameMode.parse("match_play"))
        assertEquals(GolfGameMode.SCRAMBLE, GolfGameMode.parse("scramble"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("four_ball"))
        assertEquals(GolfGameMode.ALTERNATE_SHOT, GolfGameMode.parse("alternate_shot"))
        assertEquals(GolfGameMode.VEGAS, GolfGameMode.parse("vegas"))
    }

    @Test
    fun parseFourBallSynonyms() {
        // "Best ball" is the most common US name; "fourball" is the rule book
        // term. Both must land on FOUR_BALL.
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("Four-ball"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("Four Ball"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("fourball"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("4-ball"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("Best Ball"))
        assertEquals(GolfGameMode.FOUR_BALL, GolfGameMode.parse("best ball"))
    }

    @Test
    fun parseAlternateShotSynonyms() {
        // "Foursomes" is the rule book term; "alt shot" is the casual one.
        assertEquals(GolfGameMode.ALTERNATE_SHOT, GolfGameMode.parse("Alternate Shot"))
        assertEquals(GolfGameMode.ALTERNATE_SHOT, GolfGameMode.parse("alt shot"))
        assertEquals(GolfGameMode.ALTERNATE_SHOT, GolfGameMode.parse("alternate-shot"))
        assertEquals(GolfGameMode.ALTERNATE_SHOT, GolfGameMode.parse("Foursomes"))
    }

    @Test
    fun parseHandlesSpacesDashesAndCase() {
        // Importer's free-text format ("Match Play", "match-play") gets
        // squeezed into the canonical lowercase_snake form.
        assertEquals(GolfGameMode.MATCH_PLAY, GolfGameMode.parse("Match Play"))
        assertEquals(GolfGameMode.MATCH_PLAY, GolfGameMode.parse("match-play"))
        assertEquals(GolfGameMode.SCRAMBLE, GolfGameMode.parse("SCRAMBLE"))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("Stroke Play"))
    }

    @Test
    fun parseShortAliasesFromFreeTextFormats() {
        // The admin editor's legacy "Format" picker has these short labels —
        // when ImportCommitter derives gameMode from format, they must map.
        assertEquals(GolfGameMode.MATCH_PLAY, GolfGameMode.parse("Match"))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("Stroke"))
        assertEquals(GolfGameMode.SCRAMBLE, GolfGameMode.parse("Scramble"))
        assertEquals(GolfGameMode.VEGAS, GolfGameMode.parse("Vegas"))
    }

    @Test
    fun parseUnknownFallsBackToStrokePlay() {
        // The whole point of holding gameMode as String + parse() — a new
        // mode the client doesn't know about must not crash.
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("skins"))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("wolf"))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse(""))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse(null))
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse("   "))
    }

    @Test
    fun storageOfNormalizesToCanonicalForm() {
        assertEquals("match_play", GolfGameMode.storageOf("Match Play"))
        assertEquals("scramble", GolfGameMode.storageOf("Scramble"))
        assertEquals("stroke_play", GolfGameMode.storageOf("not a real mode"))
    }

    // ── GolfRound serialization ──────────────────────────────────────────

    @Test
    fun golfRoundDefaultsToStrokePlayWhenServerOmitsField() {
        // Older trips written before migration 008 land here.
        val raw = """
            {"id":"r1","venueId":"v1","date":"2026-05-27"}
        """.trimIndent()
        val round = json.decodeFromString<GolfRound>(raw)
        assertEquals("stroke_play", round.gameMode)
        assertTrue(round.gameConfig.isEmpty())
    }

    @Test
    fun golfRoundCarriesGameModeAndConfigThroughRoundTrip() {
        val raw = """
            {
              "id":"r2",
              "venueId":"v1",
              "date":"2026-05-27",
              "gameMode":"scramble",
              "gameConfig":{"mulligansPerHole":"daniel:1","mustUseFromPlayers":"yc:1,julian:1"}
            }
        """.trimIndent()
        val round = json.decodeFromString<GolfRound>(raw)
        assertEquals("scramble", round.gameMode)
        assertEquals(GolfGameMode.SCRAMBLE, GolfGameMode.parse(round.gameMode))
        assertEquals("daniel:1", round.gameConfig["mulligansPerHole"])
        assertEquals("yc:1,julian:1", round.gameConfig["mustUseFromPlayers"])
    }

    @Test
    fun golfRoundSurvivesUnknownGameMode() {
        // Forward compatibility: a future "skins" mode parses as STROKE_PLAY
        // on this client without throwing during deserialization.
        val raw = """
            {"id":"r3","venueId":"v1","date":"2026-05-27","gameMode":"skins"}
        """.trimIndent()
        val round = json.decodeFromString<GolfRound>(raw)
        assertEquals("skins", round.gameMode) // raw value preserved
        assertEquals(GolfGameMode.STROKE_PLAY, GolfGameMode.parse(round.gameMode))
    }

    // ── TripMetadata ─────────────────────────────────────────────────────

    @Test
    fun tripMetadataDefaultsDefaultModeToStrokePlay() {
        val raw = """{"name":"Bach","tagline":"","startDate":"","endDate":""}"""
        val meta = json.decodeFromString<TripMetadata>(raw)
        assertEquals("stroke_play", meta.defaultGolfGameMode)
    }

    @Test
    fun tripMetadataReadsDefaultGolfGameMode() {
        val raw = """
            {"name":"Bach","tagline":"","startDate":"","endDate":"","defaultGolfGameMode":"scramble"}
        """.trimIndent()
        val meta = json.decodeFromString<TripMetadata>(raw)
        assertEquals(GolfGameMode.SCRAMBLE, GolfGameMode.parse(meta.defaultGolfGameMode))
    }

    // ── ScrambleShot serialization ───────────────────────────────────────

    @Test
    fun scrambleShotsDefaultsToEmptyWhenServerOmitsField() {
        // Rounds written before migration 009 won't have the column. The
        // Kotlin default must take over so deserialization doesn't blow up.
        val raw = """
            {"id":"r1","venueId":"v1","date":"2026-05-27","gameMode":"scramble"}
        """.trimIndent()
        val round = json.decodeFromString<GolfRound>(raw)
        assertTrue(round.scrambleShots.isEmpty())
    }

    @Test
    fun scrambleShotsRoundTripsOrderedPerHole() {
        // Live scramble: hole 1 has drive→approach→putt sequence; order is
        // load-bearing because labels mean different things at different
        // positions in the hole.
        val raw = """
            {
              "id":"r2","venueId":"v1","date":"2026-05-27","gameMode":"scramble",
              "scrambleShots": {
                "1": [
                  {"playerId": "yangzi", "label": "drive"},
                  {"playerId": "yc",     "label": "approach"},
                  {"playerId": "me",     "label": "putt"}
                ],
                "5": [
                  {"playerId": "julian", "label": ""}
                ]
              }
            }
        """.trimIndent()
        val round = json.decodeFromString<GolfRound>(raw)
        val hole1 = round.scrambleShots["1"].orEmpty()
        assertEquals(3, hole1.size)
        assertEquals("yangzi", hole1[0].playerId)
        assertEquals("drive", hole1[0].label)
        assertEquals("approach", hole1[1].label)
        assertEquals("putt", hole1[2].label)

        val hole5 = round.scrambleShots["5"].orEmpty()
        assertEquals(1, hole5.size)
        assertEquals("julian", hole5[0].playerId)
        assertTrue(hole5[0].label.isEmpty())
    }

    @Test
    fun scrambleShotLabelDefaultsToEmpty() {
        // Convenience: most quick adds won't bother typing a label, and the
        // default must let serialization succeed when the field is missing.
        val raw = """{"playerId":"abc"}"""
        val shot = json.decodeFromString<ScrambleShot>(raw)
        assertEquals("abc", shot.playerId)
        assertEquals("", shot.label)
    }
}
