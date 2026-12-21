package com.supernova.launcher.k4cher.campo.drawer

import android.content.Context
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.notes.Note
import com.supernova.launcher.k4cher.campo.notes.NotesSection
import com.supernova.launcher.k4cher.campo.reading.Post
import com.supernova.launcher.k4cher.campo.reading.ReadingItem
import com.supernova.launcher.k4cher.campo.reading.ReadingOpener
import com.supernova.launcher.k4cher.campo.search.Place
import com.supernova.launcher.k4cher.campo.search.PlaceSearchProvider
import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.search.SearchResult
import java.time.LocalDate

// k4cher CAMPO drawer: a task or reading found by the search, said in a
// word at the row's end ("hoy", "18:30", "mañana", "pdf", "substack") and
// opened where it is read.
internal object FoundWords {

    fun of(context: Context, result: SearchResult.Extra): String? = when (val found = result.payload) {
        is Task -> taskWord(context, found, LocalDate.now())
        is ReadingItem -> context.getString(
            if (found.isPdf) R.string.k4cher_drawer_kind_pdf else R.string.k4cher_drawer_kind_epub
        )
        is Post -> context.getString(R.string.k4cher_drawer_kind_post)
        is Note -> NotesSection.day(context, found, LocalDate.now())
        else -> null
    }

    private fun taskWord(context: Context, task: Task, today: LocalDate): String = when {
        task.done -> context.getString(R.string.k4cher_drawer_task_done)
        task.date == today -> task.time?.let { CampoDates.time(context, it) }
            ?: context.getString(R.string.k4cher_campo_today)
        task.date == today.plusDays(1) -> context.getString(R.string.k4cher_campo_tomorrow)
        else -> CampoDates.past(context, task.date, today)
    }

    // k4cher's own screens the search can find, in the launcher's language.
    fun places(context: Context): List<Place> = listOf(
        Place(
            PlaceSearchProvider.USAGE,
            context.getString(R.string.k4cher_usage_title),
            context.getString(R.string.k4cher_usage_words).split(',').map(String::trim)
        )
    )

    // A document in its reader, a post in the article view (which marks
    // it read).
    fun open(context: Context, found: Any?) {
        when (found) {
            is ReadingItem -> ReadingOpener.open(context, found)
            is Post -> ReadingOpener.openPost(context, found)
            else -> Unit
        }
    }
}
