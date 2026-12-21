package com.supernova.launcher.k4cher.campo.tasks

import android.graphics.Paint
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.supernova.launcher.R
import com.supernova.launcher.k4cher.campo.CampoDates
import com.supernova.launcher.k4cher.campo.FieldDrawable
import com.supernova.launcher.k4cher.campo.centralita.CentralitaToday
import com.supernova.launcher.k4cher.campo.habits.HabitsSection
import com.supernova.launcher.k4cher.campo.notes.NotesSection
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

// k4cher CAMPO: "para hoy", left of INICIO. A field to add a task for
// today, today's tasks with the undone ones left from earlier days, and
// tomorrow's under their own label. The box toggles a task; a long press
// opens the edit sheet. Read again each time the page comes back, so a
// new day shows the new day's tasks. Once paired, the Centralita's plan and
// review card come under them (CentralitaToday). Under the tasks, the
// habits (HabitsSection) and the quick notes (NotesSection).
internal class TasksPage(private val activity: FragmentActivity, val view: View) {

    private val store = TaskStore.get(activity)
    private val add: EditText = view.findViewById(R.id.campoTaskAdd)
    private val today: LinearLayout = view.findViewById(R.id.campoTasksToday)
    private val tomorrow: LinearLayout = view.findViewById(R.id.campoTasksTomorrow)
    private val empty: View = view.findViewById(R.id.campoTasksEmpty)
    private val tomorrowLabel: View = view.findViewById(R.id.campoTasksTomorrowLabel)
    private val hint: View = view.findViewById(R.id.campoTasksHint)
    // The pager's list takes the focus as the new row lays out; the field
    // gets it back for the next task.
    private var refocus = false
    private val centralita = CentralitaToday(activity, view)
    private val habits = HabitsSection(activity, view)
    val notes = NotesSection(activity, view)
    private val sheet = TaskSheet(
        activity,
        onSave = { id, draft -> store.update { TaskList.edit(it, id, draft, now()) } },
        onDelete = { id -> store.update { TaskList.delete(it, id, now()) } }
    )

    init {
        FieldDrawable.paint(view.findViewById(R.id.campoTasksField), R.color.campo_page_tasks)
        // Done on the keyboard, or Enter on a hardware one: both its down
        // and its up are taken, or the up moved the focus off the field.
        add.setOnEditorActionListener { _, action, event ->
            val enter = event?.keyCode == KeyEvent.KEYCODE_ENTER
            if (action == EditorInfo.IME_ACTION_DONE || (enter && event?.action == KeyEvent.ACTION_DOWN)) addTyped()
            action == EditorInfo.IME_ACTION_DONE || enter
        }
        activity.lifecycleScope.launch {
            activity.repeatOnLifecycle(Lifecycle.State.STARTED) {
                store.tasks.filterNotNull().collect(::render)
            }
        }
    }

    // The page came into view: the Centralita may have news, and the
    // automatic habit's days are read again.
    fun onShown() {
        centralita.onShown()
        habits.onShown()
    }

    // A task's edit sheet, for one found in the drawer.
    fun edit(task: Task) = sheet.open(task)

    // The keyboard stays up for the next one; an empty field puts it away.
    private fun addTyped() {
        val title = add.text.toString()
        if (title.isBlank()) {
            add.clearFocus()
            activity.getSystemService(InputMethodManager::class.java)?.hideSoftInputFromWindow(add.windowToken, 0)
            return
        }
        add.text.clear()
        refocus = true
        val day = LocalDate.now()
        store.update { TaskList.add(it, title, day, UUID.randomUUID().toString(), now()) }
    }

    private fun render(tasks: List<Task>) {
        val day = LocalDate.now()
        val sections = TaskList.sections(tasks, day)
        fill(today, sections.today, day)
        fill(tomorrow, sections.tomorrow, day)
        empty.visibility = if (sections.today.isEmpty()) View.VISIBLE else View.GONE
        tomorrowLabel.visibility = if (sections.tomorrow.isEmpty()) View.GONE else View.VISIBLE
        hint.visibility = if (sections.today.isEmpty() && sections.tomorrow.isEmpty()) View.GONE else View.VISIBLE
        if (refocus) {
            refocus = false
            add.post { add.requestFocus() }
        }
    }

    private fun fill(list: LinearLayout, tasks: List<Task>, day: LocalDate) {
        list.removeAllViews()
        val inflater = LayoutInflater.from(activity)
        tasks.forEach { task ->
            val row = inflater.inflate(R.layout.view_campo_task_row, list, false)
            bind(row, task, day)
            list.addView(row)
        }
    }

    private fun bind(row: View, task: Task, day: LocalDate) {
        val title = row.findViewById<TextView>(R.id.campoTaskTitle)
        title.text = task.title
        title.paintFlags = if (task.done) {
            title.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
        } else {
            title.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        }
        row.alpha = if (task.done) DONE_ALPHA else 1f
        row.findViewById<View>(R.id.campoTaskBoxMark).setBackgroundResource(
            if (task.done) R.drawable.campo_task_box_done else R.drawable.campo_task_box
        )
        val due = row.findViewById<TextView>(R.id.campoTaskDue)
        val dueText = when {
            TaskList.isOverdue(task, day) -> CampoDates.past(activity, task.date, day)
            else -> task.time?.let { CampoDates.time(activity, it) }
        }
        due.text = dueText
        due.visibility = if (dueText == null) View.GONE else View.VISIBLE
        row.findViewById<View>(R.id.campoTaskBox).apply {
            contentDescription = activity.getString(
                if (task.done) R.string.k4cher_campo_task_mark_undone else R.string.k4cher_campo_task_mark_done
            )
            setOnClickListener { store.update { TaskList.toggle(it, task.id, now()) } }
        }
        row.setOnLongClickListener {
            sheet.open(task)
            true
        }
    }

    private fun now(): Long = System.currentTimeMillis()

    private companion object {
        const val DONE_ALPHA = 0.45f
    }
}
