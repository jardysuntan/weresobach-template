package com.weressobach.app.feature.location

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocationLabelsTest {

    @Test
    fun parseSupabaseIsoWithMicrosecondsAndZuluOffset() {
        val ms = parseSupabaseIsoToMillis("2026-05-11T03:14:09.123456+00:00")
        assertNotNull(ms)
        // 2026-05-11 03:14:09.123 UTC = epoch 1778469249.123s
        val expected = 1778469249123L
        assertTrue(kotlin.math.abs(ms - expected) <= 1, "got $ms expected $expected")
    }

    @Test
    fun parseSupabaseIsoWithZSuffix() {
        val ms = parseSupabaseIsoToMillis("2026-05-11T03:14:09Z")
        assertEquals(1778469249000L, ms)
    }

    @Test
    fun parseSupabaseIsoReturnsNullForUnrecognizedShape() {
        // Parser is lenient on out-of-range numeric fields (it doesn't
        // validate calendar correctness) — that's a deliberate trade for
        // simplicity. We only test the shapes the parser explicitly bails on:
        // missing 'T' separator, non-numeric fields, empty input.
        assertNull(parseSupabaseIsoToMillis("not a date"))
        assertNull(parseSupabaseIsoToMillis(""))
        assertNull(parseSupabaseIsoToMillis("2026/05/11 03:14:09"))
    }

    @Test
    fun formatLastSeenJustNowUnderOneMinute() {
        val now = 100_000L
        assertEquals("just now", formatLastSeen(now - 30_000L, now))
        assertEquals("just now", formatLastSeen(now, now))
    }

    @Test
    fun formatLastSeenMinutes() {
        val now = 100_000_000L
        assertEquals("3 min ago", formatLastSeen(now - 3 * 60_000L, now))
        assertEquals("59 min ago", formatLastSeen(now - 59 * 60_000L, now))
    }

    @Test
    fun formatLastSeenHours() {
        val now = 100_000_000L
        assertEquals("1 hr ago", formatLastSeen(now - 60 * 60_000L, now))
        assertEquals("2 hr 15 min ago", formatLastSeen(now - (2 * 60 + 15) * 60_000L, now))
        assertEquals("3 hr ago", formatLastSeen(now - 180 * 60_000L, now))
    }

    @Test
    fun formatLastSeenReturnsNullPastStaleCutoff() {
        // Stale cutoff is 4 hours — anything older drops from the UI.
        val now = 100_000_000L
        assertNull(formatLastSeen(now - (LOCATION_STALE_AFTER_MS + 1_000L), now))
        // Just inside the window still renders.
        val borderline = formatLastSeen(now - (LOCATION_STALE_AFTER_MS - 1_000L), now)
        assertNotNull(borderline)
    }

    @Test
    fun formatLastSeenToleratesClockSkew() {
        // Server timestamp slightly newer than local clock — pretend it's
        // fresh rather than crashing or printing a negative.
        val now = 100_000L
        assertEquals("just now", formatLastSeen(now + 5_000L, now))
    }
}
