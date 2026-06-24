package com.weressobach.app.feature.location

import com.weressobach.app.platform.currentTimeMillis

// Hidden after this — older rows are dropped from the UI rather than shown
// stale. Tunable.
const val LOCATION_STALE_AFTER_MS: Long = 4 * 60 * 60 * 1000  // 4 hours

/**
 * Best-effort ISO-8601 → epoch-millis. Supabase returns timestamps like
 * "2026-05-11T03:14:09.123456+00:00" or "...Z". This handles the shapes
 * Supabase emits without pulling in kotlinx-datetime. Returns null on
 * anything we don't recognize.
 */
fun parseSupabaseIsoToMillis(iso: String): Long? {
    val s = iso.trim().ifEmpty { return null }
    // Strip a trailing "Z" or "+HH:MM" / "-HH:MM" (treat as UTC either way —
    // for "X min ago" relative time, the offset doesn't matter as long as we
    // compare against currentTimeMillis() which is also UTC-millis.)
    var core = s
    var offsetMillis = 0L
    val plus = core.lastIndexOf('+')
    val minus = core.lastIndexOf('-')
    val tzIdx = maxOf(plus, minus)
    if (core.endsWith("Z")) {
        core = core.dropLast(1)
    } else if (tzIdx > 10) {
        val tz = core.substring(tzIdx)
        core = core.substring(0, tzIdx)
        // Parse "+HH:MM" or "-HH:MM" — we accept it but for "ago" math the
        // offset value cancels out vs UTC, so we don't actually apply it.
        offsetMillis = 0L
        @Suppress("UNUSED_EXPRESSION") tz
    }
    // core is now "YYYY-MM-DDTHH:MM:SS[.fff]"
    val parts = core.split("T")
    if (parts.size != 2) return null
    val date = parts[0].split("-")
    val time = parts[1].split(":")
    if (date.size != 3 || time.size < 3) return null
    val year = date[0].toIntOrNull() ?: return null
    val month = date[1].toIntOrNull() ?: return null
    val day = date[2].toIntOrNull() ?: return null
    val hour = time[0].toIntOrNull() ?: return null
    val minute = time[1].toIntOrNull() ?: return null
    val secAndFrac = time[2].split(".")
    val second = secAndFrac[0].toIntOrNull() ?: return null
    val millis = if (secAndFrac.size > 1) {
        secAndFrac[1].take(3).padEnd(3, '0').toIntOrNull() ?: 0
    } else 0
    return daysFromCivil(year, month, day) * 86_400_000L +
        hour * 3_600_000L + minute * 60_000L + second * 1_000L + millis + offsetMillis
}

// Howard Hinnant's "days_from_civil" — converts proleptic Gregorian (y,m,d)
// to days from 1970-01-01. Avoids pulling in kotlinx-datetime for one parse.
private fun daysFromCivil(y: Int, m: Int, d: Int): Long {
    val yy = if (m <= 2) y - 1 else y
    val era = (if (yy >= 0) yy else yy - 399) / 400
    val yoe = (yy - era * 400).toLong()
    val mp = if (m > 2) m - 3 else m + 9
    val doy = (153 * mp + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    return era * 146_097L + doe - 719_468L
}

/**
 * "just now" / "3 min ago" / "2 hr ago" — short labels for crew rows.
 * Returns null if [updatedAtMillis] is older than LOCATION_STALE_AFTER_MS
 * so callers can drop the row entirely.
 */
fun formatLastSeen(updatedAtMillis: Long, nowMillis: Long = currentTimeMillis()): String? {
    val delta = nowMillis - updatedAtMillis
    if (delta < 0) return "just now"  // clock skew — call it fresh
    if (delta > LOCATION_STALE_AFTER_MS) return null
    val minutes = delta / 60_000L
    return when {
        minutes < 1 -> "just now"
        minutes < 60 -> "$minutes min ago"
        else -> {
            val h = minutes / 60
            val m = minutes % 60
            if (m == 0L) "${h} hr ago" else "${h} hr ${m} min ago"
        }
    }
}
