package com.supernova.launcher.k4cher.campo.tasks

import java.time.LocalDate
import java.time.LocalTime

// k4cher CAMPO: the rules of "para hoy", free of Android so they are tested
// off the device. Every change returns a new list and stamps the task it
// touched with [now], the time a later sync compares.
object TaskList {

    // What the page shows: today's tasks with the undone ones left from
    // earlier days, and tomorrow's under their own label.
    data class Sections(val today: List<Task>, val tomorrow: List<Task>)

    fun sections(tasks: List<Task>, today: LocalDate): Sections {
        val live = tasks.filterNot { it.deleted }
        val now = live.filter { it.date == today || (it.date < today && !it.done) }
        val next = live.filter { it.date == today.plusDays(1) }
        return Sections(ordered(now), ordered(next))
    }

    fun isOverdue(task: Task, today: LocalDate): Boolean = !task.done && task.date < today

    // Undone before done; then by day, then by time with untimed ones last.
    // Stable, so tasks that tie keep the order they were added in.
    fun ordered(tasks: List<Task>): List<Task> = tasks.sortedWith(
        compareBy<Task>({ it.done }, { it.date }, { it.time == null }, { it.time })
    )

    // Null for a blank title: nothing is added.
    fun add(tasks: List<Task>, title: String, date: LocalDate, id: String, now: Long): List<Task>? {
        val clean = title.trim()
        if (clean.isEmpty()) return null
        return tasks + Task(id = id, title = clean, date = date, updatedAt = now)
    }

    fun toggle(tasks: List<Task>, id: String, now: Long): List<Task> =
        change(tasks, id, now) { it.copy(done = !it.done) }

    // What the edit sheet hands back.
    data class Draft(val title: String, val date: LocalDate, val time: LocalTime?)

    // A blank title keeps the old one.
    fun edit(tasks: List<Task>, id: String, draft: Draft, now: Long): List<Task> = change(tasks, id, now) {
        it.copy(title = draft.title.trim().ifEmpty { it.title }, date = draft.date, time = draft.time)
    }

    // Kept as a tombstone for the sync to carry.
    fun delete(tasks: List<Task>, id: String, now: Long): List<Task> =
        change(tasks, id, now) { it.copy(deleted = true) }

    private fun change(tasks: List<Task>, id: String, now: Long, edit: (Task) -> Task): List<Task> =
        tasks.map { if (it.id == id) edit(it).copy(updatedAt = now) else it }
}
