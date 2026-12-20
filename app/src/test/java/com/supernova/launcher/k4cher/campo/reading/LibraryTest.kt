package com.supernova.launcher.k4cher.campo.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LibraryTest {

    private fun item(
        id: String,
        kind: ReadingKind = ReadingKind.PAPER,
        opened: Long? = null,
        added: Long = 0,
        finished: Boolean = false
    ) = ReadingItem(
        id, "content://$id", id, kind, Library.PDF, lastOpened = opened, addedAt = added, finished = finished
    )

    @Test
    fun `kinds and titles come from the file`() {
        assertEquals(ReadingKind.BOOK, Library.defaultKind(Library.EPUB))
        assertEquals(ReadingKind.PAPER, Library.defaultKind(Library.PDF))
        assertEquals("Ficciones", Library.titleFrom("Ficciones.epub"))
        assertEquals("ORB SLAM3", Library.titleFrom("ORB_SLAM3.pdf"))
        assertEquals("v1.2 notes", Library.titleFrom("v1.2 notes"))
        assertEquals("", Library.titleFrom(null))
    }

    @Test
    fun `current is the unfinished one opened last, else the one added last`() {
        val a = item("a", added = 1)
        val b = item("b", added = 5)
        assertEquals("b", Library.current(listOf(a, b))?.id)
        val opened = a.copy(lastOpened = 9)
        assertEquals("a", Library.current(listOf(opened, b))?.id)
        assertEquals("b", Library.current(listOf(opened.copy(finished = true), b))?.id)
        assertNull(Library.current(listOf(a.copy(finished = true))))
    }

    @Test
    fun `the queue holds unfinished papers other than the current one`() {
        val book = item("book", ReadingKind.BOOK, opened = 10)
        val p1 = item("p1", added = 1)
        val p2 = item("p2", added = 3)
        val done = item("done", added = 4, finished = true)
        val all = listOf(book, p1, p2, done)
        val current = Library.current(all)
        assertEquals("book", current?.id)
        assertEquals(listOf("p2", "p1"), Library.queue(all, current).map { it.id })
        assertTrue(Library.books(all, current).isEmpty())
        val extra = (1..6).map { item("x$it", added = 10L + it) }
        assertEquals(Library.QUEUE_MAX, Library.queue(extra, null).size)
    }

    @Test
    fun `progress is known for paged documents only`() {
        val pdf = item("a").copy(page = 39, pageCount = 100)
        assertEquals(0.39f, Library.progress(pdf)!!, 1e-6f)
        assertEquals(39, Library.percent(pdf))
        assertEquals(0, Library.percent(pdf.copy(page = 0)))
        assertNull(Library.progress(item("e")))
        assertEquals(1f, Library.progress(item("f", finished = true))!!, 0f)
    }

    @Test
    fun `the last page finishes a document, unless it is the only one`() {
        val pdf = item("a")
        assertFalse(Library.withPage(pdf, 5, 10).finished)
        assertEquals(5, Library.withPage(pdf, 5, 10).page)
        assertTrue(Library.withPage(pdf, 9, 10).finished)
        assertEquals(9, Library.withPage(pdf, 50, 10).page)
        assertFalse(Library.withPage(pdf, 0, 1).finished)
    }

    @Test
    fun `reading time adds up within a day and starts over on the next`() {
        val today = LocalDate.of(2026, 12, 20)
        val day = ReadingDay().plus(1000, today)
        assertEquals(ReadingDay("2026-12-20", 1000), day)
        assertEquals(ReadingDay("2026-12-20", 3000), day.plus(2000, today))
        assertEquals(ReadingDay("2026-12-21", 500), day.plus(500, today.plusDays(1)))
        assertEquals(1000L, day.on(today))
        assertEquals(0L, day.on(today.plusDays(1)))
        assertEquals(1000L, day.plus(-5, today).millis)
    }
}
