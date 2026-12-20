package com.supernova.launcher.k4cher.campo.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PostsTest {

    private val feedA = "https://a.substack.com/feed"
    private val feedB = "https://b.substack.com/feed"

    private fun entry(id: String, at: Long) = FeedParser.Entry(id, "t$id", "", at, "", "")

    @Test
    fun `a fetch keeps read marks and leaves other feeds alone`() {
        val kept = listOf(
            Post("1", feedA, "old", publishedAt = 1, read = true),
            Post("2", feedA, "gone", publishedAt = 2, read = true),
            Post("9", feedB, "other", publishedAt = 3)
        )
        val merged = Posts.merge(kept, feedA, listOf(entry("1", 1), entry("3", 5)))
        assertEquals(listOf("9", "3", "1"), merged.map { it.id })
        assertTrue(merged.first { it.id == "1" }.read)
        assertFalse(merged.first { it.id == "3" }.read)
    }

    @Test
    fun `unread lists followed feeds only, newest first`() {
        val posts = listOf(
            Post("1", feedA, "a", publishedAt = 1),
            Post("2", feedA, "b", publishedAt = 7),
            Post("3", feedB, "c", publishedAt = 9),
            Post("4", feedA, "d", publishedAt = 8, read = true)
        )
        assertEquals(listOf("2", "1"), Posts.unread(posts, listOf(Feed(feedA))).map { it.id })
        val marked = Posts.markRead(posts, feedA, "2")
        assertEquals(listOf("1"), Posts.unread(marked, listOf(Feed(feedA))).map { it.id })
    }

    @Test
    fun `feeds are due three hours after the last fetch`() {
        val hour = 60L * 60 * 1000
        assertTrue(Posts.due(0, 10 * hour))
        assertFalse(Posts.due(10 * hour, 12 * hour))
        assertTrue(Posts.due(10 * hour, 13 * hour))
        // A clock set back never blocks a fetch.
        assertTrue(Posts.due(10 * hour, 9 * hour))
    }
}
