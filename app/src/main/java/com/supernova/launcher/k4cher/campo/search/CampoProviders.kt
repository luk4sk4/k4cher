package com.supernova.launcher.k4cher.campo.search

import com.supernova.launcher.k4cher.campo.notes.Note
import com.supernova.launcher.k4cher.campo.notes.Notes
import com.supernova.launcher.k4cher.campo.reading.Feed
import com.supernova.launcher.k4cher.campo.reading.Post
import com.supernova.launcher.k4cher.campo.reading.ReadingItem
import com.supernova.launcher.k4cher.campo.tasks.Task
import com.supernova.launcher.search.SearchProvider
import com.supernova.launcher.search.SearchResult

// k4cher CAMPO: what the drawer's "busca en todo" finds besides apps and
// contacts. They read in-memory snapshots, so they run in the orchestrator's
// immediate tier and paint with the apps on every keystroke.

// The tasks of "para hoy" by title: the ones still to do first, the
// nearest day first among them. Deleted ones never show.
class TaskSearchProvider(private val tasks: () -> List<Task>) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val live = tasks().filterNot { it.deleted }
        val order = compareBy<Task> { it.done }.thenBy { it.date }.thenBy { it.time }
        return CampoMatch.rank(live, query, MAX_RESULTS, Task::title, order)
            .map { SearchResult.Extra(SECTION, it.id, it.title, it) }
    }

    companion object {
        const val ID = "campo_tasks"
        const val SECTION = "tasks"
        const val MAX_RESULTS = 5
    }
}

// The quick notes, by any of their words, the newest first; each shows its
// first line.
class NoteSearchProvider(private val notes: () -> List<Note>) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> =
        CampoMatch.rank(notes(), query, MAX_RESULTS, Note::text, compareByDescending { it.createdAt })
            .map { SearchResult.Extra(SECTION, "note/${it.id}", Notes.title(it), it) }

    companion object {
        const val ID = "campo_notes"
        const val SECTION = "notes"
        const val MAX_RESULTS = 5
    }
}

// The library's documents (the unfinished and lately opened first) and the
// posts of the feeds still followed (the newest first), by title.
class ReadingSearchProvider(
    private val items: () -> List<ReadingItem>,
    private val posts: () -> List<Post>,
    private val feeds: () -> List<Feed>
) : SearchProvider {

    override val id: String = ID

    override fun search(query: String): List<SearchResult> {
        val itemOrder = compareBy<ReadingItem> { it.finished }.thenByDescending { it.lastOpened ?: it.addedAt }
        val documents = CampoMatch.rank(items(), query, MAX_RESULTS, ReadingItem::title, itemOrder)
            .map { SearchResult.Extra(SECTION, "item/${it.id}", it.title, it) }
        val followed = feeds().mapTo(HashSet()) { it.url }
        val newest = compareByDescending<Post> { it.publishedAt }
        val found = CampoMatch.rank(
            posts().filter { it.feedUrl in followed }, query, MAX_RESULTS - documents.size, Post::title, newest
        ).map { SearchResult.Extra(SECTION, "post/${it.feedUrl}/${it.id}", it.title, it) }
        return documents + found
    }

    companion object {
        const val ID = "campo_readings"
        const val SECTION = "readings"
        const val MAX_RESULTS = 5
    }
}
