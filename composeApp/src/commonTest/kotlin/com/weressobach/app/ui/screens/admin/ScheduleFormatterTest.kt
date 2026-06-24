package com.weressobach.app.ui.screens.admin

import kotlin.test.Test
import kotlin.test.assertEquals

class ScheduleFormatterTest {

    @Test
    fun formatsMorningSlot() {
        assertEquals("May 30 · 8 AM", formatScheduleShort("2026-05-30T08:00"))
    }

    @Test
    fun formatsEveningSlotWithMinutes() {
        assertEquals("May 30 · 8:30 PM", formatScheduleShort("2026-05-30T20:30"))
    }

    @Test
    fun midnightFormatsAs12AM() {
        assertEquals("May 30 · 12 AM", formatScheduleShort("2026-05-30T00:00"))
    }

    @Test
    fun noonFormatsAs12PM() {
        assertEquals("May 30 · 12 PM", formatScheduleShort("2026-05-30T12:00"))
    }

    @Test
    fun unparseableInputReturnedRaw() {
        // Never disappear a value silently — show whatever the host set.
        assertEquals("not-a-date", formatScheduleShort("not-a-date"))
    }

    @Test
    fun trailingTimezoneStillParses() {
        assertEquals("Jun 1 · 10 AM", formatScheduleShort("2026-06-01T10:00:00Z"))
    }
}
