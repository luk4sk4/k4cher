package com.supernova.launcher.k4cher.campo.drawer

import com.supernova.launcher.data.LabelOrder
import com.supernova.launcher.data.LaunchableApp
import com.supernova.launcher.k4cher.campo.search.CampoMatch
import com.supernova.launcher.k4cher.campo.search.NoteSearchProvider
import com.supernova.launcher.k4cher.campo.search.PlaceSearchProvider
import com.supernova.launcher.k4cher.campo.search.ReadingSearchProvider
import com.supernova.launcher.k4cher.campo.search.TaskSearchProvider
import com.supernova.launcher.search.SearchResult
import java.util.Locale

// k4cher CAMPO's drawer, as rows: what the list shows, decided off the
// device. Without a query, the categories, then every app a to z under its
// letter. With one, what matched in sections: apps, k4cher's own screens,
// tareas, notas, lecturas, contactos, and the web search last.
sealed interface DrawerRow {
    // A small spaced-capitals label over a section.
    data class Label(val section: Section, val name: String? = null) : DrawerRow

    // The categories' fields; [selected] is the one filtering the list.
    data class Categories(val categories: List<Category>, val selected: String?) : DrawerRow

    data class Letter(val letter: String) : DrawerRow

    // [inResults]: a search hit, which says its level in words too.
    data class App(val app: LaunchableApp, val inResults: Boolean = false) : DrawerRow

    data class Found(val result: SearchResult.Extra) : DrawerRow

    data class Contact(val result: SearchResult.Contact) : DrawerRow

    data class Web(val query: String) : DrawerRow

    // "+ elegir sus apps" at the end of a chosen category: how its apps
    // are picked, and what an empty one shows.
    data class Choose(val id: String) : DrawerRow

    // The quiet line saying what the dimmed names mean.
    object Legend : DrawerRow
}

enum class Section { CATEGORIES, ALL, APPS, PLACES, TASKS, NOTES, READINGS, CONTACTS }

// A drawer group as a field: its id, name and how many apps it holds.
data class Category(val id: String, val name: String, val count: Int)

object DrawerRows {

    const val OTHER_LETTER = "#"
    const val MAX_APPS = 8

    // The list without a query: [apps] are the whole drawer's, or the
    // chosen category's.
    fun browse(
        categories: List<Category>,
        selected: Category?,
        apps: List<LaunchableApp>,
        locale: Locale = Locale.getDefault()
    ): List<DrawerRow> {
        val rows = mutableListOf<DrawerRow>(DrawerRow.Label(Section.CATEGORIES))
        rows += DrawerRow.Categories(categories, selected?.id)
        rows += DrawerRow.Label(Section.ALL, selected?.name)
        var letter: String? = null
        LabelOrder.sorted(apps, locale = locale) { it.label }.forEach { app ->
            val next = letterOf(app.label)
            if (next != letter) {
                letter = next
                rows += DrawerRow.Letter(next)
            }
            rows += DrawerRow.App(app)
        }
        if (selected != null) rows += DrawerRow.Choose(selected.id)
        if (apps.isNotEmpty()) rows += DrawerRow.Legend
        return rows
    }

    // The letter an app files under: its first letter without accents,
    // or "#" for a digit or a sign.
    fun letterOf(label: String): String {
        val first = CampoMatch.fold(label.trim()).firstOrNull() ?: return OTHER_LETTER
        return if (first.isLetter()) first.uppercase() else OTHER_LETTER
    }

    // The search's results in CAMPO's sections, each under its label and
    // only when it has something; the web search always closes the list.
    fun results(results: List<SearchResult>, query: String): List<DrawerRow> {
        val rows = mutableListOf<DrawerRow>()
        fun section(section: Section, found: List<DrawerRow>) {
            if (found.isEmpty()) return
            rows += DrawerRow.Label(section)
            rows += found
        }
        val extras = results.filterIsInstance<SearchResult.Extra>()
        section(
            Section.APPS,
            results.filterIsInstance<SearchResult.App>().take(MAX_APPS).map { DrawerRow.App(it.app, inResults = true) }
        )
        section(Section.PLACES, extras.filter { it.section == PlaceSearchProvider.SECTION }.map(DrawerRow::Found))
        section(Section.TASKS, extras.filter { it.section == TaskSearchProvider.SECTION }.map(DrawerRow::Found))
        section(Section.NOTES, extras.filter { it.section == NoteSearchProvider.SECTION }.map(DrawerRow::Found))
        section(Section.READINGS, extras.filter { it.section == ReadingSearchProvider.SECTION }.map(DrawerRow::Found))
        section(Section.CONTACTS, results.filterIsInstance<SearchResult.Contact>().map(DrawerRow::Contact))
        if (query.isNotBlank()) rows += DrawerRow.Web(query.trim())
        return rows
    }

    // What the search action (Enter) opens: the first app, else the first
    // task or reading.
    fun firstOpenable(rows: List<DrawerRow>): DrawerRow? =
        rows.firstOrNull { it is DrawerRow.App } ?: rows.firstOrNull { it is DrawerRow.Found }
}
