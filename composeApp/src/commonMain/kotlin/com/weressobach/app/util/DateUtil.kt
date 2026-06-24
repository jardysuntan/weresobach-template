package com.weressobach.app.util

/**
 * Pure-Kotlin date utilities for ISO date strings ("YYYY-MM-DD").
 * No platform dependencies — uses Zeller's congruence for day-of-week.
 */
object DateUtil {

    private val DAY_NAMES = arrayOf("Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri")
    private val DAY_NAMES_FULL = arrayOf("Saturday", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday")
    private val MONTH_NAMES = arrayOf(
        "", "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )
    private val MONTH_NAMES_SHORT = arrayOf(
        "", "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    /**
     * Parse "YYYY-MM-DD" into (year, month, day). Returns null on any
     * malformed input (empty string, missing parts, non-numeric parts) so
     * callers can fall back gracefully instead of crashing the screen.
     * Importer + LLM extraction occasionally produce empty or junk dates.
     */
    private fun parse(iso: String): Triple<Int, Int, Int>? {
        val parts = iso.split("-")
        if (parts.size < 3) return null
        val y = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        val d = parts[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        return Triple(y, m, d)
    }

    /** Day of week abbreviation for an ISO date string. E.g. "2026-05-27" → "Wed" */
    fun dayOfWeek(iso: String): String {
        val (y, m, d) = parse(iso) ?: return iso
        return DAY_NAMES[zellerIndex(y, m, d)]
    }

    /** Full day of week name. E.g. "2026-05-27" → "Wednesday" */
    fun dayOfWeekFull(iso: String): String {
        val (y, m, d) = parse(iso) ?: return iso
        return DAY_NAMES_FULL[zellerIndex(y, m, d)]
    }

    /** Zeller's congruence — returns 0=Sat, 1=Sun, 2=Mon, ..., 6=Fri */
    private fun zellerIndex(year: Int, month: Int, day: Int): Int {
        var y = year
        var m = month
        if (m < 3) { m += 12; y-- }
        val q = day
        val k = y % 100
        val j = y / 100
        val h = (q + (13 * (m + 1)) / 5 + k + k / 4 + j / 4 - 2 * j) % 7
        return ((h % 7) + 7) % 7 // ensure non-negative
    }

    /**
     * Generate the list of days between startDate and endDate (inclusive).
     * Returns List of Triple(dayAbbrev, dayOfMonth, isoDate).
     * E.g. ("Wed", "27", "2026-05-27")
     */
    fun generateDayList(startDate: String, endDate: String): List<Triple<String, String, String>> {
        val result = mutableListOf<Triple<String, String, String>>()
        if (parse(startDate) == null || parse(endDate) == null) return result
        var current = startDate
        while (current <= endDate) {
            val parsed = parse(current) ?: break
            result.add(Triple(dayOfWeek(current), parsed.third.toString(), current))
            current = nextDay(current) ?: break
        }
        return result
    }

    /** Advance an ISO date by one day. Returns null on bad input. */
    private fun nextDay(iso: String): String? {
        val (y, m, d) = parse(iso) ?: return null
        val dim = daysInMonth(y, m)
        return if (d < dim) {
            "${pad4(y)}-${pad2(m)}-${pad2(d + 1)}"
        } else if (m < 12) {
            "${pad4(y)}-${pad2(m + 1)}-01"
        } else {
            "${pad4(y + 1)}-01-01"
        }
    }

    private fun pad2(n: Int): String = if (n < 10) "0$n" else "$n"
    private fun pad4(n: Int): String = n.toString().padStart(4, '0')

    private fun daysInMonth(year: Int, month: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (year % 4 == 0 && (year % 100 != 0 || year % 400 == 0)) 29 else 28
        else -> 30
    }

    /**
     * Format a date range for display.
     * E.g. ("2026-05-27", "2026-06-01") → "May 27 – Jun 1, 2026"
     * Same month: ("2026-05-27", "2026-05-30") → "May 27 – 30, 2026"
     */
    fun formatDateRange(startDate: String, endDate: String): String {
        val start = parse(startDate)
        val end = parse(endDate)
        if (start == null || end == null) return "$startDate – $endDate"
        val (sy, sm, sd) = start
        val (ey, em, ed) = end
        return if (sm == em && sy == ey) {
            "${MONTH_NAMES_SHORT[sm]} $sd – $ed, $sy"
        } else if (sy == ey) {
            "${MONTH_NAMES_SHORT[sm]} $sd – ${MONTH_NAMES_SHORT[em]} $ed, $sy"
        } else {
            "${MONTH_NAMES_SHORT[sm]} $sd, $sy – ${MONTH_NAMES_SHORT[em]} $ed, $ey"
        }
    }

    /** Short month + day. E.g. "2026-05-27" → "May 27" */
    fun formatShortDate(iso: String): String {
        val (_, m, d) = parse(iso) ?: return iso
        return "${MONTH_NAMES_SHORT[m]} $d"
    }

    /**
     * Convert ISO date to epoch millis (midnight UTC). Returns 0L on bad
     * input — callers that compare against "now" will treat the row as
     * very old, which is fine for the few sort/filter call sites.
     */
    fun isoToEpochMs(iso: String): Long {
        val (y, m, d) = parse(iso) ?: return 0L
        // Days from epoch (1970-01-01) using a simple algorithm
        var days = 0L
        for (yr in 1970 until y) {
            days += if (yr % 4 == 0 && (yr % 100 != 0 || yr % 400 == 0)) 366 else 365
        }
        for (mo in 1 until m) {
            days += daysInMonth(y, mo)
        }
        days += d - 1
        return days * 86_400_000L
    }

    /**
     * Format a day header from an ISO date.
     * E.g. "2026-05-27" → "Wednesday, May 27"
     */
    fun formatDayHeader(iso: String): String {
        val (_, m, d) = parse(iso) ?: return iso
        return "${dayOfWeekFull(iso)}, ${MONTH_NAMES[m]} $d"
    }

    /**
     * Best-effort readable rendering of the Supabase-style "lastUpdated"
     * timestamp. Input examples:
     *   "2026-05-14 23:42:05.978419+00"
     *   "2026-05-14T23:42:05Z"
     *   "2026-05-14 23:42:05"
     *
     * Output: "May 14, 11:42 PM" (12-hour clock, no microseconds, no TZ).
     *
     * Returns the original string if the format isn't recognized — never
     * throws, so a malformed lastUpdated still renders something.
     */
    fun formatUpdatedTimestamp(raw: String): String {
        if (raw.isBlank()) return ""
        // Strip fractional seconds + timezone suffix, normalize the date/time
        // separator. We just need YYYY-MM-DD HH:MM up front.
        val cleaned = raw.replace('T', ' ').trim()
        val datePart = cleaned.substringBefore(' ')
        val rest = cleaned.removePrefix(datePart).trim()
        val timePart = rest.substringBefore('.').substringBefore('+').substringBefore('Z').trim()
        return try {
            val (_, m, d) = parse(datePart) ?: return raw
            val hm = timePart.split(":")
            val hour = hm.getOrNull(0)?.toIntOrNull() ?: return raw
            val minute = hm.getOrNull(1)?.toIntOrNull() ?: return raw
            val period = if (hour >= 12) "PM" else "AM"
            val hour12 = when {
                hour == 0 -> 12
                hour > 12 -> hour - 12
                else -> hour
            }
            val mm = if (minute < 10) "0$minute" else "$minute"
            "${MONTH_NAMES_SHORT[m]} $d, $hour12:$mm $period"
        } catch (_: Exception) {
            raw
        }
    }
}
