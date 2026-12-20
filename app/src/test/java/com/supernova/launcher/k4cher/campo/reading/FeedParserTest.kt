package com.supernova.launcher.k4cher.campo.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FeedParserTest {

    private val substack = """
        <?xml version="1.0" encoding="UTF-8"?>
        <rss xmlns:dc="http://purl.org/dc/elements/1.1/"
             xmlns:content="http://purl.org/rss/1.0/modules/content/"
             xmlns:atom="http://www.w3.org/2005/Atom" version="2.0">
          <channel>
            <title><![CDATA[Leer despacio]]></title>
            <link>https://leerdespacio.substack.com</link>
            <image><url>https://x/img.png</url><title>Leer despacio</title></image>
            <atom:link href="https://leerdespacio.substack.com/feed" rel="self"/>
            <item>
              <title><![CDATA[Notas sobre leer despacio]]></title>
              <description><![CDATA[Un resumen]]></description>
              <link>https://leerdespacio.substack.com/p/notas</link>
              <guid isPermaLink="false">https://leerdespacio.substack.com/p/notas</guid>
              <dc:creator><![CDATA[Ana Ruiz]]></dc:creator>
              <pubDate>Sat, 19 Dec 2026 12:00:43 GMT</pubDate>
              <enclosure url="https://x/a.jpg" length="0" type="image/jpeg"/>
              <content:encoded><![CDATA[<p>Hola <a href="https://a.b">mundo</a></p><img src="x.png">]]></content:encoded>
            </item>
            <item>
              <title>Por qué los robots aún no doblan ropa</title>
              <link>https://leerdespacio.substack.com/p/robots</link>
              <guid>robots-1</guid>
              <pubDate>Sun, 20 Dec 2026 08:30:00 +0100</pubDate>
              <description>&lt;p&gt;Solo descripción&lt;/p&gt;</description>
            </item>
          </channel>
        </rss>
    """.trimIndent()

    private val atom = """
        <?xml version="1.0" encoding="utf-8"?>
        <feed xmlns="http://www.w3.org/2005/Atom">
          <title>Un blog</title>
          <entry>
            <title>Primera entrada</title>
            <link rel="replies" href="https://blog.org/1#comments"/>
            <link rel="alternate" href="https://blog.org/1"/>
            <id>tag:blog.org,2026:1</id>
            <published>2026-12-18T10:00:00Z</published>
            <updated>2026-12-19T10:00:00Z</updated>
            <author><name>Luis</name><email>l@blog.org</email></author>
            <content type="html">&lt;p&gt;Cuerpo&lt;/p&gt;</content>
          </entry>
          <entry>
            <title>Sin fecha</title>
            <link href="https://blog.org/2"/>
            <id>tag:blog.org,2026:2</id>
            <summary>Corto</summary>
          </entry>
        </feed>
    """.trimIndent()

    @Test
    fun `a Substack feed gives its title and its posts, newest first`() {
        val feed = FeedParser.parse(StaxFeedXml(substack))
        assertEquals("Leer despacio", feed.title)
        assertEquals(listOf("robots-1", "https://leerdespacio.substack.com/p/notas"), feed.posts.map { it.id })
        val notes = feed.posts[1]
        assertEquals("Notas sobre leer despacio", notes.title)
        assertEquals("Ana Ruiz", notes.author)
        assertEquals("https://leerdespacio.substack.com/p/notas", notes.link)
        assertEquals(Instant.parse("2026-12-19T12:00:43Z").toEpochMilli(), notes.publishedAt)
        // content:encoded wins over the description.
        assertTrue(notes.html.startsWith("<p>Hola <a href=\"https://a.b\">mundo</a></p>"))
    }

    @Test
    fun `a post with no content takes its description, entities decoded`() {
        val robots = FeedParser.parse(StaxFeedXml(substack)).posts[0]
        assertEquals("<p>Solo descripción</p>", robots.html)
        assertEquals(Instant.parse("2026-12-20T07:30:00Z").toEpochMilli(), robots.publishedAt)
        assertEquals("", robots.author)
    }

    @Test
    fun `an Atom feed reads alternate links, author names and html content`() {
        val feed = FeedParser.parse(StaxFeedXml(atom))
        assertEquals("Un blog", feed.title)
        val first = feed.posts[0]
        assertEquals("tag:blog.org,2026:1", first.id)
        assertEquals("https://blog.org/1", first.link)
        assertEquals("Luis", first.author)
        assertEquals("<p>Cuerpo</p>", first.html)
        assertEquals(Instant.parse("2026-12-18T10:00:00Z").toEpochMilli(), first.publishedAt)
        val second = feed.posts[1]
        assertEquals("https://blog.org/2", second.link)
        assertEquals(0L, second.publishedAt)
        assertEquals("Corto", second.html)
    }

    @Test
    fun `only the newest twenty posts are kept`() {
        val items = (1..30).joinToString("") { i ->
            "<item><title>p$i</title><guid>g$i</guid><pubDate>${rfc(i)}</pubDate></item>"
        }
        val feed = FeedParser.parse(StaxFeedXml("<rss><channel><title>T</title>$items</channel></rss>"))
        assertEquals(FeedParser.MAX_POSTS, feed.posts.size)
        assertEquals("g30", feed.posts.first().id)
        assertEquals("g11", feed.posts.last().id)
    }

    @Test
    fun `dates that can't be read count as none`() {
        assertEquals(0L, FeedParser.parseDate(""))
        assertEquals(0L, FeedParser.parseDate("ayer"))
        val offset = FeedParser.parseDate("2026-01-02T04:04:05+01:00")
        assertEquals(Instant.parse("2026-01-02T03:04:05Z").toEpochMilli(), offset)
    }

    private fun rfc(day: Int) = "Thu, ${day.toString().padStart(2, '0')} Oct 2026 10:00:00 GMT".let {
        // The weekday is checked against the date: give the real one.
        val date = java.time.LocalDate.of(2026, 10, day)
        it.replaceRange(0, 3, date.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.ENGLISH))
    }
}
