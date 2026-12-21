package com.supernova.launcher.k4cher.campo.habits

import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.guard.ChoiceRow
import com.supernova.launcher.k4cher.usage.UsageTexts
import com.supernova.launcher.ui.Sheets
import java.util.UUID

// k4cher CAMPO: the habits' sheet, in para hoy's colour, opened from
// "editar" or a long press on a habit. Rename, move up, take away, add
// (six at most), bring the automatic habit back, and set its daily limit.
// Nothing changes until guardar; the sheet goes down without it otherwise.
// Opened through Sheets, so a Home press takes it down with the rest.
internal class HabitSheet(
    private val activity: FragmentActivity,
    private val onSave: (List<Habit>, Int) -> Unit
) {

    fun open(book: HabitBook) {
        val dialog = Sheets.open(activity)
        val view = LayoutInflater.from(activity).inflate(R.layout.view_campo_habit_sheet, FrameLayout(activity), false)
        dialog.setContentView(view)
        dialog.findViewById<View>(com.google.android.material.R.id.design_bottom_sheet)?.background = null
        dialog.window?.navigationBarColor = activity.getColor(R.color.campo_page_tasks)
        FieldDrawable.paint(view, R.color.campo_page_tasks, blurDp = BLUR_DP, cornerDp = CORNER_DP)
        val editing = Editing(view, book)
        view.findViewById<View>(R.id.campoHabitSheetSave).setOnClickListener {
            onSave(editing.draft(), editing.limit)
            dialog.dismiss()
        }
        dialog.show()
    }

    // The habits as edited so far, drawn again after each move.
    private inner class Editing(view: View, book: HabitBook) {
        private val list: LinearLayout = view.findViewById(R.id.campoHabitSheetList)
        private val add: EditText = view.findViewById(R.id.campoHabitSheetAdd)
        private val addAuto: TextView = view.findViewById(R.id.campoHabitSheetAuto)
        private val limitRow: View = view.findViewById(R.id.campoHabitSheetLimit)
        private val habits = book.habits.toMutableList()
        private val fields = mutableMapOf<String, EditText>()
        var limit = book.limitMinutes
            private set

        init {
            val choices = (LIMIT_CHOICES + limit).distinct().sorted()
            ChoiceRow(view.findViewById(R.id.campoHabitSheetLimits), choices, ::limitName) { limit = it }.mark(limit)
            add.setOnEditorActionListener { _, action, event ->
                val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER
                if (action == EditorInfo.IME_ACTION_DONE || (enter && event?.action == KeyEvent.ACTION_DOWN)) addTyped()
                action == EditorInfo.IME_ACTION_DONE || enter
            }
            addAuto.setOnClickListener {
                val title = activity.getString(R.string.k4cher_habit_auto)
                change { habits += Habit(HabitStore.AUTO_ID, title, auto = true) }
            }
            show()
        }

        fun draft(): List<Habit> {
            keepTyped()
            return habits.toList()
        }

        private fun limitName(minutes: Int): String = UsageTexts.duration(activity, minutes * MINUTE_MS)

        private fun addTyped() {
            val title = add.text.toString().trim()
            if (title.isEmpty()) return
            if (habits.size >= Habits.MAX) {
                Toast.makeText(activity, R.string.k4cher_habit_full, Toast.LENGTH_SHORT).show()
                return
            }
            add.text.clear()
            change { habits += Habit(UUID.randomUUID().toString(), title) }
        }

        private fun change(edit: () -> Unit) {
            keepTyped()
            edit()
            show()
        }

        // What was typed into the names so far, before the rows are redrawn.
        private fun keepTyped() {
            habits.replaceAll { habit -> fields[habit.id]?.let { habit.copy(title = it.text.toString()) } ?: habit }
        }

        private fun show() {
            list.removeAllViews()
            fields.clear()
            val inflater = LayoutInflater.from(activity)
            habits.forEachIndexed { index, habit ->
                val row = inflater.inflate(R.layout.view_campo_habit_sheet_row, list, false)
                val title = row.findViewById<EditText>(R.id.campoHabitSheetTitle)
                title.setText(habit.title)
                if (habit.auto) {
                    title.isEnabled = false
                    title.background = null
                    title.setTextColor(activity.getColor(R.color.campo_ink))
                    title.setText(activity.getString(R.string.k4cher_habit_auto_line, habit.title))
                } else {
                    fields[habit.id] = title
                }
                row.findViewById<View>(R.id.campoHabitSheetUp).apply {
                    visibility = if (index == 0) View.INVISIBLE else View.VISIBLE
                    setOnClickListener { change { move(habit.id) } }
                }
                row.findViewById<View>(R.id.campoHabitSheetDelete).setOnClickListener {
                    change { habits.removeAll { it.id == habit.id } }
                }
                list.addView(row)
            }
            val hasAuto = habits.any { it.auto }
            addAuto.visibility = if (!hasAuto && habits.size < Habits.MAX) View.VISIBLE else View.GONE
            limitRow.visibility = if (hasAuto) View.VISIBLE else View.GONE
            add.visibility = if (habits.size < Habits.MAX) View.VISIBLE else View.GONE
        }

        private fun move(id: String) {
            val moved = Habits.move(habits, id, up = true)
            habits.clear()
            habits += moved
        }
    }

    private companion object {
        const val BLUR_DP = 2f
        const val CORNER_DP = 24f
        const val MINUTE_MS = 60_000L

        // The automatic habit's limits to pick from, in minutes.
        val LIMIT_CHOICES = listOf(60, 90, 120, 180, 240)
    }
}
