package com.supernova.launcher.k4cher.campo.notes

import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoKeyboard
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.ui.Sheets
import java.util.UUID

// k4cher CAMPO: a quick note's sheet, in para hoy's colour. A new one
// opens with the keyboard up, so a thought goes down in two taps from
// INICIO; one already kept opens to be rewritten or taken away. Opened
// through Sheets, so a Home press takes it down with the rest.
internal class NoteSheet(private val activity: FragmentActivity) {

    private val store = NoteStore.get(activity)

    // A new note when [note] is null.
    fun open(note: Note?) {
        val dialog = Sheets.open(activity)
        val view = LayoutInflater.from(activity).inflate(R.layout.view_campo_note_sheet, FrameLayout(activity), false)
        dialog.setContentView(view)
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        dialog.window?.navigationBarColor = activity.getColor(R.color.campo_page_tasks)
        dialog.window?.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        FieldDrawable.paint(view, R.color.campo_page_tasks, blurDp = BLUR_DP, cornerDp = CORNER_DP)
        val text = view.findViewById<EditText>(R.id.campoNoteSheetText)
        view.findViewById<TextView>(R.id.campoNoteSheetLabel)
            .setText(if (note == null) R.string.k4cher_note_new else R.string.k4cher_note_edit)
        val delete = view.findViewById<View>(R.id.campoNoteSheetDelete)
        delete.visibility = if (note == null) View.INVISIBLE else View.VISIBLE
        note?.let {
            text.setText(it.text)
            text.setSelection(text.text.length)
        }
        delete.setOnClickListener {
            note?.let { kept -> store.update { Notes.delete(it, kept.id) } }
            dialog.dismiss()
        }
        view.findViewById<View>(R.id.campoNoteSheetSave).setOnClickListener {
            save(note, text.text.toString())
            dialog.dismiss()
        }
        dialog.show()
        if (note == null) CampoKeyboard.show(text)
    }

    private fun save(note: Note?, text: String) {
        val now = System.currentTimeMillis()
        if (note == null) {
            store.update { Notes.add(it, text, UUID.randomUUID().toString(), now) }
        } else {
            store.update { Notes.edit(it, note.id, text, now) }
        }
    }

    private companion object {
        const val BLUR_DP = 2f
        const val CORNER_DP = 24f
    }
}
