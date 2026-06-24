package com.weressobach.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Canonical 20-color palette for team swatches. The host picks one from this
 * row when creating a team; the saved value is the 6-char uppercase hex (no
 * leading '#') so the existing `ContestTeam.color` column stays free-form
 * while the picker stays constrained.
 *
 * Order is roughly spectrum-ordered (warm → cool → neutral) so the row reads
 * like a rainbow rather than a random grid.
 */
object TeamColors {
    val PALETTE: List<String> = listOf(
        "E53935", // red
        "F4511E", // deep orange
        "FB8C00", // orange
        "FFB300", // amber
        "FDD835", // yellow
        "C0CA33", // lime
        "7CB342", // light green
        "43A047", // green
        "00897B", // teal
        "00ACC1", // cyan
        "039BE5", // light blue
        "1E88E5", // blue
        "3949AB", // indigo
        "5E35B1", // deep purple
        "8E24AA", // purple
        "D81B60", // pink
        "FF7043", // coral
        "6D4C41", // brown
        "546E7A", // blue grey
        "757575", // grey
    )

    /** Parse a stored team color (with or without '#') into a Compose Color. */
    fun parse(hex: String?): Color? {
        if (hex.isNullOrBlank()) return null
        val cleaned = hex.removePrefix("#").trim()
        if (cleaned.length != 6) return null
        val rgb = cleaned.toLongOrNull(16) ?: return null
        return Color(0xFF000000 or rgb)
    }
}
