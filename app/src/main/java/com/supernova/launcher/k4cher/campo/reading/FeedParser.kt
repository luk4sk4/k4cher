package com.supernova.launcher.k4cher.campo.reading

import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

// The few pull-parser moves the feed reader makes. On the device it is
// Android's XmlPullParser (PullFeedXml); in the unit tests, the JDK's StAX,
// since android.jar's parser is a stub off the device.
interface FeedXml {
    // Moves on to the next START, END, TEXT or DONE.
    fun next(): Int

    // The local name of the tag just started or ended.
    val name: String

    // The text just read (CDATA included).
    val text: String

    fun attribute(name: String): String?

    companion object {
        const val DONE = 1
        const val START = 2
        const val END = 3
        const val TEXT = 4
    }
}

// k4cher CAMPO lecturas: an RSS 2.0 or Atom feed read into its title and
// its newest posts. Pure, so it is tested with fixture feeds off the device.
object FeedParser {

    const val MAX_POSTS = 20

    data class Parsed(val title: String, val posts: List<Entry>)

    data class Entry(
        val id: String,
        val title: String,
        val author: String,
        val publishedAt: Long,
        val link: String,
        val html: String
    )

    fun parse(xml: FeedXml): Parsed {
        var title = ""
        val entries = mutableListOf<Entry>()
        var type = xml.next()
        while (type != FeedXml.DONE) {
            val name = if (type == FeedXml.START) xml.name else ""
            if (name == "item" || name == "entry") entries += readEntry(xml)
            // The feed's own title comes first; any later one (its image's) is skipped over.
            if (name == "title") title = title.ifEmpty { readText(xml) }
            type = xml.next()
        }
        return Parsed(title, entries.sortedByDescending { it.publishedAt }.take(MAX_POSTS))
    }

    // Every child of an item or entry is read whole, so the next END is its own.
    private fun readEntry(xml: FeedXml): Entry {
        val fields = HashMap<String, String>()
        var type = xml.next()
        while (type != FeedXml.END && type != FeedXml.DONE) {
            if (type == FeedXml.START) readField(xml, fields)
            type = xml.next()
        }
        val title = first(fields, "title")
        val link = first(fields, "link")
        return Entry(
            id = first(fields, "guid", "id").ifEmpty { link }.ifEmpty { title },
            title = title,
            author = first(fields, "creator", "author"),
            publishedAt = parseDate(first(fields, "pubDate", "published", "updated", "date")),
            link = link,
            html = first(fields, "encoded", "content", "description", "summary")
        )
    }

    private fun readField(xml: FeedXml, fields: MutableMap<String, String>) {
        when (val name = xml.name) {
            // Atom's <link href rel>: the post itself is the alternate one.
            "link" -> {
                val href = xml.attribute("href")
                val rel = xml.attribute("rel")
                val text = readText(xml)
                if (href == null) fields.putIfAbsent(name, text)
                if (href != null && (rel == null || rel == "alternate")) fields.putIfAbsent(name, href)
            }
            "author" -> fields.putIfAbsent(name, readAuthor(xml))
            else -> readText(xml).let { if (it.isNotEmpty()) fields.putIfAbsent(name, it) }
        }
    }

    // The text inside the tag just started, its children's included, up to
    // its own end.
    private fun readText(xml: FeedXml): String {
        val out = StringBuilder()
        var depth = 1
        while (depth > 0) {
            when (xml.next()) {
                FeedXml.START -> depth++
                FeedXml.END -> depth--
                FeedXml.TEXT -> out.append(xml.text)
                FeedXml.DONE -> depth = 0
            }
        }
        return out.toString().trim()
    }

    // Atom's <author><name>, or RSS's plain text.
    private fun readAuthor(xml: FeedXml): String {
        val direct = StringBuilder()
        var name: String? = null
        var type = xml.next()
        while (type != FeedXml.END && type != FeedXml.DONE) {
            if (type == FeedXml.TEXT) direct.append(xml.text)
            if (type == FeedXml.START) {
                val child = xml.name
                val text = readText(xml)
                if (child == "name" && name == null) name = text
            }
            type = xml.next()
        }
        return (name ?: direct.toString()).trim()
    }

    private fun first(fields: Map<String, String>, vararg keys: String): String =
        keys.firstNotNullOfOrNull { key -> fields[key]?.takeIf { it.isNotBlank() } }.orEmpty()

    // RSS's "Sat, 19 Dec 2026 12:00:43 GMT" or Atom's ISO 8601; 0 when neither.
    fun parseDate(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0L
        return runCatching { ZonedDateTime.parse(text, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant() }
            .recoverCatching { OffsetDateTime.parse(text).toInstant() }
            .recoverCatching { Instant.parse(text) }
            .map { it.toEpochMilli() }
            .getOrDefault(0L)
    }
}
