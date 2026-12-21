package com.supernova.launcher.k4cher.campo.notes

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.AppFormat
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

// k4cher CAMPO para hoy: the quick notes, under the habits. The newest
// few, each its first lines and the day it was written ("hoy", "ayer",
// "13 dic"); "ver las 8" shows them all, "ver menos" folds them back. A tap
// opens one in NoteSheet; "+ nota" here, on INICIO, writes a new one.
internal class NotesSection(private val activity: FragmentActivity, view: View) {

    private val store = NoteStore.get(activity)
    private val list: LinearLayout = view.findViewById(R.id.campoNotesList)
    private val empty: View = view.findViewById(R.id.campoNotesEmpty)
    private val more: TextView = view.findViewById(R.id.campoNotesMore)
    private val sheet = NoteSheet(activity)
    private var expanded = false

    init {
        view.findViewById<View>(R.id.campoNotesAdd).setOnClickListener { write() }
        more.setOnClickListener {
            expanded = !expanded
            store.notes.value?.let(::render)
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.notes.filterNotNull().collect(::render)
            }
        }
    }

    // A new note, with the keyboard up.
    fun write() = sheet.open(null)

    // A note found in the drawer, open to be read and rewritten.
    fun open(note: Note) = sheet.open(note)

    private fun render(notes: List<Note>) {
        val sorted = Notes.newestFirst(notes)
        val shown = if (expanded) sorted else sorted.take(FOLDED)
        empty.visibility = if (sorted.isEmpty()) View.VISIBLE else View.GONE
        more.visibility = if (sorted.size > FOLDED) View.VISIBLE else View.GONE
        more.text = if (expanded) {
            activity.getString(R.string.k4cher_notes_less)
        } else {
            activity.getString(R.string.k4cher_notes_more, AppFormat.number(activity, sorted.size))
        }
        list.removeAllViews()
        val inflater = LayoutInflater.from(activity)
        val today = LocalDate.now()
        shown.forEach { note ->
            val row = inflater.inflate(R.layout.view_campo_note_row, list, false)
            row.findViewById<TextView>(R.id.campoNoteText).text = note.text
            row.findViewById<TextView>(R.id.campoNoteWhen).text = day(activity, note, today)
            row.setOnClickListener { sheet.open(note) }
            list.addView(row)
        }
    }

    companion object {
        private const val FOLDED = 3

        // The day a note was written: "hoy", "ayer", "13 dic".
        fun day(context: Context, note: Note, today: LocalDate): String {
            val day = Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()).toLocalDate()
            return if (day == today) {
                context.getString(R.string.k4cher_campo_today)
            } else {
                CampoDates.past(context, day, today)
            }
        }
    }
}
