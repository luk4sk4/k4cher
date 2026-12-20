package com.supernova.launcher.k4cher.campo.reading

import kotlinx.serialization.Serializable
import java.time.LocalDate

// k4cher CAMPO lecturas: what the reading page keeps. Documents the user
// added from the phone (books and papers, opened through the Storage Access
// Framework), the Substack feeds they follow and the newest posts of each.

@Serializable
enum class ReadingKind { BOOK, PAPER }

// A document on the phone. [uri] is a content uri k4cher holds a persistable
// read grant for. Progress is a page of [pageCount] for PDFs (read in
// k4cher's own reader), unknown for EPUBs (read in another app) until the
// user marks them finished.
@Serializable
data class ReadingItem(
    val id: String,
    val uri: String,
    val title: String,
    val kind: ReadingKind,
    val mime: String,
    val page: Int = 0,
    val pageCount: Int = 0,
    val finished: Boolean = false,
    val lastOpened: Long? = null,
    val addedAt: Long = 0
) {
    val isPdf: Boolean get() = mime == Library.PDF
}

// A feed the user follows, by its normalised https url.
@Serializable
data class Feed(val url: String, val title: String = "")

// A post of a feed, its body kept apart in a file (PostBodies).
@Serializable
data class Post(
    val id: String,
    val feedUrl: String,
    val title: String,
    val author: String = "",
    val publishedAt: Long = 0,
    val link: String = "",
    val read: Boolean = false
)

// Minutes read today in k4cher's own readers; [day] is an ISO date, and a
// new day starts from nothing.
@Serializable
data class ReadingDay(val day: String = "", val millis: Long = 0) {

    // [millis] more read on [today], starting over on a new day.
    fun plus(millis: Long, today: LocalDate): ReadingDay {
        val key = today.toString()
        return ReadingDay(key, on(today) + millis.coerceAtLeast(0))
    }

    // What was read on [today].
    fun on(today: LocalDate): Long = if (day == today.toString()) millis else 0L
}
