package com.supernova.launcher.k4cher.campo.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedUrlTest {

    @Test
    fun `a bare name is a Substack publication`() {
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("nombre"))
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("  Nombre "))
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("@nombre"))
    }

    @Test
    fun `a Substack address goes to its feed`() {
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("nombre.substack.com"))
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("https://nombre.substack.com/"))
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("https://nombre.substack.com/p/un-post"))
        assertEquals("https://nombre.substack.com/feed", FeedUrl.normalise("https://substack.com/@nombre"))
    }

    @Test
    fun `a full feed address stays, over https`() {
        assertEquals("https://blog.org/rss.xml", FeedUrl.normalise("https://blog.org/rss.xml"))
        assertEquals("https://blog.org/rss.xml", FeedUrl.normalise("http://blog.org/rss.xml"))
        assertEquals("https://www.oneusefulthing.org/feed", FeedUrl.normalise("www.oneusefulthing.org"))
        assertEquals("https://www.oneusefulthing.org/feed", FeedUrl.normalise("https://www.oneusefulthing.org/feed"))
    }

    @Test
    fun `nonsense is refused`() {
        assertNull(FeedUrl.normalise(""))
        assertNull(FeedUrl.normalise("dos palabras"))
        assertNull(FeedUrl.normalise("-nombre"))
        assertNull(FeedUrl.normalise("ftp://blog.org"))
        assertNull(FeedUrl.normalise("https://bad_host.org/feed"))
    }
}
