package com.supernova.launcher.k4cher.campo.search

import com.supernova.launcher.k4cher.campo.reading.Feed
import com.supernova.launcher.k4cher.campo.reading.Post
import com.supernova.launcher.k4cher.campo.reading.ReadingItem
import com.supernova.launcher.k4cher.campo.reading.ReadingKind
import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.search.SearchResult
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CampoMatchTest {

    @Test
    fun `case and accents are set aside`() {
        assertEquals("camara practica", CampoMatch.fold("Cámara PRÁCTICA"))
        assertEquals(CampoMatch.TIER_START, CampoMatch.tier("Práctica de sensores", "practica"))
    }

    @Test
    fun `a title starting with the query beats a word, which beats the inside`() {
        assertEquals(CampoMatch.TIER_START, CampoMatch.tier("Servos MG90S", "serv"))
        assertEquals(CampoMatch.TIER_WORD, CampoMatch.tier("Comprar servos", "serv"))
        assertEquals(CampoMatch.TIER_INSIDE, CampoMatch.tier("Observar", "serv"))
    }

    @Test
    fun `every word typed has to be in the title`() {
        assertEquals(CampoMatch.TIER_WORD, CampoMatch.tier("Leer el paper de SLAM", "slam paper"))
        assertNull(CampoMatch.tier("Leer el paper de SLAM", "slam rover"))
        assertNull(CampoMatch.tier("Anything", "   "))
    }

    @Test
    fun `rank orders by tier, then the tie-break, and caps`() {
        val titles = listOf("Observar", "Comprar servos", "Servos", "Servicio")
        val ranked = CampoMatch.rank(titles, "serv", 3, { it }, compareBy { it.length })
        assertEquals(listOf("Servos", "Servicio", "Comprar servos"), ranked)
    }

    private fun task(id: String, title: String, day: Int, done: Boolean = false, deleted: Boolean = false) =
        Task(id, title, LocalDate.of(2026, 12, day), done = done, updatedAt = 0, deleted = deleted)

    @Test
    fun `tasks still to do come first, deleted never`() {
        val tasks = listOf(
            task("a", "Comprar servos", 21, done = true),
            task("b", "Comprar cables", 23),
            task("c", "Comprar tornillos", 22),
            task("d", "Comprar nada", 21, deleted = true)
        )
        val found = TaskSearchProvider { tasks }.search("comprar")
        assertEquals(listOf("c", "b", "a"), found.map { (it as SearchResult.Extra).id })
        assertEquals(TaskSearchProvider.SECTION, (found.first() as SearchResult.Extra).section)
    }

    @Test
    fun `readings find documents and posts of followed feeds only`() {
        val feed = "https://a.substack.com/feed"
        val items = listOf(
            ReadingItem(
                "1", "content://1", "Control del rover", ReadingKind.PAPER, "application/pdf", lastOpened = 5
            ),
            ReadingItem(
                "2", "content://2", "Notas del rover", ReadingKind.BOOK, "application/epub+zip", finished = true
            )
        )
        val posts = listOf(
            Post("p1", feed, "El rover de Marte", publishedAt = 10),
            Post("p2", "https://gone.substack.com/feed", "Rover viejo", publishedAt = 20)
        )
        val found = ReadingSearchProvider({ items }, { posts }, { listOf(Feed(feed)) }).search("rover")
        assertEquals(listOf("item/1", "item/2", "post/$feed/p1"), found.map { (it as SearchResult.Extra).id })
    }
}
