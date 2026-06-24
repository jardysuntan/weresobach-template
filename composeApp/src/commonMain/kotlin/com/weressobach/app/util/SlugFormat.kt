package com.weressobach.app.util

private val SMALL_WORDS = setOf(
    "a", "an", "and", "as", "at", "but", "by", "for", "in", "of", "on", "or", "the", "to", "vs"
)

/**
 * Convert a kebab/snake-case slug like "revere-golf-club-lexington" into a
 * display title "Revere Golf Club Lexington". Used as a fallback when we have
 * the slug id but no canonical name from the upstream golf-course lookup.
 */
fun String.titleizeSlug(): String {
    if (isEmpty()) return this
    val words = replace('_', ' ').replace('-', ' ').split(' ').filter { it.isNotEmpty() }
    return words.mapIndexed { idx, w ->
        if (idx > 0 && w.lowercase() in SMALL_WORDS) w.lowercase()
        else w.replaceFirstChar { it.uppercaseChar() }
    }.joinToString(" ")
}
