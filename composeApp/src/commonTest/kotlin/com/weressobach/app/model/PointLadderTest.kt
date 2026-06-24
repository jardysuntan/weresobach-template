package com.weressobach.app.model

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class PointLadderTest {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ── pointsFor ────────────────────────────────────────────────────────────

    @Test
    fun pointsForPodium() {
        val ladder = PointLadder.DEFAULT
        assertEquals(15, ladder.pointsFor(1))
        assertEquals(12, ladder.pointsFor(2))
        assertEquals(10, ladder.pointsFor(3))
    }

    @Test
    fun pointsForBeyondTable() {
        val ladder = PointLadder(places = listOf(10, 6, 3), beyond = 1, last = -2)
        // 4th place isn't in the table → beyond
        assertEquals(1, ladder.pointsFor(4))
        assertEquals(1, ladder.pointsFor(99))
    }

    @Test
    fun pointsForLastPlaceSentinel() {
        val ladder = PointLadder(places = listOf(10, 6, 3), beyond = 1, last = -2)
        // Sentinel: -1 means "last place" penalty
        assertEquals(-2, ladder.pointsFor(-1))
    }

    @Test
    fun pointsForZeroOrNegativeReturnsZeroExceptSentinel() {
        val ladder = PointLadder.DEFAULT
        assertEquals(0, ladder.pointsFor(0))
        // Anything <0 hits the `last` sentinel; this is the documented contract.
        assertEquals(ladder.last, ladder.pointsFor(-5))
    }

    // ── withPlace ────────────────────────────────────────────────────────────

    @Test
    fun withPlaceOverridesExistingSlot() {
        val ladder = PointLadder(places = listOf(10, 6, 3))
        val updated = ladder.withPlace(1, 20)
        assertEquals(20, updated.pointsFor(1))
        // Other places untouched
        assertEquals(6, updated.pointsFor(2))
    }

    @Test
    fun withPlaceExtendsListWithBeyondPadding() {
        val ladder = PointLadder(places = listOf(10, 6), beyond = 1)
        val updated = ladder.withPlace(4, 0)
        // places now [10, 6, 1, 0] — extend padded with `beyond` then set
        assertEquals(0, updated.pointsFor(4))
        assertEquals(1, updated.pointsFor(3))
    }

    @Test
    fun withPlaceInvalidPlaceIsNoOp() {
        val ladder = PointLadder.DEFAULT
        assertEquals(ladder, ladder.withPlace(0, 5))
        assertEquals(ladder, ladder.withPlace(-1, 5))
    }

    // ── podium helper ────────────────────────────────────────────────────────

    @Test
    fun podiumOnlyEmitsThreePlacesAndZeroEverythingElse() {
        val ladder = PointLadder.podium(first = 5, second = 3, third = 1)
        assertEquals(5, ladder.pointsFor(1))
        assertEquals(3, ladder.pointsFor(2))
        assertEquals(1, ladder.pointsFor(3))
        // Beyond podium is zero (kindler / podium-only scoring)
        assertEquals(0, ladder.pointsFor(4))
        assertEquals(0, ladder.pointsFor(-1))
    }

    @Test
    fun podiumLadderRoundTripsThroughJson() {
        val original = PointLadder.podium(7, 4, 2)
        val encoded = json.encodeToString(PointLadder.serializer(), original)
        val decoded = json.decodeFromString(PointLadder.serializer(), encoded)
        assertEquals(original, decoded)
    }

    // ── default + back-compat alias ──────────────────────────────────────────

    @Test
    fun defaultIsNonEmptyAndDescending() {
        val places = PointLadder.DEFAULT_PLACES
        assertEquals(24, places.size)
        // Strictly non-increasing — never reward a worse finish more than a better one.
        for (i in 1 until places.size) {
            kotlin.test.assertTrue(
                places[i - 1] >= places[i],
                "Place ${i + 1} (${places[i]}) > place $i (${places[i - 1]})",
            )
        }
    }

    @Test
    fun marioKartAliasMatchesDefault() {
        @Suppress("DEPRECATION")
        assertEquals(PointLadder.DEFAULT_PLACES, PointLadder.MARIO_KART_DEFAULT)
    }
}
