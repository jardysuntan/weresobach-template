package com.weressobach.app.feature.points

import com.weressobach.app.model.PointsCount
import com.weressobach.app.platform.todayLocalIso

/**
 * Generates the inclusive list of trip days (YYYY-MM-DD) between two ISO
 * dates. Returns an empty list when either bound is malformed or end < start.
 *
 * Implemented with proleptic-Gregorian day-counting so we don't pull in a
 * date-time library (kotlinx-datetime isn't on the classpath). Good for the
 * ±5-day ranges trips typically cover.
 */
fun enumerateTripDays(startIso: String, endIso: String): List<String> {
    val s = parseIso(startIso) ?: return emptyList()
    val e = parseIso(endIso) ?: return emptyList()
    if (toEpochDays(e) < toEpochDays(s)) return emptyList()
    val out = mutableListOf<String>()
    var cur = s
    val endDays = toEpochDays(e)
    while (toEpochDays(cur) <= endDays) {
        out.add(formatIso(cur))
        cur = addOneDay(cur)
        if (out.size > 365) break // guard against pathological inputs
    }
    return out
}

/** Today (device local zone), clamped to the trip range. Falls back to the
 *  start date when today is before the trip, and to the end date when after. */
fun defaultSelectedDay(startIso: String, endIso: String): String? {
    val days = enumerateTripDays(startIso, endIso)
    if (days.isEmpty()) return null
    val today = todayLocalIso()
    return when {
        today < days.first() -> days.first()
        today > days.last()  -> days.last()
        else                 -> today
    }
}

/** Sums column totals for one guest, optionally scoped to a day.
 *  When [day] is null, sums across every row for the guest+columnKey pair —
 *  this is the "All days" view. */
fun guestTotal(
    counts: List<PointsCount>,
    guestId: String,
    columnKey: String,
    day: String?,
): Double {
    var total = 0.0
    for (pc in counts) {
        if (pc.playerId != guestId || pc.columnKey != columnKey) continue
        if (day != null && pc.dayDate != day) continue
        total += pc.count
    }
    return total
}

// ── proleptic-Gregorian helpers ────────────────────────────────────────────

private data class Ymd(val y: Int, val m: Int, val d: Int)

private fun parseIso(s: String): Ymd? {
    if (s.length != 10 || s[4] != '-' || s[7] != '-') return null
    val y = s.substring(0, 4).toIntOrNull() ?: return null
    val m = s.substring(5, 7).toIntOrNull() ?: return null
    val d = s.substring(8, 10).toIntOrNull() ?: return null
    if (m !in 1..12 || d !in 1..31) return null
    return Ymd(y, m, d)
}

private fun formatIso(v: Ymd): String =
    "${v.y.toString().padStart(4, '0')}-" +
    "${v.m.toString().padStart(2, '0')}-" +
    v.d.toString().padStart(2, '0')

private fun daysInMonth(y: Int, m: Int): Int = when (m) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (isLeap(y)) 29 else 28
    else -> 0
}

private fun isLeap(y: Int): Boolean = (y % 4 == 0 && y % 100 != 0) || y % 400 == 0

private fun addOneDay(v: Ymd): Ymd {
    val maxDay = daysInMonth(v.y, v.m)
    return when {
        v.d < maxDay -> v.copy(d = v.d + 1)
        v.m < 12     -> Ymd(v.y, v.m + 1, 1)
        else         -> Ymd(v.y + 1, 1, 1)
    }
}

/** Approximate epoch-day index using a simple proleptic-Gregorian count. We
 *  only ever compare adjacent dates to detect ordering — exact correctness
 *  vs. real epoch isn't required. */
private fun toEpochDays(v: Ymd): Long {
    var days = 0L
    for (y in 1970 until v.y) days += if (isLeap(y)) 366 else 365
    for (m in 1 until v.m) days += daysInMonth(v.y, m)
    days += (v.d - 1)
    return days
}
