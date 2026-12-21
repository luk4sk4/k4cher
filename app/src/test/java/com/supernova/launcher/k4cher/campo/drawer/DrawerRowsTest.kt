package com.supernova.launcher.k4cher.campo.drawer

import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.campo.search.ReadingSearchProvider
import com.supernova.launcher.k4cher.campo.search.TaskSearchProvider
import com.supernova.launcher.search.SearchResult
import com.supernova.launcher.search.WebEngine
import com.supernova.launcher.search.WebProvider
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawerRowsTest {

    private fun app(label: String) = LaunchableApp("pkg.$label", "cls", label)

    @Test
    fun `apps file under their letter, accents with their letter, signs under #`() {
        val rows = DrawerRows.browse(
            listOf(Category("t", "estudio", 2)), null,
            listOf(app("Notas"), app("Cámara"), app("Calendario"), app("2FA"), app("Arduino")),
            Locale("es")
        )
        val shown = rows.mapNotNull {
            when (it) {
                is DrawerRow.Letter -> it.letter
                is DrawerRow.App -> it.app.label
                else -> null
            }
        }
        assertEquals(listOf("#", "2FA", "A", "Arduino", "C", "Calendario", "Cámara", "N", "Notas"), shown)
        assertEquals(DrawerRow.Label(Section.CATEGORIES), rows[0])
        assertEquals(DrawerRow.Categories(listOf(Category("t", "estudio", 2)), null), rows[1])
        assertEquals(DrawerRow.Label(Section.ALL, null), rows[2])
        assertEquals(DrawerRow.Legend, rows.last())
    }

    @Test
    fun `a chosen category names the list and marks its field`() {
        val study = Category("t", "estudio", 1)
        val rows = DrawerRows.browse(listOf(study), study, listOf(app("Anki")))
        assertEquals(DrawerRow.Categories(listOf(study), "t"), rows[1])
        assertEquals(DrawerRow.Label(Section.ALL, "estudio"), rows[2])
        assertEquals(DrawerRow.Choose("t"), rows[rows.size - 2])
    }

    @Test
    fun `an empty category still offers to choose its apps`() {
        val games = Category("g", "juegos", 0)
        val rows = DrawerRows.browse(listOf(games), games, emptyList())
        assertEquals(DrawerRow.Choose("g"), rows.last())
    }

    @Test
    fun `an empty list has no legend`() {
        val rows = DrawerRows.browse(emptyList(), null, emptyList())
        assertTrue(rows.none { it == DrawerRow.Legend })
    }

    @Test
    fun `results come in CAMPO's sections, empty ones left out, the web last`() {
        val task = SearchResult.Extra(TaskSearchProvider.SECTION, "t1", "Comprar servos")
        val reading = SearchResult.Extra(ReadingSearchProvider.SECTION, "item/1", "Rover")
        val results = listOf(
            SearchResult.Web("ar", WebEngine(WebProvider.GOOGLE)),
            reading,
            task,
            SearchResult.App(app("Arduino"))
        )
        val rows = DrawerRows.results(results, " ar ")
        assertEquals(
            listOf(
                DrawerRow.Label(Section.APPS), DrawerRow.App(app("Arduino"), inResults = true),
                DrawerRow.Label(Section.TASKS), DrawerRow.Found(task),
                DrawerRow.Label(Section.READINGS), DrawerRow.Found(reading),
                DrawerRow.Web("ar")
            ),
            rows
        )
        assertEquals(DrawerRow.App(app("Arduino"), inResults = true), DrawerRows.firstOpenable(rows))
    }

    @Test
    fun `apps in results are capped`() {
        val many = (1..12).map { SearchResult.App(app("App$it")) }
        val rows = DrawerRows.results(many, "app")
        assertEquals(DrawerRows.MAX_APPS, rows.count { it is DrawerRow.App })
    }
}
