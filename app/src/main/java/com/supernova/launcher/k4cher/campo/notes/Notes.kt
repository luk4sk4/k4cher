package com.supernova.launcher.k4cher.campo.notes

import kotlinx.serialization.Serializable

// k4cher CAMPO: a quick note, written from INICIO without leaving home.
// Kept on the phone only: the Centralita's contract has no notes.
@Serializable
data class Note(val id: String, val text: String, val createdAt: Long, val updatedAt: Long)

// The rules for the notes, pure so they are tested off the device.
object Notes {

    const val TITLE_CHARS = 80

    // A new note on top; nothing for blank text.
    fun add(notes: List<Note>, text: String, id: String, now: Long): List<Note>? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        return listOf(Note(id, clean, now, now)) + notes
    }

    // A note rewritten; emptied, it is gone. Unchanged text changes nothing.
    fun edit(notes: List<Note>, id: String, text: String, now: Long): List<Note>? {
        val clean = text.trim()
        val note = notes.firstOrNull { it.id == id }
        return when {
            clean.isEmpty() -> delete(notes, id)
            note == null || note.text == clean -> null
            else -> notes.map { if (it.id == id) it.copy(text = clean, updatedAt = now) else it }
        }
    }

    fun delete(notes: List<Note>, id: String): List<Note>? =
        notes.filterNot { it.id == id }.takeIf { it.size != notes.size }

    // Newest written first.
    fun newestFirst(notes: List<Note>): List<Note> = notes.sortedByDescending { it.createdAt }

    // How a note shows in a list or the search: its first line, cut short.
    fun title(note: Note): String {
        val line = note.text.lineSequence().map(String::trim).firstOrNull { it.isNotEmpty() }.orEmpty()
        return if (line.length <= TITLE_CHARS) line else line.take(TITLE_CHARS).trimEnd() + "…"
    }
}
