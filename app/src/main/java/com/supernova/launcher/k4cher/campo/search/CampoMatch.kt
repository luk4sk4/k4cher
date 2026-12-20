package com.supernova.launcher.k4cher.campo.search

import java.text.Normalizer

// k4cher CAMPO: how a typed query finds a task, a document or a post by its
// title. Case and accents aside ("practica" finds "Práctica"), every word
// typed has to be in the title, and a title that starts with the query
// ranks above one with a word that does, above one that only contains it.
// Pure, so it is tested off the device.
object CampoMatch {

    const val TIER_START = 0
    const val TIER_WORD = 1
    const val TIER_INSIDE = 2

    private val marks = Regex("\\p{Mn}+")
    private val spaces = Regex("\\s+")

    // Lowercase without accents: "Cámara" -> "camara".
    fun fold(text: String): String =
        marks.replace(Normalizer.normalize(text, Normalizer.Form.NFD), "").lowercase()

    // How well [title] matches [query], best first; null when it does not.
    fun tier(title: String, query: String): Int? {
        val words = fold(query).trim().split(spaces).filter { it.isNotEmpty() }
        val folded = fold(title)
        return when {
            words.isEmpty() || words.any { it !in folded } -> null
            folded.startsWith(words.joinToString(" ")) -> TIER_START
            words.all { word -> wordStarts(folded, word) } -> TIER_WORD
            else -> TIER_INSIDE
        }
    }

    private fun wordStarts(folded: String, word: String): Boolean {
        var at = folded.indexOf(word)
        while (at >= 0) {
            if (at == 0 || !folded[at - 1].isLetterOrDigit()) return true
            at = folded.indexOf(word, at + 1)
        }
        return false
    }

    // The items whose title matches, best tier first and [then] among
    // equals, at most [limit].
    fun <T> rank(
        items: List<T>,
        query: String,
        limit: Int,
        title: (T) -> String,
        then: Comparator<T> = Comparator { _, _ -> 0 }
    ): List<T> = items
        .mapNotNull { item -> tier(title(item), query)?.let { item to it } }
        .sortedWith(compareBy<Pair<T, Int>> { it.second }.thenComparator { a, b -> then.compare(a.first, b.first) })
        .take(limit)
        .map { it.first }
}
