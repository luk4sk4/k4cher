package com.supernova.launcher.k4cher.campo.notes

import com.supernova.launcher.k4cher.campo.search.NoteSearchProvider
import com.supernova.launcher.search.SearchResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {

    private val old = Note("a", "Comprar pilas\npara el mando", createdAt = 100, updatedAt = 100)

    @Test
    fun `a new note goes on top, trimmed, and blank text is no note`() {
        val notes = Notes.add(listOf(old), "  Llamar a la abuela ", "b", now = 200)!!
        assertEquals(listOf("b", "a"), notes.map { it.id })
        assertEquals("Llamar a la abuela", notes.first().text)
        assertNull(Notes.add(listOf(old), "   ", "c", now = 200))
    }

    @Test
    fun `rewriting a note keeps when it was written`() {
        val notes = Notes.edit(listOf(old), "a", "Comprar pilas AA", now = 300)!!
        assertEquals("Comprar pilas AA", notes.single().text)
        assertEquals(100L, notes.single().createdAt)
        assertEquals(300L, notes.single().updatedAt)
    }

    @Test
    fun `the same text changes nothing, an emptied note is gone`() {
        assertNull(Notes.edit(listOf(old), "a", " ${old.text} ", now = 300))
        assertEquals(emptyList<Note>(), Notes.edit(listOf(old), "a", "  ", now = 300))
        assertNull(Notes.edit(listOf(old), "missing", "x", now = 300))
        assertNull(Notes.delete(listOf(old), "missing"))
    }

    @Test
    fun `a note shows its first line, cut short`() {
        assertEquals("Comprar pilas", Notes.title(old))
        val long = old.copy(text = "\n  " + "palabra ".repeat(20))
        val title = Notes.title(long)
        assertTrue(title.length <= Notes.TITLE_CHARS + 1)
        assertTrue(title.startsWith("palabra palabra"))
        assertEquals('…', title.last())
    }

    @Test
    fun `the newest written come first`() {
        val newer = Note("b", "b", createdAt = 500, updatedAt = 500)
        assertEquals(listOf("b", "a"), Notes.newestFirst(listOf(old, newer)).map { it.id })
    }

    @Test
    fun `the search finds a note by any of its words and shows its first line`() {
        val provider = NoteSearchProvider { listOf(old, Note("b", "Otra cosa", 50, 50)) }
        val found = provider.search("mando").single() as SearchResult.Extra
        assertEquals("Comprar pilas", found.title)
        assertEquals(NoteSearchProvider.SECTION, found.section)
        assertEquals(old, found.payload)
    }
}
