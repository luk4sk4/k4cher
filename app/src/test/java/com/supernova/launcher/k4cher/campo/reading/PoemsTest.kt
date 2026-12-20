package com.supernova.launcher.k4cher.campo.reading

import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class PoemsTest {

    private val main = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }
    private val poems = Json.decodeFromString(
        ListSerializer(Poem.serializer()),
        File(main, "res/raw/poemas.json").readText()
    )

    @Test
    fun `the bundled poems read and are whole`() {
        assertTrue(poems.size >= 8)
        poems.forEach {
            assertTrue(it.title, it.title.isNotBlank() && it.author.isNotBlank())
            assertTrue(it.title, it.lines.first().isNotBlank() && it.lines.last().isNotBlank())
        }
        assertEquals(poems.size, poems.map { it.title to it.author }.distinct().size)
    }

    @Test
    fun `every bundled poem is listed for proofreading`() {
        val list = File(main.absoluteFile.parentFile.parentFile.parentFile, "diseno/poemas-revisar.md").readText()
        poems.forEach { assertTrue(it.title, list.contains(it.title)) }
    }

    @Test
    fun `the poem of the day holds all day and changes the next`() {
        val day = LocalDate.of(2026, 12, 20)
        assertEquals(Poems.pick(poems, day), Poems.pick(poems, day))
        assertNotEquals(Poems.pick(poems, day), Poems.pick(poems, day.plusDays(1)))
        // The whole set comes round in as many days as there are poems.
        val year = (0 until poems.size).map { Poems.pick(poems, day.plusDays(it.toLong())) }.toSet()
        assertEquals(poems.size, year.size)
        assertNull(Poems.pick(emptyList(), day))
    }
}
